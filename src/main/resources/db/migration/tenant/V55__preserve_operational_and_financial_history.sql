-- Preserve financial, operational and document history when a parent is deleted.
-- Child-owned rows such as invoice line items and role claims keep their existing
-- cascading behavior. This migration changes only relationships that carry
-- independent business history or source attribution.

ALTER TABLE public.loads DROP CONSTRAINT fk_loads_customers_customer_id;
ALTER TABLE public.loads ADD CONSTRAINT fk_loads_customers_customer_id
    FOREIGN KEY (customer_id) REFERENCES public.customers(id) ON DELETE RESTRICT;

ALTER TABLE public.invoices DROP CONSTRAINT fk_invoices_customers_customer_id;
ALTER TABLE public.invoices ADD CONSTRAINT fk_invoices_customers_customer_id
    FOREIGN KEY (customer_id) REFERENCES public.customers(id) ON DELETE RESTRICT;
ALTER TABLE public.invoices DROP CONSTRAINT fk_invoices_employees_employee_id;
ALTER TABLE public.invoices ADD CONSTRAINT fk_invoices_employees_employee_id
    FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;
ALTER TABLE public.invoices DROP CONSTRAINT fk_invoices_loads_load_id;
ALTER TABLE public.invoices ADD CONSTRAINT fk_invoices_loads_load_id
    FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;

-- A trip stop contains execution timestamps and remains part of trip history.
ALTER TABLE public.trip_stops DROP CONSTRAINT fk_trip_stops_trips_trip_id;
ALTER TABLE public.trip_stops ADD CONSTRAINT fk_trip_stops_trips_trip_id
    FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE RESTRICT;

-- Load events, inspections, exceptions and attached documents are retained as
-- evidence. Tracking links remain cascading because they are revocable access
-- credentials rather than operational history.
ALTER TABLE public.load_events DROP CONSTRAINT fk_load_events_load;
ALTER TABLE public.load_events ADD CONSTRAINT fk_load_events_load
    FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;
ALTER TABLE public.load_condition_reports DROP CONSTRAINT fk_load_condition_reports_load_load_id;
ALTER TABLE public.load_condition_reports ADD CONSTRAINT fk_load_condition_reports_load_load_id
    FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;
ALTER TABLE public.load_exceptions DROP CONSTRAINT fk_load_exceptions_loads_load_id;
ALTER TABLE public.load_exceptions ADD CONSTRAINT fk_load_exceptions_loads_load_id
    FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;
ALTER TABLE public.documents DROP CONSTRAINT fk_documents_loads_load_id;
ALTER TABLE public.documents ADD CONSTRAINT fk_documents_loads_load_id
    FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;

-- Employee and truck deletion must not erase imported safety records, time
-- entries, licenses, maintenance records, inspections or supporting documents.
ALTER TABLE public.hos_logs DROP CONSTRAINT fk_hos_logs_employees_employee_id;
ALTER TABLE public.hos_logs ADD CONSTRAINT fk_hos_logs_employees_employee_id
    FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;
ALTER TABLE public.hos_violations DROP CONSTRAINT fk_hos_violations_employees_employee_id;
ALTER TABLE public.hos_violations ADD CONSTRAINT fk_hos_violations_employees_employee_id
    FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;
ALTER TABLE public.driver_behavior_events DROP CONSTRAINT fk_driver_behavior_events_employee_employee_id;
ALTER TABLE public.driver_behavior_events ADD CONSTRAINT fk_driver_behavior_events_employee_employee_id
    FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;
ALTER TABLE public.driver_licenses DROP CONSTRAINT fk_driver_licenses_employee_employee_id;
ALTER TABLE public.driver_licenses ADD CONSTRAINT fk_driver_licenses_employee_employee_id
    FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;
ALTER TABLE public.time_entries DROP CONSTRAINT fk_time_entries_employees_employee_id;
ALTER TABLE public.time_entries ADD CONSTRAINT fk_time_entries_employees_employee_id
    FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;
ALTER TABLE public.documents DROP CONSTRAINT fk_documents_employees_employee_id;
ALTER TABLE public.documents ADD CONSTRAINT fk_documents_employees_employee_id
    FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;
