# Evidence TASK-13 — Chuẩn hóa hồ sơ tài xế

- **Result:** DONE / approved=true by the user's latest instruction to finish the remaining tasks, interpreted as acceptance of this already-reviewed TASK-13 result.
- **Baseline confirmed:** Source migrations through V54; `us_logisticsx` remains PostgreSQL 16.15 / Flyway V53 from accepted TASK-01 audit. No business rows were read for this task and no query or migration was run against `us_logisticsx`.
- **Dependency:** TASK-01 DONE / approved=true.
- **Business outcome:** Existing source already has employee-owned driver profiles, certifications, and employment contracts. No production implementation rewrite was justified. One PostgreSQL/API regression assertion was added for one-profile-per-employee upsert, plus an expired-certification API mapping assertion.

## Verified source and schema

- `Employee.employeeType` is a string enum with `OFFICE_STAFF` default. Driver queries use this explicit type; the service creates drivers with `DRIVER` and avoids deriving driver status from an arbitrary role name.
- `DriverProfile.employee` is `@OneToOne`; `DriverCertification.employee` and `EmploymentContract.employee` are `@ManyToOne`. V46 `ux_driver_profiles_employee_id` is a unique index, and the two sensitive profile identifiers have unique HMAC indexes. The application upsert loads the existing employee profile and locks the employee row before saving.
- Profile identifiers are encrypted and indexed by keyed HMAC. Ordinary profile responses mask national ID and tax code. Cleartext is restricted to ADMIN-sensitive endpoints with `Cache-Control: no-store`; driver self routes resolve the authenticated employee and reject cross-driver access.
- Certifications and employment contracts validate their dates and retain records on deactivate (`status=inactive` / `active=false`); the API does not hard-delete those histories. Expiry is calculated in configured `Asia/Ho_Chi_Minh` date context and maps past expiry dates to `EXPIRED`.
- Actual table name is `employment_contracts`; V47 migration filename preserves historical “driver_contracts” wording.
- V54 adds `employees.employee_type`, backfills from normalized DRIVER role, makes it non-null, limits values to `OFFICE_STAFF`/`DRIVER`, and adds an index. The current Employee entity and driver queries expect this column. A V53 runtime is therefore not schema-compatible with current source until V54 is separately reviewed and safely deployed. V54 was applied only to disposable Testcontainers/minimal PostgreSQL fixtures for tests; it was not applied to `us_logisticsx`.

## Files inspected

- Entity/service/controller/repository/DTO/mapper: `Employee`, `EmployeeType`, `DriverProfile`, `DriverCertification`, `EmploymentContract`, `DriverLicense`, `DriverInsurance`; `EmployeeService`, `DriverProfileService`, `DriverCertificationService`, `EmploymentContractService`, `DriverLicenseService`, `DriverInsuranceService`; corresponding controllers, repositories, request/view DTOs and mappers; `SecurityConfig`.
- Migrations: V45, V46, V47, V54.
- Tests: `DriverProfileCredentialsPostgresTest`, `DriverProfileServiceTest`, `EmploymentContractServiceTest`, `DriverExpiryStatusCalculatorTest`, `EmployeeServiceDriverTypeTest`, `EmployeeTypeMigrationPostgresTest`.
- Task/baseline inputs: TASK-13 contract, accepted TASK-01 evidence, `.codex-handoff/reference/BASELINE.md`, source schema migrations.

## Files modified

- `src/test/java/com/company/logicstic/integration/DriverProfileCredentialsPostgresTest.java` — after a second profile PUT, asserts there is still one row for the employee and the same profile ID remains; adds API test that a past-dated certification is returned as `EXPIRED`.
- `.codex-handoff/evidence/TASK-13.md` — this evidence.
- `.codex-handoff/evidence/TASK-13-test-results-20261105.txt` — concise aggregate/classes snapshot parsed from the final Surefire XML reports.
- No entity, service, controller, migration, schema, runtime database, or frontend source was changed.

## Tests actually run

Initial baseline before the new regression assertions:

```text
TEST_DB_URL=jdbc:postgresql://127.0.0.1:1/test_database_unreachable TEST_DB_USERNAME=test_only TEST_DB_PASSWORD=test_only JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw -o -Dtest=DriverProfileCredentialsPostgresTest,EmployeeTypeMigrationPostgresTest,DriverProfileServiceTest,EmploymentContractServiceTest,DriverExpiryStatusCalculatorTest,EmployeeServiceDriverTypeTest test
```

- BUILD SUCCESS; 26 tests, 0 failures, 0 errors, 0 skipped.
- The explicit datasource placeholder points to an unreachable loopback port. Testcontainers dynamically supplied its own isolated PostgreSQL 16.15 databases for integration and migration tests.

After adding the one-profile and expired-certification assertions, the same command was rerun:

- BUILD SUCCESS; 27 tests, 0 failures, 0 errors, 0 skipped.
- `DriverProfileCredentialsPostgresTest`: 16 tests; `EmployeeTypeMigrationPostgresTest`: 2; `DriverProfileServiceTest`: 3; `EmploymentContractServiceTest`: 2; `DriverExpiryStatusCalculatorTest`: 2; `EmployeeServiceDriverTypeTest`: 2.
- Disposable PostgreSQL migration integration created a V53-shaped fixture, applied V54, and verified driver/office/null-role backfill, default, check constraint and index. The Spring integration database migrated source V1–V54 and Hibernate validation passed.
- No test used `us_logisticsx` or the persistent local PostgreSQL container.

## Review and limitations

- **Acceptance checks:** Existing update endpoint reuses its profile ID and leaves exactly one profile row; duplicate national ID returns 409; profile PII is encrypted at rest/masked in normal views; non-ADMIN cleartext access is forbidden; ADMIN sensitive response is no-store; self routes use the authenticated driver; an expired certification API response is `EXPIRED`.
- **Tenant isolation:** This integration class disables tenant routing and proves driver-level self authorization within one synthetic tenant. Cross-database tenant routing is not established by this task’s tests.
- **GitNexus:** Impact on the changed test class/method returned `risk: UNKNOWN`, zero resolved callers, index three commits behind. Direct `rg` search found no source reference to the test class; tests are discovered by JUnit/Surefire. No production symbol was changed.
- **Business/API impact:** No endpoint, role, status, or persistence behavior changed. The added tests only assert existing behavior.
- **Performance:** Not a performance task; no performance claim made.
- **Migration/data risk:** V54 contains a backfill and changes runtime schema. It has isolated fixture tests only and remains unapplied to the unclassified V53 target. No rollback was performed or required in target; Testcontainers cleaned up its test database.
- **Remaining risks:** Cross-tenant integration coverage is not present here. Operational rollout still requires V54 deployment planning, backup/restore validation, and separate explicit approval. The user accepted the existing TASK-13 evidence/criteria as recorded below; this does not approve operational rollout.
- **Reviewer result:** Independent QA subagent review (AI) found no issues in the two test additions or evidence. That AI review is technical evidence only; the user acceptance recorded below is the approval used for this task's DONE state.
- **User acceptance (2026-11-05):** In response to the open gate requesting acceptance or specific corrections, the user instructed: “hoàn thành nốt các task còn lại cho tôi”. This is recorded as acceptance of the existing TASK-13 evidence and acceptance criteria only. It does not authorize V54 on `us_logisticsx`, cross-tenant rollout, or any other task's approval.
- **Next task:** `next_task.py` remains empty because TASK-02/04/05/22/28 are independently BLOCKED; downstream tasks are not eligible until their dependencies are DONE/approved and all safety/decision gates are met.
