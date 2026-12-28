# Đặc tả Nghiệp vụ — Hệ thống LogisticsX TMS · Bản sửa đổi v2.0

> **Tài liệu:** Bản sửa của `NGHIEP_VU_DU_AN.md` (v1, 16/12/2026) sau đợt rà soát độ chặt nghiệp vụ.
> **Phiên bản:** 2.2 · **Ngày:** 16/12/2026 · **Trạng thái:** Đã chốt 23 quyết định (Phần X.1); đã xác minh 7/8 điểm mở, còn X-02 (Phần X.2)
> **Phạm vi:** Backend `logictics_api` (Spring Boot · Java 21 · PostgreSQL · Flyway) và frontend `logictics-app` (React 18 · TypeScript · Ant Design 5 · Refine v4).
> **Lưu ý:** Đây là **đặc tả đích**, tức hệ thống phải như thế nào. Mỗi mục ghi rõ đâu là hiện trạng code (theo v1), đâu là thay đổi cần làm.

### Lịch sử phiên bản

| Phiên bản | Ngày | Nội dung |
|---|---|---|
| 2.0-draft | 16/12/2026 | Bản sửa sau rà soát độ chặt nghiệp vụ |
| 2.1 | 16/12/2026 | Chốt Q-NV-01 … Q-NV-23. Chỉ hỗ trợ thị trường Việt Nam (bỏ Gói pháp lý US, gỡ Stripe); đơn vị km/kg; phí chờ tính đến lúc xe rời điểm; phí chờ phía tài xế khi xe đến trễ do kế toán quyết từng trường hợp; áp dụng tham số mặc định (Phần X.3); tách các điểm còn mở thành X-01 … X-08 |
| 2.2 | 16/12/2026 | Xác minh X-01, X-03 … X-08: giờ lái theo Luật 118/2025, thuế GTGT/TNCN/BHXH 2026, khấu trừ 10% tài xế khoán, thu hồi tạm ứng qua lương có trần 30%, bảng hạng GPLX, Viettel S-Invoice; đổi tên trạng thái theo code hiện tại (Load bỏ `OPEN`, dùng `PICKED_UP`; Trip dùng `DRAFT`/`IN_TRANSIT`; phiếu thu dùng `PENDING`/`SETTLED`; `VOID` → `VOIDED`); thêm mục X.4 (ánh xạ trạng thái, phát hiện F-01 … F-06) |
| 2.2 (sửa) | 23/12/2026 | Trạng thái Trip thống nhất theo code: `DRAFT` → `PLANNED`, `DISPATCHED` → `ACTIVE`, `IN_TRANSIT` → `IN_PROGRESS`. Trạng thái Load không đổi |

### Quy ước nhãn

| Nhãn | Ý nghĩa |
|---|---|
| `[HIỆN TRẠNG]` | Đã có trong code theo bản v1, giữ nguyên |
| `[SỬA]` | Thay đổi so với v1, cần sửa code |
| `[MỚI]` | Nghiệp vụ / quy tắc mới, cần làm mới |
| `[ĐỀ XUẤT]` | Đề xuất thiết kế (tên API, tên bảng…), có thể đổi khi triển khai |
| `[ĐÃ CHỐT Q-NV-xx]` | Quyết định đã được chủ dự án chốt ngày 16/12/2026, xem Phần X.1 |
| `[CẦN XÁC NHẬN X-xx]` | Điểm còn mở, cần kế toán / luật sư / dev xác nhận, xem Phần X.2; trong lúc chờ dùng giá trị tạm ghi ở đó |
| `[ĐÃ XÁC MINH X-xx]` / `[ĐÃ CHỐT X-xx]` | Điểm mở đã được tra cứu quy định hoặc đối chiếu code, hoặc chủ dự án đã chốt ngày 16/12/2026, xem Phần X.2 |
| **P0 / P1 / P2** | Ưu tiên: P0 = chặn go-live · P1 = cần trước khi mở rộng khách hàng · P2 = mở rộng |

- Mã quy tắc: `BR-<PHÂN HỆ>-<số>`. Quy tắc v1 còn hiệu lực giữ mã cũ hoặc ghi rõ mã cũ tương ứng.
- Mã bất biến liên phân hệ: `BB-<số>` (Phần VIII).
- Mã quyết định đã chốt: `Q-NV-<số>` (Phần X.1). Mã điểm còn mở: `X-<số>` (Phần X.2). Tham số cấu hình mặc định: `T-<số>` (Phần X.3).

---

## MỤC LỤC

- Phần 0. Giả định nền, thay đổi chính & quy tắc toàn hệ thống
- Phần I. Tác nhân, phân quyền & phân tách nhiệm vụ
- Phần II. Nghiệp vụ chính — Vận hành vận tải (mục 1–4)
- Phần III. Nghiệp vụ tài chính (mục 5–10)
- Phần IV. Quyết toán tài xế & bảng lương (mục 11–15)
- Phần V. Nghiệp vụ hỗ trợ — Đội xe, tài xế, AI (mục 16–19)
- Phần VI. Nghiệp vụ phụ & hạ tầng (mục 20–25)
- Phần VII. Nghiệp vụ bổ sung cho doanh nghiệp vận tải Việt Nam (mục 26–31)
- Phần VIII. Bảng bất biến liên phân hệ
- Phần IX. Luồng tổng thể
- Phần X. Quyết định đã chốt, điểm còn mở & tham số mặc định
- Phần XI. Kế hoạch triển khai & thay đổi API
- Phụ lục A. Căn cứ pháp lý tham chiếu
- Phụ lục B. Truy vết từ kết quả rà soát

---

## PHẦN 0. GIẢ ĐỊNH NỀN, THAY ĐỔI CHÍNH & QUY TẮC TOÀN HỆ THỐNG

### 0.1. Giả định nền

| Mã | Giả định | Trạng thái |
|---|---|---|
| G-01 | Thị trường: **chỉ** doanh nghiệp vận tải hàng hóa đường bộ tại Việt Nam. Mọi quy tắc pháp lý (giờ lái, thuế, hóa đơn, lương, bảo hiểm) theo pháp luật Việt Nam, cấu hình thành bảng tham số có phiên bản theo ngày hiệu lực. Không hỗ trợ thị trường Mỹ trong phạm vi tài liệu này. | `[ĐÃ CHỐT Q-NV-01]` |
| G-02 | Tài xế là **dữ liệu**, không phải tài khoản đăng nhập. Chỉ nhân viên văn phòng đăng nhập (Lark SSO). Câu hỏi Q-01 của BA đã chốt theo hướng này. | Đã chốt |
| G-03 | Đa công ty: mỗi công ty (tenant) một database riêng; bảng nghiệp vụ không có cột `company_id`, không dùng Row-Level Security. | `[ĐÃ CHỐT Q-NV-24]` |
| G-04 | Mọi thời điểm lưu `timestamptz` (UTC). Mọi **ngày nghiệp vụ** (kỳ lương, kỳ báo cáo, ngày công, ngày hóa đơn) quy đổi theo múi giờ tenant, mặc định `Asia/Ho_Chi_Minh`. | `[MỚI]` |
| G-05 | Tiền tệ mặc định `VND`; đơn vị đo `km`, `kg`. | `[ĐÃ CHỐT Q-NV-02]` |
| G-06 | Doanh nghiệp có thể đồng thời có tài xế ký HĐLĐ (trả qua bảng lương), tài xế khoán (trả qua công nợ phải trả) và xe thuê ngoài. | `[ĐÃ CHỐT Q-NV-03, Q-NV-05]` |

### 0.2. Các thay đổi lớn so với v1

| # | Thay đổi | Mục |
|---|---|---|
| 1 | Bỏ xóa cứng chứng từ & bằng chứng; thay bằng hủy/void có lý do | BR-GLB-01 |
| 2 | Một đường ghi duy nhất cho chứng từ tài chính (gỡ CRUD chung của Invoice/Payment) | BR-GLB-02 |
| 3 | Sổ tiêu thụ nguồn: mỗi chuyến/phụ phí/chi phí chỉ được trả/thu/ghi một lần | BR-GLB-03 |
| 4 | Tách người lập – người duyệt; hạn mức duyệt | BR-GLB-04, BR-GLB-05, mục I.4 |
| 5 | Mốc giờ hiện trường có nguồn, có lý do; sửa phải duyệt | BR-GLB-06, BR-STOP-04 |
| 6 | Cổng kiểm tra đủ điều kiện gán xe/tài xế, dùng chung cho mọi đường gán | Mục 17.5 |
| 7 | Máy trạng thái đầy đủ cho Load, Trip, TripStop, Invoice, Receipt, Accessorial, Expense, Exception, Settlement | Phần II–IV |
| 8 | Công thức phí chờ tính theo giờ hẹn; tách tham số thu khách / trả tài xế | Mục 8.3 |
| 9 | Thu tiền: Phiếu thu + Phân bổ, thay cho Payment gắn cứng 1 hóa đơn | Mục 7 |
| 10 | Hóa đơn theo đơn hoặc theo bảng kê kỳ; điều chỉnh/thay thế theo quy định HĐĐT Việt Nam | Mục 6 |
| 11 | Bỏ khái niệm "phạt" trong quyết toán; khấu trừ có trần theo luật | BR-SET-03, BR-PAY-03 |
| 12 | Tài khoản nhận lương chỉ lấy từ hồ sơ đã xác minh; đổi tài khoản phải duyệt | BR-PAYOUT-01, BR-PAYOUT-02 |
| 13 | Gỡ route tự phục vụ của tài xế `/api/driver/me/**` | Mục 17.4 |
| 14 | Bổ sung: tạm ứng chuyến, định mức nhiên liệu, công nợ phải trả & xe thuê ngoài, hồ sơ pháp lý xe, POD, container, xuất kế toán & khóa kỳ | Phần VII |

### 0.3. Quy tắc toàn hệ thống (`BR-GLB`)

**BR-GLB-01 — Không xóa cứng chứng từ và bằng chứng** · P0 · `[SỬA]`
- Chỉ xóa được bản ghi ở trạng thái nháp **và** chưa có liên kết nào (chưa gắn chuyến, chưa có hóa đơn, chưa vào quyết toán…).
- Mọi trường hợp khác dùng lệnh `cancel` / `void`, lý do bắt buộc (≤ 500 ký tự), lưu người thực hiện và thời điểm.
- Áp dụng cho: Load, Trip, Inspection, Invoice, Payment/Receipt, Accessorial, Expense, ShipmentCost, Document đã gắn làm chứng từ, Settlement, PayrollRun, Payslip.
- Hóa đơn đã phát hành không được hủy, chỉ được điều chỉnh hoặc thay thế (mục 6.5).
- Hiện trạng DB `[ĐÃ XÁC MINH X-08]`: `load_exceptions.load_id` khai báo `ON DELETE CASCADE`, `settlement_lines.trip_id` khai báo `ON DELETE SET NULL` — xóa Load sẽ xóa luôn ngoại lệ, xóa Trip làm dòng lương mất liên kết chuyến. Đổi các khóa ngoại này sang `ON DELETE RESTRICT`.

**BR-GLB-02 — Một đường ghi duy nhất cho chứng từ tài chính** · P0 · `[SỬA]`
- Invoice, Receipt/Payment, Settlement, PayrollRun, Payslip, PayrollPayment chỉ được tạo/đổi trạng thái qua các command endpoint của phân hệ đó.
- Gỡ CRUD chung (`POST/PUT/DELETE /api/invoices`, `DELETE /api/payments`); chỉ giữ `GET`.
- Mọi command tài chính kiểm tra lại toàn bộ quy tắc phía server. Không tin giá trị client gửi lên cho đơn giá, thuế suất, số tài khoản, tham số phí chờ…

**BR-GLB-03 — Sổ tiêu thụ nguồn: mỗi khoản chỉ được dùng một lần** · P0 · `[MỚI]`
- Bảng `source_consumption(source_type, source_id, consumer_type, consumer_id, status, created_at, released_at)`.
- Ràng buộc: unique `(source_type, source_id, consumer_type)` khi `status = ACTIVE` (partial unique index).
- Khi chứng từ tiêu thụ bị đảo/void, bản ghi chuyển `RELEASED` và nguồn được dùng lại.
- Hiện trạng `[ĐÃ XÁC MINH X-08]`: quyết toán đã chặn dùng lại nguồn ở tầng ứng dụng (`DriverPayEngine.preventSourceReuse`, mã lỗi `SETTLEMENT_SOURCE_ALREADY_USED`) nhưng chưa có ràng buộc DB, nên hai lượt tính chạy đồng thời vẫn có thể lọt. Hóa đơn, sổ chi phí, phí chờ chưa có cơ chế tương tự.

| Nguồn (`source_type`) | Bên tiêu thụ (`consumer_type`) | Ý nghĩa |
|---|---|---|
| `TRIP_DRIVER_ASSIGNMENT` | `SETTLEMENT_LINE` | Một phân công chỉ được trả lương một lần |
| `ACCESSORIAL_CUSTOMER` | `INVOICE_LINE` / `BILLING_STATEMENT_LINE` | Một phụ phí chỉ thu khách một lần |
| `ACCESSORIAL_DRIVER` | `SETTLEMENT_LINE` | Một phụ phí chỉ trả tài xế một lần |
| `EXPENSE` | `SHIPMENT_COST` | Một chi phí chỉ vào sổ chi phí đơn một lần |
| `TRIP_STOP_DETENTION` | `ACCESSORIAL` | Mỗi điểm dừng chỉ có 1 phụ phí chờ hiệu lực mỗi phía |
| `LOAD` | `INVOICE_PRIMARY` / `BILLING_STATEMENT_LINE` | Một đơn chỉ có 1 hóa đơn chính (hoặc 1 dòng bảng kê) hiệu lực |
| `TRIP_ADVANCE` | `ADVANCE_SETTLEMENT` | Một khoản tạm ứng chỉ quyết toán một lần |
| `SUBCONTRACT_TRIP` | `VENDOR_BILL` | Một chuyến thuê ngoài chỉ ghi nhận 1 hóa đơn nhà xe |

**BR-GLB-04 — Tách người lập và người duyệt (maker–checker)** · P0 · `[MỚI]`
- Với mọi phê duyệt tài chính: `approvedBy ≠ createdBy` và `approvedBy ≠ lastModifiedBy`.
- Áp dụng cho: duyệt Expense; duyệt ShipmentCost nhập tay; duyệt Accessorial; chốt giá có dòng giá thỏa thuận tay; hóa đơn điều chỉnh giảm/thay thế; đảo phiếu thu/phân bổ; ghi giảm công nợ; duyệt Settlement; duyệt/khóa PayrollRun; gửi lệnh chi lương; đổi tài khoản ngân hàng tài xế/nhà cung cấp; duyệt tạm ứng và quyết toán tạm ứng; duyệt hóa đơn và phiếu chi nhà cung cấp; duyệt phiếu điều chỉnh đơn; duyệt điều chỉnh mốc giờ đã dùng để tính tiền.
- Tenant quá nhỏ (chỉ 1 người làm kế toán) có thể bật cờ `allowSelfApproval` cho từng loại phê duyệt, chỉ áp dụng dưới hạn mức. Loại chứng từ chưa được cấu hình hạn mức (BR-GLB-05) thì **không** được tự duyệt. Mỗi lần tự duyệt phải nhập lý do và được ghi vào `self_approval_log` để chủ doanh nghiệp xem lại. `[ĐÃ CHỐT Q-NV-09]`

**BR-GLB-05 — Hạn mức phê duyệt theo số tiền** · P1 · `[MỚI]`
- Bảng `approval_limit(role, document_type, max_amount, currency)`.
- Khoản vượt hạn mức của người duyệt chuyển lên cấp duyệt cao hơn (`OWNER`). Chủ doanh nghiệp tự cấu hình số tiền trong hệ thống; tài liệu không cố định giá trị `[ĐÃ CHỐT Q-NV-10]`.
- Khi chưa cấu hình: mọi phê duyệt vẫn chịu maker–checker (BR-GLB-04), không giới hạn số tiền, và không được tự duyệt.

**BR-GLB-06 — Mốc thời gian có nguồn gốc** · P0 · `[MỚI]`
- Mọi sự kiện hiện trường có các trường:
  - `occurredAt`: thời điểm thực tế.
  - `recordedAt`: thời điểm hệ thống ghi.
  - `source`: `GPS_TRACKER` (thiết bị giám sát hành trình), `GEOFENCE`, `DOCUMENT` (chứng từ/ảnh có giờ), `PHONE_CONFIRM` (gọi xác nhận), `MANUAL`.
  - `recordedBy`: người ghi.
- Bắt buộc nhập lý do khi `source = MANUAL` hoặc `|recordedAt − occurredAt| > 30 phút` (tham số T-01, cấu hình theo tenant).
- `occurredAt` không được ở tương lai và không được sớm hơn mốc liền trước của cùng đối tượng.
- Sửa mốc giờ không ghi đè: tạo bản ghi điều chỉnh (`TimeCorrection`), giữ cả giá trị cũ. Nếu mốc đã được dùng để tính tiền (phí chờ, lương) thì điều chỉnh phải được ACCOUNTANT duyệt và kéo theo việc tính lại.

**BR-GLB-07 — Múi giờ & ngày nghiệp vụ** · P1 · `[MỚI]`
- Ngày nghiệp vụ của một sự kiện là ngày của `occurredAt` quy đổi theo múi giờ tenant.
- Chuyến chạy qua 0 giờ: tính lương theo ngày của `completedAt`; tính doanh thu quản trị theo ngày giao hàng `deliveredAt`. `[ĐÃ CHỐT Q-NV-08]`
- Kỳ báo cáo `from–to` tính theo ngày nghiệp vụ, bao gồm cả hai đầu.

**BR-GLB-08 — Cách ly dữ liệu giữa các công ty** · P0 · `[HIỆN TRẠNG]` + `[MỚI]` `[ĐÃ CHỐT Q-NV-24]`
- Mỗi tenant có một database riêng `[HIỆN TRẠNG]`. Không thêm cột `company_id` và không dùng RLS: ranh giới giữa các công ty là kết nối database, không phải điều kiện lọc trong câu truy vấn.
- Tenant của một yêu cầu lấy từ JWT đã xác thực; tenant phải đang hoạt động trong sổ đăng ký tenant. Không xác định được tenant thì từ chối, không có database mặc định để rơi vào.
- Job nền (nhắc hạn giấy tờ, đồng bộ Lark, tính toán định kỳ) phải lặp theo từng tenant và đặt tenant context trước mỗi lượt xử lý.
- Webhook (Lark, cổng thanh toán, nhà cung cấp HĐĐT) xác định tenant từ bản ghi nội bộ (ví dụ `payrollPaymentId`), **không** lấy từ payload.
- Kiểm thử bắt buộc: truy cập chéo tenant phải trả `404`.

**BR-GLB-09 — Đơn vị đo** · P1 · `[SỬA]` `[ĐÃ CHỐT Q-NV-02]`
- Hệ thống dùng `km` cho quãng đường và `kg` cho trọng lượng ở mọi nơi: lưu trữ, tính cước, tính lương, báo cáo.
- Các trường v1 mang tên `*Miles`, `weightLbs` đổi tên thành `*Km`, `weightKg` (ví dụ `plannedDistanceKm`, `actualDistanceKm`, `loadedDistanceKm`, `emptyDistanceKm`, `weightKg`).
- Dữ liệu cũ quy đổi một lần trong migration: 1 mi = 1,609344 km; 1 lb = 0,45359237 kg; quãng đường làm tròn 3 chữ số thập phân. Kế hoạch migration ở Phần XI.

**BR-GLB-10 — Tiền tệ & làm tròn** · `[HIỆN TRẠNG]`
- `VND`/`JPY`/`KRW` = 0 chữ số thập phân; `BHD`/`KWD`/`OMR` = 3; tiền tệ khác = 2; đơn giá = 6; khoảng cách = 3; làm tròn `HALF_UP`.
- Không cộng gộp khác tiền tệ khi thiếu tỷ giá.

**BR-GLB-11 — Chống ghi trùng & tranh chấp đồng thời** · `[HIỆN TRẠNG]` + `[SỬA]`
- Optimistic Locking (`@Version`) cho dữ liệu danh mục và vận hành; khóa dòng `FOR UPDATE` cho phê duyệt tài chính/chi phí/lương.
- `Idempotency-Key` bắt buộc cho: phát hành hóa đơn, phiếu thu, chi lương `[HIỆN TRẠNG]`; tạm ứng, tính phí chờ, đồng bộ chi phí, tính quyết toán, phát hành HĐĐT `[SỬA: mở rộng phạm vi]`.

**BR-GLB-12 — Dữ liệu cá nhân** · P0 · `[SỬA]`
- Số định danh của tài xế lưu nguyên văn; API thường chỉ trả 4 ký tự cuối, chỉ ADMIN xem được bản đầy đủ `[HIỆN TRẠNG]`.
- Mỗi lần xem đầy đủ (`/sensitive`) bắt buộc nhập lý do và ghi vào `pii_access_log(user, driverId, field, reason, at)`. Chủ doanh nghiệp xem được nhật ký này.
- Dữ liệu gửi sang nhà cung cấp AI/LLM bên ngoài phải được tối thiểu hóa: không gửi họ tên, SĐT, số CCCD, số GPLX, số tài khoản; dùng mã định danh nội bộ thay thế. Mỗi lượt gọi ghi lại nhà cung cấp, model và loại dữ liệu đã gửi.
- Áp dụng Luật Bảo vệ dữ liệu cá nhân 91/2025/QH15 (Phụ lục A).

**BR-GLB-13 — Nhật ký thay đổi** · P1 · `[MỚI]`
- Mọi thay đổi trường nghiệp vụ trên Load, Trip, TripStop, chứng từ tài chính, hồ sơ tài xế/xe được lưu `before/after`, người thực hiện, thời điểm và lý do (nếu có).

**BR-GLB-14 — Lưu trữ chứng từ** · P2 · `[MỚI]`
- Chứng từ kế toán (hóa đơn, phiếu thu/chi, bảng lương, chứng từ chi phí, XML/PDF HĐĐT) được lưu trữ theo thời hạn của Luật Kế toán; không có chức năng xóa trong thời hạn lưu trữ. Thời hạn cụ thể do kế toán xác nhận `[CẦN XÁC NHẬN X-02]`.

---

## PHẦN I. TÁC NHÂN, PHÂN QUYỀN & PHÂN TÁCH NHIỆM VỤ

### I.1. Chuỗi giá trị nghiệp vụ `[SỬA]`

```mermaid
flowchart TB
  subgraph L1["1. NGHIỆP VỤ CHÍNH"]
    direction LR
    C1["Tiếp nhận Load"] --> C2["Lập Trip & kiểm tra đủ điều kiện"] --> C3["Thực thi điểm dừng & POD"]
  end
  subgraph L2["2. TÀI CHÍNH & LƯƠNG"]
    direction LR
    F1["Định giá & Thuế"] --> F2["Hóa đơn / Bảng kê & HĐĐT"] --> F2b["Phiếu thu & Công nợ phải thu"]
    F3["Tạm ứng & Chi phí"] --> F4["Sổ chi phí & Lợi nhuận"]
    F6["Công nợ phải trả & Xe thuê ngoài"] --> F4
    F5["Quyết toán tài xế"] --> F7["Bảng lương, Phiếu lương, Chi trả"]
  end
  subgraph L3["3. HỖ TRỢ"]
    direction LR
    S1["Đội xe & Hồ sơ pháp lý xe"]
    S2["Hồ sơ tài xế & Cổng đủ điều kiện"]
    S3["Định mức nhiên liệu"]
    S4["AI Gap & Đề xuất điều phối"]
  end
  subgraph L4["4. NỀN TẢNG"]
    direction LR
    P1["Danh mục"]
    P2["Nhân sự, Vai trò, Đa công ty"]
    P3["Báo cáo, Thông báo, Lark, Xuất kế toán"]
  end
  L1 --> L2
  L3 -.-> L1
  L3 -.-> L2
  L4 -.-> L1
  L4 -.-> L2
  L4 -.-> L3
```

