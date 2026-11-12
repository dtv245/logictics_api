package com.company.logicstic.controller;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Liveness never touches the database. Readiness verifies a real connection so a
 * load balancer does not route traffic to an instance with a broken database.
 */
@RestController
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    private final Environment environment;
    private final ObjectProvider<DataSource> dataSourceProvider;
    private final ObjectProvider<DataSource> controlDataSourceProvider;

    public HealthController(Environment environment,
                            ObjectProvider<DataSource> dataSourceProvider,
                            @Qualifier("controlDataSource") ObjectProvider<DataSource> controlDataSourceProvider) {
        this.environment = environment;
        this.dataSourceProvider = dataSourceProvider;
        this.controlDataSourceProvider = controlDataSourceProvider;
    }

    @GetMapping({"/actuator/health", "/health", "/health/live", "/api/health/live"})
    public ResponseEntity<Map<String, String>> liveness() {
        String[] activeProfiles = environment.getActiveProfiles();
        String profiles = Arrays.stream(
                activeProfiles.length > 0 ? activeProfiles : environment.getDefaultProfiles()
            )
            .sorted()
            .reduce((left, right) -> left + "," + right)
            .orElse("default");

        return ResponseEntity.ok(Map.of(
            "application", environment.getProperty("spring.application.name", "logicstic"),
            "database", dataSourceProvider.getIfAvailable() == null ? "disabled" : "enabled",
            "profiles", profiles,
            "status", "UP"
        ));
    }

    @GetMapping({"/api/health", "/health/ready", "/api/health/ready"})
    public ResponseEntity<Map<String, String>> readiness() {
        DataSource datasource = controlDataSourceProvider.getIfAvailable();
        if (datasource == null) {
            datasource = dataSourceProvider.getIfAvailable();
        }
        if (datasource == null) {
            return ResponseEntity.ok(Map.of("status", "UP", "database", "disabled"));
        }
        if (databaseIsReachable(datasource)) {
            return ResponseEntity.ok(Map.of("status", "UP", "database", "UP"));
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("status", "DOWN", "database", "DOWN"));
    }

    private boolean databaseIsReachable(DataSource datasource) {
        try (Connection connection = datasource.getConnection();
             Statement statement = connection.createStatement()) {
            return statement.execute("SELECT 1");
        } catch (RuntimeException | java.sql.SQLException ex) {
            // Never log JDBC URLs or credentials.
            log.warn("Readiness database check failed: {}", ex.getClass().getSimpleName());
            return false;
        }
    }
}
