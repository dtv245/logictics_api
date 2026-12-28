"""Hand-written master data of the demo dataset: people, trucks, customers, goods and lanes.

People, companies, tax codes and phone numbers are invented. Truck figures come from dealer
sheets; docs/demo/demo-dataset.md lists the sources. Ports, industrial parks and roads are real.
"""
from __future__ import annotations

from dataclasses import dataclass

CARRIER = "Vận tải Khuê Phong"
CARRIER_DOMAIN = "khuephong.example"

ROLES = [
    ("ADMIN", "Quản trị hệ thống", "MODULE", "ALL"),
    ("ACCOUNTANT", "Kế toán", "MODULE", "FINANCE"),
    ("DISPATCHER", "Điều phối", "MODULE", "OPERATIONS"),
    ("PAYROLL_MANAGER", "Quản lý lương", "MODULE", "PAYROLL"),
    ("OPERATIONS_MANAGER", "Giám đốc vận hành", "MODULE", "OPERATIONS"),
    ("CUSTOMER_SERVICE", "Chăm sóc khách hàng", "MODULE", "CRM"),
    ("DRIVER", "Tài xế", "MODULE", "DRIVER_SELF_SERVICE"),
]

OFFICE = [
    # key, first, last, mailbox, role, monthly salary, joined
    ("admin", "Nguyễn Quốc", "Bảo", "admin", "ADMIN", 22_000_000, "2021-03-01"),
    ("accountant", "Trần Thu", "Hà", "ketoan", "ACCOUNTANT", 13_000_000, "2021-05-10"),
    ("dispatcher", "Lê Minh", "Khoa", "dieuphoi", "DISPATCHER", 13_500_000, "2022-02-14"),
    ("payroll", "Phạm Ngọc", "Lan", "luong", "PAYROLL_MANAGER", 12_000_000, "2022-08-01"),
    ("ops", "Võ Đức", "Thịnh", "vanhanh", "OPERATIONS_MANAGER", 20_000_000, "2021-04-05"),
    ("cskh", "Đặng Thị", "Mai", "cskh", "CUSTOMER_SERVICE", 7_800_000, "2024-05-06"),
]


@dataclass(frozen=True)
class Driver:
    key: str
    first: str
    last: str
    born: str
    hometown: str
    joined: str
    base_salary: int
    licence_age_days: int  # how long before the anchor the licence was issued


DRIVERS = [
    Driver("d01", "Nguyễn Văn", "Hùng", "1982-04-12", "Nghệ An", "2021-06-10", 7_500_000, 388),
    Driver("d02", "Trần Văn", "Nam", "1985-09-03", "Ninh Bình", "2021-09-01", 7_500_000, 1_472),
    Driver("d03", "Lê Quốc", "Cường", "1980-11-25", "Thanh Hóa", "2022-03-15", 7_500_000, 936),
    Driver("d04", "Phạm Văn", "Tú", "1994-06-18", "Tây Ninh", "2024-06-03", 6_200_000, 611),
    Driver("d05", "Hoàng Minh", "Sơn", "1987-01-30", "Quảng Ngãi", "2022-08-12", 7_200_000, 1_203),
    Driver("d06", "Vũ Đình", "Phúc", "1990-03-22", "Hải Phòng", "2023-01-09", 7_000_000, 254),
    Driver("d07", "Nguyễn Công", "Thành", "1984-07-07", "Gia Lai", "2023-02-20", 6_800_000, 1_655),
    Driver("d08", "Trần Đình", "Trung", "1989-12-11", "Đồng Nai", "2023-04-03", 6_800_000, 797),
    Driver("d09", "Lê Văn", "Dũng", "1983-05-05", "Hà Tĩnh", "2022-07-15", 7_800_000, 1_318),
    Driver("d10", "Phạm Minh", "Hải", "1986-08-28", "Đắk Lắk", "2022-10-03", 7_800_000, 502),
    Driver("d11", "Bùi Văn", "Long", "1981-02-14", "Quảng Trị", "2024-01-08", 7_800_000, 1_790),
    Driver("d12", "Đỗ Văn", "Khánh", "1988-10-09", "Hải Phòng", "2025-03-10", 7_800_000, 676),
    Driver("d13", "Trương Văn", "Lợi", "1991-01-17", "Đà Nẵng", "2024-09-16", 6_800_000, 1_131),
    Driver("d14", "Ngô Quang", "Vinh", "1992-07-26", "Ninh Bình", "2024-11-04", 6_800_000, 1_064),
    Driver("d15", "Huỳnh Tấn", "Đạt", "1993-03-08", "Đồng Tháp", "2025-02-17", 6_800_000, 559),
    Driver("d16", "Cao Xuân", "Thắng", "1990-11-30", "Huế", "2025-05-05", 6_800_000, 871),
]


@dataclass(frozen=True)
class Truck:
    key: str
    number: str
    kind: str          # vocabulary value of trucks.type
    freight_class: str  # key of freight.truck_factor in prices.json
    make: str
    model: str
    year: int
    plate: str
    trailer_plate: str | None
    payload_kg: int
    gross_kg: int      # whole combination for a tractor
    body_mm: tuple[int, int, int]
    body_note: str
    toll_group: int
    litres_loaded: float  # per 100 km
    litres_empty: float
    tank_litres: int
    depot: str
    drivers: tuple[str, ...]
    odometer_km: int
    gap_days: tuple[float, float]  # idle time between two cycles
    starts_day: int    # day of the window on which the truck begins to work
    cycles: tuple      # (weight, ((shape, (lane, ...)), ...))

    @property
    def body_m3(self) -> float:
        length, width, height = self.body_mm
        return length * width * height / 1e9

    @property
    def is_tractor(self) -> bool:
        return self.trailer_plate is not None