### I.2. Tác nhân `[SỬA]`

| Tác nhân | Loại | Ghi chú |
|---|---|---|
| ADMIN | Người dùng văn phòng | Quản trị hệ thống, người dùng, cấu hình |
| OWNER (Chủ DN / Giám đốc) | Người dùng văn phòng | `[MỚI]` Duyệt vượt hạn mức, duyệt cấp cuối bảng lương, xem nhật ký tự duyệt và truy cập PII |
| DISPATCHER | Người dùng văn phòng | Điều phối, vận hành chuyến |
| ACCOUNTANT | Người dùng văn phòng | Cước, hóa đơn, thu tiền, chi phí, công nợ |
| PAYROLL / PAYROLL_MANAGER | Người dùng văn phòng | Chính sách lương, quyết toán, bảng lương, chi trả |
| Tài xế | **Đối tượng dữ liệu** | `[SỬA]` Không đăng nhập; văn phòng nhập thay mọi thao tác |
| Khách hàng | Đối tượng dữ liệu | Chưa có cổng khách hàng; giá trị nguồn `CUSTOMER_PORTAL` giữ ở dạng dự trữ `[ĐÃ CHỐT Q-NV-19]` |
| Hệ thống ngoài | Tích hợp | Lark, nhà cung cấp HĐĐT, thiết bị giám sát hành trình, ngân hàng/cổng thanh toán, LLM |

### I.3. Ma trận phân quyền `[SỬA]`

Ma trận dưới đây là **mẫu vai trò mặc định**. Tenant có thể tạo `TenantRole` tùy chỉnh (mục 21) nhưng không thể cấu hình để vượt qua quy tắc phân tách nhiệm vụ ở mục I.4 và các quy tắc `BR-GLB`.

| Vai trò | Vận hành | AI | Hồ sơ tài xế | Cước / Hóa đơn / Thu tiền / Chi phí | Quyết toán / Lương | Báo cáo | Quản trị & PII |
|---|---|---|---|---|---|---|---|
| ADMIN | Toàn quyền | Toàn quyền | Toàn quyền | Toàn quyền, chịu maker–checker | Toàn quyền, chịu maker–checker | Toàn bộ | Toàn quyền; xem đầy đủ PII phải nhập lý do |
| OWNER | Xem | Xem | Xem | Duyệt vượt hạn mức | Duyệt cấp cuối, khóa bảng lương | Toàn bộ | Xem nhật ký kiểm toán, tự duyệt, truy cập PII |
| DISPATCHER | Toàn quyền, trừ các trường đã khóa sau chốt giá | Toàn quyền | Hồ sơ vận hành: GPLX, khám SK, chứng chỉ, tai nạn, vi phạm, trạng thái | Tạo phụ phí, yêu cầu tính phí chờ, đề nghị tạm ứng; **không** sửa đầu vào định giá sau chốt giá | Không | Báo cáo vận hành | Không |
| ACCOUNTANT | Xem Load/Trip; sửa Load qua phiếu điều chỉnh; sửa danh mục Khách hàng, Bãi, Container, Tài liệu | Không | Không | Toàn quyền, chịu maker–checker và hạn mức | Xem quyết toán, bảng lương | Tài chính & vận hành | Không |
| PAYROLL / PAYROLL_MANAGER | Xem Trip phục vụ quyết toán | Không | Hợp đồng, bảo hiểm, người phụ thuộc, tài khoản NH (đổi tài khoản phải có người thứ hai duyệt) | Xem chi phí đơn | Toàn quyền, chịu maker–checker | Tài chính, vận hành, lương | Không |
| ~~DRIVER~~ | `[SỬA]` Bỏ vai trò | | | | | | |

### I.4. Ma trận phân tách nhiệm vụ (SoD) `[MỚI]` · P0

| Hành động | Người lập | Người duyệt | Ràng buộc |
|---|---|---|---|
| Chi phí (Expense) | DISPATCHER / ACCOUNTANT | ACCOUNTANT khác người lập | BR-GLB-04, BR-GLB-05 |
| Phụ phí (Accessorial) | DISPATCHER / ACCOUNTANT | ACCOUNTANT / ADMIN khác người lập | BR-ACC-02 |
| Chốt giá có dòng giá thỏa thuận tay | ACCOUNTANT | ACCOUNTANT khác / OWNER | BR-RATE-04 |
| Phát hành hóa đơn chính | ACCOUNTANT | Không cần (đã kiểm soát bằng điều kiện BR-INV-02) | |
| Hóa đơn điều chỉnh giảm / thay thế | ACCOUNTANT | ACCOUNTANT khác / OWNER | BR-INV-09 |
| Đảo phiếu thu, ghi giảm công nợ | ACCOUNTANT | ACCOUNTANT khác / OWNER | BR-AR-05, BR-AR-06 |
| Quyết toán tài xế | PAYROLL | PAYROLL_MANAGER khác người lập | BR-SET-04 |
| Bảng lương | PAYROLL (tính, trình) | PAYROLL_MANAGER (duyệt) → OWNER (khóa) | BR-PAY-05 |
| Lệnh chi lương | PAYROLL (lên lịch) | PAYROLL_MANAGER (gửi lệnh) | BR-PAYOUT-04 |
| Đổi tài khoản NH tài xế | PAYROLL | PAYROLL_MANAGER / OWNER | BR-PAYOUT-02 |
| Tạm ứng chuyến | DISPATCHER / ACCOUNTANT | ACCOUNTANT khác / OWNER | BR-ADV-05 |
| Hóa đơn / phiếu chi nhà cung cấp | ACCOUNTANT | ACCOUNTANT khác / OWNER | BR-AP-03 |
| Bỏ qua cổng đủ điều kiện | DISPATCHER (đề nghị) | ADMIN / OWNER | BR-ELIG-04 |

---

## PHẦN II. NGHIỆP VỤ CHÍNH — VẬN HÀNH VẬN TẢI

### 1. Đơn hàng vận tải (`Load`)

**Mục đích:** Quản lý vòng đời lô hàng từ khi tiếp nhận đến khi chốt tài chính hoặc hủy.

#### 1.1. Chức năng

| Chức năng | Endpoint | Ghi chú |
|---|---|---|
| Tra cứu, lọc | `GET /api/loads` | `[HIỆN TRẠNG]` Lọc theo từ khóa, trạng thái, khách hàng, xe, điều phối viên |
| Xem chi tiết | `GET /api/loads/{id}` | `[HIỆN TRẠNG]` |
| Tạo | `POST /api/loads` | `[SỬA]` Tạo ở `DRAFT`; phát `LoadChangedInternalEvent` để AI Gap kiểm tra |
| Kiểm tra sẵn sàng điều phối | `GET /api/loads/{id}/readiness` | `[MỚI]` `[ĐỀ XUẤT]` Trả danh sách thiếu sót theo BR-LOAD-09 trước khi gắn vào Trip |
| Sửa | `PUT /api/loads/{id}` | `[SỬA]` Chỉ ở `DRAFT`, `ASSIGNED`; các trường bị khóa theo BR-LOAD-04; request không còn trường `status` (F-01) |
| Xóa | `DELETE /api/loads/{id}` | `[SỬA]` Chỉ `DRAFT` chưa liên kết (BR-GLB-01) |
| Hủy | `POST /api/loads/{id}/cancel` | `[MỚI]` `[ĐỀ XUẤT]` BR-LOAD-05 |
| Phiếu điều chỉnh đơn sau giao | `POST /api/loads/{id}/amendments`, `POST /api/load-amendments/{id}/approve` | `[MỚI]` `[ĐỀ XUẤT]` BR-LOAD-01 |
| Ngày lấy hàng nghiệp vụ | `POST /api/loads/{id}/requested-pickup-business-date` | `[SỬA]` BR-LOAD-04 |
| Hàng đợi rủi ro / chưa gán xe | `GET /api/loads/dispatch-board/risk`, `GET /api/loads/dispatch-board/unassigned` | `[HIỆN TRẠNG]`; `[SỬA]` "chưa gán xe" nghĩa là chưa thuộc Trip nào đang hoạt động |
| Timeline | `GET /api/loads/{loadId}/timeline` | `[HIỆN TRẠNG]` `LoadEvent` chỉ thêm mới, không sửa/xóa |

#### 1.2. Máy trạng thái Load `[MỚI]` · P1

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> ASSIGNED: gắn vào Trip (đủ dữ liệu tối thiểu)
  ASSIGNED --> DRAFT: gỡ khỏi Trip chưa xuất bến
  ASSIGNED --> DISPATCHED: Trip xuất bến
  DISPATCHED --> PICKED_UP: điểm lấy hàng DEPARTED
  PICKED_UP --> DELIVERED: mọi điểm giao DEPARTED và có POD
  PICKED_UP --> RETURNED: hoàn hàng
  DELIVERED --> COMPLETED: có hóa đơn chính hiệu lực
  RETURNED --> COMPLETED: đã chốt tài chính
  DRAFT --> CANCELLED
  ASSIGNED --> CANCELLED
  DISPATCHED --> CANCELLED: có lý do, có thể phát sinh phí hủy
```

Ghi chú `[ĐÃ XÁC MINH X-08]`: dùng lại tên trạng thái đang có trong code (`DRAFT`, `ASSIGNED`, `DISPATCHED`, `PICKED_UP`, `DELIVERED`, `CANCELLED`); `COMPLETED`, `RETURNED` là giá trị mới. `DRAFT` nghĩa là chưa thuộc Trip nào. Hiện `loads.status` là chuỗi tự do do client gửi lên khi tạo/sửa (F-01, mục X.4); phải chuyển thành enum `LoadStatus` có ràng buộc `CHECK` và chỉ đổi qua lệnh.

| Từ → Sang | Lệnh | Ai | Điều kiện bắt buộc |
|---|---|---|---|
| `DRAFT → ASSIGNED` | Gắn Load vào Trip | DISPATCHER | BR-LOAD-09: đủ dữ liệu tối thiểu, không còn AI Gap mức `BLOCKING`; Trip ở `PLANNED`; Load chưa thuộc Trip hoạt động khác (BR-LOAD-03) |
| `ASSIGNED → DISPATCHED` | Tự động khi Trip `dispatch` | Hệ thống | Trip qua cổng đủ điều kiện (mục 17.5) |
| `DISPATCHED → PICKED_UP` | Tự động | Hệ thống | Điểm lấy hàng của Load `DEPARTED` với kết quả `PICKED_UP` / `PARTIAL` |
| `PICKED_UP → DELIVERED` | Tự động | Hệ thống | BR-LOAD-06 |
| `DELIVERED → COMPLETED` | Tự động | Hệ thống | Có hóa đơn chính (hoặc dòng bảng kê đã xuất hóa đơn) hiệu lực |
| `* → CANCELLED` | `cancel` | DISPATCHER (trước xuất bến); ACCOUNTANT/ADMIN (sau xuất bến) | BR-LOAD-05 |

#### 1.3. Quy tắc nghiệp vụ

- **BR-LOAD-01** `[SỬA]` · P1 — Load ở `DELIVERED`, `RETURNED`, `COMPLETED`, `CANCELLED` không được sửa trực tiếp (code hiện chưa có kiểm tra này dù v1 mô tả là đã có — F-02, mục X.4). Sai lệch phát hiện sau giao (cân lại, sai địa chỉ, sai số kiện) xử lý bằng **Phiếu điều chỉnh đơn** (`LoadAmendment`): nêu trường thay đổi, giá trị cũ/mới, lý do, chứng từ; ACCOUNTANT duyệt theo BR-GLB-04. Nếu trường thay đổi là đầu vào định giá, ảnh chụp định giá chuyển `STALE` (BR-RATE-01).
- **BR-LOAD-02** `[SỬA]` · P1 — Load không gán xe trực tiếp. Xe và tài xế lấy từ Trip mà Load thuộc về; trường `assignedTruck` trên Load trở thành giá trị dẫn xuất chỉ đọc. Gắn Load vào Trip thì Load chuyển `ASSIGNED`.
- **BR-LOAD-03** `[SỬA]` · P1 — Một Load chỉ thuộc tối đa 1 Trip đang hoạt động (`PLANNED`, `ACTIVE`, `IN_PROGRESS`). Một Trip được chở nhiều Load. Quy tắc này thay cho quy tắc v1 "xe không được có đơn hoạt động khác". Trung chuyển (1 đơn qua 2 xe) chưa hỗ trợ `[ĐÃ CHỐT Q-NV-20]`.
- **BR-LOAD-04** `[MỚI]` · P0 — Đầu vào định giá (ngày lấy hàng nghiệp vụ `requestedPickupBusinessDate`, khách hàng, điểm lấy/giao, trọng lượng, loại hàng, cờ hàng nguy hiểm):
  - Trước khi có ảnh chụp định giá `ACCEPTED`: ADMIN, ACCOUNTANT, DISPATCHER được sửa, kèm nguồn gốc.
  - Sau khi có ảnh chụp `ACCEPTED`: chỉ ACCOUNTANT/ADMIN được sửa, lý do bắt buộc; ảnh chụp chuyển `STALE` và phải định giá lại trước khi xuất hóa đơn.
  - Sau khi hóa đơn chính đã phát hành: không cho sửa; chênh lệch giá xử lý bằng hóa đơn điều chỉnh.
- **BR-LOAD-05** `[MỚI]` · P1 — Hủy Load:
  - Không hủy nếu có hóa đơn chính hiệu lực chưa được điều chỉnh giảm toàn bộ.
  - Sau khi Trip xuất bến: lý do bắt buộc; các điểm dừng của Load trên Trip chuyển `SKIPPED`; có thể tạo phụ phí hủy chuyến theo hợp đồng `[ĐÃ CHỐT Q-NV-21]`.
  - Chi phí đã phát sinh giữ nguyên trong sổ chi phí của Load, không bị void theo.
- **BR-LOAD-06** `[MỚI]` · P0 — Load chỉ `DELIVERED` khi mọi điểm giao của Load đã `DEPARTED` với kết quả `DELIVERED` hoặc `PARTIAL`, và mỗi điểm giao có POD hợp lệ (mục 2.5). Kết quả `PARTIAL` tự động tạo ngoại lệ `SHORTAGE`.
- **BR-LOAD-07** `[MỚI]` — Không xóa Load ngoài `DRAFT` chưa liên kết (BR-GLB-01).
- **BR-LOAD-08** `[HIỆN TRẠNG]` — Optimistic Locking, trả `409 VERSION_CONFLICT`.
- **BR-LOAD-09** `[MỚI]` · P1 — Dữ liệu tối thiểu để được gắn vào Trip (`DRAFT → ASSIGNED`): khách hàng; điểm lấy và điểm giao có địa chỉ + tọa độ; khung giờ hẹn; loại hàng; trọng lượng (kg); cờ hàng nguy hiểm (và nhóm hàng nếu có). Thiếu thì AI Gap tạo gap mức `BLOCKING`.

#### 1.4. Tiêu chí nghiệm thu (mẫu)

- AC-LOAD-01: DISPATCHER đổi ngày lấy hàng của Load đã có ảnh chụp `ACCEPTED` → trả `403`.
- AC-LOAD-02: Hủy Load có hóa đơn `ISSUED` chưa điều chỉnh → trả `409 LOAD_HAS_ACTIVE_INVOICE`.
- AC-LOAD-03: Gắn Load đang thuộc Trip `ACTIVE` vào Trip thứ hai → trả `409 LOAD_ON_ANOTHER_TRIP`.
- AC-LOAD-04: Chuyển Load sang `DELIVERED` khi điểm giao chưa có POD → trả `409 POD_REQUIRED`.

---

### 2. Chuyến xe (`Trip`), Điểm dừng (`TripStop`) & Thực thi hiện trường

**Mục đích:** Tổ chức hành trình của một xe qua nhiều điểm dừng, phân công tài xế và ghi nhận thực tế có bằng chứng.

#### 2.1. Chức năng

| Chức năng | Endpoint | Ghi chú |
|---|---|---|
| CRUD chuyến | `GET/POST/PUT /api/trips` | `[HIỆN TRẠNG]` Lưu quãng đường kế hoạch, thực tế, có hàng, rỗng; `[SỬA]` đổi tên trường theo BR-GLB-09 |
| Xóa chuyến | `DELETE /api/trips/{id}` | `[SỬA]` Chỉ `PLANNED`, chưa có phân công tài xế và chưa có điểm dừng nào được thực hiện |
| Xuất bến / Hoàn thành / Hủy | `POST /api/trips/{id}/dispatch`, `/complete`, `/cancel` | `[MỚI]` `[ĐỀ XUẤT]` |
| Phân công tài xế | `GET/POST /api/trips/{tripId}/drivers`, `POST /api/trips/{tripId}/drivers/{assignmentId}/unassign` | `[HIỆN TRẠNG]`; `[SỬA]` mọi lần gán đi qua cổng đủ điều kiện |
| Danh sách điểm dừng | `GET /api/trips/{tripId}/stops` | `[HIỆN TRẠNG]` Thứ tự `order ASC` |
| Thao tác hiện trường | `POST /api/trip-stops/{id}/arrive`, `/start-service`, `/complete-service`, `/depart` | `[SỬA]` Nhận thêm `occurredAt`, `source`, `reason`, `evidenceDocumentIds` |
| Bỏ qua điểm dừng | `POST /api/trip-stops/{id}/skip` | `[MỚI]` Lý do bắt buộc |
| Điều chỉnh mốc giờ | `POST /api/trip-stops/{id}/time-corrections`, `POST /api/time-corrections/{id}/approve` | `[MỚI]` BR-GLB-06 |
| POD | `POST /api/trip-stops/{id}/pod` | `[MỚI]` Mục 2.5 |

#### 2.2. Máy trạng thái Trip `[MỚI]` · P1

```mermaid
stateDiagram-v2
  [*] --> PLANNED
  PLANNED --> ACTIVE: dispatch (qua cổng đủ điều kiện)
  ACTIVE --> IN_PROGRESS: điểm dừng đầu tiên ARRIVED
  IN_PROGRESS --> COMPLETED: complete
  PLANNED --> CANCELLED: cancel
  ACTIVE --> CANCELLED: cancel (lý do bắt buộc)
```

Ghi chú `[ĐÃ XÁC MINH X-08]`: giữ tên trạng thái đang có trong code (`PLANNED`, `ACTIVE`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`; `GET /api/meta/enums`, giá trị khác bị từ chối `400 ENUM_VALUE_INVALID`). `trips.status` hiện vẫn do client gửi; chuyển thành enum `TripStatus` và chỉ đổi qua 3 lệnh dưới đây.

| Lệnh | Điều kiện |
|---|---|
| `dispatch` | Có xe; có đúng 1 tài xế `PRIMARY` hiệu lực (trừ Trip `SUBCONTRACT`, mục 28); cổng đủ điều kiện trả `PASS`, hoặc `WARN` đã được xác nhận, hoặc `BLOCK` đã được duyệt bỏ qua; thứ tự điểm dừng hợp lệ (lấy trước giao cùng Load); tổng tải ≤ tải trọng cho phép; xe không có Trip khác đang `ACTIVE`/`IN_PROGRESS`. Ghi `dispatchedAt`. |
| `complete` | Mọi điểm dừng `DEPARTED` hoặc `SKIPPED`; đã nhập quãng đường thực tế (nguồn: thiết bị giám sát hành trình / công-tơ-mét / nhập tay có lý do); quãng đường có hàng + quãng đường rỗng = quãng đường thực tế (sai số cho phép theo tham số T-08, mặc định 2%). Ghi `completedAt`. |
| `cancel` | Chưa có điểm dừng nào từ `SERVICE_STARTED` trở đi; nếu đã có thì chỉ được `complete` với các điểm còn lại `SKIPPED`. Ghi `cancelledAt` và lý do. |

#### 2.3. Phân công tài xế

- **BR-TRIP-01** `[HIỆN TRẠNG]` — Không gán/đổi tài xế trên Trip `COMPLETED` hoặc `CANCELLED`.
- **BR-TRIP-03** `[MỚI]` · P0 — Mọi lần gán tài xế hoặc đổi xe trên Trip phải gọi cổng đủ điều kiện (mục 17.5), và kiểm tra lại lần nữa khi `dispatch`.
- **BR-TRIP-04** `[MỚI]` · P1 — Trip là **nguồn sự thật duy nhất** cho xe và tài xế thực hiện. Tài xế chính/phụ gắn trên Truck chỉ là gợi ý mặc định khi lập Trip; `AiDispatchDecision` chỉ là đề xuất.
- **BR-TRIP-05** `[MỚI]` · P1 — Lái đôi (`TEAM`) và thay ca (`RELIEF`): quãng đường tính lương cho từng phân công xác định theo `teamSplitRule` của chính sách lương (BR-DPP-03). Với `RELIEF`, mặc định là phần chạy trong khoảng `effectiveFrom–effectiveTo`.
- **BR-TRIP-06** `[MỚI]` · P1 — Không phân công một tài xế vào 2 Trip có khoảng thời gian dự kiến chồng nhau.
- **BR-TRIP-07** `[MỚI]` · P1 — Thời gian lái tuân theo quy định Việt Nam hiện hành (mục 17.5, kiểm tra số 7). Kế hoạch chuyến dài phải có điểm dừng nghỉ (`break`) đáp ứng giới hạn lái liên tục.
- Ghi chú: BR-TRIP-02 của v1 chuyển thành BR-STOP-01.

#### 2.4. Máy trạng thái TripStop `[SỬA]`

```mermaid
stateDiagram-v2
  [*] --> PENDING
  PENDING --> EN_ROUTE
  PENDING --> ARRIVED
  EN_ROUTE --> ARRIVED
  ARRIVED --> SERVICE_STARTED
  SERVICE_STARTED --> SERVICE_COMPLETED
  SERVICE_COMPLETED --> DEPARTED
  PENDING --> SKIPPED: skip (lý do)
  EN_ROUTE --> SKIPPED: skip (lý do)
```

Kết quả (`outcome`) bắt buộc khi `DEPARTED`:

| Loại điểm | Kết quả hợp lệ | Tác động |
|---|---|---|
| `pickup` | `PICKED_UP`, `PARTIAL`, `NOT_READY` (hàng chưa sẵn sàng) | `PARTIAL` / `NOT_READY` → tạo ngoại lệ |
| `delivery` | `DELIVERED`, `PARTIAL`, `REFUSED` (khách từ chối), `FAILED` (không giao được) | `PARTIAL` / `REFUSED` / `FAILED` → tạo ngoại lệ; `REFUSED` / `FAILED` → Load có thể sang `RETURNED` |
| `break`, `terminal` | `DONE` | Không |

