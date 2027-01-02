# Bộ dữ liệu demo: Vận tải Khuê Phong

Một hãng vận tải đường bộ tưởng tượng, trụ sở tại Phường Cát Lái, TP. Hồ Chí Minh: 12 xe, 16 tài xế, 12 khách hàng,
sáu tháng vận hành. Người, công ty, mã số thuế, email và số điện thoại đều do generator đặt ra. Cảng, khu công nghiệp,
đường, trạm dừng nghỉ, đơn vị hành chính, model xe, giá dầu và mức phí đường bộ là thật.

- Mốc thời gian ("hôm nay" của bộ dữ liệu): tham số `--anchor`, mặc định **2026-12-28**, lúc 17:00 giờ Việt Nam.
- DB đích: DB riêng có chữ `demo` trong tên, ví dụ `us_logisticsx_demo`.
- Dấu nhận biết duy nhất: `created_by = 'demo-seed-v2'`. Chữ người dùng nhìn thấy không có dấu này.
- UUID và số ngẫu nhiên có seed cố định: cùng mốc thì ra file giống hệt từng byte.

## Cách chạy

```bash
DEMO_SEED_CONFIRM=YES DEMO_TENANT_DB=us_logisticsx_demo ./scripts/seed-demo.sh
# Kết nối lấy từ DB_HOST, DB_PORT, DB_USERNAME, DB_PASSWORD trong .env
# (hoặc export các biến đó để ghi đè).
```

Script từ chối chạy khi:

- thiếu `DEMO_SEED_CONFIRM=YES`;
- tên DB không chứa `demo`;
- tên DB là `us_logisticsx`, `logisticsx`, `logisticsx-db-v2-dev`, `postgres`, hoặc chứa `e2e` / `prod`.

Seed chạy trong một transaction; lỗi giữa chừng thì rollback toàn bộ. Chạy lại lần hai không thêm dòng nào.

**DB đang chứa bản cũ (`demo-seed-v1`) hoặc bản v2 của mốc khác:** file seed dừng ngay ở câu lệnh đầu và không ghi gì.
Muốn thay thì chạy với `DEMO_SEED_REBUILD=YES`. Lệnh này truncate các bảng demo, vì trigger bảo vệ lịch sử tài chính
không cho xóa từng payment.

### Đổi mốc thời gian hoặc nội dung

```bash
python3 scripts/demo/generate_demo_seed.py --anchor 2027-01-20 src/main/resources/db/demo/seed-demo.sql
python3 scripts/demo/check_demo_seed.py --anchor 2027-01-20
```

Không sửa `seed-demo.sql` bằng tay: test `scripts/tests/test_demo_seed.py` so file trong git với kết quả của generator
ở mốc mặc định. Muốn đổi hẳn mốc trong git thì sửa `DEFAULT_ANCHOR`.

| File | Việc |
| --- | --- |
| `scripts/demo/generate_demo_seed.py` | ghi file SQL |
| `scripts/demo/demo_operations.py` | mô phỏng sáu tháng: chuyến, giờ giấc, chi phí |
| `scripts/demo/demo_master_data.py` | công ty, xe, tài xế, khách hàng, mặt hàng, tuyến |
| `scripts/demo/reference/*.json` | địa điểm, quãng đường, giá dầu, VAT, ngày lễ, phí đường bộ, biểu cước |
| `scripts/demo/refresh_places.py` | tra lại phường, tỉnh và quãng đường khi thêm địa điểm (cần mạng) |
| `scripts/demo/verify-demo.sql` | kiểm tra trong DB, sai là `RAISE EXCEPTION`; `seed-demo.sh` tự gọi |
| `scripts/demo/check_demo_seed.py` | kiểm tra những gì SQL không thấy, không cần DB |

## Bộ dữ liệu được dựng thế nào

Mỗi xe là một "nhân vật" có vị trí, giờ rảnh và quỹ giờ lái. Chuyến sau chỉ bắt đầu khi chuyến trước xong và từ đúng nơi
xe đang đứng, nên không thể có một xe ở hai chỗ. Từ chuyến xe mới suy ra đơn, điểm dừng, chi phí, hóa đơn.

### 1. Quy mô (mốc 2026-12-28)

