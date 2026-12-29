package com.abv.hrerpisapi.scheduler;

import com.abv.hrerpisapi.dao.entity.DeviceCursorEntity;
import com.abv.hrerpisapi.dao.entity.DeviceEntity;
import com.abv.hrerpisapi.dao.repository.DeviceCursorRepository;
import com.abv.hrerpisapi.dao.repository.DeviceRepository;
import com.abv.hrerpisapi.device.client.IsapiClient;
import com.abv.hrerpisapi.device.model.ParsedAcsEvent;
import com.abv.hrerpisapi.service.AcsIngestService;
import com.abv.hrerpisapi.service.DeviceCursorService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * Runs every minute and fills any events that were missed while the
 * alertStream was disconnected, by querying the device history API.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AcsEventHistoryPoller {

    private static final int MAX_RESULTS = 30;
    /** Small backward overlap to tolerate clock skew / edge races */
    private static final int OVERLAP_MINUTES = 2;

    @Value("${acs.history.unsupported.cooldown-minutes:60}")
    private long unsupportedCooldownMinutes;

    @Value("${attendance.import.history-start-date:2026-10-01}")
    private LocalDate historyStartDate;

    private final DeviceRepository deviceRepository;
    private final DeviceCursorRepository cursorRepository;
    private final IsapiClient isapiClient;
    private final AcsIngestService acsIngestService;
    private final DeviceCursorService deviceCursorService;

    private final Map<Long, OffsetDateTime> historyPollingDisabledUntil = new ConcurrentHashMap<>();
    private final ThreadPoolTaskExecutor historyExecutor;
    private final Map<Long, Semaphore> devicePollLocks = new ConcurrentHashMap<>();

    @Scheduled(fixedDelay = 60_000)
    public void poll() {
        for (DeviceEntity device : deviceRepository.findByEnabledTrue()) {
            if (device.isAnpr() || isHistoryPollingDisabled(device.getId())) checkConnectivity(device);
            else pollDeviceInBackground(device);
        }
    }

    public void pollDeviceInBackground(DeviceEntity device) {
        Semaphore lock = lockFor(device);
        if (!lock.tryAcquire()) return;
        try {
            historyExecutor.execute(() -> {
                try {
                    var start = historyStartDate.atStartOfDay(ZoneId.of("Asia/Baku")).toOffsetDateTime();
                    pollDeviceLocked(device, start);
                } catch (IsapiClient.AcsEventHistoryNotSupportedException ex) {
                    disableHistoryPolling(device);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (Exception ex) {
                    logPollFailure(device, ex);
                } finally {
                    lock.release();
                }
            });
        } catch (RuntimeException ex) {
            lock.release();
            throw ex;
        }
    }

    public int pollDevice(DeviceEntity device) throws IOException, InterruptedException {
        return pollDeviceSince(device, null);
    }

    public int pollDeviceSince(DeviceEntity device, OffsetDateTime start) throws IOException, InterruptedException {
        Semaphore lock = lockFor(device);
        lock.acquire();
        try {
            return pollDeviceLocked(device, start);
        } finally {
            lock.release();
        }
    }

    private Semaphore lockFor(DeviceEntity device) {
        return devicePollLocks.computeIfAbsent(device.getId(), ignored -> new Semaphore(1, true));
    }

    private boolean checkConnectivity(DeviceEntity device) {
        var status = isapiClient.checkDeviceStatus(device);
        if (status.online() && device.isAnpr()) deviceCursorService.markCameraReachable(device.getId());
        else if (status.online()) deviceCursorService.markOnline(device.getId());
        else deviceCursorService.markOffline(device.getId());
        return status.online();
    }

    private int pollDeviceLocked(DeviceEntity device, OffsetDateTime start) throws IOException, InterruptedException {
        if (!checkConnectivity(device)) throw new IOException("Device is offline");
        if (device.isAnpr()) return 0;
        var end = OffsetDateTime.now().withNano(0);
        DeviceCursorEntity cursor = cursorRepository.findById(device.getId()).orElse(null);
        if (start != null) {
            int processed = 0;
            var coverageStart = start.withNano(0);
            var from = coverageStart;
            if (cursor != null && cursor.getHistoryStart() != null && cursor.getHistoryThrough() != null
                    && !coverageStart.isBefore(cursor.getHistoryStart())
                    && !coverageStart.isAfter(cursor.getHistoryThrough())) {
                coverageStart = cursor.getHistoryStart();
                var overlap = cursor.getHistoryThrough().minusMinutes(OVERLAP_MINUTES);
                if (overlap.isAfter(from)) from = overlap;
            }
            // Advance only after every page and raw event in the window has committed.
            while (!from.isAfter(end)) {
                var through = from.plusDays(7).minusSeconds(1);
                if (through.isAfter(end)) through = end;
                processed += ingestWindow(device, from, through);
                cursorRepository.recordHistoryWindow(device.getId(), coverageStart, through);
                from = through.plusSeconds(1);
            }
            return processed;
        }
        var from = resolveStartTime(cursor == null ? null : cursor.getLastEventTime(), end);
        long serial = cursor == null || cursor.getLastSerialNo() == null ? 0 : cursor.getLastSerialNo();
        try {
            return ingestEvents(device, isapiClient.searchAcsEvents(device, from, serial, MAX_RESULTS));
        } catch (IsapiClient.HistoryWindowTooLargeException ex) {
            return ingestWindow(device, from.withNano(0), end);
        }
    }

    private int ingestWindow(DeviceEntity device, OffsetDateTime start, OffsetDateTime end)
            throws IOException, InterruptedException {
        try {
            return ingestEvents(device, isapiClient.searchHistoryWindow(device, start, end, MAX_RESULTS));
        } catch (IsapiClient.HistoryWindowTooLargeException ex) {
            long seconds = java.time.Duration.between(start, end).getSeconds();
            if (seconds == 0) throw new IOException("A single second of history exceeds the device page limit", ex);
            var middle = start.plusSeconds(seconds / 2);
            return ingestWindow(device, start, middle) + ingestWindow(device, middle.plusSeconds(1), end);
        }
    }

    private int ingestEvents(DeviceEntity device, List<ParsedAcsEvent> events) {
        for (var event : events) acsIngestService.ingest(device, event);
        return events.size();
    }
    static OffsetDateTime resolveStartTime(OffsetDateTime lastEventTime, OffsetDateTime now) {
        OffsetDateTime candidate = lastEventTime != null
                ? lastEventTime.minusMinutes(OVERLAP_MINUTES)
                : now.minusHours(1);

        if (!candidate.isBefore(now)) {
            return now.minusMinutes(OVERLAP_MINUTES);
        }
        return candidate;
    }

    private void logPollFailure(DeviceEntity device, Exception exception) {
        log.warn("HistoryPoller failed for device {} ({}): {}",
                device.getId(), device.getIp(), exception.getMessage());
        log.debug("HistoryPoller exception for device {}", device.getId(), exception);
    }

    private boolean isHistoryPollingDisabled(Long deviceId) {
        OffsetDateTime disabledUntil = historyPollingDisabledUntil.get(deviceId);
        if (disabledUntil == null) {
            return false;
        }
        if (disabledUntil.isAfter(OffsetDateTime.now())) {
            return true;
        }
        historyPollingDisabledUntil.remove(deviceId, disabledUntil);
        return false;
    }

    private void disableHistoryPolling(DeviceEntity device) {
        OffsetDateTime disabledUntil = OffsetDateTime.now()
                .plusMinutes(Math.max(1L, unsupportedCooldownMinutes));

        historyPollingDisabledUntil.put(device.getId(), disabledUntil);

        log.info("HistoryPoller: disabling history polling for device {} ({}) until {} " +
                        "because /ISAPI/AccessControl/AcsEvent is not supported",
                device.getId(), device.getIp(), disabledUntil);
    }

    @PostConstruct
    void init() {
        log.info("HistoryPoller bean initialized");
    }
}
