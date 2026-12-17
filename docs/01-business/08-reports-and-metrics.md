# Báo cáo và chỉ số

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Báo cáo và chỉ số |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

| Báo cáo/chỉ số | Công thức as-is | Giới hạn | Bằng chứng |
|---|---|---|---|
| Load revenue | Subtotal/tax/total = tổng invoice hợp lệ × economicSign; paid = tổng payment completed/paid/succeeded/settled; openBalance = total − paid | Không có invoice trả 0 và availability UNAVAILABLE_UNVERIFIED_LEGACY_DISTANCE | `src/main/java/com/company/logicstic/service/calculation/RevenueCalculator.java :: calculateLoadRevenue` |
| Profitability | Variable/fixed = tổng ACTUAL cost APPROVED/POSTED theo classification; contribution = revenue − variable; allocatedProfit = revenue − variable − fixed; ratio = tử/revenue scale 6 | Thiếu classification/trip allocation hoặc revenue=0 trả unavailable | `src/main/java/com/company/logicstic/service/profitability/ProfitabilityCalculator.java :: summarize/percent` |
| Detention | excessSeconds = max(dwellSeconds − freeMinutes×60,0); blockMinutes>0 làm tròn CEILING lên block; amount = chargedSeconds×hourlyRate/3600 | Timestamp đảo/âm bị từ chối; customer amount dùng INVOICE rounding, driver amount REPORT | `src/main/java/com/company/logicstic/service/accessorial/DetentionCalculator.java :: calculate` |
| On-time delivery | onTimePercent = onTime×100/eligible, scale 2; averageDelayMinutes = lateMillis/(eligible×60000), scale 2 | Mẫu số eligible=0 cần đọc nhánh no-data | `src/main/java/com/company/logicstic/service/calculation/OnTimeCalculator.java :: calculate` |
| Driver ranking [Implemented – chưa phê duyệt] | score = clamp(0..100, 0.4×OTD + 30×normalizedMiles + 30×normalizedRevenue − 2×exceptions); HALF_UP 1 chữ số | Dùng double từ BigDecimal; fallback maxMiles=15000/maxRevenue=50000 khi không dương. Bản hiện tại chỉ để đọc/đối chiếu, không phải chính sách BA đã duyệt. | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:193-209` |

Các báo cáo HTTP và DTO liên quan ở [02-api-catalog](../04-api/02-api-catalog.md). [Partial] Cần test fixture cho nhánh no-data/currency trên từng report.

## Đề xuất to-be – chờ BA duyệt (Q-03)

Quyết định cấu hình do người dùng cung cấp, **chưa được BA phê duyệt và chưa triển khai**:

- Giao đúng giờ 60%, lấy hàng đúng giờ 25%, sự cố 15%. Điểm sự cố = max(0, 100 − 20 × số exception trên 10 load).
- Điểm tổng hợp dùng `BigDecimal`, 2 chữ số thập phân, `HALF_UP`. Cách xử lý khi thiếu dữ liệu một thành phần còn [Unverified]; xem [Q-12](10-open-questions.md).
- Hạng A khi điểm ≥ 85; B khi 70 ≤ điểm < 85; C khi điểm < 70. Cận dưới thuộc hạng tương ứng.
- Cửa sổ 30 ngày cuốn chiếu, tối thiểu 5 stop hoàn thành. Nếu chưa đủ, hiển thị “Chưa đủ dữ liệu”.
- Chỉ hiển thị; không đưa vào điều phối, lương hoặc thưởng. Loại trừ thời gian chờ đã tính detention, bất khả kháng có cờ và lịch khách đổi sau điều phối.

| Khía cạnh | As-is [Implemented – chưa phê duyệt] | To-be [Planned – chờ BA duyệt] | Bằng chứng code |
|---|---|---|---|
| Thành phần/trọng số | OTD 0.4, miles 0.3, revenue 0.3; trừ 2/exception | Giao 0.60, lấy 0.25, sự cố 0.15; sự cố theo exception/10 load | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:202-207`; `src/main/java/com/company/logicstic/dto/report/DriverRankingWeights.java:10-14` |
| Ngưỡng chuẩn hóa | maxMiles mặc định 15000, maxRevenue mặc định 50000 khi không dương | Không dùng miles/revenue | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:193-200` |
| Precision | score qua `double`, HALF_UP 1 chữ số; OTD 1 chữ số | `BigDecimal`, HALF_UP 2 chữ số | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:182-187,202-209` |
| Cửa sổ và mẫu | Request nhận `from`/`to` tùy chọn; không có mặc định rolling 30 ngày hoặc ngưỡng 5 stop | Rolling 30 ngày, ≥ 5 stop hoàn thành | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:69-76,101-119` |
| Thiếu dữ liệu | Không có load hoàn thành đặt OTD=100; `completedLoads` được đếm, không phải completed stops | Cách thiếu thành phần chưa chốt (Q-12); < 5 stop hiển thị “Chưa đủ dữ liệu” | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:171-183` |
| Hạng và tác dụng | `DriverRankingItem` có rank/score; không có A/B/C; chưa thấy dùng score trong điều phối/lương [Unverified] | A/B/C; chỉ hiển thị | `src/main/java/com/company/logicstic/dto/report/DriverRankingItem.java:6-20`; `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:213-235` |
| Loại trừ | `LoadException` có type/reason, không thấy cờ bất khả kháng; `TripStop` có appointment/actual, `AccessorialCharge` có type; chưa thấy phép loại trừ nêu trên [Unverified] | Loại trừ ba trường hợp đã chọn | `src/main/java/com/company/logicstic/entity/LoadException.java:36-58`; `src/main/java/com/company/logicstic/entity/TripStop.java:49-64` |

**Khả dụng dữ liệu:** giao đúng giờ hiện có `Load.deliveredAt` và `Load.requestedDeliveryDate`. Mốc lấy hàng có `Load.requestedPickupDate` và `TripStop.arrivedAt`/appointment nhưng chưa có phép ghép xác nhận cho scoring. Số exception và completed load hiện có; cờ bất khả kháng, quan hệ detention với sự cố và lịch khách đổi sau điều phối chưa được chứng minh. Vì vậy các thành phần/loại trừ mới là [Unverified] về dữ liệu đầu vào, theo [Q-14](10-open-questions.md). Bằng chứng: `src/main/java/com/company/logicstic/entity/Load.java:100-111,204`; `src/main/java/com/company/logicstic/entity/TripStop.java:49-70`; `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:119-183`. Xem [thiết kế lưu cấu hình](../02-architecture/04-cross-cutting.md) và [Q-03](10-open-questions.md).
