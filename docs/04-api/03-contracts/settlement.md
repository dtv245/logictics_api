# Hợp đồng API SETTLEMENT

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API SETTLEMENT |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-SETTLEMENT-01 GET /api/driver-settlements | — | ResponseEntity<ApiResponse<List<DriverSettlementView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.list` |
| API-SETTLEMENT-02 POST /api/driver-settlements/calculate | CalculateSettlementRequest | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.calculate` |
| API-SETTLEMENT-03 GET /api/driver-settlements/{id} | — | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.get` |
| API-SETTLEMENT-04 POST /api/driver-settlements/{id}/adjustments | SettlementAdjustmentRequest | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.adjustment` |
| API-SETTLEMENT-05 POST /api/driver-settlements/{id}/approve | — | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.approve` |
| API-SETTLEMENT-06 POST /api/driver-settlements/{id}/billing-adjustments | com.company.logicstic.service.payroll.SettlementRevenueService.Adjustment | ResponseEntity<ApiResponse<com.company.logicstic.service.payroll.SettlementRevenueService.Impact>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.billingAdjustment` |
| API-SETTLEMENT-07 POST /api/driver-settlements/{id}/lock | — | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.lock` |
| API-SETTLEMENT-08 POST /api/driver-settlements/{id}/recalculate-revenue | com.company.logicstic.service.payroll.SettlementRevenueService.Recalculate | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.recalculateRevenue` |
| API-SETTLEMENT-09 POST /api/driver-settlements/{id}/require-validation | ValidationRequest | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.requireValidation` |
| API-SETTLEMENT-10 POST /api/driver-settlements/{id}/resolve-validation | — | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.resolveValidation` |
| API-SETTLEMENT-11 POST /api/driver-settlements/{id}/reversal | SettlementReversalRequest | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.reversal` |
| API-SETTLEMENT-12 POST /api/driver-settlements/{id}/submit-review | — | ResponseEntity<ApiResponse<DriverSettlementView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: DriverSettlementController.submitForReview` |

## Request fields từ DTO

### Adjustment

`src/main/java/com/company/logicstic/service/payroll/SettlementRevenueService.java :: Adjustment`

```java
@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=120) String idempotencyKey,@jakarta.validation.constraints.NotNull UUID affectedDocumentId,@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=80) String reasonCode,@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=300) String reason
```

### CalculateSettlementRequest

`src/main/java/com/company/logicstic/dto/payroll/CalculateSettlementRequest.java :: CalculateSettlementRequest`

```java
@NotNull UUID driverId, @NotNull UUID payPeriodId
```

### Recalculate

`src/main/java/com/company/logicstic/service/payroll/SettlementRevenueService.java :: Recalculate`

```java
@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=120) String idempotencyKey,@jakarta.validation.constraints.NotNull UUID expectedSnapshotId,@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=80) String reasonCode,@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=300) String reason
```

### SettlementAdjustmentRequest

`src/main/java/com/company/logicstic/dto/payroll/SettlementAdjustmentRequest.java :: SettlementAdjustmentRequest`

```java
@NotBlank @Size(max = 120) String idempotencyKey,
@NotBlank @Size(max = 300) String reason,
@NotEmpty(message = "At least one adjustment line is required")
List<@NotNull(message = "Adjustment line must not be null") @Valid Line> lines
```

### SettlementReversalRequest

`src/main/java/com/company/logicstic/dto/payroll/SettlementReversalRequest.java :: SettlementReversalRequest`

```java
@NotBlank @Size(max = 300) String reason
```

### ValidationRequest

`src/main/java/com/company/logicstic/controller/payroll/DriverSettlementController.java :: ValidationRequest`

```java
@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=1000) String reason
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
