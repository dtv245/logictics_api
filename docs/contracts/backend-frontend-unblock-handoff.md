# Backend → Frontend unblock handoff

Date: 2026-11-14
Backend repo: `dtv245/logictics_api` (local `/home/vumoi/logictics_api`)
Backend branch: `fix/backend-unblock-frontend`
Backend base commit: `97791af`
Backend implementation commit: `2328e76`
Frontend reference (read-only): `dtv245/logictisc-app` at `f9ec38c`
(`fix/frontend-contract-consistency`; Executive page activation is applied on
top of that baseline and is described at the end of this document)

This document records only contracts that exist in backend source and were
exercised by tests. A route existing is not, by itself, a READY verdict. Items
without a real data or storage source are marked STILL_BLOCKED and were not
implemented with synthetic data.

## Status summary

| ID | Feature | Status | Verified backend source |
| --- | --- | --- | --- |
| BE-031a | Executive summary | READY_FOR_FRONTEND | `GET /api/reports/executive-summary` |
| BE-031b | Cost breakdown by category | READY_FOR_FRONTEND | `GET /api/reports/costs/by-category` |
| BE-031c | Customer concentration | READY_FOR_FRONTEND | `GET /api/reports/customers/concentration` |
| BE-031d | Receivables aging | READY_FOR_FRONTEND | `GET /api/reports/receivables/aging` |
| BE-032 | Terminal containers | READY_FOR_FRONTEND | `GET /api/containers` |
| BE-033 | Monthly trip mileage | READY_FOR_FRONTEND (additive field) | `monthlyMileage` on `GET /api/reports/financials/monthly` |
| BE-034 | Dispatcher operations-report authorization | READY_FOR_FRONTEND | GET `/api/reports/operations/**` includes `DISPATCHER` |
| BE-020a | Document binary download | STILL_BLOCKED — BLOCKED_EXTERNAL_DEPENDENCY | no storage adapter exists |
| BE-020b | Document multipart upload | STILL_BLOCKED — BLOCKED_EXTERNAL_DEPENDENCY | no storage adapter exists |
| BE-021 | `GET /api/me` | ALREADY_SUPPORTED | `CurrentUserController` |
| BE-023 | Global shipment-cost read surface | STILL_BLOCKED — BLOCKED_BACKEND | only load-scoped `/api/loads/{loadId}/costs` |
| BE-026 | Payroll run/profile reads | STILL_BLOCKED — BLOCKED_BACKEND | no run collection / profile GET |
| BE-028 | Driver-owned payment status | STILL_BLOCKED — BLOCKED_BACKEND | no owned payment-status DTO |
| BE-030 | Messaging principal binding | STILL_BLOCKED — BLOCKED_BACKEND | no messaging/conversation controller or service remains in source (removed in `d7f1d2a`) |
| BE-016 | Expense/Maintenance CRUD | STILL_BLOCKED — BLOCKED_BACKEND | approval/report reads only |
| BE-025 | Settlement planned action/audit scope | STILL_BLOCKED — BLOCKED_BACKEND | no reject/generic recalculate/audit history |
| BE-024 | Extra profitability filters | NOT_APPLICABLE — frontend scope decision | verified contract is loadId only |
| BE-027 | Manual payroll payment completion | STILL_BLOCKED — BLOCKED_BUSINESS_RULE | dispatch deliberately rejects MANUAL |

---

## 0. Shared contract

### 0.1 Success envelope

Every endpoint below returns the project envelope:

```json
{
  "success": true,
  "code": "OK",
  "message": "Request completed successfully",
  "data": { },
  "errors": [],
  "meta": {
    "timestamp": "2026-11-14T03:00:00Z",
    "path": "/api/reports/executive-summary",
    "requestId": "6f1c2a52-7e3d-4a72-bca4-4f4a7f1a1d3e"
  }
}
```

`meta.requestId` mirrors `X-Request-Id` when supplied. No private endpoint is
public; there is no tenant selector in any request.

