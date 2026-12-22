# Demo dataset — Minh Long Logistics

Nghiệp vụ: hãng vận tải nội địa Việt Nam (hàng khô + chuỗi lạnh), trụ sở TP.HCM,
3 cảng/terminal (Cát Lái, Đình Vũ, Tiên Sa). Toàn bộ tên người, công ty, MST,
biển số, email và số điện thoại là hư cấu.

- Anchor date: **2026-11-14** (Asia/Ho_Chi_Minh).
- Tenant DB đích: `us_logisticsx_demo` (DB demo riêng, không phải DB E2E/dev).
- Mọi bản ghi mang `created_by = 'demo-seed-v1'`.
- UUID tất định (UUIDv5, namespace cố định) nên chạy lại không sinh bản ghi trùng.

## Cách chạy

```bash
DEMO_SEED_CONFIRM=YES DEMO_TENANT_DB=us_logisticsx_demo ./scripts/seed-demo.sh
# Kết nối lấy từ DB_HOST, DB_PORT, DB_USERNAME, DB_PASSWORD trong .env
# (hoặc export các biến đó để ghi đè, ví dụ khi seed lên Render).
```

Script từ chối chạy khi:

- thiếu `DEMO_SEED_CONFIRM=YES`;
- tên DB không chứa `demo`;
- tên DB là `us_logisticsx`, `logisticsx`, `logisticsx-db-v2-dev`, `postgres`,
  hoặc chứa `e2e` / `prod`.

Seed chạy trong một transaction duy nhất; lỗi giữa chừng sẽ rollback toàn bộ.
`DEMO_SEED_REBUILD=YES` sẽ truncate các bảng demo trước khi insert — chỉ dùng khi
thực sự muốn tạo lại nội dung (payments không thể xoá do trigger bảo vệ lịch sử
tài chính, nên không thể "xoá đúng bản ghi seed" theo cách thông thường).

Sinh lại file SQL sau khi sửa generator:

```bash
python3 scripts/demo/generate_demo_seed.py src/main/resources/db/demo/seed-demo.sql
```

Kiểm tra sau seed: `scripts/demo/verify-demo.sql` (được gọi tự động bởi
`seed-demo.sh`).

## Trạng thái môi trường ngày 2026-11-14

- Toàn bộ bảng `public` (trừ `flyway_schema_history`) của **cả hai** DB
  `us_logisticsx` và `us_logisticsx_demo` đã được truncate, sau đó seed lại cùng
  một bộ dữ liệu dưới đây. Hai DB hiện có nội dung giống nhau.
- Backup trước khi xoá (`pg_dump -Fc`):
  - `/home/vumoi/db-backups/us_logisticsx-20261114-184044.dump`
  - `/home/vumoi/db-backups/us_logisticsx_demo-20261114-184044.dump`
- `us_logisticsx` được nâng Flyway **V53 → V62** trước khi seed. Image
  `logisticsx-api:local` phải build lại từ HEAD: bản cũ vẫn chờ cột
  `payments.tenant_id` (đã bị drop ở V59) nên Hibernate schema-validation fail.
- `.env` (gitignored) đặt `DB_NAME=us_logisticsx`, `DB_USERNAME`, `DB_PASSWORD`;
  `docker-compose.yml` tự đổi sang `POSTGRES_*` cho image postgres nên
  `docker compose up -d` chạy bằng một lệnh, không cần export biến.
- **Đăng nhập Lark:** seed chỉ tạo employee hư cấu nên tài khoản Lark thật không có
  dòng `lark_user_mappings` và `EmployeeIdentityService.resolveEmployee` từ chối callback
  (`employeeNotLinked`). Đã liên kết lại tài khoản vận hành bằng
  `scripts/demo/link-lark-login.sql` (tham số `lark_email`, `open_id`, `union_id`,
  `lark_user_id`, `employee_email`; giá trị thật **không** lưu trong git) trỏ tới
  employee ADMIN của seed. Script idempotent theo `open_id`, không tạo bypass đăng nhập.
- `.env` (gitignored) đặt `LARK_ENABLED=true`. Compose mặc định
  `LARK_ENABLED=false`; nếu container bị tạo lại mà thiếu biến này thì mọi request
  có `Authorization: Bearer ...` trả **503 LARK_DISABLED** (kể cả với token hợp lệ),
  vì `InternalTokenService.validateInternalToken` chặn trước khi parse JWT.
