package com.campus.lostfound.service;

import com.campus.lostfound.dto.NotificationResponse;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.exception.UnauthorizedException;
import com.campus.lostfound.model.Notification;
import com.campus.lostfound.model.NotificationType;
import com.campus.lostfound.repository.NotificationRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    public Notification notifyUser(String userId, String message, NotificationType type, String relatedItemId) {
        if (userId == null || userId.isBlank()) {
            return null;
        }
        Notification notification = new Notification(userId, message, type, relatedItemId);
        return notificationRepository.save(notification);
    }

    public List<NotificationResponse> getUserNotifications(String userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(NotificationResponse::fromNotification)
                .toList();
    }

    public List<NotificationResponse> getRecentNotifications(String userId) {
        return notificationRepository.findTop8ByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(NotificationResponse::fromNotification)
                .toList();
    }

    public long getUnreadCount(String userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    public NotificationResponse markAsRead(String notificationId, String userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        if (!notification.getUserId().equals(userId)) {
            throw new UnauthorizedException("You cannot modify another user's notification.");
        }
        notification.setRead(true);
        return NotificationResponse.fromNotification(notificationRepository.save(notification));
    }

    public void markAllAsRead(String userId) {
        List<Notification> unread = notificationRepository.findByUserIdAndReadFalse(userId);
        if (unread.isEmpty()) {
            return;
        }
        unread.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(unread);
    }
}
