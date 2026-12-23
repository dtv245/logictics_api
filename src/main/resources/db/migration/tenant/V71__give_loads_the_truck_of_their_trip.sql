-- A load on an open trip is ASSIGNED and shows the trip's truck (BR-LOAD-02). The API keeps it so from
-- now on; loads put on a trip before this version still read as waiting for a truck.
-- Not touched: loads without an open trip, finished loads, and the truck of a load whose trip has none.
UPDATE public.loads l
   SET assigned_truck_id = COALESCE(open_trip.truck_id, l.assigned_truck_id),
       status = CASE WHEN l.status IN ('DRAFT', 'OPEN', 'PENDING') THEN 'ASSIGNED' ELSE l.status END,
       version = l.version + 1
  FROM (
        -- Older data may hold a load on two open trips: the newest counts.
        SELECT DISTINCT ON (s.load_id) s.load_id, t.truck_id
          FROM public.trip_stops s
          JOIN public.trips t ON t.id = s.trip_id
         WHERE t.status NOT IN ('COMPLETED', 'CANCELLED')
         ORDER BY s.load_id, t."number" DESC
       ) open_trip
 WHERE l.id = open_trip.load_id
   AND l.status NOT IN ('DELIVERED', 'COMPLETED', 'CANCELLED')
   AND (l.status IN ('DRAFT', 'OPEN', 'PENDING')
        OR l.assigned_truck_id IS DISTINCT FROM COALESCE(open_trip.truck_id, l.assigned_truck_id));
