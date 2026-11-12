# Bắt đầu phát triển

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Bắt đầu phát triển |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Yêu cầu Java 21, Maven Wrapper, PostgreSQL 16 nếu chạy DB. `pom.xml :: java.version`, `docker-compose.yml :: postgres:16-alpine`.

Local nodb: `SPRING_PROFILES_ACTIVE=nodb ./mvnw spring-boot:run`; profile tắt datasource/Flyway/tenancy theo `src/main/resources/application-nodb.yml`. Chạy đầy đủ: sao chép .env.example thành .env, cung cấp DB_URL/DB_USERNAME/DB_PASSWORD và secret bắt buộc; kiểm tra database trước khi bật Flyway; `./mvnw spring-boot:run`. Nguồn cấu hình: `.env.example`, `src/main/resources/application.yml`.

Test: `./mvnw test`; suite PostgreSQL disposable: `python3 scripts/run_isolated_remediation.py`. Bằng chứng: `.github/workflows/backend-remediation.yml`, `scripts/run_isolated_remediation.py`. [Unverified] Lệnh đầy đủ chưa chạy trong lượt viết tài liệu.
