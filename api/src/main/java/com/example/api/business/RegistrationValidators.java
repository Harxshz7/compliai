package com.example.api.business;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Format checks for Indian business registrations.
 * <p>
 * PAN and Udyam numbers have no published checksum, so only their structure is
 * checked. GSTIN ends in a check character over the previous 14 characters using
 * a base-36 alternating multiplier, which is verified here.
 */
public final class RegistrationValidators {

    private static final String BASE36 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private static final Pattern PAN =
            Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]$");

    private static final Pattern GSTIN = Pattern.compile(
            "^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");

    private static final Pattern UDYAM = Pattern.compile(
            "^UDYAM-[A-Z]{2}-[0-9]{2}-[0-9]{7}$");

    private RegistrationValidators() {
    }

    /** Structural check only: PAN has no check digit. */
    public static boolean isValidPan(String pan) {
        return pan != null && PAN.matcher(pan).matches();
    }

    public static boolean isValidUdyam(String udyam) {
        return udyam != null && UDYAM.matcher(udyam).matches();
    }

    /** Structure plus the trailing check character. */
    public static boolean isValidGstin(String gstin) {
        if (gstin == null || !GSTIN.matcher(gstin).matches()) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 14; i++) {
            int code = BASE36.indexOf(gstin.charAt(i));
            if (code < 0) {
                return false;
            }
            int product = code * (i % 2 == 0 ? 1 : 2);
            sum += product / 36 + product % 36;
        }
        char expected = BASE36.charAt((36 - sum % 36) % 36);
        return gstin.charAt(14) == expected;
    }

    /** The PAN embedded in positions 3-12 of a GSTIN. */
    public static String panOf(String gstin) {
        return gstin.substring(2, 12);
    }

    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toUpperCase(Locale.ROOT);
    }
}
