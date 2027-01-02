package com.company.logicstic.integration;

import com.company.logicstic.service.calculation.DriverRankingService;
import com.company.logicstic.service.profitability.ProfitabilityService;
import jakarta.persistence.EntityManagerFactory;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/**
 * A disposable PostgreSQL that can be filled with any number of loads, and a way to see how many queries
 * the lane, truck and driver reports need for them.
 */
@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.flyway.enabled=true",
            "spring.flyway.locations=classpath:db/migration/tenant",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false",
            "app.timezone=Asia/Ho_Chi_Minh"
        })
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class ReportDatabase {

    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("report_dataset");

    static {
        DATABASE.start();
    }

    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ProfitabilityService profitability;

    @Autowired
    DriverRankingService ranking;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
    }

    /** The test classes share one database, so each starts from empty tables. */
    @BeforeAll
    void empty() {
        jdbc.execute("TRUNCATE loads, trips, trucks, employees, customers RESTART IDENTITY CASCADE");
    }

    /** What one report needed, and its whole answer as JSON. */
    record Run(long queries, long millis, String answer) {}

    /** Adds loads until there are {@code total}; the same total always means the same data. */
    void growTo(int total) {
        int present = count("loads");
        if (present >= total) {
            throw new IllegalArgumentException("There are already " + present + " loads");
        }
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (var settings = connection.prepareStatement(
                    "SELECT set_config('perf.first', ?, false), set_config('perf.last', ?, false)")) {
                settings.setString(1, String.valueOf(present + 1));
                settings.setString(2, String.valueOf(total));
                settings.execute();
            }
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("perf/report-dataset.sql"));
            return null;
        });
    }

    int count(String table) {
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return rows == null ? 0 : rows;
    }

    Run run(Supplier<?> report) {
        Statistics statistics =
                entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        long start = System.nanoTime();
        Object answer = report.get();
        long millis = (System.nanoTime() - start) / 1_000_000;
        return new Run(statistics.getPrepareStatementCount(), millis, json.writeValueAsString(answer));
    }
}
