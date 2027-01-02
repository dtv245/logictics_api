package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The number of queries behind a report must not depend on how many loads the company has. */
class ReportQueryCountPostgresTest extends ReportDatabase {

    private static final int MOST_QUERIES = 20;

    @ParameterizedTest
    @ValueSource(ints = {100, 1000, 10000})
    @DisplayName("The lane, truck and driver reports each stay within 20 queries")
    void reportsStayWithinTwentyQueries(int loads) {
        growTo(loads);
        assertEquals(loads, count("loads"));

        assertFewQueries("lane", () -> profitability.getLaneProfitabilityReports(null, null));
        assertFewQueries("truck", () -> profitability.getTruckProfitabilityReports(null, null));
        assertFewQueries("driver ranking", () -> ranking.getRanking(null, null, "VND", "score", 100));
    }

    private void assertFewQueries(String name, Supplier<?> report) {
        long queries = run(report).queries();
        assertTrue(queries <= MOST_QUERIES, () -> name + " report needed " + queries + " queries");
    }
}
