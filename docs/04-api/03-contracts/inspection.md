# Hợp đồng API INSPECTION

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API INSPECTION |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-INSPECTION-01 GET /api/inspections | — | ResponseEntity<ApiResponse<PagedResponse<InspectionView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.search` |
| API-INSPECTION-02 POST /api/inspections | CreateInspectionRequest | ResponseEntity<ApiResponse<InspectionView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.create` |
| API-INSPECTION-03 DELETE /api/inspections/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.delete` |
| API-INSPECTION-04 GET /api/inspections/{id} | — | ResponseEntity<ApiResponse<InspectionView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.getById` |
| API-INSPECTION-05 PUT /api/inspections/{id} | CreateInspectionRequest | ResponseEntity<ApiResponse<InspectionView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.update` |

## Request fields từ DTO

### CreateInspectionRequest

`src/main/java/com/company/logicstic/dto/inspection/CreateInspectionRequest.java :: CreateInspectionRequest`

```java
@NotNull UUID loadId,
@NotBlank String type,
String vin,
Integer vehicleYear,
String vehicleMake,
String vehicleModel,
String vehicleBodyClass,
String containerNumber,
String sealNumber,
String notes,
String inspectorSignature,
Double latitude,
Double longitude,
@NotNull OffsetDateTime inspectedAt,
@NotNull UUID inspectedById
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
