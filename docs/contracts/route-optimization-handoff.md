# Route Optimization Handoff

Backend → dispatcher/frontend contract for road-routing and single-vehicle stop
sequencing.

- Repository: `dtv245/logictics_api`
- Branch: `fix/backend-unblock-frontend`
- Baseline commit: `0a50ae9` (`fix(backend): resolve verified API contract and CI regressions`)
- Implementation commit: subject `feat(routing): implement route planning and constrained optimization`
- Verified: 2026-11-14
- Scope: backend only. The frontend repository was not modified.

Status legend: **VERIFIED** (implemented and tested here), **PARTIAL**
(implemented with a stated limitation), **NOT_IMPLEMENTED**, **BLOCKED**.

## 1. Executive summary

The backend now exposes one read-only endpoint that proposes a stop sequence for
an existing trip using real OSRM road distance/time (`table` service), subject to
pickup-before-delivery, weight capacity, appointment windows, service time,
waiting time, unreachable legs and the trip's already-executed stops.

It does **not** persist the proposal, approve it, mutate `Trip`/`TripStop`, or
solve multi-vehicle fleet routing. Those are deliberately out of scope and
documented as PARTIAL/NOT_IMPLEMENTED below. No Haversine fallback, monetary
cost model, invented ETA or synthetic production benchmark is used.

The existing AI Dispatch / Optimization subsystem is unchanged. It scores
assignment candidates (load/trip/driver/truck) from external evidence; it is not
a stop-sequencing engine, so this module complements it rather than replacing or
duplicating it. The routing base URL reuses the existing
`AI_DISPATCH_ROUTING_BASE_URL` fallback, and the endpoint inherits the existing
trip authorization rule.

## 2. Phase 1 audit matrix

| Capability | Status before this change | Evidence |
| --- | --- | --- |
| Road A→B distance/time | **EXISTING** | `ai/dispatch/evidence/DispatchEvidenceService.java:198-208` calls OSRM `/route/v1/...`, metres→miles, ceiling duration. Used for dispatch evidence, not stop sequencing. |
| Road distance matrix (asymmetric) | **MISSING** | No OSRM `/table` call existed. |
| Single-vehicle stop sequencing | **MISSING** | No stop-order solver existed. `OptimizationApplicationService` scores assignment candidates; it does not reorder `TripStop` rows. |
| Pickup-before-delivery / capacity / time windows | **PARTIAL** | `OptimizationHardFeasibilityService` checks capacity, qualification, route reachability and HOS at the *assignment candidate* level, not per-stop precedence/windows. |
| Candidate scoring / acceptance / audit | **EXISTING** | `OptimizationApplicationService`, `OptimizationScoringEngine`, `OptimizationAcceptanceService`; external evidence through `OptimizationInputProvider` / `TrustedOptimizationHttpAdapter`. Not modified. |
| Trip / TripStop read model | **EXISTING** | `entity/Trip.java`, `entity/TripStop.java`, `TripRepository`, `TripStopRepository`. Reused read-only. |
| Tenant isolation | **EXISTING** | `TenantContext` + `TenantRoutingDataSource`; the preview uses the normal repository path. |
| Authenticated trip authorization | **EXISTING** | `config/SecurityConfig.java:165` restricts `/api/trips/**` to `ADMIN`, `DISPATCHER`. New endpoint is under that path, so no rule was added. |
| Preview / approval / persistence of a route plan | **MISSING** | No route-plan entity, migration, approval state machine or apply endpoint exists. |
| Multi-vehicle fleet VRP | **BLOCKED** | A trip references one truck and its own stop list; the current model does not carry fleet-wide vehicle starts, qualifications, capacities or a persisted plan needed for a safe cross-trip solve. Not attempted. |

## 3. Architecture

