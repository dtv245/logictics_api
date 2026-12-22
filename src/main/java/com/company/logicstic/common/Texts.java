package com.company.logicstic.common;

/** Text rules shared by services and mappers. */
public final class Texts {
    private static final String HIDDEN = "****";

    private Texts() {}

    /** Hides a personal number except for its last four characters; {@code null} when there is no number. */
    public static String mask(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() <= 4 ? HIDDEN : HIDDEN + value.substring(value.length() - 4);
    }

    /** Trims the text; {@code null} when it is absent or blank. */
    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
