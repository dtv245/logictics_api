# ERD theo cụm

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | ERD theo cụm |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Các cạnh dưới đây là sơ đồ định hướng. Kiểm tra FK/constraint thực tế trong [từ điển](02-data-dictionary.md) và [migration](03-migrations.md).

```mermaid
erDiagram
  CUSTOMER ||--o{ LOAD : customer_id
  LOAD ||--o{ TRIP_STOP : load_id
  TRIP ||--o{ TRIP_STOP : trip_id
  TRUCK ||--o{ TRIP : truck_id
```

```mermaid
erDiagram
  LOAD ||--o{ INVOICE : load_id
  INVOICE ||--o{ PAYMENT : invoice_id
  LOAD ||--o{ SHIPMENT_COST : load_id
  LOAD ||--o{ ACCESSORIAL_CHARGE : load_id
```

```mermaid
erDiagram
  PAY_PERIOD ||--o{ PAYROLL_RUN : pay_period_id
  PAYROLL_RUN ||--o{ PAYROLL_RUN_ITEM : payroll_run_id
  PAYROLL_RUN_ITEM ||--o{ PAYROLL_PAYMENT : payroll_run_item_id
```

```mermaid
erDiagram
  EMPLOYEE ||--o{ DOCUMENT : employee_id
  LOAD ||--o{ LOAD_EVENT : load_id
  LOAD ||--o{ DOCUMENT : load_id
```

[Unverified] Một số cạnh định hướng chưa được chứng minh là FK SQL; nguồn để đối chiếu: `src/main/resources/db/migration/tenant/V1__baseline_business_schema.sql :: CREATE TABLE`.