```
POST /api/trips/{tripId}/route-preview
        │
        ▼
RoutePlanController                      controller/trip/RoutePlanController.java:25-35
        │
        ▼
RoutePreviewService  (@Transactional(readOnly = true))
        │   reads Trip + TripStop, builds locked prefix, validates inputs
        ▼
DistanceMatrixService ──► RoadRoutingProvider
        │                       └── OsrmRoutingProvider  (/table/v1, /route/v1)
        ▼
RouteOptimizationSolver  (exact branch-and-bound or greedy + bounded 2-opt)
        │
        ▼
RoutePreviewView (ApiResponse data)  — no repository writes
```

Source files:

| Layer | File | Key lines |
| --- | --- | --- |
| Configuration | `integration/routing/RoutingProperties.java` | 21-61 |
| Configuration | `integration/routing/RoutingConfiguration.java` | bean registration |
| Provider contract | `integration/routing/RoadRoutingProvider.java` | `route`, `table`, `Coordinate`, `RouteLeg` |
| OSRM adapter | `integration/routing/OsrmRoutingProvider.java` | 54 `route`, 77 `table`, 143 `fetch`, 186 base-URL validation |
| Matrix model | `integration/routing/DistanceMatrix.java` | asymmetric cells, `UNREACHABLE_DURATION = -1` |
| Provider error | `integration/routing/RoutingUnavailableException.java` | `NOT_CONFIGURED`, `UNAVAILABLE`, `INVALID_RESPONSE`, `REJECTED` |
| Matrix service | `service/routing/DistanceMatrixService.java` | size cap before provider call |
| Solver | `service/routing/RouteOptimizationSolver.java` | 133 `solve`, 250 exact DFS, 358 greedy, 420 2-opt, 527 diagnosis |
| Application service | `service/routing/RoutePreviewService.java` | `preview`: rules before routing, solver problem |
| Plan inputs | `service/routing/RoutePlan.java`, `TripStops.java` | locked and pending stops, start point, options |
| Response | `service/routing/RoutePreviewAssembler.java` | response build, SHA-256 fingerprint |
| API | `controller/trip/RoutePlanController.java` | 29 mapping |
| DTOs | `dto/routing/RoutePreviewRequest.java`, `RoutePreviewView.java`, `RouteObjective.java` | request/response records |
| Config | `src/main/resources/application.yml` | `app.routing.*`, line 80 uses the existing AI dispatch URL as fallback |

### Why a separate routing package

`ai/dispatch/evidence/DispatchEvidenceService` answers "what does one leg cost for
dispatch evidence". It has no matrix, no stop constraints and no sequencing, and
its output feeds the dispatch decision record. Extending it would mix a
read-only planning preview into a dispatch evidence/acceptance flow. The new
package depends only on `Trip`/`TripStop` reads and the OSRM HTTP contract; it
does not call or modify the optimization assignment services.

## 4. Routing provider contract

`OsrmRoutingProvider` is the only implementation. It uses Spring `RestClient`
with connect/read timeouts and never logs URLs, query strings, credentials or
response bodies.

- Base URL: operator configuration only. `http`/`https`, a host is required, no
  query or fragment. A client cannot supply a routing URL.
- `route(origin, destination)`: `GET {base}/route/v1/{profile}/{lon},{lat};{lon},{lat}?overview=false&steps=false`.
  Requires `code == "Ok"` and numeric `routes[0].distance` / `duration`.
- `table(coordinates)`: `GET {base}/table/v1/{profile}/{lon,lat;...}?annotations=distance,duration`.
  Requires square `distances`/`durations` arrays; `null` cells become
  unreachable. Asymmetric matrices are preserved.
- All coordinates are validated WGS84 before any request.
- Response bodies are capped at 1,000,000 characters.
- Provider failures are classified:
  `NOT_CONFIGURED` → 503, `UNAVAILABLE`/`INVALID_RESPONSE`/`REJECTED` → 502.
  Messages never include the configured URL or provider payload.
- The road profile defaults to `driving`; it is not a truck-specific profile.
  Deployment must expose a matching profile on the OSRM server.

## 5. Algorithm and constraints

Objective (dispatcher-selected): `MIN_DURATION` (default) or `MIN_DISTANCE`.
Only travel distance/time and the supplied constraints are optimised; no
business cost weights are invented.

