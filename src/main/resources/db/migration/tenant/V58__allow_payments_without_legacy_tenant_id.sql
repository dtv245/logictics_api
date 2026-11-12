-- Release 1 expand: retain historical values and the column for old binaries.
-- Physical tenant routing remains the isolation boundary.
ALTER TABLE payments ALTER COLUMN tenant_id DROP NOT NULL;