### 0.2 Error envelope

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "limit must be between 1 and 100",
  "instance": "/api/reports/customers/concentration",
  "success": false,
  "code": "INVALID_REPORT_LIMIT",
  "message": "limit must be between 1 and 100",
  "data": null,
  "errors": [],
  "meta": {
    "timestamp": "2026-11-14T03:00:00Z",
    "path": "/api/reports/customers/concentration",
    "requestId": "..."
  },
  "params": {}
}
```

Authentication failures use `401` + `code=UNAUTHORIZED`; authorization failures
use `403` + `code=FORBIDDEN`. Validation failures use `code=INVALID_REPORT_PERIOD`,
`INVALID_REPORT_LIMIT`, `INCOMPLETE_REVENUE_WINDOW`, `MISSING_REQUEST_PARAMETER`
or `INVALID_VALUE` with `errors[].field/code/message`.

### 0.3 `MetricDto`

All KPI-shaped fields use the same object. `value` is `null` whenever it is not
trustworthy; callers must branch on `availability`, never on `value == 0`.

| Field | Type | Null | Meaning |
| --- | --- | --- | --- |
| `code` | string | no | Stable metric identifier |
| `value` | decimal | yes | Computed value only when available/partial |
| `unit` | string | yes | `PERCENT`, `CURRENCY`, `DAY`, `VEHICLES`, `CUSTOMERS`, `INDEX_0_TO_10000`, etc. |
| `numerator` | decimal | yes | Present only when a real ratio was computed |
| `denominator` | decimal | yes | Present with `numerator` |
| `availability` | enum | no | `AVAILABLE`, `PARTIAL`, `UNAVAILABLE`, `NOT_APPLICABLE` |
| `basis` | string | yes | Source/derivation identifier |
| `reason` | string | yes | Machine-readable reason when not fully available |

`availability=UNAVAILABLE` means the source does not exist or is not
trustworthy. `PARTIAL` means the value is real but a known subset was excluded;
`reason` names the exclusion.

### 0.4 Period, currency and rounding

- Calendar dates are inclusive: `from=2026-10-01&to=2026-10-31` covers both days.
- Windows are executed half-open `[from 00:00, to+1 day 00:00)` in the
  application zone (`app.timezone`, default `UTC`). Tests use `UTC`.
- Revenue is recognized by invoice `createdAt` in the window, not by due date or
  payment date. The response period is echoed as `period.from/to`.
- Money is never summed across currencies. The default when `currency` is
  omitted is `USD`; if rows of another currency are in scope, the request fails
  with a currency-mismatch error rather than converting or mixing.
- Percentages and HHI are server-computed and rounded to 2 decimals at the
  report boundary. Clients must not recompute totals from truncated lists.

---

## BE-031a — Executive summary

Status: **READY_FOR_FRONTEND**
Backend commit: `2328e76`
Endpoint: `GET /api/reports/executive-summary`

### Request

| Parameter | Type | Required | Notes |
| --- | --- | --- | --- |
| `from` | ISO date | yes | Inclusive |
| `to` | ISO date | yes | Inclusive, must be >= `from` |
| `currency` | — | — | Not accepted by this endpoint; counts are not monetary |

No request body.

### Authorization

`ADMIN`, `ACCOUNTANT`, `PAYROLL`, `PAYROLL_MANAGER`. `DISPATCHER` and `DRIVER`
receive 403. Anonymous receives 401.

### Response (`data`)

| Field | Type | Null | Source / basis |
| --- | --- | --- | --- |
| `period` | `{from,to}` | no | Echoed request |
| `generatedAt` | timestamp | no | Server clock (UTC) |
| `fleetSize` | MetricDto | no | `COUNT(trucks)` — all statuses, current table |
| `activeCustomers` | MetricDto | no | `COUNT(customers WHERE status=ACTIVE)` — current snapshot |
| `onTimeDeliveryPct` | MetricDto | no | Delivered loads with requested delivery date inside the window |
| `trucksWithLoadsPct` | MetricDto | no | Distinct trucks on non-cancelled trips dispatched in the window / all trucks |
| `loadedMilesPct` | MetricDto | no | `loaded_miles / (loaded_miles + empty_miles)` from completed trips |
| `fleetUtilizationPct` | MetricDto | no | Always `UNAVAILABLE`, reason `NO_VEHICLE_AVAILABILITY_HISTORY` |
| `difotPct` | MetricDto | no | Always `UNAVAILABLE`, reason `DIFOT_NOT_DEFINED_IN_SYSTEM` |
| `completeness` | `ReportCompleteness` | no | Source row counts, unavailable names, limitations |

`ReportCompleteness`:

| Field | Type | Meaning |
| --- | --- | --- |
| `sourceRowCounts` | object<string,int> | Rows actually read: `trucks`, `activeCustomers`, `dispatchedTrucksInPeriod`, `eligibleDeliveredLoads`, `completedTripsInPeriod` |
| `unavailableMetrics` | string[] | Names of metrics returned `UNAVAILABLE` |
| `limitations` | string[] | Explicit semantic caveats |

Metric reason codes used: `NO_DELIVERED_LOADS_IN_PERIOD`,
`NO_TRUCKS_IN_FLEET`, `NO_COMPLETED_TRIPS_IN_PERIOD`,
`NO_VALID_TRIP_MILEAGE_ROWS`, `TRIPS_MISSING_OR_INCONSISTENT_MILEAGE`,
`ZERO_RECORDED_LOADED_AND_DEADHEAD_MILES`,
`NO_VEHICLE_AVAILABILITY_HISTORY`, `DIFOT_NOT_DEFINED_IN_SYSTEM`.

### HTTP status

- `200` report returned (including all-unavailable reports)
- `400 INVALID_REPORT_PERIOD` when `from > to`
- `400 MISSING_REQUEST_PARAMETER` when `from`/`to` is absent
- `401`, `403`, `500`

### Pagination

None. The response is one aggregate; it is never assembled from a page.

### Sample

```http
GET /api/reports/executive-summary?from=2026-10-01&to=2026-10-31
Authorization: Bearer <JWT>
```

```json
{
  "success": true,
  "code": "OK",
  "message": "Request completed successfully",
  "data": {
    "period": { "from": "2026-10-01", "to": "2026-10-31" },
    "generatedAt": "2026-11-14T03:00:00Z",
    "fleetSize": {
      "code": "FLEET_SIZE", "value": 2, "unit": "VEHICLES",
      "numerator": null, "denominator": null, "availability": "AVAILABLE",
      "basis": "TRUCK_TABLE_ALL_STATUSES", "reason": null
    },
    "activeCustomers": {
      "code": "ACTIVE_CUSTOMERS", "value": 2, "unit": "CUSTOMERS",
      "numerator": null, "denominator": null, "availability": "AVAILABLE",
      "basis": "CUSTOMER_STATUS_ACTIVE", "reason": null
    },
    "onTimeDeliveryPct": {
      "code": "ON_TIME_DELIVERY_PCT", "value": null, "unit": "PERCENT",
      "numerator": null, "denominator": null, "availability": "UNAVAILABLE",
      "basis": null, "reason": "NO_DELIVERED_LOADS_IN_PERIOD"
    },
    "trucksWithLoadsPct": {
      "code": "TRUCKS_WITH_LOADS_PCT", "value": 100.00, "unit": "PERCENT",
      "numerator": 2, "denominator": 2, "availability": "AVAILABLE",
      "basis": "DISPATCHED_TRIPS_IN_PERIOD_OVER_ALL_TRUCKS", "reason": null
    },
    "loadedMilesPct": {
      "code": "LOADED_MILES_PCT", "value": 75.00, "unit": "PERCENT",
      "numerator": 150.000, "denominator": 200.000, "availability": "AVAILABLE",
      "basis": "TRIPS_LOADED_AND_EMPTY_MILES", "reason": null
    },
    "fleetUtilizationPct": {
      "code": "FLEET_UTILIZATION_PCT", "value": null, "unit": "PERCENT",
      "numerator": null, "denominator": null, "availability": "UNAVAILABLE",
      "basis": null, "reason": "NO_VEHICLE_AVAILABILITY_HISTORY"
    },
    "difotPct": {
      "code": "DIFOT_PCT", "value": null, "unit": "PERCENT",
      "numerator": null, "denominator": null, "availability": "UNAVAILABLE",
      "basis": null, "reason": "DIFOT_NOT_DEFINED_IN_SYSTEM"
    },
    "completeness": {
      "sourceRowCounts": {
        "trucks": 2, "activeCustomers": 2, "dispatchedTrucksInPeriod": 2,
        "eligibleDeliveredLoads": 0, "completedTripsInPeriod": 2
      },
      "unavailableMetrics": ["FLEET_UTILIZATION_PCT", "DIFOT_PCT", "ON_TIME_DELIVERY_PCT"],
      "limitations": [
        "ACTIVE_CUSTOMERS_IS_THE_CURRENT_STATUS_SNAPSHOT_NOT_A_PERIOD_END_HISTORY",
        "FLEET_SIZE_COUNTS_ALL_TRUCK_ROWS_INCLUDING_INACTIVE",
        "TRUCKS_WITH_LOADS_USES_DISPATCHED_TRIPS_IN_PERIOD_OVER_ALL_TRUCKS",
        "FLEET_UTILIZATION_REQUIRES_A_VEHICLE_AVAILABILITY_HISTORY",
        "DIFOT_HAS_NO_DEFINED_SOURCE_IN_CURRENT_SCHEMA"
      ]
    }
  },
  "errors": [],
  "meta": { "timestamp": "2026-11-14T03:00:00Z", "path": "/api/reports/executive-summary", "requestId": "..." }
}
```

The values above match the PostgreSQL fixtures and assertions in
`ExecutiveReportingPostgresTest`.

### Tests

`ExecutiveReportingPostgresTest.executiveSummaryUsesRealCountsAndExplicitUnavailableMetrics`
and `emptyPeriodReturnsRealZerosButUnavailableRatiosInsteadOfGuesses`.
`ReportControllerWebMvcTest.testExecutiveSummaryShape` pins the JSON shape.
`SecurityAccessControlTest.dispatcherCanReadOperationalReportsButNotFinancialReports`
pins DISPATCHER denial.

### Frontend files

`src/features/executive/api/executive.queries.ts`,
`src/features/executive/config/executive.contract.ts`,
`src/features/executive/**`, `src/types/reports/report.dto.ts`.

### Allowed / forbidden

Allowed: call the endpoint with explicit inclusive dates; render an empty frame
with `reason` for `UNAVAILABLE`; show `completeness`.
Forbidden: treating `fleetUtilizationPct` or `difotPct` as zero; computing
`activeCustomers` changes client-side; summing paginated lists; using
`loads.distance` as mileage.

### Limitations

- `fleetSize` and `activeCustomers` are current table snapshots, not historical
  as-of-period values; no status-history table exists.
- `fleetUtilizationPct` needs vehicle availability history that the schema does
  not store.
- DIFOT is not defined in any backend source.
- OTD cannot distinguish "no delivered loads" from "delivered loads without a
  requested delivery date"; both yield `NO_DELIVERED_LOADS_IN_PERIOD`.

---

## BE-031b — Cost breakdown by category

Status: **READY_FOR_FRONTEND**
Backend commit: `2328e76`
Endpoint: `GET /api/reports/costs/by-category`

### Request

| Parameter | Type | Required | Default | Notes |
| --- | --- | --- | --- | --- |
| `from` | ISO date | yes | — | Inclusive |
| `to` | ISO date | yes | — | Inclusive |
| `currency` | string | no | `USD` | ISO-4217-shaped; rows of other currencies are not mixed |

### Authorization

Same finance matrix as BE-031a: `ADMIN`, `ACCOUNTANT`, `PAYROLL`,
`PAYROLL_MANAGER`. DISPATCHER/DRIVER 403; anonymous 401.

### Source and double-count rule

Only `expenses` in status `APPROVED` are summed. The service does **not** add:

- `shipment_costs` rows with `sourceType=EXPENSE` (derived projections of the
  same approved expense);
- `shipment_costs`/allocation rows with `sourceType=ALLOCATION` or
  `costBasis=ESTIMATE` (allocator estimates);
- `maintenance_records`, because the legacy table stores labor/parts/total but
  no currency.

`maintenanceRecordCount > 0` makes `totalCost` `PARTIAL` and separates
`maintenanceCost` as `UNAVAILABLE` with
`MAINTENANCE_CURRENCY_NOT_STORED`.

### Response (`data`)

| Field | Type | Null | Meaning |
| --- | --- | --- | --- |
| `currency` | string | no | Normalized requested currency |
| `period` | `{from,to}` | no | Echoed requested period |
| `previousPeriod` | `{from,to}` | no | Equal-length inclusive range immediately before |
| `totalCost` | MetricDto | no | Approved expense total |
| `maintenanceCost` | MetricDto | no | `UNAVAILABLE` when maintenance rows exist; `0.00` AVAILABLE when none |
| `maintenanceRecordCount` | int | no | Rows counted but excluded from currency total |
| `ambiguousTruckLinkCount` | int | no | Rows with two different truck FKs |
| `categories` | array | no | May be empty; sorted by current total descending |
| `completeness` | `ReportCompleteness` | no | Row counts and limitations |

`categories[]`:

| Field | Type | Null | Meaning |
| --- | --- | --- | --- |
| `category` | string | no | Uppercased/normalized stored `expenses.category`; blank becomes `UNCATEGORIZED` |
| `currentTotal` | MetricDto | no | Approved expense sum in period |
| `previousTotal` | MetricDto | no | Same category in previous period; `UNAVAILABLE` on previous-period currency mismatch |
| `shareOfTotal` | MetricDto | no | `currentTotal/totalCost*100`; `UNAVAILABLE` + `ZERO_TOTAL_COST` when total is 0 |
| `currentRowCount` | int | no | Approved current rows |
| `previousRowCount` | int | no | Approved previous rows; 0 when previous is unavailable |

The previous window for `from=2026-10-01&to=2026-10-31` is
`2026-08-31..2026-09-30` (same 31-day count, inclusive display).

### HTTP status

`200`; `400 INVALID_REPORT_PERIOD`; `400 MISSING_REQUEST_PARAMETER`; `401`;
`403`; currency mismatch (`422`/`400` per `CurrencyGuard`); `500`.

### Pagination

None. All approved rows in the window are aggregated server-side.

### Sample

```http
GET /api/reports/costs/by-category?from=2026-10-01&to=2026-10-31&currency=USD
Authorization: Bearer <JWT>
```

```json
{
  "success": true,
  "code": "OK",
  "data": {
    "currency": "USD",
    "period": { "from": "2026-10-01", "to": "2026-10-31" },
    "previousPeriod": { "from": "2026-08-31", "to": "2026-09-30" },
    "totalCost": {
      "code": "TOTAL_COST", "value": 160.00, "unit": "USD",
      "numerator": null, "denominator": null, "availability": "PARTIAL",
      "basis": "APPROVED_EXPENSES",
      "reason": "MAINTENANCE_RECORDS_EXCLUDED_CURRENCY_NOT_STORED"
    },
    "maintenanceCost": {
      "code": "MAINTENANCE_COST", "value": null, "unit": "USD",
      "numerator": null, "denominator": null, "availability": "UNAVAILABLE",
      "basis": null, "reason": "MAINTENANCE_CURRENCY_NOT_STORED"
    },
    "maintenanceRecordCount": 1,
    "ambiguousTruckLinkCount": 1,
    "categories": [
      {
        "category": "FUEL",
        "currentTotal": { "code": "CATEGORY_COST", "value": 100.00, "unit": "USD", "availability": "AVAILABLE", "basis": "APPROVED_EXPENSES_BY_CATEGORY" },
        "previousTotal": { "code": "CATEGORY_COST_PREVIOUS", "value": 80.00, "unit": "USD", "availability": "AVAILABLE", "basis": "APPROVED_EXPENSES_BY_CATEGORY_PREVIOUS_PERIOD" },
        "shareOfTotal": { "code": "COST_CATEGORY_SHARE", "value": 62.50, "unit": "PERCENT", "availability": "PARTIAL", "reason": "MAINTENANCE_RECORDS_EXCLUDED_CURRENCY_NOT_STORED" },
        "currentRowCount": 1, "previousRowCount": 1
      },
      {
        "category": "MAINTENANCE",
        "currentTotal": { "code": "CATEGORY_COST", "value": 50.00, "unit": "USD", "availability": "AVAILABLE", "basis": "APPROVED_EXPENSES_BY_CATEGORY" },
        "previousTotal": { "code": "CATEGORY_COST_PREVIOUS", "value": 0.00, "unit": "USD", "availability": "AVAILABLE", "basis": "APPROVED_EXPENSES_BY_CATEGORY_PREVIOUS_PERIOD" },
        "shareOfTotal": { "code": "COST_CATEGORY_SHARE", "value": 31.25, "unit": "PERCENT", "availability": "PARTIAL", "reason": "MAINTENANCE_RECORDS_EXCLUDED_CURRENCY_NOT_STORED" },
        "currentRowCount": 1, "previousRowCount": 0
      },
      {
        "category": "OTHER",
        "currentTotal": { "code": "CATEGORY_COST", "value": 10.00, "unit": "USD", "availability": "AVAILABLE", "basis": "APPROVED_EXPENSES_BY_CATEGORY" },
        "previousTotal": { "code": "CATEGORY_COST_PREVIOUS", "value": 0.00, "unit": "USD", "availability": "AVAILABLE", "basis": "APPROVED_EXPENSES_BY_CATEGORY_PREVIOUS_PERIOD" },
        "shareOfTotal": { "code": "COST_CATEGORY_SHARE", "value": 6.25, "unit": "PERCENT", "availability": "PARTIAL", "reason": "MAINTENANCE_RECORDS_EXCLUDED_CURRENCY_NOT_STORED" },
        "currentRowCount": 1, "previousRowCount": 0
      }
    ],
    "completeness": {
      "sourceRowCounts": {
        "approvedExpenseRowsCurrentPeriod": 3,
        "approvedExpenseRowsPreviousPeriod": 1,
        "maintenanceRecordRowsCurrentPeriod": 1,
        "ambiguousTruckLinkRowsCurrentPeriod": 1
      },
      "unavailableMetrics": ["MAINTENANCE_COST"],
      "limitations": [
        "SHIPMENT_COSTS_EXCLUDED_AS_DERIVED_FROM_APPROVED_EXPENSES",
        "ALLOCATION_COSTS_EXCLUDED_AS_ESTIMATES",
        "CATEGORY_IS_THE_NORMALIZED_EXPENSE_CATEGORY_VALUE",
        "MAINTENANCE_RECORDS_OUTSIDE_CURRENCY_TOTAL"
      ]
    }
  }
}
```

The values match the PostgreSQL fixtures and assertions in
`ExecutiveReportingPostgresTest.costBreakdownCountsApprovedExpensesOnceAndExcludesMaintenanceAndDerivedRows`.

### Tests

Integration test above; `emptyPeriodReturnsRealZerosButUnavailableRatiosInsteadOfGuesses`
(empty period: zero total, zero categories, no maintenance);
`ReportControllerWebMvcTest.testCostBreakdownShape` (JSON contract).

### Frontend files

`src/features/executive/**`, cost widgets that were preserved but dormant.

### Allowed / forbidden

Allowed: render `PARTIAL` with its reason; show maintenance record count without
a currency amount.
Forbidden: adding `maintenanceCost` to `totalCost`; summing `shipment_costs`
again; inventing category names or a curated category list; dividing by a zero
total.

### Limitations

- Maintenance rows cannot join a currency total (`maintenance_records` has no
  currency column).
- Expense category is free text in storage; the server only trims/uppercases it.
- `ambiguousTruckLinkCount` counts rows with two different truck FKs; it does
  not pick one.
- All approved rows of a currency must match the requested currency; the report
  fails rather than converting.

---

## BE-031c — Customer concentration

Status: **READY_FOR_FRONTEND**
Backend commit: `2328e76`
Endpoint: `GET /api/reports/customers/concentration`

### Request

| Parameter | Type | Required | Default | Notes |
| --- | --- | --- | --- | --- |
| `from` | ISO date | yes | — | Invoice `createdAt` inclusive lower bound |
| `to` | ISO date | yes | — | Inclusive upper bound |
| `currency` | string | no | `USD` | Applies to invoice subtotal currency |
| `limit` | int | no | `10` | `1..100`; only trims returned rows |

### Authorization

`ADMIN`, `ACCOUNTANT`, `PAYROLL`, `PAYROLL_MANAGER`. DISPATCHER/DRIVER 403;
anonymous 401.

### Semantics

- Revenue per invoice: `subtotalAmount * economicSign()`.
- Only statuses `ISSUED`, `SENT`, `PARTIALLY_PAID`, `PAID` count.
- Credit notes carry `economicSign = -1` and reduce the customer's revenue.
- Invoices without a customer are counted in `unlinkedRevenue` and
  `invoicesWithoutCustomer`, and are excluded from the share/HHI denominator.
- Top-N shares and HHI are computed over the full attributed customer set before
  `limit` trims `rows`. `customersReturned` proves the trim.
- `customersWithoutRevenue = COUNT(customers) - customersConsidered`, floored at 0.
- No gross margin, customer DSO or revenue per mile is reported: cost and
  mileage are not allocated to customers.

### Response (`data`)

| Field | Type | Null | Meaning |
| --- | --- | --- | --- |
| `currency` | string | no | Normalized |
| `period` | `{from,to}` | no | Echoed |
| `totalRevenue` | MetricDto | no | Attributed + unlinked invoice revenue |
| `attributedRevenue` | MetricDto | no | `UNAVAILABLE` + `NON_POSITIVE_ATTRIBUTED_REVENUE` when <= 0 |
| `unlinkedRevenue` | MetricDto | no | Revenue on invoices with no customer |
| `top1Share` | MetricDto | no | Sum of largest 1 / attributedRevenue * 100 |
| `top3Share` | MetricDto | no | Same for 3 |
| `top5Share` | MetricDto | no | Same for 5 |
| `hhi` | MetricDto | no | Sum of squared shares * 10000, scale 2 |
| `customersConsidered` | int | no | Customers with attributed revenue in period |
| `customersReturned` | int | no | `min(limit, customersConsidered)` |
| `customersWithoutRevenue` | int | no | Total customers minus considered, floored at 0 |
| `invoicesWithoutCustomer` | int | no | Revenue-bearing invoice rows with null customer |
| `limit` | int | no | Effective requested limit |
| `rows` | array | no | Sorted revenue descending, then name; at most `limit` |
| `completeness` | ReportCompleteness | no | Invoice/customer row counts and limitations |

`rows[]`:

| Field | Type | Null | Meaning |
| --- | --- | --- | --- |
| `customerId` | UUID | no | Customer id |
| `customerName` | string | yes | Stored name |
| `revenue` | MetricDto | no | Rounded customer revenue; unit = currency |
| `shareOfRevenue` | MetricDto | no | Percent of attributed revenue |
| `invoiceCount` | int | no | Revenue-bearing invoices for the customer |

### HTTP status

`200`; `400 INVALID_REPORT_LIMIT` for limit outside 1..100;
`400 INVALID_REPORT_PERIOD`; `401`; `403`; currency mismatch; `500`.

### Pagination

None. `limit` trims display only; all aggregation happens over the full dataset.
There is no cursor or page parameter.

### Sample

```http
GET /api/reports/customers/concentration?from=2026-10-01&to=2026-10-31&currency=USD&limit=1
Authorization: Bearer <JWT>
```

```json
{
  "success": true,
  "code": "OK",
  "data": {
    "currency": "USD",
    "period": { "from": "2026-10-01", "to": "2026-10-31" },
    "totalRevenue": { "code": "TOTAL_REVENUE", "value": 2300.00, "unit": "USD", "availability": "AVAILABLE", "basis": "ATTRIBUTED_PLUS_UNLINKED_INVOICE_REVENUE" },
    "attributedRevenue": { "code": "ATTRIBUTED_REVENUE", "value": 2100.00, "unit": "USD", "availability": "AVAILABLE", "basis": "INVOICE_SUBTOTAL_TIMES_ECONOMIC_SIGN_WITH_CUSTOMER_LINK" },
    "unlinkedRevenue": { "code": "UNLINKED_REVENUE", "value": 200.00, "unit": "USD", "availability": "AVAILABLE", "basis": "INVOICES_WITHOUT_CUSTOMER" },
    "top1Share": { "code": "TOP_1_SHARE", "value": 61.90, "unit": "PERCENT", "numerator": 1300.00, "denominator": 2100.00, "availability": "AVAILABLE", "basis": "ATTRIBUTED_REVENUE_FULL_DATASET" },
    "top3Share": { "code": "TOP_3_SHARE", "value": 100.00, "unit": "PERCENT", "availability": "AVAILABLE", "basis": "ATTRIBUTED_REVENUE_FULL_DATASET" },
    "top5Share": { "code": "TOP_5_SHARE", "value": 100.00, "unit": "PERCENT", "availability": "AVAILABLE", "basis": "ATTRIBUTED_REVENUE_FULL_DATASET" },
    "hhi": { "code": "HHI", "value": 5283.45, "unit": "INDEX_0_TO_10000", "availability": "AVAILABLE", "basis": "ATTRIBUTED_REVENUE_FULL_DATASET" },
    "customersConsidered": 2,
    "customersReturned": 1,
    "customersWithoutRevenue": 1,
    "invoicesWithoutCustomer": 1,
    "limit": 1,
    "rows": [
      {
        "customerId": "00000000-0000-0000-0000-000000000001",
        "customerName": "Acme",
        "revenue": { "code": "CUSTOMER_REVENUE", "value": 1300.00, "unit": "USD", "availability": "AVAILABLE", "basis": "INVOICE_SUBTOTAL_TIMES_ECONOMIC_SIGN_BY_INVOICE_CREATED_AT" },
        "shareOfRevenue": { "code": "CUSTOMER_REVENUE_SHARE", "value": 61.90, "unit": "PERCENT", "numerator": 1300.00, "denominator": 2100.00, "availability": "AVAILABLE", "basis": "ATTRIBUTED_REVENUE" },
        "invoiceCount": 2
      }
    ],
    "completeness": {
      "sourceRowCounts": {
        "invoicesReadInPeriod": 5,
        "revenueBearingInvoices": 5,
        "customersWithRevenue": 2,
        "invoicesWithoutCustomer": 1
      },
      "unavailableMetrics": ["GROSS_MARGIN_PERCENT", "CUSTOMER_DSO_DAYS", "CUSTOMER_REVENUE_PER_MILE"],
      "limitations": [
        "SHARES_AND_HHI_USE_ATTRIBUTED_REVENUE_ONLY",
        "TOP_N_AND_HHI_ARE_COMPUTED_BEFORE_LIMIT_IS_APPLIED",
        "REVENUE_IS_RECOGNIZED_BY_INVOICE_CREATED_AT",
        "CREDIT_NOTES_ARE_NETTED_THROUGH_ECONOMIC_SIGN",
        "GROSS_MARGIN_IS_NOT_REPORTED_BECAUSE_COST_HAS_NO_CUSTOMER_ALLOCATION",
        "REVENUE_PER_MILE_AND_CUSTOMER_DSO_HAVE_NO_CUSTOMER_MILEAGE_ALLOCATION"
      ]
    }
  }
}
```

The values match the PostgreSQL fixtures and assertions in
`ExecutiveReportingPostgresTest.customerConcentrationComputesSharesOverAllAttributedCustomersBeforeLimit`.

### Tests

Integration test above; empty-period test (total 0, attributed UNAVAILABLE,
top1 reason `NON_POSITIVE_ATTRIBUTED_REVENUE`, zero rows);
`ReportControllerWebMvcTest.testCustomerConcentrationShape` and
`testCustomerConcentrationRejectsInvalidLimit`.

### Frontend files

`src/features/executive/**`, `src/types/reports/report.dto.ts`.

### Allowed / forbidden

Allowed: use server-computed `top1/3/5Share` and `hhi`; show unlinked revenue
separately; show the trim via `customersReturned`.
Forbidden: recomputing HHI/shares from `rows`; treating unlinked revenue as a
customer; adding gross margin; comparing currencies.

### Limitations

- No cost allocation to customer exists, so customer gross margin cannot be
  produced.
- Revenue is invoice-created-at based; cash timing is not part of this report.
- `customersWithoutRevenue` uses the current customer table count.

---

## BE-031d — Receivables aging

Status: **READY_FOR_FRONTEND**
Backend commit: `2328e76`
Endpoint: `GET /api/reports/receivables/aging`

### Request

| Parameter | Type | Required | Default | Notes |
| --- | --- | --- | --- | --- |
| `asOf` | ISO date | yes | — | Aging reference date |
| `from` | ISO date | no | — | DSO revenue window start; must be paired with `to` |
| `to` | ISO date | no | — | DSO revenue window end; must be paired with `from` |
| `currency` | string | no | `USD` | Invoice/payment currency |

`from`/`to` are only for the DSO denominator. Omitting both returns the aging
buckets with `dsoDays` unavailable (`REVENUE_WINDOW_REQUIRED`).

### Authorization

`ADMIN`, `ACCOUNTANT`, `PAYROLL`, `PAYROLL_MANAGER`. DISPATCHER/DRIVER 403;
anonymous 401.

### Semantics

- Candidate invoices: status in `ISSUED`, `SENT`, `PARTIALLY_PAID`, `PAID`.
- Outstanding = `invoice.totalAmount - SUM(settled payments)`.
- Settled payment statuses: `COMPLETED`, `PAID`, `SUCCEEDED`, `SETTLED`.
- `PENDING`, `CANCELLED`, `VOID` are not settled. Unknown payment statuses are
  counted in `unresolvedPaymentStatusCount`, not counted as paid.
- Negative outstanding is clamped to 0 and counted in `overpaidInvoiceCount`.
- Credit notes and invoices whose stored economic sign is inconsistent are
  excluded and counted in `completeness.sourceRowCounts`
  (`creditNotesExcluded`, `invalidEconomicSignInvoicesExcluded`).
- A missing due date goes to `noDueDate`; it is never folded into `current`.
- Status/payment mismatch rules:
  - `PAID` with outstanding > 0
  - `PARTIALLY_PAID` with outstanding = 0 or outstanding >= total
  - `ISSUED`/`SENT` with outstanding = 0
- DSO = `outstanding / windowRevenue * windowDays`, reported `PARTIAL` with
  `PERIOD_END_DSO_APPROXIMATION`.

### Response (`data`)

| Field | Type | Null | Meaning |
| --- | --- | --- | --- |
| `currency` | string | no | Normalized |
| `asOf` | ISO date | no | Echoed |
| `revenueWindow` | `{from,to}` | yes | Null when DSO window omitted |
| `outstandingTotal` | MetricDto | no | Sum of positive outstanding |
| `overdueTotal` | MetricDto | no | Outstanding with due date before `asOf` |
| `dsoDays` | MetricDto | no | `REVENUE_WINDOW_REQUIRED`, `ZERO_WINDOW_REVENUE`, `ZERO_OUTSTANDING`, or `PARTIAL` approximation |
| `buckets` | array(6) | no | Fixed order: `current`, `days1To30`, `days31To60`, `days61To90`, `over90`, `noDueDate` |
| `invoiceCount` | int | no | Open invoices contributing to buckets |
| `invoicesWithoutDueDate` | int | no | Open invoices in `noDueDate` |
| `invoicesWithStatusPaymentMismatch` | int | no | Count only; mismatches are not silently resolved |
| `unresolvedPaymentStatusCount` | int | no | Payments with an unknown status or null amount among settled statuses |
| `overpaidInvoiceCount` | int | no | Invoices with negative derived outstanding |
| `completeness` | ReportCompleteness | no | Counts and limitations |

`buckets[]`:

| Field | Type | Null | Meaning |
| --- | --- | --- | --- |
| `id` | string | no | One of the six fixed ids |
| `amount` | MetricDto | no | Outstanding in bucket |
| `shareOfOutstanding` | MetricDto | no | Percent; `UNAVAILABLE` + `ZERO_OUTSTANDING` when total is 0 |
| `invoiceCount` | int | no | Invoices in bucket |

### HTTP status

`200`; `400 MISSING_REQUEST_PARAMETER` (no `asOf`);
`400 INVALID_REPORT_PERIOD` (from > to);
`400 INCOMPLETE_REVENUE_WINDOW` (only one of from/to);
`401`; `403`; currency mismatch; `500`.

### Pagination

None. All open invoices are aggregated; buckets are always six entries.

### Sample

```http
GET /api/reports/receivables/aging?asOf=2026-11-15&from=2026-10-01&to=2026-10-31&currency=USD
Authorization: Bearer <JWT>
```

```json
{
  "success": true,
  "code": "OK",
  "data": {
    "currency": "USD",
    "asOf": "2026-11-15",
    "revenueWindow": { "from": "2026-10-01", "to": "2026-10-31" },
    "outstandingTotal": { "code": "OUTSTANDING_TOTAL", "value": 1800.00, "unit": "USD", "availability": "AVAILABLE", "basis": "INVOICE_TOTAL_MINUS_SETTLED_PAYMENTS" },
    "overdueTotal": { "code": "OVERDUE_TOTAL", "value": 1300.00, "unit": "USD", "availability": "AVAILABLE", "basis": "OUTSTANDING_WITH_DUE_DATE_BEFORE_AS_OF" },
    "dsoDays": { "code": "DSO_DAYS", "value": 24.26, "unit": "DAYS", "numerator": 1800.00, "denominator": 2300.00, "availability": "PARTIAL", "basis": "OUTSTANDING_AT_AS_OF_OVER_WINDOW_REVENUE", "reason": "PERIOD_END_DSO_APPROXIMATION" },
    "buckets": [
      { "id": "current", "amount": { "code": "AGING_BUCKET_AMOUNT", "value": 300.00, "unit": "USD", "availability": "AVAILABLE", "basis": "OUTSTANDING_IN_BUCKET" }, "shareOfOutstanding": { "code": "AGING_BUCKET_SHARE", "value": 16.67, "unit": "PERCENT", "availability": "AVAILABLE", "basis": "TOTAL_OUTSTANDING" }, "invoiceCount": 1 },
      { "id": "days1To30", "amount": { "code": "AGING_BUCKET_AMOUNT", "value": 300.00, "unit": "USD", "availability": "AVAILABLE", "basis": "OUTSTANDING_IN_BUCKET" }, "shareOfOutstanding": { "code": "AGING_BUCKET_SHARE", "value": 16.67, "unit": "PERCENT", "availability": "AVAILABLE", "basis": "TOTAL_OUTSTANDING" }, "invoiceCount": 1 },
      { "id": "days31To60", "amount": { "code": "AGING_BUCKET_AMOUNT", "value": 1000.00, "unit": "USD", "availability": "AVAILABLE", "basis": "OUTSTANDING_IN_BUCKET" }, "shareOfOutstanding": { "code": "AGING_BUCKET_SHARE", "value": 55.56, "unit": "PERCENT", "availability": "AVAILABLE", "basis": "TOTAL_OUTSTANDING" }, "invoiceCount": 1 },
      { "id": "days61To90", "amount": { "code": "AGING_BUCKET_AMOUNT", "value": 0.00, "unit": "USD", "availability": "AVAILABLE", "basis": "OUTSTANDING_IN_BUCKET" }, "shareOfOutstanding": { "code": "AGING_BUCKET_SHARE", "value": 0.00, "unit": "PERCENT", "availability": "AVAILABLE", "basis": "TOTAL_OUTSTANDING" }, "invoiceCount": 0 },
      { "id": "over90", "amount": { "code": "AGING_BUCKET_AMOUNT", "value": 0.00, "unit": "USD", "availability": "AVAILABLE", "basis": "OUTSTANDING_IN_BUCKET" }, "shareOfOutstanding": { "code": "AGING_BUCKET_SHARE", "value": 0.00, "unit": "PERCENT", "availability": "AVAILABLE", "basis": "TOTAL_OUTSTANDING" }, "invoiceCount": 0 },
      { "id": "noDueDate", "amount": { "code": "AGING_BUCKET_AMOUNT", "value": 200.00, "unit": "USD", "availability": "AVAILABLE", "basis": "OUTSTANDING_IN_BUCKET" }, "shareOfOutstanding": { "code": "AGING_BUCKET_SHARE", "value": 11.11, "unit": "PERCENT", "availability": "AVAILABLE", "basis": "TOTAL_OUTSTANDING" }, "invoiceCount": 1 }
    ],
    "invoiceCount": 4,
    "invoicesWithoutDueDate": 1,
    "invoicesWithStatusPaymentMismatch": 1,
    "unresolvedPaymentStatusCount": 0,
    "overpaidInvoiceCount": 0,
    "completeness": {
      "sourceRowCounts": {
        "revenueBearingInvoices": 6,
        "openInvoices": 4,
        "settledPayments": 2,
        "pendingOrVoidPayments": 1,
        "unresolvedPayments": 0,
        "creditNotesExcluded": 0,
        "invalidEconomicSignInvoicesExcluded": 1
      },
      "unavailableMetrics": [],
      "limitations": [
        "OUTSTANDING_IS_INVOICE_TOTAL_MINUS_SETTLED_PAYMENTS",
        "PENDING_CANCELLED_AND_VOID_PAYMENTS_ARE_NOT_SETTLED",
        "NO_DUE_DATE_IS_A_SEPARATE_BUCKET_AND_NOT_CURRENT",
        "STATUS_PAYMENT_MISMATCHES_ARE_COUNTED_NOT_RESOLVED",
        "CREDIT_NOTES_ARE_EXCLUDED_FROM_RECEIVABLES",
        "INVALID_ECONOMIC_SIGN_INVOICES_ARE_EXCLUDED_AND_COUNTED",
        "DSO_IS_A_PERIOD_END_APPROXIMATION_USING_WINDOW_REVENUE"
      ]
    }
  }
}
```

The values match the PostgreSQL fixtures and assertions in
`ExecutiveReportingPostgresTest.receivablesAgingUsesSettledPaymentsAndKeepsNoDueDateSeparate`.

### Tests

Integration test above (paid, partial, unpaid, overdue, no due date,
status/payment mismatch, PENDING payment, invalid legacy sign, DSO);
`ReportControllerWebMvcTest.testReceivablesAgingShape`.

### Frontend files

`src/features/executive/**`, `src/types/reports/report.dto.ts`.

### Allowed / forbidden

Allowed: render all six buckets, including zero rows; show
`invoicesWithStatusPaymentMismatch` as a data-quality indicator; label DSO as an
approximation.
Forbidden: inferring paid from invoice status; merging `noDueDate` into
`current`; treating unknown payments as settled; client-side DSO.

### Limitations

- DSO is a period-end approximation using window revenue, not a cash-flow
  turnover series.
- Aging is as-of current open invoices; there is no historical snapshot of the
  receivable balance at `asOf`.
- Credit notes are excluded from aging (they are not collectible debits) rather
  than applied to specific invoices.
- A status/payment mismatch is counted, not corrected.

---

## BE-032 — Terminal containers

Status: **READY_FOR_FRONTEND**
Backend commit: `2328e76`
Endpoint: `GET /api/containers`

### Request

| Parameter | Type | Required | Default | Notes |
| --- | --- | --- | --- | --- |
| `currentTerminalId` | UUID | no | — | Exact FK filter; unknown id returns 404 |
| `page` | int | no | `1` | 1-based; values <1 normalize to 1 |
| `pageSize` | int | no | `20` | Clamped `1..100` |
| `orderBy` | string | no | `number` | Allowed: `id`, `number`, `isoType`, `status`, `createdAt` |
| `descending` | boolean | no | `false` | Sort direction |

No request body. The endpoint is read-only; there is no create/update/delete.

### Authorization

`ADMIN`, `ACCOUNTANT`, `DISPATCHER`. `DRIVER` and `PAYROLL` receive 403;
anonymous 401. This matches `/api/terminals/**`.

### Response (`data` = `PagedResponse<ContainerView>`)

| Field | Type | Null | Meaning |
| --- | --- | --- | --- |
| `items` | array | no | Page rows |
| `totalItems` | long | no | Total matching rows |
| `totalPages` | int | no | Total pages |
| `currentPage` | int | no | 1-based |
| `pageSize` | int | no | Effective size |
| `hasNext` | boolean | no | Next page exists |

`items[]`:

| Field | Type | Null | DB source |
| --- | --- | --- | --- |
| `id` | UUID | no | `containers.id` |
| `number` | string | no | `number` (max 11) |
| `isoType` | string | no | `iso_type` |
| `sealNumber` | string | yes | `seal_number` |
| `bookingReference` | string | yes | `booking_reference` |
| `billOfLadingNumber` | string | yes | `bill_of_lading_number` |
| `isLaden` | boolean | no | `is_laden` |
| `grossWeight` | decimal | no | `gross_weight` |
| `status` | string | no | Stored status |
| `currentTerminalId` | UUID | yes | `current_terminal_id` FK; null when unassigned |
| `notes` | string | yes | `notes` |
| `loadedAt` | timestamp | yes | `loaded_at` |
| `deliveredAt` | timestamp | yes | `delivered_at` |
| `returnedAt` | timestamp | yes | `returned_at` |
| `createdAt` | timestamp | yes | Audit |
| `createdBy` | string | yes | Audit |
| `lastModifiedAt` | timestamp | yes | Audit |
| `lastModifiedBy` | string | yes | Audit |

### Semantics

`currentTerminalId` is read directly from the existing
`containers.current_terminal_id` foreign key. It is not inferred from movement
history; no such history table exists. Filtering is server-side and paginated.

### HTTP status

`200`; `400 INVALID_SORT_FIELD` for unsupported `orderBy`;
`404` when `currentTerminalId` does not exist; `401`; `403`; `500`.

### Sample

```http
GET /api/containers?currentTerminalId=0f0a1e02-1c5b-4b0e-9f6a-2f7d7a1e1111&page=1&pageSize=1
Authorization: Bearer <JWT>
```

```json
{
  "success": true,
  "code": "OK",
  "data": {
    "items": [
      {
        "id": "4b9f7e80-9a6e-4ce0-a6b5-1f2f3d4c5e6f",
        "number": "CNT00000001",
        "isoType": "40GP",
        "sealNumber": null,
        "bookingReference": null,
        "billOfLadingNumber": null,
        "isLaden": false,
        "grossWeight": 1000.00,
        "status": "available",
        "currentTerminalId": "0f0a1e02-1c5b-4b0e-9f6a-2f7d7a1e1111",
        "notes": null,
        "loadedAt": null,
        "deliveredAt": null,
        "returnedAt": null,
        "createdAt": "2026-11-14T03:00:00Z",
        "createdBy": "system",
        "lastModifiedAt": null,
        "lastModifiedBy": null
      }
    ],
    "totalItems": 2,
    "totalPages": 2,
    "currentPage": 1,
    "pageSize": 1,
    "hasNext": true
  }
}
```

### Tests

`ExecutiveReportingPostgresTest.containersFilterByCurrentTerminalAndPaginateServerSide`
(filter, pagination, unknown terminal, invalid sort);
`SecurityAccessControlTest.containersFollowTheOperationsMatrixExactly`
(ADMIN/ACCOUNTANT/DISPATCHER allowed, DRIVER/PAYROLL forbidden).

### Frontend files

`src/features/terminals/components/TerminalContainersTab.tsx`,
`src/types/containers/container.types.ts`,
`src/types/containers/container.dto.ts`.

### Allowed / forbidden

Allowed: enable the terminal containers tab, pass
`currentTerminalId=<id>`, use server pagination.
Forbidden: deriving container location from a trip or terminal history; client
pagination of a truncated page; sending ISO status/type values the backend does
not store.

### Limitations

- Read-only. No container create/update/move endpoint exists.
- `status` and `isoType` are stored free text; frontend enum values are only a
  UI vocabulary, not a backend enum.
- Containers with `current_terminal_id = NULL` appear only when no terminal
  filter is supplied.

---

## BE-033 — Monthly reporting mileage

Status: **READY_FOR_FRONTEND (additive field)**
Backend commit: `2328e76`
Endpoint: `GET /api/reports/financials/monthly?year=YYYY&month=M&currency=...`

### Change

`MonthlyFinancialSummary` keeps all existing fields and appends one new field:

```json
"mileage": {
  "loadedMiles": 150.000,
  "deadheadMiles": 50.000,
  "totalMiles": 220.000,
  "completedTripCount": 2,
  "excludedTripCount": 0,
  "availability": "AVAILABLE",
  "reason": null,
  "basis": "TRIPS_COMPLETED_AT_IN_PERIOD"
}
```

| Field | Type | Null | Meaning |
| --- | --- | --- | --- |
| `loadedMiles` | decimal(3dp) | yes | Sum of `trips.loaded_miles` |
| `deadheadMiles` | decimal(3dp) | yes | Sum of `trips.empty_miles` |
| `totalMiles` | decimal(3dp) | yes | Sum of `trips.actual_distance_miles` |
| `completedTripCount` | int | no | All completed, non-cancelled trips whose `completedAt` is in the month (including excluded rows) |
| `excludedTripCount` | int | no | Rows missing a non-negative loaded/empty/actual value or with `actual < loaded + empty` |
| `availability` | enum | no | `AVAILABLE`, `PARTIAL`, `UNAVAILABLE` |
| `reason` | string | yes | `NO_COMPLETED_TRIPS_IN_PERIOD`, `NO_VALID_TRIP_MILEAGE_ROWS`, `TRIPS_MISSING_OR_INCONSISTENT_MILEAGE` |
| `basis` | string | no | Always `TRIPS_COMPLETED_AT_IN_PERIOD` |

`loads.distance` is never used. When no valid row exists, all three mile values
are `null`; they are not replaced with 0.

### Tests

`ExecutiveReportingPostgresTest.monthlyFinancialsAddsExplicitTripMileageWithoutUsingLegacyLoadDistance`
(AVAILABLE path) and `incompleteTripRowsAreExcludedAndReportedAsPartialMileage`
(PARTIAL/excluded path). `ReportControllerWebMvcTest` asserts the monthly
response still exposes the existing fields plus `mileage.availability`.

### Frontend files

`src/types/reports/report.dto.ts`, monthly financial consumers.

### Limitations

- `completedTripCount` includes excluded rows; use `excludedTripCount` to see the
  subset that contributed no mileage.
- Trip mileage columns are populated by external/legacy SQL paths; no Java
  setter writes them today. Missing values are reported, never defaulted.
- Loaded/deadhead split depends on the trip rows being complete; `totalMiles`
  alone can be valid while the split is partial.

---

## BE-034 — Operations report authorization

Status: **READY_FOR_FRONTEND**
Backend commit: `2328e76`

### Verified policy

`SecurityConfig` now has, before the general report matcher:

```java
.requestMatchers(HttpMethod.GET, "/api/reports/operations/**")
.hasAnyRole("ADMIN", "ACCOUNTANT", "DISPATCHER", "PAYROLL", "PAYROLL_MANAGER")
```

Consequences:

- `GET /api/reports/operations/**` is readable by DISPATCHER.
- Any non-GET method on the same path falls through to the finance-only
  `/api/reports/**` matcher (`ADMIN`, `ACCOUNTANT`, `PAYROLL`,
  `PAYROLL_MANAGER`), so DISPATCHER cannot write.
- All other reports (financials, revenue, costs, profitability, fleet, executive)
  remain finance-only; DISPATCHER receives 403.
- No `permitAll()` was added.

Matrix:

| Principal | GET `/api/reports/operations/**` | GET other `/api/reports/**` | POST operations path |
| --- | --- | --- | --- |
| anonymous | 401 | 401 | 401 |
| ADMIN | 200 | 200 | 200 |
| ACCOUNTANT | 200 | 200 | 200 |
| PAYROLL / PAYROLL_MANAGER | 200 | 200 | 200 |
| DISPATCHER | 200 | 403 | 403 |
| DRIVER | 403 | 403 | 403 |

### Tests

`SecurityAccessControlTest.dispatcherCanReadOperationalReportsButNotFinancialReports`
and `reportsFollowTheFinanceMatrixExactly`.

### Frontend files

`src/providers/permissions/roleMatrix.ts`,
`src/features/executive/**` operational report callers.

### Allowed / forbidden

Allowed: show operational report routes to DISPATCHER.
Forbidden: showing financial/executive routes to DISPATCHER; assuming the
widening covers non-GET methods.

---

## BE-020a — Document binary download

Status: **STILL_BLOCKED — BLOCKED_EXTERNAL_DEPENDENCY**
Backend commit: not applicable (no code change)

### Evidence

- `DocumentController` exposes only `GET /api/documents`,
  `GET /api/documents/{id}` (metadata JSON) and `DELETE /api/documents/{id}`.
  There is no `GET /api/documents/{id}/download`.
- `DocumentService` has no byte read; it returns `DocumentView` metadata only.
- `Document` stores `blob_path` and `blob_container` strings, but the repository
  contains no S3/MinIO/Azure/local storage client, no credential/config binding,
  and no byte-range or content-type resolution.
- No `Content-Disposition`, stream, or `InputStreamResource` path exists in the
  document stack.

Implementing the route with metadata JSON or a fake in-memory store would
violate the requirement that the response be the real binary.

### Required resolution before READY

1. Select and configure a real object store (provider, endpoint, bucket,
   credentials, tenant isolation scheme).
2. Define safe object-key resolution from `blob_container`/`blob_path`,
   including path traversal prevention.
3. Implement authorization: the same document visibility policy as
   `GET /api/documents/{id}`, plus a signed/short-lived access decision.
4. Return `200` with `Content-Type`, `Content-Length`, safe
   `Content-Disposition: attachment; filename="..."`, and optional range support.
5. Return `401/403/404` in the shared error envelope for auth/object failures.
6. Add integration tests against the real storage adapter, including anonymous,
   wrong-role, cross-tenant/object-mismatch and traversal attempts.

### Frontend files

`src/features/documents/api/documents.api.ts`,
`src/features/documents/hooks/useDocumentUpload.ts`,
document download actions. Keep the contract flag false.

---

## BE-020b — Document multipart upload

Status: **STILL_BLOCKED — BLOCKED_EXTERNAL_DEPENDENCY**
Backend commit: not applicable (no code change)

### Evidence

- No `POST /api/documents` mapping exists.
- `DocumentService` has no create method and no `MultipartFile` dependency.
- There is no storage writer, no size/MIME enforcement, no malware/quarantine
  step, no idempotency key, and no DTO for file+metadata consistency.
- `Document` requires non-null `blob_path` and `blob_container`, so accepting
  metadata without a real binary would create dangling rows.

### Required resolution before READY

1. Same provider/config decision as BE-020a.
2. Exact multipart contract: file part name, metadata fields, link targets
   (Load/Truck/Employee), required/optional rules, max bytes, MIME allowlist.
3. Actor from authenticated principal; tenant from the tenant boundary; never a
   caller-supplied uploader identity.
4. Object key scheme, checksum, duplicate/idempotency behavior, and cleanup on
   metadata failure.
5. Validation and stable error codes for size, MIME, missing link, forbidden
   link, storage failure.
6. Integration tests for success, oversized file, wrong MIME, anonymous/wrong
   role, cross-tenant link, and rollback on DB/storage failure.

### Frontend files

`src/features/documents/api/documents.api.ts`,
`src/features/documents/components/DocumentUploadModal.tsx`,
`src/features/documents/hooks/useDocumentUpload.ts`,
`src/features/loads/components/LoadDocumentsPanel.tsx`.
Keep upload flags false; do not fake storage.

---

## BE-021 — `GET /api/me`

Status: **ALREADY_SUPPORTED**
Evidence: `CurrentUserController` maps `GET /api/me`, authenticated, derives the
subject/roles from security and maps employee tenant-locally. The frontend
`docs/backend-gaps.md` row claiming it is absent is stale relative to this
source.

No new contract is documented here; consume the existing `CurrentUserResponse`
shape from source/OpenAPI.

---

## Additional blocker scan

These were checked against backend source and current controller mappings. They
are not implemented in this change.

| ID | Classification | Backend evidence | What is still missing |
| --- | --- | --- | --- |
| BE-020a | BLOCKED_EXTERNAL_DEPENDENCY | no storage adapter; metadata-only `DocumentService` | real binary provider + download route |
| BE-020b | BLOCKED_EXTERNAL_DEPENDENCY | no `POST /api/documents`; no `MultipartFile` | storage writer + multipart contract |
| BE-023 | BLOCKED_BACKEND | only `LoadScopedCostController` (`/api/loads/{loadId}/costs`); no global cost controller | global collection/detail contract with server filter/page |
| BE-026 | BLOCKED_BACKEND | `PayrollRunController` has calculate/detail/workflow; no `GET /api/payroll/runs` collection; configuration controller has PUT/POST but no GET history/profile | run collection + profile/policy read contracts |
| BE-028 | BLOCKED_BACKEND | `/api/driver/me/payslips` returns snapshot/PDF; no owned payment-status DTO; finance-only `/api/payroll/items/{id}/payments` | driver-owned current payment status |
| BE-030 | BLOCKED_BACKEND | current source has no messaging/conversation controller, service, entity or repository; history shows the chat surface was removed in `d7f1d2a` | a new authorized messaging surface with principal-derived actor IDs and membership checks |
| BE-016 | BLOCKED_BACKEND | reports and individual expense approve exist; no expense CRUD and no MaintenanceController | expense collection/detail/create/update, maintenance CRUD/PM |
| BE-025 | BLOCKED_BACKEND | submit-review/approve/lock/validation/adjustments exist; no reject/generic recalculate/settlement payment/audit-history | planned settlement action/audit scope |
| BE-024 | DORMANT_FEATURE / NOT_APPLICABLE | by-load report supports `loadId` + page/pageSize only; no date/currency/customer/truck filters | frontend must not request unsupported filters; no backend work approved |
| BE-027 | BLOCKED_BUSINESS_RULE | scheduling accepts MANUAL but dispatch rejects it; reconcile-bank is BANK_TRANSFER-only | approved manual completion/disposition workflow |
| BE-021 | ALREADY_IMPLEMENTED | `GET /api/me` exists | none |
| BE-031a-d | ALREADY_IMPLEMENTED by this change | routes above | see per-feature limitations |
| BE-032 | ALREADY_IMPLEMENTED by this change | `GET /api/containers` | read-only scope only |
| BE-033 | ALREADY_IMPLEMENTED by this change | `mileage` on monthly summary | trip mileage source completeness |
| BE-034 | ALREADY_IMPLEMENTED by this change | operations GET matcher | none |

Not classified as blockers: `/api/health`, CORS allowlist, OpenAPI error
annotations, and framework 400/405/415 normalization already have source and
tests from the prior remediation; they are outside this handoff's feature scope.

---

## Verification evidence

Commands were run from `/home/vumoi/logictics_api` with
`JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64` (Java 21).

| Command | Result |
| --- | --- |
| focused suite: `./mvnw -Dtest=ExecutiveReportingPostgresTest,ReportControllerWebMvcTest,SecurityAccessControlTest,PaginationHttpContractTest test` | exit 0, 51 tests, 0 failures/errors, BUILD SUCCESS |
| `./mvnw test` | exit 0, 1258 tests, 0 failures, 0 errors, 226 skipped, BUILD SUCCESS |
| `./mvnw verify` | exit 0, 1258 tests, 0 failures, 0 errors, 226 skipped, BUILD SUCCESS |
| `git diff --check` | exit 0 |
| `node .gitnexus/run.cjs detect-changes --scope all --repo .` | exit 0, 11 tracked files / 28 symbols, risk level high (security + report controller), affected flows reviewed; new files are not yet in the stale index, so they were verified by direct source/test inspection |

`ExecutiveReportingPostgresTest` runs against PostgreSQL 16 Testcontainers with
real Flyway tenant migrations and real rows. It does not use the user's database.

Re-run during the 2026-11-14 full-stack pass (no backend code changed; the only
backend working-tree change is this document):

| Command | Result |
| --- | --- |
| `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw verify -DskipITs=false` | exit 0, 1258 tests, 0 failures, 0 errors, 226 skipped, BUILD SUCCESS (2:16) |
| `git diff --check` | exit 0 |
| `node .gitnexus/run.cjs detect-changes --scope all --repo .` | exit 0; docs-only hunk, no indexed symbol overlap (no code graph change). The index remains stale at `d7f1d2a`; no code was edited in this pass. |

---

## Frontend features unblocked

1. Executive summary dashboard KPIs: fleet size, active customers, OTD (when
   delivered loads exist), trucks-with-loads, loaded-miles share; explicit
   unavailable frames for utilization and DIFOT.
2. Cost breakdown panel: approved-expense categories, previous-period comparison,
   shares, maintenance exclusion reason.
3. Customer concentration: top-1/3/5 shares, HHI over the full dataset, unlinked
   revenue, limit/trim visibility.
4. Receivables aging: six fixed buckets including `noDueDate`, outstanding,
   overdue, DSO approximation, mismatch counters.
5. Terminal containers tab: server-filtered, server-paginated read-only list.
6. Monthly financial mileage: explicit loaded/deadhead/total trip miles and
   partial/unavailable reasons without `loads.distance`.
7. Dispatcher access to operational reports without opening financial reports.

Still blocked and must remain feature-flagged: document upload/download, global
shipment-cost collection, payroll run/profile reads, driver-owned payment status,
messaging identity binding, expense/maintenance CRUD, and the remaining
settlement/manual-payment scopes.

---

## Revalidation of remaining blockers (2026-11-14, `d09923c`)

Each item below was re-read in current source at `d09923c`; no code was changed
for an item whose contract, data source or business rule is still missing.

| ID | Verdict | Current-source evidence | Why no implementation |
| --- | --- | --- | --- |
| BE-023 | STILL_BLOCKED — BLOCKED_BACKEND | `ShipmentCostController` is mapped only at `/api/loads/{loadId}/costs`; `ShipmentCostRepository` has `findPageByLoadId` and no global page query; `SecurityConfig` has matchers only for `/api/loads/*/costs/**`. | A global collection needs a new route, filters, page contract and security matcher. No current frontend screen calls a global collection; the load detail panel uses the existing load-scoped route. Inventing filters would be a speculative contract. |
| BE-026 | STILL_BLOCKED — BLOCKED_BACKEND | `PayrollRunController` exposes `POST /calculate`, `POST /{id}/recalculate`, `GET /{id}`, and workflow transitions; there is no `GET /api/payroll/runs`. `PayrollConfigurationController` exposes `PUT /tenant-default`, `POST /employees/{id}/profiles`, `POST /policy-versions`; there is no GET history/profile read. | The frontend payroll API is built only from the confirmed run-by-id/item/payment endpoints. A run collection and configuration history are new read contracts whose filters and visibility rules are not defined anywhere in source. |
| BE-028 | STILL_BLOCKED — BLOCKED_BACKEND | `PayslipController` exposes `GET /api/driver/me/payslips`, `GET /api/payslips/{id}` and PDF; the DTO is an issuance snapshot. Payment rows are reachable only through finance-only `GET /api/payroll/items/{id}/payments`. | Exposing whether a driver's payment settled is a new sensitive-data view right (ownership mapping payslip item → run item → employee), not a missing join. It must not be inferred from payslip issuance. The frontend keeps the explicit "payment status unavailable" notice. |
| BE-030 | STILL_BLOCKED — BLOCKED_BACKEND | No `Message*`/`Conversation*` controller, service, repository or entity exists under `src/main/java`; `git log --all -- '*Message*'` shows the chat surface was removed in `d7f1d2a`. The only controller mappings are the ones listed in the source tree. | This is not an authorization fix on an existing controller: the authorized messaging surface would have to be rebuilt (principal-derived actor, tenant membership checks, sender binding, regression tests). That is a feature, not a safe patch. |
| BE-016 | STILL_BLOCKED — BLOCKED_BACKEND | `ExpenseApprovalController` exposes only `POST /api/expenses/{id}/approve` and `/reject`; `ExpenseRepository` has a `findByFilters` read query but no controller/service DTO. `MaintenanceRecordRepository` has `findByFilters`, used only by `MaintenanceReportService` and the report layer; no `MaintenanceController` exists. | Expense/maintenance CRUD needs create/update contracts, approval interaction rules and financial write authorization. Read-only aggregation already reaches the executive reports, so the FE CRUD flags stay false. |
| BE-025 | STILL_BLOCKED — BLOCKED_BACKEND | `DriverSettlementController` exposes list/detail/calculate/submit-review/approve/lock/require-validation/resolve-validation/adjustments/recalculate-revenue/billing-adjustments. There is no reject, no generic recalculate and no settlement audit-history endpoint. | The missing actions change the settlement state machine and audit scope. Implementing them requires an approved business workflow, not a projection. |
| BE-027 | STILL_BLOCKED — BLOCKED_BUSINESS_RULE | `PayrollPaymentController` schedules payments and dispatches them; bank reconciliation is `BANK_TRANSFER`-oriented. No manual-completion command or disposition rule exists for a MANUAL payment. | Completing a manual payment is an accounting disposition rule (who may mark it paid, with what evidence, and how reconciliation stays consistent). No approved rule exists in source, so none was invented. |

Document storage (BE-020a/b) was rechecked in the same pass: there is no S3,
MinIO, Azure or filesystem storage adapter, no `MultipartFile` endpoint and no
storage configuration. Both remain **BLOCKED_EXTERNAL_DEPENDENCY**; the frontend
upload/download flags remain `false`.

---

## Frontend Executive activation

The executive data layer, DTOs and section components already existed on the
frontend baseline `f9ec38c`. This change mounts them; it defines no new API
client, DTO, metric or threshold.

| Item | Value |
| --- | --- |
| Frontend commit | `07318c7` on `fix/frontend-contract-consistency` |
| Route | `/reports/executive` (`routes.executiveReport`) |
| Router guard | `<ResourceAccessBoundary resource="reports" action="EXECUTIVE_VIEW">` |
| Allowed roles | `ADMIN`, `ACCOUNTANT`, `PAYROLL`, `PAYROLL_MANAGER` (role matrix `reports:EXECUTIVE_VIEW`) |
| Denied roles | `DISPATCHER`, `DRIVER`, unknown authorities → `/403`; page never mounts |
| Menu | Finance zone → Reports section, key `app:executive`, label `navigation.items.dashboard` |
| Data source | existing `useExecutiveData` (five verified report routes; fleet health is never called) |
| Fleet health | Definitions render as unavailable; no `policyId` / `truckIds` exist, so no request is made |

Frontend files touched:

- `src/pages/executive/ExecutiveOverviewPage.tsx` (new): page shell, default
  filters (12 months, no region/business-unit/segment source), loading switch,
  page-level request-failure alert.
- `src/constants/routes.ts`: `executiveReport`.
- `src/router/AppRouter.tsx`: lazy route + permission boundary.
- `src/components/AppSider.tsx`, `src/components/navIcons.tsx`: finance menu
  entry and icon.
- `src/tests/pages/executive/ExecutiveOverviewPage.test.tsx` (new): default
  query arguments, loading, empty/awaiting-data, request failure, real KPI.
- `src/tests/router/ExecutiveRoute.test.tsx` (new): allowed roles mount,
  DISPATCHER/DRIVER/UNKNOWN get the forbidden screen without mounting.
- `src/tests/components/AppSider.test.tsx`: mount-list includes the new route.

Frontend verification (all run at the working-tree state described above):

| Command | Result |
| --- | --- |
| `npm run typecheck` | exit 0 |
| `npm run lint` | exit 0 |
| `npm test` | exit 0, 266 files / 1644 tests passed |
| `npm run build` | exit 0, Vite build completed |

Full-stack end-to-end verification (both processes against one database) was
**NOT_RUN** at `d09923c`: that pass had no running backend instance, tenant
database or authenticated browser session. See the 2026-11-14 integration pass
below for what was and was not runnable at `5357807`.

---

## Integration-test activation and skipped-test audit (2026-11-14, `5357807`)

The 226 skipped tests in the previous run were **not** disabled for flakiness.
They split into exactly two groups:

| Group | Count | Mechanism |
| --- | --- | --- |
| Environment-gated PostgreSQL/HTTP integration tests | 222 | `@EnabledIfEnvironmentVariable(named="TASK_DB_URL", matches="jdbc:postgresql:.*codex_.*")` across 27 classes; skipped whenever no disposable `codex_*` database is supplied |
| Unimplemented concurrency stubs | 4 | `@Disabled` with empty bodies in `OperationalDomainRulesIntegrationTest` (lines 309, 415, 543, 1018) |

Largest gated classes: `CostLedgerPostgresTest` (40), `BillingPrimaryPostgresTest`
(23), `FleetUtilizationPostgresTest` (22), `PaymentCommandPostgresTest` (11),
and the four `Optimization*PostgresTest` classes (44 combined).

Activation method: a fresh, throwaway PostgreSQL 16 container (empty volume,
`max_connections=1000`) was created for the run, and the suite was executed with:

```
TASK_DB_URL=jdbc:postgresql://127.0.0.1:55432/codex_e2e \
TASK_DB_USER=... TASK_DB_PASSWORD=... \
TENANT_POOL_MAX_SIZE=3 SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=3 \
./mvnw verify -DskipITs=false
```

No user, development or production database was used, and no schema change was
applied outside the disposable container.

| Run | Result |
| --- | --- |
| First attempt, default `max_connections=100` | exit 1: 1255 tests, 3 failures, 129 errors, 4 skipped. Every root cause was `FATAL: sorry, too many clients already` while loading `entityManagerFactory`/`flywayInitializer`; no business assertion failed. |
| Second attempt, `max_connections=1000`, Hikari and tenant pools reduced to 3 | **exit 0: 1258 tests, 0 failures, 0 errors, 4 skipped, BUILD SUCCESS (4:05)** |

So **222 of the 226 previously skipped tests now execute and pass**. The
remaining 4 stay disabled intentionally: their bodies are empty placeholders
for concurrency races (pessimistic-lock transition, duplicate webhook dedupe,
`btree_gist` double-booking exclusion, AI approval serialization). Enabling
them as-is would produce four fake-green empty tests; they need real
implementations, which is separate test work.

## Runtime integration audit (2026-11-14, `5357807`)

| Fact | Evidence |
| --- | --- |
| Docker available (29.9.0), with a local API container and two PostgreSQL containers | `docker ps` |
| The local API container is **stale** | `logisticsx-api:local` created 2026-11-05, before `2328e76`; its OpenAPI has 205 paths and none of `/api/reports/executive-summary`, `/api/reports/costs/by-category`, `/api/reports/customers/concentration`, `/api/reports/receivables/aging` |
| Every `/api/**` probe returns 401 before routing, so a live 404 cannot be distinguished from the security wall | `/api/reports/executive-summary`, `/api/containers`, `/api/payroll/runs` → 401 |
| Authentication is Lark OAuth only | `SecurityConfig` permits only `/api/auth/lark/*` and callbacks; secrets come from `LARK_APP_SECRET` / `LARK_JWT_SECRET`; the frontend login target is `VITE_LARK_LOGIN_URL` (`src/App.tsx:201`). There is no local username/password or test-token login path. |
| Backend HTTP-level integration is real | `ExecutiveReportingPostgresTest` boots the full context against PostgreSQL 16, applies the tenant Flyway migrations, seeds real rows, and drives `MockMvc` with the Spring Security filter: all five report routes plus `/api/containers` return 401 anonymously, 403 for `DRIVER`, and 200 for permitted roles; `DISPATCHER` gets 200 on `/api/reports/operations/on-time-delivery` and 403 on `/api/reports/executive-summary`. |
| Frontend tests mock transport | Vitest tests mock the query hook or HTTP client; there is no browser session. |

Conclusion: authenticated browser end-to-end (FE dev server + current BE + one
tenant database) remains **NOT_RUN**. The blocker is a missing Lark OAuth
credential/session and a current backend deployment, not missing code. Rebuilding
the API container was not performed because that would replace the user's
running service; the disposable-DB backend run above provides the HTTP and SQL
verification instead.

## Blocker re-check at `5357807` (no implementation)

Re-read against current source after the integration run. Verdicts are unchanged
from the `d09923c` table; this section adds exact anchors.

| ID | Verdict | Exact evidence | Why still blocked |
| --- | --- | --- | --- |
| BE-026 | BLOCKED_BACKEND | `PayrollRunController.java:12-22` (calculate/recalculate/get-by-id/three transitions only); `PayrollConfigurationController.java:9-14` (PUT/POST only); `PayrollRunRepository` has only `findByRequestKey` and `findByIdForUpdate`; `frontend src/features/payroll/api/payroll.api.ts` has no collection caller | A run collection and configuration history are new read contracts. Their filters, pagination and payroll-visibility scope are defined nowhere; the FE has no screen waiting on them. |
| BE-016 | BLOCKED_BACKEND | `ExpenseApprovalController.java:21,27` (approve/reject only); no `ExpenseController` or `MaintenanceController`; `SecurityConfig.java:119-122` grants only those two POSTs | Expense/maintenance CRUD needs create/update contracts and financial write authorization. On the FE, `maintenance` is absent from `ACCESS_RESOURCES`, so its mounted route fails closed at `CanAccess` and never calls the backend. |
| BE-023 | BLOCKED_BACKEND | `ShipmentCostController.java:31` maps only `/api/loads/{loadId}/costs`; repository has `findPageByLoadId` only | A global cost collection is a new financial read surface and needs a new view right plus filter contract. The load detail panel already uses the load-scoped route. |
| BE-025 | BLOCKED_BACKEND | `DriverSettlementController.java:26-149` lists list/detail/calculate/submit-review/approve/lock/validation/adjustments/recalculate-revenue/billing-adjustments/reversal; no reject, generic recalculate or audit-history route | Missing actions change the settlement state machine and audit scope; that is a business workflow decision. |
| BE-028 | BLOCKED_BACKEND | `PayslipController.java:34,46,52` exposes driver payslips and PDF only; payment rows remain finance-only under `/api/payroll/items/{id}/payments` | Revealing settlement state to a driver is a new sensitive-data view right (payslip item → run item → employee ownership), not a missing join. |
| BE-020a/b | BLOCKED_EXTERNAL_DEPENDENCY | `DocumentController` has zero `@PostMapping` and no content route; `pom.xml` has no S3/MinIO/Azure dependency; no storage configuration exists; FE flags are `false` at `documents.api.ts:8,15` | Requires a storage provider, credentials and retention/scanning decisions. No fake bytes or metadata-as-download will be produced. |
| BE-027 | BLOCKED_BUSINESS_RULE | `PayrollPaymentController.java:23-41` schedules, lists, marks no-payment-required, dispatches and reconciles bank transfers; no manual-completion command | Completing a MANUAL payment is an accounting disposition rule (authority, evidence, reconciliation consistency) that no source or approval defines. |
| BE-030 | NO ACTION (per instruction) | Zero `Message*`/`Conversation*` classes under `src/main/java`; the similarly named `MessagingAuthorizationPostgresTest` is a **notifications** test (`/api/notifications`), not chat | The prompt explicitly forbids restoring the removed chat system without a new, explicit business requirement. |

No backend or frontend feature flag was flipped, no endpoint/DTO/table was
invented, and no view right was widened.

## Verification evidence for this pass (2026-11-14, `5357807` / FE `07318c7`)

| Command | Result |
| --- | --- |
| `TASK_DB_URL=... ./mvnw verify -DskipITs=false` (disposable PostgreSQL, `max_connections=1000`) | exit 0, 1258 tests, 0 failures, 0 errors, 4 skipped, BUILD SUCCESS (4:05) |
| `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw verify -DskipITs=false` (no TASK_DB_URL, prior pass) | exit 0, 1258 tests, 0 failures, 0 errors, 226 skipped, BUILD SUCCESS (2:16) |
| `npm run typecheck` (FE) | exit 0 |
| `npm run lint` (FE) | exit 0 |
| `npm test` (FE) | exit 0, 266 files / 1644 tests passed |
| `npm run build` (FE) | exit 0, Vite production build completed |

The frontend was not modified in this pass; its working tree is clean at
`07318c7`.

---

## Contract verification pass — 2026-11-14 (BE-01 … BE-06)

Scope: backend `fix/backend-unblock-frontend` (source `b613262` + the BE-02
terminal-CRUD security test added in this pass), frontend read-only at
`f0f4216`. No production endpoint, DTO, column, enum or business rule was
changed in this pass. Every response below uses the shared `ApiResponse`
envelope (`success`, `code`, `message`, `data`, `errors[]`, `meta`, `params?`).

| ID | Feature | Status |
| --- | --- | --- |
| BE-01 | Operations reports authorization | VERIFIED_FIXED |
| BE-02 | Terminal CRUD authorization | VERIFIED_FIXED (POST/PUT/DELETE regression test added) |
| BE-03 | Terminal containers | VERIFIED_FIXED |
| BE-04 | Executive reports (5 endpoints) | VERIFIED_FIXED |
| BE-05 | Fleet health | VERIFIED_FIXED |
| BE-06 | Document download / upload | STILL_BLOCKED — BLOCKED_EXTERNAL_DEPENDENCY |

### BE-01 — Operations reports authorization — VERIFIED_FIXED

| Method | Path | Query |
| --- | --- | --- |
| GET | `/api/reports/operations/on-time-delivery` | `from?`, `to?` (`yyyy-MM-dd`) |
| GET | `/api/reports/operations/delays` | `from?`, `to?` |
| GET | `/api/reports/operations/transit-time` | `from?`, `to?` |
| GET | `/api/reports/operations/exceptions-summary` | `from?`, `to?` |

- Request DTO: none (query parameters only).
- Response DTO (`data`): `OtdReport`, `DeliveryDelayReport`,
  `TransitTimeReport`, `ExceptionSummaryReport`; metric fields are documented
  in detail in section BE-034.
- Authorization: `ADMIN`, `ACCOUNTANT`, `DISPATCHER`, `PAYROLL`,
  `PAYROLL_MANAGER`. Anonymous 401; `DRIVER` and unknown authorities 403.
  Only GET is widened — a non-GET on these paths remains finance-only
  (DISPATCHER POST is 403).
- Errors: 400 `VALIDATION_FAILED` for an unparseable `from`/`to`; 401
  `UNAUTHORIZED`; 403 `FORBIDDEN`.
- Pagination: none.
- Tests: `SecurityAccessControlTest.dispatcherCanReadOperationalReportsButNotFinancialReports`
  (GET role matrix plus the POST fall-through),
  `ExecutiveReportingPostgresTest.newEndpointsEnforceAuthenticationAndRoleBoundaries`
  (401/403/200 against real PostgreSQL), `ReportControllerWebMvcTest`,
  `OperationsDashboardReportPostgresTest`.
- Frontend dependencies: `src/features/dashboard/api.ts:68-71`; FE `f0f4216`
  pre-gates the four queries with
  `useCan({resource: "reports", action: "OPERATIONS_VIEW"})` —
  `src/hooks/useDashboardData.ts`. No FE change required.

### BE-02 — Terminal CRUD authorization — VERIFIED_FIXED

| Method | Path | Body / params | Success |
| --- | --- | --- | --- |
| GET | `/api/terminals` | `search?`, `type?`, `countryCode?`, `page` (1-based, default 1), `pageSize` (default 20), `orderBy` (default `name`), `descending` (default false) | 200 `PagedResponse<TerminalView>` |
| GET | `/api/terminals/{id}` | — | 200 `TerminalView` |
| POST | `/api/terminals` | `CreateTerminalRequest` (JSON) | 201 `TerminalView` |
| PUT | `/api/terminals/{id}` | `CreateTerminalRequest` (JSON) | 200 `TerminalView` |
| DELETE | `/api/terminals/{id}` | — | 200 `data: null` |

- `CreateTerminalRequest`: `name` (required, ≤200), `code` (required, ≤5),
  `countryCode` (required, ≤2), `type` (required), `notes` (≤2000),
  `addressCity`, `addressCountry`, `addressLine1`, `addressState`,
  `addressZipCode` (all required), `addressLine2`, `latitude` (−90..90),
  `longitude` (−180..180), `workingHoursOpen`/`workingHoursClose`.
- `TerminalView`: `id, name, code, countryCode, type, notes, addressCity,
  addressCountry, addressLine1, addressLine2, addressState, addressZipCode,
  latitude, longitude, workingHoursOpen, workingHoursClose, createdAt,
  lastModifiedAt`.
- Authorization on **every method**: `ADMIN`, `ACCOUNTANT`, `DISPATCHER`.
  `DRIVER`, `PAYROLL`, `PAYROLL_MANAGER` and unknown authorities 403;
  anonymous 401. There is no role hierarchy hint in the backend: no
  SUPERADMIN/OWNER inheritance is configured, so do not assume one.
- Errors: 400 `VALIDATION_FAILED` (bean validation / unknown sort), 404
  `NOT_FOUND` (unknown id), 401/403 as above.
- Pagination: 1-based `page`, `PagedResponse` with `currentPage` already
  1-based and `totalItems`.
- Tenant isolation: standard tenant-routed datasource; no cross-tenant ids are
  accepted from the client.
- Tests: `SecurityAccessControlTest.terminalsFollowTheOperationsMatrixExactly`
  (GET) and the new `terminalCrudFollowsTheOperationsMatrixExactly`
  (POST/PUT/DELETE for the three permitted roles, three forbidden roles,
  anonymous 401); plus `RestApiStandardizationContractTest` (envelope, create,
  list) and `TerminalServiceTest`.
- Frontend dependencies: `src/providers/permissions/roleMatrix.ts` maps
  `terminals` CRUD to `OPERATIONS` — matches this backend grant. No FE change
  required.

### BE-03 — Terminal containers — VERIFIED_FIXED

`GET /api/containers?currentTerminalId&page&pageSize&orderBy&descending`
(1-based `page`, default 20, sort whitelist `id`, `number`, `isoType`,
`status`, `createdAt`) → `ApiResponse<PagedResponse<ContainerView>>`.
Authorization `ADMIN`, `ACCOUNTANT`, `DISPATCHER`; 400 for an unknown
`orderBy`, 404 for an unknown terminal; hidden tenant scoping. Full request,
DTO, semantics and test evidence are in section BE-032. FE
`TerminalContainersTab.tsx` sends exactly these parameters. No FE change.

### BE-04 — Executive reports — VERIFIED_FIXED

| Method | Path | Required | Optional |
| --- | --- | --- | --- |
| GET | `/api/reports/executive-summary` | `from`, `to` | — |
| GET | `/api/reports/costs/by-category` | `from`, `to` | `currency` |
| GET | `/api/reports/customers/concentration` | `from`, `to` | `currency`, `limit` (default 10) |
| GET | `/api/reports/receivables/aging` | `asOf` | `from`, `to`, `currency` |
| GET | `/api/reports/financials/monthly` | `year` (1..9999), `month` (1..12) | `currency` (default USD) |

- Response DTOs: `ExecutiveSummaryReport`, `CostBreakdownReport`,
  `CustomerConcentrationReport`, `ReceivablesAgingReport`,
  `MonthlyFinancialSummary` (contains the additive `mileage` block, BE-033).
  Field-by-field shapes, nullability and currency rules are in sections
  BE-031a–BE-031d and BE-033.
- Every metric is a `MetricDto` with an explicit `availability`
  (`AVAILABLE`, `PARTIAL`, `UNAVAILABLE`, `NOT_APPLICABLE`); missing sources
  are never zero-filled. Financial calculations were not altered for the FE.
- Authorization: `ADMIN`, `ACCOUNTANT`, `PAYROLL`, `PAYROLL_MANAGER`;
  `DISPATCHER`/`DRIVER` 403; anonymous 401.
- Errors: 400 `VALIDATION_FAILED` (missing required date or out-of-range
  year/month), 401, 403. No pagination on these reports.
- Tests: `ReportControllerWebMvcTest`, `ExecutiveReportingPostgresTest`
  (real PG + real rows + auth boundaries), `OpenApiContractTest`,
  `SecurityAccessControlTest.reportsFollowTheFinanceMatrixExactly`.
- Frontend dependencies: `src/features/executive/api/executive.queries.ts`
  sends exactly `year`, `month`, `currency`. No FE change required.

### BE-05 — Fleet health — VERIFIED_FIXED

| Method | Path | Required | Optional |
| --- | --- | --- | --- |
| GET | `/api/reports/fleet/health` | `policyId` (UUID), `truckIds` (repeated UUID) | `from`, `to`, `firstDate`, `exclusiveLastDate`, `businessZoneId` |

- Response DTO: `FleetHistory.Report(policyId, policyCode, policyVersion,
  reportingPolicyCode, reportingPolicyVersion, period{from,to,businessZoneId},
  truckIds[], coverage[].{truckId, scopeSeconds, membershipSeconds,
  capacitySeconds, productiveSeconds, gapSeconds, conflictSeconds,
  eventCount}, utilization, loadedMilesPercent, deadheadPercent, health[],
  calculatedAt)`.
- Missing `policyId`/`truckIds` → 400 `VALIDATION_FAILED` with
  `errors[].field` naming the parameter. The backend never invents ids.
- Authorization: `ADMIN`, `ACCOUNTANT`, `PAYROLL`, `PAYROLL_MANAGER`;
  `DISPATCHER`/`DRIVER` 403.
- Tests: `ReportControllerWebMvcTest` (shape and required-parameter
  validation), plus the shared report security matrix.
- Frontend dependency: none — the FE has no policy/truck selector and must
  not call this route until it has real `policyId` + `truckIds`.

### BE-06 — Document download / upload — STILL_BLOCKED

- `GET /api/documents/{id}/download`: **does not exist**.
- `POST /api/documents`: **does not exist**; `DocumentController` has only
  `GET /api/documents`, `GET /api/documents/{id}` (metadata JSON) and
  `DELETE /api/documents/{id}`.
- `pom.xml` has no S3/MinIO/Azure/storage dependency and no storage
  configuration or adapter exists. Section BE-020a/BE-020b records the
  evidence.
- Status: `BLOCKED_EXTERNAL_DEPENDENCY`. No `FakeStorage`, no hardcoded
  credentials, no metadata-as-file download.
- FE: keep `DOCUMENT_UPLOAD_CONTRACT_CONFIRMED = false` and
  `DOCUMENT_DOWNLOAD_CONTRACT_CONFIRMED = false`
  (`src/features/documents/api/documents.api.ts:8,15`); no current caller.
- Required before READY: storage provider + credentials, bucket/prefix,
  retention, content-type/filename policy, optional malware scanning, and
  tenant + object-level authorization without exposing `blobPath`,
  `blobContainer` or credentials. Upload must accept multipart and return the
  created metadata; download must stream bytes with `Content-Type` and
  `Content-Disposition`.

### Verification evidence for this pass (2026-11-14)

| Command | Exit | Result |
| --- | --- | --- |
| `python3 -m unittest discover -s scripts/tests -v` | 0 | 34 verifier tests, OK |
| `./mvnw clean test` (JDK 21, no `TASK_DB_URL`) | 0 | 1259 tests, 0 failures, 0 errors, 226 skipped (222 environment-gated + 4 documented `@Disabled` NOT_RUN stubs) |
| `python3 scripts/run_isolated_remediation.py` (JDK 21, disposable PostgreSQL 16, `clean verify`) | 0 | gate **PASS** — 1259 reported, 0 failures, 0 errors, 4 skipped (all `NOT_RUN:`), 1255 executed, 292 PostgreSQL methods, Flyway `V1…V62` validated, artifact manifest matched the source hash |
| `git diff --check` | 0 | clean |

The CI failure was investigated from the workflow YAML
(`.github/workflows/backend-remediation.yml`), its scripts
(`run_isolated_remediation.py`, `verify_backend_regression.py`,
`remediation_artifact_identity.py`) and a local reproduction of the exact gate.
The failing run `42030873548` (push to `main`) and PR runs `42030865536` /
`42030645198` all ended at `head_sha cbf0568`; GitHub no longer serves a
downloadable artifact for them, so the inner `-q` Maven log was not available
from the service and the gate was reproduced locally instead. The same gate
passes at this branch HEAD, which contains the remediation commits
`7fce6a1` and `d7f1d2a` that changed the gate scripts and backend source.

Root cause, reproduced at `cbf0568` in a disposable worktree with JDK 21 and
the same gate:

```
MultiTenantStartupPostgresTest.startupMigratesPhysicalTenantsAndNeverMixesRegistryAndTenantChains:83
expected: <1> but was: <2>
```

That test hard-coded `max(version) == 1` for the registry Flyway history while
the registry already shipped `V1__create_tenant_registry.sql` **and**
`V2__create_control_identity_membership_schema.sql`, so the second version made
the assertion fail. The test is gated by `TASK_DB_URL`, which the CI gate
supplies and a plain local `./mvnw test` does not — which is why the failure
only appeared in CI. Commit `7fce6a1` replaced the brittle version assertion
with schema assertions (`platform_users` present, `payments` absent) and moved
the test to its own Testcontainers database. No production code was implicated,
and no test was disabled or skipped to obtain a pass.
