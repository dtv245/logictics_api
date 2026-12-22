# Quy trình end-to-end suy từ code

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Quy trình end-to-end suy từ code |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Các chuỗi dưới đây là quan hệ giữa workflow trong code; không khẳng định mọi mũi tên được tự động kích hoạt.

## Order-to-cash

```mermaid
flowchart LR
  Load --> TripStop --> Invoice --> Payment
```

Nguồn: `src/main/java/com/company/logicstic/service/billing/PaymentService.java`. [Partial] Có thao tác thủ công và điều kiện chuyển trạng thái; xem [05-state-machines](05-state-machines.md).

## Thực thi chuyến

```mermaid
flowchart LR
  Trip --> TripDriverAssignment --> TripStop --> LoadEvent
```

Nguồn: `src/main/java/com/company/logicstic/service/trip/TripExecutionService.java`. [Partial] Có thao tác thủ công và điều kiện chuyển trạng thái; xem [05-state-machines](05-state-machines.md).

## Chi phí đến lợi nhuận

```mermaid
flowchart LR
  Expense --> ShipmentCost --> ProfitabilityService --> Report
```

Nguồn: `src/main/java/com/company/logicstic/service/profitability/ProfitabilityService.java`. [Partial] Có thao tác thủ công và điều kiện chuyển trạng thái; xem [05-state-machines](05-state-machines.md).

## Settlement đến payslip

```mermaid
flowchart LR
  DriverSettlement --> PayrollRun --> PayrollRunItem --> Payslip
```

Nguồn: `src/main/java/com/company/logicstic/service/payroll/PayrollWorkflowService.java`. [Partial] Có thao tác thủ công và điều kiện chuyển trạng thái; xem [05-state-machines](05-state-machines.md).
