package com.company.logicstic.config;

import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

/**
 * Accepts hosting-provider database URLs (for example Render's
 * {@code postgresql://user:pass@host/db}) for the primary datasource by rewriting
 * {@code spring.datasource.url} to the {@code jdbc:postgresql://} form the driver requires.
 * Credentials embedded in the URL fill {@code spring.datasource.username/password}
 * only when those are not configured. Flyway reuses the primary datasource.
 */
public class DatasourceUrlEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "normalizedDatasourceUrl";
    private static final String URL = "spring.datasource.url";
    private static final String USERNAME = "spring.datasource.username";
    private static final String PASSWORD = "spring.datasource.password";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String rawUrl = safeGet(environment, URL);
        if (!StringUtils.hasText(rawUrl) || rawUrl.trim().startsWith("jdbc:")) {
            return;
        }
        DatabaseUrlUtils.NormalizedJdbcUrl normalized = DatabaseUrlUtils.normalize(
                rawUrl, safeGet(environment, USERNAME), safeGet(environment, PASSWORD));

        Map<String, Object> overrides = new HashMap<>();
        overrides.put(URL, normalized.jdbcUrl());
        if (StringUtils.hasText(normalized.username())) {
            overrides.put(USERNAME, normalized.username());
        }
        if (StringUtils.hasText(normalized.password())) {
            overrides.put(PASSWORD, normalized.password());
        }
        environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, overrides));
    }

    /** Unresolvable placeholders (for example an unset DB_USERNAME) count as not configured. */
    private static String safeGet(ConfigurableEnvironment environment, String key) {
        try {
            return environment.getProperty(key);
        } catch (IllegalArgumentException unresolved) {
            return null;
        }
    }

    @Override
    public int getOrder() {
        // After config data (application.yml, .env import) has been loaded.
        return Ordered.LOWEST_PRECEDENCE;
    }
}
