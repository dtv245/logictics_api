package com.company.logicstic.integration.lark.auth;

/**
 * Single-use store for OAuth state nonces. Implementations must be atomic under
 * concurrency so a replayed callback can be rejected by every application node.
 */
public interface OAuthStateStore {

    /**
     * Marks the nonce as consumed.
     *
     * @return {@code true} when this call consumed it, {@code false} if it was already used
     */
    boolean consume(String nonce, long expiresAtMillis, long nowMillis);

    /** Removes expired nonces. */
    void purge(long nowMillis);
}
