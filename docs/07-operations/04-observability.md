# Health, metrics, log

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Health, metrics, log |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

GET /actuator/health, /health, /api/health được permitAll; Docker healthcheck dùng /actuator/health. `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`, `Dockerfile :: HEALTHCHECK`. X-Request-Id được filter và response gắn lại: `src/main/java/com/company/logicstic/config/RequestIdFilter.java`. [Unverified] Không thấy chuẩn trace/correlation xuyên async job hoặc nhãn tenant cho toàn bộ log; không có dashboard/alert được chứng minh trong nguồn. NFR-03 [Planned]: metrics tenant migration/pool/payment callback và alert lỗi; bằng chứng nhu cầu từ `src/main/java/com/company/logicstic/service/TenantDataSourceService.java :: enforcePoolLimit`.