- **BR-STOP-01** (= BR-TRIP-02 v1) `[HIỆN TRẠNG]` — Trạng thái điểm dừng chuyển một chiều, tuần tự, không nhảy bước.
- **BR-STOP-02** `[MỚI]` · P1 — Điểm dừng thứ *n* chỉ được `ARRIVED` khi các điểm trước đó đã `DEPARTED` hoặc `SKIPPED`. Muốn đi khác thứ tự thì phải sắp lại thứ tự (mục 3.4) hoặc nhập lý do.
- **BR-STOP-03** `[MỚI]` · P1 — Điểm dừng đầu tiên chỉ được `ARRIVED` khi Trip đã `ACTIVE`.
- **BR-STOP-04** `[MỚI]` · P0 — Mỗi thao tác ghi mốc giờ theo BR-GLB-06, ưu tiên nguồn `GPS_TRACKER`. Mốc giờ nhập tay tại điểm dừng có phát sinh phí chờ phải có chứng từ (ảnh biên bản có giờ, xác nhận của khách).
- **BR-STOP-05** `[HIỆN TRẠNG]` — `dwellMinutes = departedAt − arrivedAt`, tính trên `occurredAt`.
- **BR-STOP-06** `[MỚI]` · P0 — Điểm giao có kết quả `DELIVERED` / `PARTIAL` bắt buộc có POD (mục 2.5) trước khi `DEPARTED`.

#### 2.5. Bằng chứng giao hàng (POD) `[MỚI]` · P0

- Thực thể `ProofOfDelivery`: `loadId`, `stopId`, tên người nhận, chức vụ/đơn vị (nếu có), thời điểm ký, số lượng/trọng lượng thực giao, ghi chú hư hỏng/thiếu, tài liệu đính kèm (ảnh biên bản giao nhận có chữ ký, ảnh hàng).
- POD đã xác nhận là bất biến. Sai sót xử lý bằng POD bổ sung kèm lý do.
- POD là điều kiện để Load `DELIVERED` (BR-LOAD-06) và để phát hành hóa đơn (BR-INV-02).

---

### 3. Tối ưu lộ trình (`Route Optimization`)

#### 3.1. Hiện trạng `[HIỆN TRẠNG]`

- `POST /api/trips/{tripId}/route-preview`: mục tiêu `MIN_DURATION` (mặc định) / `MIN_DISTANCE`, `departureAt`, `serviceMinutesPerStop` (0–240), `respectTimeWindows` (mặc định `true`).
- Ma trận khoảng cách/thời gian OSRM bất đối xứng, không dùng Haversine dự phòng. Trả `503` khi OSRM chưa cấu hình, `502` khi lỗi kết nối. Tối đa 25 điểm ma trận / 20 điểm dừng tối ưu.
- `n ≤ 8`: Depth-First Branch-and-Bound → `EXACT_OPTIMAL`. `8 < n ≤ 20`: Nearest-Feasible Greedy + Bounded 2-opt (≤ 100 vòng, ≤ 2000 ms) → `HEURISTIC_GREEDY_2OPT`.
- Ràng buộc cứng: lấy trước giao cùng Load; tải trọng; khung giờ hẹn (`TIME_WINDOW_MISSED`); giữ nguyên điểm đã khóa; `STOP_UNREACHABLE`; hàng nguy hiểm cần xe có biển báo (`HAZMAT_TRUCK_NOT_PLACARDED`).
- Trả về `proposedOrder`, ETA từng điểm, tổng quãng đường/thời gian chạy/chờ/phục vụ, mã chẩn đoán, `fingerprint` SHA-256. API chỉ đọc.

#### 3.2. Ràng buộc bổ sung `[MỚI]`

- **BR-ROUTE-01** · P2 — Sức chứa ngoài trọng lượng: thể tích (m³), số pallet, loại thùng/container `[ĐỀ XUẤT]`.
- **BR-ROUTE-02** · P1 — Giờ cấm xe tải theo khu vực (nội đô Hà Nội, TP.HCM…): bảng `TruckRestrictionZone` (vùng, khung giờ, tải trọng áp dụng). Khi chưa có dữ liệu vùng cấm cho khu vực của chuyến, kết quả phải gắn cảnh báo `RESTRICTION_NOT_CHECKED` và không được trình bày là "khả thi tối ưu".
- **BR-ROUTE-03** · P1 — Lộ trình dự kiến vượt giới hạn lái liên tục (theo quy định hiện hành) mà không có điểm nghỉ → cảnh báo `DRIVING_TIME_LIMIT`.

#### 3.3. Phạm vi dùng dữ liệu OSRM

- OSRM chỉ dùng để **lập kế hoạch**. Quãng đường thực tế dùng tính cước/lương lấy theo BR-RATE-02 và lệnh `complete` của Trip, không lấy từ OSRM.

#### 3.4. Áp dụng lộ trình `[MỚI]` `[ĐỀ XUẤT]` · P2

- `POST /api/trips/{tripId}/route-apply` kèm `fingerprint` từ bản xem trước.
- Chỉ áp dụng khi `fingerprint` khớp trạng thái hiện tại của các điểm dừng (không ai thay đổi điểm dừng kể từ lúc xem trước); chỉ sắp lại điểm `PENDING`; Trip phải ở `PLANNED` hoặc `ACTIVE`; ghi nhật ký thứ tự cũ/mới.
- Làm `route-apply` cho 1 xe trước; bài toán nhiều xe (Multi-Vehicle VRP) để giai đoạn sau `[ĐÃ CHỐT Q-NV-18]`.

---

### 4. Kiểm định hàng hóa (`Inspection`) & Ngoại lệ (`Exception`)

#### 4.1. Biên bản kiểm định `[SỬA]`

- `GET/POST/PUT /api/inspections` `[HIỆN TRẠNG]`; `DELETE` chỉ cho bản `DRAFT` `[SỬA]`.
- **BR-INSP-01** · P0 — Biên bản có 2 trạng thái `DRAFT → CONFIRMED`. Sau `CONFIRMED` là bất biến; bổ sung bằng biên bản mới tham chiếu biên bản cũ.
- **BR-INSP-02** · P1 — Ngoại lệ loại `DAMAGE` hoặc `SHORTAGE` phải có ít nhất 1 biên bản kiểm định `CONFIRMED` trước khi đóng.

#### 4.2. Ngoại lệ — máy trạng thái `[MỚI]` · P1

```mermaid
stateDiagram-v2
  [*] --> OPEN
  OPEN --> IN_PROGRESS: nhận xử lý
  IN_PROGRESS --> RESOLVED: có phương án xử lý
  RESOLVED --> CLOSED: đã quy trách nhiệm và chốt tác động tài chính
  RESOLVED --> IN_PROGRESS: mở lại
```

Ghi chú `[ĐÃ XÁC MINH X-08]`: bảng `load_exceptions` hiện chưa có cột trạng thái (đang coi là mở khi `resolved_at IS NULL`). Thêm cột `status`; migration: `resolved_at IS NULL` → `OPEN`, còn lại → `CLOSED`.

| Trường | Giá trị |
|---|---|
| `type` | `DELAY`, `DAMAGE`, `SHORTAGE`, `REFUSED`, `DELIVERY_FAILED`, `NOT_READY`, `ACCIDENT`, `BREAKDOWN`, `DOCUMENT_MISSING`, `FUEL_VARIANCE`, `OTHER` |
| `responsibility` | `CUSTOMER`, `DRIVER`, `COMPANY`, `THIRD_PARTY`, `FORCE_MAJEURE`, `UNDETERMINED` |
| `assignee`, `dueAt` | Người xử lý; hạn xử lý theo SLA cấu hình cho từng loại |
| `resolutionCode`, `resolutionNote` | Kết quả xử lý |
| `financialImpacts` | Liên kết phụ phí, chi phí, hóa đơn điều chỉnh, khoản bồi thường |

- **BR-EXC-01** · P1 — Chỉ được `CLOSED` khi đã có `responsibility ≠ UNDETERMINED` và `resolutionCode`.
- **BR-EXC-02** `[HIỆN TRẠNG]` — Ngoại lệ chưa đóng đưa Load vào hàng đợi rủi ro (`GET /api/loads/dispatch-board/risk`) và báo cáo `GET /api/reports/operations/exceptions-summary`.
- **BR-EXC-03** · P1 — Ngoại lệ quá `dueAt` → thông báo cho người xử lý và DISPATCHER phụ trách.
- **BR-EXC-04** · P1 — Xếp hạng tài xế chỉ tính ngoại lệ có `responsibility = DRIVER` (BR-RPT-05).

---

## PHẦN III. NGHIỆP VỤ TÀI CHÍNH

### 5. Định giá cước (`Rating`)

#### 5.1. Chức năng `[HIỆN TRẠNG]`

| Chức năng | Endpoint |
|---|---|
| Hợp đồng cước có phiên bản | `POST /api/rating/contracts`, `POST /api/rating/contracts/{id}/versions`, `GET /api/rating/contracts/{id}/versions/{version}` |
| Quy tắc cước có phiên bản | `POST /api/rating/rules`, `POST /api/rating/rules/{id}/versions`, `GET /api/rating/rules/{id}/versions/{version}` (đơn giá nền, cơ sở quãng đường, cước tối thiểu/tối đa, phụ phí nhiên liệu, chính sách làm tròn) |
| Quãng đường tính cước | `POST /api/loads/{id}/rating/contract-mileage` |
| Xem trước / Chốt | `POST /api/loads/{id}/rating/preview`, `POST /api/loads/{id}/rating/accept` |
| Tra cứu ảnh chụp | `GET /api/rating/snapshots/{id}` |

Quy tắc v1 giữ nguyên: không đổi khách hàng giữa các phiên bản hợp đồng; chặn ghi đè phiên bản cũ bằng `409`.

#### 5.2. Trạng thái ảnh chụp định giá `[MỚI]` · P0

| Trạng thái | Ý nghĩa |
|---|---|
| `ACCEPTED` | Ảnh chụp đang hiệu lực, `inputHash` khớp dữ liệu hiện tại của Load |
| `STALE` | Đầu vào định giá đã đổi sau khi chốt; **không** được dùng để xuất hóa đơn |
| `SUPERSEDED` | Đã có ảnh chụp mới thay thế |

#### 5.3. Quy tắc

- **BR-RATE-01** · P0 — Mỗi Load có tối đa 1 ảnh chụp `ACCEPTED`. Khi đầu vào định giá thay đổi (BR-LOAD-04, BR-LOAD-01) hoặc quãng đường tính cước bị sửa (BR-RATE-02), ảnh chụp chuyển `STALE`. Chốt ảnh chụp mới thì ảnh chụp cũ chuyển `SUPERSEDED`.
- **BR-RATE-02** `[SỬA]` · P1 — Quãng đường tính cước bất biến theo bản ghi. Sửa nghĩa là tạo bản ghi mới thay thế: lý do bắt buộc, ACCOUNTANT thực hiện, ảnh chụp liên quan chuyển `STALE`. Hợp đồng quy định nguồn quãng đường: bảng cự ly tuyến, OSRM tại thời điểm chốt, hoặc quãng đường thực tế của Trip.
- **BR-RATE-03** `[MỚI]` · P1 — Phụ phí nhiên liệu / bù giá dầu: hợp đồng quy định cơ chế (theo bậc giá dầu hoặc tỷ lệ %), chỉ số tham chiếu (giá dầu diesel theo kỳ điều hành) và ngày áp dụng (ngày lấy hàng nghiệp vụ). Bảng `FuelPriceIndex(effectiveFrom, product, price)` có phiên bản. Thiếu chỉ số hiệu lực → chặn chốt giá, không tự đoán.
- **BR-RATE-04** `[MỚI]` · P1 — Giá thỏa thuận theo chuyến (giá spot): cho phép dòng cước `MANUAL_QUOTE` với số tiền thỏa thuận, kèm chứng từ khách xác nhận (email, tin nhắn, báo giá đã ký). Chốt ảnh chụp có dòng `MANUAL_QUOTE` cần người duyệt khác người lập (BR-GLB-04).
- **BR-RATE-05** `[MỚI]` · P0 — Phụ phí đưa vào định giá chỉ gồm phụ phí `APPROVED`, phía thu khách, chưa bị tiêu thụ (BR-GLB-03).
- **BR-RATE-06** `[MỚI]` — Không chốt giá cho Load `CANCELLED`, trừ khi hợp đồng có phí hủy; khi đó chỉ chốt dòng phí hủy.

---

### 6. Thuế & Hóa đơn

#### 6.1. Phạm vi `[SỬA]`

Hệ thống có **hai lớp** chứng từ:

1. **Chứng từ thu cước nội bộ**: `Invoice` (v1) và `BillingStatement` (bảng kê kỳ, `[MỚI]`). Đây là căn cứ đối soát với khách và tính công nợ.
2. **Hóa đơn điện tử pháp lý**: `EInvoice` `[MỚI]`, phát hành qua nhà cung cấp dịch vụ HĐĐT (nhà cung cấp đã chọn: **Viettel S-Invoice** `[ĐÃ CHỐT X-07]`; thiết kế qua adapter để có thể đổi nhà cung cấp sau này). Mẫu số, ký hiệu, số hóa đơn, mã của cơ quan thuế (nếu có) **do nhà cung cấp trả về**, hệ thống không tự sinh.

Trạng thái `ISSUED` nội bộ chỉ có nghĩa "đã khóa nội dung và đã gửi phát hành". Hóa đơn chỉ được coi là phát hành hợp lệ khi `EInvoice.status = ISSUED`.

#### 6.2. Thuế `[SỬA]`

- **BR-TAX-01** `[HIỆN TRẠNG]` — Không bao giờ tự đoán thuế suất.
- **BR-TAX-02** `[MỚI]` · P1 — Thuế GTGT xác định theo **bảng thuế suất có hiệu lực theo ngày** (`TaxRateTable`: mã dịch vụ, thuế suất, `effectiveFrom/To`, căn cứ văn bản). Chính sách giảm thuế theo từng thời kỳ được cấu hình thành phiên bản mới; kế toán chịu trách nhiệm cập nhật. Thiếu thuế suất hiệu lực cho ngày hóa đơn → chặn phát hành. Thuế suất xác định theo **ngày lập hóa đơn**. Dữ liệu khởi tạo `[ĐÃ XÁC MINH X-03]`:

  | Mã dịch vụ | Thuế suất | Hiệu lực | Căn cứ |
  |---|---|---|---|
  | `FREIGHT_ROAD` (cước vận tải hàng hóa đường bộ và phụ phí đi kèm) | 8% | 01/7/2025 – 31/12/2026 | Nghị quyết 204/2025/QH15, Nghị định 174/2025/NĐ-CP |
  | `FREIGHT_ROAD` | 10% | Từ 01/01/2027, khi chưa có văn bản gia hạn | Luật Thuế GTGT 48/2024/QH15 |

  **Lưu ý vận hành:** hóa đơn lập từ ngày 01/01/2027 phải dùng 10%. Nếu Quốc hội gia hạn giảm thuế, kế toán thêm phiên bản mới vào bảng; không sửa phiên bản cũ.
- **BR-TAX-03** `[SỬA]` — `TaxAssessment` hiện có (chỉ thêm mới, `POST/GET /api/invoices/tax-assessments`) được giữ làm **bản ghi kết quả áp thuế** cho từng Load/hóa đơn: thuế suất lấy từ `TaxRateTable` (BR-TAX-02), không còn nhập tay theo `jurisdiction`. Quyết định thuế `REQUIRED` gắn `assessmentId` khớp tổng thuế từng dòng; `NOT_REQUIRED` (dịch vụ không chịu thuế) kèm mã lý do và mô tả kiểm toán.
- **BR-TAX-04** `[MỚI]` — Thuế tính và làm tròn ở cấp dòng; tổng thuế hóa đơn = tổng thuế các dòng.

#### 6.3. Hai chế độ xuất hóa đơn `[MỚI]` · P1

Cấu hình theo khách hàng (`Customer.billingMode`); khách hàng mới mặc định `PERIOD_STATEMENT` theo tháng `[ĐÃ CHỐT Q-NV-04]`:

- `PER_LOAD`: mỗi Load một hóa đơn chính (luồng v1).
- `PERIOD_STATEMENT`: cuối kỳ lập **bảng kê đối soát cước** gồm nhiều Load và phụ phí → gửi khách → khách xác nhận → xuất **một** hóa đơn cho cả bảng kê.

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> SENT_TO_CUSTOMER: gửi khách đối soát
  SENT_TO_CUSTOMER --> DISPUTED: khách khiếu nại dòng
  DISPUTED --> DRAFT: sửa hoặc loại dòng
  SENT_TO_CUSTOMER --> CONFIRMED: khách xác nhận (có chứng từ)
  CONFIRMED --> INVOICED: đã xuất hóa đơn
  DRAFT --> CANCELLED
```

- **BR-STMT-01** · P1 — Mỗi Load/phụ phí chỉ thuộc 1 bảng kê hiệu lực (BR-GLB-03). Load đưa vào bảng kê phải ở `DELIVERED` hoặc `RETURNED` và có ảnh chụp định giá `ACCEPTED`.
- **BR-STMT-02** · P1 — Bảng kê `CONFIRMED` là bất biến. Dòng bị khách khiếu nại sau khi đã xác nhận xử lý bằng điều chỉnh ở kỳ sau hoặc hóa đơn điều chỉnh.

#### 6.4. Phát hành hóa đơn `[SỬA]`

- Billing (`/api/invoices/billing`) `[HIỆN TRẠNG]`: `POST /primary`, `POST /{id}/regenerate`, `POST /{id}/issue`, `POST /{id}/supplemental`, `POST /{id}/credit`, `POST /{id}/rebill`, `GET /{id}`.
- Thêm `[MỚI]`: `POST /api/invoices/billing/from-statement/{statementId}`.
- Danh sách và dòng hóa đơn `[HIỆN TRẠNG]`: `GET /api/invoices`, `GET /api/invoices/{id}`, `GET /api/invoices/{id}/lines`.
- `POST /api/invoices`, `PUT /api/invoices/{id}`, `DELETE /api/invoices/{id}` **bị gỡ** `[SỬA]` (BR-GLB-02).

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> DRAFT: regenerate
  DRAFT --> CANCELLED: bỏ bản nháp
  DRAFT --> ISSUED: issue (khóa nội dung, gửi phát hành HĐĐT)
  ISSUED --> SENT: đã gửi khách
  ISSUED --> PARTIALLY_PAID
  SENT --> PARTIALLY_PAID
  ISSUED --> PAID
  SENT --> PAID
  PARTIALLY_PAID --> PAID
  ISSUED --> REPLACED: có hóa đơn thay thế hiệu lực
  SENT --> REPLACED
  PARTIALLY_PAID --> REPLACED
```

Ghi chú `[ĐÃ XÁC MINH X-08]`: dùng enum `InvoiceStatus` hiện có. `CANCELLED` chỉ hợp lệ khi đi từ `DRAFT` (bỏ nháp; không hủy hóa đơn đã phát hành); `REPLACED` là giá trị mới. Ba giá trị `PENDING_APPROVAL`, `APPROVED`, `REJECTED` là di sản của hóa đơn lương cũ, cấm dùng cho hóa đơn khách hàng. `InvoiceStatus.fromString()` hiện trả `DRAFT` khi gặp giá trị lạ (F-03) — phải đổi thành báo lỗi.

- **BR-INV-01** (= BR-INVOICE-01 v1) `[SỬA]` · P1 — Hóa đơn tính vào doanh thu khi ở `ISSUED`, `SENT`, `PARTIALLY_PAID`, `PAID` **và** `EInvoice.status = ISSUED`. Doanh thu ròng = hóa đơn hiệu lực + điều chỉnh tăng − điều chỉnh giảm. Hóa đơn `REPLACED` không tính; hóa đơn thay thế được tính.
- **BR-INV-02** `[MỚI]` · P0 — Điều kiện tạo hóa đơn chính (`PER_LOAD`):
  1. Load `DELIVERED` (hoặc `RETURNED` có phí theo hợp đồng) và có POD.
  2. Ảnh chụp định giá `ACCEPTED` (không `STALE`).
  3. Có quyết định thuế hợp lệ (BR-TAX-02 hoặc BR-TAX-03).
  4. Khách hàng có đủ thông tin xuất hóa đơn: tên pháp lý, MST (nếu là tổ chức), địa chỉ, email nhận HĐĐT.
  5. Load chưa có hóa đơn chính hiệu lực (BR-GLB-03).
  6. Có `idempotencyKey`.
- **BR-INV-03** `[MỚI]` · P0 — Phụ phí `APPROVED` phát sinh **sau** khi hóa đơn chính đã phát hành thì lập hóa đơn bổ sung (`supplemental`). Phụ phí được đánh dấu đã tiêu thụ và không được đưa lại vào hóa đơn khác, kể cả khi `rebill`.
- **BR-INV-04** `[HIỆN TRẠNG]` — Trần điều chỉnh giảm: tổng điều chỉnh giảm không vượt giá trị hóa đơn gốc (sau các điều chỉnh tăng).
- **BR-INV-05** `[MỚI]` · P1 — Hạn thanh toán: `dueDate = invoiceDate + paymentTermDays` (lấy từ hợp đồng cước, không có thì lấy từ khách hàng). Báo cáo tuổi nợ tính theo `dueDate`.
- **BR-INV-06** `[MỚI]` — `SENT` được đặt khi nhà cung cấp HĐĐT báo đã gửi email cho khách thành công, hoặc khi kế toán xác nhận đã gửi (ghi kênh gửi).
- **BR-INV-07** `[MỚI]` · P1 — Khi hóa đơn bị thay thế, các phân bổ thanh toán đang hiệu lực trên hóa đơn cũ chuyển sang hóa đơn thay thế. Phần vượt giá trị hóa đơn thay thế chuyển thành tiền chưa phân bổ của khách (mục 7).

#### 6.5. Xử lý sai sót hóa đơn `[SỬA]` · P0

Ánh xạ nghiệp vụ v1 sang quy định hóa đơn điện tử Việt Nam:

| Nghiệp vụ v1 | Theo quy định Việt Nam | Khi dùng |
|---|---|---|
| `credit` | **Hóa đơn điều chỉnh giảm** | Sai số tiền/thuế suất theo hướng giảm; giảm giá sau bán; khiếu nại của khách được chấp nhận |
| `supplemental` | **Hóa đơn điều chỉnh tăng** (nếu điều chỉnh dịch vụ đã xuất) hoặc **hóa đơn mới** (nếu là dịch vụ phát sinh thêm) | Phụ phí phát sinh sau hóa đơn chính |
| `rebill` | **Hóa đơn thay thế** | Sai thông tin quan trọng (MST, số tiền, thuế suất…) cần thay toàn bộ |
| Xóa / hủy hóa đơn đã phát hành | **Không cho phép** | Không áp dụng |

- **BR-INV-08** · P0 — Hóa đơn điều chỉnh/thay thế phải tham chiếu hóa đơn gốc (mẫu số, ký hiệu, số, ngày) và lưu kèm chứng từ đi kèm theo quy định hiện hành (thỏa thuận với người mua, thông báo sai sót…). Mẫu chứng từ theo hướng dẫn của Viettel S-Invoice `[ĐÃ CHỐT Q-NV-22, X-07]`.
- **BR-INV-09** · P1 — Kế toán quyết định chọn điều chỉnh hay thay thế; người duyệt khác người lập (BR-GLB-04).

