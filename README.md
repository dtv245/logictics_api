# LogisticsX TMS Backend

Backend quản lý vận tải (TMS) cho đội xe, tài xế, chuyến hàng, hóa đơn,
bảng lương và tích hợp Lark. Ứng dụng là Spring Boot REST API, xác thực bằng
JWT stateless, dữ liệu lưu trên PostgreSQL theo mô hình **mỗi tenant một
database**.

> Tài liệu kiến trúc, dữ liệu, bảo mật và vận hành: [docs/README.md](docs/README.md).

## Công nghệ

| Thành phần | Phiên bản / ghi chú |
| --- | --- |
| Java | 21 (target của Maven build) |
| Spring Boot | 4.1.1 (`spring-boot-starter-parent`) |
| Web | Spring MVC, springdoc OpenAPI 3.1.1 |
| Persistence | Spring Data JPA / Hibernate, PostgreSQL 16 |
| Migration | Flyway, location `classpath:db/migration/tenant` và `.../registry` |
| Bảo mật | Spring Security, JWT (JJWT 0.12.6), method security theo role |
| Tiện ích | Lombok, MapStruct 1.6.3, PDFBox (payslip PDF) |
| Test | JUnit 5, Mockito, Spring Boot Test, Testcontainers PostgreSQL, REST Assured |
| Build | Maven Wrapper (`./mvnw`), Docker multi-stage |

## Chức năng hiện có

- Quản lý nhân viên, hồ sơ tài xế, giấy phép, chứng chỉ, bảo hiểm và tài liệu
  hết hạn. Số định danh của tài xế lưu nguyên văn; API thường chỉ trả 4 ký tự
  cuối, bản đầy đủ (`/sensitive`) chỉ `ADMIN` xem được.
- Quản lý khách hàng, load, chuyến, đội xe, sự cố và nhiên liệu.
- Hóa đơn, thanh toán, callback từ nhà cung cấp thanh toán (có xác thực chữ ký).
- Bảng lương, payslip và xuất PDF.
- Tối ưu hóa tuyến đường và gợi ý điều phối AI (chỉ tư vấn trừ khi bật
  `ai.dispatch.approval-enabled`).
- Tích hợp Lark: OAuth đăng nhập, đồng bộ Bitable (Lark Base) và nhận sự kiện
  webhook. Lark mặc định tắt; Lark Base chỉ cho phép môi trường sandbox.
- Cảnh báo vận hành: lô quá hạn giao, lô quá hạn lấy hàng, sự cố chưa xử lý và
  hóa đơn nháp để lâu. Bot Lark (mặc định tắt) gửi các thông báo này vào Lark.
- Thông báo trong ứng dụng, có phân quyền theo người nhận và trạng thái đã đọc
  riêng cho từng người dùng.
- Nhắc hạn hồ sơ tài xế theo lịch (mốc ngày cấu hình được), chống gửi trùng.

## Yêu cầu môi trường

- JDK 21 (`JAVA_HOME` trỏ tới JDK 21 khi build).
- Docker + Docker Compose (cho PostgreSQL cục bộ và Testcontainers).
- Không cần cài Maven riêng; dùng `./mvnw`.

## Chạy cục bộ bằng Docker Compose

```bash
cp .env.example .env
# Sửa DB_NAME, DB_USERNAME, DB_PASSWORD (và các khóa Lark/AI nếu cần) trong .env
docker compose up --build
```

- API: <http://localhost:8080>
- Liveness: `GET /health` (không truy vấn database)
- Readiness: `GET /api/health` (kiểm tra kết nối database, trả 503 khi lỗi)
- OpenAPI: <http://localhost:8080/swagger-ui.html>, JSON tại `/v3/api-docs`

Compose chạy Flyway mặc định (`SPRING_FLYWAY_ENABLED=true`). Không chạy
`flyway clean` trên database thật. Mọi thay đổi schema phải là migration
phiên bản mới, chỉ tiến về trước.

Lark mặc định **tắt** trong `.env.example`. Nếu bật (`LARK_ENABLED=true`),
ứng dụng yêu cầu `LARK_APP_ID`, `LARK_APP_SECRET` và `LARK_JWT_SECRET` mạnh
(tối thiểu 32 byte UTF-8, không dùng giá trị mặc định). Lark Base còn yêu cầu
`LARK_BASE_ENABLED=true`, app token và table ID.

### Bật bot Lark

Bot gửi thông báo trong ứng dụng sang Lark theo thứ tự: tài khoản đã liên kết,
email nhân viên, rồi nhóm điều phối. Thông báo lương và báo cáo không bao giờ gửi
vào nhóm. Khi bật tenancy, chỉ tenant `LARK_DEFAULT_TENANT_ID` được gửi.

