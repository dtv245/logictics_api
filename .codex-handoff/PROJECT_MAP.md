# LogisticsX project map

## Workspace layout

- Workspace opened in this session: backend project root (`.`).
- Backend: root Maven/Spring Boot project; entry point `src/main/java/com/company/logicstic/LogisticApplication.java`.
- A second Maven/source tree exists under `bin/`; its own `AGENTS.md` is preserved. The root Dockerfile and root migration/application layout identify `.` as the workspace backend, but the running container image source provenance has not been verified.
- Frontend: sibling project `../logictics-app` (not nested under this workspace root, but readable from it). Its own `AGENTS.md`, `.codex/AGENTS.md`, and `.agents/skills/ui-design/AGENTS.md` remain in force and were not modified.
- Active handoff: `.codex-handoff/` at the backend workspace root. Source pack remains at `Codex_LogisticsX_v53_28_Tasks/.codex-handoff/` unchanged.

## Backend structure

- Stack: Java 21, Spring Boot 4.1.1, Spring MVC, Spring Data JPA, Flyway, PostgreSQL.
- Layers under `src/main/java/com/company/logicstic/`: 60 controllers, 168 services, 70 repositories, 81 entities, 147 DTO files, 23 config files, and 37 integration files. Top-level packages include `ai`, `common`, `config`, `controller`, `dto`, `entity`, `exception`, `integration`, `mapper`, `repository`, and `service`.
- Main operational endpoints include `/api/loads`, `/api/trips`, trip/stop execution under `/api/trips/{id}/...` and `/api/trip-stops/{id}/...`, `/api/trucks`, `/api/drivers`, `/api/invoices`, `/api/payments`, `/api/driver-settlements`, and `/api/payroll`.
- Authentication/authorization: `SecurityConfig` enables method security and defines role-based route policies. `LarkAuthenticationFilter` participates in authentication. When tenancy is enabled, `TenantJwtClaimFilter` reads the JWT `tenant` claim, validates/binds tenant context, and clears the thread context in `finally`.
- Tenant routing: `TenantContext`, `TenantRoutingDataSource`, `TenantDataSourceConfiguration`, `TenantJpaConfiguration`, and `TenantDataSourceService` implement tenant datasource selection. The configured registry/control URL is absent from the active local runtime, so no registry database identity is asserted.
- Transaction boundaries: services use Spring `@Transactional`. With tenancy enabled, `ControlPlaneTransactionConfiguration` exposes a primary tenant JPA transaction manager and a separate qualified Control JDBC transaction manager.
- Optimistic locking is present on core `Load`, `Trip`, `Payment`, `PayrollRun`, `PayrollRunItem`, and `DriverSettlement` entities (`@Version`).

## Frontend structure

- Stack from `../logictics-app/package.json`: React 18, TypeScript, Vite, Refine 4, React Router 6, Ant Design 5, Axios, TanStack Query 4, and Zustand.
- Runtime composition: `src/App.tsx`; routes/access boundaries: `src/router/AppRouter.tsx`; resource/page registry: `src/pages/resourceRegistry.ts`; shared transport: `src/providers/api/apiClient.ts` with `src/lib/apiClient.ts` as the shared holder.
- The tree currently contains both `src/pages/` and `src/features/`; the frontend `AGENTS.md` describes an ongoing move toward global type-based folders. Do not assume that migration is complete.
- Load list/detail, trip list/detail, dispatch, driver, truck, invoice, settlement, and payroll screens/components are present. Examples include `src/pages/tms-flow/DispatchPage.tsx`, `src/pages/drivers/DriverDirectoryPage.tsx`, `src/pages/settlements/SettlementList.tsx`, `src/pages/payroll/PayrollEntryPage.tsx`, and domain files under `src/features/{loads,trips,trucks,invoices,settlements,payroll}/`.
- Server state is provided through Refine/TanStack Query. A Zustand map store exists at `src/features/map/store/mapStore.ts`; query data should not be duplicated into client state.

## Database and migrations

