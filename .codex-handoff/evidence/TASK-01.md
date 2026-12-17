# Evidence TASK-01 — read-only database/source audit

- Date: 2026-11-05 (Asia/Ho_Chi_Minh).
- Audit result was READY_FOR_REVIEW; the user has now explicitly accepted it in the current request. Người dùng xác nhận lại ngày 2026-11-07. Status is DONE; approved=true for the audit only.
- Target: us_logisticsx, user-selected. Người dùng xác nhận lại ngày 2026-11-07. Environment classification and ownership of target-only objects remain unknown.
- Scope: read-only database metadata/catalog and source/migration/test-structure inspection. No business source, migration, schema, database rows, trigger, constraint, or task pack was modified.

## Finding classification

### VERIFIED

- The selected database reports PostgreSQL 16.15 and successful Flyway history through V53; V54 is absent.
- Target/reference table, FK and index name counts, runtime-only trigger/function names, changed payroll guard, and employee_type absence were established from metadata/catalog and migration/source inspection.
- Backend/frontend implementation paths and missing document/exception API operations were established by source inspection; no runtime HTTP behavior is claimed.
- All 28 task records/cards/evidence files exist; 54 dependency edges resolve and are acyclic.
- No application, migration, trigger or data write was performed.

### ASSUMPTION

- No unresolved assumption was used to justify a source or database change. This audit makes no implementation or runtime-correctness claim from schema names, UI type literals, or migration descriptions alone.

### NEEDS_DATA / NEEDS_BUSINESS_DECISION

- Environment classification and owner for us_logisticsx; provenance/owner for the extra driver-policy trigger/function and public.lower(bytea).
- Existing employee role rows would be needed to validate V54 backfill classifications; no such rows were read.
- Whether payroll active configuration deactivation is a valid business exception.
- End-to-end HTTP behavior for document upload/download and exception endpoints; source showed a mismatch, but HTTP tests were not run.

## Backlog coverage

- TASKS.json contains exactly TASK-01 through TASK-28, each unique; all 28 task cards and evidence files exist.
- All dependency IDs resolve; 54 edges are acyclic and obey ordering. Priorities, goals, scopes, validation, acceptance and evidence fields are present.
- TASK-01 has no dependencies and is now DONE/approved=true following explicit user acceptance. Người dùng xác nhận lại ngày 2026-11-07. Other 27 tasks remain TODO.
- Recommended serial order and per-task goal/current state/gap/dependency/risk/acceptance/test summary: EXECUTION_PLAN.md and TASK_COVERAGE.md.
- TASK-13 scope corrected in TASKS.json and tasks/TASK-13.md to employment_contracts. V47's migration filename retains its historical wording, but its SQL creates public.employment_contracts.

## Database evidence and safety

Read-only metadata query used the command:

    docker exec -i logistics-postgres psql -X -v ON_ERROR_STOP=1 -U postgres -d us_logisticsx

SQL was bounded by BEGIN READ ONLY and ROLLBACK. It read current database/version, latest Flyway history, employees column metadata, and pg_trigger/pg_proc definitions. No business table rows were selected.

Observed:
- Database us_logisticsx; PostgreSQL 16.15; latest successful tenant Flyway versions V53, V52 and V51. V54 is absent from history.
- Target has 78 user triggers and 54 non-system functions; reference has 74 triggers and 49 functions.
- Target-only triggers:
  - trg_deactivate_prior_driver_policies on driver_pay_policies → trg_deactivate_prior_driver_policies_fn.
  - trg_deactivate_prior_policies on payroll_policy_versions → trg_auto_deactivate_prior_policies.
  - trg_trip_auto_seed_stops on trips → trg_auto_seed_trip_stop.
  - trg_trip_driver_assign_auto_fill on trip_driver_assignments → trg_auto_fill_assignment_miles.
- Target-only functions:
  - public.lower(bytea), immutable SQL wrapper around lower(convert_from(...)).
  - trg_auto_deactivate_prior_policies(), trg_auto_fill_assignment_miles(), trg_auto_seed_trip_stop(), trg_deactivate_prior_driver_policies_fn().
