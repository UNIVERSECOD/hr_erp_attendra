package com.hic.repository;

import com.hic.model.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<AuditLog> {
    /** A moved terminal's earlier punches belong to its former area/role. */
    @org.springframework.data.jpa.repository.Query(value = """
            SELECT EXISTS (SELECT 1 FROM audit_logs a
              CROSS JOIN LATERAL jsonb_array_elements(CAST(a.details AS jsonb)->'changes') change
              WHERE a.tenant_id = :tenantId AND a.entity_type = 'DeviceConfig'
                AND a.entity_id = :deviceId AND a.action = 'UPDATE'
                AND change->>'field' IN ('branchId', 'doorRole') AND change->>'before' IS NOT NULL)
            """, nativeQuery = true)
    boolean hasPriorDeviceAssignment(@org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("deviceId") String deviceId);
    Page<AuditLog> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    Page<AuditLog> findByTenantIdAndUsernameOrderByCreatedAtDesc(Long tenantId, String username, Pageable pageable);
}