1. Trong [Lark Developer Console](https://open.larksuite.com/app), mở ứng dụng
   đang dùng để đăng nhập và bật tính năng **Bot**.
2. Cấp quyền `im:message:send_as_bot` và `im:chat:readonly`. Đặt phạm vi sử dụng
   gồm những người cần nhận tin, rồi phát hành phiên bản mới.
3. Thêm bot vào nhóm điều phối.
4. Chạy `python3 scripts/lark_bot_check.py` để kiểm tra và lấy mã nhóm (`oc_...`).
   Thêm `--send` để gửi một tin thử vào nhóm.
5. Đặt `LARK_BOT_ENABLED=true`, `LARK_BOT_GROUP_CHAT_ID` và `LARK_BOT_APP_URL`
   (địa chỉ web, dùng cho nút mở), rồi khởi động lại.

Khi mới bật, bot chỉ gửi thông báo tạo trong 24 giờ gần nhất. Kết quả từng tin nằm
ở bảng `lark_notification_deliveries`.

## Chạy test

```bash
# Unit tests + integration tests dùng Testcontainers PostgreSQL
./mvnw -B -ntp clean verify

# Chỉ test script Python (không cần database)
python3 -m unittest discover -s scripts/tests -v

# Tự sửa định dạng, rồi kiểm tra quy tắc code như CI
./mvnw -B -ntp spotless:apply checkstyle:check
```

Một số test PostgreSQL chỉ chạy khi có biến `TASK_DB_URL` trỏ tới database
PostgreSQL dùng một lần (disposable). CI chạy toàn bộ qua script:

```bash
python3 scripts/run_isolated_remediation.py
```

Script này tạo container PostgreSQL 16 tạm, chạy Flyway, toàn bộ Maven verify,
chặn mọi test bị skip do môi trường, kiểm tra baseline PostgreSQL theo từng
domain và xuất manifest. Bốn placeholder `@Disabled("NOT_RUN: …")` có sẵn
(kịch bản concurrency chưa triển khai) được báo cáo riêng trong
`documented_not_run`, không tính là coverage. Không dùng database production.

## Cấu hình

Mỗi cấu hình chỉ có **một** tên biến, dùng chung cho Spring Boot (đọc `.env`
trực tiếp), `docker compose` (container postgres và api), script và Render.
`.env.example` là danh sách đầy đủ; các biến chính:

| Biến | Mục đích |
| --- | --- |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL; compose tự đổi sang `POSTGRES_*` cho image postgres |
| `DB_URL` | JDBC URL, mặc định ghép từ các khóa trên; Render đặt trực tiếp (chấp nhận dạng `postgresql://`) |
| `DB_V2_PASSWORD` | Sandbox DB-V2 (`docker-compose.db-v2.yml`) |
| `AI_LLM_API_KEY` | Khóa LLM của máy chủ (profile `groq-dispatch-test`), dùng khi công ty chưa tự chọn AI |
| `AI_CREDENTIALS_ENCRYPTION_KEY` | Khóa AES Base64 để mã hóa khóa AI công ty nhập ở màn Cài đặt AI (`openssl rand -base64 32`); trống thì dùng `TENANT_REGISTRY_ENCRYPTION_KEY`, trống cả hai thì chưa lưu được khóa |
| `OPT_SINGLE_TENANT_SCOPE` | Tenant cho tối ưu tuyến khi `TENANCY_ENABLED=false` |
| `SPRING_FLYWAY_ENABLED`, `SPRING_FLYWAY_LOCATIONS` | Bật và vị trí migration |
| `LARK_ENABLED`, `LARK_APP_ID`, `LARK_APP_SECRET`, `LARK_JWT_SECRET` | OAuth Lark |
| `LARK_EVENT_VERIFICATION_TOKEN`, `LARK_EVENT_ENCRYPT_KEY` | Xác thực webhook Lark |
| `LARK_BASE_ENABLED`, `LARK_BASE_APP_TOKEN`, `LARK_BASE_*_TABLE_ID` | Đồng bộ Lark Base |
| `LARK_HTTP_CONNECT_TIMEOUT`, `LARK_HTTP_READ_TIMEOUT` | Timeout gọi HTTP Lark |
| `LARK_BOT_ENABLED`, `LARK_BOT_GROUP_CHAT_ID`, `LARK_BOT_APP_URL` | Bot gửi thông báo |
| `ALERTS_ENABLED`, `ALERTS_SCAN_INTERVAL`, `ALERTS_LOOKBACK` | Quét cảnh báo vận hành |
| `DRIVER_PROFILE_EXPIRY_THRESHOLDS` | Các mốc nhắc hạn, mặc định `30,7` |
| `CORS_ALLOWED_ORIGINS` | Danh sách origin được phép, không dùng `*` |

Không commit giá trị thật của khóa/bí mật. Ứng dụng không log token, mật khẩu,
chuỗi kết nối database hay dữ liệu định danh tài xế.

## Bảo mật và vận hành

- Mọi API nghiệp vụ yêu cầu JWT hợp lệ; role được kiểm tra ở cả
  `SecurityConfig` và method security.
- Quyền của nhân viên được kiểm tra lại từ database khi mỗi request có
  `employee_id`; tài khoản bị vô hiệu hóa hoặc đổi role bị từ chối ngay cả khi
  JWT chưa hết hạn.
- OAuth state dùng một lần và được lưu trong database dùng chung giữa các
  instance (registry DB, hoặc database chính ở chế độ một tenant).
- Notification được giới hạn theo người nhận; người dùng không thể đọc thông
  báo của người khác hoặc dùng tham số truy vấn để thay đổi danh tính.
- Healthcheck tách liveness (`/health`) và readiness (`/api/health`).

## CI

Workflow `.github/workflows/backend-remediation.yml` chạy:

1. Unit test Python cho các script kiểm chứng.
2. Định dạng (Spotless) và quy tắc code (Checkstyle); sai là hỏng build. Danh
   sách quy tắc: `docs/06-engineering/02-conventions.md`.
3. Regression PostgreSQL 16 cô lập, không bỏ qua test.
4. Báo cáo đầy đủ của Checkstyle/PMD/SpotBugs (chỉ để xem, không chặn merge,
   được làm sạch thông tin nhạy cảm trước khi upload).
