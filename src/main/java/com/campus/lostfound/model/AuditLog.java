package com.campus.lostfound.model;

import jakarta.validation.constraints.NotBlank;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "audit_logs")
public class AuditLog {

    @Id
    private String id;

    @Indexed
    @NotBlank
    private String eventType; // e.g., REGISTRATION_REJECTED, OTP_FAILED, HANDOVER_OTP_FAILED, CLAIM_APPROVED, HANDOVER_COMPLETED

    private String actorUserId;

    private String actorEmail;

    private String targetId;

    @NotBlank
    private String details;

    private boolean failureEvent = false;

    @CreatedDate
    private Instant createdAt;

    public AuditLog() {
    }

    public AuditLog(String eventType, String actorUserId, String actorEmail, String targetId, String details, boolean failureEvent) {
        this.eventType = eventType;
        this.actorUserId = actorUserId;
        this.actorEmail = actorEmail;
        this.targetId = targetId;
        this.details = details;
        this.failureEvent = failureEvent;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getActorUserId() {
        return actorUserId;
    }

    public void setActorUserId(String actorUserId) {
        this.actorUserId = actorUserId;
    }

    public String getActorEmail() {
        return actorEmail;
    }

    public void setActorEmail(String actorEmail) {
        this.actorEmail = actorEmail;
    }

    public String getTargetId() {
        return targetId;
    }

    public void setTargetId(String targetId) {
        this.targetId = targetId;
    }

    public String getDetails() {
        return details;
    }

    public void setDetails(String details) {
        this.details = details;
    }

    public boolean isFailureEvent() {
        return failureEvent;
    }

    public void setFailureEvent(boolean failureEvent) {
        this.failureEvent = failureEvent;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
