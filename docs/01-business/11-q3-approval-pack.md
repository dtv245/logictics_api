# Q-03 — Bộ duyệt điểm driver cho BA

**Trạng thái:** công thức và cách xếp hạng **đã chốt 16/12/2026** theo Q-NV-16 và BR-RPT-05 của [đặc tả v2.2](../NGHIEP_VU_DU_AN_v2.2.md); chưa triển khai code. Chỉ hiển thị, không dùng để điều phối, lương hay thưởng.

| Quy tắc | Giá trị | Trạng thái |
|---|---|---|
| Thành phần | Giao đúng giờ 60%; lấy hàng đúng giờ 25%; sự cố 15% | Đã chốt |
| Sự cố | `max(0, 100 − 20 × exception trên 10 load)`, chỉ tính ngoại lệ có `responsibility = DRIVER` | Phép tính: đề xuất. Chỉ tính lỗi của tài xế: đã chốt |
| Làm tròn, hạng | `BigDecimal`, 2 chữ số `HALF_UP`; A ≥ 85, B từ 70 đến < 85, C < 70 | Hạng A/B/C theo ngưỡng cấu hình: đã chốt. Giá trị ngưỡng và số chữ số: đề xuất |
| Cửa sổ, mẫu | 30 ngày cuốn chiếu, tối thiểu 5 stop hoàn thành | Đề xuất, v2.2 không nêu |
| Thiếu dữ liệu | Hiển thị “Chưa đủ dữ liệu”, không chia lại trọng số | Đã chốt 28/12/2026 |
| Loại trừ | detention đã tính phí; bất khả kháng có cờ; khách đổi lịch sau điều phối | Bất khả kháng và khách đổi lịch: đã chốt. Detention: đề xuất |

| Dữ liệu cho loại trừ | Kết luận từ source | Bằng chứng |
|---|---|---|
| Detention đã tính phí | [Partial] Có tính charge, nhưng chưa chứng minh liên kết charge với khoảng chờ/stop cần loại trừ | `service/cost/DetentionCalculator.java`; `entity/TripStop.java:49-70` |
| Bất khả kháng có cờ | [Unverified] `LoadException` có type/reason, chưa thấy cờ xác nhận | `entity/LoadException.java:36-58` |
| Khách đổi lịch sau điều phối | [Unverified] Có appointment và actual, chưa thấy audit nguồn thay đổi lịch sau điều phối | `entity/TripStop.java:49-70` |

**Giai đoạn 1:** chỉ áp dụng loại trừ khi dữ liệu và phép ghép được chứng minh bằng test/fixture. Với phần còn thiếu, điểm phải kèm chú thích “chưa loại trừ X”; không âm thầm coi là đã loại trừ.

**Còn phải xác minh (Q-14):** stop nào xác nhận đúng giờ và nguồn dữ liệu cho từng loại trừ. Xem [câu hỏi mở](10-open-questions.md) và [as-is/to-be](08-reports-and-metrics.md).

**Cảnh báo:** cửa sổ 30 ngày với tối thiểu 5 stop có thể làm hạng biến động mạnh khi chỉ một stop đổi trạng thái; cần thử trên dữ liệu thật trước khi áp dụng.