Hard constraints:

1. **Pickup before delivery** for every load ID. Loads already picked up in a
   locked stop are allowed to deliver without a pending pickup.
2. **Weight capacity** in pounds, when the truck has `vehicleCapacity` and every
   pickup weight is known. `vehicleCapacity` is stored in **kilograms** and converted
   to pounds here (`common/WeightUnits`); load weights are stored in pounds. Initial load is derived from locked pickups minus
   locked deliveries; an inconsistent negative balance is clamped to zero and
   reported as `LOCKED_LOAD_BALANCE_INCONSISTENT`.
3. **Appointment windows** using `TripStop.appointmentStart/appointmentEnd` when
   `respectTimeWindows=true` (default). Early arrival waits; late arrival is
   infeasible. Service time is a uniform per-request value because `TripStop`
   has no per-stop service-time column.
4. **Locked stops**: every stop whose status is not `PENDING` is fixed at the
   front in its observed order, with its observed arrival/departure timestamps.
   Only pending stops are reordered.
5. **Unreachable legs**: provider `null` cells cannot be traversed. The solver
   never substitutes straight-line distance.
6. **Hazmat placard**: a load flagged hazmat on a truck that is not placarded is
   infeasible before routing. If the trip has no truck, placarding is recorded
   as `HAZMAT_PLACARD_NOT_VERIFIED`, not assumed.

Search:

- `n <= exactSearchLimit` (default 8): deterministic depth-first
  branch-and-bound with pruning on the best objective, the time budget,
  precedence, capacity, window end and negative load.
- Larger instances: deterministic nearest-feasible greedy construction followed
  by a bounded 2-opt improvement (max 100 passes).
- `optimal=true` only for a completed exact search (`EXACT_OPTIMAL`) or an empty
  node set. Heuristic results are always `optimal=false`.
- If the exact budget expires before any route is found, the status is
  `BUDGET_EXHAUSTED` with `searchComplete=false`; the view status is `UNKNOWN`,
  never `INFEASIBLE`.
- Infeasible instances are diagnosed with concrete codes, not a generic
  rejection.

Solver status values: `EXACT_OPTIMAL`, `EXACT_BUDGET_EXCEEDED`,
`HEURISTIC_GREEDY_2OPT`, `INFEASIBLE_PROVEN`, `BUDGET_EXHAUSTED`,
`NO_PENDING_STOPS`, `NOT_REQUIRED`.

Violation codes: `PICKUP_STOP_MISSING`, `PICKUP_BEFORE_DELIVERY_VIOLATION`,
`STOP_UNREACHABLE`, `CAPACITY_EXCEEDED`, `TIME_WINDOW_MISSED`,
`NO_FEASIBLE_TRANSITION`, `NO_FEASIBLE_ROUTE`, `SOLVER_BUDGET_EXHAUSTED`,
`HAZMAT_TRUCK_NOT_PLACARDED`.

## 6. API contract

### `POST /api/trips/{tripId}/route-preview`

Read-only preview. Accepts an optional JSON body.

Request DTO `RoutePreviewRequest`:

| Field | Type | Default | Validation |
| --- | --- | --- | --- |
| `objective` | `MIN_DURATION` \| `MIN_DISTANCE` | `MIN_DURATION` | enum |
| `departureAt` | ISO-8601 offset date-time | now (UTC) | any valid timestamp |
| `serviceMinutesPerStop` | integer | `0` | 0–240 |
| `respectTimeWindows` | boolean | `true` | — |

Example:

```http
POST /api/trips/3f0d9a2e-6b1e-4c7f-9a3e-1b2c3d4e5f60/route-preview
Authorization: Bearer <JWT>
Content-Type: application/json

{
  "objective": "MIN_DURATION",
  "departureAt": "2026-11-14T09:00:00Z",
  "serviceMinutesPerStop": 10,
  "respectTimeWindows": true
}
```

Response `200` uses the standard envelope
`{success, code, message, data, errors[], meta}`; `data` is
`RoutePreviewView`:

