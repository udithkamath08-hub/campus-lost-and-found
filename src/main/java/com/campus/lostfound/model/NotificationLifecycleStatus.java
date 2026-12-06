package com.campus.lostfound.model;

public enum NotificationLifecycleStatus {
    NEW_MATCH("New Match"),
    VIEWED("Viewed"),
    CLAIM_SUBMITTED("Claim Submitted"),
    UNDER_VERIFICATION("Under Verification"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    ITEM_RETURNED("Item Returned");

    private final String displayName;

    NotificationLifecycleStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
