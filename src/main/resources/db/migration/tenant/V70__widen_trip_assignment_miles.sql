-- The screens work in kilometres and pay is stored per mile. With three decimals 100 km became
-- 62.137 miles, which paid 299,999 instead of 300,000 at 3,000 per km. Six decimals give it back.
ALTER TABLE public.trip_driver_assignments
    ALTER COLUMN planned_miles TYPE numeric(15,6),
    ALTER COLUMN actual_miles TYPE numeric(15,6);
