# Execution plan — LogisticsX v53 / 28 tasks

> Historical 28-task execution snapshot. On 2026-11-07 the owner selected TASK-29 (DB-V2) as the sole active task; see `TASKS.json`, `tasks/TASK-29.md`, and `evidence/TASK-29.md` for current scope/status. TASK-05 is BLOCKED while preserving its prior evidence. The current database is still untouched.

## Current gate

- Backlog is controlled only by `.codex-handoff/TASKS.json`.
- TASK-01 and TASK-13 are `DONE`/`approved: true`. TASK-13's acceptance is attributed to the user's latest instruction to complete the outstanding tasks and is limited to its existing evidence/acceptance criteria; it does not approve V54 rollout. TASK-02, TASK-04, TASK-05, TASK-22, and TASK-28 are `BLOCKED`; 21 tasks remain `TODO`; no task is `IN_PROGRESS`. Backlog validation passes and `next_task.py` selects no task.
- TASK-01 is the only `DONE` task. TASK-28 changed the fail-closed test datasource configuration, test harness/fixtures, one unordered test assertion and handoff evidence only; TASK-05 made no source change. No production behavior, frontend source, `us_logisticsx` schema, or business data changed. Test writes were confined to isolated disposable PostgreSQL.
- The user selected `us_logisticsx` as the operational target and approved a strictly read-only TASK-01 audit. The audit is complete for review. Its schema drift, trigger provenance, and payroll semantics still block DDL, migration, data-risk tests, and dependent implementation until separately resolved.
- The audit covered all 28 contracts/dependencies and actual source/catalog. TASK-01 is accepted and `DONE`. TASK-28 isolated V54 simulation and latest clean regression wrapper pass (167 suites/960 tests; all required PostgreSQL baselines); frontend Vitest has 9 failures and staging recovery is unverified, so it remains `BLOCKED`.

## TASK-28 test and migration safety outcome

- `EmployeeTypeMigrationPostgresTest`: 2/2 PASS on isolated PostgreSQL 16.15, baseline V53 → V54.
- Focused repaired suite: 32 tests, 0 failures/errors/skips on isolated PostgreSQL 16.15; new messaging authorization API/database suite: 6/6 PASS.
- Clean full suite: `python3 scripts/verify_backend_regression.py --container codex-task28-regression-20261105 --port 32774` under JDK 21 — **wrapper PASS**, 167 suites, 960 tests, 273 PostgreSQL methods, 0 failures/errors/skips. All required per-suite baselines were met and disposable DB history reached V54.
- `TripStopRelationshipPostgresTest`: focused 3/3 PASS after replacing Java's UUID order comparison with set equality. SQL orders by PostgreSQL UUID and does not promise Java comparator order; no production query or behavior changed.
- Frontend `npm run build` and `npm run lint` pass. `npm test` runs 1,494 tests: 1,485 pass and 9 fail. Four reproducible failures are pagination default assertions (source is 10; tests expect 20); remain within TASK-23 scope, which is blocked by TASK-22.
- `application-test.yml` now requires explicit datasource variables; `reference/TEST_STRATEGY.md` records test isolation and staging gates.
- No staging owner/target or verified restore is available. V54 rollback is not a safe column drop after new application writes; it needs approved recovery/forward-fix. One Lark concurrency assertion failed once after fixture correction and passed on the next focused run and latest full regression; treat as intermittent/unresolved, not as a confirmed production fix. Frontend Vitest remains 9 failures. TASK-28 is `BLOCKED`, and `us_logisticsx` has not been migrated.
- TASK-22 was audited and is `BLOCKED`: no representative staging workload or p95/query plan baseline is available. TASK-04 is BLOCKED because the isolated test showed customer cascade can erase a legacy ISSUED invoice; the required financial-history policy and migration approval are unresolved. TASK-05 is BLOCKED: 45 targeted tests pass, but Load/Trip create retry semantics lack an API/business idempotency contract. TASK-02 has been audited and is BLOCKED by unresolved split/order semantics and the target-only Trip trigger. TASK-13 is DONE/approved=true within its existing audit/evidence acceptance; V54 rollout and cross-tenant coverage remain separate gates.