| Field | Meaning |
| --- | --- |
| `previewFingerprint` | SHA-256 of trip version/status, planning start, options, provider and stop inputs. Identifies the exact preview input; not an approval token. |
| `tripId`, `tripVersion`, `tripStatus` | Snapshot used for the preview (`version` supports later optimistic-locking designs). |
| `status` | `FEASIBLE`, `INFEASIBLE`, or `UNKNOWN` (budget exhausted). |
| `feasible`, `optimal`, `searchComplete` | Honest solver semantics; `optimal` is never true for the heuristic. |
| `solverStatus`, `objective` | Values listed in §5. |
| `provider`, `providerProfile` | `OSRM` / configured profile, or `NONE` when no routing was needed. |
| `startSource` | `LAST_LOCKED_STOP`, `TRUCK_LOCATION`, or `FIRST_PENDING_STOP`. |
| `matrixPoints` | Start + pending stop count. |
| `planningStart` | UTC start time actually used. |
| `capacityLbs`, `capacityEvaluated` | The truck's `vehicleCapacity` (kg) converted to pounds. Null/false when capacity could not be evaluated. |
| `timeWindowsEvaluated` | Mirrors `respectTimeWindows`. |
| `limitations` | Machine-readable caveats: `NO_PENDING_STOPS`, `START_LOCATION_INFERRED`, `CAPACITY_NOT_EVALUATED`, `LOAD_WEIGHT_MISSING`, `TIME_WINDOWS_IGNORED`, `LOCKED_LOAD_BALANCE_INCONSISTENT`, `HAZMAT_PLACARD_NOT_VERIFIED`. |
| `currentOrder` | Every stop in stored order with its stored status; no ETAs. |
| `proposedOrder` | Locked prefix + optimised pending order; each entry has `proposedSequence`, `locked`, `eta`, window bounds, and leg travel time/distance. Locked entries reuse observed timestamps and have null leg values. |
| `totals` | `distanceMeters`, `travelSeconds`, `waitSeconds`, `serviceSeconds`, `estimatedCompletion`; null when infeasible. |
| `violations` | `{code, stopId, message}` list; explanations only. |

Example (abridged, synthetic values — not a real route):

```json
{
  "success": true,
  "code": "OK",
  "message": "Request completed successfully",
  "data": {
    "previewFingerprint": "<64 hex chars>",
    "tripId": "3f0d9a2e-6b1e-4c7f-9a3e-1b2c3d4e5f60",
    "tripVersion": 7,
    "tripStatus": "PLANNED",
    "status": "FEASIBLE",
    "feasible": true,
    "optimal": true,
    "searchComplete": true,
    "solverStatus": "EXACT_OPTIMAL",
    "objective": "MIN_DURATION",
    "provider": "OSRM",
    "providerProfile": "driving",
    "startSource": "TRUCK_LOCATION",
    "matrixPoints": 3,
    "planningStart": "2026-11-14T09:00:00Z",
    "capacityLbs": 44092.45,
    "capacityEvaluated": true,
    "timeWindowsEvaluated": true,
    "limitations": [],
    "currentOrder": [
      {
        "stopId": "11111111-1111-4111-8111-111111111111",
        "type": "PICKUP",
        "loadId": "99999999-9999-4999-8999-999999999999",
        "currentStatus": "PENDING",
        "currentOrder": 1,
        "proposedSequence": null,
        "locked": false,
        "eta": null,
        "windowStart": null,
        "windowEnd": null,
        "travelSecondsFromPrevious": null,
        "distanceMetersFromPrevious": null
      }
    ],
    "proposedOrder": [
      {
        "stopId": "11111111-1111-4111-8111-111111111111",
        "type": "PICKUP",
        "loadId": "99999999-9999-4999-8999-999999999999",
        "currentStatus": "PENDING",
        "currentOrder": 1,
        "proposedSequence": 1,
        "locked": false,
        "eta": "2026-11-14T09:03:00Z",
        "windowStart": null,
        "windowEnd": null,
        "travelSecondsFromPrevious": 180,
        "distanceMetersFromPrevious": 1500.0
      }
    ],
    "totals": {
      "distanceMeters": 1500.0,
      "travelSeconds": 180,
      "waitSeconds": 0,
      "serviceSeconds": 600,
      "estimatedCompletion": "2026-11-14T09:13:00Z"
    },
    "violations": []
  },
  "errors": [],
  "meta": {"requestId": "synthetic-example"}
}
```

