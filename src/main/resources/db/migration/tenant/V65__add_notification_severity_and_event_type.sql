-- BIZ-05 / SPLIT-04: notifications carry an explicit severity and event type so clients
-- no longer infer them from the title or message text.
ALTER TABLE public.notifications
    ADD COLUMN severity text NOT NULL DEFAULT 'INFO',
    ADD COLUMN event_type text NOT NULL DEFAULT 'GENERAL';

ALTER TABLE public.notifications
    ADD CONSTRAINT chk_notifications_severity
        CHECK (severity IN ('CRITICAL', 'HIGH', 'MEDIUM', 'INFO')),
    ADD CONSTRAINT chk_notifications_event_type
        CHECK (event_type ~ '^[A-Z][A-Z0-9_]{1,63}$');

-- Existing driver document expiry reminders (dedupe key
-- driver-expiry:<type>:<itemId>:<expiryDate>:<daysRemaining>).
UPDATE public.notifications
   SET event_type = 'DRIVER_DOCUMENT_EXPIRY',
       severity = CASE
           WHEN split_part(dedupe_key, ':', 5) ~ '^[0-9]+$'
                AND split_part(dedupe_key, ':', 5)::int <= 7 THEN 'HIGH'
           ELSE 'MEDIUM'
       END
 WHERE dedupe_key LIKE 'driver-expiry:%';
