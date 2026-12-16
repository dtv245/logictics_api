-- V63: Add created_at audit timestamp to trucks and tenant_roles for newest-first listing.
ALTER TABLE public.trucks
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE public.tenant_roles
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

CREATE INDEX IF NOT EXISTS ix_trucks_created_at
    ON public.trucks (created_at DESC, id);

CREATE INDEX IF NOT EXISTS ix_tenant_roles_created_at
    ON public.tenant_roles (created_at DESC, id);
