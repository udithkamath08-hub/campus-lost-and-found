package com.campus.lostfound.repository;

import com.campus.lostfound.model.EmailNotification;
import com.campus.lostfound.model.EmailStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface EmailNotificationRepository extends MongoRepository<EmailNotification, String> {

    Optional<EmailNotification> findByMatchId(String matchId);

    boolean existsByMatchId(String matchId);

    List<EmailNotification> findAllByOrderByCreatedAtDesc();

    List<EmailNotification> findByStatusOrderByCreatedAtDesc(EmailStatus status);

    long countByStatus(EmailStatus status);
}

