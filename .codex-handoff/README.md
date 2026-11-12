# Codex Handoff — LogisticsX TMS / v53 / 29 TASKS

**Mục đích:** giảm nguy cơ Codex bỏ sót task, mở rộng phạm vi, chỉnh nhầm database hoặc tự tuyên bố hoàn thành.

**ĐÂY LÀ BACKLOG ĐỀ XUẤT**, không phải 28 lỗi thực tế đã được chứng minh. Source of truth thực tế gồm schema v53 + code ứng dụng + test + telemetry.

## Cách sử dụng
1. Đặt cả thư mục `.codex-handoff` vào workspace gốc Codex truy cập (nếu BE/FE tách, dùng workspace cha chứa cả hai).
2. Đọc `AGENTS.Codex.template.md`, **gộp các quy tắc cần thiết vào AGENTS.md hiện tại**; không ghi đè AGENTS.md có sẵn.
3. Mở Codex tại workspace ấy, dùng Plan/Ask Mode (hoặc `/plan` nếu có) rồi dán `prompts/00_PLAN_ONLY.txt`.
4. Duyệt kế hoạch. Khi muốn triển khai, dán `prompts/01_EXECUTE_ONE.txt` và thay `TASK-XX`.
5. Đưa task sang `READY_FOR_REVIEW`, xem `evidence/TASK-XX.md` và chạy `python3 .codex-handoff/scripts/validate_backlog.py`.
6. Sau khi bạn nghiệm thu mới đổi `status: DONE`, `approved: true`. Không chạy tự động cả backlog.

## File chính
- `TASKS.json`: 29 task mã số cố định; máy kiểm tra được; nguồn trạng thái chuẩn. `execution_approved: true` ghi nhận quyền bắt đầu; `approved: true` chỉ dành cho nghiệm thu cuối cùng khi DONE.
- `TASKS.md`: bảng quản lý dễ đọc.
- `tasks/TASK-XX.md`: hợp đồng riêng của task (goal, dependencies, scope, done, tests).
- `WORKFLOW.md`: cách Codex làm việc và điều kiện dừng.
- `reference/*`: bản schema-only thực tế, SHA256 và SQL chỉ đọc.
- `prompts/*`: prompt sao chép vào Codex.
- `scripts/validate_backlog.py`: báo thiếu task, sai trạng thái/phụ thuộc, done chưa được duyệt.
- `evidence/`: log mỗi task khi làm.

## Phạm vi an toàn
Không tự ý production DDL hoặc sửa các trigger tài chính; không GitHub/ Git check; không hard-code đường dẫn máy.
