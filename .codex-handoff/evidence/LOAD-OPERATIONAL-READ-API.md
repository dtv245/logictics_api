# Load operational read API evidence

## Behavior added

- `GET /api/loads/dispatch-board/risk?page=1&pageSize=20` returns loads with an unresolved exception or an overdue pickup/delivery deadline, with reason codes and source fields.
- `GET /api/loads/dispatch-board/unassigned?page=1&pageSize=20` returns loads whose persisted `assigned_truck_id` is null.
- Both routes are read-only, paginated, and use the existing `/api/loads/**` roles and tenant datasource routing.
- Existing `LoadRepository`, Load CRUD, database schema, and backlog statuses were not changed.

## Files added

- `src/main/java/com/company/logicstic/controller/LoadOperationalController.java`
- `src/main/java/com/company/logicstic/dto/load/LoadOperationalRiskView.java`
- `src/main/java/com/company/logicstic/repository/LoadOperationalReadRepository.java`
- `src/main/java/com/company/logicstic/repository/OpenLoadExceptionReadRepository.java`
- `src/main/java/com/company/logicstic/service/LoadOperationalReadService.java`
- `src/test/java/com/company/logicstic/integration/LoadOperationalReadPostgresTest.java`
- `docs/load-operational-read-api.md`

## Verification

All successful commands below ran with JDK 21:

- `./mvnw -q -DskipTests test-compile` — PASS.
- `./mvnw -q -Dtest=LoadOperationalReadPostgresTest test` — PASS, 1 integration test, 0 failures/errors/skips. Used a disposable PostgreSQL 16.15 Testcontainers database; its Flyway migrations V1–V54 ran only inside that container. Verified overdue pickup, overdue delivery, open vs resolved exceptions, delivered/cancelled exclusions for deadline risk, persisted truck assignment filtering, response shape, and anonymous/dispatcher access.
- `./mvnw -q -Dtest=AiDispatchToolRegistryTest,LoadTripPersistenceBoundaryTest test` — PASS, 6 tests total, 0 failures/errors/skips. Existing AI unassigned lookup and Load repository boundary remained intact.

The first compile attempt used the default JDK 25 and failed because the project targets Java 21 (`release version 21 not supported`). Re-running with `/usr/lib/jvm/java-21-openjdk-amd64` passed.

## Review and limitations

- GitNexus CLI impact for `LoadRepository` reported CRITICAL because it has 49 direct callers. The implementation leaves that interface and its callers unchanged. The existing `findUnassigned` method's impact was LOW (one direct AI Dispatch caller); that method was also left unchanged.
- GitNexus MCP could not read its stored graph due a graph storage version mismatch; CLI impact was used. Its index is three commits behind, so existing-symbol results were cross-checked with source search.
- Risk is a current-state signal, not a predictive score. It uses only the approved rules: unresolved LoadException rows and pickup/delivery deadlines that have passed without matching completion timestamps.
- Unassigned means no assigned truck on the Load row. It does not infer assignment from Trips or driver assignments.
- The integration test used one isolated PostgreSQL database with tenancy disabled; it verifies endpoint roles and data filtering, but does not perform a cross-tenant routing test. The repository uses the same routed JPA datasource as the existing Load feature.
- Only focused backend tests were run for this addition; the full backend/frontend regression suites were not rerun.
- No `us_logisticsx` connection, migration, or production data was used or changed.

## Rollback

This change is additive and read-only. Roll back by removing the seven files listed above; no database rollback is required.
