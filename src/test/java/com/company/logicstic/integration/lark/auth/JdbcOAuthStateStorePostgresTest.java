package com.company.logicstic.integration.lark.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** M05: state nonces are single-use across instances sharing the same database. */
@EnabledIfEnvironmentVariable(named = "TASK_DB_URL", matches = "jdbc:postgresql:.*codex_.*")
class JdbcOAuthStateStorePostgresTest {

    private static PGSimpleDataSource source() {
        var source = new PGSimpleDataSource();
        source.setURL(System.getenv("TASK_DB_URL"));
        source.setUser(System.getenv("TASK_DB_USER"));
        source.setPassword(System.getenv("TASK_DB_PASSWORD"));
        return source;
    }

    @Test
    void nonceIsConsumedOnceAcrossInstancesAndPurgedAfterExpiry() {
        var source = source();
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/tenant/V62__create_oauth_state_nonces.sql"))
                .execute(source);
        var first = new JdbcOAuthStateStore(new JdbcTemplate(source));
        var second = new JdbcOAuthStateStore(new JdbcTemplate(source));
        String nonce = "state-" + UUID.randomUUID();
        long now = System.currentTimeMillis();

        assertTrue(first.consume(nonce, now + 60_000, now));
        assertFalse(second.consume(nonce, now + 60_000, now + 1));

        String expired = "state-" + UUID.randomUUID();
        assertTrue(first.consume(expired, now - 1, now));
        second.purge(now + 1);
        assertEquals(
                0,
                new JdbcTemplate(source)
                        .queryForObject(
                                "SELECT count(*) FROM oauth_state_nonces WHERE nonce = ?", Integer.class, expired));
        assertTrue(second.consume(expired, now + 60_000, now + 2));
    }
}
