# Use cases INSPECTION

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases INSPECTION |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-INSPECTION-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/inspections → InspectionController.search; trả ResponseEntity<ApiResponse<PagedResponse<InspectionView>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/inspections; Then nhận ResponseEntity<ApiResponse<PagedResponse<InspectionView>>> | — | API-INSPECTION-01 | [Unverified] | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.search` |
| UC-INSPECTION-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | POST /api/inspections → InspectionController.create; trả ResponseEntity<ApiResponse<InspectionView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi POST /api/inspections; Then nhận ResponseEntity<ApiResponse<InspectionView>> | — | API-INSPECTION-02 | [Unverified] | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.create` |
| UC-INSPECTION-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | DELETE /api/inspections/{id} → InspectionController.delete; trả ResponseEntity<ApiResponse<Void>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi DELETE /api/inspections/{id}; Then nhận ResponseEntity<ApiResponse<Void>> | — | API-INSPECTION-03 | [Unverified] | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.delete` |
| UC-INSPECTION-04 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/inspections/{id} → InspectionController.getById; trả ResponseEntity<ApiResponse<InspectionView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/inspections/{id}; Then nhận ResponseEntity<ApiResponse<InspectionView>> | — | API-INSPECTION-04 | [Unverified] | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.getById` |
| UC-INSPECTION-05 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | PUT /api/inspections/{id} → InspectionController.update; trả ResponseEntity<ApiResponse<InspectionView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi PUT /api/inspections/{id}; Then nhận ResponseEntity<ApiResponse<InspectionView>> | — | API-INSPECTION-05 | [Unverified] | `src/main/java/com/company/logicstic/controller/load/InspectionController.java :: InspectionController.update` |
