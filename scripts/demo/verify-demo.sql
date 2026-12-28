-- Prove that the demo dataset is complete and makes sense to a Vietnamese trucking professional.
--
-- Every check raises an exception when it fails; the text names the check and a few bad rows.
-- The numbers 1 to 8 are the sections of docs/demo/demo-dataset.md. What SQL cannot see
-- (road distances, toll tables, the file itself) is checked by scripts/demo/check_demo_seed.py.
-- Nothing is changed: helpers live in the session and the transaction is rolled back.
\set ON_ERROR_STOP on
BEGIN;
SET LOCAL client_min_messages = notice;
SET LOCAL TimeZone = 'Asia/Ho_Chi_Minh';

-- ---------------------------------------------------------------- helpers
CREATE FUNCTION pg_temp.none(item text, what text, query text) RETURNS void LANGUAGE plpgsql AS $$
DECLARE bad bigint; examples text;
BEGIN
  -- query returns one text column: a description of each offending row
  EXECUTE format('SELECT count(*), string_agg(x, ''; '') FILTER (WHERE n <= 3) FROM (SELECT q.x, row_number() OVER () n FROM (%s) q(x)) r', query)
    INTO bad, examples;
  IF bad > 0 THEN
    RAISE EXCEPTION 'KHÔNG ĐẠT mục % - %: % dòng sai. Ví dụ: %', item, what, bad, examples;
  END IF;
  RAISE NOTICE 'đạt % - %', item, what;
END $$;

CREATE FUNCTION pg_temp.within(item text, what text, value numeric, low numeric, high numeric) RETURNS void LANGUAGE plpgsql AS $$
BEGIN
  IF value IS NULL OR value < low OR value > high THEN
    RAISE EXCEPTION 'KHÔNG ĐẠT mục % - %: % nằm ngoài khoảng % đến %', item, what, round(value, 2), low, high;
  END IF;
  RAISE NOTICE 'đạt % - %: % (khoảng % đến %)', item, what, round(value, 2), low, high;
END $$;

CREATE FUNCTION pg_temp.km(lat1 float8, lon1 float8, lat2 float8, lon2 float8) RETURNS float8 LANGUAGE sql IMMUTABLE STRICT AS $$
  SELECT 12742 * asin(sqrt(least(1, sin(radians(lat2 - lat1) / 2) ^ 2
    + cos(radians(lat1)) * cos(radians(lat2)) * sin(radians(lon2 - lon1) / 2) ^ 2)))
$$;

CREATE FUNCTION pg_temp.vn_number(value text) RETURNS numeric LANGUAGE sql IMMUTABLE AS $$ SELECT replace(value, '.', '')::numeric $$;

-- ---------------------------------------------------------------- the dataset under test
CREATE TEMP VIEW d_loads AS SELECT * FROM loads WHERE created_by = 'demo-seed-v2';
CREATE TEMP VIEW d_trips AS SELECT * FROM trips WHERE created_by = 'demo-seed-v2';
CREATE TEMP VIEW d_customers AS SELECT * FROM customers WHERE created_by = 'demo-seed-v2';
CREATE TEMP VIEW d_drivers AS SELECT * FROM employees WHERE created_by = 'demo-seed-v2' AND employee_type = 'DRIVER';
CREATE TEMP VIEW d_invoices AS SELECT * FROM invoices WHERE created_by = 'demo-seed-v2';
CREATE TEMP VIEW d_expenses AS SELECT * FROM expenses WHERE created_by = 'demo-seed-v2';
CREATE TEMP VIEW d_trucks AS SELECT * FROM trucks WHERE id IN (SELECT truck_id FROM d_trips);
-- "Today" of the dataset: the newest order is only hours old.
CREATE TEMP TABLE d_now ON COMMIT DROP AS SELECT date_trunc('day', max(created_at)) + interval '17 hours' AS at FROM d_loads;

CREATE TEMP TABLE d_stops ON COMMIT DROP AS
SELECT s.*, t.number AS trip_no, t.status AS trip_status, t.truck_id, t.dispatched_at,
       lag(s.departed_at) OVER w AS left_previous,
       lag(s.location_latitude) OVER w AS previous_latitude, lag(s.location_longitude) OVER w AS previous_longitude,
       row_number() OVER w = 1 AS is_first, row_number() OVER (PARTITION BY s.trip_id ORDER BY s."order" DESC) = 1 AS is_last
FROM trip_stops s JOIN d_trips t ON t.id = s.trip_id
WINDOW w AS (PARTITION BY s.trip_id ORDER BY s."order");

-- Every stretch at the wheel: into each stop, and home after the last one.
CREATE TEMP TABLE d_legs ON COMMIT DROP AS
SELECT trip_id, trip_no, truck_id, "order" AS leg, coalesce(left_previous, dispatched_at) AS leaves, arrived_at AS arrives,
       pg_temp.km(previous_latitude, previous_longitude, location_latitude, location_longitude) AS straight_km
FROM d_stops WHERE arrived_at IS NOT NULL
UNION ALL
SELECT s.trip_id, s.trip_no, s.truck_id, s."order" + 1, s.departed_at, t.completed_at, NULL
FROM d_stops s JOIN d_trips t ON t.id = s.trip_id WHERE s.is_last AND t.completed_at IS NOT NULL;

CREATE TEMP TABLE d_crew ON COMMIT DROP AS
SELECT trip_id, count(*) AS drivers FROM trip_driver_assignments GROUP BY trip_id;

-- Dealer figures of each model (sources in the document) and the fuel norm used by the fleet.
CREATE TEMP TABLE r_model (model text, kind text, payload int, gross int, length_mm int, width_mm int, height_mm int,
                           loaded numeric, empty numeric) ON COMMIT DROP;
INSERT INTO r_model VALUES
  ('FVM34WE4 thùng mui bạt', 'BOX_TRUCK', 15100, 24000, 9300, 2350, 2150, 27, 20),
  ('FVM34WE4 thùng kín', 'BOX_TRUCK', 13650, 24000, 9100, 2320, 2310, 27, 20),
  ('New Mighty N250SL thùng kín', 'BOX_TRUCK', 2300, 4995, 4320, 1790, 1680, 10.5, 9),
  ('FG8JT7A thùng đông lạnh', 'REEFER', 7700, 16000, 8550, 2320, 2320, 18, 14),
  ('NQR75ME4 thùng đông lạnh', 'REEFER', 5350, 9500, 5570, 2050, 2020, 14, 11),
  ('FL8JW7A thùng lửng', 'FLATBED', 15050, 24000, 9450, 2350, 620, 27, 20),
  ('Max 460 kéo mooc sàn 40 feet', 'FLATBED', 30800, 47300, 12396, 2495, NULL, 34, 25),
  ('Max 460 kéo mooc xương 40 feet', 'SEMI_TRUCK', 28000, 47300, 12231, 2480, NULL, 34, 25);