The stop values above are illustrative synthetic numbers, not a measured route;
`currentOrder` in a real response contains every stop, while `proposedOrder`
contains the locked prefix plus every pending stop when feasible.

### HTTP errors

| Status | Code | Condition |
| --- | --- | --- |
| 400 | `VALIDATION_FAILED` | `serviceMinutesPerStop` outside 0–240 or malformed body |
| 400 | `TRIP_ID_REQUIRED` | Null path id (defensive) |
| 401 | `UNAUTHORIZED` | No/invalid JWT |
| 403 | `FORBIDDEN` | Role other than `ADMIN`/`DISPATCHER` |
| 404 | `NOT_FOUND` | Unknown trip in the caller's tenant |
| 409 | `TRIP_IMMUTABLE_STATUS` | Trip is `COMPLETED` or `CANCELLED` |
| 422 | `ROUTE_PLAN_NO_STOPS` | Trip has no stops |
| 422 | `ROUTE_PLAN_TOO_MANY_STOPS` | Pending stops exceed `max-stops`; `params` carries `stopCount`/`maxStops` |
| 422 | `ROUTE_PLAN_COORDINATES_INVALID` | Missing/out-of-range stop coordinate; `params.stopId` |
| 422 | `ROUTE_PLAN_LOAD_MISSING` | Pickup/delivery without a load reference |
| 422 | `ROUTE_PLAN_LOAD_WEIGHT_INVALID` | Non-finite or negative load weight |
| 502 | `ROUTE_PROVIDER_UNAVAILABLE` | OSRM unreachable, timed out, or non-2xx |
| 502 | `ROUTE_PROVIDER_INVALID_RESPONSE` | Unparseable/incomplete OSRM payload |
| 502 | `ROUTE_PROVIDER_REJECTED` | OSRM returned a non-`Ok` code |
| 503 | `ROUTE_PROVIDER_NOT_CONFIGURED` | No routing base URL configured |

Provider failure messages never contain the base URL, query, headers or
credentials.

### Permissions and isolation

- `ADMIN`, `DISPATCHER`: allowed.
- `ACCOUNTANT`, `DRIVER`, `PAYROLL`, `PAYROLL_MANAGER`: 403.
- Anonymous: 401.
- Tenant isolation is the existing datasource path; a trip belonging to another
  tenant is not found (404).

## 7. Workflow

Implemented:

1. Dispatcher opens an existing trip and requests a preview.
2. Backend snapshots the trip/stops, requests a real road matrix, solves and
   returns the proposal without writing anything.
3. Dispatcher compares `currentOrder` with `proposedOrder`, reads limitations
   and violations, and decides manually.

Not implemented (do not imply otherwise in UI copy):

- Persisting the proposed sequence or an approved route plan.
- An approve/confirm endpoint, audit record, idempotency key or optimistic-lock
  apply.
- Revalidation at confirmation time.
- Automatic application of the sequence to `TripStop.order`.

Reason: the repository has no route-plan entity/migration, `TripStop` has no
per-stop service time, and approval semantics overlap the existing optimization
acceptance flow. Adding them without a product decision would create a second
dispatch system. The preview necessarily remains **PARTIAL** as a full workflow.

## 8. Integration with existing AI Dispatch / Optimization

- Reused: OSRM base URL fallback (`AI_DISPATCH_ROUTING_BASE_URL`), Trip/TripStop
  read model, tenant routing, JWT/Lark filter, `ApiResponse`/`ApiException`,
  and the existing `/api/trips/**` role rule.
- Not reused: the optimization assignment evidence adapter. The preview needs a
  matrix, not candidate evidence, and does not create an optimization run,
  decision, acceptance record or audit row.
