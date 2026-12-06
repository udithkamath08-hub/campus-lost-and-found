package com.campus.lostfound.dto;

import com.campus.lostfound.model.MatchConfidence;
import com.campus.lostfound.model.MatchStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class MatchResponse {

    private String id;
    private String lostItemId;
    private String foundItemId;
    private int matchScore;
    private MatchConfidence confidence;
    private String confidenceLabel;
    private String confidenceBadgeClass;
    private List<String> matchingFactors = new ArrayList<>();
    private MatchStatus status;
    private ItemResponse sourceItem;
    private ItemResponse matchedItem;
    private Instant createdAt;

    public static String resolveConfidenceLabel(int score) {
        return MatchConfidence.fromScore(score).getDisplayName();
    }

    public static String resolveConfidenceBadgeClass(int score) {
        if (score >= 75) {
            return "badge-success";
        } else if (score >= 50) {
            return "badge-warning";
        } else {
            return "badge-muted";
        }
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getLostItemId() {
        return lostItemId;
    }

    public void setLostItemId(String lostItemId) {
        this.lostItemId = lostItemId;
    }

    public String getFoundItemId() {
        return foundItemId;
    }

    public void setFoundItemId(String foundItemId) {
        this.foundItemId = foundItemId;
    }

    public int getMatchScore() {
        return matchScore;
    }

    public void setMatchScore(int matchScore) {
        this.matchScore = matchScore;
        this.confidence = MatchConfidence.fromScore(matchScore);
        this.confidenceLabel = resolveConfidenceLabel(matchScore);
        this.confidenceBadgeClass = resolveConfidenceBadgeClass(matchScore);
    }

    public MatchConfidence getConfidence() {
        return confidence;
    }

    public void setConfidence(MatchConfidence confidence) {
        this.confidence = confidence;
    }

    public String getConfidenceLabel() {
        return confidenceLabel;
    }

    public void setConfidenceLabel(String confidenceLabel) {
        this.confidenceLabel = confidenceLabel;
    }

    public String getConfidenceBadgeClass() {
        return confidenceBadgeClass;
    }

    public void setConfidenceBadgeClass(String confidenceBadgeClass) {
        this.confidenceBadgeClass = confidenceBadgeClass;
    }

    public List<String> getMatchingFactors() {
        return matchingFactors;
    }

    public void setMatchingFactors(List<String> matchingFactors) {
        this.matchingFactors = matchingFactors;
    }

    public MatchStatus getStatus() {
        return status;
    }

    public void setStatus(MatchStatus status) {
        this.status = status;
    }

    public ItemResponse getSourceItem() {
        return sourceItem;
    }

    public void setSourceItem(ItemResponse sourceItem) {
        this.sourceItem = sourceItem;
    }

    public ItemResponse getMatchedItem() {
        return matchedItem;
    }

    public void setMatchedItem(ItemResponse matchedItem) {
        this.matchedItem = matchedItem;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
