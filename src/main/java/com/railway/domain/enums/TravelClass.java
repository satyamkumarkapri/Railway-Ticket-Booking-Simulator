package com.railway.domain.enums;

/**
 * Supported railway travel classes.
 */
public enum TravelClass {
    FIRST_AC("1A", "First AC"),
    SECOND_AC("2A", "Second AC"),
    THIRD_AC("3A", "Third AC"),
    SLEEPER("SL", "Sleeper"),
    CHAIR_CAR("CC", "AC Chair Car");

    private final String code;
    private final String displayName;

    TravelClass(String code, String displayName) {
        this.code = code;
        this.displayName = displayName;
    }

    public String getCode() {
        return code;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName + " (" + code + ")";
    }
}
