# Hợp đồng API OPTIMIZATION

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API OPTIMIZATION |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-OPTIMIZATION-01 POST /api/optimization/policies | PublishRequest | ResponseEntity<ApiResponse<PublishedPolicy>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/optimization/OptimizationPolicyController.java :: OptimizationPolicyController.publish` |
| API-OPTIMIZATION-02 GET /api/optimization/policies/{id} | — | ResponseEntity<ApiResponse<PublishedPolicy>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/optimization/OptimizationPolicyController.java :: OptimizationPolicyController.get` |
| API-OPTIMIZATION-03 POST /api/optimization/qualified-inputs | CaptureRequest | ResponseEntity<ApiResponse<Captured>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/optimization/OptimizationQualifiedInputController.java :: OptimizationQualifiedInputController.capture` |
| API-OPTIMIZATION-04 POST /api/optimization/qualified-inputs/forecasts | CaptureRequest | ResponseEntity<ApiResponse<Captured>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/optimization/OptimizationQualifiedInputController.java :: OptimizationQualifiedInputController.forecast` |
| API-OPTIMIZATION-05 GET /api/optimization/qualified-inputs/{id} | — | ResponseEntity<ApiResponse<Captured>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/optimization/OptimizationQualifiedInputController.java :: OptimizationQualifiedInputController.get` |
| API-OPTIMIZATION-06 POST /api/optimization/runs | CreateRequest | ResponseEntity<ApiResponse<Outcome>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/optimization/OptimizationRunController.java :: OptimizationRunController.create` |
| API-OPTIMIZATION-07 GET /api/optimization/runs/{id} | — | ResponseEntity<ApiResponse<Outcome>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/optimization/OptimizationRunController.java :: OptimizationRunController.get` |
| API-OPTIMIZATION-08 POST /api/optimization/runs/{id}/assignments/{candidateId}/accept | AcceptRequest | ResponseEntity<ApiResponse<Accepted>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/optimization/OptimizationRunController.java :: OptimizationRunController.accept` |

## Request fields từ DTO

### AcceptRequest

`src/main/java/com/company/logicstic/service/optimization/OptimizationAcceptanceService.java :: AcceptRequest`

```java
@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=200) String idempotencyKey,@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="[0-9a-f]{64}") String expectedInputFingerprint
```

### CaptureRequest

`src/main/java/com/company/logicstic/service/optimization/OptimizationQualifiedInputService.java :: CaptureRequest`

```java
@jakarta.validation.constraints.NotNull UUID id, @jakarta.validation.constraints.NotNull UUID policyId, @jakarta.validation.constraints.NotNull Kind kind,
@jakarta.validation.constraints.NotNull @jakarta.validation.Valid Scope scope, @jakarta.validation.constraints.NotNull @jakarta.validation.Valid Source source, @jakarta.validation.constraints.NotBlank String unit,
@jakarta.validation.constraints.NotNull Instant observedAt, Instant expiresAt, @jakarta.validation.constraints.Positive Long maxAgeSeconds, UUID supersedesInputId,
@jakarta.validation.Valid CapacityRequest capacity, @jakarta.validation.Valid QualificationRequest qualification, @jakarta.validation.Valid ForecastRequest forecast,
@jakarta.validation.constraints.NotBlank String approvalReference, @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="[A-Z][A-Z0-9_]{0,79}") String reasonCode, @jakarta.validation.constraints.NotBlank String reason
```

### CreateRequest

`src/main/java/com/company/logicstic/service/optimization/OptimizationApplicationService.java :: CreateRequest`

```java
@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=200) String idempotencyKey,@jakarta.validation.constraints.NotNull UUID policyId,@jakarta.validation.constraints.NotEmpty List<@jakarta.validation.constraints.NotNull @jakarta.validation.Valid Target> targets,@jakarta.validation.constraints.NotEmpty List<@jakarta.validation.constraints.NotNull UUID> driverIds,@jakarta.validation.constraints.NotEmpty List<@jakarta.validation.constraints.NotNull UUID> truckIds,@jakarta.validation.constraints.NotNull List<@jakarta.validation.constraints.NotNull @jakarta.validation.Valid SourceSelection> sourceSelections
```

### PublishRequest

`src/main/java/com/company/logicstic/service/optimization/OptimizationPolicyService.java :: PublishRequest`

`statusAllowlists.LOAD` phải có `ASSIGNED`: load chạy tối ưu luôn nằm trên một Trip, mà load trên Trip
thì có trạng thái `ASSIGNED` (BR-LOAD-02).

```java
@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=100) String code, @jakarta.validation.constraints.Positive int version, @jakarta.validation.constraints.NotNull @jakarta.validation.Valid Policy eligibilitySourcePolicy,
@jakarta.validation.constraints.NotNull @jakarta.validation.Valid OptimizationScoringPolicy scoringPolicy, @jakarta.validation.constraints.NotBlank String approvalReference
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
