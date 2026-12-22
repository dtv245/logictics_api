# Hợp đồng API COST

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API COST |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-COST-01 GET /api/loads/{loadId}/costs | — | ResponseEntity<ApiResponse<List<ShipmentCostView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/ShipmentCostController.java :: ShipmentCostController.getCosts` |
| API-COST-02 POST /api/loads/{loadId}/costs | CreateShipmentCostRequest | ResponseEntity<ApiResponse<ShipmentCostView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/ShipmentCostController.java :: ShipmentCostController.createCost` |
| API-COST-03 POST /api/loads/{loadId}/costs/allocate-maintenance | — | ResponseEntity<ApiResponse<ShipmentCostView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/ShipmentCostController.java :: ShipmentCostController.allocateMaintenance` |
| API-COST-04 POST /api/loads/{loadId}/costs/sync-expenses | — | ResponseEntity<ApiResponse<Integer>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/ShipmentCostController.java :: ShipmentCostController.syncExpenses` |
| API-COST-05 POST /api/loads/{loadId}/costs/{costId}/approve | — | ResponseEntity<ApiResponse<ShipmentCostView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/ShipmentCostController.java :: ShipmentCostController.approveCost` |
| API-COST-06 POST /api/loads/{loadId}/costs/{costId}/verify | — | ResponseEntity<ApiResponse<ShipmentCostView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/ShipmentCostController.java :: ShipmentCostController.verifyCost` |
| API-COST-07 POST /api/loads/{loadId}/costs/{costId}/void | — | ResponseEntity<ApiResponse<ShipmentCostView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/ShipmentCostController.java :: ShipmentCostController.voidCost` |

## Request fields từ DTO

### CreateShipmentCostRequest

`src/main/java/com/company/logicstic/dto/cost/CreateShipmentCostRequest.java :: CreateShipmentCostRequest`

```java
UUID tripId,
UUID truckId,
UUID driverId,
@NotBlank String category,
@NotBlank String costBasis,
String status,
@NotBlank String sourceType,
UUID sourceId,
String allocationMethod,
BigDecimal quantity,
String unit,
BigDecimal unitRate,
@NotNull BigDecimal amount,
@NotBlank String currency,
OffsetDateTime incurredAt,
String note
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
