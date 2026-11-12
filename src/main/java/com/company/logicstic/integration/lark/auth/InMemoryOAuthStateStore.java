package com.company.logicstic.integration.lark.auth;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Fallback used when no shared database is available (tests and database-less
 * profiles). It is atomic within one JVM but not across instances.
 */
public class InMemoryOAuthStateStore implements OAuthStateStore {

    private final ConcurrentMap<String, Long> consumed = new ConcurrentHashMap<>();

    @Override
    public boolean consume(String nonce, long expiresAtMillis, long nowMillis) {
        purge(nowMillis);
        return consumed.putIfAbsent(nonce, expiresAtMillis) == null;
    }

    @Override
    public void purge(long nowMillis) {
        consumed.entrySet().removeIf(entry -> entry.getValue() < nowMillis);
    }
}