## Dependency graph

`TASKS.json` remains the machine-readable source. The graph below is generated from all 28 task records.

```mermaid
flowchart TD
  T01["TASK-01: Audit database và source code"]
  T02["TASK-02: Chuẩn hóa quan hệ Load – Trip – Stop"]
  T03["TASK-03: Thiết lập state machine cho Load, Trip, Stop"]
  T04["TASK-04: Audit xóa cascade và lifecycle dữ liệu"]
  T05["TASK-05: Toàn vẹn transaction, idempotency, optimistic locking"]
  T06["TASK-06: Chuẩn hóa tạo và xác thực Load"]
  T07["TASK-07: Lập kế hoạch Trip và sắp xếp Stop"]
  T08["TASK-08: Ngăn xung đột lịch xe"]
  T09["TASK-09: Ngăn xung đột lịch tài xế"]
  T10["TASK-10: Nguồn dữ liệu chuẩn xe đang thực hiện"]
  T11["TASK-11: Chuẩn hóa theo dõi vận chuyển"]
  T12["TASK-12: POD và exception workflow"]
  T13["TASK-13: Chuẩn hóa hồ sơ tài xế"]
  T14["TASK-14: Availability tài xế thực tế"]
  T15["TASK-15: Tối ưu điều kiện đội xe"]
  T16["TASK-16: Lịch sử đổi xe/đổi tài xế"]
  T17["TASK-17: Nguồn giá vận chuyển thống nhất"]
  T18["TASK-18: Vòng đời hóa đơn và adjustment"]
  T19["TASK-19: Thanh toán & đối soát khách hàng"]
  T20["TASK-20: Quyết toán tài xế & source cost"]
  T21["TASK-21: Payroll không trả lặp"]
  T22["TASK-22: Benchmark và tối ưu SQL"]
  T23["TASK-23: Pagination và read model cho các danh sách"]
  T24["TASK-24: AI Dispatch lọc trước, chấm điểm sau"]
  T25["TASK-25: AI bổ sung dữ liệu Load còn thiếu"]
  T26["TASK-26: SaaS tenant isolation và connection routing"]
  T27["TASK-27: Flow màn hình thống nhất end-to-end"]
  T28["TASK-28: Thiết lập test harness & migration safety"]
  T01 --> T02
  T02 --> T03
  T01 --> T04
  T01 --> T05
  T02 --> T06
  T03 --> T06
  T05 --> T06
  T02 --> T07
  T03 --> T07
  T06 --> T07
  T05 --> T08
  T07 --> T08
  T05 --> T09
  T07 --> T09
  T08 --> T09
  T02 --> T10
  T08 --> T10
  T03 --> T11
  T07 --> T11
  T10 --> T11
  T03 --> T12
  T11 --> T12
  T01 --> T13
  T09 --> T14
  T13 --> T14
  T08 --> T15
  T09 --> T16
  T10 --> T16
  T06 --> T17
  T17 --> T18
  T04 --> T18
  T18 --> T19
  T05 --> T19
  T11 --> T20
  T17 --> T20
  T20 --> T21
  T19 --> T21
  T01 --> T22
  T22 --> T23
  T08 --> T24
  T09 --> T24
  T14 --> T24
  T15 --> T24
  T17 --> T24
  T06 --> T25
  T01 --> T26
  T05 --> T26
  T03 --> T27
  T07 --> T27
  T11 --> T27
  T12 --> T27
  T18 --> T27
  T20 --> T27
  T01 --> T28
```

## TASK-01 read-only audit plan

### Objective and allowed scope

Reconcile the current database/schema with source and migrations, then record verified facts, assumptions, and data-dependent questions. Keep this audit read-only. No business code, migration, DDL, trigger/constraint change, data correction, or production operation is authorized by this plan.

### Inputs and dependencies

- Dependencies: none.
- Approval: received from the user for this read-only audit. Target: `us_logisticsx`. Execution is complete and awaiting human review.
- Remaining data-risk blocker: `us_logisticsx` is Flyway 53 but differs from the pack reference. `.env` database `logistics` matches the reference, but is not the selected operational target. The drift is documented below; no database change is proposed by this audit.

