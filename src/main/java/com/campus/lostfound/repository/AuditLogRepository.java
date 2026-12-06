package com.campus.lostfound.repository;

import com.campus.lostfound.model.AuditLog;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AuditLogRepository extends MongoRepository<AuditLog, String> {

    List<AuditLog> findTop50ByOrderByCreatedAtDesc();

    List<AuditLog> findTop50ByFailureEventTrueOrderByCreatedAtDesc();
}
