# Roadmap 4 tuần và readiness

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Roadmap 4 tuần và readiness |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Planned] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Đề xuất to-be 4 tuần, ước lượng theo ngày công dev/QA; phụ thuộc Q-01/Q-02/Q-03 trước khi đổi hành vi. Bằng chứng backlog từ [02-tech-debt-register](02-tech-debt-register.md) và [10-open-questions](../01-business/10-open-questions.md).

| Tuần | Việc theo thứ tự phụ thuộc | Ước lượng | Đầu ra |
|---|---|---:|---|
| 1 | [Planned] BA chốt driver/payment/ranking; auth/tenant test baseline | 5–8 ngày công | Q-01..03 được quyết định |
| 3 | [Planned] BigDecimal ranking, state transition tests, migration preflight | 6–10 ngày công | Domain regression |
| 4 | [Planned] SBOM/SCA, capacity test N tenant, drill runbook | 6–9 ngày công | Release evidence |

## Sẵn sàng production

- [ ] Chốt BA questions [10-open-questions](../01-business/10-open-questions.md).
- [ ] Secret không có default deploy [03-findings](../05-security/03-findings.md).
- [ ] CI PostgreSQL pass trên HEAD [05-ci-cd](../06-engineering/05-ci-cd.md).
- [ ] Tenant migration/capacity drill [03-runbook](../07-operations/03-runbook.md).
- [ ] Security scan, upload/IDOR/race tests [03-findings](../05-security/03-findings.md).

Trạng thái hiện tại: [Unverified] vì không có evidence deploy/CI của HEAD trong vòng tạo tài liệu.

Các hạng mục bảo mật chưa khắc phục: [private].
