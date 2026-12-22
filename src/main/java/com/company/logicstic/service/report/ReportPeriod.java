package com.company.logicstic.service.report;

import com.company.logicstic.dto.report.ReportPeriodDto;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/** Whole days in the company's time zone; data is read from {@code start} up to {@code endExclusive}. */
record ReportPeriod(LocalDate from, LocalDate to, ZoneId zone) {

    ReportPeriod {
        zone = zone == null ? ZoneOffset.UTC : zone;
    }

    OffsetDateTime start() {
        return from.atStartOfDay(zone).toOffsetDateTime();
    }

    OffsetDateTime endExclusive() {
        return to.plusDays(1).atStartOfDay(zone).toOffsetDateTime();
    }

    long days() {
        return ChronoUnit.DAYS.between(from, to) + 1;
    }

    /** The same number of days, right before this period. */
    ReportPeriod previous() {
        return new ReportPeriod(from.minusDays(days()), from.minusDays(1), zone);
    }

    ReportPeriodDto view() {
        return new ReportPeriodDto(from.toString(), to.toString());
    }
}
