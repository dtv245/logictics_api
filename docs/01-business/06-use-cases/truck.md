# Use cases TRUCK

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases TRUCK |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-TRUCK-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/trucks → TruckController.search; trả ResponseEntity<ApiResponse<PagedResponse<TruckView>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/trucks; Then nhận ResponseEntity<ApiResponse<PagedResponse<TruckView>>> | — | API-TRUCK-01 | `src/test/java/com/company/logicstic/service/fleet/TruckServiceDriverTypeTest.java` | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.search` |
| UC-TRUCK-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | POST /api/trucks → TruckController.create; trả ResponseEntity<ApiResponse<TruckView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi POST /api/trucks; Then nhận ResponseEntity<ApiResponse<TruckView>> | — | API-TRUCK-02 | `src/test/java/com/company/logicstic/service/fleet/TruckServiceDriverTypeTest.java` | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.create` |
| UC-TRUCK-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | DELETE /api/trucks/{id} → TruckController.delete; trả ResponseEntity<ApiResponse<Void>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi DELETE /api/trucks/{id}; Then nhận ResponseEntity<ApiResponse<Void>> | — | API-TRUCK-03 | `src/test/java/com/company/logicstic/service/fleet/TruckServiceDriverTypeTest.java` | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.delete` |
| UC-TRUCK-04 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/trucks/{id} → TruckController.getById; trả ResponseEntity<ApiResponse<TruckView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/trucks/{id}; Then nhận ResponseEntity<ApiResponse<TruckView>> | — | API-TRUCK-04 | `src/test/java/com/company/logicstic/service/fleet/TruckServiceDriverTypeTest.java` | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.getById` |
| UC-TRUCK-05 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | PUT /api/trucks/{id} → TruckController.update; trả ResponseEntity<ApiResponse<TruckView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi PUT /api/trucks/{id}; Then nhận ResponseEntity<ApiResponse<TruckView>> | — | API-TRUCK-05 | `src/test/java/com/company/logicstic/service/fleet/TruckServiceDriverTypeTest.java` | `src/main/java/com/company/logicstic/controller/fleet/TruckController.java :: TruckController.update` |
