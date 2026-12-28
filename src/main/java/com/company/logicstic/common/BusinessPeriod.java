package com.company.logicstic.common;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Business days as two instants for a query: {@code start} is included, {@code end} is not. An open end
 * becomes a date far away, so the queries need no separate case for a missing day.
 */
public record BusinessPeriod(OffsetDateTime start, OffsetDateTime end) {

    private static final OffsetDateTime LONG_AGO = OffsetDateTime.of(1, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime FAR_AHEAD = OffsetDateTime.of(9999, 12, 31, 0, 0, 0, 0, ZoneOffset.UTC);

    /** The days {@code from} to {@code to}, both included, in {@code zone}; a null day leaves that end open. */
    public static BusinessPeriod of(LocalDate from, LocalDate to, ZoneId zone) {
        return new BusinessPeriod(
                from == null ? LONG_AGO : from.atStartOfDay(zone).toOffsetDateTime(),
                to == null ? FAR_AHEAD : to.plusDays(1).atStartOfDay(zone).toOffsetDateTime());
    }
}