-- What the inspection certificate of each truck says.
CREATE TEMP TABLE d_papers ON COMMIT DROP AS
SELECT t.id AS truck_id, t.number, t.model, t.type, t.vehicle_capacity, d.description, d.expiry_date,
       pg_temp.vn_number(substring(d.description FROM 'toàn bộ(?: đoàn xe)? ([0-9.]+) kg')) AS gross,
       pg_temp.vn_number(substring(d.description FROM 'tải trọng ([0-9.]+) kg')) AS payload,
       (SELECT array_agg(pg_temp.vn_number(m[1])) FROM regexp_matches(substring(d.description FROM 'kích thước.*'), '([0-9]+(?:[.][0-9]+)*)(?= [×m])', 'g') m) AS size_mm
FROM d_trucks t LEFT JOIN documents d ON d.truck_id = t.id AND d.type = 'inspection' AND d.created_by = 'demo-seed-v2';

-- Ceiling price of diesel 0.05S, in dong per litre, from the hour each decision took effect.
CREATE TEMP TABLE r_diesel (since timestamp, price int) ON COMMIT DROP;
INSERT INTO r_diesel VALUES
  ('2026-05-07 15:00', 27494), ('2026-07-01 00:00', 21866), ('2026-07-02 15:00', 21176), ('2026-07-09 15:00', 21745),
  ('2026-07-16 15:00', 23329), ('2026-07-23 15:00', 25768), ('2026-07-30 15:00', 27624), ('2026-08-06 15:00', 27544),
  ('2026-08-13 15:00', 27233), ('2026-08-20 15:00', 28543), ('2026-08-27 15:00', 28084), ('2026-09-03 15:00', 27743),
  ('2026-09-10 15:00', 28485), ('2026-09-17 15:00', 29945), ('2026-09-24 15:00', 30497), ('2026-10-01 15:00', 29717),
  ('2026-10-08 15:00', 29128), ('2026-10-15 15:00', 29106), ('2026-10-22 15:00', 29550), ('2026-10-29 15:00', 30246),
  ('2026-11-05 15:00', 28696), ('2026-11-12 15:00', 26822), ('2026-11-19 15:00', 26340), ('2026-11-26 15:00', 24960),
  ('2026-12-03 15:00', 24787), ('2026-12-10 15:00', 23805), ('2026-12-17 15:00', 22188), ('2026-12-24 15:00', 22357);

CREATE TEMP TABLE r_holiday (day date) ON COMMIT DROP;
INSERT INTO r_holiday VALUES ('2026-09-01'), ('2026-09-02'), ('2026-11-24'), ('2027-01-01'), ('2027-02-05'), ('2027-02-06'),
  ('2027-02-07'), ('2027-02-08'), ('2027-02-09'), ('2027-04-16'), ('2027-04-30'), ('2027-05-01'), ('2027-09-02'), ('2027-11-24');

-- Rough outline of the provinces in use after 1 July 2025.
CREATE TEMP TABLE r_province (name text, south numeric, north numeric, west numeric, east numeric) ON COMMIT DROP;
INSERT INTO r_province VALUES
  ('Hồ Chí Minh', 10.30, 11.55, 106.30, 107.60), ('Đồng Nai', 10.50, 12.30, 106.35, 107.65), ('Tây Ninh', 10.40, 11.80, 105.60, 106.80),
  ('Đồng Tháp', 10.05, 10.95, 105.20, 106.85), ('Vĩnh Long', 9.50, 10.35, 105.70, 106.80), ('Cần Thơ', 9.25, 10.35, 105.20, 106.30),
  ('Khánh Hòa', 11.30, 12.90, 108.60, 109.50), ('Lâm Đồng', 10.50, 12.80, 107.20, 109.10), ('Đắk Lắk', 12.15, 13.70, 107.45, 109.50),
  ('Gia Lai', 13.10, 14.75, 107.40, 109.40), ('Quảng Ngãi', 13.90, 15.45, 107.30, 109.20), ('Đà Nẵng', 14.95, 16.25, 107.20, 108.75),
  ('Huế', 15.98, 16.80, 107.00, 108.25), ('Quảng Trị', 16.30, 18.10, 105.60, 107.45), ('Hà Tĩnh', 17.90, 18.80, 105.10, 106.55),
  ('Nghệ An', 18.55, 20.00, 103.85, 105.85), ('Thanh Hóa', 19.25, 20.70, 104.35, 106.10), ('Ninh Bình', 19.85, 20.75, 105.50, 106.60),
  ('Hưng Yên', 20.20, 21.05, 105.85, 106.65), ('Hải Phòng', 20.55, 21.25, 106.10, 107.15), ('Bắc Ninh', 20.95, 21.65, 105.85, 107.05),
  ('Hà Nội', 20.55, 21.40, 105.28, 106.05);

CREATE TEMP TABLE d_places ON COMMIT DROP AS
SELECT DISTINCT line1, ward, province, latitude, longitude, kind FROM (
  SELECT origin_address_line1 line1, origin_address_line2 ward, origin_address_state province, origin_location_latitude latitude, origin_location_longitude longitude, 'kho hoặc cảng' kind FROM d_loads
  UNION ALL SELECT destination_address_line1, destination_address_line2, destination_address_state, destination_location_latitude, destination_location_longitude, 'kho hoặc cảng' FROM d_loads
  UNION ALL SELECT address_line1, address_line2, address_state, location_latitude, location_longitude, 'trạm nghỉ' FROM d_stops WHERE type = 'BREAK'
) p;

-- ================================================================ 1. scale
SELECT pg_temp.none('1', 'không còn dòng của bộ dữ liệu cũ (nếu còn: chạy lại với DEMO_SEED_REBUILD=YES)',
  $q$ SELECT name FROM customers WHERE created_by = 'demo-seed-v1' UNION ALL SELECT name FROM loads WHERE created_by = 'demo-seed-v1' $q$);
SELECT pg_temp.within('1', 'số khách hàng', (SELECT count(*) FROM d_customers), 12, 12);
SELECT pg_temp.within('1', 'số xe', (SELECT count(*) FROM d_trucks), 12, 12);
SELECT pg_temp.within('1', 'số tài xế có chạy chuyến', (SELECT count(*) FROM d_drivers d WHERE EXISTS (SELECT 1 FROM trip_driver_assignments a WHERE a.driver_id = d.id)), 16, 16);
SELECT pg_temp.within('1', 'số đơn', (SELECT count(*) FROM d_loads), 250, 350);
SELECT pg_temp.within('1', 'số ngày từ lần lấy hàng đầu tới mốc thời gian', (SELECT extract(epoch FROM (SELECT at FROM d_now) - min(picked_up_at)) / 86400 FROM d_loads)::numeric, 170, 184);
SELECT pg_temp.within('1', 'khách lớn nhất, % doanh thu', (SELECT 100 * max(s) / sum(s) FROM (SELECT sum(delivery_cost_amount) s FROM d_loads WHERE delivered_at IS NOT NULL GROUP BY customer_id) x), 25, 40);
SELECT pg_temp.none('1', 'khách nào cũng có đơn đã giao',
  $q$ SELECT name FROM d_customers c WHERE NOT EXISTS (SELECT 1 FROM d_loads l WHERE l.customer_id = c.id AND l.delivered_at IS NOT NULL) $q$);

