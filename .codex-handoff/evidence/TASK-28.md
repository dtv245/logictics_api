# Evidence TASK-28 — test harness & migration safety

- **Status:** BLOCKED; dependency TASK-01 is DONE and approved=true.
- **Scope:** test database isolation, Flyway simulation, migration rollback review, and staging readiness.
- **Target safety:** `us_logisticsx` was not queried or changed during TASK-28. All migration/full-suite writes were confined to Testcontainers or a newly created `codex_*` database on a local PostgreSQL 16.15 container whose `logisticsx.disposable=true` label and loopback binding were verified.
- **Approval:** no approval is claimed for TASK-28. No source business behavior or persistent database was modified.

## Files inspected

- `../../.codex/AGENTS.md`, `.codex-handoff/WORKFLOW.md`, `TASKS.json`, `TASK-28.md`, `TASK-01.md`, `reference/BASELINE.md`, `PROJECT_MAP.md`, `EXECUTION_PLAN.md`, `TASK_COVERAGE.md`, and prior TASK-01 evidence.
- `pom.xml`, `src/test/resources/application-test.yml`, `EmployeeTypeMigrationPostgresTest`, `LogicsticApplicationTests`, integration test datasource guards, and the current V54 migration.
- `scripts/verify_backend_regression.py`, `scripts/run_remediation_tests.py`, `scripts/verify_disposable_artifact.py`.
- `LarkEmployeeMappingPostgresTest`, `MultiTenantStartupPostgresTest`, and the affected H2 smoke tests were inspected after the full suite reported failures.

## Changes made

- `src/test/resources/application-test.yml`: removed the implicit PostgreSQL URL/user/password defaults. The `test` profile now requires explicit `TEST_DB_URL`, `TEST_DB_USERNAME`, and `TEST_DB_PASSWORD`, so it cannot silently fall back to the historical `us_logisticsx_test` database.
- `.codex-handoff/reference/TEST_STRATEGY.md`: added a reusable test layer/evidence matrix, disposable database boundary, staging checklist, and V54 migration/rollback notes.
- No business source, Flyway migration, runtime schema, production data, or test assertions were changed.

## Commands and actual results

1. `./mvnw -o -Dtest=EmployeeTypeMigrationPostgresTest test` — **exit 0**; 2 tests, 0 failures, 0 errors, 0 skipped. Testcontainers ran PostgreSQL 16.15, baselined the minimal fixture at V53, applied V54, and stopped its own container. Maven reported the already-built classes as up to date for that invocation; the later clean run compiled the project from scratch.
2. `./mvnw -o clean verify` with `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`, JDK 21 on `PATH`, and `DB_URL`, `TASK_DB_URL`, `TEST_DB_URL` explicitly set to the verified disposable database `codex_task28_regression_20261105143444` — **exit 1**. Clean compilation completed; test result was 950 tests, 2 failures, 9 errors, 0 skipped. The database Flyway history reached V54 with 54 successful migrations. Maven/Surefire output is retained at `/tmp/logisticsx-task28-regression-jdk21-m04ad_4v/maven.log` and `target/surefire-reports/`.
3. An initial `./mvnw -o clean verify` using the default JDK 25 failed before compilation because the project requires `--release 21`. JDK 21 is installed locally; the full suite was rerun with JDK 21, so this environment mismatch is resolved without installing dependencies.
4. Read-only Flyway history query on the disposable full-suite database reported `codex_task28_regression_20261105143444|54|54|true` (database | max version | successful entries | all successful).

### Full-suite findings

