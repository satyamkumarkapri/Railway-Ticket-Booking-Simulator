package com.railway.domain.enums;

/**
 * Physical position / berth preference for a railway seat.
 */
public enum SeatType {
    LOWER("Lower Berth", "LB"),
    MIDDLE("Middle Berth", "MB"),
    UPPER("Upper Berth", "UB"),
    SIDE_LOWER("Side Lower", "SLB"),
    SIDE_UPPER("Side Upper", "SUB"),
    WINDOW("Window Seat", "W"),
    AISLE("Aisle Seat", "A");

    private final String displayName;
    private final String shortCode;

    SeatType(String displayName, String shortCode) {
        this.displayName = displayName;
        this.shortCode = shortCode;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getShortCode() {
        return shortCode;
    }
}