NORTH_SOUTH = (
    (36, (("single", ("food_hn",)), ("single", ("tile_hcm",)))),
    (38, (("single", ("food_hn",)), ("single", ("food_back",)))),
    (6, (("single", ("food_hn",)), ("single", ("tile_dn",)), ("single", ("textile_box",)))),
    (10, (("round", ("food_dn", "textile_box")),)),
    (10, (("round", ("food_ct", "agri_box")),)),
)

TRUCKS = [
    Truck("t01", "KP-01", "BOX_TRUCK", "box_15t", "Isuzu", "FVM34WE4 thùng mui bạt", 2021, "51C-812.36", None,
          15_100, 24_000, (9_300, 2_350, 2_150), "thùng mui bạt", 4, 27, 20, 380,
          "depot_hcm", ("d01", "d13"), 412_380, (3.6, 6.4), 0, NORTH_SOUTH),
    Truck("t02", "KP-02", "BOX_TRUCK", "box_15t", "Isuzu", "FVM34WE4 thùng mui bạt", 2022, "51C-905.71", None,
          15_100, 24_000, (9_300, 2_350, 2_150), "thùng mui bạt", 4, 27, 20, 380,
          "depot_hcm", ("d02", "d14"), 331_640, (3.6, 6.6), 3, NORTH_SOUTH),
    Truck("t03", "KP-03", "BOX_TRUCK", "box_15t", "Isuzu", "FVM34WE4 thùng kín", 2022, "51D-147.28", None,
          13_650, 24_000, (9_100, 2_320, 2_310), "thùng kín", 4, 27, 20, 380,
          "depot_hcm", ("d03", "d16"), 298_115, (3.4, 6.2), 5, (
              (28, (("single", ("food_hn",)), ("single", ("elec_tt",)))),
              (20, (("single", ("food_hn",)), ("single", ("elec_lt",)))),
              (34, (("single", ("food_hn",)), ("single", ("food_back",)))),
              (10, (("single", ("cosm_hn",)), ("single", ("elec_tt",)))),
              (8, (("round", ("cosm_dn", "textile_box")),)))),
    Truck("t04", "KP-04", "BOX_TRUCK", "box_2t", "Hyundai", "New Mighty N250SL thùng kín", 2026, "51D-906.54", None,
          2_300, 4_995, (4_320, 1_790, 1_680), "thùng kín", 2, 10.5, 9, 90,
          "depot_hcm", ("d04",), 640, (2.8, 5.6), 92, (
              (30, (("share", ("retail_lh", "retail_mt")),)),
              (26, (("share", ("retail_mt", "retail_ct")),)),
              (24, (("share", ("retail_lh", "retail_mt", "retail_ct")),)),
              (20, (("single", ("retail_dna",)),)))),
    Truck("t05", "KP-05", "REEFER", "reefer_8t", "Hino", "FG8JT7A thùng đông lạnh", 2022, "51C-934.02", None,
          7_700, 16_000, (8_550, 2_320, 2_320), "thùng đông lạnh", 3, 18, 14, 190,
          "depot_hcm", ("d05", "d15"), 287_930, (6.2, 9.8), 2, (
              (60, (("round", ("dairy_dn", "sea_dn")),)),
              (40, (("round", ("dairy_dn", "sea_dn_port")),)))),
    Truck("t06", "KP-06", "REEFER", "reefer_8t", "Hino", "FG8JT7A thùng đông lạnh", 2023, "51D-318.95", None,
          7_700, 16_000, (8_550, 2_320, 2_320), "thùng đông lạnh", 3, 18, 14, 190,
          "depot_hcm", ("d06",), 174_505, (6.8, 11.0), 4, (
              (40, (("round", ("dairy_dn", "sea_dn")),)),
              (32, (("round", ("dairy_vl", "sea_ct")),)),
              (18, (("round", ("dairy_mt", "sea_ct_port")),)),
              (12, (("single", ("dairy_mt",)),)))),
    Truck("t07", "KP-07", "REEFER", "reefer_5t", "Isuzu", "NQR75ME4 thùng đông lạnh", 2021, "51C-778.43", None,
          5_350, 9_500, (5_570, 2_050, 2_020), "thùng đông lạnh", 3, 14, 11, 95,
          "depot_hcm", ("d07",), 246_880, (7.0, 11.4), 2, (
              (58, (("round", ("dairy_nt", "sea_nt")),)),
              (26, (("single", ("dairy_dna",)),)),
              (16, (("single", ("dairy_mt",)),)))),
    Truck("t08", "KP-08", "FLATBED", "flat_15t", "Hino", "FL8JW7A thùng lửng", 2020, "51C-690.17", None,
          15_050, 24_000, (9_450, 2_350, 620), "thùng lửng", 4, 27, 20, 200,
          "depot_hcm", ("d08",), 358_210, (7.2, 11.0), 1, (
              (44, (("round", ("steel_dn15", "coil_15")),)),
              (12, (("single", ("steel_vsip",)),)),
              (18, (("single", ("steel_ct15",)),)),
              (18, (("share", ("steel_hp_part", "steel_td_part")),)))),
    Truck("t09", "KP-09", "FLATBED", "flat_combo", "Howo", "Max 460 kéo mooc sàn 40 feet", 2023, "50H-215.60",
          "51R-347.18", 30_800, 47_300, (12_396, 2_495, 0), "mooc sàn", 5, 34, 25, 400,
          "depot_hcm", ("d09",), 142_760, (6.0, 9.4), 3, (
              (42, (("round", ("steel_dn28", "coil_28")),)),
              (24, (("single", ("steel_ct28",)),)),
              (12, (("single", ("steel_td28",)),)),
              (12, (("single", ("steel_vsip28",)),)))),
    Truck("t10", "KP-10", "SEMI_TRUCK", "container", "Howo", "Max 460 kéo mooc xương 40 feet", 2022, "50H-162.94",
          "51R-288.05", 28_000, 47_300, (12_231, 2_480, 0), "mooc xương", 5, 34, 25, 600,
          "depot_hcm", ("d10",), 228_450, (6.8, 10.6), 0, (
              (62, (("round", ("wood_in", "wood_out")),)),
              (22, (("single", ("agri_ct",)),)),
              (8, (("single", ("plastic_hp",)),)),
              (8, (("single", ("wood_bd",)),)))),
    Truck("t11", "KP-11", "SEMI_TRUCK", "container", "Howo", "Max 460 kéo mooc xương 40 feet", 2026, "50H-407.33",
          "51R-512.76", 28_000, 47_300, (12_231, 2_480, 0), "mooc xương", 5, 34, 25, 600,
          "depot_hcm", ("d11",), 1_240, (5.6, 9.2), 70, (
              (46, (("round", ("textile_in", "textile_out")),)),
              (24, (("single", ("agri_mt",)),)),
              (16, (("single", ("plastic_nt",)),)),
              (14, (("single", ("wood_bd",)),)))),
    Truck("t12", "KP-12", "SEMI_TRUCK", "container", "Howo", "Max 460 kéo mooc xương 40 feet", 2026, "15H-058.21",
          "15R-164.39", 28_000, 47_300, (12_231, 2_480, 0), "mooc xương", 5, 34, 25, 600,
          "depot_hph", ("d12",), 860, (5.0, 8.4), 96, (
              (58, (("round", ("textile_in_hp", "textile_out_hp")),)),
              (18, (("round", ("plastic_hy", "tile_exp")),)),
              (12, (("single", ("plastic_td",)),)),
              (12, (("single", ("elec_exp",)),)))),
]


