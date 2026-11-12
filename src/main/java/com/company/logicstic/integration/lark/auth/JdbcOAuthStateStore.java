package com.company.logicstic.integration.lark.auth;

import java.sql.Timestamp;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Database-backed state store. The primary key plus ON CONFLICT DO NOTHING makes
 * consumption atomic across every application instance sharing the database.
 */
public class JdbcOAuthStateStore implements OAuthStateStore {

    private final JdbcTemplate jdbc;

    public JdbcOAuthStateStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean consume(String nonce, long expiresAtMillis, long nowMillis) {
        purge(nowMillis);
        int inserted = jdbc.update("""
                INSERT INTO oauth_state_nonces (nonce, expires_at)
                VALUES (?, ?)
                ON CONFLICT (nonce) DO NOTHING
                """, nonce, new Timestamp(expiresAtMillis));
        return inserted == 1;
    }

    @Override
    public void purge(long nowMillis) {
        jdbc.update("DELETE FROM oauth_state_nonces WHERE expires_at < ?", new Timestamp(nowMillis));
    }
}
