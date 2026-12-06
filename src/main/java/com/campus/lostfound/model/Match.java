package com.campus.lostfound.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "matches")
@CompoundIndex(name = "lost_found_pair_idx", def = "{'lostItemId': 1, 'foundItemId': 1}", unique = true)
public class Match {

    @Id
    private String id;

    @NotBlank
    private String lostItemId;

    @NotBlank
    private String foundItemId;

    private int matchScore;

    private MatchConfidence confidence = MatchConfidence.MEDIUM;

    private List<String> matchingFactors = new ArrayList<>();

    @NotNull
    private MatchStatus status = MatchStatus.SUGGESTED;

    @CreatedDate
    private Instant createdAt;

    public Match() {
    }

    public Match(String lostItemId, String foundItemId, int matchScore, List<String> matchingFactors) {
        this.lostItemId = lostItemId;
        this.foundItemId = foundItemId;
        this.matchScore = matchScore;
        this.confidence = MatchConfidence.fromScore(matchScore);
        this.matchingFactors = matchingFactors != null ? matchingFactors : new ArrayList<>();
        this.status = MatchStatus.SUGGESTED;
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
    }

    public MatchConfidence getConfidence() {
        return confidence;
    }

    public void setConfidence(MatchConfidence confidence) {
        this.confidence = confidence;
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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
