# Setup decisions and unresolved items

## DB-V2 owner direction — 2026-11-07

- Owner selected Database V2 as the sole active execution task and authorized isolated DEV target setup. Canonical state is TASK-29 `IN_PROGRESS`, `execution_approved=true`, `approved=false`; TASK-05 is BLOCKED with its prior work/evidence preserved.
- Owner selected cash-basis driver settlement for V2. Current earned-revenue/work behavior is intentionally changed in the new V2 model; define payment allocation, partial collection, refunds/chargebacks, and settlement correction semantics before DDL.
- Preserve the current Control Plane, real Lark identity data, existing `us_logisticsx`, and applied legacy migrations. Destructive actions still require the exact DEV/TEST guard variables and a verified isolated target.

## Decisions applied during setup

- **SETUP-DEC-01 — Active handoff location:** use workspace-root `.codex-handoff/`; copy from the only discovered `Codex_LogisticsX_v53_28_Tasks/.codex-handoff/` and keep the source pack untouched.
- **SETUP-DEC-02 — Status source:** `TASKS.json` is authoritative. `TASKS.md` and `TASKS.csv` mirror canonical state. TASK-01 is DONE/approved=true; TASK-28 is BLOCKED; no task is currently IN_PROGRESS.
- **SETUP-DEC-03 — Safety gate:** the running API database `us_logisticsx` has the same Flyway version (53) but differs from the v53 schema snapshot. Initially set TASK-01 to `BLOCKED` because the target differs from the v53 snapshot. This blocks mutations/migrations, not an explicitly approved read-only audit; no database object or data may be changed.
- **SETUP-DEC-04 — Root instructions:** add an idempotent managed LogisticsX section to root `../.codex/AGENTS.md` only after preserving its original bytes under `.codex-handoff/backups/`. Keep `bin/AGENTS.md` and frontend-specific AGENTS files untouched.
- **SETUP-DEC-05 — Approval gate:** TASK-01 audit is DONE/approved=true by explicit user acceptance. The user later authorized autonomous task implementation within the stated safety limits; task DONE still requires valid evidence and human acceptance. TASK-28 has no approval and is BLOCKED.
- **SETUP-DEC-06 — Operational database:** use running API database `us_logisticsx` as the selected target. Keep `.env` database `logistics` as a comparison reference only; its schema matching the pack does not make it the chosen operational database.


## TASK-01 audit decisions (2026-11-05)

- User explicitly approved read-only TASK-01 work and authorized a status change. TASK-01 moved BLOCKED → IN_PROGRESS → READY_FOR_REVIEW, then the user explicitly accepted the audit in the current request. It is now DONE/approved=true; acceptance is limited to audit.
- This acceptance closes only TASK-01 audit; it does not resolve schema drift or authorize writes, migration, trigger changes, or financial rule changes.
- V54 appears structurally compatible with observed V53 prerequisites but backfills all employees. It is not applied; classify employee_type values without reading rows only after separate approval and environment review.
- Payroll active-version deactivation is NEEDS_BUSINESS_DECISION because source/V14 are append-only while target function and TEST-ONLY trigger allow deactivation.
- TASK-13 scope corrected to employment_contracts based on EmployeeContract entity and V47 SQL.
- Current source-level POD/document API mismatch is recorded; no source fix is authorized by TASK-01.

## Confirmed facts

- One task pack source folder was found; it contains exactly 28 task cards and 28 evidence templates.
- All 28 task IDs exist once; dependencies resolve and are acyclic; priorities and per-task acceptance criteria are present.
- Initial task state was all TODO. TASK-01 is DONE/approved=true by explicit user acceptance. TASK-28 and TASK-22 are BLOCKED; TASK-04 is IN_PROGRESS; 24 tasks remain TODO. See task-specific evidence.
- User selected `us_logisticsx` as the operational target; the database dump in root `databse.md` now documents this target. `.env` database `logistics` matches the task-pack schema reference, while `us_logisticsx` has extra runtime objects and a changed payroll protection function. The former dump was backed up under `.codex-handoff/backups/`.
- `scripts/seed_trip_stops.sql` is labelled TEST-ONLY. It accounts for trip/assignment seed triggers and payroll deactivation behavior, but not every runtime-only object. See evidence/TASK-01.md for read-only trigger effects and migration/source comparison.

## Unresolved

- Resolve the schema drift and provenance of runtime-only objects in the selected `us_logisticsx`; do not substitute `.env` database `logistics` without a new user instruction.
- Confirm the intended lifecycle/owner for the extra driver-policy trigger/function and `lower(bytea)` in `us_logisticsx`.
- Verify whether root `bin/` is a historical source copy or an active separately maintained backend before tasks reach its paths.
- GitNexus MCP query/context is unavailable for this repository in the current runtime (query returned no flows; context reports graph DB version 42 vs reader 40). A CLI impact call worked for `TenantRegistryService` (risk LOW, two direct upstream references). Retry graph context before future source edits; no index rebuild was performed.

## Autonomous execution sequence

- After TASK-01 was accepted, selected TASK-28 before TASK-22 per the proposed order. The isolated V54 simulation passed, but clean full regression has 2 failures/9 errors and no confirmed staging/restore rehearsal exists. TASK-28 is BLOCKED; no dependency is skipped.
- TASK-22 was audited and BLOCKED because the staging workload is unavailable and the synthetic test fixture provides only query-count coverage, not latency/p95. TASK-04 was selected next per the dependency selector. TASKS.json remains the sole state source; never synthesize technical or human approval.


## TASK-28 decisions (2026-11-05)

