# Evidence TASK-04 — Audit xóa cascade và lifecycle dữ liệu

- **Status:** READY_FOR_REVIEW; approved=false; dependency TASK-01 is DONE and approved=true.
- **Scope:** customers, loads, invoices, payments, documents; audit source and FK/trigger deletion behavior.
- **Target safety:** `us_logisticsx` was queried only through system catalogs inside `BEGIN; SET TRANSACTION READ ONLY; ... ROLLBACK;`. No business rows were selected, inserted, updated, or deleted there.
- **Approval:** no migration, trigger/constraint change, source change, or task acceptance is claimed.

## Files and metadata inspected

- `.codex-handoff/tasks/TASK-04.md`, `reference/BASELINE.md`, TASK-01 evidence, `PROJECT_MAP.md`, `TASK_COVERAGE.md`, and `EXECUTION_PLAN.md`.
- `CustomerService`, `LoadService`, `InvoiceService`, `PaymentService`, `DocumentService` and their delete controllers; `Customer`, `Load`, `Invoice`, `Payment`, and `Document` entities.
- Tenant migrations V1, V9, V25–V27, and V38 for relevant FKs, invoice protection and payment history protection.
- `PaymentIntegrityTest` and full-suite Surefire reports; no direct deletion regression test was found for Customer, Load, Invoice, or Document parent/child cascades.
- Selected runtime PostgreSQL catalog: 72 FK definitions touching the cascade closure rooted at customers/loads/invoices/payments/documents and 9 non-internal triggers on the closure; catalog definitions were read only.

## Verified implementation and DB behavior

- `CustomerService.delete` checks existence then calls `customerRepository.deleteById`; Customer has no JPA child collection to mediate the DB cascades.
- `LoadService.delete` blocks deletion when audited pickup-business-date history exists; otherwise it calls `loadRepository.deleteById`.
- `InvoiceService.delete` locks the row and rejects if `invoice_purpose` is non-null or `InvoiceStatus.countsAsRevenue()` is true. Revenue statuses are ISSUED, SENT, PARTIALLY_PAID, and PAID.
- `PaymentService.delete` always returns `PAYMENT_DELETE_FORBIDDEN`; V38 also has a database trigger rejecting physical payment deletion, and payment command events reference payments with `ON DELETE RESTRICT`.
- `DocumentService.delete` checks existence and physically deletes. Document references use a mixture of `SET NULL`, `NO ACTION`/RESTRICT, and `CASCADE`; documents tied to a Load have `load_id ON DELETE CASCADE`.
- Runtime/source FK graph includes `customers → loads CASCADE`, `customers → invoices CASCADE`, and `loads → invoices CASCADE`. Load deletion also cascades to documents, events, exceptions, condition reports, tracking links, and AI load gaps. Shipment costs, accessorial charges, tax assessments, and trip stops include restrictive FKs that can abort deletion. Rated invoices protect their line items and billing history; payments reference invoices with NO ACTION and payment history is restrictive.
- `protect_rated_invoice_history()` from V26 rejects invoice deletion only when `OLD.invoice_purpose IS NOT NULL`. This is narrower than `InvoiceService.requireEditable`, which also protects revenue-bearing status values.

## Isolated deletion/rollback test

- Environment: verified local `codex-remediation-e16cd177d2ba`, label `logisticsx.disposable=true`, loopback-only PostgreSQL 16.15; database `codex_task28_regression_20261105143444`, Flyway V54. No persistent target was used.
- Test runner: Python invoked `docker exec -i codex-remediation-e16cd177d2ba psql -U <container-user> -d codex_task28_regression_20261105143444 -X -v ON_ERROR_STOP=1 -At` with a single transaction. It inserted two uniquely keyed dummy customers, one `ISSUED` legacy invoice with `invoice_purpose=NULL`, one unrelated `DRAFT` invoice, deleted only the first customer, queried only those four dummy IDs, then issued `ROLLBACK`.
- Actual output:

  ```text
  BEGIN
  INSERT 0 2
  INSERT 0 2
  DELETE 1
  after_delete|financial_customer=0|financial_invoice=0|control_customer=1|control_draft=1
  ROLLBACK
  psql exit: 0
  ```

