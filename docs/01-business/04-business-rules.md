# Danh mục quy tắc nghiệp vụ

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Danh mục quy tắc nghiệp vụ |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Implemented] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

| ID | Quy tắc as-is | Bằng chứng | Trạng thái |
|---|---|---|---|
| BR-ACCESSORIAL-01 | Accessorial phải thuộc đúng load/trip/stop và amount không âm; chỉ pending được approve | `src/main/java/com/company/logicstic/service/cost/AccessorialService.java :: createAccessorial/approveAccessorial` | [Implemented] |
| BR-CALC-01 | Scale tiền: VND/JPY/KRW=0, BHD/KWD/OMR=3, còn lại=2 (MoneyRoundingPolicy); đơn giá phụ phí nhiên liệu=6 (RatingV1Rounding); dặm trong báo cáo tháng=3 (MonthlyMileageService); đều HALF_UP | `src/main/java/com/company/logicstic/common/MoneyRoundingPolicy.java :: getScaleForCurrency/roundMoney` | [Implemented] |
| BR-CALC-02 | Rounding invoice/report/allocation đọc từ cấu hình | `src/main/java/com/company/logicstic/common/FinancialRoundingPolicy.java :: mode` | [Implemented] |
| BR-COST-01 | Cost DRAFT → VERIFIED → APPROVED; void cần lý do tối đa 500 ký tự | `src/main/java/com/company/logicstic/service/cost/ShipmentCostEngine.java :: verifyCost/approveCost/voidCost` | [Implemented] |
| BR-CUSTOMER-01 | Không xóa customer có business history | `src/main/java/com/company/logicstic/service/customer/CustomerService.java :: delete` | [Implemented] |
| BR-DRIVER-01 | Driver là hồ sơ do office quản lý; không đăng nhập và không có API self-service. | Q-17 [private] | [Partial – trái Q1] |
| BR-DRIVER-02 | Điểm hiển thị 60% giao đúng giờ + 25% lấy hàng đúng giờ + 15% sự cố do tài xế; hạng A/B/C theo ngưỡng cấu hình; trễ do khách đổi lịch hoặc bất khả kháng không bị trừ; thiếu thành phần thì hiển thị “Chưa đủ dữ liệu”, không chia lại trọng số; không dùng cho điều phối/lương. Đề xuất thêm, chưa có trong v2.2: BigDecimal scale 2 HALF_UP; A ≥ 85, B ≥ 70 và < 85, C < 70; 30 ngày cuốn chiếu và ít nhất 5 stop hoàn thành; loại trừ detention. | BR-RPT-05, Q-NV-16 của [đặc tả v2.2](../NGHIEP_VU_DU_AN_v2.2.md); đối chiếu [báo cáo](08-reports-and-metrics.md) | [Planned] — đã chốt 16/12/2026, chưa triển khai |
| BR-DRIVER-03 | Code hiện tại: OTD 40%, miles 30%, revenue 30%, trừ 2 điểm/exception; điểm chặn 0..100, HALF_UP 1 chữ số. Doanh thu chỉ gồm invoice có `countsAsRevenue`, đúng loại tiền báo cáo. Driver chưa giao đơn nào không có OTD và không có điểm. | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: score/revenueByTruck`; `src/main/java/com/company/logicstic/dto/report/DriverRankingWeights.java` | [Implemented] — sẽ thay bằng BR-DRIVER-02 |
| BR-EMPLOYEE-01 | Chỉ administrator được đổi employee roles; role DRIVER không assignable | `src/main/java/com/company/logicstic/service/employee/EmployeeService.java :: applyFields` | [Implemented] |
| BR-EXPENSE-01 | Expense PENDING/SUBMITTED/PENDING_APPROVAL mới được approve/reject; reject cần lý do | `src/main/java/com/company/logicstic/service/cost/ExpenseApprovalService.java :: approve/reject` | [Implemented] |
| BR-INVOICE-01 | Chỉ ISSUED/SENT/PARTIALLY_PAID/PAID được InvoiceStatus.countsAsRevenue | `src/main/java/com/company/logicstic/common/enums/InvoiceStatus.java :: countsAsRevenue` | [Implemented] |
| BR-LOAD-01 | Không sửa load ở DELIVERED/CANCELLED/COMPLETED | `src/main/java/com/company/logicstic/service/load/LoadService.java :: update` | [Implemented] |
| BR-LOAD-02 | Load không được gán truck trực tiếp: gắn vào Trip thì nhận truck của Trip và chuyển ASSIGNED, gỡ ra (hoặc Trip bị hủy) thì bỏ truck và về DRAFT | `src/main/java/com/company/logicstic/service/trip/TripLoads.java`; `src/main/java/com/company/logicstic/service/load/LoadService.java :: requireTruckOfTrip` | [Implemented] |
| BR-LOAD-03 | Một load thuộc tối đa 1 Trip đang mở; một Trip chở nhiều load, miễn là khối lượng lớn nhất trên xe cùng lúc không vượt tải trọng | `src/main/java/com/company/logicstic/service/trip/TripLoads.java`; `src/main/java/com/company/logicstic/service/trip/TripTruckRules.java` | [Implemented] |
| BR-PAYMENT-01 | Payment mới chỉ gắn invoice ISSUED/SENT/PARTIALLY_PAID, không phải credit | `src/main/java/com/company/logicstic/service/billing/PaymentService.java :: create` | [Implemented] |
| BR-PAYMENT-02 | Idempotency key trùng và input khác trả conflict | `src/main/java/com/company/logicstic/service/billing/PaymentService.java :: create` | [Implemented] |
| BR-PAYMENT-03 | Payment tạo mới không vượt số dư invoice; currency phải khớp | `src/main/java/com/company/logicstic/service/billing/PaymentService.java :: create` | [Implemented] |
| BR-PAYMENT-04 | Chỉ metadata payment PENDING được sửa; chỉ PENDING được cancel với lý do | `src/main/java/com/company/logicstic/service/billing/PaymentService.java :: update/cancel` | [Implemented] |
| BR-PAYROLL-01 | Khi payroll run LOCKED thì phát payslip | `src/main/java/com/company/logicstic/service/payroll/PayrollWorkflowService.java :: transition` | [Implemented] |
| BR-PAYROLL-02 | Payroll chỉ tính cho pay period OPEN; settlement phải LOCKED cùng kỳ | `src/main/java/com/company/logicstic/service/payroll/PayrollCalculationService.java :: calculate` | [Implemented] |
| BR-PAYROLL-03 | Payroll CALCULATED → IN_REVIEW → APPROVED → LOCKED; hoàn thành chỉ từ LOCKED | `src/main/java/com/company/logicstic/service/payroll/PayrollWorkflow.java :: requireTransition` | [Implemented] |
| BR-PROFITABILITY-01 | Không tổng hợp kết quả từ các classification policy khác nhau | `src/main/java/com/company/logicstic/service/profitability/ProfitabilityCalculator.java :: aggregate` | [Implemented] |
| BR-RATING-01 | Tạo version mới không cho đổi customer của contract; stale version trả conflict | `src/main/java/com/company/logicstic/service/rating/RatePolicyService.java :: newContractVersion` | [Implemented] |
| BR-SETTLEMENT-01 | Settlement CALCULATED → IN_REVIEW → APPROVED → LOCKED; VALIDATION_REQUIRED có thể trở lại CALCULATED | `src/main/java/com/company/logicstic/service/payroll/DriverPayEngine.java :: transition` | [Implemented] |
| BR-SETTLEMENT-02 | Driver pay tính theo PER_MILE/PER_LOAD/PERCENT_REVENUE/FLAT_RATE/HOURLY/DAILY | `src/main/java/com/company/logicstic/service/payroll/DriverPayLineCalculator.java :: calculate` | [Implemented] |
| BR-TRIP-01 | Không gán driver cho trip COMPLETED/CANCELLED | `src/main/java/com/company/logicstic/service/trip/TripExecutionService.java :: assignDriver` | [Implemented] |
| BR-TRIP-02 | TripStop chỉ đi PENDING/EN_ROUTE → ARRIVED → SERVICE_STARTED → SERVICE_COMPLETED → DEPARTED | `src/main/java/com/company/logicstic/service/trip/TripExecutionService.java :: arriveStop/startStopService/completeStopService/departStop` | [Implemented] |

Các hằng số và nhánh có ý định kinh doanh chưa rõ được chuyển thành [câu hỏi](10-open-questions.md).