- **Health contract:** `/api/health` (readiness) trả về cùng bộ field và cùng giá
  trị với liveness: `application`, `profiles`, `database` ∈ {`enabled`, `disabled`},
  `status`. Frontend cần đủ bốn field với `status === "UP"`
  (`src/config/healthProbe.ts`) **và** `database === "enabled"`
  (`src/config/bootstrapState.ts`) mới mở route nghiệp vụ; trước đây readiness chỉ
  trả `{status, database}` và `database: "UP"` nên UI báo "API đã phản hồi nhưng
  không báo trạng thái hoạt động bình thường" dù HTTP 200. Readiness vẫn probe DB
  thật và trả 503 + `status: DOWN` khi mất kết nối. Hợp đồng được pin bằng
  `src/test/java/com/company/logicstic/controller/system/HealthControllerTest.java`.
- 4 trigger test gắn thủ công vào `us_logisticsx` bằng `scripts/seed_trip_stops.sql`
  (`trg_trip_auto_seed_stops`, `trg_trip_driver_assign_auto_fill`,
  `trg_deactivate_prior_policies`, `trg_deactivate_prior_driver_policies`) đã bị
  drop — chúng tự chèn stop Los Angeles/San Francisco, `shipment_costs` USD, một
  expense PENDING và một BOL test mỗi lần insert trip.

## Nội dung

| Bảng | Số dòng | Ghi chú |
| --- | --- | --- |
| customers | 6 | 6 ngành nghề, ACTIVE, VND, terms 30/45/45/60 |
| tenant_roles / claims | 7 / 7 | ADMIN, ACCOUNTANT, DISPATCHER, PAYROLL_MANAGER, OPERATIONS_MANAGER, CUSTOMER_SERVICE, DRIVER |
| employees | 18 | 6 văn phòng + 12 tài xế |
| driver_profiles / driver_licenses | 12 / 12 | hạng B/C/CE, điểm 12/12 |
| trucks | 8 | 6 `in_use`, 2 `available`; 18–30 tấn |
| terminals | 3 | Cát Lái, Đình Vũ, Tiên Sa |
| containers | 6 | available/loaded/empty/in_transit/delivered |
| loads | 45 | số 1001–1045, 32 delivered + 13 đang khai thác/huỷ |
| trips | 18 | 6 COMPLETED / 6 ACTIVE / 6 PLANNED |
| trip_stops | 40 | 2–3 stop/chuyến, thứ tự tăng dần |
| trip_driver_assignments | 18 | PRIMARY, tài xế chính của xe |
| invoices | 40 | 16 ISSUED, 16 SENT, 8 DRAFT; legacy shape |
| invoice_line_items | 40 | 1 dòng/hóa đơn, khớp subtotal & tax |
| payments | 28 | PENDING + 28 command event CREATE |
| expenses | 63 | APPROVED, 7 tháng, 6 nhóm chi phí |
| documents | 25 | metadata only, không có blob |
| notifications | 5 | 3 đã đọc, 2 chưa đọc |

### Câu chuyện 6 tháng

- Tháng 5–10: 26 lô đã giao, doanh thu 117–150 triệu VND/tháng.
- Tháng 11: 6 lô đã giao, 4 lô đang chạy, 3 đã điều xe, 3 đã gán xe, 2 mới, 1 huỷ;
  doanh thu phát hành trong tháng 211,4 triệu VND.
- Hai lô 1033/1034 đến hạn giao trong 2,5–3,75 giờ (risk window 4 giờ của UI).
- Lô 1035 trễ hẹn giao ~6 giờ.
- Container MLGU4827361 (`in_transit`, 13.500 kg) đang nằm trên lô 1034 HCM→Cần Thơ,
  xuất phát từ cảng Cát Lái; 5 container còn lại là tồn kho tại 3 terminal.
- Tuyến thật: HCM–Hà Nội ~1600 km, HCM–Đà Nẵng ~964 km, Hà Nội–Hải Phòng ~120 km,
  HCM–Cần Thơ ~170 km, HCM–Bình Dương ~40 km. `loads.distance` / `trips.*_miles`
  lưu **miles** (UI hiển thị "mi"); `trucks.vehicle_capacity` lưu **kg**.
- Mọi load có origin ≠ destination; mọi trip stop có toạ độ thật.

### Phân bố trạng thái load (suy ra từ timestamp, giống frontend)

