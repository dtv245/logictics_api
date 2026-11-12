# LogisticsX test and migration safety strategy

## Database boundary

- Never run a test, migration, backfill, or benchmark against `us_logisticsx` or any database whose environment and ownership are not confirmed.
- PostgreSQL integration tests must use a new `codex_*` database on an explicitly verified disposable PostgreSQL 16 server bound only to `127.0.0.1`, or a per-test Testcontainers instance.
- Set `DB_URL`, `TASK_DB_URL`, and, when using the `test` profile, `TEST_DB_URL` to that disposable database. Set the corresponding user/password variables through the process environment; do not place credentials in reports or command output.
- `application-test.yml` now requires explicit `TEST_DB_URL`, `TEST_DB_USERNAME`, and `TEST_DB_PASSWORD`. Missing values must fail startup; no persistent database default is permitted.
- Do not use the default Docker Compose database or the historical `us_logisticsx_test` name as test infrastructure without separately proving isolation.

## Test layers and evidence template

For each task, select only the layers relevant to its acceptance criteria and record exact results in `evidence/TASK-XX.md`.

| Layer | Purpose | Required evidence |
|---|---|---|
| Unit / H2 smoke | Pure business rules, validation, DTO/API contracts; H2 is not a PostgreSQL substitute | Command, Java version, test count, failures/errors/skips |
| PostgreSQL integration | Constraints, triggers, transaction boundaries, tenant routing and query semantics | Disposable server identity, PostgreSQL version, fresh `codex_*` DB, Flyway range, command and Surefire result |
| Migration simulation | Clean install and supported upgrade prefix, data fixtures, constraints/indexes, application startup validation | Source migration checksums, baseline/target version, fixture classes, Flyway output, preservation checks |
| Concurrency / idempotency | Competing commands, retry behavior, locks and duplicate prevention | Number of workers/attempts, persisted invariant, transaction result, test output |
| Performance | Representative workload, query count/plans, latency and resource cost | Dataset shape, warm-up/sample protocol, p50/p95, query plan, before/after values and write-cost observation |
| Packaged smoke | Start the exact built artifact with safe profiles and verify health/auth/API contracts | Artifact hash, profile, disposable DB identity, routes checked, shutdown result |

Evidence must distinguish `PASS`, `FAIL`, `NOT RUN`, `ASSUMPTION`, and `NEEDS_BUSINESS_DECISION`. A build or test command that has not completed is never PASS. Do not convert a failing or skipped test into a pass by weakening its assertion or removing coverage.

## Migration staging checklist

Mark every item `PASS` with evidence or leave it `BLOCKED`; do not deploy while any required item is blocked.

- [ ] Environment owner confirms this is the intended staging database and not production.
- [ ] PostgreSQL major version, baseline Flyway history, migration checksums, runtime triggers/functions, and schema drift are inventoried.
- [ ] Backup/PITR point exists and a restore has been verified in an isolated environment.
- [ ] Migration has run on a disposable copy with representative edge-case fixtures and application schema validation.
- [ ] Backfill row counts, classification rules, lock duration, index build time, and expected storage impact are measured without reading production business rows.
- [ ] Old and new application versions are tested against the migration boundary; inserts made by old code retain correct business classification.
- [ ] Rollback or forward-fix procedure is approved by the database/application owners and preserves newly written data.
- [ ] Smoke, authorization, tenant isolation, financial invariants, and operational lifecycle checks pass after migration.
- [ ] Monitoring, stop conditions, evidence location, and the responsible operator are recorded.

## V54 review — `employees.employee_type`

V54 adds `employee_type` with an `OFFICE_STAFF` default, updates every employee based on `tenant_roles.normalized_name`, makes the column non-null, adds an allowed-value check and creates an index. The isolated migration test verifies driver/office/null-role fixture behavior and the value constraint on PostgreSQL 16.15.

This migration has no safe automatic down migration after application writes begin: dropping the new column loses classification values. Recovery therefore requires a verified pre-change backup/PITR restore or a separately approved forward-fix that preserves new values. The default may classify driver rows created by an older application version as office staff; that deployment compatibility question is unresolved. Do not apply V54 to `us_logisticsx` or another persistent database without environment confirmation, representative staging data, an approved recovery plan, and explicit rollout authorization.

## Current verification snapshot (2026-11-05)

- Isolated `EmployeeTypeMigrationPostgresTest`: 2 tests, 0 failures, 0 errors, 0 skipped; fresh Testcontainers PostgreSQL 16.15, Flyway baseline 53 to 54.
- Full clean Maven regression on JDK 21 and a new `codex_*` database: 950 tests, 2 failures, 9 errors, 0 skipped. See `.codex-handoff/evidence/TASK-28.md` for the failing suites and exact command.
- No separately identified staging application/database is available in this workspace. The staging checklist is therefore not complete and TASK-28 cannot be accepted as DONE.
