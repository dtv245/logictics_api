-- Delivery state of in-app notifications that the bot also pushes to Lark. public.notifications
-- stays the source of truth: a notification without a row here has not been picked up yet, and
-- creating one never waits for Lark.
CREATE TABLE public.lark_notification_deliveries (
    notification_id uuid NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'PENDING',
    attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamp with time zone NOT NULL DEFAULT now(),
    -- How the message was addressed once sent.
    channel varchar(16),
    -- Reserved before posting to the shared group, so an alert addressed to several people is
    -- posted there once.
    group_key text,
    lark_message_id varchar(128),
    last_error varchar(64),
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    finished_at timestamp with time zone,
    CONSTRAINT pk_lark_notification_deliveries PRIMARY KEY (notification_id),
    CONSTRAINT fk_lark_notification_deliveries_notification FOREIGN KEY (notification_id)
        REFERENCES public.notifications (id) ON DELETE CASCADE,
    CONSTRAINT ux_lark_notification_deliveries_group UNIQUE (group_key),
    CONSTRAINT ck_lark_notification_deliveries_status
        CHECK (status IN ('PENDING', 'SENT', 'SKIPPED', 'FAILED')),
    CONSTRAINT ck_lark_notification_deliveries_channel
        CHECK (channel IS NULL OR channel IN ('OPEN_ID', 'EMAIL', 'GROUP')),
    CONSTRAINT ck_lark_notification_deliveries_finished
        CHECK ((status = 'PENDING') = (finished_at IS NULL))
);
CREATE INDEX ix_lark_notification_deliveries_due
    ON public.lark_notification_deliveries (next_attempt_at) WHERE status = 'PENDING';