| Bảng | Số dòng | | Bảng | Số dòng |
| --- | --- | --- | --- | --- |
| customers | 12 | | invoices / dòng | 306 / 315 |
| trucks | 12 | | payments (PENDING) | 184 |
| employees | 22 (16 tài xế) | | expenses | 1.432 |
| loads / load_items | 333 / 837 | | shipment_costs | 1.292 |
| trips / trip_stops | 217 / 2.196 | | documents | 319 |
| containers | 34 | | maintenance_records | 33 |
| load_exceptions | 29 | | terminals | 3 |

| Chỉ số | Giá trị |
| --- | --- |
| Doanh thu đã giao, sáu tháng | 5.325 triệu đồng; khách lớn nhất 31,0%, ba khách đầu 58,6% |
| Doanh thu theo tháng, 7 đến 12 | 781 / 767 / 878 / 961 / 1.056 / 881 triệu |
| Chi phí | 4.477 triệu: dầu 42,8%, lái xe 22,3%, phí đường bộ 13,4%, văn phòng 13,3%, bảo hiểm 3,7%, bảo dưỡng 2,7% |
| Lãi trước khấu hao | 15,9% doanh thu |
| Giao trễ | 25 trên 307 đơn (8,1%), đơn nào cũng có lý do và cách xử lý |
| Km có hàng | 93,8% |
| Chuyến | 81 hai chiều, 15 ghép đơn, 53 chạy rỗng từ 40% quãng đường |
| Lúc 17:00 ngày mốc | 5 chuyến đang chạy, 5 đơn chờ xếp xe, 1 xe sửa máy lạnh |

Số liệu đổi theo mốc nhưng vẫn nằm trong các khoảng mà `verify-demo.sql` kiểm tra. Đã seed và kiểm tra trong DB ở 10 mốc từ 2026-10-10 đến 2027-06-30,
và kiểm tra riêng file ở 14 mốc từ 2026-07-10 đến 2027-08-15.

### 2. Địa lý

68 địa điểm, mỗi điểm một tọa độ riêng nằm trong đúng khu công nghiệp, cảng hoặc trạm dừng nghỉ. Phường, xã, tỉnh theo
đơn vị hành chính sau 01/7/2025. Tên tỉnh viết không kèm "Tỉnh" hay "Thành phố", vì Đồng Nai và Bắc Ninh đã thành thành phố
trực thuộc trung ương trong năm 2026. Số lô, số đường trong khu công nghiệp là tự đặt.

### 3. Xe và tài xế

| Xe | Model | Tải trọng / toàn bộ (kg) | Lòng thùng hoặc sàn (mm) | Định mức có hàng / rỗng (lít/100 km) | Việc chính |
| --- | --- | --- | --- | --- | --- |
| KP-01, 02 | Isuzu FVM34WE4 mui bạt | 15.100 / 24.000 | 9.300 × 2.350 × 2.150 | 27 / 20 | thực phẩm, gạch, sợi Bắc – Nam |
| KP-03 | Isuzu FVM34WE4 thùng kín | 13.650 / 24.000 | 9.100 × 2.320 × 2.310 | 27 / 20 | thực phẩm, điện tử, mỹ phẩm |
| KP-04 | Hyundai New Mighty N250SL | 2.300 / 4.995 | 4.320 × 1.790 × 1.680 | 10,5 / 9 | ghép hàng siêu thị, nhận xe tháng 10 |
| KP-05, 06 | Hino FG8JT7A đông lạnh | 7.700 / 16.000 | 8.550 × 2.320 × 2.320 | 18 / 14 | sữa chiều đi, thủy sản chiều về |
| KP-07 | Isuzu NQR75ME4 đông lạnh | 5.350 / 9.500 | 5.570 × 2.050 × 2.020 | 14 / 11 | sữa, thủy sản Nha Trang |
| KP-08 | Hino FL8JW7A thùng lửng | 15.050 / 24.000 | 9.450 × 2.350 × 620 | 27 / 20 | thép |
| KP-09 | Howo Max 460, mooc sàn 40 feet | 30.800 / 47.300 | 12.396 × 2.495 | 34 / 25 | thép, chiều về cuộn cán nóng Dung Quất |
| KP-10, 11, 12 | Howo Max 460, mooc xương 40 feet | 28.000 / 47.300 | 12.231 × 2.480 | 34 / 25 | container; KP-11 và KP-12 mua trong kỳ |