### Files and systems to inspect

- Schema: `.codex-handoff/reference/BASELINE.md`, `reference/logistics_schema_v53_2026-11-05.txt`, root `databse.md`, `src/main/resources/db/migration/tenant/`, and `src/main/resources/db/migration/registry/`.
- Runtime DB: inspect `us_logisticsx` catalog only; `logistics` is the comparison baseline, not the selected operational target. Do not log credentials or business rows.
- Drift provenance: `scripts/seed_trip_stops.sql`, `docs/ai-dispatch/00-survey-be.md`, `docs/ai-dispatch/00-source-contract-verification.md`, relevant migration functions/triggers, and any source names found by search.
- Backend flow: `Load`, `Trip`, `TripStop`, `TripDriverAssignment`, `Invoice`, `Payment`, `DriverSettlement`, `PayrollRun`, `Optimization*` entities/controllers/services/repositories, security filters/config, tenant routing, and transaction configuration.
- Frontend flow: `../logictics-app/src/router/AppRouter.tsx`, `src/pages/resourceRegistry.ts`, `src/providers/api/apiClient.ts`, and list/detail/dispatch/driver/truck/invoice/settlement/payroll pages/components.

### Audit steps

1. Confirmed the selected target identity from read-only database metadata. The target is user-selected us_logisticsx; effective runtime container overrides and environment classification were not read or inferred.
2. Compared Flyway history, public table/FK/index object sets, constraints, functions and triggers using read-only catalog metadata and schema-only reference files. Exact differences and normalization findings are recorded below and in `evidence/TASK-01.md`.
3. Traced target-only objects to checked-in migration/script/document sources where found. Unexplained provenance is marked `UNKNOWN`; no object was changed.
4. Mapped the requested entity/repository/service/controller/API/frontend flows and separated existing implementation from verified gaps and undecided behavior.
5. Mapped frontend routes/resources and the requested operational/financial screens against backend APIs, including the document upload/exception gap.
6. Wrote the discrepancy register and subsystem map, keeping V53 baseline, runtime drift and pending V54 separate.

### Required checks and acceptance

- Read-only catalog comparison for table/FK/index/trigger/function/constraint metadata; no DDL and no row-data scans on production.
- Do not run `EXPLAIN ANALYZE` or broad grouping queries on production; only consider safe plans/staging data after separate approval.
- Acceptance: evidence-backed `verified / assumption / needs-data` list, module map, exact commands/results, compatibility and rollback notes; no schema change.
- Rollback: N/A. No mutation was performed. Any future mutation needs a separate plan and approval.

### Blocked conditions and risks

- Unresolved environment ownership and trigger provenance continue to block any data-risk operation. They do not prevent this read-only audit from reaching review.
- DDL/API/financial semantic changes require a separate task plan and approval; application integration tests were not run in this audit.
- Runtime trip seeding writes synthetic trip, stop, cost, expense and document data; assignment trigger alters mileage/time values. Preserve all target objects until owner and environment are known; never test by inserting a trip here.
- The payroll immutability function differs from reference. Do not weaken/replace it or remove the trigger.

## Read-only audit findings (2026-11-05; TASK-01 complete for review)

### Verified source already present

