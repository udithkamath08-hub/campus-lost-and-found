package com.campus.lostfound.service;

import com.campus.lostfound.model.AuditLog;
import com.campus.lostfound.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void record(String eventType, String actorUserId, String actorEmail, String targetId, String details, boolean failure) {
        AuditLog logEntry = new AuditLog(eventType, actorUserId, actorEmail, targetId, details, failure);
        auditLogRepository.save(logEntry);
    }

    public List<AuditLog> getRecentAuditLogs() {
        return auditLogRepository.findTop50ByOrderByCreatedAtDesc();
    }

    public List<AuditLog> getRecentFailedVerifications() {
        return auditLogRepository.findTop50ByFailureEventTrueOrderByCreatedAtDesc();
    }
}