-- ================================================================ 2. geography
SELECT pg_temp.none('2', 'tỉnh, thành theo đơn vị hành chính sau 01/7/2025',
  $q$ SELECT DISTINCT province FROM (SELECT province FROM d_places UNION ALL SELECT address_state FROM d_customers UNION ALL SELECT address_state FROM employees WHERE created_by = 'demo-seed-v2'
      UNION ALL SELECT current_address_state FROM d_trucks UNION ALL SELECT hometown FROM driver_profiles WHERE created_by = 'demo-seed-v2') p WHERE province NOT IN (SELECT name FROM r_province) $q$);
SELECT pg_temp.none('2', 'địa chỉ hai cấp: có phường hoặc xã, không còn quận, huyện, thị xã',
  $q$ SELECT line1 || ', ' || coalesce(ward, '(trống)') FROM d_places WHERE ward !~ '^(Phường|Xã|Đặc khu) ' OR ward IS NULL OR line1 || ' ' || ward ~* '(quận|huyện|thị xã|thị trấn) ' $q$);
SELECT pg_temp.none('2', 'tọa độ nằm trong đúng tỉnh',
  $q$ SELECT p.line1 || ' (' || p.province || ')' FROM d_places p JOIN r_province r ON r.name = p.province WHERE p.latitude NOT BETWEEN r.south AND r.north OR p.longitude NOT BETWEEN r.west AND r.east $q$);
SELECT pg_temp.none('2', 'mỗi kho, cảng, trạm nghỉ có một tọa độ riêng',
  $q$ SELECT line1 FROM d_places GROUP BY line1 HAVING count(DISTINCT (latitude, longitude)) > 1
      UNION ALL SELECT string_agg(DISTINCT line1, ' = ') FROM d_places GROUP BY latitude, longitude HAVING count(DISTINCT line1) > 1 $q$);
SELECT pg_temp.none('2', 'không dùng tọa độ trung tâm thành phố',
  $q$ SELECT p.line1 FROM d_places p JOIN (VALUES (10.7769, 106.7009), (10.7626, 106.6602), (21.0278, 105.8342), (16.0544, 108.2022), (20.8449, 106.6881), (10.0452, 105.7469),
      (16.4637, 107.5909), (11.0, 106.65), (12.2388, 109.1967), (13.7820, 109.2194), (10.9574, 106.8427), (10.2538, 105.9722), (10.3600, 106.3600), (21.1861, 106.0763), (20.6464, 106.0511)) c(lat, lon)
      ON pg_temp.km(p.latitude, p.longitude, c.lat, c.lon) < 1 $q$);
SELECT pg_temp.none('2', 'điểm dừng lấy, giao trùng địa chỉ và tọa độ của đơn',
  $q$ SELECT 'chuyến ' || s.trip_no || ' điểm ' || s."order" FROM d_stops s JOIN d_loads l ON l.id = s.load_id
      WHERE (s.type = 'PICKUP' AND (s.location_latitude, s.location_longitude, s.address_line1) IS DISTINCT FROM (l.origin_location_latitude, l.origin_location_longitude, l.origin_address_line1))
         OR (s.type = 'DELIVERY' AND (s.location_latitude, s.location_longitude, s.address_line1) IS DISTINCT FROM (l.destination_location_latitude, l.destination_location_longitude, l.destination_address_line1)) $q$);
SELECT pg_temp.none('2', 'quãng đường của đơn hợp với khoảng cách đường chim bay',
  $q$ SELECT 'đơn ' || number || ': ' || distance || ' dặm' FROM (SELECT number, distance, distance * 1.609344 / greatest(1, pg_temp.km(origin_location_latitude, origin_location_longitude, destination_location_latitude, destination_location_longitude)) ratio FROM d_loads) x WHERE ratio NOT BETWEEN 1.0 AND 1.95 $q$);

-- ================================================================ 3. trucks and drivers
SELECT pg_temp.none('3', 'tải trọng, khối lượng toàn bộ và kích thước đúng theo model',
  $q$ SELECT p.number || ' ' || p.model FROM d_papers p LEFT JOIN r_model m ON m.model = p.model
      WHERE m.model IS NULL OR p.description IS NULL OR p.type <> m.kind OR p.vehicle_capacity <> m.payload OR p.payload IS DISTINCT FROM m.payload OR p.gross IS DISTINCT FROM m.gross
         OR p.size_mm IS DISTINCT FROM array_remove(ARRAY[m.length_mm, m.width_mm, m.height_mm]::numeric[], NULL) $q$);
SELECT pg_temp.none('3', 'xe chạy đều còn hạn kiểm định', $q$ SELECT number || ' hết hạn ' || expiry_date FROM d_papers WHERE expiry_date IS NULL OR expiry_date < (SELECT at FROM d_now)::date $q$);
SELECT pg_temp.none('3', 'hàng lạnh đi xe lạnh, thép đi xe sàn, container đi đầu kéo',
  $q$ SELECT 'đơn ' || l.number || ' ' || l.name || ' đi xe ' || t.type FROM d_loads l JOIN d_customers c ON c.id = l.customer_id JOIN d_trucks t ON t.id = l.assigned_truck_id
      WHERE ((l.type = 'REEFER' OR c.code IN ('DONGKHUE', 'HAIKHUE')) <> (t.type = 'REEFER')) OR ((c.code = 'HUNGTRACH') <> (t.type = 'FLATBED')) OR ((l.container_id IS NOT NULL) <> (t.type = 'SEMI_TRUCK')) $q$);
SELECT pg_temp.none('3', 'hạng bằng lái hợp với xe được giao',
  $q$ SELECT DISTINCT e.last_name || ' bằng ' || g.license_class || ' lái ' || p.model FROM trip_driver_assignments a JOIN d_trips t ON t.id = a.trip_id JOIN d_papers p ON p.truck_id = t.truck_id
      JOIN d_drivers e ON e.id = a.driver_id LEFT JOIN driver_licenses g ON g.employee_id = e.id
      WHERE g.id IS NULL OR NOT CASE WHEN p.model LIKE '%kéo mooc%' THEN g.license_class = CASE WHEN g.issued_date >= '2025-01-01' THEN 'CE' ELSE 'FC' END
                                     WHEN p.gross > 7500 THEN g.license_class IN ('C', 'CE', 'FC')
                                     ELSE g.license_class IN ('C1', 'C', 'CE', 'FC') END $q$);
SELECT pg_temp.none('3', 'thời hạn bằng đúng luật (C1 10 năm; C, CE, FC 5 năm)',
  $q$ SELECT license_number || ' ' || license_class FROM driver_licenses WHERE created_by = 'demo-seed-v2'
      AND expires_at::date <> (issued_date::date + make_interval(years => CASE license_class WHEN 'C1' THEN 10 ELSE 5 END))::date $q$);
SELECT pg_temp.none('3', 'ngày cấp và ngày hết hạn bằng không trùng nhau giữa các tài xế',
  $q$ SELECT issued_date::date::text FROM driver_licenses WHERE created_by = 'demo-seed-v2' GROUP BY 1 HAVING count(*) > 1
      UNION ALL SELECT expires_at::date::text FROM driver_licenses WHERE created_by = 'demo-seed-v2' GROUP BY 1 HAVING count(*) > 1 $q$);