- Backend source contains tenant migrations V1–V54 and registry migrations V1–V2. The active databases report Flyway V53, so V54 is present in source but unapplied there. No migration was run during this audit.
- Task pack schema reference SHA256 matches `TASKS.json` (`a37d13e0c074b01fc1e3599a57d958fee2831692d32efa1004dd10259bb69740`).
- The user selected `us_logisticsx` (the database used by the running API container) as the operational target on 2026-11-05. `.env` still points to `logistics`, which matches the task-pack schema reference; do not use it as the operational target unless the user changes that choice.
- `logistics` matches the pack reference schema after excluding pg_dump's generated `\restrict` token and trailing whitespace. Running API database `us_logisticsx` does not: both have 109 public tables, 232 FKs, and 347 indexes, but the reference has 74 user triggers/49 functions while the runtime has 78 triggers/54 functions.
- Runtime-only triggers: `trg_deactivate_prior_driver_policies`, `trg_deactivate_prior_policies`, `trg_trip_auto_seed_stops`, and `trg_trip_driver_assign_auto_fill`. Runtime-only functions: `public.lower(bytea)`, `public.trg_auto_deactivate_prior_policies()`, `public.trg_auto_fill_assignment_miles()`, `public.trg_auto_seed_trip_stop()`, and `public.trg_deactivate_prior_driver_policies_fn()`.
- `public.protect_payroll_configuration_version()` differs: target runtime permits active=true → false, while V14/reference reject all updates. Payroll configuration services append versions, so intended deactivation is NEEDS_BUSINESS_DECISION. `scripts/seed_trip_stops.sql` is TEST-ONLY and defines trip/assignment test triggers and payroll deactivation behavior. Provenance for the driver-policy trigger/function and `lower(bytea)` is unknown; preserve them.
- Migration version alone is insufficient to establish that the selected `us_logisticsx` target matches the v53 snapshot. The user approved the read-only audit; TASK-01 is now `DONE` with `approved: true`, following explicit user acceptance of the read-only audit. Schema drift remains a gate for DDL, data, trigger, constraint and migration changes.

## TASK-01 findings that affect current source compatibility

- Target employees has role_id and the other V53 columns, but no employee_type, check constraint, or employee_type index. Current Employee entity expects employee_type; V54 adds it with a full-table backfill. Target Flyway history ends at V53.
- Hibernate uses ddl-auto=validate. Docker Compose defaults SPRING_FLYWAY_ENABLED=false, while application.yml defaults it true absent an override. The effective runtime override was not inspected; starting current source against the pre-V54 schema may fail validation.
- Backend DocumentController/Service has list/get/delete endpoints. Frontend upload/download clients expect POST /api/documents and GET /api/documents/{id}/download. LoadException entity/repository exists without a service/controller/API, and the frontend explicitly displays that this backend flow is pending.
- Catalog hashes differ for eight check constraints and one partial index; direct definition review found the same allowed values/status sets and NOT VALID markers. These nine differences appear textual/cast-rendering only; no semantic difference was observed.
- Full per-task goals, dependencies, findings, candidate files, risk, acceptance and tests are in TASK_COVERAGE.md.

## Test and validation environment

- Backend: `./mvnw`, JUnit/Spring Boot test dependencies, PostgreSQL Testcontainers, `src/test/java/` and `src/test/resources/`. `application-test.yml` now requires explicit `TEST_DB_URL`, `TEST_DB_USERNAME`, and `TEST_DB_PASSWORD`; it has no persistent URL fallback.
- Frontend: `npm run build`, `npm run lint`, `npm run typecheck`, `npm run test` (Vitest), and `npm run test:e2e` (Playwright); `playwright.config.ts` is present. TASK-28 ran build/lint successfully; full Vitest had 9 failures and Playwright was not run. Four failures are a page-size default expectation mismatch (test expects 20, source currently exports 10); see TASK-28 evidence. No frontend source was changed.
- TASK-28 isolated V54 test passed 2/2; focused backend suite passed 32/32; new messaging authorization PostgreSQL suite passed 6/6; clean regression wrapper passed 167 suites/960 tests, 273 PostgreSQL methods, 0 failures/errors/skips, V1–V54 on disposable PostgreSQL 16.15. A nondeterministic UUID-order test assertion was made order-independent and its suite passed 3/3. Frontend build/lint pass; Vitest reports 9 failures (4 verified pagination-default mismatches). No test or migration used `us_logisticsx`. Staging/restore evidence is unavailable. See `evidence/TASK-28.md` and the dated result snapshot.

