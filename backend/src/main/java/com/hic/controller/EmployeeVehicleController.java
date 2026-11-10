package com.hic.controller;

import com.hic.dto.ApiResponse;
import com.hic.exception.BadRequestException;
import com.hic.service.EmployeeVehicleService;
import com.hic.util.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/employees/{employeeId}/vehicles")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HEAD_OFFICE_HR')")
public class EmployeeVehicleController {
    private final EmployeeVehicleService vehicles;

    public record VehicleRequest(String plate, LocalDate effectiveFrom) {}

    @GetMapping
    public ApiResponse<List<EmployeeVehicleService.Vehicle>> list(@PathVariable long employeeId) {
        return ApiResponse.success(vehicles.list(tenant(), employeeId));
    }

    @PostMapping
    public ApiResponse<EmployeeVehicleService.Vehicle> add(@PathVariable long employeeId, @RequestBody VehicleRequest request) {
        return ApiResponse.success(vehicles.add(tenant(), employeeId, request.plate(), request.effectiveFrom()));
    }

    @DeleteMapping("/{vehicleId}")
    public ApiResponse<Void> retire(@PathVariable long employeeId, @PathVariable long vehicleId) {
        vehicles.retire(tenant(), employeeId, vehicleId);
        return ApiResponse.success(null);
    }

    private long tenant() {
        Long tenant = TenantContext.getTenantId();
        if (tenant == null) throw new BadRequestException("Şirkət məlumatı tələb olunur.");
        return tenant;
    }
}
