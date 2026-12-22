# Business gaps và đề xuất to-be

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Business gaps và đề xuất to-be |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Planned] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Các mục dưới là đề xuất to-be, suy từ điểm không được code xác nhận; không phải cam kết sản phẩm.

| Ưu tiên MoSCoW | Đề xuất to-be | Cơ sở as-is |
|---|---|---|
| Must | [Planned] Chốt mô hình driver: hồ sơ do office quản lý hay driver self-service | `src/main/java/com/company/logicstic/config/SecurityConfig.java` |
| Must | [Planned] Chứng minh tenant isolation qua HTTP và multi-replica | `src/test/java/com/company/logicstic/integration/SecurityTenantApiPostgresTest.java` |
| Must | [Planned] Định nghĩa trạng thái nghiệp vụ Load/Trip/Invoice chính thức | `src/main/java/com/company/logicstic/service/load/LoadService.java` |
| Should | [Planned] Chuẩn hóa báo cáo currency và precision | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java` |
| Could | [Planned] Bổ sung runbook provider outage live | `src/main/java/com/company/logicstic/integration/lark/LarkFailurePolicy.java` |
