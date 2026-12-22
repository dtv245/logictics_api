# Hợp đồng API FLEET

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API FLEET |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-FLEET-01 POST /api/fleet/mileage-attributions | Attribute | ResponseEntity<ApiResponse<Mileage>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/FleetHistoryController.java :: FleetHistoryController.attribute` |
| API-FLEET-02 GET /api/fleet/policies | — | ResponseEntity<ApiResponse<List<Policy>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/FleetHistoryController.java :: FleetHistoryController.policies` |
| API-FLEET-03 POST /api/fleet/policies | Publish | ResponseEntity<ApiResponse<Policy>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/FleetHistoryController.java :: FleetHistoryController.publish` |
| API-FLEET-04 GET /api/fleet/policies/{id} | — | ResponseEntity<ApiResponse<Policy>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/FleetHistoryController.java :: FleetHistoryController.policy` |
| API-FLEET-05 POST /api/fleet/status-events | Capture | ResponseEntity<ApiResponse<Event>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/fleet/FleetHistoryController.java :: FleetHistoryController.capture` |
| API-FLEET-06 GET /api/reports/fleet/fuel | — | ResponseEntity<ApiResponse<FuelReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getFuelReport` |
| API-FLEET-07 GET /api/reports/fleet/health | — | ResponseEntity<ApiResponse<com.company.logicstic.domain.fleet.FleetHistory.Report>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getFleetHistory` |
| API-FLEET-08 GET /api/reports/fleet/maintenance | — | ResponseEntity<ApiResponse<MaintenanceSummaryReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getMaintenanceReport` |
| API-FLEET-09 GET /api/reports/fleet/utilization-history | — | ResponseEntity<ApiResponse<com.company.logicstic.domain.fleet.FleetHistory.Report>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getFleetHistory` |

## Request fields từ DTO

### Attribute

`src/main/java/com/company/logicstic/service/fleet/FleetHistoryService.java :: Attribute`

```java
UUID policyId,
@jakarta.validation.constraints.NotNull UUID truckId,
@jakarta.validation.constraints.NotNull UUID tripId,
@jakarta.validation.constraints.NotNull Instant completedAt,
BigDecimal loadedMiles,
BigDecimal emptyMiles,
@jakarta.validation.constraints.NotNull BigDecimal actualMiles,
@jakarta.validation.constraints.NotNull Source source,
String sourceEventId,
UUID supersedesId,String reasonCode,String reason
```

### Capture

`src/main/java/com/company/logicstic/service/fleet/FleetHistoryService.java :: Capture`

```java
UUID policyId,
@jakarta.validation.constraints.NotNull UUID truckId,
@jakarta.validation.constraints.NotNull Kind kind,
@jakarta.validation.constraints.NotBlank String status,
@jakarta.validation.constraints.NotNull Instant occurredAt,
@jakarta.validation.constraints.NotNull Instant validUntil,
@jakarta.validation.constraints.NotNull Source source,
String sourceEventId,UUID tripId,UUID loadId,String executionReference,
UUID supersedesEventId,String reasonCode,String reason
```

### Publish

`src/main/java/com/company/logicstic/service/fleet/FleetHistoryService.java :: Publish`

```java
@jakarta.validation.constraints.NotBlank String code,
@jakarta.validation.constraints.Min(1) int version,
@jakarta.validation.constraints.NotNull Map<String,Boolean> membershipStates,
@jakarta.validation.constraints.NotNull Map<String,Boolean> capacityStates,
@jakarta.validation.constraints.NotNull Map<String,Activity> activityStates,
@jakarta.validation.constraints.NotNull List<Source> sources,
@jakarta.validation.constraints.NotBlank String approvalReference
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
