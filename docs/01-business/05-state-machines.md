# Vòng đời thực thể

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Vòng đời thực thể |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

## Load

```mermaid
stateDiagram-v2
  DRAFT --> ASSIGNED: gắn vào Trip
  ASSIGNED --> DRAFT: gỡ khỏi Trip hoặc hủy Trip
  ASSIGNED --> DELIVERED: [Unverified]
  ASSIGNED --> CANCELLED: [Unverified]
```

ADMIN/ACCOUNTANT/DISPATCHER theo SecurityConfig; trạng thái DELIVERED/CANCELLED/COMPLETED chặn update. OPEN và PENDING cũng chuyển ASSIGNED như DRAFT. Bằng chứng: `src/main/java/com/company/logicstic/service/load/LoadService.java`, `src/main/java/com/company/logicstic/service/trip/TripLoads.java`, `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`. [Partial] Cạnh đánh dấu [Unverified] là trạng thái có tên trong code nhưng chưa xác nhận được lệnh chuyển tương ứng.

## Trip

```mermaid
stateDiagram-v2
  [*] --> COMPLETED: [Unverified]
  [*] --> CANCELLED: [Unverified]
```

ADMIN/DISPATCHER; COMPLETED/CANCELLED chặn gán driver. Bằng chứng: `src/main/java/com/company/logicstic/service/trip/TripExecutionService.java`, `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`. [Partial] Cạnh đánh dấu [Unverified] là trạng thái có tên trong code nhưng chưa xác nhận được lệnh chuyển tương ứng.

## TripStop

```mermaid
stateDiagram-v2
  PENDING --> ARRIVED: arriveStop
  EN_ROUTE --> ARRIVED: arriveStop
  ARRIVED --> SERVICE_STARTED: startStopService
  SERVICE_STARTED --> SERVICE_COMPLETED: completeStopService
  SERVICE_COMPLETED --> DEPARTED: departStop
```

ADMIN/DISPATCHER theo /api/trip-stops/**. Bằng chứng: `src/main/java/com/company/logicstic/service/trip/TripExecutionService.java`, `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`. [Partial] Cạnh đánh dấu [Unverified] là trạng thái có tên trong code nhưng chưa xác nhận được lệnh chuyển tương ứng.

## Invoice

```mermaid
stateDiagram-v2
  DRAFT --> ISSUED: [Unverified]
  ISSUED --> SENT: [Unverified]
  SENT --> PARTIALLY_PAID: [Unverified]
  PARTIALLY_PAID --> PAID: [Unverified]
```

ADMIN/ACCOUNTANT; enum trạng thái không tự chứng minh transition. Bằng chứng: `src/main/java/com/company/logicstic/common/enums/InvoiceStatus.java`, `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`. [Partial] Cạnh đánh dấu [Unverified] là trạng thái có tên trong code nhưng chưa xác nhận được lệnh chuyển tương ứng.

## Expense

```mermaid
stateDiagram-v2
  PENDING --> APPROVED: approve
  SUBMITTED --> APPROVED: approve
  PENDING_APPROVAL --> APPROVED: approve
  PENDING --> REJECTED: reject
  SUBMITTED --> REJECTED: reject
  PENDING_APPROVAL --> REJECTED: reject
```

ADMIN/ACCOUNTANT; approve/reject dùng row lock, reject cần lý do. Bằng chứng: `src/main/java/com/company/logicstic/service/cost/ExpenseApprovalService.java`, `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`. [Partial] Cạnh đánh dấu [Unverified] là trạng thái có tên trong code nhưng chưa xác nhận được lệnh chuyển tương ứng.

## Accessorial

```mermaid
stateDiagram-v2
  PENDING_APPROVAL --> APPROVED: approveAccessorial
  PENDING_APPROVAL --> REJECTED: [Unverified]
  APPROVED --> INVOICED: [Unverified]
```

ADMIN/ACCOUNTANT cho approve; còn lại chỉ là trạng thái enum. Bằng chứng: `src/main/java/com/company/logicstic/service/cost/AccessorialService.java`, `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`. [Partial] Cạnh đánh dấu [Unverified] là trạng thái có tên trong code nhưng chưa xác nhận được lệnh chuyển tương ứng.

## Settlement

```mermaid
stateDiagram-v2
  VALIDATION_REQUIRED --> CALCULATED: transition
  CALCULATED --> IN_REVIEW: transition
  IN_REVIEW --> APPROVED: transition
  APPROVED --> LOCKED: transition
```

ADMIN/ACCOUNTANT/PAYROLL/PAYROLL_MANAGER theo /api/driver-settlements/**. Bằng chứng: `src/main/java/com/company/logicstic/service/payroll/DriverPayEngine.java`, `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`. [Partial] Cạnh đánh dấu [Unverified] là trạng thái có tên trong code nhưng chưa xác nhận được lệnh chuyển tương ứng.

## PayrollRun

```mermaid
stateDiagram-v2
  CALCULATED --> IN_REVIEW: requireTransition
  IN_REVIEW --> APPROVED: requireTransition
  APPROVED --> LOCKED: requireTransition
  LOCKED --> COMPLETED: completeIfReady
```

ADMIN/ACCOUNTANT/PAYROLL/PAYROLL_MANAGER theo /api/payroll/**. Bằng chứng: `src/main/java/com/company/logicstic/service/payroll/PayrollWorkflowService.java`, `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`. [Partial] Cạnh đánh dấu [Unverified] là trạng thái có tên trong code nhưng chưa xác nhận được lệnh chuyển tương ứng.
