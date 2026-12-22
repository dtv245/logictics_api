# Backend → Frontend API Contract Handoff (BE-01 … BE-07)

Verified on 2026-11-14 against backend branch `fix/backend-unblock-frontend`
(source commit `d4a986f`, which contains `origin/main` `cbf0568` plus the
unmerged remediation commits) and frontend branch
`fix/frontend-contract-consistency` (`f0f4216`; `origin/main` is `503b0d3`).

No backend production code was changed in this pass: every item below was
already delivered between `2328e76` and `d4a986f`, and was re-verified against
current source and tests. Nothing was invented to make an item look complete.

Status legend:

- **VERIFIED_FIXED** — the backend implementation, authorization and tests exist
  in the verified commit; no further backend change is required.
- **BLOCKED_EXTERNAL_DEPENDENCY** — the backend cannot implement it without a
  missing provider/credential decision.
- **FE_CHANGE_REQUIRED** — backend contract is correct but the frontend must
  change.

| ID | Status | Backend commit |
| --- | --- | --- |
| BE-01 | VERIFIED_FIXED | `2328e76` |
| BE-02 | BLOCKED_EXTERNAL_DEPENDENCY | n/a |
| BE-03 | VERIFIED_FIXED | `2328e76` |
| BE-04 | VERIFIED_FIXED | `2328e76` |
| BE-05 | VERIFIED_FIXED | `2328e76` |
| BE-06 | VERIFIED_FIXED | existing Fleet History contract |
| BE-07 | VERIFIED_FIXED | `2328e76` |

All responses use the stable envelope
`ApiResponse<T> = {success, code, message, data, errors[], meta, params?}`.
Errors use HTTP status + `code` (`UNAUTHORIZED` 401, `FORBIDDEN` 403,
`VALIDATION_FAILED`/`NOT_FOUND` 4xx) with field-level `errors[]`.

---

## BE-01 — Operations Dashboard authorization — VERIFIED_FIXED

**Source:** `src/main/java/com/company/logicstic/config/SecurityConfig.java:128-139`.

Only GET is widened for operational reports; the finance-only rule below it
still governs every other method and every other report route.

| Method | Path | Params |
| --- | --- | --- |
| GET | `/api/reports/operations/on-time-delivery` | `from?`, `to?` (`yyyy-MM-dd`) |
| GET | `/api/reports/operations/delays` | `from?`, `to?` |
| GET | `/api/reports/operations/transit-time` | `from?`, `to?` |
| GET | `/api/reports/operations/exceptions-summary` | `from?`, `to?` |

Response DTOs (`com.company.logicstic.dto.report`):

- `OtdReport(totalEligibleLoads, onTimeLoads, otdPercentage, averageDelayMinutes)`
- `DeliveryDelayReport(eligibleLoads, totalLateLoads, lateDeliveryPercentage,
  averageDelayMinutes, maxDelayMinutes)`
- `TransitTimeReport(eligibleLoadCount, averageTransitMinutes)`
- `ExceptionSummaryReport(totalExceptions, resolvedExceptions,
  unresolvedExceptions, averageResolutionMinutes, countByType)`

**Roles (GET):** `ADMIN`, `ACCOUNTANT`, `DISPATCHER`, `PAYROLL`,
`PAYROLL_MANAGER`. **401** anonymous, **403** `DRIVER` and any unknown role.
Non-GET on these paths remains finance-only (`ADMIN`, `ACCOUNTANT`, `PAYROLL`,
`PAYROLL_MANAGER`) — a DISPATCHER POST is 403.

**Tests:** `SecurityAccessControlTest` (dispatcher 200, accountant/payroll 200,
driver 403, POST 403), `ExecutiveReportingPostgresTest`
`newEndpointsEnforceAuthenticationAndRoleBoundaries`, `ReportControllerWebMvcTest`,
`OperationsDashboardReportPostgresTest`.

**Frontend:** `src/features/dashboard/api.ts:68-71` calls exactly these four GET
routes; `reports:OPERATIONS_VIEW` in `ROLE_MATRIX` grants the same roles. FE
`f0f4216` additionally pre-gates the four queries with
`useCan({resource: "reports", action: "OPERATIONS_VIEW"})` in
`src/hooks/useDashboardData.ts`, which matches this backend grant; it does not
change the request contract. No FE change required.

---

## BE-02 — Document download — BLOCKED_EXTERNAL_DEPENDENCY

**Source:** `src/main/java/com/company/logicstic/controller/system/DocumentController.java`
has exactly three mappings: `GET /api/documents` (metadata list),
`GET /api/documents/{id}` (metadata JSON), `DELETE /api/documents/{id}`. A
repository-wide scan of every `*Controller.java` found **no** download, content
or `application/octet-stream` route, and `pom.xml` has no S3, MinIO, Azure or
other storage dependency. There is no storage configuration or adapter.

Therefore there is no real file content to serve. Returning metadata as a
download, or inventing an adapter, is explicitly forbidden.

**Frontend:** `src/features/documents/api/documents.api.ts:8,15` keeps
`DOCUMENT_UPLOAD_CONTRACT_CONFIRMED = false` and
`DOCUMENT_DOWNLOAD_CONTRACT_CONFIRMED = false`; no current source file calls
`/api/documents/{id}/download`.

