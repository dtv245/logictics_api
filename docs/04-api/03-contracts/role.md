# Hợp đồng API ROLE

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API ROLE |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-ROLE-01 GET /api/roles | — | ResponseEntity<ApiResponse<PagedResponse<RoleView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.list` |
| API-ROLE-02 POST /api/roles | CreateRoleRequest | ResponseEntity<ApiResponse<RoleView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.create` |
| API-ROLE-03 DELETE /api/roles/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.delete` |
| API-ROLE-04 GET /api/roles/{id} | — | ResponseEntity<ApiResponse<RoleView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.getById` |
| API-ROLE-05 PUT /api/roles/{id} | CreateRoleRequest | ResponseEntity<ApiResponse<RoleView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.update` |

## Request fields từ DTO

### CreateRoleRequest

`src/main/java/com/company/logicstic/dto/role/CreateRoleRequest.java :: CreateRoleRequest`

```java
@NotBlank String name,
String displayName,
@NotNull @Valid List<ClaimRequest> claims
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
