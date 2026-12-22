# Hợp đồng API CORE

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API CORE |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-CORE-01 GET /actuator/health | — | ResponseEntity<Map<String, String>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/HealthController.java :: HealthController.health` |
| API-CORE-02 GET /api/health | — | ResponseEntity<Map<String, String>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/HealthController.java :: HealthController.health` |
| API-CORE-03 GET /api/internal/build | — | ApiResponse<Identity> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/InternalBuildController.java :: InternalBuildController.build` |
| API-CORE-04 GET /api/me | — | ResponseEntity<ApiResponse<CurrentUserResponse>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/CurrentUserController.java :: CurrentUserController.current` |
| API-CORE-05 GET /health | — | ResponseEntity<Map<String, String>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/HealthController.java :: HealthController.health` |

## Request fields từ DTO

[Unverified] Không trích được request DTO trong module này.

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
