# Backlog 29 task — LogisticsX v53 / DB-V2

**Nguồn trạng thái chuẩn:** `TASKS.json`. CSV/MD là bản tổng hợp ban đầu; khi có thay đổi thì đọc JSON.

Hiện trạng theo `TASKS.json` ngày 2026-11-07: DONE=2 (TASK-01, TASK-13), READY_FOR_REVIEW=1 (TASK-04), IN_PROGRESS=1 (TASK-29; execution_approved=true), BLOCKED=4 (TASK-02, TASK-05, TASK-22, TASK-28), TODO=21. TASK-05 được tạm dừng theo lựa chọn DB-V2 của người dùng; evidence cũ được giữ nguyên. `approved=true` chỉ dành cho nghiệm thu sau review.

| Task | Ưu tiên | Phụ thuộc | Tên | Status |
|---|---|---|---|---|
| [TASK-01](tasks/TASK-01.md) | P0 | — | Audit database và source code | DONE |
| [TASK-02](tasks/TASK-02.md) | P0 | TASK-01 | Chuẩn hóa quan hệ Load – Trip – Stop | BLOCKED |
| [TASK-03](tasks/TASK-03.md) | P0 | TASK-02 | Thiết lập state machine cho Load, Trip, Stop | TODO |
| [TASK-04](tasks/TASK-04.md) | P0 | TASK-01 | Audit xóa cascade và lifecycle dữ liệu | READY_FOR_REVIEW |
| [TASK-05](tasks/TASK-05.md) | P0 | TASK-01 | Toàn vẹn transaction, idempotency, optimistic locking | BLOCKED |
| [TASK-06](tasks/TASK-06.md) | P0 | TASK-02, TASK-03, TASK-05 | Chuẩn hóa tạo và xác thực Load | TODO |
| [TASK-07](tasks/TASK-07.md) | P0 | TASK-02, TASK-03, TASK-06 | Lập kế hoạch Trip và sắp xếp Stop | TODO |
| [TASK-08](tasks/TASK-08.md) | P0 | TASK-05, TASK-07 | Ngăn xung đột lịch xe | TODO |
| [TASK-09](tasks/TASK-09.md) | P0 | TASK-05, TASK-07, TASK-08 | Ngăn xung đột lịch tài xế | TODO |
| [TASK-10](tasks/TASK-10.md) | P1 | TASK-02, TASK-08 | Nguồn dữ liệu chuẩn xe đang thực hiện | TODO |
| [TASK-11](tasks/TASK-11.md) | P1 | TASK-03, TASK-07, TASK-10 | Chuẩn hóa theo dõi vận chuyển | TODO |
| [TASK-12](tasks/TASK-12.md) | P1 | TASK-03, TASK-11 | POD và exception workflow | TODO |
| [TASK-13](tasks/TASK-13.md) | P1 | TASK-01 | Chuẩn hóa hồ sơ tài xế | DONE |
| [TASK-14](tasks/TASK-14.md) | P1 | TASK-09, TASK-13 | Availability tài xế thực tế | TODO |
| [TASK-15](tasks/TASK-15.md) | P1 | TASK-08 | Tối ưu điều kiện đội xe | TODO |
| [TASK-16](tasks/TASK-16.md) | P1 | TASK-09, TASK-10 | Lịch sử đổi xe/đổi tài xế | TODO |
| [TASK-17](tasks/TASK-17.md) | P1 | TASK-06 | Nguồn giá vận chuyển thống nhất | TODO |
| [TASK-18](tasks/TASK-18.md) | P1 | TASK-17, TASK-04 | Vòng đời hóa đơn và adjustment | TODO |
| [TASK-19](tasks/TASK-19.md) | P1 | TASK-18, TASK-05 | Thanh toán & đối soát khách hàng | TODO |
| [TASK-20](tasks/TASK-20.md) | P1 | TASK-11, TASK-17 | Quyết toán tài xế & source cost | TODO |
| [TASK-21](tasks/TASK-21.md) | P1 | TASK-20, TASK-19 | Payroll không trả lặp | TODO |
| [TASK-22](tasks/TASK-22.md) | P1 | TASK-01 | Benchmark và tối ưu SQL | BLOCKED |
| [TASK-23](tasks/TASK-23.md) | P1 | TASK-22 | Pagination và read model cho các danh sách | TODO |
| [TASK-24](tasks/TASK-24.md) | P2 | TASK-08, TASK-09, TASK-14, TASK-15, TASK-17 | AI Dispatch lọc trước, chấm điểm sau | TODO |
| [TASK-25](tasks/TASK-25.md) | P2 | TASK-06 | AI bổ sung dữ liệu Load còn thiếu | TODO |
| [TASK-26](tasks/TASK-26.md) | P1 | TASK-01, TASK-05 | SaaS tenant isolation và connection routing | TODO |
| [TASK-27](tasks/TASK-27.md) | P2 | TASK-03, TASK-07, TASK-11, TASK-12, TASK-18, TASK-20 | Flow màn hình thống nhất end-to-end | TODO |
| [TASK-28](tasks/TASK-28.md) | P0 | TASK-01 | Thiết lập test harness & migration safety | BLOCKED |
| [TASK-29](tasks/TASK-29.md) | P0 | TASK-01, TASK-13 | Database V2 redesign and implementation | IN_PROGRESS (execution approved) |
