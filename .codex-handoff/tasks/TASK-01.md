# TASK-01 — Audit database và source code

- **Priority:** P0
- **Group:** A
- **Dependencies:** Không
- **Status:** quản lý tập trung trong `../TASKS.json` (hiện tại `DONE`, `approved=true` theo chấp thuận nghiệm thu audit của người dùng; xem `evidence/TASK-01.md`).

## Mục tiêu nghiệp vụ
Xác định vấn đề thực tế, không sửa theo giả định.

## Phạm vi kiểm tra
schema; entity; migrations; services.

## Thực hiện
Đọc schema v53; so với migrations, entities, API và routes; lập discrepancy register; chạy SQL chỉ đọc nếu được cấp quyền.

## Kiểm thử bắt buộc
Đối chiếu tên bảng, FK, index/trigger bằng catalog, không chạy DDL.

## Tiêu chí nghiệm thu (Done When)
Đã đạt: danh sách VERIFIED/ASSUMPTION/NEEDS_DATA, sơ đồ phân hệ và evidence; không thay đổi schema.

## Nguyên tắc
- Bản schema v53 chỉ là baseline, xác minh hiện trạng code trước.
- Không tự ý thêm/xóa bảng/index/trigger chỉ vì task nói tối ưu.
- Khi thiếu quyết định hoặc dữ liệu thực, trạng thái BLOCKED và nêu rõ lựa chọn.
- Ghi bằng chứng trong `../evidence/TASK-01.md`, không đánh dấu DONE khi chưa được phê duyệt.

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
- Chỉ phần `schema; entity; migrations; services` trong task contract và file evidence/tài liệu phục vụ trực tiếp task; mọi phạm vi khác cần được duyệt riêng.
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
- Ghi lý do và bằng chứng vào `evidence/TASK-01.md`; không chuyển task sang `DONE`.
<!-- logisticsx-contract-guards:end -->
