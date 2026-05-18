package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.AuditLog;
import com.ecommerceengine.ecommerce_engine.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * خدمة سجل التدقيق (Audit Log).
 * تُسجل جميع الأحداث المهمة في النظام بشكل غير متزامن (Async).
 * جزء أساسي من NFR3 لتتبع ما يحدث خارج المسار الرئيسي.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    @Async
    @Transactional
    public void logEvent(String eventType, String entityType, Long entityId,
                         String action, String details, String performedBy,
                         AuditLog.LogStatus status, String errorMessage) {
        try {
            AuditLog auditLog = new AuditLog();
            auditLog.setEventType(eventType);
            auditLog.setEntityType(entityType);
            auditLog.setEntityId(entityId);
            auditLog.setAction(action);
            auditLog.setDetails(details);
            auditLog.setPerformedBy(performedBy != null ? performedBy : "system");
            auditLog.setStatus(status);
            auditLog.setErrorMessage(errorMessage);

            auditLogRepository.save(auditLog);
            log.debug("[AUDIT] تم تسجيل الحدث: {} | {} | Status: {}", eventType, entityType, status);
        } catch (Exception e) {
            log.error("[AUDIT] فشل تسجيل الحدث: {} | السبب: {}", eventType, e.getMessage());
        }
    }

    @Async
    public void logSuccess(String eventType, String entityType, Long entityId,
                           String action, String details, String performedBy) {
        logEvent(eventType, entityType, entityId, action, details, performedBy,
                AuditLog.LogStatus.SUCCESS, null);
    }

    @Async
    public void logFailure(String eventType, String entityType, Long entityId,
                           String action, String details, String performedBy, String errorMessage) {
        logEvent(eventType, entityType, entityId, action, details, performedBy,
                AuditLog.LogStatus.FAILURE, errorMessage);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> getRecentLogs() {
        return auditLogRepository.findTop50ByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<AuditLog> getLogsByEventType(String eventType) {
        return auditLogRepository.findByEventTypeOrderByCreatedAtDesc(eventType);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> getLogsByEntity(String entityType, Long entityId) {
        return auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc(entityType, entityId);
    }
}
