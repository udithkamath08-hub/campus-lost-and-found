package com.campus.lostfound.model;

public enum AccountApprovalStatus {
    PENDING_EMAIL_OTP("Pending Email OTP"),
    PENDING_ADMIN_APPROVAL("Pending Admin Verification"),
    APPROVED("Approved & Verified"),
    REJECTED("Rejected");

    private final String displayName;

    AccountApprovalStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