- This confirms the DB-level Customer cascade deleted an `ISSUED` legacy invoice and bypassed the direct `InvoiceService.delete` status guard. The unrelated control customer/draft invoice survived the scoped delete. The transaction rolled back; no test fixture persisted.
- An initial fixture attempt manually supplied `invoices.number`; PostgreSQL rejected it because the column is `GENERATED ALWAYS AS IDENTITY`. The failed psql session closed and rolled back. The successful retry omitted `number` so PostgreSQL generated it.

## Business impact and required decision

- **Confirmed risk:** customer deletion can erase issued financial history when an invoice is legacy-shaped (`invoice_purpose IS NULL`) and has no other restrictive reference. A Load deletion has the analogous path to invoices and attached documents. Direct invoice API deletion is blocked by service status checks, but parent cascades bypass that service.
- Existing direct behavior for drafts, reference clearing, and customer/load cascade may be relied upon by callers. Changing these to restrict/archive or adding DB-level guards is a persistent business-policy/DDL change. The task contract requires the migration proposal to be approved before implementation; no such specific approval is present.
- Recommended candidate for review: align database protection with `InvoiceService.requireEditable` for all revenue-bearing statuses so a parent cascade cannot bypass it; decide whether API parent deletion should return a conflict or use an archive workflow. Review Customer/Load cascades to documents and retain existing payment and rated-invoice protections. Do not remove any existing trigger/constraint or rewrite history.
- Rollback: N/A for audit/test because there were no source/schema edits; the disposable fixture transaction rolled back. Any future migration needs a separately reviewed forward/rollback plan before implementation or runtime execution.
- Reviewer result: source/catalog audit and isolated behavior test complete; independent/human acceptance is not claimed.
- **BLOCKED:** request explicit approval of the protection/archive policy and migration plan before changing FKs/triggers or delete services. The overall regression suite also has the TASK-28 baseline failures recorded in `evidence/TASK-28.md`.
- Next: leave TASK-04 BLOCKED; TASK-05 was blocked because Load/Trip create replay semantics are unspecified; TASK-02 is active because it depends only on accepted TASK-01.

## Follow-up — LoadEvent source-reference retention, 2026-11-07

- Source review: `LoadEventView` exposes `tripId`, `tripStopId`, `actorId`, and `documentId`; `LoadTimelineService.toEventView` reads those values. `TripService`, `EmployeeService`, and `DocumentService` have hard-delete paths. V55 currently uses `ON DELETE SET NULL` for the four optional LoadEvent references, so deleting a referenced object retains the event row but clears its audit attribution.
- User confirmed there is no current rolling overlap with an older binary or external SQL/report consumer of pre-V12 CamelCase audit columns. No audit-column compatibility bridge is needed for this rollout.
- **Proposed forward-fix for review:** V56 replaces the four optional LoadEvent FK delete actions with `ON DELETE RESTRICT NOT VALID`. This preserves currently valid event references and blocks parent deletion while an event points at them. `NOT VALID` leaves legacy orphan UUIDs untouched and does not require a full-table validation scan during rollout; PostgreSQL still enforces the FK for new/changed rows and referenced-parent deletes. Existing FK constraints must be replaced in a transactional forward migration, without editing V1–V55.
- **API impact:** existing hard-delete endpoints may now return the established 409 `RESOURCE_IN_USE` response for Trip, Stop, Document, or Employee records referenced by LoadEvent. No route or response shape change is proposed.
- **Disposable test plan:** migrate a fresh PostgreSQL 16.15 database through V56; upgrade a V54 fixture containing valid and orphan event references; assert the migration preserves orphan UUIDs, new invalid references fail, source deletes are rejected, event UUID links remain intact, and Flyway validation succeeds.
- **Rollback:** PostgreSQL rolls back the constraint replacement if the migration transaction fails. After successful V56, application rollback remains possible while the stricter FK stays in place; restoring `SET NULL` would reintroduce audit loss and is not a safe rollback. Any policy reversal must be a separately approved forward migration after an immutable snapshot/archive design is accepted. No production database operation is part of this plan.
- The user skipped the sanitized tenant snapshot. Therefore real-tenant orphan status and deployment data-shape are still unknown. TASK-04 remains **BLOCKED**, `approved=false`; no V56 file was retained or run pending approval of this specific delete-policy plan.


