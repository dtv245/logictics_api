package com.company.logicstic.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class BusinessPeriodTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Test
    void bothDaysCountInFull() {
        BusinessPeriod september = BusinessPeriod.of(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), ZONE);

        assertEquals(OffsetDateTime.parse("2026-09-01T00:00:00+07:00"), september.start());
        assertEquals(OffsetDateTime.parse("2026-10-01T00:00:00+07:00"), september.end());
    }

    @Test
    void anEndWithoutADayLeavesNothingOut() {
        BusinessPeriod always = BusinessPeriod.of(null, null, ZONE);

        assertTrue(always.start().isBefore(OffsetDateTime.parse("1970-01-01T00:00:00Z")));
        assertTrue(always.end().isAfter(OffsetDateTime.parse("2999-12-31T00:00:00Z")));
    }
}