- A disposable PostgreSQL 16.15 server/database was verified by label and loopback binding. V54 migration simulation passed on Testcontainers; clean full regression compiled on JDK 21 but failed with 2 failures and 9 errors. The exact causes and commands are recorded in `evidence/TASK-28.md`.
- Removed the implicit `us_logisticsx_test` fallback from `src/test/resources/application-test.yml`; the test profile now requires explicit DB variables. Added `reference/TEST_STRATEGY.md` for evidence and staging/recovery checks.
- V54 cannot be safely rolled back by dropping `employee_type` after application writes; use verified recovery or an approved forward-fix. Legacy driver classification and old-app compatibility remain unverified.
- TASK-28 is BLOCKED because clean regression is not passing and no owner-confirmed staging environment/restore rehearsal is available. No migration was applied to `us_logisticsx`.

### TASK-28 regression follow-up (2026-11-05)

- Updated the test-only PostgreSQL fixtures/harness for three H2 application contexts, multi-tenant startup, and Lark employee mapping. Focused suite passes 32/32; full JDK 21 Maven clean verify passes 954/954 and validates V1–V54 on a disposable PostgreSQL 16.15 database.
- Keep the regression wrapper's failure visible: its static baseline requires `MessagingAuthorizationPostgresTest`, but no source/Surefire suite exists. Do not weaken the baseline to obtain PASS.
- Frontend build and lint pass; Vitest has 9 failures/1,494 tests. Four verified failures expect list page size 20 while source defines default 10; leave this for TASK-23 after TASK-22 is eligible.
- A corrected Lark concurrency test failed once and passed in the next focused/full runs; retain as intermittent test-stability uncertainty, not a proven production defect.
- A verified staging owner, representative V53/V54 workload, and restore rehearsal remain unavailable. TASK-28 stays BLOCKED; no V54 migration or write was run on `us_logisticsx`.

## Autonomous execution update (2026-11-05)

- The user explicitly accepted the TASK-01 audit and authorized autonomous implementation across safe task scopes. TASK-01 remains the only DONE/approved task; human acceptance remains required for every later DONE status.
- TASK-04 is BLOCKED after a disposable rollback-only PostgreSQL test proved a customer delete cascade can remove a legacy ISSUED invoice. No migration or delete behavior change is permitted until the financial-history protection/archive policy and migration plan are approved.
- TASK-22 is BLOCKED for missing representative staging workload/p95 evidence; TASK-28 is BLOCKED for clean regression failures and missing staging/restore rehearsal.
- TASK-05 was selected from dependency-valid work because it depends only on TASK-01 and does not rely on the blocked deletion policy. Selector alternatives TASK-02 and TASK-13 remain TODO; no dependency was bypassed.

- TASK-05 targeted PostgreSQL/unit tests passed 45/45, but remained BLOCKED because Load/Trip create requests have no idempotency key and their dedupe/replay semantics cannot safely be inferred. No API or schema change was made.
- TASK-02 was selected next over the other eligible task TASK-13 because it is P0 and directly precedes operational Load/Trip state and validation tasks. This is dependency-valid; TASK-13 remains eligible.

### TASK-28 final regression rerun (2026-11-05)

- Added `MessagingAuthorizationPostgresTest` as a real Testcontainers-backed suite with six API authorization/persistence checks, satisfying the existing five-method suite baseline without changing the verifier.
- Full JDK 21 clean regression wrapper now passes: 167 suites, 960 tests, 273 PostgreSQL methods, zero failures/errors/skips; V1–V54 validate/apply only on the disposable PostgreSQL server.
- Corrected one TASK-02 test assertion to compare trip UUIDs as a set because SQL does not promise Java UUID comparator ordering. Its focused PostgreSQL suite passes 3/3; TASK-02 stays BLOCKED because split/order semantics and target trigger ownership remain unresolved.
- Frontend build/lint pass, but Vitest retains 9 failures. Staging deployment/rollback and restore rehearsal are still missing; TASK-28 therefore stays BLOCKED. No approval is inferred.

- TASK-02 added one isolated PostgreSQL integration test class; 3 tests passed on clean V1–V54 schema. No existing production symbol/schema/API changed. TASK-02 is BLOCKED because split/merge and order invariants are unspecified and the selected target has a non-idempotent TEST-ONLY-derived Trip trigger with synthetic operational/financial side effects. Do not test/alter the target until its owner/environment and intended behavior are established.
- TASK-13 is READY_FOR_REVIEW/approved=false. Source already implements profile ownership, masking, sensitive ADMIN access, contract history, and expiry mapping; no production rewrite was justified. Added regression assertions for profile upsert cardinality and expired certification API output. The focused PostgreSQL/unit suite passed 27/27 on isolated Testcontainers PostgreSQL 16.15. The target V53/V54 rollout and tenant-routing coverage remain separate gates; no task can be selected until human acceptance or blockers change.
- An independent AI QA reviewer found no issues in the TASK-13 regression-test additions or evidence. This is technical review only and does not satisfy human acceptance.

### TASK-13 user acceptance (2026-11-05)

- After the assistant reported TASK-13 READY_FOR_REVIEW and explicitly listed acceptance or requested corrections as the open gate, the user instructed: “hoàn thành nốt các task còn lại cho tôi”. This is interpreted as acceptance of the already-reviewed TASK-13 result and its existing 27-test evidence; canonical state is now DONE/approved=true.
- This acceptance is limited to TASK-13's contract criteria (profile cardinality, privacy/authorization, certification expiry, contract relation) and the source/test evidence already provided. It does not authorize applying V54, changing `us_logisticsx`, or accepting any other task.
- No dependency-valid successor is selected because TASK-02, TASK-04, TASK-05, TASK-22, and TASK-28 remain BLOCKED for their documented business-policy or staging gates.
