# Hợp đồng API LARK

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API LARK |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-LARK-01 GET /api/auth/lark/authorize | — | ResponseEntity<ApiResponse<Map<String, String>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/auth/LarkAuthController.java :: LarkAuthController.getAuthorizeUrl` |
| API-LARK-02 POST /api/auth/lark/callback | LarkCallbackRequest | ResponseEntity<ApiResponse<LarkAuthService.LarkLoginResult>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/auth/LarkAuthController.java :: LarkAuthController.handleCallback` |
| API-LARK-03 GET /api/auth/lark/login | — | ResponseEntity<Void> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/auth/LarkAuthController.java :: LarkAuthController.redirectToLark` |
| API-LARK-04 GET /api/lark/base/drivers/{id}/sync | — | ApiResponse<LarkSyncView> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/base/LarkSyncController.java :: LarkSyncController.driverStatus` |
| API-LARK-05 POST /api/lark/base/drivers/{id}/sync | — | ApiResponse<LarkSyncView> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/base/LarkSyncController.java :: LarkSyncController.syncDriver` |
| API-LARK-06 GET /api/lark/base/loads | — | ResponseEntity<ApiResponse<List<LarkBaseRecord>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/base/LarkBaseController.java :: LarkBaseController.listSyncedLoads` |
| API-LARK-07 GET /api/lark/base/loads/{id}/sync | — | ApiResponse<LarkSyncView> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/base/LarkSyncController.java :: LarkSyncController.loadStatus` |
| API-LARK-08 POST /api/lark/base/loads/{id}/sync | — | ApiResponse<LarkSyncView> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/base/LarkSyncController.java :: LarkSyncController.syncLoad` |
| API-LARK-09 GET /api/lark/base/missing | — | ApiResponse<List<LarkSyncView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/base/LarkSyncController.java :: LarkSyncController.missing` |
| API-LARK-10 POST /api/lark/base/sync/driver/{employeeId} | — | ResponseEntity<ApiResponse<LarkBaseRecord>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/base/LarkBaseController.java :: LarkBaseController.syncDriver` |
| API-LARK-11 POST /api/lark/base/sync/load/{loadId} | — | ResponseEntity<ApiResponse<LarkBaseRecord>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/base/LarkBaseController.java :: LarkBaseController.syncLoad` |
| API-LARK-12 POST /api/lark/base/{domain}/backfill | BackfillRequest | ApiResponse<LarkSyncService.Backfill> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/base/LarkSyncController.java :: LarkSyncController.backfill` |
| API-LARK-13 POST /api/lark/events | String | Map<String, String> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/integration/lark/event/LarkEventController.java :: LarkEventController.receive` |

## Request fields từ DTO

### BackfillRequest

`src/main/java/com/company/logicstic/integration/lark/base/LarkSyncController.java :: BackfillRequest`

```java
@NotNull UUID entityId,@NotBlank String recordId,Boolean dryRun
```

### LarkCallbackRequest

`src/main/java/com/company/logicstic/integration/lark/auth/LarkCallbackRequest.java :: LarkCallbackRequest`

```java
String code,
String state,
String error,
String errorDescription,
String returnTo
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