- Load/Trip CRUD, pagination, optimistic version checks for Load and Trip, trip stops, driver assignment history, stop lifecycle APIs, and load timeline APIs exist. These are existing implementations to audit and preserve, not features to recreate.
- `TripStop` links both a Trip and a Load; the mapping and FKs allow a Load to appear in more than one TripStop. The database has no unique `(trip_id, order)` constraint. `TripDriverAssignmentRepository` contains an overlap query, but the inspected `TripExecutionService.assignDriver` path does not call it. Treat this as a confirmed code-path gap to validate with all entry points and concurrency tests in TASK-09, not as authorization to add schema now.
- Stop state transitions are implemented inline in `TripExecutionService`. `LoadTimelineService.recordEvent` accepts an event type and new status and writes the supplied Load status. Before changing either flow, enumerate all callers, current API clients, status literals, audit requirements, and transaction/locking behavior.
- Optimistic versions exist on core Load, Trip, Payment, Truck, payroll, settlement, and other mutable financial/fleet entities. Payment creation already has a locked idempotency key, canonical input hash, invoice lock, amount/currency checks, command audit, and physical-delete rejection. Invoice service already rejects edits/deletes for rated or issued financial history. Preserve these protections.
- Rating policies/snapshots, invoice billing commands/adjustment controls, shipment-cost/driver-settlement workflows, payroll workflow/payment/reconciliation, driver profiles/contracts/certifications, HOS/status, maintenance, AI dispatch, and AI load-gap flows exist in source. Task proposals must first isolate measured or behaviorally verified gaps.
- Backend tenant auth/routing is implemented through the JWT tenant filter, tenant context/routing data source, disabled fallback, and separate tenant JPA/control-plane JDBC transaction managers when tenancy is enabled. Frontend route-level access controls and tenant selection code also exist; tenant-isolation behavior remains test-required.
- Load and Trip list services use paged responses and shared pagination/sort validation. No query-plan, production p95, or representative workload evidence was collected, so no current performance defect or improvement is claimed.
- Driver profile persistence uses `employment_contracts` in entity/service/migration source (migration V47 is named for driver contracts); TASK-13's scope is corrected to the actual relation name. The `Employee` entity also requires `employee_type`, absent in target until V54.
- No `resource_reservations` table was found in the target schema or migration source. It remains a proposal in TASK-08, not an existing table.

### Runtime/schema discrepancy register

| Classification | Finding | Required treatment |
|---|---|---|
| Verified | `us_logisticsx` is PostgreSQL 16.15; latest successful tenant Flyway version is 53. V54 is absent. Target/reference have 109 public tables, 232 FKs and 347 indexes with matching name sets. | Counts and names alone do not prove definition equivalence. |
| Verified | Target has 78 triggers / 54 functions; reference has 74 / 49. Target-only triggers: `trg_deactivate_prior_driver_policies`, `trg_deactivate_prior_policies`, `trg_trip_auto_seed_stops`, `trg_trip_driver_assign_auto_fill`. Target-only functions: `public.lower(bytea)`, `public.trg_auto_deactivate_prior_policies()`, `public.trg_auto_fill_assignment_miles()`, `public.trg_auto_seed_trip_stop()`, `public.trg_deactivate_prior_driver_policies_fn()`. | Keep all objects until owner/environment/provenance is verified. |
| Verified / NEEDS_BUSINESS_DECISION | V14 and payroll services use append-new-version semantics; reference guard rejects all UPDATE/DELETE. Target guard allows `OLD.active=true → NEW.active=false` for any table that uses it, including payroll policy/profile rows. The test-only prior-policy trigger depends on this exception. | Business owner must decide whether active-version deactivation is valid; keep all guards unchanged meanwhile. |
| Verified | `scripts/seed_trip_stops.sql` is TEST-ONLY and defines `trg_auto_seed_trip_stop`, `trg_auto_fill_assignment_miles`, prior payroll policy deactivation and the payroll guard replacement. The target trip trigger selects the latest-created Load rather than a request-linked Load, creates two stops/three estimate costs/pending expense/BOL document, and sets completed/mileage fields. Assignment trigger can fill synthetic miles and replace effective time with a fixed 2026-10-01 value. | These writes are non-idempotent in several tables and may create financial/operational artifacts; do not trigger them on `us_logisticsx`. `TripService.create` itself only persists a Trip; no direct duplicate write from that method was found. The synthetic costs may overlap semantically with existing Trip-attributed shipment-cost workflows when both run, but this was not demonstrated. The additional driver-policy trigger and `lower(bytea)` lack repository provenance. |
| Verified | Catalog definition hashes differ for 8 check constraints and one partial unique index. Direct definition review showed the same allowed literals/status sets and `NOT VALID` markers; the partial index lists the same four statuses. Differences are expression rendering/casts; no semantic difference was observed in those nine definitions. | Retain this as a textual catalog diff; revisit if the database is re-exported with consistent tooling. |
| Verified | V54 adds `employees.employee_type`, backfills every employee using `tenant_roles.normalized_name`, sets NOT NULL/check, and adds `ix_employees_employee_type`. Target has the V53 prerequisites (`employees.role_id`, `tenant_roles.normalized_name`) but lacks the column, check and index; no V54 history row or partial artifacts were found. | Structurally fits the observed V53 prerequisites, but it updates every employee row and can lock/write/WAL at table scale. Do not run it here. Existing `Employee` entity already maps the missing column. |
| Verified | Existing FK cascade/restrict paths touch customer, load, invoice, payment, document, tracking, cost, and trip-stop history. | TASK-04 must map the full delete graph and financial references before proposing behavior. No data scan was performed. |
| Unknown | Environment classification/owner for `us_logisticsx`, provenance of `trg_deactivate_prior_driver_policies` and `lower(bytea)`, plus payroll active-deactivation business policy. | Treat as sensitive data; no write, mutation test, migration or trigger activation. |

