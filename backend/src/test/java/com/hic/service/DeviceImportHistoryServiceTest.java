package com.hic.service;

import com.hic.dto.DeviceEmployeeImportDTO;
import com.hic.dto.DeviceSyncDTO;
import com.hic.dto.DoorAttendanceSyncResultDTO;
import com.hic.model.DeviceConfig;
import com.hic.repository.AuditLogRepository;
import com.hic.repository.DeviceConfigRepository;
import com.hic.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DeviceImportHistoryServiceTest {
    @AfterEach void clearTenant() { TenantContext.clear(); }

    @Test void onlyCompletedOwnedDeviceIsProjectedAndMoveKeepsItsRoleBoundary() {
        TenantContext.setTenantId(2L);
        var devices = mock(DeviceConfigRepository.class);
        var audit = mock(AuditLogRepository.class);
        var bridge = mock(DeviceSyncService.class);
        var attendance = mock(DoorAttendanceSyncService.class);
        var service = new DeviceImportHistoryService(devices, audit, bridge, attendance);
        var start = com.hic.util.AppTimeZone.today().minusDays(15);
        ReflectionTestUtils.setField(service, "historyStart", start);
        var result = new DeviceEmployeeImportDTO.ImportResult();
        result.setBranchId(6L);
        for (long id = 1; id <= 3; id++) {
            var scan = new DeviceEmployeeImportDTO.DeviceScanStatus();
            scan.setSuccess(true);
            scan.setDeviceConfigId(id);
            scan.setDeviceName("Test " + id);
            result.getDeviceStatuses().add(scan);
            if (id == 3) continue; // Foreign/missing when checked again.
            var device = new DeviceConfig();
            device.setDeviceId(String.valueOf(200 + id));
            device.setDoorRole("BOTH");
            device.setAttendanceRoleSince(start.plusDays(3).atStartOfDay());
            device.setBranchId(6L);
            when(devices.findByTenantIdAndId(2L, id)).thenReturn(Optional.of(device));
        }
        result.getMatchedEmployeesByDevice().put(1L, Map.of("001", 27L));
        when(audit.hasPriorDeviceAssignment(2L, "1")).thenReturn(true);
        when(bridge.syncDeviceNow(201L, start.atStartOfDay())).thenReturn(new DeviceSyncDTO.SyncResultDTO(true, "", 12));
        when(bridge.syncDeviceNow(202L, start.atStartOfDay())).thenThrow(new IllegalStateException());
        when(attendance.syncImportedDevices(any(), any(), anyMap())).thenReturn(
                new DoorAttendanceSyncResultDTO(0,0,0,0,0,0,List.of()));
        service.restore(result);
        var expected = new DeviceImportHistoryService.ImportedDevice(201L, 6L, "BOTH",
                start.plusDays(3).atStartOfDay(), false, Map.of("001",27L));
        for (int week = 0; week < 2; week++) {
            verify(attendance).syncImportedDevices(eq(start.plusWeeks(week).atStartOfDay()),
                    eq(start.plusWeeks(week + 1).atStartOfDay().minusNanos(1_000)), eq(Map.of(1L, expected)));
        }
        verify(attendance).syncImportedDevices(eq(start.plusWeeks(2).atStartOfDay()), any(), eq(Map.of(1L, expected)));
        assertThat(result.getHistoryWarnings()).hasSize(2);
        assertThat(result.getHistoryDevicesSynced()).isOne();
    }
}
