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
| Detention | excessSeconds = max(dwellSeconds − freeMinutes×60,0); blockMinutes>0 làm tròn CEILING lên block; amount = chargedSeconds×hourlyRate/3600 | Timestamp đảo/âm bị từ chối; customer amount dùng INVOICE rounding, driver amount REPORT | `src/main/java/com/company/logicstic/service/cost/DetentionCalculator.java :: calculate` |
| On-time delivery | onTimePercent = onTime×100/eligible, scale 2; averageDelayMinutes = lateMillis/(eligible×60000), scale 2 | Mẫu số eligible=0 cần đọc nhánh no-data | `src/main/java/com/company/logicstic/service/calculation/OnTimeCalculator.java :: calculate` |
| Driver ranking [Implemented – công thức v1] | score = clamp(0..100, 0.4×OTD + 30×normalizedMiles + 30×normalizedRevenue − 2×exceptions); `BigDecimal`, HALF_UP 1 chữ số. Doanh thu = invoice có `countsAsRevenue`, đúng loại tiền của báo cáo, trừ hóa đơn ghi giảm | Fallback maxMiles=15000/maxRevenue=50000 khi không dương. Driver chưa giao đơn nào trong kỳ: `onTimePercent` và `score` để trống, `scoreMetric` = UNAVAILABLE / `INSUFFICIENT_DATA`. Công thức v2 đã chốt nhưng chưa triển khai. | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: score/revenueByTruck` |

Các báo cáo HTTP và DTO liên quan ở [02-api-catalog](../04-api/02-api-catalog.md). [Partial] Cần test fixture cho nhánh no-data/currency trên từng report.

## Công thức v2 – đã chốt, chưa triển khai (Q-03)

Trọng số, hạng A/B/C và việc chỉ tính sự cố do tài xế **đã chốt 16/12/2026** (Q-NV-16, BR-RPT-05 của [đặc tả v2.2](../NGHIEP_VU_DU_AN_v2.2.md)); **chưa triển khai**. Cửa sổ 30 ngày, tối thiểu 5 stop, giá trị ngưỡng, số chữ số thập phân và phép tính điểm sự cố không có trong v2.2, còn là đề xuất:

- Giao đúng giờ 60%, lấy hàng đúng giờ 25%, sự cố 15%. Điểm sự cố = max(0, 100 − 20 × số exception trên 10 load).
- Điểm tổng hợp dùng `BigDecimal`, 2 chữ số thập phân, `HALF_UP`. Thiếu dữ liệu một thành phần thì trả “Chưa đủ dữ liệu”, không chia lại trọng số ([Q-12](10-open-questions.md)).
- Hạng A khi điểm ≥ 85; B khi 70 ≤ điểm < 85; C khi điểm < 70. Cận dưới thuộc hạng tương ứng.
- Cửa sổ 30 ngày cuốn chiếu, tối thiểu 5 stop hoàn thành. Nếu chưa đủ, hiển thị “Chưa đủ dữ liệu”.
- Chỉ hiển thị; không đưa vào điều phối, lương hoặc thưởng. Loại trừ thời gian chờ đã tính detention, bất khả kháng có cờ và lịch khách đổi sau điều phối.

| Khía cạnh | As-is [Implemented – công thức v1] | To-be [Planned – công thức v2] | Bằng chứng code |
|---|---|---|---|
| Thành phần/trọng số | OTD 0.4, miles 0.3, revenue 0.3; trừ 2/exception | Giao 0.60, lấy 0.25, sự cố 0.15; sự cố theo exception/10 load | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: score`; `src/main/java/com/company/logicstic/dto/report/DriverRankingWeights.java` |
| Ngưỡng chuẩn hóa | maxMiles mặc định 15000, maxRevenue mặc định 50000 khi không dương | Không dùng miles/revenue | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: highest` |
| Precision | `BigDecimal`, score và OTD HALF_UP 1 chữ số | `BigDecimal`, HALF_UP 2 chữ số | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: score/item` |
| Cửa sổ và mẫu | Request nhận `from`/`to` tùy chọn; không có mặc định rolling 30 ngày hoặc ngưỡng 5 stop | Rolling 30 ngày, ≥ 5 stop hoàn thành | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: workByDriver` |
| Thiếu dữ liệu | Driver chưa giao đơn nào: không có OTD, không có điểm, xếp cuối; `completedLoads` đếm đơn, không phải stop | “Chưa đủ dữ liệu” khi thiếu một thành phần hoặc < 5 stop; không chia lại trọng số | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: score` |
| Hạng và tác dụng | `DriverRankingItem` có rank/score; không có A/B/C; chưa thấy dùng score trong điều phối/lương [Unverified] | A/B/C; chỉ hiển thị | `src/main/java/com/company/logicstic/dto/report/DriverRankingItem.java`; `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java :: withRanks` |
| Loại trừ | `LoadException` có type/reason, không thấy cờ bất khả kháng; `TripStop` có appointment/actual, `AccessorialCharge` có type; chưa thấy phép loại trừ nêu trên [Unverified] | Loại trừ ba trường hợp đã chọn | `src/main/java/com/company/logicstic/entity/LoadException.java:36-58`; `src/main/java/com/company/logicstic/entity/TripStop.java:49-64` |

**Khả dụng dữ liệu:** giao đúng giờ hiện có `Load.deliveredAt` và `Load.requestedDeliveryDate`. Mốc lấy hàng có `Load.requestedPickupDate` và `TripStop.arrivedAt`/appointment nhưng chưa có phép ghép xác nhận cho scoring. Số exception và completed load hiện có; cờ bất khả kháng, quan hệ detention với sự cố và lịch khách đổi sau điều phối chưa được chứng minh. Vì vậy các thành phần/loại trừ mới là [Unverified] về dữ liệu đầu vào, theo [Q-14](10-open-questions.md). Bằng chứng: `src/main/java/com/company/logicstic/entity/Load.java:100-111,204`; `src/main/java/com/company/logicstic/entity/TripStop.java:49-70`; `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java`. Xem [thiết kế lưu cấu hình](../02-architecture/04-cross-cutting.md) và [Q-03](10-open-questions.md).
