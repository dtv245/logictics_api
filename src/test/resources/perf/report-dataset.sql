-- Made-up data for the report benchmark: loads number perf.first to perf.last with everything the
-- lane, truck and driver reports read. No row comes from a real company or person.
--
-- The same range always gives the same rows, and 1-100 followed by 101-1000 gives the same rows as
-- 1-1000, so a larger set can be built on top of a smaller one. By hand, on a disposable database only
-- (it needs a superuser):
--   psql -c "SET perf.first = 1" -c "SET perf.last = 10000" -f report-dataset.sql
--
-- Each origin province shows one kind of data, so the reports cover both complete and incomplete groups:
--   0, 1  complete        2  cost without a class      3  trip cost not split over loads
--   4  missing mileage    5  two loads on one trip     6  second trip with another truck
--   7  some loads without a trip
DROP TABLE IF EXISTS perf_loads;

CREATE TEMP TABLE perf_loads AS
SELECT n,
       md5('perf-load-' || n)::uuid AS load_id,
       md5('perf-trip-' || CASE WHEN pos = 13 THEN n - 8 ELSE n END)::uuid AS trip_id,
       pos <> 13 AS owns_trip,
       pos % 8 = 5 OR (status NOT IN ('DRAFT', 'OPEN') AND NOT (pos % 8 = 7 AND block % 5 = 0)) AS has_trip,
       pos % 8 AS origin,
       block % 8 AS destination,
       md5('perf-truck-' || (1 + (pos % 8) * 6 + block % 6))::uuid AS truck_id,
       md5('perf-truck-' || (1 + ((pos % 8) * 6 + block % 6 + 1) % 48))::uuid AS other_truck_id,
       md5('perf-driver-' || (1 + (pos % 8) * 6 + block % 6))::uuid AS driver_id,
       md5('perf-customer-' || (1 + n % 20))::uuid AS customer_id,
       CASE WHEN n % 10 = 0 THEN 'USD' ELSE 'VND' END AS currency,
       CASE WHEN n % 10 = 0 THEN 1000.50 + n % 900 ELSE 5000000 + (n % 900) * 10000 END::numeric AS price,
       status,
       status = 'DELIVERED' AS delivered,
       timestamptz '2026-01-01 00:00:00+07' + ((n * 37) % 365) * interval '1 day' + ((n * 13) % 24) * interval '1 hour'
           AS due_at,
       (ARRAY['DRAFT', 'ISSUED', 'SENT', 'PAID', 'PARTIALLY_PAID', 'CANCELLED', 'ISSUED', 'APPROVED'])[1 + (n / 3) % 8]
           AS invoice_status
FROM (SELECT n,
             (n - 1) / 16 AS block,
             (n - 1) % 16 AS pos,
             CASE n % 20
                 WHEN 16 THEN 'IN_TRANSIT'
                 WHEN 17 THEN 'ASSIGNED'
                 WHEN 18 THEN 'CANCELLED'
                 WHEN 19 THEN 'DRAFT'
                 ELSE 'DELIVERED'
             END AS status
      FROM generate_series(current_setting('perf.first')::int, current_setting('perf.last')::int) AS n) AS numbered;

-- The fleet has one size whatever the number of loads: 60 drivers, 50 trucks, 20 customers.
-- Drivers 59 and 60 have no truck, and trucks 49 and 50 have no load.
INSERT INTO employees (id, email, first_name, last_name, salary_type, status, joined_date, salary_amount,
                       salary_currency, employee_type)
SELECT md5('perf-driver-' || d)::uuid, 'driver-' || d || '@example.invalid', 'Test', 'Driver ' || d, 'MONTHLY', 'ACTIVE',
       timestamptz '2025-01-01 00:00:00+07', 10000000, 'VND', 'DRIVER'
FROM generate_series(1, 60) AS d
ON CONFLICT DO NOTHING;

INSERT INTO trucks (id, number, type, vehicle_capacity, status, is_hazmat_placarded, main_driver_id,
                    secondary_driver_id, adr_equipment_allowed_classes, adr_equipment_is_adr_certified)
SELECT md5('perf-truck-' || t)::uuid, 'PERF-' || t, 'BOX_TRUCK', 40000, 'AVAILABLE', false, md5('perf-driver-' || t)::uuid,
       CASE WHEN t <= 8 THEN md5('perf-driver-' || (50 + t))::uuid END, '', false
FROM generate_series(1, 50) AS t
ON CONFLICT DO NOTHING;

INSERT INTO customers (id, name, status, is_vat_exempt)
SELECT md5('perf-customer-' || c)::uuid, 'Customer ' || c, 'ACTIVE', false
FROM generate_series(1, 20) AS c
ON CONFLICT DO NOTHING;

INSERT INTO loads (id, name, type, status, distance, is_in_proximity, delivered_at, customer_id, assigned_truck_id,
                   source, requested_delivery_date, is_hazmat, delivery_cost_amount, delivery_cost_currency,
                   origin_address_city, origin_address_country, origin_address_line1, origin_address_state,
                   origin_address_zip_code, origin_location_latitude, origin_location_longitude,
                   destination_address_city, destination_address_country, destination_address_line1,
                   destination_address_state, destination_address_zip_code, destination_location_latitude,
                   destination_location_longitude, created_at)
