# Hợp đồng API TRUCK

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API TRUCK |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-TRUCK-01 GET /api/trucks | — | ResponseEntity<ApiResponse<PagedResponse<TruckView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.search` |
| API-TRUCK-02 POST /api/trucks | CreateTruckRequest | ResponseEntity<ApiResponse<TruckView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.create` |
| API-TRUCK-03 DELETE /api/trucks/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.delete` |
| API-TRUCK-04 GET /api/trucks/{id} | — | ResponseEntity<ApiResponse<TruckView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.getById` |
| API-TRUCK-05 PUT /api/trucks/{id} | UpdateTruckRequest | ResponseEntity<ApiResponse<TruckView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.update` |

## Request fields từ DTO

### CreateTruckRequest

`src/main/java/com/company/logicstic/dto/truck/CreateTruckRequest.java :: CreateTruckRequest`

```java
@NotBlank String number,
@NotBlank String type,
@NotNull Integer vehicleCapacity,
@NotBlank String status,
String make,
String model,
Integer year,
String vin,
String licensePlate,
String licensePlateState,
@NotNull Boolean isHazmatPlacarded,
UUID mainDriverId,
UUID secondaryDriverId,
Boolean adrEquipmentIsAdrCertified,
String adrEquipmentAllowedClasses,
String adrEquipmentOrangePlateNumber
```

### UpdateTruckRequest

`src/main/java/com/company/logicstic/dto/truck/UpdateTruckRequest.java :: UpdateTruckRequest`

```java
@NotNull @jakarta.validation.constraints.PositiveOrZero Long expectedVersion,
@NotBlank String number,
@NotBlank String type,
@NotNull Integer vehicleCapacity,
@NotBlank String status,
String make,
String model,
Integer year,
String vin,
String licensePlate,
String licensePlateState,
@NotNull Boolean isHazmatPlacarded,
UUID mainDriverId,
UUID secondaryDriverId,
Boolean adrEquipmentIsAdrCertified,
String adrEquipmentAllowedClasses,
String adrEquipmentOrangePlateNumber
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
