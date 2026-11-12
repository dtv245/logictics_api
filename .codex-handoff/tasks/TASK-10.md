# TASK-10 — Nguồn dữ liệu chuẩn xe đang thực hiện

- **Priority:** P1
- **Group:** B
- **Dependencies:** TASK-02, TASK-08
- **Status:** quản lý tập trung trong `../TASKS.json` (ban đầu TODO).

## Mục tiêu nghiệp vụ
Tránh sai xe sau điều phối lại.

## Phạm vi kiểm tra
loads.assigned_truck_id, trips.truck_id, trucks.main_driver_id.

## Thực hiện
Quy định trips.truck_id là xe thực hiện, loads là projection nếu giữ; cập nhật đồng bộ.

## Kiểm thử bắt buộc
Reassign driver/truck and split trip tests.

## Tiêu chí nghiệm thu (Done When)
Đọc từ Load/Trip/UI cùng kết quả đúng bối cảnh.

## Nguyên tắc
- Bản schema v53 chỉ là baseline, xác minh hiện trạng code trước.
- Không tự ý thêm/xóa bảng/index/trigger chỉ vì task nói tối ưu.
- Khi thiếu quyết định hoặc dữ liệu thực, trạng thái BLOCKED và nêu rõ lựa chọn.
- Ghi bằng chứng trong `../evidence/TASK-10.md`, không đánh dấu DONE khi chưa được phê duyệt.

## Bằng chứng cần bàn giao
- Các file code/schema/test đã đọc.
- Những file được thay đổi và lý do.
- Lệnh test thực chạy, output tóm tắt, lỗi chưa giải quyết.
- Ảnh hưởng compatibility & rollback nếu có.

<!-- logisticsx-contract-guards:start -->

## Điều kiện đầu vào
- Người dùng đã duyệt kế hoạch riêng của task; chỉ task này mới được chuyển sang `IN_PROGRESS`.
- Mọi dependency trong `TASKS.json` phải ở `DONE` với `approved: true`.
- Xác minh lại source, test environment và baseline trước hành động. Baseline khác v53 thì dừng thao tác có rủi ro dữ liệu.

## Phạm vi được phép sửa
- Chỉ phần `loads.assigned_truck_id, trips.truck_id, trucks.main_driver_id` trong task contract và file evidence/tài liệu phục vụ trực tiếp task; mọi phạm vi khác cần được duyệt riêng.
- Giữ nguyên API, state, dữ liệu lịch sử và quyền truy cập hiện có nếu chưa có quyết định được duyệt.

## Quy tắc nghiệp vụ cần bảo vệ
- Code/runtime thực tế là căn cứ; không giả định hành vi từ tên bảng hoặc backlog đề xuất.
- Giữ đúng Load/Trip/Stop lifecycle, tenant isolation, authentication/authorization, tính đúng đắn và tính bất biến tài chính, audit, idempotency, optimistic locking, foreign keys, constraints và triggers tại các vùng liên quan.
- Tránh N+1, truy vấn lặp và vòng lặp lồng nhau không cần thiết; không tuyên bố tối ưu khi chưa có bằng chứng.

## Kế hoạch rollback
- Audit hoặc tài liệu chỉ đọc: ghi `N/A` nếu không có thay đổi có thể rollback.
- Trước khi sửa source, liệt kê chính xác file task-owned và cách khôi phục chúng.
- DDL, backfill hoặc thay đổi lịch sử tài chính: dừng cho tới khi có thiết kế, backup/recovery và rollback/forward-fix được người dùng duyệt; không thao tác trên production.

## Điều kiện BLOCKED
- Dependency chưa `DONE`/`approved`, database khác baseline, thiếu quyền/test environment, chưa rõ rule/API/financial decision, cần thay đổi ngoài scope, hoặc test bắt buộc không thể chạy.
- Ghi lý do và bằng chứng vào `evidence/TASK-10.md`; không chuyển task sang `DONE`.
<!-- logisticsx-contract-guards:end -->