SELECT load_id, 'Load ' || n, 'FTL', status, 100, false, CASE WHEN delivered THEN due_at END, customer_id,
       CASE WHEN status <> 'DRAFT' THEN truck_id END, 'MANUAL',
       -- One load in five is three hours late, one in eleven has no deadline, the others are on time.
       CASE WHEN n % 11 = 0 THEN NULL WHEN n % 5 = 0 THEN due_at - interval '3 hours' ELSE due_at END,
       false, price, currency,
       'City', 'VN', 'Street 1',
       -- Lower case, surrounding spaces and a blank state must land in the same lanes as the clean ones.
       CASE WHEN n % 13 = 0 THEN ' origin-' || origin || ' ' WHEN n % 97 = 0 THEN '' ELSE 'ORIGIN-' || origin END,
       '100000', 21.0, 105.8,
       'City', 'VN', 'Street 2', 'DEST-' || destination, '700000', 10.8, 106.7,
       due_at - interval '5 days'
FROM perf_loads
ORDER BY n;

INSERT INTO trips (id, name, total_distance, dispatched_at, completed_at, cancelled_at, status, truck_id,
                   actual_distance_miles, loaded_miles, empty_miles, created_at)
SELECT trip_id, 'Trip ' || n, 100,
       CASE WHEN delivered OR status = 'IN_TRANSIT' THEN due_at - interval '1 day' END,
       CASE WHEN delivered THEN due_at END,
       CASE WHEN status = 'CANCELLED' THEN due_at - interval '2 days' END,
       CASE status WHEN 'DELIVERED' THEN 'COMPLETED' WHEN 'IN_TRANSIT' THEN 'ACTIVE' WHEN 'CANCELLED' THEN 'CANCELLED'
                   ELSE 'PLANNED' END,
       truck_id,
       CASE WHEN origin = 4 AND n % 3 = 0 THEN NULL ELSE 100.125 + n % 900 END,
       80.125 + n % 900,
       -- Loaded plus empty miles do not add up to the actual miles on some trips of origin 4.
       CASE WHEN origin = 4 AND n % 3 = 1 THEN 21 ELSE 20 END,
       due_at - interval '3 days'
FROM perf_loads
WHERE has_trip AND owns_trip
ORDER BY n;

INSERT INTO trips (id, name, total_distance, dispatched_at, completed_at, status, truck_id, actual_distance_miles,
                   loaded_miles, empty_miles, created_at)
SELECT md5('perf-second-trip-' || n)::uuid, 'Second trip ' || n, 50, due_at - interval '12 hours', due_at, 'COMPLETED',
       other_truck_id, 50, 40, 10, due_at - interval '3 days'
FROM perf_loads
WHERE delivered AND origin = 6 AND n % 3 = 0
ORDER BY n;

INSERT INTO trip_stops (id, type, trip_id, "order", load_id, address_city, address_country, address_line1,
                        address_state, address_zip_code, location_latitude, location_longitude)
SELECT md5('perf-stop-' || trip || '-' || kind || '-' || n)::uuid, kind, trip, position, load_id, 'City', 'VN',
       'Street 1', 'STATE', '100000', 21.0, 105.8
FROM (SELECT n, load_id, trip_id AS trip FROM perf_loads WHERE has_trip
      UNION ALL
      SELECT n, load_id, md5('perf-second-trip-' || n)::uuid FROM perf_loads
      WHERE delivered AND origin = 6 AND n % 3 = 0) AS on_trip
CROSS JOIN (VALUES ('PICKUP', 1), ('DROP_OFF', 2)) AS stop(kind, position)
ORDER BY n, trip, position;

INSERT INTO trip_driver_assignments (id, trip_id, driver_id, assignment_type, assigned_at, effective_from, effective_to)
SELECT md5('perf-assignment-' || n)::uuid, trip_id, driver_id, 'PRIMARY', due_at - interval '3 days',
       due_at - interval '1 day', CASE WHEN delivered THEN due_at END
FROM perf_loads
WHERE has_trip AND owns_trip
ORDER BY n;

INSERT INTO load_exceptions (id, load_id, type, reason, occurred_at, reported_by_id, reported_by_name)
SELECT md5('perf-exception-' || n || '-' || k)::uuid, load_id, 'DELAY', 'Test exception', due_at, driver_id, 'Test'
FROM perf_loads
CROSS JOIN generate_series(1, 2) AS k
WHERE n % 15 = 0 AND (k = 1 OR n % 45 = 0)
ORDER BY n, k;

-- A plain invoice for most delivered loads, in every status, split over two lines.
INSERT INTO invoices (id, type, status, subtotal_amount, subtotal_currency, tax_total_amount, tax_total_currency,
                      total_amount, total_currency, load_id, customer_id, created_at)