SELECT pg_temp.none('3', 'bằng còn hạn suốt các chuyến đã chạy, tài xế đủ tuổi khi được cấp',
  $q$ SELECT e.last_name || ' chuyến ' || t.number FROM trip_driver_assignments a JOIN d_trips t ON t.id = a.trip_id JOIN d_drivers e ON e.id = a.driver_id
      JOIN driver_licenses g ON g.employee_id = e.id JOIN driver_profiles p ON p.employee_id = e.id
      WHERE a.effective_from < g.issued_date OR coalesce(a.effective_to, (SELECT at FROM d_now)) > g.expires_at OR a.effective_from < e.joined_date
         OR g.issued_date < p.date_of_birth + make_interval(years => CASE WHEN g.license_class IN ('CE', 'FC') THEN 24 ELSE 21 END) $q$);

-- ================================================================ 4. operations
SELECT pg_temp.none('4', 'mọi đơn đã giao có chuyến, điểm lấy, điểm giao, xe và tài xế',
  $q$ SELECT 'đơn ' || l.number FROM d_loads l WHERE l.delivered_at IS NOT NULL AND (l.assigned_truck_id IS NULL OR NOT EXISTS (
        SELECT 1 FROM d_stops p JOIN d_stops d ON d.trip_id = p.trip_id AND d.load_id = l.id AND d.type = 'DELIVERY' AND d."order" > p."order"
        JOIN d_crew c ON c.trip_id = p.trip_id WHERE p.load_id = l.id AND p.type = 'PICKUP' AND p.truck_id = l.assigned_truck_id
        AND p.service_completed_at = l.picked_up_at AND d.service_completed_at = l.delivered_at)) $q$);
SELECT pg_temp.none('4', 'trạng thái đơn khớp với chuyến và hóa đơn',
  $q$ SELECT 'đơn ' || l.number || ' ' || l.status FROM d_loads l
      LEFT JOIN LATERAL (SELECT t.status, t.truck_id FROM d_stops s JOIN d_trips t ON t.id = s.trip_id WHERE s.load_id = l.id LIMIT 1) t ON true
      WHERE NOT CASE WHEN l.status IN ('OPEN', 'CANCELLED') THEN t.status IS NULL AND l.assigned_truck_id IS NULL
                     WHEN l.status = 'ASSIGNED' THEN t.status = 'PLANNED' AND l.dispatched_at IS NULL
                     WHEN l.status IN ('DISPATCHED', 'PICKED_UP', 'IN_TRANSIT') THEN t.status = 'ACTIVE' AND l.delivered_at IS NULL
                     WHEN l.status = 'DELIVERED' THEN l.delivered_at IS NOT NULL AND NOT EXISTS (SELECT 1 FROM d_invoices i WHERE i.load_id = l.id AND i.status IN ('SENT', 'ISSUED'))
                     WHEN l.status = 'COMPLETED' THEN l.delivered_at IS NOT NULL AND EXISTS (SELECT 1 FROM d_invoices i WHERE i.load_id = l.id AND i.status IN ('SENT', 'ISSUED'))
                     ELSE false END $q$);
SELECT pg_temp.none('4', 'một xe không ở hai chuyến cùng lúc',
  $q$ SELECT k.number || ': chuyến ' || a.number || ' và ' || b.number FROM d_trips a JOIN d_trips b ON b.truck_id = a.truck_id AND b.number > a.number JOIN trucks k ON k.id = a.truck_id
      WHERE a.dispatched_at IS NOT NULL AND b.dispatched_at IS NOT NULL AND tstzrange(a.dispatched_at, a.completed_at) && tstzrange(b.dispatched_at, b.completed_at) $q$);
SELECT pg_temp.none('4', 'một tài xế không ở hai chuyến cùng lúc',
  $q$ SELECT e.last_name || ': chuyến ' || s.number || ' và ' || t.number FROM trip_driver_assignments a JOIN trip_driver_assignments b ON b.driver_id = a.driver_id AND b.id > a.id
      JOIN d_trips s ON s.id = a.trip_id JOIN d_trips t ON t.id = b.trip_id JOIN d_drivers e ON e.id = a.driver_id
      WHERE tstzrange(a.effective_from, a.effective_to) && tstzrange(b.effective_from, b.effective_to) $q$);
SELECT pg_temp.none('4', 'thời gian của chuyến đi đúng thứ tự và không vượt mốc',
  $q$ SELECT 'chuyến ' || trip_no || ' điểm ' || "order" FROM d_stops
      WHERE arrived_at < coalesce(left_previous, dispatched_at) OR service_started_at < arrived_at OR service_completed_at < service_started_at OR departed_at < service_completed_at
         OR greatest(arrived_at, service_started_at, service_completed_at, departed_at) > (SELECT at FROM d_now)
         OR (trip_status = 'COMPLETED' AND (departed_at IS NULL OR status <> 'DEPARTED'))
      UNION ALL SELECT 'đơn ' || number FROM d_loads WHERE created_at > least(dispatched_at, requested_pickup_date) OR requested_delivery_date <= requested_pickup_date OR picked_up_at >= delivered_at
      UNION ALL SELECT 'chuyến ' || number FROM d_trips WHERE created_at > dispatched_at OR completed_at <= dispatched_at $q$);
SELECT pg_temp.none('4', 'hẹn giao vào giờ kho làm việc (cảng và chợ đầu mối nhận hàng cả ngày đêm)',
  $q$ SELECT 'đơn ' || number || ' hẹn ' || requested_delivery_date::time FROM d_loads WHERE destination_address_line1 !~ '(^| )(Cảng|Chợ đầu mối|Bến container|Bãi hàng) ' AND requested_delivery_date::time NOT BETWEEN '07:00' AND '21:30' $q$);
SELECT pg_temp.none('4', 'kho chỉ dỡ và lên hàng từ 6 giờ tới 20 giờ, trừ xe đã xếp hàng chờ vì sự cố',
  $q$ SELECT 'chuyến ' || trip_no || ' lúc ' || service_started_at::time FROM d_stops WHERE type <> 'BREAK' AND address_line1 !~ '(^| )(Cảng|Chợ đầu mối|Bến container|Bãi hàng) ' AND service_started_at::time NOT BETWEEN '06:00' AND '20:00'
        AND NOT EXISTS (SELECT 1 FROM load_exceptions x WHERE x.load_id = d_stops.load_id) $q$);
SELECT pg_temp.none('4', 'điểm đầu chuyến sau gần điểm cuối chuyến trước và đủ giờ để tới',
  $q$ WITH ends AS (SELECT t.truck_id, t.number, t.dispatched_at, t.completed_at, l.location_latitude lat, l.location_longitude lon, l.departed_at,
          f.location_latitude first_lat, f.location_longitude first_lon, f.arrived_at first_at
        FROM d_trips t JOIN d_stops l ON l.trip_id = t.id AND l.is_last JOIN LATERAL (SELECT * FROM d_stops s WHERE s.trip_id = t.id AND s.type = 'PICKUP' ORDER BY s."order" LIMIT 1) f ON true),
      pairs AS (SELECT e.*, lead(number) OVER w next_no, lead(first_lat) OVER w next_lat, lead(first_lon) OVER w next_lon, lead(first_at) OVER w next_at
        FROM ends e WHERE dispatched_at IS NOT NULL WINDOW w AS (PARTITION BY truck_id ORDER BY dispatched_at))
      SELECT 'chuyến ' || number || ' rồi ' || next_no FROM pairs WHERE next_no IS NOT NULL
        AND (pg_temp.km(lat, lon, next_lat, next_lon) > 180 OR extract(epoch FROM next_at - departed_at) / 3600 < pg_temp.km(lat, lon, next_lat, next_lon) / 60) $q$);