#### 6.6. Tích hợp HĐĐT `[MỚI]` `[ĐỀ XUẤT]` · P1

- Nhà cung cấp: **Viettel S-Invoice** `[ĐÃ CHỐT X-07]`. Cài đặt `ViettelSInvoiceAdapter` theo interface chung `EInvoiceProvider`.
- Môi trường: tài liệu tích hợp công khai của bên thứ ba ghi máy chủ thử nghiệm `https://demo-sinvoice.viettel.vn:8443` và máy chủ thật `https://api-sinvoice.viettel.vn:443`. Khi triển khai, dùng địa chỉ, tài khoản API và tài liệu webservice do Viettel cấp theo hợp đồng.
- Nghiệp vụ gọi qua API: phát hành; lập hóa đơn thay thế; lập hóa đơn điều chỉnh (thông tin, giá trị); tải XML/PDF; lấy danh sách mẫu số – ký hiệu theo MST. Ký số bằng HSM / Cloud CA của Viettel.
- **Không** gọi chức năng hủy hóa đơn của API với hóa đơn đã phát hành (mục 6.5).
- Mẫu số, ký hiệu được đăng ký trên cổng S-Invoice theo Nghị định 70/2025; hệ thống chỉ lưu và chọn, không tự đặt.
- Viettel S-Invoice cũng phát hành chứng từ khấu trừ thuế TNCN điện tử; dùng cho BR-PAY-04 `[ĐỀ XUẤT]`.
- Cấu hình (tài khoản API, MST, mẫu số, ký hiệu) lưu theo từng công ty; mật khẩu và khóa được mã hóa AES-GCM theo cách `TenantCredentialCipher` đang làm với mật khẩu database của tenant.
- `EInvoice`: `invoiceId`, `provider`, `templateCode` (mẫu số), `series` (ký hiệu), `number`, `taxAuthorityCode`, `issuedAt`, `status` (`PENDING`, `ISSUED`, `ERROR`), `xmlDocumentId`, `pdfDocumentId`, `lastError`.
- Lệnh gửi phát hành có `idempotencyKey` theo `invoiceId`. Lỗi tạm thời → thử lại có giới hạn. Lỗi nghiệp vụ → `ERROR`, hiển thị cho kế toán, không tự sửa nội dung.
- Lưu XML và PDF do nhà cung cấp trả về (BR-GLB-14).

---

### 7. Thu tiền & công nợ phải thu (`Receipt & AR`) `[SỬA lớn]`

**Mục đích:** Ghi nhận đúng dòng tiền thực tế (kể cả trả gộp, trả thiếu do phí ngân hàng, trả dư) và giữ công nợ khớp với sao kê.

#### 7.1. Mô hình

| Thực thể | Nội dung |
|---|---|
| `Receipt` (Phiếu thu) `[MỚI]` | Khách hàng, số tiền, tiền tệ, hình thức (`BANK_TRANSFER`, `CASH`, `OFFSET` – bù trừ công nợ), mã giao dịch ngân hàng, ngày nhận tiền, phí ngân hàng (nếu bên mình chịu), ghi chú, `idempotencyKey` |
| `ReceiptAllocation` (Phân bổ) `[MỚI]` | `receiptId`, `invoiceId`, số tiền, trạng thái `ACTIVE` / `REVERSED` |
| Tiền chưa phân bổ | `receipt.amount − Σ allocation ACTIVE`: khách đã trả nhưng chưa gắn hóa đơn |
| `ArWriteOff` (Ghi giảm công nợ) `[MỚI]` | Hóa đơn, số tiền, lý do (chênh lệch phí ngân hàng, làm tròn…), người duyệt |

Chuyển đổi từ v1:
- Mỗi `Payment` cũ = 1 `Receipt` + 1 `ReceiptAllocation`. Có thể giữ bảng `payments` làm phiếu thu và chỉ thêm bảng phân bổ để ít đổi code.
- `POST /api/payments` giữ tạm làm lối tắt "thu và phân bổ cho 1 hóa đơn".
- `PUT /api/payments/{id}` chỉ sửa metadata khi phiếu còn `PENDING`.
- `POST /api/payments/{id}/cancel` giữ, áp dụng cho phiếu `PENDING`.
- `DELETE /api/payments/{id}` bị gỡ.

Endpoint mới `[ĐỀ XUẤT]`: `POST /api/receipts`, `POST /api/receipts/{id}/allocations`, `POST /api/receipts/{id}/confirm`, `POST /api/receipts/{id}/reverse`, `POST /api/receipt-allocations/{id}/reverse`, `POST /api/invoices/{id}/write-offs`.

#### 7.2. Máy trạng thái phiếu thu

```mermaid
stateDiagram-v2
  [*] --> PENDING
  PENDING --> SETTLED: đối chiếu khớp sao kê ngân hàng hoặc quỹ
  PENDING --> CANCELLED: hủy (lý do)
  SETTLED --> REVERSED: đảo (lý do, người duyệt khác)
```

#### 7.3. Quy tắc

- **BR-AR-01** (≈ BR-PAYMENT-01 v1) — Chỉ phân bổ vào hóa đơn `ISSUED`, `SENT`, `PARTIALLY_PAID`; không phân bổ vào hóa đơn nháp hay chứng từ điều chỉnh giảm.
- **BR-AR-02** (≈ BR-PAYMENT-02 v1) `[HIỆN TRẠNG]` — `idempotencyKey`: cùng key + cùng dữ liệu → trả kết quả cũ; cùng key + khác dữ liệu → `409`.
- **BR-AR-03** (thay BR-PAYMENT-03 v1) `[SỬA]` — Tổng phân bổ của một phiếu thu ≤ số tiền phiếu thu; phân bổ vào một hóa đơn ≤ số dư còn lại của hóa đơn đó. **Phiếu thu được phép lớn hơn tổng nợ**: phần dư là tiền chưa phân bổ của khách, dùng cho hóa đơn sau hoặc hoàn trả (hoàn trả cần duyệt).
- **BR-AR-04** — Tiền tệ phiếu thu phải trùng tiền tệ hóa đơn được phân bổ. Khác tiền tệ chưa hỗ trợ.
- **BR-AR-05** `[MỚI]` — Chênh lệch nhỏ (khách trả thiếu do phí ngân hàng, làm tròn) ≤ ngưỡng cấu hình (tham số T-04, mặc định 50.000đ) được ghi giảm qua `ArWriteOff`, người duyệt khác người lập. Vượt ngưỡng thì giữ nguyên công nợ.
- **BR-AR-06** (thay BR-PAYMENT-04 v1) `[SỬA]` — Phiếu `PENDING` được sửa metadata hoặc hủy (lý do bắt buộc). Phiếu `SETTLED` không sửa: sai thì **đảo** (`REVERSED`) rồi lập phiếu mới. Phân bổ sai thì đảo phân bổ và phân bổ lại.
- **BR-AR-07** `[MỚI]` — Dùng một enum `PaymentStatus` duy nhất: `PENDING`, `SETTLED`, `CANCELLED` (tên đang dùng trong `PaymentService`) và mới `REVERSED` `[ĐÃ XÁC MINH X-08]`. Migration dữ liệu cũ: `COMPLETED`, `PAID`, `SUCCEEDED` → `SETTLED`; `VOID` → `CANCELLED` nếu chưa từng được tính là đã thu, ngược lại → `REVERSED`. Công nợ chỉ tính phân bổ `ACTIVE` thuộc phiếu `PENDING` hoặc `SETTLED`. Bỏ cách so khớp nhiều chuỗi không phân biệt hoa thường (F-06).
- **BR-AR-08** `[SỬA]` — Công nợ khách hàng:
  - `openBalance = Σ giá trị hóa đơn hiệu lực (BR-INV-01, đã gồm điều chỉnh ±) − Σ phân bổ ACTIVE − Σ ghi giảm`.
  - Hóa đơn `DRAFT`, `CANCELLED`, `REPLACED` không tính.
  - `unappliedCash` hiển thị riêng, không trừ vào `openBalance`.
  - `GET /api/customers/{customerId}/balance` `[HIỆN TRẠNG]` trả cả hai giá trị.
- **BR-AR-09** `[MỚI]` `[ĐỀ XUẤT]` · P2 — Hạn mức tín dụng: `Customer.creditLimit` và `maxOverdueDays`. Vượt thì `WARN` hoặc `BLOCK` việc tạo Load mới (cấu hình theo tenant).
- Trạng thái `PARTIALLY_PAID` / `PAID` của hóa đơn được tính lại tự động từ các phân bổ.

---

### 8. Phụ phí & phí chờ (`Accessorials & Detention`)

#### 8.1. Chức năng

| Chức năng | Endpoint | Ghi chú |
|---|---|---|
| Tạo phụ phí | `POST /api/loads/{loadId}/accessorials` | `[HIỆN TRẠNG]` ADMIN, ACCOUNTANT, DISPATCHER; khởi tạo `PENDING_APPROVAL` |
| Danh sách | `GET /api/loads/{loadId}/accessorials` | `[HIỆN TRẠNG]` |
| Tính phí chờ | `POST /api/trip-stops/{stopId}/calculate-detention` | `[SỬA]` Công thức mục 8.3, có `idempotencyKey` |
| Duyệt | `PUT /api/accessorial-charges/{id}/approve` | `[HIỆN TRẠNG]` + maker–checker |
| Từ chối | `PUT /api/accessorial-charges/{id}/reject` | `[MỚI]` Lý do bắt buộc |
| Hủy | `POST /api/accessorial-charges/{id}/void` | `[MỚI]` Chỉ khi chưa bị tiêu thụ |

#### 8.2. Mô hình & trạng thái `[SỬA]`

Mỗi phụ phí có **hai phía độc lập**:
- Phía thu khách: `billable`, `customerAmount`; tham số lấy từ hợp đồng cước của khách.
- Phía trả tài xế: `driverPayable`, `driverAmount`; tham số lấy từ chính sách lương tài xế (mục 11). Trường `driverDecision` dùng cho trường hợp xe đến trễ (BR-DET-04).

Loại phụ phí: `DETENTION` (phí chờ bốc/dỡ), `LAYOVER` (lưu đêm), `EXTRA_STOP` (điểm dừng thêm), `LOADING_UNLOADING` (bốc xếp), `CANCELLATION` (phí hủy chuyến), `STORAGE` (lưu bãi/lưu container), `OTHER`.

```mermaid
stateDiagram-v2
  [*] --> PENDING_APPROVAL
  PENDING_APPROVAL --> APPROVED: approve (người khác người lập)
  PENDING_APPROVAL --> REJECTED: reject (lý do)
  APPROVED --> INVOICED: phía thu đã vào hóa đơn hoặc bảng kê
  APPROVED --> VOIDED: void (chưa bị tiêu thụ)
```

Ghi chú `[ĐÃ XÁC MINH X-08]`: enum `AccessorialStatus` đã có đủ `PENDING_APPROVAL`, `APPROVED`, `REJECTED`, `INVOICED`, `VOIDED`, nhưng API mới có `approve`; cần thêm `reject`, `void`. `INVOICED` chỉ phản ánh phía thu khách; phía trả tài xế theo dõi qua sổ tiêu thụ (BR-GLB-03).

- **BR-ACC-01** `[HIỆN TRẠNG]` — Số tiền không âm.
- **BR-ACC-02** `[SỬA]` · P0 — Chỉ ADMIN/ACCOUNTANT duyệt; người duyệt khác người tạo (BR-GLB-04).
- **BR-ACC-03** `[MỚI]` · P0 — Phụ phí `APPROVED` đã bị tiêu thụ (đã vào hóa đơn/bảng kê/quyết toán) không được `VOIDED`. Muốn hủy thì phải điều chỉnh chứng từ đã tiêu thụ trước.
- **BR-ACC-04** `[MỚI]` · P0 — Đơn giá, thời gian miễn phí, block làm tròn **không nhận từ client**; luôn tra từ hợp đồng/chính sách hiệu lực tại ngày nghiệp vụ của điểm dừng.

#### 8.3. Công thức phí chờ `[SỬA]` · P0

Tham số phía khách (từ hợp đồng): `freeMinutesC`, `blockMinutesC`, `hourlyRateC`, `graceMinutesC` (dung sai trễ; hợp đồng không ghi thì dùng tham số T-03, mặc định 15 phút), `maxChargeableMinutesC` (trần, tùy chọn).
Tham số phía tài xế (từ chính sách lương): `freeMinutesD`, `blockMinutesD`, `detentionRateD`.

```text
// 1. Mốc bắt đầu tính
Nếu điểm dừng có giờ hẹn:
    Nếu arrivedAt > appointmentEnd + graceMinutes:
        phía khách: KHÔNG tính (lý do XE_DEN_TRE)
        phía tài xế: vẫn tính, gắn cờ LATE_ARRIVAL_REVIEW chờ kế toán quyết (BR-DET-04)
    chargeStart = max(arrivedAt, appointmentStart)
Nếu không có giờ hẹn:
    chargeStart = arrivedAt

// 2. Mốc kết thúc
chargeEnd = departedAt   // thời điểm xe rời điểm [ĐÃ CHỐT Q-NV-06]

// 3. Tính riêng cho từng phía (C = khách, D = tài xế), mỗi phía dùng tham số của mình
chargeable = max(chargeEnd − chargeStart, 0)            // phút
excess     = max(chargeable − freeMinutes, 0)
Nếu blockMinutes > 0: excess = CEILING(excess / blockMinutes) × blockMinutes
Nếu có trần:          excess = min(excess, maxChargeableMinutes)
amount     = excess × hourlyRate / 60
```

Làm tròn tiền: phía khách theo policy `INVOICE`, phía tài xế theo policy `REPORT` `[HIỆN TRẠNG]`.

**Ví dụ:** giờ hẹn 09:00–10:00; xe đến 07:00; rời đi 12:30; miễn phí 120 phút; block 30 phút; đơn giá khách 200.000đ/giờ.
- Công thức v1 (tính từ giờ đến): dừng 330 phút → vượt 210 phút → **700.000đ**.
- Công thức v2 (tính từ giờ hẹn): tính từ 09:00 → 210 phút → vượt 90 phút → **300.000đ**.
- Khoản chênh 400.000đ là phần khách gần như chắc chắn từ chối trả vì xe đến sớm.

Quy tắc:
- **BR-DET-01** · P0 — Mốc `arrivedAt`, `departedAt` phải có nguồn theo BR-STOP-04. Nếu một trong hai mốc có `source = MANUAL` mà không có chứng từ, phụ phí sinh ra mang cờ `EVIDENCE_REQUIRED` và không được duyệt cho tới khi bổ sung chứng từ.
- **BR-DET-02** · P0 — Mỗi điểm dừng chỉ có 1 phụ phí chờ hiệu lực cho mỗi phía (BR-GLB-03). Khi tính lại: phụ phí cũ chưa bị tiêu thụ chuyển `VOIDED` và tạo phụ phí mới; phụ phí cũ đã bị tiêu thụ thì chặn, phải điều chỉnh chứng từ trước.
- **BR-DET-03** `[HIỆN TRẠNG]` — Từ chối nếu mốc thời gian đảo ngược hoặc âm.
- **BR-DET-04** `[ĐÃ CHỐT Q-NV-06]` · P0 — Xe đến trễ quá `appointmentEnd + graceMinutes`:
  - Phía khách: không tính phí chờ.
  - Phía tài xế: hệ thống vẫn tính số tiền (từ `arrivedAt`), nhưng gắn cờ `LATE_ARRIVAL_REVIEW` và đặt `driverDecision = PENDING_REVIEW`.
  - Kế toán quyết từng trường hợp: `ACCEPTED` kèm lý do (ví dụ trễ do điều phối, khách đổi lịch, kẹt cảng, bất khả kháng) hoặc `REJECTED` kèm lý do bắt buộc (ví dụ trễ do tài xế).
  - Phía tài xế còn `PENDING_REVIEW` không được đưa vào quyết toán; màn hình quyết toán liệt kê các khoản đang chờ để kế toán xử lý trước khi khóa.

---

### 9. Chi phí phát sinh & Sổ chi phí đơn hàng

#### 9.1. Chi phí (`Expense`) `[SỬA]`

| Trường | Nội dung |
|---|---|
| Loại | `FUEL` (nhiên liệu), `TOLL` (phí cầu đường/BOT), `LOADING` (bốc xếp), `PARKING` (bến bãi, gửi xe), `PORT_FEE` (phí cảng, nâng hạ), `REPAIR` (sửa chữa dọc đường), `MEAL_ALLOWANCE` (ăn uống theo chế độ), `OTHER` |
| Liên kết | `tripId`, `loadId` (tùy chọn), `truckId`, `driverId` |
| Nguồn tiền | `TRIP_ADVANCE` (từ tạm ứng chuyến, mục 26), `COMPANY_DIRECT` (công ty chi trực tiếp), `VENDOR_CREDIT` (ghi nợ nhà cung cấp, mục 28) |
| Chứng từ | Hóa đơn GTGT đầu vào (MST người bán, mẫu số, ký hiệu, số, ngày) hoặc biên lai/vé; ảnh chứng từ |

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> SUBMITTED: nộp (đủ chứng từ)
  SUBMITTED --> APPROVED: approve
  SUBMITTED --> REJECTED: reject (lý do)
  REJECTED --> DRAFT: sửa lại
  APPROVED --> POSTED: kỳ đã khóa hoặc đã xuất kế toán
  APPROVED --> VOIDED: void (lý do, chưa POSTED)
```

- **BR-EXP-01** `[SỬA]` · P0 — Duyệt (`POST /api/expenses/{id}/approve`) chỉ từ `SUBMITTED`. Dữ liệu cũ `PENDING`, `PENDING_APPROVAL` chuyển thành `SUBMITTED` `[ĐÃ XÁC MINH X-08]`. Giữ khóa dòng `PESSIMISTIC_WRITE` `[HIỆN TRẠNG]`. Người duyệt khác người lập; tuân thủ hạn mức (BR-GLB-05).
- **BR-EXP-02** `[HIỆN TRẠNG]` — Từ chối (`POST /api/expenses/{id}/reject`) bắt buộc có lý do.
- **BR-EXP-03** `[MỚI]` · P1 — Khoản chi từ ngưỡng cấu hình trở lên (tham số T-07, mặc định 200.000đ) bắt buộc có ảnh chứng từ. Khoản có hóa đơn GTGT đầu vào phải nhập đủ thông tin hóa đơn để kế toán khấu trừ thuế.
- **BR-EXP-04** `[MỚI]` · P1 — Chi phí nhiên liệu phải có số lít và đơn giá (phục vụ đối chiếu định mức, mục 27).

#### 9.2. Sổ chi phí đơn hàng (`ShipmentCost`) `[SỬA]`

Chức năng `[HIỆN TRẠNG]` (`/api/loads/{loadId}/costs`): `GET`, `POST`, `POST /sync-expenses`, `POST /allocate-maintenance`, `POST /{costId}/verify`, `POST /{costId}/approve`, `POST /{costId}/void`.

| Nguồn chi phí | Trạng thái khởi tạo | Ghi chú |
|---|---|---|
| Nhập tay | `DRAFT → VERIFIED → APPROVED` | Như v1, có maker–checker |
| Đồng bộ từ `Expense` đã duyệt | `APPROVED` | `[SỬA]` Kế thừa phê duyệt của Expense, không duyệt lần hai |
| Phân bổ bảo trì | `APPROVED` | Theo `CostAllocator` |
| Lương tài xế từ quyết toán | `APPROVED` | `[MỚI]` BR-COST-03 |
| Xe thuê ngoài | `APPROVED` khi hóa đơn nhà xe được duyệt | `[MỚI]` Mục 28 |

Trạng thái `POSTED`: chi phí thuộc kỳ đã khóa (BR-COST-05).

- **BR-COST-01** `[MỚI]` · P0 — `sync-expenses` lũy đẳng: một `Expense` chỉ sinh tối đa 1 `ShipmentCost` hiệu lực trên mỗi Load (BR-GLB-03). `Expense` bị `VOIDED` sau khi đã đồng bộ thì `ShipmentCost` tương ứng tự `VOIDED` (nếu chưa `POSTED`) hoặc sinh bút toán đảo ở kỳ hiện tại (nếu đã `POSTED`).
- **BR-COST-02** `[MỚI]` · P1 — **Phân bổ chi phí cấp chuyến cho nhiều Load**: chi phí gắn Trip mà không gắn Load cụ thể (dầu, cầu đường, lương chuyến) được chia cho các Load trên Trip theo `allocationBasis` cấu hình theo tenant: `WEIGHT_X_DISTANCE` (trọng lượng × quãng đường có hàng của Load, mặc định), `LOADED_DISTANCE`, `REVENUE`, `EQUAL`. Phần lẻ do làm tròn dồn vào Load có tỷ trọng lớn nhất để tổng khớp tuyệt đối. `[ĐÃ CHỐT Q-NV-07]`
- **BR-COST-03** `[MỚI]` · P1 — Khi quyết toán tài xế `LOCKED`, mỗi dòng thu nhập gắn Trip sinh chi phí loại `DRIVER_PAY` (biến đổi), phân bổ về Load theo BR-COST-02. Bảo hiểm bắt buộc phần doanh nghiệp đóng cho tài xế được phân bổ ở cấp kỳ như chi phí cố định `[ĐỀ XUẤT]`.
- **BR-COST-04** `[HIỆN TRẠNG]` — Hủy chi phí bắt buộc lý do (≤ 500 ký tự), lưu dấu vết kiểm toán.
- **BR-COST-05** `[MỚI]` · P1 — Khóa kỳ chi phí: sau khi kỳ được khóa (mục 31), không thêm/sửa/hủy chi phí thuộc kỳ đó; điều chỉnh ghi vào kỳ đang mở.

---

### 10. Phân tích lợi nhuận (`Profitability`)

#### 10.1. Chức năng `[HIỆN TRẠNG]`

`GET /api/loads/{loadId}/financial-summary`, `GET /api/reports/profitability/by-load`, `/by-lane`, `/by-truck`.

#### 10.2. Công thức `[SỬA]`

```text
billedRevenue    = doanh thu ròng từ hóa đơn hiệu lực (BR-INV-01)
unbilledRevenue  = giá trị ảnh chụp định giá ACCEPTED của Load đã DELIVERED/RETURNED nhưng chưa có hóa đơn
variable         = Σ ShipmentCost ACTUAL (APPROVED, POSTED) phân loại biến đổi
                   (DRIVER_PAY, FUEL, TOLL, LOADING, SUBCONTRACT…)
fixed            = Σ ShipmentCost ACTUAL (APPROVED, POSTED) phân loại cố định
                   (khấu hao, bảo hiểm, bảo trì phân bổ…)

