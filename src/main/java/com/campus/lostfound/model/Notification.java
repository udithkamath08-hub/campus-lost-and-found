package com.campus.lostfound.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "notifications")
@CompoundIndex(name = "user_read_idx", def = "{'userId': 1, 'read': 1}")
public class Notification {

    @Id
    private String id;

    @NotBlank
    private String userId;

    @NotBlank
    private String message;

    @NotNull
    private NotificationType notificationType;

    private String relatedItemId;

    private String matchId;

    private String itemTitle;

    private String foundLocation;

    private String matchConfidence;

    private List<NotificationChannel> channels = new ArrayList<>(List.of(NotificationChannel.IN_APP));

    private NotificationLifecycleStatus lifecycleStatus = NotificationLifecycleStatus.NEW_MATCH;

    private boolean read = false;

    @CreatedDate
    private Instant createdAt;

    public Notification() {
    }

    public Notification(String userId, String message, NotificationType notificationType, String relatedItemId) {
        this.userId = userId;
        this.message = message;
        this.notificationType = notificationType;
        this.relatedItemId = relatedItemId;
        this.read = false;
        this.lifecycleStatus = resolveDefaultLifecycle(notificationType);
    }

    private static NotificationLifecycleStatus resolveDefaultLifecycle(NotificationType type) {
        if (type == null) {
            return NotificationLifecycleStatus.VIEWED;
        }
        return switch (type) {
            case MATCH_FOUND -> NotificationLifecycleStatus.NEW_MATCH;
            case CLAIM_SUBMITTED -> NotificationLifecycleStatus.CLAIM_SUBMITTED;
            case CLAIM_STATUS_CHANGED -> NotificationLifecycleStatus.UNDER_VERIFICATION;
            case CLAIM_APPROVED -> NotificationLifecycleStatus.APPROVED;
            case CLAIM_REJECTED -> NotificationLifecycleStatus.REJECTED;
            case ITEM_RETURNED -> NotificationLifecycleStatus.ITEM_RETURNED;
            case REPORT_UPDATED -> NotificationLifecycleStatus.VIEWED;
        };
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public NotificationType getNotificationType() {
        return notificationType;
    }

    public void setNotificationType(NotificationType notificationType) {
        this.notificationType = notificationType;
    }

    public String getRelatedItemId() {
        return relatedItemId;
    }

    public void setRelatedItemId(String relatedItemId) {
        this.relatedItemId = relatedItemId;
    }

    public String getMatchId() {
        return matchId;
    }

    public void setMatchId(String matchId) {
        this.matchId = matchId;
    }

    public String getItemTitle() {
        return itemTitle;
    }

    public void setItemTitle(String itemTitle) {
        this.itemTitle = itemTitle;
    }

    public String getFoundLocation() {
        return foundLocation;
    }

    public void setFoundLocation(String foundLocation) {
        this.foundLocation = foundLocation;
    }

    public String getMatchConfidence() {
        return matchConfidence;
    }

    public void setMatchConfidence(String matchConfidence) {
        this.matchConfidence = matchConfidence;
    }

    public List<NotificationChannel> getChannels() {
        return channels;
    }

    public void setChannels(List<NotificationChannel> channels) {
        this.channels = channels;
    }

    public NotificationLifecycleStatus getLifecycleStatus() {
        return lifecycleStatus;
    }

    public void setLifecycleStatus(NotificationLifecycleStatus lifecycleStatus) {
        this.lifecycleStatus = lifecycleStatus;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