| Trạng thái | Số lô |
| --- | --- |
| delivered | 32 |
| in_transit | 4 |
| dispatched | 3 |
| assigned | 3 |
| open | 2 |
| cancelled | 1 |

## KPI thực tế (tính bằng SQL trên DB demo)

| KPI | Mục tiêu | Thực tế |
| --- | --- | --- |
| Doanh thu tháng hiện tại (11/2026, ISSUED+SENT) | 1,8–2,6 (đơn vị không rõ) | **211,4 triệu VND** (6 hóa đơn) |
| Doanh thu 6 tháng (05–11) | — | **1.004,4 triệu VND** |
| Tỷ trọng khách hàng lớn nhất | 34–38% | **35,19%** |
| Top 3 khách hàng | ~70% | **69,34%** |
| Chi phí tháng 11 / doanh thu tháng 11 | 65–75% | **70,0%** (148,0 / 211,4 triệu) |
| Cơ cấu chi phí | FUEL 38 / DRIVER_PAY 27 / TOLL 12 / MAINT 10 / OTHER 8 / INS 5 | **đúng 38/27/12/10/8/5 mỗi tháng** |
| AR aging buckets | đủ 6 bucket | **đủ 6** (current 8, 1–30: 6, 31–60: 4, 61–90: 3, >90: 10, no-due-date 1) |
| Tổng phải thu | — | **1.100,5 triệu VND** |
| DSO | 28–35 ngày | **~197 ngày** (xem hạn chế bên dưới) |
| OTD | 90–96% | **93,75%** (30/32) |
| Loaded miles | 72–82% | **78,13%** |
| Fleet size | 8 | **8** |
| Active customers | 6 | **6** |
| At-risk (backend, quá hạn) | ≥ 2 | **1** overdue + 2 trong risk window 4h của UI |
| Unassigned loads | — | **2** |
| Active trips | ≥ 1 | **6** |
| Fleet utilization / DIFOT | — | **UNAVAILABLE** (backend không có nguồn) |

## Hạn chế có chủ đích (không lách trigger)

1. **Payments chỉ ở PENDING.** `guard_payment_command_state` chặn mọi insert khác
   PENDING, chặn xoá, và chỉ cho PENDING→CANCELLED. Vì vậy không có payment
   COMPLETED/PAID và không có hóa đơn PAID/PARTIALLY_PAID giả. Hệ quả: mọi hóa đơn
   vẫn còn dư nợ, DSO cao (~197 ngày với cửa sổ 6 tháng) thay vì 28–35.
2. **Invoice number là bigint identity** → seed dùng `OVERRIDING SYSTEM VALUE`
   với 20260001–20260040 và căn lại sequence. Không thể tạo chuỗi `INV-2026-0001`.
3. **Không có bảng auth/user trong tenant DB.** Tài khoản demo phải được cấp bởi
   issuer JWT bên ngoài (`email` claim → `employees.email`). Seed tạo employee với
   email `admin@minhlong.demo.local`, `ketoan@…`, `dieuphoi@…`, `luong@…` và role
   tương ứng, nhưng không tạo bypass đăng nhập. Muốn đăng nhập bằng Lark thật,
   chạy `scripts/demo/link-lark-login.sql` để thêm `lark_user_mappings` cho tài
   khoản của bạn (seed không tạo dòng này vì chứa định danh cá nhân).
4. **Không seed payroll run / settlement / maintenance CRUD / document blob.** Chỉ
   có metadata tài liệu (blob path giả `demo-seed/...`, không upload).
5. **Truck status 6 `in_use` / 2 `available`** thay vì 6 available, vì 6 chuyến
   ACTIVE đang dùng 6 xe; 2 xe còn lại là available.
6. **`DRIVER_PAY` nằm ngoài danh mục loại chi phí** (danh mục có FUEL, TOLL, PARKING,
   SCALE, REPAIR, MAINTENANCE, TIRE, LUMPER, HOTEL, PERMIT, OTHER). Báo cáo chi phí
   đọc chuỗi thô và chuẩn hoá uppercase nên vẫn hiển thị `DRIVER_PAY`.
7. **Trip PLANNED cho load 1043/1044** (đang OPEN, chưa gán xe trên load) vẫn có
   `trips.truck_id` vì cột này NOT NULL; assignment trên load để trống cho tới khi
   điều phối xác nhận.
8. Không sửa schema, không thêm migration, không sửa code nghiệp vụ.
