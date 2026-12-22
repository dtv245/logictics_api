# Use cases DOCUMENT

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases DOCUMENT |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-DOCUMENT-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/documents → DocumentController.search; trả ResponseEntity<ApiResponse<PagedResponse<DocumentView>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/documents; Then nhận ResponseEntity<ApiResponse<PagedResponse<DocumentView>>> | — | API-DOCUMENT-01 | `src/test/java/com/company/logicstic/service/driver/DriverProfileExpiryStatusTest.java` | `src/main/java/com/company/logicstic/controller/system/DocumentController.java :: DocumentController.search` |
| UC-DOCUMENT-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | DELETE /api/documents/{id} → DocumentController.delete; trả ResponseEntity<ApiResponse<Void>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi DELETE /api/documents/{id}; Then nhận ResponseEntity<ApiResponse<Void>> | — | API-DOCUMENT-02 | `src/test/java/com/company/logicstic/service/driver/DriverProfileExpiryStatusTest.java` | `src/main/java/com/company/logicstic/controller/system/DocumentController.java :: DocumentController.delete` |
| UC-DOCUMENT-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/documents/{id} → DocumentController.getById; trả ResponseEntity<ApiResponse<DocumentView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/documents/{id}; Then nhận ResponseEntity<ApiResponse<DocumentView>> | — | API-DOCUMENT-03 | `src/test/java/com/company/logicstic/service/driver/DriverProfileExpiryStatusTest.java` | `src/main/java/com/company/logicstic/controller/system/DocumentController.java :: DocumentController.getById` |
