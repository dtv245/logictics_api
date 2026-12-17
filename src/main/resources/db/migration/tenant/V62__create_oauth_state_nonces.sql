-- V62: Single-tenant deployments use the application database for shared OAuth
-- state replay protection; multi-tenant deployments use registry V3.
CREATE TABLE IF NOT EXISTS public.oauth_state_nonces (
    nonce text PRIMARY KEY,
    expires_at timestamptz NOT NULL
);

CREATE INDEX IF NOT EXISTS ix_oauth_state_nonces_expires
    ON public.oauth_state_nonces (expires_at);