# These trucks do not stand idle on the anchor day if their drivers are rested.
ON_THE_ROAD_TODAY = ("t02", "t03", "t05", "t09", "t11")


@dataclass(frozen=True)
class Customer:
    key: str
    code: str
    name: str
    short: str
    industry: str
    domain: str
    contact: str
    site: str      # place whose address is the head office
    tax_office: str  # first four digits of the tax code; the first two stand for the province before the merger
    terms: int
    since: str
    notes: str


CUSTOMERS = [
    Customer("food", "TUONGLAC", "Công ty TNHH Thực phẩm Tường Lạc", "Tường Lạc", "thực phẩm đóng gói",
             "tuonglac.example", "Bùi Thị Hồng Nhung", "food_wh", "0317", 45, "2021-07-05",
             "Khách lớn nhất, chạy đều tuyến Bắc – Nam. Hàng thùng carton, không xếp chồng quá 8 lớp."),
    Customer("dairy", "DONGKHUE", "Công ty CP Sữa Đồng Khuê", "Sữa Đồng Khuê", "sữa và chế phẩm lạnh",
             "dongkhue.example", "Lý Hoàng Phương", "dairy_wh", "3703", 30, "2022-02-21",
             "Xe phải chạy lạnh trước 45 phút, giữ 2–6 độ C. In nhiệt độ kèm biên bản giao nhận."),
    Customer("steel", "HUNGTRACH", "Công ty CP Thép Hưng Trạch Nam", "Thép Hưng Trạch Nam", "thép xây dựng",
             "hungtrachnam.example", "Tạ Quang Hiển", "steel_wh", "3502", 60, "2021-10-11",
             "Lấy hàng theo phiếu cân. Tài xế mang giày bảo hộ, chằng tối thiểu 4 dây xích."),
    Customer("electronics", "KHAQUANG", "Công ty CP Điện tử Kha Quang", "Kha Quang", "linh kiện và thiết bị điện tử",
             "khaquang.example", "Mạc Thùy Dương", "elec_bn", "2301", 45, "2023-03-06",
             "Hàng giá trị cao, kẹp chì tại nhà máy, không mở thùng dọc đường."),
    Customer("retail", "VANNHU", "Công ty TNHH Siêu thị Vạn Nhu", "Vạn Nhu", "chuỗi siêu thị",
             "vannhu.example", "Đoàn Gia Hân", "retail_dc", "3702", 30, "2023-09-18",
             "Giao nhiều điểm trong ngày, mỗi kho ký một biên bản riêng."),
    Customer("agri", "PHUSALANH", "Công ty CP Nông sản Phù Sa Lành", "Phù Sa Lành", "gạo xuất khẩu",
             "phusalanh.example", "Lâm Hữu Nghĩa", "agri_ct", "1801", 30, "2022-05-16",
             "Gạo bao 50 kg, container phải sạch và khô. Cắt máng tính theo lịch tàu tại Cát Lái."),
    Customer("seafood", "HAIKHUE", "Công ty CP Thủy sản Hải Khuê", "Hải Khuê", "thủy sản đông lạnh",
             "haikhue.example", "Phan Thị Diễm", "sea_ct", "1802", 30, "2023-01-09",
             "Hàng đông âm 18 độ C, kiểm nhiệt độ lúc nhận và lúc giao."),
    Customer("wood", "MOCKIENTHANH", "Công ty TNHH Gỗ Mộc Kiên Thành", "Mộc Kiên Thành", "đồ gỗ xuất khẩu",
             "mockienthanh.example", "Trịnh Văn Sáng", "wood_qn", "4101", 45, "2023-06-12",
             "Chiều ra chở gỗ nguyên liệu nhập, chiều vào chở hàng thành phẩm về cảng."),
    Customer("tile", "THACHKHUE", "Công ty CP Gạch men Thạch Khuê", "Thạch Khuê", "gạch ốp lát",
             "thachkhue.example", "Đào Mạnh Tiến", "tile_hy", "0901", 45, "2022-11-07",
             "Hàng dễ vỡ, xếp sát vách và chèn pallet gỗ. Vỡ dưới 0,3% thì hai bên tự xử lý."),
    Customer("textile", "TOHALAM", "Công ty CP Dệt may Tơ Hạ Lam", "Tơ Hạ Lam", "sợi và dệt may",
             "tohalam.example", "Hồ Thị Quỳnh Như", "textile_hue", "3301", 45, "2024-03-25",
             "Tránh ướt tuyệt đối. Kiểm tra bạt và gioăng cửa trước khi lên hàng."),
    Customer("plastics", "DAIKHOANAM", "Công ty TNHH Nhựa Kỹ thuật Đại Khoa Nam", "Đại Khoa Nam", "hạt nhựa kỹ thuật",
             "daikhoanam.example", "Vương Đình Quý", "plastic_hp", "0318", 30, "2024-08-19",
             "Hạt nhựa bao 25 kg đóng container. Trả vỏ rỗng trong 5 ngày kể từ khi lấy."),
    Customer("cosmetics", "DALYVIEN", "Công ty TNHH Hóa mỹ phẩm Dạ Lý Viên", "Dạ Lý Viên", "hóa mỹ phẩm",
             "dalyvien.example", "Kiều Thanh Trúc", "cosm_wh", "0316", 45, "2024-10-14",
             "Không ghép với thực phẩm. Kho Đà Nẵng nhận hàng đến 17 giờ."),
]