Bảng `trucks` không có cột khối lượng toàn bộ và kích thước, nên hai số này nằm trong giấy kiểm định của từng xe
(bảng `documents`). Hạng bằng theo mục 17.3 của `docs/NGHIEP_VU_DU_AN_v2.2.md`: xe 4.995 kg cần C1, xe trên 7,5 tấn cần C,
đầu kéo cần CE hoặc FC cấp trước 2025. Bằng C, CE, FC có hạn 5 năm, C1 có hạn 10 năm.

### 4. Vận hành

Một chặng lái dài nhất 3,8 giờ, sau đó nghỉ ít nhất 15 phút. Xe đường dài Bắc – Nam có hai tài xế thay nhau. Mỗi tài xế lái không quá
10 giờ một ngày và 48 giờ một tuần; xe một tài xế nghỉ đêm. Kho nhận hàng ban ngày; cảng và chợ đầu mối làm cả ngày đêm.

Từ lúc lấy hàng xong đến lúc giao xong, HCM – Hà Nội thường mất 45 đến 55 giờ. Xe tới sau giờ kho đóng cửa thì sáng hôm sau mới dỡ, có đơn tới 69 giờ.
HCM – Đà Nẵng mất 21 đến 32 giờ khi có hai tài xế, 31 đến 50 giờ khi một tài xế; gặp sự cố thì tới 67 giờ.

### 5. Hàng hóa

Mỗi mặt hàng có khối lượng và thể tích một đơn vị cố định; số lượng được chọn vừa tải trọng và vừa thùng. `load_items.unit`
chỉ nhận PALLET, CARTON, PIECE, BAG, DRUM, CRATE, ROLL, OTHER, nên bó thép và kiện bông dùng `OTHER`, còn cách đóng gói ghi trong tên hàng.

### 6. Tiền

- **Cước** = biểu cước xe 15 tấn theo km × hệ số loại xe × 1,28 nếu là xe lạnh × 0,85 nếu chạy chiều Nam × điều chỉnh theo giá dầu
  × 1,04 vào mùa cao điểm (tháng 11 đến tháng 1) × dao động ±4%. Kết quả trung bình cho xe 15 tấn: HCM – Hà Nội 30,0 triệu, HCM – Đà Nẵng 22,7 triệu.
- **Dầu** = km × định mức × giá dầu DO 0,05S vùng 1 đúng giờ đổ. Giá đổi vào 15:00 ngày điều hành.
- **Phí đường bộ** cộng từng trạm và cao tốc xe đi qua, theo nhóm xe; cao tốc nào bắt đầu thu ngày nào thì tính từ ngày đó.
  HCM – Hà Nội một chiều: 3,77 triệu cho nhóm 4 và 6,02 triệu cho nhóm 5.
- **VAT** theo ngày xuất hóa đơn: 8% tới hết 31/12/2026, 10% từ 01/01/2027.

### 7 và 8. Biến động và câu chữ

Giờ lấy hàng, thời gian làm hàng, tốc độ và cước đều dao động. Chủ nhật có khoảng 13% số đơn của ngày thường, ngày lễ khoảng 17%.
Ghi chú viết theo giọng điều phối viên.

## Nguồn tra cứu (ngày tra: 2026-12-28)