## Implementation follow-up — V56, 2026-11-07

- This section supersedes the preceding proposed-only/no-file status, which records the state before the user approved the specific V56 plan.

- The user explicitly approved the V56 delete-policy plan. Added `src/main/resources/db/migration/tenant/V56__retain_load_event_reference_history.sql`; V1–V55 were not edited.
- V56 replaces the four V55 optional LoadEvent FKs (`trip_id`, `trip_stop_id`, `document_id`, `actor_id`) using `ON DELETE RESTRICT NOT VALID`. Existing event IDs are not rewritten or validated. PostgreSQL checks new/changed references and blocks deletion of any referenced parent. Existing orphan IDs remain untouched for a separate tenant-data audit.
- The migration changes existing hard-delete outcomes for referenced Trip, TripStop, Document, and Employee rows: the established database conflict mapping returns HTTP 409 `RESOURCE_IN_USE`. Event response shape and columns remain unchanged. User confirmed no rollout overlap with old binaries or external SQL/report consumers of pre-V12 CamelCase audit columns.
- Added a disposable PostgreSQL rollback test that migrates a clean database to V55, removes the next expected constraint to induce a V56 failure after the first replacement, and verifies PostgreSQL rolled back the first replacement (`SET NULL` restored) and Flyway has no V56 history row. The successful upgrade test also validates all 56 migrations and checks legacy orphan UUID retention, referenced-parent delete rejection, successful deletion of unreferenced Trip/Stop/Document/Employee controls, new invalid FK rejection, and `validate()`.
- Test command: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw -f pom.codex-tests.xml -Dtest=V55HistoryMigrationPostgresTest,MultiTenantStartupPostgresTest,TenantMigrationLocationsTest,ProtectedParentDeleteTest,ShipmentCostSourceIdempotencyTest,DatabaseDeleteConflictTest clean test` — **BUILD SUCCESS, 16 tests, 0 failures, 0 errors, 0 skipped**. Clean compilation included 662 main and 183 test sources. The temporary POM excluded only the pre-existing, untracked `RestApiStandardizationContractTest.java`, whose unrelated compile errors prevent compiling the complete test tree. Testcontainers used PostgreSQL 16.15; tenant migration tests validated/migrated through V56. The deliberately broken tenant case logged its expected failure and passed its assertion.
- Package command: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw package -Dmaven.test.skip=true` — **BUILD SUCCESS**; test execution explicitly skipped by this packaging command. The independent clean test command above is the test evidence.
- Initial temporary POM generation produced invalid `ns0:project`; Maven stopped before compilation. The temporary POM was regenerated with Maven's default namespace and the final clean test command passed. The temporary POM has been removed.
- Rollback plan: if V56 migration itself fails, PostgreSQL transaction rollback restores all four prior constraints and Flyway records no successful V56. If application deployment is rolled back after V56 succeeds, keep the stricter FKs; old code can continue using the same schema, but referenced hard-deletes remain restricted. Reverting to `SET NULL` would again erase audit attribution and requires a separately approved forward migration. No production/shared database was migrated.
- Actual tenant `flyway_schema_history`, FK names/actions, and existing orphan references remain unverified because the requested sanitized V54/V55 snapshot was skipped. This is a deployment gate; no claim is made about applied versions or tenant row state. GitNexus impact remains `UNKNOWN` due index format mismatch (42 vs 40); direct source/reference search was used. `TASK-28` remains BLOCKED for owner-confirmed staging and tenant data verification.
- Status is **READY_FOR_REVIEW**, not DONE; `approved=false`. Independent review and human acceptance are still required.
