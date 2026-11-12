# Setup and audit report — LogisticsX TMS / PostgreSQL 16 / v53 backlog

**Date:** 2026-11-05 (Asia/Ho_Chi_Minh)  
**Current status (2026-11-05, refreshed after the user's completion instruction):** TASK-01 and TASK-13 are DONE/approved=true; TASK-13 acceptance is limited to its existing review evidence and criteria. TASK-02, TASK-04, TASK-05, TASK-22, and TASK-28 remain BLOCKED. TASK-28 clean regression wrapper passes 167 suites/960 tests including 273 PostgreSQL methods, but frontend Vitest has 9 failures and staging/restore evidence is unavailable. No task is IN_PROGRESS and 21 remain TODO. `us_logisticsx` remains untouched.

## 1. Discovery

- Workspace/backend: /home/vumoi/logictics_api (Spring Boot/Maven project at root).
- Frontend: sibling /home/vumoi/logictics-app, React 18/TypeScript/Vite.
- Tenant migrations: src/main/resources/db/migration/tenant/; registry migrations: src/main/resources/db/migration/registry/.
- Task pack: workspace .codex-handoff/; source copy remains Codex_LogisticsX_v53_28_Tasks/.codex-handoff/.
- Selected target: us_logisticsx. Local .env database logistics is a reference comparison only.
- Root databse.md contains schema-only SQL for us_logisticsx; previous logistics dump is preserved under .codex-handoff/backups/.

## 2. Task coverage

- 28 task IDs/cards/evidence paths are present exactly once; no missing/duplicate task identified.
- All 54 dependency edges resolve, are acyclic, and follow ordering constraints. Priority, goal, scope, validation, acceptance and evidence fields exist.
- Current TASKS.json counts: DONE=2 (TASK-01, TASK-13), READY_FOR_REVIEW=0, IN_PROGRESS=0, BLOCKED=5 (TASK-02, TASK-04, TASK-05, TASK-22, TASK-28), TODO=21. TASK-01 and TASK-13 are approved; TASK-04 needs a financial-history policy; TASK-05 needs Load/Trip POST idempotency policy; TASK-02 needs split/order policy and runtime trigger ownership; TASK-22/28 need performance/staging evidence.
- TASK-13 scope was corrected to public.employment_contracts; historical V47 migration filename retains its prior wording.
- Dependency-valid serial order and per-task current-state/gap/risk/test summary are in EXECUTION_PLAN.md and TASK_COVERAGE.md. Five tasks are BLOCKED; TASK-13 is DONE/approved=true by the user's latest instruction, limited to its reviewed audit/evidence.

## 3. Database comparison and V54

- us_logisticsx is PostgreSQL 16.15 with successful tenant Flyway history through V53; V54 is source-present and absent from target history.
- Target/reference have 109 public tables, 232 foreign keys and 347 indexes with matching name sets. Eight check definitions and one partial index differ in catalog hashes/text renderings, but inspected literal/status sets and NOT VALID markers match; no semantic difference observed in those nine definitions.
- Target has 78 triggers/54 functions versus reference 74/49. Target-only triggers: trg_deactivate_prior_driver_policies, trg_deactivate_prior_policies, trg_trip_auto_seed_stops, trg_trip_driver_assign_auto_fill. Target-only functions: public.lower(bytea), trg_auto_deactivate_prior_policies(), trg_auto_fill_assignment_miles(), trg_auto_seed_trip_stop(), trg_deactivate_prior_driver_policies_fn().
- scripts/seed_trip_stops.sql (TEST-ONLY) accounts for three target trigger groups and the payroll guard replacement. The extra driver-policy trigger and lower(bytea) have unknown repository provenance. Preserve all objects.
- Runtime payroll guard permits active=true to active=false; V14/source configuration services use append-only versions. Intent is NEEDS_BUSINESS_DECISION.
- V54 adds and backfills employee_type for every employee, then adds NOT NULL/check/index. Target has required role columns but lacks employee_type/check/index/history. Structurally compatible with observed V53 columns, but it updates every employee; legacy classification was not verified and migration was not run.
- Employee entity already requires employee_type; Hibernate ddl-auto=validate. Compose defaults SPRING_FLYWAY_ENABLED=false; application.yml otherwise defaults Flyway true. Effective container override unknown.
- Full trigger behavior and migration risks are in EXECUTION_PLAN.md and evidence/TASK-01.md.

## 4. Architecture and workflow findings

- Backend includes controller/service/repository/entity layers, Spring transactions, optimistic versions on core operational/financial entities, SecurityConfig/Lark auth, optional tenant JWT context, tenant routing and separate tenant/control transaction managers.
- Frontend includes routes and screens for Load, Trip, Dispatch, Driver, Truck, Invoice, Settlement, Payroll and AI.
- Existing Load/Trip/Stop, financial, driver/fleet, AI and tenant implementations were found. The backlog is treated as proposed optimization work, not proof of missing functionality.
- Source-level API gap: backend Document API exposes list/get/delete; frontend upload/download callers expect POST /api/documents and GET /api/documents/{id}/download. LoadException entity/repository exists without service/controller/API; UI explicitly says backend is pending.
- No representative performance baseline/p95 was collected. No performance gain is claimed.
- Test harnesses: Java JUnit/Spring + PostgreSQL Testcontainers; isolated V54 migration test passed 2/2. Latest JDK 21 clean regression wrapper passed 167 suites/960 tests/273 PostgreSQL methods with 0 failures/errors/skips; Flyway validated/applied all 54 migrations only on disposable PostgreSQL 16.15. Frontend build and lint passed; Vitest ran 1,494 tests with 1,485 passing and 9 failing. Playwright was not run. See `evidence/TASK-28.md` and the dated results snapshot.

## 5. Validation results

- Read-only PostgreSQL catalog query completed inside BEGIN READ ONLY / ROLLBACK; read server/catalog metadata, Flyway history, employee column metadata and trigger/function definitions. No business rows queried.
- `python3 .codex-handoff/scripts/validate_backlog.py` — PASS, exit 0; latest counts are recorded in the task snapshot below.
- `python3 .codex-handoff/scripts/next_task.py` — exit 0, empty output. No task is selectable: all independent candidates remain BLOCKED; downstream dependencies are not DONE/approved.
- TASK-13 command: `TEST_DB_URL=jdbc:postgresql://127.0.0.1:1/test_database_unreachable TEST_DB_USERNAME=test_only TEST_DB_PASSWORD=test_only JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw -o -Dtest=DriverProfileCredentialsPostgresTest,EmployeeTypeMigrationPostgresTest,DriverProfileServiceTest,EmploymentContractServiceTest,DriverExpiryStatusCalculatorTest,EmployeeServiceDriverTypeTest test` — BUILD SUCCESS; 27 tests, 0 failures/errors/skips. Testcontainers used isolated PostgreSQL 16.15 and migrated its test schema to V54.
- Earlier TASK-01 metadata/catalog inspection used read-only transactions and did not query business rows. No query, migration, DDL, or backfill was run against `us_logisticsx`; no Git/GitHub command was used.
- GitNexus context unavailable due index/runtime storage-version mismatch; source/catalog fallback was used; no index rebuild or Git operation.

## 6. Files updated for setup, audit, and execution

- .codex-handoff/TASKS.json — TASK-01 and TASK-13 DONE/approved=true; TASK-13 acceptance is limited to the existing review evidence; scope uses employment_contracts.
- .codex-handoff/TASKS.md and TASKS.csv — mirrors refreshed for TASK-01 and TASK-13 acceptance.
- .codex-handoff/tasks/TASK-13.md — scope corrected to employment_contracts.
- .codex-handoff/evidence/TASK-01.md — read-only database/source/V54 evidence and limits.
- .codex-handoff/PROJECT_MAP.md — current architecture, API/schema drift and status.
- .codex-handoff/EXECUTION_PLAN.md — audit findings, decision gates, serial order and task summaries.
- .codex-handoff/TASK_COVERAGE.md — per-task current state, gap, dependency, source surface, risk, acceptance/tests.
- .codex-handoff/SETUP_REPORT.md — current setup/audit outcome and 2026-11-05 TASK-28 regression refresh.
- .codex-handoff/DECISIONS.md — setup decisions, audit gates, and task execution decisions.
- `.codex-handoff/evidence/TASK-13.md` — source/API/migration audit and 27-test result; `DriverProfileCredentialsPostgresTest.java` — two focused PostgreSQL/API assertions.
- `.codex-handoff/evidence/TASK-28.md` and `TASK-28-test-results-20261105.txt` — latest focused/full backend and frontend results, passing wrapper/baseline, isolated DB boundary, and remaining staging gate.
- TASK-28 modified only test harness/fixtures in `LogicsticApplicationTests.java`, `ai/AiOpenApiTest.java`, `ai/AiSecurityContractTest.java`, `integration/MultiTenantStartupPostgresTest.java`, `integration/LarkEmployeeMappingPostgresTest.java`, and added `integration/MessagingAuthorizationPostgresTest.java`. The unordered UUID assertion in `TripStopRelationshipPostgresTest.java` was corrected because PostgreSQL UUID ordering differs from Java UUID comparison; TASK-02 semantics remain blocked and unchanged.

No production business source, Flyway migration, runtime database schema/data, frontend source or dependencies were changed. TASK-28 changed only backend test classes and related evidence/configuration; all test writes used isolated disposable databases.

## 7. Next review and continuation gate

- TASK-13 is DONE/approved=true based on the user's latest instruction after review of its source audit, PII controls, unique profile upsert, expiry behavior, and 27-test evidence. This does not approve V54 deployment or other tasks.
- TASK-02, TASK-04, TASK-05, TASK-22, and TASK-28 remain BLOCKED by the decision/environment and test gates documented in their evidence.
- `python3 .codex-handoff/scripts/next_task.py` currently returns empty output; every downstream task depends on a task that is not DONE/approved. Do not force a new IN_PROGRESS task.
- `us_logisticsx` is still an unclassified V53 target; V54 source migration has only been tested on disposable databases. Target trigger/payroll object owners and financial-history policy remain unresolved.

## 8. Final status

**PARTIALLY_COMPLETED.** Backlog: DONE=2, READY_FOR_REVIEW=0, BLOCKED=5, TODO=21, IN_PROGRESS=0. TASK-13 was accepted within its existing technical scope. TASK-28 clean regression wrapper passes 167 suites/960 tests with 273 PostgreSQL methods and zero failures/errors/skips. Frontend Vitest still has 9 failures and staging/restore rehearsal is unavailable. Five independent tasks are blocked; no dependency-valid next task can be selected. `us_logisticsx` schema/data and production logic were not changed. Performance telemetry and runtime V54 rollout remain unresolved.

