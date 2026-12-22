# Bối cảnh hệ thống và container

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Bối cảnh hệ thống và container |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

```mermaid
flowchart LR
 Staff[Nhân sự vận hành] --> API[REST API]
 API --> Control[(Registry PostgreSQL)]
 API --> Tenant[(PostgreSQL từng tenant)]
 API --> Lark[Lark/Feishu]
 API --> External[LLM/Optimization provider]
```

Container và kết nối: `src/main/java/com/company/logicstic/tenancy/TenantDataSourceConfiguration.java`, `src/main/java/com/company/logicstic/integration/lark/auth/LarkAuthClient.java`, `src/main/java/com/company/logicstic/ai/llm/GroqLlmClient.java`. [Unverified] Topology production chưa nằm trong nguồn.
