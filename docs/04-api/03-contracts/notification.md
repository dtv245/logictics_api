# Hợp đồng API NOTIFICATION

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API NOTIFICATION |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-NOTIFICATION-01 GET /api/notifications | — | ResponseEntity<ApiResponse<PagedResponse<NotificationView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/NotificationController.java :: NotificationController.list` |
| API-NOTIFICATION-02 POST /api/notifications/mark-all-read | — | ResponseEntity<ApiResponse<Integer>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/NotificationController.java :: NotificationController.markAllAsRead` |
| API-NOTIFICATION-03 GET /api/notifications/{id} | — | ResponseEntity<ApiResponse<NotificationView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/system/NotificationController.java :: NotificationController.getById` |

## Request fields từ DTO

[Unverified] Không trích được request DTO trong module này.

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
