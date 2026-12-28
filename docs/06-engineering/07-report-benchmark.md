# Đo tốc độ báo cáo

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Cách đo số truy vấn và thời gian của báo cáo lợi nhuận theo tuyến, theo xe và xếp hạng tài xế |
| Độc giả | dev, vận hành |
| Trạng thái | [Implemented] |
| Ngày | 2026-12-28 |

## Chạy lại

Cần Docker. Lệnh tự dựng một PostgreSQL 16 tạm, chạy migration, sinh dữ liệu rồi đo; không đụng tới database nào khác.

```bash
./mvnw test -Dtest=ReportBenchmark -Dbenchmark.loads=100,1000,10000 -Dbenchmark.runs=3
```

Kết quả nằm ở `target/report-benchmark`: `table.md` là bảng số đo, mỗi file JSON là toàn bộ câu trả lời của một báo cáo ở một mức dữ liệu. Dữ liệu sinh ra giống nhau trên mọi máy, nên có thể so hai phiên bản code bằng `diff -r` hai thư mục này.

`ReportBenchmark` không chạy cùng bộ test thường vì tên không kết thúc bằng `Test`. `ReportDatasetPostgresTest` chạy trong CI để bộ dữ liệu không hỏng khi schema thay đổi.

## Bộ dữ liệu

`src/test/resources/perf/report-dataset.sql` sinh đơn hàng cùng chuyến, điểm dừng, phân công, hóa đơn, chi phí và ngoại lệ. Toàn bộ là dữ liệu bịa. Đội xe cố định 60 tài xế, 50 xe, 20 khách; chỉ số đơn thay đổi.

| Mức | Đơn | Chuyến | Điểm dừng | Hóa đơn | Dòng hóa đơn | Chi phí |
|---:|---:|---:|---:|---:|---:|---:|
| 1.000 | 1.000 | 895 | 1.914 | 817 | 1.534 | 4.067 |
| 10.000 | 10.000 | 8.958 | 19.166 | 8.175 | 15.350 | 40.667 |

Dữ liệu có cả trường hợp đủ và thiếu: hai loại tiền, hóa đơn ở mọi trạng thái, ghi giảm, chi phí chưa phân loại, chi phí chuyến chưa phân bổ, thiếu số dặm, hai đơn chung một chuyến, một đơn đi hai xe, đơn không có chuyến, tài xế không có đơn.

## Số đo

Máy đo: AMD Ryzen 7 5800H, PostgreSQL chạy trong Docker trên cùng máy. Thời gian là trung vị của 3 lần, không tính lần gọi đầu. Số truy vấn không phụ thuộc máy; thời gian thì có, và khi database ở máy khác thì mỗi truy vấn còn cộng thêm độ trễ mạng.

### Đọc theo lô (PR 1.2)

Hai phiên bản đo liền nhau trên cùng máy, cùng dữ liệu. "Trước" là commit `4d77c81`.

| Báo cáo | Số đơn | Truy vấn trước | Truy vấn sau | Trước (ms) | Sau (ms) |
|---|---:|---:|---:|---:|---:|
| Lợi nhuận theo tuyến | 100 | 818 | 6 | 313 | 62 |
| Lợi nhuận theo tuyến | 1.000 | 8.227 | 6 | 1.570 | 134 |
| Lợi nhuận theo tuyến | 10.000 | 82.293 | 6 | 14.273 | 1.028 |
| Lợi nhuận theo xe | 100 | 926 | 6 | 298 | 42 |
| Lợi nhuận theo xe | 1.000 | 9.291 | 6 | 1.575 | 103 |
| Lợi nhuận theo xe | 10.000 | 92.920 | 6 | 15.615 | 873 |
| Xếp hạng tài xế | 100 | 105 | 6 | 38 | 8 |
| Xếp hạng tài xế | 1.000 | 999 | 6 | 172 | 6 |
| Xếp hạng tài xế | 10.000 | 9.922 | 6 | 1.709 | 19 |

