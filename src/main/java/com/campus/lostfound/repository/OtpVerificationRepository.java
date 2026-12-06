package com.campus.lostfound.repository;

import com.campus.lostfound.model.OtpPurpose;
import com.campus.lostfound.model.OtpVerification;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface OtpVerificationRepository extends MongoRepository<OtpVerification, String> {

    Optional<OtpVerification> findTopByUserIdAndPurposeOrderByCreatedAtDesc(String userId, OtpPurpose purpose);

    Optional<OtpVerification> findTopByTargetIgnoreCaseAndPurposeOrderByCreatedAtDesc(String target, OtpPurpose purpose);
}