## Cross-cutting verified flow and migration findings

### Business flow classification (source/migration/test inspection; runtime behavior tests not run)

| Flow stage | Classification | Source-to-API/UI trace and finding |
|---|---|---|
| Load | IMPLEMENTED_AND_VERIFIED | `Load`/`LoadRepository` → `LoadService`/`LoadRequestValidator` → `LoadController` and timeline API → React Load list/detail/create. Optimistic versioning and pagination exist; status-event validation remains an audit point. |
| Trip | IMPLEMENTED_NEEDS_IMPROVEMENT | `Trip`/repository/service/controller and React Trip list/detail exist; `TripService.create` persists Trip but does not create an explicit request-linked plan/stop set. Runtime trigger may seed synthetic records, and must not be considered normal app behavior. |
| Stop | IMPLEMENTED_NEEDS_IMPROVEMENT | `TripStop` and execution controller/service plus React stop timeline/actions support lifecycle transitions. No dedicated reorder endpoint/service or `(trip_id, order)` uniqueness constraint was found. |
| Dispatch | IMPLEMENTED_NEEDS_IMPROVEMENT | Standard assignment and AI human-in-the-loop flow exist; `TripDriverAssignmentRepository` has an overlap query not used by inspected `assignDriver` path. Full eligibility/race analysis belongs to TASK-08/09/14/15/24. |
| POD | PARTIALLY_IMPLEMENTED | POD document type/UI exists. Backend DocumentController/Service has list/get/delete, not upload/download; frontend calls POST `/api/documents` and GET `/api/documents/{id}/download`. No dedicated POD verification endpoint was found. |
| Exception | PARTIALLY_IMPLEMENTED | `LoadException` entity/repository and exception metrics exist, but no service/controller API; Load detail UI explicitly reports backend pending. |
| Invoice | IMPLEMENTED_AND_VERIFIED | Invoice/rating snapshots, issue and adjustment/billing command flow, locking/history guards and tests exist in source. Runtime tests were not executed in this audit. |
| Payment | IMPLEMENTED_AND_VERIFIED | Payment idempotency lock/hash, invoice lock, amount/currency/state checks, command audit and no-physical-delete policy exist in source/tests. Runtime tests were not executed. |
| Settlement | IMPLEMENTED_AND_VERIFIED | Cost source, settlement calculation/lines/locking/reversal paths exist in source/tests; validate source deduplication and target trigger interactions in its own approved task. |
| Payroll | IMPLEMENTED_NEEDS_IMPROVEMENT | Payroll run/payment/reconciliation and append-version configuration flows exist. Target guard semantics differ from migration/source expectations; policy deactivation is NEEDS_BUSINESS_DECISION. |

### `lower(bytea)` context

The target-only function has no located Flyway/script creation source. Existing docs record a historical `/api/customers` `lower(bytea)` failure; current `CustomerRepository.search` explicitly casts nullable `search` to `string`, so that old symptom does not prove the function is still needed. Do not remove the function or rely on it as a fix without runtime-owner review.

### Trigger interaction risk

