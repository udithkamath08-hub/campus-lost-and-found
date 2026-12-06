package com.campus.lostfound.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "claims")
public class Claim {

    @Id
    private String id;

    @Indexed
    @NotBlank(message = "Item ID is required")
    private String itemId;

    @Indexed
    @NotBlank(message = "Claimant ID is required")
    private String claimantId;

    private String claimantName;

    @NotBlank(message = "Ownership proof description is required")
    @Size(min = 10, max = 2000, message = "Proof description must be between 10 and 2000 characters")
    private String proofDescription;

    /**
     * Private identifying details provided by the claimant to verify ownership.
     * Restricted to claimant and administrators.
     */
    private String privateIdentifyingDetails;

    private String evidencePath;

    @Indexed
    @NotNull
    private ClaimStatus status = ClaimStatus.PENDING;

    private String adminRemarks;

    private String reviewedBy;

    private String handoverOtpHash;

    private Instant handoverOtpExpiresAt;

    private int handoverOtpAttempts = 0;

    private boolean handoverVerified = false;

    private String handoverVerifiedBy;

    private Instant handoverVerifiedAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public Claim() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getItemId() {
        return itemId;
    }

    public void setItemId(String itemId) {
        this.itemId = itemId;
    }

    public String getClaimantId() {
        return claimantId;
    }

    public void setClaimantId(String claimantId) {
        this.claimantId = claimantId;
    }

    public String getClaimantName() {
        return claimantName;
    }

    public void setClaimantName(String claimantName) {
        this.claimantName = claimantName;
    }

    public String getProofDescription() {
        return proofDescription;
    }

    public void setProofDescription(String proofDescription) {
        this.proofDescription = proofDescription;
    }

    public String getPrivateIdentifyingDetails() {
        return privateIdentifyingDetails;
    }

    public void setPrivateIdentifyingDetails(String privateIdentifyingDetails) {
        this.privateIdentifyingDetails = privateIdentifyingDetails;
    }

    public String getEvidencePath() {
        return evidencePath;
    }

    public void setEvidencePath(String evidencePath) {
        this.evidencePath = evidencePath;
    }

    public ClaimStatus getStatus() {
        return status;
    }

    public void setStatus(ClaimStatus status) {
        this.status = status;
    }

    public String getAdminRemarks() {
        return adminRemarks;
    }

    public void setAdminRemarks(String adminRemarks) {
        this.adminRemarks = adminRemarks;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public void setReviewedBy(String reviewedBy) {
        this.reviewedBy = reviewedBy;
    }

    public String getHandoverOtpHash() {
        return handoverOtpHash;
    }

    public void setHandoverOtpHash(String handoverOtpHash) {
        this.handoverOtpHash = handoverOtpHash;
    }

    public Instant getHandoverOtpExpiresAt() {
        return handoverOtpExpiresAt;
    }

    public void setHandoverOtpExpiresAt(Instant handoverOtpExpiresAt) {
        this.handoverOtpExpiresAt = handoverOtpExpiresAt;
    }

    public int getHandoverOtpAttempts() {
        return handoverOtpAttempts;
    }

    public void setHandoverOtpAttempts(int handoverOtpAttempts) {
        this.handoverOtpAttempts = handoverOtpAttempts;
    }

    public boolean isHandoverVerified() {
        return handoverVerified;
    }

    public void setHandoverVerified(boolean handoverVerified) {
        this.handoverVerified = handoverVerified;
    }

    public String getHandoverVerifiedBy() {
        return handoverVerifiedBy;
    }

    public void setHandoverVerifiedBy(String handoverVerifiedBy) {
        this.handoverVerifiedBy = handoverVerifiedBy;
    }

    public Instant getHandoverVerifiedAt() {
        return handoverVerifiedAt;
    }

    public void setHandoverVerifiedAt(Instant handoverVerifiedAt) {
        this.handoverVerifiedAt = handoverVerifiedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