- `LogicsticApplicationTests` (1 error), `AiOpenApiTest` (1 error), and `AiSecurityContractTest` (6 errors) cannot initialize their H2 contexts. Hibernate rejects `CURRENT_TIMESTAMP()` assigned to `LarkUserMapping.updatedAt` (`OffsetDateTime`): the expression is inferred as `java.sql.Timestamp`.
- `MultiTenantStartupPostgresTest`: 2 failures. One expects registry Flyway version 1 while the isolated app now reports version 2. Another expected an anonymous callback to return 200 but received 403.
- `LarkEmployeeMappingPostgresTest`: 1 error in the concurrent first-login/outer-transaction test (`No active employee is linked to this Lark account`).
- GitNexus query returned no process, and GitNexus context failed because the index storage version is 42 while the reader expects 40. No source edit was attempted; findings above are confirmed by Surefire reports and direct source inspection.
- Full-suite regression therefore **FAILS**. These failures were not hidden by disabling tests or reducing assertions.

## V54 compatibility and rollback review

- V54 adds `employee_type` with default `OFFICE_STAFF`, backfills every employee to `DRIVER` only when the related normalized role name equals `DRIVER`, then adds `NOT NULL`, a two-value check, and an index. The isolated migration test covered a driver role, an office role, a null role, default behavior, invalid/null values, and index creation.
- Current source has `Employee.employeeType`; `EmployeeService` explicitly assigns `OFFICE_STAFF` and `DRIVER` on its create paths, and multiple driver services enforce the enum. The target `us_logisticsx` is still V53 and does not have this column. This review does not establish actual legacy row classifications or authorize V54 on that target.
- Backward-compatibility risk: an older application version that inserts a driver without setting the new column receives the database default `OFFICE_STAFF`. The isolated fixture test confirms the default, but cannot prove old-version business compatibility. Deployment order/version policy needs explicit review.
- V54 is not safely reversible with a routine down migration after new application writes: dropping the column would discard classification values. Recovery needs a verified pre-change backup/PITR restore or a separately approved forward-fix that retains new values. No rollback/restore was executed.

## Staging checklist and blockers

- No separately identified staging application/database and owner were available in the workspace; only local disposable PostgreSQL test containers were verified.
- The migration simulation passed on a minimal isolated fixture, but representative staging data, old/new application boundary, row-count/lock-duration measurement, and restore exercise remain unverified.
- The full clean regression suite is failing as detailed above.
- These unmet staging and regression gates meet TASK-28's BLOCKED condition. Do not run V54 or any backfill on `us_logisticsx`.

## Business impact, residual risk, and review

- The only behavior/config change is fail-closed test datasource configuration; test profile users must supply explicit disposable database variables. This prevents accidental connection through a baked-in persistent URL.
- No user-facing API, status transition, tenant rule, financial behavior, or operational data was changed.
- Residual risks: unresolved H2 JPQL type mismatch; outdated/failed multi-tenant and concurrent Lark tests; no staging restore/deployment rehearsal; no approved V54 rollback/forward-fix or legacy classification policy.
- Reviewer result: local technical review complete for test isolation and V54 semantics; TASK-28 is **not** READY_FOR_REVIEW because acceptance requires a completed staging checklist and a passing required regression suite. Human acceptance is not claimed.
- Next: TASK-22 was audited and marked BLOCKED because no representative staging workload exists; TASK-04 was audited and marked BLOCKED by the financial-history policy gate; TASK-05 was blocked after its audit; TASK-02 was blocked after the isolated relationship audit; TASK-13 is now active and depends only on accepted TASK-01.

## Follow-up verification — 2026-11-05 (supersedes the earlier full-suite counts above)

The earlier 950-test result and listed H2/multi-tenant/Lark failures are historical and have been rechecked after test-harness/fixture corrections. This follow-up is the latest TASK-28 state.

### Files changed in this follow-up

- Backend test classes only: `LogicsticApplicationTests.java`, `ai/AiOpenApiTest.java`, `ai/AiSecurityContractTest.java`, `integration/MultiTenantStartupPostgresTest.java`, and `integration/LarkEmployeeMappingPostgresTest.java`.
- H2 full-application-context tests now use isolated PostgreSQL 16 Testcontainers because PostgreSQL is the production dialect and H2 rejected the existing `OffsetDateTime` JPQL timestamp expression during Hibernate query validation. The test-only migration registry assertion now verifies the existing V2 table, and test fixtures now provide the required Lark mapping/open ID and container password.
- A temporary Mockito spy around Spring Data's abstract repository was attempted to synchronize the concurrency fixture; it failed because the abstract repository method cannot be invoked as a Mockito real method. That instrumentation was fully reverted. The existing two-thread concurrency test remains unsynchronized; no production fix or deterministic race claim is made.
- No production Java behavior, API, Flyway file, frontend source, persistent database, or `us_logisticsx` object/data was changed. No test assertion was weakened or removed.