## Task pack groups

- Group A: database/source audit, Load–Trip–Stop relationships/state, delete lifecycle, transaction/idempotency/versioning.
- Group B: Load validation, trip planning, truck/driver scheduling, execution tracking, POD/exception flow.
- Group C: driver records, driver availability, fleet eligibility, assignment history.
- Group D: rating, invoice adjustment, customer payment, settlement, payroll.
- Group E: SQL performance/pagination, AI dispatch/load gaps, tenant isolation.
- Group F: end-to-end screens and test/migration safety.

## Read-only source-to-task audit notes (2026-11-05)

- Existing Load/Trip/Stop APIs and services include pagination, optimistic versions on Load/Trip, assignment history, stop lifecycle actions, and Load timeline events. `TripStop` has both Trip and Load references; the model is not inherently 1:1. The target has no unique `(trip_id, order)` constraint. Verify ordering and split/merge semantics before proposing a migration.
- `TripDriverAssignmentRepository` defines an overlap query, while the inspected `TripExecutionService.assignDriver` does not call it. Treat this as a suspected scheduling gap to cover with all assignment paths and concurrent tests in TASK-09.
- Stop transition logic is inline in `TripExecutionService`; `LoadTimelineService.recordEvent` writes the caller-supplied status. Audit callers, permissions, event literals, and transition contract before centralizing or changing status behavior.
- Invoice/payment/rating/settlement/payroll protection already exists, including immutable billing snapshots/commands, payment idempotency and audit, row locks, and physical payment delete rejection. Never rebuild those flows from task titles; preserve triggers and history.
- Driver profile, certification, employment contract, HOS, operational status, truck maintenance, AI Dispatch, and AI Load Gap source components exist. TASK-13 scope was corrected to `employment_contracts`, matching the actual entity/service relation; V47 migration file retains its historical driver-contract wording. TASK-08's `resource_reservations` is proposed only; no relation exists in the target schema/source migration inventory.
- List APIs use paging/sort validation in core Load/Trip flows. No p95 or query-plan baseline is available, so TASK-22 must measure in a safe staging environment before claiming a hot query or improvement.
- Database target-only trip-seed triggers can generate synthetic operational and financial records; environment classification is unknown. Do not run mutating tests or inserts against `us_logisticsx`.
- The per-task audit matrix is in `TASK_COVERAGE.md`; schema drift, evidence and serial dependency order are in `EXECUTION_PLAN.md` and `evidence/TASK-01.md`. These documents record source/catalog findings, not behavioral test PASS.

## Current task execution status (2026-11-05)

- TASK-01 is DONE/approved=true by explicit user acceptance of its read-only audit.
- TASK-02 is BLOCKED after 3 isolated V1–V54 relationship/order tests passed; split semantics, order contract, and ownership/intent of the target-only Trip trigger remain unresolved.
- TASK-04 is BLOCKED: rollback-only isolated test confirmed customer cascade can delete a legacy ISSUED invoice; financial-history policy and migration approval are required.
- TASK-05 is BLOCKED: 45 focused tests pass for payments and optimistic locking, but retry semantics for Load/Trip create require an explicit contract.
- TASK-13 is DONE/approved=true by the user's latest instruction to finish outstanding tasks, interpreted as acceptance of the existing 27-test/source-review evidence only. Mapping, PII access, uniqueness, expiry, and isolated PostgreSQL V54 behavior are evidenced; no runtime migration was performed.
- TASK-22 is BLOCKED for lack of representative staging performance telemetry; TASK-28 is BLOCKED by frontend Vitest failures and unavailable staging/restore evidence. Backend regression baseline now passes.