SELECT pg_temp.none('4', 'không chặng lái nào quá 4 giờ',
  $q$ SELECT 'chuyến ' || trip_no || ' chặng ' || leg || ': ' || (arrives - leaves) FROM d_legs WHERE arrives - leaves > interval '4 hours' $q$);
SELECT pg_temp.none('4', 'mỗi điểm nghỉ dừng ít nhất 15 phút',
  $q$ SELECT 'chuyến ' || trip_no || ' điểm ' || "order" FROM d_stops WHERE type = 'BREAK' AND departed_at - arrived_at < interval '15 minutes' $q$);
SELECT pg_temp.none('4', 'mỗi tài xế lái không quá 10 giờ một ngày và 48 giờ một tuần',
  $q$ WITH days AS (SELECT l.truck_id, c.drivers, d::date AS day, sum(extract(epoch FROM least(l.arrives, d + interval '1 day') - greatest(l.leaves, d))) / 3600 AS hours
        FROM d_legs l JOIN d_crew c ON c.trip_id = l.trip_id CROSS JOIN LATERAL generate_series(date_trunc('day', l.leaves), l.arrives, interval '1 day') d GROUP BY 1, 2, 3)
      SELECT 'ngày ' || day || ': ' || round(hours / drivers, 1) || ' giờ' FROM days WHERE hours / drivers > 10
      UNION ALL SELECT 'tuần ' || date_trunc('week', day)::date || ': ' || round(sum(hours / drivers), 1) || ' giờ' FROM days GROUP BY truck_id, date_trunc('week', day) HAVING sum(hours / drivers) > 48 $q$);
SELECT pg_temp.none('4', 'tốc độ trung bình của chuyến từ 35 đến 60 km/h',
  $q$ SELECT 'chuyến ' || t.number || ': ' || round((t.actual_distance_miles * 1.609344 / l.hours)::numeric, 1) || ' km/h' FROM d_trips t
      JOIN (SELECT trip_id, sum(extract(epoch FROM arrives - leaves)) / 3600 hours FROM d_legs GROUP BY trip_id) l ON l.trip_id = t.id
      WHERE t.status = 'COMPLETED' AND t.actual_distance_miles * 1.609344 / l.hours NOT BETWEEN 35 AND 60 $q$);
SELECT pg_temp.none('4', 'không chặng nào nhanh hơn 60 km/h theo đường chim bay',
  $q$ SELECT 'chuyến ' || trip_no || ' chặng ' || leg FROM d_legs WHERE straight_km > 3 AND straight_km > 60 * extract(epoch FROM arrives - leaves) / 3600 $q$);
SELECT pg_temp.none('4', 'km có hàng cộng km rỗng bằng km thực tế, sát km kế hoạch',
  $q$ SELECT 'chuyến ' || number FROM d_trips WHERE status = 'COMPLETED' AND (abs(loaded_miles + empty_miles - actual_distance_miles) > 0.01 * actual_distance_miles
        OR abs(actual_distance_miles / planned_distance_miles - 1) > 0.02) $q$);
CREATE TEMP TABLE d_shape ON COMMIT DROP AS
SELECT trip_id, count(DISTINCT load_id) AS loads, min("order") FILTER (WHERE type = 'DELIVERY') AS first_delivery, max("order") FILTER (WHERE type = 'PICKUP') AS last_pickup FROM d_stops GROUP BY trip_id;
SELECT pg_temp.within('4', 'số chuyến hai chiều', (SELECT count(*) FROM d_shape WHERE loads > 1 AND last_pickup > first_delivery), 20, 200);
SELECT pg_temp.within('4', 'số chuyến ghép đơn', (SELECT count(*) FROM d_shape WHERE loads > 1 AND last_pickup < first_delivery), 8, 100);
SELECT pg_temp.within('4', 'số chuyến chạy rỗng từ 40% quãng đường', (SELECT count(*) FROM d_trips WHERE empty_miles >= 0.4 * actual_distance_miles), 10, 150);
SELECT pg_temp.within('4', 'số chuyến đang chạy tại mốc thời gian', (SELECT count(*) FROM d_trips WHERE status = 'ACTIVE'), 2, 12);
SELECT pg_temp.within('4', 'giao trễ, %', (SELECT 100.0 * count(*) FILTER (WHERE delivered_at > requested_delivery_date) / count(*) FROM d_loads WHERE delivered_at IS NOT NULL), 5, 10);
SELECT pg_temp.none('4', 'mỗi đơn giao trễ có sự cố kèm lý do và cách xử lý',
  $q$ SELECT 'đơn ' || number FROM d_loads l WHERE delivered_at > requested_delivery_date AND NOT EXISTS (SELECT 1 FROM load_exceptions x WHERE x.load_id = l.id AND length(x.reason) > 15
        AND length(x.resolution) > 10 AND x.occurred_at < l.delivered_at AND x.resolved_at IS NOT NULL) $q$);
SELECT pg_temp.within('4', 'số loại sự cố khác nhau', (SELECT count(DISTINCT type) FROM load_exceptions WHERE created_by = 'demo-seed-v2'), 3, 10);
SELECT pg_temp.within('4', 'số đơn hủy', (SELECT count(*) FROM d_loads WHERE status = 'CANCELLED' AND cancelled_at IS NOT NULL AND length(notes) > 15), 3, 25);
SELECT pg_temp.none('4', 'đơn hủy nào cũng có giờ hủy và lý do', $q$ SELECT 'đơn ' || number FROM d_loads WHERE status = 'CANCELLED' AND (cancelled_at IS NULL OR cancelled_at < created_at OR coalesce(length(notes), 0) < 15) $q$);

-- ================================================================ 5. cargo
SELECT pg_temp.none('5', 'đơn nào cũng có mặt hàng cụ thể: tên, mã, số lượng, đơn vị',
  $q$ SELECT 'đơn ' || l.number FROM d_loads l LEFT JOIN load_items i ON i.load_id = l.id WHERE i.id IS NULL OR length(i.description) < 12 OR i.sku IS NULL OR i.quantity < 1 $q$);
SELECT pg_temp.none('5', 'tổng khối lượng và thể tích mặt hàng khớp với đơn',
  $q$ SELECT 'đơn ' || l.number FROM d_loads l JOIN load_items i ON i.load_id = l.id GROUP BY l.id, l.number, l.weight_lbs, l.volume_cuft
      HAVING abs(sum(i.weight_lbs) - l.weight_lbs) > 0.5 OR abs(sum(i.volume_cuft) - l.volume_cuft) > 0.5 $q$);
SELECT pg_temp.none('5', 'mỗi mã hàng có một khối lượng đơn vị',
  $q$ SELECT i.sku FROM load_items i JOIN d_loads l ON l.id = i.load_id GROUP BY i.sku HAVING max(i.weight_lbs / i.quantity) > 1.01 * min(i.weight_lbs / i.quantity) OR count(DISTINCT i.description) > 1 $q$);
