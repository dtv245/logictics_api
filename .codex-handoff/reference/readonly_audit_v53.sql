-- LOGISTICSX v53 · AUDIT SQL CHỈ ĐỌC, KHÔNG THAY ĐỔI DATABASE
-- Kết nối đúng database và chỉ chạy SELECT trên môi trường có quyền được cấp.
-- 1. Số bản ghi ước lượng, kết hợp lượng dead tuples:
SELECT relname AS table_name,n_live_tup AS est_live,n_dead_tup AS est_dead,last_analyze,last_autoanalyze
FROM pg_stat_user_tables WHERE schemaname='public' ORDER BY n_live_tup DESC LIMIT 40;

-- 2. Index hiện có ở 6 bảng nóng:
SELECT tablename,indexname,indexdef FROM pg_indexes
WHERE schemaname='public' AND tablename IN ('loads','trips','trip_stops','trip_driver_assignments','optimization_acceptances','invoices')
ORDER BY tablename,indexname;

-- 3. Dữ liệu stop có thứ tự trùng không?
SELECT trip_id,"order",COUNT(*) cnt FROM public.trip_stops GROUP BY trip_id,"order" HAVING COUNT(*)>1;

-- 4. Trùng khoảng tài xế, bao gồm hiệu lực vô hạn khi effective_to NULL:
SELECT a.driver_id,a.id AS assignment_a,b.id AS assignment_b,a.trip_id AS trip_a,b.trip_id AS trip_b
FROM public.trip_driver_assignments a JOIN public.trip_driver_assignments b
ON a.driver_id=b.driver_id AND a.id<b.id
AND tstzrange(a.effective_from,COALESCE(a.effective_to,'infinity'::timestamptz),'[)')
 && tstzrange(b.effective_from,COALESCE(b.effective_to,'infinity'::timestamptz),'[)')
LIMIT 100;

-- 5. Một Load có hơn một chuyến? Đây có thể là nghiệp vụ relay hợp lệ, không nhất thiết lỗi:
SELECT load_id,COUNT(DISTINCT trip_id) AS trip_count
FROM public.trip_stops GROUP BY load_id HAVING COUNT(DISTINCT trip_id)>1 ORDER BY trip_count DESC LIMIT 50;

-- 6. Chuỗi cascade tài chính:
SELECT conrelid::regclass AS child,confrelid::regclass AS parent,conname,confdeltype
FROM pg_constraint WHERE contype='f' AND confdeltype='c'
  AND (conrelid IN ('public.loads'::regclass,'public.invoices'::regclass)
    OR confrelid IN ('public.loads'::regclass,'public.customers'::regclass))
ORDER BY 2,1;

-- 7. Status thực tế (thực hiện khi bảng không quá lớn; có thể scan):
SELECT status,COUNT(*) FROM public.loads GROUP BY status ORDER BY COUNT(*) DESC;
SELECT status,COUNT(*) FROM public.trips GROUP BY status ORDER BY COUNT(*) DESC;

-- 8. EXPLAIN KHÔNG THỰC THI query, lựa chọn filter & sort minh họa:
EXPLAIN (VERBOSE)
SELECT id,number,status,customer_id,requested_pickup_business_date FROM public.loads
WHERE status='PENDING' AND requested_pickup_business_date IS NOT NULL
ORDER BY requested_pickup_business_date DESC,id DESC LIMIT 50;

-- 9. Nếu extension pg_stat_statements đã cài (không chạy nếu chưa có):
-- SELECT query,calls,mean_exec_time,total_exec_time,rows FROM pg_stat_statements ORDER BY total_exec_time DESC LIMIT 20;
