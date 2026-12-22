# Trạng thái dự án theo source

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Trạng thái dự án theo source |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Kiểm kê tự động từ cây source hiện tại: 79 class @Entity, 285 mapping annotation trích từ class *Controller (có adapter chưa đăng ký), 60 migration .sql (58 tenant + 2 registry), 184 file *Test.java, 22 dependency trực tiếp trong POM. Đây là số file/annotation, không phải số bảng production, số route Spring đăng ký hay số test method. Nguồn: `src/main/java/com/company/logicstic/entity`, `src/main/java/com/company/logicstic/controller`, `src/main/resources/db/migration`, `src/test/java`, `pom.xml`.

| Module | Endpoint mapping | Test class tên khớp | Trạng thái | Bằng chứng |
|---|---:|---:|---|---|
| ACCESSORIAL | 6 | 1 | [Partial] | `src/main/java/com/company/logicstic/controller/AccessorialChargeController.java :: AccessorialChargeController` |
| AI | 17 | 14 | [Partial] | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchController.java :: AiDispatchController` |
| CORE | 5 | 1 | [Partial] | `src/main/java/com/company/logicstic/controller/system/HealthController.java :: HealthController` |
| COST | 7 | 7 | [Partial] | `src/main/java/com/company/logicstic/controller/cost/ShipmentCostController.java :: ShipmentCostController` |
| CUSTOMER | 5 | 1 | [Partial] | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController` |
| DOCUMENT | 3 | 1 | [Partial] | `src/main/java/com/company/logicstic/controller/system/DocumentController.java :: DocumentController` |
| DRIVER | 81 | 23 | [Partial] | `src/main/java/com/company/logicstic/controller/payroll/DriverPayPolicyController.java :: DriverPayPolicyController` |
| EMPLOYEE | 5 | 3 | [Partial] | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController` |
| EXPENSE | 3 | 1 | [Partial] | `src/main/java/com/company/logicstic/controller/cost/ExpenseApprovalController.java :: ExpenseApprovalController` |
| FLEET | 9 | 2 | [Partial] | `src/main/java/com/company/logicstic/controller/fleet/FleetHistoryController.java :: FleetHistoryController` |
| INSPECTION | 5 | 0 | [Partial] | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController` |
| INVOICE | 16 | 2 | [Partial] | `src/main/java/com/company/logicstic/controller/billing/InvoiceController.java :: InvoiceController` |
| LARK | 13 | 21 | [Partial] | `src/main/java/com/company/logicstic/integration/lark/auth/LarkAuthController.java :: LarkAuthController` |
| LOAD | 9 | 9 | [Partial] | `src/main/java/com/company/logicstic/controller/load/LoadController.java :: LoadController` |
| NOTIFICATION | 3 | 0 | [Partial] | `src/main/java/com/company/logicstic/controller/system/NotificationController.java :: NotificationController` |
| OPTIMIZATION | 8 | 9 | [Partial] | `src/main/java/com/company/logicstic/controller/optimization/OptimizationPolicyController.java :: OptimizationPolicyController` |
| PAYMENT | 6 | 5 | [Partial] | `src/main/java/com/company/logicstic/controller/billing/PaymentController.java :: PaymentController` |
| PAYROLL | 18 | 10 | [Partial] | `src/main/java/com/company/logicstic/controller/payroll/PayPeriodController.java :: PayPeriodController` |
| PAYSLIP | 3 | 2 | [Partial] | `src/main/java/com/company/logicstic/controller/payroll/PayslipController.java :: PayslipController` |
| PROFITABILITY | 3 | 3 | [Partial] | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController` |
| RATING | 11 | 8 | [Partial] | `src/main/java/com/company/logicstic/controller/rating/RatingController.java :: RatingController` |
| REPORT | 8 | 4 | [Partial] | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController` |
| ROLE | 5 | 0 | [Partial] | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController` |
| SETTLEMENT | 12 | 2 | [Partial] | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController` |
| TENANT | 1 | 7 | [Partial] | `src/main/java/com/company/logicstic/controller/payroll/PayrollConfigurationController.java :: PayrollConfigurationController` |
| TERMINAL | 5 | 1 | [Partial] | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController` |
| TRIP | 13 | 4 | [Partial] | `src/main/java/com/company/logicstic/controller/trip/TripExecutionController.java :: TripExecutionController` |
| TRUCK | 5 | 1 | [Partial] | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController` |

Không truy cập được: không có file nguồn nào báo lỗi đọc trong vòng kiểm kê. [Unverified] Không truy cập DB production hoặc trạng thái deploy; số test class không chứng minh suite đã pass trong lượt này.

## Kiểm chứng Q-02 Release 1 trong lượt này

| Kiểm tra | Kết quả quan sát |
|---|---|
| `./mvnw compile` trước migration | PASS |
| `./mvnw -Dtest=LogicsticApplicationTests,NoDbProfileTest test` | PASS, 4 test, 0 skip; route Accessorial đăng ký đúng một lần trong context đầy đủ, bị loại ở `nodb` |
| `./mvnw -Dtest=RemediationContextPostgresTest test` | PASS, 2 test; PostgreSQL disposable: DB trống và bản nâng từ V35/V36/V37 lên V58, cột `payments.tenant_id` nullable và lịch sử giữ nguyên |
| `./mvnw test` ngoài sandbox | PASS, 1212 báo cáo, 0 failure/error, 224 skip; không phải zero-skip regression |
| `scripts/run_isolated_remediation.py` ngoài sandbox | FAIL: `clean verify` trên PostgreSQL disposable báo 1 failure, 2 error, 4 skip; một error do `TripStopRelationshipPostgresTest` giả định V54 là version cuối. Test đó đã được sửa để target V54; hai lỗi khác cần Q-15/Q-16. Chưa chạy lại toàn regression sau sửa này. |
| Ba suite PostgreSQL liên quan chạy lại trên DB disposable | PASS, 16 test, 0 skip: `PaymentCommandPostgresTest` 11, `RemediationContextPostgresTest` 2, `TripStopRelationshipPostgresTest` 3. Chứng minh Payment mới ghi NULL ở cột legacy, V58 migrate và test V54 vẫn chạy. |
| Compose config với biến DB placeholder; link/ID docs | PASS; 0 link gãy, 0 ID định nghĩa trùng, 0 tham chiếu ID mồ côi trong bộ BR/UC/API/SEC/DEBT/RISK/Q |
| GitNexus `detect-changes --scope all` | CLI ngoài sandbox báo 417 file, 547 symbol, 91 flow, risk **critical** trên toàn worktree đang có nhiều thay đổi khác; MCP trước đó báo 0 symbol/103 file nên không coi là all-clear. Không commit. |

Không có thao tác trên DB production. Regression log: `/tmp/logisticsx-regression-0mqg524e/maven.log`; test tập trung: `/tmp/payment-release1-focus.log`. [Unverified] Trạng thái V58 trên tất cả tenant triển khai và binary ngoài repo theo [Q-13](../01-business/10-open-questions.md).