`trg_deactivate_prior_driver_policies_fn()` updates active policies for the same driver before a new policy insert. V13 `guard_used_driver_pay_policy` rejects UPDATE/DELETE when a policy is referenced by any settlement. That means inserting a new policy can encounter a guard conflict if an older active policy is already used; exact transaction outcome is not tested, and no target write is permitted. This source/catalog interaction should be resolved in TASK-21/payroll policy review without weakening financial history guards by assumption.

## Recommended serial order

This is a dependency-valid serial order intended to establish audit/test/performance baselines before feature-level changes. The user authorized autonomous work within task scopes and safety gates; only tasks with dependencies `DONE` and `approved: true` may proceed. Each result still needs tests, evidence, review, and human acceptance before DONE. TASK-01 and TASK-13 are DONE/approved; TASK-22/28 are blocked; TASK-04 is BLOCKED by the customer-to-invoice cascade policy gate. TASK-05 is BLOCKED pending a Load/Trip POST idempotency decision. TASK-02 is BLOCKED by split/order rules and target trigger ownership. No next task can be selected until a blocker is resolved.

1. `TASK-01` — reconcile target schema and source; audit accepted. Separate baseline/drift decisions still gate data-risk work.
2. `TASK-28` — verify test harness/migration safety before later DB work; BLOCKED by frontend Vitest failures and absent staging/restore evidence. The clean regression wrapper passes 167 suites/960 tests on disposable PostgreSQL.
3. `TASK-22` — collect performance baseline only in approved staging; BLOCKED until representative staging workload exists; no production `EXPLAIN ANALYZE`.
4. `TASK-04` — map delete/cascade/history safeguards; BLOCKED pending financial-history protection/archive policy and migration approval.
5. `TASK-05` — transaction/idempotency/locking foundation; BLOCKED until Load/Trip create retry semantics are agreed.
6. `TASK-02` — Load/Trip/Stop relationship semantics; BLOCKED by split/order semantics and the target-only Trip trigger.
7. `TASK-13` — driver profile/contract ownership; DONE/approved=true after the user requested completion of the outstanding tasks; V54 deployment remains separate.
6. `TASK-13` — driver profile ownership and actual `employment_contracts` mapping.
7. `TASK-26` — tenant isolation/routing, after transaction foundation.
8. `TASK-02` — Load–Trip–Stop cardinality.
9. `TASK-03` — state transitions.
10. `TASK-06` — Load creation/validation.
11. `TASK-07` — trip plan/stop ordering.
12. `TASK-08` — truck overlap.
13. `TASK-09` — driver overlap.
14. `TASK-10` — authoritative truck projection.
15. `TASK-11` — event ordering/tracking.
16. `TASK-12` — POD/exception lifecycle.
17. `TASK-14` — driver availability/HOS.
18. `TASK-15` — truck eligibility.
19. `TASK-16` — reassignment history.
20. `TASK-17` — rated-price source/snapshots.
21. `TASK-18` — invoice lifecycle/adjustments.
22. `TASK-19` — customer payments/reconciliation.
23. `TASK-20` — settlement source cost.
24. `TASK-21` — payroll no-double-pay.
25. `TASK-23` — list/read models, measured against TASK-22 baseline.
26. `TASK-24` — AI dispatch candidate filtering after scheduling/availability/rating rules.
27. `TASK-25` — AI load gaps after Load validation.
28. `TASK-27` — end-to-end UI after operational and financial contracts stabilize.

The proposed order was checked against all 54 edges from TASKS.json: 28 unique tasks, no missing IDs, no dependency-order violation. It is intentionally serial and does not approve or start any downstream task.

## Task-by-task audit coverage

“Exists” means a corresponding implementation/data model was located; it does not mean the task is complete or proven correct. “Validate” means the task still needs its own approved contract-level tests/source trace before any change.

