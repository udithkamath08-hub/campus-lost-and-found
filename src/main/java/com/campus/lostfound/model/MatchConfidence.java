package com.campus.lostfound.model;

public enum MatchConfidence {
    HIGH("High-Confidence Potential Match"),
    MEDIUM("Medium-Confidence Potential Match"),
    LOW("Low-Confidence Match");

    private final String displayName;

    MatchConfidence(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static MatchConfidence fromScore(int score) {
        if (score >= 75) {
            return HIGH;
        } else if (score >= 50) {
            return MEDIUM;
        }
        return LOW;
    }
}