**Required resolution before this can become READY:** choose a storage provider
and credentials; define bucket/prefix, retention, access checks, content-type
and filename policy, and whether antivirus scanning is required. The endpoint
must also enforce tenant + object-level authorization and must never expose
`blobPath`, `blobContainer` or credentials.

---

## BE-03 — Terminal Containers endpoint — VERIFIED_FIXED

**Source:** `src/main/java/com/company/logicstic/controller/load/ContainerController.java`,
`ContainerService.java`, `ContainerView.java`.

| Method | Path |
| --- | --- |
| GET | `/api/containers` |

Query params: `currentTerminalId?` (UUID), `page` (default `1`, 1-based),
`pageSize` (default `20`, bounded by the shared pagination policy), `orderBy`
(default `number`; whitelist `id`, `number`, `isoType`, `status`, `createdAt`),
`descending` (default `false`).

Response: `ApiResponse<PagedResponse<ContainerView>>` where `ContainerView` is
`{id, number, isoType, sealNumber, bookingReference, billOfLadingNumber,
isLaden, grossWeight, status, currentTerminalId, notes, loadedAt, deliveredAt,
returnedAt, createdAt, createdBy, lastModifiedAt, lastModifiedBy}`.
`createdAt` is nullable for legacy rows; `currentTerminalId` is null when the
foreign key is null — it is never inferred from movement history.

Status codes: 200 OK, 400 `VALIDATION_FAILED` for an unknown `orderBy`,
404 `NOT_FOUND` for an unknown `currentTerminalId`, 401 anonymous, 403 for
roles outside the grant.

**Roles:** `ADMIN`, `ACCOUNTANT`, `DISPATCHER`.

**Tests:** `ExecutiveReportingPostgresTest` covers terminal filtering, server
pagination, empty result, invalid terminal (404), invalid sort (400) and role
boundaries; `SecurityAccessControlTest.containersFollowTheOperationsMatrixExactly`.

**Frontend:** `src/features/terminals/components/TerminalContainersTab.tsx`
sends the same params and reads `PagedResponse<Container>`; the fields match
the `Container` type. No FE change required.

---

## BE-04 — Executive reporting endpoints — VERIFIED_FIXED

**Source:** `src/main/java/com/company/logicstic/controller/report/ReportController.java`.

| Method | Path | Required | Optional |
| --- | --- | --- | --- |
| GET | `/api/reports/executive-summary` | `from`, `to` | — |
| GET | `/api/reports/costs/by-category` | `from`, `to` | `currency` |
| GET | `/api/reports/customers/concentration` | `from`, `to` | `currency`, `limit` (default 10) |
| GET | `/api/reports/receivables/aging` | `asOf` | `from`, `to`, `currency` |

Response DTOs: `ExecutiveSummaryReport` (period, generatedAt, fleetSize,
activeCustomers, onTimeDeliveryPct, trucksWithLoadsPct, loadedMilesPct,
fleetUtilizationPct, difotPct, completeness), `CostBreakdownReport` (currency,
period, previousPeriod, totalCost, maintenanceCost, maintenanceRecordCount,
ambiguousTruckLinkCount, categories[], completeness),
`CustomerConcentrationReport` (currency, period, totalRevenue,
attributedRevenue, unlinkedRevenue, top1/3/5Share, hhi, customersConsidered,
customersReturned, customersWithoutRevenue, invoicesWithoutCustomer, limit,
rows[], completeness), `ReceivablesAgingReport` (currency, asOf, revenueWindow,
outstandingTotal, overdueTotal, dsoDays, buckets[], invoice counters,
completeness).

Every metric is `MetricDto {code, value, unit, numerator, denominator,
availability, basis, reason}` with availability `AVAILABLE`, `PARTIAL`,
`UNAVAILABLE` or `NOT_APPLICABLE`. Missing sources are explicit unavailable
metrics; no zeros, hardcoded KPIs or invented formulas are substituted.

**Roles:** `ADMIN`, `ACCOUNTANT`, `PAYROLL`, `PAYROLL_MANAGER` (financial
reports; `DISPATCHER` 403).

**Tests:** `ReportControllerWebMvcTest` (contract, validation, unavailable
semantics), `ExecutiveReportingPostgresTest` (real PostgreSQL rows, computed
values, auth boundaries), `OpenApiContractTest`.

**Frontend:** `src/features/executive/` already consumes all five routes and
`FleetHistory` is deliberately not called. No FE change required.

---

## BE-05 — Monthly financial report contract — VERIFIED_FIXED

**Source:** `ReportController.getMonthlyFinancials`; `MonthlyFinancialSummary`.

| Method | Path | Params |
| --- | --- | --- |
| GET | `/api/reports/financials/monthly` | `year` required (1..9999), `month` required (1..12), `currency` optional (defaults to USD) |