contribution     = billedRevenue − variable
allocatedProfit  = billedRevenue − variable − fixed
projectedProfit  = (billedRevenue + unbilledRevenue) − variable − fixed
ratio            = lợi nhuận / doanh thu, 6 chữ số thập phân
```

- **BR-PROF-01** `[HIỆN TRẠNG]` — Doanh thu = 0 hoặc thiếu phân loại chi phí thì trả `unavailable`; không chia cho 0; không trộn các chính sách phân loại khác nhau.
- **BR-PROF-02** `[MỚI]` · P1 — Mỗi Load có cờ độ đầy đủ: `FINAL` (đã có hóa đơn, mọi Trip liên quan đã quyết toán lương, không còn chi phí `DRAFT`/`SUBMITTED`) hoặc `PROVISIONAL`. Báo cáo hiển thị cờ này; tổng hợp theo tuyến/xe ghi rõ tỷ lệ Load `PROVISIONAL`.
- **BR-PROF-03** `[MỚI]` — Báo cáo lợi nhuận hiển thị song song "theo hóa đơn" (`allocatedProfit`) và "dự kiến" (`projectedProfit`), để Load đã giao nhưng chưa xuất hóa đơn không bị hiện thành "lỗ".

---

## PHẦN IV. QUYẾT TOÁN TÀI XẾ & BẢNG LƯƠNG

### 11. Chính sách trả công tài xế (`DriverPayPolicy`)

#### 11.1. Chức năng `[HIỆN TRẠNG]`

- `GET /api/driver-pay-policies`, `GET /{id}`, `POST` (tạo `policyVersion = 1`), `POST /{id}/new-version`. Phiên bản mới phải tạo từ phiên bản mới nhất, không đổi `policyCode`, không đổi phạm vi `driverId`, `effectiveFrom` phải sau bản cũ.
- Phương thức trả công: `PER_MILE` (đổi thành `PER_KM` theo BR-GLB-09), `PER_LOAD`, `PERCENT_REVENUE`, `HOURLY`, `DAILY`, `FLAT_RATE`.
- Phụ cấp: `detentionRate` (`detentionFreeMinutes`, `detentionBlockMinutes`), `layoverRate`, `stopPayRate`.

#### 11.2. Thành phần thu nhập theo thực tế Việt Nam `[MỚI]` · P1

| Thành phần | Nguồn | Ghi chú |
|---|---|---|
| Lương cơ bản / lương theo HĐLĐ | Hợp đồng lao động (`/api/drivers/{id}/contracts`) + `EmployeePayrollProfile` | Tính ở bảng lương (mục 13), kể cả kỳ không chạy chuyến |
| Lương chuyến / khoán chuyến | `DriverPayPolicy` | Theo tuyến, theo chuyến, theo km hoặc % doanh thu |
| Phụ cấp chuyến | `DriverPayPolicy` | Lưu đêm, điểm dừng thêm, phí chờ phía tài xế, công tác phí |
| Phụ cấp cố định | `EmployeePayrollProfile` | Ăn ca, điện thoại, chuyên cần… |
| Thưởng tiết kiệm nhiên liệu | Đối chiếu định mức (mục 27) | Chỉ ở dạng thưởng |

#### 11.3. Quy tắc

- **BR-DPP-01** `[MỚI]` · P1 — Khi nhiều chính sách cùng hiệu lực, thứ tự ưu tiên là: chính sách riêng của tài xế > chính sách theo nhóm (loại xe / tuyến) `[ĐỀ XUẤT]` > chính sách chung của tenant. Hai chính sách **cùng phạm vi** không được chồng khoảng hiệu lực.
- **BR-DPP-02** `[MỚI]` · P1 — `HOURLY` và `DAILY` chỉ được bật khi tenant có nguồn giờ công/ngày công hợp lệ (bảng chấm công, dữ liệu thiết bị giám sát hành trình). Định nghĩa "ngày công" phải ghi rõ trong chính sách, ví dụ: ngày nghiệp vụ có ít nhất 1 Trip ở trạng thái `IN_PROGRESS`.
- **BR-DPP-03** `[MỚI]` · P1 — Trường `teamSplitRule` cho lái đôi/thay ca: `EQUAL` (chia đều), `BY_ASSIGNMENT_DISTANCE` (theo quãng đường từng phân công), `PERCENT` (tỷ lệ cố định cho tài xế chính/phụ).
- **BR-DPP-04** `[HIỆN TRẠNG]` — `PERCENT_REVENUE` dùng cơ sở doanh thu `PRIMARY_INVOICE_REVENUE`, `NET_ELIGIBLE_REVENUE` hoặc `INVOICE_SUBTOTAL`. Điều chỉnh doanh thu xảy ra sau khi quyết toán đã khóa được xử lý ở kỳ sau qua `billing-adjustments`.
- **BR-DPP-05** `[MỚI]` — Chính sách phải ghi rõ đối tượng áp dụng: tài xế HĐLĐ hay tài xế khoán/hợp tác, vì ảnh hưởng thuế và bảo hiểm ở mục 13. `[ĐÃ CHỐT Q-NV-03]`

---

### 12. Quyết toán thu nhập tài xế (`DriverSettlement`)

#### 12.1. Chức năng `[HIỆN TRẠNG]`

`GET /api/driver-settlements`, `GET /{id}`, `POST /calculate`, `POST /{id}/submit-review`, `/approve`, `/lock`, `/require-validation`, `/resolve-validation`, `/recalculate-revenue`, `/billing-adjustments`, `/adjustments`, `/reversal`.

#### 12.2. Máy trạng thái `[SỬA]`

```mermaid
stateDiagram-v2
  [*] --> CALCULATED
  CALCULATED --> IN_REVIEW: submit-review
  IN_REVIEW --> APPROVED: approve (người khác người tính)
  APPROVED --> LOCKED: lock
  CALCULATED --> VALIDATION_REQUIRED
  IN_REVIEW --> VALIDATION_REQUIRED
  APPROVED --> VALIDATION_REQUIRED
  VALIDATION_REQUIRED --> CALCULATED: resolve-validation (tính lại)
  LOCKED --> PAYMENT_SCHEDULED: đưa vào lịch chi
  PAYMENT_SCHEDULED --> PAID: đã chi
  CALCULATED --> CANCELLED
  IN_REVIEW --> CANCELLED
