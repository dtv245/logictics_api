package com.company.logicstic.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class DatasourceUrlEnvironmentPostProcessorTest {

    private final DatasourceUrlEnvironmentPostProcessor processor = new DatasourceUrlEnvironmentPostProcessor();

    private StandardEnvironment environment(Map<String, Object> properties) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", new HashMap<>(properties)));
        return environment;
    }

    @Test
    void rewritesRenderInternalUrlAndExtractsCredentials() {
        StandardEnvironment env = environment(Map.of(
                "spring.datasource.url", "postgresql://render_user:render_pass@dpg-abc-a/logistics_db"));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://dpg-abc-a/logistics_db");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("render_user");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("render_pass");
    }

    @Test
    void keepsExplicitCredentialsOverUrlCredentials() {
        StandardEnvironment env = environment(Map.of(
                "spring.datasource.url", "postgres://url_user:url_pass@host:5432/db?sslmode=require",
                "spring.datasource.username", "explicit_user",
                "spring.datasource.password", "explicit_pass"));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://host:5432/db?sslmode=require");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("explicit_user");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("explicit_pass");
    }

    @Test
    void treatsUnresolvedCredentialPlaceholdersAsMissing() {
        StandardEnvironment env = environment(Map.of(
                "spring.datasource.url", "postgresql://render_user:render_pass@dpg-abc-a/logistics_db",
                "spring.datasource.username", "${UNSET_DB_USERNAME_FOR_TEST}",
                "spring.datasource.password", "${UNSET_DB_PASSWORD_FOR_TEST}"));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("render_user");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("render_pass");
    }

    @Test
    void leavesJdbcUrlUntouched() {
        StandardEnvironment env = environment(Map.of(
                "spring.datasource.url", "jdbc:postgresql://localhost:5432/db"));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getPropertySources().contains(DatasourceUrlEnvironmentPostProcessor.PROPERTY_SOURCE_NAME))
                .isFalse();
        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://localhost:5432/db");
    }
}