-- Cargo on board after each stop: picked up minus delivered.
CREATE TEMP TABLE d_board ON COMMIT DROP AS
SELECT s.trip_no, s."order", s.truck_id, sum(CASE s.type WHEN 'PICKUP' THEN l.weight_lbs WHEN 'DELIVERY' THEN -l.weight_lbs ELSE 0 END) OVER w * 0.45359237 AS kg,
       sum(CASE s.type WHEN 'PICKUP' THEN l.volume_cuft WHEN 'DELIVERY' THEN -l.volume_cuft ELSE 0 END) OVER w / 35.3147 AS m3
FROM d_stops s JOIN d_loads l ON l.id = s.load_id WINDOW w AS (PARTITION BY s.trip_id ORDER BY s."order");
SELECT pg_temp.none('5', 'hàng trên xe không vượt tải trọng, kể cả khi ghép đơn',
  $q$ SELECT 'chuyến ' || b.trip_no || ': ' || round(b.kg::numeric) || ' kg trên xe ' || t.vehicle_capacity || ' kg' FROM d_board b JOIN d_trucks t ON t.id = b.truck_id WHERE b.kg > t.vehicle_capacity $q$);
SELECT pg_temp.none('5', 'hàng xếp vừa thùng xe hoặc container',
  $q$ SELECT 'chuyến ' || b.trip_no || ': ' || round(b.m3::numeric, 1) || ' m3' FROM d_board b JOIN d_papers p ON p.truck_id = b.truck_id
      WHERE p.type <> 'FLATBED' AND b.m3 > coalesce(p.size_mm[1] * p.size_mm[2] * p.size_mm[3] / 1e9, 76) $q$);

-- ================================================================ 6. money
CREATE TEMP TABLE d_lane ON COMMIT DROP AS
SELECT l.assigned_truck_id AS truck_id, t.number AS truck, t.model, l.type, l.origin_address_line1 AS origin, l.destination_address_line1 AS destination,
       l.origin_location_latitude < l.destination_location_latitude AS northbound,
       avg(l.distance) * 1.609344 AS km, avg(l.delivery_cost_amount) AS price, count(*) AS loads
FROM d_loads l JOIN d_trucks t ON t.id = l.assigned_truck_id WHERE l.type <> 'LTL' GROUP BY 1, 2, 3, 4, 5, 6, 7;
SELECT pg_temp.within('6', 'cước HCM – Hà Nội xe 15 tấn, triệu đồng', (SELECT avg(l.delivery_cost_amount) / 1e6 FROM d_loads l JOIN d_trucks t ON t.id = l.assigned_truck_id
  WHERE t.model LIKE 'FVM34WE4%' AND l.origin_address_state = 'Hồ Chí Minh' AND l.destination_address_state = 'Hà Nội'), 26, 34);
SELECT pg_temp.within('6', 'cước HCM – Đà Nẵng xe 15 tấn, triệu đồng', (SELECT avg(l.delivery_cost_amount) / 1e6 FROM d_loads l JOIN d_trucks t ON t.id = l.assigned_truck_id
  WHERE t.model LIKE 'FVM34WE4%' AND l.origin_address_state = 'Hồ Chí Minh' AND l.destination_address_state = 'Đà Nẵng'), 19, 25);
SELECT pg_temp.none('6', 'cùng loại xe: đi xa gấp ba thì cước cao hơn ít nhất 1,35 lần, xa gấp đôi thì vẫn cao hơn',
  $q$ SELECT DISTINCT a.truck || ': ' || round(a.km::numeric) || ' km ' || round(a.price) || ' đ, ' || round(b.km::numeric) || ' km ' || round(b.price) || ' đ'
      FROM d_lane a JOIN d_lane b ON b.model = a.model AND b.type = a.type AND b.km >= 2 * a.km WHERE b.price < CASE WHEN b.km >= 3 * a.km THEN 1.35 ELSE 1.1 END * a.price $q$);
SELECT pg_temp.none('6', 'không dùng một giá cho 40 km và 170 km: chặng 130 đến 220 km đắt hơn chặng 25 đến 60 km từ 1,6 lần',
  $q$ SELECT model || ': ' || round(near) || ' đ và ' || round(far) || ' đ' FROM (SELECT model, type, avg(price) FILTER (WHERE km BETWEEN 25 AND 60) near, avg(price) FILTER (WHERE km BETWEEN 130 AND 220) far FROM d_lane GROUP BY model, type) x WHERE far < 1.6 * near $q$);
SELECT pg_temp.none('6', 'cùng tuyến Nam – Bắc: xe tải trọng lớn hơn thì cước cao hơn',
  $q$ SELECT a.model || ' và ' || b.model FROM (SELECT t.model, t.vehicle_capacity cap, l.type = 'REEFER' cold, avg(l.delivery_cost_amount / l.distance) rate FROM d_loads l JOIN d_trucks t ON t.id = l.assigned_truck_id
        WHERE l.type <> 'LTL' AND l.distance BETWEEN 25 AND 80 GROUP BY 1, 2, 3) a JOIN (SELECT t.model, t.vehicle_capacity cap, l.type = 'REEFER' cold, avg(l.delivery_cost_amount / l.distance) rate
        FROM d_loads l JOIN d_trucks t ON t.id = l.assigned_truck_id WHERE l.type <> 'LTL' AND l.distance BETWEEN 25 AND 80 GROUP BY 1, 2, 3) b ON b.cold = a.cold AND b.cap > 1.8 * a.cap WHERE b.rate <= a.rate $q$);
SELECT pg_temp.none('6', 'đơn giá mỗi km nằm trong khoảng của thị trường',
  $q$ SELECT 'đơn ' || number || ': ' || round((delivery_cost_amount / (distance * 1.609344))::numeric) || ' đ/km' FROM d_loads WHERE type <> 'LTL' AND distance * 1.609344 > 100 AND delivery_cost_amount / (distance * 1.609344) NOT BETWEEN 11000 AND 60000 $q$);
SELECT pg_temp.none('6', 'tiền dầu bằng số lít nhân giá dầu lúc đổ',
  $q$ SELECT 'phiếu ' || e.number || ': ' || e.amount_amount || ' đ, đúng ra ' || round(e.quantity * p.price) FROM d_expenses e
      CROSS JOIN LATERAL (SELECT price FROM r_diesel r WHERE r.since <= e.expense_date::timestamp ORDER BY since DESC LIMIT 1) p WHERE e.category = 'FUEL' AND abs(e.amount_amount - e.quantity * p.price) > 1 $q$);
SELECT pg_temp.none('6', 'số lít của chuyến bằng km nhân định mức, lệch không quá 10%',
  $q$ SELECT 'chuyến ' || t.number || ': ' || round(sum(e.quantity), 1) || ' lít' FROM d_trips t JOIN d_expenses e ON e.trip_id = t.id AND e.category = 'FUEL' JOIN d_trucks k ON k.id = t.truck_id JOIN r_model m ON m.model = k.model
      WHERE t.status = 'COMPLETED' GROUP BY t.id, t.number, t.loaded_miles, t.empty_miles, m.loaded, m.empty HAVING abs(sum(e.quantity) / ((t.loaded_miles * m.loaded + t.empty_miles * m.empty) * 1.609344 / 100) - 1) > 0.10 $q$);