- Among same-name functions, protect_payroll_configuration_version() differs. Common trigger definitions have matching catalog hashes. The extra driver-policy trigger/function and lower(bytea) have no located migration/script provenance.
- Target and reference have 109 public tables, 232 foreign keys and 347 indexes with matching object-name sets. Catalog hashes differ for 8 checks and one partial unique index. Direct definition review showed same allowed literals/status values, NOT VALID markers and four partial-index status literals; no semantic difference observed for those nine textual differences.
- No EXPLAIN ANALYZE, business-data scan, SQL mutation, DDL, migration, or test Trip was run.
- An early metadata probe failed with a SQL quoting error (column public does not exist) and performed no operation; a corrected read-only catalog query succeeded.

## Payroll drift and business decision

V14__add_multi_jurisdiction_payroll_framework.sql defines protect_payroll_configuration_version() as an immutable UPDATE/DELETE guard. PayrollConfigurationService appends a later version instead of mutating the prior one. Existing CostLedger tests assert configuration edits/deletes fail, but do not specify active-version deactivation.

Target function permits OLD.active=true to NEW.active=false on any guarded row with such fields, including payroll policy/profile rows. TEST-ONLY scripts/seed_trip_stops.sql defines a prior-policy deactivation trigger depending on that exception.

- Source/migration evidence supports append-new-version as the default intended behavior.
- Whether deactivating an active policy/profile is a valid exception is NEEDS_BUSINESS_DECISION.
- No guard/trigger was changed or exercised.

The target-only driver-policy trigger deactivates other active policies on insert. V13 protect_used_driver_pay_policy() rejects UPDATE/DELETE if a policy is referenced by a settlement. A policy insert may therefore hit a guard conflict if it tries to deactivate a settlement-referenced policy. The interaction is source/catalog-derived; no target write was attempted and the actual runtime result is unverified.

## Trip trigger behavior and duplicate-data risk

scripts/seed_trip_stops.sql labels its automation TEST-ONLY. It accounts for trip stop seeding, assignment mileage/time mutation, prior payroll policy deactivation and payroll guard replacement, but not the extra driver-policy trigger.

The target AFTER INSERT trips trigger:
- Sets completed_at and synthetic loaded/empty/actual miles on the new Trip.
- Selects the most recently created Load rather than a request-linked Load.
- Creates two pickup/delivery stops, three random-ID APPROVED/MANUAL/ESTIMATE shipment costs, one pending expense using a fixed UUID, and one random-ID dummy BOL document.
- The fixed expense uses ON CONFLICT(id) to reset only status; conflict recovery does not retarget trip/load references.
- Stop, cost and document inserts have no idempotency guard. New Trips can create repeated synthetic artifacts. The inspected TripService.create only persists the Trip and does not itself create these records, so direct duplicate creation by that method was not found. Existing shipment-cost workflows can also write Trip-attributed costs; duplicate/overlap with the trigger estimates is a potential when both paths are used, but was not demonstrated with a runtime write.

The BEFORE INSERT trip assignment trigger fills null actual_miles from planned_miles or synthetic 450 and can replace null/future effective_from with fixed 2026-10-01. Inspected application assignDriver sets effective time/planned miles but actual_miles remains null. Do not test Trip/assignment insertion on us_logisticsx.

## V54 assessment

V54__add_employee_type_to_employees.sql:
1. Adds employee_type VARCHAR(20) DEFAULT 'OFFICE_STAFF'.
2. Updates every employees row: DRIVER when tenant_roles.normalized_name equals DRIVER after trim/uppercase, OFFICE_STAFF otherwise.
3. Applies NOT NULL and a two-value CHECK, then creates ix_employees_employee_type.

Target has employees.role_id and tenant_roles.normalized_name, but information_schema lists 23 employee columns and no employee_type. No V54 check/index or history row was found. V54 is structurally applicable to observed V53 prerequisites but performs a full-table UPDATE; table-scale lock/write/WAL impact must be considered. Legacy classification accuracy cannot be verified without reading rows. V54 was not run.

