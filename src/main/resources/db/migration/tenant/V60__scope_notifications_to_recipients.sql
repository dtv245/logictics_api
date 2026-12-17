-- V60: Scope notifications to a recipient while keeping legacy broadcast rows visible.
-- Existing rows keep recipient_employee_id = NULL, which means "visible to every
-- authenticated user in the tenant" (backward compatible with V1 data).
ALTER TABLE public.notifications
    ADD COLUMN IF NOT EXISTS recipient_employee_id uuid,
    ADD COLUMN IF NOT EXISTS dedupe_key text;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_notifications_recipient') THEN
        ALTER TABLE public.notifications
            ADD CONSTRAINT fk_notifications_recipient
            FOREIGN KEY (recipient_employee_id) REFERENCES public.employees (id) ON DELETE CASCADE;
    END IF;
END
$$;

CREATE INDEX IF NOT EXISTS ix_notifications_recipient_created
    ON public.notifications (recipient_employee_id, created_date DESC);

-- Deduplication for generated reminders (M03). NULL keys are not deduplicated.
CREATE UNIQUE INDEX IF NOT EXISTS ux_notifications_recipient_dedupe
    ON public.notifications (recipient_employee_id, dedupe_key)
    WHERE dedupe_key IS NOT NULL;

-- Per-user read state for broadcast rows. A broadcast notification is shared by
-- all users, so a single is_read flag cannot represent each user's state.
CREATE TABLE IF NOT EXISTS public.notification_reads (
    notification_id uuid NOT NULL REFERENCES public.notifications (id) ON DELETE CASCADE,
    reader_key text NOT NULL,
    read_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (notification_id, reader_key)
);

CREATE INDEX IF NOT EXISTS ix_notification_reads_reader
    ON public.notification_reads (reader_key);