SELECT pg_temp.none('6', 'chuyến nào chạy xong cũng có tiền dầu và khoán chuyến',
  $q$ SELECT 'chuyến ' || t.number FROM d_trips t WHERE t.status = 'COMPLETED' AND (NOT EXISTS (SELECT 1 FROM d_expenses e WHERE e.trip_id = t.id AND e.category = 'FUEL') OR
        (t.completed_at < (SELECT at FROM d_now) - interval '1 hour' AND NOT EXISTS (SELECT 1 FROM d_expenses e WHERE e.trip_id = t.id AND e.category = 'DRIVER_PAY'))) $q$);
CREATE TEMP TABLE d_toll ON COMMIT DROP AS
SELECT t.number, t.actual_distance_miles * 1.609344 AS km, k.vehicle_capacity, coalesce(sum(e.amount_amount), 0) AS toll
FROM d_trips t JOIN d_trucks k ON k.id = t.truck_id LEFT JOIN d_expenses e ON e.trip_id = t.id AND e.category = 'TOLL' WHERE t.status = 'COMPLETED' GROUP BY t.id, t.number, t.actual_distance_miles, k.vehicle_capacity;
SELECT pg_temp.none('6', 'phí đường bộ theo tuyến: chuyến dài đều có phí, không vượt mức của đường đắt nhất', -- Hà Nội – Hải Phòng is the dearest road: 870.000 đ for 105,5 km in toll group 5
  $q$ SELECT 'chuyến ' || number || ': ' || toll || ' đ' FROM d_toll WHERE (km > 250 AND toll = 0) OR toll / km > CASE WHEN km > 600 THEN 4800 ELSE 8300 END $q$);
SELECT pg_temp.none('6', 'phí đường bộ trên tuyến dài: xe nặng trả nhiều hơn trên mỗi km',
  $q$ SELECT 'nhóm nặng ' || round(heavy) || ' đ/km, nhóm nhẹ ' || round(light) || ' đ/km' FROM (SELECT avg(toll / km) FILTER (WHERE vehicle_capacity > 18000) heavy, avg(toll / km) FILTER (WHERE vehicle_capacity < 10000) light FROM d_toll WHERE km > 600) x WHERE heavy <= light $q$);
SELECT pg_temp.none('6', 'VAT theo ngày xuất hóa đơn: 8% tới hết 31/12/2026, 10% từ 01/01/2027',
  $q$ SELECT 'hóa đơn ' || i.number || ' ngày ' || i.created_at::date || ': ' || x.tax_rate_percent || '%' FROM d_invoices i JOIN invoice_line_items x ON x.invoice_id = i.id WHERE x.tax_rate_percent <> CASE WHEN i.created_at::date < '2027-01-01' THEN 8 ELSE 10 END $q$);
SELECT pg_temp.none('6', 'hóa đơn: tiền hàng, thuế và tổng cộng khớp với từng dòng và với cước của đơn',
  $q$ SELECT 'hóa đơn ' || i.number FROM d_invoices i JOIN invoice_line_items x ON x.invoice_id = i.id JOIN d_loads l ON l.id = i.load_id GROUP BY i.id, i.number, i.subtotal_amount, i.tax_total_amount, i.total_amount, l.delivery_cost_amount
      HAVING sum(x.amount_amount) <> i.subtotal_amount OR sum(x.tax_amount) <> i.tax_total_amount OR i.total_amount <> i.subtotal_amount + i.tax_total_amount OR bool_or(abs(x.tax_amount - x.amount_amount * x.tax_rate_percent / 100) > 1)
          OR sum(x.amount_amount) FILTER (WHERE x.type = 'FREIGHT') <> l.delivery_cost_amount $q$);
SELECT pg_temp.none('6', 'hóa đơn chỉ lập sau khi giao hàng và đã có biên bản giao nhận',
  $q$ SELECT 'hóa đơn ' || i.number FROM d_invoices i JOIN d_loads l ON l.id = i.load_id WHERE l.delivered_at IS NULL OR i.created_at <= l.delivered_at OR i.created_at > (SELECT at FROM d_now) OR i.customer_id <> l.customer_id
        OR NOT EXISTS (SELECT 1 FROM documents d WHERE d.load_id = l.id AND d.type = 'proof_of_delivery') $q$);
SELECT pg_temp.none('6', 'thanh toán chỉ ở trạng thái PENDING, đủ chứng từ CREATE, không vượt hóa đơn',
  $q$ SELECT p.reference_number FROM payments p JOIN d_invoices i ON i.id = p.invoice_id WHERE p.status <> 'PENDING' OR p.amount_amount > i.total_amount OR p.created_by <> 'demo-seed-v2'
        OR (SELECT count(*) FROM payment_command_events e WHERE e.payment_id = p.id AND e.command_type = 'CREATE') <> 1 $q$);
SELECT pg_temp.none('6', 'chi phí đã duyệt của đơn được ghi vào giá thành đúng số tiền',
  $q$ SELECT 'phiếu ' || e.number FROM d_expenses e LEFT JOIN shipment_costs c ON c.source_type = 'EXPENSE' AND c.source_id = e.id WHERE e.load_id IS NOT NULL AND (e.status = 'APPROVED') IS DISTINCT FROM (c.id IS NOT NULL AND c.amount = e.amount_amount AND c.load_id = e.load_id) $q$);
SELECT pg_temp.none('6', 'chỉ dùng tiền đồng',
  $q$ SELECT DISTINCT cur FROM (SELECT delivery_cost_currency cur FROM d_loads UNION ALL SELECT total_currency FROM d_invoices UNION ALL SELECT amount_currency FROM d_expenses) x WHERE cur <> 'VND' $q$);
SELECT pg_temp.within('6', 'lãi trước khấu hao, % doanh thu', (SELECT 100 * (1 - (SELECT sum(amount_amount) FROM d_expenses) / sum(delivery_cost_amount)) FROM d_loads WHERE delivered_at IS NOT NULL), 0, 25);

-- ================================================================ 7. natural variation
CREATE TEMP TABLE d_days ON COMMIT DROP AS
SELECT d::date AS day, extract(dow FROM d) = 0 AS sunday, d::date IN (SELECT day FROM r_holiday) AS holiday, count(l.id) AS pickups
FROM generate_series((SELECT date_trunc('day', min(picked_up_at)) FROM d_loads), (SELECT at FROM d_now), interval '1 day') d LEFT JOIN d_loads l ON l.picked_up_at::date = d::date GROUP BY 1, 2, 3;
SELECT pg_temp.within('7', 'đơn lấy hàng Chủ nhật, % so với ngày thường', (SELECT 100 * avg(pickups) FILTER (WHERE sunday) / avg(pickups) FILTER (WHERE NOT sunday AND NOT holiday) FROM d_days), 0, 45);
SELECT pg_temp.within('7', 'đơn lấy hàng ngày lễ, % so với ngày thường', (SELECT 100 * coalesce(avg(pickups) FILTER (WHERE holiday), 0) / avg(pickups) FILTER (WHERE NOT sunday AND NOT holiday) FROM d_days), 0, 60);
SELECT pg_temp.within('7', 'số phút khác nhau của giờ lấy hàng', (SELECT count(DISTINCT extract(minute FROM picked_up_at)) FROM d_loads), 45, 60);
SELECT pg_temp.within('7', 'số mức cước khác nhau, % số đơn', (SELECT 100.0 * count(DISTINCT delivery_cost_amount) / count(*) FROM d_loads), 35, 100);
SELECT pg_temp.none('7', 'cùng một tuyến, cùng một xe thì cước có dao động nhưng không quá 35%',
  $q$ SELECT t.number || ' ' || l.name FROM d_loads l JOIN d_trucks t ON t.id = l.assigned_truck_id WHERE l.type <> 'LTL' GROUP BY t.number, l.name, l.type HAVING (count(*) >= 6 AND count(DISTINCT l.delivery_cost_amount) = 1) OR max(l.delivery_cost_amount) > 1.35 * min(l.delivery_cost_amount) $q$);
