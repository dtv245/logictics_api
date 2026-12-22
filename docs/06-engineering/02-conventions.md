# Quy ước triển khai

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Quy ước triển khai |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | commit cập nhật trang này |
| Ngày | 2026-12-23 |

## Tầng nào được dùng tầng nào

Code trong `src/main/java/com/company/logicstic` chia theo tầng. `controller`, `service` và `domain` có thêm **một** cấp nghiệp vụ, giống `dto`; `repository`, `entity` và `mapper` để phẳng. Danh sách package: [02-module-map](../02-architecture/02-module-map.md).

| Tầng | Được dùng |
|---|---|
| `controller` | `service`, `domain`, `dto` |
| `service` | `repository`, `integration`, `mapper`, `domain`, `entity`, `dto`, `tenancy` |
| `repository` | `entity`, `domain`, DTO dạng view khi query trả thẳng view |
| `mapper`, `dto` | `entity`, `domain` |
| `domain` | `common`, `exception` |

`src/test/java/com/company/logicstic/ArchitectureTest.java` làm hỏng build khi:

- controller dùng repository hoặc entity, kể cả chỉ qua `var`;
- repository, integration, mapper, dto hoặc entity gọi ngược lên service hay controller;
- domain dùng service, repository, controller, dto hoặc entity.

Test đặt cùng package với class được test. `src/test/java/com/company/logicstic/integration` chỉ chứa test đi qua nhiều tầng hoặc cần PostgreSQL.

## Định dạng và quy tắc code

CI chạy `./mvnw spotless:check checkstyle:check`, sai là hỏng build. Trước khi push, chạy `./mvnw spotless:apply checkstyle:check`.

| Quy tắc | Khi bị báo lỗi |
|---|---|
| Định dạng theo Spotless | `./mvnw spotless:apply` tự sửa |
| Không import `*`, không để import thừa | Ghi rõ từng import; import thừa thì `spotless:apply` tự bỏ |
| `if`, `else`, `for`, `while` luôn có ngoặc nhọn | Thêm ngoặc |
| Mỗi hàm tối đa 80 dòng | Tách hàm. 30 hàm cũ còn vượt được ghi tên trong `config/checkstyle/suppressions.xml`: tách xong thì xóa dòng đó, không thêm tên mới |

Chưa có công cụ kiểm tra, cần giữ khi review:

- Mỗi bean một constructor, dùng `@RequiredArgsConstructor`; test tự dựng đủ tham số.
- Đọc giờ từ bean `Clock`, không gọi thẳng `now()`.

## Dữ liệu

DTO request/response qua controller; entity mapping qua JPA, MapStruct ở mapper. `pom.xml :: mapstruct`. Tiền và tỷ lệ phải dùng BigDecimal; ngoại lệ hiện tại:

| Vị trí | Vi phạm precision | Bằng chứng |
|---|---|---|
| Driver ranking | revenue và on-time percent chuyển sang double để tính score | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: getRanking` |
| AI dispatch evidence | driverPayEstimate chuyển double để tính payUtility ratio | `src/main/java/com/company/logicstic/ai/dispatch/evidence/DispatchEvidenceService.java :: ratio` |
| AI dispatch DTO | expectedMarginRatio dùng Double | `src/main/java/com/company/logicstic/ai/dispatch/dto/AiDispatchDtos.java :: SuggestionMetric` |

Rounding theo [BR-CALC](../01-business/04-business-rules.md). Exception theo `src/main/java/com/company/logicstic/exception/GlobalExceptionHandler.java`. [Unverified] Không có quy ước commit enforced trong nguồn code/CI.
