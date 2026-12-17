# Quy trình bắt buộc cho Codex (không cần GitHub)

## Thứ tự
1. Đọc `README.md`, `reference/BASELINE.md`, `TASKS.json` và thẻ `tasks/TASK-XX.md`.
2. Xác nhận code hiện tại bằng cách đọc tối thiểu các entity/service/API/migrations liên quan; không suy ra từ schema-only.
3. Mở bằng **read-only audit**: liệt kê hiện trạng + gap + risk + plan + files dự kiến sửa + acceptance tests. Dừng chờ người dùng duyệt nếu cần DDL, thay đổi contract API, dữ liệu lịch sử, security hoặc không chắc yêu cầu.
4. Chỉ chạy **MỘT task** ở trạng thái IN_PROGRESS tại một thời điểm; không sửa task khác. Chỉ làm các prerequisites đã DONE và reviewed.
5. Viết test trước hoặc kèm code; chạy test/compile/lint theo công nghệ thực sự phát hiện. Không gọi succeeded khi command chưa chạy.
6. Điền evidence `evidence/TASK-XX.md` (changed files, exact commands, observed output, failed checks, rollback plan, unresolved risks).
7. Chuyển task sang READY_FOR_REVIEW (KHÔNG tự nhận DONE). Người duyệt độc lập/human ghi approved=true và status DONE sau khi kiểm tra.
8. Chạy `python3 .codex-handoff/scripts/validate_backlog.py`; chỉ sang task tiếp khi pass.

## Nguyên tắc dừng
- BLOCKED nếu thiếu quyền, DB/migration khác baseline, test không chạy được, ràng buộc nghiệp vụ mâu thuẫn, API breaking change hoặc cần quyết định thiết kế chưa duyệt.
- Không chạy DDL production, không xóa/truncate dữ liệu, không sửa trigger/tài chính theo suy đoán.
- Không tự bịa lệnh build, API, schema, màn hình; nếu không thấy, ghi chưa xác minh.
- Không chạy git commands, không bắt buộc GitHub, không tạo commit/PR/fetch/pull; chỉ thực hiện khi người dùng yêu cầu rõ.
- Không đọc/tiết lộ secret ngoài nhu cầu; không đưa dữ liệu khách hàng vào log hoặc output.
- Tránh full-table scan trên production để kiểm tra. EXPLAIN ANALYZE chỉ staging với dữ liệu thử.
- Schema v53 có triggers bất biến đối với hóa đơn, settlement và payroll; bảo toàn hành vi hoặc trình đề xuất trước khi sửa.

## Definition of Done
- Có phân tích điều kiện trước/sau, mô tả tác động; code thay đổi đúng phạm vi.
- Có tests cho happy, invalid, concurrency (nếu task liên quan), idempotency và regression.
- Tests chạy thật; nếu thiếu môi trường thì ghi BLOCKED thay vì DONE.
- Có bằng chứng file/command/output, rủi ro và rollback.
- Người duyệt xác nhận (approved=true); sau đó mới đánh dấu DONE.

<!-- logisticsx-task-gates:start -->
## Cổng thực hiện task của workspace

```text
TASK SELECTION → DEPENDENCY CHECK → SOURCE AUDIT → IMPLEMENTATION PLAN
→ USER APPROVAL → IMPLEMENTATION → TEST → EVIDENCE → CODE REVIEW
→ HUMAN ACCEPTANCE → DONE
```

1. Chọn đúng một task. `TASKS.json` là nguồn trạng thái chuẩn; `next_task.py` chỉ liệt kê, không tự đổi trạng thái.
2. Xác nhận dependency đều `DONE` và `approved: true`. Không chạy task phụ thuộc khi điều kiện này chưa đạt.
3. Đọc source/runtime thật. Trước sửa symbol, dùng GitNexus impact/context nếu chỉ mục đọc được; nếu kết quả rỗng/UNKNOWN hoặc lỗi phiên bản, xác nhận bằng source search và ghi hạn chế.
4. Lập kế hoạch gồm mục tiêu, phạm vi file, đầu vào, quy tắc nghiệp vụ, test bắt buộc, rollback, evidence và blocker. Dừng chờ người dùng duyệt trước khi triển khai.
5. Chỉ sau khi duyệt mới đặt duy nhất task đó thành `IN_PROGRESS`. Không sửa task khác, không đổi schema hay dữ liệu production, không xóa lịch sử, trigger hoặc constraint.
6. Chạy test phù hợp trước khi yêu cầu nghiệm thu. Ghi lệnh và output thực trong `evidence/TASK-XX.md`; test không chạy được thì `BLOCKED`, không tuyên bố PASS.
7. Cập nhật `READY_FOR_REVIEW` sau khi evidence/test đầy đủ. Code review độc lập ghi finding; người dùng mới nghiệm thu, đặt `approved: true` và `DONE`.
8. Sau nghiệm thu mới chạy lại validator và chọn task kế tiếp. Không có dependency được duyệt thì không task nào phía sau đủ điều kiện.

Trong `TASKS.json`, `execution_approved: true` ghi nhận người dùng đã cho phép bắt đầu task; chỉ task được duyệt thực hiện mới được chuyển `IN_PROGRESS`. Trường `approved: true` vẫn dành riêng cho human acceptance sau review và chỉ hợp lệ khi `status: DONE`. `validate_backlog.py` kiểm tra cả hai điều kiện này.

Không dùng Git/GitHub hoặc cài dependencies trừ khi người dùng yêu cầu trực tiếp. Truy vấn phải tránh N+1 và full-table scan không cần thiết; tối ưu phải dựa trên bằng chứng. Nếu runtime database không khớp baseline được duyệt, dừng thao tác có rủi ro dữ liệu và ghi rõ sai khác.
<!-- logisticsx-task-gates:end -->
