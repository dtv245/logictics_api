# Hợp đồng API INVOICE

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API INVOICE |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-INVOICE-01 GET /api/invoices | — | ResponseEntity<ApiResponse<PagedResponse<InvoiceView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/InvoiceController.java :: InvoiceController.search` |
| API-INVOICE-02 POST /api/invoices | CreateInvoiceRequest | ResponseEntity<ApiResponse<InvoiceView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/InvoiceController.java :: InvoiceController.create` |
| API-INVOICE-03 POST /api/invoices/billing/primary | GenerateInvoiceRequest | ResponseEntity<ApiResponse<BillingInvoice>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/BillingController.java :: BillingController.primary` |
| API-INVOICE-04 GET /api/invoices/billing/{id} | — | ResponseEntity<ApiResponse<BillingInvoice>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/BillingController.java :: BillingController.get` |
| API-INVOICE-05 POST /api/invoices/billing/{id}/credit | BillingCorrectionRequests.Credit | ResponseEntity<ApiResponse<BillingInvoice>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/BillingController.java :: BillingController.credit` |
| API-INVOICE-06 POST /api/invoices/billing/{id}/issue | Issue | ResponseEntity<ApiResponse<BillingInvoice>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/BillingController.java :: BillingController.issue` |
| API-INVOICE-07 POST /api/invoices/billing/{id}/rebill | BillingCorrectionRequests.Rebill | ResponseEntity<ApiResponse<BillingInvoice>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/BillingController.java :: BillingController.rebill` |
| API-INVOICE-08 POST /api/invoices/billing/{id}/regenerate | Regenerate | ResponseEntity<ApiResponse<BillingInvoice>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/BillingController.java :: BillingController.regenerate` |
| API-INVOICE-09 POST /api/invoices/billing/{id}/supplemental | BillingCorrectionRequests.Supplemental | ResponseEntity<ApiResponse<BillingInvoice>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/BillingController.java :: BillingController.supplemental` |
| API-INVOICE-10 GET /api/invoices/tax-assessments | — | ResponseEntity<ApiResponse<java.util.List<TaxAssessment>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/TaxAssessmentController.java :: TaxAssessmentController.list` |
| API-INVOICE-11 POST /api/invoices/tax-assessments | TaxAssessmentRequest | ResponseEntity<ApiResponse<TaxAssessment>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/TaxAssessmentController.java :: TaxAssessmentController.capture` |
| API-INVOICE-12 GET /api/invoices/tax-assessments/{id} | — | ResponseEntity<ApiResponse<TaxAssessment>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/TaxAssessmentController.java :: TaxAssessmentController.get` |
| API-INVOICE-13 DELETE /api/invoices/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/InvoiceController.java :: InvoiceController.delete` |
| API-INVOICE-14 GET /api/invoices/{id} | — | ResponseEntity<ApiResponse<InvoiceView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/InvoiceController.java :: InvoiceController.getById` |
| API-INVOICE-15 PUT /api/invoices/{id} | CreateInvoiceRequest | ResponseEntity<ApiResponse<InvoiceView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/InvoiceController.java :: InvoiceController.update` |
| API-INVOICE-16 GET /api/invoices/{id}/lines | — | ResponseEntity<ApiResponse<List<InvoiceLineView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/InvoiceLineController.java :: InvoiceLineController.list` |

## Request fields từ DTO

### CreateInvoiceRequest

`src/main/java/com/company/logicstic/dto/invoice/CreateInvoiceRequest.java :: CreateInvoiceRequest`

```java
@NotBlank String type,
@NotBlank String status,
String taxBehavior,
String notes,
OffsetDateTime dueDate,
UUID loadId,
UUID customerId,
@Deprecated(forRemoval = false) UUID employeeId,
@NotNull BigDecimal subtotalAmount,
@NotBlank String subtotalCurrency,
@NotNull BigDecimal taxTotalAmount,
@NotBlank String taxTotalCurrency,
@NotNull BigDecimal totalAmount,
@NotBlank String totalCurrency,
@Deprecated(forRemoval = false) OffsetDateTime periodStart,
@Deprecated(forRemoval = false) OffsetDateTime periodEnd,
@Deprecated(forRemoval = false) Double totalDistanceDriven
```

### Credit

`src/main/java/com/company/logicstic/dto/invoice/BillingCorrectionRequests.java :: Credit`

```java
@NotBlank @Size(max=120) String idempotencyKey,
@NotEmpty List<@NotNull @Valid CreditLine> lines,
@NotNull @Valid GenerateInvoiceRequest.TaxDecision taxDecision,
@NotBlank @Size(max=80) String reasonCode, @NotBlank @Size(max=1000) String reason
```

### GenerateInvoiceRequest

`src/main/java/com/company/logicstic/dto/invoice/GenerateInvoiceRequest.java :: GenerateInvoiceRequest`

```java
@NotBlank @Size(max=120) String idempotencyKey, @NotNull UUID snapshotId,
@NotNull @Valid TaxDecision taxDecision, @NotNull List<@NotNull @Valid LineTax> lineTaxes
```

### Issue

`src/main/java/com/company/logicstic/controller/billing/BillingController.java :: Issue`

```java
@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=120) String idempotencyKey
```

### Rebill

`src/main/java/com/company/logicstic/dto/invoice/BillingCorrectionRequests.java :: Rebill`

```java
@NotNull @Valid GenerateInvoiceRequest generation,
@NotEmpty List<@NotNull UUID> creditEvidenceIds, @NotBlank @Size(max=80) String reasonCode,
@NotBlank @Size(max=1000) String reason
```

### Regenerate

`src/main/java/com/company/logicstic/controller/billing/BillingController.java :: Regenerate`

```java
@jakarta.validation.constraints.NotNull UUID expectedSnapshotId,@jakarta.validation.constraints.NotNull @jakarta.validation.Valid GenerateInvoiceRequest generation
```

### Supplemental

`src/main/java/com/company/logicstic/dto/invoice/BillingCorrectionRequests.java :: Supplemental`

```java
@NotNull @Valid GenerateInvoiceRequest generation,
@NotEmpty List<@NotNull UUID> chargeIds, @NotBlank @Size(max=80) String reasonCode,
@NotBlank @Size(max=1000) String reason
```

### TaxAssessmentRequest

`src/main/java/com/company/logicstic/dto/invoice/TaxAssessmentRequest.java :: TaxAssessmentRequest`

```java
UUID assessmentId,
@NotNull UUID loadId,
@NotNull UUID customerId,
@NotBlank String sourceType,
@NotBlank String sourceReference,
@NotBlank String jurisdiction,
@NotNull @jakarta.validation.constraints.DecimalMin("0") BigDecimal taxableBasis,
@NotNull @jakarta.validation.constraints.DecimalMin("0") BigDecimal taxAmount,
@NotBlank String currency,
String policyVersion,
OffsetDateTime assessedAt,
String assessedBy
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
