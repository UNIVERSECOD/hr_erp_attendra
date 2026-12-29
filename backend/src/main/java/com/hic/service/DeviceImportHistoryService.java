package com.hic.service;

import com.hic.dto.DeviceEmployeeImportDTO.ImportResult;
import com.hic.repository.AuditLogRepository;
import com.hic.repository.DeviceConfigRepository;
import com.hic.util.AppTimeZone;
import com.hic.util.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@Service
@Slf4j
@RequiredArgsConstructor
public class DeviceImportHistoryService {
    private final DeviceConfigRepository devices;
    private final AuditLogRepository audit;
    private final DeviceSyncService bridge;
    private final DoorAttendanceSyncService attendance;

    @Value("${attendance.import.history-start-date:2026-10-01}")
    private LocalDate historyStart;

    public record ImportedDevice(long bridgeId, Long areaId, String role, LocalDateTime roleSince,
                                 boolean firstCombinedAssignment, Map<String, Long> employees) {}

    /** Called after the employee transaction commits. A history error can be retried independently. */
    public void restore(ImportResult result) {
        Long tenantId = TenantContext.getTenantId();
        if (tenantId == null) throw new IllegalStateException("Şirkət məlumatı tələb olunur.");
        var selected = new LinkedHashMap<Long, ImportedDevice>();
        var start = historyStart.atStartOfDay();
        for (var status : result.getDeviceStatuses()) {
            if (!status.isSuccess()) continue;
            Long id = status.getDeviceConfigId();
            try {
                var device = devices.findByTenantIdAndId(tenantId, id)
                        .filter(d -> Objects.equals(result.getBranchId(), d.getBranchId()))
                        .orElseThrow();
                long bridgeId = Long.parseLong(device.getDeviceId().trim());
                if (bridgeId <= 0) throw new IllegalArgumentException("Invalid bridge ID");
                var response = bridge.syncDeviceNow(bridgeId, start);
                if (response == null || !response.isSuccess()) throw new IllegalStateException("History incomplete");
                result.setHistoryDevicesSynced(result.getHistoryDevicesSynced() + 1);
                boolean firstCombined = "BOTH".equals(device.getDoorRole()) && device.getAttendanceRoleSince() != null
                        && !audit.hasPriorDeviceAssignment(tenantId, id.toString());
                selected.put(id, new ImportedDevice(bridgeId, device.getBranchId(), device.getDoorRole(),
                        device.getAttendanceRoleSince(), firstCombined,
                        result.getMatchedEmployeesByDevice().getOrDefault(id, Map.of())));
            } catch (RuntimeException ex) {
                log.warn("Import history incomplete for deviceConfigId={} ({})", id, ex.getClass().getSimpleName());
                result.getHistoryWarnings().add(status.getDeviceName() + " — keçid tarixçəsi tam alınmadı.");
            }
        }
        if (selected.isEmpty()) return;
        try {
            var end = AppTimeZone.now();
            boolean unmatched = false;
            // Keep each transaction bounded. Later windows can close an earlier overnight entry.
            for (var from = start; !from.isAfter(end); from = from.plusWeeks(1)) {
                var through = from.plusWeeks(1).minusNanos(1_000);
                var summary = attendance.syncImportedDevices(from, through.isBefore(end) ? through : end, selected);
                unmatched |= summary.getSkippedEmployees() > 0;
            }
            if (unmatched) {
                result.getHistoryWarnings().add("Bəzi keçidlər idxal edilmiş əməkdaşla uyğunlaşdırılmadı.");
            }
        } catch (RuntimeException ex) {
            log.warn("Imported attendance projection failed for area={} ({})", result.getBranchId(), ex.getClass().getSimpleName());
            result.getHistoryWarnings().add("Davamiyyət tam hesablanmadı. İdxalı təkrar edə bilərsiniz.");
        }
    }
}
