package com.hic.repository;

import com.hic.model.FaceData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FaceDataRepository extends JpaRepository<FaceData, Long> {
    @org.springframework.data.jpa.repository.Query(value = """
            SELECT id FROM employees WHERE id = :employeeId AND tenant_id = :tenantId FOR UPDATE
            """, nativeQuery = true)
    Optional<Long> lockEmployee(@org.springframework.data.repository.query.Param("employeeId") Long employeeId,
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId);

    List<FaceData> findByEmployeeId(Long employeeId);
    Optional<FaceData> findTopByEmployeeIdOrderByCreatedAtDesc(Long employeeId);
    Optional<FaceData> findByFaceId(String faceId);
}