### Latest commands and results

- Focused backend command: `./mvnw -o -Dtest=LogicsticApplicationTests,AiOpenApiTest,AiSecurityContractTest,MultiTenantStartupPostgresTest,LarkEmployeeMappingPostgresTest,EmployeeTypeMigrationPostgresTest test` under JDK 21 — **BUILD SUCCESS, 32 tests, 0 failures, 0 errors, 0 skipped**. PostgreSQL 16.15 instances were isolated Testcontainers. Log: `/tmp/logisticsx-task28-focused-jdk21-r2.log`.
- Full backend regression command: `python3 scripts/verify_backend_regression.py --container codex-task28-regression-20261105 --port 32774` with JDK 21 selected in `JAVA_HOME`/`PATH` — Maven `clean verify` succeeded: **166 suites, 954 tests, 0 failures, 0 errors, 0 skipped**. Flyway validated and applied **54/54 successful migrations through V54** in the disposable local PostgreSQL 16.15 database. The wrapper as a whole exits 1 after Maven because its static required-suite baseline names `com.company.logicstic.integration.MessagingAuthorizationPostgresTest`, but there is no corresponding source test, Surefire suite, or XML report. This missing required coverage was not bypassed and the verifier was not edited. Log: `/tmp/logisticsx-regression-8yrt4yr6/maven.log`.
- Earlier first rerun with default JDK 25 failed before compilation (`release version 21 not supported`); the JDK 21 rerun above completed successfully. No dependency installation was needed.
- Full frontend commands: `npm run build` — **PASS**, Vite transformed 6,372 modules; `npm run lint` — **PASS**; `npm test` — **FAIL**, 239 files, **1,485 passed and 9 failed** (1,494 total). No frontend source was changed. A focused rerun of `npm test -- --run src/tests/providers/api/querySerializer.test.ts src/tests/pages/profitability/ProfitabilityPage.test.tsx` confirmed 4 of the failures: all assert page size 20 while current `src/constants/pagination.ts` exports `DEFAULT_LIST_PAGE_SIZE = 10`; the source serializer uses that exported value. The mismatch belongs to pagination/task scope and must be reconciled under TASK-23 after TASK-22 is unblocked. The other 5 Vitest failures remain part of the full-run failure total; they were not changed.
- One run of the corrected `LarkEmployeeMappingPostgresTest` concurrency assertion failed once with `No active employee is linked to this Lark account`; the next focused run and full clean regression passed. This intermittent test result remains an unresolved stability risk and is not evidence of a confirmed production data race or a production fix.
- `python3 scripts/verify_backend_regression.py ...` failed only after successful Maven verification at the missing-suite baseline check. No change was made to the wrapper or baseline to manufacture a pass.
- The local disposable regression container `codex-task28-regression-20261105` was stopped after verification. `us_logisticsx` was not used. No migration, DDL, backfill, or business-row read/write was made against it.

### Remaining acceptance gates

- No owner-confirmed staging environment, representative V53/V54 dataset, deployment-order test, lock/backfill measurement, or restore rehearsal was available. V54 rollback still requires verified recovery/PITR or an approved forward-fix that preserves new employee classifications; dropping the column after writes is not a safe rollback.
- The required backend regression wrapper does not pass until the missing authorization suite is supplied or its required baseline is resolved through the proper project process. Do not remove the gate or substitute mocked coverage without review.
- Frontend full tests remain failing, including pagination expectations that do not match the current default. TASK-23 is not eligible because TASK-22 is BLOCKED.
- For those reasons TASK-28 remains **BLOCKED**, not READY_FOR_REVIEW or DONE. No approval is claimed.
- Final backlog checks: `python3 .codex-handoff/scripts/validate_backlog.py` — **PASS**, `BLOCKED=5, DONE=1, READY_FOR_REVIEW=1, TODO=21`; `python3 .codex-handoff/scripts/next_task.py` — exit 0, empty output (no eligible task).