- No existing optimization class or endpoint was modified.

## 9. Tests and evidence

New tests (all fixtures are synthetic; no real traffic, road or provider data):

| Suite | Count | Covers |
| --- | --- | --- |
| `integration/routing/OsrmRoutingProviderTest` | 10 | route parsing, asymmetric table, `null` unreachable, rejected/malformed/500/timeout, unconfigured, coordinate and base-URL validation, lon/lat path and query |
| `service/routing/RouteOptimizationSolverTest` | 11 | reordering optimum, pickup precedence, capacity, time-window infeasible, waiting/service, unreachable, distance objective, heuristic status, budget exhaustion, missing pickup, empty problem |
| `service/routing/RoutePreviewServiceTest` | 13 | preview performs no writes, locked prefix/clock, completed-trip rejection, unknown trip, all-locked short circuit, hazmat, stop limit, invalid coordinates, missing pickup, time window, provider 502/503 mapping, capacity/start limitations |
| `controller/trip/RoutePlanControllerTest` | 3 | envelope, omitted body, validation 400 |
| `config/SecurityAccessControlTest` | 1 added (19 total) | ADMIN/DISPATCHER 200, ACCOUNTANT/DRIVER 403, anonymous 401 |
| `service/routing/RouteSolverSyntheticBenchmarkTest` | 1 | measured synthetic solver benchmark |

Commands and observed results:

```text
./mvnw clean test
Tests run: 1298, Failures: 0, Errors: 0, Skipped: 226
BUILD SUCCESS (exit 0)

python3 scripts/run_isolated_remediation.py
summary status: PASS
reported 1298, failures 0, errors 0, skipped 4, executed 1294
PostgreSQL integration methods: 292
Flyway versions validated: 1–62
```

The isolated gate summary was read from the run artifact
`/tmp/logisticsx-regression-0qes1s47/summary.json`; it is a temporary CI
artifact and is not committed. The gate ran with the new routing files in the
working tree, so it validates their compilation and tests together with the
existing suite.

## 10. Performance

Measured on this development machine on 2026-11-14 by
`RouteSolverSyntheticBenchmarkTest` (5 warm-ups, 10 iterations per size). The
matrices are generated by index arithmetic (`fixture=SYNTHETIC_MATRIX`); they are
not road distances, traffic measurements or provider samples. Numbers describe
this JVM instance only and are not a production or network-routing benchmark.

| Stops | Average solver time | Status | Optimal |
| --- | --- | --- | --- |
| 5 | 159 µs | `EXACT_OPTIMAL` | true |
| 10 | 289 µs | `HEURISTIC_GREEDY_2OPT` | false |
| 15 | 625 µs | `HEURISTIC_GREEDY_2OPT` | false |
| 20 | 624 µs | `HEURISTIC_GREEDY_2OPT` | false |

These timings exclude the OSRM network call, which dominates end-to-end
latency. No percentage improvement, global optimum claim or production
throughput claim is made.

## 11. Limitations and honest status

