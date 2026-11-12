# Dự án & Tài liệu (LogisticsX TMS Backend)

## Tổng quan dự án
- Hệ thống quản lý vận tải multi-tenant, database-per-tenant. Package gốc: `com.company.logicstic`.
- Stack: Java 21, Spring Boot 4.1.0, JPA/Hibernate, PostgreSQL, Flyway, Spring Security OAuth2
  Resource Server + JWT, MapStruct, PDFBox, springdoc, tích hợp Lark/Feishu, Docker, Maven Wrapper.
- Multi-tenancy: `TenantJwtClaimFilter` → `TenantContext` → `TenantRoutingDataSource`.
- Module: Customer, Employee/Role, Truck/Inspection, Load(+Timeline), Trip+TripExecution,
  Invoice/Payment, Document, Message/Notification, Calculation/Metrics, Cost ledger,
  Accessorial/Detention, Profitability, Driver pay/Settlement, Payroll/Payslip/Tax, Lark.
  (Xác nhận lại theo code; nếu khác thì code đúng.)

## Bối cảnh docs
Thư mục `docs/` cũ đã bị xóa hoàn toàn. Hiện không có tài liệu nào đáng tin. Khi viết docs:
- Code hiện tại (src/main, src/test, migrations, pom.xml, application*.yml, Dockerfile,
  docker-compose.yml, .github/workflows) là nguồn sự thật DUY NHẤT.
- Git history chỉ dùng để lấy commit HEAD, ngày tháng, lịch sử phát triển. KHÔNG khôi phục hay
  trích nội dung tài liệu cũ làm sự thật.
- Không sửa/xóa `AGENTS.md`, `CLAUDE.md`, `.ai-workflow/`, `.claude/`.

## Vai trò khi viết docs
Làm đồng thời Senior BA + Senior Java/Spring Boot architect + technical writer. Độc giả: dev mới,
BA/PO, QA, security reviewer, người vận hành.

## Nguyên tắc bắt buộc
1. Chỉ viết điều xác minh được từ code/migration/test. Mỗi khẳng định kèm bằng chứng
   (đường dẫn file + class/method). Thiếu bằng chứng thì gắn `[Unverified]`. Không bịa, không đoán.
2. Quy tắc nghiệp vụ được SUY RA từ code. Nếu ý định kinh doanh không rõ (hardcode lạ, logic mâu
   thuẫn, nhánh dở dang, TODO) thì KHÔNG tự giải thích; ghi vào `docs/01-business/10-open-questions.md`
   thành câu hỏi `Q-nn` kèm bằng chứng.
3. Mỗi thông tin nằm đúng MỘT nơi; nơi khác chỉ link tương đối. `docs/README.md` chỉ là mục lục.
4. Tách as-is (đang làm gì) khỏi to-be (đề xuất). Nhãn trạng thái bắt buộc:
   `[Implemented]`, `[Partial]`, `[Planned]`, `[Unverified]`.
5. Số liệu (số endpoint, entity, migration, test, symbol) phải đếm từ code hoặc index GitNexus,
   không ước chừng.
6. Tiền và tỷ lệ phải là `BigDecimal`. Ghi nhận mọi chỗ dùng `double`/`float`.
7. Lỗi bảo mật kèm CWE ID và mức Critical/High/Medium/Low, có bằng chứng file:dòng và cách sửa.
8. Tiếng Việt, giữ nguyên thuật ngữ kỹ thuật tiếng Anh. Sơ đồ dùng Mermaid. Bảng và gạch đầu dòng
   cho nội dung tra cứu; văn xuôi cho phần giải thích.
9. Sắp xếp theo thứ tự phụ thuộc: khái niệm nền trước, thứ dựa vào nó sau.

## Quy ước ID (ổn định, đánh số liên tục, không tái sử dụng)
`BR-<MODULE>-nn` quy tắc nghiệp vụ · `UC-<MODULE>-nn` use case · `API-<MODULE>-nn` endpoint ·
`NFR-nn` phi chức năng · `SEC-nn` lỗi bảo mật · `DEBT-nn` nợ kỹ thuật · `RISK-nn` rủi ro ·
`Q-nn` câu hỏi mở.

## Header bắt buộc ở đầu mỗi file docs
Mục đích · Độc giả · Owner (để trống) · Trạng thái · Kiểm tra theo commit: `<hash HEAD>` · Ngày.

## Cấu trúc docs/ cần có
- `README.md`: mục lục, "đọc gì theo vai trò", quy ước ID/nhãn, bảng owner/trạng thái.
- `01-business/`: 01-domain-overview, 02-glossary, 03-process-flows, 04-business-rules,
  05-state-machines, 06-use-cases/<module>.md, 07-permissions-matrix, 08-reports-and-metrics,
  09-business-gaps, 10-open-questions.
- `02-architecture/`: 01-system-context (C4 mức 1–2), 02-module-map, 03-multi-tenancy,
  04-cross-cutting, 05-integration-lark, 06-tech-stack, `adr/` (ADR "ghi nhận ngược" các quyết
  định đang ngầm tồn tại trong code; lý do ban đầu không suy ra được thì ghi `[Unverified]`).