| Task | Verified source/schema result | Work still needed before implementation |
|---|---|---|
| TASK-01 | Read-only audit complete; user accepted; `DONE`/approved=true. | Audit accepted. Separate baseline/trigger/payroll decisions before data-risk work. |
| TASK-02 | Clean V1–V54 integration test confirms 2 Loads/1 Trip, 1 Load/2 Trips, and order swap at the relational layer. Target-only Trip trigger has unguarded synthetic side effects. | Define split/merge semantics, order uniqueness/reorder API, and target trigger ownership/intent before any schema/API/runtime change. |
| TASK-03 | Stop transitions and Load event/timeline code exist. | Enumerate legal status transitions, actor/audit fields, invalid/replayed events, and locking. |
| TASK-04 | Cascading and restrictive FKs coexist; financial references are present. | Full parent/child/trigger delete graph; preserve financial and document history. |
| TASK-05 | 45 targeted tests pass for Payment idempotency/rollback and Load/Trip version conflicts. | BLOCKED until Load/Trip POST idempotency scope is agreed. |
| TASK-06 | Load service and `LoadRequestValidator` exist; frontend form exists. | Match form → DTO → service → DB validation and warning/blocking semantics. |
| TASK-07 | Trip CRUD and stop lifecycle APIs exist; no Trip stop reorder API/service implementation was found. `reorder_stops` appears only in frontend AI type union, not executable flow. | Define and test create/merge/reorder and concurrent reorder only after TASK-02/03/06; don't count the type label as a feature. |
| TASK-08 | Truck/Trip relations exist; proposed `resource_reservations` is absent. | Establish authoritative scheduling time-window source and race-safe overlap rule before choosing any schema design. |
| TASK-09 | Assignment overlap repository query exists; inspected assignment write path does not invoke it. | Trace every assignment entry point and test concurrent, open-ended, adjacent, and switch cases. |
| TASK-10 | Truck IDs exist on Trip and Load, with truck driver projection. | Define actual source of truth and synchronization across reassignment/split flows. |
| TASK-11 | Load events and stop/trip status persistence exist. | Verify event idempotency/order and reconcile event timeline with mutable status. |
| TASK-12 | `LoadException` entity/repository and inspection CRUD exist; no exception service/controller/API found. Frontend LoadExceptionsPanel explicitly says backend blocked. Document controller/service exposes GET/list/delete only, while frontend upload/download clients expect POST/download endpoints. | Trace full client contract; POD verification/rejection/reupload/exception resolution remains partial. Resolve API mismatch and add tests before implementation. |
| TASK-13 | DONE/approved=true within the existing review evidence. `EmploymentContract` maps to `employment_contracts`; Employee/Profile is unique 1:1, certification/contract are n:1; PII access/masking, profile update cardinality and expired-certification API mapping are tested. | V54 remains unapplied to the target, and cross-database tenant integration is not covered by this test class. |
| TASK-14 | Operational status, HOS log/status entities, and trip assignments exist. | Availability freshness, time-zone/boundary rules, HOS eligibility and explanations. |
| TASK-15 | Truck, maintenance schedule and maintenance record models exist. | Verify capacity, hazmat, maintenance-window, and location-freshness filters are actually applied to dispatch candidates. |
| TASK-16 | Reassignment can retain assignment history by closing prior assignments. | Verify actor, timestamp, reason, rollback/reversal, and truck history completeness. |
| TASK-17 | Versioned customer rate policies and immutable accepted-rating snapshots exist. | Test effective-date selection, rounding, retariff behavior, and source mismatch. |
| TASK-18 | Invoice service, billing commands, adjustment chains, and financial triggers exist. | Exercise primary/supplemental/credit/rebill semantics while preserving issued immutability and cascade guards. |
| TASK-19 | Payment idempotency, invoice locking, command audit, cancel semantics, and no-delete rule exist. | Verify duplicate callbacks, reconciliation, partial balances and target trigger compatibility. |
| TASK-20 | Shipment-cost and settlement services/snapshots exist. | Validate source lineage, estimate/actual de-duplication, adjustments, and locking. |
| TASK-21 | Payroll runs/items/payments, no-payment disposition, callbacks, reconciliation and immutable artifacts exist. | Verify parallel payment, retries, completion criteria and changed target payroll guard behavior. |
| TASK-22 | No representative performance baseline or p95 evidence is available. | Collect query telemetry and before plans in approved staging only; no production `EXPLAIN ANALYZE`. |
| TASK-23 | Core Load/Trip/Invoice searches use pagination/sort patterns. | Measure N+1/query counts and stable ordering on representative data before changing read models. |
| TASK-24 | AI dispatch service, optimization policies/runs/candidates/acceptance and frontend exist. | Verify hard eligibility filters and acceptance revalidation; preserve scoring policy and deterministic behavior. |
| TASK-25 | `ai_load_gaps`/history, service, controller and UI components exist. | Verify ownership, manual approval, retry caps and safe fallback; AI must not silently change sensitive Load fields. |
| TASK-26 | Tenant JWT filter/context, datasource routing and transaction managers exist. | Cross-tenant ID guessing, inactive tenant denial, no fallback, async/thread context cleanup. |
| TASK-27 | React routes/screens exist across operations and finance. | Trace role-specific Load → Trip → Dispatch → POD → finance journey for dead ends and state-ineligible actions. |
| TASK-28 | Maven/JUnit/Postgres integration harness and frontend Vitest/Playwright config exist. | Confirm isolated test DB, migration upgrade/failure/rollback contracts and ensure tests never point at `us_logisticsx`. |

