package com.campus.lostfound.dto;

import com.campus.lostfound.model.Notification;
import com.campus.lostfound.model.NotificationChannel;
import com.campus.lostfound.model.NotificationLifecycleStatus;
import com.campus.lostfound.model.NotificationType;

import java.time.Instant;
import java.util.List;

public class NotificationResponse {

    private String id;
    private String message;
    private NotificationType notificationType;
    private String relatedItemId;
    private String matchId;
    private String itemTitle;
    private String foundLocation;
    private String matchConfidence;
    private List<NotificationChannel> channels;
    private NotificationLifecycleStatus lifecycleStatus;
    private String lifecycleDisplay;
    private boolean read;
    private Instant createdAt;

    public static NotificationResponse fromNotification(Notification n) {
        NotificationResponse res = new NotificationResponse();
        res.setId(n.getId());
        res.setMessage(n.getMessage());
        res.setNotificationType(n.getNotificationType());
        res.setRelatedItemId(n.getRelatedItemId());
        res.setMatchId(n.getMatchId());
        res.setItemTitle(n.getItemTitle());
        res.setFoundLocation(n.getFoundLocation());
        res.setMatchConfidence(n.getMatchConfidence());
        res.setChannels(n.getChannels());
        res.setLifecycleStatus(n.getLifecycleStatus());
        res.setLifecycleDisplay(n.getLifecycleStatus() != null ? n.getLifecycleStatus().getDisplayName() : "Update");
        res.setRead(n.isRead());
        res.setCreatedAt(n.getCreatedAt());
        return res;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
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

    public String getLifecycleDisplay() {
        return lifecycleDisplay;
    }

    public void setLifecycleDisplay(String lifecycleDisplay) {
        this.lifecycleDisplay = lifecycleDisplay;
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