- `03-data/`: 01-erd (Mermaid theo cụm), 02-data-dictionary, 03-migrations.
- `04-api/`: 01-conventions, 02-api-catalog, 03-contracts/<module>.md (từ DTO + controller thật).
- `05-security/`: 01-security-architecture, 02-threat-model (STRIDE), 03-findings,
  04-secure-coding-rules.
- `06-engineering/`: 01-getting-started, 02-conventions, 03-how-to, 04-testing-strategy,
  05-ci-cd, 06-definition-of-done.
- `07-operations/`: 01-configuration-reference, 02-deployment, 03-runbook, 04-observability.
- `08-status/`: 01-project-status, 02-tech-debt-register, 03-risk-register, 04-roadmap.
- `09-traceability.md`: ma trận UC → BR → API → class thực thi → test; đánh dấu ô trống.

## Nội dung tối thiểu từng nhóm
- **Business rules**: quy tắc, công thức, làm tròn, điều kiện chuyển trạng thái, ngoại lệ;
  mỗi dòng có class/method thực thi và nhãn trạng thái.
- **State machines**: Load, Trip, TripStop, Invoice, Expense, Accessorial, Settlement, PayrollRun;
  `stateDiagram` Mermaid kèm "ai được chuyển" (capability).
- **Use cases**: actor, tiền/hậu điều kiện, luồng chính/ngoại lệ, tiêu chí nghiệm thu Given/When/Then.
- **Security findings** phải phủ: JWT, Lark OAuth (state/CSRF, redirect URI), IDOR/BOLA, đường
  bỏ qua `TenantContext`, secret trong code/log, injection, upload Document, CORS, lộ stack trace,
  race condition tài chính (duyệt chi phí, lock settlement, chạy payroll), double payment,
  CVE/dependency, Docker (root, base image), CI secrets, Swagger ở production.
- **Multi-tenancy**: luồng JWT → tenant → DataSource; vòng đời tenant (provisioning → migration →
  pool → mã hóa credential); rủi ro rò ThreadLocal, thiếu tenant claim, số pool, migration lỗi
  giữa chừng, quản lý khóa cipher.

## Quy trình làm việc
1. Chạy `git rev-parse HEAD` lấy hash cho header. Làm mới index GitNexus (skill `gitnexus-cli`,
   thêm `--pdg` nếu cần taint analysis).
2. Khám phá cấu trúc bằng `gitnexus-exploring` (clusters, processes, `query`, `context`);
   không suy đoán từ tên file. Taint findings dùng `explain`. Trước khi kết luận dead code,
   dùng `impact`; `risk: UNKNOWN` nghĩa là chưa xác định, không phải an toàn.
3. Viết theo thứ tự phụ thuộc: 03-data → 02-architecture → 01-business → 04-api → 05-security →
   06-engineering → 07-operations → 08-status → 09-traceability → README.
   (Dữ liệu và kiến trúc là nền cho nghiệp vụ và API.)
4. Một lần chạy phải ghi ra FILE thật, không chỉ in ra chat. Khi cần nén độ dài thì nén bằng
   bảng, KHÔNG bỏ file nào trong cấu trúc. Không dừng để hỏi; điều chưa rõ thì ghi `Q-nn`.
5. Nếu không truy cập được file/thư mục nào, ghi vào `docs/08-status/01-project-status.md` rồi làm tiếp.
6. Cuối cùng rà toàn bộ link tương đối và ID: không link gãy, không ID trùng, không ID mồ côi.

## Tuyệt đối không làm
- Không bịa tên class/endpoint/bảng; không sao chép tài liệu cũ từ git history làm sự thật.
- Không nhân bản nội dung giữa các file; không để ID trùng hoặc đánh số lại ID đã dùng.
- Không sửa code nghiệp vụ trong lúc viết docs. Phát hiện lỗi thì ghi vào findings/debt.
- Không đưa secret, giá trị `.env` thật hay dữ liệu cá nhân vào docs; chỉ ghi tên biến và ý nghĩa.

## Definition of Done cho bộ docs
- Đủ mọi file trong cấu trúc; mọi file có header và hash commit.
- Mọi BR/UC/API đều có bằng chứng code; ma trận truy vết không có tham chiếu gãy.
- Mọi điều mơ hồ nằm trong `10-open-questions.md`, không bị diễn giải bừa.
- Phản hồi cuối chỉ gồm: số file đã tạo, số BR/UC/API/SEC/DEBT/Q đã đánh ID, 3 điểm nghiệp vụ
  mơ hồ nhất, 3 việc nên làm đầu tiên.

## Cập nhật docs khi code đổi (living docs)
Mỗi PR thay đổi hành vi phải cập nhật tài liệu tương ứng: quy tắc (BR), endpoint (API), migration
(03-migrations + data dictionary), quyền (permissions matrix), cấu hình (configuration reference),
và hash commit trong header. Chưa cập nhật docs thì chưa coi là xong (xem 06-definition-of-done).