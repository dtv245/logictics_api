-- One-downtime-deploy contract step after V58. Keep the V38 guard and audit semantics.
CREATE OR REPLACE FUNCTION guard_payment_command_state() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'PAYMENT_DELETE_FORBIDDEN: financial history must be preserved' USING ERRCODE='23514';
    ELSIF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'PENDING' OR NEW.invoice_id IS NULL OR NEW.amount_amount <= 0
           OR NEW.amount_currency !~ '^[A-Z]{3}$' OR NEW.idempotency_key IS NULL
           OR length(btrim(NEW.idempotency_key)) NOT BETWEEN 1 AND 200
           OR NEW.idempotency_key <> btrim(NEW.idempotency_key)
           OR NEW.input_hash IS NULL OR NEW.input_hash !~ '^[0-9a-f]{64}$'
           OR NEW.input_hash_version IS DISTINCT FROM 1 OR NEW.version IS DISTINCT FROM 0
           OR NEW.recorded_by_user_id IS NULL OR NEW.recorded_at IS NULL THEN
            RAISE EXCEPTION 'PAYMENT_COMMAND_INVALID: pending financial command identity required' USING ERRCODE='23514';
        END IF;
    ELSE
        IF ROW(NEW.id,NEW.invoice_id,NEW.amount_amount,NEW.amount_currency,NEW.idempotency_key,
               NEW.input_hash,NEW.input_hash_version,NEW.recorded_by_user_id,NEW.recorded_at,
               NEW.stripe_payment_method_id,NEW.stripe_payment_intent_id,
               NEW.billing_address_line1,NEW.billing_address_line2,NEW.billing_address_city,
               NEW.billing_address_state,NEW.billing_address_zip_code,NEW.billing_address_country,
               NEW.created_at,NEW.created_by)
           IS DISTINCT FROM
           ROW(OLD.id,OLD.invoice_id,OLD.amount_amount,OLD.amount_currency,OLD.idempotency_key,
               OLD.input_hash,OLD.input_hash_version,OLD.recorded_by_user_id,OLD.recorded_at,
               OLD.stripe_payment_method_id,OLD.stripe_payment_intent_id,
               OLD.billing_address_line1,OLD.billing_address_line2,OLD.billing_address_city,
               OLD.billing_address_state,OLD.billing_address_zip_code,OLD.billing_address_country,
               OLD.created_at,OLD.created_by) THEN
            RAISE EXCEPTION 'PAYMENT_FINANCIAL_FIELDS_IMMUTABLE' USING ERRCODE='23514';
        END IF;
        IF upper(btrim(OLD.status)) <> 'PENDING' THEN
            RAISE EXCEPTION 'PAYMENT_TERMINAL_HISTORY_IMMUTABLE' USING ERRCODE='23514';
        END IF;
        IF NEW.status IS DISTINCT FROM OLD.status AND NEW.status <> 'CANCELLED' THEN
            RAISE EXCEPTION 'PAYMENT_CANCEL_STATE_CONFLICT' USING ERRCODE='23514';
        END IF;
        IF NEW.version IS DISTINCT FROM OLD.version + 1 THEN
            RAISE EXCEPTION 'PAYMENT_VERSION_REQUIRED: mutation must advance exactly one version' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;

-- V1-V58 define no payments index or constraint containing tenant_id.
-- CREATE OR REPLACE keeps the existing payment_command_state_guard trigger bound to the function.
ALTER TABLE payments DROP COLUMN IF EXISTS tenant_id;