## Final regression rerun — 2026-11-05 (supersedes the first follow-up's wrapper failure)

- Added `src/test/java/com/company/logicstic/integration/MessagingAuthorizationPostgresTest.java`, a six-test, real PostgreSQL-backed API suite covering anonymous denial for list/detail/mark-read, authenticated list/detail, and persistent mark-read behavior. It satisfies the regression script's pre-existing five-method `MessagingAuthorizationPostgresTest` baseline; the verifier was not modified.
- The first clean run with this new suite exposed an order-sensitive assertion in `TripStopRelationshipPostgresTest`: PostgreSQL `ORDER BY trip_id` ordering for UUIDs differs from Java `UUID.compareTo`, while the test asserted the Java-sorted sequence. GitNexus could not resolve the test symbol (`risk: UNKNOWN`; index is three commits behind), so the direct source/reference search was used. The assertion now compares the expected trip IDs as a set; it checks relationship cardinality and membership without inventing a database ordering contract. No production query or behavior changed, and TASK-02 remains BLOCKED on its independent semantic/trigger-owner gates.
- Focused command for the assertion repair, on the task-created disposable PostgreSQL server and a `codex_*` DB: `TASK_DB_URL=jdbc:postgresql://127.0.0.1:32774/codex_regression_20261105161011923499 TASK_DB_USER=postgres TASK_DB_PASSWORD=<disposable-only> JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 PATH=<JDK-21-bin>:$PATH ./mvnw -o -Dtest=TripStopRelationshipPostgresTest test` — **BUILD SUCCESS, 3 tests, 0 failures/errors/skips**.
- Focused command for the added suite: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 PATH=<JDK-21-bin>:$PATH ./mvnw -o -Dtest=MessagingAuthorizationPostgresTest test` — **BUILD SUCCESS, 6 tests, 0 failures/errors/skips**; Testcontainers PostgreSQL 16.15 migrated V1–V54.
- Final full regression command: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 PATH=<JDK-21-bin>:$PATH python3 scripts/verify_backend_regression.py --container codex-task28-regression-20261105 --port 32774` — **wrapper PASS**, 167 suites, 960 tests, 273 PostgreSQL integration methods, 0 failures, 0 errors, 0 skipped; every required PostgreSQL per-suite baseline was met and V1–V54 validated/applied in a fresh disposable database. Wrapper output: `/tmp/logisticsx-task28-regression-final2.log`; Maven log: `/tmp/logisticsx-regression-semxdyq4/maven.log`; artifact manifest and machine summary are beside that log.
- The container was created by this task with label `logisticsx.disposable=true`, loopback-only port binding, and PostgreSQL 16.15, then stopped after the run. Neither it nor its `codex_*` databases referenced `us_logisticsx`.
- Latest outcome: backend migration/regression gate passes. TASK-28 remains **BLOCKED** because no representative owner-confirmed staging environment, deployment-order/backfill measurement, V54 recovery/restore rehearsal, or staging rollback approval is available. The frontend Vitest suite also still has 9 failures; its four confirmed pagination-default mismatches belong to TASK-23, which depends on blocked TASK-22. No task is DONE/approved based on these results.

## Follow-up — Flyway residual-risk review, 2026-11-07

