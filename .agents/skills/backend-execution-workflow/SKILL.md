---
name: backend-execution-workflow
description: Plan and execute end-to-end backend work in this Spring Boot logistics repository, from entity and tenant discovery through schema migration, API integration, seeded validation, and independent review.
---

# Backend Execution Workflow

Use this skill for multi-step backend changes that span the database and Spring Boot layers. For a narrow single-layer change, follow the repository rules and the relevant focused skill instead of forcing every phase below.

## Before implementation

Treat the repository's `../../../.codex/AGENTS.md` and `.codex-handoff/WORKFLOW.md` as controlling project rules. For a task in the 28-task handoff, read `README.md`, `.codex-handoff/WORKFLOW.md`, `TASKS.json`, the selected task contract and evidence file, and `reference/BASELINE.md`. Confirm the task is the only one in progress and every dependency is `DONE` with `approved: true`. Do not select blocked or unapproved work for implementation. If a requested feature has no matching approved task contract and evidence file, stop before implementation; provide a read-only audit and proposed task contract, then wait for human approval. Do not create or change task statuses yourself.

Start with a read-only audit of the actual source and database state. Report verified facts separately from assumptions, gaps, risks, proposed files, acceptance criteria, and rollback. If the database or migration chain differs from the approved baseline, stop data-changing work and record the discrepancy. Do not infer business rules from names or schema alone.

Use GitNexus query/context to understand relevant flows and run upstream impact before editing affected symbols. Report callers, processes, risk, and any `UNKNOWN` result; verify unknown or empty graph results with source search. Do not edit high or critical risk symbols without resolving the impact and getting the required approval.

For DDL, API-breaking changes, security changes, backfills, or financial-history changes, present the design, migration/rollback plan, and acceptance checks and wait for the required human approval before implementation. Work on one approved task at a time. Preserve tenant isolation, authorization, existing Load/Trip/Stop behavior, financial accuracy and immutability, audit history, idempotency, and optimistic locking. Never modify production data, run production migrations, delete history, or drop/disable triggers or constraints.

## Workflow

### 1. Repository discovery

Inventory the relevant entities, repositories, services, controllers, DTOs, Flyway migrations, security configuration, and tenant architecture. Trace the affected request-to-database flow and identify tenant context propagation, query scoping, authorization checks, and existing API contracts. Read source code and migration history; do not rely on generated schema alone. Deliver a concise component map and a verified/assumption/gap list.

### 2. Database architecture

Propose the schema and table mapping before writing DDL. Document entities and tables, cardinality, primary and foreign keys, uniqueness, nullability, indexes, tenant keys, delete/update behavior, and business invariants. Explain compatibility with existing data and application versions. Include a rollback or recovery plan and identify any history or financial immutability concerns. Do not implement an unapproved schema design.

### 3. Flyway and isolated DEV database

Use a disposable, isolated DEV database for migration and constraint checks. Follow the repository's current Flyway sequence and naming convention (for example, `V{next}__description.sql`); do not assume a new chain starts at V2 when the approved baseline is already later. Keep applied migrations forward-only. Validate migration ordering, foreign keys, unique/check constraints, indexes, and representative inserts/updates against the isolated database. Never point a migration or seed script at production. If the isolated database cannot be distinguished from production or the baseline cannot be verified, stop and report the blocker.

### 4. Spring Boot backend

Implement only the approved scope across entity, repository, service, DTO, controller, validation, and security layers as needed. Keep persistence mapping consistent with the approved schema. Apply tenant scoping in every relevant read and write path; enforce authentication and authorization at the established boundaries. Preserve API compatibility unless an approved contract change says otherwise. Use bounded, set-based queries where appropriate and avoid N+1 access.

### 5. Business integration

For changes that affect the end-to-end business flow, validate the relevant chain: `Load → Trip → Invoice → Payment → Settlement → Payroll`. Check the task's acceptance rules at each affected boundary, including transactionality, authorization, tenant separation, idempotency, concurrency, audit events, and financial immutability. Do not broaden a narrow task to unrelated flow behavior; mark unrelated stages out of scope with a reason.

### 6. Seed and benchmark

Use synthetic data only in isolated DEV or staging environments. Include multiple tenants and verify both allowed same-tenant access and denied cross-tenant access. For performance work, record dataset size, tenant distribution, query or endpoint measured, commands, and observed latency/plan. Base optimizations on measurements; avoid production full-table scans, and run `EXPLAIN ANALYZE` only against staging or disposable data. State what was not measured.

### 7. Independent review and handoff

Review the changed code, migration, API contract, tenant/security behavior, and each acceptance criterion. Use a separate reviewer when available and authorized; resolve or record findings before handoff. Run the approved scope's tests and build checks, then record exact commands and observed results, changed files, rollback, failures, and unresolved risks in the task's evidence file. Do not claim a check passed unless it ran successfully. Mark the task `READY_FOR_REVIEW` only when required evidence and checks exist; never mark it `DONE` or `approved: true` yourself. Human acceptance is required for those final states.

## Deliverables

Provide the repository/component inventory, approved schema and migration plan, implementation/API summary, relevant integration and tenant-validation results, seed/benchmark evidence when in scope, independent review findings, and a clear status (`BLOCKED`, `READY_FOR_REVIEW`, or another status allowed by the handoff). If a phase is not applicable, explain why rather than silently skipping it.
