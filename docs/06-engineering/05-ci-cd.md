# CI/CD và build image

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | CI/CD và build image |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Implemented] |
| Kiểm tra theo commit | commit cập nhật trang này |
| Ngày | 2026-12-23 |

GitHub Actions chạy trên pull_request và push main: Python unittest, định dạng và quy tắc code (`./mvnw spotless:check checkstyle:check`, xem [02-conventions](02-conventions.md)), rồi isolated PostgreSQL 16/Flyway zero skips; upload log/manifest. `.github/workflows/backend-remediation.yml`. Docker multi-stage build JDK → JRE; image build skip tests vì gate nằm ở CI; runtime USER 1001. `Dockerfile`. [Unverified] Không có pipeline deploy production trong workflow được phép.