# sku -> description, unit, kilograms per unit, cubic metres per unit
GOODS = {
    "food": [
        ("TL-MG30", "Mì gói vị tôm chua cay, thùng 30 gói", "CARTON", 2.7, 0.0165),
        ("TL-NM12", "Nước mắm 40 độ đạm, thùng 12 chai 500 ml", "CARTON", 10.8, 0.0170),
        ("TL-DA12", "Dầu ăn đậu nành, thùng 12 chai 1 lít", "CARTON", 11.6, 0.0185),
        ("TL-NT24", "Nước tương đậm đặc, thùng 24 chai 500 ml", "CARTON", 15.2, 0.0270),
        ("TL-BC50", "Bột canh i-ốt, thùng 50 gói 190 g", "CARTON", 10.1, 0.0140),
    ],
    "dairy": [
        ("DK-SC48", "Sữa chua có đường, thùng 48 hộp 100 g", "CARTON", 5.4, 0.0105),
        ("DK-ST12", "Sữa tươi thanh trùng, thùng 12 hộp 900 ml", "CARTON", 11.8, 0.0165),
        ("DK-PM40", "Phô mai lát, thùng 40 gói 200 g", "CARTON", 8.7, 0.0180),
        ("DK-BN20", "Bơ lạt, thùng 20 khối 227 g", "CARTON", 4.9, 0.0075),
    ],
    "steel_short": [  # fits a 9.45 m bed
        ("HT-CMK", "Thép cuộn mạ kẽm 0,45 mm, cuộn 4,6 tấn", "ROLL", 4_600, 0.95),
        ("HT-HV48", "Thép hộp vuông 40×40 dài 6 m, bó 100 cây", "OTHER", 1_410, 1.05),
        ("HT-TA10", "Thép tấm 10 mm khổ 1,5×6 m", "PIECE", 706.5, 0.09),
        ("HT-ON60", "Thép ống D60 dài 6 m, bó 61 cây", "OTHER", 1_190, 1.30),
    ],
    "steel_long": [  # needs the 12.4 m trailer
        ("HT-D16", "Thép cây D16 CB400-V dài 11,7 m, bó 1,9 tấn", "OTHER", 1_900, 0.42),
        ("HT-D20", "Thép cây D20 CB400-V dài 11,7 m, bó 2 tấn", "OTHER", 2_020, 0.44),
        ("HT-H200", "Thép hình H200×200 dài 12 m", "PIECE", 598.8, 0.48),
        ("HT-CCN", "Thép cuộn cán nóng, cuộn 9,2 tấn", "ROLL", 9_200, 1.75),
    ],
    "steel_coil_small": [
        ("HT-CN7", "Thép cuộn cán nóng, cuộn 7,2 tấn", "ROLL", 7_200, 1.40),
    ],
    "steel_coil_large": [
        ("HT-CCN", "Thép cuộn cán nóng, cuộn 9,2 tấn", "ROLL", 9_200, 1.75),
    ],
    "electronics": [
        ("KQ-MI10", "Máy in laser văn phòng, thùng 1 máy", "CARTON", 9.6, 0.0480),
        ("KQ-MH24", "Màn hình 24 inch, thùng 1 cái", "CARTON", 5.8, 0.0390),
        ("KQ-BN20", "Bo mạch nguồn, thùng 20 khay", "CARTON", 12.4, 0.0310),
        ("KQ-LT02", "Loa thanh kèm loa trầm, thùng 1 bộ", "CARTON", 7.9, 0.0450),
    ],
    "retail": [
        ("VN-NG04", "Nước giặt túi 3,2 kg, thùng 4 túi", "CARTON", 13.4, 0.0190),
        ("VN-NN24", "Nước ngọt lon 330 ml, thùng 24 lon", "CARTON", 8.6, 0.0125),
        ("VN-GV10", "Giấy vệ sinh, bịch 10 cuộn", "BAG", 1.3, 0.0120),
        ("VN-BK24", "Bánh quy bơ, thùng 24 gói", "CARTON", 5.2, 0.0170),
        ("VN-GA05", "Gạo thơm túi 5 kg", "BAG", 5.1, 0.0068),
    ],
    "agri": [
        ("PS-ST50", "Gạo thơm hạt dài, bao 50 kg", "BAG", 50.2, 0.0660),
        ("PS-5T50", "Gạo trắng 5% tấm, bao 50 kg", "BAG", 50.2, 0.0650),
        ("PS-NP50", "Gạo nếp, bao 50 kg", "BAG", 50.2, 0.0670),
    ],
    "seafood": [
        ("HK-CT10", "Cá tra phi lê đông lạnh, thùng 10 kg", "CARTON", 10.9, 0.0195),
        ("HK-TT06", "Tôm thẻ bóc vỏ đông lạnh, thùng 6 hộp 1,8 kg", "CARTON", 12.2, 0.0230),
        ("HK-MO10", "Mực ống cắt khoanh đông lạnh, thùng 10 kg", "CARTON", 10.8, 0.0205),
    ],
    "wood_raw": [
        ("MK-SOI", "Gỗ sồi trắng xẻ sấy 26 mm, kiện 2,2 khối", "CRATE", 1_640, 2.30),
        ("MK-THO", "Gỗ thông xẻ sấy 32 mm, kiện 2,6 khối", "CRATE", 1_290, 2.70),
    ],
    "wood_finished": [
        ("MK-BA16", "Bàn ăn gỗ sồi 1,6 m tháo rời, thùng 1 cái", "CARTON", 39.5, 0.1350),
        ("MK-GH02", "Ghế ăn gỗ sồi, thùng 2 cái", "CARTON", 14.2, 0.1250),
        ("MK-TD01", "Tủ đầu giường 2 ngăn, thùng 1 cái", "CARTON", 23.8, 0.1050),
    ],
    "tile": [
        ("TK-6060", "Gạch lát nền 60×60 cm, hộp 4 viên", "CARTON", 28.4, 0.0145),
        ("TK-8080", "Gạch lát nền 80×80 cm, hộp 3 viên", "CARTON", 45.6, 0.0210),
        ("TK-3060", "Gạch ốp tường 30×60 cm, hộp 8 viên", "CARTON", 25.2, 0.0150),
    ],
    "textile_raw": [
        ("HL-BX", "Bông xơ thiên nhiên nhập khẩu, kiện 220 kg", "OTHER", 222, 0.46),
    ],
    "textile_yarn": [
        ("HL-NE30", "Sợi cotton chải kỹ Ne 30/1, thùng 24 côn", "CARTON", 47.6, 0.0850),
        ("HL-TC20", "Sợi pha TC 65/35 Ne 20/1, thùng 24 côn", "CARTON", 47.8, 0.0850),
    ],
    "plastics": [
        ("DN-PP25", "Hạt nhựa PP, bao 25 kg", "BAG", 25.15, 0.0400),
        ("DN-PE25", "Hạt nhựa HDPE, bao 25 kg", "BAG", 25.15, 0.0410),
        ("DN-AB25", "Hạt nhựa ABS, bao 25 kg", "BAG", 25.15, 0.0390),
    ],
    "cosmetics": [
        ("LV-DG12", "Dầu gội thảo dược, thùng 12 chai 650 ml", "CARTON", 9.3, 0.0160),
        ("LV-ST12", "Sữa tắm hương trà, thùng 12 chai 850 ml", "CARTON", 11.9, 0.0195),
        ("LV-NX08", "Nước xả vải, thùng 8 túi 1,6 lít", "CARTON", 13.7, 0.0205),
    ],
}


