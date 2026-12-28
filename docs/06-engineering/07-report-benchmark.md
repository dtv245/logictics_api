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
