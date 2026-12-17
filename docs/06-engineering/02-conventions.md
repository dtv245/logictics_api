# Quy ước triển khai

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Quy ước triển khai |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Package theo controller/service/repository/entity/dto/mapper, thêm nhóm integration, ai, config. `src/main/java/com/company/logicstic`. DTO request/response qua controller; entity mapping qua JPA, MapStruct ở mapper. `pom.xml :: mapstruct`. Tiền và tỷ lệ phải dùng BigDecimal; ngoại lệ hiện tại:

| Vị trí | Vi phạm precision | Bằng chứng |
|---|---|---|
| Driver ranking | revenue và on-time percent chuyển sang double để tính score | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: getRanking` |
| AI dispatch tool | deliveryCost BigDecimal chuyển double | `src/main/java/com/company/logicstic/ai/dispatch/tool/AiDispatchToolRegistry.java :: deliveryCost` |
| AI dispatch evidence | driverPayEstimate chuyển double để tính payUtility ratio | `src/main/java/com/company/logicstic/ai/dispatch/evidence/DispatchEvidenceService.java :: ratio` |
| AI dispatch DTO | expectedMarginRatio dùng Double | `src/main/java/com/company/logicstic/ai/dispatch/dto/AiDispatchDtos.java :: RunRequest` |

Rounding theo [BR-CALC](../01-business/04-business-rules.md). Exception theo `src/main/java/com/company/logicstic/exception/GlobalExceptionHandler.java`. [Unverified] Không có quy ước commit enforced trong nguồn code/CI.
