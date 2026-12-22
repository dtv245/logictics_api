# Use cases CORE

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases CORE |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-CORE-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /actuator/health → HealthController.health; trả ResponseEntity<Map<String, String>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /actuator/health; Then nhận ResponseEntity<Map<String, String>> | — | API-CORE-01 | `src/test/java/com/company/logicstic/integration/CoreStaleVersionPostgresTest.java` | `src/main/java/com/company/logicstic/controller/system/HealthController.java :: HealthController.health` |
| UC-CORE-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/health → HealthController.health; trả ResponseEntity<Map<String, String>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/health; Then nhận ResponseEntity<Map<String, String>> | — | API-CORE-02 | `src/test/java/com/company/logicstic/integration/CoreStaleVersionPostgresTest.java` | `src/main/java/com/company/logicstic/controller/system/HealthController.java :: HealthController.health` |
| UC-CORE-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/internal/build → InternalBuildController.build; trả ApiResponse<Identity> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/internal/build; Then nhận ApiResponse<Identity> | — | API-CORE-03 | `src/test/java/com/company/logicstic/integration/CoreStaleVersionPostgresTest.java` | `src/main/java/com/company/logicstic/controller/system/InternalBuildController.java :: InternalBuildController.build` |
| UC-CORE-04 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/me → CurrentUserController.current; trả ResponseEntity<ApiResponse<CurrentUserResponse>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/me; Then nhận ResponseEntity<ApiResponse<CurrentUserResponse>> | — | API-CORE-04 | `src/test/java/com/company/logicstic/integration/CurrentUserApiPostgresTest.java` | `src/main/java/com/company/logicstic/controller/system/CurrentUserController.java :: CurrentUserController.current` |
| UC-CORE-05 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /health → HealthController.health; trả ResponseEntity<Map<String, String>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /health; Then nhận ResponseEntity<Map<String, String>> | — | API-CORE-05 | `src/test/java/com/company/logicstic/integration/CoreStaleVersionPostgresTest.java` | `src/main/java/com/company/logicstic/controller/system/HealthController.java :: HealthController.health` |
