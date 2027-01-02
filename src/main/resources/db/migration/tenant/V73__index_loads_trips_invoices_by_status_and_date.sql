-- Lists show the newest rows first, often of one status, and reports read one period. Without these
-- indexes each of those queries read its whole table. docs/06-engineering/07-report-benchmark.md has
-- the plan of every index before and after.
CREATE INDEX ix_loads_created_at ON public.loads (created_at);
CREATE INDEX ix_loads_status_created_at ON public.loads (status, created_at);
CREATE INDEX ix_loads_delivered_at ON public.loads (delivered_at);

CREATE INDEX ix_trips_created_at ON public.trips (created_at);
CREATE INDEX ix_trips_status_created_at ON public.trips (status, created_at);
CREATE INDEX ix_trips_completed_at ON public.trips (completed_at);
CREATE INDEX ix_trips_dispatched_at ON public.trips (dispatched_at);

CREATE INDEX ix_invoices_created_at ON public.invoices (created_at);
CREATE INDEX ix_invoices_status_created_at ON public.invoices (status, created_at);
