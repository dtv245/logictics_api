package com.company.logicstic.integration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * Measures the lane, truck and driver reports with a growing number of loads. The name keeps it out of the
 * normal test run. Start it by hand, with Docker running:
 *
 * <pre>./mvnw test -Dtest=ReportBenchmark -Dbenchmark.loads=100,1000,10000 -Dbenchmark.runs=3</pre>
 *
 * {@code target/report-benchmark} then holds the table and each whole answer as JSON. The data is the same
 * on every machine, so the answers of two versions of the code can be compared with {@code diff -r}.
 */
class ReportBenchmark extends ReportDatabase {

    private static final Path OUTPUT = Path.of("target/report-benchmark");

    @Test
    void measure() throws IOException {
        int[] sizes = Arrays.stream(
                        System.getProperty("benchmark.loads", "100,1000,10000").split(","))
                .mapToInt(Integer::parseInt)
                .toArray();
        int runs = Integer.getInteger("benchmark.runs", 3);
        Map<String, Supplier<?>> reports = new LinkedHashMap<>();
        reports.put("lane", () -> profitability.getLaneProfitabilityReports(null, null));
        reports.put("truck", () -> profitability.getTruckProfitabilityReports(null, null));
        reports.put("driver-ranking", () -> ranking.getRanking(null, null, "VND", "score", 100));

        Files.createDirectories(OUTPUT);
        List<String> table = new ArrayList<>(List.of(
                "| Report | Loads | Queries | Median ms | SHA-256 of the answer |", "|---|---:|---:|---:|---|"));
        for (int size : sizes) {
            growTo(size);
            for (var report : reports.entrySet()) {
                // The first call pays for class loading and an empty cache; it is not counted.
                run(report.getValue());
                List<Run> measured = new ArrayList<>();
                for (int i = 0; i < runs; i++) {
                    measured.add(run(report.getValue()));
                }
                String answer = measured.getFirst().answer();
                Files.writeString(OUTPUT.resolve(report.getKey() + "-" + size + ".json"), answer);
                table.add("| %s | %,d | %,d | %,d | %s |"
                        .formatted(
                                report.getKey(),
                                size,
                                measured.getFirst().queries(),
                                measured.stream()
                                        .mapToLong(Run::millis)
                                        .sorted()
                                        .toArray()[runs / 2],
                                digest(answer)));
            }
        }
        Files.write(OUTPUT.resolve("table.md"), table);
        table.forEach(System.out::println);
    }

    private static String digest(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
