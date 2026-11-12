# SQL database hiện tại

- Database: `us_logisticsx`
- PostgreSQL: `16.15`
- Migration Flyway mới nhất đã áp dụng: `53`
- Xuất lúc: `2026-11-05 20:42:30 +0700` (Asia/Ho_Chi_Minh)
- Nội dung: dump cấu trúc (`schema-only`), không chứa dữ liệu bản ghi.
- Nguồn: database đang được API container sử dụng (`logistics-postgres`).
- Lưu ý: schema runtime có sai khác so với baseline v53 của task pack; xem `.codex-handoff/SETUP_REPORT.md`.
- Bản dump database `logistics` trước đó được sao lưu tại `.codex-handoff/backups/databse.md.logistics-before-us_logisticsx.bak`.

```sql
--
-- PostgreSQL database dump
--

\restrict RPR64c3mPaIkqaPgiexjajFivc1QbPaAjssAUW4ebHIgc0WYxgIrLSeEGXEacTF

-- Dumped from database version 16.15
-- Dumped by pg_dump version 16.15

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: guard_accepted_rating_snapshot(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_accepted_rating_snapshot() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE l loads%ROWTYPE;
DECLARE r customer_rate_rule_versions%ROWTYPE;
DECLARE prior accepted_rating_snapshots%ROWTYPE;
DECLARE item JSONB;
DECLARE total NUMERIC := 0;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        RAISE EXCEPTION 'Accepted rating snapshot is immutable; create a superseding snapshot' USING ERRCODE = '23514';
    END IF;
    SELECT * INTO l FROM loads WHERE id = NEW.load_id FOR UPDATE;
    SELECT * INTO r FROM customer_rate_rule_versions WHERE rule_id = NEW.rule_id AND rule_version = NEW.rule_version;
    IF l.customer_id IS DISTINCT FROM NEW.customer_id OR l.requested_pickup_business_date IS DISTINCT FROM NEW.pricing_date
        OR l.pickup_business_date_change_id IS DISTINCT FROM NEW.pricing_date_change_id
        OR r.currency IS DISTINCT FROM NEW.currency OR NEW.pricing_date < r.effective_from
        OR (r.effective_to IS NOT NULL AND NEW.pricing_date > r.effective_to) THEN
        RAISE EXCEPTION 'Accepted rating context is stale or incompatible' USING ERRCODE = '23514';
    END IF;
    IF NEW.supersedes_snapshot_id IS NOT NULL THEN
        SELECT * INTO prior FROM accepted_rating_snapshots WHERE id = NEW.supersedes_snapshot_id;
        IF prior.load_id IS DISTINCT FROM NEW.load_id OR prior.customer_id IS DISTINCT FROM NEW.customer_id
            OR prior.currency IS DISTINCT FROM NEW.currency THEN
            RAISE EXCEPTION 'Rating correction must retain Load/customer/currency identity' USING ERRCODE = '23514';
        END IF;
    END IF;
    IF NEW.calculation #>> '{inputs,loadId}' IS DISTINCT FROM NEW.load_id::text
        OR NEW.calculation #>> '{inputs,matchContext,customerId}' IS DISTINCT FROM NEW.customer_id::text
        OR NEW.calculation #>> '{inputs,pricingDate,pricingDate}' IS DISTINCT FROM NEW.pricing_date::text
        OR NEW.calculation #>> '{inputs,pricingDate,pricingDateSource}' IS DISTINCT FROM NEW.pricing_date_source
        OR NEW.calculation #>> '{inputs,pricingDate,sourceChangeId}' IS DISTINCT FROM NEW.pricing_date_change_id::text
        OR NEW.calculation #>> '{inputs,rule,ruleId}' IS DISTINCT FROM NEW.rule_id::text
        OR (NEW.calculation #>> '{inputs,rule,version}')::integer IS DISTINCT FROM NEW.rule_version
        OR NEW.calculation ->> 'currency' IS DISTINCT FROM NEW.currency
        OR (NEW.calculation ->> 'subtotal')::numeric IS DISTINCT FROM NEW.subtotal
        OR NEW.calculation ->> 'inputHash' IS DISTINCT FROM NEW.input_hash
        OR NEW.calculation ->> 'resultHash' IS DISTINCT FROM NEW.result_hash
        OR NEW.calculation ->> 'roundingPolicyCode' IS DISTINCT FROM NEW.rounding_policy_code
        OR (NEW.calculation ->> 'roundingPolicyVersion')::integer IS DISTINCT FROM NEW.rounding_policy_version
        OR jsonb_typeof(NEW.calculation -> 'lines') IS DISTINCT FROM 'array'
        OR jsonb_array_length(NEW.calculation -> 'lines') = 0 THEN
        RAISE EXCEPTION 'Rating payload must retain exact date/source/rule/result identity' USING ERRCODE = '23514';
    END IF;
    FOR item IN SELECT value FROM jsonb_array_elements(NEW.calculation -> 'lines') LOOP
        IF item ->> 'currency' IS DISTINCT FROM NEW.currency OR item ->> 'amount' IS NULL
            OR (item ->> 'amount')::numeric < 0 THEN
            RAISE EXCEPTION 'Rating lines must have compatible explicit amounts' USING ERRCODE = '23514';
        END IF;
        total := total + (item ->> 'amount')::numeric;
    END LOOP;
    IF total IS DISTINCT FROM NEW.subtotal THEN
        RAISE EXCEPTION 'Rating subtotal must equal rounded money lines' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: guard_billing_document_identity(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_billing_document_identity() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE p invoices; r invoices;
BEGIN
    IF NEW.load_id IS NOT NULL THEN
        PERFORM id FROM loads WHERE id=NEW.load_id FOR UPDATE;
        IF NEW.invoice_purpose IS NULL AND EXISTS(SELECT 1 FROM invoices WHERE load_id=NEW.load_id AND invoice_purpose IS NOT NULL AND id<>NEW.id)
           OR NEW.invoice_purpose IS NOT NULL AND EXISTS(SELECT 1 FROM invoices WHERE load_id=NEW.load_id AND invoice_purpose IS NULL AND id<>NEW.id) THEN
            RAISE EXCEPTION 'Unclassified legacy billing cannot be silently combined with rated billing' USING ERRCODE='23514';
        END IF;
    END IF;
    IF NEW.invoice_purpose IS NULL THEN RETURN NEW; END IF;
    IF NEW.invoice_purpose<>'PRIMARY' THEN
        SELECT * INTO p FROM invoices WHERE id=NEW.parent_invoice_id FOR UPDATE;
        SELECT * INTO r FROM invoices WHERE id=NEW.billing_chain_id;
        IF p.id IS NULL OR r.id IS NULL OR r.invoice_purpose<>'PRIMARY'
           OR p.economic_sign<>1 OR p.status NOT IN ('ISSUED','SENT','PARTIALLY_PAID','PAID')
           OR ROW(p.load_id,p.customer_id,p.subtotal_currency,p.billing_chain_id)
             IS DISTINCT FROM ROW(NEW.load_id,NEW.customer_id,NEW.subtotal_currency,NEW.billing_chain_id)
           OR NEW.invoice_purpose='SUPPLEMENTAL' AND p.invoice_purpose<>'PRIMARY' THEN
            RAISE EXCEPTION 'Invalid correction parent/billing chain identity' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;


--
-- Name: guard_contract_load_rating_mileage(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_contract_load_rating_mileage() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'Contract rating mileage evidence is immutable; capture new evidence'
        USING ERRCODE = '23514';
END;
$$;


--
-- Name: guard_customer_rating_history(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_customer_rating_history() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'Published customer rating policy history is immutable; append a version'
        USING ERRCODE = '23514';
END;
$$;


--
-- Name: guard_fleet_execution_evidence(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_fleet_execution_evidence() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.captured_at>clock_timestamp()
       OR (NEW.kind='ACTIVITY' AND NEW.occurred_at>NEW.captured_at)
       OR (NEW.trip_id IS NOT NULL AND NEW.load_id IS NOT NULL AND NOT EXISTS
            (SELECT 1 FROM trip_stops WHERE trip_id=NEW.trip_id AND load_id=NEW.load_id)) THEN
        RAISE EXCEPTION 'Actual fleet execution evidence must have coherent owned Trip/Load context and capture time' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: guard_fleet_immutable(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_fleet_immutable() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN RAISE EXCEPTION 'Fleet evidence is append-only; use an audited superseding correction' USING ERRCODE='23514'; END;
$$;


--
-- Name: guard_invoice_charge_claim(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_invoice_charge_claim() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE v invoices;
BEGIN
    SELECT * INTO v FROM invoices WHERE id=CASE WHEN TG_OP='DELETE' THEN OLD.invoice_id ELSE NEW.invoice_id END FOR UPDATE;
    IF TG_OP='UPDATE' OR v.status<>'DRAFT' THEN
        RAISE EXCEPTION 'Issued charge claim is immutable' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    IF v.invoice_purpose NOT IN ('PRIMARY','SUPPLEMENTAL','REBILL') OR NOT EXISTS(
        SELECT 1 FROM invoice_line_items WHERE invoice_id=v.id AND type='ACCESSORIAL' AND rating_source_id=NEW.charge_id) THEN
        RAISE EXCEPTION 'Charge claim requires explicit generated financial source line' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;


--
-- Name: guard_load_pickup_business_date_history(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_load_pickup_business_date_history() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'Pickup business-date correction history is immutable' USING ERRCODE = '23514';
END;
$$;


--
-- Name: guard_optimization_acceptance_insert(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_optimization_acceptance_insert() RETURNS trigger
    LANGUAGE plpgsql
    AS $_$
DECLARE candidate optimization_assignments%ROWTYPE;
DECLARE run optimization_runs%ROWTYPE;
DECLARE assignment trip_driver_assignments%ROWTYPE;
BEGIN
    -- Same ordering as the application; NO KEY UPDATE permits FK checks while serializing actual mutations.
    PERFORM id FROM loads WHERE id=NEW.load_id FOR NO KEY UPDATE;
    PERFORM id FROM trips WHERE id=NEW.trip_id FOR NO KEY UPDATE;
    PERFORM id FROM employees WHERE id=NEW.driver_id FOR NO KEY UPDATE;
    PERFORM id FROM trucks WHERE id=NEW.truck_id FOR NO KEY UPDATE;
    SELECT * INTO candidate FROM optimization_assignments WHERE id=NEW.candidate_id;
    SELECT * INTO run FROM optimization_runs WHERE id=NEW.run_id;
    SELECT * INTO assignment FROM trip_driver_assignments WHERE id=NEW.driver_assignment_id;
    IF candidate.run_id IS DISTINCT FROM NEW.run_id OR NOT candidate.feasible
        OR candidate.load_id IS DISTINCT FROM NEW.load_id OR candidate.trip_id IS DISTINCT FROM NEW.trip_id
        OR candidate.driver_id IS DISTINCT FROM NEW.driver_id OR candidate.truck_id IS DISTINCT FROM NEW.truck_id
        OR candidate.input_fingerprint IS DISTINCT FROM NEW.original_input_fingerprint
        OR NEW.accepted_at < run.calculated_at OR NEW.accepted_at >= run.planning_until
        OR NEW.accepted_at > clock_timestamp()
        OR assignment.trip_id IS DISTINCT FROM NEW.trip_id OR assignment.driver_id IS DISTINCT FROM NEW.driver_id
        OR assignment.effective_from >= run.planning_until
        OR (assignment.effective_to IS NOT NULL AND assignment.effective_to <= NEW.accepted_at)
        OR NOT EXISTS (SELECT 1 FROM trips WHERE id=NEW.trip_id AND truck_id=NEW.truck_id
                       AND dispatched_at IS NULL AND completed_at IS NULL AND cancelled_at IS NULL)
        OR NEW.revalidation_snapshot ->> 'feasible' IS DISTINCT FROM 'true'
        OR NEW.revalidation_snapshot -> 'rejectionCodes' IS DISTINCT FROM '[]'::jsonb
        OR NEW.revalidation_snapshot #>> '{context,loadId}' IS DISTINCT FROM NEW.load_id::text
        OR NEW.revalidation_snapshot #>> '{context,tripId}' IS DISTINCT FROM NEW.trip_id::text
        OR NEW.revalidation_snapshot #>> '{context,driverId}' IS DISTINCT FROM NEW.driver_id::text
        OR NEW.revalidation_snapshot #>> '{context,truckId}' IS DISTINCT FROM NEW.truck_id::text
        OR (NEW.revalidation_snapshot #>> '{context,planningStart}')::timestamptz IS DISTINCT FROM run.created_at
        OR (NEW.revalidation_snapshot #>> '{context,planningEnd}')::timestamptz IS DISTINCT FROM run.planning_until
        OR length(btrim(coalesce(run.request_snapshot ->> 'tenantScope',''))) = 0
        OR jsonb_typeof(run.request_snapshot -> 'sourceSelections') IS DISTINCT FROM 'array'
        OR coalesce(NEW.revalidation_snapshot ->> 'databaseStateFingerprint','') !~ '^[0-9a-f]{64}$'
        OR NEW.revalidation_snapshot #> '{score,policy}' IS DISTINCT FROM (run.policy_snapshot -> 'scoringPolicy')
        OR (NEW.revalidation_snapshot #>> '{score,finalScore}')::numeric IS DISTINCT FROM candidate.final_score THEN
        RAISE EXCEPTION 'Acceptance must retain exact feasible candidate, current assigned resources and approved score' USING ERRCODE='23514';
    END IF;
    IF EXISTS (SELECT 1 FROM optimization_acceptances other
        JOIN optimization_runs prior ON prior.id=other.run_id JOIN trip_driver_assignments held ON held.id=other.driver_assignment_id
        WHERE other.trip_id<>NEW.trip_id AND (other.driver_id=NEW.driver_id OR other.truck_id=NEW.truck_id)
          AND prior.created_at<run.planning_until AND prior.planning_until>run.created_at
          AND (held.effective_to IS NULL OR held.effective_to>run.created_at)) THEN
        RAISE EXCEPTION 'An overlapping accepted resource claim already exists' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$_$;


--
-- Name: guard_optimization_audit_insert(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_optimization_audit_insert() RETURNS trigger
    LANGUAGE plpgsql
    AS $_$
DECLARE component JSONB;
DECLARE component_name TEXT;
DECLARE contribution NUMERIC;
DECLARE total NUMERIC := 0;
DECLARE weights_total NUMERIC := 0;
DECLARE weight_value NUMERIC;
DECLARE policy JSONB;
DECLARE allowed JSONB;
DECLARE registration JSONB;
BEGIN
    IF TG_TABLE_NAME = 'optimization_policy_versions' THEN
        policy := NEW.scoring_policy;
        IF NEW.eligibility_source_policy ->> 'eligibilityCode' IS DISTINCT FROM 'OPT_ELIGIBILITY_V1'
            OR NEW.eligibility_source_policy ->> 'eligibilityVersion' IS DISTINCT FROM '1'
            OR NEW.eligibility_source_policy ->> 'planningHorizonHours' IS DISTINCT FROM '72'
            OR NEW.eligibility_source_policy ->> 'sourceCode' IS DISTINCT FROM 'OPT_SOURCE_V1'
            OR NEW.eligibility_source_policy ->> 'sourceVersion' IS DISTINCT FROM '1'
            OR policy #>> '{utilityPolicy,code}' IS DISTINCT FROM 'OPT_UTILITY_V1'
            OR policy #>> '{utilityPolicy,version}' IS DISTINCT FROM '1'
            OR policy #>> '{weightPolicy,code}' IS DISTINCT FROM 'OPT_WEIGHT_V1'
            OR policy #>> '{weightPolicy,version}' IS DISTINCT FROM '1'
            OR policy #>> '{numericPolicy,code}' IS DISTINCT FROM 'OPT_NUMERIC_V1'
            OR policy #>> '{numericPolicy,version}' IS DISTINCT FROM '1'
            OR policy #>> '{numeric,intermediatePrecision}' IS DISTINCT FROM '34'
            OR policy #>> '{numeric,roundingMode}' IS DISTINCT FROM 'HALF_EVEN'
            OR policy #>> '{numeric,utilityScale}' IS DISTINCT FROM '6'
            OR policy #>> '{numeric,weightScale}' IS DISTINCT FROM '6'
            OR policy #>> '{numeric,contributionScale}' IS DISTINCT FROM '8'
            OR policy #>> '{numeric,scoreScale}' IS DISTINCT FROM '8' THEN
            RAISE EXCEPTION 'Explicit confirmed V1 policy contracts required' USING ERRCODE = '23514';
        END IF;
        IF policy -> 'curves' IS DISTINCT FROM $curves$
        {
            "DEADHEAD":[{"raw":0,"utility":1},{"raw":0.10,"utility":0.90},{"raw":0.25,"utility":0.70},{"raw":0.50,"utility":0.40},{"raw":1,"utility":0}],
            "MARGIN":[{"raw":0,"utility":0},{"raw":0.05,"utility":0.25},{"raw":0.10,"utility":0.50},{"raw":0.20,"utility":0.80},{"raw":0.30,"utility":1}],
            "ON_TIME":[{"raw":0,"utility":0},{"raw":30,"utility":0.25},{"raw":60,"utility":0.50},{"raw":120,"utility":0.80},{"raw":180,"utility":1}],
            "HOS":[{"raw":0,"utility":0},{"raw":0.05,"utility":0.25},{"raw":0.10,"utility":0.50},{"raw":0.20,"utility":0.80},{"raw":0.30,"utility":1}]
        }$curves$::jsonb THEN
            RAISE EXCEPTION 'Exact confirmed V1 utility curves required' USING ERRCODE = '23514';
        END IF;
        FOREACH component_name IN ARRAY ARRAY['LOAD','TRIP','DRIVER','TRUCK'] LOOP
            allowed := NEW.eligibility_source_policy #> ARRAY['statusAllowlists', component_name];
            IF jsonb_typeof(allowed) IS DISTINCT FROM 'array' OR jsonb_array_length(allowed) = 0 THEN
                RAISE EXCEPTION 'Authored status allowlists required; no implicit ACTIVE/OPEN' USING ERRCODE = '23514';
            END IF;
            IF EXISTS (SELECT 1 FROM jsonb_array_elements(allowed) value WHERE jsonb_typeof(value) <> 'string' OR length(btrim(value #>> '{}')) = 0) THEN
                RAISE EXCEPTION 'Exact nonempty status literals required' USING ERRCODE = '23514';
            END IF;
        END LOOP;
        FOREACH component_name IN ARRAY ARRAY['VEHICLE_LOCATION','DRIVER_AVAILABILITY','TRUCK_AVAILABILITY','ROUTE','CAPACITY','QUALIFICATION','HOS','FORECAST_COST'] LOOP
            allowed := NEW.eligibility_source_policy #> ARRAY['qualifiedSources', component_name];
            IF jsonb_typeof(allowed) IS DISTINCT FROM 'array' OR jsonb_array_length(allowed) = 0 THEN
                RAISE EXCEPTION 'Qualified sources required; no default provider' USING ERRCODE = '23514';
            END IF;
            FOR registration IN SELECT value FROM jsonb_array_elements(allowed) LOOP
                IF length(btrim(coalesce(registration ->> 'type',''))) = 0
                    OR length(btrim(coalesce(registration ->> 'reference',''))) = 0
                    OR length(btrim(coalesce(registration ->> 'version',''))) = 0
                    OR coalesce(registration ->> 'classification','') NOT IN ('AUTHORITATIVE_DB','TRUSTED_ADAPTER')
                    OR (component_name = 'QUALIFICATION' AND registration ->> 'classification' <> 'AUTHORITATIVE_DB') THEN
                    RAISE EXCEPTION 'Versioned qualified source/classification required' USING ERRCODE = '23514';
                END IF;
            END LOOP;
        END LOOP;
        FOREACH component_name IN ARRAY ARRAY['DEADHEAD','MARGIN','ON_TIME','HOS'] LOOP
            weight_value := (policy #>> ARRAY['weights',component_name])::numeric;
            IF weight_value IS NULL OR weight_value IS DISTINCT FROM (CASE component_name
                WHEN 'DEADHEAD' THEN 0.25 WHEN 'MARGIN' THEN 0.35 WHEN 'ON_TIME' THEN 0.30 ELSE 0.10 END) THEN
                RAISE EXCEPTION 'All four approved weights required' USING ERRCODE = '23514';
            END IF;
            weights_total := weights_total + weight_value;
        END LOOP;
        IF weights_total <> 1 THEN RAISE EXCEPTION 'Weights must sum exactly to one' USING ERRCODE = '23514'; END IF;
    ELSIF TG_TABLE_NAME = 'optimization_runs' THEN
        SELECT jsonb_build_object('eligibilitySourcePolicy', eligibility_source_policy, 'scoringPolicy', scoring_policy)
            INTO policy FROM optimization_policy_versions WHERE id = NEW.policy_id;
        IF NEW.policy_snapshot IS DISTINCT FROM policy THEN
            RAISE EXCEPTION 'Run must retain exact published policy' USING ERRCODE = '23514';
        END IF;
    ELSE
        IF NEW.explanation ->> 'feasible' IS DISTINCT FROM NEW.feasible::text
            OR NEW.explanation -> 'rejectionCodes' IS DISTINCT FROM NEW.rejection_codes THEN
            RAISE EXCEPTION 'Candidate rejection audit must reconcile' USING ERRCODE = '23514';
        END IF;
        IF NEW.rating_snapshot_id IS NOT NULL AND NOT EXISTS
            (SELECT 1 FROM accepted_rating_snapshots WHERE id = NEW.rating_snapshot_id AND load_id = NEW.load_id) THEN
            RAISE EXCEPTION 'Candidate rating must belong to its Load' USING ERRCODE = '23514';
        END IF;
        IF NEW.feasible THEN
            SELECT policy_snapshot -> 'scoringPolicy' INTO policy FROM optimization_runs WHERE id = NEW.run_id;
            IF NEW.explanation #> '{score,policy}' IS DISTINCT FROM policy
                OR (NEW.explanation #>> '{score,finalScore}')::numeric IS DISTINCT FROM NEW.final_score THEN
                RAISE EXCEPTION 'Score must retain exact policy and result' USING ERRCODE = '23514';
            END IF;
            FOREACH component_name IN ARRAY ARRAY['DEADHEAD','MARGIN','ON_TIME','HOS'] LOOP
                component := NEW.explanation #> ARRAY['score','components',component_name];
                contribution := (component ->> 'contribution')::numeric;
                weight_value := (component ->> 'weight')::numeric;
                IF component ->> 'rawValue' IS NULL OR component ->> 'rawUnit' IS NULL OR contribution IS NULL
                    OR scale(contribution) <> 8 OR weight_value IS NULL
                    OR weight_value IS DISTINCT FROM (policy #>> ARRAY['weights',component_name])::numeric
                    OR scale(weight_value) <> 6 OR component ->> 'normalizedUtility' IS NULL
                    OR scale((component ->> 'normalizedUtility')::numeric) <> 6
                    OR (component ->> 'normalizedUtility')::numeric < 0 OR (component ->> 'normalizedUtility')::numeric > 1 THEN
                    RAISE EXCEPTION 'Complete exact-precision component audit required' USING ERRCODE = '23514';
                END IF;
                total := total + contribution;
                IF contribution IS DISTINCT FROM optimization_half_even_8((component ->> 'normalizedUtility')::numeric * weight_value) THEN
                    RAISE EXCEPTION 'Contribution must follow optimizer HALF_EVEN policy' USING ERRCODE = '23514';
                END IF;
            END LOOP;
            IF NEW.final_score IS DISTINCT FROM total THEN
                RAISE EXCEPTION 'Final score must equal persisted contributions' USING ERRCODE = '23514';
            END IF;
        ELSIF NEW.explanation -> 'score' IS NOT NULL AND NEW.explanation -> 'score' <> 'null'::jsonb THEN
            RAISE EXCEPTION 'Infeasible candidates cannot be scored' USING ERRCODE = '23514';
        END IF;
    END IF;
    RETURN NEW;
END;
$_$;


--
-- Name: guard_optimization_immutable_audit(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_optimization_immutable_audit() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'Published optimization policy/run/candidate facts are immutable' USING ERRCODE = '23514';
END;
$$;


--
-- Name: guard_optimization_owned_assignment(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_optimization_owned_assignment() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    PERFORM id FROM employees WHERE id=NEW.driver_id FOR NO KEY UPDATE;
    IF TG_OP='UPDATE' AND EXISTS(SELECT 1 FROM optimization_acceptances WHERE driver_assignment_id=OLD.id)
       AND (NEW.driver_id IS DISTINCT FROM OLD.driver_id OR NEW.trip_id IS DISTINCT FROM OLD.trip_id
            OR NEW.effective_from IS DISTINCT FROM OLD.effective_from OR NEW.assignment_type IS DISTINCT FROM OLD.assignment_type) THEN
        RAISE EXCEPTION 'Accepted assignment identity/history cannot be rewritten' USING ERRCODE='23514';
    END IF;
    IF EXISTS (SELECT 1 FROM optimization_acceptances accepted
        JOIN optimization_runs run ON run.id=accepted.run_id JOIN trip_driver_assignments held ON held.id=accepted.driver_assignment_id
        WHERE accepted.driver_id=NEW.driver_id AND held.id<>NEW.id
          AND NEW.effective_from<run.planning_until AND (NEW.effective_to IS NULL OR NEW.effective_to>run.created_at)
          AND (held.effective_to IS NULL OR held.effective_to>NEW.effective_from)) THEN
        RAISE EXCEPTION 'Assignment overlaps an accepted optimization resource claim' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: guard_optimization_owned_truck(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_optimization_owned_truck() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.truck_id IS NOT NULL THEN
        PERFORM id FROM trucks WHERE id=NEW.truck_id FOR NO KEY UPDATE;
    END IF;
    IF NEW.truck_id IS DISTINCT FROM OLD.truck_id AND EXISTS (
        SELECT 1 FROM optimization_acceptances accepted JOIN optimization_runs run ON run.id=accepted.run_id
        JOIN trip_driver_assignments held ON held.id=accepted.driver_assignment_id
        WHERE run.planning_until>CURRENT_TIMESTAMP AND (held.effective_to IS NULL OR held.effective_to>CURRENT_TIMESTAMP)
          AND (accepted.trip_id=NEW.id OR (NEW.truck_id=accepted.truck_id AND accepted.trip_id<>NEW.id))) THEN
        RAISE EXCEPTION 'Truck mutation conflicts with an active accepted optimization claim' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: guard_optimization_qualified_forecast_complete(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_optimization_qualified_forecast_complete() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE evidence optimization_qualified_inputs%ROWTYPE;
DECLARE forecast JSONB;
DECLARE item JSONB;
DECLARE required TEXT[] := ARRAY['FUEL','DRIVER','TOLL'];
DECLARE required_category TEXT;
DECLARE links BIGINT;
BEGIN
    IF TG_TABLE_NAME = 'optimization_qualified_inputs' THEN
        SELECT * INTO evidence FROM optimization_qualified_inputs WHERE id = NEW.id;
    ELSE
        SELECT * INTO evidence FROM optimization_qualified_inputs WHERE id = NEW.qualified_input_id;
    END IF;
    IF evidence.input_kind <> 'FORECAST_COST' THEN RETURN NULL; END IF;
    forecast := evidence.payload -> 'forecast';
    IF jsonb_typeof(forecast -> 'costs') IS DISTINCT FROM 'array'
        OR jsonb_typeof(forecast -> 'accessorialApplicable') IS DISTINCT FROM 'boolean'
        OR jsonb_typeof(forecast -> 'permitApplicable') IS DISTINCT FROM 'boolean'
        OR evidence.payload -> 'capacity' IS DISTINCT FROM 'null'::jsonb
        OR evidence.payload -> 'qualification' IS DISTINCT FROM 'null'::jsonb THEN
        RAISE EXCEPTION 'Explicit complete forecast payload and conditional applicability required' USING ERRCODE = '23514';
    END IF;
    IF (forecast ->> 'accessorialApplicable')::boolean THEN required := array_append(required,'ACCESSORIAL'); END IF;
    IF (forecast ->> 'permitApplicable')::boolean THEN required := array_append(required,'PERMIT'); END IF;
    SELECT count(*) INTO links FROM optimization_qualified_forecast_costs WHERE qualified_input_id = evidence.id;
    IF links <> jsonb_array_length(forecast -> 'costs') THEN
        RAISE EXCEPTION 'All frozen forecast lines must have exact ledger references' USING ERRCODE = '23514';
    END IF;
    FOREACH required_category IN ARRAY required LOOP
        IF NOT EXISTS (SELECT 1 FROM optimization_qualified_forecast_costs WHERE qualified_input_id=evidence.id AND category=required_category) THEN
            RAISE EXCEPTION 'Required forecast category is missing' USING ERRCODE = '23514';
        END IF;
    END LOOP;
    FOR item IN SELECT value FROM jsonb_array_elements(forecast -> 'costs') LOOP
        IF NOT EXISTS (SELECT 1 FROM optimization_qualified_forecast_costs l WHERE l.qualified_input_id=evidence.id
            AND l.cost_id=(item ->> 'costId')::uuid AND l.ledger_version=(item ->> 'ledgerVersion')::bigint
            AND l.category=item ->> 'category' AND l.amount=(item ->> 'amount')::numeric AND l.currency=item ->> 'currency')
            OR NOT (item ->> 'category' = ANY(required))
            OR item ->> 'costBasis' IS DISTINCT FROM 'ESTIMATE' OR item ->> 'status' IS DISTINCT FROM 'APPROVED'
            OR item ->> 'approvedBy' IS NULL OR item ->> 'approvedAt' IS NULL
            OR length(btrim(coalesce(item ->> 'forecastPolicyCode',''))) = 0
            OR coalesce((item ->> 'forecastPolicyVersion')::integer,0) <= 0 THEN
            RAISE EXCEPTION 'Frozen forecast line must reconcile with approved variable ledger input' USING ERRCODE = '23514';
        END IF;
        IF (item ->> 'amount')::numeric = 0 AND (item #>> '{zeroEvidence,reasonCode}' IS DISTINCT FROM 'ZERO_COST_CONFIRMED'
            OR length(btrim(coalesce(item #>> '{zeroEvidence,reason}',''))) = 0
            OR item #>> '{zeroEvidence,confirmedBy}' IS DISTINCT FROM evidence.captured_by::text
            OR (item #>> '{zeroEvidence,confirmedAt}')::timestamptz IS DISTINCT FROM evidence.captured_at) THEN
            RAISE EXCEPTION 'Zero forecast requires explicit source capture actor/time/reason evidence' USING ERRCODE = '23514';
        END IF;
    END LOOP;
    RETURN NULL;
END;
$$;


--
-- Name: guard_optimization_qualified_input(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_optimization_qualified_input() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE prior optimization_qualified_inputs%ROWTYPE;
DECLARE registered JSONB;
DECLARE row_source JSONB;
DECLARE cost shipment_costs%ROWTYPE;
BEGIN
    IF TG_TABLE_NAME = 'optimization_qualified_inputs' THEN
        IF NOT EXISTS (SELECT 1 FROM trip_stops WHERE load_id = NEW.load_id AND trip_id = NEW.trip_id) THEN
            RAISE EXCEPTION 'Qualified input must reference the actual Load/Trip context' USING ERRCODE = '23514';
        END IF;
        SELECT eligibility_source_policy #> ARRAY['qualifiedSources',NEW.input_kind] INTO registered
            FROM optimization_policy_versions WHERE id = NEW.policy_id;
        row_source := jsonb_build_object('type',NEW.source_type,'reference',NEW.source_reference,'version',NEW.source_version,'classification',NEW.source_class);
        IF registered IS NULL OR NOT registered @> jsonb_build_array(row_source) THEN
            RAISE EXCEPTION 'Qualified input requires explicit registered source and version' USING ERRCODE = '23514';
        END IF;
        IF NEW.supersedes_input_id IS NULL THEN
            IF NEW.evidence_version <> 1 THEN RAISE EXCEPTION 'Initial evidence version must be one' USING ERRCODE = '23514'; END IF;
        ELSE
            SELECT * INTO prior FROM optimization_qualified_inputs WHERE id = NEW.supersedes_input_id FOR UPDATE;
            IF prior.load_id IS DISTINCT FROM NEW.load_id OR prior.trip_id IS DISTINCT FROM NEW.trip_id
                OR prior.driver_id IS DISTINCT FROM NEW.driver_id OR prior.truck_id IS DISTINCT FROM NEW.truck_id
                OR prior.input_kind IS DISTINCT FROM NEW.input_kind OR NEW.evidence_version <> prior.evidence_version + 1
                OR NEW.captured_at < prior.captured_at THEN
                RAISE EXCEPTION 'Source correction must preserve context and append a version' USING ERRCODE = '23514';
            END IF;
        END IF;
    ELSE
        SELECT * INTO prior FROM optimization_qualified_inputs WHERE id = NEW.qualified_input_id;
        SELECT * INTO cost FROM shipment_costs WHERE id = NEW.cost_id FOR UPDATE;
        IF prior.input_kind IS DISTINCT FROM 'FORECAST_COST' OR cost.load_id IS DISTINCT FROM prior.load_id
            OR (cost.trip_id IS NOT NULL AND cost.trip_id <> prior.trip_id)
            OR (cost.driver_id IS NOT NULL AND cost.driver_id <> prior.driver_id)
            OR (cost.truck_id IS NOT NULL AND cost.truck_id <> prior.truck_id)
            OR cost.cost_basis IS DISTINCT FROM 'ESTIMATE' OR cost.status IS DISTINCT FROM 'APPROVED'
            OR cost.approved_by IS NULL OR cost.approved_at IS NULL
            OR cost.version IS DISTINCT FROM NEW.ledger_version OR cost.category IS DISTINCT FROM NEW.category
            OR cost.amount IS DISTINCT FROM NEW.amount OR cost.currency IS DISTINCT FROM NEW.currency
            OR prior.unit IS DISTINCT FROM NEW.currency THEN
            RAISE EXCEPTION 'Only exact approved candidate-specific estimate ledger facts may be qualified' USING ERRCODE = '23514';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: guard_payment_command_state(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_payment_command_state() RETURNS trigger
    LANGUAGE plpgsql
    AS $_$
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
               NEW.input_hash,NEW.input_hash_version,NEW.tenant_id,NEW.recorded_by_user_id,NEW.recorded_at,
               NEW.stripe_payment_method_id,NEW.stripe_payment_intent_id,
               NEW.billing_address_line1,NEW.billing_address_line2,NEW.billing_address_city,
               NEW.billing_address_state,NEW.billing_address_zip_code,NEW.billing_address_country,
               NEW.created_at,NEW.created_by)
           IS DISTINCT FROM
           ROW(OLD.id,OLD.invoice_id,OLD.amount_amount,OLD.amount_currency,OLD.idempotency_key,
               OLD.input_hash,OLD.input_hash_version,OLD.tenant_id,OLD.recorded_by_user_id,OLD.recorded_at,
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
END $_$;


--
-- Name: guard_payment_event_history(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_payment_event_history() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE p payments%ROWTYPE;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        RAISE EXCEPTION 'PAYMENT_AUDIT_IMMUTABLE' USING ERRCODE='23514';
    END IF;
    SELECT * INTO p FROM payments WHERE id=NEW.payment_id;
    IF NOT FOUND OR NEW.payment_version IS DISTINCT FROM p.version
       OR ROW(NEW.new_status,NEW.new_description,NEW.new_reference_number)
          IS DISTINCT FROM ROW(p.status,p.description,p.reference_number)
       OR (NEW.command_type='CREATE' AND NEW.actor_id IS DISTINCT FROM p.recorded_by_user_id) THEN
        RAISE EXCEPTION 'PAYMENT_AUDIT_STATE_MISMATCH' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;


--
-- Name: guard_rated_invoice_line(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_rated_invoice_line() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE v invoices; original invoice_line_items; reserved_amount NUMERIC; reserved_tax NUMERIC; reserved_quantity NUMERIC;
BEGIN
    IF TG_OP IN ('UPDATE','DELETE') THEN
        SELECT * INTO v FROM invoices WHERE id=OLD.invoice_id FOR UPDATE;
        IF v.invoice_purpose IS NOT NULL AND v.status<>'DRAFT' THEN
            RAISE EXCEPTION 'Issued invoice lines cannot be edited, deleted or moved' USING ERRCODE='23514';
        END IF;
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    SELECT * INTO v FROM invoices WHERE id=NEW.invoice_id FOR UPDATE;
    IF v.invoice_purpose IS NULL THEN RETURN NEW; END IF;
    IF v.status<>'DRAFT' THEN RAISE EXCEPTION 'Cannot attach lines to issued invoice' USING ERRCODE='23514'; END IF;
    IF NEW.amount_amount<0 OR NEW.tax_amount<0 OR NEW.rating_source_id IS NULL
       OR NEW.amount_currency<>v.subtotal_currency OR NEW.quantity<=0
       OR NEW.amount_amount IN ('NaN','Infinity','-Infinity') OR NEW.tax_amount IN ('NaN','Infinity','-Infinity') THEN
        RAISE EXCEPTION 'Invalid rated invoice financial line' USING ERRCODE='23514';
    END IF;
    IF v.invoice_purpose='SUPPLEMENTAL' AND (NEW.type<>'ACCESSORIAL' OR NEW.amount_amount<=0) THEN
        RAISE EXCEPTION 'Supplemental must be approved positive incremental charge, not base freight/FSC' USING ERRCODE='23514';
    END IF;
    IF v.invoice_purpose='CREDIT' THEN
        SELECT * INTO original FROM invoice_line_items WHERE id=NEW.credited_line_id FOR UPDATE;
        IF original.id IS NULL OR original.invoice_id<>v.parent_invoice_id OR NEW.rating_source_id<>original.id
           OR NEW.type<>'CREDIT' OR NEW.amount_amount<=0
           OR NEW.credited_quantity IS NOT NULL AND (NEW.credited_quantity<=0 OR NEW.credited_quantity IN ('NaN','Infinity','-Infinity')) THEN
            RAISE EXCEPTION 'Credit requires explicit original parent line/positive amount/quantity evidence' USING ERRCODE='23514';
        END IF;
        SELECT COALESCE(sum(amount_amount),0),COALESCE(sum(tax_amount),0),COALESCE(sum(credited_quantity),0)
        INTO reserved_amount,reserved_tax,reserved_quantity FROM invoice_line_items
        WHERE credited_line_id=original.id AND id<>NEW.id;
        IF reserved_amount+NEW.amount_amount>original.amount_amount OR reserved_tax+NEW.tax_amount>original.tax_amount
           OR NEW.credited_quantity IS NOT NULL AND reserved_quantity+NEW.credited_quantity>original.quantity THEN
            RAISE EXCEPTION 'Cumulative reserved/issued credit exceeds original line amount/tax/quantity' USING ERRCODE='23514';
        END IF;
    ELSIF NEW.credited_line_id IS NOT NULL OR NEW.credited_quantity IS NOT NULL THEN
        RAISE EXCEPTION 'Only CREDIT may carry credited line evidence' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;


--
-- Name: guard_settlement_billing_adjustment(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.guard_settlement_billing_adjustment() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE p settlements; d invoices; l settlement_lines; child settlements;
BEGIN
    SELECT * INTO p FROM settlements WHERE id=NEW.original_settlement_id FOR UPDATE;
    SELECT * INTO d FROM invoices WHERE id=NEW.affected_document_id;
    SELECT * INTO l FROM settlement_lines WHERE id=NEW.original_line_id;
    IF p.settlement_type<>'ORIGINAL' OR p.status NOT IN ('LOCKED','PAYMENT_SCHEDULED','PAID')
       OR l.settlement_id<>p.id OR l.line_type<>'REVENUE_PERCENT' OR l.load_id<>d.load_id
       OR d.invoice_purpose IS NULL OR d.status NOT IN ('ISSUED','SENT','PARTIALLY_PAID','PAID')
       OR l.business_date IS DISTINCT FROM NEW.earning_date OR p.currency<>d.subtotal_currency THEN
        RAISE EXCEPTION 'Invalid frozen settlement/billing correction identity' USING ERRCODE='23514';
    END IF;
    IF NEW.adjustment_settlement_id IS NOT NULL THEN
        SELECT * INTO child FROM settlements WHERE id=NEW.adjustment_settlement_id;
        IF child.parent_settlement_id IS DISTINCT FROM p.id OR child.settlement_type<>'ADJUSTMENT'
           OR child.currency<>p.currency OR child.settlement_net<>NEW.pay_delta THEN
            RAISE EXCEPTION 'Billing pay delta must reference exact append-only adjustment' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;


--
-- Name: lower(bytea); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.lower(bytea) RETURNS text
    LANGUAGE sql IMMUTABLE
    AS $_$
SELECT lower(convert_from($1, 'UTF8'));
$_$;


--
-- Name: optimization_half_even_8(numeric); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.optimization_half_even_8(value numeric) RETURNS numeric
    LANGUAGE sql IMMUTABLE STRICT
    AS $$
    SELECT round((trunc(value * 100000000) + CASE
        WHEN value * 100000000 - trunc(value * 100000000) > 0.5
          OR (value * 100000000 - trunc(value * 100000000) = 0.5
              AND mod(trunc(value * 100000000), 2) = 1) THEN 1 ELSE 0 END) / 100000000, 8)
$$;


--
-- Name: protect_driver_settlement_calculation_snapshot(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_driver_settlement_calculation_snapshot() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF OLD.entity_type='DRIVER_SETTLEMENT' THEN
        RAISE EXCEPTION 'Driver settlement calculation history is immutable; append an audited snapshot' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;


--
-- Name: protect_invoice_billing_command(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_invoice_billing_command() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'Invoice command audit is immutable' USING ERRCODE='23514';
END $$;


--
-- Name: protect_invoice_tax_assessment(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_invoice_tax_assessment() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP <> 'INSERT' THEN
        RAISE EXCEPTION 'Tax assessment is immutable' USING ERRCODE = '23514';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM loads WHERE id=NEW.load_id AND customer_id=NEW.customer_id) THEN
        RAISE EXCEPTION 'Tax assessment Load/customer mismatch' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END $$;


--
-- Name: protect_locked_payroll_item(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_locked_payroll_item() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    parent_status VARCHAR;
    valid_no_payment_transition BOOLEAN;
BEGIN
    valid_no_payment_transition := TG_OP = 'UPDATE'
        AND OLD.status IN ('CALCULATED','SCHEDULED')
        AND NEW.status = 'NO_PAYMENT_REQUIRED'
        AND NEW.net_amount = 0
        AND NEW.no_payment_required_at IS NOT NULL
        AND NEW.no_payment_required_by IS NOT NULL
        AND NEW.no_payment_reason_code IN ('ZERO_NET_PAY','FULLY_OFFSET_BY_DEDUCTIONS','MANUAL_ADJUSTMENT_ZERO_BALANCE')
        AND NEW.no_payment_reason IS NOT NULL AND length(btrim(NEW.no_payment_reason)) > 0
        AND NOT EXISTS (SELECT 1 FROM payroll_payments p WHERE p.payroll_run_item_id = OLD.id);

    IF TG_OP IN ('UPDATE','DELETE') THEN
        SELECT status INTO parent_status FROM payroll_runs WHERE id = OLD.payroll_run_id FOR UPDATE;
        IF parent_status IN ('LOCKED','PAYMENT_SCHEDULED','COMPLETED') THEN
            IF TG_OP = 'DELETE' THEN RAISE EXCEPTION 'Locked payroll item cannot be deleted'; END IF;
            IF (to_jsonb(OLD) - ARRAY['status','version','no_payment_required_at','no_payment_required_by','no_payment_reason_code','no_payment_reason'])
               IS DISTINCT FROM
               (to_jsonb(NEW) - ARRAY['status','version','no_payment_required_at','no_payment_required_by','no_payment_reason_code','no_payment_reason']) THEN
                RAISE EXCEPTION 'Locked payroll item money and snapshot are immutable';
            END IF;
            IF ROW(OLD.no_payment_required_at,OLD.no_payment_required_by,OLD.no_payment_reason_code,OLD.no_payment_reason)
               IS DISTINCT FROM ROW(NEW.no_payment_required_at,NEW.no_payment_required_by,NEW.no_payment_reason_code,NEW.no_payment_reason)
               AND NOT valid_no_payment_transition THEN
                RAISE EXCEPTION 'No-payment audit is immutable after disposition';
            END IF;
            IF NEW.status IS DISTINCT FROM OLD.status AND NOT (
                (OLD.status IN ('CALCULATED','SCHEDULED','PAYMENT_FAILED') AND NEW.status = 'PAYMENT_PENDING')
                OR (OLD.status = 'PAYMENT_PENDING' AND NEW.status IN ('PAID','PAYMENT_FAILED'))
                OR valid_no_payment_transition
                OR (OLD.status = 'PAYMENT_FAILED' AND NEW.status = 'PAID' AND EXISTS (
                    SELECT 1 FROM payroll_payments p
                    JOIN payroll_payment_events e ON e.payment_id = p.id
                    WHERE p.payroll_run_item_id = OLD.id AND p.status = 'SUCCEEDED'
                      AND e.source_type = 'BANK' AND e.status = 'APPLIED' AND e.outcome = 'SUCCEEDED'
                      AND e.resolves_event_id IS NOT NULL AND e.amount = p.amount
                      AND e.currency = p.currency AND e.provider_reference = p.provider_reference
                ))
            ) THEN RAISE EXCEPTION 'Payroll item payment workflow invalid'; END IF;
        END IF;
    END IF;

    IF NEW.status = 'NO_PAYMENT_REQUIRED' AND NOT valid_no_payment_transition
       AND (TG_OP = 'INSERT' OR OLD.status <> 'NO_PAYMENT_REQUIRED') THEN
        RAISE EXCEPTION 'No-payment disposition requires zero net, actor, reason and no payment attempts';
    END IF;
    IF TG_OP IN ('INSERT','UPDATE') THEN
        SELECT status INTO parent_status FROM payroll_runs WHERE id = NEW.payroll_run_id FOR UPDATE;
        IF parent_status IN ('LOCKED','PAYMENT_SCHEDULED','COMPLETED')
           AND (TG_OP = 'INSERT' OR NEW.payroll_run_id <> OLD.payroll_run_id) THEN
            RAISE EXCEPTION 'Cannot attach item to locked payroll';
        END IF;
    END IF;
    IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;


--
-- Name: protect_locked_payroll_run(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_locked_payroll_run() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP = 'DELETE' AND OLD.status IN ('LOCKED','PAYMENT_SCHEDULED','COMPLETED') THEN
        RAISE EXCEPTION 'Locked or completed payroll cannot be deleted';
    END IF;
    IF TG_OP = 'UPDATE' AND OLD.status IN ('LOCKED','PAYMENT_SCHEDULED','COMPLETED') THEN
        IF (to_jsonb(OLD) - ARRAY['status','paid_at','completed_at','completed_by','completion_source','version'])
           IS DISTINCT FROM
           (to_jsonb(NEW) - ARRAY['status','paid_at','completed_at','completed_by','completion_source','version']) THEN
            RAISE EXCEPTION 'Locked payroll financial inputs and audit are immutable';
        END IF;
        IF ROW(OLD.completed_at, OLD.completed_by, OLD.completion_source)
           IS DISTINCT FROM ROW(NEW.completed_at, NEW.completed_by, NEW.completion_source)
           AND NOT (OLD.status <> 'COMPLETED' AND NEW.status = 'COMPLETED'
                    AND NEW.completed_at IS NOT NULL AND NEW.completion_source IS NOT NULL) THEN
            RAISE EXCEPTION 'Payroll completion audit can only be written with terminal completion';
        END IF;
        IF NEW.status IS DISTINCT FROM OLD.status AND NOT (
            (OLD.status = 'LOCKED' AND NEW.status = 'PAYMENT_SCHEDULED')
            OR (OLD.status IN ('LOCKED','PAYMENT_SCHEDULED') AND NEW.status = 'COMPLETED')
        ) THEN
            RAISE EXCEPTION 'Payroll cannot be reopened, skipped, or changed after completion';
        END IF;
    END IF;
    IF TG_OP = 'UPDATE' AND NEW.status = 'COMPLETED' AND OLD.status <> 'COMPLETED'
       AND EXISTS (SELECT 1 FROM payroll_run_items
                    WHERE payroll_run_id = NEW.id
                      AND status NOT IN ('PAID','NO_PAYMENT_REQUIRED')) THEN
        RAISE EXCEPTION 'Payroll run can complete only when every item is paid or requires no payment';
    END IF;
    IF TG_OP = 'UPDATE' AND NEW.status = 'COMPLETED' AND OLD.status NOT IN ('COMPLETED','PAID')
       AND OLD.status NOT IN ('LOCKED','PAYMENT_SCHEDULED') THEN
        RAISE EXCEPTION 'Only a locked or payment-scheduled payroll run can complete';
    END IF;
    IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;


--
-- Name: protect_locked_settlement(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_locked_settlement() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF OLD.status IN ('LOCKED','PAYMENT_SCHEDULED','PAID') THEN
        IF TG_OP = 'DELETE' THEN RAISE EXCEPTION 'Locked settlement cannot be deleted'; END IF;
        IF ROW(OLD.driver_id,OLD.pay_period_id,OLD.settlement_type,OLD.parent_settlement_id,OLD.sequence_number,
               OLD.pay_policy_id,OLD.pay_policy_version,OLD.currency,OLD.mileage_pay,OLD.load_pay,OLD.percentage_pay,
               OLD.hourly_pay,OLD.accessorial_pay,OLD.bonus_amount,OLD.reimbursement_amount,OLD.deduction_amount,
               OLD.gross_earnings,OLD.settlement_net,OLD.eligible_miles,OLD.loaded_miles,OLD.empty_miles,OLD.eligible_hours,
               OLD.calculation_snapshot_id,OLD.request_key,OLD.locked_at,OLD.locked_by,OLD.validation_reason,
               OLD.settlement_number,OLD.calculated_at,OLD.reviewed_at,OLD.reviewed_by,OLD.approved_at,OLD.approved_by)
          IS DISTINCT FROM ROW(NEW.driver_id,NEW.pay_period_id,NEW.settlement_type,NEW.parent_settlement_id,NEW.sequence_number,
               NEW.pay_policy_id,NEW.pay_policy_version,NEW.currency,NEW.mileage_pay,NEW.load_pay,NEW.percentage_pay,
               NEW.hourly_pay,NEW.accessorial_pay,NEW.bonus_amount,NEW.reimbursement_amount,NEW.deduction_amount,
               NEW.gross_earnings,NEW.settlement_net,NEW.eligible_miles,NEW.loaded_miles,NEW.empty_miles,NEW.eligible_hours,
               NEW.calculation_snapshot_id,NEW.request_key,NEW.locked_at,NEW.locked_by,NEW.validation_reason,
               NEW.settlement_number,NEW.calculated_at,NEW.reviewed_at,NEW.reviewed_by,NEW.approved_at,NEW.approved_by)
        THEN RAISE EXCEPTION 'Locked settlement financial inputs are immutable'; END IF;
        IF NEW.status <> OLD.status AND NOT
            ((OLD.status='LOCKED' AND NEW.status='PAYMENT_SCHEDULED') OR (OLD.status='PAYMENT_SCHEDULED' AND NEW.status='PAID'))
        THEN RAISE EXCEPTION 'Locked settlement cannot be unlocked or skip payment workflow'; END IF;
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;


--
-- Name: protect_locked_settlement_line(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_locked_settlement_line() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE locked_parent boolean;
BEGIN
    IF TG_OP IN ('UPDATE','DELETE') THEN
        SELECT status IN ('LOCKED','PAYMENT_SCHEDULED','PAID') INTO locked_parent FROM settlements WHERE id=OLD.settlement_id FOR UPDATE;
        IF locked_parent THEN RAISE EXCEPTION 'Locked settlement lines are immutable'; END IF;
    END IF;
    IF TG_OP IN ('INSERT','UPDATE') THEN
        SELECT status IN ('LOCKED','PAYMENT_SCHEDULED','PAID') INTO locked_parent FROM settlements WHERE id=NEW.settlement_id FOR UPDATE;
        IF locked_parent THEN RAISE EXCEPTION 'Cannot attach lines to locked settlement'; END IF;
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;


--
-- Name: protect_payroll_calculation_snapshot(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_payroll_calculation_snapshot() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
 IF OLD.entity_type IN ('PAYROLL_RUN','PAYROLL_ITEM') THEN RAISE EXCEPTION 'Payroll calculation snapshots are append-only'; END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; END IF; RETURN NEW;
END $$;


--
-- Name: protect_payroll_configuration_version(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_payroll_configuration_version() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP = 'UPDATE' AND OLD.active = true AND NEW.active = false THEN
    RETURN NEW;
  END IF;
  RAISE EXCEPTION 'Payroll configuration version is immutable; append a new version';
END;
$$;


--
-- Name: protect_payroll_payment_attempt(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_payroll_payment_attempt() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Payroll payment attempts are immutable history';
    END IF;

    IF ROW(OLD.id, OLD.payroll_run_item_id, OLD.attempt_number, OLD.idempotency_key, OLD.payment_method,
           OLD.amount, OLD.currency, OLD.provider_key, OLD.destination_reference, OLD.request_snapshot_json,
           OLD.scheduled_at, OLD.scheduled_by, OLD.created_at)
       IS DISTINCT FROM
       ROW(NEW.id, NEW.payroll_run_item_id, NEW.attempt_number, NEW.idempotency_key, NEW.payment_method,
           NEW.amount, NEW.currency, NEW.provider_key, NEW.destination_reference, NEW.request_snapshot_json,
           NEW.scheduled_at, NEW.scheduled_by, NEW.created_at) THEN
        RAISE EXCEPTION 'Payroll payment financial inputs are immutable';
    END IF;

    IF OLD.provider_reference IS NOT NULL
       AND OLD.provider_reference IS DISTINCT FROM NEW.provider_reference
       AND NOT EXISTS (
            SELECT 1 FROM payroll_payment_events e
             WHERE e.payment_id = OLD.id
               AND e.source_type = 'BANK'
               AND e.status = 'APPLIED'
               AND e.provider_reference = NEW.provider_reference
               AND e.resolves_event_id IS NOT NULL) THEN
        RAISE EXCEPTION 'Payroll payment reference cannot change without resolved bank evidence';
    END IF;

    IF NEW.status <> OLD.status AND NOT (
        (OLD.status = 'SCHEDULED' AND NEW.status IN ('PROCESSING', 'SUCCEEDED', 'FAILED', 'CANCELLED'))
        OR (OLD.status IN ('SUBMITTED', 'PROCESSING') AND NEW.status IN ('SUCCEEDED', 'FAILED', 'RECONCILIATION_REQUIRED'))
        OR (OLD.status = 'FAILED' AND NEW.status IN ('RECONCILIATION_REQUIRED', 'SUCCEEDED'))
    ) THEN
        RAISE EXCEPTION 'Payroll payment workflow invalid';
    END IF;

    IF OLD.status = 'FAILED' AND NEW.status = 'SUCCEEDED' AND NOT EXISTS (
        SELECT 1 FROM payroll_payment_events e
         WHERE e.payment_id = OLD.id
           AND e.source_type = 'BANK'
           AND e.status = 'APPLIED'
           AND e.outcome = 'SUCCEEDED'
           AND e.resolves_event_id IS NOT NULL
           AND e.amount = OLD.amount
           AND e.currency = OLD.currency
           AND e.provider_reference = NEW.provider_reference) THEN
        RAISE EXCEPTION 'Failed payment can succeed only with matching resolved bank evidence';
    END IF;

    IF OLD.status = 'SUCCEEDED' AND to_jsonb(OLD) IS DISTINCT FROM to_jsonb(NEW) THEN
        RAISE EXCEPTION 'Successful payment evidence is immutable';
    END IF;
    RETURN NEW;
END $$;


--
-- Name: protect_payroll_settlement_claim(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_payroll_settlement_claim() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN RAISE EXCEPTION 'Payroll settlement source claim is immutable'; END $$;


--
-- Name: protect_rated_invoice_history(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_rated_invoice_history() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP='DELETE' AND OLD.invoice_purpose IS NOT NULL THEN
        RAISE EXCEPTION 'Rated financial invoice history cannot be deleted' USING ERRCODE='23514';
    END IF;
    IF TG_OP='UPDATE' AND OLD.invoice_purpose IS NOT NULL THEN
        IF NEW.invoice_purpose IS DISTINCT FROM OLD.invoice_purpose
           OR NEW.load_id IS DISTINCT FROM OLD.load_id OR NEW.customer_id IS DISTINCT FROM OLD.customer_id
           OR NEW.subtotal_currency IS DISTINCT FROM OLD.subtotal_currency
           OR NEW.economic_sign IS DISTINCT FROM OLD.economic_sign
           OR NEW.parent_invoice_id IS DISTINCT FROM OLD.parent_invoice_id
           OR NEW.billing_chain_id IS DISTINCT FROM OLD.billing_chain_id THEN
            RAISE EXCEPTION 'Invoice business identity is immutable' USING ERRCODE='23514';
        END IF;
        IF OLD.status<>'DRAFT' AND (
           NEW.status NOT IN ('ISSUED','SENT','PARTIALLY_PAID','PAID')
           OR ROW(NEW.subtotal_amount,NEW.tax_total_amount,NEW.total_amount,NEW.rating_snapshot_id,
                  NEW.tax_requirement,NEW.tax_decision,NEW.tax_assessment_id,NEW.billing_command_id)
              IS DISTINCT FROM ROW(OLD.subtotal_amount,OLD.tax_total_amount,OLD.total_amount,OLD.rating_snapshot_id,
                  OLD.tax_requirement,OLD.tax_decision,OLD.tax_assessment_id,OLD.billing_command_id)) THEN
            RAISE EXCEPTION 'Issued invoice financial history is immutable' USING ERRCODE='23514';
        END IF;
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;


--
-- Name: protect_used_driver_pay_policy(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.protect_used_driver_pay_policy() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM settlements WHERE pay_policy_id=OLD.id) THEN
        RAISE EXCEPTION 'Referenced driver pay policy version is immutable; append a new version';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;


--
-- Name: reconcile_billing_chain(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reconcile_billing_chain() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE v invoices; p invoices; c invoice_billing_commands; s accepted_rating_snapshots;
        credit_subtotal NUMERIC; credit_tax NUMERIC; valid_count INTEGER; evidence_count INTEGER;
BEGIN
    IF TG_TABLE_NAME='invoice_rebill_credit_evidence' THEN
        SELECT * INTO v FROM invoices WHERE id=NEW.rebill_invoice_id;
    ELSE SELECT * INTO v FROM invoices WHERE id=NEW.id; END IF;
    IF v.id IS NULL OR v.invoice_purpose IS NULL THEN RETURN NULL; END IF;
    SELECT * INTO c FROM invoice_billing_commands WHERE id=v.billing_command_id;
    IF (c.outcome->>'purpose') IS DISTINCT FROM v.invoice_purpose
       OR (c.outcome->>'economicSign')::INTEGER IS DISTINCT FROM v.economic_sign
       OR (c.outcome->>'snapshotId')::UUID IS DISTINCT FROM v.rating_snapshot_id
       OR (c.outcome->>'parentInvoiceId')::UUID IS DISTINCT FROM v.parent_invoice_id
       OR (c.outcome->>'billingChainId')::UUID IS DISTINCT FROM v.billing_chain_id THEN
        RAISE EXCEPTION 'Command financial identity does not match invoice' USING ERRCODE='23514';
    END IF;
    IF v.invoice_purpose<>'CREDIT' THEN
        SELECT * INTO s FROM accepted_rating_snapshots WHERE id=v.rating_snapshot_id;
        IF v.invoice_purpose IN ('PRIMARY','REBILL') AND (
           v.subtotal_amount<>s.subtotal OR
           (SELECT count(*) FROM invoice_line_items WHERE invoice_id=v.id)<>jsonb_array_length(s.calculation->'lines')) THEN
            RAISE EXCEPTION 'Primary/rebill must preserve complete accepted rating lines' USING ERRCODE='23514';
        END IF;
        IF EXISTS(SELECT 1 FROM invoice_line_items l WHERE l.invoice_id=v.id AND NOT EXISTS(
           SELECT 1 FROM jsonb_array_elements(s.calculation->'lines') x WHERE x->>'componentType'=l.type
             AND (x->>'sourceId')::UUID=l.rating_source_id AND (x->>'amount')::NUMERIC=l.amount_amount)) THEN
            RAISE EXCEPTION 'Invoice line does not match accepted source/amount' USING ERRCODE='23514';
        END IF;
        IF EXISTS(SELECT 1 FROM invoice_line_items l WHERE l.invoice_id=v.id AND l.type='ACCESSORIAL' AND NOT EXISTS(
           SELECT 1 FROM invoice_charge_claims q WHERE q.charge_id=l.rating_source_id AND (
             q.invoice_id=v.id OR v.invoice_purpose='REBILL' AND EXISTS(
               SELECT 1 FROM invoice_line_items original WHERE original.invoice_id=v.parent_invoice_id
                 AND original.type='ACCESSORIAL' AND original.rating_source_id=q.charge_id
                 AND EXISTS(SELECT 1 FROM invoices claim_owner WHERE claim_owner.id=q.invoice_id
                   AND claim_owner.billing_chain_id=v.billing_chain_id))))) THEN
            RAISE EXCEPTION 'Approved charge lacks safe billing claim' USING ERRCODE='23514';
        END IF;
    END IF;
    IF v.invoice_purpose='REBILL' THEN
        SELECT * INTO p FROM invoices WHERE id=v.parent_invoice_id;
        SELECT count(*) INTO evidence_count FROM invoice_rebill_credit_evidence WHERE rebill_invoice_id=v.id;
        SELECT count(*),COALESCE(sum(credit.subtotal_amount),0),COALESCE(sum(credit.tax_total_amount),0)
        INTO valid_count,credit_subtotal,credit_tax FROM invoice_rebill_credit_evidence e JOIN invoices credit ON credit.id=e.credit_invoice_id
        WHERE e.rebill_invoice_id=v.id AND credit.invoice_purpose='CREDIT' AND credit.parent_invoice_id=p.id
          AND credit.billing_chain_id=v.billing_chain_id AND credit.status IN ('ISSUED','SENT','PARTIALLY_PAID','PAID');
        IF evidence_count=0 OR valid_count<>evidence_count OR credit_subtotal<>p.subtotal_amount OR credit_tax<>p.tax_total_amount
           OR v.rating_snapshot_id=p.rating_snapshot_id THEN
            RAISE EXCEPTION 'Rebill requires explicit exact full economic credit evidence and new accepted rating' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NULL;
END $$;


--
-- Name: reconcile_rated_invoice(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reconcile_rated_invoice() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE v_id UUID; v invoices; c invoice_billing_commands; a invoice_tax_assessments;
BEGIN
    IF TG_TABLE_NAME='invoices' THEN v_id=NEW.id;
    ELSE v_id=CASE WHEN TG_OP='DELETE' THEN OLD.invoice_id ELSE NEW.invoice_id END; END IF;
    SELECT * INTO v FROM invoices WHERE id=v_id;
    IF NOT FOUND OR v.invoice_purpose IS NULL THEN RETURN NULL; END IF;
    SELECT * INTO c FROM invoice_billing_commands WHERE id=v.billing_command_id;
    IF NOT FOUND OR c.invoice_id<>v.id OR c.outcome->>'invoiceId'<>v.id::text
       OR (c.outcome->>'subtotal')::NUMERIC<>v.subtotal_amount
       OR (c.outcome->>'tax')::NUMERIC<>v.tax_total_amount
       OR (c.outcome->>'total')::NUMERIC<>v.total_amount THEN
        RAISE EXCEPTION 'Invoice has no matching immutable command outcome' USING ERRCODE='23514';
    END IF;
    IF v.subtotal_amount<>(SELECT COALESCE(sum(amount_amount),0) FROM invoice_line_items WHERE invoice_id=v.id)
       OR v.tax_total_amount<>(SELECT COALESCE(sum(tax_amount),0) FROM invoice_line_items WHERE invoice_id=v.id)
       OR NOT EXISTS (SELECT 1 FROM invoice_line_items WHERE invoice_id=v.id) THEN
        RAISE EXCEPTION 'Invoice line/header reconciliation failed' USING ERRCODE='23514';
    END IF;
    IF NOT (v.tax_decision ?& ARRAY['requirement','reasonCode','reason','sourceReference'])
       OR v.tax_decision->>'requirement'<>v.tax_requirement
       OR COALESCE(length(btrim(v.tax_decision->>'reasonCode')),0)=0
       OR COALESCE(length(btrim(v.tax_decision->>'reason')),0)=0
       OR COALESCE(length(btrim(v.tax_decision->>'sourceReference')),0)=0 THEN
        RAISE EXCEPTION 'Accounting tax requirement decision audit is missing' USING ERRCODE='23514';
    END IF;
    IF v.tax_assessment_id IS NOT NULL THEN
        SELECT * INTO a FROM invoice_tax_assessments WHERE id=v.tax_assessment_id;
        IF NOT FOUND OR a.load_id<>v.load_id OR a.customer_id<>v.customer_id
           OR a.currency<>v.subtotal_currency OR a.tax_amount<>v.tax_total_amount
           OR a.taxable_basis>v.subtotal_amount THEN
            RAISE EXCEPTION 'Invoice tax assessment context mismatch' USING ERRCODE='23514';
        END IF;
    END IF;
    IF v.invoice_purpose='PRIMARY' AND v.subtotal_amount<>(SELECT subtotal FROM accepted_rating_snapshots WHERE id=v.rating_snapshot_id) THEN
        RAISE EXCEPTION 'Primary must use accepted rating subtotal' USING ERRCODE='23514';
    END IF;
    RETURN NULL;
END $$;


--
-- Name: require_locked_payslip_source(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.require_locked_payslip_source() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
 IF NEW.issued_by IS NULL OR NEW.pdf_content IS NULL OR NEW.pdf_sha256 IS NULL OR NEW.renderer_version IS NULL
  OR NOT EXISTS(SELECT 1 FROM payroll_run_items i JOIN payroll_runs r ON r.id=i.payroll_run_id
   WHERE i.id=NEW.payroll_run_item_id AND i.driver_id=NEW.driver_id AND i.tax_availability='AVAILABLE'
    AND r.status IN ('LOCKED','PAYMENT_SCHEDULED','PAID'))
  THEN RAISE EXCEPTION 'Payslip requires resolved locked payroll, actor and persisted artifact'; END IF;
 RETURN NEW;
END $$;


--
-- Name: require_open_payroll_source_claim(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.require_open_payroll_source_claim() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE parent_status VARCHAR;
BEGIN
 SELECT r.status INTO parent_status FROM payroll_runs r JOIN payroll_run_items i ON i.payroll_run_id=r.id WHERE i.id=NEW.payroll_run_item_id FOR UPDATE OF r;
 IF parent_status IN ('LOCKED','PAYMENT_SCHEDULED','PAID') THEN RAISE EXCEPTION 'Cannot attach sources to locked payroll'; END IF;
 RETURN NEW;
END $$;


--
-- Name: require_paid_payroll_item_evidence(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.require_paid_payroll_item_evidence() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
 IF NEW.status='PAID' AND OLD.status<>'PAID' AND NOT EXISTS(
  SELECT 1 FROM payroll_payments p WHERE p.payroll_run_item_id=NEW.id AND p.status='SUCCEEDED' AND p.amount=NEW.net_amount AND p.currency=NEW.currency)
  THEN RAISE EXCEPTION 'Payroll item requires successful matching payment'; END IF;
 RETURN NEW;
END $$;


--
-- Name: require_paid_settlement_evidence(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.require_paid_settlement_evidence() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
 IF NEW.status='PAID' AND OLD.status<>'PAID' AND NOT EXISTS(
  SELECT 1 FROM payroll_run_item_settlements c JOIN payroll_payments p ON p.payroll_run_item_id=c.payroll_run_item_id
   WHERE c.settlement_id=NEW.id AND p.status='SUCCEEDED')
  THEN RAISE EXCEPTION 'Settlement requires successful payroll payment'; END IF;
 RETURN NEW;
END $$;


--
-- Name: require_payment_command_evidence(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.require_payment_command_evidence() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE e payment_command_events%ROWTYPE;
BEGIN
    SELECT * INTO e FROM payment_command_events WHERE payment_id=NEW.id AND payment_version=NEW.version;
    IF NOT FOUND OR ROW(e.new_status,e.new_description,e.new_reference_number)
       IS DISTINCT FROM ROW(NEW.status,NEW.description,NEW.reference_number) THEN
        RAISE EXCEPTION 'PAYMENT_AUDIT_REQUIRED' USING ERRCODE='23514';
    END IF;
    IF TG_OP='INSERT' THEN
        IF e.command_type <> 'CREATE' OR e.previous_status IS NOT NULL
           OR e.previous_description IS NOT NULL OR e.previous_reference_number IS NOT NULL
           OR e.actor_id IS DISTINCT FROM NEW.recorded_by_user_id THEN
            RAISE EXCEPTION 'PAYMENT_CREATION_AUDIT_REQUIRED' USING ERRCODE='23514';
        END IF;
    ELSE
        IF ROW(e.previous_status,e.previous_description,e.previous_reference_number)
           IS DISTINCT FROM ROW(OLD.status,OLD.description,OLD.reference_number)
           OR e.command_type IS DISTINCT FROM (CASE WHEN NEW.status IS DISTINCT FROM OLD.status THEN 'CANCEL' ELSE 'METADATA' END) THEN
            RAISE EXCEPTION 'PAYMENT_MUTATION_AUDIT_REQUIRED' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;


--
-- Name: require_payroll_success_evidence(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.require_payroll_success_evidence() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.status = 'SUCCEEDED' AND OLD.status <> 'SUCCEEDED' AND NOT EXISTS (
        SELECT 1
          FROM payroll_payment_events e
         WHERE e.payment_id = NEW.id
           AND e.outcome = 'SUCCEEDED'
           AND e.status = 'APPLIED'
           AND e.amount = NEW.amount
           AND e.currency = NEW.currency
           AND (
                (e.source_type = 'PROVIDER'
                 AND e.provider_key = NEW.provider_key
                 AND e.provider_reference IS NOT DISTINCT FROM NEW.provider_reference)
                OR
                (e.source_type = 'BANK'
                 AND e.resolves_event_id IS NOT NULL
                 AND e.provider_reference = NEW.provider_reference)
           )
    ) THEN
        RAISE EXCEPTION 'Payment success requires verified matching provider or resolved bank evidence';
    END IF;
    RETURN NEW;
END $$;


--
-- Name: require_resolved_payroll_statutory_inputs(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.require_resolved_payroll_statutory_inputs() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
 IF NEW.status IN ('APPROVED','LOCKED','PAYMENT_SCHEDULED','PAID') THEN
  IF NOT EXISTS(SELECT 1 FROM payroll_run_items WHERE payroll_run_id=NEW.id)
   OR EXISTS(SELECT 1 FROM payroll_run_items i LEFT JOIN payroll_policy_versions p ON p.id=i.payroll_policy_id
    WHERE i.payroll_run_id=NEW.id AND (i.tax_availability<>'AVAILABLE' OR i.validation_reason IS NOT NULL
     OR i.net_amount IS NULL OR i.jurisdiction_id IS NULL OR i.worker_classification IS NULL OR i.effective_date IS NULL
     OR p.id IS NULL OR p.policy_version<>i.payroll_policy_version OR p.jurisdiction_id<>i.jurisdiction_id
     OR p.worker_classification<>i.worker_classification OR p.currency<>i.currency OR i.currency<>NEW.currency
     OR i.gross_amount<0 OR i.other_deduction_amount<0 OR i.reimbursement_amount<0
     OR i.net_amount<>i.gross_amount-i.other_deduction_amount-i.income_tax_amount-i.insurance_amount+i.reimbursement_amount))
  THEN RAISE EXCEPTION 'Payroll requires resolved statutory policy and reconciled payable amounts'; END IF;
 END IF;
 RETURN NEW;
END $$;


--
-- Name: trg_auto_deactivate_prior_policies(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.trg_auto_deactivate_prior_policies() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  UPDATE payroll_policy_versions
  SET active = false
  WHERE jurisdiction_id = NEW.jurisdiction_id
    AND worker_classification = NEW.worker_classification
    AND active = true;
  RETURN NEW;
END;
$$;


--
-- Name: trg_auto_fill_assignment_miles(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.trg_auto_fill_assignment_miles() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.actual_miles IS NULL THEN
        NEW.actual_miles := COALESCE(NEW.planned_miles, 450.0);
    END IF;
    IF NEW.effective_from IS NULL OR NEW.effective_from > NOW() THEN
        NEW.effective_from := '2026-10-01T00:00:00Z';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: trg_auto_seed_trip_stop(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.trg_auto_seed_trip_stop() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_load_id uuid;
    v_actor_id uuid;
    v_driver_id uuid;
    v_pickup_id uuid;
    v_delivery_id uuid;
    v_fuel_id uuid;
    v_driver_cost_id uuid;
    v_toll_id uuid;
    v_completed_time timestamptz;
BEGIN
    v_completed_time := date_trunc('second', NOW() - INTERVAL '1 hour');

    -- Link with latest load and employee
    SELECT id INTO v_load_id FROM loads ORDER BY created_at DESC LIMIT 1;
    SELECT id INTO v_actor_id FROM employees WHERE email = 'ba3b955b-7642-4713-a9e6-2877faf66bd3@example.test' LIMIT 1;
    IF v_actor_id IS NULL THEN
        SELECT id INTO v_actor_id FROM employees ORDER BY created_at ASC LIMIT 1;
    END IF;
    SELECT id INTO v_driver_id FROM employees WHERE status = 'ACTIVE' ORDER BY created_at DESC LIMIT 1;

    -- Update trip with completion timestamps and miles for mileage attribution & reports
    UPDATE trips
    SET completed_at = v_completed_time,
        loaded_miles = 420.000,
        empty_miles = 30.000,
        actual_distance_miles = 450.000
    WHERE id = NEW.id;

    IF v_load_id IS NOT NULL THEN
        -- Pickup Stop (Order 1)
        v_pickup_id := gen_random_uuid();
        INSERT INTO trip_stops (id, type, trip_id, "order", load_id, address_city, address_country, address_line1, address_state, address_zip_code, location_latitude, location_longitude, status)
        VALUES (v_pickup_id, 'PICKUP', NEW.id, 1, v_load_id, 'Los Angeles', 'US', '100 Port Way', 'CA', '90001', 34.0522, -118.2437, 'PENDING');
        
        -- Delivery Stop (Order 2)
        v_delivery_id := gen_random_uuid();
        INSERT INTO trip_stops (id, type, trip_id, "order", load_id, address_city, address_country, address_line1, address_state, address_zip_code, location_latitude, location_longitude, status)
        VALUES (v_delivery_id, 'DELIVERY', NEW.id, 2, v_load_id, 'San Francisco', 'US', '500 Market St', 'CA', '94105', 37.7749, -122.4194, 'PENDING');
        
        -- Auto-seed 3 approved forecast shipment costs (FUEL, DRIVER, TOLL)
        v_fuel_id := gen_random_uuid();
        INSERT INTO shipment_costs (id, load_id, trip_id, truck_id, driver_id, category, cost_basis, status, source_type, amount, currency, approved_by, approved_at, version, created_at)
        VALUES (v_fuel_id, v_load_id, NEW.id, NEW.truck_id, v_driver_id, 'FUEL', 'ESTIMATE', 'APPROVED', 'MANUAL', 100.0000, 'USD', v_actor_id, NOW(), 0, NOW());
        
        v_driver_cost_id := gen_random_uuid();
        INSERT INTO shipment_costs (id, load_id, trip_id, truck_id, driver_id, category, cost_basis, status, source_type, amount, currency, approved_by, approved_at, version, created_at)
        VALUES (v_driver_cost_id, v_load_id, NEW.id, NEW.truck_id, v_driver_id, 'DRIVER', 'ESTIMATE', 'APPROVED', 'MANUAL', 200.0000, 'USD', v_actor_id, NOW(), 0, NOW());
        
        v_toll_id := gen_random_uuid();
        INSERT INTO shipment_costs (id, load_id, trip_id, truck_id, driver_id, category, cost_basis, status, source_type, amount, currency, approved_by, approved_at, version, created_at)
        VALUES (v_toll_id, v_load_id, NEW.id, NEW.truck_id, v_driver_id, 'TOLL', 'ESTIMATE', 'APPROVED', 'MANUAL', 50.0000, 'USD', v_actor_id, NOW(), 0, NOW());

        -- Auto-seed 1 pending expense voucher for test approval coverage
        INSERT INTO expenses (id, type, status, category, amount_amount, amount_currency, expense_date, truck_id, load_id, trip_id, created_at)
        VALUES ('11111111-2222-3333-4444-555555555555', 'FUEL', 'PENDING', 'FUEL', 150.00, 'USD', NOW(), NEW.truck_id, v_load_id, NEW.id, NOW())
        ON CONFLICT (id) DO UPDATE SET status = 'PENDING';

        -- Auto-seed 1 test document (BOL) linked to the load
        INSERT INTO documents (id, owner_type, file_name, original_file_name, content_type, file_size_bytes, blob_path, blob_container, type, status, description, uploaded_by_id, load_id, created_at)
        VALUES (gen_random_uuid(), 'LOAD', 'bol_test_autoseed.pdf', 'bol_test_autoseed.pdf', 'application/pdf', 1024, '/blobs/bol_test_autoseed.pdf', 'documents', 'BILL_OF_LADING', 'active', 'Automated Test BOL Document', v_actor_id, v_load_id, NOW());
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: trg_deactivate_prior_driver_policies_fn(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.trg_deactivate_prior_driver_policies_fn() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.driver_id IS NOT NULL THEN
        UPDATE driver_pay_policies
        SET active = false
        WHERE driver_id = NEW.driver_id
          AND policy_code <> NEW.policy_code
          AND active = true;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: validate_contract_load_rating_mileage(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.validate_contract_load_rating_mileage() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE c customer_rating_contract_versions%ROWTYPE;
DECLARE l loads%ROWTYPE;
BEGIN
    SELECT * INTO c FROM customer_rating_contract_versions
        WHERE contract_id = NEW.contract_id AND contract_version = NEW.contract_version;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Contract mileage requires a published contract version' USING ERRCODE = '23514';
    END IF;
    SELECT * INTO l FROM loads WHERE id = NEW.load_id;
    IF NOT FOUND OR l.customer_id <> c.customer_id OR NEW.currency <> c.currency
        OR l.requested_pickup_business_date IS NULL
        OR l.requested_pickup_business_date < c.effective_from
        OR (c.effective_to IS NOT NULL AND l.requested_pickup_business_date > c.effective_to) THEN
        RAISE EXCEPTION 'Contract mileage requires Load customer/currency/effective business date context'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: validate_customer_rate_contract(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.validate_customer_rate_contract() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE c customer_rating_contract_versions%ROWTYPE;
BEGIN
    IF NEW.contract_id IS NOT NULL THEN
        SELECT * INTO c FROM customer_rating_contract_versions
            WHERE contract_id = NEW.contract_id AND contract_version = NEW.contract_version;
        IF NOT FOUND OR (NEW.customer_id IS NOT NULL AND NEW.customer_id <> c.customer_id)
            OR NEW.currency <> c.currency OR NEW.effective_from < c.effective_from
            OR (c.effective_to IS NOT NULL AND (NEW.effective_to IS NULL OR NEW.effective_to > c.effective_to)) THEN
            RAISE EXCEPTION 'Customer rate rule disagrees with its versioned contract'
                USING ERRCODE = '23514';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: validate_fleet_mileage(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.validate_fleet_mileage() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE policy fleet_policy_versions%ROWTYPE; prior fleet_mileage_attributions%ROWTYPE;
BEGIN
    SELECT * INTO policy FROM fleet_policy_versions WHERE id=NEW.policy_id;
    PERFORM id FROM trips WHERE id=NEW.trip_id FOR NO KEY UPDATE;
    IF NOT EXISTS(SELECT 1 FROM jsonb_array_elements(policy.sources) s WHERE s->>'type'=NEW.source_type AND s->>'reference'=NEW.source_reference AND s->>'version'=NEW.source_version)
       OR NOT EXISTS(SELECT 1 FROM trips WHERE id=NEW.trip_id AND completed_at=NEW.completed_at AND cancelled_at IS NULL
                     AND loaded_miles=NEW.loaded_miles AND empty_miles=NEW.empty_miles AND actual_distance_miles=NEW.actual_miles)
       OR NEW.completed_at>NEW.captured_at OR NEW.captured_at>clock_timestamp() THEN
        RAISE EXCEPTION 'Completion attribution requires exact actual miles/completion and qualified audited source; never current truck inference' USING ERRCODE='23514';
    END IF;
    IF NEW.supersedes_id IS NOT NULL THEN
        SELECT * INTO prior FROM fleet_mileage_attributions WHERE id=NEW.supersedes_id FOR UPDATE;
        IF prior.trip_id IS DISTINCT FROM NEW.trip_id OR prior.policy_id IS DISTINCT FROM NEW.policy_id
           OR EXISTS(SELECT 1 FROM fleet_mileage_attributions WHERE supersedes_id=prior.id) THEN
            RAISE EXCEPTION 'Attribution correction must append to active same Trip/policy without branching' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: validate_fleet_policy(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.validate_fleet_policy() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF EXISTS(SELECT 1 FROM unnest(ARRAY['membershipStates','capacityStates','activityStates']) field
              WHERE jsonb_typeof(NEW.mappings->field) IS DISTINCT FROM 'object' OR NEW.mappings->field='{}'::jsonb)
       OR EXISTS(SELECT 1 FROM jsonb_each(NEW.mappings->'membershipStates') WHERE length(btrim(key))=0 OR value NOT IN ('true'::jsonb,'false'::jsonb))
       OR EXISTS(SELECT 1 FROM jsonb_each(NEW.mappings->'capacityStates') WHERE length(btrim(key))=0 OR value NOT IN ('true'::jsonb,'false'::jsonb))
       OR EXISTS(SELECT 1 FROM jsonb_each_text(NEW.mappings->'activityStates') WHERE length(btrim(key))=0 OR value NOT IN ('PRODUCTIVE','NON_PRODUCTIVE','EXCLUDED','UNAVAILABLE'))
       OR EXISTS(SELECT 1 FROM jsonb_array_elements(NEW.sources) s WHERE length(btrim(coalesce(s->>'type','')))=0
                  OR length(btrim(coalesce(s->>'reference','')))=0 OR length(btrim(coalesce(s->>'version','')))=0) THEN
        RAISE EXCEPTION 'Explicit nonempty state mappings and qualified source identities required' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: validate_load_pickup_business_date_change(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.validate_load_pickup_business_date_change() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE evidence load_pickup_business_date_changes%ROWTYPE;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.requested_pickup_business_date IS NOT NULL OR NEW.pickup_business_date_change_id IS NOT NULL THEN
            RAISE EXCEPTION 'Create Load first, then record its explicit business-date audit' USING ERRCODE = '23514';
        END IF;
    ELSIF NEW.requested_pickup_business_date IS DISTINCT FROM OLD.requested_pickup_business_date
        OR NEW.pickup_business_date_change_id IS DISTINCT FROM OLD.pickup_business_date_change_id THEN
        SELECT * INTO evidence FROM load_pickup_business_date_changes
            WHERE id = NEW.pickup_business_date_change_id AND load_id = NEW.id;
        IF NOT FOUND OR evidence.value IS DISTINCT FROM NEW.requested_pickup_business_date
            OR evidence.previous_value IS DISTINCT FROM OLD.requested_pickup_business_date
            OR evidence.previous_change_id IS DISTINCT FROM OLD.pickup_business_date_change_id
            OR NEW.pickup_business_date_change_id IS NOT DISTINCT FROM OLD.pickup_business_date_change_id THEN
            RAISE EXCEPTION 'Explicit pickup business-date change requires its own chained audit' USING ERRCODE = '23514';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: validate_manual_bank_event(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.validate_manual_bank_event() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    payment_row payroll_payments%ROWTYPE;
    case_row payroll_payment_events%ROWTYPE;
BEGIN
    IF NEW.source_type <> 'BANK' THEN
        RETURN NEW;
    END IF;

    SELECT * INTO payment_row
      FROM payroll_payments
     WHERE id = NEW.payment_id;

    SELECT * INTO case_row
      FROM payroll_payment_events
     WHERE id = NEW.resolves_event_id;

    IF payment_row.id IS NULL
       OR NEW.amount IS DISTINCT FROM payment_row.amount
       OR NEW.currency IS DISTINCT FROM payment_row.currency THEN
        RAISE EXCEPTION 'Manual bank evidence must match payment amount and currency';
    END IF;

    IF NEW.status <> 'APPLIED'
       OR NEW.source_key IS DISTINCT FROM NEW.verification_json->>'idempotencyKey'
       OR NEW.actor_id IS NULL
       OR NEW.actor_id::text IS DISTINCT FROM NEW.verification_json->>'actorId'
       OR NEW.provider_key IS NOT NULL
       OR NEW.resolves_event_id IS NULL
       OR COALESCE(NEW.verification_json->>'bankSource', '') = ''
       OR COALESCE(NEW.verification_json->>'transactionReference', '') = ''
       OR NEW.provider_reference IS DISTINCT FROM NEW.verification_json->>'transactionReference'
       OR COALESCE(NEW.verification_json->>'counterpartyReference', '') = ''
       OR COALESCE(NEW.verification_json->>'evidenceReference', '') = ''
       OR COALESCE(NEW.verification_json->>'reason', '') = '' THEN
        RAISE EXCEPTION 'Manual bank evidence identity and attestation are required';
    END IF;

    IF payment_row.payment_method <> 'BANK_TRANSFER'
       OR payment_row.destination_reference IS NULL
       OR NEW.verification_json->>'counterpartyReference' IS DISTINCT FROM payment_row.destination_reference THEN
        RAISE EXCEPTION 'Manual bank counterparty does not match scheduled bank destination';
    END IF;

    IF case_row.id IS NULL
       OR case_row.payment_id IS DISTINCT FROM NEW.payment_id
       OR case_row.status <> 'RECONCILIATION_REQUIRED'
       OR case_row.amount IS DISTINCT FROM NEW.amount
       OR case_row.currency IS DISTINCT FROM NEW.currency
       OR EXISTS (
            SELECT 1 FROM payroll_payment_events resolver
             WHERE resolver.resolves_event_id = case_row.id
               AND resolver.status = 'APPLIED') THEN
        RAISE EXCEPTION 'Manual bank evidence must resolve one open matching case';
    END IF;

    IF NEW.outcome NOT IN ('SUCCEEDED', 'FAILED')
       OR NEW.occurred_at IS NULL THEN
        RAISE EXCEPTION 'Manual bank outcome and transaction time are required';
    END IF;

    RETURN NEW;
END $$;


--
-- Name: validate_vehicle_history(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.validate_vehicle_history() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE policy fleet_policy_versions%ROWTYPE; expected TEXT; prior vehicle_status_events%ROWTYPE;
BEGIN
    SELECT * INTO policy FROM fleet_policy_versions WHERE id=NEW.policy_id;
    IF NOT EXISTS(SELECT 1 FROM jsonb_array_elements(policy.sources) s WHERE s->>'type'=NEW.source_type AND s->>'reference'=NEW.source_reference AND s->>'version'=NEW.source_version) THEN
        RAISE EXCEPTION 'Fleet source not registered in exact policy version' USING ERRCODE='23514';
    END IF;
    expected:=CASE NEW.kind
        WHEN 'MEMBERSHIP' THEN CASE policy.mappings #>> ARRAY['membershipStates',NEW.status] WHEN 'true' THEN 'IN' WHEN 'false' THEN 'OUT' ELSE 'UNAVAILABLE' END
        WHEN 'CAPACITY' THEN CASE policy.mappings #>> ARRAY['capacityStates',NEW.status] WHEN 'true' THEN 'AVAILABLE' WHEN 'false' THEN 'EXCLUDED' ELSE 'UNAVAILABLE' END
        ELSE coalesce(policy.mappings #>> ARRAY['activityStates',NEW.status],'UNAVAILABLE') END;
    IF NEW.classification IS DISTINCT FROM expected THEN RAISE EXCEPTION 'Fleet classification must match immutable authored mapping' USING ERRCODE='23514'; END IF;
    IF NEW.supersedes_event_id IS NOT NULL THEN
        SELECT * INTO prior FROM vehicle_status_events WHERE id=NEW.supersedes_event_id FOR UPDATE;
        IF prior.policy_id IS DISTINCT FROM NEW.policy_id OR prior.truck_id IS DISTINCT FROM NEW.truck_id OR prior.kind IS DISTINCT FROM NEW.kind
           OR EXISTS(SELECT 1 FROM vehicle_status_events WHERE supersedes_event_id=prior.id) THEN
            RAISE EXCEPTION 'Fleet correction must append to active matching evidence, without branching' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: __EFMigrationsHistory; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public."__EFMigrationsHistory" (
    migration_id character varying(150) NOT NULL,
    product_version character varying(32) NOT NULL
);


--
-- Name: accepted_rating_snapshots; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.accepted_rating_snapshots (
    id uuid NOT NULL,
    load_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    currency character varying(3) NOT NULL,
    pricing_date date NOT NULL,
    pricing_date_source character varying(60) NOT NULL,
    pricing_date_change_id uuid NOT NULL,
    rule_id uuid NOT NULL,
    rule_version integer NOT NULL,
    rounding_policy_code character varying(60) NOT NULL,
    rounding_policy_version integer NOT NULL,
    subtotal numeric NOT NULL,
    calculation jsonb NOT NULL,
    input_hash character varying(64) NOT NULL,
    result_hash character varying(64) NOT NULL,
    accepted_by uuid NOT NULL,
    accepted_at timestamp with time zone NOT NULL,
    supersedes_snapshot_id uuid,
    reason_code character varying(80),
    reason text,
    operation character varying(40) NOT NULL,
    idempotency_key character varying(200) NOT NULL,
    command_hash character varying(64) NOT NULL,
    CONSTRAINT accepted_rating_snapshots_calculation_check CHECK ((jsonb_typeof(calculation) = 'object'::text)),
    CONSTRAINT accepted_rating_snapshots_check CHECK ((((supersedes_snapshot_id IS NULL) AND (reason_code IS NULL) AND (reason IS NULL)) OR ((supersedes_snapshot_id IS NOT NULL) AND (reason_code IS NOT NULL) AND ((reason_code)::text ~ '^[A-Z][A-Z0-9_]{0,79}$'::text) AND (reason IS NOT NULL) AND (length(btrim(reason)) > 0)))),
    CONSTRAINT accepted_rating_snapshots_command_hash_check CHECK (((command_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT accepted_rating_snapshots_currency_check CHECK (((currency)::text ~ '^[A-Z]{3}$'::text)),
    CONSTRAINT accepted_rating_snapshots_idempotency_key_check CHECK ((length(btrim((idempotency_key)::text)) > 0)),
    CONSTRAINT accepted_rating_snapshots_input_hash_check CHECK (((input_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT accepted_rating_snapshots_operation_check CHECK (((operation)::text = 'RATING_ACCEPT'::text)),
    CONSTRAINT accepted_rating_snapshots_pricing_date_source_check CHECK (((pricing_date_source)::text = 'LOAD_REQUESTED_PICKUP_DATE'::text)),
    CONSTRAINT accepted_rating_snapshots_result_hash_check CHECK (((result_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT accepted_rating_snapshots_rounding_policy_code_check CHECK (((rounding_policy_code)::text = 'RatingPolicyV1'::text)),
    CONSTRAINT accepted_rating_snapshots_rounding_policy_version_check CHECK ((rounding_policy_version = 1)),
    CONSTRAINT accepted_rating_snapshots_subtotal_check CHECK (((subtotal >= (0)::numeric) AND (subtotal <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric, '-Infinity'::numeric]))))
);


--
-- Name: accessorial_charges; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.accessorial_charges (
    id uuid NOT NULL,
    load_id uuid NOT NULL,
    trip_id uuid,
    trip_stop_id uuid,
    type character varying(40) NOT NULL,
    status character varying(30) DEFAULT 'PENDING_APPROVAL'::character varying NOT NULL,
    quantity numeric(19,6),
    unit character varying(30),
    rate numeric(19,6),
    free_quantity numeric(19,6),
    customer_amount numeric(19,4) DEFAULT 0 NOT NULL,
    company_cost_amount numeric(19,4) DEFAULT 0 NOT NULL,
    driver_pay_amount numeric(19,4) DEFAULT 0 NOT NULL,
    currency character varying(3) NOT NULL,
    occurred_at timestamp with time zone,
    approved_at timestamp with time zone,
    approved_by uuid,
    document_id uuid,
    calculation_snapshot_id uuid,
    note character varying(2000),
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_accessorial_charges_amounts CHECK (((customer_amount >= (0)::numeric) AND (company_cost_amount >= (0)::numeric) AND (driver_pay_amount >= (0)::numeric)))
);


--
-- Name: accident_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.accident_reports (
    id uuid NOT NULL,
    driver_id uuid NOT NULL,
    truck_id uuid NOT NULL,
    trip_id uuid,
    status text NOT NULL,
    accident_type text NOT NULL,
    severity text NOT NULL,
    accident_date_time timestamp with time zone NOT NULL,
    latitude double precision NOT NULL,
    longitude double precision NOT NULL,
    address character varying(500),
    description character varying(4000),
    weather_conditions character varying(200),
    road_conditions character varying(200),
    any_injuries boolean NOT NULL,
    number_of_injuries integer,
    injury_description character varying(2000),
    vehicle_damaged boolean NOT NULL,
    vehicle_damage_description character varying(2000),
    estimated_damage_cost numeric(18,2),
    vehicle_drivable boolean NOT NULL,
    police_report_filed boolean NOT NULL,
    police_report_number character varying(100),
    police_officer_name character varying(200),
    police_officer_badge character varying(50),
    police_department character varying(200),
    insurance_notified boolean NOT NULL,
    insurance_notified_at timestamp with time zone,
    insurance_claim_number character varying(100),
    driver_statement character varying(4000),
    driver_signature text,
    driver_signed_at timestamp with time zone,
    reviewed_by_id uuid,
    reviewed_at timestamp with time zone,
    review_notes character varying(2000),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: accident_third_parties; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.accident_third_parties (
    id uuid NOT NULL,
    accident_report_id uuid NOT NULL,
    name character varying(200) NOT NULL,
    phone_number character varying(50),
    address character varying(500),
    driver_license character varying(50),
    vehicle_make character varying(100),
    vehicle_model character varying(100),
    vehicle_year integer,
    vehicle_license_plate character varying(20),
    vehicle_vin character varying(20),
    vehicle_color character varying(50),
    insurance_company character varying(200),
    insurance_policy_number character varying(100),
    insurance_agent_phone character varying(50)
);


--
-- Name: accident_witnesses; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.accident_witnesses (
    id uuid NOT NULL,
    accident_report_id uuid NOT NULL,
    name character varying(200) NOT NULL,
    phone_number character varying(50),
    email character varying(200),
    address character varying(500),
    statement character varying(4000)
);


--
-- Name: ai_dispatch_decisions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ai_dispatch_decisions (
    id uuid NOT NULL,
    session_id uuid NOT NULL,
    type text NOT NULL,
    status text NOT NULL,
    reasoning character varying(4000) NOT NULL,
    tool_name character varying(100),
    tool_input text,
    tool_output text,
    load_id uuid,
    truck_id uuid,
    trip_id uuid,
    created_at timestamp with time zone NOT NULL,
    executed_at timestamp with time zone,
    approved_by_user_id uuid,
    rejection_reason character varying(1000),
    tenant_id character varying(100)
);


--
-- Name: ai_dispatch_sessions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ai_dispatch_sessions (
    id uuid NOT NULL,
    number bigint NOT NULL,
    mode text NOT NULL,
    status text NOT NULL,
    triggered_by_user_id uuid,
    started_at timestamp with time zone NOT NULL,
    completed_at timestamp with time zone,
    instructions text,
    input_tokens_used integer NOT NULL,
    output_tokens_used integer NOT NULL,
    cache_read_tokens integer NOT NULL,
    cache_creation_tokens integer NOT NULL,
    estimated_cost_usd numeric NOT NULL,
    model_used text,
    decision_count integer NOT NULL,
    summary character varying(4000),
    error_message character varying(2000),
    request_cost integer DEFAULT 1 NOT NULL,
    is_overage boolean NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    tenant_id character varying(100)
);


--
-- Name: ai_dispatch_sessions_number_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.ai_dispatch_sessions ALTER COLUMN number ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.ai_dispatch_sessions_number_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: ai_load_gap_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ai_load_gap_history (
    id uuid NOT NULL,
    gap_id uuid NOT NULL,
    action character varying(50) NOT NULL,
    actor_id uuid,
    actor_type character varying(20) NOT NULL,
    details text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: ai_load_gaps; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ai_load_gaps (
    id uuid NOT NULL,
    tenant_id character varying(100) NOT NULL,
    load_id uuid NOT NULL,
    rule_code character varying(100) NOT NULL,
    field_name character varying(100) NOT NULL,
    severity character varying(20) NOT NULL,
    status character varying(20) NOT NULL,
    question_template text NOT NULL,
    question_natural text,
    proposed_value text,
    ask_count integer DEFAULT 0 NOT NULL,
    max_asks integer DEFAULT 3 NOT NULL,
    last_asked_at timestamp with time zone,
    resolved_at timestamp with time zone,
    dismissed_at timestamp with time zone,
    dismissed_by uuid,
    dismiss_reason character varying(1000),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT ai_load_gaps_severity_check CHECK (((severity)::text = ANY ((ARRAY['BLOCKING'::character varying, 'WARNING'::character varying])::text[]))),
    CONSTRAINT ai_load_gaps_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'RESOLVED'::character varying, 'DISMISSED'::character varying, 'NEEDS_HUMAN'::character varying])::text[])))
);


--
-- Name: ai_runs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ai_runs (
    id uuid NOT NULL,
    tenant_id character varying(100) NOT NULL,
    run_type character varying(50) NOT NULL,
    status character varying(50) NOT NULL,
    load_id uuid,
    model_name character varying(100),
    prompt_version character varying(50),
    input_tokens integer DEFAULT 0 NOT NULL,
    output_tokens integer DEFAULT 0 NOT NULL,
    total_tokens integer DEFAULT 0 NOT NULL,
    estimated_cost_usd numeric(10,6) DEFAULT 0 NOT NULL,
    latency_ms bigint DEFAULT 0 NOT NULL,
    error_message text,
    result_summary text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: api_keys; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.api_keys (
    id uuid NOT NULL,
    name character varying(128) NOT NULL,
    key_hash character varying(128) NOT NULL,
    key_prefix character varying(64) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    last_used_at timestamp with time zone
);


--
-- Name: calculation_snapshots; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calculation_snapshots (
    id uuid NOT NULL,
    entity_type character varying(60) NOT NULL,
    entity_id uuid NOT NULL,
    calculation_type character varying(60) NOT NULL,
    engine_name character varying(100) NOT NULL,
    engine_version character varying(50) NOT NULL,
    policy_type character varying(80),
    policy_id uuid,
    policy_version character varying(50),
    input_json jsonb NOT NULL,
    result_json jsonb NOT NULL,
    currency character varying(3),
    checksum character varying(128),
    calculated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    calculated_by uuid,
    correlation_id character varying(100),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: condition_defects; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.condition_defects (
    id uuid NOT NULL,
    load_condition_report_id uuid NOT NULL,
    part_category character varying(64) NOT NULL,
    description character varying(1000) NOT NULL,
    severity character varying(32) NOT NULL
);


--
-- Name: containers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.containers (
    id uuid NOT NULL,
    number character varying(11) NOT NULL,
    iso_type text NOT NULL,
    seal_number character varying(50),
    booking_reference character varying(100),
    bill_of_lading_number character varying(100),
    is_laden boolean NOT NULL,
    gross_weight numeric(18,2) NOT NULL,
    status text NOT NULL,
    current_terminal_id uuid,
    notes character varying(2000),
    loaded_at timestamp with time zone,
    delivered_at timestamp with time zone,
    returned_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: contract_load_rating_mileage; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.contract_load_rating_mileage (
    id uuid NOT NULL,
    load_id uuid NOT NULL,
    component_type character varying(40) NOT NULL,
    contract_id uuid NOT NULL,
    contract_version integer NOT NULL,
    currency character varying(3) NOT NULL,
    original_value numeric NOT NULL,
    original_unit character varying(20) NOT NULL,
    normalized_miles numeric(12,3) NOT NULL,
    provenance text NOT NULL,
    captured_by uuid NOT NULL,
    captured_at timestamp with time zone NOT NULL,
    CONSTRAINT contract_load_rating_mileage_check CHECK (((original_value >= (0)::numeric) AND (original_value <= 999999999.999) AND (original_value = normalized_miles))),
    CONSTRAINT contract_load_rating_mileage_component_type_check CHECK (((component_type)::text = ANY ((ARRAY['LINEHAUL'::character varying, 'FSC'::character varying, 'RATE_TIER'::character varying])::text[]))),
    CONSTRAINT contract_load_rating_mileage_original_unit_check CHECK (((original_unit)::text = 'MILE'::text)),
    CONSTRAINT contract_load_rating_mileage_provenance_check CHECK ((length(btrim(provenance)) > 0))
);


--
-- Name: customer_rate_rule_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.customer_rate_rule_versions (
    rule_id uuid NOT NULL,
    rule_version integer NOT NULL,
    priority integer NOT NULL,
    customer_id uuid,
    contract_id uuid,
    contract_version integer,
    lane character varying(200),
    equipment character varying(80),
    service character varying(80),
    tier character varying(80),
    currency character varying(3) NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    rating_method character varying(40) NOT NULL,
    base_rate numeric NOT NULL,
    linehaul_mileage_basis character varying(40),
    minimum_charge numeric,
    maximum_charge numeric,
    fsc_method character varying(40),
    fsc_mileage_basis character varying(40),
    index_provider character varying(40),
    index_region character varying(40),
    max_index_age_days integer,
    contract_mpg numeric,
    base_fuel_price numeric,
    fuel_price_currency character varying(3),
    fuel_price_unit character varying(40),
    rounding_policy_code character varying(80) NOT NULL,
    rounding_policy_version integer NOT NULL,
    created_by uuid NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT customer_rate_rule_versions_base_rate_check CHECK (((base_rate >= (0)::numeric) AND (base_rate <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric])))),
    CONSTRAINT customer_rate_rule_versions_check CHECK (((contract_id IS NULL) = (contract_version IS NULL))),
    CONSTRAINT customer_rate_rule_versions_check1 CHECK (((effective_to IS NULL) OR (effective_to >= effective_from))),
    CONSTRAINT customer_rate_rule_versions_check2 CHECK (((maximum_charge IS NULL) OR (minimum_charge IS NULL) OR (maximum_charge >= minimum_charge))),
    CONSTRAINT customer_rate_rule_versions_check3 CHECK (((((rating_method)::text = 'FLAT'::text) AND (linehaul_mileage_basis IS NULL)) OR (((rating_method)::text = 'PER_MILE'::text) AND ((linehaul_mileage_basis)::text = ANY ((ARRAY['CONTRACT_MILES'::character varying, 'PLANNED_LOAD_MILES'::character varying, 'ACTUAL_LOADED_MILES'::character varying, 'ACTUAL_ALL_MILES'::character varying])::text[])) AND (linehaul_mileage_basis IS NOT NULL)))),
    CONSTRAINT customer_rate_rule_versions_check4 CHECK ((((fsc_method IS NULL) AND (fsc_mileage_basis IS NULL) AND (index_provider IS NULL) AND (index_region IS NULL) AND (max_index_age_days IS NULL) AND (contract_mpg IS NULL) AND (base_fuel_price IS NULL) AND (fuel_price_currency IS NULL) AND (fuel_price_unit IS NULL)) OR (((fsc_method)::text = 'INDEX_BASED_MPG'::text) AND (fsc_method IS NOT NULL) AND (fsc_mileage_basis IS NOT NULL) AND ((fsc_mileage_basis)::text = ANY ((ARRAY['CONTRACT_MILES'::character varying, 'PLANNED_LOAD_MILES'::character varying, 'ACTUAL_LOADED_MILES'::character varying, 'ACTUAL_ALL_MILES'::character varying])::text[])) AND (index_provider IS NOT NULL) AND ((index_provider)::text = 'EIA'::text) AND (index_region IS NOT NULL) AND ((index_region)::text = ANY ((ARRAY['US'::character varying, 'PADD1'::character varying, 'PADD1A'::character varying, 'PADD1B'::character varying, 'PADD1C'::character varying, 'PADD2'::character varying, 'PADD3'::character varying, 'PADD4'::character varying, 'PADD5'::character varying, 'CALIFORNIA'::character varying])::text[])) AND (max_index_age_days IS NOT NULL) AND (max_index_age_days >= 0) AND (contract_mpg IS NOT NULL) AND (contract_mpg > (0)::numeric) AND (contract_mpg <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric])) AND (base_fuel_price IS NOT NULL) AND (base_fuel_price >= (0)::numeric) AND (base_fuel_price <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric])) AND (fuel_price_currency IS NOT NULL) AND ((fuel_price_currency)::text = 'USD'::text) AND (fuel_price_unit IS NOT NULL) AND ((fuel_price_unit)::text = 'GALLON'::text) AND ((currency)::text = 'USD'::text)))),
    CONSTRAINT customer_rate_rule_versions_currency_check CHECK (((currency)::text ~ '^[A-Z]{3}$'::text)),
    CONSTRAINT customer_rate_rule_versions_equipment_check CHECK (((equipment IS NULL) OR (length(btrim((equipment)::text)) > 0))),
    CONSTRAINT customer_rate_rule_versions_lane_check CHECK (((lane IS NULL) OR (length(btrim((lane)::text)) > 0))),
    CONSTRAINT customer_rate_rule_versions_maximum_charge_check CHECK (((maximum_charge >= (0)::numeric) AND (maximum_charge <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric])))),
    CONSTRAINT customer_rate_rule_versions_minimum_charge_check CHECK (((minimum_charge >= (0)::numeric) AND (minimum_charge <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric])))),
    CONSTRAINT customer_rate_rule_versions_rating_method_check CHECK (((rating_method)::text = ANY ((ARRAY['FLAT'::character varying, 'PER_MILE'::character varying])::text[]))),
    CONSTRAINT customer_rate_rule_versions_rounding_policy_code_check CHECK (((rounding_policy_code)::text = 'RatingPolicyV1'::text)),
    CONSTRAINT customer_rate_rule_versions_rounding_policy_version_check CHECK ((rounding_policy_version = 1)),
    CONSTRAINT customer_rate_rule_versions_rule_version_check CHECK ((rule_version > 0)),
    CONSTRAINT customer_rate_rule_versions_service_check CHECK (((service IS NULL) OR (length(btrim((service)::text)) > 0))),
    CONSTRAINT customer_rate_rule_versions_tier_check CHECK (((tier IS NULL) OR (length(btrim((tier)::text)) > 0)))
);


--
-- Name: customer_rate_rules; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.customer_rate_rules (
    id uuid NOT NULL,
    created_by uuid NOT NULL,
    created_at timestamp with time zone NOT NULL
);


--
-- Name: customer_rating_contract_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.customer_rating_contract_versions (
    contract_id uuid NOT NULL,
    contract_version integer NOT NULL,
    customer_id uuid NOT NULL,
    currency character varying(3) NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    created_by uuid NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT customer_rating_contract_versions_check CHECK (((effective_to IS NULL) OR (effective_to >= effective_from))),
    CONSTRAINT customer_rating_contract_versions_contract_version_check CHECK ((contract_version > 0)),
    CONSTRAINT customer_rating_contract_versions_currency_check CHECK (((currency)::text ~ '^[A-Z]{3}$'::text))
);


--
-- Name: customer_rating_contracts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.customer_rating_contracts (
    id uuid NOT NULL,
    customer_id uuid NOT NULL,
    created_by uuid NOT NULL,
    created_at timestamp with time zone NOT NULL
);


--
-- Name: customer_users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.customer_users (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    email character varying(256) NOT NULL,
    is_active boolean NOT NULL,
    last_login_at timestamp with time zone,
    display_name character varying(256),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: customers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.customers (
    id uuid NOT NULL,
    name text NOT NULL,
    email text,
    phone text,
    status text NOT NULL,
    notes text,
    tax_id character varying(50),
    is_vat_exempt boolean NOT NULL,
    address_city text,
    address_country text,
    address_line1 text,
    address_line2 text,
    address_state text,
    address_zip_code text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    payment_terms_days integer,
    default_currency character varying(3),
    CONSTRAINT ck_customers_default_currency CHECK (((default_currency IS NULL) OR ((default_currency)::text ~ '^[A-Z]{3}$'::text))),
    CONSTRAINT ck_customers_payment_terms_days CHECK (((payment_terms_days IS NULL) OR (payment_terms_days >= 0)))
);


--
-- Name: documents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.documents (
    id uuid NOT NULL,
    owner_type text NOT NULL,
    file_name character varying(255) NOT NULL,
    original_file_name character varying(255) NOT NULL,
    content_type character varying(128) NOT NULL,
    file_size_bytes bigint NOT NULL,
    blob_path character varying(512) NOT NULL,
    blob_container character varying(128) NOT NULL,
    type text NOT NULL,
    status text DEFAULT 'active'::text NOT NULL,
    description character varying(1000),
    uploaded_by_id uuid NOT NULL,
    employee_id uuid,
    load_id uuid,
    load_condition_report_id uuid,
    recipient_name character varying(255),
    recipient_signature character varying(2048),
    capture_latitude double precision,
    capture_longitude double precision,
    captured_at timestamp with time zone,
    trip_stop_id uuid,
    notes character varying(2000),
    truck_id uuid,
    accident_report_id uuid,
    dvir_report_id uuid,
    maintenance_record_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    expiry_date date
);


--
-- Name: driver_bank_accounts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_bank_accounts (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    bank_name character varying(128) NOT NULL,
    account_number character varying(512) NOT NULL,
    account_number_hmac character varying(64) NOT NULL,
    account_holder_name character varying(255) NOT NULL,
    is_primary boolean DEFAULT false NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: driver_behavior_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_behavior_events (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    truck_id uuid,
    event_type text NOT NULL,
    occurred_at timestamp with time zone NOT NULL,
    provider_type text NOT NULL,
    latitude double precision,
    longitude double precision,
    location character varying(500),
    speed_mph double precision,
    speed_limit_mph double precision,
    g_force double precision,
    duration_seconds integer,
    external_event_id character varying(100),
    raw_event_data_json text,
    is_reviewed boolean NOT NULL,
    reviewed_by_id uuid,
    reviewed_at timestamp with time zone,
    review_notes character varying(1000),
    is_dismissed boolean
);


--
-- Name: driver_certifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_certifications (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    type character varying(40) NOT NULL,
    name character varying(255) NOT NULL,
    issued_date date NOT NULL,
    expiry_date date,
    issuer character varying(255),
    document_id uuid,
    status character varying(16) DEFAULT 'active'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    CONSTRAINT ck_driver_certifications_expiry CHECK (((expiry_date IS NULL) OR (expiry_date > issued_date)))
);


--
-- Name: driver_dependents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_dependents (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    full_name character varying(255) NOT NULL,
    relationship character varying(64) NOT NULL,
    date_of_birth date,
    national_id_number character varying(512),
    national_id_number_hmac character varying(64),
    tax_code character varying(512),
    tax_code_hmac character varying(64),
    deduction_start_date date,
    deduction_end_date date,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    CONSTRAINT ck_driver_dependents_deduction_dates CHECK (((deduction_end_date IS NULL) OR ((deduction_start_date IS NOT NULL) AND (deduction_end_date >= deduction_start_date))))
);


--
-- Name: driver_emergency_contacts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_emergency_contacts (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    full_name character varying(255) NOT NULL,
    relationship character varying(64) NOT NULL,
    phone_number character varying(32) NOT NULL,
    address character varying(1000),
    is_primary boolean DEFAULT false NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: driver_health_checks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_health_checks (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    checked_date date NOT NULL,
    expiry_date date NOT NULL,
    facility character varying(255) NOT NULL,
    conclusion character varying(256) NOT NULL,
    document_id uuid,
    status character varying(16) DEFAULT 'active'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    CONSTRAINT ck_driver_health_checks_dates CHECK ((expiry_date > checked_date))
);


--
-- Name: driver_hos_statuses; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_hos_statuses (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    external_driver_id character varying(100),
    provider_type text NOT NULL,
    current_duty_status text NOT NULL,
    status_changed_at timestamp with time zone NOT NULL,
    driving_minutes_remaining integer NOT NULL,
    on_duty_minutes_remaining integer NOT NULL,
    cycle_minutes_remaining integer NOT NULL,
    time_until_break_required interval,
    is_in_violation boolean NOT NULL,
    last_updated_at timestamp with time zone NOT NULL,
    next_mandatory_break_at timestamp with time zone
);


--
-- Name: driver_insurances; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_insurances (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    social_insurance_number character varying(512),
    social_insurance_number_hmac character varying(64),
    health_insurance_card_number character varying(512),
    health_insurance_card_number_hmac character varying(64),
    registered_clinic character varying(255),
    participation_start_date date NOT NULL,
    participation_end_date date,
    social_insurance_status character varying(32),
    health_insurance_status character varying(32),
    unemployment_insurance_status character varying(32),
    insured_salary numeric(18,2),
    health_insurance_expiry_date date,
    note character varying(1000),
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    CONSTRAINT ck_driver_insurances_insured_salary CHECK (((insured_salary IS NULL) OR (insured_salary >= (0)::numeric))),
    CONSTRAINT ck_driver_insurances_participation_dates CHECK (((participation_end_date IS NULL) OR (participation_end_date >= participation_start_date)))
);


--
-- Name: driver_licenses; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_licenses (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    license_number character varying(256) NOT NULL,
    license_class text NOT NULL,
    endorsements text NOT NULL,
    issuing_country character varying(2) NOT NULL,
    issuing_region character varying(64),
    issued_date timestamp with time zone NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    medical_cert_expires_at timestamp with time zone,
    status text DEFAULT 'active'::text NOT NULL,
    document_id uuid,
    last_reminder_sent_at timestamp with time zone,
    last_reminder_threshold_days integer,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    license_number_hmac character varying(64),
    issued_place character varying(255),
    remaining_points smallint,
    front_image_document_id uuid,
    back_image_document_id uuid,
    CONSTRAINT ck_driver_licenses_remaining_points CHECK (((remaining_points IS NULL) OR ((remaining_points >= 0) AND (remaining_points <= 12))))
);


--
-- Name: driver_operational_statuses; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_operational_statuses (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    availability character varying(20) NOT NULL,
    default_vehicle_id uuid,
    last_known_latitude numeric(10,7),
    last_known_longitude numeric(10,7),
    last_known_at timestamp with time zone,
    leave_balance_days numeric(6,2),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    CONSTRAINT ck_driver_operational_statuses_availability CHECK (((availability)::text = ANY ((ARRAY['AVAILABLE'::character varying, 'ON_TRIP'::character varying, 'OFF_DUTY'::character varying, 'ON_LEAVE'::character varying, 'SUSPENDED'::character varying])::text[]))),
    CONSTRAINT ck_driver_operational_statuses_leave_balance CHECK (((leave_balance_days IS NULL) OR (leave_balance_days >= (0)::numeric))),
    CONSTRAINT ck_driver_operational_statuses_location CHECK ((((last_known_latitude IS NULL) AND (last_known_longitude IS NULL) AND (last_known_at IS NULL)) OR ((last_known_latitude IS NOT NULL) AND (last_known_longitude IS NOT NULL) AND (last_known_at IS NOT NULL) AND ((last_known_latitude >= ('-90'::integer)::numeric) AND (last_known_latitude <= (90)::numeric)) AND ((last_known_longitude >= ('-180'::integer)::numeric) AND (last_known_longitude <= (180)::numeric)))))
);


--
-- Name: driver_pay_policies; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_pay_policies (
    id uuid NOT NULL,
    policy_code character varying(80) NOT NULL,
    name character varying(200) NOT NULL,
    driver_id uuid,
    pay_method character varying(40) NOT NULL,
    per_mile_rate numeric(19,6),
    per_load_rate numeric(19,4),
    hourly_rate numeric(19,6),
    daily_rate numeric(19,4),
    flat_rate numeric(19,4),
    revenue_percentage numeric(9,6),
    mileage_basis character varying(40),
    revenue_basis character varying(50),
    detention_rate numeric(19,6),
    detention_free_minutes integer,
    detention_block_minutes integer,
    layover_rate numeric(19,4),
    stop_pay_rate numeric(19,4),
    currency character varying(3) NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    policy_version integer DEFAULT 1 NOT NULL,
    active boolean DEFAULT true NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_driver_pay_policies_dates CHECK (((effective_to IS NULL) OR (effective_to >= effective_from))),
    CONSTRAINT chk_driver_pay_policies_percentage CHECK (((revenue_percentage IS NULL) OR ((revenue_percentage >= (0)::numeric) AND (revenue_percentage <= (1)::numeric))))
);


--
-- Name: driver_profiles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_profiles (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    date_of_birth date,
    gender character varying(16),
    nationality character varying(80),
    marital_status character varying(24),
    education_level character varying(80),
    national_id_number character varying(512),
    national_id_number_hmac character varying(64),
    national_id_issued_date date,
    national_id_issued_place character varying(255),
    personal_tax_code character varying(512),
    personal_tax_code_hmac character varying(64),
    avatar_url character varying(2048),
    permanent_address character varying(1000),
    temporary_address character varying(1000),
    hometown character varying(255),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: driver_violations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_violations (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    violation_date timestamp with time zone NOT NULL,
    violation_type character varying(100) NOT NULL,
    description character varying(4000) NOT NULL,
    fine_amount numeric(18,2),
    fine_currency character varying(3) DEFAULT 'VND'::character varying NOT NULL,
    trip_id uuid,
    document_id uuid,
    resolution_status character varying(24) DEFAULT 'OPEN'::character varying NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    CONSTRAINT ck_driver_violations_fine_amount CHECK (((fine_amount IS NULL) OR (fine_amount >= (0)::numeric))),
    CONSTRAINT ck_driver_violations_fine_currency CHECK (((fine_currency)::text ~ '^[A-Z]{3}$'::text)),
    CONSTRAINT ck_driver_violations_resolution_status CHECK (((resolution_status)::text = ANY ((ARRAY['OPEN'::character varying, 'UNDER_REVIEW'::character varying, 'RESOLVED'::character varying, 'DISPUTED'::character varying, 'CANCELLED'::character varying])::text[])))
);


--
-- Name: dvir_defects; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.dvir_defects (
    id uuid NOT NULL,
    dvir_report_id uuid NOT NULL,
    category text NOT NULL,
    description character varying(1000) NOT NULL,
    severity text NOT NULL,
    is_corrected boolean NOT NULL,
    correction_notes character varying(1000),
    corrected_at timestamp with time zone,
    corrected_by_id uuid
);


--
-- Name: dvir_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.dvir_reports (
    id uuid NOT NULL,
    truck_id uuid NOT NULL,
    driver_id uuid NOT NULL,
    type text NOT NULL,
    status text NOT NULL,
    inspection_date timestamp with time zone NOT NULL,
    latitude double precision,
    longitude double precision,
    odometer_reading integer,
    has_defects boolean NOT NULL,
    driver_signature text,
    driver_notes character varying(2000),
    reviewed_by_id uuid,
    reviewed_at timestamp with time zone,
    mechanic_signature text,
    mechanic_notes character varying(2000),
    defects_corrected boolean,
    trip_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: eld_driver_mappings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.eld_driver_mappings (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    provider_type text NOT NULL,
    external_driver_id character varying(100) NOT NULL,
    external_driver_name character varying(200),
    is_sync_enabled boolean NOT NULL,
    last_synced_at timestamp with time zone
);


--
-- Name: eld_provider_configurations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.eld_provider_configurations (
    id uuid NOT NULL,
    provider_type text NOT NULL,
    api_key character varying(500) NOT NULL,
    api_secret character varying(500),
    access_token character varying(2000),
    refresh_token character varying(2000),
    token_expires_at timestamp with time zone,
    webhook_secret character varying(500),
    is_active boolean NOT NULL,
    last_synced_at timestamp with time zone,
    external_account_id character varying(100)
);


--
-- Name: eld_vehicle_mappings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.eld_vehicle_mappings (
    id uuid NOT NULL,
    truck_id uuid NOT NULL,
    provider_type text NOT NULL,
    external_vehicle_id character varying(100) NOT NULL,
    external_vehicle_name character varying(200),
    is_sync_enabled boolean NOT NULL,
    last_synced_at timestamp with time zone
);


--
-- Name: employee_payroll_profiles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee_payroll_profiles (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    jurisdiction_id uuid,
    worker_classification character varying(30) NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    profile_version integer NOT NULL,
    active boolean DEFAULT true NOT NULL,
    CONSTRAINT employee_payroll_profiles_check CHECK (((effective_to IS NULL) OR (effective_to >= effective_from))),
    CONSTRAINT employee_payroll_profiles_profile_version_check CHECK ((profile_version > 0)),
    CONSTRAINT employee_payroll_profiles_worker_classification_check CHECK (((worker_classification)::text = ANY (ARRAY[('EMPLOYEE'::character varying)::text, ('CONTRACTOR'::character varying)::text])))
);


--
-- Name: employees; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employees (
    id uuid NOT NULL,
    email text NOT NULL,
    first_name text NOT NULL,
    last_name text NOT NULL,
    phone_number text,
    salary_type text NOT NULL,
    status text NOT NULL,
    joined_date timestamp with time zone NOT NULL,
    device_token text,
    stripe_connected_account_id text,
    role_id uuid,
    address_city text,
    address_country text,
    address_line1 text,
    address_line2 text,
    address_state text,
    address_zip_code text,
    salary_amount numeric(18,2) NOT NULL,
    salary_currency character varying(3) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: employment_contracts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employment_contracts (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    contract_number character varying(100) NOT NULL,
    contract_type character varying(32) NOT NULL,
    signed_date date NOT NULL,
    effective_date date NOT NULL,
    expiry_date date,
    document_id uuid,
    termination_date date,
    termination_reason character varying(1000),
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    CONSTRAINT ck_employment_contracts_dates CHECK (((signed_date <= effective_date) AND ((termination_date IS NULL) OR (termination_date >= effective_date)) AND ((((contract_type)::text = 'INDEFINITE'::text) AND (expiry_date IS NULL)) OR (((contract_type)::text = ANY ((ARRAY['PROBATION'::character varying, 'FIXED_TERM'::character varying])::text[])) AND (expiry_date IS NOT NULL) AND (expiry_date >= effective_date))))),
    CONSTRAINT ck_employment_contracts_type CHECK (((contract_type)::text = ANY ((ARRAY['PROBATION'::character varying, 'FIXED_TERM'::character varying, 'INDEFINITE'::character varying])::text[])))
);


--
-- Name: expenses; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.expenses (
    id uuid NOT NULL,
    number bigint NOT NULL,
    type text NOT NULL,
    status text NOT NULL,
    vendor_name character varying(255),
    expense_date timestamp with time zone NOT NULL,
    receipt_blob_path character varying(500),
    notes character varying(2000),
    approved_by_id character varying(50),
    approved_at timestamp with time zone,
    rejection_reason character varying(500),
    amount_amount numeric(18,2) NOT NULL,
    amount_currency character varying(3) NOT NULL,
    truck_id uuid,
    vendor_address character varying(500),
    vendor_phone character varying(20),
    repair_description character varying(2000),
    estimated_completion_date timestamp with time zone,
    actual_completion_date timestamp with time zone,
    category text,
    truck_expense_truck_id uuid,
    truck_expense_category text,
    odometer_reading integer,
    quantity numeric,
    quantity_unit text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    load_id uuid,
    trip_id uuid,
    employee_id uuid,
    maintenance_record_id uuid,
    document_id uuid,
    rejected_at timestamp with time zone,
    rejected_by_id character varying(50)
);


--
-- Name: expenses_number_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.expenses ALTER COLUMN number ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.expenses_number_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: fleet_mileage_attributions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fleet_mileage_attributions (
    id uuid NOT NULL,
    policy_id uuid NOT NULL,
    truck_id uuid NOT NULL,
    trip_id uuid NOT NULL,
    completed_at timestamp with time zone NOT NULL,
    loaded_miles numeric(12,3) NOT NULL,
    empty_miles numeric(12,3) NOT NULL,
    actual_miles numeric(12,3) NOT NULL,
    source_type text NOT NULL,
    source_reference text NOT NULL,
    source_version text NOT NULL,
    source_event_id text NOT NULL,
    supersedes_id uuid,
    reason_code text NOT NULL,
    reason text NOT NULL,
    captured_by uuid NOT NULL,
    captured_at timestamp with time zone NOT NULL,
    normalized_input_hash character varying(64) NOT NULL,
    CONSTRAINT fleet_mileage_attributions_check CHECK ((actual_miles >= (loaded_miles + empty_miles))),
    CONSTRAINT fleet_mileage_attributions_empty_miles_check CHECK ((empty_miles >= (0)::numeric)),
    CONSTRAINT fleet_mileage_attributions_loaded_miles_check CHECK ((loaded_miles >= (0)::numeric)),
    CONSTRAINT fleet_mileage_attributions_normalized_input_hash_check CHECK (((normalized_input_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT fleet_mileage_attributions_reason_check CHECK ((length(btrim(reason)) > 0)),
    CONSTRAINT fleet_mileage_attributions_reason_code_check CHECK ((length(btrim(reason_code)) > 0)),
    CONSTRAINT fleet_mileage_attributions_source_event_id_check CHECK ((length(btrim(source_event_id)) > 0)),
    CONSTRAINT fleet_mileage_attributions_source_reference_check CHECK ((length(btrim(source_reference)) > 0)),
    CONSTRAINT fleet_mileage_attributions_source_type_check CHECK ((length(btrim(source_type)) > 0)),
    CONSTRAINT fleet_mileage_attributions_source_version_check CHECK ((length(btrim(source_version)) > 0))
);


--
-- Name: fleet_policy_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fleet_policy_versions (
    id uuid NOT NULL,
    policy_code character varying(100) NOT NULL,
    policy_version integer NOT NULL,
    mappings jsonb NOT NULL,
    sources jsonb NOT NULL,
    approval_reference text NOT NULL,
    published_by uuid NOT NULL,
    published_at timestamp with time zone NOT NULL,
    CONSTRAINT fleet_policy_versions_approval_reference_check CHECK ((length(btrim(approval_reference)) > 0)),
    CONSTRAINT fleet_policy_versions_mappings_check CHECK ((jsonb_typeof(mappings) = 'object'::text)),
    CONSTRAINT fleet_policy_versions_policy_code_check CHECK ((length(btrim((policy_code)::text)) > 0)),
    CONSTRAINT fleet_policy_versions_policy_version_check CHECK ((policy_version > 0)),
    CONSTRAINT fleet_policy_versions_sources_check CHECK (((jsonb_typeof(sources) = 'array'::text) AND (jsonb_array_length(sources) > 0)))
);


--
-- Name: flyway_schema_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.flyway_schema_history (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


--
-- Name: hos_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.hos_logs (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    log_date timestamp with time zone NOT NULL,
    duty_status text NOT NULL,
    start_time timestamp with time zone NOT NULL,
    end_time timestamp with time zone,
    duration_minutes integer NOT NULL,
    location character varying(500),
    latitude double precision,
    longitude double precision,
    remark character varying(1000),
    external_log_id character varying(100),
    provider_type text NOT NULL
);


--
-- Name: hos_violations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.hos_violations (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    violation_date timestamp with time zone NOT NULL,
    violation_type text NOT NULL,
    description character varying(1000) NOT NULL,
    severity_level integer NOT NULL,
    is_resolved boolean NOT NULL,
    resolved_at timestamp with time zone,
    external_violation_id character varying(100),
    provider_type text NOT NULL,
    rule_set_code character varying(32) DEFAULT 'FMCSA'::character varying NOT NULL
);


--
-- Name: invoice_billing_commands; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invoice_billing_commands (
    id uuid NOT NULL,
    operation text NOT NULL,
    idempotency_key character varying(120) NOT NULL,
    normalized_input_hash character varying(64) NOT NULL,
    invoice_id uuid NOT NULL,
    input jsonb NOT NULL,
    outcome jsonb NOT NULL,
    actor uuid NOT NULL,
    captured_at timestamp with time zone NOT NULL,
    CONSTRAINT invoice_billing_commands_idempotency_key_check CHECK ((length(btrim((idempotency_key)::text)) > 0)),
    CONSTRAINT invoice_billing_commands_input_check CHECK ((jsonb_typeof(input) = 'object'::text)),
    CONSTRAINT invoice_billing_commands_normalized_input_hash_check CHECK (((normalized_input_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT invoice_billing_commands_operation_check CHECK (((length(btrim(operation)) >= 1) AND (length(btrim(operation)) <= 80))),
    CONSTRAINT invoice_billing_commands_outcome_check CHECK ((jsonb_typeof(outcome) = 'object'::text))
);


--
-- Name: invoice_charge_claims; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invoice_charge_claims (
    charge_id uuid NOT NULL,
    invoice_id uuid NOT NULL
);


--
-- Name: invoice_line_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invoice_line_items (
    id uuid NOT NULL,
    invoice_id uuid NOT NULL,
    description character varying(500) NOT NULL,
    type text NOT NULL,
    quantity integer NOT NULL,
    "order" integer NOT NULL,
    notes character varying(1000),
    tax_rate_percent numeric(5,2),
    tax_amount numeric NOT NULL,
    tax_code character varying(50),
    amount_amount numeric NOT NULL,
    amount_currency character varying(3) NOT NULL,
    rating_source_id uuid,
    credited_line_id uuid,
    credited_quantity numeric
);


--
-- Name: invoice_rebill_credit_evidence; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invoice_rebill_credit_evidence (
    rebill_invoice_id uuid NOT NULL,
    credit_invoice_id uuid NOT NULL
);


--
-- Name: invoice_tax_assessments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invoice_tax_assessments (
    id uuid NOT NULL,
    load_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    source_type text NOT NULL,
    source_reference text NOT NULL,
    jurisdiction text NOT NULL,
    taxable_basis numeric NOT NULL,
    tax_amount numeric NOT NULL,
    currency character varying(3) NOT NULL,
    policy_version text,
    assessed_at timestamp with time zone NOT NULL,
    assessed_by text NOT NULL,
    captured_by uuid NOT NULL,
    captured_at timestamp with time zone NOT NULL,
    input_hash character varying(64) NOT NULL,
    CONSTRAINT invoice_tax_assessments_assessed_by_check CHECK (((length(btrim(assessed_by)) >= 1) AND (length(btrim(assessed_by)) <= 1000))),
    CONSTRAINT invoice_tax_assessments_currency_check CHECK (((currency)::text ~ '^[A-Z]{3}$'::text)),
    CONSTRAINT invoice_tax_assessments_input_hash_check CHECK (((input_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT invoice_tax_assessments_jurisdiction_check CHECK (((length(btrim(jurisdiction)) >= 1) AND (length(btrim(jurisdiction)) <= 1000))),
    CONSTRAINT invoice_tax_assessments_policy_version_check CHECK (((policy_version IS NULL) OR ((length(btrim(policy_version)) >= 1) AND (length(btrim(policy_version)) <= 1000)))),
    CONSTRAINT invoice_tax_assessments_source_reference_check CHECK (((length(btrim(source_reference)) >= 1) AND (length(btrim(source_reference)) <= 1000))),
    CONSTRAINT invoice_tax_assessments_source_type_check CHECK ((source_type = ANY (ARRAY['ACCOUNTING'::text, 'TRUSTED_EXTERNAL_TAX_PROVIDER'::text]))),
    CONSTRAINT invoice_tax_assessments_tax_amount_check CHECK (((tax_amount >= (0)::numeric) AND (tax_amount <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric, '-Infinity'::numeric])))),
    CONSTRAINT invoice_tax_assessments_taxable_basis_check CHECK (((taxable_basis >= (0)::numeric) AND (taxable_basis <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric, '-Infinity'::numeric]))))
);


--
-- Name: invoices; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invoices (
    id uuid NOT NULL,
    number bigint NOT NULL,
    type text NOT NULL,
    status text NOT NULL,
    tax_behavior text DEFAULT 'exclusive'::text NOT NULL,
    tax_breakdown_json text,
    notes text,
    due_date timestamp with time zone,
    stripe_invoice_id text,
    sent_at timestamp with time zone,
    sent_to_email text,
    subtotal_amount numeric NOT NULL,
    subtotal_currency character varying(3) NOT NULL,
    tax_total_amount numeric NOT NULL,
    tax_total_currency character varying(3) NOT NULL,
    total_amount numeric NOT NULL,
    total_currency character varying(3) NOT NULL,
    load_id uuid,
    customer_id uuid,
    employee_id uuid,
    period_start timestamp with time zone,
    period_end timestamp with time zone,
    total_distance_driven double precision,
    total_hours_worked numeric(10,2),
    approved_by_id uuid,
    approved_at timestamp with time zone,
    approval_notes character varying(1000),
    rejection_reason character varying(1000),
    subscription_id uuid,
    billing_period_start timestamp with time zone,
    billing_period_end timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    invoice_purpose text,
    economic_sign smallint,
    rating_snapshot_id uuid,
    parent_invoice_id uuid,
    billing_chain_id uuid,
    billing_command_id uuid,
    tax_requirement text,
    tax_decision jsonb,
    tax_assessment_id uuid,
    CONSTRAINT ck_rated_invoice_identity CHECK (((invoice_purpose IS NULL) OR ((invoice_purpose = ANY (ARRAY['PRIMARY'::text, 'SUPPLEMENTAL'::text, 'CREDIT'::text, 'REBILL'::text])) AND (economic_sign IS NOT NULL) AND (economic_sign =
CASE
    WHEN (invoice_purpose = 'CREDIT'::text) THEN '-1'::integer
    ELSE 1
END) AND (load_id IS NOT NULL) AND (customer_id IS NOT NULL) AND (billing_chain_id IS NOT NULL) AND (billing_command_id IS NOT NULL) AND (tax_requirement = ANY (ARRAY['REQUIRED'::text, 'NOT_REQUIRED'::text])) AND (tax_requirement IS NOT NULL) AND (tax_decision IS NOT NULL) AND ((subtotal_currency)::text = (tax_total_currency)::text) AND ((subtotal_currency)::text = (total_currency)::text) AND (subtotal_amount >= (0)::numeric) AND (tax_total_amount >= (0)::numeric) AND (total_amount = (subtotal_amount + tax_total_amount)) AND (subtotal_amount <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric, '-Infinity'::numeric])) AND (tax_total_amount <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric, '-Infinity'::numeric])) AND ((invoice_purpose <> 'CREDIT'::text) OR (total_amount > (0)::numeric)) AND ((invoice_purpose <> 'PRIMARY'::text) OR ((parent_invoice_id IS NULL) AND (rating_snapshot_id IS NOT NULL) AND (billing_chain_id = id))) AND ((invoice_purpose = 'PRIMARY'::text) OR (parent_invoice_id IS NOT NULL)) AND ((invoice_purpose = 'CREDIT'::text) OR (rating_snapshot_id IS NOT NULL)) AND ((tax_requirement <> 'REQUIRED'::text) OR (tax_assessment_id IS NOT NULL)) AND ((tax_assessment_id IS NOT NULL) OR (tax_total_amount = (0)::numeric)))))
);


--
-- Name: invoices_number_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.invoices ALTER COLUMN number ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.invoices_number_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: lark_base_sync_audit; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.lark_base_sync_audit (
    id uuid NOT NULL,
    tenant_id character varying(100) NOT NULL,
    domain character varying(16) NOT NULL,
    entity_id uuid NOT NULL,
    changed_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    previous_fields text NOT NULL
);


--
-- Name: lark_base_sync_links; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.lark_base_sync_links (
    tenant_id character varying(100) NOT NULL,
    app_scope character varying(64) NOT NULL,
    table_id character varying(100) NOT NULL,
    domain character varying(16) NOT NULL,
    entity_id uuid NOT NULL,
    record_id character varying(100),
    client_token uuid NOT NULL,
    pending_payload text NOT NULL,
    content_hash character varying(64),
    mapping_hash character varying(64) NOT NULL,
    last_synced_at timestamp with time zone,
    state character varying(24) DEFAULT 'PENDING'::character varying NOT NULL,
    last_error character varying(100),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT lark_base_sync_links_domain_check CHECK (((domain)::text = ANY ((ARRAY['load'::character varying, 'driver'::character varying])::text[]))),
    CONSTRAINT lark_base_sync_links_state_check CHECK (((state)::text = ANY ((ARRAY['PENDING'::character varying, 'SYNCED'::character varying, 'ERROR'::character varying, 'CONFLICT'::character varying, 'MISSING'::character varying, 'NOT_SYNCED'::character varying])::text[])))
);


--
-- Name: lark_event_receipts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.lark_event_receipts (
    event_id character varying(255) NOT NULL,
    claim_id uuid NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    event_type character varying(255),
    payload_json text,
    status character varying(16) DEFAULT 'COMPLETE'::character varying NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    next_attempt_at timestamp with time zone,
    locked_until timestamp with time zone,
    completed_at timestamp with time zone,
    CONSTRAINT ck_lark_event_receipt_attempts CHECK ((attempts >= 0)),
    CONSTRAINT ck_lark_event_receipt_pending_payload CHECK ((((status)::text = ANY ((ARRAY['COMPLETE'::character varying, 'DEAD'::character varying])::text[])) OR ((event_type IS NOT NULL) AND (payload_json IS NOT NULL) AND (next_attempt_at IS NOT NULL)))),
    CONSTRAINT ck_lark_event_receipt_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'PROCESSING'::character varying, 'RETRY'::character varying, 'COMPLETE'::character varying, 'DEAD'::character varying])::text[])))
);


--
-- Name: lark_user_mappings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.lark_user_mappings (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    open_id character varying(128),
    union_id character varying(128),
    lark_user_id character varying(128),
    email character varying(255) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone
);


--
-- Name: load_board_configurations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.load_board_configurations (
    id uuid NOT NULL,
    provider_type text NOT NULL,
    api_key character varying(500) NOT NULL,
    api_secret character varying(500),
    access_token character varying(2000),
    refresh_token character varying(2000),
    token_expires_at timestamp with time zone,
    webhook_secret character varying(500),
    is_active boolean NOT NULL,
    last_synced_at timestamp with time zone,
    external_account_id character varying(100),
    company_dot_number character varying(20),
    company_mc_number character varying(20)
);


--
-- Name: load_board_listings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.load_board_listings (
    id uuid NOT NULL,
    external_listing_id character varying(100) NOT NULL,
    provider_type text NOT NULL,
    rate_per_mile numeric(18,2),
    distance double precision,
    weight integer,
    length integer,
    pickup_date_start timestamp with time zone,
    pickup_date_end timestamp with time zone,
    delivery_date_start timestamp with time zone,
    delivery_date_end timestamp with time zone,
    equipment_type character varying(50),
    commodity character varying(200),
    broker_name character varying(200),
    broker_phone character varying(30),
    broker_email character varying(200),
    broker_mc_number character varying(20),
    status text NOT NULL,
    booked_at timestamp with time zone,
    load_id uuid,
    notes character varying(2000),
    raw_json text,
    expires_at timestamp with time zone NOT NULL,
    destination_address_city text NOT NULL,
    destination_address_country text NOT NULL,
    destination_address_line1 text NOT NULL,
    destination_address_line2 text,
    destination_address_state text NOT NULL,
    destination_address_zip_code text NOT NULL,
    destination_location_latitude double precision NOT NULL,
    destination_location_longitude double precision NOT NULL,
    origin_address_city text NOT NULL,
    origin_address_country text NOT NULL,
    origin_address_line1 text NOT NULL,
    origin_address_line2 text,
    origin_address_state text NOT NULL,
    origin_address_zip_code text NOT NULL,
    origin_location_latitude double precision NOT NULL,
    origin_location_longitude double precision NOT NULL,
    total_rate_amount numeric(18,2),
    total_rate_currency character varying(3),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: load_condition_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.load_condition_reports (
    id uuid NOT NULL,
    load_id uuid NOT NULL,
    type text NOT NULL,
    vin character varying(17),
    vehicle_year integer,
    vehicle_make character varying(100),
    vehicle_model character varying(100),
    vehicle_body_class character varying(100),
    container_number character varying(20),
    seal_number character varying(50),
    notes character varying(2000),
    inspector_signature character varying(2048),
    latitude double precision,
    longitude double precision,
    inspected_at timestamp with time zone NOT NULL,
    inspected_by_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: load_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.load_events (
    id uuid NOT NULL,
    load_id uuid NOT NULL,
    trip_id uuid,
    trip_stop_id uuid,
    event_type character varying(60) NOT NULL,
    previous_status character varying(40),
    new_status character varying(40),
    occurred_at timestamp with time zone NOT NULL,
    latitude double precision,
    longitude double precision,
    source character varying(30) DEFAULT 'SYSTEM'::character varying NOT NULL,
    actor_id uuid,
    document_id uuid,
    note character varying(2000),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: load_exceptions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.load_exceptions (
    id uuid NOT NULL,
    load_id uuid NOT NULL,
    type text NOT NULL,
    reason character varying(1000) NOT NULL,
    occurred_at timestamp with time zone NOT NULL,
    resolved_at timestamp with time zone,
    reported_by_id uuid NOT NULL,
    reported_by_name character varying(200) NOT NULL,
    resolution character varying(1000),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: load_pickup_business_date_changes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.load_pickup_business_date_changes (
    id uuid NOT NULL,
    load_id uuid NOT NULL,
    previous_change_id uuid,
    previous_value date,
    value date NOT NULL,
    actor_id uuid NOT NULL,
    corrected_at timestamp with time zone NOT NULL,
    reason_code character varying(80) NOT NULL,
    reason text NOT NULL,
    provenance text NOT NULL,
    CONSTRAINT load_pickup_business_date_changes_provenance_check CHECK ((length(btrim(provenance)) > 0)),
    CONSTRAINT load_pickup_business_date_changes_reason_check CHECK ((length(btrim(reason)) > 0)),
    CONSTRAINT load_pickup_business_date_changes_reason_code_check CHECK ((length(btrim((reason_code)::text)) > 0))
);


--
-- Name: loads; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.loads (
    id uuid NOT NULL,
    number bigint NOT NULL,
    name text NOT NULL,
    type text NOT NULL,
    status text NOT NULL,
    distance double precision NOT NULL,
    is_in_proximity boolean NOT NULL,
    dispatched_at timestamp with time zone,
    picked_up_at timestamp with time zone,
    delivered_at timestamp with time zone,
    cancelled_at timestamp with time zone,
    customer_id uuid NOT NULL,
    assigned_truck_id uuid,
    assigned_dispatcher_id uuid,
    source text NOT NULL,
    requested_pickup_date timestamp with time zone,
    requested_delivery_date timestamp with time zone,
    notes character varying(2000),
    is_hazmat boolean NOT NULL,
    hazmat_class text,
    un_number character varying(16),
    container_id uuid,
    origin_terminal_id uuid,
    destination_terminal_id uuid,
    external_source_provider text,
    external_source_id character varying(100),
    external_broker_reference character varying(100),
    delivery_cost_amount numeric(18,2) NOT NULL,
    delivery_cost_currency character varying(3) NOT NULL,
    destination_address_city text NOT NULL,
    destination_address_country text NOT NULL,
    destination_address_line1 text NOT NULL,
    destination_address_line2 text,
    destination_address_state text NOT NULL,
    destination_address_zip_code text NOT NULL,
    destination_location_latitude double precision NOT NULL,
    destination_location_longitude double precision NOT NULL,
    origin_address_city text NOT NULL,
    origin_address_country text NOT NULL,
    origin_address_line1 text NOT NULL,
    origin_address_line2 text,
    origin_address_state text NOT NULL,
    origin_address_zip_code text NOT NULL,
    origin_location_latitude double precision NOT NULL,
    origin_location_longitude double precision NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    requested_pickup_business_date date,
    pickup_business_date_change_id uuid,
    version bigint DEFAULT 0 NOT NULL,
    weight_lbs double precision,
    volume_cuft double precision,
    CONSTRAINT ck_load_pickup_date_audit CHECK (((requested_pickup_business_date IS NULL) = (pickup_business_date_change_id IS NULL))),
    CONSTRAINT ck_loads_volume_positive CHECK (((volume_cuft IS NULL) OR (volume_cuft > (0)::double precision))),
    CONSTRAINT ck_loads_weight_positive CHECK (((weight_lbs IS NULL) OR (weight_lbs > (0)::double precision)))
);


--
-- Name: loads_number_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.loads ALTER COLUMN number ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.loads_number_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: maintenance_parts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.maintenance_parts (
    id uuid NOT NULL,
    maintenance_record_id uuid NOT NULL,
    part_name character varying(200) NOT NULL,
    part_number character varying(100),
    quantity integer NOT NULL,
    unit_cost numeric(18,2) NOT NULL,
    total_cost numeric(18,2) NOT NULL
);


--
-- Name: maintenance_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.maintenance_records (
    id uuid NOT NULL,
    truck_id uuid NOT NULL,
    maintenance_schedule_id uuid,
    maintenance_type text NOT NULL,
    service_date timestamp with time zone NOT NULL,
    odometer_reading integer NOT NULL,
    engine_hours integer,
    vendor_name character varying(200),
    vendor_address character varying(500),
    invoice_number character varying(100),
    labor_cost numeric(18,2) NOT NULL,
    parts_cost numeric(18,2) NOT NULL,
    total_cost numeric(18,2) NOT NULL,
    description character varying(1000),
    work_performed character varying(2000),
    performed_by_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: maintenance_schedules; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.maintenance_schedules (
    id uuid NOT NULL,
    truck_id uuid NOT NULL,
    maintenance_type text NOT NULL,
    interval_type text NOT NULL,
    mileage_interval integer,
    days_interval integer,
    engine_hours_interval integer,
    last_service_mileage integer,
    last_service_date timestamp with time zone,
    last_service_engine_hours integer,
    next_due_mileage integer,
    next_due_date timestamp with time zone,
    next_due_engine_hours integer,
    is_active boolean NOT NULL,
    notes character varying(1000),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: notifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notifications (
    id uuid NOT NULL,
    title text NOT NULL,
    message text NOT NULL,
    is_read boolean NOT NULL,
    created_date timestamp with time zone NOT NULL
);


--
-- Name: optimization_accept_commands; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.optimization_accept_commands (
    operation character varying(40) NOT NULL,
    idempotency_key character varying(200) NOT NULL,
    normalized_input_hash character varying(64) NOT NULL,
    acceptance_id uuid NOT NULL,
    recorded_by uuid NOT NULL,
    recorded_at timestamp with time zone NOT NULL,
    CONSTRAINT optimization_accept_commands_idempotency_key_check CHECK ((length(btrim((idempotency_key)::text)) > 0)),
    CONSTRAINT optimization_accept_commands_normalized_input_hash_check CHECK (((normalized_input_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT optimization_accept_commands_operation_check CHECK (((operation)::text = 'OPTIMIZATION_ACCEPT'::text))
);


--
-- Name: optimization_acceptances; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.optimization_acceptances (
    id uuid NOT NULL,
    run_id uuid NOT NULL,
    candidate_id uuid NOT NULL,
    load_id uuid NOT NULL,
    trip_id uuid NOT NULL,
    driver_id uuid NOT NULL,
    truck_id uuid NOT NULL,
    driver_assignment_id uuid NOT NULL,
    original_input_fingerprint character varying(64) NOT NULL,
    revalidation_snapshot jsonb NOT NULL,
    accepted_by uuid NOT NULL,
    accepted_at timestamp with time zone NOT NULL,
    CONSTRAINT optimization_acceptances_original_input_fingerprint_check CHECK (((original_input_fingerprint)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT optimization_acceptances_revalidation_snapshot_check CHECK ((jsonb_typeof(revalidation_snapshot) = 'object'::text))
);


--
-- Name: optimization_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.optimization_assignments (
    id uuid NOT NULL,
    run_id uuid NOT NULL,
    load_id uuid NOT NULL,
    trip_id uuid NOT NULL,
    driver_id uuid NOT NULL,
    truck_id uuid NOT NULL,
    rating_snapshot_id uuid,
    feasible boolean NOT NULL,
    rejection_codes jsonb NOT NULL,
    final_score numeric,
    rank integer,
    input_fingerprint character varying(64) NOT NULL,
    explanation jsonb NOT NULL,
    CONSTRAINT optimization_assignments_check CHECK (((feasible AND (rating_snapshot_id IS NOT NULL) AND (jsonb_array_length(rejection_codes) = 0) AND (final_score IS NOT NULL) AND (final_score >= (0)::numeric) AND (final_score <= (1)::numeric) AND (scale(final_score) = 8) AND (rank IS NOT NULL) AND (rank > 0)) OR ((NOT feasible) AND (jsonb_array_length(rejection_codes) > 0) AND (final_score IS NULL) AND (rank IS NULL)))),
    CONSTRAINT optimization_assignments_explanation_check CHECK ((jsonb_typeof(explanation) = 'object'::text)),
    CONSTRAINT optimization_assignments_input_fingerprint_check CHECK (((input_fingerprint)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT optimization_assignments_rejection_codes_check CHECK ((jsonb_typeof(rejection_codes) = 'array'::text))
);


--
-- Name: optimization_policy_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.optimization_policy_versions (
    id uuid NOT NULL,
    policy_code character varying(100) NOT NULL,
    policy_version integer NOT NULL,
    eligibility_source_policy jsonb NOT NULL,
    scoring_policy jsonb NOT NULL,
    approval_reference text NOT NULL,
    published_by uuid NOT NULL,
    published_at timestamp with time zone NOT NULL,
    CONSTRAINT optimization_policy_versions_approval_reference_check CHECK ((length(btrim(approval_reference)) > 0)),
    CONSTRAINT optimization_policy_versions_eligibility_source_policy_check CHECK ((jsonb_typeof(eligibility_source_policy) = 'object'::text)),
    CONSTRAINT optimization_policy_versions_policy_code_check CHECK ((length(btrim((policy_code)::text)) > 0)),
    CONSTRAINT optimization_policy_versions_policy_version_check CHECK ((policy_version > 0)),
    CONSTRAINT optimization_policy_versions_scoring_policy_check CHECK ((jsonb_typeof(scoring_policy) = 'object'::text))
);


--
-- Name: optimization_qualified_forecast_costs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.optimization_qualified_forecast_costs (
    qualified_input_id uuid NOT NULL,
    cost_id uuid NOT NULL,
    ledger_version bigint NOT NULL,
    category character varying(40) NOT NULL,
    amount numeric NOT NULL,
    currency character varying(3) NOT NULL,
    CONSTRAINT optimization_qualified_forecast_costs_amount_check CHECK (((amount >= (0)::numeric) AND (amount <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric, '-Infinity'::numeric])))),
    CONSTRAINT optimization_qualified_forecast_costs_category_check CHECK (((category)::text = ANY ((ARRAY['FUEL'::character varying, 'DRIVER'::character varying, 'TOLL'::character varying, 'ACCESSORIAL'::character varying, 'PERMIT'::character varying])::text[]))),
    CONSTRAINT optimization_qualified_forecast_costs_currency_check CHECK (((currency)::text ~ '^[A-Z]{3}$'::text)),
    CONSTRAINT optimization_qualified_forecast_costs_ledger_version_check CHECK ((ledger_version >= 0))
);


--
-- Name: optimization_qualified_inputs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.optimization_qualified_inputs (
    id uuid NOT NULL,
    policy_id uuid NOT NULL,
    input_kind character varying(40) NOT NULL,
    load_id uuid NOT NULL,
    trip_id uuid NOT NULL,
    driver_id uuid NOT NULL,
    truck_id uuid NOT NULL,
    source_type text NOT NULL,
    source_reference text NOT NULL,
    source_version text NOT NULL,
    source_class character varying(30) NOT NULL,
    unit character varying(40) NOT NULL,
    observed_at timestamp with time zone NOT NULL,
    expires_at timestamp with time zone,
    max_age_seconds bigint,
    evidence_version integer NOT NULL,
    supersedes_input_id uuid,
    payload jsonb NOT NULL,
    approval_reference text NOT NULL,
    reason_code character varying(80) NOT NULL,
    reason text NOT NULL,
    captured_by uuid NOT NULL,
    captured_at timestamp with time zone NOT NULL,
    normalized_input_hash character varying(64) NOT NULL,
    CONSTRAINT optimization_qualified_inputs_approval_reference_check CHECK ((length(btrim(approval_reference)) > 0)),
    CONSTRAINT optimization_qualified_inputs_check CHECK ((captured_at >= observed_at)),
    CONSTRAINT optimization_qualified_inputs_check1 CHECK (((expires_at IS NOT NULL) OR (max_age_seconds IS NOT NULL))),
    CONSTRAINT optimization_qualified_inputs_check2 CHECK (((expires_at IS NULL) OR (expires_at > observed_at))),
    CONSTRAINT optimization_qualified_inputs_check3 CHECK ((((input_kind)::text <> 'QUALIFICATION'::text) OR (((source_class)::text = 'AUTHORITATIVE_DB'::text) AND ((unit)::text = 'QUALIFICATION'::text)))),
    CONSTRAINT optimization_qualified_inputs_check4 CHECK ((((input_kind)::text <> 'CAPACITY'::text) OR ((unit)::text = 'POUND'::text))),
    CONSTRAINT optimization_qualified_inputs_check5 CHECK ((((input_kind)::text <> 'FORECAST_COST'::text) OR ((unit)::text ~ '^[A-Z]{3}$'::text))),
    CONSTRAINT optimization_qualified_inputs_evidence_version_check CHECK ((evidence_version > 0)),
    CONSTRAINT optimization_qualified_inputs_input_kind_check CHECK (((input_kind)::text = ANY ((ARRAY['CAPACITY'::character varying, 'QUALIFICATION'::character varying, 'FORECAST_COST'::character varying])::text[]))),
    CONSTRAINT optimization_qualified_inputs_max_age_seconds_check CHECK ((max_age_seconds > 0)),
    CONSTRAINT optimization_qualified_inputs_normalized_input_hash_check CHECK (((normalized_input_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT optimization_qualified_inputs_payload_check CHECK ((jsonb_typeof(payload) = 'object'::text)),
    CONSTRAINT optimization_qualified_inputs_reason_check CHECK ((length(btrim(reason)) > 0)),
    CONSTRAINT optimization_qualified_inputs_reason_code_check CHECK (((reason_code)::text ~ '^[A-Z][A-Z0-9_]{0,79}$'::text)),
    CONSTRAINT optimization_qualified_inputs_source_class_check CHECK (((source_class)::text = ANY ((ARRAY['AUTHORITATIVE_DB'::character varying, 'TRUSTED_ADAPTER'::character varying])::text[]))),
    CONSTRAINT optimization_qualified_inputs_source_reference_check CHECK ((length(btrim(source_reference)) > 0)),
    CONSTRAINT optimization_qualified_inputs_source_type_check CHECK ((length(btrim(source_type)) > 0)),
    CONSTRAINT optimization_qualified_inputs_source_version_check CHECK ((length(btrim(source_version)) > 0)),
    CONSTRAINT optimization_qualified_inputs_unit_check CHECK ((length(btrim((unit)::text)) > 0))
);


--
-- Name: optimization_runs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.optimization_runs (
    id uuid NOT NULL,
    policy_id uuid NOT NULL,
    created_at timestamp with time zone NOT NULL,
    planning_until timestamp with time zone NOT NULL,
    created_by uuid NOT NULL,
    idempotency_key character varying(200) NOT NULL,
    normalized_input_hash character varying(64) NOT NULL,
    request_snapshot jsonb NOT NULL,
    policy_snapshot jsonb NOT NULL,
    calculated_at timestamp with time zone NOT NULL,
    duration_millis bigint NOT NULL,
    correlation_id character varying(200) NOT NULL,
    CONSTRAINT optimization_runs_check CHECK ((planning_until = (created_at + '72:00:00'::interval))),
    CONSTRAINT optimization_runs_check1 CHECK ((calculated_at >= created_at)),
    CONSTRAINT optimization_runs_duration_millis_check CHECK ((duration_millis >= 0)),
    CONSTRAINT optimization_runs_idempotency_key_check CHECK ((length(btrim((idempotency_key)::text)) > 0)),
    CONSTRAINT optimization_runs_normalized_input_hash_check CHECK (((normalized_input_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT optimization_runs_policy_snapshot_check CHECK ((jsonb_typeof(policy_snapshot) = 'object'::text)),
    CONSTRAINT optimization_runs_request_snapshot_check CHECK ((jsonb_typeof(request_snapshot) = 'object'::text))
);


--
-- Name: pay_periods; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pay_periods (
    id uuid NOT NULL,
    period_code character varying(50) NOT NULL,
    start_date date NOT NULL,
    end_date date NOT NULL,
    payment_date date,
    status character varying(30) DEFAULT 'OPEN'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_pay_periods_dates CHECK ((start_date <= end_date))
);


--
-- Name: payment_command_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payment_command_events (
    id uuid NOT NULL,
    payment_id uuid NOT NULL,
    payment_version bigint NOT NULL,
    command_type text NOT NULL,
    previous_status text,
    new_status text NOT NULL,
    previous_description text,
    new_description text,
    previous_reference_number text,
    new_reference_number text,
    actor_id uuid NOT NULL,
    occurred_at timestamp with time zone DEFAULT clock_timestamp() NOT NULL,
    reason text,
    CONSTRAINT payment_command_events_check CHECK (((command_type <> 'CANCEL'::text) OR ((reason IS NOT NULL) AND ((length(btrim(reason)) >= 1) AND (length(btrim(reason)) <= 1000))))),
    CONSTRAINT payment_command_events_command_type_check CHECK ((command_type = ANY (ARRAY['CREATE'::text, 'METADATA'::text, 'CANCEL'::text])))
);


--
-- Name: payment_links; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payment_links (
    id uuid NOT NULL,
    token character varying(128) NOT NULL,
    invoice_id uuid NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    is_active boolean NOT NULL,
    created_by_user_id uuid NOT NULL,
    access_count integer NOT NULL,
    last_accessed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: payments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payments (
    id uuid NOT NULL,
    status text NOT NULL,
    stripe_payment_method_id text,
    tenant_id uuid NOT NULL,
    description text,
    stripe_payment_intent_id text,
    reference_number text,
    recorded_by_user_id uuid,
    recorded_at timestamp with time zone,
    invoice_id uuid,
    amount_amount numeric(18,2) NOT NULL,
    amount_currency character varying(3) NOT NULL,
    billing_address_city text NOT NULL,
    billing_address_country text NOT NULL,
    billing_address_line1 text NOT NULL,
    billing_address_line2 text,
    billing_address_state text NOT NULL,
    billing_address_zip_code text NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    idempotency_key character varying(200),
    input_hash character varying(64),
    version bigint DEFAULT 0 NOT NULL,
    input_hash_version smallint
);


--
-- Name: payroll_jurisdictions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_jurisdictions (
    id uuid NOT NULL,
    country_code character varying(2) NOT NULL,
    subdivision_code character varying(80),
    locality_code character varying(120),
    CONSTRAINT chk_payroll_country CHECK (((country_code)::text ~ '^[A-Z]{2}$'::text))
);


--
-- Name: payroll_payment_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_payment_events (
    id uuid NOT NULL,
    payment_id uuid NOT NULL,
    source_type character varying(30) NOT NULL,
    source_key character varying(200) NOT NULL,
    provider_key character varying(100),
    actor_id uuid,
    outcome character varying(30) NOT NULL,
    amount numeric(19,4) NOT NULL,
    currency character varying(3) NOT NULL,
    provider_reference character varying(200),
    occurred_at timestamp with time zone NOT NULL,
    status character varying(40) NOT NULL,
    reason character varying(300),
    payload_json jsonb NOT NULL,
    verification_json jsonb NOT NULL,
    resolves_event_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT payroll_payment_events_amount_check CHECK ((amount >= (0)::numeric)),
    CONSTRAINT payroll_payment_events_check CHECK (((((source_type)::text = 'PROVIDER'::text) AND (provider_key IS NOT NULL) AND (actor_id IS NULL)) OR (((source_type)::text = 'BANK'::text) AND (provider_key IS NULL) AND (actor_id IS NOT NULL)))),
    CONSTRAINT payroll_payment_events_outcome_check CHECK (((outcome)::text = ANY (ARRAY[('SUCCEEDED'::character varying)::text, ('FAILED'::character varying)::text]))),
    CONSTRAINT payroll_payment_events_source_type_check CHECK (((source_type)::text = ANY (ARRAY[('PROVIDER'::character varying)::text, ('BANK'::character varying)::text]))),
    CONSTRAINT payroll_payment_events_status_check CHECK (((status)::text = ANY (ARRAY[('APPLIED'::character varying)::text, ('DUPLICATE'::character varying)::text, ('REJECTED'::character varying)::text, ('RECONCILIATION_REQUIRED'::character varying)::text])))
);


--
-- Name: payroll_payments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_payments (
    id uuid NOT NULL,
    payroll_run_item_id uuid NOT NULL,
    attempt_number integer DEFAULT 1 NOT NULL,
    idempotency_key character varying(120) NOT NULL,
    payment_method character varying(30) NOT NULL,
    status character varying(30) DEFAULT 'SCHEDULED'::character varying NOT NULL,
    amount numeric(19,4) NOT NULL,
    currency character varying(3) NOT NULL,
    provider_reference character varying(200),
    failure_code character varying(100),
    failure_message character varying(1000),
    scheduled_at timestamp with time zone,
    succeeded_at timestamp with time zone,
    reconciled_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    provider_key character varying(100),
    destination_reference character varying(200),
    request_snapshot_json jsonb,
    dispatch_started_at timestamp with time zone,
    submitted_at timestamp with time zone,
    scheduled_by uuid,
    reconciled_by uuid,
    reconciliation_reference character varying(200),
    CONSTRAINT chk_payroll_payment_amount CHECK ((amount >= (0)::numeric)),
    CONSTRAINT chk_payroll_payment_attempt CHECK ((attempt_number > 0)),
    CONSTRAINT chk_payroll_payment_method CHECK (((payment_method)::text = ANY (ARRAY[('BANK_TRANSFER'::character varying)::text, ('STRIPE'::character varying)::text, ('MANUAL'::character varying)::text]))),
    CONSTRAINT chk_payroll_payment_status CHECK (((status)::text = ANY (ARRAY[('SCHEDULED'::character varying)::text, ('SUBMITTED'::character varying)::text, ('PROCESSING'::character varying)::text, ('SUCCEEDED'::character varying)::text, ('FAILED'::character varying)::text, ('CANCELLED'::character varying)::text, ('RECONCILIATION_REQUIRED'::character varying)::text])))
);


--
-- Name: payroll_policy_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_policy_versions (
    id uuid NOT NULL,
    policy_code character varying(80) NOT NULL,
    jurisdiction_id uuid NOT NULL,
    worker_classification character varying(30) NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    policy_version integer NOT NULL,
    active boolean DEFAULT true NOT NULL,
    currency character varying(3) NOT NULL,
    calculator_key character varying(100) NOT NULL,
    authoritative_source character varying(1000) NOT NULL,
    configuration_json jsonb NOT NULL,
    CONSTRAINT payroll_policy_versions_check CHECK (((effective_to IS NULL) OR (effective_to >= effective_from))),
    CONSTRAINT payroll_policy_versions_policy_version_check CHECK ((policy_version > 0)),
    CONSTRAINT payroll_policy_versions_worker_classification_check CHECK (((worker_classification)::text = ANY (ARRAY[('EMPLOYEE'::character varying)::text, ('CONTRACTOR'::character varying)::text])))
);


--
-- Name: payroll_run_item_settlements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_run_item_settlements (
    payroll_run_item_id uuid NOT NULL,
    settlement_id uuid NOT NULL
);


--
-- Name: payroll_run_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_run_items (
    id uuid NOT NULL,
    payroll_run_id uuid NOT NULL,
    driver_id uuid NOT NULL,
    currency character varying(3) NOT NULL,
    gross_amount numeric(19,4) NOT NULL,
    income_tax_amount numeric(19,4),
    insurance_amount numeric(19,4),
    other_deduction_amount numeric(19,4) DEFAULT 0 NOT NULL,
    reimbursement_amount numeric(19,4) DEFAULT 0 NOT NULL,
    net_amount numeric(19,4),
    status character varying(30) DEFAULT 'SCHEDULED'::character varying NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    tax_availability character varying(30) DEFAULT 'UNAVAILABLE'::character varying NOT NULL,
    validation_reason character varying(1000),
    jurisdiction_id uuid,
    worker_classification character varying(30),
    payroll_policy_id uuid,
    payroll_policy_version integer,
    effective_date date,
    calculation_snapshot_json jsonb,
    no_payment_required_at timestamp with time zone,
    no_payment_required_by uuid,
    no_payment_reason_code character varying(40),
    no_payment_reason character varying(1000),
    CONSTRAINT chk_payroll_item_resolved CHECK ((((tax_availability)::text <> 'AVAILABLE'::text) OR ((payroll_policy_id IS NOT NULL) AND (payroll_policy_version IS NOT NULL) AND (jurisdiction_id IS NOT NULL) AND (worker_classification IS NOT NULL) AND (effective_date IS NOT NULL) AND (income_tax_amount IS NOT NULL) AND (insurance_amount IS NOT NULL) AND (net_amount IS NOT NULL) AND (calculation_snapshot_json IS NOT NULL)))),
    CONSTRAINT chk_payroll_items_amounts CHECK ((((income_tax_amount IS NULL) OR (income_tax_amount >= (0)::numeric)) AND ((insurance_amount IS NULL) OR (insurance_amount >= (0)::numeric)) AND ((net_amount IS NULL) OR (net_amount >= (0)::numeric)))),
    CONSTRAINT chk_payroll_items_status CHECK (((status)::text = ANY ((ARRAY['CALCULATED'::character varying, 'VALIDATION_REQUIRED'::character varying, 'SCHEDULED'::character varying, 'PAYMENT_PENDING'::character varying, 'PAYMENT_FAILED'::character varying, 'PAID'::character varying, 'NO_PAYMENT_REQUIRED'::character varying])::text[]))),
    CONSTRAINT chk_payroll_no_payment_audit CHECK (((((status)::text = 'NO_PAYMENT_REQUIRED'::text) AND (no_payment_required_at IS NOT NULL) AND (no_payment_required_by IS NOT NULL) AND (no_payment_reason_code IS NOT NULL) AND ((no_payment_reason_code)::text = ANY ((ARRAY['ZERO_NET_PAY'::character varying, 'FULLY_OFFSET_BY_DEDUCTIONS'::character varying, 'MANUAL_ADJUSTMENT_ZERO_BALANCE'::character varying])::text[])) AND (no_payment_reason IS NOT NULL) AND (length(btrim((no_payment_reason)::text)) > 0) AND (net_amount IS NOT NULL) AND (net_amount = (0)::numeric)) OR (((status)::text <> 'NO_PAYMENT_REQUIRED'::text) AND (no_payment_required_at IS NULL) AND (no_payment_required_by IS NULL) AND (no_payment_reason_code IS NULL) AND (no_payment_reason IS NULL)))),
    CONSTRAINT chk_payroll_tax_availability CHECK (((tax_availability)::text = ANY (ARRAY[('AVAILABLE'::character varying)::text, ('UNAVAILABLE'::character varying)::text])))
);


--
-- Name: payroll_runs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_runs (
    id uuid NOT NULL,
    run_number character varying(60) NOT NULL,
    pay_period_id uuid NOT NULL,
    currency character varying(3) NOT NULL,
    status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    calculated_at timestamp with time zone,
    approved_at timestamp with time zone,
    approved_by uuid,
    locked_at timestamp with time zone,
    locked_by uuid,
    paid_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    request_key character varying(120),
    effective_date date,
    calculation_input_json jsonb,
    calculation_snapshot_json jsonb,
    validation_reason character varying(1000),
    reviewed_at timestamp with time zone,
    reviewed_by uuid,
    completed_at timestamp with time zone,
    completed_by uuid,
    completion_source character varying(40),
    CONSTRAINT chk_payroll_completion_audit CHECK (((((status)::text = 'COMPLETED'::text) AND (completed_at IS NOT NULL) AND (completion_source IS NOT NULL) AND ((completion_source)::text = ANY ((ARRAY['PAYMENT_PROVIDER'::character varying, 'BANK_RECONCILIATION'::character varying, 'NO_PAYMENT_DISPOSITION'::character varying, 'LEGACY_PAID_RUN'::character varying])::text[]))) OR (((status)::text <> 'COMPLETED'::text) AND (completed_at IS NULL) AND (completed_by IS NULL) AND (completion_source IS NULL)))),
    CONSTRAINT chk_payroll_runs_status CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'CALCULATED'::character varying, 'VALIDATION_REQUIRED'::character varying, 'IN_REVIEW'::character varying, 'APPROVED'::character varying, 'LOCKED'::character varying, 'PAYMENT_SCHEDULED'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying])::text[])))
);


--
-- Name: payroll_supplements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_supplements (
    id uuid NOT NULL,
    payroll_run_item_id uuid NOT NULL,
    line_class character varying(30) NOT NULL,
    description character varying(300) NOT NULL,
    amount numeric(19,4) NOT NULL,
    CONSTRAINT payroll_supplements_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT payroll_supplements_line_class_check CHECK (((line_class)::text = ANY (ARRAY[('DEDUCTION'::character varying)::text, ('REIMBURSEMENT'::character varying)::text])))
);


--
-- Name: payslips; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payslips (
    id uuid NOT NULL,
    payroll_run_item_id uuid NOT NULL,
    driver_id uuid NOT NULL,
    snapshot_json jsonb NOT NULL,
    pdf_document_id uuid,
    pdf_uri character varying(1000),
    issued_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    pdf_content bytea,
    issued_by uuid,
    renderer_version character varying(60),
    pdf_sha256 character varying(64)
);


--
-- Name: posted_trucks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.posted_trucks (
    id uuid NOT NULL,
    truck_id uuid NOT NULL,
    provider_type text NOT NULL,
    external_post_id character varying(100),
    destination_radius integer,
    available_from timestamp with time zone NOT NULL,
    available_to timestamp with time zone,
    equipment_type character varying(50),
    max_weight integer,
    max_length integer,
    status text NOT NULL,
    expires_at timestamp with time zone,
    last_refreshed_at timestamp with time zone,
    available_at_address_city text NOT NULL,
    available_at_address_country text NOT NULL,
    available_at_address_line1 text NOT NULL,
    available_at_address_line2 text,
    available_at_address_state text NOT NULL,
    available_at_address_zip_code text NOT NULL,
    available_at_location_latitude double precision NOT NULL,
    available_at_location_longitude double precision NOT NULL,
    destination_preference_city text,
    destination_preference_country text,
    destination_preference_line1 text,
    destination_preference_line2 text,
    destination_preference_state text,
    destination_preference_zip_code text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: settlement_billing_adjustments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.settlement_billing_adjustments (
    original_settlement_id uuid NOT NULL,
    affected_document_id uuid NOT NULL,
    original_line_id uuid NOT NULL,
    adjustment_settlement_id uuid,
    command_id uuid NOT NULL,
    policy_id uuid NOT NULL,
    policy_version integer NOT NULL,
    earning_date date NOT NULL,
    revenue_basis character varying(40) NOT NULL,
    economic_delta numeric NOT NULL,
    pay_delta numeric NOT NULL,
    previous_revenue numeric NOT NULL,
    resulting_revenue numeric NOT NULL,
    reason_code character varying(80) NOT NULL,
    reason character varying(300) NOT NULL,
    actor uuid NOT NULL,
    captured_at timestamp with time zone NOT NULL,
    CONSTRAINT settlement_billing_adjustments_check CHECK ((((pay_delta = (0)::numeric) AND (adjustment_settlement_id IS NULL)) OR ((pay_delta <> (0)::numeric) AND (adjustment_settlement_id IS NOT NULL)))),
    CONSTRAINT settlement_billing_adjustments_check1 CHECK ((resulting_revenue = (previous_revenue + economic_delta))),
    CONSTRAINT settlement_billing_adjustments_economic_delta_check CHECK ((economic_delta <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric, '-Infinity'::numeric]))),
    CONSTRAINT settlement_billing_adjustments_pay_delta_check CHECK ((pay_delta <> ALL (ARRAY['NaN'::numeric, 'Infinity'::numeric, '-Infinity'::numeric]))),
    CONSTRAINT settlement_billing_adjustments_reason_check CHECK ((length(TRIM(BOTH FROM reason)) > 0)),
    CONSTRAINT settlement_billing_adjustments_reason_code_check CHECK ((length(TRIM(BOTH FROM reason_code)) > 0)),
    CONSTRAINT settlement_billing_adjustments_resulting_revenue_check CHECK ((resulting_revenue >= (0)::numeric)),
    CONSTRAINT settlement_billing_adjustments_revenue_basis_check CHECK (((revenue_basis)::text = ANY ((ARRAY['PRIMARY_INVOICE_REVENUE'::character varying, 'NET_ELIGIBLE_REVENUE'::character varying, 'INVOICE_SUBTOTAL'::character varying])::text[])))
);


--
-- Name: settlement_lines; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.settlement_lines (
    id uuid NOT NULL,
    settlement_id uuid NOT NULL,
    line_type character varying(50) NOT NULL,
    load_id uuid,
    trip_id uuid,
    accessorial_charge_id uuid,
    expense_id uuid,
    description character varying(300) NOT NULL,
    quantity numeric(19,6),
    unit character varying(30),
    rate numeric(19,6),
    amount numeric(19,4) NOT NULL,
    currency character varying(3) NOT NULL,
    taxable boolean DEFAULT true,
    line_class character varying(30) NOT NULL,
    source_type character varying(40),
    source_id uuid,
    calculation_snapshot_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    business_date date,
    CONSTRAINT chk_settlement_line_class CHECK (((line_class)::text = ANY (ARRAY[('EARNING'::character varying)::text, ('DEDUCTION'::character varying)::text, ('REIMBURSEMENT'::character varying)::text])))
);


--
-- Name: settlement_revenue_commands; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.settlement_revenue_commands (
    id uuid NOT NULL,
    operation character varying(40) NOT NULL,
    request_key character varying(120) NOT NULL,
    input_hash character varying(64) NOT NULL,
    input jsonb NOT NULL,
    outcome jsonb NOT NULL,
    settlement_id uuid NOT NULL,
    actor uuid NOT NULL,
    captured_at timestamp with time zone NOT NULL,
    CONSTRAINT settlement_revenue_commands_input_hash_check CHECK (((input_hash)::text ~ '^[a-f0-9]{64}$'::text)),
    CONSTRAINT settlement_revenue_commands_operation_check CHECK (((operation)::text = ANY ((ARRAY['REVENUE_RECALCULATE'::character varying, 'REVENUE_ADJUSTMENT'::character varying])::text[]))),
    CONSTRAINT settlement_revenue_commands_request_key_check CHECK ((length(TRIM(BOTH FROM request_key)) > 0))
);


--
-- Name: settlements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.settlements (
    id uuid NOT NULL,
    settlement_number character varying(60) NOT NULL,
    driver_id uuid NOT NULL,
    pay_period_id uuid NOT NULL,
    settlement_type character varying(20) DEFAULT 'ORIGINAL'::character varying NOT NULL,
    parent_settlement_id uuid,
    sequence_number integer DEFAULT 0 NOT NULL,
    pay_policy_id uuid NOT NULL,
    pay_policy_version integer NOT NULL,
    status character varying(40) DEFAULT 'DRAFT'::character varying NOT NULL,
    currency character varying(3) NOT NULL,
    mileage_pay numeric(19,4) DEFAULT 0 NOT NULL,
    load_pay numeric(19,4) DEFAULT 0 NOT NULL,
    percentage_pay numeric(19,4) DEFAULT 0 NOT NULL,
    hourly_pay numeric(19,4) DEFAULT 0 NOT NULL,
    accessorial_pay numeric(19,4) DEFAULT 0 NOT NULL,
    bonus_amount numeric(19,4) DEFAULT 0 NOT NULL,
    reimbursement_amount numeric(19,4) DEFAULT 0 NOT NULL,
    deduction_amount numeric(19,4) DEFAULT 0 NOT NULL,
    gross_earnings numeric(19,4) DEFAULT 0 NOT NULL,
    settlement_net numeric(19,4) DEFAULT 0 NOT NULL,
    eligible_miles numeric(19,3),
    loaded_miles numeric(19,3),
    empty_miles numeric(19,3),
    eligible_hours numeric(19,3),
    calculation_snapshot_id uuid NOT NULL,
    calculated_at timestamp with time zone,
    reviewed_at timestamp with time zone,
    reviewed_by uuid,
    approved_at timestamp with time zone,
    approved_by uuid,
    locked_at timestamp with time zone,
    locked_by uuid,
    paid_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    request_key character varying(120),
    validation_reason character varying(1000),
    CONSTRAINT chk_settlements_type CHECK (((settlement_type)::text = ANY (ARRAY[('ORIGINAL'::character varying)::text, ('ADJUSTMENT'::character varying)::text, ('REVERSAL'::character varying)::text])))
);


--
-- Name: shipment_costs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.shipment_costs (
    id uuid NOT NULL,
    load_id uuid,
    trip_id uuid,
    truck_id uuid,
    driver_id uuid,
    category character varying(40) NOT NULL,
    cost_basis character varying(20) NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    source_type character varying(40) NOT NULL,
    source_id uuid,
    allocation_method character varying(40),
    quantity numeric(19,6),
    unit character varying(30),
    unit_rate numeric(19,6),
    amount numeric(19,4) NOT NULL,
    currency character varying(3) NOT NULL,
    incurred_at timestamp with time zone,
    verified_at timestamp with time zone,
    verified_by uuid,
    approved_at timestamp with time zone,
    approved_by uuid,
    posted_at timestamp with time zone,
    calculation_snapshot_id uuid,
    note character varying(2000),
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    voided_at timestamp with time zone,
    voided_by uuid,
    void_reason character varying(500),
    CONSTRAINT chk_shipment_cost_attribution CHECK (((load_id IS NOT NULL) OR (trip_id IS NOT NULL))),
    CONSTRAINT chk_shipment_costs_amount CHECK (((amount >= (0)::numeric) OR (((category)::text = 'DRIVER'::text) AND ((cost_basis)::text = 'ACTUAL'::text) AND ((source_type)::text = ANY (ARRAY[('DRIVER_SETTLEMENT_REVERSAL'::character varying)::text, ('DRIVER_SETTLEMENT_ADJUSTMENT'::character varying)::text]))))),
    CONSTRAINT chk_shipment_costs_basis CHECK (((cost_basis)::text = ANY (ARRAY[('ESTIMATE'::character varying)::text, ('ACCRUAL'::character varying)::text, ('ACTUAL'::character varying)::text]))),
    CONSTRAINT chk_shipment_costs_status CHECK (((status)::text = ANY (ARRAY[('DRAFT'::character varying)::text, ('VERIFIED'::character varying)::text, ('APPROVED'::character varying)::text, ('POSTED'::character varying)::text, ('VOIDED'::character varying)::text])))
);


--
-- Name: telegram_chats; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.telegram_chats (
    id uuid NOT NULL,
    chat_id bigint NOT NULL,
    chat_type text NOT NULL,
    role text,
    user_id uuid,
    username character varying(128),
    first_name character varying(128),
    group_title character varying(256),
    notifications_enabled boolean NOT NULL,
    connected_at timestamp with time zone NOT NULL,
    last_interaction_at timestamp with time zone
);


--
-- Name: tenant_payroll_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tenant_payroll_settings (
    id integer NOT NULL,
    default_jurisdiction_id uuid,
    CONSTRAINT tenant_payroll_settings_id_check CHECK ((id = 1))
);


--
-- Name: tenant_role_claims; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tenant_role_claims (
    id uuid NOT NULL,
    claim_type text NOT NULL,
    claim_value text NOT NULL,
    role_id uuid NOT NULL
);


--
-- Name: tenant_roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tenant_roles (
    id uuid NOT NULL,
    name text NOT NULL,
    display_name text,
    normalized_name text NOT NULL
);


--
-- Name: terminals; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.terminals (
    id uuid NOT NULL,
    name character varying(200) NOT NULL,
    code character varying(5) NOT NULL,
    country_code character varying(2) NOT NULL,
    type text NOT NULL,
    notes character varying(2000),
    address_city text NOT NULL,
    address_country text NOT NULL,
    address_line1 text NOT NULL,
    address_line2 text,
    address_state text NOT NULL,
    address_zip_code text NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    latitude double precision,
    longitude double precision,
    working_hours_open time without time zone,
    working_hours_close time without time zone,
    CONSTRAINT ck_terminals_coordinates_pair CHECK (((latitude IS NULL) = (longitude IS NULL))),
    CONSTRAINT ck_terminals_latitude_range CHECK (((latitude IS NULL) OR ((latitude >= ('-90'::integer)::double precision) AND (latitude <= (90)::double precision)))),
    CONSTRAINT ck_terminals_longitude_range CHECK (((longitude IS NULL) OR ((longitude >= ('-180'::integer)::double precision) AND (longitude <= (180)::double precision))))
);


--
-- Name: time_entries; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.time_entries (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    date timestamp with time zone NOT NULL,
    start_time interval NOT NULL,
    end_time interval NOT NULL,
    total_hours numeric(10,2) NOT NULL,
    type text NOT NULL,
    payroll_invoice_id uuid,
    notes character varying(500),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: tracking_links; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tracking_links (
    id uuid NOT NULL,
    token character varying(128) NOT NULL,
    load_id uuid NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    is_active boolean NOT NULL,
    created_by_user_id uuid NOT NULL,
    access_count integer NOT NULL,
    last_accessed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: trip_driver_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.trip_driver_assignments (
    id uuid NOT NULL,
    trip_id uuid NOT NULL,
    driver_id uuid NOT NULL,
    assignment_type character varying(30) DEFAULT 'PRIMARY'::character varying NOT NULL,
    assigned_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    effective_from timestamp with time zone NOT NULL,
    effective_to timestamp with time zone,
    planned_miles numeric(12,3),
    actual_miles numeric(12,3),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50)
);


--
-- Name: trip_stops; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.trip_stops (
    id uuid NOT NULL,
    type text NOT NULL,
    trip_id uuid NOT NULL,
    "order" integer NOT NULL,
    arrived_at timestamp with time zone,
    load_id uuid NOT NULL,
    address_city text NOT NULL,
    address_country text NOT NULL,
    address_line1 text NOT NULL,
    address_line2 text,
    address_state text NOT NULL,
    address_zip_code text NOT NULL,
    location_latitude double precision NOT NULL,
    location_longitude double precision NOT NULL,
    status character varying(40) DEFAULT 'PENDING'::character varying,
    appointment_start timestamp with time zone,
    appointment_end timestamp with time zone,
    service_started_at timestamp with time zone,
    service_completed_at timestamp with time zone,
    departed_at timestamp with time zone
);


--
-- Name: trips; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.trips (
    id uuid NOT NULL,
    number bigint NOT NULL,
    name text NOT NULL,
    total_distance double precision NOT NULL,
    dispatched_at timestamp with time zone,
    completed_at timestamp with time zone,
    cancelled_at timestamp with time zone,
    status text NOT NULL,
    truck_id uuid,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    created_by character varying(50),
    last_modified_at timestamp with time zone,
    last_modified_by character varying(50),
    planned_distance_miles numeric(12,3),
    actual_distance_miles numeric(12,3),
    loaded_miles numeric(12,3),
    empty_miles numeric(12,3),
    version bigint DEFAULT 0 NOT NULL
);


--
-- Name: COLUMN trips.total_distance; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.trips.total_distance IS 'DEPRECATED: Legacy distance value. Use actual_distance_miles or loaded_miles instead.';


--
-- Name: trips_number_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.trips ALTER COLUMN number ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.trips_number_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: trucks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.trucks (
    id uuid NOT NULL,
    number text NOT NULL,
    type text NOT NULL,
    vehicle_capacity integer NOT NULL,
    status text NOT NULL,
    make text,
    model text,
    year integer,
    vin text,
    license_plate text,
    license_plate_state text,
    is_hazmat_placarded boolean NOT NULL,
    main_driver_id uuid,
    secondary_driver_id uuid,
    adr_equipment_adr_cert_expires_at timestamp with time zone,
    adr_equipment_allowed_classes text NOT NULL,
    adr_equipment_is_adr_certified boolean NOT NULL,
    adr_equipment_orange_plate_number character varying(8),
    current_address_city text,
    current_address_country text,
    current_address_line1 text,
    current_address_line2 text,
    current_address_state text,
    current_address_zip_code text,
    current_location_latitude double precision,
    current_location_longitude double precision,
    version bigint DEFAULT 0 NOT NULL
);


--
-- Name: vehicle_status_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vehicle_status_events (
    id uuid NOT NULL,
    policy_id uuid NOT NULL,
    truck_id uuid NOT NULL,
    kind character varying(20) NOT NULL,
    status text NOT NULL,
    classification character varying(20) NOT NULL,
    occurred_at timestamp with time zone NOT NULL,
    valid_until timestamp with time zone NOT NULL,
    source_type text NOT NULL,
    source_reference text NOT NULL,
    source_version text NOT NULL,
    source_event_id text NOT NULL,
    trip_id uuid,
    load_id uuid,
    execution_reference text,
    supersedes_event_id uuid,
    reason_code text NOT NULL,
    reason text NOT NULL,
    captured_by uuid NOT NULL,
    captured_at timestamp with time zone NOT NULL,
    normalized_input_hash character varying(64) NOT NULL,
    CONSTRAINT vehicle_status_events_check CHECK ((valid_until > occurred_at)),
    CONSTRAINT vehicle_status_events_check1 CHECK ((((classification)::text <> 'PRODUCTIVE'::text) OR (((trip_id IS NOT NULL) OR (load_id IS NOT NULL)) AND (length(btrim(COALESCE(execution_reference, ''::text))) > 0)))),
    CONSTRAINT vehicle_status_events_classification_check CHECK (((classification)::text = ANY ((ARRAY['IN'::character varying, 'OUT'::character varying, 'AVAILABLE'::character varying, 'PRODUCTIVE'::character varying, 'NON_PRODUCTIVE'::character varying, 'EXCLUDED'::character varying, 'UNAVAILABLE'::character varying])::text[]))),
    CONSTRAINT vehicle_status_events_kind_check CHECK (((kind)::text = ANY ((ARRAY['MEMBERSHIP'::character varying, 'CAPACITY'::character varying, 'ACTIVITY'::character varying])::text[]))),
    CONSTRAINT vehicle_status_events_normalized_input_hash_check CHECK (((normalized_input_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT vehicle_status_events_reason_check CHECK ((length(btrim(reason)) > 0)),
    CONSTRAINT vehicle_status_events_reason_code_check CHECK ((length(btrim(reason_code)) > 0)),
    CONSTRAINT vehicle_status_events_source_event_id_check CHECK ((length(btrim(source_event_id)) > 0)),
    CONSTRAINT vehicle_status_events_source_reference_check CHECK ((length(btrim(source_reference)) > 0)),
    CONSTRAINT vehicle_status_events_source_type_check CHECK ((length(btrim(source_type)) > 0)),
    CONSTRAINT vehicle_status_events_source_version_check CHECK ((length(btrim(source_version)) > 0)),
    CONSTRAINT vehicle_status_events_status_check CHECK ((length(btrim(status)) > 0))
);


--
-- Name: accepted_rating_snapshots accepted_rating_snapshots_id_load_id_customer_id_currency_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accepted_rating_snapshots
    ADD CONSTRAINT accepted_rating_snapshots_id_load_id_customer_id_currency_key UNIQUE (id, load_id, customer_id, currency);


--
-- Name: accepted_rating_snapshots accepted_rating_snapshots_operation_idempotency_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accepted_rating_snapshots
    ADD CONSTRAINT accepted_rating_snapshots_operation_idempotency_key_key UNIQUE (operation, idempotency_key);


--
-- Name: accepted_rating_snapshots accepted_rating_snapshots_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accepted_rating_snapshots
    ADD CONSTRAINT accepted_rating_snapshots_pkey PRIMARY KEY (id);


--
-- Name: accessorial_charges accessorial_charges_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accessorial_charges
    ADD CONSTRAINT accessorial_charges_pkey PRIMARY KEY (id);


--
-- Name: ai_load_gap_history ai_load_gap_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_load_gap_history
    ADD CONSTRAINT ai_load_gap_history_pkey PRIMARY KEY (id);


--
-- Name: ai_load_gaps ai_load_gaps_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_load_gaps
    ADD CONSTRAINT ai_load_gaps_pkey PRIMARY KEY (id);


--
-- Name: ai_runs ai_runs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_runs
    ADD CONSTRAINT ai_runs_pkey PRIMARY KEY (id);


--
-- Name: calculation_snapshots calculation_snapshots_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calculation_snapshots
    ADD CONSTRAINT calculation_snapshots_pkey PRIMARY KEY (id);


--
-- Name: settlement_lines chk_settlement_lines_nonnegative; Type: CHECK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE public.settlement_lines
    ADD CONSTRAINT chk_settlement_lines_nonnegative CHECK ((amount >= (0)::numeric)) NOT VALID;


--
-- Name: settlements chk_settlement_workflow_status; Type: CHECK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE public.settlements
    ADD CONSTRAINT chk_settlement_workflow_status CHECK (((status)::text = ANY (ARRAY[('DRAFT'::character varying)::text, ('CALCULATED'::character varying)::text, ('VALIDATION_REQUIRED'::character varying)::text, ('IN_REVIEW'::character varying)::text, ('APPROVED'::character varying)::text, ('LOCKED'::character varying)::text, ('PAYMENT_SCHEDULED'::character varying)::text, ('PAID'::character varying)::text, ('CANCELLED'::character varying)::text]))) NOT VALID;


--
-- Name: settlements chk_settlements_net; Type: CHECK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE public.settlements
    ADD CONSTRAINT chk_settlements_net CHECK ((settlement_net = ((gross_earnings - deduction_amount) + reimbursement_amount))) NOT VALID;


--
-- Name: shipment_costs ck_shipment_costs_void_audit; Type: CHECK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE public.shipment_costs
    ADD CONSTRAINT ck_shipment_costs_void_audit CHECK ((((status)::text <> 'VOIDED'::text) OR ((voided_at IS NOT NULL) AND (void_reason IS NOT NULL)))) NOT VALID;


--
-- Name: contract_load_rating_mileage contract_load_rating_mileage_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.contract_load_rating_mileage
    ADD CONSTRAINT contract_load_rating_mileage_pkey PRIMARY KEY (id);


--
-- Name: customer_rate_rule_versions customer_rate_rule_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rate_rule_versions
    ADD CONSTRAINT customer_rate_rule_versions_pkey PRIMARY KEY (rule_id, rule_version);


--
-- Name: customer_rate_rules customer_rate_rules_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rate_rules
    ADD CONSTRAINT customer_rate_rules_pkey PRIMARY KEY (id);


--
-- Name: customer_rating_contract_versions customer_rating_contract_vers_contract_id_contract_version__key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rating_contract_versions
    ADD CONSTRAINT customer_rating_contract_vers_contract_id_contract_version__key UNIQUE (contract_id, contract_version, currency);


--
-- Name: customer_rating_contract_versions customer_rating_contract_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rating_contract_versions
    ADD CONSTRAINT customer_rating_contract_versions_pkey PRIMARY KEY (contract_id, contract_version);


--
-- Name: customer_rating_contracts customer_rating_contracts_id_customer_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rating_contracts
    ADD CONSTRAINT customer_rating_contracts_id_customer_id_key UNIQUE (id, customer_id);


--
-- Name: customer_rating_contracts customer_rating_contracts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rating_contracts
    ADD CONSTRAINT customer_rating_contracts_pkey PRIMARY KEY (id);


--
-- Name: driver_pay_policies driver_pay_policies_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_pay_policies
    ADD CONSTRAINT driver_pay_policies_pkey PRIMARY KEY (id);


--
-- Name: employee_payroll_profiles employee_payroll_profiles_employee_id_profile_version_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_payroll_profiles
    ADD CONSTRAINT employee_payroll_profiles_employee_id_profile_version_key UNIQUE (employee_id, profile_version);


--
-- Name: employee_payroll_profiles employee_payroll_profiles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_payroll_profiles
    ADD CONSTRAINT employee_payroll_profiles_pkey PRIMARY KEY (id);


--
-- Name: fleet_mileage_attributions fleet_mileage_attributions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_mileage_attributions
    ADD CONSTRAINT fleet_mileage_attributions_pkey PRIMARY KEY (id);


--
-- Name: fleet_mileage_attributions fleet_mileage_attributions_source_type_source_reference_sou_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_mileage_attributions
    ADD CONSTRAINT fleet_mileage_attributions_source_type_source_reference_sou_key UNIQUE (source_type, source_reference, source_version, source_event_id);


--
-- Name: fleet_mileage_attributions fleet_mileage_attributions_supersedes_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_mileage_attributions
    ADD CONSTRAINT fleet_mileage_attributions_supersedes_id_key UNIQUE (supersedes_id);


--
-- Name: fleet_policy_versions fleet_policy_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_policy_versions
    ADD CONSTRAINT fleet_policy_versions_pkey PRIMARY KEY (id);


--
-- Name: fleet_policy_versions fleet_policy_versions_policy_code_policy_version_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_policy_versions
    ADD CONSTRAINT fleet_policy_versions_policy_code_policy_version_key UNIQUE (policy_code, policy_version);


--
-- Name: flyway_schema_history flyway_schema_history_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.flyway_schema_history
    ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);


--
-- Name: invoice_billing_commands invoice_billing_commands_operation_idempotency_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_billing_commands
    ADD CONSTRAINT invoice_billing_commands_operation_idempotency_key_key UNIQUE (operation, idempotency_key);


--
-- Name: invoice_billing_commands invoice_billing_commands_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_billing_commands
    ADD CONSTRAINT invoice_billing_commands_pkey PRIMARY KEY (id);


--
-- Name: invoice_charge_claims invoice_charge_claims_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_charge_claims
    ADD CONSTRAINT invoice_charge_claims_pkey PRIMARY KEY (charge_id);


--
-- Name: invoice_rebill_credit_evidence invoice_rebill_credit_evidence_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_rebill_credit_evidence
    ADD CONSTRAINT invoice_rebill_credit_evidence_pkey PRIMARY KEY (rebill_invoice_id, credit_invoice_id);


--
-- Name: invoice_tax_assessments invoice_tax_assessments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_tax_assessments
    ADD CONSTRAINT invoice_tax_assessments_pkey PRIMARY KEY (id);


--
-- Name: lark_base_sync_audit lark_base_sync_audit_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lark_base_sync_audit
    ADD CONSTRAINT lark_base_sync_audit_pkey PRIMARY KEY (id);


--
-- Name: lark_base_sync_links lark_base_sync_links_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lark_base_sync_links
    ADD CONSTRAINT lark_base_sync_links_pkey PRIMARY KEY (tenant_id, app_scope, table_id, domain, entity_id);


--
-- Name: lark_base_sync_links lark_base_sync_links_tenant_id_app_scope_table_id_record_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lark_base_sync_links
    ADD CONSTRAINT lark_base_sync_links_tenant_id_app_scope_table_id_record_id_key UNIQUE (tenant_id, app_scope, table_id, record_id);


--
-- Name: lark_event_receipts lark_event_receipts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lark_event_receipts
    ADD CONSTRAINT lark_event_receipts_pkey PRIMARY KEY (event_id);


--
-- Name: load_events load_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_events
    ADD CONSTRAINT load_events_pkey PRIMARY KEY (id);


--
-- Name: load_pickup_business_date_changes load_pickup_business_date_change_load_id_previous_change_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_pickup_business_date_changes
    ADD CONSTRAINT load_pickup_business_date_change_load_id_previous_change_id_key UNIQUE NULLS NOT DISTINCT (load_id, previous_change_id);


--
-- Name: load_pickup_business_date_changes load_pickup_business_date_changes_load_id_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_pickup_business_date_changes
    ADD CONSTRAINT load_pickup_business_date_changes_load_id_id_key UNIQUE (load_id, id);


--
-- Name: load_pickup_business_date_changes load_pickup_business_date_changes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_pickup_business_date_changes
    ADD CONSTRAINT load_pickup_business_date_changes_pkey PRIMARY KEY (id);


--
-- Name: optimization_accept_commands optimization_accept_commands_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_accept_commands
    ADD CONSTRAINT optimization_accept_commands_pkey PRIMARY KEY (operation, idempotency_key);


--
-- Name: optimization_acceptances optimization_acceptances_candidate_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_candidate_id_key UNIQUE (candidate_id);


--
-- Name: optimization_acceptances optimization_acceptances_load_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_load_id_key UNIQUE (load_id);


--
-- Name: optimization_acceptances optimization_acceptances_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_pkey PRIMARY KEY (id);


--
-- Name: optimization_acceptances optimization_acceptances_run_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_run_id_key UNIQUE (run_id);


--
-- Name: optimization_assignments optimization_assignments_id_run_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_assignments
    ADD CONSTRAINT optimization_assignments_id_run_id_key UNIQUE (id, run_id);


--
-- Name: optimization_assignments optimization_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_assignments
    ADD CONSTRAINT optimization_assignments_pkey PRIMARY KEY (id);


--
-- Name: optimization_assignments optimization_assignments_run_id_load_id_trip_id_driver_id_t_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_assignments
    ADD CONSTRAINT optimization_assignments_run_id_load_id_trip_id_driver_id_t_key UNIQUE (run_id, load_id, trip_id, driver_id, truck_id);


--
-- Name: optimization_policy_versions optimization_policy_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_policy_versions
    ADD CONSTRAINT optimization_policy_versions_pkey PRIMARY KEY (id);


--
-- Name: optimization_policy_versions optimization_policy_versions_policy_code_policy_version_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_policy_versions
    ADD CONSTRAINT optimization_policy_versions_policy_code_policy_version_key UNIQUE (policy_code, policy_version);


--
-- Name: optimization_qualified_forecast_costs optimization_qualified_forecast_costs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_forecast_costs
    ADD CONSTRAINT optimization_qualified_forecast_costs_pkey PRIMARY KEY (qualified_input_id, cost_id);


--
-- Name: optimization_qualified_inputs optimization_qualified_inputs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_inputs
    ADD CONSTRAINT optimization_qualified_inputs_pkey PRIMARY KEY (id);


--
-- Name: optimization_qualified_inputs optimization_qualified_inputs_supersedes_input_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_inputs
    ADD CONSTRAINT optimization_qualified_inputs_supersedes_input_id_key UNIQUE (supersedes_input_id);


--
-- Name: optimization_runs optimization_runs_idempotency_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_runs
    ADD CONSTRAINT optimization_runs_idempotency_key_key UNIQUE (idempotency_key);


--
-- Name: optimization_runs optimization_runs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_runs
    ADD CONSTRAINT optimization_runs_pkey PRIMARY KEY (id);


--
-- Name: pay_periods pay_periods_period_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pay_periods
    ADD CONSTRAINT pay_periods_period_code_key UNIQUE (period_code);


--
-- Name: pay_periods pay_periods_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pay_periods
    ADD CONSTRAINT pay_periods_pkey PRIMARY KEY (id);


--
-- Name: payment_command_events payment_command_events_payment_id_payment_version_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_command_events
    ADD CONSTRAINT payment_command_events_payment_id_payment_version_key UNIQUE (payment_id, payment_version);


--
-- Name: payment_command_events payment_command_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_command_events
    ADD CONSTRAINT payment_command_events_pkey PRIMARY KEY (id);


--
-- Name: payroll_jurisdictions payroll_jurisdictions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_jurisdictions
    ADD CONSTRAINT payroll_jurisdictions_pkey PRIMARY KEY (id);


--
-- Name: payroll_payment_events payroll_payment_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payment_events
    ADD CONSTRAINT payroll_payment_events_pkey PRIMARY KEY (id);


--
-- Name: payroll_payment_events payroll_payment_events_source_type_provider_key_source_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payment_events
    ADD CONSTRAINT payroll_payment_events_source_type_provider_key_source_key_key UNIQUE NULLS NOT DISTINCT (source_type, provider_key, source_key);


--
-- Name: payroll_payments payroll_payments_idempotency_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payments
    ADD CONSTRAINT payroll_payments_idempotency_key_key UNIQUE (idempotency_key);


--
-- Name: payroll_payments payroll_payments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payments
    ADD CONSTRAINT payroll_payments_pkey PRIMARY KEY (id);


--
-- Name: payroll_policy_versions payroll_policy_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_policy_versions
    ADD CONSTRAINT payroll_policy_versions_pkey PRIMARY KEY (id);


--
-- Name: payroll_policy_versions payroll_policy_versions_policy_code_policy_version_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_policy_versions
    ADD CONSTRAINT payroll_policy_versions_policy_code_policy_version_key UNIQUE (policy_code, policy_version);


--
-- Name: payroll_run_item_settlements payroll_run_item_settlements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_item_settlements
    ADD CONSTRAINT payroll_run_item_settlements_pkey PRIMARY KEY (payroll_run_item_id, settlement_id);


--
-- Name: payroll_run_items payroll_run_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_items
    ADD CONSTRAINT payroll_run_items_pkey PRIMARY KEY (id);


--
-- Name: payroll_runs payroll_runs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_runs
    ADD CONSTRAINT payroll_runs_pkey PRIMARY KEY (id);


--
-- Name: payroll_runs payroll_runs_run_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_runs
    ADD CONSTRAINT payroll_runs_run_number_key UNIQUE (run_number);


--
-- Name: payroll_supplements payroll_supplements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_supplements
    ADD CONSTRAINT payroll_supplements_pkey PRIMARY KEY (id);


--
-- Name: payslips payslips_payroll_run_item_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslips
    ADD CONSTRAINT payslips_payroll_run_item_id_key UNIQUE (payroll_run_item_id);


--
-- Name: payslips payslips_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslips
    ADD CONSTRAINT payslips_pkey PRIMARY KEY (id);


--
-- Name: __EFMigrationsHistory pk___ef_migrations_history; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public."__EFMigrationsHistory"
    ADD CONSTRAINT pk___ef_migrations_history PRIMARY KEY (migration_id);


--
-- Name: accident_reports pk_accident_reports; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accident_reports
    ADD CONSTRAINT pk_accident_reports PRIMARY KEY (id);


--
-- Name: accident_third_parties pk_accident_third_parties; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accident_third_parties
    ADD CONSTRAINT pk_accident_third_parties PRIMARY KEY (id);


--
-- Name: accident_witnesses pk_accident_witnesses; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accident_witnesses
    ADD CONSTRAINT pk_accident_witnesses PRIMARY KEY (id);


--
-- Name: ai_dispatch_decisions pk_ai_dispatch_decisions; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_dispatch_decisions
    ADD CONSTRAINT pk_ai_dispatch_decisions PRIMARY KEY (id);


--
-- Name: ai_dispatch_sessions pk_ai_dispatch_sessions; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_dispatch_sessions
    ADD CONSTRAINT pk_ai_dispatch_sessions PRIMARY KEY (id);


--
-- Name: api_keys pk_api_keys; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_keys
    ADD CONSTRAINT pk_api_keys PRIMARY KEY (id);


--
-- Name: condition_defects pk_condition_defects; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.condition_defects
    ADD CONSTRAINT pk_condition_defects PRIMARY KEY (id);


--
-- Name: containers pk_containers; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.containers
    ADD CONSTRAINT pk_containers PRIMARY KEY (id);


--
-- Name: customer_users pk_customer_users; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_users
    ADD CONSTRAINT pk_customer_users PRIMARY KEY (id);


--
-- Name: customers pk_customers; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customers
    ADD CONSTRAINT pk_customers PRIMARY KEY (id);


--
-- Name: documents pk_documents; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT pk_documents PRIMARY KEY (id);


--
-- Name: driver_bank_accounts pk_driver_bank_accounts; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_bank_accounts
    ADD CONSTRAINT pk_driver_bank_accounts PRIMARY KEY (id);


--
-- Name: driver_behavior_events pk_driver_behavior_events; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_behavior_events
    ADD CONSTRAINT pk_driver_behavior_events PRIMARY KEY (id);


--
-- Name: driver_certifications pk_driver_certifications; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_certifications
    ADD CONSTRAINT pk_driver_certifications PRIMARY KEY (id);


--
-- Name: driver_dependents pk_driver_dependents; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_dependents
    ADD CONSTRAINT pk_driver_dependents PRIMARY KEY (id);


--
-- Name: driver_emergency_contacts pk_driver_emergency_contacts; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_emergency_contacts
    ADD CONSTRAINT pk_driver_emergency_contacts PRIMARY KEY (id);


--
-- Name: driver_health_checks pk_driver_health_checks; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_health_checks
    ADD CONSTRAINT pk_driver_health_checks PRIMARY KEY (id);


--
-- Name: driver_hos_statuses pk_driver_hos_statuses; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_hos_statuses
    ADD CONSTRAINT pk_driver_hos_statuses PRIMARY KEY (id);


--
-- Name: driver_insurances pk_driver_insurances; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_insurances
    ADD CONSTRAINT pk_driver_insurances PRIMARY KEY (id);


--
-- Name: driver_licenses pk_driver_licenses; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_licenses
    ADD CONSTRAINT pk_driver_licenses PRIMARY KEY (id);


--
-- Name: driver_operational_statuses pk_driver_operational_statuses; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_operational_statuses
    ADD CONSTRAINT pk_driver_operational_statuses PRIMARY KEY (id);


--
-- Name: driver_profiles pk_driver_profiles; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_profiles
    ADD CONSTRAINT pk_driver_profiles PRIMARY KEY (id);


--
-- Name: driver_violations pk_driver_violations; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_violations
    ADD CONSTRAINT pk_driver_violations PRIMARY KEY (id);


--
-- Name: dvir_defects pk_dvir_defects; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dvir_defects
    ADD CONSTRAINT pk_dvir_defects PRIMARY KEY (id);


--
-- Name: dvir_reports pk_dvir_reports; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dvir_reports
    ADD CONSTRAINT pk_dvir_reports PRIMARY KEY (id);


--
-- Name: eld_driver_mappings pk_eld_driver_mappings; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.eld_driver_mappings
    ADD CONSTRAINT pk_eld_driver_mappings PRIMARY KEY (id);


--
-- Name: eld_provider_configurations pk_eld_provider_configurations; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.eld_provider_configurations
    ADD CONSTRAINT pk_eld_provider_configurations PRIMARY KEY (id);


--
-- Name: eld_vehicle_mappings pk_eld_vehicle_mappings; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.eld_vehicle_mappings
    ADD CONSTRAINT pk_eld_vehicle_mappings PRIMARY KEY (id);


--
-- Name: employees pk_employees; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employees
    ADD CONSTRAINT pk_employees PRIMARY KEY (id);


--
-- Name: employment_contracts pk_employment_contracts; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employment_contracts
    ADD CONSTRAINT pk_employment_contracts PRIMARY KEY (id);


--
-- Name: expenses pk_expenses; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expenses
    ADD CONSTRAINT pk_expenses PRIMARY KEY (id);


--
-- Name: hos_logs pk_hos_logs; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hos_logs
    ADD CONSTRAINT pk_hos_logs PRIMARY KEY (id);


--
-- Name: hos_violations pk_hos_violations; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hos_violations
    ADD CONSTRAINT pk_hos_violations PRIMARY KEY (id);


--
-- Name: invoice_line_items pk_invoice_line_items; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_line_items
    ADD CONSTRAINT pk_invoice_line_items PRIMARY KEY (id);


--
-- Name: invoices pk_invoices; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT pk_invoices PRIMARY KEY (id);


--
-- Name: lark_user_mappings pk_lark_user_mappings; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lark_user_mappings
    ADD CONSTRAINT pk_lark_user_mappings PRIMARY KEY (id);


--
-- Name: load_board_configurations pk_load_board_configurations; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_board_configurations
    ADD CONSTRAINT pk_load_board_configurations PRIMARY KEY (id);


--
-- Name: load_board_listings pk_load_board_listings; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_board_listings
    ADD CONSTRAINT pk_load_board_listings PRIMARY KEY (id);


--
-- Name: load_condition_reports pk_load_condition_reports; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_condition_reports
    ADD CONSTRAINT pk_load_condition_reports PRIMARY KEY (id);


--
-- Name: load_exceptions pk_load_exceptions; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_exceptions
    ADD CONSTRAINT pk_load_exceptions PRIMARY KEY (id);


--
-- Name: loads pk_loads; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.loads
    ADD CONSTRAINT pk_loads PRIMARY KEY (id);


--
-- Name: maintenance_parts pk_maintenance_parts; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_parts
    ADD CONSTRAINT pk_maintenance_parts PRIMARY KEY (id);


--
-- Name: maintenance_records pk_maintenance_records; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_records
    ADD CONSTRAINT pk_maintenance_records PRIMARY KEY (id);


--
-- Name: maintenance_schedules pk_maintenance_schedules; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_schedules
    ADD CONSTRAINT pk_maintenance_schedules PRIMARY KEY (id);


--
-- Name: notifications pk_notifications; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT pk_notifications PRIMARY KEY (id);


--
-- Name: payment_links pk_payment_links; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_links
    ADD CONSTRAINT pk_payment_links PRIMARY KEY (id);


--
-- Name: payments pk_payments; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT pk_payments PRIMARY KEY (id);


--
-- Name: posted_trucks pk_posted_trucks; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.posted_trucks
    ADD CONSTRAINT pk_posted_trucks PRIMARY KEY (id);


--
-- Name: telegram_chats pk_telegram_chats; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.telegram_chats
    ADD CONSTRAINT pk_telegram_chats PRIMARY KEY (id);


--
-- Name: tenant_role_claims pk_tenant_role_claims; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_role_claims
    ADD CONSTRAINT pk_tenant_role_claims PRIMARY KEY (id);


--
-- Name: tenant_roles pk_tenant_roles; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_roles
    ADD CONSTRAINT pk_tenant_roles PRIMARY KEY (id);


--
-- Name: terminals pk_terminals; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.terminals
    ADD CONSTRAINT pk_terminals PRIMARY KEY (id);


--
-- Name: time_entries pk_time_entries; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT pk_time_entries PRIMARY KEY (id);


--
-- Name: tracking_links pk_tracking_links; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_links
    ADD CONSTRAINT pk_tracking_links PRIMARY KEY (id);


--
-- Name: trip_stops pk_trip_stops; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trip_stops
    ADD CONSTRAINT pk_trip_stops PRIMARY KEY (id);


--
-- Name: trips pk_trips; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trips
    ADD CONSTRAINT pk_trips PRIMARY KEY (id);


--
-- Name: trucks pk_trucks; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trucks
    ADD CONSTRAINT pk_trucks PRIMARY KEY (id);


--
-- Name: settlement_billing_adjustments settlement_billing_adjustments_command_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_billing_adjustments
    ADD CONSTRAINT settlement_billing_adjustments_command_id_key UNIQUE (command_id);


--
-- Name: settlement_billing_adjustments settlement_billing_adjustments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_billing_adjustments
    ADD CONSTRAINT settlement_billing_adjustments_pkey PRIMARY KEY (original_settlement_id, affected_document_id);


--
-- Name: settlement_lines settlement_lines_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_lines
    ADD CONSTRAINT settlement_lines_pkey PRIMARY KEY (id);


--
-- Name: settlement_revenue_commands settlement_revenue_commands_operation_request_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_revenue_commands
    ADD CONSTRAINT settlement_revenue_commands_operation_request_key_key UNIQUE (operation, request_key);


--
-- Name: settlement_revenue_commands settlement_revenue_commands_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_revenue_commands
    ADD CONSTRAINT settlement_revenue_commands_pkey PRIMARY KEY (id);


--
-- Name: settlements settlements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlements
    ADD CONSTRAINT settlements_pkey PRIMARY KEY (id);


--
-- Name: settlements settlements_settlement_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlements
    ADD CONSTRAINT settlements_settlement_number_key UNIQUE (settlement_number);


--
-- Name: shipment_costs shipment_costs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shipment_costs
    ADD CONSTRAINT shipment_costs_pkey PRIMARY KEY (id);


--
-- Name: tenant_payroll_settings tenant_payroll_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_payroll_settings
    ADD CONSTRAINT tenant_payroll_settings_pkey PRIMARY KEY (id);


--
-- Name: trip_driver_assignments trip_driver_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trip_driver_assignments
    ADD CONSTRAINT trip_driver_assignments_pkey PRIMARY KEY (id);


--
-- Name: ai_load_gaps uq_ai_load_gaps_tenant_load_rule; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_load_gaps
    ADD CONSTRAINT uq_ai_load_gaps_tenant_load_rule UNIQUE (tenant_id, load_id, rule_code);


--
-- Name: driver_operational_statuses uq_driver_operational_statuses_employee; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_operational_statuses
    ADD CONSTRAINT uq_driver_operational_statuses_employee UNIQUE (employee_id);


--
-- Name: driver_pay_policies uq_driver_pay_policies_version; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_pay_policies
    ADD CONSTRAINT uq_driver_pay_policies_version UNIQUE (policy_code, policy_version);


--
-- Name: lark_user_mappings uq_lark_user_mappings_open_id; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lark_user_mappings
    ADD CONSTRAINT uq_lark_user_mappings_open_id UNIQUE (open_id);


--
-- Name: lark_user_mappings uq_lark_user_mappings_union_id; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lark_user_mappings
    ADD CONSTRAINT uq_lark_user_mappings_union_id UNIQUE (union_id);


--
-- Name: payroll_run_item_settlements uq_payroll_item_settlement; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_item_settlements
    ADD CONSTRAINT uq_payroll_item_settlement UNIQUE (settlement_id);


--
-- Name: payroll_run_items uq_payroll_items_run_driver_currency; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_items
    ADD CONSTRAINT uq_payroll_items_run_driver_currency UNIQUE (payroll_run_id, driver_id, currency);


--
-- Name: payroll_jurisdictions uq_payroll_jurisdiction; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_jurisdictions
    ADD CONSTRAINT uq_payroll_jurisdiction UNIQUE NULLS NOT DISTINCT (country_code, subdivision_code, locality_code);


--
-- Name: payroll_payments uq_payroll_payment_attempt; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payments
    ADD CONSTRAINT uq_payroll_payment_attempt UNIQUE (payroll_run_item_id, attempt_number);


--
-- Name: vehicle_status_events vehicle_status_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_status_events
    ADD CONSTRAINT vehicle_status_events_pkey PRIMARY KEY (id);


--
-- Name: vehicle_status_events vehicle_status_events_source_type_source_reference_source_v_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_status_events
    ADD CONSTRAINT vehicle_status_events_source_type_source_reference_source_v_key UNIQUE (source_type, source_reference, source_version, source_event_id);


--
-- Name: vehicle_status_events vehicle_status_events_supersedes_event_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_status_events
    ADD CONSTRAINT vehicle_status_events_supersedes_event_id_key UNIQUE (supersedes_event_id);


--
-- Name: flyway_schema_history_s_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX flyway_schema_history_s_idx ON public.flyway_schema_history USING btree (success);


--
-- Name: idx_ai_load_gap_history_gap; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ai_load_gap_history_gap ON public.ai_load_gap_history USING btree (gap_id);


--
-- Name: idx_ai_load_gaps_load_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ai_load_gaps_load_status ON public.ai_load_gaps USING btree (load_id, status);


--
-- Name: idx_ai_load_gaps_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ai_load_gaps_tenant ON public.ai_load_gaps USING btree (tenant_id);


--
-- Name: idx_ai_runs_load; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ai_runs_load ON public.ai_runs USING btree (load_id);


--
-- Name: idx_ai_runs_tenant_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ai_runs_tenant_created ON public.ai_runs USING btree (tenant_id, created_at DESC);


--
-- Name: idx_lark_base_sync_state; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_lark_base_sync_state ON public.lark_base_sync_links USING btree (tenant_id, state, entity_id);


--
-- Name: idx_lark_event_receipts_completed; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_lark_event_receipts_completed ON public.lark_event_receipts USING btree (status, completed_at);


--
-- Name: idx_lark_event_receipts_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_lark_event_receipts_due ON public.lark_event_receipts USING btree (status, next_attempt_at);


--
-- Name: idx_lark_event_receipts_expires_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_lark_event_receipts_expires_at ON public.lark_event_receipts USING btree (expires_at);


--
-- Name: idx_lark_event_receipts_lease; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_lark_event_receipts_lease ON public.lark_event_receipts USING btree (status, locked_until);


--
-- Name: ix_accepted_rating_snapshots_load; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accepted_rating_snapshots_load ON public.accepted_rating_snapshots USING btree (load_id);


--
-- Name: ix_accepted_rating_snapshots_supersedes; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accepted_rating_snapshots_supersedes ON public.accepted_rating_snapshots USING btree (supersedes_snapshot_id);


--
-- Name: ix_accessorial_charges_load_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accessorial_charges_load_status ON public.accessorial_charges USING btree (load_id, status);


--
-- Name: ix_accident_reports_driver_id_accident_date_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accident_reports_driver_id_accident_date_time ON public.accident_reports USING btree (driver_id, accident_date_time);


--
-- Name: ix_accident_reports_reviewed_by_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accident_reports_reviewed_by_id ON public.accident_reports USING btree (reviewed_by_id);


--
-- Name: ix_accident_reports_severity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accident_reports_severity ON public.accident_reports USING btree (severity);


--
-- Name: ix_accident_reports_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accident_reports_status ON public.accident_reports USING btree (status);


--
-- Name: ix_accident_reports_trip_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accident_reports_trip_id ON public.accident_reports USING btree (trip_id);


--
-- Name: ix_accident_reports_truck_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accident_reports_truck_id ON public.accident_reports USING btree (truck_id);


--
-- Name: ix_accident_third_parties_accident_report_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accident_third_parties_accident_report_id ON public.accident_third_parties USING btree (accident_report_id);


--
-- Name: ix_accident_witnesses_accident_report_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_accident_witnesses_accident_report_id ON public.accident_witnesses USING btree (accident_report_id);


--
-- Name: ix_ai_dispatch_decisions_session_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_ai_dispatch_decisions_session_id ON public.ai_dispatch_decisions USING btree (session_id);


--
-- Name: ix_ai_dispatch_decisions_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_ai_dispatch_decisions_status ON public.ai_dispatch_decisions USING btree (status);


--
-- Name: ix_ai_dispatch_sessions_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_ai_dispatch_sessions_number ON public.ai_dispatch_sessions USING btree (number);


--
-- Name: ix_api_keys_key_hash; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_api_keys_key_hash ON public.api_keys USING btree (key_hash);


--
-- Name: ix_calculation_snapshots_correlation; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_calculation_snapshots_correlation ON public.calculation_snapshots USING btree (correlation_id);


--
-- Name: ix_calculation_snapshots_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_calculation_snapshots_entity ON public.calculation_snapshots USING btree (entity_type, entity_id);


--
-- Name: ix_condition_defects_load_condition_report_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_condition_defects_load_condition_report_id ON public.condition_defects USING btree (load_condition_report_id);


--
-- Name: ix_condition_defects_part_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_condition_defects_part_category ON public.condition_defects USING btree (part_category);


--
-- Name: ix_containers_current_terminal_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_containers_current_terminal_id ON public.containers USING btree (current_terminal_id);


--
-- Name: ix_containers_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_containers_number ON public.containers USING btree (number);


--
-- Name: ix_contract_load_rating_mileage_load; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_contract_load_rating_mileage_load ON public.contract_load_rating_mileage USING btree (load_id);


--
-- Name: ix_customer_rate_rule_effective_priority; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_customer_rate_rule_effective_priority ON public.customer_rate_rule_versions USING btree (effective_from, priority);


--
-- Name: ix_customer_users_customer_id_user_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_customer_users_customer_id_user_id ON public.customer_users USING btree (customer_id, user_id);


--
-- Name: ix_customer_users_email; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_customer_users_email ON public.customer_users USING btree (email);


--
-- Name: ix_customer_users_user_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_customer_users_user_id ON public.customer_users USING btree (user_id);


--
-- Name: ix_documents_accident_report_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_documents_accident_report_id ON public.documents USING btree (accident_report_id);


--
-- Name: ix_documents_dvir_report_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_documents_dvir_report_id ON public.documents USING btree (dvir_report_id);


--
-- Name: ix_documents_employee_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_documents_employee_id ON public.documents USING btree (employee_id);


--
-- Name: ix_documents_load_condition_report_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_documents_load_condition_report_id ON public.documents USING btree (load_condition_report_id);


--
-- Name: ix_documents_load_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_documents_load_id ON public.documents USING btree (load_id);


--
-- Name: ix_documents_maintenance_record_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_documents_maintenance_record_id ON public.documents USING btree (maintenance_record_id);


--
-- Name: ix_documents_trip_stop_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_documents_trip_stop_id ON public.documents USING btree (trip_stop_id);


--
-- Name: ix_documents_truck_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_documents_truck_id ON public.documents USING btree (truck_id);


--
-- Name: ix_documents_uploaded_by_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_documents_uploaded_by_id ON public.documents USING btree (uploaded_by_id);


--
-- Name: ix_driver_bank_accounts_account_number_hmac; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_bank_accounts_account_number_hmac ON public.driver_bank_accounts USING btree (account_number_hmac);


--
-- Name: ix_driver_bank_accounts_employee_active_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_bank_accounts_employee_active_created ON public.driver_bank_accounts USING btree (employee_id, active, created_at DESC);


--
-- Name: ix_driver_behavior_events_employee_id_occurred_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_behavior_events_employee_id_occurred_at ON public.driver_behavior_events USING btree (employee_id, occurred_at);


--
-- Name: ix_driver_behavior_events_event_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_behavior_events_event_type ON public.driver_behavior_events USING btree (event_type);


--
-- Name: ix_driver_behavior_events_external_event_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_behavior_events_external_event_id ON public.driver_behavior_events USING btree (external_event_id);


--
-- Name: ix_driver_behavior_events_reviewed_by_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_behavior_events_reviewed_by_id ON public.driver_behavior_events USING btree (reviewed_by_id);


--
-- Name: ix_driver_behavior_events_truck_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_behavior_events_truck_id ON public.driver_behavior_events USING btree (truck_id);


--
-- Name: ix_driver_certifications_employee_expiry; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_certifications_employee_expiry ON public.driver_certifications USING btree (employee_id, expiry_date);


--
-- Name: ix_driver_dependents_employee_active_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_dependents_employee_active_created ON public.driver_dependents USING btree (employee_id, active, created_at DESC);


--
-- Name: ix_driver_dependents_national_id_hmac; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_dependents_national_id_hmac ON public.driver_dependents USING btree (national_id_number_hmac);


--
-- Name: ix_driver_dependents_tax_code_hmac; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_dependents_tax_code_hmac ON public.driver_dependents USING btree (tax_code_hmac);


--
-- Name: ix_driver_emergency_contacts_employee_active_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_emergency_contacts_employee_active_created ON public.driver_emergency_contacts USING btree (employee_id, active, created_at);


--
-- Name: ix_driver_health_checks_employee_expiry; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_health_checks_employee_expiry ON public.driver_health_checks USING btree (employee_id, expiry_date);


--
-- Name: ix_driver_hos_statuses_employee_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_driver_hos_statuses_employee_id ON public.driver_hos_statuses USING btree (employee_id);


--
-- Name: ix_driver_insurances_employee_period; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_insurances_employee_period ON public.driver_insurances USING btree (employee_id, participation_start_date DESC, created_at DESC);


--
-- Name: ix_driver_insurances_health_card_hmac; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_insurances_health_card_hmac ON public.driver_insurances USING btree (health_insurance_card_number_hmac);


--
-- Name: ix_driver_insurances_social_number_hmac; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_insurances_social_number_hmac ON public.driver_insurances USING btree (social_insurance_number_hmac);


--
-- Name: ix_driver_licenses_back_image_document_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_licenses_back_image_document_id ON public.driver_licenses USING btree (back_image_document_id);


--
-- Name: ix_driver_licenses_document_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_licenses_document_id ON public.driver_licenses USING btree (document_id);


--
-- Name: ix_driver_licenses_employee_id_license_hmac_country; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_driver_licenses_employee_id_license_hmac_country ON public.driver_licenses USING btree (employee_id, license_number_hmac, issuing_country);


--
-- Name: ix_driver_licenses_expires_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_licenses_expires_at ON public.driver_licenses USING btree (expires_at);


--
-- Name: ix_driver_licenses_front_image_document_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_licenses_front_image_document_id ON public.driver_licenses USING btree (front_image_document_id);


--
-- Name: ix_driver_operational_statuses_availability_employee; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_operational_statuses_availability_employee ON public.driver_operational_statuses USING btree (availability, employee_id);


--
-- Name: ix_driver_violations_document_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_violations_document_id ON public.driver_violations USING btree (document_id);


--
-- Name: ix_driver_violations_employee_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_violations_employee_date ON public.driver_violations USING btree (employee_id, violation_date DESC, id);


--
-- Name: ix_driver_violations_trip_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_driver_violations_trip_id ON public.driver_violations USING btree (trip_id);


--
-- Name: ix_dvir_defects_category_severity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_dvir_defects_category_severity ON public.dvir_defects USING btree (category, severity);


--
-- Name: ix_dvir_defects_corrected_by_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_dvir_defects_corrected_by_id ON public.dvir_defects USING btree (corrected_by_id);


--
-- Name: ix_dvir_defects_dvir_report_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_dvir_defects_dvir_report_id ON public.dvir_defects USING btree (dvir_report_id);


--
-- Name: ix_dvir_reports_driver_id_inspection_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_dvir_reports_driver_id_inspection_date ON public.dvir_reports USING btree (driver_id, inspection_date);


--
-- Name: ix_dvir_reports_reviewed_by_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_dvir_reports_reviewed_by_id ON public.dvir_reports USING btree (reviewed_by_id);


--
-- Name: ix_dvir_reports_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_dvir_reports_status ON public.dvir_reports USING btree (status);


--
-- Name: ix_dvir_reports_trip_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_dvir_reports_trip_id ON public.dvir_reports USING btree (trip_id);


--
-- Name: ix_dvir_reports_truck_id_inspection_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_dvir_reports_truck_id_inspection_date ON public.dvir_reports USING btree (truck_id, inspection_date);


--
-- Name: ix_eld_driver_mappings_employee_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_eld_driver_mappings_employee_id ON public.eld_driver_mappings USING btree (employee_id);


--
-- Name: ix_eld_driver_mappings_provider_type_employee_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_eld_driver_mappings_provider_type_employee_id ON public.eld_driver_mappings USING btree (provider_type, employee_id);


--
-- Name: ix_eld_driver_mappings_provider_type_external_driver_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_eld_driver_mappings_provider_type_external_driver_id ON public.eld_driver_mappings USING btree (provider_type, external_driver_id);


--
-- Name: ix_eld_provider_configurations_provider_type; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_eld_provider_configurations_provider_type ON public.eld_provider_configurations USING btree (provider_type);


--
-- Name: ix_eld_vehicle_mappings_provider_type_external_vehicle_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_eld_vehicle_mappings_provider_type_external_vehicle_id ON public.eld_vehicle_mappings USING btree (provider_type, external_vehicle_id);


--
-- Name: ix_eld_vehicle_mappings_provider_type_truck_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_eld_vehicle_mappings_provider_type_truck_id ON public.eld_vehicle_mappings USING btree (provider_type, truck_id);


--
-- Name: ix_eld_vehicle_mappings_truck_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_eld_vehicle_mappings_truck_id ON public.eld_vehicle_mappings USING btree (truck_id);


--
-- Name: ix_employees_role_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_employees_role_id ON public.employees USING btree (role_id);


--
-- Name: ix_employment_contracts_employee_effective; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_employment_contracts_employee_effective ON public.employment_contracts USING btree (employee_id, effective_date DESC, created_at DESC);


--
-- Name: ix_expenses_expense_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_expenses_expense_date ON public.expenses USING btree (expense_date);


--
-- Name: ix_expenses_load_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_expenses_load_id ON public.expenses USING btree (load_id);


--
-- Name: ix_expenses_maintenance_record_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_expenses_maintenance_record_id ON public.expenses USING btree (maintenance_record_id);


--
-- Name: ix_expenses_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_expenses_number ON public.expenses USING btree (number);


--
-- Name: ix_expenses_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_expenses_status ON public.expenses USING btree (status);


--
-- Name: ix_expenses_trip_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_expenses_trip_id ON public.expenses USING btree (trip_id);


--
-- Name: ix_expenses_truck_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_expenses_truck_id ON public.expenses USING btree (truck_id);


--
-- Name: ix_expenses_truck_id1; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_expenses_truck_id1 ON public.expenses USING btree (truck_expense_truck_id);


--
-- Name: ix_expenses_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_expenses_type ON public.expenses USING btree (type);


--
-- Name: ix_fleet_mileage_period; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_fleet_mileage_period ON public.fleet_mileage_attributions USING btree (policy_id, truck_id, completed_at);


--
-- Name: ix_hos_logs_employee_id_log_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_hos_logs_employee_id_log_date ON public.hos_logs USING btree (employee_id, log_date);


--
-- Name: ix_hos_logs_external_log_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_hos_logs_external_log_id ON public.hos_logs USING btree (external_log_id);


--
-- Name: ix_hos_violations_employee_id_violation_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_hos_violations_employee_id_violation_date ON public.hos_violations USING btree (employee_id, violation_date);


--
-- Name: ix_hos_violations_external_violation_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_hos_violations_external_violation_id ON public.hos_violations USING btree (external_violation_id);


--
-- Name: ix_invoice_line_items_invoice_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_invoice_line_items_invoice_id ON public.invoice_line_items USING btree (invoice_id);


--
-- Name: ix_invoices_customer_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_invoices_customer_id ON public.invoices USING btree (customer_id);


--
-- Name: ix_invoices_employee_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_invoices_employee_id ON public.invoices USING btree (employee_id);


--
-- Name: ix_invoices_load_documents; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_invoices_load_documents ON public.invoices USING btree (load_id, subtotal_currency, invoice_purpose);


--
-- Name: ix_invoices_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_invoices_number ON public.invoices USING btree (number);


--
-- Name: ix_lark_user_mappings_email; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_lark_user_mappings_email ON public.lark_user_mappings USING btree (email);


--
-- Name: ix_lark_user_mappings_employee_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_lark_user_mappings_employee_id ON public.lark_user_mappings USING btree (employee_id);


--
-- Name: ix_load_board_configurations_provider_type; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_load_board_configurations_provider_type ON public.load_board_configurations USING btree (provider_type);


--
-- Name: ix_load_board_listings_expires_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_board_listings_expires_at ON public.load_board_listings USING btree (expires_at);


--
-- Name: ix_load_board_listings_external_listing_id_provider_type; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_load_board_listings_external_listing_id_provider_type ON public.load_board_listings USING btree (external_listing_id, provider_type);


--
-- Name: ix_load_board_listings_load_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_board_listings_load_id ON public.load_board_listings USING btree (load_id);


--
-- Name: ix_load_board_listings_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_board_listings_status ON public.load_board_listings USING btree (status);


--
-- Name: ix_load_condition_reports_container_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_condition_reports_container_number ON public.load_condition_reports USING btree (container_number);


--
-- Name: ix_load_condition_reports_inspected_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_condition_reports_inspected_at ON public.load_condition_reports USING btree (inspected_at);


--
-- Name: ix_load_condition_reports_inspected_by_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_condition_reports_inspected_by_id ON public.load_condition_reports USING btree (inspected_by_id);


--
-- Name: ix_load_condition_reports_load_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_condition_reports_load_id ON public.load_condition_reports USING btree (load_id);


--
-- Name: ix_load_condition_reports_vin; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_condition_reports_vin ON public.load_condition_reports USING btree (vin);


--
-- Name: ix_load_events_load_occurred; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_events_load_occurred ON public.load_events USING btree (load_id, occurred_at);


--
-- Name: ix_load_exceptions_load_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_exceptions_load_id ON public.load_exceptions USING btree (load_id);


--
-- Name: ix_load_exceptions_resolved_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_load_exceptions_resolved_at ON public.load_exceptions USING btree (resolved_at);


--
-- Name: ix_loads_assigned_dispatcher_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_loads_assigned_dispatcher_id ON public.loads USING btree (assigned_dispatcher_id);


--
-- Name: ix_loads_assigned_truck_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_loads_assigned_truck_id ON public.loads USING btree (assigned_truck_id);


--
-- Name: ix_loads_container_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_loads_container_id ON public.loads USING btree (container_id);


--
-- Name: ix_loads_customer_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_loads_customer_id ON public.loads USING btree (customer_id);


--
-- Name: ix_loads_destination_terminal_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_loads_destination_terminal_id ON public.loads USING btree (destination_terminal_id);


--
-- Name: ix_loads_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_loads_number ON public.loads USING btree (number);


--
-- Name: ix_loads_origin_terminal_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_loads_origin_terminal_id ON public.loads USING btree (origin_terminal_id);


--
-- Name: ix_maintenance_parts_maintenance_record_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_parts_maintenance_record_id ON public.maintenance_parts USING btree (maintenance_record_id);


--
-- Name: ix_maintenance_records_maintenance_schedule_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_records_maintenance_schedule_id ON public.maintenance_records USING btree (maintenance_schedule_id);


--
-- Name: ix_maintenance_records_maintenance_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_records_maintenance_type ON public.maintenance_records USING btree (maintenance_type);


--
-- Name: ix_maintenance_records_performed_by_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_records_performed_by_id ON public.maintenance_records USING btree (performed_by_id);


--
-- Name: ix_maintenance_records_truck_id_service_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_records_truck_id_service_date ON public.maintenance_records USING btree (truck_id, service_date);


--
-- Name: ix_maintenance_schedules_is_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_schedules_is_active ON public.maintenance_schedules USING btree (is_active);


--
-- Name: ix_maintenance_schedules_next_due_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_schedules_next_due_date ON public.maintenance_schedules USING btree (next_due_date);


--
-- Name: ix_maintenance_schedules_truck_id_maintenance_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_schedules_truck_id_maintenance_type ON public.maintenance_schedules USING btree (truck_id, maintenance_type);


--
-- Name: ix_optimization_acceptance_driver; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_optimization_acceptance_driver ON public.optimization_acceptances USING btree (driver_id, trip_id);


--
-- Name: ix_optimization_acceptance_truck; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_optimization_acceptance_truck ON public.optimization_acceptances USING btree (truck_id, trip_id);


--
-- Name: ix_optimization_assignments_load; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_optimization_assignments_load ON public.optimization_assignments USING btree (load_id);


--
-- Name: ix_optimization_assignments_rank; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_optimization_assignments_rank ON public.optimization_assignments USING btree (run_id, rank) WHERE feasible;


--
-- Name: ix_optimization_qualified_context; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_optimization_qualified_context ON public.optimization_qualified_inputs USING btree (load_id, trip_id, driver_id, truck_id, input_kind);


--
-- Name: ix_payment_links_expires_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_links_expires_at ON public.payment_links USING btree (expires_at);


--
-- Name: ix_payment_links_invoice_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_links_invoice_id ON public.payment_links USING btree (invoice_id);


--
-- Name: ix_payment_links_token; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_payment_links_token ON public.payment_links USING btree (token);


--
-- Name: ix_payments_invoice_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payments_invoice_id ON public.payments USING btree (invoice_id);


--
-- Name: ix_payroll_items_driver; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payroll_items_driver ON public.payroll_run_items USING btree (driver_id, payroll_run_id);


--
-- Name: ix_payroll_payments_item_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payroll_payments_item_status ON public.payroll_payments USING btree (payroll_run_item_id, status);


--
-- Name: ix_payroll_runs_period_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payroll_runs_period_status ON public.payroll_runs USING btree (pay_period_id, status);


--
-- Name: ix_payslips_driver_issued; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payslips_driver_issued ON public.payslips USING btree (driver_id, issued_at DESC);


--
-- Name: ix_posted_trucks_external_post_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_posted_trucks_external_post_id ON public.posted_trucks USING btree (external_post_id);


--
-- Name: ix_posted_trucks_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_posted_trucks_status ON public.posted_trucks USING btree (status);


--
-- Name: ix_posted_trucks_truck_id_provider_type; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_posted_trucks_truck_id_provider_type ON public.posted_trucks USING btree (truck_id, provider_type);


--
-- Name: ix_settlement_lines_settlement; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_settlement_lines_settlement ON public.settlement_lines USING btree (settlement_id);


--
-- Name: ix_shipment_costs_load_basis_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_shipment_costs_load_basis_status ON public.shipment_costs USING btree (load_id, cost_basis, status);


--
-- Name: ix_shipment_costs_source; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_shipment_costs_source ON public.shipment_costs USING btree (source_type, source_id);


--
-- Name: ix_telegram_chats_chat_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_telegram_chats_chat_id ON public.telegram_chats USING btree (chat_id);


--
-- Name: ix_telegram_chats_user_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_telegram_chats_user_id ON public.telegram_chats USING btree (user_id);


--
-- Name: ix_tenant_role_claims_role_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_tenant_role_claims_role_id ON public.tenant_role_claims USING btree (role_id);


--
-- Name: ix_terminals_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_terminals_code ON public.terminals USING btree (code);


--
-- Name: ix_time_entries_employee_id_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_time_entries_employee_id_date ON public.time_entries USING btree (employee_id, date);


--
-- Name: ix_time_entries_payroll_invoice_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_time_entries_payroll_invoice_id ON public.time_entries USING btree (payroll_invoice_id);


--
-- Name: ix_tracking_links_expires_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_tracking_links_expires_at ON public.tracking_links USING btree (expires_at);


--
-- Name: ix_tracking_links_load_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_tracking_links_load_id ON public.tracking_links USING btree (load_id);


--
-- Name: ix_tracking_links_token; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_tracking_links_token ON public.tracking_links USING btree (token);


--
-- Name: ix_trip_driver_assignments_driver_period; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_trip_driver_assignments_driver_period ON public.trip_driver_assignments USING btree (driver_id, effective_from, effective_to);


--
-- Name: ix_trip_driver_assignments_trip; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_trip_driver_assignments_trip ON public.trip_driver_assignments USING btree (trip_id);


--
-- Name: ix_trip_stops_load_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_trip_stops_load_id ON public.trip_stops USING btree (load_id);


--
-- Name: ix_trip_stops_trip_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_trip_stops_trip_id ON public.trip_stops USING btree (trip_id);


--
-- Name: ix_trip_stops_trip_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_trip_stops_trip_status ON public.trip_stops USING btree (trip_id, status);


--
-- Name: ix_trips_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_trips_number ON public.trips USING btree (number);


--
-- Name: ix_trips_truck_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_trips_truck_id ON public.trips USING btree (truck_id);


--
-- Name: ix_trucks_main_driver_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_trucks_main_driver_id ON public.trucks USING btree (main_driver_id);


--
-- Name: ix_trucks_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ix_trucks_number ON public.trucks USING btree (number);


--
-- Name: ix_trucks_secondary_driver_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_trucks_secondary_driver_id ON public.trucks USING btree (secondary_driver_id);


--
-- Name: ix_vehicle_history_interval; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_vehicle_history_interval ON public.vehicle_status_events USING btree (policy_id, truck_id, occurred_at, valid_until);


--
-- Name: uq_fleet_trip_original_attribution; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_fleet_trip_original_attribution ON public.fleet_mileage_attributions USING btree (trip_id) WHERE (supersedes_id IS NULL);


--
-- Name: uq_payments_idempotency_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_payments_idempotency_key ON public.payments USING btree (idempotency_key) WHERE (idempotency_key IS NOT NULL);


--
-- Name: uq_payroll_bank_transaction; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_payroll_bank_transaction ON public.payroll_payment_events USING btree (((verification_json ->> 'transactionReference'::text))) WHERE (((source_type)::text = 'BANK'::text) AND ((status)::text = 'APPLIED'::text));


--
-- Name: uq_payroll_event_resolution; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_payroll_event_resolution ON public.payroll_payment_events USING btree (resolves_event_id) WHERE ((resolves_event_id IS NOT NULL) AND ((status)::text = 'APPLIED'::text));


--
-- Name: uq_payroll_item_active_payment; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_payroll_item_active_payment ON public.payroll_payments USING btree (payroll_run_item_id) WHERE ((status)::text = ANY (ARRAY[('SCHEDULED'::character varying)::text, ('SUBMITTED'::character varying)::text, ('PROCESSING'::character varying)::text, ('RECONCILIATION_REQUIRED'::character varying)::text]));


--
-- Name: uq_payroll_run_request; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_payroll_run_request ON public.payroll_runs USING btree (request_key) WHERE (request_key IS NOT NULL);


--
-- Name: uq_settlements_one_reversal; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_settlements_one_reversal ON public.settlements USING btree (parent_settlement_id) WHERE ((settlement_type)::text = 'REVERSAL'::text);


--
-- Name: uq_settlements_original_driver_period; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_settlements_original_driver_period ON public.settlements USING btree (driver_id, pay_period_id) WHERE ((settlement_type)::text = 'ORIGINAL'::text);


--
-- Name: uq_settlements_parent_request; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_settlements_parent_request ON public.settlements USING btree (parent_settlement_id, request_key) WHERE ((parent_settlement_id IS NOT NULL) AND (request_key IS NOT NULL));


--
-- Name: uq_settlements_parent_sequence; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_settlements_parent_sequence ON public.settlements USING btree (parent_settlement_id, sequence_number) WHERE (parent_settlement_id IS NOT NULL);


--
-- Name: uq_shipment_costs_source; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_shipment_costs_source ON public.shipment_costs USING btree (source_type, source_id) WHERE (source_id IS NOT NULL);


--
-- Name: ux_driver_bank_accounts_one_primary; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_driver_bank_accounts_one_primary ON public.driver_bank_accounts USING btree (employee_id) WHERE ((is_primary = true) AND (active = true));


--
-- Name: ux_driver_emergency_contacts_one_primary; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_driver_emergency_contacts_one_primary ON public.driver_emergency_contacts USING btree (employee_id) WHERE ((is_primary = true) AND (active = true));


--
-- Name: ux_driver_profiles_employee_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_driver_profiles_employee_id ON public.driver_profiles USING btree (employee_id);


--
-- Name: ux_driver_profiles_national_id_hmac; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_driver_profiles_national_id_hmac ON public.driver_profiles USING btree (national_id_number_hmac);


--
-- Name: ux_driver_profiles_personal_tax_code_hmac; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_driver_profiles_personal_tax_code_hmac ON public.driver_profiles USING btree (personal_tax_code_hmac);


--
-- Name: ux_employment_contracts_contract_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_employment_contracts_contract_number ON public.employment_contracts USING btree (contract_number);


--
-- Name: ux_invoice_one_rebill; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_invoice_one_rebill ON public.invoices USING btree (parent_invoice_id) WHERE (invoice_purpose = 'REBILL'::text);


--
-- Name: ux_legacy_invoice_load; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_legacy_invoice_load ON public.invoices USING btree (load_id) WHERE (invoice_purpose IS NULL);


--
-- Name: ux_rated_primary_business_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_rated_primary_business_key ON public.invoices USING btree (load_id, customer_id, subtotal_currency) WHERE (invoice_purpose = 'PRIMARY'::text);


--
-- Name: accepted_rating_snapshots accepted_rating_snapshot_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER accepted_rating_snapshot_guard BEFORE INSERT OR DELETE OR UPDATE ON public.accepted_rating_snapshots FOR EACH ROW EXECUTE FUNCTION public.guard_accepted_rating_snapshot();


--
-- Name: loads audited_load_pickup_business_date; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER audited_load_pickup_business_date BEFORE INSERT OR UPDATE ON public.loads FOR EACH ROW EXECUTE FUNCTION public.validate_load_pickup_business_date_change();


--
-- Name: contract_load_rating_mileage contract_load_rating_mileage_context; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER contract_load_rating_mileage_context BEFORE INSERT ON public.contract_load_rating_mileage FOR EACH ROW EXECUTE FUNCTION public.validate_contract_load_rating_mileage();


--
-- Name: customer_rate_rule_versions customer_rate_contract_context; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER customer_rate_contract_context BEFORE INSERT ON public.customer_rate_rule_versions FOR EACH ROW EXECUTE FUNCTION public.validate_customer_rate_contract();


--
-- Name: vehicle_status_events fleet_execution_evidence_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER fleet_execution_evidence_guard BEFORE INSERT ON public.vehicle_status_events FOR EACH ROW EXECUTE FUNCTION public.guard_fleet_execution_evidence();


--
-- Name: fleet_mileage_attributions fleet_mileage_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER fleet_mileage_immutable BEFORE DELETE OR UPDATE ON public.fleet_mileage_attributions FOR EACH ROW EXECUTE FUNCTION public.guard_fleet_immutable();


--
-- Name: fleet_mileage_attributions fleet_mileage_validate; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER fleet_mileage_validate BEFORE INSERT ON public.fleet_mileage_attributions FOR EACH ROW EXECUTE FUNCTION public.validate_fleet_mileage();


--
-- Name: fleet_policy_versions fleet_policy_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER fleet_policy_immutable BEFORE DELETE OR UPDATE ON public.fleet_policy_versions FOR EACH ROW EXECUTE FUNCTION public.guard_fleet_immutable();


--
-- Name: fleet_policy_versions fleet_policy_validate; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER fleet_policy_validate BEFORE INSERT ON public.fleet_policy_versions FOR EACH ROW EXECUTE FUNCTION public.validate_fleet_policy();


--
-- Name: employee_payroll_profiles guard_employee_payroll_profile; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_employee_payroll_profile BEFORE DELETE OR UPDATE ON public.employee_payroll_profiles FOR EACH ROW EXECUTE FUNCTION public.protect_payroll_configuration_version();


--
-- Name: payslips guard_immutable_payslip; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_immutable_payslip BEFORE DELETE OR UPDATE ON public.payslips FOR EACH ROW EXECUTE FUNCTION public.protect_payroll_configuration_version();


--
-- Name: payroll_run_items guard_locked_payroll_item; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_locked_payroll_item BEFORE INSERT OR DELETE OR UPDATE ON public.payroll_run_items FOR EACH ROW EXECUTE FUNCTION public.protect_locked_payroll_item();


--
-- Name: payroll_runs guard_locked_payroll_run; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_locked_payroll_run BEFORE DELETE OR UPDATE ON public.payroll_runs FOR EACH ROW EXECUTE FUNCTION public.protect_locked_payroll_run();


--
-- Name: settlements guard_locked_settlement; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_locked_settlement BEFORE DELETE OR UPDATE ON public.settlements FOR EACH ROW EXECUTE FUNCTION public.protect_locked_settlement();


--
-- Name: settlement_lines guard_locked_settlement_line; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_locked_settlement_line BEFORE INSERT OR DELETE OR UPDATE ON public.settlement_lines FOR EACH ROW EXECUTE FUNCTION public.protect_locked_settlement_line();


--
-- Name: payroll_run_items guard_paid_payroll_item; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_paid_payroll_item BEFORE UPDATE ON public.payroll_run_items FOR EACH ROW EXECUTE FUNCTION public.require_paid_payroll_item_evidence();


--
-- Name: settlements guard_paid_settlement; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_paid_settlement BEFORE UPDATE ON public.settlements FOR EACH ROW EXECUTE FUNCTION public.require_paid_settlement_evidence();


--
-- Name: calculation_snapshots guard_payroll_calculation_snapshot; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_calculation_snapshot BEFORE DELETE OR UPDATE ON public.calculation_snapshots FOR EACH ROW EXECUTE FUNCTION public.protect_payroll_calculation_snapshot();


--
-- Name: payroll_jurisdictions guard_payroll_jurisdiction; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_jurisdiction BEFORE DELETE OR UPDATE ON public.payroll_jurisdictions FOR EACH ROW EXECUTE FUNCTION public.protect_payroll_configuration_version();


--
-- Name: payroll_payments guard_payroll_payment_attempt; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_payment_attempt BEFORE DELETE OR UPDATE ON public.payroll_payments FOR EACH ROW EXECUTE FUNCTION public.protect_payroll_payment_attempt();


--
-- Name: payroll_payment_events guard_payroll_payment_event; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_payment_event BEFORE DELETE OR UPDATE ON public.payroll_payment_events FOR EACH ROW EXECUTE FUNCTION public.protect_payroll_configuration_version();


--
-- Name: payroll_policy_versions guard_payroll_policy_version; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_policy_version BEFORE DELETE OR UPDATE ON public.payroll_policy_versions FOR EACH ROW EXECUTE FUNCTION public.protect_payroll_configuration_version();


--
-- Name: payroll_run_item_settlements guard_payroll_settlement_claim; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_settlement_claim BEFORE DELETE OR UPDATE ON public.payroll_run_item_settlements FOR EACH ROW EXECUTE FUNCTION public.protect_payroll_settlement_claim();


--
-- Name: payroll_run_item_settlements guard_payroll_source_insert; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_source_insert BEFORE INSERT ON public.payroll_run_item_settlements FOR EACH ROW EXECUTE FUNCTION public.require_open_payroll_source_claim();


--
-- Name: payroll_runs guard_payroll_statutory_resolution; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_statutory_resolution BEFORE INSERT OR UPDATE ON public.payroll_runs FOR EACH ROW EXECUTE FUNCTION public.require_resolved_payroll_statutory_inputs();


--
-- Name: payroll_payments guard_payroll_success_evidence; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_success_evidence BEFORE UPDATE ON public.payroll_payments FOR EACH ROW EXECUTE FUNCTION public.require_payroll_success_evidence();


--
-- Name: payroll_supplements guard_payroll_supplement; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_supplement BEFORE DELETE OR UPDATE ON public.payroll_supplements FOR EACH ROW EXECUTE FUNCTION public.protect_payroll_configuration_version();


--
-- Name: payroll_supplements guard_payroll_supplement_insert; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payroll_supplement_insert BEFORE INSERT ON public.payroll_supplements FOR EACH ROW EXECUTE FUNCTION public.require_open_payroll_source_claim();


--
-- Name: payslips guard_payslip_source; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_payslip_source BEFORE INSERT ON public.payslips FOR EACH ROW EXECUTE FUNCTION public.require_locked_payslip_source();


--
-- Name: driver_pay_policies guard_used_driver_pay_policy; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER guard_used_driver_pay_policy BEFORE DELETE OR UPDATE ON public.driver_pay_policies FOR EACH ROW EXECUTE FUNCTION public.protect_used_driver_pay_policy();


--
-- Name: contract_load_rating_mileage immutable_contract_load_rating_mileage; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER immutable_contract_load_rating_mileage BEFORE DELETE OR UPDATE ON public.contract_load_rating_mileage FOR EACH ROW EXECUTE FUNCTION public.guard_contract_load_rating_mileage();


--
-- Name: customer_rate_rule_versions immutable_customer_rate_rule_versions; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER immutable_customer_rate_rule_versions BEFORE DELETE OR UPDATE ON public.customer_rate_rule_versions FOR EACH ROW EXECUTE FUNCTION public.guard_customer_rating_history();


--
-- Name: customer_rate_rules immutable_customer_rate_rules; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER immutable_customer_rate_rules BEFORE DELETE OR UPDATE ON public.customer_rate_rules FOR EACH ROW EXECUTE FUNCTION public.guard_customer_rating_history();


--
-- Name: customer_rating_contract_versions immutable_customer_rating_contract_versions; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER immutable_customer_rating_contract_versions BEFORE DELETE OR UPDATE ON public.customer_rating_contract_versions FOR EACH ROW EXECUTE FUNCTION public.guard_customer_rating_history();


--
-- Name: customer_rating_contracts immutable_customer_rating_contracts; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER immutable_customer_rating_contracts BEFORE DELETE OR UPDATE ON public.customer_rating_contracts FOR EACH ROW EXECUTE FUNCTION public.guard_customer_rating_history();


--
-- Name: load_pickup_business_date_changes immutable_load_pickup_business_date_changes; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER immutable_load_pickup_business_date_changes BEFORE DELETE OR UPDATE ON public.load_pickup_business_date_changes FOR EACH ROW EXECUTE FUNCTION public.guard_load_pickup_business_date_history();


--
-- Name: optimization_accept_commands optimization_accept_command_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_accept_command_immutable BEFORE DELETE OR UPDATE ON public.optimization_accept_commands FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_immutable_audit();


--
-- Name: optimization_acceptances optimization_acceptance_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_acceptance_immutable BEFORE DELETE OR UPDATE ON public.optimization_acceptances FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_immutable_audit();


--
-- Name: optimization_acceptances optimization_acceptance_insert; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_acceptance_insert BEFORE INSERT ON public.optimization_acceptances FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_acceptance_insert();


--
-- Name: optimization_assignments optimization_assignment_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_assignment_immutable BEFORE DELETE OR UPDATE ON public.optimization_assignments FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_immutable_audit();


--
-- Name: optimization_assignments optimization_assignment_insert_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_assignment_insert_guard BEFORE INSERT ON public.optimization_assignments FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_audit_insert();


--
-- Name: trip_driver_assignments optimization_owned_assignment_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_owned_assignment_guard BEFORE INSERT OR UPDATE ON public.trip_driver_assignments FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_owned_assignment();


--
-- Name: trips optimization_owned_truck_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_owned_truck_guard BEFORE UPDATE OF truck_id ON public.trips FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_owned_truck();


--
-- Name: optimization_policy_versions optimization_policy_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_policy_immutable BEFORE DELETE OR UPDATE ON public.optimization_policy_versions FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_immutable_audit();


--
-- Name: optimization_policy_versions optimization_policy_insert_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_policy_insert_guard BEFORE INSERT ON public.optimization_policy_versions FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_audit_insert();


--
-- Name: optimization_qualified_forecast_costs optimization_qualified_cost_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_qualified_cost_immutable BEFORE DELETE OR UPDATE ON public.optimization_qualified_forecast_costs FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_immutable_audit();


--
-- Name: optimization_qualified_forecast_costs optimization_qualified_cost_insert; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_qualified_cost_insert BEFORE INSERT ON public.optimization_qualified_forecast_costs FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_qualified_input();


--
-- Name: optimization_qualified_inputs optimization_qualified_forecast_complete; Type: TRIGGER; Schema: public; Owner: -
--

CREATE CONSTRAINT TRIGGER optimization_qualified_forecast_complete AFTER INSERT ON public.optimization_qualified_inputs DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_qualified_forecast_complete();


--
-- Name: optimization_qualified_forecast_costs optimization_qualified_forecast_link_complete; Type: TRIGGER; Schema: public; Owner: -
--

CREATE CONSTRAINT TRIGGER optimization_qualified_forecast_link_complete AFTER INSERT ON public.optimization_qualified_forecast_costs DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_qualified_forecast_complete();


--
-- Name: optimization_qualified_inputs optimization_qualified_input_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_qualified_input_immutable BEFORE DELETE OR UPDATE ON public.optimization_qualified_inputs FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_immutable_audit();


--
-- Name: optimization_qualified_inputs optimization_qualified_input_insert; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_qualified_input_insert BEFORE INSERT ON public.optimization_qualified_inputs FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_qualified_input();


--
-- Name: optimization_runs optimization_run_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_run_immutable BEFORE DELETE OR UPDATE ON public.optimization_runs FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_immutable_audit();


--
-- Name: optimization_runs optimization_run_insert_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER optimization_run_insert_guard BEFORE INSERT ON public.optimization_runs FOR EACH ROW EXECUTE FUNCTION public.guard_optimization_audit_insert();


--
-- Name: payments payment_command_evidence_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE CONSTRAINT TRIGGER payment_command_evidence_guard AFTER INSERT OR UPDATE ON public.payments DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION public.require_payment_command_evidence();


--
-- Name: payments payment_command_state_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER payment_command_state_guard BEFORE INSERT OR DELETE OR UPDATE ON public.payments FOR EACH ROW EXECUTE FUNCTION public.guard_payment_command_state();


--
-- Name: payment_command_events payment_event_history_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER payment_event_history_guard BEFORE INSERT OR DELETE OR UPDATE ON public.payment_command_events FOR EACH ROW EXECUTE FUNCTION public.guard_payment_event_history();


--
-- Name: invoices trg_billing_chain_reconcile; Type: TRIGGER; Schema: public; Owner: -
--

CREATE CONSTRAINT TRIGGER trg_billing_chain_reconcile AFTER INSERT OR UPDATE ON public.invoices DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION public.reconcile_billing_chain();


--
-- Name: invoices trg_billing_document_identity; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_billing_document_identity BEFORE INSERT ON public.invoices FOR EACH ROW EXECUTE FUNCTION public.guard_billing_document_identity();


--
-- Name: driver_pay_policies trg_deactivate_prior_driver_policies; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_deactivate_prior_driver_policies BEFORE INSERT ON public.driver_pay_policies FOR EACH ROW EXECUTE FUNCTION public.trg_deactivate_prior_driver_policies_fn();


--
-- Name: payroll_policy_versions trg_deactivate_prior_policies; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_deactivate_prior_policies BEFORE INSERT ON public.payroll_policy_versions FOR EACH ROW EXECUTE FUNCTION public.trg_auto_deactivate_prior_policies();


--
-- Name: calculation_snapshots trg_driver_settlement_calculation_snapshot; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_driver_settlement_calculation_snapshot BEFORE DELETE OR UPDATE ON public.calculation_snapshots FOR EACH ROW EXECUTE FUNCTION public.protect_driver_settlement_calculation_snapshot();


--
-- Name: invoice_billing_commands trg_invoice_billing_command_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_invoice_billing_command_immutable BEFORE DELETE OR UPDATE ON public.invoice_billing_commands FOR EACH ROW EXECUTE FUNCTION public.protect_invoice_billing_command();


--
-- Name: invoice_charge_claims trg_invoice_charge_claim; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_invoice_charge_claim BEFORE INSERT OR DELETE OR UPDATE ON public.invoice_charge_claims FOR EACH ROW EXECUTE FUNCTION public.guard_invoice_charge_claim();


--
-- Name: invoice_tax_assessments trg_invoice_tax_assessment_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_invoice_tax_assessment_guard BEFORE INSERT OR DELETE OR UPDATE ON public.invoice_tax_assessments FOR EACH ROW EXECUTE FUNCTION public.protect_invoice_tax_assessment();


--
-- Name: invoices trg_rated_invoice_history; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_rated_invoice_history BEFORE DELETE OR UPDATE ON public.invoices FOR EACH ROW EXECUTE FUNCTION public.protect_rated_invoice_history();


--
-- Name: invoice_line_items trg_rated_invoice_line; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_rated_invoice_line BEFORE INSERT OR DELETE OR UPDATE ON public.invoice_line_items FOR EACH ROW EXECUTE FUNCTION public.guard_rated_invoice_line();


--
-- Name: invoice_line_items trg_rated_invoice_line_reconcile; Type: TRIGGER; Schema: public; Owner: -
--

CREATE CONSTRAINT TRIGGER trg_rated_invoice_line_reconcile AFTER INSERT OR DELETE OR UPDATE ON public.invoice_line_items DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION public.reconcile_rated_invoice();


--
-- Name: invoices trg_rated_invoice_reconcile; Type: TRIGGER; Schema: public; Owner: -
--

CREATE CONSTRAINT TRIGGER trg_rated_invoice_reconcile AFTER INSERT OR UPDATE ON public.invoices DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION public.reconcile_rated_invoice();


--
-- Name: invoice_rebill_credit_evidence trg_rebill_credit_evidence_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_rebill_credit_evidence_immutable BEFORE DELETE OR UPDATE ON public.invoice_rebill_credit_evidence FOR EACH ROW EXECUTE FUNCTION public.protect_invoice_billing_command();


--
-- Name: invoice_rebill_credit_evidence trg_rebill_credit_evidence_reconcile; Type: TRIGGER; Schema: public; Owner: -
--

CREATE CONSTRAINT TRIGGER trg_rebill_credit_evidence_reconcile AFTER INSERT ON public.invoice_rebill_credit_evidence DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION public.reconcile_billing_chain();


--
-- Name: settlement_billing_adjustments trg_settlement_billing_adjustment; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_settlement_billing_adjustment BEFORE INSERT ON public.settlement_billing_adjustments FOR EACH ROW EXECUTE FUNCTION public.guard_settlement_billing_adjustment();


--
-- Name: settlement_billing_adjustments trg_settlement_billing_adjustment_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_settlement_billing_adjustment_immutable BEFORE DELETE OR UPDATE ON public.settlement_billing_adjustments FOR EACH ROW EXECUTE FUNCTION public.protect_invoice_billing_command();


--
-- Name: settlement_revenue_commands trg_settlement_revenue_command_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_settlement_revenue_command_immutable BEFORE DELETE OR UPDATE ON public.settlement_revenue_commands FOR EACH ROW EXECUTE FUNCTION public.protect_invoice_billing_command();


--
-- Name: trips trg_trip_auto_seed_stops; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_trip_auto_seed_stops AFTER INSERT ON public.trips FOR EACH ROW EXECUTE FUNCTION public.trg_auto_seed_trip_stop();


--
-- Name: trip_driver_assignments trg_trip_driver_assign_auto_fill; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_trip_driver_assign_auto_fill BEFORE INSERT ON public.trip_driver_assignments FOR EACH ROW EXECUTE FUNCTION public.trg_auto_fill_assignment_miles();


--
-- Name: payroll_payment_events validate_manual_bank_event; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER validate_manual_bank_event BEFORE INSERT ON public.payroll_payment_events FOR EACH ROW EXECUTE FUNCTION public.validate_manual_bank_event();


--
-- Name: vehicle_status_events vehicle_history_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER vehicle_history_immutable BEFORE DELETE OR UPDATE ON public.vehicle_status_events FOR EACH ROW EXECUTE FUNCTION public.guard_fleet_immutable();


--
-- Name: vehicle_status_events vehicle_history_validate; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER vehicle_history_validate BEFORE INSERT ON public.vehicle_status_events FOR EACH ROW EXECUTE FUNCTION public.validate_vehicle_history();


--
-- Name: accepted_rating_snapshots accepted_rating_snapshots_accepted_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accepted_rating_snapshots
    ADD CONSTRAINT accepted_rating_snapshots_accepted_by_fkey FOREIGN KEY (accepted_by) REFERENCES public.employees(id);


--
-- Name: accepted_rating_snapshots accepted_rating_snapshots_customer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accepted_rating_snapshots
    ADD CONSTRAINT accepted_rating_snapshots_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.customers(id);


--
-- Name: accepted_rating_snapshots accepted_rating_snapshots_load_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accepted_rating_snapshots
    ADD CONSTRAINT accepted_rating_snapshots_load_id_fkey FOREIGN KEY (load_id) REFERENCES public.loads(id);


--
-- Name: accepted_rating_snapshots accepted_rating_snapshots_load_id_pricing_date_change_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accepted_rating_snapshots
    ADD CONSTRAINT accepted_rating_snapshots_load_id_pricing_date_change_id_fkey FOREIGN KEY (load_id, pricing_date_change_id) REFERENCES public.load_pickup_business_date_changes(load_id, id);


--
-- Name: accepted_rating_snapshots accepted_rating_snapshots_rule_id_rule_version_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accepted_rating_snapshots
    ADD CONSTRAINT accepted_rating_snapshots_rule_id_rule_version_fkey FOREIGN KEY (rule_id, rule_version) REFERENCES public.customer_rate_rule_versions(rule_id, rule_version);


--
-- Name: accepted_rating_snapshots accepted_rating_snapshots_supersedes_snapshot_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accepted_rating_snapshots
    ADD CONSTRAINT accepted_rating_snapshots_supersedes_snapshot_id_fkey FOREIGN KEY (supersedes_snapshot_id) REFERENCES public.accepted_rating_snapshots(id);


--
-- Name: ai_load_gap_history ai_load_gap_history_gap_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_load_gap_history
    ADD CONSTRAINT ai_load_gap_history_gap_id_fkey FOREIGN KEY (gap_id) REFERENCES public.ai_load_gaps(id) ON DELETE CASCADE;


--
-- Name: ai_load_gaps ai_load_gaps_load_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_load_gaps
    ADD CONSTRAINT ai_load_gaps_load_id_fkey FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE CASCADE;


--
-- Name: contract_load_rating_mileage contract_load_rating_mileage_captured_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.contract_load_rating_mileage
    ADD CONSTRAINT contract_load_rating_mileage_captured_by_fkey FOREIGN KEY (captured_by) REFERENCES public.employees(id);


--
-- Name: contract_load_rating_mileage contract_load_rating_mileage_contract_id_contract_version__fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.contract_load_rating_mileage
    ADD CONSTRAINT contract_load_rating_mileage_contract_id_contract_version__fkey FOREIGN KEY (contract_id, contract_version, currency) REFERENCES public.customer_rating_contract_versions(contract_id, contract_version, currency);


--
-- Name: contract_load_rating_mileage contract_load_rating_mileage_load_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.contract_load_rating_mileage
    ADD CONSTRAINT contract_load_rating_mileage_load_id_fkey FOREIGN KEY (load_id) REFERENCES public.loads(id);


--
-- Name: customer_rate_rule_versions customer_rate_rule_versions_contract_id_contract_version_c_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rate_rule_versions
    ADD CONSTRAINT customer_rate_rule_versions_contract_id_contract_version_c_fkey FOREIGN KEY (contract_id, contract_version, currency) REFERENCES public.customer_rating_contract_versions(contract_id, contract_version, currency);


--
-- Name: customer_rate_rule_versions customer_rate_rule_versions_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rate_rule_versions
    ADD CONSTRAINT customer_rate_rule_versions_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.employees(id);


--
-- Name: customer_rate_rule_versions customer_rate_rule_versions_customer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rate_rule_versions
    ADD CONSTRAINT customer_rate_rule_versions_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.customers(id);


--
-- Name: customer_rate_rule_versions customer_rate_rule_versions_rule_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rate_rule_versions
    ADD CONSTRAINT customer_rate_rule_versions_rule_id_fkey FOREIGN KEY (rule_id) REFERENCES public.customer_rate_rules(id);


--
-- Name: customer_rate_rules customer_rate_rules_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rate_rules
    ADD CONSTRAINT customer_rate_rules_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.employees(id);


--
-- Name: customer_rating_contract_versions customer_rating_contract_versions_contract_id_customer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rating_contract_versions
    ADD CONSTRAINT customer_rating_contract_versions_contract_id_customer_id_fkey FOREIGN KEY (contract_id, customer_id) REFERENCES public.customer_rating_contracts(id, customer_id);


--
-- Name: customer_rating_contract_versions customer_rating_contract_versions_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rating_contract_versions
    ADD CONSTRAINT customer_rating_contract_versions_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.employees(id);


--
-- Name: customer_rating_contracts customer_rating_contracts_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rating_contracts
    ADD CONSTRAINT customer_rating_contracts_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.employees(id);


--
-- Name: customer_rating_contracts customer_rating_contracts_customer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_rating_contracts
    ADD CONSTRAINT customer_rating_contracts_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.customers(id);


--
-- Name: employee_payroll_profiles employee_payroll_profiles_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_payroll_profiles
    ADD CONSTRAINT employee_payroll_profiles_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: employee_payroll_profiles employee_payroll_profiles_jurisdiction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_payroll_profiles
    ADD CONSTRAINT employee_payroll_profiles_jurisdiction_id_fkey FOREIGN KEY (jurisdiction_id) REFERENCES public.payroll_jurisdictions(id) ON DELETE RESTRICT;


--
-- Name: accessorial_charges fk_accessorial_charges_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accessorial_charges
    ADD CONSTRAINT fk_accessorial_charges_document FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: accessorial_charges fk_accessorial_charges_load; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accessorial_charges
    ADD CONSTRAINT fk_accessorial_charges_load FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;


--
-- Name: accessorial_charges fk_accessorial_charges_snapshot; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accessorial_charges
    ADD CONSTRAINT fk_accessorial_charges_snapshot FOREIGN KEY (calculation_snapshot_id) REFERENCES public.calculation_snapshots(id) ON DELETE SET NULL;


--
-- Name: accessorial_charges fk_accessorial_charges_stop; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accessorial_charges
    ADD CONSTRAINT fk_accessorial_charges_stop FOREIGN KEY (trip_stop_id) REFERENCES public.trip_stops(id) ON DELETE SET NULL;


--
-- Name: accessorial_charges fk_accessorial_charges_trip; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accessorial_charges
    ADD CONSTRAINT fk_accessorial_charges_trip FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE SET NULL;


--
-- Name: accident_reports fk_accident_reports_employee_driver_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accident_reports
    ADD CONSTRAINT fk_accident_reports_employee_driver_id FOREIGN KEY (driver_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: accident_reports fk_accident_reports_employee_reviewed_by_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accident_reports
    ADD CONSTRAINT fk_accident_reports_employee_reviewed_by_id FOREIGN KEY (reviewed_by_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: accident_reports fk_accident_reports_trip_trip_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accident_reports
    ADD CONSTRAINT fk_accident_reports_trip_trip_id FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE SET NULL;


--
-- Name: accident_reports fk_accident_reports_truck_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accident_reports
    ADD CONSTRAINT fk_accident_reports_truck_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE RESTRICT;


--
-- Name: accident_third_parties fk_accident_third_parties_accident_reports_accident_report_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accident_third_parties
    ADD CONSTRAINT fk_accident_third_parties_accident_reports_accident_report_id FOREIGN KEY (accident_report_id) REFERENCES public.accident_reports(id) ON DELETE CASCADE;


--
-- Name: accident_witnesses fk_accident_witnesses_accident_reports_accident_report_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.accident_witnesses
    ADD CONSTRAINT fk_accident_witnesses_accident_reports_accident_report_id FOREIGN KEY (accident_report_id) REFERENCES public.accident_reports(id) ON DELETE CASCADE;


--
-- Name: ai_dispatch_decisions fk_ai_dispatch_decisions_ai_dispatch_session_session_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_dispatch_decisions
    ADD CONSTRAINT fk_ai_dispatch_decisions_ai_dispatch_session_session_id FOREIGN KEY (session_id) REFERENCES public.ai_dispatch_sessions(id) ON DELETE CASCADE;


--
-- Name: condition_defects fk_condition_defects_load_condition_report_load_condition_repo; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.condition_defects
    ADD CONSTRAINT fk_condition_defects_load_condition_report_load_condition_repo FOREIGN KEY (load_condition_report_id) REFERENCES public.load_condition_reports(id) ON DELETE CASCADE;


--
-- Name: containers fk_containers_terminal_current_terminal_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.containers
    ADD CONSTRAINT fk_containers_terminal_current_terminal_id FOREIGN KEY (current_terminal_id) REFERENCES public.terminals(id) ON DELETE SET NULL;


--
-- Name: customer_users fk_customer_users_customers_customer_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_users
    ADD CONSTRAINT fk_customer_users_customers_customer_id FOREIGN KEY (customer_id) REFERENCES public.customers(id) ON DELETE CASCADE;


--
-- Name: documents fk_documents_accident_reports_accident_report_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT fk_documents_accident_reports_accident_report_id FOREIGN KEY (accident_report_id) REFERENCES public.accident_reports(id);


--
-- Name: documents fk_documents_dvir_reports_dvir_report_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT fk_documents_dvir_reports_dvir_report_id FOREIGN KEY (dvir_report_id) REFERENCES public.dvir_reports(id);


--
-- Name: documents fk_documents_employee_uploaded_by_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT fk_documents_employee_uploaded_by_id FOREIGN KEY (uploaded_by_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: documents fk_documents_employees_employee_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT fk_documents_employees_employee_id FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: documents fk_documents_load_condition_reports_load_condition_report_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT fk_documents_load_condition_reports_load_condition_report_id FOREIGN KEY (load_condition_report_id) REFERENCES public.load_condition_reports(id);


--
-- Name: documents fk_documents_loads_load_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT fk_documents_loads_load_id FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE CASCADE;


--
-- Name: documents fk_documents_maintenance_records_maintenance_record_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT fk_documents_maintenance_records_maintenance_record_id FOREIGN KEY (maintenance_record_id) REFERENCES public.maintenance_records(id);


--
-- Name: documents fk_documents_trip_stops_trip_stop_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT fk_documents_trip_stops_trip_stop_id FOREIGN KEY (trip_stop_id) REFERENCES public.trip_stops(id) ON DELETE SET NULL;


--
-- Name: documents fk_documents_trucks_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.documents
    ADD CONSTRAINT fk_documents_trucks_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE CASCADE;


--
-- Name: driver_bank_accounts fk_driver_bank_accounts_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_bank_accounts
    ADD CONSTRAINT fk_driver_bank_accounts_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: driver_behavior_events fk_driver_behavior_events_employee_employee_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_behavior_events
    ADD CONSTRAINT fk_driver_behavior_events_employee_employee_id FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: driver_behavior_events fk_driver_behavior_events_employee_reviewed_by_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_behavior_events
    ADD CONSTRAINT fk_driver_behavior_events_employee_reviewed_by_id FOREIGN KEY (reviewed_by_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: driver_behavior_events fk_driver_behavior_events_truck_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_behavior_events
    ADD CONSTRAINT fk_driver_behavior_events_truck_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE SET NULL;


--
-- Name: driver_certifications fk_driver_certifications_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_certifications
    ADD CONSTRAINT fk_driver_certifications_document FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: driver_certifications fk_driver_certifications_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_certifications
    ADD CONSTRAINT fk_driver_certifications_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: driver_dependents fk_driver_dependents_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_dependents
    ADD CONSTRAINT fk_driver_dependents_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: driver_emergency_contacts fk_driver_emergency_contacts_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_emergency_contacts
    ADD CONSTRAINT fk_driver_emergency_contacts_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: driver_health_checks fk_driver_health_checks_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_health_checks
    ADD CONSTRAINT fk_driver_health_checks_document FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: driver_health_checks fk_driver_health_checks_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_health_checks
    ADD CONSTRAINT fk_driver_health_checks_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: driver_hos_statuses fk_driver_hos_statuses_employee_employee_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_hos_statuses
    ADD CONSTRAINT fk_driver_hos_statuses_employee_employee_id FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: driver_insurances fk_driver_insurances_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_insurances
    ADD CONSTRAINT fk_driver_insurances_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: driver_licenses fk_driver_licenses_back_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_licenses
    ADD CONSTRAINT fk_driver_licenses_back_document FOREIGN KEY (back_image_document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: driver_licenses fk_driver_licenses_document_document_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_licenses
    ADD CONSTRAINT fk_driver_licenses_document_document_id FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: driver_licenses fk_driver_licenses_employee_employee_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_licenses
    ADD CONSTRAINT fk_driver_licenses_employee_employee_id FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: driver_licenses fk_driver_licenses_front_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_licenses
    ADD CONSTRAINT fk_driver_licenses_front_document FOREIGN KEY (front_image_document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: driver_operational_statuses fk_driver_operational_statuses_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_operational_statuses
    ADD CONSTRAINT fk_driver_operational_statuses_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: driver_operational_statuses fk_driver_operational_statuses_vehicle; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_operational_statuses
    ADD CONSTRAINT fk_driver_operational_statuses_vehicle FOREIGN KEY (default_vehicle_id) REFERENCES public.trucks(id) ON DELETE SET NULL;


--
-- Name: driver_pay_policies fk_driver_pay_policies_driver; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_pay_policies
    ADD CONSTRAINT fk_driver_pay_policies_driver FOREIGN KEY (driver_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: driver_profiles fk_driver_profiles_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_profiles
    ADD CONSTRAINT fk_driver_profiles_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: driver_violations fk_driver_violations_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_violations
    ADD CONSTRAINT fk_driver_violations_document FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: driver_violations fk_driver_violations_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_violations
    ADD CONSTRAINT fk_driver_violations_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: driver_violations fk_driver_violations_trip; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_violations
    ADD CONSTRAINT fk_driver_violations_trip FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE SET NULL;


--
-- Name: dvir_defects fk_dvir_defects_dvir_report_dvir_report_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dvir_defects
    ADD CONSTRAINT fk_dvir_defects_dvir_report_dvir_report_id FOREIGN KEY (dvir_report_id) REFERENCES public.dvir_reports(id) ON DELETE CASCADE;


--
-- Name: dvir_defects fk_dvir_defects_employee_corrected_by_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dvir_defects
    ADD CONSTRAINT fk_dvir_defects_employee_corrected_by_id FOREIGN KEY (corrected_by_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: dvir_reports fk_dvir_reports_employee_driver_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dvir_reports
    ADD CONSTRAINT fk_dvir_reports_employee_driver_id FOREIGN KEY (driver_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: dvir_reports fk_dvir_reports_employee_reviewed_by_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dvir_reports
    ADD CONSTRAINT fk_dvir_reports_employee_reviewed_by_id FOREIGN KEY (reviewed_by_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: dvir_reports fk_dvir_reports_trip_trip_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dvir_reports
    ADD CONSTRAINT fk_dvir_reports_trip_trip_id FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE SET NULL;


--
-- Name: dvir_reports fk_dvir_reports_truck_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dvir_reports
    ADD CONSTRAINT fk_dvir_reports_truck_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE CASCADE;


--
-- Name: eld_driver_mappings fk_eld_driver_mappings_employee_employee_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.eld_driver_mappings
    ADD CONSTRAINT fk_eld_driver_mappings_employee_employee_id FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: eld_vehicle_mappings fk_eld_vehicle_mappings_truck_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.eld_vehicle_mappings
    ADD CONSTRAINT fk_eld_vehicle_mappings_truck_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE CASCADE;


--
-- Name: employees fk_employees_tenant_role_role_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employees
    ADD CONSTRAINT fk_employees_tenant_role_role_id FOREIGN KEY (role_id) REFERENCES public.tenant_roles(id) ON DELETE SET NULL;


--
-- Name: employment_contracts fk_employment_contracts_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employment_contracts
    ADD CONSTRAINT fk_employment_contracts_document FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: employment_contracts fk_employment_contracts_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employment_contracts
    ADD CONSTRAINT fk_employment_contracts_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: expenses fk_expenses_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expenses
    ADD CONSTRAINT fk_expenses_document FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: expenses fk_expenses_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expenses
    ADD CONSTRAINT fk_expenses_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: expenses fk_expenses_load; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expenses
    ADD CONSTRAINT fk_expenses_load FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE SET NULL;


--
-- Name: expenses fk_expenses_maintenance_record; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expenses
    ADD CONSTRAINT fk_expenses_maintenance_record FOREIGN KEY (maintenance_record_id) REFERENCES public.maintenance_records(id) ON DELETE SET NULL;


--
-- Name: expenses fk_expenses_trip; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expenses
    ADD CONSTRAINT fk_expenses_trip FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE SET NULL;


--
-- Name: expenses fk_expenses_trucks_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expenses
    ADD CONSTRAINT fk_expenses_trucks_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE RESTRICT;


--
-- Name: expenses fk_expenses_trucks_truck_id1; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expenses
    ADD CONSTRAINT fk_expenses_trucks_truck_id1 FOREIGN KEY (truck_expense_truck_id) REFERENCES public.trucks(id) ON DELETE RESTRICT;


--
-- Name: hos_logs fk_hos_logs_employees_employee_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hos_logs
    ADD CONSTRAINT fk_hos_logs_employees_employee_id FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: hos_violations fk_hos_violations_employees_employee_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hos_violations
    ADD CONSTRAINT fk_hos_violations_employees_employee_id FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: invoices fk_invoice_accepted_rating; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT fk_invoice_accepted_rating FOREIGN KEY (rating_snapshot_id, load_id, customer_id, subtotal_currency) REFERENCES public.accepted_rating_snapshots(id, load_id, customer_id, currency) ON DELETE RESTRICT;


--
-- Name: invoices fk_invoice_billing_command; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT fk_invoice_billing_command FOREIGN KEY (billing_command_id) REFERENCES public.invoice_billing_commands(id) ON DELETE RESTRICT DEFERRABLE INITIALLY DEFERRED;


--
-- Name: invoice_line_items fk_invoice_line_items_invoices_invoice_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_line_items
    ADD CONSTRAINT fk_invoice_line_items_invoices_invoice_id FOREIGN KEY (invoice_id) REFERENCES public.invoices(id) ON DELETE CASCADE;


--
-- Name: invoices fk_invoices_customers_customer_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT fk_invoices_customers_customer_id FOREIGN KEY (customer_id) REFERENCES public.customers(id) ON DELETE CASCADE;


--
-- Name: invoices fk_invoices_employees_employee_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT fk_invoices_employees_employee_id FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: invoices fk_invoices_loads_load_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT fk_invoices_loads_load_id FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE CASCADE;


--
-- Name: lark_user_mappings fk_lark_user_mappings_employee; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lark_user_mappings
    ADD CONSTRAINT fk_lark_user_mappings_employee FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: load_board_listings fk_load_board_listings_load_load_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_board_listings
    ADD CONSTRAINT fk_load_board_listings_load_load_id FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE SET NULL;


--
-- Name: load_condition_reports fk_load_condition_reports_employees_inspected_by_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_condition_reports
    ADD CONSTRAINT fk_load_condition_reports_employees_inspected_by_id FOREIGN KEY (inspected_by_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: load_condition_reports fk_load_condition_reports_load_load_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_condition_reports
    ADD CONSTRAINT fk_load_condition_reports_load_load_id FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE CASCADE;


--
-- Name: load_events fk_load_events_load; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_events
    ADD CONSTRAINT fk_load_events_load FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE CASCADE;


--
-- Name: load_exceptions fk_load_exceptions_loads_load_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_exceptions
    ADD CONSTRAINT fk_load_exceptions_loads_load_id FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE CASCADE;


--
-- Name: loads fk_load_pickup_date_change; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.loads
    ADD CONSTRAINT fk_load_pickup_date_change FOREIGN KEY (id, pickup_business_date_change_id) REFERENCES public.load_pickup_business_date_changes(load_id, id);


--
-- Name: loads fk_loads_containers_container_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.loads
    ADD CONSTRAINT fk_loads_containers_container_id FOREIGN KEY (container_id) REFERENCES public.containers(id) ON DELETE SET NULL;


--
-- Name: loads fk_loads_customers_customer_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.loads
    ADD CONSTRAINT fk_loads_customers_customer_id FOREIGN KEY (customer_id) REFERENCES public.customers(id) ON DELETE CASCADE;


--
-- Name: loads fk_loads_employees_assigned_dispatcher_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.loads
    ADD CONSTRAINT fk_loads_employees_assigned_dispatcher_id FOREIGN KEY (assigned_dispatcher_id) REFERENCES public.employees(id);


--
-- Name: loads fk_loads_terminal_destination_terminal_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.loads
    ADD CONSTRAINT fk_loads_terminal_destination_terminal_id FOREIGN KEY (destination_terminal_id) REFERENCES public.terminals(id) ON DELETE SET NULL;


--
-- Name: loads fk_loads_terminal_origin_terminal_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.loads
    ADD CONSTRAINT fk_loads_terminal_origin_terminal_id FOREIGN KEY (origin_terminal_id) REFERENCES public.terminals(id) ON DELETE SET NULL;


--
-- Name: loads fk_loads_truck_assigned_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.loads
    ADD CONSTRAINT fk_loads_truck_assigned_truck_id FOREIGN KEY (assigned_truck_id) REFERENCES public.trucks(id) ON DELETE SET NULL;


--
-- Name: maintenance_parts fk_maintenance_parts_maintenance_record_maintenance_record_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_parts
    ADD CONSTRAINT fk_maintenance_parts_maintenance_record_maintenance_record_id FOREIGN KEY (maintenance_record_id) REFERENCES public.maintenance_records(id) ON DELETE CASCADE;


--
-- Name: maintenance_records fk_maintenance_records_employees_performed_by_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_records
    ADD CONSTRAINT fk_maintenance_records_employees_performed_by_id FOREIGN KEY (performed_by_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: maintenance_records fk_maintenance_records_maintenance_schedule_maintenance_schedu; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_records
    ADD CONSTRAINT fk_maintenance_records_maintenance_schedule_maintenance_schedu FOREIGN KEY (maintenance_schedule_id) REFERENCES public.maintenance_schedules(id) ON DELETE SET NULL;


--
-- Name: maintenance_records fk_maintenance_records_truck_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_records
    ADD CONSTRAINT fk_maintenance_records_truck_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE CASCADE;


--
-- Name: maintenance_schedules fk_maintenance_schedules_truck_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_schedules
    ADD CONSTRAINT fk_maintenance_schedules_truck_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE CASCADE;


--
-- Name: payment_links fk_payment_links_invoices_invoice_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_links
    ADD CONSTRAINT fk_payment_links_invoices_invoice_id FOREIGN KEY (invoice_id) REFERENCES public.invoices(id) ON DELETE CASCADE;


--
-- Name: payments fk_payments_invoices_invoice_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT fk_payments_invoices_invoice_id FOREIGN KEY (invoice_id) REFERENCES public.invoices(id);


--
-- Name: payroll_run_item_settlements fk_payroll_item_settlements_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_item_settlements
    ADD CONSTRAINT fk_payroll_item_settlements_item FOREIGN KEY (payroll_run_item_id) REFERENCES public.payroll_run_items(id) ON DELETE RESTRICT;


--
-- Name: payroll_run_item_settlements fk_payroll_item_settlements_settlement; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_item_settlements
    ADD CONSTRAINT fk_payroll_item_settlements_settlement FOREIGN KEY (settlement_id) REFERENCES public.settlements(id) ON DELETE RESTRICT;


--
-- Name: payroll_run_items fk_payroll_items_driver; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_items
    ADD CONSTRAINT fk_payroll_items_driver FOREIGN KEY (driver_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: payroll_run_items fk_payroll_items_run; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_items
    ADD CONSTRAINT fk_payroll_items_run FOREIGN KEY (payroll_run_id) REFERENCES public.payroll_runs(id) ON DELETE RESTRICT;


--
-- Name: payroll_payments fk_payroll_payments_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payments
    ADD CONSTRAINT fk_payroll_payments_item FOREIGN KEY (payroll_run_item_id) REFERENCES public.payroll_run_items(id) ON DELETE RESTRICT;


--
-- Name: payroll_runs fk_payroll_runs_period; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_runs
    ADD CONSTRAINT fk_payroll_runs_period FOREIGN KEY (pay_period_id) REFERENCES public.pay_periods(id) ON DELETE RESTRICT;


--
-- Name: payslips fk_payslips_document; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslips
    ADD CONSTRAINT fk_payslips_document FOREIGN KEY (pdf_document_id) REFERENCES public.documents(id) ON DELETE SET NULL;


--
-- Name: payslips fk_payslips_driver; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslips
    ADD CONSTRAINT fk_payslips_driver FOREIGN KEY (driver_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: payslips fk_payslips_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslips
    ADD CONSTRAINT fk_payslips_item FOREIGN KEY (payroll_run_item_id) REFERENCES public.payroll_run_items(id) ON DELETE RESTRICT;


--
-- Name: posted_trucks fk_posted_trucks_truck_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.posted_trucks
    ADD CONSTRAINT fk_posted_trucks_truck_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE CASCADE;


--
-- Name: settlement_lines fk_settlement_lines_accessorial; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_lines
    ADD CONSTRAINT fk_settlement_lines_accessorial FOREIGN KEY (accessorial_charge_id) REFERENCES public.accessorial_charges(id) ON DELETE SET NULL;


--
-- Name: settlement_lines fk_settlement_lines_expense; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_lines
    ADD CONSTRAINT fk_settlement_lines_expense FOREIGN KEY (expense_id) REFERENCES public.expenses(id) ON DELETE SET NULL;


--
-- Name: settlement_lines fk_settlement_lines_load; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_lines
    ADD CONSTRAINT fk_settlement_lines_load FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE SET NULL;


--
-- Name: settlement_lines fk_settlement_lines_settlement; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_lines
    ADD CONSTRAINT fk_settlement_lines_settlement FOREIGN KEY (settlement_id) REFERENCES public.settlements(id) ON DELETE RESTRICT;


--
-- Name: settlement_lines fk_settlement_lines_snapshot; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_lines
    ADD CONSTRAINT fk_settlement_lines_snapshot FOREIGN KEY (calculation_snapshot_id) REFERENCES public.calculation_snapshots(id) ON DELETE SET NULL;


--
-- Name: settlement_lines fk_settlement_lines_trip; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_lines
    ADD CONSTRAINT fk_settlement_lines_trip FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE SET NULL;


--
-- Name: settlements fk_settlements_driver; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlements
    ADD CONSTRAINT fk_settlements_driver FOREIGN KEY (driver_id) REFERENCES public.employees(id);


--
-- Name: settlements fk_settlements_parent; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlements
    ADD CONSTRAINT fk_settlements_parent FOREIGN KEY (parent_settlement_id) REFERENCES public.settlements(id);


--
-- Name: settlements fk_settlements_period; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlements
    ADD CONSTRAINT fk_settlements_period FOREIGN KEY (pay_period_id) REFERENCES public.pay_periods(id);


--
-- Name: settlements fk_settlements_policy; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlements
    ADD CONSTRAINT fk_settlements_policy FOREIGN KEY (pay_policy_id) REFERENCES public.driver_pay_policies(id);


--
-- Name: settlements fk_settlements_snapshot; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlements
    ADD CONSTRAINT fk_settlements_snapshot FOREIGN KEY (calculation_snapshot_id) REFERENCES public.calculation_snapshots(id);


--
-- Name: shipment_costs fk_shipment_costs_driver; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shipment_costs
    ADD CONSTRAINT fk_shipment_costs_driver FOREIGN KEY (driver_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: shipment_costs fk_shipment_costs_load; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shipment_costs
    ADD CONSTRAINT fk_shipment_costs_load FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;


--
-- Name: shipment_costs fk_shipment_costs_snapshot; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shipment_costs
    ADD CONSTRAINT fk_shipment_costs_snapshot FOREIGN KEY (calculation_snapshot_id) REFERENCES public.calculation_snapshots(id) ON DELETE SET NULL;


--
-- Name: shipment_costs fk_shipment_costs_trip; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shipment_costs
    ADD CONSTRAINT fk_shipment_costs_trip FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE SET NULL;


--
-- Name: shipment_costs fk_shipment_costs_truck; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shipment_costs
    ADD CONSTRAINT fk_shipment_costs_truck FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE SET NULL;


--
-- Name: tenant_role_claims fk_tenant_role_claims_tenant_role_role_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_role_claims
    ADD CONSTRAINT fk_tenant_role_claims_tenant_role_role_id FOREIGN KEY (role_id) REFERENCES public.tenant_roles(id) ON DELETE CASCADE;


--
-- Name: time_entries fk_time_entries_employees_employee_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT fk_time_entries_employees_employee_id FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE CASCADE;


--
-- Name: time_entries fk_time_entries_invoice_payroll_invoice_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.time_entries
    ADD CONSTRAINT fk_time_entries_invoice_payroll_invoice_id FOREIGN KEY (payroll_invoice_id) REFERENCES public.invoices(id) ON DELETE SET NULL;


--
-- Name: tracking_links fk_tracking_links_loads_load_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_links
    ADD CONSTRAINT fk_tracking_links_loads_load_id FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE CASCADE;


--
-- Name: trip_driver_assignments fk_trip_driver_assignments_driver; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trip_driver_assignments
    ADD CONSTRAINT fk_trip_driver_assignments_driver FOREIGN KEY (driver_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: trip_driver_assignments fk_trip_driver_assignments_trip; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trip_driver_assignments
    ADD CONSTRAINT fk_trip_driver_assignments_trip FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE RESTRICT;


--
-- Name: trip_stops fk_trip_stops_loads_load_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trip_stops
    ADD CONSTRAINT fk_trip_stops_loads_load_id FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;


--
-- Name: trip_stops fk_trip_stops_trips_trip_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trip_stops
    ADD CONSTRAINT fk_trip_stops_trips_trip_id FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE CASCADE;


--
-- Name: trips fk_trips_truck_truck_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trips
    ADD CONSTRAINT fk_trips_truck_truck_id FOREIGN KEY (truck_id) REFERENCES public.trucks(id);


--
-- Name: trucks fk_trucks_employees_main_driver_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trucks
    ADD CONSTRAINT fk_trucks_employees_main_driver_id FOREIGN KEY (main_driver_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: trucks fk_trucks_employees_secondary_driver_id; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trucks
    ADD CONSTRAINT fk_trucks_employees_secondary_driver_id FOREIGN KEY (secondary_driver_id) REFERENCES public.employees(id) ON DELETE SET NULL;


--
-- Name: fleet_mileage_attributions fleet_mileage_attributions_captured_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_mileage_attributions
    ADD CONSTRAINT fleet_mileage_attributions_captured_by_fkey FOREIGN KEY (captured_by) REFERENCES public.employees(id);


--
-- Name: fleet_mileage_attributions fleet_mileage_attributions_policy_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_mileage_attributions
    ADD CONSTRAINT fleet_mileage_attributions_policy_id_fkey FOREIGN KEY (policy_id) REFERENCES public.fleet_policy_versions(id);


--
-- Name: fleet_mileage_attributions fleet_mileage_attributions_supersedes_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_mileage_attributions
    ADD CONSTRAINT fleet_mileage_attributions_supersedes_id_fkey FOREIGN KEY (supersedes_id) REFERENCES public.fleet_mileage_attributions(id);


--
-- Name: fleet_mileage_attributions fleet_mileage_attributions_trip_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_mileage_attributions
    ADD CONSTRAINT fleet_mileage_attributions_trip_id_fkey FOREIGN KEY (trip_id) REFERENCES public.trips(id);


--
-- Name: fleet_mileage_attributions fleet_mileage_attributions_truck_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_mileage_attributions
    ADD CONSTRAINT fleet_mileage_attributions_truck_id_fkey FOREIGN KEY (truck_id) REFERENCES public.trucks(id);


--
-- Name: fleet_policy_versions fleet_policy_versions_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fleet_policy_versions
    ADD CONSTRAINT fleet_policy_versions_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.employees(id);


--
-- Name: invoice_billing_commands invoice_billing_commands_actor_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_billing_commands
    ADD CONSTRAINT invoice_billing_commands_actor_fkey FOREIGN KEY (actor) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: invoice_billing_commands invoice_billing_commands_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_billing_commands
    ADD CONSTRAINT invoice_billing_commands_invoice_id_fkey FOREIGN KEY (invoice_id) REFERENCES public.invoices(id) ON DELETE RESTRICT DEFERRABLE INITIALLY DEFERRED;


--
-- Name: invoice_charge_claims invoice_charge_claims_charge_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_charge_claims
    ADD CONSTRAINT invoice_charge_claims_charge_id_fkey FOREIGN KEY (charge_id) REFERENCES public.accessorial_charges(id) ON DELETE RESTRICT;


--
-- Name: invoice_charge_claims invoice_charge_claims_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_charge_claims
    ADD CONSTRAINT invoice_charge_claims_invoice_id_fkey FOREIGN KEY (invoice_id) REFERENCES public.invoices(id) ON DELETE RESTRICT;


--
-- Name: invoice_line_items invoice_line_items_credited_line_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_line_items
    ADD CONSTRAINT invoice_line_items_credited_line_id_fkey FOREIGN KEY (credited_line_id) REFERENCES public.invoice_line_items(id) ON DELETE RESTRICT;


--
-- Name: invoice_rebill_credit_evidence invoice_rebill_credit_evidence_credit_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_rebill_credit_evidence
    ADD CONSTRAINT invoice_rebill_credit_evidence_credit_invoice_id_fkey FOREIGN KEY (credit_invoice_id) REFERENCES public.invoices(id) ON DELETE RESTRICT;


--
-- Name: invoice_rebill_credit_evidence invoice_rebill_credit_evidence_rebill_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_rebill_credit_evidence
    ADD CONSTRAINT invoice_rebill_credit_evidence_rebill_invoice_id_fkey FOREIGN KEY (rebill_invoice_id) REFERENCES public.invoices(id) ON DELETE RESTRICT;


--
-- Name: invoice_tax_assessments invoice_tax_assessments_captured_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_tax_assessments
    ADD CONSTRAINT invoice_tax_assessments_captured_by_fkey FOREIGN KEY (captured_by) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: invoice_tax_assessments invoice_tax_assessments_customer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_tax_assessments
    ADD CONSTRAINT invoice_tax_assessments_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.customers(id) ON DELETE RESTRICT;


--
-- Name: invoice_tax_assessments invoice_tax_assessments_load_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_tax_assessments
    ADD CONSTRAINT invoice_tax_assessments_load_id_fkey FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;


--
-- Name: invoices invoices_billing_chain_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_billing_chain_id_fkey FOREIGN KEY (billing_chain_id) REFERENCES public.invoices(id) ON DELETE RESTRICT DEFERRABLE INITIALLY DEFERRED;


--
-- Name: invoices invoices_parent_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_parent_invoice_id_fkey FOREIGN KEY (parent_invoice_id) REFERENCES public.invoices(id) ON DELETE RESTRICT;


--
-- Name: invoices invoices_tax_assessment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_tax_assessment_id_fkey FOREIGN KEY (tax_assessment_id) REFERENCES public.invoice_tax_assessments(id) ON DELETE RESTRICT;


--
-- Name: load_pickup_business_date_changes load_pickup_business_date_changes_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_pickup_business_date_changes
    ADD CONSTRAINT load_pickup_business_date_changes_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.employees(id);


--
-- Name: load_pickup_business_date_changes load_pickup_business_date_changes_load_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_pickup_business_date_changes
    ADD CONSTRAINT load_pickup_business_date_changes_load_id_fkey FOREIGN KEY (load_id) REFERENCES public.loads(id);


--
-- Name: load_pickup_business_date_changes load_pickup_business_date_changes_previous_change_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.load_pickup_business_date_changes
    ADD CONSTRAINT load_pickup_business_date_changes_previous_change_id_fkey FOREIGN KEY (previous_change_id) REFERENCES public.load_pickup_business_date_changes(id);


--
-- Name: optimization_accept_commands optimization_accept_commands_acceptance_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_accept_commands
    ADD CONSTRAINT optimization_accept_commands_acceptance_id_fkey FOREIGN KEY (acceptance_id) REFERENCES public.optimization_acceptances(id);


--
-- Name: optimization_accept_commands optimization_accept_commands_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_accept_commands
    ADD CONSTRAINT optimization_accept_commands_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.employees(id);


--
-- Name: optimization_acceptances optimization_acceptances_accepted_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_accepted_by_fkey FOREIGN KEY (accepted_by) REFERENCES public.employees(id);


--
-- Name: optimization_acceptances optimization_acceptances_candidate_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_candidate_id_fkey FOREIGN KEY (candidate_id) REFERENCES public.optimization_assignments(id);


--
-- Name: optimization_acceptances optimization_acceptances_driver_assignment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_driver_assignment_id_fkey FOREIGN KEY (driver_assignment_id) REFERENCES public.trip_driver_assignments(id);


--
-- Name: optimization_acceptances optimization_acceptances_driver_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_driver_id_fkey FOREIGN KEY (driver_id) REFERENCES public.employees(id);


--
-- Name: optimization_acceptances optimization_acceptances_load_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_load_id_fkey FOREIGN KEY (load_id) REFERENCES public.loads(id);


--
-- Name: optimization_acceptances optimization_acceptances_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_run_id_fkey FOREIGN KEY (run_id) REFERENCES public.optimization_runs(id);


--
-- Name: optimization_acceptances optimization_acceptances_trip_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_trip_id_fkey FOREIGN KEY (trip_id) REFERENCES public.trips(id);


--
-- Name: optimization_acceptances optimization_acceptances_truck_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_acceptances
    ADD CONSTRAINT optimization_acceptances_truck_id_fkey FOREIGN KEY (truck_id) REFERENCES public.trucks(id);


--
-- Name: optimization_assignments optimization_assignments_driver_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_assignments
    ADD CONSTRAINT optimization_assignments_driver_id_fkey FOREIGN KEY (driver_id) REFERENCES public.employees(id);


--
-- Name: optimization_assignments optimization_assignments_load_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_assignments
    ADD CONSTRAINT optimization_assignments_load_id_fkey FOREIGN KEY (load_id) REFERENCES public.loads(id);


--
-- Name: optimization_assignments optimization_assignments_rating_snapshot_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_assignments
    ADD CONSTRAINT optimization_assignments_rating_snapshot_id_fkey FOREIGN KEY (rating_snapshot_id) REFERENCES public.accepted_rating_snapshots(id);


--
-- Name: optimization_assignments optimization_assignments_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_assignments
    ADD CONSTRAINT optimization_assignments_run_id_fkey FOREIGN KEY (run_id) REFERENCES public.optimization_runs(id);


--
-- Name: optimization_assignments optimization_assignments_trip_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_assignments
    ADD CONSTRAINT optimization_assignments_trip_id_fkey FOREIGN KEY (trip_id) REFERENCES public.trips(id);


--
-- Name: optimization_assignments optimization_assignments_truck_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_assignments
    ADD CONSTRAINT optimization_assignments_truck_id_fkey FOREIGN KEY (truck_id) REFERENCES public.trucks(id);


--
-- Name: optimization_policy_versions optimization_policy_versions_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_policy_versions
    ADD CONSTRAINT optimization_policy_versions_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.employees(id);


--
-- Name: optimization_qualified_forecast_costs optimization_qualified_forecast_costs_cost_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_forecast_costs
    ADD CONSTRAINT optimization_qualified_forecast_costs_cost_id_fkey FOREIGN KEY (cost_id) REFERENCES public.shipment_costs(id);


--
-- Name: optimization_qualified_forecast_costs optimization_qualified_forecast_costs_qualified_input_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_forecast_costs
    ADD CONSTRAINT optimization_qualified_forecast_costs_qualified_input_id_fkey FOREIGN KEY (qualified_input_id) REFERENCES public.optimization_qualified_inputs(id);


--
-- Name: optimization_qualified_inputs optimization_qualified_inputs_captured_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_inputs
    ADD CONSTRAINT optimization_qualified_inputs_captured_by_fkey FOREIGN KEY (captured_by) REFERENCES public.employees(id);


--
-- Name: optimization_qualified_inputs optimization_qualified_inputs_driver_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_inputs
    ADD CONSTRAINT optimization_qualified_inputs_driver_id_fkey FOREIGN KEY (driver_id) REFERENCES public.employees(id);


--
-- Name: optimization_qualified_inputs optimization_qualified_inputs_load_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_inputs
    ADD CONSTRAINT optimization_qualified_inputs_load_id_fkey FOREIGN KEY (load_id) REFERENCES public.loads(id);


--
-- Name: optimization_qualified_inputs optimization_qualified_inputs_policy_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_inputs
    ADD CONSTRAINT optimization_qualified_inputs_policy_id_fkey FOREIGN KEY (policy_id) REFERENCES public.optimization_policy_versions(id);


--
-- Name: optimization_qualified_inputs optimization_qualified_inputs_supersedes_input_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_inputs
    ADD CONSTRAINT optimization_qualified_inputs_supersedes_input_id_fkey FOREIGN KEY (supersedes_input_id) REFERENCES public.optimization_qualified_inputs(id);


--
-- Name: optimization_qualified_inputs optimization_qualified_inputs_trip_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_inputs
    ADD CONSTRAINT optimization_qualified_inputs_trip_id_fkey FOREIGN KEY (trip_id) REFERENCES public.trips(id);


--
-- Name: optimization_qualified_inputs optimization_qualified_inputs_truck_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_qualified_inputs
    ADD CONSTRAINT optimization_qualified_inputs_truck_id_fkey FOREIGN KEY (truck_id) REFERENCES public.trucks(id);


--
-- Name: optimization_runs optimization_runs_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_runs
    ADD CONSTRAINT optimization_runs_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.employees(id);


--
-- Name: optimization_runs optimization_runs_policy_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optimization_runs
    ADD CONSTRAINT optimization_runs_policy_id_fkey FOREIGN KEY (policy_id) REFERENCES public.optimization_policy_versions(id);


--
-- Name: payment_command_events payment_command_events_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_command_events
    ADD CONSTRAINT payment_command_events_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: payment_command_events payment_command_events_payment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_command_events
    ADD CONSTRAINT payment_command_events_payment_id_fkey FOREIGN KEY (payment_id) REFERENCES public.payments(id) ON DELETE RESTRICT;


--
-- Name: payroll_payment_events payroll_payment_events_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payment_events
    ADD CONSTRAINT payroll_payment_events_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: payroll_payment_events payroll_payment_events_payment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payment_events
    ADD CONSTRAINT payroll_payment_events_payment_id_fkey FOREIGN KEY (payment_id) REFERENCES public.payroll_payments(id) ON DELETE RESTRICT;


--
-- Name: payroll_payment_events payroll_payment_events_resolves_event_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payment_events
    ADD CONSTRAINT payroll_payment_events_resolves_event_id_fkey FOREIGN KEY (resolves_event_id) REFERENCES public.payroll_payment_events(id) ON DELETE RESTRICT;


--
-- Name: payroll_payments payroll_payments_reconciled_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payments
    ADD CONSTRAINT payroll_payments_reconciled_by_fkey FOREIGN KEY (reconciled_by) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: payroll_payments payroll_payments_scheduled_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_payments
    ADD CONSTRAINT payroll_payments_scheduled_by_fkey FOREIGN KEY (scheduled_by) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: payroll_policy_versions payroll_policy_versions_jurisdiction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_policy_versions
    ADD CONSTRAINT payroll_policy_versions_jurisdiction_id_fkey FOREIGN KEY (jurisdiction_id) REFERENCES public.payroll_jurisdictions(id) ON DELETE RESTRICT;


--
-- Name: payroll_run_items payroll_run_items_jurisdiction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_items
    ADD CONSTRAINT payroll_run_items_jurisdiction_id_fkey FOREIGN KEY (jurisdiction_id) REFERENCES public.payroll_jurisdictions(id) ON DELETE RESTRICT;


--
-- Name: payroll_run_items payroll_run_items_no_payment_required_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_items
    ADD CONSTRAINT payroll_run_items_no_payment_required_by_fkey FOREIGN KEY (no_payment_required_by) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: payroll_run_items payroll_run_items_payroll_policy_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run_items
    ADD CONSTRAINT payroll_run_items_payroll_policy_id_fkey FOREIGN KEY (payroll_policy_id) REFERENCES public.payroll_policy_versions(id) ON DELETE RESTRICT;


--
-- Name: payroll_runs payroll_runs_completed_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_runs
    ADD CONSTRAINT payroll_runs_completed_by_fkey FOREIGN KEY (completed_by) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: payroll_supplements payroll_supplements_payroll_run_item_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_supplements
    ADD CONSTRAINT payroll_supplements_payroll_run_item_id_fkey FOREIGN KEY (payroll_run_item_id) REFERENCES public.payroll_run_items(id) ON DELETE RESTRICT;


--
-- Name: payslips payslips_issued_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslips
    ADD CONSTRAINT payslips_issued_by_fkey FOREIGN KEY (issued_by) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: settlement_billing_adjustments settlement_billing_adjustments_actor_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_billing_adjustments
    ADD CONSTRAINT settlement_billing_adjustments_actor_fkey FOREIGN KEY (actor) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: settlement_billing_adjustments settlement_billing_adjustments_adjustment_settlement_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_billing_adjustments
    ADD CONSTRAINT settlement_billing_adjustments_adjustment_settlement_id_fkey FOREIGN KEY (adjustment_settlement_id) REFERENCES public.settlements(id) ON DELETE RESTRICT;


--
-- Name: settlement_billing_adjustments settlement_billing_adjustments_affected_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_billing_adjustments
    ADD CONSTRAINT settlement_billing_adjustments_affected_document_id_fkey FOREIGN KEY (affected_document_id) REFERENCES public.invoices(id) ON DELETE RESTRICT;


--
-- Name: settlement_billing_adjustments settlement_billing_adjustments_command_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_billing_adjustments
    ADD CONSTRAINT settlement_billing_adjustments_command_id_fkey FOREIGN KEY (command_id) REFERENCES public.settlement_revenue_commands(id) ON DELETE RESTRICT DEFERRABLE INITIALLY DEFERRED;


--
-- Name: settlement_billing_adjustments settlement_billing_adjustments_original_line_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_billing_adjustments
    ADD CONSTRAINT settlement_billing_adjustments_original_line_id_fkey FOREIGN KEY (original_line_id) REFERENCES public.settlement_lines(id) ON DELETE RESTRICT;


--
-- Name: settlement_billing_adjustments settlement_billing_adjustments_original_settlement_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_billing_adjustments
    ADD CONSTRAINT settlement_billing_adjustments_original_settlement_id_fkey FOREIGN KEY (original_settlement_id) REFERENCES public.settlements(id) ON DELETE RESTRICT;


--
-- Name: settlement_billing_adjustments settlement_billing_adjustments_policy_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_billing_adjustments
    ADD CONSTRAINT settlement_billing_adjustments_policy_id_fkey FOREIGN KEY (policy_id) REFERENCES public.driver_pay_policies(id) ON DELETE RESTRICT;


--
-- Name: settlement_revenue_commands settlement_revenue_commands_actor_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_revenue_commands
    ADD CONSTRAINT settlement_revenue_commands_actor_fkey FOREIGN KEY (actor) REFERENCES public.employees(id) ON DELETE RESTRICT;


--
-- Name: settlement_revenue_commands settlement_revenue_commands_settlement_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_revenue_commands
    ADD CONSTRAINT settlement_revenue_commands_settlement_id_fkey FOREIGN KEY (settlement_id) REFERENCES public.settlements(id) ON DELETE RESTRICT;


--
-- Name: tenant_payroll_settings tenant_payroll_settings_default_jurisdiction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_payroll_settings
    ADD CONSTRAINT tenant_payroll_settings_default_jurisdiction_id_fkey FOREIGN KEY (default_jurisdiction_id) REFERENCES public.payroll_jurisdictions(id) ON DELETE RESTRICT;


--
-- Name: vehicle_status_events vehicle_status_events_captured_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_status_events
    ADD CONSTRAINT vehicle_status_events_captured_by_fkey FOREIGN KEY (captured_by) REFERENCES public.employees(id);


--
-- Name: vehicle_status_events vehicle_status_events_load_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_status_events
    ADD CONSTRAINT vehicle_status_events_load_id_fkey FOREIGN KEY (load_id) REFERENCES public.loads(id);


--
-- Name: vehicle_status_events vehicle_status_events_policy_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_status_events
    ADD CONSTRAINT vehicle_status_events_policy_id_fkey FOREIGN KEY (policy_id) REFERENCES public.fleet_policy_versions(id);


--
-- Name: vehicle_status_events vehicle_status_events_supersedes_event_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_status_events
    ADD CONSTRAINT vehicle_status_events_supersedes_event_id_fkey FOREIGN KEY (supersedes_event_id) REFERENCES public.vehicle_status_events(id);


--
-- Name: vehicle_status_events vehicle_status_events_trip_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_status_events
    ADD CONSTRAINT vehicle_status_events_trip_id_fkey FOREIGN KEY (trip_id) REFERENCES public.trips(id);


--
-- Name: vehicle_status_events vehicle_status_events_truck_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_status_events
    ADD CONSTRAINT vehicle_status_events_truck_id_fkey FOREIGN KEY (truck_id) REFERENCES public.trucks(id);


--
-- PostgreSQL database dump complete
--

\unrestrict RPR64c3mPaIkqaPgiexjajFivc1QbPaAjssAUW4ebHIgc0WYxgIrLSeEGXEacTF
```
