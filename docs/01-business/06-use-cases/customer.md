# Use cases CUSTOMER

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases CUSTOMER |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-CUSTOMER-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/customers → CustomerController.search; trả ResponseEntity<ApiResponse<PagedResponse<CustomerView>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/customers; Then nhận ResponseEntity<ApiResponse<PagedResponse<CustomerView>>> | — | API-CUSTOMER-01 | `src/test/java/com/company/logicstic/integration/CustomerSearchPostgresTest.java` | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.search` |
| UC-CUSTOMER-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | POST /api/customers → CustomerController.create; trả ResponseEntity<ApiResponse<CustomerView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi POST /api/customers; Then nhận ResponseEntity<ApiResponse<CustomerView>> | — | API-CUSTOMER-02 | `src/test/java/com/company/logicstic/integration/CustomerSearchPostgresTest.java` | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.create` |
| UC-CUSTOMER-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | DELETE /api/customers/{id} → CustomerController.delete; trả ResponseEntity<ApiResponse<Void>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi DELETE /api/customers/{id}; Then nhận ResponseEntity<ApiResponse<Void>> | BR-CUSTOMER-01 | API-CUSTOMER-03 | `src/test/java/com/company/logicstic/integration/CustomerSearchPostgresTest.java` | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.delete` |
| UC-CUSTOMER-04 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/customers/{id} → CustomerController.getById; trả ResponseEntity<ApiResponse<CustomerView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/customers/{id}; Then nhận ResponseEntity<ApiResponse<CustomerView>> | — | API-CUSTOMER-04 | `src/test/java/com/company/logicstic/integration/CustomerSearchPostgresTest.java` | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.getById` |
| UC-CUSTOMER-05 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | PUT /api/customers/{id} → CustomerController.update; trả ResponseEntity<ApiResponse<CustomerView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi PUT /api/customers/{id}; Then nhận ResponseEntity<ApiResponse<CustomerView>> | — | API-CUSTOMER-05 | `src/test/java/com/company/logicstic/integration/CustomerSearchPostgresTest.java` | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.update` |
