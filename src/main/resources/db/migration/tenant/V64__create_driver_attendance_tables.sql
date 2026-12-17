-- V64: Driver-only attendance shifts, breaks and correction requests.
-- Independent from Lark sync and PayrollRun (phase 1 records shifts and
-- aggregates worked / overtime minutes per period only).

CREATE TABLE IF NOT EXISTS public.driver_attendance_shifts (
    id uuid NOT NULL,
    employee_id uuid NOT NULL,
    work_date date NOT NULL,
    status varchar(20) NOT NULL,
    source varchar(20) NOT NULL,
    check_in_at timestamptz NOT NULL,
    check_in_latitude numeric(10, 7) NULL,
    check_in_longitude numeric(10, 7) NULL,
    check_in_location varchar(255) NULL,
    check_in_note varchar(500) NULL,
    check_out_at timestamptz NULL,
    check_out_latitude numeric(10, 7) NULL,
    check_out_longitude numeric(10, 7) NULL,
    check_out_location varchar(255) NULL,
    check_out_note varchar(500) NULL,
    truck_id uuid NULL,
    trip_id uuid NULL,
    gross_minutes integer NOT NULL DEFAULT 0,
    break_minutes integer NOT NULL DEFAULT 0,
    net_work_minutes integer NOT NULL DEFAULT 0,
    regular_minutes integer NOT NULL DEFAULT 0,
    overtime_minutes integer NOT NULL DEFAULT 0,
    standard_shift_minutes integer NOT NULL DEFAULT 480,
    is_adjusted boolean NOT NULL DEFAULT false,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT NOW(),
    created_by varchar(50) NULL,
    last_modified_at timestamptz NULL,
    last_modified_by varchar(50) NULL,
    CONSTRAINT pk_driver_attendance_shifts PRIMARY KEY (id),
    CONSTRAINT fk_driver_attendance_shifts_employee
        FOREIGN KEY (employee_id) REFERENCES public.employees (id) ON DELETE RESTRICT,
    CONSTRAINT fk_driver_attendance_shifts_truck
        FOREIGN KEY (truck_id) REFERENCES public.trucks (id) ON DELETE SET NULL,
    CONSTRAINT fk_driver_attendance_shifts_trip
        FOREIGN KEY (trip_id) REFERENCES public.trips (id) ON DELETE SET NULL,
    CONSTRAINT ck_driver_attendance_shifts_status
        CHECK (status IN ('OPEN', 'ON_BREAK', 'COMPLETED', 'VOIDED')),
    CONSTRAINT ck_driver_attendance_shifts_source
        CHECK (source IN ('DRIVER_SELF', 'ADMIN_MANUAL')),
    CONSTRAINT ck_driver_attendance_shifts_check_out_after_check_in
        CHECK (check_out_at IS NULL OR check_out_at >= check_in_at),
    CONSTRAINT ck_driver_attendance_shifts_minutes_non_negative
        CHECK (gross_minutes >= 0 AND break_minutes >= 0 AND net_work_minutes >= 0
            AND regular_minutes >= 0 AND overtime_minutes >= 0),
    CONSTRAINT ck_driver_attendance_shifts_standard_shift_positive
        CHECK (standard_shift_minutes > 0)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_driver_attendance_shifts_active_per_driver
    ON public.driver_attendance_shifts (employee_id)
    WHERE status IN ('OPEN', 'ON_BREAK');

CREATE INDEX IF NOT EXISTS ix_driver_attendance_shifts_employee_work_date
    ON public.driver_attendance_shifts (employee_id, work_date DESC);

CREATE INDEX IF NOT EXISTS ix_driver_attendance_shifts_work_date_status
    ON public.driver_attendance_shifts (work_date, status);

CREATE TABLE IF NOT EXISTS public.driver_attendance_breaks (
    id uuid NOT NULL,
    shift_id uuid NOT NULL,
    break_type varchar(20) NOT NULL,
    started_at timestamptz NOT NULL,
    ended_at timestamptz NULL,
    duration_minutes integer NULL,
    latitude numeric(10, 7) NULL,
    longitude numeric(10, 7) NULL,
    note varchar(500) NULL,
    created_at timestamptz NOT NULL DEFAULT NOW(),
    created_by varchar(50) NULL,
    last_modified_at timestamptz NULL,
    last_modified_by varchar(50) NULL,
    CONSTRAINT pk_driver_attendance_breaks PRIMARY KEY (id),
    CONSTRAINT fk_driver_attendance_breaks_shift
        FOREIGN KEY (shift_id) REFERENCES public.driver_attendance_shifts (id) ON DELETE CASCADE,
    CONSTRAINT ck_driver_attendance_breaks_type
        CHECK (break_type IN ('MEAL', 'REST', 'FUEL', 'OTHER')),
    CONSTRAINT ck_driver_attendance_breaks_end_after_start
        CHECK (ended_at IS NULL OR ended_at >= started_at),
    CONSTRAINT ck_driver_attendance_breaks_duration_non_negative
        CHECK (duration_minutes IS NULL OR duration_minutes >= 0)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_driver_attendance_breaks_open_per_shift
    ON public.driver_attendance_breaks (shift_id)
    WHERE ended_at IS NULL;

CREATE INDEX IF NOT EXISTS ix_driver_attendance_breaks_shift_started
    ON public.driver_attendance_breaks (shift_id, started_at);

CREATE TABLE IF NOT EXISTS public.driver_attendance_adjustments (
    id uuid NOT NULL,
    shift_id uuid NULL,
    employee_id uuid NOT NULL,
    request_type varchar(20) NOT NULL,
    status varchar(20) NOT NULL,
    previous_check_in_at timestamptz NULL,
    previous_check_out_at timestamptz NULL,
    previous_break_minutes integer NULL,
    requested_check_in_at timestamptz NULL,
    requested_check_out_at timestamptz NULL,
    requested_break_minutes integer NULL,
    reason text NOT NULL,
    requested_by uuid NULL,
    requested_at timestamptz NOT NULL DEFAULT NOW(),
    reviewed_by uuid NULL,
    reviewed_at timestamptz NULL,
    review_note text NULL,
    created_at timestamptz NOT NULL DEFAULT NOW(),
    created_by varchar(50) NULL,
    last_modified_at timestamptz NULL,
    last_modified_by varchar(50) NULL,
    CONSTRAINT pk_driver_attendance_adjustments PRIMARY KEY (id),
    CONSTRAINT fk_driver_attendance_adjustments_shift
        FOREIGN KEY (shift_id) REFERENCES public.driver_attendance_shifts (id) ON DELETE SET NULL,
    CONSTRAINT fk_driver_attendance_adjustments_employee
        FOREIGN KEY (employee_id) REFERENCES public.employees (id) ON DELETE RESTRICT,
    CONSTRAINT ck_driver_attendance_adjustments_request_type
        CHECK (request_type IN ('EDIT_TIME', 'MANUAL_SHIFT', 'VOID_SHIFT')),
    CONSTRAINT ck_driver_attendance_adjustments_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_driver_attendance_adjustments_requested_range
        CHECK (requested_check_out_at IS NULL OR requested_check_in_at IS NULL
            OR requested_check_out_at >= requested_check_in_at),
    CONSTRAINT ck_driver_attendance_adjustments_previous_range
        CHECK (previous_check_out_at IS NULL OR previous_check_in_at IS NULL
            OR previous_check_out_at >= previous_check_in_at),
    CONSTRAINT ck_driver_attendance_adjustments_break_minutes_non_negative
        CHECK ((previous_break_minutes IS NULL OR previous_break_minutes >= 0)
            AND (requested_break_minutes IS NULL OR requested_break_minutes >= 0))
);

CREATE INDEX IF NOT EXISTS ix_driver_attendance_adjustments_status_requested
    ON public.driver_attendance_adjustments (status, requested_at DESC);

CREATE INDEX IF NOT EXISTS ix_driver_attendance_adjustments_shift
    ON public.driver_attendance_adjustments (shift_id, created_at DESC);

CREATE INDEX IF NOT EXISTS ix_driver_attendance_adjustments_employee_requested
    ON public.driver_attendance_adjustments (employee_id, requested_at DESC);
