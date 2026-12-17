# Baseline nguồn dữ liệu

- Database `logistics`, PostgreSQL 16.15; Flyway migration 53; schema-only xuất 2026-11-05 16:33:33 +07.
- File: `logistics_schema_v53_2026-11-05.txt`; SHA256 `a37d13e0c074b01fc1e3599a57d958fee2831692d32efa1004dd10259bb69740`.
- Bản dump KHÔNG có dữ liệu, query plans, source thực tế. Không suy luận trạng thái thực tế hoặc kết luận chậm nếu chưa đo.
- Nguồn phụ: `readonly_audit_v53.sql` (không thay đổi DB).
- Không coi `resource_reservations` là bảng có sẵn. Không giả định API/route đã tồn tại.
- Nếu DB/migration trong workspace khác v53: ghi BLOCKED, trình bày khác biệt, xin duyệt baseline mới trước khi sửa.