ALTER TABLE public.documents DROP CONSTRAINT fk_documents_trucks_truck_id;
ALTER TABLE public.documents ADD CONSTRAINT fk_documents_trucks_truck_id
    FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE RESTRICT;
ALTER TABLE public.dvir_reports DROP CONSTRAINT fk_dvir_reports_truck_truck_id;
ALTER TABLE public.dvir_reports ADD CONSTRAINT fk_dvir_reports_truck_truck_id
    FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE RESTRICT;
ALTER TABLE public.maintenance_records DROP CONSTRAINT fk_maintenance_records_truck_truck_id;
ALTER TABLE public.maintenance_records ADD CONSTRAINT fk_maintenance_records_truck_truck_id
    FOREIGN KEY (truck_id) REFERENCES public.trucks(id) ON DELETE RESTRICT;

-- Expense attribution is consumed by approved-cost projections and driver-pay
-- calculations. Preserve those links by preventing deletion of their sources.
ALTER TABLE public.expenses DROP CONSTRAINT fk_expenses_load;
ALTER TABLE public.expenses ADD CONSTRAINT fk_expenses_load
    FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE RESTRICT;
ALTER TABLE public.expenses DROP CONSTRAINT fk_expenses_trip;
ALTER TABLE public.expenses ADD CONSTRAINT fk_expenses_trip
    FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE RESTRICT;
ALTER TABLE public.expenses DROP CONSTRAINT fk_expenses_employee;
ALTER TABLE public.expenses ADD CONSTRAINT fk_expenses_employee
    FOREIGN KEY (employee_id) REFERENCES public.employees(id) ON DELETE RESTRICT;
ALTER TABLE public.expenses DROP CONSTRAINT fk_expenses_maintenance_record;
ALTER TABLE public.expenses ADD CONSTRAINT fk_expenses_maintenance_record
    FOREIGN KEY (maintenance_record_id) REFERENCES public.maintenance_records(id) ON DELETE RESTRICT;
ALTER TABLE public.expenses DROP CONSTRAINT fk_expenses_document;
ALTER TABLE public.expenses ADD CONSTRAINT fk_expenses_document
    FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE RESTRICT;

-- Optional event references have verified entity/table matches. SET NULL keeps
-- the load-event record intact if an optional related object is later removed.
-- NOT VALID protects new writes immediately without making rollout depend on
-- unverified legacy references in existing tenant databases.
ALTER TABLE public.load_events ADD CONSTRAINT fk_load_events_trip
    FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE SET NULL NOT VALID;
ALTER TABLE public.load_events ADD CONSTRAINT fk_load_events_trip_stop
    FOREIGN KEY (trip_stop_id) REFERENCES public.trip_stops(id) ON DELETE SET NULL NOT VALID;
ALTER TABLE public.load_events ADD CONSTRAINT fk_load_events_document
    FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE SET NULL NOT VALID;
ALTER TABLE public.load_events ADD CONSTRAINT fk_load_events_actor
    FOREIGN KEY (actor_id) REFERENCES public.employees(id) ON DELETE SET NULL NOT VALID;

-- V4 used a PENDING default for pre-existing rows. Promote only statuses that
-- contradict execution timestamps with direct evidence; leave rows without
-- execution evidence at PENDING. A later timestamp wins because execution is
-- ordered ARRIVED -> SERVICE_STARTED -> SERVICE_COMPLETED -> DEPARTED.
UPDATE public.trip_stops
SET status = CASE
    WHEN departed_at IS NOT NULL THEN 'DEPARTED'
    WHEN service_completed_at IS NOT NULL THEN 'SERVICE_COMPLETED'
    WHEN service_started_at IS NOT NULL THEN 'SERVICE_STARTED'
    WHEN arrived_at IS NOT NULL THEN 'ARRIVED'
    ELSE 'PENDING'
END
WHERE status IS NULL
   OR (status = 'PENDING' AND (arrived_at IS NOT NULL OR service_started_at IS NOT NULL
                               OR service_completed_at IS NOT NULL OR departed_at IS NOT NULL));

ALTER TABLE public.trip_stops ALTER COLUMN status SET DEFAULT 'PENDING';
ALTER TABLE public.trip_stops ALTER COLUMN status SET NOT NULL;
