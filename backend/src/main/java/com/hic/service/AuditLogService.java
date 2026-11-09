package com.hic.service;

import com.hic.model.AuditLog;
import com.hic.repository.AuditLogRepository;
import com.hic.util.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public void authentication(com.hic.model.User user, String action) {
        try {
            AuditLog entry = new AuditLog();
            entry.setTenantId(user.getTenantId());
            entry.setUserId(user.getId());
            entry.setUsername(user.getUsername());
            entry.setAction(action);
            entry.setEntityType("User");
            entry.setEntityId(String.valueOf(user.getId()));
            entry.setDetails("Hesab təhlükəsizliyi əməliyyatı");
            auditLogRepository.save(entry);
        } catch (Exception e) {
            log.warn("Authentication audit could not be saved");
        }
    }

    public void log(String action, String entityType, String entityId, String details, String ipAddress) {
        try {
            AuditLog auditLog = new AuditLog();
            auditLog.setTenantId(TenantContext.getTenantId());
            auditLog.setUserId(TenantContext.getUserId());
            auditLog.setUsername(TenantContext.getUsername());
            auditLog.setAction(action);
            auditLog.setEntityType(entityType);
            auditLog.setEntityId(entityId);
            auditLog.setDetails(details);
            auditLog.setIpAddress(ipAddress);
            auditLogRepository.save(auditLog);
        } catch (Exception e) {
            log.warn("Failed to save audit log: {}", e.getMessage());
        }
    }

    public void log(String action, String entityType, String entityId, String details) {
        log(action, entityType, entityId, details, null);
    }
}