## TASK-01 audit completion and review gate

### Scope and deliverables completed

- Read-only audit of the selected `us_logisticsx` catalog, schema v53 reference, migrations V1–V54, key backend/frontend source paths, all task contracts/dependencies and test harness structure.
- Discrepancy register and subsystem/source map are in this file and `PROJECT_MAP.md`; detailed per-task coverage is in `TASK_COVERAGE.md`; reproducible evidence and limitations are in `evidence/TASK-01.md`.
- `TASKS.json` has TASK-01 `READY_FOR_REVIEW`, `approved: false`; the other 27 tasks remain TODO. No task was marked DONE.

### V54 assessment

`V54__add_employee_type_to_employees.sql` adds `employee_type VARCHAR(20) DEFAULT 'OFFICE_STAFF'`, updates every row based on `tenant_roles.normalized_name` (`DRIVER` versus office staff), then applies NOT NULL/check and an index. The target has the referenced role columns, but currently has no `employees.employee_type`, `ck_employees_employee_type`, or `ix_employees_employee_type`; V54 is not recorded in Flyway history. Therefore the migration appears structurally applicable to this observed V53 schema, but it performs a full-table backfill and no legacy row values were read to verify classifications. No V54 execution was performed against `us_logisticsx` during TASK-01. A later isolated TASK-28 simulation applied it only to disposable fixtures; see `evidence/TASK-28.md`.

The source `Employee` entity already requires `employee_type`, while Hibernate uses `ddl-auto: validate`. The default Docker Compose setting for `SPRING_FLYWAY_ENABLED` is false; `application.yml` otherwise defaults Flyway to true. Effective runtime overrides were not inspected, so deployment behavior is unknown. Starting the current entity model against this exact pre-V54 schema may fail Hibernate validation; that was not tested against the target.

### Test and acceptance status

- Read-only catalog comparisons and source-to-task checks completed. No SQL business rows were selected; no `EXPLAIN ANALYZE`, mutating integration test, migration, DDL, or data write was run.
- Backlog validator and selector are run after this document/status update. At TASK-01 completion, application tests were not run. Later TASK-28 results are reported above and do not change the read-only nature of the TASK-01 audit.
- Rollback: N/A for this read-only audit. Future V54 rollback is not a down migration: dropping the new column would lose classifications; plan a forward fix/recovery and a measured window before any approved deployment.

### Open decisions and limits

- Confirm whether `us_logisticsx` is dev/staging/production and identify owners of its runtime-only DB objects before any data-risk activity.
- NEEDS_BUSINESS_DECISION: intended deactivation semantics for immutable payroll configuration versions; V14/source say append-only, target guard and TEST-ONLY trigger permit a narrow deactivation.
- Provenance unknown for `trg_deactivate_prior_driver_policies` and `public.lower(bytea)`. Preserve both.
- The audit is complete and ready for human review. This does not approve implementation, V54, trigger changes, or any dependent task.

## Sequencing rule

Only a task whose dependencies are `DONE` and `approved: true` may be selected. The user authorized autonomous execution within task scope and safety gates. After implementation, run mandatory tests, write evidence, perform technical review, and retain the human-acceptance gate before `DONE`.