Câu trả lời của hai phiên bản giống hệt nhau từng byte ở cả 3 mức. `ReportQueryCountPostgresTest` giữ mỗi báo cáo không quá 20 truy vấn; `ReportAnswersPostgresTest` so tổng của báo cáo với cách tính từng đơn, từng tài xế.

### Chỉ mục theo trạng thái và ngày (PR 1.3)

`V72__index_loads_trips_invoices_by_status_and_date.sql` thêm 9 chỉ mục. Mỗi dòng là `EXPLAIN (ANALYZE, BUFFERS)` của câu truy vấn đó khi thiếu riêng chỉ mục ấy và khi có, trên 10.000 đơn, trung vị 9 lần, các chỉ mục còn lại của V72 vẫn có mặt.

| Chỉ mục | Dùng cho | Trước (ms) | Sau (ms) | Trang đọc trước | Trang đọc sau |
|---|---|---:|---:|---:|---:|
| `loads (created_at)` | Danh sách đơn | 22,55 | 0,40 | 362 | 70 |
| `loads (status, created_at)` | Danh sách đơn theo trạng thái | 0,39 | 0,29 | 319 | 42 |
| `loads (status, created_at)` | Đếm đơn theo trạng thái | 0,62 | 0,21 | 358 | 362 |
| `loads (delivered_at)` | Giao đúng giờ, trễ, thời gian vận chuyển | 0,72 | 0,30 | 358 | 349 |
| `trips (created_at)` | Danh sách chuyến | 6,94 | 0,12 | 188 | 62 |
| `trips (status, created_at)` | Danh sách chuyến theo trạng thái | 0,20 | 0,11 | 452 | 42 |
| `trips (status, created_at)` | Đếm chuyến theo trạng thái | 0,60 | 0,16 | 187 | 183 |
| `trips (completed_at)` | Số dặm trong tháng | 1,40 | 0,55 | 187 | 190 |
| `trips (dispatched_at)` | Số dặm để tính chi phí mỗi dặm | 0,58 | 0,20 | 187 | 191 |
| `invoices (created_at)` | Danh sách hóa đơn | 29,88 | 0,31 | 17.741 | 90 |
| `invoices (created_at)` | Doanh thu trong kỳ | 0,83 | 0,18 | 168 | 170 |
| `invoices (status, created_at)` | Danh sách hóa đơn theo trạng thái | 0,39 | 0,37 | 263 | 102 |
| `invoices (status, created_at)` | Đếm hóa đơn theo trạng thái | 0,60 | 0,22 | 168 | 143 |

Khi đã có `(created_at)`, chỉ mục `(status, created_at)` ít giúp cho 20 dòng của trang đầu; nó giúp chính ở câu đếm tổng số dòng, câu mà mọi trang danh sách có lọc trạng thái đều chạy.

Hai ứng viên đã thử và bỏ:

| Chỉ mục | Dùng cho | Trước (ms) | Sau (ms) | Trang đọc trước | Trang đọc sau |
|---|---|---:|---:|---:|---:|
| `loads (requested_delivery_date)` | Đơn có nguy cơ trễ | 2,19 | 2,09 | 373 | 373 |
| `invoices (upper(status))` | Tuổi nợ | 4,43 | 2,88 | 169 | 181 |

- `loads (requested_delivery_date)`: PostgreSQL không dùng, vì điều kiện "có nguy cơ" là một phép `OR` gồm cả ngoại lệ chưa xử lý và giờ lấy hàng.
- `invoices (upper(status))`: chỉ đỡ khoảng 1,5 ms, vì báo cáo tuổi nợ vẫn đọc 5.626 trong 8.175 hóa đơn.

Chạy lại; kế hoạch đầy đủ nằm ở `target/report-benchmark/index-plans.txt`:

```bash
./mvnw test -Dtest=IndexBenchmark
```

`ReportIndexPostgresTest` gọi các hàm thật của ứng dụng và kiểm tra PostgreSQL có dùng từng chỉ mục.
