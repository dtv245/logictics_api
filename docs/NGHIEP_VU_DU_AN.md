# Đặc tả Nghiệp vụ Chi tiết — Hệ thống LogisticsX TMS

> **BẢN CŨ, KHÔNG DÙNG.** Đã thay bằng [`NGHIEP_VU_DU_AN_v2.2.md`](NGHIEP_VU_DU_AN_v2.2.md). Chỗ nào hai bản khác nhau thì theo v2.2; file này chỉ giữ để tra lịch sử.

> **Tài liệu:** Đặc tả nghiệp vụ từng chức năng từ **Nghiệp vụ chính → Tài chính → Hỗ trợ vận hành → Nghiệp vụ phụ**  
> **Đối chiếu trực tiếp từ mã nguồn thực tế:**  
> - Backend: `logictics_api` (Spring Boot 4.1.1 · Java 21 · PostgreSQL 16 · Flyway · ~210+ REST endpoints)  
> - Frontend: `logictics-app` (React 18 · TypeScript · Ant Design 5 · Refine v4)  
> **Cập nhật:** 16/12/2026

---

## MỤC LỤC

- [PHẦN I. TỔNG QUAN CHUỖI GIÁ TRỊ & PHÂN QUYỀN DOANH NGHIỆP](#phần-i-tổng-quan-chuỗi-giá-trị--phân-quyền-doanh-nghiệp)
- [PHẦN II. NGHIỆP VỤ CHÍNH — VẬN HÀNH VẬN TẢI CỐT LÕI](#phần-ii-nghiệp-vụ-chính--vận-hành-vận-tải-cốt-lõi)
  - [1. Quản lý Đơn hàng vận tải (Load), Hàng đợi điều phối & Timeline](#1-quản-lý-đơn-hàng-vận-tải-load-hàng-đợi-điều-phối--timeline)
  - [2. Quản lý Chuyến xe (Trip), Điểm dừng (TripStop) & Thực thi hiện trường](#2-quản-lý-chuyến-xe-trip-điểm-dừng-tripstop--thực-thi-hiện-trường)
  - [3. Tối ưu hóa Lộ trình & Thứ tự điểm dừng (Route Optimization)](#3-tối-ưu-hóa-lộ-trình--thứ-tự-điểm-dừng-route-optimization)
  - [4. Kiểm định tình trạng hàng hóa (Inspection) & Ngoại lệ (Exception)](#4-kiểm-định-tình-trạng-hàng-hóa-inspection--ngoại-lệ-exception)
- [PHẦN III. NGHIỆP VỤ TÀI CHÍNH — CƯỚC PHÍ, HÓA ĐƠN, CHI PHÍ & LỢI NHUẬN](#phần-iii-nghiệp-vụ-tài-chính--cước-phí-hóa-đơn-chi-phí--lợi-nhuận)
  - [5. Chính sách giá cước & Định giá đơn hàng (Rating)](#5-chính-sách-giá-cước--định-giá-đơn-hàng-rating)
  - [6. Thẩm định thuế & Xuất hóa đơn khách hàng (Tax & Billing / Invoice)](#6-thẩm-định-thuế--xuất-hóa-đơn-khách-hàng-tax--billing--invoice)
  - [7. Ghi nhận thanh toán & Quản lý công nợ phải thu (Payment & AR)](#7-ghi-nhận-thanh-toán--quản-lý-công-nợ-phải-thu-payment--ar)
  - [8. Phụ phí vận tải & Tính phí chờ bốc/dỡ (Accessorials & Detention)](#8-phụ-phí-vận-tải--tính-phí-chờ-bốcdỡ-accessorials--detention)
  - [9. Duyệt chi phí phát sinh & Sổ chi phí đơn hàng (Expense & Shipment Cost)](#9-duyệt-chi-phí-phát-sinh--sổ-chi-phí-đơn-hàng-expense--shipment-cost)
  - [10. Phân tích Lợi nhuận (Profitability)](#10-phân-tích-lợi-nhuận-profitability)
- [PHẦN IV. NGHIỆP VỤ QUYẾT TOÁN TÀI XẾ & BẢNG LƯƠNG](#phần-iv-nghiệp-vụ-quyết-toán-tài-xế--bảng-lương)
  - [11. Chính sách trả công tài xế (Driver Pay Policy)](#11-chính-sách-trả-công-tài-xế-driver-pay-policy)
  - [12. Quyết toán thu nhập tài xế (Driver Settlement)](#12-quyết-toán-thu-nhập-tài-xế-driver-settlement)
  - [13. Kỳ lương, Khung pháp lý & Chạy bảng lương (Payroll Run)](#13-kỳ-lương-khung-pháp-lý--chạy-bảng-lương-payroll-run)
  - [14. Phát hành Phiếu lương bất biến & Xuất PDF (Payslip)](#14-phát-hành-phiếu-lương-bất-biến--xuất-pdf-payslip)
  - [15. Chi trả lương, Webhook & Đối soát ngân hàng (Payroll Payment)](#15-chi-trả-lương-webhook--đối-soát-ngân-hàng-payroll-payment)
- [PHẦN V. NGHIỆP VỤ HỖ TRỢ — ĐỘI XE, TUÂN THỦ TÀI XẾ & AI](#phần-v-nghiệp-vụ-hỗ-trợ--đội-xe-tuân-thủ-tài-xế--ai)
  - [16. Quản lý Đội xe (Truck) & Lịch sử hiệu suất đội xe (Fleet History)](#16-quản-lý-đội-xe-truck--lịch-sử-hiệu-suất-đội-xe-fleet-history)
  - [17. Hồ sơ Tài xế 360°, Mã hóa PII & Nhắc hạn giấy tờ tự động](#17-hồ-sơ-tài-xế-360-mã-hóa-pii--nhắc-hạn-giấy-tờ-tự-động)
  - [18. Trợ lý AI Kiểm tra thiếu sót dữ liệu đơn hàng (AI Gap Detection)](#18-trợ-lý-ai-kiểm-tra-thiếu-sót-dữ-liệu-đơn-hàng-ai-gap-detection)
  - [19. Trợ lý AI Điều phối & Khung Tối ưu hóa có kiểm toán](#19-trợ-lý-ai-điều-phối--khung-tối-ưu-hóa-có-kiểm-toán)
- [PHẦN VI. NGHIỆP VỤ PHỤ & HẠ TẦNG QUẢN TRỊ DOANH NGHIỆP](#phần-vi-nghiệp-vụ-phụ--hạ-tầng-quản-trị-doanh-nghiệp)
  - [20. Danh mục nền tảng (Customer, Terminal, Container, Document)](#20-danh-mục-nền-tảng-customer-terminal-container-document)
  - [21. Quản trị Nhân sự, Vai trò & Bảo mật phiên (Employee, Role, Auth)](#21-quản-trị-nhân-sự-vai-trò--bảo-mật-phiên-employee-role-auth)
  - [22. Hệ thống Báo cáo Điều hành, Tài chính & Xếp hạng Tài xế](#22-hệ-thống-báo-cáo-điều-hành-tài-chính--xếp-hạng-tài-xế)
  - [23. Tích hợp Lark Suite (OAuth SSO, Lark Base Sync, Webhook Events)](#23-tích-hợp-lark-suite-oauth-sso-lark-base-sync-webhook-events)
  - [24. Thông báo nội bộ (Notifications)](#24-thông-báo-nội-bộ-notifications)
  - [25. Hạ tầng Đa công ty (Multi-Tenant), Kiểm toán & Quy tắc an toàn dữ liệu](#25-hạ-tầng-đa-công-ty-multi-tenant-kiểm-toán--quy-tắc-an-toàn-dữ-liệu)
- [PHẦN VII. SƠ ĐỒ LUỒNG TỔNG THỂ & KHOẢNG TRỐNG NGHIỆP VỤ CẦN CHỐT](#phần-vii-sơ-đồ-luồng-tổng-thể--khoảng-trống-nghiệp-vụ-cần-chốt)

---

## PHẦN I. TỔNG QUAN CHUỖI GIÁ TRỊ & PHÂN QUYỀN DOANH NGHIỆP

### 1. Chuỗi giá trị nghiệp vụ của doanh nghiệp vận tải
Hệ thống được chia thành **4 tầng nghiệp vụ** từ lõi tạo doanh thu tới các chức năng hỗ trợ và quản trị nền:

```mermaid
flowchart TB
  subgraph L1["1. NGHIỆP VỤ CHÍNH (Vận hành tạo doanh thu)"]
    direction LR
    C1["Tiếp nhận Load"] --> C2["Lập Trip & Tối ưu tuyến OSRM"] --> C3["Thực thi TripStop & Kiểm định hàng"]
  end
  subgraph L2["2. NGHIỆP VỤ TÀI CHÍNH & LƯƠNG (Chốt doanh thu – chi phí – lương)"]
    direction LR
    F1["Định giá Rating & Thuế"] --> F2["Xuất Hóa đơn & Thu tiền"]
    F3["Duyệt Chi phí & Phụ phí"] --> F4["Tính Lợi nhuận"]
    F5["Quyết toán tài xế"] --> F6["Bảng lương, Chi trả & Payslip PDF"]
  end
  subgraph L3["3. NGHIỆP VỤ HỖ TRỢ (Năng lực đội xe, pháp lý & AI)"]
    direction LR
    S1["Quản lý Xe & Hiệu suất đội xe"]
    S2["Hồ sơ Tài xế 360° & Nhắc hạn"]
    S3["AI Gap Detection & AI Dispatch"]
  end
  subgraph L4["4. NGHIỆP VỤ PHỤ & HẠ TẦNG (Nền tảng doanh nghiệp)"]
    direction LR
    P1["Danh mục: Khách hàng, Bãi, Container, Tài liệu"]
    P2["Nhân sự, Vai trò, Multi-Tenant"]
    P3["Báo cáo KPI, Thông báo, Tích hợp Lark"]
  end

  L1 --> L2
  L3 -.-> L1
  L3 -.-> L2
  L4 -.-> L1
  L4 -.-> L2
  L4 -.-> L3
```

### 2. Ma trận phân quyền theo Vai trò (RBAC)

| Vai trò | Vận hành (Load/Trip/Truck) | AI & Tối ưu | Hồ sơ tài xế | Cước/Hóa đơn/Chi phí | Quyết toán/Lương | Báo cáo | Quản trị & PII nhạy cảm |
| --- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **ADMIN** | Toàn quyền | Toàn quyền | Toàn quyền | Toàn quyền | Toàn quyền | Toàn bộ | Toàn quyền + giải mã PII |
| **DISPATCHER** | Toàn quyền | Toàn quyền | Xem/quản lý hồ sơ vận hành, GPLX, khám SK, tai nạn, vi phạm | Chỉ tạo phụ phí/tính detention, sửa ngày lấy hàng | Không | Chỉ báo cáo vận hành (`GET /reports/operations/**`) | Không xem PII `/sensitive` |
| **ACCOUNTANT** | Xem/sửa Load, Customer, Truck, Terminal, Container, Document | Không | Không | Toàn quyền Rating, Thuế, Invoice, Payment, duyệt Expense/Accessorial/Cost | Xem/quản lý Settlement, Payroll | Toàn bộ báo cáo tài chính & vận hành | Không |
| **PAYROLL / PAYROLL_MANAGER** | Không | Không | Quản lý Hợp đồng, Bảo hiểm, Người phụ thuộc, Tài khoản NH | Xem chi phí đơn hàng (`GET /loads/*/costs`) | Toàn quyền chính sách lương, Settlement, PayPeriod, PayrollRun, chi trả, đối soát NH | Toàn bộ báo cáo tài chính, vận hành & payroll | Không |
| **DRIVER** *(cần BA chốt)* | Không | Không | Chỉ xem hồ sơ bản thân (`/api/driver/me/**`) | Không | Chỉ xem phiếu lương bản thân (`/api/driver/me/payslips`) | Không | Không |

---

## PHẦN II. NGHIỆP VỤ CHÍNH — VẬN HÀNH VẬN TẢI CỐT LÕI

### 1. Quản lý Đơn hàng vận tải (`Load`), Hàng đợi điều phối & Timeline

**Mục đích:** Quản lý trọn vòng đời một lô hàng khách thuê vận chuyển từ lúc đặt đơn cho tới khi giao hàng thành công hoặc hủy.

#### Các chức năng chi tiết:
1. **Tra cứu & lọc danh sách đơn hàng (`GET /api/loads`):**
   - Lọc theo từ khóa (`name`, `externalBrokerReference`), trạng thái (`status`), khách hàng (`customerId`), xe được gán (`truckId`), điều phối viên (`dispatcherId`).
   - Mặc định sắp xếp `createdAt DESC` (mới nhất trước), hỗ trợ sắp xếp theo `id`, `number`, `name`, `status`, `customerId`, `createdAt`.
2. **Xem chi tiết đơn hàng (`GET /api/loads/{id}`):**
   - Hiển thị đầy đủ: thông tin khách hàng, loại hàng (`GENERAL`, `REEFER`...), cờ hàng nguy hiểm (`isHazmat`), trọng lượng (`weightLbs`), địa chỉ + tọa độ điểm đi/điểm đến, cước vận chuyển, nguồn tạo (`MANUAL`, `CUSTOMER_PORTAL`, `LOAD_BOARD`, `API`), xe & điều phối viên phụ trách, các tab con (Tổng quan, AI, Timeline, Tài chính/Chi phí, Tài liệu, Chuyến/Xe, Ngoại lệ, Lark Base).
3. **Tạo mới / Cập nhật / Xóa đơn hàng (`POST/PUT/DELETE /api/loads`):**
   - Khi tạo hoặc sửa đơn hàng, hệ thống phát sự kiện nội bộ `LoadChangedInternalEvent` kích hoạt **AI Gap Detection** tự động rà soát dữ liệu thiếu/lỗi.
   - Hỗ trợ Optimistic Locking (`version`) chống 2 người sửa đè nhau (trả `409 VERSION_CONFLICT`).
4. **Cập nhật ngày nghiệp vụ lấy hàng có kiểm toán (`POST /api/loads/{id}/requested-pickup-business-date`):**
   - Cho phép `ADMIN`, `ACCOUNTANT`, `DISPATCHER` chốt hoặc điều chỉnh ngày nghiệp vụ lấy hàng (`requestedPickupBusinessDate`) kèm nguồn gốc (`requestedPickupDateProvenance`) phục vụ định giá theo đúng ngày hiệu lực hợp đồng cước.
5. **Hàng đợi điều phối vận hành (`LoadOperationalController`):**
   - **Đơn có nguy cơ trễ (`GET /api/loads/dispatch-board/risk`):** Tự động lọc các đơn đang có ngoại lệ chưa xử lý (`OPEN_EXCEPTION`), quá hạn lấy hàng (`PICKUP_OVERDUE`), hoặc quá hạn giao hàng (`DELIVERY_OVERDUE`). Sắp xếp ưu tiên theo hạn sớm nhất (`requestedPickupDate ASC`, `requestedDeliveryDate ASC`).
   - **Đơn chưa gán xe (`GET /api/loads/dispatch-board/unassigned`):** Danh sách các đơn `assignedTruck IS NULL`, ưu tiên theo hạn giao sớm nhất để điều phối viên xử lý trước.
6. **Timeline hành trình đơn hàng (`GET /api/loads/{loadId}/timeline`):**
   - Ghi nhận và hiển thị lịch sử sự kiện `LoadEvent` theo thứ tự mới nhất trước (`occurredAt DESC`): loại sự kiện, trạng thái cũ → trạng thái mới, tọa độ GPS, nguồn ghi nhận, người thực hiện, chứng từ đính kèm, ghi chú.

#### Quy tắc nghiệp vụ bắt buộc:
- **BR-LOAD-01:** Đơn hàng đã ở trạng thái `DELIVERED`, `COMPLETED` hoặc `CANCELLED` bị **khóa cập nhật**.
- **BR-LOAD-02:** Đơn không gán xe trực tiếp. Gắn đơn vào chuyến thì đơn nhận xe của chuyến và chuyển sang `ASSIGNED`; gỡ khỏi chuyến hoặc hủy chuyến thì đơn bỏ xe và về `DRAFT`.
- **BR-LOAD-03:** Một đơn chỉ nằm trên 1 chuyến đang mở. Một chuyến chở được nhiều đơn, miễn là khối lượng lớn nhất trên xe cùng lúc không vượt tải trọng.

---

### 2. Quản lý Chuyến xe (`Trip`), Điểm dừng (`TripStop`) & Thực thi hiện trường

**Mục đích:** Tổ chức hành trình thực tế của 1 xe tải để thực hiện 1 hoặc nhiều đơn hàng qua các điểm dừng theo thứ tự, phân công tài xế chạy chuyến và ghi nhận thời gian thực tế tại từng điểm.

#### Các chức năng chi tiết:
1. **CRUD Chuyến xe (`GET/POST/PUT/DELETE /api/trips`):**
   - Lọc theo từ khóa tên chuyến, trạng thái, xe tải (`truckId`), hoặc đơn hàng thuộc chuyến (`loadId`). Mặc định sắp xếp `createdAt DESC`.
   - Lưu trữ đầy đủ 4 loại quãng đường phục vụ đối soát và tính lương:
     - `plannedDistanceMiles` (quãng đường kế hoạch)
     - `actualDistanceMiles` (quãng đường thực tế vận hành)
     - `loadedMiles` (quãng đường chạy có hàng)
     - `emptyMiles` (quãng đường chạy rỗng / Deadhead)
   - Lưu các mốc thời gian: `createdAt`, `dispatchedAt` (xuất bến), `completedAt` (hoàn thành), `cancelledAt` (hủy). Nếu chuyến chưa `COMPLETED` nhưng có `completedAt`, giao diện hiển thị cảnh báo **"Dữ liệu không nhất quán"**.
2. **Quản lý Phân công tài xế trên chuyến (`TripExecutionController`):**
   - **Xem danh sách phân công (`GET /api/trips/{tripId}/drivers`):** Sắp xếp theo `effectiveFrom DESC`.
   - **Gán tài xế (`POST /api/trips/{tripId}/drivers`):** Chọn `driverId`, loại vai trò (`PRIMARY` – tài xế chính, `SECONDARY` – tài xế phụ, `TEAM` – lái đôi, `RELIEF` – thay ca), mốc hiệu lực `effectiveFrom`, quãng đường dự kiến `plannedMiles`.
   - **Kết thúc/Hủy phân công (`POST /api/trips/{tripId}/drivers/{assignmentId}/unassign`):** Dùng lệnh `POST` đóng mốc `effectiveTo` thay vì xóa bản ghi (`DELETE`) để bảo toàn lịch sử tính lương tài xế.
3. **Quản lý & Thực thi Điểm dừng (`TripStop`):**
   - **Danh sách điểm dừng (`GET /api/trips/{tripId}/stops`):** Luôn giữ đúng **thứ tự lộ trình (`order ASC`: #1, #2, #3...)**, gồm loại điểm (`pickup` – lấy hàng, `delivery` – giao hàng, `break` – nghỉ giữa chặng, `terminal` – bãi/trạm), địa chỉ đầy đủ (`addressLine1`, `addressLine2`, `addressCity`, `addressState`), tọa độ GPS, khung giờ hẹn (`appointmentStart`–`appointmentEnd`), các mốc giờ thực tế và thời gian dừng (`dwellMinutes`).
   - **4 bước thao tác hiện trường tuần tự:**
     1. `POST /api/trip-stops/{id}/arrive`: Ghi nhận xe đã đến điểm (`PENDING`/`EN_ROUTE` → `ARRIVED`, ghi `arrivedAt`).
     2. `POST /api/trip-stops/{id}/start-service`: Bắt đầu bốc/dỡ hàng (`ARRIVED` → `SERVICE_STARTED`, ghi `serviceStartedAt`).
     3. `POST /api/trip-stops/{id}/complete-service`: Hoàn tất bốc/dỡ (`SERVICE_STARTED` → `SERVICE_COMPLETED`, ghi `serviceCompletedAt`).
     4. `POST /api/trip-stops/{id}/depart`: Xe rời điểm dừng (`SERVICE_COMPLETED` → `DEPARTED`, ghi `departedAt`, tự động tính `dwellMinutes = departedAt − arrivedAt`).

#### Quy tắc nghiệp vụ bắt buộc:
- **BR-TRIP-01:** Không được gán hoặc thay đổi tài xế trên chuyến đã `COMPLETED` hoặc `CANCELLED`.
- **BR-TRIP-02:** Trạng thái điểm dừng chỉ được chuyển đúng 1 chiều tuần tự, không nhảy cóc bước.

---

### 3. Tối ưu hóa Lộ trình & Thứ tự điểm dừng (`Route Optimization`)

**Mục đích:** Đề xuất thứ tự đi qua các điểm dừng `PENDING` tối ưu nhất (ngắn nhất về thời gian hoặc quãng đường) cho 1 chuyến xe dựa trên dữ liệu đường bộ thực tế.

#### Chi tiết chức năng (`POST /api/trips/{tripId}/route-preview`):
- **Đầu vào:** Mục tiêu tối ưu (`MIN_DURATION` mặc định hoặc `MIN_DISTANCE`), thời điểm khởi hành dự kiến (`departureAt`), thời gian bốc/dỡ đồng đều mỗi điểm (`serviceMinutesPerStop`, 0–240 phút), có bắt buộc tuân thủ khung giờ hẹn hay không (`respectTimeWindows`, mặc định `true`).
- **Tầng 1 — Dữ liệu đường bộ thực tế (OSRM):**
  - Gọi máy chủ OSRM qua `GET /table/v1/{profile}/...` để lấy **ma trận khoảng cách & thời gian bất đối xứng** (chiều A→B có thể khác B→A do đường một chiều).
  - Không dùng Haversine fallback; nếu OSRM chưa cấu hình trả `503`, nếu lỗi kết nối trả `502`. Giới hạn tối đa `25` điểm ma trận (`20` điểm dừng tối ưu).
- **Tầng 2 — Thuật toán sắp xếp điểm dừng (`RouteOptimizationSolver`):**
  - **`n ≤ 8` điểm dừng `PENDING`:** Dùng **Depth-First Branch-and-Bound** (tìm kiếm theo chiều sâu có cắt tỉa) → trả nghiệm tối ưu chính xác (`EXACT_OPTIMAL`).
  - **`8 < n ≤ 20` điểm dừng `PENDING`:** Dùng **Nearest-Feasible Greedy** (dựng lộ trình ban đầu) + **Bounded 2-opt** (tối đa 100 vòng, ngân sách `2000ms`) → trả nghiệm heuristic (`HEURISTIC_GREEDY_2OPT`, luôn đánh dấu `optimal = false`).
- **6 ràng buộc cứng bắt buộc:**
  1. Lấy hàng (`PICKUP`) luôn phải trước giao hàng (`DELIVERY`) cho cùng `loadId`.
  2. Không vượt quá tải trọng xe (`vehicleCapacity`, lưu theo kg; trọng lượng Load lưu theo lbs và được quy đổi trước khi so).
  3. Tuân thủ khung giờ hẹn (`appointmentStart`/`appointmentEnd`): đến sớm thì chờ (`waitSeconds`), đến trễ là không khả thi (`TIME_WINDOW_MISSED`).
  4. Giữ nguyên các điểm dừng đã khóa (trạng thái khác `PENDING`) ở đầu tuyến.
  5. Bỏ qua các chặng không có đường đi (`STOP_UNREACHABLE`).
  6. Nếu chuyến có hàng nguy hiểm (`isHazmat`) mà xe không có biển báo (`isHazmatPlacarded = false`) → từ chối ngay (`HAZMAT_TRUCK_NOT_PLACARDED`).
- **Đầu ra:** Trả về phương án đề xuất (`proposedOrder`), ETA từng điểm, tổng quãng đường/thời gian chạy/thời gian chờ/thời gian phục vụ, mã chẩn đoán chi tiết nếu vô nghiệm, và `fingerprint` SHA-256. *(Hiện là API **read-only**, chưa tự ghi đè vào DB).*

---

### 4. Kiểm định tình trạng hàng hóa (`Inspection`) & Ngoại lệ (`Exception`)

**Mục đích:** Ghi nhận bằng chứng tình trạng hàng hóa tại hiện trường và theo dõi sự cố giao nhận để xử lý khiếu nại và đánh giá chất lượng dịch vụ.

#### Chi tiết chức năng:
1. **Biên bản kiểm định tình trạng hàng (`GET/POST/PUT/DELETE /api/inspections`):**
   - Quản lý `LoadConditionReport` gắn với `loadId`, loại kiểm định (`type`), người kiểm định (`inspectedBy`), thời điểm kiểm định (`inspectedAt DESC`), và danh sách khiếm khuyết (`ConditionDefect`).
2. **Ngoại lệ / Sự cố đơn hàng (`LoadException`):**
   - Ghi nhận sự cố phát sinh trong quá trình vận chuyển (loại sự cố, nguyên nhân, thời điểm xảy ra `occurredAt`, trạng thái đóng/mở).
   - Ngoại lệ đang mở (`OPEN`) lập tức đưa đơn hàng vào danh sách cảnh báo rủi ro (`GET /api/loads/dispatch-board/risk`) và được tổng hợp vào báo cáo vận hành (`GET /api/reports/operations/exceptions-summary`).

---

## PHẦN III. NGHIỆP VỤ TÀI CHÍNH — CƯỚC PHÍ, HÓA ĐƠN, CHI PHÍ & LỢI NHUẬN

### 5. Chính sách giá cước & Định giá đơn hàng (`Rating`)

**Mục đích:** Tính toán giá cước vận chuyển minh bạch, truy vết được theo đúng hợp đồng khách hàng và quy tắc cước hiệu lực tại thời điểm lấy hàng.

#### Các chức năng chi tiết:
1. **Quản lý Hợp đồng cước có phiên bản (`RatePolicyController`):**
   - `POST /api/rating/contracts`: Tạo hợp đồng cước mới gắn với khách hàng (`customerId`), đơn vị tiền tệ (`currency`), thời gian hiệu lực (`effectiveFrom`–`effectiveTo`).
   - `POST /api/rating/contracts/{id}/versions` & `GET /api/rating/contracts/{id}/versions/{version}`: Tạo phiên bản hợp đồng mới (không cho đổi khách hàng giữa các phiên bản; chặn stale version bằng `409 Conflict`).
2. **Quản lý Quy tắc tính cước có phiên bản:**
   - `POST /api/rating/rules`, `POST /api/rating/rules/{id}/versions`, `GET /api/rating/rules/{id}/versions/{version}`: Định nghĩa đơn giá nền (`baseRate`), cơ sở quãng đường (`linehaulMileageBasis`), cước tối thiểu (`minimumCharge`), cước tối đa (`maximumCharge`), phụ phí nhiên liệu (`fsc`), chính sách làm tròn (`roundingPolicyCode`).
3. **Chốt quãng đường tính cước theo hợp đồng (`POST /api/loads/{id}/rating/contract-mileage`):**
   - Ghi nhận bất biến số dặm/km làm cơ sở tính cước cho từng đơn hàng.
4. **Xem trước & Chốt ảnh chụp định giá (`RatingController`):**
   - `POST /api/loads/{id}/rating/preview`: Chạy tính thử toàn bộ các dòng cước (`RatingLine`: cước chính, phụ phí nhiên liệu, phụ phí đã duyệt...).
   - `POST /api/loads/{id}/rating/accept`: Chốt kết quả thành **Ảnh chụp định giá bất biến (`AcceptedRatingSnapshot`)** có mã băm đầu vào (`inputHash`).
   - `GET /api/rating/snapshots/{id}`: Tra cứu lại ảnh chụp định giá đã chốt.

---

### 6. Thẩm định thuế & Xuất hóa đơn khách hàng (`Tax & Billing / Invoice`)

**Mục đích:** Xuất hóa đơn thương mại chính xác tuyệt đối, đảm bảo tuân thủ thuế, chống trùng lặp và hỗ trợ điều chỉnh công nợ có dấu (Credit/Debit note).

#### Các chức năng chi tiết:
1. **Thẩm định thuế bất biến (`TaxAssessmentController`):**
   - `POST /api/invoices/tax-assessments`: Kế toán ghi nhận kết quả thẩm định thuế (`loadId`, `customerId`, `jurisdiction`, `taxableBasis`, `taxAmount`, `currency`, `policyVersion`, `sourceType/Reference`). Dữ liệu chỉ thêm mới (append-only).
   - `GET /api/invoices/tax-assessments` & `GET /api/invoices/tax-assessments/{id}`: Tra cứu theo đơn hàng hoặc khách hàng (`captured_at DESC`).
2. **Xuất hóa đơn từ định giá đã chốt (`BillingController` — `/api/invoices/billing`):**
   - `POST /primary`: Tạo hóa đơn chính từ `AcceptedRatingSnapshot` + quyết định thuế bắt buộc (`REQUIRED` gắn `assessmentId` khớp chính xác tổng thuế từng dòng, hoặc `NOT_REQUIRED` kèm mã lý do & mô tả kiểm toán). Bắt buộc có `idempotencyKey`.
   - `POST /{id}/regenerate`: Tạo lại bản nháp hóa đơn nếu chưa phát hành.
   - `POST /{id}/issue`: Phát hành chính thức hóa đơn (`DRAFT` → `ISSUED`).
   - `POST /{id}/supplemental`: Tạo hóa đơn bổ sung (khi phát sinh thêm phụ phí sau hóa đơn chính).
   - `POST /{id}/credit`: Tạo chứng từ giảm trừ/hoàn tiền (Credit Note), kiểm tra chặt trần hoàn trừ (**credit cap**) không vượt hóa đơn gốc.
   - `POST /{id}/rebill`: Lập hóa đơn xuất lại (Rebill) trong chuỗi `billingChainId`.
   - `GET /{id}`: Xem đầy đủ hóa đơn trong chuỗi billing.
3. **Quản lý danh sách & dòng hóa đơn (`InvoiceController`, `InvoiceLineController`):**
   - `GET/POST/PUT/DELETE /api/invoices`: Tra cứu hóa đơn lọc theo trạng thái, loại, khách hàng, mục đích hóa đơn (`invoicePurpose`), chuỗi `billingChainId`, `ratingSnapshotId`. Mặc định sắp xếp `createdAt DESC`.
   - `GET /api/invoices/{id}/lines`: Xem chi tiết từng dòng cước/thuế theo đúng thứ tự dòng (`order ASC`).

#### Quy tắc nghiệp vụ bắt buộc:
- **BR-INVOICE-01:** Chỉ hóa đơn ở trạng thái `ISSUED`, `SENT`, `PARTIALLY_PAID`, `PAID` mới được tính vào doanh thu (`countsAsRevenue`).
- Hệ thống **không bao giờ tự đoán thuế suất** khi thiếu `TaxAssessment`.

---

### 7. Ghi nhận thanh toán & Quản lý công nợ phải thu (`Payment & AR`)

**Mục đích:** Theo dõi dòng tiền thu từ khách hàng, đối trừ công nợ hóa đơn và chống ghi nhận thanh toán trùng.

#### Chi tiết chức năng (`PaymentController` — `/api/payments`):
1. **Tra cứu thanh toán (`GET /api/payments`, `GET /api/payments/{id}`):** Lọc theo trạng thái (`status`) và hóa đơn (`invoiceId`), mặc định sắp xếp `recordedAt DESC`.
2. **Tạo phiếu thu thanh toán (`POST /api/payments`):**
   - **BR-PAYMENT-01:** Chỉ được gắn vào hóa đơn đang ở trạng thái `ISSUED`, `SENT`, `PARTIALLY_PAID` (không gắn hóa đơn nháp hoặc chứng từ credit).
   - **BR-PAYMENT-02:** Bắt buộc xử lý `idempotencyKey`: cùng key + cùng dữ liệu trả lại kết quả cũ; cùng key + khác dữ liệu trả `409 Conflict`.
   - **BR-PAYMENT-03:** Loại tiền tệ phải khớp hóa đơn và tổng số tiền thanh toán **không được vượt quá số dư còn lại** của hóa đơn.
3. **Cập nhật & Hủy thanh toán (`PUT /api/payments/{id}`, `POST /api/payments/{id}/cancel`, `DELETE /api/payments/{id}`):**
   - **BR-PAYMENT-04:** Chỉ thanh toán ở trạng thái `PENDING` mới được sửa metadata hoặc hủy (bắt buộc nhập lý do hủy).
4. **Tra cứu công nợ khách hàng (`GET /api/customers/{customerId}/balance`):** Tổng hợp tổng đã xuất hóa đơn, tổng đã thu (từ các payment `completed`/`paid`/`succeeded`/`settled`), và số dư còn phải thu (`openBalance = total − paid`).

---

### 8. Phụ phí vận tải & Tính phí chờ bốc/dỡ (`Accessorials & Detention`)

**Mục đích:** Ghi nhận và duyệt các khoản phụ phí ngoài cước vận chuyển chính (phí chờ bốc/dỡ, phí dừng thêm điểm, phí lưu đêm, phí bốc xếp...).

#### Chi tiết chức năng (`AccessorialController`):
1. **Tạo phụ phí trên đơn hàng (`POST /api/loads/{loadId}/accessorials`):** `ADMIN`, `ACCOUNTANT`, `DISPATCHER` ghi nhận khoản phụ phí (loại, số tiền không âm, gắn với `loadId`/`tripId`/`stopId`). Trạng thái khởi tạo `PENDING_APPROVAL`.
2. **Xem danh sách phụ phí của đơn (`GET /api/loads/{loadId}/accessorials`):** Sắp xếp theo `createdAt DESC`.
3. **Tính phí chờ tự động (`POST /api/trip-stops/{stopId}/calculate-detention`):**
   - Lấy thời gian dừng thực tế `dwellSeconds` từ `arrivedAt` → `departedAt` của điểm dừng.
   - Công thức:
     - `excessSeconds = max(dwellSeconds − freeMinutes × 60, 0)`
     - Nếu có `blockMinutes > 0`: làm tròn lên (`CEILING`) theo bội số của block.
     - `amount = chargedSeconds × hourlyRate / 3600`
   - Tính tách biệt số tiền thu khách hàng (làm tròn theo policy `INVOICE`) và số tiền trả tài xế (làm tròn theo policy `REPORT`).
   - Từ chối nếu timestamp bị đảo ngược/âm.
4. **Phê duyệt phụ phí (`PUT /api/accessorial-charges/{id}/approve`):** Chỉ `ADMIN` / `ACCOUNTANT` được duyệt (`PENDING_APPROVAL` → `APPROVED`). Phụ phí đã duyệt sẽ tự động đủ điều kiện đưa vào hóa đơn và quyết toán tài xế.

---

### 9. Duyệt chi phí phát sinh & Sổ chi phí đơn hàng (`Expense & Shipment Cost`)

**Mục đích:** Kiểm soát mọi chi phí vận hành thực tế (nhiên liệu, cầu đường, sửa chữa, chi phí bến bãi...) và phân bổ chính xác về từng đơn hàng.

#### Chi tiết chức năng:
1. **Phê duyệt Chi phí (`ExpenseApprovalController`):**
   - `POST /api/expenses/{id}/approve`: Kế toán/Admin duyệt chi phí từ `PENDING` / `SUBMITTED` / `PENDING_APPROVAL` → `APPROVED` (có khóa dòng DB `PESSIMISTIC_WRITE`).
   - `POST /api/expenses/{id}/reject`: Từ chối chi phí → `REJECTED`, **bắt buộc nhập lý do từ chối**.
2. **Sổ chi phí đơn hàng (`ShipmentCostController` — `/api/loads/{loadId}/costs`):**
   - `GET`: Xem danh sách chi phí gắn với đơn hàng (`incurredAt DESC`).
   - `POST`: Ghi nhận thủ công một khoản chi phí đơn hàng (`DRAFT`).
   - `POST /sync-expenses`: Đồng bộ tự động các `Expense` đã `APPROVED` liên quan sang sổ chi phí đơn hàng.
   - `POST /allocate-maintenance`: Phân bổ chi phí bảo trì xe về đơn hàng theo quy tắc `CostAllocator`.
   - `POST /{costId}/verify`: Kiểm tra chi phí (`DRAFT` → `VERIFIED`).
   - `POST /{costId}/approve`: Phê duyệt chi phí (`VERIFIED` → `APPROVED`) để đưa vào tính lợi nhuận.
   - `POST /{costId}/void`: Hủy bỏ khoản chi phí (`VOID`), **bắt buộc nhập lý do (tối đa 500 ký tự)**, lưu dấu vết kiểm toán.

---

### 10. Phân tích Lợi nhuận (`Profitability`)

**Mục đích:** Đo lường chính xác lãi/lỗ thực tế của doanh nghiệp theo từng đơn hàng, từng tuyến đường và từng xe tải.

#### Chi tiết chức năng (`ReportController` + `ProfitabilityService`):
- `GET /api/loads/{loadId}/financial-summary`: Tóm tắt tài chính chi tiết của 1 đơn hàng.
- `GET /api/reports/profitability/by-load`: Danh sách lợi nhuận theo từng đơn hàng (`createdAt DESC`).
- `GET /api/reports/profitability/by-lane`: Tổng hợp lợi nhuận theo tuyến (Điểm đi → Điểm đến).
- `GET /api/reports/profitability/by-truck`: Tổng hợp lợi nhuận theo từng xe tải.
- **Công thức chuẩn:**
  - Chi phí biến đổi (`variable`) & chi phí cố định (`fixed`): tổng hợp từ `ShipmentCost` loại `ACTUAL` đã `APPROVED`/`POSTED`.
  - Lợi nhuận đóng góp: `contribution = revenue − variable`.
  - Lợi nhuận phân bổ ròng: `allocatedProfit = revenue − variable − fixed`.
  - Biên lợi nhuận (`ratio`): chia cho `revenue` với 6 chữ số thập phân; nếu `revenue = 0` hoặc thiếu phân loại chi phí sẽ báo `unavailable` (không chia cho 0, không tổng hợp trộn lẫn giữa các classification policy khác nhau).

---

## PHẦN IV. NGHIỆP VỤ QUYẾT TOÁN TÀI XẾ & BẢNG LƯƠNG

### 11. Chính sách trả công tài xế (`Driver Pay Policy`)

**Mục đích:** Quy định công thức tính thu nhập cho toàn đội hoặc riêng từng tài xế theo từng giai đoạn hiệu lực mà không làm sai lệch bảng lương cũ.

#### Chi tiết chức năng (`DriverPayPolicyController` — `/api/driver-pay-policies`):
- `GET`: Danh sách chính sách (`effectiveFrom DESC, policyVersion DESC`).
- `GET /{id}`: Xem chi tiết chính sách.
- `POST`: Tạo chính sách mới (`policyVersion = 1`).
- `POST /{id}/new-version`: Tạo phiên bản mới (`policyVersion + 1`). Bắt buộc tạo từ phiên bản mới nhất, không đổi `policyCode`, không đổi phạm vi `driverId`, và `effectiveFrom` mới phải sau bản cũ.
- **6 phương thức trả công hỗ trợ:**
  1. `PER_MILE`: Đơn giá/dặm (`perMileRate`) × cơ sở quãng đường (`ACTUAL_ALL_MILES` hoặc `PLANNED_ALL_MILES`).
  2. `PER_LOAD`: Đơn giá cố định mỗi chuyến/đơn (`perLoadRate`).
  3. `PERCENT_REVENUE`: Tỷ lệ phần trăm (`0..1`) × doanh thu (`PRIMARY_INVOICE_REVENUE`, `NET_ELIGIBLE_REVENUE`, hoặc `INVOICE_SUBTOTAL`).
  4. `HOURLY`: Đơn giá theo giờ (`hourlyRate`).
  5. `DAILY`: Đơn giá theo ngày (`dailyRate`).
  6. `FLAT_RATE`: Lương khoán cố định (`flatRate`).
- Hỗ trợ cấu hình thêm các khoản phụ cấp: `detentionRate` (`detentionFreeMinutes`, `detentionBlockMinutes`), `layoverRate` (lưu đêm), `stopPayRate` (điểm dừng phụ).

---

### 12. Quyết toán thu nhập tài xế (`Driver Settlement`)

**Mục đích:** Tổng hợp và chốt thu nhập thực tế cho từng tài xế theo kỳ công trước khi đưa vào bảng lương tổng.

#### Chi tiết chức năng (`DriverSettlementController` — `/api/driver-settlements`):
1. **Tra cứu & Chi tiết (`GET`, `GET /{id}`):** Sắp xếp theo `calculatedAt DESC, settlementNumber DESC`, gồm danh sách từng dòng thu nhập/khấu trừ (`SettlementLine`).
2. **Tính toán quyết toán (`POST /calculate`):** `DriverPayEngine` đối chiếu `DriverPayPolicy` hiệu lực tại ngày công, lấy chuyến/phân công tài xế, phụ phí đã duyệt, chi phí được hoàn, tính tổng thu nhập và lưu `CalculationSnapshot`.
3. **Quy trình kiểm duyệt & khóa sổ:**
   - `POST /{id}/submit-review`: Chuyển `CALCULATED` → `IN_REVIEW`.
   - `POST /{id}/approve`: Phê duyệt `IN_REVIEW` → `APPROVED` (bắt buộc đối chiếu doanh thu chưa bị thay đổi qua `SettlementRevenueService`).
   - `POST /{id}/lock`: Khóa quyết toán `APPROVED` → `LOCKED` (không thể sửa trực tiếp sau khi khóa).
   - `POST /{id}/require-validation` & `POST /{id}/resolve-validation`: Gắn cờ cần rà soát lại (`VALIDATION_REQUIRED`) và xác nhận xử lý xong để đưa về `CALCULATED`.
4. **Điều chỉnh sau chốt có kiểm toán:**
   - `POST /{id}/recalculate-revenue`: Tái đối chiếu khi hóa đơn gốc của đơn hàng có điều chỉnh credit/debit.
   - `POST /{id}/billing-adjustments`: Sinh dòng điều chỉnh chênh lệch do thay đổi doanh thu hóa đơn.
   - `POST /{id}/adjustments`: Tạo khoản điều chỉnh thưởng/phạt bổ sung.
   - `POST /{id}/reversal`: Đảo bút toán toàn bộ quyết toán cũ bằng chứng từ đối ứng thay vì xóa lịch sử.

---

### 13. Kỳ lương, Khung pháp lý & Chạy bảng lương (`Payroll Run`)

**Mục đích:** Gom các bảng quyết toán đã khóa của nhiều tài xế trong cùng một kỳ lương để tính thuế/khấu trừ theo khu vực pháp lý và chốt bảng lương toàn công ty.

#### Chi tiết chức năng:
1. **Quản lý Kỳ lương (`PayPeriodController` — `/api/pay-periods`):** `GET` (`startDate DESC`), `POST` mở kỳ lương mới (`OPEN`).
2. **Cấu hình Pháp lý & Hồ sơ lương (`PayrollConfigurationController` — `/api/payroll/configuration`):**
   - `PUT /tenant-default`: Thiết lập khu vực pháp lý thuế/lương mặc định của công ty (`PayrollJurisdiction`).
   - `POST /employees/{id}/profiles`: Thêm phiên bản hồ sơ thuế/phân loại lao động cho nhân viên (`EmployeePayrollProfile`).
   - `POST /policy-versions`: Thêm phiên bản công thức tính thuế/bảo hiểm theo khu vực (`PayrollPolicyVersion`).
3. **Chạy & Duyệt Bảng lương (`PayrollRunController` — `/api/payroll/runs`):**
   - `POST /calculate`: Tính bảng lương cho kỳ đang `OPEN`, chỉ nhận các `DriverSettlement` đã `LOCKED` cùng kỳ, sinh các dòng `PayrollRunItem` cho từng tài xế.
   - `POST /{id}/recalculate`: Tính lại khi còn ở trạng thái chưa khóa.
   - `GET /{id}`: Xem chi tiết bảng lương và danh sách từng tài xế.
   - `POST /{id}/submit-review` → `POST /{id}/approve` → `POST /{id}/lock`: Quy trình duyệt 3 cấp (`CALCULATED → IN_REVIEW → APPROVED → LOCKED`).

---

### 14. Phát hành Phiếu lương bất biến & Xuất PDF (`Payslip`)

**Mục đích:** Cung cấp chứng từ lương minh bạch, bất biến cho tài xế và lưu trữ kế toán.

#### Chi tiết chức năng (`PayslipController`):
- `POST /api/payroll/runs/{id}/payslips`: Phát hành phiếu lương (cũng tự động kích hoạt khi `PayrollRun` chuyển sang `LOCKED`). Bản ghi `Payslip` là bất biến sau khi phát hành.
- `GET /api/driver/me/payslips`: Tài xế xem danh sách phiếu lương của bản thân (`issuedAt DESC`).
- `GET /api/payslips/{id}`: Xem dữ liệu chi tiết phiếu lương.
- `GET /api/payslips/{id}/pdf`: Kết xuất trực tiếp file **PDF** chuẩn Unicode tiếng Việt (`DejaVuSans.ttf` qua Apache PDFBox).

---

### 15. Chi trả lương, Webhook & Đối soát ngân hàng (`Payroll Payment`)

**Mục đích:** Thực hiện chuyển khoản trả lương an toàn, có bằng chứng đối soát với ngân hàng/cổng thanh toán và đóng hoàn tất kỳ lương.

#### Chi tiết chức năng (`PayrollPaymentController` & `PayrollCallbackController`):
1. **Lên lịch chi trả (`POST /api/payroll/items/{id}/payments`):**
   - Yêu cầu `PayrollRun` đã `LOCKED`, đã có `Payslip`, không có ca đối soát chưa giải quyết, không có lần chi trả đang chạy.
   - Hỗ trợ 3 phương thức: `MANUAL`, `BANK_TRANSFER` (bắt buộc số tài khoản đích), `STRIPE` (khớp đúng `stripeConnectedAccountId` của nhân viên). Bắt buộc `idempotencyKey`, lưu `requestSnapshotJson`.
2. **Xem lịch sử các lần chi trả (`GET /api/payroll/items/{id}/payments`):** Sắp xếp mới nhất trước (`scheduledAt DESC, attemptNumber DESC`).
3. **Gửi lệnh chi trả (`POST /api/payroll/payments/{id}/dispatch`):** Đẩy lệnh thanh toán tới provider.
4. **Xử lý khoản lương thực nhận bằng 0 (`POST /api/payroll/items/{id}/no-payment-required`):** Xác nhận hoàn tất không cần chuyển khoản thay vì tạo giao dịch 0 đồng giả.
5. **Nhận Webhook từ cổng thanh toán (`POST /api/payroll/provider-callbacks/{provider}`):** Xác thực chữ ký callback, ghi nhận nhật ký sự kiện `PayrollPaymentEvent`.
6. **Đối soát sao kê ngân hàng thủ công:**
   - `GET /api/payroll/reconciliation-cases`: Danh sách các ca `RECONCILIATION_REQUIRED` chưa giải quyết (`occurredAt DESC`).
   - `POST /api/payroll/payments/{id}/reconcile-bank`: Kế toán/Payroll nhập mã giao dịch ngân hàng đối chiếu để chốt thành công/thất bại; khi tất cả item hoàn tất, `PayrollRun` tự chuyển sang `COMPLETED`.

---

## PHẦN V. NGHIỆP VỤ HỖ TRỢ — ĐỘI XE, TUÂN THỦ TÀI XẾ & AI

### 16. Quản lý Đội xe (`Truck`) & Lịch sử hiệu suất đội xe (`Fleet History`)

**Mục đích:** Quản lý tài sản phương tiện, phân công tài xế cố định trên xe và đo lường chính xác hiệu suất khai thác thực tế của đội xe.

#### Chi tiết chức năng:
1. **Quản lý Xe tải (`TruckController` — `/api/trucks`):**
   - CRUD đầy đủ, tìm kiếm theo mã xe (`number`), VIN, biển số (`licensePlate`), lọc theo trạng thái và loại xe; mặc định sắp xếp `createdAt DESC`.
   - Quản lý thông số tải trọng, năm SX, hãng/mẫu xe, tài xế chính & tài xế phụ (chặn chọn trùng nhau), biển báo Hazmat, chứng chỉ ADR + các hạng hàng nguy hiểm được phép chở, vị trí GPS gần nhất.
   - Hỗ trợ Optimistic Locking (`version`).
2. **Lịch sử & Chính sách khai thác đội xe (`FleetHistoryController` — `/api/fleet`):**
   - `POST /policies`, `GET /policies` (`publishedAt DESC`), `GET /policies/{id}`: Ban hành chính sách phân loại trạng thái xe (Membership / Capacity / Activity) có phiên bản.
   - `POST /status-events`: Ghi nhận sự kiện thay đổi trạng thái xe có khoảng hiệu lực (`occurredAt`–`validUntil`), hỗ trợ ghi đè sự kiện cũ (`supersedes_event_id`) mà không xóa lịch sử.
   - `POST /mileage-attributions`: Quy bổ quãng đường hoàn thành thực tế (`loadedMiles`, `emptyMiles`, `actualMiles`) cho từng xe/chuyến.
   - `GET /api/reports/fleet/utilization-history` (và `/reports/fleet/health`): Tính chính xác thời lượng xe trong đội (`member`), khả dụng (`capacity`), đang sinh doanh thu (`productive`), khoảng trống dữ liệu (`gap`) và xung đột (`conflict`) bằng thuật toán quét biên SQL.

---

### 17. Hồ sơ Tài xế 360°, Mã hóa PII & Nhắc hạn giấy tờ tự động

**Mục đích:** Quản lý tập trung toàn bộ hồ sơ nhân sự, bằng cấp, sức khỏe, pháp lý, an toàn giao thông của tài xế và ngăn chặn rủi ro xe chạy khi giấy tờ hết hạn.

#### Chi tiết chức năng (tất cả sub-resource đều có CRUD đầy đủ và mặc định sắp xếp mới nhất trước):
1. **Danh bạ tài xế (`DriverController` — `/api/drivers`):**
   - Tìm kiếm tài xế theo tên/email, trạng thái, và trạng thái sẵn sàng vận hành (`availability`). Mặc định `createdAt DESC`.
2. **Tổng hợp hồ sơ & Cảnh báo hết hạn (`DriverProfileSummaryController`):**
   - `GET /api/drivers/{driverId}/profile-summary`: Bức tranh tổng thể mức độ hoàn thiện hồ sơ và tình trạng tuân thủ của 1 tài xế.
   - `GET /api/drivers/expiring`: Danh sách tập hợp **tất cả** giấy tờ sắp hết hạn (GPLX, giấy khám SK trên GPLX, khám SK định kỳ, chứng chỉ, hợp đồng, BHYT, tài liệu) từ 1 truy vấn SQL hợp nhất, ưu tiên mục sắp hết hạn nhất (`expiry_date ASC`).
   - **Tác vụ tự động (`DriverProfileExpiryReminderJob`):** Quét định kỳ theo mốc `30 ngày` và `7 ngày` (cấu hình được) và tự động bắn thông báo nhắc hạn, chống gửi trùng.
3. **11 nhóm hồ sơ chi tiết của tài xế:**
   - **Hồ sơ cá nhân** (`/api/drivers/{id}/profile`, kèm `/sensitive` chỉ `ADMIN`)
   - **Liên hệ khẩn cấp** (`/api/drivers/{id}/emergency-contacts`, `createdAt DESC`)
   - **Giấy phép lái xe** (`/api/drivers/{id}/licenses`, `createdAt DESC`, kèm `/sensitive` chỉ `ADMIN`, hỗ trợ ảnh mặt trước/sau & HMAC chống trùng số bằng)
   - **Khám sức khỏe** (`/api/drivers/{id}/health-checks`, `createdAt DESC`)
   - **Chứng chỉ nghiệp vụ** (`/api/drivers/{id}/certifications`, `createdAt DESC`)
   - **Hợp đồng lao động** (`/api/drivers/{id}/contracts`, `effectiveDate DESC`, chỉ `ADMIN`/`PAYROLL`)
   - **Bảo hiểm** (`/api/drivers/{id}/insurances`, `participationStartDate DESC`, kèm `/sensitive` chỉ `ADMIN`)
   - **Người phụ thuộc** (`/api/drivers/{id}/dependents`, `createdAt DESC`, kèm `/sensitive` chỉ `ADMIN`)
   - **Tài khoản ngân hàng** (`/api/drivers/{id}/bank-accounts`, `createdAt DESC`, kèm `/sensitive` chỉ `ADMIN`)
   - **Trạng thái vận hành** (`/api/drivers/{id}/operational-status`: sẵn sàng, đang chạy, nghỉ phép...)
   - **An toàn — Tai nạn & Vi phạm** (`/api/drivers/{id}/accidents` – `accidentDateTime DESC`; `/api/drivers/{id}/violations` – `violationDate DESC`)
4. **Cổng tự phục vụ cho tài xế (`/api/driver/me/**`):** Cho phép tài xế xem hồ sơ, liên hệ khẩn cấp, GPLX, khám SK, chứng chỉ, hợp đồng, bảo hiểm, người phụ thuộc, tài khoản ngân hàng, trạng thái vận hành và phiếu lương của chính mình *(đã chốt: tài xế không đăng nhập, nhóm route này sẽ được gỡ; xem mục 17.4 của [đặc tả v2.2](NGHIEP_VU_DU_AN_v2.2.md))*.

---

### 18. Trợ lý AI Kiểm tra thiếu sót dữ liệu đơn hàng (`AI Gap Detection`)

**Mục đích:** Rà soát sớm các lỗi/thiếu sót trên đơn hàng trước khi điều phối để tránh kẹt xe, sai cước hoặc giao nhầm.

#### Chi tiết chức năng (`AiGapController` — `/api/ai/gaps`):
- `GET /api/ai/gaps`: Xem danh sách vấn đề phát hiện (`createdAt DESC`).
- `POST /api/ai/gaps/check`: Kích hoạt quét kiểm tra thủ công cho đơn hàng (ngoài cơ chế tự động khi `Load` thay đổi).
- `POST /api/ai/gaps/{id}/answer`: Điều phối viên trả lời/bổ sung thông tin để giải quyết thiếu sót.
- `POST /api/ai/gaps/{id}/dismiss`: Bỏ qua cảnh báo kèm lý do (lưu lịch sử vào `AiLoadGapHistory`).
- Khi dữ liệu trên `Load` được sửa hợp lệ, gap đang `OPEN` tự động chuyển `RESOLVED` (`AUTO_RESOLVED`).

---

### 19. Trợ lý AI Điều phối & Khung Tối ưu hóa có kiểm toán

**Mục đích:** Gợi ý ghép xe/tài xế tối ưu cho đơn hàng dựa trên bằng chứng thực (OSRM, HOS, chi phí lương) và lưu đầy đủ dấu vết quyết định.

#### 19.1. AI Dispatch (`AiDispatchController` — `/api/ai`):
- `POST /dispatch/runs`: Chạy phiên phân tích điều phối cho danh sách đơn hàng. `DispatchEvidenceService` kiểm tra từng xe khả dụng: gọi OSRM tính `deadheadMiles` + `loadedMiles` + `ETA`, kiểm tra số giờ lái còn lại (**HOS**), tra `DriverPayPolicy` tính chi phí lương ước tính, xếp hạng ứng viên và sinh đề xuất (`AiDispatchDecision`).
- `GET /dispatch/sessions` (`startedAt DESC`), `GET /dispatch/sessions/{id}` (`createdAt DESC`), `GET /dispatch/pending` (`createdAt DESC`): Theo dõi phiên điều phối và danh sách đề xuất chờ duyệt.
- `POST /dispatch/decisions/{id}/approve` & `/reject`: Phê duyệt hoặc từ chối đề xuất (có kiểm soát concurrency và TTL).
- `POST /dispatch/sessions/{id}/cancel`: Hủy phiên điều phối.
- `GET /loads/{loadId}/status`, `POST /loads/overview`, `POST /loads/{loadId}/rerun`: Xem nhanh trạng thái AI Gap + AI Dispatch theo đơn hàng và chạy lại phân tích.
- `GET /runs`, `GET /config`, `GET /features`: Nhật ký kiểm toán các lượt gọi AI (model, token, chi phí USD, độ trễ) và cấu hình bật/tắt tính năng theo tenant.

#### 19.2. Khung Tối ưu hóa có kiểm toán (`Optimization*Controller` — `/api/optimization`):
- **Chính sách chấm điểm (`/policies`):** `POST`, `GET /{id}` — định nghĩa trọng số chấm điểm ứng viên có phiên bản.
- **Đầu vào chuẩn hóa (`/qualified-inputs`):** `POST`, `POST /forecasts`, `GET /{id}` — lưu bằng chứng vị trí xe, tình trạng tài xế/xe, quãng đường, tải trọng, chứng chỉ, HOS, dự báo chi phí có hạn hiệu lực (`expiresAt`/`maxAgeSeconds`).
- **Phiên tối ưu & Chấp nhận nguyên tử (`/runs`):** `POST` (chạy kiểm tra tính khả thi cứng + chấm điểm từng ứng viên), `GET /{id}`, `POST /{id}/assignments/{candidateId}/accept` (chấp nhận 1 phương án một cách nguyên tử, ghi nhận `OptimizationAudit`).

---

## PHẦN VI. NGHIỆP VỤ PHỤ & HẠ TẦNG QUẢN TRỊ DOANH NGHIỆP

### 20. Danh mục nền tảng (`Customer`, `Terminal`, `Container`, `Document`)

- **Khách hàng (`/api/customers`):** CRUD đầy đủ, tìm kiếm theo tên/email/SĐT/MST, lọc trạng thái (`createdAt DESC`). Chặn xóa khách hàng đã có đơn hàng/hóa đơn.
- **Bãi / Trạm trung chuyển (`/api/terminals`):** CRUD đầy đủ, kiểm tra mã trạm (`code`) duy nhất không phân biệt hoa thường, tìm kiếm theo tên/mã/thành phố/loại/quốc gia (`createdAt DESC`). Chặn xóa trạm đang được đơn hàng hoặc container sử dụng.
- **Container (`/api/containers`):** Tra cứu danh sách container lọc theo bãi hiện tại (`currentTerminalId`), sắp xếp `createdAt DESC`.
- **Tài liệu (`/api/documents`):** Tra cứu, xem chi tiết, xóa tài liệu gắn theo `type`, `status`, `loadId`, `truckId`, `employeeId` (`createdAt DESC`), tự tính trạng thái sắp/đã hết hạn.

---

### 21. Quản trị Nhân sự, Vai trò & Bảo mật phiên (`Employee`, `Role`, `Current User`)

- **Nhân sự (`/api/employees`):** CRUD đầy đủ, tìm kiếm theo tên/email, lọc trạng thái và vai trò (`createdAt DESC`). Chỉ `ADMIN` được đổi vai trò; không gán trực tiếp role `DRIVER` qua luồng đổi role văn phòng.
- **Vai trò & Quyền hạn (`/api/roles`):** CRUD `TenantRole` kèm danh sách `TenantRoleClaim` (`createdAt DESC`), đảm bảo tên vai trò chuẩn hóa (`normalizedName`) duy nhất.
- **Thông tin người dùng hiện tại (`GET /api/me`):** Trả danh tính nhân viên, tenant hiện tại, danh sách vai trò và quyền hạn thực tế từ DB để frontend dựng menu và kiểm soát nút thao tác.

---

### 22. Hệ thống Báo cáo Điều hành, Tài chính & Xếp hạng Tài xế (`ReportController`)

Toàn bộ API báo cáo đều kiểm tra hợp lệ khoảng thời gian (`ReportPeriodValidation`) trước khi tính toán:

| Nhóm báo cáo | Endpoint | Ý nghĩa nghiệp vụ |
| --- | --- | --- |
| **Điều hành tổng hợp** | `GET /api/reports/executive-summary` | Bức tranh tổng thể doanh thu, chi phí, sản lượng vận chuyển trong kỳ |
| **Tài chính tháng** | `GET /api/reports/financials/monthly` | Doanh thu, chi phí đã duyệt, chi phí bảo trì, số dặm trong tháng (tách bạch nếu thiếu tiền tệ bảo trì) |
| **Doanh thu & Công nợ** | `GET /api/reports/revenue`, `/customers/{id}/balance`, `/receivables/aging`, `/customers/concentration` | Doanh thu theo đơn, công nợ từng khách hàng, phân nhóm tuổi nợ quá hạn, top khách hàng chiếm tỷ trọng doanh thu |
| **Chi phí & CPM** | `GET /api/reports/expenses`, `/costs/by-category`, `/costs/known-operating-cpm`, `/fleet/fuel`, `/fleet/maintenance` | Chi phí đã duyệt, cơ cấu theo danh mục, chi phí vận hành trên mỗi dặm (CPM), tiêu hao nhiên liệu, bảo trì xe |
| **Hiệu suất vận hành** | `GET /api/reports/operations/on-time-delivery`, `/delays`, `/transit-time`, `/exceptions-summary` | Tỷ lệ giao đúng giờ (OTD%), phút trễ trung bình, thời gian vận chuyển thực tế, thống kê sự cố |
| **Lợi nhuận** | `GET /api/reports/profitability/by-load`, `/by-lane`, `/by-truck`, `/loads/{id}/financial-summary` | Lợi nhuận đóng góp & lợi nhuận phân bổ theo đơn, tuyến và xe |
| **Đội xe** | `GET /api/reports/fleet/utilization-history` (`/health`) | Hiệu suất khai thác đội xe theo chính sách thời gian |
| **Xếp hạng tài xế** | `GET /api/reports/drivers/ranking` | Xếp hạng tài xế theo điểm tổng hợp (bản hiện tại: OTD 40% + dặm 30% + doanh thu 30% − 2 điểm/ngoại lệ; chỉ cộng hóa đơn được tính doanh thu, đúng loại tiền; tài xế chưa giao đơn nào thì chưa đủ dữ liệu để chấm). Công thức 60/25/15 đã chốt, chưa triển khai |

---

### 23. Tích hợp Lark Suite (`Lark SSO`, `Lark Base Sync`, `Lark Webhooks`)

1. **Đăng nhập SSO qua Lark (`/api/auth/lark/authorize`, `/login`, `/callback`):**
   - Tạo OAuth `state` dùng 1 lần lưu DB (`oauth_state_nonces` chống replay giữa nhiều instance), ánh xạ người dùng Lark sang nhân viên nội bộ (`LarkUserMapping`), cấp JWT hệ thống.
2. **Đồng bộ Lark Base / Bitable (`/api/lark/base/**`):**
   - Đồng bộ thủ công hoặc theo lô (`backfill`) dữ liệu **Loads** và **Drivers** giữa TMS và bảng Lark Base (`POST /sync/load/{id}`, `/sync/driver/{id}`, `GET/POST /loads/{id}/sync`, `/drivers/{id}/sync`, `GET /missing`, `POST /{domain}/backfill`).
   - Có cơ chế **sync lease** chống đồng bộ chồng chéo; chỉ cho phép chạy ở môi trường `sandbox` để bảo vệ dữ liệu thật.
3. **Nhận Webhook sự kiện từ Lark (`POST /api/lark/events`):**
   - Xác thực verification token / giải mã encrypt key, khử trùng sự kiện (`LarkEventDeduplicator`), phân phối xử lý nền.

---

### 24. Thông báo nội bộ (`Notifications`)

- `GET /api/notifications`: Danh sách thông báo của chính người dùng đang đăng nhập (`createdDate DESC`). Không cho phép đọc thông báo của người khác hoặc giả mạo tham số người nhận.
- `GET /api/notifications/{id}`: Xem chi tiết 1 thông báo.
- `POST /api/notifications/mark-all-read`: Đánh dấu đã đọc tất cả thông báo của người dùng hiện tại.

---

### 25. Hạ tầng Đa công ty (Multi-Tenant), Kiểm toán & Quy tắc an toàn dữ liệu

- **Health & Build info:**
  - Liveness (`GET /health`, `/health/live`): luôn nhanh, không truy vấn DB.
  - Readiness (`GET /api/health`, `/health/ready`): kiểm tra kết nối PostgreSQL, trả `503` khi DB lỗi.
  - Build metadata (`GET /api/internal/build`): thông tin commit/build để đối chiếu triển khai.
- **Chuẩn tiền tệ & làm tròn:** `VND`/`JPY`/`KRW` = 0 chữ số thập phân; `BHD`/`KWD`/`OMR` = 3; các tiền tệ khác (`USD`...) = 2; đơn giá = 6; khoảng cách = 3; làm tròn `HALF_UP`. Không cộng gộp khác tiền tệ khi thiếu tỷ giá.
- **Bảo vệ đồng thời & chống lặp:** Optimistic Locking (`@Version`), Pessimistic Row Lock (`FOR UPDATE`) cho phê duyệt tài chính/chi phí/lương, và `Idempotency-Key` bắt buộc cho hóa đơn/thanh toán/chi lương.
- **An toàn đầu vào & bảo mật:** Whitelist toàn bộ trường sắp xếp (`QuerySortPolicy`), giới hạn kích thước trang (`PaginationValidator`), cấm client truyền URL OSRM (chống SSRF), mã hóa AES-GCM dữ liệu PII tài xế, không ghi log token/mật khẩu/PII.

---

## PHẦN VII. SƠ ĐỒ LUỒNG TỔNG THỂ & KHOẢNG TRỐNG NGHIỆP VỤ CẦN CHỐT

### 1. Bức tranh luồng dữ liệu liên phân hệ
```mermaid
flowchart LR
  CUST["Khách hàng &<br/>Hợp đồng cước"] --> LOAD["Đơn hàng (Load)"]
  LOAD --> GAP["AI Gap Check"]
  LOAD --> AID["AI Dispatch /<br/>Optimization"]
  TRK["Đội xe & Hồ sơ Tài xế<br/>(GPLX, HOS, Hazmat)"] --> AID
  AID --> TRIP["Chuyến xe (Trip) &<br/>Tối ưu tuyến OSRM"]
  TRIP --> STOP["Thực thi TripStop<br/>(Arrive → Depart)"]
  STOP --> DET["Detention &<br/>Accessorial"]
  STOP --> RATE["Định giá Rating &<br/>Tax Assessment"]
  DET --> RATE
  RATE --> INV["Hóa đơn (Invoice)"]
  INV --> PAY["Thanh toán (Payment)<br/>& Công nợ AR"]
  EXP["Chi phí (Expense)"] --> COST["Sổ chi phí<br/>(ShipmentCost)"]
  DET --> COST
  INV --> PROF["Lợi nhuận<br/>(Profitability) & KPI"]
  COST --> PROF
  TRIP --> SET["Quyết toán tài xế<br/>(DriverSettlement)"]
  DET --> SET
  INV -.-> SET
  SET --> PRUN["Bảng lương<br/>(PayrollRun)"]
  PRUN --> SLIP["Phiếu lương PDF<br/>& Chi trả / Đối soát NH"]
```

### 2. Các điểm nghiệp vụ từng để mở, đã chốt trong đặc tả v2.2

Cả sáu điểm đã được chốt ngày 16/12/2026 tại Phần X của [đặc tả v2.2](NGHIEP_VU_DU_AN_v2.2.md). Cột giữa là hiện trạng code khi viết bản này.

| STT | Hạng mục | Hiện trạng thực tế trong code | Quyết định |
| :---: | --- | --- | --- |
| 1 | **Áp dụng lộ trình tối ưu** | `POST /api/trips/{id}/route-preview` chỉ mới **đề xuất (read-only)** cho 1 xe | Có: làm `route-apply` cho 1 xe trước, bài toán nhiều xe để sau (Q-NV-18) |
| 2 | **Tài khoản tài xế (`DRIVER`)** | Code có sẵn route `/api/driver/me/**`, nhưng tài liệu BA (`Q-01`) định hướng văn phòng quản lý hoàn toàn | Tài xế không đăng nhập; gỡ `/api/driver/me/**` (G-02, mục 17.4) |
| 3 | **State Machine chính thức cho Load / Trip / Invoice** | Đã có quy tắc chặn sửa ở trạng thái cuối, nhưng chưa có đủ command endpoint chuyển từng trạng thái riêng lẻ | Đã đặc tả từng trạng thái và lệnh chuyển (mục 1.2, 2.2, 2.4, 6.3, 6.4) |
| 4 | **Công thức xếp hạng tài xế v2** | Đang chạy v1 (`OTD 40% / Miles 30% / Revenue 30%`), có đề xuất v2 (`60% giao đúng giờ / 25% lấy đúng giờ / 15% sự cố`, hạng A/B/C) | Dùng v2: 60% / 25% / 15%, hạng A/B/C, chỉ tính ngoại lệ do tài xế (Q-NV-16, BR-RPT-05) |
| 5 | **Các màn hình Frontend mở rộng** | Trong frontend có các trang khung cho `load-board`, `hos-eld`, `dvir`, `maintenance`, `products` nhưng backend mới triển khai đầy đủ cho các phân hệ chính nêu ở Phần II–VI | Ẩn khỏi menu (Q-NV-17) |
| 6 | **Lark Base Production** | Đang giới hạn ở `sandbox` | Bật sau khi đối chiếu xong dữ liệu sandbox (Q-NV-15) |