@dataclass(frozen=True)
class Lane:
    key: str
    customer: str
    origin: str
    destination: str
    goods: str
    load_type: str
    kg: tuple[int, int]
    lines: tuple[int, int] = (2, 3)
    iso: str | None = None  # container type when the cargo travels in a container
    notes: tuple[str, ...] = ()


FTL_FOOD = ("Bốc 2 line, có mặt trước 30 phút lấy số.", "Hàng xếp pallet, nhớ thu lại pallet gỗ.",
            "Gọi thủ kho nhận trước 1 tiếng.", "Kẹp chì xong chụp hình gửi nhóm.")
COLD = ("Chạy lạnh trước 45 phút rồi mới lên hàng.", "In phiếu nhiệt độ kẹp cùng biên bản.",
        "Kho nhận kiểm nhiệt từng pallet, chừa thời gian chờ.")
COIL = ("Cuộn nằm trên máng gỗ, chằng 2 xích mỗi cuộn.", "Cân xe tại cảng trước khi ra cổng.",
        "Che bạt kín, cuộn cán nóng không được dính mưa.")
STEEL = ("Cân xe trước và sau khi lên hàng.", "Chằng 4 xích, lót gỗ giữa các lớp.",
         "Vào cổng số 2, đăng ký biển số trước 15 giờ hôm trước.")
PORT_IN = ("Lấy số container theo lệnh giao hàng, kiểm vỏ trước khi ra cổng.", "Nhớ chụp seal và phiếu EIR.",
           "Hàng nhập, kẹp tờ khai thông quan cùng phiếu giao hàng.")
