package com.campus.lostfound.repository;

import com.campus.lostfound.model.Claim;
import com.campus.lostfound.model.ClaimStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface ClaimRepository extends MongoRepository<Claim, String> {

    List<Claim> findByClaimantIdOrderByCreatedAtDesc(String claimantId);

    List<Claim> findByItemIdOrderByCreatedAtDesc(String itemId);

    boolean existsByItemIdAndClaimantIdAndStatusIn(String itemId, String claimantId, Collection<ClaimStatus> statuses);

    List<Claim> findAllByOrderByCreatedAtDesc();

    List<Claim> findByStatusOrderByCreatedAtDesc(ClaimStatus status);

    long countByStatus(ClaimStatus status);

    long countByClaimantIdAndStatusIn(String claimantId, Collection<ClaimStatus> statuses);
}
