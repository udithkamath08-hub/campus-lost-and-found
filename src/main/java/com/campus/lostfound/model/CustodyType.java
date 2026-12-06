package com.campus.lostfound.model;

public enum CustodyType {
    HELD_BY_FINDER("Held by Finder"),
    CAMPUS_SECURITY("Deposited with Campus Security");

    private final String displayName;

    CustodyType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