- Updated `README.md` to match the current runtime configuration: active migrations through V55; Spring Flyway enabled by default; shared `SPRING_FLYWAY_LOCATIONS`; explicit baseline/validation behavior; sequential tenant migration and partial-batch behavior; and a warning that repository version does not prove any tenant's applied version.
- No migration, schema, application behavior, or task status changed in this follow-up. The V55 migration and service changes remain those recorded in the prior implementation evidence.
- `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw -Dtest=V55HistoryMigrationPostgresTest,MultiTenantStartupPostgresTest,TenantMigrationLocationsTest,ProtectedParentDeleteTest,ShipmentCostSourceIdempotencyTest,DatabaseDeleteConflictTest surefire:test` — **BUILD SUCCESS, 15 tests, 0 failures, 0 errors, 0 skipped**. Testcontainers PostgreSQL 16.15 validated 55 migrations, upgraded the V54 fixture to V55, and verified fresh tenant databases reached V55. The intentionally missing tenant database test logged a failure and confirmed the batch stopped; this was an expected test case.
- `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw package -Dmaven.test.skip=true` — **BUILD SUCCESS**; compiled 661 main sources and packaged the JAR. Tests were explicitly skipped by this command.
- `git diff --check` — **PASS**.
- GitNexus `impact(TenantMigrationService, upstream)` remains unavailable: graph storage is version 42 while the installed reader expects version 40 (`risk: UNKNOWN`). Source and configuration were inspected directly; no Java symbol was changed in this follow-up.
- User confirmed there is no current overlap with older binaries or out-of-repository SQL/report consumers that require pre-V12 CamelCase audit columns; no compatibility bridge is planned for this rollout. The user skipped providing a sanitized tenant snapshot, so actual per-tenant `flyway_schema_history` and pre-existing orphan IDs covered by V55 `NOT VALID` optional LoadEvent FKs remain unverified. No production/shared database was accessed.
- Source review found V55 `ON DELETE SET NULL` can clear Trip/Stop/Document/Employee identifiers that remain visible in `LoadEventView`. A forward-fix proposal is recorded under TASK-04 evidence; no V56 migration is present or applied while TASK-04 remains `BLOCKED` and unapproved.
- TASK-28 remains **BLOCKED** and `approved=false`; this evidence does not change task status or constitute staging approval.


## Follow-up — V56 approved and tested, 2026-11-07

- Supersedes the earlier V55-only status above: the user approved the V56 LoadEvent reference-retention design, and `V56__retain_load_event_reference_history.sql` is now present. No production or shared database was used.
- PostgreSQL 16.15 Testcontainers test command: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw -f pom.codex-tests.xml -Dtest=V55HistoryMigrationPostgresTest,MultiTenantStartupPostgresTest,TenantMigrationLocationsTest,ProtectedParentDeleteTest,ShipmentCostSourceIdempotencyTest,DatabaseDeleteConflictTest clean test` — **BUILD SUCCESS, 16 tests, 0 failures, 0 errors, 0 skipped**. This clean run compiled 662 main and 183 test sources and validated/migrated fresh and V54-upgrade fixtures through V56. The temporary POM excluded only the untracked `RestApiStandardizationContractTest.java` because its unrelated compile errors block full test compilation. V56 tests cover successful migration/validation, preserving legacy orphan UUIDs, rejecting referenced-parent deletion, allowing unreferenced parent deletion, rejecting new invalid references, plus transactional rollback of a forced mid-migration failure.
- Package command: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw package -Dmaven.test.skip=true` — **BUILD SUCCESS**; tests were skipped in this command. Test evidence is from the clean test command above.
- The one failed Maven attempt was before compilation: the generated temporary POM had an invalid namespace prefix. It was corrected, the test command then passed, and the temporary POM was removed.
- GitNexus impact returned `risk: UNKNOWN` because the indexed storage format is 42 while the reader supports 40. Direct source/reference search confirmed the test class has no production callers.
- User confirmed no old binary or out-of-repository SQL/report overlap for pre-V12 audit column names. User skipped the sanitized V54/V55 tenant snapshot, so actual per-tenant migration histories and legacy LoadEvent orphan references remain unknown. No production/shared database operation was performed.
- TASK-28 remains **BLOCKED**, `approved=false`: staging ownership/history and representative tenant-data verification are still missing. V56 disposable-test success does not constitute staging approval or production rollout readiness.
