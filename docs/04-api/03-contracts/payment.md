# Hợp đồng API PAYMENT

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API PAYMENT |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-PAYMENT-01 GET /api/payments | — | ResponseEntity<ApiResponse<PagedResponse<PaymentView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/PaymentController.java :: PaymentController.search` |
| API-PAYMENT-02 POST /api/payments | CreatePaymentRequest | ResponseEntity<ApiResponse<PaymentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/PaymentController.java :: PaymentController.create` |
| API-PAYMENT-03 DELETE /api/payments/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/PaymentController.java :: PaymentController.delete` |
| API-PAYMENT-04 GET /api/payments/{id} | — | ResponseEntity<ApiResponse<PaymentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/PaymentController.java :: PaymentController.getById` |
| API-PAYMENT-05 PUT /api/payments/{id} | UpdatePaymentRequest | ResponseEntity<ApiResponse<PaymentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/PaymentController.java :: PaymentController.update` |
| API-PAYMENT-06 POST /api/payments/{id}/cancel | — | ResponseEntity<ApiResponse<PaymentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/billing/PaymentController.java :: PaymentController.cancel` |

## Request fields từ DTO

### CreatePaymentRequest

`src/main/java/com/company/logicstic/dto/payment/CreatePaymentRequest.java :: CreatePaymentRequest`

```java
@NotBlank @jakarta.validation.constraints.Pattern(regexp="(?i)PENDING") String status,
@NotNull UUID invoiceId,
@NotNull @jakarta.validation.constraints.DecimalMin(value="0",inclusive=false)
@jakarta.validation.constraints.Digits(integer=16,fraction=2) BigDecimal amountAmount,
@NotBlank String amountCurrency,
String description,
String referenceNumber,
@NotBlank @jakarta.validation.constraints.Size(max=200) String idempotencyKey,
String stripePaymentMethodId,
String stripePaymentIntentId,
@jakarta.validation.constraints.Null OffsetDateTime recordedAt,
// Billing address
@NotBlank String billingAddressLine1,
String billingAddressLine2,
@NotBlank String billingAddressCity,
@NotBlank String billingAddressState,
@NotBlank String billingAddressZipCode,
@NotBlank String billingAddressCountry
```

### UpdatePaymentRequest

`src/main/java/com/company/logicstic/dto/payment/UpdatePaymentRequest.java :: UpdatePaymentRequest`

```java
private String description;
private String referenceNumber;
private boolean descriptionSupplied;
private boolean referenceSupplied;
private boolean unsupportedFields;
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
