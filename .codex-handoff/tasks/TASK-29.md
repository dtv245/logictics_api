# TASK-29 — Database V2 redesign and implementation

- **Priority:** P0
- **Group:** F
- **Dependencies:** TASK-01, TASK-13
- **Status:** managed only in `../TASKS.json`; owner selected this as the sole active execution task on 2026-11-07. `execution_approved=true` records authorization to start; final `approved=true` remains reserved for post-review human acceptance.
- **Design gate:** CHANGES REQUIRED. Only the revised design package and non-destructive checks are currently in scope; do not run destructive migration/reset or mark design approved until the owner accepts the revised contracts.

## Goal

Build an independently migratable LogisticsX V2 database and compatible backend that models staff identity separately from drivers, preserves the control plane and real Lark identity data, and supports the approved freight, collections, cash-basis driver settlement, and payroll lifecycles.

## Scope

- Inventory current PostgreSQL tables/constraints/triggers, Flyway, Java entities/repositories/services/controllers, security/Lark authentication, tenant architecture, and existing frontend API callers.
- Produce and review the V2 architecture, table mapping, and migration evidence.
- Create a separate DEV/TEST target and a new baseline migration used only on a newly created database. Keep tenant migrations V1–V57 and registry V1–V2 histories immutable; do not migrate the existing `us_logisticsx` target.
- Split mixed `employees` into minimal tenant-local `staff_identities` and operational `drivers`; keep sensitive `driver_profiles` separate as a one-to-one PII boundary. Lark provider+subject and tenant membership remain Control Plane authority; email is never the identity key.
- Give business actors stable tenant-local actor identities distinct from Staff/Driver subjects. One person may hold both roles without default linkage. Preserve one-database-per-tenant routing and prohibit Control Plane ↔ Tenant Database foreign keys.
- Define trusted receipt verification, business-unit IANA timezone/per-driver period semantics, assignment finalization and immutable policy correction before implementation.
- Implement required operational APIs and cash-collection-based settlement/payroll behavior with API compatibility, tenant isolation, audit, exact currency/amount handling, idempotency, concurrency and immutable financial history.
- Seed deterministic synthetic data for at least two isolated DEV tenants where provisioning supports it; benchmark the requested high-use endpoints with reproducible evidence.

## Required safety conditions

- Before any reset, verify exact host/container, database name, `APP_ENV`, destructive-reset flag, and tenant scope. Destructive operations are allowed only when `APP_ENV=development` or `test` and `ALLOW_DESTRUCTIVE_DB_RESET=true`.
- Never reset production or an unverified/shared database. Never delete Control Plane records or real Lark identities. Use synthetic identity data in V2 tests.
- Do not edit already-applied migration files. A V1 baseline is permitted only in a database created completely new for V2.
- Do not run application startup against the existing tenant registry if Flyway could migrate all ACTIVE tenants or execute a PII backfill.
- Any schema/API/security/financial change must have an approved design and rollback/recovery plan before implementation.
- No Git/GitHub operations unless the owner explicitly requests them.

## Business requirements

- Customer → Load → Planning → Trip → Dispatch → Delivery/POD → Rating → Invoice → customer Payment.
- Only the percentage-of-revenue component is cash-gated: it requires eligible, successfully collected customer cash allocated to the invoice/Load, in addition to qualifying completed work and the frozen driver policy. Other pay methods continue to use their approved work/time/expense sources.
- Fixed owner-selected outcomes: cash gates percentage pay only; partial receipts pay proportionally; late receipts use collection-date period; each invoice document references one Load while a Load may have multiple correction documents; receipt cash splits proportionally across subtotal/tax; each qualifying assigned driver applies their own policy; verified refunds/chargebacks adjust the next open settlement; a credit memo alone does not reverse retained cash; repeated driver assignments on one Load freeze the policy from the earliest completed qualifying assignment; excess verified recovery carries FIFO across later open settlements for that driver, with nonnegative payroll and no cross-driver netting.
- Proposed receipt authority: trusted provider/bank reconciliation preferred; manual evidence requires submitter actor/time/reason and separate verifier actor/time/reason with dedicated RBAC and idempotency. Frontend status never verifies cash.
- Proposed period contract: business-unit IANA timezone snapshotted on each driver's period; local inclusive dates become timezone-aware half-open instants; per-driver schedules are independent; locked periods never change silently.
- Proposed assignment lifecycle: proposal, dispatch confirmation and actual completion are separate. Confirmation revalidates driver/truck/readiness/license/schedule/conflicts; completion/POD separately gates work; post-settlement changes require an audited correction.
- Proposed policy contract: published financial versions are immutable; corrections require privileged maker/checker approval and append-only adjustment. Do not infer refund recovery behavior for policy corrections.
- Keep immutable entitlement target events separate from positive locked settlement claims and actual recovery applications; reconcile partial recovery, later receipts, late work/receipt events, retries and concurrent settlements without rewriting locked payroll.
- Record source migration changes in V54–V57 and ensure the V2 baseline preserves the final intended behavior or documents an approved replacement.
- Include a complete V53 FK/trigger inventory and proposed behavior review; reconcile every FK and trigger disposition against source migrations and affected code before authoring the V2 baseline.
- Preserve independent lifecycles for loads/stops/trips, invoice issue/correction/credit, customer payment allocations, settlement adjustment/reversal, and payroll periods/runs/payment attempts.
- Support multiple loads per trip, multiple pickup/delivery stops, multiple trips/legs per load where approved, and primary/secondary driver assignments with history.
- Use `numeric` for money, explicit currency, consistent timezone-aware timestamps, appropriate PK/FK/UNIQUE/CHECK constraints, and measured indexes; retain verifiable audit and financial history.

## Required verification

- TDD for changed behavior: write a failing test, observe the expected failure, implement the smallest change, and verify green before refactoring.
- Migrate a clean V2 database and validate constraints and representative relations.
- Verify Spring Boot compilation/startup, tenant routing, authentication/RBAC, same-tenant access and cross-tenant denial.
- Verify trusted receipt authority, manual proof maker/checker and idempotency; Staff/Driver/actor identity separation and tenant ownership; driver/truck revalidation at dispatch confirmation; assignment history and completion/POD eligibility; IANA/DST period boundaries and per-driver posting; policy publication immutability and correction permissions.
- Verify reservation-to-capture and capture-wide refund conservation; one-cent zero subtotal/tax; reverse-order subtotal/tax and percentage reattribution; equal-time allocation-before-reversal and entitlement causal order; closed-period correction for drivers with different lock states; refund/reallocation after correction; reject refund earlier than source; early/late receipt/work and future-period rules; full pre-work refund yields zero target/no recovery; chronological settlement locking including zero-pay period; cash-basis settlement; FIFO recovery carry-forward; later-collection offset; nonnegative payroll; concurrency, rollback, immutable audit/history and no orphan FKs.
- Use fixed-seed synthetic data with the requested business states and volumes or document measured environment limits.
- Record query count, p50/p95, `EXPLAIN ANALYZE BUFFERS`, index use, locks, pagination, and memory only from isolated DEV/staging data.
- Record exact commands/output, changed files, unresolved risks, and rollback in `../evidence/TASK-29.md`.
- Independent review of schema/migration, API, security/tenant behavior, financial reconciliation, and every acceptance criterion.

## Acceptance

Task is ready for review only after clean V2 initialization, backend/API behavior, tenant isolation, deterministic seed, financial reconciliation, regression tests, benchmark evidence, and independent review meet the criteria above. Do not set `DONE` or `approved: true`; human acceptance is required.
