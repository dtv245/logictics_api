# Q-03 — Bộ duyệt điểm driver cho BA

**Trạng thái:** chờ BA phê duyệt; chưa triển khai code. Chỉ hiển thị, không dùng để điều phối, lương hay thưởng.

| Quy tắc cần duyệt | Giá trị đề xuất |
|---|---|
| Thành phần | Giao đúng giờ 60%; lấy hàng đúng giờ 25%; sự cố 15% |
| Sự cố | `max(0, 100 − 20 × exception trên 10 load)` |
| Làm tròn, hạng | `BigDecimal`, 2 chữ số `HALF_UP`; A ≥ 85, B từ 70 đến < 85, C < 70 |
| Cửa sổ, mẫu | 30 ngày cuốn chiếu, tối thiểu 5 stop hoàn thành; thiếu mẫu hiển thị “Chưa đủ dữ liệu” |
| Loại trừ | detention đã tính phí; bất khả kháng có cờ; khách đổi lịch sau điều phối |

| Dữ liệu cho loại trừ | Kết luận từ source | Bằng chứng |
|---|---|---|
| Detention đã tính phí | [Partial] Có tính charge, nhưng chưa chứng minh liên kết charge với khoảng chờ/stop cần loại trừ | `service/accessorial/DetentionCalculator.java`; `entity/TripStop.java:49-70` |
| Bất khả kháng có cờ | [Unverified] `LoadException` có type/reason, chưa thấy cờ xác nhận | `entity/LoadException.java:36-58` |
| Khách đổi lịch sau điều phối | [Unverified] Có appointment và actual, chưa thấy audit nguồn thay đổi lịch sau điều phối | `entity/TripStop.java:49-70` |

**Giai đoạn 1:** chỉ áp dụng loại trừ khi dữ liệu và phép ghép được chứng minh bằng test/fixture. Với phần còn thiếu, điểm phải kèm chú thích “chưa loại trừ X”; không âm thầm coi là đã loại trừ.

**Q-12:** khi thiếu một thành phần, BA cần chốt bỏ điểm, chia lại trọng số hay hiển thị “Chưa đủ dữ liệu”; hiện [Unverified]. **Q-14:** BA/data owner cần chốt stop xác nhận đúng giờ, quy thuộc exception cho driver/load và nguồn dữ liệu từng loại trừ; hiện [Unverified]. Xem [câu hỏi mở](10-open-questions.md) và [as-is/to-be](08-reports-and-metrics.md).

**Cảnh báo:** cửa sổ 30 ngày với tối thiểu 5 stop có thể làm hạng biến động mạnh khi chỉ một stop đổi trạng thái; BA cần duyệt độ ổn định trước khi áp dụng.
