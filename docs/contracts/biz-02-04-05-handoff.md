# Backend → Frontend handoff: BIZ-02, BIZ-04, BIZ-05 / SPLIT-04

Date: 2026-12-17
Backend branch: `feat/backend-biz-02-04-05`

These three items were listed as "needs backend" in the frontend
`docs/restructure/PROGRESS.md`. All fields below are additive; existing clients
keep working without changes.

## BIZ-02 — the server computes invoice totals

Endpoints: `POST /api/invoices`, `PUT /api/invoices/{id}` (`CreateInvoiceRequest`).

- `totalAmount` and `totalCurrency` are now **optional**. The server stores
  `totalAmount = subtotalAmount + taxTotalAmount` and
  `totalCurrency = subtotalCurrency` (normalized to upper case).
- `subtotalCurrency` and `taxTotalCurrency` must be the same three-letter code;
  a supplied `totalCurrency` must match too. Otherwise: `400` with code
  `CURRENCY_MISMATCH` (or `CURRENCY_INVALID` for a malformed code).
- A supplied `totalAmount` that differs from subtotal + tax is rejected:
  `400`, code `INVOICE_TOTAL_MISMATCH`. Sending the correct value is still accepted.
- The response `InvoiceView.totalAmount` is the server value.

Frontend: stop computing and sending `totalAmount` in `InvoiceCreateModal`;
show the value returned by the API.

## BIZ-05 / SPLIT-04 — notifications carry severity and event type

Endpoints: `GET /api/notifications`, `GET /api/notifications/{id}` (`NotificationView`).

New fields on every item:

| Field | Values |
| --- | --- |
| `severity` | `CRITICAL`, `HIGH`, `MEDIUM`, `INFO` (upper case) |
| `eventType` | see table below; treat unknown values as `GENERAL` |

| `eventType` | Meaning | Suggested frontend category |
| --- | --- | --- |
| `GENERAL` | Ad-hoc or legacy notification | `operations` |
| `DRIVER_DOCUMENT_EXPIRY` | Driver licence / health check / contract / insurance expiring | `document` |
| `LOAD_OVERDUE` | Load missed its delivery appointment | `load_risk` |
| `LOAD_DELIVERY_RISK` | Load at risk of missing its appointment | `load_risk` |
| `INVOICE_DRAFT_PENDING` | Draft invoices waiting to be issued | `billing` |
| `REPORT_READY` | Periodic report ready | `operations` |
| `PAYROLL_REMINDER` | Payroll period about to close | `settlement` |

Severity rules currently applied by the backend:

- Driver document expiry: `HIGH` when 7 days or fewer remain, otherwise `MEDIUM`.
- Notifications created without a classification: `INFO` / `GENERAL`.

Storage: migration `V65` adds `notifications.severity` and
`notifications.event_type` (both `NOT NULL`, checked) and classifies existing
driver-expiry reminders from their dedupe key.

Frontend: read `severity` and `eventType` instead of keyword matching in
`notificationTriage.ts`. `deriveSeverity` already lower-cases `severity`, so the
upper-case values map directly. Keep the keyword fallback only for `GENERAL`.

## BIZ-04 (final) — settlements return `allowedActions`

Endpoints returning `DriverSettlementView` (`/api/driver-settlements` list,
detail and every command response).

New field `allowedActions: string[]`, the commands the settlement accepts in its
current status, in this fixed order:

| Action | Accepted from status |
| --- | --- |
| `submitReview` | `CALCULATED` |
| `approve` | `IN_REVIEW` |
| `lock` | `APPROVED` |
| `resolveValidation` | `VALIDATION_REQUIRED` |
| `requireValidation` | `CALCULATED`, `VALIDATION_REQUIRED`, `IN_REVIEW`, `APPROVED` |
| `adjustments` | `LOCKED`, `PAYMENT_SCHEDULED`, `PAID` |
| `reversal` | `LOCKED`, `PAYMENT_SCHEDULED`, `PAID` |

The names and source statuses are exactly the frontend's interim
`SETTLEMENT_COMMAND_STATES`. The backend source of truth is
`service/payroll/SettlementActions`, which `DriverPayEngine` now uses for its
guards, so the published list and the enforced rules cannot drift.

`allowedActions` is state-based only; role permissions are still enforced by the
endpoints (a `403` remains possible for a user without the role).

Frontend: drive the action buttons from `allowedActions`, then delete
`SETTLEMENT_COMMAND_STATES` and its contract test.
