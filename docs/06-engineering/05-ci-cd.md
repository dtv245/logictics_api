# CI/CD và build image

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | CI/CD và build image |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Implemented] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

GitHub Actions chạy trên pull_request và push main; Python unittest rồi isolated PostgreSQL 16/Flyway zero skips, upload log/manifest. `.github/workflows/backend-remediation.yml`. Docker multi-stage build JDK → JRE; image build skip tests vì gate nằm ở CI; runtime USER 1001. `Dockerfile`. [Unverified] Không có pipeline deploy production trong workflow được phép.
