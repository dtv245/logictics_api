-- LoadEventView exposes these identifiers as part of the operational audit
-- timeline. Keep the audit-to-source links intact when a source is deleted.
-- NOT VALID retains legacy orphan identifiers while enforcing the FK for new
-- and changed rows; existing tenant data can be audited before later validation.
ALTER TABLE public.load_events DROP CONSTRAINT fk_load_events_trip;
ALTER TABLE public.load_events ADD CONSTRAINT fk_load_events_trip
    FOREIGN KEY (trip_id) REFERENCES public.trips(id) ON DELETE RESTRICT NOT VALID;

ALTER TABLE public.load_events DROP CONSTRAINT fk_load_events_trip_stop;
ALTER TABLE public.load_events ADD CONSTRAINT fk_load_events_trip_stop
    FOREIGN KEY (trip_stop_id) REFERENCES public.trip_stops(id) ON DELETE RESTRICT NOT VALID;

ALTER TABLE public.load_events DROP CONSTRAINT fk_load_events_document;
ALTER TABLE public.load_events ADD CONSTRAINT fk_load_events_document
    FOREIGN KEY (document_id) REFERENCES public.documents(id) ON DELETE RESTRICT NOT VALID;

ALTER TABLE public.load_events DROP CONSTRAINT fk_load_events_actor;
ALTER TABLE public.load_events ADD CONSTRAINT fk_load_events_actor
    FOREIGN KEY (actor_id) REFERENCES public.employees(id) ON DELETE RESTRICT NOT VALID;