| Area | Status | Detail |
| --- | --- | --- |
| Road route + matrix | **VERIFIED** | Real OSRM `/route` and `/table`; no Haversine fallback. Needs a configured OSRM instance. |
| Single-vehicle sequencing | **VERIFIED** | Exact ≤8 pending stops, deterministic heuristic above; constraints as in §5. |
| Preview read-only | **VERIFIED** | No repository save/update/delete; tests assert no writes. |
| Multi-vehicle VRP | **NOT_IMPLEMENTED / BLOCKED** | Current trip model is one truck + trip-scoped stops. A fleet solve needs cross-trip vehicle assignment, per-vehicle start/end/qualification data and persistence. Not attempted. |
| Approval / apply / persistence | **NOT_IMPLEMENTED** | No entity, migration, endpoint, audit or optimistic-lock application. Preview says so via absence of such endpoints. |
| Route geometry / map polyline | **NOT_IMPLEMENTED** | Requests use `overview=false`; only matrix legs, ETAs and totals are returned. No geometry is fabricated. |
| Per-stop service time | **PARTIAL** | Uniform request value only; no column/model support. |
| Capacity | **PARTIAL** | Weight (lbs) only; no volume/pallet/axle constraints. Not evaluated when the truck capacity or any pickup weight is missing; reported. |
| Time windows | **PARTIAL** | Start/end windows with waiting; no break rules, HOS, multi-day shifts or per-stop service times. |
| Hazmat | **PARTIAL** | Placard flag check only; no ADR/class compatibility or segregation rules. |
| Truck-specific routing | **PARTIAL** | Uses the configured OSRM profile (default `driving`); height/weight/axle restrictions require a provider profile that this backend does not create. |
| Matrix caching | **NOT_IMPLEMENTED** | Every preview calls OSRM; bounded by `max-matrix-points` and timeouts, but not cached. |
| Idempotency | **N/A** | Read-only preview; `previewFingerprint` identifies inputs but is not an idempotency key for writes. |

## 12. Deployment dependencies and configuration

Required for any routing:

- An OSRM-compatible server reachable from the backend, with `/route/v1` and
  `/table/v1` enabled and the configured profile imported.
- One of:
  - `ROUTE_OPTIMIZATION_OSRM_BASE_URL`, or
  - `AI_DISPATCH_ROUTING_BASE_URL` (existing fallback).
- If neither is set, the endpoint returns 503 `ROUTE_PROVIDER_NOT_CONFIGURED`;
  it does not silently estimate.

Optional tuning (defaults in `application.yml`):

| Env var | Default | Meaning |
| --- | --- | --- |
| `ROUTE_OPTIMIZATION_OSRM_PROFILE` | `driving` | OSRM profile segment in the URL |
| `ROUTE_OPTIMIZATION_REQUEST_TIMEOUT` | `5s` | Connect/read timeout |
| `ROUTE_OPTIMIZATION_MAX_STOPS` | `20` | Pending stops accepted; hard ceiling 20 |
| `ROUTE_OPTIMIZATION_MAX_MATRIX_POINTS` | `25` | Matrix points; must be ≥ max stops + 1 |
| `ROUTE_OPTIMIZATION_EXACT_SEARCH_LIMIT` | `8` | Exact solver threshold; 1–max stops |
| `ROUTE_OPTIMIZATION_SOLVER_BUDGET_MILLIS` | `2000` | Exact-search deadline |

Operational notes:

- The provider URL is operator-controlled and validated (`http`/`https`, host,
  no query/fragment). There is no API field for it, so the endpoint cannot be
  used as an SSRF pivot.
- Outbound requests are bounded by timeouts and a 1,000,000-character response
  cap; matrices are bounded before the request is issued.
- Logs contain exception classes only, never URLs or payloads.
- No new database migration is required by this change.
- No frontend change is part of this handoff.

## 13. Frontend handoff notes

- Call `POST /api/trips/{tripId}/route-preview` with the trip id path variable
  and an optional body from §6.
- Handle 200 even when `data.feasible=false`: infeasibility is a successful
  planning answer. Render `violations` and `limitations`; do not read
  `status="UNKNOWN"` as infeasible.
- Treat `optimal=false` / `HEURISTIC_GREEDY_2OPT` as a valid but non-optimal
  plan. Do not label it "fastest possible".
- Do not present the preview as applied. There is no apply/approve endpoint;
  the dispatcher must use the existing trip operations to change anything.
- Map `502`/`503` to "routing provider unavailable/not configured", not to a
  client validation error.
- `eta` values are UTC `OffsetDateTime`; locked stops may carry observed
  timestamps rather than predicted ones.

## 14. Verdict

**PARTIALLY_VERIFIED**

The road matrix, single-vehicle constrained sequencing, read-only preview,
security, error mapping and tests are implemented and verified by the full suite
and the isolated PostgreSQL gate. Multi-vehicle VRP, route geometry, approval,
persistence/apply and real-traffic benchmarking are not implemented and are not
claimed.
