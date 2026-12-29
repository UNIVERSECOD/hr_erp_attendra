package com.abv.hrerpisapi.scheduler;

import com.abv.hrerpisapi.dao.entity.DeviceCursorEntity;
import com.abv.hrerpisapi.dao.entity.DeviceEntity;
import com.abv.hrerpisapi.dao.repository.DeviceCursorRepository;
import com.abv.hrerpisapi.dao.repository.DeviceRepository;
import com.abv.hrerpisapi.device.client.IsapiClient;
import com.abv.hrerpisapi.service.AcsIngestService;
import com.abv.hrerpisapi.service.DeviceCursorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcsEventHistoryPollerTest {

    @Mock
    private DeviceRepository deviceRepository;
    @Mock
    private DeviceCursorRepository cursorRepository;
    @Mock
    private IsapiClient isapiClient;
    @Mock
    private AcsIngestService acsIngestService;
    @Mock
    private DeviceCursorService deviceCursorService;

    @Mock private org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor historyExecutor;
    @InjectMocks
    private AcsEventHistoryPoller poller;

    @org.junit.jupiter.api.BeforeEach
    void setHistoryStart() {
        org.springframework.test.util.ReflectionTestUtils.setField(poller, "historyStartDate", java.time.LocalDate.now().minusDays(15));
    }

    @Test
    void reachableCameraRefreshesHealthWithoutQueryingTerminalHistory() throws Exception {
        var device = new DeviceEntity();
        device.setId(3L);
        device.setAnpr(true);
        when(isapiClient.checkDeviceStatus(device))
                .thenReturn(new IsapiClient.DeviceStatusCheckResult(true, 200, null));
        assertThat(poller.pollDevice(device)).isZero();
        verify(deviceCursorService).markCameraReachable(3L);
        org.mockito.Mockito.verifyNoInteractions(acsIngestService, cursorRepository);
        verify(isapiClient).checkDeviceStatus(device);
        org.mockito.Mockito.verifyNoMoreInteractions(isapiClient);
    }

    @Test
    void scheduledCameraHealthRecoversWithoutAnAnprEvent() {
        var camera = new DeviceEntity();
        camera.setId(3L);
        camera.setAnpr(true);
        when(deviceRepository.findByEnabledTrue()).thenReturn(List.of(camera));
        when(isapiClient.checkDeviceStatus(camera)).thenReturn(
                new IsapiClient.DeviceStatusCheckResult(false, -1, null),
                new IsapiClient.DeviceStatusCheckResult(true, 200, null));

        poller.poll();
        poller.poll();

        var order = org.mockito.Mockito.inOrder(deviceCursorService);
        order.verify(deviceCursorService).markOffline(3L);
        order.verify(deviceCursorService).markCameraReachable(3L);
        org.mockito.Mockito.verifyNoInteractions(acsIngestService, cursorRepository);
    }

    @Test
    void resolveStartTime_clampsFutureCursorBeforeNow() {
        OffsetDateTime now = OffsetDateTime.parse("2026-09-21T07:10:00+04:00");

        OffsetDateTime start = AcsEventHistoryPoller.resolveStartTime(now.plusMinutes(5), now);

        assertThat(start).isEqualTo(now.minusMinutes(2));
    }

    @Test
    void pollDevice_recordsSuccessfulPollWhenNoEventsExist() throws Exception {
        DeviceEntity device = new DeviceEntity();
        device.setId(1L);

        DeviceCursorEntity cursor = new DeviceCursorEntity();
        cursor.setDeviceId(1L);
        cursor.setLastSerialNo(42L);
        cursor.setLastEventTime(OffsetDateTime.now().minusMinutes(5));

        when(cursorRepository.findById(1L)).thenReturn(Optional.of(cursor));
        when(isapiClient.checkDeviceStatus(device))
                .thenReturn(new IsapiClient.DeviceStatusCheckResult(true, 200, "OK"));
        when(isapiClient.searchAcsEvents(eq(device), any(OffsetDateTime.class), eq(42L), eq(30)))
                .thenReturn(List.of());

        int ingested = poller.pollDevice(device);

        assertThat(ingested).isZero();
        verify(deviceCursorService).markOnline(1L);
        verify(cursorRepository, org.mockito.Mockito.never()).save(any());
    }
    @Test
    void pollDeviceSince_usesRequestedStartAndIgnoresNewerCursorSerial() throws Exception {
        DeviceEntity device = new DeviceEntity();
        device.setId(1L);
        OffsetDateTime requestedStart = OffsetDateTime.now().minusDays(2).withNano(0);
        var cursor = new DeviceCursorEntity();
        cursor.setLastSerialNo(900L);
        cursor.setLastEventTime(requestedStart.plusDays(1));
        when(cursorRepository.findById(1L)).thenReturn(Optional.of(cursor));

        when(isapiClient.checkDeviceStatus(device))
                .thenReturn(new IsapiClient.DeviceStatusCheckResult(true, 200, "OK"));
        int ingested = poller.pollDeviceSince(device, requestedStart);
        assertThat(ingested).isZero();
        verify(isapiClient).searchHistoryWindow(eq(device), eq(requestedStart), any(), eq(30));
        verify(cursorRepository).recordHistoryWindow(eq(1L), eq(requestedStart), any());
    }

    @Test
    void repeatedRequestsAndSchedulerShareOneQueuedReadPerDevice() {
        DeviceEntity device = new DeviceEntity();
        device.setId(1L);
        when(deviceRepository.findByEnabledTrue()).thenReturn(List.of(device));
        poller.pollDeviceInBackground(device);
        poller.pollDeviceInBackground(device);
        poller.poll();
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(historyExecutor).execute(task.capture());
        when(isapiClient.checkDeviceStatus(device))
                .thenReturn(new IsapiClient.DeviceStatusCheckResult(false, 503, "Down"));
        task.getValue().run();
        poller.pollDeviceInBackground(device);
        verify(historyExecutor, org.mockito.Mockito.times(2)).execute(any(Runnable.class));
    }

    @Test
    void busyHistorySplitsAtAdjacentSecondsWithoutLosingWindowEdges() throws Exception {
        var device = new DeviceEntity();
        device.setId(1L);
        var start = OffsetDateTime.now().minusHours(2).withNano(0);
        when(isapiClient.checkDeviceStatus(device)).thenReturn(new IsapiClient.DeviceStatusCheckResult(true, 200, "OK"));
        when(isapiClient.searchHistoryWindow(eq(device), any(), any(), eq(30)))
                .thenThrow(new IsapiClient.HistoryWindowTooLargeException()).thenReturn(List.of());
        assertThat(poller.pollDeviceSince(device, start)).isZero();
        var begins = ArgumentCaptor.forClass(OffsetDateTime.class);
        var ends = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(isapiClient, org.mockito.Mockito.times(3)).searchHistoryWindow(eq(device), begins.capture(), ends.capture(), eq(30));
        assertThat(begins.getAllValues()).containsExactly(start, start, ends.getAllValues().get(1).plusSeconds(1));
        assertThat(ends.getAllValues().get(2)).isEqualTo(ends.getAllValues().get(0));
    }
    @Test
    void scheduledPoll_historyFailure_keepsSuccessfulConnectivityStatus() throws Exception {
        DeviceEntity device = new DeviceEntity();
        device.setId(2L);
        device.setIp("192.168.1.20");

        when(deviceRepository.findByEnabledTrue()).thenReturn(List.of(device));
        when(cursorRepository.findById(2L)).thenReturn(Optional.empty());
        when(isapiClient.checkDeviceStatus(device))
                .thenReturn(new IsapiClient.DeviceStatusCheckResult(true, 200, "OK"));
        when(isapiClient.searchHistoryWindow(eq(device), any(), any(), eq(30)))
                .thenThrow(new IOException("Connection refused"));

        poller.poll();
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(historyExecutor).execute(task.capture());
        task.getValue().run();
        verify(deviceCursorService, org.mockito.Mockito.never()).markOffline(2L);
        verify(deviceCursorService).markOnline(2L);
        verify(cursorRepository, org.mockito.Mockito.never()).recordHistoryWindow(any(), any(), any());
    }

    @Test
    void persistedCoverageSkipsCompletedWeeksAndFetchesNewOrLateEventsAfterRestart() throws Exception {
        var device = new DeviceEntity();
        device.setId(1L);
        var start = OffsetDateTime.now().minusMonths(2).withNano(0);
        var through = OffsetDateTime.now().minusHours(2).withNano(0);
        var cursor = new DeviceCursorEntity();
        cursor.setHistoryStart(start);
        cursor.setHistoryThrough(through);
        when(cursorRepository.findById(1L)).thenReturn(Optional.of(cursor));
        when(isapiClient.checkDeviceStatus(device)).thenReturn(new IsapiClient.DeviceStatusCheckResult(true, 200, "OK"));
        poller.pollDeviceSince(device, start);
        verify(isapiClient).searchHistoryWindow(eq(device), eq(through.minusMinutes(2)), any(), eq(30));
        verify(cursorRepository).recordHistoryWindow(eq(1L), eq(start), any());
    }
}
