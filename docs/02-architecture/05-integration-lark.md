# Tích hợp Lark/Feishu

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Tích hợp Lark/Feishu |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Authorize/login → callback POST → JWT nội bộ: `src/main/java/com/company/logicstic/integration/lark/auth/LarkAuthController.java`, `src/main/java/com/company/logicstic/integration/lark/auth/LarkAuthService.java`, `src/main/java/com/company/logicstic/integration/lark/auth/OAuthStateService.java`, `src/main/java/com/company/logicstic/integration/lark/auth/EmployeeIdentityService.java`, `src/main/java/com/company/logicstic/integration/lark/auth/InternalTokenService.java`, `src/main/java/com/company/logicstic/integration/lark/auth/LarkAuthenticationFilter.java`.

Bitable sync load/driver và trạng thái: `src/main/java/com/company/logicstic/integration/lark/base/LarkBaseController.java`, `src/main/java/com/company/logicstic/integration/lark/base/LarkSyncController.java`. Event webhook có security, inbox, dedup/retry: `src/main/java/com/company/logicstic/integration/lark/event/LarkEventController.java`, `src/main/java/com/company/logicstic/integration/lark/event/LarkEventDispatcher.java`. Cấu hình: [01-configuration-reference](../07-operations/01-configuration-reference.md). [Unverified] Chưa kiểm tra tích hợp live.
