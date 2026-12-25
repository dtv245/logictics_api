# Hợp đồng API LOAD

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API LOAD |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-LOAD-01 GET /api/loads | — | ResponseEntity<ApiResponse<PagedResponse<LoadView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/LoadController.java :: LoadController.search` |
| API-LOAD-02 POST /api/loads | CreateLoadRequest | ResponseEntity<ApiResponse<LoadView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/LoadController.java :: LoadController.create` |
| API-LOAD-03 GET /api/loads/dispatch-board/risk | — | ResponseEntity<ApiResponse<PagedResponse<LoadOperationalRiskView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/LoadOperationalController.java :: LoadOperationalController.findAtRisk` |
| API-LOAD-04 GET /api/loads/dispatch-board/unassigned | — | ResponseEntity<ApiResponse<PagedResponse<LoadView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/LoadOperationalController.java :: LoadOperationalController.findUnassigned` |
| API-LOAD-05 DELETE /api/loads/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/LoadController.java :: LoadController.delete` |
| API-LOAD-06 GET /api/loads/{id} | — | ResponseEntity<ApiResponse<LoadView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/LoadController.java :: LoadController.getById` |
| API-LOAD-07 PUT /api/loads/{id} | UpdateLoadRequest | ResponseEntity<ApiResponse<LoadView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/LoadController.java :: LoadController.update` |
| API-LOAD-08 POST /api/loads/{id}/requested-pickup-business-date | SetPickupBusinessDateRequest | ResponseEntity<ApiResponse<LoadView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/LoadPickupBusinessDateController.java :: LoadPickupBusinessDateController.remediate` |
| API-LOAD-09 GET /api/loads/{loadId}/timeline | — | ResponseEntity<ApiResponse<LoadTimelineResponse>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/LoadTimelineController.java :: LoadTimelineController.getTimeline` |

## Request fields từ DTO

### CreateLoadRequest

`src/main/java/com/company/logicstic/dto/load/CreateLoadRequest.java :: CreateLoadRequest`

`assignedTruckId` là xe của chuyến chở load, chỉ để đọc. Bỏ trống hoặc gửi lại đúng giá trị đã đọc
thì giữ nguyên; gửi xe khác trả `422 LOAD_TRUCK_SET_BY_TRIP`. Muốn đổi xe: gắn load vào Trip
(`POST /api/trips/{id}/loads`) hoặc đổi truck của Trip.

```java
@NotBlank String name,
@NotBlank String type,
@NotBlank String status,
@NotNull @Positive(message = "Distance must be greater than 0") Double distance,
@NotNull Boolean isInProximity,
@NotNull UUID customerId,
UUID assignedTruckId,
UUID assignedDispatcherId,
@NotBlank String source,
OffsetDateTime requestedPickupDate,
OffsetDateTime requestedDeliveryDate,
@Size(max = 2000) String notes,
@NotNull Boolean isHazmat,
String hazmatClass,
@Size(max = 16) String unNumber,
UUID containerId,
UUID originTerminalId,
UUID destinationTerminalId,
String externalSourceProvider,
@Size(max = 100) String externalSourceId,
@Size(max = 100) String externalBrokerReference,
@NotNull @Digits(integer = 16, fraction = 2) BigDecimal deliveryCostAmount,
@NotBlank @Size(max = 3) @Pattern(regexp = "[A-Za-z]{3}", message = "deliveryCostCurrency must be a three-letter currency code") String deliveryCostCurrency,
// Origin address
@NotBlank String originAddressLine1,
String originAddressLine2,
@NotBlank String originAddressCity,
@NotBlank String originAddressState,
@NotBlank String originAddressZipCode,
@NotBlank String originAddressCountry,
@NotNull @DecimalMin(value = "-90", message = "Latitude must be between -90 and 90")
@DecimalMax(value = "90", message = "Latitude must be between -90 and 90")
Double originLocationLatitude,
@NotNull @DecimalMin(value = "-180", message = "Longitude must be between -180 and 180")
@DecimalMax(value = "180", message = "Longitude must be between -180 and 180")
Double originLocationLongitude,
// Destination address
@NotBlank String destinationAddressLine1,
String destinationAddressLine2,
@NotBlank String destinationAddressCity,
```

### SetPickupBusinessDateRequest

`src/main/java/com/company/logicstic/dto/load/SetPickupBusinessDateRequest.java :: SetPickupBusinessDateRequest`

```java
@NotNull LocalDate requestedPickupBusinessDate,
@NotNull @jakarta.validation.Valid PickupBusinessDateProvenance provenance,
UUID expectedChangeId
```

### UpdateLoadRequest

`src/main/java/com/company/logicstic/dto/load/UpdateLoadRequest.java :: UpdateLoadRequest`

PUT ghi đè cả đơn: trường tùy chọn bỏ trống sẽ bị xóa. `LoadView` trả đủ các trường này, gồm
`externalSourceProvider`, `externalSourceId`, `externalBrokerReference`, để client gửi lại nguyên vẹn.
Ngoại lệ: `requestedPickupBusinessDate` bỏ trống hoặc gửi lại đúng ngày đang lưu thì giữ nguyên và không
cần `requestedPickupDateProvenance`; đổi ngày mà thiếu lý do trả `400 LOAD_PICKUP_DATE_PROVENANCE_REQUIRED`.
`containerId`, `originTerminalId`, `destinationTerminalId` được nhận nhưng chưa được lưu.

```java
@NotNull @jakarta.validation.constraints.PositiveOrZero Long expectedVersion,
@NotBlank String name,
@NotBlank String type,
@NotBlank String status,
@NotNull @Positive(message = "Distance must be greater than 0") Double distance,
@NotNull Boolean isInProximity,
@NotNull UUID customerId,
UUID assignedTruckId,
UUID assignedDispatcherId,
@NotBlank String source,
OffsetDateTime requestedPickupDate,
OffsetDateTime requestedDeliveryDate,
@Size(max = 2000) String notes,
@NotNull Boolean isHazmat,
String hazmatClass,
@Size(max = 16) String unNumber,
UUID containerId,
UUID originTerminalId,
UUID destinationTerminalId,
String externalSourceProvider,
@Size(max = 100) String externalSourceId,
@Size(max = 100) String externalBrokerReference,
@NotNull @Digits(integer = 16, fraction = 2) BigDecimal deliveryCostAmount,
@NotBlank @Size(max = 3) @Pattern(regexp = "[A-Za-z]{3}", message = "deliveryCostCurrency must be a three-letter currency code") String deliveryCostCurrency,
@NotBlank String originAddressLine1,
String originAddressLine2,
@NotBlank String originAddressCity,
@NotBlank String originAddressState,
@NotBlank String originAddressZipCode,
@NotBlank String originAddressCountry,
@NotNull @DecimalMin(value = "-90", message = "Latitude must be between -90 and 90")
@DecimalMax(value = "90", message = "Latitude must be between -90 and 90")
Double originLocationLatitude,
@NotNull @DecimalMin(value = "-180", message = "Longitude must be between -180 and 180")
@DecimalMax(value = "180", message = "Longitude must be between -180 and 180")
Double originLocationLongitude,
@NotBlank String destinationAddressLine1,
String destinationAddressLine2,
@NotBlank String destinationAddressCity,
@NotBlank String destinationAddressState,
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
