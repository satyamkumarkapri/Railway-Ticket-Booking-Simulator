package com.railway.validation;

import java.util.regex.Pattern;

/**
 * Centralized validation helpers for railway domain rules.
 */
public final class Validators {

    public static final int MIN_PASSENGER_AGE = 1;
    public static final int MAX_PASSENGER_AGE = 120;
    public static final int MIN_NAME_LENGTH = 2;
    public static final int MAX_NAME_LENGTH = 80;

    private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z\\s.'-]*$");
    private static final Pattern TRAIN_NUMBER_PATTERN = Pattern.compile("^\\d{4,6}$");
    private static final Pattern PNR_PATTERN = Pattern.compile("^[A-Z0-9]{10}$");
    private static final Pattern STATION_CODE_PATTERN = Pattern.compile("^[A-Z]{2,5}$");
    private static final Pattern INDIAN_MOBILE_PATTERN = Pattern.compile("^(?:\\+91[-\\s]?)?[6-9]\\d{9}$");

    private Validators() {
        // Utility class
    }

    public static boolean isValidName(String name) {
        if (name == null) {
            return false;
        }
        String trimmed = name.trim();
        return trimmed.length() >= MIN_NAME_LENGTH
                && trimmed.length() <= MAX_NAME_LENGTH
                && NAME_PATTERN.matcher(trimmed).matches();
    }

    public static boolean isValidAge(int age) {
        return age >= MIN_PASSENGER_AGE && age <= MAX_PASSENGER_AGE;
    }

    public static boolean isValidTrainNumber(String trainNumber) {
        return trainNumber != null && TRAIN_NUMBER_PATTERN.matcher(trainNumber.trim()).matches();
    }

    public static boolean isValidPnr(String pnr) {
        return pnr != null && PNR_PATTERN.matcher(pnr.trim().toUpperCase()).matches();
    }

    public static boolean isValidStationCode(String code) {
        return code != null && STATION_CODE_PATTERN.matcher(code.trim().toUpperCase()).matches();
    }

    public static boolean isValidContactNumber(String rawNumber) {
        return rawNumber != null && INDIAN_MOBILE_PATTERN.matcher(rawNumber.trim()).matches();
    }

    /**
     * Normalizes a valid Indian mobile number to its 10-digit canonical form.
     */
    public static String normalizeContactNumber(String rawNumber) {
        String digitsOnly = rawNumber.trim().replaceAll("[^0-9]", "");
        if (digitsOnly.length() == 12 && digitsOnly.startsWith("91")) {
            return digitsOnly.substring(2);
        }
        return digitsOnly;
    }
}
