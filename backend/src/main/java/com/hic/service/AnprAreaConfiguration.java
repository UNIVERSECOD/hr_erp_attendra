package com.hic.service;

import com.hic.exception.BadRequestException;
import com.hic.model.DeviceConfig;
import com.hic.repository.DeviceConfigRepository;
import com.hic.util.AppTimeZone;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AnprAreaConfiguration {
    private final JdbcTemplate jdbc;
    private final DeviceConfigRepository devices;

    public String validate(Long tenant, Long area, String requestedRole, String endpoint, DeviceConfig existing) {
        String role = requestedRole != null ? requestedRole.strip().toUpperCase(Locale.ROOT)
                : existing != null ? existing.getDoorRole() : null;
        if (tenant == null || area == null || (!"ENTRY".equals(role) && !"EXIT".equals(role))) {
            throw new BadRequestException("ANPR kamera üçün ərazi və Giriş və ya Çıxış rolu seçin.");
        }
        if (existing != null && !Objects.equals(existing.getBranchId(), area)) {
            throw new BadRequestException("ANPR kameranın ərazisini dəyişmək üçün onu yenidən qeydiyyatdan keçirin.");
        }
        jdbc.queryForObject("SELECT id FROM tenants WHERE id = ? FOR NO KEY UPDATE", Long.class, tenant);
        String normalized = com.hic.util.DeviceAddress.normalize(endpoint);
        for (DeviceConfig camera : devices.findByTenantId(tenant)) {
            if (existing != null && Objects.equals(existing.getId(), camera.getId())) continue;
            if (sameEndpoint(camera.getDeviceIp(), normalized)) {
                throw new BadRequestException("Bu kamera ünvanı artıq qeydiyyatdadır.");
            }
            if (camera.isAnpr() && area.equals(camera.getBranchId()) && role.equals(camera.getDoorRole())) {
                throw new BadRequestException("Bu ərazi üçün həmin rolda ANPR kamera artıq mövcuddur.");
            }
        }
        return role;
    }

    private static boolean sameEndpoint(String address, String normalized) {
        try {
            return normalized.equals(com.hic.util.DeviceAddress.normalize(address));
        } catch (IllegalArgumentException invalidLegacyAddress) {
            return false;
        }
    }

    public void activatePair(DeviceConfig camera) {
        long count = devices.findByTenantIdAndBranchId(camera.getTenantId(), camera.getBranchId()).stream()
                .filter(DeviceConfig::isAnpr).count();
        if (count == 2) {
            jdbc.update("""
                    INSERT INTO anpr_attendance_areas (tenant_id, area_id, starts_on)
                    VALUES (?, ?, ?) ON CONFLICT DO NOTHING
                    """, camera.getTenantId(), camera.getBranchId(), AppTimeZone.today().plusDays(1));
        }
    }
}
