# Backend → Frontend handoff: status/type enum vocabulary

Date: 2026-12-18
Backend branch: `feat/status-enum-vocabulary`
Unblocks: frontend "chuẩn hóa trạng thái ở tầng api" (DUP-08 follow-up),
`resourceFormEnums.test.ts` / `docs/frontend-management-ui-spec.md` §9 B1, BE-012.

## Decision

- Every status/type value below is **UPPER_SNAKE_CASE**, in requests, responses,
  stored rows and list filters.
- Writes accept any letter case, surrounding spaces and `-`/space separators
  (`"in use"`, `"in-use"`, `"in_use"` → `IN_USE`) and store the canonical value.
- A value outside the list is rejected:
  `400`, `code: "ENUM_VALUE_INVALID"`, `errors[0].field` = the field name,
  `errors[0].params.allowed` = the allowed list.
- List filters (`?status=`, `?type=`): a value from the list matches in any letter
  case (`?status=in_use` finds `IN_USE`); any other value is matched exactly as sent
  and is never a `400`.
- Migration `V66` rewrote existing rows to the canonical form. No value was renamed,
  only re-cased.

## Source of truth: `GET /api/meta/enums`

Authenticated, cacheable for 5 minutes. Response `data` is an object keyed by
`<resource>.<field>`, values in display order:

| Key | Values |
| --- | --- |
| `trucks.status` | `AVAILABLE`, `IN_USE`, `MAINTENANCE`, `OUT_OF_SERVICE` |
| `trucks.type` | `SEMI_TRUCK`, `FLATBED`, `BOX_TRUCK`, `TANKER`, `REEFER` |
| `loads.status` | `DRAFT`, `OPEN`, `PENDING`, `ASSIGNED`, `DISPATCHED`, `PICKED_UP`, `IN_TRANSIT`, `DELIVERED`, `COMPLETED`, `CANCELLED` |
| `loads.type` | `FTL`, `LTL`, `DRY_VAN`, `REEFER`, `FLATBED`, `STANDARD`, `EXPEDITED` |
| `loads.source` | `MANUAL`, `EDI`, `DAT`, `TRUCKSTOP`, `CUSTOMER_PORTAL`, `LOAD_BOARD`, `API` |
| `trips.status` | `PLANNED`, `ACTIVE`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED` |
| `customers.status` | `ACTIVE`, `INACTIVE` |
| `employees.status` | `ACTIVE`, `ON_LEAVE`, `TERMINATED`, `INACTIVE` |
| `employees.salaryType` | `MONTHLY`, `HOURLY`, `PER_MILE`, `PER_TRIP` |
| `invoices.status` | `DRAFT`, `ISSUED`, `SENT`, `PARTIALLY_PAID`, `PAID`, `CANCELLED`, `PENDING_APPROVAL`, `APPROVED`, `REJECTED` |
| `invoices.type` | `CUSTOMER`, `COMMERCIAL`, `ADJUSTMENT`, `FREIGHT` |
| `invoices.taxBehavior` | `EXCLUSIVE`, `INCLUSIVE`, `EXEMPT` (default `EXCLUSIVE`) |
| `payments.status` | `PENDING`, `COMPLETED`, `PAID`, `SUCCEEDED`, `SETTLED`, `CANCELLED`, `VOID` (read-only; server-controlled) |
| `terminals.type` | `SEA_PORT`, `RAIL_TERMINAL`, `INLAND_DEPOT`, `AIR_CARGO`, `BORDER_CROSSING` |

The keys are exactly the 14 entries of `SELECT_ENUM_SOURCES` in the frontend's
`resourceFormEnums.test.ts`. Backend source: `common/ApiEnumVocabulary.java`.

## Notes per field

- `loads.status`/`trips.status` are the union of the backend lifecycle values and the
  values the frontend forms already sent (`draft`, `picked_up`, `in_progress`, …), so
  no form that worked before is rejected now; it only receives upper case back.
- `invoices.type`: `FREIGHT` is created by the billing flow (`/api/invoices/generate`);
  `CUSTOMER`/`COMMERCIAL`/`ADJUSTMENT` come from the invoice form.
- Driver profile record statuses (licences, health checks, certifications, documents)
  and expense types are **not** part of this contract yet; they stay as they are.

## Frontend changes needed

1. Load the vocabulary from `GET /api/meta/enums` (or copy the table above into
   `src/types/*` unions) and use it for every `select` in `resourceForms.ts`.
2. Replace exact lower-case comparisons with upper case, e.g. trucks:
   `status === "in_use"` → `"IN_USE"` (`TmsFlowMap.tsx`, `dispatchMapFeatures.ts`,
   `DispatchMapLayers.tsx`, `TruckForm.tsx`, `ShipmentAssignmentPanel.tsx`),
   employees/drivers `active/on_leave/terminated`, customers `active/inactive`,
   loads form `draft/dispatched/picked_up/delivered/cancelled`.
3. `isStatus()` in `utils/statusMatch.ts` keeps working; once (2) is done the API layer
   can compare exactly.
4. i18n keys: `statusOptionKey()` lower-cases the value, so `forms.options.in_use`
   keeps resolving.
5. Show `errors[0].params.allowed` for `ENUM_VALUE_INVALID` (or map it through
   `applyBackendFieldErrors`).
