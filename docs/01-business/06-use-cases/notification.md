# Use cases NOTIFICATION

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases NOTIFICATION |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-NOTIFICATION-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/notifications → NotificationController.list; trả ResponseEntity<ApiResponse<PagedResponse<NotificationView>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/notifications; Then nhận ResponseEntity<ApiResponse<PagedResponse<NotificationView>>> | — | API-NOTIFICATION-01 | [Unverified] | `src/main/java/com/company/logicstic/controller/system/NotificationController.java :: NotificationController.list` |
| UC-NOTIFICATION-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | POST /api/notifications/mark-all-read → NotificationController.markAllAsRead; trả ResponseEntity<ApiResponse<Integer>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi POST /api/notifications/mark-all-read; Then nhận ResponseEntity<ApiResponse<Integer>> | — | API-NOTIFICATION-02 | [Unverified] | `src/main/java/com/company/logicstic/controller/system/NotificationController.java :: NotificationController.markAllAsRead` |
| UC-NOTIFICATION-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/notifications/{id} → NotificationController.getById; trả ResponseEntity<ApiResponse<NotificationView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/notifications/{id}; Then nhận ResponseEntity<ApiResponse<NotificationView>> | — | API-NOTIFICATION-03 | [Unverified] | `src/main/java/com/company/logicstic/controller/system/NotificationController.java :: NotificationController.getById` |