SELECT md5('perf-invoice-' || n)::uuid, 'FREIGHT', invoice_status, price, currency, 0, currency, price, currency,
       load_id, customer_id, due_at + interval '1 day'
FROM perf_loads
WHERE delivered AND n % 16 <> 1 AND n % 23 <> 0
ORDER BY n;

INSERT INTO invoice_line_items (id, invoice_id, description, type, quantity, "order", tax_amount, amount_amount,
                                amount_currency)
SELECT md5('perf-line-' || n || '-' || k)::uuid, md5('perf-invoice-' || n)::uuid, 'Line ' || k, 'FREIGHT', 1, k, 0,
       CASE k WHEN 1 THEN price - 100 ELSE 100 END, currency
FROM perf_loads
CROSS JOIN generate_series(1, 2) AS k
WHERE delivered AND n % 16 <> 1 AND n % 23 <> 0
ORDER BY n, k;

-- Some loads have a primary invoice and a credit note of a tenth instead. The real way to these rows needs
-- an accepted rating for each load, so the triggers and foreign keys are off for this part only.
SET session_replication_role = replica;

INSERT INTO invoices (id, type, status, subtotal_amount, subtotal_currency, tax_total_amount, tax_total_currency,
                      total_amount, total_currency, load_id, customer_id, invoice_purpose, economic_sign,
                      rating_snapshot_id, parent_invoice_id, billing_chain_id, billing_command_id, tax_requirement,
                      tax_decision, created_at)
SELECT md5('perf-' || purpose || '-' || n)::uuid, 'FREIGHT', 'ISSUED', amount, currency, 0, currency, amount, currency,
       load_id, customer_id, purpose, CASE purpose WHEN 'CREDIT' THEN -1 ELSE 1 END,
       CASE purpose WHEN 'PRIMARY' THEN md5('perf-rating-' || n)::uuid END,
       CASE purpose WHEN 'CREDIT' THEN md5('perf-PRIMARY-' || n)::uuid END,
       md5('perf-PRIMARY-' || n)::uuid, md5('perf-command-' || purpose || n)::uuid, 'NOT_REQUIRED', '{}',
       due_at + interval '1 day'
FROM perf_loads
CROSS JOIN LATERAL (VALUES ('PRIMARY', price), ('CREDIT', round(price / 10, 2))) AS document(purpose, amount)
WHERE delivered AND n % 16 = 1
ORDER BY n, purpose DESC;

INSERT INTO invoice_line_items (id, invoice_id, description, type, quantity, "order", tax_amount, amount_amount,
                                amount_currency)
SELECT md5('perf-line-' || invoice_purpose || load_id)::uuid, invoice.id, 'Line 1', 'FREIGHT', 1, 1, 0, subtotal_amount,
       subtotal_currency
FROM invoices AS invoice
JOIN perf_loads USING (load_id)
WHERE invoice_purpose IS NOT NULL
ORDER BY n, invoice_purpose DESC;

SET session_replication_role = origin;

INSERT INTO shipment_costs (id, load_id, trip_id, category, cost_basis, status, source_type, allocation_method, amount,
                            currency, incurred_at, created_at)
SELECT md5('perf-cost-' || category || n)::uuid, load_id, CASE WHEN has_trip THEN trip_id END,
       category, cost_basis, cost_status, 'MANUAL', 'DIRECT', round(price * share, 2), currency, due_at, due_at
FROM perf_loads
CROSS JOIN (VALUES ('FUEL', 'ACTUAL', 'APPROVED', 0.30), ('TOLL', 'ACTUAL', 'POSTED', 0.05),
                   ('MAINTENANCE', 'ACTUAL', 'APPROVED', 0.04), ('DRIVER', 'ESTIMATE', 'APPROVED', 0.20),
                   ('INSURANCE', 'ACTUAL', 'DRAFT', 0.02), ('OTHER', 'ACTUAL', 'APPROVED', 0.01))
    AS cost(category, cost_basis, cost_status, share)
WHERE delivered AND (category <> 'OTHER' OR (origin = 2 AND n % 3 = 0))
ORDER BY n, share DESC;

INSERT INTO shipment_costs (id, trip_id, category, cost_basis, status, source_type, allocation_method, amount, currency,
                            incurred_at, created_at)
SELECT md5('perf-trip-cost-' || n)::uuid, trip_id, 'TOLL', 'ACTUAL', 'APPROVED', 'MANUAL', 'DIRECT', 100, currency, due_at,
       due_at
FROM perf_loads
WHERE delivered AND has_trip AND origin = 3 AND n % 3 = 0
ORDER BY n;

INSERT INTO accessorial_charges (id, load_id, type, status, customer_amount, company_cost_amount, driver_pay_amount,
                                 currency, created_at)
SELECT md5('perf-accessorial-' || n)::uuid, load_id, 'DETENTION', 'APPROVED', 100, 50, 25, currency, due_at
FROM perf_loads
WHERE delivered AND n % 9 = 0
ORDER BY n;

DROP TABLE perf_loads;

ANALYZE;
