package com.campus.lostfound.model;

import java.util.Arrays;

public enum ItemCategory {
    ELECTRONICS("Electronics"),
    BAGS("Bags"),
    BOOKS("Books"),
    DOCUMENTS("Documents"),
    ID_CARDS("ID Cards"),
    ACCESSORIES("Accessories"),
    CLOTHING("Clothing"),
    KEYS("Keys"),
    WATER_BOTTLES("Water Bottles"),
    OTHER("Other");

    private final String displayName;

    ItemCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static ItemCategory fromString(String value) {
        if (value == null || value.isBlank()) {
            return OTHER;
        }
        String normalized = value.trim().replace(" ", "_").toUpperCase();
        return Arrays.stream(values())
                .filter(c -> c.name().equals(normalized) || c.displayName.equalsIgnoreCase(value.trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Invalid category: " + value));
    }
}
