package com.company.logicstic.common;

import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Display names built from name parts that may be null or blank. */
public final class PersonNames {

    private PersonNames() {
    }

    /**
     * Joins the non-blank parts with one space, or returns {@code null} when there is none,
     * so a missing part never shows up as the text {@code "null"}.
     */
    public static String fullName(String firstName, String lastName) {
        String joined = Stream.of(firstName, lastName)
                .filter(part -> part != null && !part.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" "));
        return joined.isEmpty() ? null : joined;
    }
}
