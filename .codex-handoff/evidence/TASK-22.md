# Evidence TASK-22 — Benchmark và tối ưu SQL

- **Status:** BLOCKED; dependency TASK-01 is DONE and approved=true.
- **Scope:** identify a safe source for measured PostgreSQL workload, inspect current list/query coverage, and avoid unmeasured index/query changes.
- **Target safety:** no `pg_stat_statements`, query plan, or business-data query was run on `us_logisticsx`; its environment remains unclassified and its schema differs from the task-pack V53 reference.
- **Approval:** no approval or performance improvement is claimed.

## Files inspected

- `.codex-handoff/tasks/TASK-22.md`, `reference/BASELINE.md`, `PROJECT_MAP.md`, `TASK_COVERAGE.md`, `EXECUTION_PLAN.md`, `reference/TEST_STRATEGY.md`, and TASK-28 evidence.
- `src/test/java/com/company/logicstic/integration/PersistenceReadPostgresTest.java`.
- `src/main/java/com/company/logicstic/repository/LoadRepository.java`, `TripRepository.java`, and `InvoiceRepository.java`.
- Disposable PostgreSQL server/container identity and the fresh full-suite database from TASK-28; only server/version/config and Flyway metadata were read.

## Verified current state

- Load/Trip searches are paginated and use entity graphs for required to-one details. Existing `PersistenceReadPostgresTest` checks query counts for 5/20-row pages, serialization, totals, and details with a synthetic 25-row fixture; the full-suite report shows 4 tests, 0 failures, 0 errors, 0 skipped.
- `LoadRepository.search` uses optional predicates plus leading-wildcard `LOWER(... LIKE '%value%')`; `TripRepository.search` also uses a leading-wildcard search. `InvoiceRepository.search` is paginated, while `findByPeriod` returns a `List`. These are source-level review candidates only; no hot query has been proven.
- The verified disposable PostgreSQL 16.15 server reports an empty `shared_preload_libraries`, and `pg_stat_statements` is not installed in the fresh disposable DB. No extension was enabled or installed.
- The available disposable database has synthetic test fixtures from the full test suite, not a representative workload. Its query statistics/p95 would not support a real optimization claim.

## Files modified

- `.codex-handoff/evidence/TASK-22.md` only. No SQL, index, query, business source, runtime database, or performance configuration was modified.

## Tests and measured results

- No TASK-22 benchmark or `EXPLAIN ANALYZE` was run; there is no owner-confirmed staging database/workload in this workspace.
- The only existing performance-oriented integration test ran within `./mvnw -o clean verify` on the disposable TASK-28 database: `PersistenceReadPostgresTest` reported 4 tests, 0 failures/errors/skips. Its fixture has 25 loads/trips and asserts query-count bounds; it does not measure latency, p95, CPU, IO, or write cost.
- TASK-28 full suite overall failed with 950 tests, 2 failures, 9 errors, 0 skipped; that remains documented separately and does not count as TASK-22 benchmark evidence.

## Business impact, compatibility, rollback, and blocker

- No API, business behavior, database object, or history changed; rollback is N/A for this audit.
- No before/after query plan or p95 exists. Adding an index or changing a query now would lack evidence and could increase write cost.
- **BLOCKED:** required representative staging workload is unavailable; no safe source for `pg_stat_statements` history, before/after plans, latency, or write-cost comparison exists. The synthetic test DB and unclassified operational target are not substitutes.
- Reviewer result: source and test coverage reviewed; no independent reviewer or human acceptance is claimed. No source changes are ready for review.
- Next: leave TASK-22 BLOCKED; TASK-04 is BLOCKED by the financial-history policy gate; TASK-05 is blocked after its audit; TASK-02 is now blocked after its isolated relationship audit; TASK-13 is the current independent task. Defer any performance claim until staging workload ownership and measurement are available.