PORT_OUT = ("Hạ bãi trước giờ cắt máng.", "Nhớ chụp seal và phiếu EIR.", "Kẹp chì xong chụp hình gửi nhóm.")
EMPTY_FIRST = "Lấy vỏ theo booking, kiểm sàn và gioăng trước khi đóng hàng."
FRAGILE = ("Hàng dễ vỡ, chèn pallet hai bên vách.", "Vỡ thì chụp hình ngay lúc mở bạt, ghi vào biên bản.")

LANES = {lane.key: lane for lane in [
    Lane("food_hn", "food", "food_wh", "food_hn", "food", "DRY_VAN", (12_600, 14_900), (3, 4), notes=FTL_FOOD),
    Lane("food_dn", "food", "food_wh", "food_dn", "food", "DRY_VAN", (12_200, 14_800), (3, 4), notes=FTL_FOOD),
    Lane("food_ct", "food", "food_wh", "food_ct", "food", "DRY_VAN", (11_500, 14_600), (2, 4), notes=FTL_FOOD),
    Lane("food_back", "food", "food_hn", "food_wh", "food", "DRY_VAN", (11_800, 14_600), (2, 3),
         notes=("Hàng luân chuyển kho Bắc về Nam, đi kèm phiếu xuất kho nội bộ.", FTL_FOOD[1])),
    Lane("cosm_hn", "cosmetics", "cosm_wh", "cosm_hn", "cosmetics", "DRY_VAN", (11_200, 13_300), notes=FTL_FOOD),
    Lane("cosm_dn", "cosmetics", "cosm_wh", "cosm_dn", "cosmetics", "DRY_VAN", (10_800, 13_200),
         notes=("Kho Đà Nẵng nhận đến 17 giờ, trễ là phải để sáng hôm sau.", FTL_FOOD[2])),
    Lane("tile_hcm", "tile", "tile_hy", "tile_hcm", "tile", "DRY_VAN", (13_800, 14_950), notes=FRAGILE),
    Lane("tile_dn", "tile", "tile_hy", "tile_dn", "tile", "DRY_VAN", (13_500, 14_950), notes=FRAGILE),
    Lane("elec_tt", "electronics", "elec_bn", "elec_tt", "electronics", "DRY_VAN", (6_200, 8_800), (2, 4),
         notes=("Kẹp chì tại nhà máy, không mở thùng dọc đường.", "Dừng nghỉ chỗ có bảo vệ, hàng giá trị cao.")),
    Lane("elec_lt", "electronics", "elec_bn", "elec_lt", "electronics", "DRY_VAN", (6_000, 8_600), (2, 4),
         notes=("Kẹp chì tại nhà máy, không mở thùng dọc đường.", "Đăng ký xe vào khu chế xuất trước 1 ngày.")),
    Lane("textile_box", "textile", "textile_hue", "catlai", "textile_yarn", "DRY_VAN", (11_200, 13_200), (1, 2),
         notes=("Giao kho CFS Cát Lái, gọi giao nhận lấy số trước.", "Phủ bạt hai lớp, sợi không được ẩm.")),
    Lane("agri_box", "agri", "agri_ct", "catlai", "agri", "DRY_VAN", (13_500, 14_900), (1, 2),
         notes=("Giao kho CFS Cát Lái, hàng gom container.",)),
    Lane("retail_dna", "retail", "retail_dc", "retail_dna", "retail", "LTL", (1_300, 2_150), (3, 5),
         notes=("Giao trước 10 giờ, siêu thị nhập hàng buổi sáng.",)),
    Lane("retail_lh", "retail", "retail_dc", "retail_lh", "retail", "LTL", (480, 740), (3, 5),
         notes=("Điểm đầu tiên, xếp hàng ngoài cùng.", "Kho nhỏ, tài xế phụ bốc.")),
    Lane("retail_mt", "retail", "retail_dc", "retail_mt", "retail", "LTL", (520, 760), (3, 5),
         notes=("Ghép chung chuyến miền Tây.", "Gọi trước 30 phút để kho mở cổng sau.")),
    Lane("retail_ct", "retail", "retail_dc", "retail_ct", "retail", "LTL", (500, 760), (3, 5),
         notes=("Điểm cuối, xếp hàng trong cùng.", "Ghép chung chuyến miền Tây.")),
    Lane("dairy_dn", "dairy", "dairy_wh", "dairy_dn", "dairy", "REEFER", (6_200, 7_500), notes=COLD),
    Lane("dairy_vl", "dairy", "dairy_wh", "dairy_vl", "dairy", "REEFER", (5_900, 7_500), notes=COLD),
    Lane("dairy_mt", "dairy", "dairy_wh", "dairy_mt", "dairy", "REEFER", (4_200, 5_200), notes=COLD),
    Lane("dairy_dna", "dairy", "dairy_wh", "dairy_dna", "dairy", "REEFER", (4_000, 5_200), notes=COLD),
    Lane("dairy_nt", "dairy", "dairy_wh", "dairy_nt", "dairy", "REEFER", (4_100, 5_200), notes=COLD),
    Lane("sea_dn", "seafood", "sea_dn", "sea_bd", "seafood", "REEFER", (6_300, 7_550), (1, 3), notes=COLD),
    Lane("sea_dn_port", "seafood", "sea_dn", "catlai", "seafood", "REEFER", (6_300, 7_550), (1, 3), notes=COLD),
    Lane("sea_ct", "seafood", "sea_ct", "sea_bd", "seafood", "REEFER", (6_100, 7_500), (1, 3), notes=COLD),
    Lane("sea_ct_port", "seafood", "sea_ct", "catlai", "seafood", "REEFER", (6_100, 7_500), (1, 3), notes=COLD),
    Lane("sea_nt", "seafood", "sea_nt", "catlai", "seafood", "REEFER", (4_300, 5_250), (1, 3), notes=COLD),
    Lane("steel_vsip", "steel", "steel_wh", "steel_vsip", "steel_short", "FLATBED", (12_800, 14_900), notes=STEEL),
    Lane("steel_hp", "steel", "steel_wh", "steel_hp", "steel_short", "FLATBED", (12_600, 14_900), notes=STEEL),
    Lane("steel_ct15", "steel", "steel_wh", "steel_ct", "steel_short", "FLATBED", (13_000, 14_900), notes=STEEL),
    Lane("steel_hp_part", "steel", "steel_wh", "steel_hp", "steel_short", "LTL", (5_600, 7_200), (1, 2),
         notes=("Ghép với hàng Tân Đức, xuống Hiệp Phước trước.",)),
    Lane("steel_td_part", "steel", "steel_wh", "steel_td", "steel_short", "LTL", (5_600, 7_200), (1, 2),
         notes=("Ghép với hàng Hiệp Phước, hàng Tân Đức xếp dưới.",)),
    Lane("steel_ct28", "steel", "steel_wh", "steel_ct", "steel_long", "FLATBED", (26_500, 30_300), notes=STEEL),
    Lane("steel_td28", "steel", "steel_wh", "steel_td", "steel_long", "FLATBED", (26_000, 30_300), notes=STEEL),
    Lane("steel_vsip28", "steel", "steel_wh", "steel_vsip", "steel_long", "FLATBED", (26_000, 30_300), notes=STEEL),
    Lane("steel_dn15", "steel", "steel_wh", "steel_dn", "steel_short", "FLATBED", (13_000, 14_900), notes=STEEL),
    Lane("steel_dn28", "steel", "steel_wh", "steel_dn", "steel_long", "FLATBED", (26_500, 30_300), notes=STEEL),
    Lane("coil_15", "steel", "steel_dq", "steel_wh", "steel_coil_small", "FLATBED", (14_000, 14_900), (1, 1), notes=COIL),
    Lane("coil_28", "steel", "steel_dq", "steel_wh", "steel_coil_large", "FLATBED", (27_000, 30_300), (1, 1), notes=COIL),
    Lane("wood_in", "wood", "catlai", "wood_qn", "wood_raw", "FTL", (20_500, 25_500), (1, 2), "40HC", PORT_IN),
    Lane("wood_out", "wood", "wood_qn", "catlai", "wood_finished", "FTL", (9_200, 12_200), (2, 3), "40HC", PORT_OUT),
    Lane("wood_bd", "wood", "wood_bd", "catlai", "wood_finished", "FTL", (9_200, 12_200), (2, 3), "40HC", PORT_OUT + (EMPTY_FIRST,)),
    Lane("agri_ct", "agri", "agri_ct", "catlai", "agri", "FTL", (24_500, 26_300), (1, 2), "40GP", PORT_OUT + (EMPTY_FIRST,)),
    Lane("agri_mt", "agri", "agri_mt", "catlai", "agri", "FTL", (24_500, 26_300), (1, 2), "40GP", PORT_OUT + (EMPTY_FIRST,)),
    Lane("textile_in", "textile", "catlai", "textile_hue", "textile_raw", "FTL", (18_800, 21_800), (1, 1), "40HC", PORT_IN),
    Lane("textile_out", "textile", "textile_hue", "catlai", "textile_yarn", "FTL", (18_500, 21_500), (1, 2), "40HC", PORT_OUT),
    Lane("textile_in_hp", "textile", "dinhvu", "textile_hue", "textile_raw", "FTL", (18_800, 21_800), (1, 1), "40HC", PORT_IN),
    Lane("textile_out_hp", "textile", "textile_hue", "dinhvu", "textile_yarn", "FTL", (18_500, 21_500), (1, 2), "40HC", PORT_OUT),
    Lane("plastic_hp", "plastics", "catlai", "plastic_hp", "plastics", "FTL", (23_800, 25_600), (1, 2), "40HC", PORT_IN),
    Lane("plastic_nt", "plastics", "caimep", "plastic_nt", "plastics", "FTL", (23_800, 25_600), (1, 2), "40HC", PORT_IN),
    Lane("plastic_hy", "plastics", "dinhvu", "plastic_hy", "plastics", "FTL", (23_800, 25_600), (1, 2), "40HC", PORT_IN),
    Lane("plastic_td", "plastics", "dinhvu", "plastic_td", "plastics", "FTL", (23_800, 25_600), (1, 2), "40HC", PORT_IN),
    Lane("tile_exp", "tile", "tile_hy", "dinhvu", "tile", "FTL", (25_200, 26_800), (1, 2), "40HC", FRAGILE + PORT_OUT[:2]),
    Lane("elec_exp", "electronics", "elec_bn", "dinhvu", "electronics", "FTL", (8_500, 11_500), (2, 4), "40HC", PORT_OUT + (EMPTY_FIRST,)),
]}

