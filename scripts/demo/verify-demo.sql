-- Post-seed verification for the demo dataset.
-- Any failed invariant raises an exception, which aborts the psql run.
DO $$
DECLARE
    bad integer;
    expected record;
BEGIN
    -- exact row counts -----------------------------------------------------
    FOR expected IN
        SELECT * FROM (VALUES
            ('customers', 6), ('employees', 18), ('trucks', 8), ('terminals', 3),
            ('containers', 6), ('loads', 45), ('trips', 16), ('invoices', 40),
            ('payments', 28), ('documents', 25), ('notifications', 5)
        ) AS t(tbl, n)
    LOOP
        EXECUTE format('SELECT count(*) FROM %I', expected.tbl) INTO bad;
        IF bad <> expected.n THEN
            RAISE EXCEPTION 'count mismatch on %: expected %, found %', expected.tbl, expected.n, bad;
        END IF;
    END LOOP;

    SELECT count(*) INTO bad FROM invoice_line_items;
    IF bad <> 40 THEN RAISE EXCEPTION 'invoice_line_items: expected 40, found %', bad; END IF;

    -- geography: no load may start and end at the same point --------------
    SELECT count(*) INTO bad FROM loads
     WHERE origin_location_latitude = destination_location_latitude
       AND origin_location_longitude = destination_location_longitude;
    IF bad > 0 THEN RAISE EXCEPTION '% loads have identical origin and destination', bad; END IF;

    SELECT count(*) INTO bad FROM trip_stops WHERE location_latitude IS NULL OR location_longitude IS NULL;
    IF bad > 0 THEN RAISE EXCEPTION '% trip stops lack coordinates', bad; END IF;

    -- one currency only ---------------------------------------------------
    SELECT count(DISTINCT delivery_cost_currency) INTO bad FROM loads;
    IF bad <> 1 THEN RAISE EXCEPTION 'loads use % currencies', bad; END IF;
    SELECT count(*) INTO bad FROM loads WHERE delivery_cost_currency <> 'VND';
    IF bad > 0 THEN RAISE EXCEPTION '% loads are not VND', bad; END IF;
    SELECT count(*) INTO bad FROM invoices WHERE subtotal_currency <> 'VND' OR total_currency <> 'VND';
    IF bad > 0 THEN RAISE EXCEPTION '% invoices are not VND', bad; END IF;
    SELECT count(*) INTO bad FROM payments WHERE amount_currency <> 'VND';
    IF bad > 0 THEN RAISE EXCEPTION '% payments are not VND', bad; END IF;

    -- invoice arithmetic and line reconciliation --------------------------
    SELECT count(*) INTO bad FROM invoices WHERE total_amount <> subtotal_amount + tax_total_amount;
    IF bad > 0 THEN RAISE EXCEPTION '% invoices have total <> subtotal + tax', bad; END IF;
    SELECT count(*) INTO bad FROM invoices i
     WHERE i.subtotal_amount <> (SELECT coalesce(sum(amount_amount), 0) FROM invoice_line_items l WHERE l.invoice_id = i.id)
        OR i.tax_total_amount <> (SELECT coalesce(sum(tax_amount), 0) FROM invoice_line_items l WHERE l.invoice_id = i.id);
    IF bad > 0 THEN RAISE EXCEPTION '% invoices do not reconcile with their line items', bad; END IF;

    -- payment command invariants -----------------------------------------
    SELECT count(*) INTO bad FROM payments WHERE status <> 'PENDING';
    IF bad > 0 THEN RAISE EXCEPTION '% payments are not PENDING (the DB forbids other states)', bad; END IF;
    SELECT count(*) INTO bad FROM payments p
     WHERE NOT EXISTS (SELECT 1 FROM payment_command_events e
                        WHERE e.payment_id = p.id AND e.payment_version = p.version AND e.command_type = 'CREATE');
    IF bad > 0 THEN RAISE EXCEPTION '% payments lack a CREATE command event', bad; END IF;

    -- expenses ------------------------------------------------------------
    SELECT count(*) INTO bad FROM expenses WHERE lower(status) <> 'approved';
    IF bad > 0 THEN RAISE EXCEPTION '% expenses are not approved', bad; END IF;
    SELECT count(*) INTO bad FROM expenses WHERE category IS NULL;
    IF bad > 0 THEN RAISE EXCEPTION '% expenses lack a report category', bad; END IF;

    -- operational distribution -------------------------------------------
    SELECT count(*) INTO bad FROM trips WHERE status = 'PLANNED';
    IF bad <> 4 THEN RAISE EXCEPTION 'expected 4 PLANNED trips, found %', bad; END IF;
    SELECT count(*) INTO bad FROM trips WHERE status = 'ACTIVE';
    IF bad <> 6 THEN RAISE EXCEPTION 'expected 6 ACTIVE trips, found %', bad; END IF;
    SELECT count(*) INTO bad FROM trips WHERE status = 'COMPLETED';
    IF bad <> 6 THEN RAISE EXCEPTION 'expected 6 COMPLETED trips, found %', bad; END IF;
    SELECT count(*) INTO bad FROM trucks WHERE status = 'IN_USE';
    IF bad <> 6 THEN RAISE EXCEPTION 'expected 6 IN_USE trucks, found %', bad; END IF;
    SELECT count(*) INTO bad FROM trucks WHERE status = 'AVAILABLE';
    IF bad <> 2 THEN RAISE EXCEPTION 'expected 2 AVAILABLE trucks, found %', bad; END IF;

    SELECT count(*) INTO bad FROM (
        SELECT CASE
                 WHEN cancelled_at IS NOT NULL THEN 'cancelled'
                 WHEN delivered_at IS NOT NULL THEN 'delivered'
                 WHEN picked_up_at IS NOT NULL THEN 'in_transit'
                 WHEN dispatched_at IS NOT NULL THEN 'dispatched'
                 WHEN assigned_truck_id IS NOT NULL THEN 'assigned'
                 ELSE 'open' END AS s
          FROM loads) x WHERE s = 'delivered';
    IF bad <> 32 THEN RAISE EXCEPTION 'expected 32 delivered loads, found %', bad; END IF;

    -- stops -----------------------------------------------------------------
    SELECT count(*) INTO bad FROM (
        SELECT trip_id, count(*) n FROM trip_stops GROUP BY trip_id
    ) x WHERE n < 2 OR n > 4;
    IF bad > 0 THEN RAISE EXCEPTION '% trips do not have 2-4 stops', bad; END IF;
    SELECT count(*) INTO bad FROM (
        SELECT trip_id, "order" FROM trip_stops GROUP BY trip_id, "order" HAVING count(*) > 1
    ) x;
    IF bad > 0 THEN RAISE EXCEPTION '% trips have duplicate stop order', bad; END IF;

    -- a load has its trip's truck, and none without a trip --------------------
    SELECT count(*) INTO bad FROM loads l
      LEFT JOIN (SELECT DISTINCT s.load_id, t.truck_id FROM trip_stops s JOIN trips t ON t.id = s.trip_id
                  WHERE t.status IN ('PLANNED', 'ACTIVE')) x ON x.load_id = l.id
     WHERE l.status IN ('OPEN', 'ASSIGNED', 'DISPATCHED', 'IN_TRANSIT')
       AND l.assigned_truck_id IS DISTINCT FROM x.truck_id;
    IF bad > 0 THEN RAISE EXCEPTION '% loads do not have the truck of their trip', bad; END IF;

    -- orphan checks ---------------------------------------------------------
    SELECT count(*) INTO bad FROM loads l WHERE NOT EXISTS (SELECT 1 FROM customers c WHERE c.id = l.customer_id);
    IF bad > 0 THEN RAISE EXCEPTION '% loads reference a missing customer', bad; END IF;
    SELECT count(*) INTO bad FROM invoices i WHERE NOT EXISTS (SELECT 1 FROM loads l WHERE l.id = i.load_id);
    IF bad > 0 THEN RAISE EXCEPTION '% invoices reference a missing load', bad; END IF;
    SELECT count(*) INTO bad FROM payments p WHERE NOT EXISTS (SELECT 1 FROM invoices i WHERE i.id = p.invoice_id);
    IF bad > 0 THEN RAISE EXCEPTION '% payments reference a missing invoice', bad; END IF;
    SELECT count(*) INTO bad FROM trip_stops s WHERE NOT EXISTS (SELECT 1 FROM trips t WHERE t.id = s.trip_id);
    IF bad > 0 THEN RAISE EXCEPTION '% stops reference a missing trip', bad; END IF;

    RAISE NOTICE 'demo seed invariants OK';
END $$;

-- Informational summary -----------------------------------------------------
SELECT 'loads by derived status' AS metric, s AS bucket, count(*) AS n
  FROM (SELECT CASE
                 WHEN cancelled_at IS NOT NULL THEN 'cancelled'
                 WHEN delivered_at IS NOT NULL THEN 'delivered'
                 WHEN picked_up_at IS NOT NULL THEN 'in_transit'
                 WHEN dispatched_at IS NOT NULL THEN 'dispatched'
                 WHEN assigned_truck_id IS NOT NULL THEN 'assigned'
                 ELSE 'open' END AS s
          FROM loads) x
 GROUP BY s ORDER BY s;
