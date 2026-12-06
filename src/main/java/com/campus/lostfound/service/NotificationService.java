package com.campus.lostfound.service;

import com.campus.lostfound.dto.NotificationResponse;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.exception.UnauthorizedException;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.Match;
import com.campus.lostfound.model.Notification;
import com.campus.lostfound.model.NotificationChannel;
import com.campus.lostfound.model.NotificationLifecycleStatus;
import com.campus.lostfound.model.NotificationType;
import com.campus.lostfound.repository.NotificationRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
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

    public Notification notifyHighConfidenceMatch(
            Match match,
            Item lostItem,
            Item foundItem,
            boolean emailDispatched,
            boolean smsDispatched) {
        if (match == null || lostItem == null || foundItem == null) {
            return null;
        }
        if (match.getId() != null && !notificationRepository.findByMatchId(match.getId()).isEmpty()) {
            return notificationRepository.findByMatchId(match.getId()).get(0);
        }

        List<NotificationChannel> channels = new ArrayList<>();
        channels.add(NotificationChannel.IN_APP);
        if (emailDispatched) {
            channels.add(NotificationChannel.EMAIL);
        }
        if (smsDispatched) {
            channels.add(NotificationChannel.SMS);
        }

        Notification n = new Notification(
                lostItem.getReportedBy(),
                "High-Confidence Potential Match (" + match.getMatchScore() + "%) found for your lost item \""
                        + lostItem.getTitle() + "\" at " + foundItem.getLocation() + ".",
                NotificationType.MATCH_FOUND,
                foundItem.getId()
        );
        n.setMatchId(match.getId());
        n.setItemTitle(lostItem.getTitle());
        n.setFoundLocation(foundItem.getLocation());
        n.setMatchConfidence("High-Confidence (" + match.getMatchScore() + "%)");
        n.setChannels(channels);
        n.setLifecycleStatus(NotificationLifecycleStatus.NEW_MATCH);
        return notificationRepository.save(n);
    }

    public void updateLifecycleForUserAndItem(String userId, String itemId, NotificationLifecycleStatus status) {
        if (userId == null || itemId == null) {
            return;
        }
        List<Notification> related = notificationRepository.findByUserIdAndRelatedItemId(userId, itemId);
        if (related.isEmpty()) {
            return;
        }
        related.forEach(n -> n.setLifecycleStatus(status));
        notificationRepository.saveAll(related);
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
        if (notification.getLifecycleStatus() == NotificationLifecycleStatus.NEW_MATCH) {
            notification.setLifecycleStatus(NotificationLifecycleStatus.VIEWED);
        }
        return NotificationResponse.fromNotification(notificationRepository.save(notification));
    }

    public void markAllAsRead(String userId) {
        List<Notification> unread = notificationRepository.findByUserIdAndReadFalse(userId);
        if (unread.isEmpty()) {
            return;
        }
        unread.forEach(n -> {
            n.setRead(true);
            if (n.getLifecycleStatus() == NotificationLifecycleStatus.NEW_MATCH) {
                n.setLifecycleStatus(NotificationLifecycleStatus.VIEWED);
            }
        });
        notificationRepository.saveAll(unread);
    }
}
