# Hợp đồng API TRIP

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API TRIP |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-TRIP-01 POST /api/trip-stops/{id}/arrive | — | ResponseEntity<ApiResponse<TripStopView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripExecutionController.java :: TripExecutionController.arriveStop` |
| API-TRIP-02 POST /api/trip-stops/{id}/complete-service | — | ResponseEntity<ApiResponse<TripStopView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripExecutionController.java :: TripExecutionController.completeStopService` |
| API-TRIP-03 POST /api/trip-stops/{id}/depart | — | ResponseEntity<ApiResponse<TripStopView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripExecutionController.java :: TripExecutionController.departStop` |
| API-TRIP-04 POST /api/trip-stops/{id}/start-service | — | ResponseEntity<ApiResponse<TripStopView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripExecutionController.java :: TripExecutionController.startStopService` |
| API-TRIP-05 GET /api/trips | — | ResponseEntity<ApiResponse<PagedResponse<TripView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripController.java :: TripController.search` |
| API-TRIP-06 POST /api/trips | CreateTripRequest | ResponseEntity<ApiResponse<TripView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripController.java :: TripController.create` |
| API-TRIP-07 DELETE /api/trips/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripController.java :: TripController.delete` |
| API-TRIP-08 GET /api/trips/{id} | — | ResponseEntity<ApiResponse<TripView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripController.java :: TripController.getById` |
| API-TRIP-09 PUT /api/trips/{id} | UpdateTripRequest | ResponseEntity<ApiResponse<TripView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripController.java :: TripController.update` |
| API-TRIP-10 GET /api/trips/{tripId}/drivers | — | ResponseEntity<ApiResponse<List<TripDriverAssignmentView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripExecutionController.java :: TripExecutionController.getTripDrivers` |
| API-TRIP-11 POST /api/trips/{tripId}/drivers | AssignDriverRequest | ResponseEntity<ApiResponse<TripDriverAssignmentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripExecutionController.java :: TripExecutionController.assignDriver` |
| API-TRIP-12 POST /api/trips/{tripId}/drivers/{assignmentId}/unassign | — | ResponseEntity<ApiResponse<TripDriverAssignmentView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripExecutionController.java :: TripExecutionController.unassignDriver` |
| API-TRIP-13 GET /api/trips/{tripId}/stops | — | ResponseEntity<ApiResponse<List<TripStopView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/trip/TripExecutionController.java :: TripExecutionController.getTripStops` |

## Request fields từ DTO

### AssignDriverRequest

`src/main/java/com/company/logicstic/dto/trip/AssignDriverRequest.java :: AssignDriverRequest`

```java
@NotNull UUID driverId,
String assignmentType,
OffsetDateTime effectiveFrom,
@Digits(integer = 9, fraction = 3) BigDecimal plannedMiles
```

### CreateTripRequest

`src/main/java/com/company/logicstic/dto/trip/CreateTripRequest.java :: CreateTripRequest`

```java
@NotBlank String name,
@NotNull Double totalDistance,
@NotBlank String status,
UUID truckId
```

### UpdateTripRequest

`src/main/java/com/company/logicstic/dto/trip/UpdateTripRequest.java :: UpdateTripRequest`

```java
@NotNull @jakarta.validation.constraints.PositiveOrZero Long expectedVersion,
@NotBlank String name,
@NotNull Double totalDistance,
@NotBlank String status,
UUID truckId
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
