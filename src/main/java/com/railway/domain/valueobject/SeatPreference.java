package com.railway.domain.valueobject;

import com.railway.domain.enums.SeatType;

import java.util.Optional;

/**
 * Immutable Value Object capturing optional passenger seat allocation preferences.
 */
public record SeatPreference(SeatType preferredSeatType, String preferredCoach) {

    public SeatPreference {
        if (preferredCoach != null) {
            preferredCoach = preferredCoach.isBlank() ? null : preferredCoach.trim().toUpperCase();
        }
    }

    public static SeatPreference any() {
        return new SeatPreference(null, null);
    }

    public static SeatPreference ofSeatType(SeatType seatType) {
        return new SeatPreference(seatType, null);
    }

    public static SeatPreference ofCoach(String coachNumber) {
        return new SeatPreference(null, coachNumber);
    }

    public static SeatPreference of(SeatType seatType, String coachNumber) {
        return new SeatPreference(seatType, coachNumber);
    }

    public Optional<SeatType> getPreferredSeatType() {
        return Optional.ofNullable(preferredSeatType);
    }

    public Optional<String> getPreferredCoach() {
        return Optional.ofNullable(preferredCoach);
    }

    public boolean hasPreferences() {
        return preferredSeatType != null || preferredCoach != null;
    }
}
