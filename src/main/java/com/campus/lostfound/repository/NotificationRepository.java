package com.campus.lostfound.repository;

import com.campus.lostfound.model.Notification;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface NotificationRepository extends MongoRepository<Notification, String> {

    List<Notification> findByUserIdOrderByCreatedAtDesc(String userId);

    List<Notification> findTop8ByUserIdOrderByCreatedAtDesc(String userId);

    long countByUserIdAndReadFalse(String userId);

    List<Notification> findByUserIdAndReadFalse(String userId);

    List<Notification> findByUserIdAndRelatedItemId(String userId, String relatedItemId);

    List<Notification> findByMatchId(String matchId);
}
