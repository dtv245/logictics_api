# Ma trận kiểm thử

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Ma trận kiểm thử |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Đếm từ tên file *Test.java: 184 test class; Testcontainers PostgreSQL và H2 đều khai báo trong `pom.xml`. CI chạy Python suite và isolated PostgreSQL: `.github/workflows/backend-remediation.yml`.

| Module | Test class theo tên | Kiểu thấy từ tên | Khoảng trống cần xác minh |
|---|---:|---|---|
| ACCESSORIAL | 1 | unit/WebMvc/contract | Coverage thực tế [Unverified] |
| AI | 14 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| CORE | 1 | PostgreSQL integration | Coverage thực tế [Unverified] |
| COST | 7 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| CUSTOMER | 1 | PostgreSQL integration | Coverage thực tế [Unverified] |
| DOCUMENT | 1 | unit/WebMvc/contract | Coverage thực tế [Unverified] |
| DRIVER | 23 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| EMPLOYEE | 3 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| EXPENSE | 1 | unit/WebMvc/contract | Coverage thực tế [Unverified] |
| FLEET | 2 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| INSPECTION | 0 | — | Không có tên test khớp module |
| INVOICE | 2 | unit/WebMvc/contract | Coverage thực tế [Unverified] |
| LARK | 21 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| LOAD | 9 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| NOTIFICATION | 0 | — | Không có tên test khớp module |
| OPTIMIZATION | 9 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| PAYMENT | 5 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| PAYROLL | 10 | unit/WebMvc/contract | Coverage thực tế [Unverified] |
| PAYSLIP | 2 | unit/WebMvc/contract | Coverage thực tế [Unverified] |
| PROFITABILITY | 3 | unit/WebMvc/contract | Coverage thực tế [Unverified] |
| RATING | 8 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| REPORT | 4 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| ROLE | 0 | — | Không có tên test khớp module |
| SETTLEMENT | 2 | unit/WebMvc/contract | Coverage thực tế [Unverified] |
| TENANT | 7 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| TERMINAL | 1 | unit/WebMvc/contract | Coverage thực tế [Unverified] |
| TRIP | 4 | PostgreSQL integration, unit/WebMvc/contract | Coverage thực tế [Unverified] |
| TRUCK | 1 | unit/WebMvc/contract | Coverage thực tế [Unverified] |

H2 không chứng minh hành vi constraint, lock, JSONB hay migration PostgreSQL. Dùng PostgreSQL disposable cho test tài chính/tenant; xem `src/test/java/com/company/logicstic/integration/PaymentCommandPostgresTest.java`.
