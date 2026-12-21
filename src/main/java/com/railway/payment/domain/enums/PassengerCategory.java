package com.railway.payment.domain.enums;

/**
 * Passenger pricing categories affecting fare concession eligibility.
 */
public enum PassengerCategory {
    ADULT("Adult"),
    STUDENT("Student"),
    SENIOR_CITIZEN("Senior Citizen"),
    CHILD("Child"),
    DIVYANG("Divyangjan");

    private final String displayName;

    PassengerCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static PassengerCategory inferFromAge(int age) {
        if (age < 12) {
            return CHILD;
        }
        if (age >= 60) {
            return SENIOR_CITIZEN;
        }
        return ADULT;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
