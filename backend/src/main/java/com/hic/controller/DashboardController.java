package com.hic.controller;

import com.hic.dto.ApiResponse;
import com.hic.dto.DashboardStatsDTO;
// DeviceSyncDTO import removed — no longer needed
import com.hic.model.Employee.EmploymentStatus;
import com.hic.model.LeaveRequest.LeaveStatus;
import com.hic.repository.AttendanceLogRepository;
import com.hic.repository.DeviceConfigRepository;
import com.hic.repository.EmployeeRepository;
import com.hic.repository.LeaveRequestRepository;
import com.hic.service.AttendanceLogSyncService;
// DeviceSyncService removed — device-status now uses DB directly
import com.hic.util.AppTimeZone;
import com.hic.util.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('HEAD_OFFICE_HR','OFFICE_HR','DEPARTMENT_HR')")
public class DashboardController {

    private static final String DEFAULT_LOG_STATUS = "RECORDED";

    private final EmployeeRepository employeeRepository;
    private final com.hic.service.UserScopeService userScopeService;
    private final DeviceConfigRepository deviceConfigRepository;
    private final AttendanceLogRepository attendanceLogRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final AttendanceLogSyncService attendanceLogSyncService;
    private final com.hic.service.DashboardAttendanceService dashboardAttendanceService;

    @GetMapping("/attendance-overview")
    public ResponseEntity<ApiResponse<com.hic.dto.DashboardAttendanceDTO>> getAttendanceOverview() {
        return ResponseEntity.ok(ApiResponse.success(dashboardAttendanceService.today()));
    }


    @GetMapping
    public ResponseEntity<ApiResponse<DashboardStatsDTO>> getStats() {
        Long tenantId = TenantContext.getTenantId();

        Long branchId = userScopeService.resolveBranchScope(null);
        long activeEmployees = employeeRepository.countScopedStatus(tenantId, branchId, EmploymentStatus.ACTIVE);
        long onLeaveEmployees = employeeRepository.countScopedStatus(tenantId, branchId, EmploymentStatus.ON_LEAVE);
        long activeDevices = deviceConfigRepository.countByTenantIdAndStatus(tenantId, "ACTIVE");
        long totalDevices = deviceConfigRepository.countByTenantId(tenantId);
        LocalDateTime todayStart = AppTimeZone.today().atStartOfDay();
        long todayAttendance = attendanceLogRepository.countDistinctEmployeesCheckedIn(
                tenantId, branchId, todayStart, todayStart.plusDays(1));
        long pendingLeaves = leaveRequestRepository.countByTenantIdAndStatus(tenantId, LeaveStatus.PENDING);

        DashboardStatsDTO stats = DashboardStatsDTO.builder()
                .totalEmployees(activeEmployees + onLeaveEmployees)
                .activeEmployees(activeEmployees)
                .onLeaveEmployees(onLeaveEmployees)
                .activeDevices(activeDevices)
                .totalDevices(totalDevices)
                .todayAttendance(todayAttendance)
                .pendingLeaves(pendingLeaves)
                .build();

        return ResponseEntity.ok(ApiResponse.success(stats));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSummary() {
        Long tenantId = TenantContext.getTenantId();

        Long branchId = userScopeService.resolveBranchScope(null);
        long activeEmployees = employeeRepository.countScopedStatus(tenantId, branchId, EmploymentStatus.ACTIVE);
        long onLeaveEmployees = employeeRepository.countScopedStatus(tenantId, branchId, EmploymentStatus.ON_LEAVE);
        long pendingLeaves = leaveRequestRepository.countByTenantIdAndStatus(tenantId, LeaveStatus.PENDING);

        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "totalEmployees", activeEmployees + onLeaveEmployees,
                "activeEmployees", activeEmployees,
                "onLeaveEmployees", onLeaveEmployees,
                "pendingLeaves", pendingLeaves
        )));
    }

    @GetMapping("/device-status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDeviceStatus() {
        Long tenantId = TenantContext.getTenantId();
        // Use DB records so this endpoint works even when ISAPI is unreachable.
        // The explicit connection state gives immediate offline feedback; the
        // timestamp threshold prevents a stale online state from lasting forever.
        java.time.LocalDateTime onlineThreshold = java.time.LocalDateTime.now().minusMinutes(10);

        java.util.List<com.hic.model.DeviceConfig> devices = tenantId != null
                ? deviceConfigRepository.findByTenantId(tenantId)
                : deviceConfigRepository.findAll();

        long totalDevices = devices.size();
        long onlineDevices = devices.stream()
                .filter(d -> !"INACTIVE".equalsIgnoreCase(d.getStatus())
                        && d.isOnline()
                        && d.getLastSyncTime() != null
                        && d.getLastSyncTime().isAfter(onlineThreshold))
                .count();
        long offlineDevices = totalDevices - onlineDevices;

        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "totalDevices", totalDevices,
                "onlineDevices", onlineDevices,
                "offlineDevices", offlineDevices
        )));
    }

    @GetMapping("/access-logs/latest")
    public ResponseEntity<ApiResponse<List<DashboardAccessLogDTO>>> getLatestAccessLogs() {
        List<DashboardAccessLogDTO> latest = attendanceLogSyncService.getAttendanceLogs(null, null, 10).stream()
                .map(log -> new DashboardAccessLogDTO(
                        log.getId(),
                        log.getEmployeeNo(),
                        log.getPunchTime(),
                        log.getDeviceId(),
                        log.getRawEventId(),
                        DEFAULT_LOG_STATUS,
                        log.getFirstName(),
                        log.getLastName(),
                        log.getDeviceName(),
                        log.getDoorRole()
                ))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(latest));
    }

    @GetMapping("/current-time")
    public ResponseEntity<ApiResponse<Map<String, String>>> getCurrentTime() {
        LocalDateTime now = LocalDateTime.now();
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "datetime", now.toString(),
                "formatted", now.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"))
        )));
    }

    public record DashboardAccessLogDTO(
            Long id,
            String employeeNo,
            java.time.OffsetDateTime punchTime,
            Long deviceId,
            Long rawEventId,
            String status,
            String firstName,
            String lastName,
            String deviceName,
            String doorRole
    ) {
    }
}
