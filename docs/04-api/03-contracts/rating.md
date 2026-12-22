# Hợp đồng API RATING

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API RATING |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-RATING-01 POST /api/loads/{id}/rating/accept | RatingAcceptRequest | ResponseEntity<ApiResponse<AcceptedRatingSnapshot>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatingController.java :: RatingController.accept` |
| API-RATING-02 POST /api/loads/{id}/rating/contract-mileage | ContractMileageRequest | ResponseEntity<ApiResponse<ContractMileageEvidence>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatingMileageController.java :: RatingMileageController.capture` |
| API-RATING-03 POST /api/loads/{id}/rating/preview | RatingPreviewRequest | ResponseEntity<ApiResponse<RatingPreview>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatingController.java :: RatingController.preview` |
| API-RATING-04 POST /api/rating/contracts | RatingContractRequest | ResponseEntity<ApiResponse<RatingContract>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatePolicyController.java :: RatePolicyController.createContract` |
| API-RATING-05 POST /api/rating/contracts/{id}/versions | RatingContractRequest | ResponseEntity<ApiResponse<RatingContract>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatePolicyController.java :: RatePolicyController.contractVersion` |
| API-RATING-06 GET /api/rating/contracts/{id}/versions/{version} | — | ResponseEntity<ApiResponse<RatingContract>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatePolicyController.java :: RatePolicyController.getContract` |
| API-RATING-07 POST /api/rating/rules | RateRuleRequest | ResponseEntity<ApiResponse<RateRule>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatePolicyController.java :: RatePolicyController.createRule` |
| API-RATING-08 POST /api/rating/rules/{id}/versions | RateRuleRequest | ResponseEntity<ApiResponse<RateRule>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatePolicyController.java :: RatePolicyController.ruleVersion` |
| API-RATING-09 GET /api/rating/rules/{id}/versions/{version} | — | ResponseEntity<ApiResponse<RateRule>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatePolicyController.java :: RatePolicyController.getRule` |
| API-RATING-10 GET /api/rating/snapshots/{id} | — | ResponseEntity<ApiResponse<AcceptedRatingSnapshot>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/rating/RatingController.java :: RatingController.get` |
| API-RATING-11 GET /api/reports/costs/known-operating-cpm | — | ResponseEntity<ApiResponse<KnownOperatingCpmReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getKnownOperatingCpm` |

## Request fields từ DTO

### ContractMileageRequest

`src/main/java/com/company/logicstic/dto/rating/ContractMileageRequest.java :: ContractMileageRequest`

```java
@NotNull RatingMileageComponent componentType,
UUID contractId,
Integer contractVersion,
@NotNull BigDecimal originalValue,
@NotBlank String originalUnit,
@NotBlank String provenance
```

### RateRuleRequest

`src/main/java/com/company/logicstic/dto/rating/RateRuleRequest.java :: RateRuleRequest`

```java
@NotNull Integer priority,
UUID customerId,
UUID contractId,
Integer contractVersion,
String lane,
String equipment,
String service,
String tier,
@NotBlank String currency,
@NotNull LocalDate effectiveFrom,
LocalDate effectiveTo,
@NotNull RatingMethod method,
@NotNull @jakarta.validation.constraints.DecimalMin("0") BigDecimal baseRate,
RatingMileageBasis linehaulMileageBasis,
BigDecimal minimumCharge,
BigDecimal maximumCharge,
@jakarta.validation.Valid IndexBasedFscPolicy fsc
```

### RatingAcceptRequest

`src/main/java/com/company/logicstic/dto/rating/RatingAcceptRequest.java :: RatingAcceptRequest`

```java
@NotBlank String idempotencyKey,
@NotNull @jakarta.validation.Valid RatingPreviewRequest rating,
@NotBlank String expectedInputHash,
@NotBlank String expectedResultHash,
UUID supersedesSnapshotId,
String reasonCode,
String reason
```

### RatingContractRequest

`src/main/java/com/company/logicstic/dto/rating/RatingContractRequest.java :: RatingContractRequest`

```java
@NotNull UUID customerId,
@NotBlank String currency,
@NotNull LocalDate effectiveFrom,
LocalDate effectiveTo
```

### RatingPreviewRequest

`src/main/java/com/company/logicstic/dto/rating/RatingPreviewRequest.java :: RatingPreviewRequest`

```java
UUID contractId, @jakarta.validation.constraints.Positive Integer contractVersion, String lane, String equipment,
String service, String tier, @jakarta.validation.constraints.NotBlank String currency, @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=2000) String contextSource,
UUID linehaulMileageEvidenceId, UUID fscMileageEvidenceId, @jakarta.validation.constraints.NotNull List<@jakarta.validation.constraints.NotNull UUID> accessorialIds
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
