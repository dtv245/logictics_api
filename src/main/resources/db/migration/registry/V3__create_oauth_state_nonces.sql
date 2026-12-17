-- V3: Shared single-use OAuth state nonces (multi-instance replay protection).
CREATE TABLE IF NOT EXISTS public.oauth_state_nonces (
    nonce text PRIMARY KEY,
    expires_at timestamptz NOT NULL
);

CREATE INDEX IF NOT EXISTS ix_oauth_state_nonces_expires
    ON public.oauth_state_nonces (expires_at);