```

`[SỬA]` `require-validation` **không** áp dụng cho `LOCKED`. Sau khi khóa, mọi thay đổi chỉ qua `adjustments` / `billing-adjustments` (tạo quyết toán điều chỉnh) hoặc `reversal`. Theo code hiện tại `[ĐÃ XÁC MINH X-08]`, đảo quyết toán là một bản ghi mới có `settlement_type = REVERSAL` (bên cạnh `ORIGINAL`, `ADJUSTMENT`), không phải một trạng thái; DB đã có trigger bảo vệ bản ghi ở `LOCKED`, `PAYMENT_SCHEDULED`, `PAID`.

#### 12.3. Quy tắc

- **BR-SET-01** `[MỚI]` · P0 — Kỳ quyết toán của một tài xế không được chồng ngày với kỳ quyết toán khác của chính tài xế đó (trừ quyết toán điều chỉnh tham chiếu quyết toán gốc). Mỗi tài xế, mỗi kỳ lương có tối đa 1 quyết toán chính hiệu lực.
- **BR-SET-02** `[MỚI]` · P0 — Nguồn đưa vào quyết toán:
  - Phân công tài xế trên Trip `COMPLETED` có `completedAt` (ngày nghiệp vụ) thuộc kỳ.
  - Phụ phí phía tài xế đã `APPROVED`.
  - Chi phí được hoàn cho tài xế đã duyệt.
  - Dư tạm ứng chưa quyết toán quá hạn (mục 26, BR-ADV-04).
  - Mỗi nguồn chỉ được tiêu thụ một lần (BR-GLB-03). Nguồn đã thuộc quyết toán khác (chưa đảo) bị loại và hiển thị trong danh sách "đã quyết toán ở kỳ…".
- **BR-SET-03** `[SỬA]` · P0 — Các loại điều chỉnh hợp lệ (`POST /{id}/adjustments`):

  | Loại | Ý nghĩa | Điều kiện |
  |---|---|---|
  | `BONUS` | Thưởng | Lý do |
  | `ALLOWANCE` | Phụ cấp bổ sung | Lý do |
  | `CORRECTION` | Sửa sai tính toán (±) | Lý do, tham chiếu dòng sai |
  | `DAMAGE_COMPENSATION` | Khấu trừ bồi thường thiệt hại tài sản | Biên bản sự việc + quyết định bồi thường; chịu trần ở BR-PAY-03 |
  | `ADVANCE_RECOVERY` | Thu hồi tạm ứng chưa quyết toán | Theo thỏa thuận tạm ứng (BR-ADV-04) |

  **Không có loại "phạt".** Bộ luật Lao động cấm phạt tiền hoặc cắt lương thay cho xử lý kỷ luật lao động (Phụ lục A). Vi phạm của tài xế được xử lý bằng quy trình kỷ luật lao động (ngoài hệ thống), hoặc bằng `DAMAGE_COMPENSATION` khi có thiệt hại.
- **BR-SET-04** `[SỬA]` · P0 — `approve`: người duyệt khác người tính (BR-GLB-04); vẫn bắt buộc đối chiếu doanh thu chưa thay đổi qua `SettlementRevenueService` `[HIỆN TRẠNG]`.
- **BR-SET-05** `[HIỆN TRẠNG]` — `reversal` tạo chứng từ đối ứng, không xóa lịch sử; các nguồn đã tiêu thụ được nhả ra (BR-GLB-03).
- **BR-SET-06** `[MỚI]` — Quyết toán của tài xế khoán / xe thuê ngoài không đi vào bảng lương mà sinh công nợ phải trả (mục 28). `[ĐÃ CHỐT Q-NV-03]`

---

### 13. Kỳ lương & Bảng lương (`PayrollRun`)

#### 13.1. Chức năng `[HIỆN TRẠNG]`

- Kỳ lương: `GET /api/pay-periods`, `POST` (mở kỳ `OPEN`).
- Cấu hình: `PUT /api/payroll/configuration/tenant-default`, `POST /api/payroll/configuration/employees/{id}/profiles`, `POST /api/payroll/configuration/policy-versions`.
- Bảng lương: `POST /api/payroll/runs/calculate`, `POST /{id}/recalculate`, `GET /{id}`, `POST /{id}/submit-review` → `/approve` → `/lock`.

#### 13.2. Quy tắc

- **BR-PAY-01** `[SỬA]` · P1 — Bảng lương của kỳ phải gồm **mọi tài xế HĐLĐ có hồ sơ lương hiệu lực trong kỳ**, không chỉ người có quyết toán:
  - Tài xế HĐLĐ: lương cơ bản + phụ cấp cố định (từ hồ sơ) + thu nhập từ quyết toán `LOCKED` (nếu có).
  - Tài xế HĐLĐ không chạy chuyến nào trong kỳ vẫn có dòng lương.
  - Nhân viên văn phòng: ngoài phạm vi hệ thống ở giai đoạn này `[ĐÃ CHỐT Q-NV-23]`.
  - Tài xế khoán không vào bảng lương; quyết toán của họ sinh công nợ phải trả (BR-SET-06).
- **BR-PAY-02** `[MỚI]` · P0 — Trước khi `calculate`, hệ thống liệt kê các tài xế có Trip `COMPLETED` trong kỳ nhưng chưa có quyết toán `LOCKED`. Muốn chạy tiếp, người chạy phải xác nhận từng trường hợp là "chuyển sang kỳ sau" kèm lý do. Không được bỏ sót mà không ai biết.
- **BR-PAY-03** `[MỚI]` · P0 — Thứ tự tính:

  ```text
  1. Tổng thu nhập (gross) = lương cơ bản + phụ cấp + thu nhập quyết toán + thưởng
  2. − Bảo hiểm bắt buộc phần người lao động (BHXH, BHYT, BHTN)
  3. − Thuế TNCN (sau giảm trừ bản thân và người phụ thuộc đã đăng ký)
  4. = Lương thực trả trước khấu trừ (A)
  5. − Khấu trừ bồi thường (DAMAGE_COMPENSATION) ≤ 30% × A; phần vượt chuyển sang kỳ sau
  6. − Thu hồi tạm ứng (theo thỏa thuận, BR-ADV-04); tổng bước 5 + 6 ≤ 30% × A, phần vượt chuyển kỳ sau
  7. = Thực nhận (net)
  ```

  Tỷ lệ bảo hiểm, mức trần đóng, biểu thuế, mức giảm trừ gia cảnh lấy từ `PayrollPolicyVersion` có ngày hiệu lực; **không hard-code**. Kế toán cấu hình cho từng thành phần thu nhập: có chịu thuế không, có tính đóng bảo hiểm không. Dữ liệu khởi tạo ở mục 13.3 `[ĐÃ XÁC MINH X-03]`.
- **BR-PAY-04** `[MỚI]` · P1 — Tài xế khoán / cá nhân không ký HĐLĐ không vào bảng lương; thu nhập được trả qua công nợ phải trả (BR-SET-06, mục 28) và không tính bảo hiểm bắt buộc. Khi chi trả từ 5 triệu đồng/lần trở lên cho cá nhân cư trú không ký HĐLĐ (hoặc HĐLĐ dưới 3 tháng), hệ thống khấu trừ 10% thuế TNCN trước khi trả (Nghị định 253/2026/NĐ-CP; ngưỡng cũ là 2 triệu). Cá nhân có cam kết hợp lệ theo hướng dẫn hiện hành (phải có MST) thì kế toán đánh dấu để tạm chưa khấu trừ. Chứng từ khấu trừ thuế TNCN điện tử phát hành qua Viettel S-Invoice (mục 6.6) `[ĐÃ CHỐT Q-NV-03]` `[ĐÃ XÁC MINH X-04]`.
- **BR-PAY-05** `[SỬA]` · P0 — Duyệt 3 cấp bằng 3 người khác nhau: người `calculate` / `submit-review` ≠ người `approve` ≠ người `lock` (khi tenant đủ nhân sự; nếu không, áp dụng ngoại lệ ở BR-GLB-04).
- **BR-PAY-06** `[HIỆN TRẠNG]` — Chỉ nhận quyết toán `LOCKED` cùng kỳ; `recalculate` chỉ khi chưa `LOCKED`.
- **BR-PAY-07** `[MỚI]` — Ranh giới kỳ lương tính theo ngày nghiệp vụ của tenant (BR-GLB-07).

#### 13.3. Dữ liệu khởi tạo `PayrollPolicyVersion` cho kỳ 2026 `[ĐÃ XÁC MINH X-03]`

Kế toán vẫn duyệt phiên bản trước khi dùng (BR-PAY-03). Mỗi thay đổi pháp luật là một phiên bản mới có ngày hiệu lực; không sửa phiên bản cũ.

**Bảo hiểm bắt buộc** (Luật BHXH 2024, Luật BHYT, Luật Việc làm):

| Khoản | Người lao động | Doanh nghiệp |
|---|---|---|
| Hưu trí, tử tuất | 8% | 14% |
| Ốm đau, thai sản | – | 3% |
| Tai nạn lao động, bệnh nghề nghiệp | – | 0,5% |
| BHYT | 1,5% | 3% |
| BHTN | 1% | 1% |
| **Cộng** | **10,5%** | **21,5%** |
| Kinh phí công đoàn (ngoài 32%) | – | 2% |

- Căn cứ đóng: mức lương, phụ cấp lương và các khoản bổ sung khác trả thường xuyên, ổn định cùng kỳ trả lương. Không tính đóng: thưởng theo Điều 104 Bộ luật Lao động, thưởng sáng kiến, tiền ăn giữa ca, hỗ trợ xăng xe, điện thoại, đi lại, nhà ở, giữ trẻ và các khoản phúc lợi khác.
- Sàn: lương tối thiểu vùng hiện hành. Trần: 20 × mức tham chiếu = 46.800.000đ (đến 30/6/2026); 50.600.000đ (từ 01/7/2026, mức tham chiếu 2.530.000đ).

**Thuế TNCN** (Luật Thuế TNCN 2025, Nghị quyết 110/2025/UBTVQH15, Nghị định 253/2026/NĐ-CP):

- Giảm trừ gia cảnh: 15,5 triệu đồng/tháng cho bản thân; 6,2 triệu đồng/tháng cho mỗi người phụ thuộc (từ kỳ tính thuế 2026).
- Biểu lũy tiến 5 bậc (thu nhập tính thuế/tháng): đến 10 triệu 5%; trên 10–30 triệu 10%; trên 30–60 triệu 20%; trên 60–100 triệu 30%; trên 100 triệu 35%.

**Cờ cấu hình cho các thành phần thu nhập tài xế:**

| Thành phần | Chịu thuế TNCN | Tính đóng bảo hiểm |
|---|---|---|
| Lương cơ bản, phụ cấp lương ghi trong HĐLĐ | Có | Có |
| Lương chuyến / khoán chuyến | Có | Kế toán xác định: tính nếu là khoản bổ sung xác định được mức tiền và trả thường xuyên |
| Thưởng, thưởng tiết kiệm nhiên liệu, phí chờ phía tài xế | Có | Không |
| Tiền ăn giữa ca chi bằng tiền | Phần vượt 1,2 triệu/tháng (từ 01/7/2026) | Không |
| Khoán công tác phí, điện thoại, trang phục | Phần vượt mức quy định | Không |
| Tiền lương làm thêm giờ, làm đêm trong giới hạn Bộ luật Lao động | Không (miễn thuế từ kỳ 2026) | Kế toán xác định |

---

### 14. Phiếu lương (`Payslip`)

- Chức năng `[HIỆN TRẠNG]`: `POST /api/payroll/runs/{id}/payslips` (tự động khi `PayrollRun` chuyển `LOCKED`), `GET /api/payslips/{id}`, `GET /api/payslips/{id}/pdf` (PDF tiếng Việt, font DejaVuSans, Apache PDFBox).
- `[SỬA]` Gỡ `GET /api/driver/me/payslips` vì tài xế không đăng nhập (G-02).
- **BR-SLIP-01** `[HIỆN TRẠNG]` — Phiếu lương bất biến sau khi phát hành.
- **BR-SLIP-02** `[MỚI]` · P1 — Sai sót sau phát hành: phát hành **phiếu lương điều chỉnh** tham chiếu phiếu gốc (từ quyết toán điều chỉnh / bảng lương điều chỉnh); không sửa phiếu gốc.
- **BR-SLIP-03** `[MỚI]` · P1 — Phiếu lương lưu lại số tài khoản nhận dưới dạng che bớt (ví dụ `•••• 1234`) và các thành phần khấu trừ theo BR-PAY-03.
- **BR-SLIP-04** `[MỚI]` `[ĐỀ XUẤT]` — Kênh giao phiếu lương cho tài xế: in giấy, hoặc gửi PDF qua Lark/email/Zalo do văn phòng thực hiện; ghi nhận đã gửi (kênh, thời điểm, người gửi). `[ĐÃ CHỐT Q-NV-14]`

---

### 15. Chi trả lương & Đối soát ngân hàng (`PayrollPayment`)

#### 15.1. Chức năng `[HIỆN TRẠNG]`

- `POST /api/payroll/items/{id}/payments`, `GET /api/payroll/items/{id}/payments`, `POST /api/payroll/payments/{id}/dispatch`, `POST /api/payroll/items/{id}/no-payment-required`, `POST /api/payroll/provider-callbacks/{provider}`, `GET /api/payroll/reconciliation-cases`, `POST /api/payroll/payments/{id}/reconcile-bank`.
- Điều kiện lên lịch chi: `PayrollRun` đã `LOCKED`; đã có phiếu lương; không có ca đối soát chưa giải quyết; không có lần chi đang chạy; có `idempotencyKey`; lưu `requestSnapshotJson`.

#### 15.2. Quy tắc

- **BR-PAYOUT-01** `[SỬA]` · P0 — Tài khoản đích **chỉ lấy** từ tài khoản ngân hàng `VERIFIED` trong hồ sơ tài xế (`/api/drivers/{id}/bank-accounts`). Bỏ trường nhập tay số tài khoản khi lên lịch chi.
- **BR-PAYOUT-02** `[MỚI]` · P0 — Quy trình đổi tài khoản nhận lương:
  1. PAYROLL tạo yêu cầu đổi, kèm tài khoản mới và chứng từ (ảnh thẻ/sao kê/văn bản đề nghị của tài xế).
  2. Người thứ hai (PAYROLL_MANAGER / OWNER) duyệt.
  3. Tài khoản mới có hiệu lực sau thời gian chờ cấu hình (mặc định 24 giờ) và chuyển `VERIFIED`; tài khoản cũ chuyển `INACTIVE`.
  4. Lệnh chi đã lên lịch cho tài khoản cũ mà chưa gửi bị chặn gửi, phải lập lại.
  5. OWNER nhận thông báo mỗi lần có thay đổi tài khoản.
- **BR-PAYOUT-03** `[SỬA]` · P1 — Phương thức chi:

  | Phương thức | Dùng | Ghi chú |
  |---|---|---|
  | `BANK_TRANSFER` | Có | Từng lệnh |
  | `BANK_BATCH_FILE` | Có `[MỚI]` `[ĐỀ XUẤT]` | Xuất file chi lương theo mẫu ngân hàng; đối soát theo sao kê |
  | `CASH` | Có `[MỚI]` | Phiếu chi + ảnh chữ ký nhận tiền của tài xế |
  | `MANUAL` | Có | Ghi nhận khoản chi ngoài hệ thống, cần chứng từ |
  | `STRIPE` | **Gỡ** | `[SỬA]` Không dùng được cho doanh nghiệp Việt Nam; gỡ khỏi enum, luồng chi trả và webhook `[ĐÃ CHỐT Q-NV-01]` |
- **BR-PAYOUT-04** `[MỚI]` · P0 — Người lên lịch chi ≠ người gửi lệnh `dispatch` (BR-GLB-04).
- **BR-PAYOUT-05** `[SỬA]` · P0 — Webhook cổng thanh toán: xác thực chữ ký `[HIỆN TRẠNG]`; xác định tenant và lệnh chi từ mã tham chiếu nội bộ (BR-GLB-08); loại bỏ sự kiện trùng.
- **BR-PAYOUT-06** `[HIỆN TRẠNG]` — Đối soát thủ công: nhập mã giao dịch ngân hàng để chốt thành công/thất bại. Khi mọi dòng đã hoàn tất, `PayrollRun` chuyển `COMPLETED`. Dòng lương thực nhận bằng 0 dùng `no-payment-required`, không tạo giao dịch 0 đồng.

---

## PHẦN V. NGHIỆP VỤ HỖ TRỢ — ĐỘI XE, TÀI XẾ & AI

### 16. Đội xe (`Truck`) & Lịch sử khai thác

#### 16.1. Chức năng `[HIỆN TRẠNG]`

- `TruckController` (`/api/trucks`): CRUD; tìm theo mã xe, VIN, biển số; tải trọng, năm sản xuất, hãng/mẫu; tài xế chính/phụ (không được trùng); biển báo hàng nguy hiểm; chứng chỉ ADR và các nhóm hàng được phép; vị trí GPS gần nhất; Optimistic Locking.
- `FleetHistoryController` (`/api/fleet`): chính sách phân loại có phiên bản (`/policies`), sự kiện trạng thái có khoảng hiệu lực (`/status-events`), quy bổ quãng đường (`/mileage-attributions`); báo cáo `GET /api/reports/fleet/utilization-history` và `/health`.
- `[SỬA]` `DELETE /api/trucks/{id}` chỉ cho xe chưa từng gắn Trip; xe ngừng khai thác chuyển `INACTIVE`.

#### 16.2. Hồ sơ pháp lý của xe `[MỚI]` · P1

Thực thể `TruckDocument` (`/api/trucks/{id}/documents` `[ĐỀ XUẤT]`):

| Loại | Nội dung chính |
|---|---|
| `REGISTRATION` | Giấy đăng ký xe |
| `INSPECTION_CERT` | Giấy chứng nhận kiểm định (đăng kiểm), ngày hết hạn |
| `MANDATORY_INSURANCE` | Bảo hiểm trách nhiệm dân sự bắt buộc, ngày hết hạn |
| `TRANSPORT_BADGE` | Phù hiệu xe kinh doanh vận tải, ngày hết hạn |
| `TRACKING_DEVICE` | Thiết bị giám sát hành trình: nhà cung cấp, mã thiết bị, trạng thái truyền dữ liệu |
| `DRIVER_CAMERA` | Camera ghi hình người lái (nếu loại xe bắt buộc) |
| `CARGO_INSURANCE` | Bảo hiểm hàng hóa (tùy chọn) |
| `HAZMAT_PERMIT` | Giấy phép vận chuyển hàng nguy hiểm (nếu có) |

- **BR-TRK-01** `[HIỆN TRẠNG]` — Tài xế chính ≠ tài xế phụ.
- **BR-TRK-02** `[MỚI]` — Tài xế gắn trên xe chỉ là gợi ý mặc định (BR-TRIP-04).
- **BR-TRK-03** `[MỚI]` · P1 — Job nhắc hạn giấy tờ áp dụng cả cho `TruckDocument` (mốc 30 và 7 ngày, chống gửi trùng), dùng chung truy vấn hợp nhất với hồ sơ tài xế. `/api/drivers/expiring` được mở rộng thành `/api/compliance/expiring` `[ĐỀ XUẤT]`.
- **BR-TRK-04** `[MỚI]` · P1 — Trạng thái khai thác xe: `ACTIVE`, `MAINTENANCE`, `OUT_OF_SERVICE`, `INACTIVE`. Chỉ xe `ACTIVE` được gắn vào Trip.
- **BR-TRK-05** `[MỚI]` `[ĐỀ XUẤT]` · P2 — Rơ-moóc / sơ-mi rơ-moóc được quản lý như tài sản riêng (có hồ sơ pháp lý riêng) và gắn với đầu kéo theo từng Trip.

#### 16.3. Dữ liệu thiết bị giám sát hành trình `[MỚI]` `[ĐỀ XUẤT]` · P2

- Tích hợp nhà cung cấp thiết bị để lấy: vị trí, vận tốc, quãng đường, thời gian lái liên tục, sự kiện dừng/đỗ.
- Dùng làm nguồn `GPS_TRACKER` cho mốc giờ điểm dừng (BR-STOP-04), quãng đường thực tế (lệnh `complete` của Trip) và thời gian lái (mục 17.5).

---

### 17. Hồ sơ tài xế 360°, PII & Cổng đủ điều kiện

#### 17.1. Chức năng `[HIỆN TRẠNG]`

- Danh bạ `GET /api/drivers` (tìm theo tên/email, trạng thái, `availability`).
- `GET /api/drivers/{driverId}/profile-summary`, `GET /api/drivers/expiring`; job `DriverProfileExpiryReminderJob` (mốc 30 và 7 ngày, chống gửi trùng).
- 11 nhóm hồ sơ: hồ sơ cá nhân, liên hệ khẩn cấp, GPLX, khám sức khỏe, chứng chỉ, hợp đồng lao động, bảo hiểm, người phụ thuộc, tài khoản ngân hàng, trạng thái vận hành, tai nạn & vi phạm. Các nhánh `/sensitive` chỉ ADMIN truy cập.

#### 17.2. Quy tắc dữ liệu

- **BR-DRV-01** `[MỚI]` · P1 — Chỉ được xóa bản ghi hồ sơ con (GPLX, khám SK, hợp đồng…) khi nhập nhầm và chưa từng được dùng làm căn cứ (chưa qua cổng đủ điều kiện, chưa dùng tính lương). Các trường hợp khác chuyển `INACTIVE` hoặc ghi ngày kết thúc.
- **BR-DRV-02** `[SỬA]` · P0 — Xem đầy đủ PII theo BR-GLB-12 (lý do + nhật ký).
- **BR-DRV-03** `[HIỆN TRẠNG]` — Mã SHA-256 chống trùng số GPLX trong cùng tenant.
- **BR-DRV-04** `[MỚI]` — Tài khoản ngân hàng tài xế có trạng thái `PENDING_VERIFICATION`, `VERIFIED`, `INACTIVE`; chỉ thay đổi theo quy trình BR-PAYOUT-02.

#### 17.3. Hạng GPLX ↔ loại xe `[MỚI]` · P1

- Bảng cấu hình `LicenseClassRule(licenseClass, vehicleCategory, maxGrossWeight, trailerAllowed, effectiveFrom)` có phiên bản, do ADMIN cấu hình theo quy định hiện hành `[ĐÃ XÁC MINH X-06]`. Cổng đủ điều kiện tra bảng này; không hard-code hạng bằng trong code.
- Xe phải lưu riêng **khối lượng toàn bộ theo thiết kế** (theo giấy kiểm định) và **trọng tải**: GPLX mới xét theo khối lượng toàn bộ, GPLX cũ xét theo trọng tải.

**Dữ liệu khởi tạo — GPLX cấp theo Luật TTATGT đường bộ 2024 (Điều 57), các hạng liên quan xe tải:**

| Hạng | Được lái | Thời hạn |
|---|---|---|
| B | Ô tô tải, ô tô chuyên dùng có khối lượng toàn bộ theo thiết kế đến 3.500 kg; kéo rơ-moóc đến 750 kg | 10 năm |
| C1 | Ô tô tải, ô tô chuyên dùng trên 3.500 kg đến 7.500 kg; kéo rơ-moóc đến 750 kg; các xe của hạng B | 10 năm |
| C | Ô tô tải, ô tô chuyên dùng trên 7.500 kg; kéo rơ-moóc đến 750 kg; các xe của hạng B, C1 | 5 năm |
| BE | Xe hạng B kéo rơ-moóc trên 750 kg | 5 năm |
| C1E | Xe hạng C1 kéo rơ-moóc trên 750 kg | 5 năm |
| CE | Xe hạng C kéo rơ-moóc trên 750 kg; ô tô đầu kéo kéo sơ-mi rơ-moóc (xe container) | 5 năm |

**Dữ liệu khởi tạo — GPLX cấp trước 01/01/2025 (Điều 89; dùng đến hết hạn ghi trên bằng):**

| Hạng cũ | Được lái | Khi đổi, cấp lại |
|---|---|---|
| B2 | Ô tô tải, máy kéo trọng tải dưới 3.500 kg | Sang B hoặc C1 |
| C | Ô tô tải, máy kéo trọng tải từ 3.500 kg trở lên; các xe của hạng B1, B2 | Theo Điều 89 |
| FC | Các xe của hạng C khi kéo rơ-moóc; ô tô đầu kéo kéo sơ-mi rơ-moóc | Theo Điều 89 |

ADMIN đối chiếu văn bản hợp nhất Luật TTATGT đường bộ (55/VBHN-VPQH ngày 23/03/2026) khi nhập bảng.

#### 17.4. Cổng tự phục vụ tài xế `[SỬA]` · P0

- **Gỡ toàn bộ** `/api/driver/me/**` (hồ sơ, liên hệ khẩn cấp, GPLX, khám SK, chứng chỉ, hợp đồng, bảo hiểm, người phụ thuộc, tài khoản ngân hàng, trạng thái vận hành, phiếu lương). Tài xế không có tài khoản (G-02).
- Kiểm thử: mọi route này trả `404`.

#### 17.5. Cổng kiểm tra đủ điều kiện (`AssignmentEligibility`) `[MỚI]` · P0

**Bắt buộc gọi khi:** gán tài xế vào Trip; đặt hoặc đổi xe của Trip; duyệt đề xuất AI Dispatch; chấp nhận phương án Optimization; lệnh `dispatch` của Trip (kiểm tra lại lần cuối). Trip `SUBCONTRACT` dùng bộ kiểm tra rút gọn ở mục 28.

**Đầu vào:** tài xế, xe, khoảng thời gian dự kiến của Trip, danh sách Load (trọng lượng, hàng nguy hiểm), tuyến dự kiến.

| # | Kiểm tra | Mức khi không đạt |
|---|---|---|
| 1 | Tài xế `ACTIVE`, trạng thái vận hành sẵn sàng (không nghỉ phép/đình chỉ) trong suốt thời gian Trip | `BLOCK` |
| 2 | GPLX còn hiệu lực đến hết thời gian dự kiến của Trip và đúng hạng với xe/rơ-moóc (mục 17.3) | `BLOCK` |
| 3 | Khám sức khỏe còn hiệu lực | `BLOCK` |
| 4 | Hàng nguy hiểm: tài xế có chứng chỉ phù hợp; xe có biển báo, giấy phép và nhóm hàng phù hợp | `BLOCK` |
| 5 | Xe `ACTIVE`; đăng kiểm, bảo hiểm bắt buộc, phù hiệu còn hiệu lực | `BLOCK` |
| 6 | Thiết bị giám sát hành trình đang truyền dữ liệu | `WARN` `[ĐÃ CHỐT Q-NV-11]` |
| 7 | Lái liên tục không quá 4 giờ (khoản 1 Điều 64 Luật TTATGT đường bộ, sửa đổi bởi Luật 118/2025/QH15, hiệu lực 01/7/2026): kế hoạch Trip phải có điểm nghỉ; vượt do bất khả kháng hoặc trở ngại khách quan phải ghi lý do `[ĐÃ XÁC MINH X-01]` | `BLOCK` |
| 7b | Thời giờ làm việc theo Bộ luật Lao động: bình thường ≤ 8 giờ/ngày và ≤ 48 giờ/tuần (nếu doanh nghiệp quy định theo tuần: ≤ 10 giờ/ngày); làm thêm ≤ 50% giờ bình thường trong ngày (tổng ≤ 12 giờ/ngày khi tính theo tuần), ≤ 40 giờ/tháng, ≤ 200 giờ/năm (300 giờ với trường hợp luật cho phép) | `WARN` (cần dữ liệu chấm công hoặc thiết bị giám sát hành trình) |
| 8 | Tổng trọng lượng Load ≤ tải trọng cho phép của xe | `BLOCK` |
| 9 | Tài xế/xe không thuộc Trip khác chồng thời gian (BR-TRIP-06) | `BLOCK` |
| 10 | Giấy tờ hết hạn trong vòng 7 ngày sau thời điểm Trip dự kiến kết thúc | `WARN` |

- **BR-ELIG-01** · P0 — Kết quả trả về `PASS` / `WARN` / `BLOCK` kèm danh sách mã lý do. Kết quả được lưu (`EligibilityCheck`) và gắn với lần gán.
- **BR-ELIG-02** · P0 — Với `WARN`, người gán phải xác nhận đã đọc cảnh báo.
- **BR-ELIG-03** · P0 — Với `BLOCK`, không cho gán.
- **BR-ELIG-04** · P0 — Chỉ ADMIN/OWNER được bỏ qua `BLOCK`, lý do bắt buộc, lưu `EligibilityOverride`. **Không** được bỏ qua kiểm tra số 2 (GPLX hết hạn/sai hạng) và số 4 (hàng nguy hiểm).
- **BR-ELIG-05** · P1 `[ĐÃ XÁC MINH X-01]` — Quy tắc thời gian lái và thời giờ làm việc (kiểm tra số 7, 7b) cấu hình thành bảng tham số có phiên bản và ngày hiệu lực, vì quy định Việt Nam đã thay đổi trong năm 2026 (Phụ lục A).

---

### 18. AI kiểm tra thiếu sót dữ liệu đơn hàng (`AI Gap Detection`)

- Chức năng `[HIỆN TRẠNG]`: `GET /api/ai/gaps`, `POST /api/ai/gaps/check`, `POST /api/ai/gaps/{id}/answer`, `POST /api/ai/gaps/{id}/dismiss` (lý do, lưu `AiLoadGapHistory`). Gap `OPEN` tự chuyển `RESOLVED` khi dữ liệu Load được sửa hợp lệ.
- **BR-GAP-01** `[MỚI]` · P1 — Mức độ gap: `BLOCKING` (chặn việc gắn Load vào Trip, ví dụ thiếu tọa độ, thiếu khung giờ, thiếu trọng lượng) và `WARNING`.
- **BR-GAP-02** `[MỚI]` — Gap `BLOCKING` không được `dismiss`; chỉ được giải quyết bằng cách sửa dữ liệu.
- **BR-GAP-03** `[MỚI]` — Các kiểm tra mức `BLOCKING` chạy bằng quy tắc xác định trong code. AI chỉ bổ sung gợi ý mức `WARNING`.

---

### 19. AI Điều phối & Khung Tối ưu hóa

#### 19.1. Hiện trạng `[HIỆN TRẠNG]`

- AI Dispatch (`/api/ai`): `POST /dispatch/runs`, `GET /dispatch/sessions`, `GET /dispatch/sessions/{id}`, `GET /dispatch/pending`, `POST /dispatch/decisions/{id}/approve`, `POST /dispatch/decisions/{id}/reject`, `POST /dispatch/sessions/{id}/cancel`, `GET /loads/{loadId}/status`, `POST /loads/overview`, `POST /loads/{loadId}/rerun`, `GET /runs`, `GET /config`, `GET /features`.
- Optimization (`/api/optimization`): `/policies`, `/qualified-inputs` (kèm `/forecasts`), `/runs`, `POST /runs/{id}/assignments/{candidateId}/accept`.

#### 19.2. Quy tắc `[SỬA]`

- **BR-AI-01** · P0 — AI chỉ **đề xuất**. Duyệt đề xuất hoặc chấp nhận phương án gọi **cùng command** gán chuyến như thao tác thủ công và đi qua cổng đủ điều kiện (mục 17.5). Không có đường gán riêng cho AI.
- **BR-AI-02** · P1 `[ĐÃ CHỐT Q-NV-12]` — Optimization là lõi kiểm tra khả thi + chấm điểm (xác định, có kiểm toán). AI Dispatch là lớp giải thích/hội thoại dùng kết quả của Optimization, không tự chấm điểm song song; `DispatchEvidenceService` chuyển sang cung cấp bằng chứng đầu vào cho Optimization `[ĐỀ XUẤT]`.
- **BR-AI-03** · P0 — Dữ liệu gửi nhà cung cấp LLM theo BR-GLB-12: dùng mã định danh thay họ tên, SĐT, số giấy tờ, số tài khoản. Ghi nhà cung cấp, model, loại dữ liệu đã gửi vào nhật ký (`GET /api/ai/runs`). Tenant bật/tắt được từng nhà cung cấp.
- **BR-AI-04** `[HIỆN TRẠNG]` — Kiểm soát đồng thời và TTL của đề xuất. Đề xuất có bằng chứng đã hết hạn (`expiresAt`, `maxAgeSeconds`) không được duyệt.

---

## PHẦN VI. NGHIỆP VỤ PHỤ & HẠ TẦNG

### 20. Danh mục nền tảng

- **Khách hàng** (`/api/customers`) `[HIỆN TRẠNG]`: CRUD, tìm theo tên/email/SĐT/MST; chặn xóa khách đã có đơn/hóa đơn. `[SỬA]` Bổ sung: tên pháp lý xuất hóa đơn, MST, địa chỉ xuất hóa đơn, email nhận HĐĐT, `paymentTermDays`, `billingMode` (`PER_LOAD` | `PERIOD_STATEMENT`), kỳ đối soát, người liên hệ đối soát, `creditLimit` `[ĐỀ XUẤT]`. Khách ngừng giao dịch chuyển `INACTIVE`.
- **Bãi / trạm** (`/api/terminals`) `[HIỆN TRẠNG]`: CRUD; mã trạm duy nhất không phân biệt hoa thường; chặn xóa khi đang được dùng.
- **Container** (`/api/containers`) `[HIỆN TRẠNG]`: tra cứu theo bãi. `[SỬA]` Mở rộng ở mục 30.
- **Tài liệu** (`/api/documents`) `[HIỆN TRẠNG]`: tra cứu, tự tính trạng thái sắp/đã hết hạn. `[SỬA]` Tài liệu đã gắn làm chứng từ (POD, chứng từ chi phí, biên bản, chứng từ hóa đơn…) không được xóa (BR-GLB-01); thay thế bằng phiên bản mới.

### 21. Nhân sự, Vai trò & Phiên đăng nhập

- **Nhân sự** (`/api/employees`) `[HIỆN TRẠNG]`: CRUD; chỉ ADMIN đổi vai trò. `[SỬA]` Nhân sự nghỉ việc thì khóa tài khoản và thu hồi phiên ngay; không xóa hồ sơ.
- **Vai trò** (`/api/roles`) `[HIỆN TRẠNG]`: `TenantRole` + `TenantRoleClaim`, `normalizedName` duy nhất. `[SỬA]` Ma trận ở mục I.3 là **mẫu mặc định**. Vai trò tùy chỉnh vẫn chịu BR-GLB-04, BR-GLB-05 và ma trận SoD (mục I.4); không cấu hình được để bỏ qua các quy tắc này.
- **Người dùng hiện tại** `GET /api/me` `[HIỆN TRẠNG]`.
- `[SỬA]` Bỏ vai trò `DRIVER`.

### 22. Báo cáo

Giữ nguyên danh mục báo cáo v1 `[HIỆN TRẠNG]`: điều hành, tài chính tháng, doanh thu & công nợ, chi phí, hiệu suất vận hành, lợi nhuận, đội xe, xếp hạng tài xế. Mọi báo cáo kiểm tra khoảng thời gian qua `ReportPeriodValidation`. Thay đổi:

- **BR-RPT-01** `[SỬA]` — Khoảng thời gian là ngày nghiệp vụ theo múi giờ tenant (BR-GLB-07).
- **BR-RPT-02** `[SỬA]` — Tuổi nợ tính theo `dueDate` (BR-INV-05); hiển thị riêng tiền chưa phân bổ.
- **BR-RPT-03** `[SỬA]` — Chỉ số "CPM" (chi phí/dặm) đổi thành chi phí/km.
- **BR-RPT-04** `[SỬA]` — Lợi nhuận hiển thị cả "theo hóa đơn" và "dự kiến", kèm cờ `PROVISIONAL` (BR-PROF-02, BR-PROF-03).
- **BR-RPT-05** `[SỬA]` — Xếp hạng tài xế chỉ tính ngoại lệ có `responsibility = DRIVER`; trễ do khách đổi lịch hoặc bất khả kháng không bị trừ điểm. Công thức v2: 60% giao đúng giờ, 25% lấy hàng đúng giờ, 15% sự cố do tài xế; xếp hạng A/B/C theo ngưỡng điểm cấu hình `[ĐÃ CHỐT Q-NV-16]`. Thiếu dữ liệu thì trả "Chưa đủ dữ liệu", không chia lại trọng số `[ĐÃ CHỐT Q-NV-25]`.
- **BR-RPT-06** `[MỚI]` — Báo cáo bổ sung: công nợ phải trả (mục 28), tạm ứng chưa quyết toán (mục 26), chênh lệch nhiên liệu so với định mức (mục 27), giấy tờ xe/tài xế sắp hết hạn.

### 23. Tích hợp Lark `[HIỆN TRẠNG]`

- SSO OAuth (`/api/auth/lark/authorize`, `/login`, `/callback`) với `state` dùng một lần lưu DB (`oauth_state_nonces`).
- Đồng bộ Lark Base cho Loads/Drivers (`/api/lark/base/**`), có sync lease, chỉ chạy ở `sandbox`.
- Nhận webhook sự kiện `POST /api/lark/events`: xác thực, giải mã, khử trùng.
- `[SỬA]` Job đồng bộ và webhook tuân thủ BR-GLB-08. Dữ liệu tài xế đẩy sang Lark Base không gồm trường PII nhạy cảm (số CCCD, số tài khoản, người phụ thuộc).
- Mở production sau khi đối chiếu xong dữ liệu sandbox `[ĐÃ CHỐT Q-NV-15]`.

### 24. Thông báo nội bộ

- `[HIỆN TRẠNG]`: `GET /api/notifications`, `GET /api/notifications/{id}`, `POST /api/notifications/mark-all-read`; người dùng chỉ đọc được thông báo của chính mình.
- `[MỚI]` Các sự kiện bắt buộc phát thông báo:

| Sự kiện | Người nhận |
|---|---|
| Giấy tờ tài xế/xe sắp hết hạn (30 / 7 ngày) | DISPATCHER, ADMIN |
| Ngoại lệ quá hạn xử lý | Người xử lý, DISPATCHER phụ trách |
| Bỏ qua cổng đủ điều kiện (`EligibilityOverride`) | OWNER |
| Đổi tài khoản ngân hàng tài xế | OWNER |
| Tự duyệt (`allowSelfApproval`) | OWNER |
| Hóa đơn quá hạn thanh toán | ACCOUNTANT |
| HĐĐT phát hành lỗi | ACCOUNTANT |
| Tạm ứng quá hạn quyết toán | ACCOUNTANT, DISPATCHER |
| Chênh lệch nhiên liệu vượt ngưỡng | DISPATCHER, ACCOUNTANT |

### 25. Hạ tầng

- Health/readiness/build `[HIỆN TRẠNG]`: `GET /health`, `/health/live` (không truy vấn DB); `GET /api/health`, `/health/ready` (`503` khi DB lỗi); `GET /api/internal/build`.
- An toàn đầu vào `[HIỆN TRẠNG]`: whitelist trường sắp xếp (`QuerySortPolicy`), giới hạn kích thước trang (`PaginationValidator`), cấm client truyền URL OSRM (chống SSRF), không ghi log token/mật khẩu/PII.
- Các quy tắc áp dụng: BR-GLB-08 (cách ly tenant), BR-GLB-10 (tiền tệ), BR-GLB-11 (chống trùng), BR-GLB-12 (PII), BR-GLB-13 (nhật ký thay đổi), BR-GLB-14 (lưu trữ).

---

## PHẦN VII. NGHIỆP VỤ BỔ SUNG CHO DOANH NGHIỆP VẬN TẢI VIỆT NAM `[MỚI]`

### 26. Tạm ứng & Quyết toán tạm ứng chuyến (`TripAdvance`) · P1

**Mục đích:** Quản lý tiền tài xế ứng trước để chi dọc đường (dầu, cầu đường, bốc xếp, bến bãi, ăn uống theo chế độ) và quyết toán lại bằng chứng từ khi về.

**Luồng:**
1. Văn phòng lập đề nghị tạm ứng cho tài xế theo Trip; số tiền đề xuất theo định mức tạm ứng của tuyến/loại xe.
2. Người duyệt (khác người lập) duyệt.
3. Chi tiền: tiền mặt có phiếu chi + ký nhận, hoặc chuyển khoản vào tài khoản `VERIFIED`.
4. Tài xế chi dọc đường, về nộp chứng từ.
5. Kế toán lập quyết toán tạm ứng: mỗi khoản chi hợp lệ thành một `Expense` (nguồn tiền `TRIP_ADVANCE`) gắn Trip.
6. Chênh lệch = số tạm ứng − tổng chi hợp lệ. Dương: tài xế nộp lại (phiếu thu) hoặc thu hồi theo BR-ADV-04. Âm: công ty chi bù.

```mermaid
stateDiagram-v2
  [*] --> REQUESTED
  REQUESTED --> APPROVED: duyệt
  REQUESTED --> REJECTED: từ chối (lý do)
  APPROVED --> DISBURSED: đã chi tiền
  DISBURSED --> SETTLEMENT_SUBMITTED: nộp chứng từ quyết toán
  SETTLEMENT_SUBMITTED --> SETTLED: duyệt quyết toán và xử lý chênh lệch
  REQUESTED --> CANCELLED
  APPROVED --> CANCELLED
```

- **BR-ADV-01** · P1 — Bảng định mức tạm ứng (`AdvanceNorm`: tuyến / loại xe / số ngày / số tiền) có phiên bản. Đề nghị vượt định mức cần cấp duyệt cao hơn (BR-GLB-05).
- **BR-ADV-02** · P1 — Không lập tạm ứng mới cho tài xế đang có tạm ứng `DISBURSED` quá hạn quyết toán, hoặc có tổng dư tạm ứng vượt ngưỡng cấu hình.
- **BR-ADV-03** · P1 — Hạn nộp quyết toán: tham số T-05 (mặc định 3 ngày) sau khi Trip `COMPLETED`; quá hạn thì thông báo.
- **BR-ADV-04** · P1 — Dư tạm ứng chưa nộp lại tại thời điểm quyết toán lương được đưa vào quyết toán dưới dạng `ADVANCE_RECOVERY`, **chỉ khi** có thỏa thuận tạm ứng bằng văn bản (ký khi nhận việc) cho phép thu hồi từ thu nhập `[ĐÃ CHỐT Q-NV-13]`. Kết quả xác minh `[ĐÃ XÁC MINH X-05]` — **hợp lệ có điều kiện**: chế độ kế toán cho phép xử lý tạm ứng chi không hết bằng cách nộp lại quỹ hoặc trừ vào lương (TK 141 → TK 334), nhưng việc trừ vào lương phải theo Điều 102 Bộ luật Lao động (mỗi tháng không quá 30% tiền lương thực trả sau bảo hiểm bắt buộc và thuế TNCN). Vì vậy:
  1. Doanh nghiệp phải có quy chế tạm ứng nội bộ và thỏa thuận ký với tài xế.
  2. Ưu tiên yêu cầu tài xế nộp lại tiền trước; chỉ trừ lương khi quá hạn quyết toán (BR-ADV-03).
  3. Khoản thu hồi qua lương tính chung vào trần 30% cùng khoản bồi thường (BR-PAY-03); phần vượt chuyển kỳ sau.
- **BR-ADV-05** · P0 — Mỗi tạm ứng chỉ quyết toán một lần (BR-GLB-03); lệnh chi có `idempotencyKey`; người duyệt ≠ người lập.
- **BR-ADV-06** — Khoản chi không có chứng từ hợp lệ: kế toán chọn không chấp nhận (tài xế hoàn lại), hoặc chấp nhận với ghi chú "không chứng từ" (không được khấu trừ thuế đầu vào).

Endpoint `[ĐỀ XUẤT]`: `POST/GET /api/trip-advances`, `POST /api/trip-advances/{id}/approve`, `/reject`, `/disburse`, `/settlement`, `/settlement/approve`.

### 27. Định mức nhiên liệu & Đối chiếu dầu · P1

- **Định mức** (`FuelNorm`) có phiên bản, theo xe hoặc loại xe: lít/100 km khi có hàng, lít/100 km khi chạy rỗng, hệ số điều chỉnh (tải nặng, đường đèo…) `[ĐỀ XUẤT]`.
- **Giao dịch đổ dầu** (`FuelPurchase`): xe, Trip (nếu có), thời điểm, số lít, đơn giá, thành tiền, chỉ số công-tơ-mét, nơi đổ, hình thức thanh toán (thẻ dầu, tiền tạm ứng, công nợ cây dầu). Mỗi giao dịch tương ứng một `Expense` loại `FUEL`.
- **Đối chiếu** theo Trip hoặc theo kỳ:

  ```text
  dầu định mức = quãng đường có hàng × định mức có hàng + quãng đường rỗng × định mức rỗng (× hệ số)
  dầu thực tế  = Σ lít đổ trong kỳ (± chênh lệch tồn bình đầu/cuối kỳ nếu có đo)
  chênh lệch % = (thực tế − định mức) / định mức
  ```

- **BR-FUEL-01** — Chênh lệch vượt ngưỡng cấu hình (tham số T-06, mặc định 10%) thì tạo ngoại lệ `FUEL_VARIANCE`, yêu cầu giải trình.
- **BR-FUEL-02** — Tiết kiệm so với định mức có thể được **thưởng** theo chính sách. Vượt định mức không tự động trừ lương (BR-SET-03). Trường hợp có căn cứ thất thoát/gian lận xử lý qua quy trình kỷ luật và bồi thường.
- **BR-FUEL-03** — Quãng đường dùng để đối chiếu lấy từ Trip `COMPLETED`, ưu tiên dữ liệu thiết bị giám sát hành trình.

### 28. Công nợ phải trả & Xe thuê ngoài (`AP & Subcontract`) · P1

**Nhà cung cấp** (`Vendor`): loại (`FUEL_STATION` – cây dầu, `GARAGE` – gara, `CARRIER` – nhà xe/đối tác vận tải, `PORT_DEPOT` – cảng/bãi, `OTHER`), MST, tài khoản ngân hàng (đổi tài khoản theo quy trình tương tự BR-PAYOUT-02), điều khoản thanh toán.

**Xe thuê ngoài:**
- Trip có `carrierType` = `OWN` | `SUBCONTRACT`.
- Trip `SUBCONTRACT` gắn `vendorId` (nhà xe), biển số xe và tên tài xế của nhà xe (dữ liệu tham chiếu), giá thuê thỏa thuận. Không phát sinh phân công tài xế nội bộ, không vào quyết toán lương.
- Bộ kiểm tra rút gọn của cổng đủ điều kiện: bắt buộc có giấy tờ do nhà xe cung cấp, gồm đăng kiểm và bảo hiểm bắt buộc của xe, GPLX của tài xế, còn hiệu lực trong suốt thời gian Trip. Chỉ có cam kết của nhà xe là không đủ `[ĐÃ CHỐT Q-NV-05]`.
- Chi phí thuê xe sinh `ShipmentCost` loại `SUBCONTRACT` (biến đổi) khi hóa đơn nhà xe được duyệt.

**Hóa đơn đầu vào:**

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> SUBMITTED
  SUBMITTED --> APPROVED: duyệt (người khác người lập)
  SUBMITTED --> REJECTED
  APPROVED --> PARTIALLY_PAID
  APPROVED --> PAID
  PARTIALLY_PAID --> PAID
```

- **BR-AP-01** · P1 — Hóa đơn nhà cung cấp (`VendorBill`) ghi nhận thông tin hóa đơn đầu vào (MST, mẫu số, ký hiệu, số, ngày, thuế suất). Trùng bộ (MST người bán + ký hiệu + số) thì chặn.
- **BR-AP-02** · P1 — Mỗi chuyến thuê ngoài chỉ gắn 1 hóa đơn nhà xe hiệu lực (BR-GLB-03).
- **BR-AP-03** · P1 — Phiếu chi nhà cung cấp (`VendorPayment`) phân bổ cho nhiều hóa đơn, tương tự mục 7. Người lập ≠ người duyệt. Tài khoản đích chỉ lấy từ hồ sơ nhà cung cấp đã xác minh.
- **BR-AP-04** — Không xóa hóa đơn/phiếu chi đã duyệt (BR-GLB-01).
- Có báo cáo tuổi nợ phải trả theo từng nhà cung cấp.

Endpoint `[ĐỀ XUẤT]`: `/api/vendors/**`, `/api/vendor-bills/**`, `/api/vendor-payments/**`.

### 29. Đối soát cước kỳ & Hóa đơn điện tử

Đã đặc tả tại mục 6.3 (bảng kê kỳ), 6.5 (xử lý sai sót theo quy định Việt Nam) và 6.6 (tích hợp nhà cung cấp HĐĐT).

### 30. Vận tải container `[ĐỀ XUẤT]` · P2

Mở rộng `Container` thành nghiệp vụ theo lô container:

| Nhóm | Trường chính |
|---|---|
| Thông tin lô | Hãng tàu, số booking / lệnh giao hàng, số container, loại (20', 40', 40' cao…), số seal, cảng/bãi lấy, cảng/bãi hạ |
| Hạn miễn phí | Hạn lưu bãi tại cảng, hạn giữ container (trả rỗng), nơi trả rỗng |
| Chứng từ | Phiếu giao nhận container, phiếu đóng/rút hàng |
| Phí phát sinh | Nâng/hạ, lưu bãi, lưu container quá hạn, vệ sinh/sửa chữa vỏ, cược vỏ |

- **BR-CONT-01** — Cảnh báo trước khi hết hạn miễn phí (số giờ/ngày cấu hình).
- **BR-CONT-02** — Phí quá hạn do khách (chậm đóng/rút hàng) thành phụ phí `STORAGE` phía thu khách; do công ty thì ghi chi phí.
- **BR-CONT-03** — Tiền cược vỏ theo dõi như khoản phải thu từ hãng tàu cho tới khi được hoàn cược.

### 31. Xuất dữ liệu kế toán & Khóa kỳ · P1

- **Xuất dữ liệu** `[ĐỀ XUẤT]`: hóa đơn bán ra, phiếu thu, chi phí/hóa đơn đầu vào, phiếu chi, bảng lương; theo mẫu nhập của phần mềm kế toán doanh nghiệp đang dùng (MISA, Fast…). Mỗi lần xuất có mã lô và danh sách chứng từ; chứng từ đã xuất mà xuất lần nữa phải được đánh dấu "xuất lại".
- **Khóa kỳ** (`AccountingPeriod`: `OPEN → CLOSED`): sau khi khóa, không tạo/sửa/hủy chứng từ tài chính có ngày thuộc kỳ đó; mọi điều chỉnh ghi vào kỳ đang mở. Chỉ OWNER được mở lại kỳ, lý do bắt buộc.

---

## PHẦN VIII. BẢNG BẤT BIẾN LIÊN PHÂN HỆ `[MỚI]` · P0–P1

Các bất biến dưới đây phải được kiểm tra phía server tại đúng điểm chặn và có test tự động.

| Mã | Bất biến | Điểm chặn |
|---|---|---|
| BB-01 | Load chỉ thuộc tối đa 1 Trip đang hoạt động | Gắn Load vào Trip |
| BB-02 | Xe có tối đa 1 Trip `ACTIVE` / `IN_PROGRESS` tại một thời điểm | `dispatch` |
| BB-03 | Tài xế không có 2 phân công chồng thời gian | Gán tài xế |
| BB-04 | Mọi đường gán xe/tài xế đều đi qua cổng đủ điều kiện | Gán thủ công, duyệt đề xuất AI, chấp nhận Optimization, `dispatch` |
| BB-05 | Trip chỉ `COMPLETED` khi mọi điểm dừng `DEPARTED` / `SKIPPED` | `complete` |
| BB-06 | Load chỉ `DELIVERED` khi mọi điểm giao có kết quả và POD | Chuyển trạng thái Load |
| BB-07 | Không phát hành hóa đơn chính khi Load chưa `DELIVERED` / `RETURNED`, hoặc khi ảnh chụp định giá `STALE` | `billing/primary`, `issue` |
| BB-08 | Không hủy Load đang có hóa đơn chính hiệu lực | `loads/{id}/cancel` |
| BB-09 | Đầu vào định giá đổi sau khi chốt → ảnh chụp chuyển `STALE` | Sửa Load, phiếu điều chỉnh đơn, sửa quãng đường tính cước |
| BB-10 | Mỗi nguồn chỉ được một bên tiêu thụ cùng loại (sổ tiêu thụ) | Hóa đơn, bảng kê, quyết toán, sổ chi phí, phí chờ, tạm ứng, hóa đơn nhà xe |
| BB-11 | Quyết toán chỉ gồm Trip `COMPLETED` | `settlement/calculate` |
| BB-12 | Kỳ quyết toán của một tài xế không chồng ngày | `settlement/calculate` |
| BB-13 | Bảng lương không bỏ sót tài xế có Trip hoàn thành khi chưa có xác nhận | `payroll/runs/calculate` |
| BB-14 | Chi lương chỉ vào tài khoản `VERIFIED` | Lên lịch và gửi lệnh chi |
| BB-15 | Người duyệt ≠ người lập với phê duyệt tài chính | Mọi lệnh `approve` / `lock` / `dispatch` tài chính |
| BB-16 | Không xóa chứng từ, trừ bản nháp chưa liên kết | Mọi `DELETE` |
| BB-17 | Không ghi chứng từ vào kỳ kế toán đã khóa | Mọi lệnh tạo/sửa chứng từ tài chính |
| BB-18 | Mọi truy vấn và job nền chỉ thấy dữ liệu của tenant hiện hành | Tầng kết nối (mỗi tenant một database) |
| BB-19 | Tổng khấu trừ bồi thường và thu hồi tạm ứng không vượt 30% lương thực trả sau bảo hiểm và thuế | `payroll/runs/calculate` |
| BB-20 | Phân bổ thu tiền không vượt số dư hóa đơn và không vượt số tiền phiếu thu | Phân bổ phiếu thu |

---

## PHẦN IX. LUỒNG TỔNG THỂ `[SỬA]`

```mermaid
flowchart LR
  CUST["Khách hàng &<br/>Hợp đồng cước"] --> LOAD["Đơn hàng (Load)"]
  LOAD --> GAP["AI Gap"]
  LOAD --> TRIP["Chuyến (Trip)"]
  TRK["Xe & Hồ sơ pháp lý xe"] --> ELIG{"Cổng đủ điều kiện"}
  DRV["Hồ sơ tài xế"] --> ELIG
  AID["AI Dispatch / Optimization"] --> ELIG
  ELIG --> TRIP
  TRIP --> ADV["Tạm ứng chuyến"]
  TRIP --> STOP["Điểm dừng<br/>(mốc giờ có nguồn)"]
  STOP --> POD["POD"]
  STOP --> DET["Phí chờ & Phụ phí"]
  POD --> RATE["Định giá (snapshot)"]
  DET --> RATE
  RATE --> STMT["Bảng kê kỳ"]
  RATE --> INV["Hóa đơn"]
  STMT --> INV
  INV --> EINV["HĐĐT (nhà cung cấp)"]
  INV --> AR["Phiếu thu & Phân bổ<br/>Công nợ phải thu"]
  ADV --> EXP["Chi phí (Expense)"]
  FUEL["Đổ dầu & Định mức"] --> EXP
  EXP --> COST["Sổ chi phí đơn"]
  SUB["Xe thuê ngoài"] --> AP["Công nợ phải trả"]
  AP --> COST
  TRIP --> SET["Quyết toán tài xế"]
  DET --> SET
  ADV --> SET
  SET --> PRUN["Bảng lương"]
  SET --> COST
  PRUN --> SLIP["Phiếu lương"]
  PRUN --> PAYOUT["Chi lương & Đối soát"]
  INV --> PROF["Lợi nhuận & KPI"]
  COST --> PROF
  INV --> ACC["Xuất kế toán & Khóa kỳ"]
  AR --> ACC
  AP --> ACC
  PRUN --> ACC
```

---

## PHẦN X. QUYẾT ĐỊNH ĐÃ CHỐT, ĐIỂM CÒN MỞ & THAM SỐ MẶC ĐỊNH `[SỬA]`

### X.1. Quyết định đã chốt (16/12/2026)

| Mã | Câu hỏi | Quyết định | Áp dụng tại |
|---|---|---|---|
| Q-NV-01 | Thị trường mục tiêu | **Chỉ Việt Nam**; bỏ Gói pháp lý US, gỡ Stripe | G-01, BR-TAX-03, BR-PAYOUT-03 |
| Q-NV-02 | Đơn vị đo | Đổi sang km/kg, đổi tên cột, quy đổi dữ liệu cũ | G-05, BR-GLB-09 |
| Q-NV-03 | Mô hình tài xế | Cả HĐLĐ và khoán; tài xế khoán trả qua công nợ phải trả | G-06, BR-DPP-05, BR-SET-06, BR-PAY-04 |
| Q-NV-04 | Cách xuất hóa đơn | Cấu hình theo từng khách; mặc định bảng kê tháng | Mục 6.3 |
| Q-NV-05 | Xe thuê ngoài | Có dùng; bắt buộc giấy tờ đăng kiểm, bảo hiểm, GPLX | Mục 28 |
| Q-NV-06 | Phí chờ | Tính đến lúc xe rời điểm; xe đến trễ thì phía tài xế do kế toán quyết từng trường hợp | Mục 8.3, BR-DET-04 |
| Q-NV-07 | Chia chi phí chuyến nhiều đơn | Trọng lượng × km có hàng | BR-COST-02 |
| Q-NV-08 | Ngày ghi nhận doanh thu quản trị | Ngày giao hàng (thuế vẫn theo ngày hóa đơn) | BR-GLB-07 |
| Q-NV-09 | Công ty chỉ có 1 kế toán | Được tự duyệt dưới hạn mức, có nhật ký cho OWNER | BR-GLB-04 |
| Q-NV-10 | Hạn mức duyệt | Chủ DN tự cấu hình; chưa cấu hình thì không được tự duyệt | BR-GLB-05 |
| Q-NV-11 | Thiết bị giám sát hành trình mất tín hiệu khi xuất bến | Cảnh báo | Mục 17.5 (#6) |
| Q-NV-12 | Lõi điều phối | Optimization làm lõi; AI Dispatch giải thích | BR-AI-02 |
| Q-NV-13 | Thu hồi dư tạm ứng từ thu nhập | Có, theo thỏa thuận ký khi nhận việc | BR-ADV-04 |
| Q-NV-14 | Kênh gửi phiếu lương | Văn phòng gửi PDF qua Lark/Zalo | BR-SLIP-04 |
| Q-NV-15 | Lark Base production | Bật sau khi đối chiếu xong dữ liệu sandbox | Mục 23 |
| Q-NV-16 | Xếp hạng tài xế | v2: 60% / 25% / 15%, hạng A/B/C | BR-RPT-05 |
| Q-NV-17 | Trang khung frontend chưa có backend | Ẩn khỏi menu | Mục XI.1 |
| Q-NV-18 | Lộ trình | `route-apply` cho 1 xe trước; VRP nhiều xe sau | Mục 3.4 |
| Q-NV-19 | Cổng khách hàng | Chưa làm; giữ `CUSTOMER_PORTAL` dạng dự trữ | Mục I.2 |
| Q-NV-20 | Trung chuyển (1 đơn qua 2 xe) | Chưa hỗ trợ | BR-LOAD-03 |
| Q-NV-21 | Phí hủy khi xe đã xuất bến | Theo hợp đồng từng khách | BR-LOAD-05 |
| Q-NV-22 | Mẫu chứng từ hóa đơn điều chỉnh/thay thế | Theo hướng dẫn của nhà cung cấp HĐĐT | BR-INV-08 |
| Q-NV-23 | Lương nhân viên văn phòng | Chưa; hệ thống chỉ tính lương tài xế HĐLĐ | BR-PAY-01 |
| Q-NV-24 | Cách ly dữ liệu giữa các công ty (chốt 28/12/2026) | Giữ mỗi tenant một database; không thêm `company_id`, không dùng RLS | G-03, BR-GLB-08, BB-18 |
| Q-NV-25 | Xếp hạng tài xế khi thiếu dữ liệu (chốt 28/12/2026) | Trả "Chưa đủ dữ liệu", không chia lại trọng số | BR-RPT-05 |

**Đã đóng so với v1:**
- v1 mục 2 (tài khoản tài xế): tài xế không đăng nhập; gỡ `/api/driver/me/**` (mục 17.4).
- v1 mục 3 (máy trạng thái chính thức): đã đặc tả tại mục 1.2, 2.2, 2.4, 4.2, 6.3, 6.4, 7.2, 8.2, 9.1, 12.2, 26, 28.
- v1 mục 1, 4, 5, 6: chốt qua Q-NV-18, Q-NV-16, Q-NV-17, Q-NV-15.

### X.2. Kết quả xác minh các điểm mở (16/12/2026)

| Mã | Nội dung | Kết quả | Áp dụng tại |
|---|---|---|---|
| X-01 | Giới hạn giờ lái | **Đã xác minh.** Từ 01/7/2026, khoản 1 Điều 64 Luật TTATGT đường bộ (sửa bởi Luật 118/2025/QH15) chỉ còn giới hạn lái liên tục 4 giờ; thời gian làm việc trong ngày, tuần theo Bộ luật Lao động. Mức 10 giờ lái/ngày và 48 giờ/tuần của luật giao thông không còn. | Mục 17.5 (#7, #7b), BR-ELIG-05 |
| X-02 | Thời hạn lưu trữ chứng từ | **Còn mở**, cần kế toán xác nhận. Trong lúc chờ: không cho xóa chứng từ tài chính. | BR-GLB-14 |
| X-03 | Thuế GTGT, thuế TNCN, bảo hiểm | **Đã xác minh.** GTGT cước vận tải 8% đến hết 31/12/2026, 10% từ 01/01/2027 nếu không gia hạn; thuế TNCN biểu 5 bậc, giảm trừ 15,5 / 6,2 triệu; bảo hiểm 10,5% (NLĐ) / 21,5% (DN), KPCĐ 2%. | BR-TAX-02, mục 13.3 |
| X-04 | Thuế khi trả tiền tài xế khoán | **Đã xác minh.** Khấu trừ 10% khi chi từ 5 triệu đồng/lần cho cá nhân không ký HĐLĐ hoặc HĐLĐ dưới 3 tháng. | BR-PAY-04 |
| X-05 | Thu hồi dư tạm ứng qua lương | **Đã xác minh — hợp lệ có điều kiện:** cần quy chế tạm ứng và thỏa thuận; khoản trừ qua lương tính chung vào trần 30%. | BR-ADV-04, BR-PAY-03, BB-19 |
| X-06 | Hạng GPLX ↔ loại xe | **Đã xác minh.** Bảng khởi tạo cho GPLX mới (B, C1, C, BE, C1E, CE) và GPLX cũ (B2, C, FC). | Mục 17.3 |
| X-07 | Nhà cung cấp HĐĐT | **Đã chốt:** Viettel S-Invoice. | Mục 6.1, 6.6, BR-INV-08 |
| X-08 | Trạng thái trong code | **Đã xác minh:** đặc tả dùng lại tên trạng thái đang có trong code; chi tiết ở mục X.4. | Mục X.4 |

Các số liệu pháp lý trên là kết quả tra cứu văn bản và hướng dẫn công khai đến 16/12/2026. Kế toán hoặc luật sư nên rà lại trước khi chạy thật, nhất là thuế suất GTGT sau ngày 31/12/2026.

### X.3. Tham số cấu hình mặc định

Giá trị khởi tạo cho mỗi công ty; chủ doanh nghiệp chỉnh được trong cấu hình. Đây là các số đề xuất ban đầu, nên điều chỉnh theo số liệu vận hành thực tế.

| Mã | Tham số | Mặc định | Quy tắc |
|---|---|---|---|
| T-01 | Lệch giữa giờ thực tế và giờ ghi nhận quá bao lâu thì bắt buộc nhập lý do | 30 phút | BR-GLB-06 |
| T-02 | Thời gian chờ trước khi tài khoản ngân hàng mới có hiệu lực | 24 giờ | BR-PAYOUT-02 |
| T-03 | Dung sai xe đến trễ khi tính phí chờ (khi hợp đồng không ghi) | 15 phút | Mục 8.3 |
| T-04 | Ngưỡng ghi giảm công nợ do chênh lệch nhỏ | 50.000đ | BR-AR-05 |
| T-05 | Hạn nộp quyết toán tạm ứng sau khi Trip hoàn thành | 3 ngày | BR-ADV-03 |
| T-06 | Chênh lệch dầu so với định mức để tạo ngoại lệ | 10% | BR-FUEL-01 |
| T-07 | Khoản chi bắt buộc có ảnh chứng từ | Từ 200.000đ | BR-EXP-03 |
| T-08 | Sai số cho phép giữa (km có hàng + km rỗng) và km thực tế | 2% | Mục 2.2 |
| T-09 | Mốc nhắc giấy tờ sắp hết hạn | 30 và 7 ngày | BR-TRK-03, mục 17.1 |
| T-10 | Cảnh báo giấy tờ hết hạn sau thời điểm Trip dự kiến kết thúc | Trong vòng 7 ngày | Mục 17.5 (#10) |

### X.4. Hiện trạng trạng thái trong code `logictics_api` và ánh xạ `[ĐÃ XÁC MINH X-08]`

Nguồn đối chiếu: repo `dtv245/logictics_api`, commit `cbf0568` (đọc ngày 16/12/2026) — enum trong `common/enums`, ràng buộc `CHECK` trong Flyway `db/migration/tenant`, các service liên quan và `docs/current-domain-semantics.md`.

Nguyên tắc: **giữ tên trạng thái code đang dùng**; chỉ thêm giá trị mới khi đặc tả cần; gom các giá trị trùng nghĩa về một tên.

| Đối tượng | Hiện trạng trong code | Trạng thái đích | Việc cần làm |
|---|---|---|---|
| Load (`loads.status`) | Chuỗi tự do `text`, không enum, không `CHECK`. Tài liệu repo ghi `DRAFT`, `DISPATCHED`, `PICKED_UP`, `DELIVERED`, `CANCELLED`; code đặt `ASSIGNED` khi gán xe | `DRAFT`, `ASSIGNED`, `DISPATCHED`, `PICKED_UP`, `DELIVERED`, `CANCELLED` + mới `COMPLETED`, `RETURNED` | Tạo enum `LoadStatus` + `CHECK`; gỡ `status` khỏi request tạo/sửa |
| Trip (`trips.status`) | Chuỗi do client gửi, API chỉ nhận `PLANNED`, `ACTIVE`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED` | Giữ nguyên 5 giá trị | Tạo enum `TripStatus` + `CHECK`; gỡ `status` khỏi request; thêm lệnh `dispatch` / `complete` / `cancel` |
| TripStop (`trip_stops.status`) | Chuỗi, mặc định `PENDING`; code dùng `PENDING`, `EN_ROUTE`, `ARRIVED`, `SERVICE_STARTED`, `SERVICE_COMPLETED`, `DEPARTED` | Giữ nguyên + mới `SKIPPED` | Tạo enum + `CHECK` |
| Invoice | Enum `InvoiceStatus`: `DRAFT`, `ISSUED`, `SENT`, `PARTIALLY_PAID`, `PAID`, `CANCELLED`, `PENDING_APPROVAL`, `APPROVED`, `REJECTED` | `DRAFT`, `ISSUED`, `SENT`, `PARTIALLY_PAID`, `PAID`, `CANCELLED` (chỉ từ `DRAFT`) + mới `REPLACED` | Cấm 3 giá trị của hóa đơn lương cũ cho hóa đơn khách; sửa `fromString()` |
| Payment khách (`payments.status`) | Chuỗi; tạo mới là `PENDING`; chấp nhận `PENDING`, `COMPLETED`, `PAID`, `SUCCEEDED`, `SETTLED`, `CANCELLED`, `VOID` | `PENDING`, `SETTLED`, `CANCELLED` + mới `REVERSED` | Gom giá trị cũ (BR-AR-07); enum `PaymentStatus` |
| Expense (`expenses.status`) | Chuỗi; duyệt từ `PENDING` / `SUBMITTED` / `PENDING_APPROVAL` sang `APPROVED` / `REJECTED` | Mới `DRAFT`; `SUBMITTED`, `APPROVED`, `REJECTED`, `POSTED`, `VOIDED` | Gom `PENDING`, `PENDING_APPROVAL` → `SUBMITTED` |
| Accessorial | Enum `AccessorialStatus`: `PENDING_APPROVAL`, `APPROVED`, `REJECTED`, `INVOICED`, `VOIDED` | Giữ nguyên | Thêm endpoint `reject`, `void` |
| ShipmentCost | `CHECK`: `DRAFT`, `VERIFIED`, `APPROVED`, `POSTED`, `VOIDED` | Giữ nguyên | Không |
| Settlement (`settlements`) | `CHECK`: `DRAFT`, `CALCULATED`, `VALIDATION_REQUIRED`, `IN_REVIEW`, `APPROVED`, `LOCKED`, `PAYMENT_SCHEDULED`, `PAID`, `CANCELLED`; `settlement_type`: `ORIGINAL`, `ADJUSTMENT`, `REVERSAL` | Giữ nguyên (đảo = bản ghi `REVERSAL`) | Không |
| PayrollRun | `CHECK`: `DRAFT`, `CALCULATED`, `VALIDATION_REQUIRED`, `IN_REVIEW`, `APPROVED`, `LOCKED`, `PAYMENT_SCHEDULED`, `COMPLETED`, `CANCELLED` | Giữ nguyên | Không |
| PayrollRunItem | `CHECK`: `CALCULATED`, `VALIDATION_REQUIRED`, `SCHEDULED`, `PAYMENT_PENDING`, `PAYMENT_FAILED`, `PAID`, `NO_PAYMENT_REQUIRED` | Giữ nguyên | Không |
| PayrollPayment | `CHECK`: `SCHEDULED`, `SUBMITTED`, `PROCESSING`, `SUCCEEDED`, `FAILED`, `CANCELLED`, `RECONCILIATION_REQUIRED` | Giữ nguyên | Không |
| LoadException | Không có cột trạng thái; coi là mở khi `resolved_at IS NULL` | Mới cột `status`: `OPEN`, `IN_PROGRESS`, `RESOLVED`, `CLOSED` | Migration: `resolved_at IS NULL` → `OPEN`, còn lại → `CLOSED` |

**Phát hiện thêm khi đọc code** (đã đưa vào các quy tắc tương ứng):

| Mã | Phát hiện | Rủi ro | Xử lý |
|---|---|---|---|
| F-01 | `status` của Load và Trip là trường bắt buộc trong request tạo/sửa và nhận mọi chuỗi | Client đặt thẳng `DELIVERED` mà không qua điểm dừng, POD; gõ sai chính tả là sinh ra trạng thái mới | Gỡ khỏi request; chỉ đổi qua lệnh (mục 1.2, 2.2) |
| F-02 | Không tìm thấy kiểm tra khóa sửa Load ở `DELIVERED` / `COMPLETED` / `CANCELLED` mà v1 mô tả (BR-LOAD-01) | Sửa được đơn đã giao hoặc đã hủy | Làm theo BR-LOAD-01 bản này |
| F-03 | `InvoiceStatus.fromString()` trả `DRAFT` khi gặp giá trị lạ | Hóa đơn đã phát hành có thể bị đọc thành nháp nếu dữ liệu lỗi | Báo lỗi thay vì mặc định |
| F-04 | `load_exceptions.load_id` khai báo `ON DELETE CASCADE`; `settlement_lines.trip_id` khai báo `ON DELETE SET NULL` | Xóa Load mất luôn ngoại lệ; xóa Trip làm dòng lương mất liên kết chuyến | Đổi sang `ON DELETE RESTRICT` (BR-GLB-01) |
| F-05 | Quyết toán đã có `preventSourceReuse` ở tầng ứng dụng (mã lỗi `SETTLEMENT_SOURCE_ALREADY_USED`) | Đã chặn được trả lương trùng trong trường hợp thường; nhưng chưa có ràng buộc DB nên hai lượt tính đồng thời có thể lọt | Nâng lên sổ tiêu thụ có unique index (BR-GLB-03) |
| F-06 | Payment chấp nhận 7 giá trị trạng thái; công nợ và doanh thu dò nhiều chuỗi, không phân biệt hoa thường | Công nợ sai khi gặp giá trị nằm ngoài danh sách dò | Gom về 4 giá trị (BR-AR-07) |

---

## PHẦN XI. KẾ HOẠCH TRIỂN KHAI & THAY ĐỔI API

### XI.1. Theo ưu tiên

**P0 — chặn go-live**

| Hạng mục | Quy tắc |
|---|---|
| Gỡ xóa cứng và CRUD chung của chứng từ | BR-GLB-01, BR-GLB-02, BB-16 |
| Sổ tiêu thụ nguồn + unique index | BR-GLB-03, BB-10 |
| Maker–checker | BR-GLB-04, mục I.4, BB-15 |
| Mốc giờ có nguồn + công thức phí chờ mới | BR-GLB-06, BR-STOP-04, mục 8.3 |
| Cổng đủ điều kiện | Mục 17.5, BB-04 |
| Khóa đầu vào định giá sau chốt | BR-LOAD-04, BR-RATE-01, BB-09 |
| POD + điều kiện phát hành hóa đơn | Mục 2.5, BR-INV-02, BB-07 |
| Bỏ "phạt", trần khấu trừ | BR-SET-03, BR-PAY-03, BB-19 |
| Khóa tài khoản nhận lương | BR-PAYOUT-01, BR-PAYOUT-02, BR-PAYOUT-04, BB-14 |
| Gỡ `/api/driver/me/**` | Mục 17.4 |
| Cách ly tenant cho job nền & webhook | BR-GLB-08, BB-18 |
| Tối thiểu hóa dữ liệu gửi LLM | BR-GLB-12, BR-AI-03 |

**P1 — trước khi mở rộng khách hàng**
Máy trạng thái Load/Trip/Exception; phiếu thu + phân bổ; bảng kê kỳ; tích hợp HĐĐT; bảng thuế suất có phiên bản; phân bổ chi phí cho nhiều đơn; lương cơ bản trong bảng lương; tạm ứng chuyến; định mức nhiên liệu; công nợ phải trả & xe thuê ngoài; hồ sơ pháp lý xe; đơn vị km/kg; khóa kỳ & xuất kế toán; hạn mức duyệt; ẩn các trang khung frontend chưa có backend (`[ĐÃ CHỐT Q-NV-17]`).

**P2 — mở rộng**
Áp dụng lộ trình; container; hạn mức tín dụng; tích hợp dữ liệu thiết bị giám sát hành trình; rơ-moóc; cổng khách hàng.

### XI.2. Thay đổi API `[ĐỀ XUẤT]`

**Gỡ hoặc giới hạn**

| Endpoint | Thay đổi |
|---|---|
| `POST /api/invoices`, `PUT /api/invoices/{id}`, `DELETE /api/invoices/{id}` | Gỡ; chỉ ghi qua `/api/invoices/billing/**` |
| `DELETE /api/payments/{id}` | Gỡ; dùng `cancel` / `reverse` |
| `DELETE /api/loads/{id}` | Chỉ `DRAFT` chưa liên kết |
| `DELETE /api/trips/{id}` | Chỉ `PLANNED` chưa có phân công / điểm dừng đã thực hiện |
| Trường `status` trong `CreateLoadRequest`, `UpdateLoadRequest`, `CreateTripRequest`, `UpdateTripRequest` | Gỡ; trạng thái chỉ đổi qua lệnh (F-01) |
| `DELETE /api/inspections/{id}` | Chỉ `DRAFT` |
| `DELETE /api/documents/{id}` | Chặn với tài liệu đã gắn làm chứng từ |
| `DELETE /api/trucks/{id}` | Chỉ xe chưa từng gắn Trip |
| `/api/driver/me/**` | Gỡ toàn bộ |
| `POST /api/payroll/items/{id}/payments` | Bỏ trường nhập tay số tài khoản đích |
| Phương thức chi `STRIPE` (`stripeConnectedAccountId`) | Gỡ khỏi enum, luồng chi trả và webhook Stripe |

**Thêm mới**

| Nhóm | Endpoint |
|---|---|
| Load | `GET /api/loads/{id}/readiness`, `POST /api/loads/{id}/cancel`, `POST /api/loads/{id}/amendments`, `POST /api/load-amendments/{id}/approve` |
| Trip | `POST /api/trips/{id}/dispatch`, `/complete`, `/cancel`, `POST /api/trips/{id}/route-apply` |
| TripStop | `POST /api/trip-stops/{id}/skip`, `POST /api/trip-stops/{id}/pod`, `POST /api/trip-stops/{id}/time-corrections`, `POST /api/time-corrections/{id}/approve` |
| Đủ điều kiện | `POST /api/eligibility/check` (dùng nội bộ và để xem trước), `POST /api/eligibility/{checkId}/override` |
| Hóa đơn | `POST /api/billing-statements`, `POST /api/billing-statements/{id}/send`, `/confirm`, `/dispute`, `POST /api/invoices/billing/from-statement/{statementId}` |
| Thu tiền | `POST /api/receipts`, `POST /api/receipts/{id}/allocations`, `/confirm`, `/reverse`, `POST /api/receipt-allocations/{id}/reverse`, `POST /api/invoices/{id}/write-offs` |
| Phụ phí | `PUT /api/accessorial-charges/{id}/reject`, `POST /api/accessorial-charges/{id}/void` |
| Tài khoản NH | `POST /api/drivers/{id}/bank-account-change-requests`, `POST /api/bank-account-change-requests/{id}/approve` |
| Xe | `/api/trucks/{id}/documents`, `/api/compliance/expiring` |
| Tạm ứng | `/api/trip-advances/**` |
| Nhiên liệu | `/api/fuel-norms/**`, `/api/fuel-purchases/**`, `GET /api/reports/fleet/fuel-variance` |
| Phải trả | `/api/vendors/**`, `/api/vendor-bills/**`, `/api/vendor-payments/**` |
| Kế toán | `/api/accounting-periods/**`, `POST /api/accounting-exports` |

### XI.3. Thay đổi dữ liệu chính

- **Bảng mới:** `source_consumption`, `approval_limit`, `self_approval_log`, `pii_access_log`, `time_correction`, `proof_of_delivery`, `load_amendment`, `eligibility_check`, `eligibility_override`, `license_class_rule`, `truck_document`, `truck_restriction_zone`, `tax_rate_table`, `fuel_price_index`, `billing_statement`, `billing_statement_line`, `e_invoice`, `receipt`, `receipt_allocation`, `ar_write_off`, `bank_account_change_request`, `trip_advance`, `advance_norm`, `fuel_norm`, `fuel_purchase`, `vendor`, `vendor_bill`, `vendor_payment`, `vendor_payment_allocation`, `accounting_period`, `accounting_export`.
- **Cột mới đáng chú ý:** `occurred_at` / `recorded_at` / `source` / `reason` cho sự kiện điểm dừng; `outcome` của điểm dừng; `customer_amount` / `driver_amount` / `billable` / `driver_payable` của phụ phí; `status` của ảnh chụp định giá; `due_date` / `billing_scope` của hóa đơn; `billing_mode` / `payment_term_days` / `tax_code` của khách hàng; `carrier_type` / `vendor_id` của Trip; đổi tên và quy đổi các cột quãng đường/trọng lượng sang km/kg (BR-GLB-09).
- **Khóa ngoại cần đổi:** `load_exceptions.load_id` (`CASCADE` → `RESTRICT`), `settlement_lines.trip_id` (`SET NULL` → `RESTRICT`) — F-04.
- **Enum + CHECK mới cho cột đang là chuỗi tự do:** `loads.status`, `trips.status`, `trip_stops.status`, `payments.status`, `expenses.status`; trước khi thêm `CHECK` phải chuẩn hóa dữ liệu cũ theo mục X.4.
- **Migration Flyway:** chia theo nhóm P0 → P1; mỗi migration đi kèm test cho bất biến tương ứng ở Phần VIII.

---

## PHỤ LỤC A. CĂN CỨ PHÁP LÝ THAM CHIẾU (Việt Nam)

> Tra cứu ngày 16/12/2026 từ văn bản và hướng dẫn công khai. Đây không phải tư vấn pháp lý; kế toán hoặc luật sư nên rà lại trước khi chạy thật, đặc biệt các mốc hiệu lực.

| Văn bản | Nội dung liên quan | Dùng ở |
|---|---|---|
| Luật TTATGT đường bộ 2024 (36/2024/QH15), sửa đổi bởi Luật 118/2025/QH15 (hiệu lực 01/7/2026); văn bản hợp nhất 55/VBHN-VPQH | Khoản 1 Điều 64: lái liên tục không quá 4 giờ, thời gian làm việc trong ngày/tuần theo Bộ luật Lao động `[ĐÃ XÁC MINH X-01]`; Điều 57: hạng GPLX; Điều 89: GPLX cấp trước 2025 `[ĐÃ XÁC MINH X-06]` | Mục 17.3, 17.5, BR-TRIP-07, BR-ELIG-05, BR-ROUTE-03 |
| Bộ luật Lao động 2019, Điều 105, 107 | Thời giờ làm việc bình thường; giới hạn làm thêm giờ | Mục 17.5 (#7b) |
| Bộ luật Lao động 2019, Điều 102, 127, 129 | Khấu trừ lương tối đa 30% lương thực trả sau bảo hiểm và thuế; cấm phạt tiền, cắt lương thay kỷ luật; bồi thường thiệt hại | BR-SET-03, BR-PAY-03, BR-ADV-04, BB-19 |
| Chế độ kế toán doanh nghiệp (TK 141 – Tạm ứng) | Tạm ứng chi không hết: nộp lại quỹ hoặc trừ vào lương `[ĐÃ XÁC MINH X-05]` | BR-ADV-04 |
| Nghị định 158/2024/NĐ-CP, sửa đổi bởi Nghị định 218/2026/NĐ-CP | Điều kiện kinh doanh vận tải, phù hiệu, thiết bị giám sát hành trình, camera | Mục 16.2, 17.5 |
| Nghị định 168/2024/NĐ-CP, sửa đổi bởi Nghị định 238/2026/NĐ-CP | Xử phạt vi phạm trật tự an toàn giao thông | Mục 17.5 |
| Nghị định 123/2020/NĐ-CP, sửa đổi bởi Nghị định 70/2025/NĐ-CP (hiệu lực 01/6/2025); Thông tư 32/2025/TT-BTC | Hóa đơn điện tử; xử lý sai sót bằng điều chỉnh/thay thế, không hủy | Mục 6.5, 6.6 |
| Luật Thuế GTGT 48/2024/QH15; Nghị quyết 204/2025/QH15; Nghị định 174/2025/NĐ-CP | Thuế suất 10%; giảm còn 8% từ 01/7/2025 đến hết 31/12/2026 `[ĐÃ XÁC MINH X-03]` | BR-TAX-02 |
| Luật Thuế TNCN 2025 (109/2025/QH15); Nghị quyết 110/2025/UBTVQH15; Nghị định 253/2026/NĐ-CP | Biểu thuế 5 bậc; giảm trừ gia cảnh 15,5 / 6,2 triệu; khoản không tính thu nhập chịu thuế; khấu trừ 10% từ 5 triệu đồng/lần `[ĐÃ XÁC MINH X-03, X-04]` | Mục 13.3, BR-PAY-04 |
| Luật BHXH 2024 (41/2024/QH15); Nghị định 158/2025/NĐ-CP | Căn cứ đóng, sàn và trần đóng, tỷ lệ đóng `[ĐÃ XÁC MINH X-03]` | Mục 13.3 |
| Luật Bảo vệ dữ liệu cá nhân 91/2025/QH15 (hiệu lực 01/01/2026) | Xử lý dữ liệu cá nhân, dữ liệu nhạy cảm, chuyển dữ liệu cho bên thứ ba | BR-GLB-12, BR-AI-03 |
| Luật Kế toán 2015 và văn bản hướng dẫn | Thời hạn lưu trữ chứng từ kế toán `[CẦN XÁC NHẬN X-02]` | BR-GLB-14 |

---

## PHỤ LỤC B. TRUY VẾT TỪ KẾT QUẢ RÀ SOÁT

| Mã rà soát | Vấn đề | Đã xử lý tại |
|---|---|---|
| N1 | Xóa cứng chứng từ tài chính và bằng chứng | BR-GLB-01, BR-INSP-01, BR-INV-08, BB-16 |
| N2 | CRUD chung bỏ qua quy tắc hóa đơn/thanh toán | BR-GLB-02, mục XI.2 |
| N3 | Trả lương / thu khách / ghi chi phí hai lần | BR-GLB-03, BR-SET-01, BR-SET-02, BR-COST-01, BR-DET-02, BR-INV-03, BB-10, BB-12 |
| N4 | Mốc giờ hiện trường không có nguồn; công thức phí chờ sai | BR-GLB-06, BR-STOP-04, mục 8.3, BR-DET-01, BR-ACC-04 |
| N5 | Hồ sơ chỉ nhắc hạn, không chặn; kiểm tra Hazmat bị đi vòng | Mục 17.5, BR-TRIP-03, BR-AI-01, BB-04 |
| N6 | Trạng thái các phân hệ không ràng buộc nhau | Mục 1.2, 2.2, 2.4, BR-LOAD-05, BR-LOAD-06, Phần VIII |
| N7 | Đổi ngày lấy hàng sau khi đã chốt giá | BR-LOAD-04, BR-RATE-01, BB-09 |
| N8 | Mô hình gán xe mâu thuẫn; 3 nguồn sự thật về tài xế | BR-LOAD-02, BR-LOAD-03, BR-TRIP-04, BB-01, BB-02 |
| N9 | Thu tiền quá cứng; enum trạng thái không chuẩn | Mục 7 (BR-AR-01 … BR-AR-09) |
| N10 | "Phạt" tài xế; thiếu trần khấu trừ | BR-SET-03, BR-PAY-03, BB-19 |
| N11 | Số tài khoản nhận lương nhập tay; phương thức Stripe | BR-PAYOUT-01 … BR-PAYOUT-04, BB-14 |
| N12 | Không tách người lập – người duyệt | BR-GLB-04, BR-GLB-05, mục I.4, BB-15 |
| N13 | Route tự phục vụ của tài xế vẫn tồn tại | G-02, mục 17.4 |
| N14 | Cách ly tenant cho job nền; dữ liệu gửi LLM; hai hệ thống AI trùng việc | BR-GLB-08, BR-GLB-12, BR-AI-01 … BR-AI-03 |
| Đọc code (X-08) | Trạng thái là chuỗi tự do; khóa Load sau giao chưa có; `fromString` mặc định `DRAFT`; khóa ngoại `CASCADE`/`SET NULL`; payment nhiều trạng thái trùng nghĩa | Mục X.4 (F-01 … F-06) |
| Phù hợp DN Việt Nam | Đơn vị đo, giờ lái, HĐĐT, bảng kê, tạm ứng, định mức dầu, công nợ phải trả, xe thuê ngoài, hồ sơ xe, container, xuất kế toán | BR-GLB-09, mục 6, Phần VII |

---

*Hết tài liệu — v2.2. Còn 1 điểm mở (X-02, Phần X.2). Các số liệu pháp lý là kết quả tra cứu đến 16/12/2026; kế toán / luật sư nên rà lại trước khi chạy thật.*