CONTAINERS = {"40HC": (3_900, 76.0), "40GP": (3_750, 67.5)}  # tare kg, usable m3

TERMINALS = [
    # place, code, opening hours, note
    ("catlai", "CATLA", "00:00", "23:59", "Làm hàng cả ngày đêm. Giờ kẹt xe: 7–9 giờ và 16–19 giờ trên đường Nguyễn Thị Định."),
    ("caimep", "CMEP", "00:00", "23:59", "Cảng nước sâu, lấy số trước khi vào cổng."),
    ("dinhvu", "DVU", "00:00", "23:59", "Đăng ký xe qua cổng trước 2 tiếng."),
]

# Why a load arrived late. The generator fills in the hours and the place of the trip it happened on.
DELAY_REASONS = {
    "queue": ("DELAY", [
        ("Kho nhận hết cửa dỡ, xe xếp hàng chờ {hours} mới được vào.", "Dỡ xong trong ca, thủ kho ký xác nhận giờ chờ."),
        ("Kho bên nhận đang kiểm kê, chờ {hours} mới cho dỡ hàng.", "Đã báo khách tính phí chờ theo hợp đồng."),
        ("Xe tới trúng giờ đổi ca, kho chưa có người nhận, chờ {hours}.", "Điều phối gọi quản lý kho, ca sau dỡ hàng ngay."),
        ("Xe nâng của kho nhận hỏng, chờ {hours} mới dỡ được hàng.", "Kho mượn xe nâng nhà bên, dỡ xong trong ngày."),
    ]),
    "gate": ("DELAY", [
        ("Kẹt xe trước cổng cảng, xếp hàng {hours} mới vào hạ được hàng.", "Vào cổng xong, hạ hàng và lấy phiếu trong ca."),
        ("Cảng báo quá tải bãi, xe chờ {hours} mới tới lượt.", "Đã báo khách, hàng vẫn kịp chuyến tàu."),
    ]),
    "loading": ("DELAY", [
        ("Nhà máy ra hàng chậm, xe chờ thêm {hours} ở điểm lấy.", "Khách đồng ý lùi giờ giao, không tính phạt."),
        ("Thiếu người bốc ở điểm lấy hàng, lên hàng chậm {hours}.", "Điều thêm 2 người bốc xếp, đã báo kho nhận."),
    ]),
    "crane": ("DELAY", [
        ("Cẩu ở bãi thép bận tàu, xe chờ {hours} mới tới lượt lên hàng.", "Đã báo kho nhận lùi giờ dỡ."),
        ("Cẩu bãi thép dừng kiểm tra cáp, lên hàng chậm {hours}.", "Bãi đổi cẩu khác, xe lên hàng rồi chạy luôn."),
    ]),
    "breakdown": ("BREAKDOWN", [
        ("Nổ lốp sau bên phải gần {place}, chờ thay lốp {hours}.", "Thay lốp dự phòng, xe chạy tiếp bình thường."),
        ("Xe báo lỗi áp suất hơi phanh, dừng sửa tại {place} {hours}.", "Thay van chia hơi, thử phanh đạt rồi mới chạy."),
        ("Hỏng máy phát điện, nằm lại {place} {hours} chờ thợ.", "Thay máy phát, tài xế đã gửi hóa đơn sửa chữa."),
        ("Bể ống nước làm mát, xe dừng {hours} ở {place}.", "Thay ống, châm nước, chạy thử 30 phút rồi đi tiếp."),
    ]),
    "weather": ("WEATHER", [
        ("Mưa lớn, đường ngập gần {place}, xe dừng chờ nước rút {hours}.", "Nước rút, xe đi tiếp, hàng khô ráo."),
        ("Gió giật mạnh, cảnh sát giao thông yêu cầu xe tải dừng ở {place} {hours}.", "Hết cấm đường, xe tiếp tục hành trình."),
    ]),
    "port": ("DOCUMENTATION", [
        ("Lệnh giao hàng sai số container, chờ hãng tàu sửa {hours}.", "Hãng tàu gửi lại lệnh, đã lấy được hàng."),
        ("Hệ thống khai báo của cảng chậm, xe chờ vào cổng {hours}.", "Cảng xử lý xong, xe vào cổng bình thường."),
    ]),
}

