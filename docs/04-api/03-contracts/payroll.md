# Hợp đồng API PAYROLL

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API PAYROLL |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-PAYROLL-01 GET /api/pay-periods | — | ResponseEntity<ApiResponse<List<PayPeriod>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayPeriodController.java :: PayPeriodController.list` |
| API-PAYROLL-02 POST /api/pay-periods | Request | ResponseEntity<ApiResponse<PayPeriod>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayPeriodController.java :: PayPeriodController.create` |
| API-PAYROLL-03 POST /api/payroll/configuration/employees/{id}/profiles | Profile | ProfileView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollConfigurationController.java :: PayrollConfigurationController.profile` |
| API-PAYROLL-04 POST /api/payroll/configuration/policy-versions | Policy | PayrollPolicy | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollConfigurationController.java :: PayrollConfigurationController.policy` |
| API-PAYROLL-05 POST /api/payroll/items/{id}/no-payment-required | NoPaymentRequiredRequest | PayrollRunView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollPaymentController.java :: PayrollPaymentController.markNoPaymentRequired` |
| API-PAYROLL-06 GET /api/payroll/items/{id}/payments | — | ResponseEntity<List<PayrollPaymentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollPaymentController.java :: PayrollPaymentController.list` |
| API-PAYROLL-07 POST /api/payroll/items/{id}/payments | SchedulePayrollPaymentRequest | PayrollPaymentView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollPaymentController.java :: PayrollPaymentController.schedule` |
| API-PAYROLL-08 POST /api/payroll/payments/{id}/dispatch | — | PayrollPaymentView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollPaymentController.java :: PayrollPaymentController.dispatch` |
| API-PAYROLL-09 POST /api/payroll/payments/{id}/reconcile-bank | ManualPayrollBankReconciliationRequest | PayrollPaymentEventView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollPaymentController.java :: PayrollPaymentController.reconcileBank` |
| API-PAYROLL-10 POST /api/payroll/provider-callbacks/{provider} | String | PayrollPaymentEventView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollCallbackController.java :: PayrollCallbackController.receive` |
| API-PAYROLL-11 GET /api/payroll/reconciliation-cases | — | org.springframework.data.domain.Page<PayrollReconciliationCaseView> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollPaymentController.java :: PayrollPaymentController.openReconciliationCases` |
| API-PAYROLL-12 POST /api/payroll/runs/calculate | CalculatePayrollRequest | PayrollRunView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollRunController.java :: PayrollRunController.calculate` |
| API-PAYROLL-13 GET /api/payroll/runs/{id} | — | PayrollRunView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollRunController.java :: PayrollRunController.get` |
| API-PAYROLL-14 POST /api/payroll/runs/{id}/approve | — | PayrollRunView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollRunController.java :: PayrollRunController.approve` |
| API-PAYROLL-15 POST /api/payroll/runs/{id}/lock | — | PayrollRunView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollRunController.java :: PayrollRunController.lock` |
| API-PAYROLL-16 POST /api/payroll/runs/{id}/payslips | — | List<PayslipView> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayslipController.java :: PayslipController.issue` |
| API-PAYROLL-17 POST /api/payroll/runs/{id}/recalculate | — | PayrollRunView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollRunController.java :: PayrollRunController.recalculate` |
| API-PAYROLL-18 POST /api/payroll/runs/{id}/submit-review | — | PayrollRunView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollRunController.java :: PayrollRunController.review` |

## Request fields từ DTO

### CalculatePayrollRequest

`src/main/java/com/company/logicstic/dto/payroll/CalculatePayrollRequest.java :: CalculatePayrollRequest`

```java
@NotBlank @Size(max=120) String idempotencyKey,@NotNull UUID payPeriodId,
@NotBlank String currency,@NotNull LocalDate effectiveDate,@NotEmpty List<@NotNull UUID> settlementIds,
Map<UUID,PayrollJurisdiction> jurisdictionOverrides,Map<UUID,Map<String,String>> taxInputs,
List<@NotNull(message="Supplement entry must not be null") @Valid Supplement> supplements
```

### ManualPayrollBankReconciliationRequest

`src/main/java/com/company/logicstic/dto/payroll/ManualPayrollBankReconciliationRequest.java :: ManualPayrollBankReconciliationRequest`

```java
@NotBlank @Size(max = 120) String idempotencyKey,
@NotNull UUID caseEventId,
@NotBlank @Size(max = 100) String bankSource,
@NotBlank @Size(max = 200) String transactionReference,
@NotNull @DecimalMin(value = "0.0000") @Digits(integer = 15, fraction = 4) BigDecimal amount,
@NotBlank @Pattern(regexp = "[A-Za-z]{3}") String currency,
@NotBlank @Pattern(regexp = "SUCCEEDED|FAILED") String outcome,
@NotBlank @Size(max = 200) String counterpartyReference,
@NotBlank @Size(max = 500) String evidenceReference,
@NotBlank @Size(max = 500) String reason,
@NotNull OffsetDateTime occurredAt
```

### NoPaymentRequiredRequest

`src/main/java/com/company/logicstic/dto/payroll/NoPaymentRequiredRequest.java :: NoPaymentRequiredRequest`

```java
@NotBlank @Size(max = 40) String reasonCode,
@NotBlank @Size(max = 1000) String reason
```

### Policy

`src/main/java/com/company/logicstic/dto/payroll/PayrollConfigurationRequests.java :: Policy`

```java
@NotBlank @Size(max=80) String policyCode,@NotNull PayrollJurisdiction jurisdiction,
@NotNull WorkerClassification workerClassification,@NotNull LocalDate effectiveFrom,LocalDate effectiveTo,
boolean active,@NotBlank String currency,@NotBlank @Size(max=100) String calculatorKey,
@NotBlank @Size(max=1000) String authoritativeSource,@NotBlank String configurationJson
```

### Profile

`src/main/java/com/company/logicstic/dto/payroll/PayrollConfigurationRequests.java :: Profile`

```java
PayrollJurisdiction jurisdiction,@NotNull WorkerClassification workerClassification,
@NotNull LocalDate effectiveFrom,LocalDate effectiveTo,boolean active
```

### Request

`src/main/java/com/company/logicstic/controller/payroll/PayPeriodController.java :: Request`

```java
@NotBlank @Size(max=50) String periodCode, @NotNull LocalDate startDate,
@NotNull LocalDate endDate, LocalDate paymentDate
```

### SchedulePayrollPaymentRequest

`src/main/java/com/company/logicstic/dto/payroll/SchedulePayrollPaymentRequest.java :: SchedulePayrollPaymentRequest`

```java
@NotBlank @Size(max=120) String idempotencyKey,@NotBlank String paymentMethod,
@Size(max=100) String providerKey,@Size(max=200) String destinationReference
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
