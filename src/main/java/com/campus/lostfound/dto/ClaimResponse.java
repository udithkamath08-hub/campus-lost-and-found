package com.campus.lostfound.dto;

import com.campus.lostfound.model.Claim;
import com.campus.lostfound.model.ClaimStatus;
import com.campus.lostfound.model.Item;

import java.time.Instant;

public class ClaimResponse {

    private String id;
    private String itemId;
    private String itemReportCode;
    private String itemTitle;
    private String itemLocation;
    private String itemImageUrl;
    private String claimantId;
    private String claimantName;
    private String proofDescription;
    private String privateIdentifyingDetails;
    private String evidenceUrl;
    private ClaimStatus status;
    private String adminRemarks;
    private String reviewedBy;
    private Instant createdAt;
    private Instant updatedAt;

    public static ClaimResponse fromClaim(Claim claim, Item item) {
        ClaimResponse res = new ClaimResponse();
        res.setId(claim.getId());
        res.setItemId(claim.getItemId());
        res.setClaimantId(claim.getClaimantId());
        res.setClaimantName(claim.getClaimantName());
        res.setProofDescription(claim.getProofDescription());
        res.setPrivateIdentifyingDetails(claim.getPrivateIdentifyingDetails());
        res.setEvidenceUrl(claim.getEvidencePath() != null && !claim.getEvidencePath().isBlank()
                ? "/uploads/files/" + claim.getEvidencePath()
                : null);
        res.setStatus(claim.getStatus());
        res.setAdminRemarks(claim.getAdminRemarks());
        res.setReviewedBy(claim.getReviewedBy());
        res.setCreatedAt(claim.getCreatedAt());
        res.setUpdatedAt(claim.getUpdatedAt());
        if (item != null) {
            res.setItemReportCode(item.getReportCode());
            res.setItemTitle(item.getTitle());
            res.setItemLocation(item.getLocation());
            res.setItemImageUrl(item.getImagePath() != null && !item.getImagePath().isBlank()
                    ? "/uploads/files/" + item.getImagePath()
                    : null);
        }
        return res;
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

    public String getItemReportCode() {
        return itemReportCode;
    }

    public void setItemReportCode(String itemReportCode) {
        this.itemReportCode = itemReportCode;
    }

    public String getItemTitle() {
        return itemTitle;
    }

    public void setItemTitle(String itemTitle) {
        this.itemTitle = itemTitle;
    }

    public String getItemLocation() {
        return itemLocation;
    }

    public void setItemLocation(String itemLocation) {
        this.itemLocation = itemLocation;
    }

    public String getItemImageUrl() {
        return itemImageUrl;
    }

    public void setItemImageUrl(String itemImageUrl) {
        this.itemImageUrl = itemImageUrl;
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

    public String getEvidenceUrl() {
        return evidenceUrl;
    }

    public void setEvidenceUrl(String evidenceUrl) {
        this.evidenceUrl = evidenceUrl;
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