# Problems that did not make the load late: type, reason, resolution
SMALL_INCIDENTS = [
    ("DAMAGE", "tile", "Vỡ {n} hộp gạch ở góc thùng, phát hiện lúc mở bạt.", "Lập biên bản, khách trừ vào hao hụt cho phép."),
    ("SHORTAGE", "food", "Kho nhận đếm thiếu {n} thùng so với phiếu xuất.", "Đối chiếu camera kho, phiếu xuất ghi nhầm, hai bên đã ký lại."),
    ("DAMAGE", "food", "Móp {n} thùng do dây chằng siết quá tay.", "Khách nhận hàng, đề nghị lót nẹp góc cho chuyến sau."),
    ("DOCUMENTATION", "steel", "Phiếu cân lệch {n} kg so với phiếu xuất kho.", "Cân lại tại kho nhận, nằm trong sai số cho phép."),
    ("DAMAGE", "seafood", "Rách màng co {n} pallet, thùng hàng còn nguyên.", "Quấn lại màng co tại kho, khách nhận đủ."),
    ("SHORTAGE", "retail", "Thiếu {n} thùng, siêu thị giữ biên bản.", "Tìm thấy hàng để nhầm sang điểm giao kế tiếp, đã giao bù."),
]

CANCEL_CONTAINER = "Khách báo hủy: tàu dời lịch, chưa có lệnh giao hàng."
CANCEL_REASONS = [
    "Khách báo hủy vì kho nhận chưa sắp được chỗ.",
    "Hủy theo yêu cầu khách, đơn mua bị hoãn sang tháng sau.",
    "Khách đặt trùng, giữ lại đơn đặt trước đó.",
    "Nhà máy dừng dây chuyền bảo trì, chưa có hàng để giao.",
]

RECEIVERS = ["anh Thái", "chị Hạnh", "anh Lộc", "chị Ngân", "anh Quyền", "chị Tuyết", "anh Bằng", "chị Oanh"]
