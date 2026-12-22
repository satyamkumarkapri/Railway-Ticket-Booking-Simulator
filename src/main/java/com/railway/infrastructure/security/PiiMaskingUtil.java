package com.railway.infrastructure.security;

import org.springframework.stereotype.Component;

/**
 * Masks PII and payment descriptors so sensitive data is never emitted in logs, reports, or errors.
 */
@Component
public class PiiMaskingUtil {

    public String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return "**********";
        }
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() < 4) {
            return "****";
        }
        return "*".repeat(digits.length() - 4) + digits.substring(digits.length() - 4);
    }

    public String maskName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "***";
        }
        String trimmed = fullName.trim();
        if (trimmed.length() <= 2) {
            return trimmed.charAt(0) + "*";
        }
        return trimmed.charAt(0) + "*".repeat(Math.min(6, trimmed.length() - 2)) + trimmed.charAt(trimmed.length() - 1);
    }
}
