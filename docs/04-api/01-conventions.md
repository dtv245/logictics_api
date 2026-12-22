# Quy ước HTTP API

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Quy ước HTTP API |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

[Implemented] JWT/Lark auth và tenant claim: `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java :: doFilterInternal`.

Success envelope là ApiResponse(success, code, message, data, errors, meta, params); list có thể dùng PagedResponse(items,totalItems,totalPages,currentPage,pageSize,hasNext) hoặc list + meta.pagination. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success/successPage`, `src/main/java/com/company/logicstic/dto/PagedResponse.java :: from`.

Failure envelope do GlobalExceptionHandler và SecurityResponses ghi; validation 400/422 tùy nhánh, 401 auth, 403 authz/tenant, 404 resource, 409 conflict, 503 tenant unavailable. Mã lỗi cụ thể phát từ exception/handler, không suy từ HTTP status đơn thuần. `src/main/java/com/company/logicstic/exception/GlobalExceptionHandler.java`, `src/main/java/com/company/logicstic/config/SecurityResponses.java`.

Phân trang có cả one-based PagedResponse.from và zero-based ApiResponse.successPageZeroBased; phải kiểm tra từng endpoint, xem `src/main/java/com/company/logicstic/common/PaginationValidator.java`. [Unverified] Không thấy một version URI chung từ source catalog; không suy ra cam kết versioning.