Response: `MonthlyFinancialSummary(year, month, totalRevenue,
approvedExpenses, maintenanceCost, knownOperatingCost, currency,
knownOperatingCostAvailability, knownOperatingCostAvailabilityReason,
maintenanceCurrency, maintenanceCurrencyAvailability, maintenanceCurrencyReason,
mileage)` where `mileage` is the monthly loaded/deadhead/total trip-mileage
summary added in `2328e76`.

The contract stays `year`/`month`; it was **not** changed to `from`/`to`.
Out-of-range year/month returns 400 `VALIDATION_FAILED` before any calculator
runs. Tests: `ReportControllerWebMvcTest` (zero-data month, default currency,
shape, month/year validation), `PaginationHttpContractTest`,
`SecurityAccessControlTest`.

**Frontend:** `src/features/executive/api/executive.queries.ts` sends exactly
`year`, `month`, `currency`. No FE change required (not FE_CHANGE_REQUIRED).

---

## BE-06 — Fleet Health contract — VERIFIED_FIXED

**Source:** `ReportController.getFleetHistory`; `FleetHistory.Report`.

| Method | Path | Params |
| --- | --- | --- |
| GET | `/api/reports/fleet/health` | `policyId` UUID **required**, `truckIds` List<UUID> **required** (repeated query param), `from?`, `to?`, `firstDate?`, `exclusiveLastDate?`, `businessZoneId?` |
| GET | `/api/reports/fleet/utilization-history` | same contract (shared mapping) |

Response: `FleetHistory.Report(policyId, policyCode, policyVersion,
reportingPolicyCode, reportingPolicyVersion, period, truckIds, coverage[],
utilization, loadedMilesPercent, deadheadPercent, health[], calculatedAt)`.
This is the Fleet History report and was not converted into a KPI DTO.

Missing `truckIds` returns 400 `VALIDATION_FAILED` with
`errors[0].field = "truckIds"`. Tests: `ReportControllerWebMvcTest`
`GET /api/reports/fleet/health returns the scoped FleetHistory.Report shape` and
`requires policyId and truckIds`.

**Roles:** finance report grant (`ADMIN`, `ACCOUNTANT`, `PAYROLL`,
`PAYROLL_MANAGER`); `DISPATCHER` 403.

**Frontend:** never calls this route (no `policyId`/`truckIds` source); the
Executive page renders fleet-health definitions as unavailable. No fake ids are
sent.

---

## BE-07 — Terminal security contract — VERIFIED_FIXED

**Source:** `SecurityConfig.java:167-168`.

`/api/terminals/**` and `/api/containers/**` require exactly
`ADMIN`, `ACCOUNTANT`, `DISPATCHER`. `DRIVER`, `PAYROLL`, `PAYROLL_MANAGER` and
unknown authorities get 403; anonymous gets 401. No role hierarchy widens this
grant.

**Tests:** `SecurityAccessControlTest.terminalsFollowTheOperationsMatrixExactly`
(admin/accountant/dispatcher 200, driver/payroll 403) and
`containersFollowTheOperationsMatrixExactly`.

**Frontend:** `ROLE_MATRIX` rule
`{resources: ["terminals"], actions: CRUD_ACTIONS, roles: OPERATIONS}` matches
the backend; `TerminalContainersTab` gates on `terminals:list`. No FE change
required.

---

## Previously aligned contracts (re-checked, unchanged)

| Contract | Verified state |
| --- | --- |
| `GET /api/me` | `CurrentUserController.java:34`, `authenticated()`, envelope unchanged |
| CRUD pagination | 1-based `page` (`PaginationValidator`), `totalItems`/`currentPage` in `PagedResponse` |
| Payment cancel | `POST /api/payments/{id}/cancel?reason=` (`PaymentController.java:76-82`); FE sends `query.reason` |
| Payroll reconciliation | `GET /api/payroll/reconciliation-cases?page=&size=`, **0-based** `page` (`PayrollPaymentController.java:37-40`) |
| Billing commands / Trip execution / ApiResponse | unchanged in this pass; existing tests still pass |

## Full mapping audit

A static extraction of every `*Controller.java` mapping produced **292 unique
method/path pairs**. Extraction of all literal `/api/...` URLs from the frontend
source produced **58 unique paths**; **all 58 have a matching backend mapping**
(exact or parameter-compatible). Template URLs built from runtime ids were
excluded from the comparison; their literal prefixes also matched.

No missing route, method mismatch or DTO mismatch was found in the BE-01…BE-07
scope, so no backend source was modified.

## Verification commands

| Command | Result |
| --- | --- |
| `./mvnw test` | exit 0 — 1258 tests, 0 failures, 0 errors, 226 skipped (environment-gated tests not supplied with `TASK_DB_URL`) |
| `TASK_DB_URL=... ./mvnw verify -DskipITs=false` (fresh disposable PostgreSQL 16, `max_connections=1000`) | exit 0 — 1258 tests, 0 failures, 0 errors, 4 skipped |
| `git diff --check` | exit 0 |

The 4 remaining skips are the empty concurrency stubs documented in
`backend-frontend-unblock-handoff.md`; they are not environment failures.

## Frontend files to update

None for BE-01, BE-03, BE-04, BE-05, BE-06 and BE-07. Keep the document
upload/download flags `false` until BE-02 has a real storage provider.
