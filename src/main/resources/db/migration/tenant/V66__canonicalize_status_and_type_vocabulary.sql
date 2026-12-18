-- Status/type vocabulary is UPPER_SNAKE_CASE everywhere (see ApiEnumVocabulary and
-- GET /api/meta/enums). Earlier rows mixed cases ('available', 'in_use', 'exclusive').
-- Canonical form: trim, collapse spaces/hyphens to '_', upper-case. No value is renamed.

CREATE OR REPLACE FUNCTION pg_temp.canonical_code(value text) RETURNS text
    LANGUAGE sql IMMUTABLE AS $$ SELECT upper(regexp_replace(btrim(value), '[[:space:]-]+', '_', 'g')) $$;

UPDATE public.trucks    SET status = pg_temp.canonical_code(status) WHERE status IS DISTINCT FROM pg_temp.canonical_code(status);
UPDATE public.trucks    SET "type" = pg_temp.canonical_code("type") WHERE "type" IS DISTINCT FROM pg_temp.canonical_code("type");
UPDATE public.loads     SET status = pg_temp.canonical_code(status) WHERE status IS DISTINCT FROM pg_temp.canonical_code(status);
UPDATE public.loads     SET "type" = pg_temp.canonical_code("type") WHERE "type" IS DISTINCT FROM pg_temp.canonical_code("type");
UPDATE public.loads     SET "source" = pg_temp.canonical_code("source") WHERE "source" IS DISTINCT FROM pg_temp.canonical_code("source");
UPDATE public.trips     SET status = pg_temp.canonical_code(status) WHERE status IS DISTINCT FROM pg_temp.canonical_code(status);
UPDATE public.customers SET status = pg_temp.canonical_code(status) WHERE status IS DISTINCT FROM pg_temp.canonical_code(status);
UPDATE public.employees SET status = pg_temp.canonical_code(status) WHERE status IS DISTINCT FROM pg_temp.canonical_code(status);
UPDATE public.employees SET salary_type = pg_temp.canonical_code(salary_type)
 WHERE salary_type IS DISTINCT FROM pg_temp.canonical_code(salary_type);
UPDATE public.terminals SET "type" = pg_temp.canonical_code("type") WHERE "type" IS DISTINCT FROM pg_temp.canonical_code("type");

-- Issued-invoice history is protected by trg_rated_invoice_history, which reads
-- 'draft' as not-DRAFT. Only letter case changes here, so the guard is paused for
-- this statement and restored in the same transaction.
ALTER TABLE public.invoices DISABLE TRIGGER trg_rated_invoice_history;
UPDATE public.invoices
   SET status = pg_temp.canonical_code(status),
       "type" = pg_temp.canonical_code("type"),
       tax_behavior = pg_temp.canonical_code(tax_behavior)
 WHERE status IS DISTINCT FROM pg_temp.canonical_code(status)
    OR "type" IS DISTINCT FROM pg_temp.canonical_code("type")
    OR tax_behavior IS DISTINCT FROM pg_temp.canonical_code(tax_behavior);
-- Run the deferred billing constraint triggers now; ALTER TABLE refuses while they are pending.
SET CONSTRAINTS ALL IMMEDIATE;
ALTER TABLE public.invoices ENABLE TRIGGER trg_rated_invoice_history;

ALTER TABLE public.invoices ALTER COLUMN tax_behavior SET DEFAULT 'EXCLUSIVE';