SELECT pg_temp.none('7', 'thời gian làm hàng không lặp lại một con số', $q$ SELECT 'chỉ có ' || count(DISTINCT departed_at - arrived_at) || ' giá trị' FROM d_stops WHERE type <> 'BREAK' AND departed_at IS NOT NULL HAVING count(DISTINCT departed_at - arrived_at) < 60 $q$);

-- ================================================================ 8. what the user reads
CREATE FUNCTION pg_temp.words() RETURNS TABLE (x text) LANGUAGE plpgsql AS $$
DECLARE c record;
BEGIN
  FOR c IN SELECT table_name, column_name FROM information_schema.columns WHERE table_schema = 'public' AND data_type IN ('text', 'character varying') AND column_name NOT IN ('created_by', 'last_modified_by')
      AND table_name IN ('customers', 'employees', 'driver_profiles', 'driver_licenses', 'trucks', 'terminals', 'containers', 'loads', 'load_items', 'trips', 'trip_stops', 'load_exceptions', 'maintenance_records',
                         'invoices', 'invoice_line_items', 'payments', 'payment_command_events', 'expenses', 'shipment_costs', 'documents', 'notifications', 'tenant_roles', 'tenant_role_claims') LOOP
    RETURN QUERY EXECUTE format('SELECT %L || '': '' || left(%I, 80) FROM %I WHERE %I ~* ''demo|\mtest|\mseed|\mfake|\msample|hư cấu|giả lập|giả định|dữ liệu mẫu|minh họa''', c.table_name || '.' || c.column_name, c.column_name, c.table_name, c.column_name);
  END LOOP;
END $$;
SELECT pg_temp.none('8', 'không cột chữ nào có "demo", "hư cấu", "test"', 'SELECT x FROM pg_temp.words()');
SELECT pg_temp.none('8', 'dấu nhận biết nằm ở created_by',
  $q$ SELECT 'đơn ' || l.number FROM d_loads l JOIN d_stops s ON s.load_id = l.id JOIN trips t ON t.id = s.trip_id WHERE t.created_by IS DISTINCT FROM 'demo-seed-v2' $q$);
SELECT pg_temp.none('8', 'email dùng đuôi .example',
  $q$ SELECT email FROM (SELECT email FROM d_customers UNION ALL SELECT email FROM employees WHERE created_by = 'demo-seed-v2' UNION ALL SELECT sent_to_email FROM d_invoices) x WHERE email !~ '^[a-z0-9.]+@[a-z]+[.]example$' $q$);
SELECT pg_temp.none('8', 'điện thoại dùng đầu số chưa cấp phát (060 đến 064), không trùng nhau',
  $q$ SELECT coalesce(phone, '(trống)') FROM (SELECT phone FROM d_customers UNION ALL SELECT contact_phone FROM d_customers UNION ALL SELECT phone_number FROM employees WHERE created_by = 'demo-seed-v2') x GROUP BY phone HAVING coalesce(phone, '') !~ '^06[0-4][0-9] [0-9]{3} [0-9]{3}$' OR count(*) > 1 $q$);
SELECT pg_temp.none('8', 'mã số thuế có 10 chữ số và sai số kiểm tra',
  $q$ SELECT tax_id FROM d_customers WHERE tax_id !~ '^[0-9]{10}$' OR substr(tax_id, 10, 1)::int = 10 - (substr(tax_id, 1, 1)::int * 31 + substr(tax_id, 2, 1)::int * 29 + substr(tax_id, 3, 1)::int * 23 + substr(tax_id, 4, 1)::int * 19
        + substr(tax_id, 5, 1)::int * 17 + substr(tax_id, 6, 1)::int * 13 + substr(tax_id, 7, 1)::int * 7 + substr(tax_id, 8, 1)::int * 5 + substr(tax_id, 9, 1)::int * 3) % 11 $q$);
SELECT pg_temp.none('8', 'ghi chú hợp với việc: cắt máng chỉ dành cho hàng xuất, lệnh giao hàng cho container',
  $q$ SELECT 'đơn ' || number || ': ' || notes FROM d_loads WHERE (notes ~ 'cắt máng|booking' AND destination_address_line1 !~ 'Cảng') OR (notes ~ 'Hàng nhập|Lấy số container' AND origin_address_line1 !~ 'Cảng|container')
        OR (notes ~ 'tàu dời lịch|EIR' AND origin_address_line1 || destination_address_line1 !~ 'Cảng|container') $q$);
SELECT pg_temp.none('8', 'chờ bốc dỡ không quá 9 giờ; lâu hơn chỉ có thể do xe hỏng hoặc thời tiết',
  $q$ SELECT 'đơn ' || l.number || ': ' || x.reason FROM load_exceptions x JOIN d_loads l ON l.id = x.load_id WHERE x.type IN ('DELAY', 'DOCUMENTATION') AND substring(x.reason FROM '([0-9]+) tiếng')::int >= 9 $q$);
SELECT pg_temp.none('8', 'khách gửi đơn từ 7 giờ tới 20 giờ', $q$ SELECT 'đơn ' || number || ' tạo lúc ' || created_at::time FROM d_loads WHERE created_at::time NOT BETWEEN '07:00' AND '20:00' $q$);
SELECT pg_temp.none('8', 'lý do trễ hợp với nơi giao: kiểm kê, hết cửa dỡ là chuyện của kho, kẹt cổng là chuyện của cảng',
  $q$ SELECT 'đơn ' || l.number || ': ' || x.reason FROM load_exceptions x JOIN d_loads l ON l.id = x.load_id
      WHERE (x.reason ~ 'kiểm kê|cửa dỡ|Xe nâng của kho nhận' AND l.destination_address_line1 ~ 'Cổng') OR (x.reason ~ 'cổng cảng|Cảng báo' AND l.destination_address_line1 !~ 'Cổng') $q$);
SELECT pg_temp.within('8', 'số ghi chú khác nhau trên đơn', (SELECT count(DISTINCT notes) FROM d_loads WHERE notes IS NOT NULL), 20, 350);

DO $$ BEGIN RAISE NOTICE 'TẤT CẢ ĐẠT: % đơn, % chuyến, % điểm dừng', (SELECT count(*) FROM d_loads), (SELECT count(*) FROM d_trips), (SELECT count(*) FROM d_stops); END $$;
ROLLBACK;
