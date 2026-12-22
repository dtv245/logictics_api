# Quy tắc secure coding

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Quy tắc secure coding |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Planned] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

1. Route mới phải có capability matcher và HTTP authorization test; SEC-04 [private].
2. Mọi ID lồng phải kiểm tra parent và tenant ở service; bằng chứng mẫu: `src/main/java/com/company/logicstic/service/cost/ShipmentCostEngine.java :: requireCostForUpdate`.
3. Lệnh tài chính phải có idempotency, lock/audit và concurrent test; mẫu: `src/main/java/com/company/logicstic/service/billing/PaymentService.java :: create`.
4. Secret không có fallback production; upload phải kiểm tra size/type/path; xem [03-findings](03-findings.md).
5. Không log token/PII; giữ CORS explicit allowlist và sanitize lỗi theo `src/main/java/com/company/logicstic/config/SecurityConfig.java :: corsConfigurationSource`, `src/main/java/com/company/logicstic/exception/GlobalExceptionHandler.java`.
