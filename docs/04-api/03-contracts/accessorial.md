# Hợp đồng API ACCESSORIAL

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API ACCESSORIAL |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-ACCESSORIAL-01 [Partial; ID reserved, not registered] PUT /api/accessorial-charges/{id}/approve | — | Adapter method; xem API-ACCESSORIAL-02 | Không có bean Spring | `src/main/java/com/company/logicstic/controller/AccessorialChargeController.java :: AccessorialChargeController.approve` |
| API-ACCESSORIAL-02 PUT /api/accessorial-charges/{id}/approve | — | ResponseEntity<ApiResponse<AccessorialChargeView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/AccessorialController.java :: AccessorialController.approveAccessorial` |
| API-ACCESSORIAL-03 GET /api/loads/{loadId}/accessorials | — | ResponseEntity<ApiResponse<List<AccessorialChargeView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/AccessorialController.java :: AccessorialController.getAccessorials` |
| API-ACCESSORIAL-04 [Partial; ID reserved, not registered] POST /api/loads/{loadId}/accessorials | CreateAccessorialChargeRequest | Adapter method; xem API-ACCESSORIAL-05 | Không có bean Spring | `src/main/java/com/company/logicstic/controller/AccessorialChargeController.java :: AccessorialChargeController.create` |
| API-ACCESSORIAL-05 POST /api/loads/{loadId}/accessorials | CreateAccessorialChargeRequest | ResponseEntity<ApiResponse<AccessorialChargeView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/AccessorialController.java :: AccessorialController.createAccessorial` |
| API-ACCESSORIAL-06 POST /api/trip-stops/{stopId}/calculate-detention | DetentionCalculationRequest | ResponseEntity<ApiResponse<DetentionCalculationResult>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/AccessorialController.java :: AccessorialController.calculateDetention` |

## Request fields từ DTO

### CreateAccessorialChargeRequest

`src/main/java/com/company/logicstic/dto/accessorial/CreateAccessorialChargeRequest.java :: CreateAccessorialChargeRequest`

```java
UUID tripId,
UUID tripStopId,
@NotBlank String type,
@PositiveOrZero BigDecimal quantity,
String unit,
@PositiveOrZero BigDecimal rate,
@PositiveOrZero BigDecimal freeQuantity,
@NotNull @PositiveOrZero BigDecimal customerAmount,
@PositiveOrZero BigDecimal companyCostAmount,
@PositiveOrZero BigDecimal driverPayAmount,
@NotBlank String currency,
OffsetDateTime occurredAt,
UUID documentId,
String note
```

### DetentionCalculationRequest

`src/main/java/com/company/logicstic/dto/accessorial/DetentionCalculationRequest.java :: DetentionCalculationRequest`

```java
@PositiveOrZero int freeMinutes,
@PositiveOrZero int blockMinutes,
@NotNull @PositiveOrZero BigDecimal hourlyRate,
@PositiveOrZero BigDecimal driverHourlyRate,
@NotBlank String currency
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