Current Employee entity requires employee_type and an index. application.yml uses Hibernate ddl-auto=validate and defaults Flyway enabled true, while docker-compose.yml defaults SPRING_FLYWAY_ENABLED to false. Effective runtime overrides were not inspected. Starting current source against this pre-V54 schema may fail Hibernate validation; that was not tested. EmployeeTypeMigrationPostgresTest exercises V54 in a disposable PostgreSQL 16 fixture; it was inspected, not run.

No down migration exists. Dropping employee_type after a future backfill would lose classifications; any approved deployment needs forward-fix/recovery planning and a controlled window. This audit authorizes none.

## Source-to-task and frontend findings

- Load: entity/repository/service/validator/controller, paging, optimistic @Version and React list/detail/create exist. Timeline records caller-supplied status; transition rules require TASK-03.
- Trip: entity/service/controller, @Version and React list/detail exist. TripService.create persists Trip; explicit request-linked stop planning/reorder was not found in the inspected APIs.
- Stop: TripStop and TripExecutionService/controller support lifecycle actions; no unique (trip_id, order) constraint or dedicated reorder endpoint was found.
- Dispatch: standard assignment and AI human-in-the-loop/optimization exist. TripDriverAssignmentRepository has an overlap query not called by the inspected assignDriver path.
- POD/exceptions: POD document type and frontend panels exist. LoadException entity/repository and inspection CRUD exist, but no exception service/controller/API was found; LoadExceptionsPanel says backend pending. DocumentController/Service exposes list/get/delete; frontend upload/download calls POST /api/documents and GET /api/documents/{id}/download. This is a source-level API mismatch; no HTTP test was run.
- Invoice/payment/settlement/payroll: services, APIs, financial guards and test sources exist. Payment has idempotency, invoice locking and command audit; invoice edit/delete guards preserve rated/issued history. Tests were not executed.
- Tenant auth/routing, driver profiles/contracts/certifications/HOS, fleet maintenance, AI Dispatch and AI Load Gaps have source models/services/UI. Eligibility, security and concurrency remain test-required.
- CustomerRepository currently casts nullable search to string; historical docs record a lower(bytea) error, but that does not establish that target-only public.lower(bytea) is currently required.

## Test harness and tool limits

- Backend: Java 21/Spring Boot 4.1.1/Maven, JUnit/Spring, PostgreSQL Testcontainers. V54 has a disposable PostgreSQL 16 test. Frontend has Vitest and Playwright config/scripts.
- No application test, build, integration test, migration, DDL or mutating operation was run.
- GitNexus context was unavailable due index/runtime storage-version mismatch; graph query returned no usable flow. Source/catalog fallback was used; no index rebuild/Git operation.
- No secrets were read or written to reports.

## Commands and validation

- Read-only catalog session: docker exec -i logistics-postgres psql -X -v ON_ERROR_STOP=1 -U postgres -d us_logisticsx; query wrapped in BEGIN READ ONLY / ROLLBACK.
- python3 .codex-handoff/scripts/validate_backlog.py — final result recorded in SETUP_REPORT.md.
- python3 .codex-handoff/scripts/next_task.py — final result recorded in SETUP_REPORT.md; no eligible task until dependency is DONE and approved.
- No app tests/builds or Git commands were run.

## Human review and acceptance

The user explicitly accepted the TASK-01 audit in the current request and instructed that the task be set to DONE/approved=true if the evidence meets its contract. Người dùng xác nhận lại ngày 2026-11-07. I reviewed the evidence against the contract and confirmed the verified/assumption/needs-data register, source/schema map, catalog comparison and no-schema-change evidence are present. TASK-01 is therefore DONE and approved=true. This acceptance is limited to the audit; it does not authorize V54, database writes, trigger changes, financial rule changes, or any downstream task.

NEEDS_BUSINESS_DECISION: payroll active-version deactivation semantics. NEEDS_ENVIRONMENT_OWNER: environment classification and provenance for the extra driver-policy trigger and lower(bytea).