| Dữ liệu | Nguồn |
| --- | --- |
| Tọa độ, phường, tỉnh | OpenStreetMap (Nominatim); KCN Phố Nối A đối chiếu [cafeland.vn](https://cafeland.vn/du-an/khu-cong-nghiep-pho-noi-a-hung-yen-6276.html). Mã bưu chính thiếu trên OSM lấy mã cấp tỉnh: **ước lượng** |
| Quãng đường | OSRM, tuyến ven biển qua các trạm dừng nghỉ: HCM – Hà Nội 1.720 km, HCM – Đà Nẵng 933 km |
| Giá dầu tháng 7 và 8 | [congthuong.vn 1/7](https://congthuong.vn/giu-nguyen-gia-dau-diesel-va-mazut-tu-0h-ngay-1-7-2026-463504.html), [suckhoedoisong.vn 30/7](https://giadinh.suckhoedoisong.vn/hom-nay-30-7-2026-gia-xang-dau-trong-nuoc-co-su-thay-doi-lon-172260730163932771.htm), [vietnambiz.vn 13/8](https://vietnambiz.vn/gia-xang-va-dau-diesel-tiep-da-giam-tu-chieu-138-2026813145114791.htm), [nhandan.vn 27/8](https://nhandan.vn/gia-xang-dau-dong-loat-giam-tu-15-gio-ngay-278-post984875.html) |
| Giá dầu tháng 9 và 10 | [congthuong.vn 3/9](https://congthuong.vn/dau-diesel-va-dau-mazut-dong-loat-giam-gia-trong-ky-dieu-hanh-ngay-3-9-471453.html), [congthuong.vn 24/9](https://congthuong.vn/sau-ky-dieu-hanh-ngay-24-9-gia-xang-dau-viet-nam-van-thap-hon-cac-nuoc-lan-can-474346.html), [vietstock.vn 1/10](https://vietstock.vn/2026/10/gia-xang-e10-tang-hon-1000-donglit-gia-dau-diesel-giam-34-1500199.htm), [vietnamplus.vn 8/10](https://www.vietnamplus.vn/gia-xang-len-nguong-28254-dong-dau-diesel-giam-con-29128-dong-moi-lit-post1140757.vnp), [congthuong.vn 15/10](https://congthuong.vn/tu-15-gio-ngay-15-10-gia-xang-dong-loat-giam-sau-xang-e10-con-27-029-dong-lit-477012.html), [petrotimes.vn 29/10](https://petrotimes.vn/gia-xang-dau-dong-loat-tang-diesel-vuot-30-000-dong-lit-747274.html) |
| Giá dầu tháng 11 và 12 | [sggp.org.vn 12/11](https://www.sggp.org.vn/tu-15-gio-ngay-12-11-gia-xang-dau-dong-loat-giam-manh-post881427.html), [techz.vn 26/11](https://www.techz.vn/210-1126-5-gia-xang-dau-hom-nay-chieu-27-11-cap-nhat-bang-gia-petrolimex-mot-mat-hang-giam-hon-1500-dong-lit-ylt718778.html), [dantri.com.vn 17/12](https://dantri.com.vn/kinh-doanh/gia-dau-diesel-da-giam-hon-8000-donglit-chi-sau-8-phien-dieu-chinh-20261218002041652.htm), [doanhnghiepkinhtexanh.vn 24/12](https://doanhnghiepkinhtexanh.vn/gia-xang-dau-hom-nay-26122026-e5-ron92-giu-17900-donglit-a58161.html) |
| Giá dầu suy ra | Kỳ 2/7, 6/8, 5/11, 3/12 tính từ mức tăng giảm công bố; 19/11 và 26/11 lấy giá Petrolimex; trước 1/7 dùng một mức chung; sau 24/12/2026 giữ giá cuối: **ước lượng** |
| VAT | Nghị định 174/2025/NĐ-CP: [KPMG](https://assets.kpmg.com/content/dam/kpmg/vn/pdf/2025/07/decree-174-extending-vat-reduction-to-2026-vi.pdf), [baophapluat.vn](https://baophapluat.vn/giam-thue-gtgt-tu-10-xuong-8-het-han-ngay-31-12-2026-luu-y-6-nhom-loai-tru-va-quy-tac-xuat-hoa-don.html). Chưa thấy văn bản gia hạn sang 2027 |
| Phí cao tốc | [baolamdong.vn](https://baolamdong.vn/bieu-phi-5-tuyen-cao-toc-bac-nam-tu-13-phan-thiet-dau-giay-co-muc-thu-cao-nhat-426367.html), [bisonic.vn](https://www.bisonic.vn/bang-phi-duong-bo-5-tuyen-cao-toc-bac-nam-moi-nhat-2026/). Đoạn không có biểu phí: số km × mức của Nghị định 130/2024/NĐ-CP, **ước lượng** |
| Phí trạm BOT | [projectshipping.vn](https://projectshipping.vn/phi-tram-thu-phi-xe-container/) (hóa đơn VETC nhóm 5), [xemiennam.vn](https://xemiennam.vn/danh-sach-tram-thu-phi-duong-bo-tu-bac-vao-nam/). Nhóm 1 đến 4 tính theo tỷ lệ: **ước lượng**. Căn cứ từng dòng nằm ở trường `basis` trong `prices.json` |
| Cước | [chuyennha247.vn](https://chuyennha247.vn/cuoc-van-chuyen-sai-gon-da-nang-2026/), [vantaihungvuong.com](https://vantaihungvuong.com/bang-gia-cuoc-van-chuyen-sai-gon-da-nang-2026-chi-tiet-minh-bach.html), [vanchuyendh.com](https://vanchuyendh.com/xe-tai-sai-gon-ha-noi), [xetaichohangvn.com](https://xetaichohangvn.com/). Các mốc km ở giữa và hệ số loại xe nội suy: **ước lượng** |
| Thông số xe | Trang đại lý: [FVM34WE4](https://isuzu-daithinh.com.vn/isuzu-fvm34we4-thung-mui-bat), [FG8JT7A](https://hinolexim.com.vn/san-pham/xe-tai-8-tan-dong-lanh-hino-fg8jt7a/), [FL8JW7A](https://hinongocthanh.com.vn/san-pham/hino-500-series/hino-fl/hino-fl8jw7a-thung-lung-15-tan/), [N250SL](https://hyundaiyenmy.vn/san-pham/hyundai-new-mighty-n250sl-thung-kin), [Howo Max 460](https://howohanoi.com/gia-xe-dau-keo-howo-max-460/), [mooc xương CIMC](https://xetaithuyvu.vn/so-mi-ro-mooc-xuong-cimc-40-feet-3-truc.html), [mooc sàn CIMC](https://xethuongmai.vn/mooc-san-3-truc-40-feet-cimc). Tải trọng đổi vài trăm kg theo cách đóng thùng. Định mức dầu: **ước lượng** |
| Đầu số điện thoại | Mã 60 đến 64 ở trạng thái "Dự phòng": [VBHN 04/VBHN-BTTTT](https://caselaw.vn/van-ban-phap-luat/401953-van-ban-hop-nhat-so-04-vbhn-btttt-ngay-31-03-2022-cua-bo-truong-bo-thong-tin-va-truyen-thong-hop-nhat-thong-tu-ve-quy-hoach-kho-so-vien-thong) |
| Lương, khoán chuyến, bảo hiểm, thuê bãi, sửa chữa, bốc xếp | Không tìm được nguồn công khai đủ chi tiết: **ước lượng** |

Tên 12 khách hàng và tên hãng xe đã được tìm trên mạng, chưa thấy công ty thật nào trùng.

## Hạn chế có chủ đích

1. **Payment chỉ ở PENDING** vì `guard_payment_command_state` chặn mọi trạng thái khác. Hệ quả: hóa đơn nào cũng còn nợ,
   tuổi nợ và DSO cao hơn thực tế.
2. **Xe chạy ngắn ít việc hơn đời thật.** 350 đơn chia cho 12 xe trong sáu tháng không đủ cho xe chạy hằng ngày: ba xe tải Bắc – Nam ở trên
   đường 61 đến 67 ngày, nhưng KP-04 và KP-07 chỉ 11 và 19 ngày. Muốn sát hơn cần khoảng 600 đến 700 đơn.
3. Chưa có khấu hao xe, lãi vay và phí bảo trì đường bộ, nên phần lãi ở trên là trước các khoản này. Giờ cấm tải trong nội thành chưa được mô phỏng.
4. Biển số, số khung và mã chủ container `KQHU` đúng định dạng thật nên không loại trừ được trùng ngẫu nhiên. Mã số thuế luôn sai số kiểm tra.
5. Tài liệu chỉ có thông tin mô tả, không có file đính kèm. Không có kỳ lương và quyết toán.
6. **Không có tài khoản đăng nhập.** Bộ dữ liệu tạo nhân viên `admin@khuephong.example`, `ketoan@…`, `dieuphoi@…` và vai trò tương ứng.
   Muốn đăng nhập bằng Lark thật thì chạy `scripts/demo/link-lark-login.sql`.
7. Số hóa đơn là bigint identity nên có dạng 20260001, không có dạng `INV-2026-0001`.
8. `DRIVER_PAY` và `INSURANCE` nằm ngoài danh mục loại chi phí của ứng dụng nhưng báo cáo vẫn đọc được.

## CẦN QUYẾT ĐỊNH

| Việc | Đang chọn (an toàn nhất) | Lựa chọn khác |
| --- | --- | --- |
| Hóa đơn nào cũng chưa thu tiền | Giữ PENDING, không lách trigger | Duyệt thanh toán qua API sau khi seed, để nghiệp vụ tự sinh trạng thái |
| Số đơn cho 12 xe | Giữ trong 250 đến 350 theo yêu cầu | Tăng lên 600 đến 700 đơn, hoặc giảm còn 8 xe |
| VAT từ 01/01/2027 | 10%, vì Nghị định 174 hết hiệu lực | Sửa một dòng trong `prices.json` nếu có văn bản gia hạn |
| DB demo đang chứa bản v1 | Không đụng tới, seed tự dừng | Bạn chạy `DEMO_SEED_REBUILD=YES` khi muốn thay |

## Trạng thái môi trường ngày 2026-11-14 (ghi lại từ bộ `demo-seed-v1`)

- Toàn bộ bảng `public` (trừ `flyway_schema_history`) của **cả hai** DB
  `us_logisticsx` và `us_logisticsx_demo` đã được truncate, sau đó seed lại cùng
  một bộ dữ liệu dưới đây. Hai DB hiện có nội dung giống nhau.
- Backup trước khi xoá (`pg_dump -Fc`):
  - `/home/vumoi/db-backups/us_logisticsx-20261114-184044.dump`
  - `/home/vumoi/db-backups/us_logisticsx_demo-20261114-184044.dump`
- `us_logisticsx` được nâng Flyway **V53 → V62** trước khi seed. Image
  `logisticsx-api:local` phải build lại từ HEAD: bản cũ vẫn chờ cột
  `payments.tenant_id` (đã bị drop ở V59) nên Hibernate schema-validation fail.
- `.env` (gitignored) đặt `DB_NAME=us_logisticsx`, `DB_USERNAME`, `DB_PASSWORD`;
  `docker-compose.yml` tự đổi sang `POSTGRES_*` cho image postgres nên
  `docker compose up -d` chạy bằng một lệnh, không cần export biến.
- **Đăng nhập Lark:** seed chỉ tạo employee hư cấu nên tài khoản Lark thật không có
  dòng `lark_user_mappings` và `EmployeeIdentityService.resolveEmployee` từ chối callback
  (`employeeNotLinked`). Đã liên kết lại tài khoản vận hành bằng
  `scripts/demo/link-lark-login.sql` (tham số `lark_email`, `open_id`, `union_id`,
  `lark_user_id`, `employee_email`; giá trị thật **không** lưu trong git) trỏ tới
  employee ADMIN của seed. Script idempotent theo `open_id`, không tạo bypass đăng nhập.
- `.env` (gitignored) đặt `LARK_ENABLED=true`. Compose mặc định
  `LARK_ENABLED=false`; nếu container bị tạo lại mà thiếu biến này thì mọi request
  có `Authorization: Bearer ...` trả **503 LARK_DISABLED** (kể cả với token hợp lệ),
  vì `InternalTokenService.validateInternalToken` chặn trước khi parse JWT.
- **Health contract:** `/api/health` (readiness) trả về cùng bộ field và cùng giá
  trị với liveness: `application`, `profiles`, `database` ∈ {`enabled`, `disabled`},
  `status`. Frontend cần đủ bốn field với `status === "UP"`
  (`src/config/healthProbe.ts`) **và** `database === "enabled"`
  (`src/config/bootstrapState.ts`) mới mở route nghiệp vụ; trước đây readiness chỉ
  trả `{status, database}` và `database: "UP"` nên UI báo "API đã phản hồi nhưng
  không báo trạng thái hoạt động bình thường" dù HTTP 200. Readiness vẫn probe DB
  thật và trả 503 + `status: DOWN` khi mất kết nối. Hợp đồng được pin bằng
  `src/test/java/com/company/logicstic/controller/system/HealthControllerTest.java`.
- 4 trigger test gắn thủ công vào `us_logisticsx` bằng `scripts/seed_trip_stops.sql`
  (`trg_trip_auto_seed_stops`, `trg_trip_driver_assign_auto_fill`,
  `trg_deactivate_prior_policies`, `trg_deactivate_prior_driver_policies`) đã bị
  drop — chúng tự chèn stop Los Angeles/San Francisco, `shipment_costs` USD, một
  expense PENDING và một BOL test mỗi lần insert trip.
