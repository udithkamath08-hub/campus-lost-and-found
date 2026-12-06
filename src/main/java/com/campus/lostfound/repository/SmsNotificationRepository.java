package com.campus.lostfound.repository;

import com.campus.lostfound.model.SmsNotification;
import com.campus.lostfound.model.SmsStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface SmsNotificationRepository extends MongoRepository<SmsNotification, String> {

    Optional<SmsNotification> findByMatchId(String matchId);

    boolean existsByMatchId(String matchId);

    List<SmsNotification> findAllByOrderByCreatedAtDesc();

    List<SmsNotification> findByStatusOrderByCreatedAtDesc(SmsStatus status);

    long countByStatus(SmsStatus status);
}
