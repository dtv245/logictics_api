-- V61: Leases for Lark Base sync so provider HTTP calls are never made while a
-- database row lock is held. Expired leases can be taken over by another node.
-- Unqualified names keep the migration usable from the dedicated test schema.
ALTER TABLE lark_base_sync_links
    ADD COLUMN IF NOT EXISTS lease_owner uuid,
    ADD COLUMN IF NOT EXISTS lease_expires_at timestamptz;

CREATE INDEX IF NOT EXISTS ix_lark_base_sync_links_lease
    ON lark_base_sync_links (lease_expires_at)
    WHERE lease_owner IS NOT NULL;
