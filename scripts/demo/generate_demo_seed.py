#!/usr/bin/env python3
"""Generate the deterministic demo dataset for a *demo* tenant database.

The script only writes SQL text. It never connects to a database. The emitted
file is applied by scripts/seed-demo.sh, which refuses to run unless the target
database name contains "demo" and DEMO_SEED_CONFIRM=YES.

Design rules:
  * every identifier is UUIDv5 over a fixed namespace -> deterministic;
  * every row carries created_by = 'demo-seed-v1' where the column exists;
  * one currency only (VND);
  * origin and destination coordinates always differ;
  * no real person, company, tax id, phone number or plate is used;
  * payment rows are only created in the one state the database permits
    (PENDING with a matching payment_command_events CREATE row);
  * rows are inserted with ON CONFLICT DO NOTHING so a re-run cannot duplicate.

Run:
    python3 scripts/demo/generate_demo_seed.py > src/main/resources/db/demo/seed-demo.sql
"""
from __future__ import annotations

import datetime as dt
import hashlib
import os
import sys
import uuid

NS = uuid.UUID("7f2c1f7e-5a6b-5c4d-9e8f-1a2b3c4d5e6f")
SEED_TAG = "demo-seed-v1"
VN = dt.timezone(dt.timedelta(hours=7))


def uid(kind: str, key: object) -> str:
    return str(uuid.uuid5(NS, f"{kind}:{key}"))


def q(value):
    if value is None:
        return "NULL"
    if isinstance(value, bool):
        return "TRUE" if value else "FALSE"
    if isinstance(value, (int, float)):
        return str(value)
    return "'" + str(value).replace("'", "''") + "'"


def money(value: int) -> str:
    return str(int(value))


def ts(y: int, mo: int, d: int, h: int = 0, mi: int = 0) -> str:
    return f"{y:04d}-{mo:02d}-{d:02d}T{h:02d}:{mi:02d}:00+07:00"


def day(y: int, mo: int, d: int, h: int, mi: int = 0) -> dt.datetime:
    return dt.datetime(y, mo, d, h, mi, tzinfo=VN)


# --------------------------------------------------------------------------
# Geography
# --------------------------------------------------------------------------
CITY = {
    "HCM": dict(city="Hồ Chí Minh", state="Hồ Chí Minh", zip="700000", lat=10.762622, lon=106.660172),
    "HAN": dict(city="Hà Nội", state="Hà Nội", zip="100000", lat=21.0278, lon=105.8342),
    "DAD": dict(city="Đà Nẵng", state="Đà Nẵng", zip="550000", lat=16.0544, lon=108.2022),
    "HPH": dict(city="Hải Phòng", state="Hải Phòng", zip="180000", lat=20.8449, lon=106.6881),
    "CTH": dict(city="Cần Thơ", state="Cần Thơ", zip="900000", lat=10.0452, lon=105.7469),
    "HUE": dict(city="Huế", state="Thừa Thiên Huế", zip="490000", lat=16.4637, lon=107.5909),
    "BDU": dict(city="Bình Dương", state="Bình Dương", zip="750000", lat=11.0, lon=106.65),
}
COUNTRY = "Việt Nam"

# route key -> (origin city key, destination city key, road km, lane price in VND)
ROUTES = {
    "HCM-HAN": ("HCM", "HAN", 1600, 48_000_000),
    "HCM-DAD": ("HCM", "DAD", 964, 32_000_000),
    "HAN-HPH": ("HAN", "HPH", 120, 18_000_000),
    "HCM-CTH": ("HCM", "CTH", 170, 18_000_000),
    "DAD-HUE": ("DAD", "HUE", 100, 18_000_000),
    "HCM-BDU": ("HCM", "BDU", 40, 18_000_000),
}
MILES_PER_KM = 0.621371

# Middle points used for break stops on long lanes (all distinct from endpoints).
BREAK_POINT = {
    "HCM-HAN": dict(city="Nha Trang", state="Khánh Hòa", zip="650000", lat=12.2388, lon=109.1967,
                    line1="Trạm dừng nghỉ Nha Trang"),
    "HCM-DAD": dict(city="Quy Nhơn", state="Bình Định", zip="590000", lat=13.7820, lon=109.2194,
                    line1="Trạm dừng nghỉ Quy Nhơn"),
}

# --------------------------------------------------------------------------
# Customers (fictional)
# --------------------------------------------------------------------------
CUSTOMERS = [
    dict(key="food", name="Công ty TNHH Thực phẩm Xanh Việt", short="Thực phẩm Xanh Việt",
         email="ops@thucphamxanh.demo.local", phone="0900 000 011", tax="0312456789", terms=30,
         city="HCM", line1="Lô A3, KCN Tân Bình", line2="Phường Tây Thạnh", industry="Thực phẩm đóng gói"),
    dict(key="dairy", name="Công ty CP Sữa Bình Minh", short="Sữa Bình Minh",
         email="logistics@suabinhminh.demo.local", phone="0900 000 012", tax="0312456790", terms=45,
         city="HCM", line1="Số 18 đường số 7, KCN Hiệp Phước", line2="Huyện Nhà Bè", industry="Sữa và đồ uống lạnh"),
    dict(key="steel", name="Công ty TNHH Thép Đông Dương", short="Thép Đông Dương",
         email="vanchuyen@thepdongduong.demo.local", phone="0900 000 013", tax="0312456791", terms=60,
         city="HCM", line1="Lô C1, KCN Sóng Thần 2", line2="Thành phố Dĩ An", industry="Thép và vật liệu xây dựng"),
    dict(key="electronics", name="Công ty CP Điện tử Sao Mai", short="Điện tử Sao Mai",
         email="supply@dientusaomai.demo.local", phone="0900 000 014", tax="0312456792", terms=45,
         city="HCM", line1="Tòa nhà Sao Mai, 25 Nguyễn Văn Linh", line2="Quận 7", industry="Hàng điện tử giá trị cao"),
    dict(key="retail", name="Công ty TNHH Bán lẻ An Phú", short="Bán lẻ An Phú",
         email="vận@banleanphu.demo.local", phone="0900 000 015", tax="0312456793", terms=30,
         city="HCM", line1="Trung tâm phân phối An Phú, đường số 12", line2="Phường An Phú", industry="Chuỗi bán lẻ nhiều điểm giao"),
    dict(key="agri", name="Công ty CP Nông sản Mekong", short="Nông sản Mekong",
         email="xuatkhau@nongsanmekong.demo.local", phone="0900 000 016", tax="0312456794", terms=30,
         city="HCM", line1="Cảng Cát Lái, Lô D5", line2="Phường Thạnh Mỹ Lợi", industry="Nông sản xuất khẩu, container"),
]
CUSTOMER = {c["key"]: c for c in CUSTOMERS}

# --------------------------------------------------------------------------
# Employees
# --------------------------------------------------------------------------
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
    # key, first, last, email, role, salary, joined
    ("admin", "Nguyễn Quốc", "Bảo", "admin@minhlong.demo.local", "ADMIN", 35_000_000, "2023-01-05"),
    ("accountant", "Trần Thu", "Hà", "ketoan@minhlong.demo.local", "ACCOUNTANT", 24_000_000, "2023-02-01"),
    ("dispatcher", "Lê Minh", "Khoa", "dieuphoi@minhlong.demo.local", "DISPATCHER", 22_000_000, "2023-03-15"),
    ("payroll", "Phạm Ngọc", "Lan", "luong@minhlong.demo.local", "PAYROLL_MANAGER", 26_000_000, "2023-04-01"),
    ("ops", "Võ Đức", "Thịnh", "vanhanh@minhlong.demo.local", "OPERATIONS_MANAGER", 32_000_000, "2023-01-20"),
    ("cskh", "Đặng Thị", "Mai", "cskh@minhlong.demo.local", "CUSTOMER_SERVICE", 18_000_000, "2024-05-06"),
]

DRIVERS = [
    # key, first, last, phone, license class, dob, joined, salary
    ("d01", "Nguyễn Văn", "Hùng", "0900 000 001", "CE", "1982-04-12", "2023-02-10", 22_000_000),
    ("d02", "Trần Văn", "Nam", "0900 000 002", "CE", "1985-09-03", "2023-03-01", 21_000_000),
    ("d03", "Lê Quốc", "Cường", "0900 000 003", "C", "1980-11-25", "2023-03-15", 22_000_000),
    ("d04", "Phạm Văn", "Tú", "0900 000 004", "C", "1988-06-18", "2023-06-01", 20_000_000),
    ("d05", "Hoàng Minh", "Sơn", "0900 000 005", "C", "1987-01-30", "2023-08-12", 21_500_000),
    ("d06", "Vũ Đình", "Phúc", "0900 000 006", "C", "1990-03-22", "2024-01-08", 20_500_000),
    ("d07", "Nguyễn Công", "Thành", "0900 000 007", "CE", "1984-07-07", "2024-02-19", 21_000_000),
    ("d08", "Trần Đình", "Trung", "0900 000 008", "C", "1989-12-11", "2024-04-02", 20_000_000),
    ("d09", "Lê Văn", "Dũng", "0900 000 009", "B", "1992-05-05", "2024-07-15", 18_500_000),
    ("d10", "Phạm Minh", "Hải", "0900 000 010", "B", "1991-08-28", "2024-09-01", 18_500_000),
    ("d11", "Bùi Văn", "Long", "0900 000 011", "C", "1986-02-14", "2025-01-06", 21_000_000),
    ("d12", "Đỗ Văn", "Khánh", "0900 000 012", "C", "1993-10-09", "2025-03-10", 19_500_000),
]

# --------------------------------------------------------------------------
# Trucks
# --------------------------------------------------------------------------
TRUCKS = [
    # key, number, type, capacity kg, status, make/model/year, plate, state, city, driver, secondary
    ("t1", "TRK-001", "SEMI_TRUCK", 30_000, "IN_USE", "Hino", "700 Series", 2022, "51C-123.45", "HCM", "HCM", "d01", "d09"),
    ("t2", "TRK-002", "SEMI_TRUCK", 28_000, "IN_USE", "Isuzu", "Giga", 2021, "51C-234.56", "HCM", "HCM", "d02", "d10"),
    ("t3", "TRK-003", "BOX_TRUCK", 20_000, "IN_USE", "Hyundai", "Mighty", 2023, "29H-456.78", "HAN", "HAN", "d03", "d11"),
    ("t4", "TRK-004", "REEFER", 22_000, "IN_USE", "Hino", "500 Series", 2022, "29H-567.89", "HAN", "HAN", "d04", "d12"),
    ("t5", "TRK-005", "REEFER", 24_000, "IN_USE", "Isuzu", "FVR", 2023, "43C-78.12", "DAD", "DAD", "d05", None),
    ("t6", "TRK-006", "FLATBED", 25_000, "IN_USE", "Howo", "A7", 2020, "43C-89.23", "DAD", "DAD", "d06", None),
    ("t7", "TRK-007", "SEMI_TRUCK", 30_000, "AVAILABLE", "Hino", "700 Series", 2024, "51C-345.67", "HCM", "BDU", "d07", None),
    ("t8", "TRK-008", "BOX_TRUCK", 18_000, "AVAILABLE", "Hyundai", "Mighty", 2024, "51C-456.78", "HCM", "CTH", "d08", None),
]

# --------------------------------------------------------------------------
# Terminals and containers
# --------------------------------------------------------------------------
TERMINALS = [
    ("catlai", "Cảng Cát Lái", "CATLA", "HCM", "Lô D5, Cảng Cát Lái", "Phường Thạnh Mỹ Lợi",
     10.761, 106.797, "06:00", "22:00"),
    ("dinhvu", "Cảng Đình Vũ", "DINVU", "HPH", "Khu bến Đình Vũ", "Phường Đông Hải 2",
     20.8449, 106.6881, "06:00", "22:00"),
    ("tiensa", "Cảng Tiên Sa", "TIENS", "DAD", "Khu bến Tiên Sa", "Phường Thọ Quang",
     16.0544, 108.2022, "06:00", "21:00"),
]

CONTAINERS = [
    # key, number, iso, status, laden, gross kg, terminal, loaded_at, delivered_at, returned_at
    ("c1", "MLGU1407653", "40HC", "available", False, 3_800, "catlai", None, None, None),
    ("c2", "MLGU2731845", "40GP", "loaded", True, 28_500, "dinhvu", "2026-11-12T08:00:00+07:00", None, None),
    ("c3", "MLGU3910284", "20GP", "empty", False, 2_200, "tiensa", None, "2026-10-28T15:00:00+07:00", "2026-11-02T10:00:00+07:00"),
    ("c4", "MLGU4827361", "40HC", "in_transit", True, 13_500, "catlai", "2026-11-13T09:00:00+07:00", None, None),
    ("c5", "MLGU5739204", "20HC", "delivered", True, 12_500, "catlai", "2026-10-05T07:30:00+07:00", "2026-10-09T16:00:00+07:00", None),
    ("c6", "MLGU6840213", "40GP", "empty", False, 3_600, "dinhvu", None, "2026-09-18T14:00:00+07:00", "2026-09-25T09:00:00+07:00"),
]
CONTAINER = {c[0]: c for c in CONTAINERS}

# --------------------------------------------------------------------------
# Delivered loads: (month, day, customer key, route key, container key|None)
# --------------------------------------------------------------------------
DELIVERED = [
    (5, 6, "food", "HCM-HAN", None),
    (5, 10, "agri", "HCM-HAN", None),
    (5, 14, "dairy", "HCM-CTH", None),
    (5, 18, "steel", "HCM-BDU", None),
    (5, 22, "agri", "HCM-CTH", None),
    (6, 5, "food", "HCM-HAN", None),
    (6, 11, "retail", "HCM-HAN", None),
    (6, 17, "dairy", "HCM-CTH", None),
    (6, 23, "steel", "HCM-BDU", None),
    (7, 4, "food", "HCM-HAN", None),
    (7, 10, "food", "HCM-DAD", None),
    (7, 16, "electronics", "HCM-DAD", None),
    (7, 22, "steel", "HCM-BDU", None),
    (8, 4, "electronics", "HCM-HAN", None),
    (8, 9, "food", "HCM-DAD", None),
    (8, 14, "electronics", "HCM-DAD", None),
    (8, 19, "steel", "HCM-BDU", None),
    (8, 24, "steel", "HCM-BDU", None),
    (9, 5, "dairy", "HCM-HAN", None),
    (9, 11, "food", "HCM-DAD", None),
    (9, 17, "food", "HCM-CTH", None),
    (9, 23, "dairy", "HCM-CTH", None),
    (10, 6, "agri", "HCM-HAN", None),
    (10, 12, "electronics", "HCM-DAD", None),
    (10, 18, "food", "HCM-CTH", None),
    (10, 24, "steel", "HCM-BDU", None),
    (11, 3, "food", "HCM-HAN", None),
    (11, 6, "food", "HCM-DAD", None),
    (11, 9, "electronics", "HCM-HAN", None),
    (11, 10, "dairy", "HCM-HAN", None),
    (11, 11, "steel", "HCM-BDU", None),
    (11, 12, "retail", "HCM-CTH", None),
]

# Live loads. Now (anchor) is 2026-11-14 18:00 Asia/Ho_Chi_Minh.
IN_TRANSIT = [
    ("food", "HCM-DAD", "2026-11-14T06:00:00+07:00", "2026-11-14T20:30:00+07:00"),
    ("dairy", "HCM-CTH", "2026-11-14T08:00:00+07:00", "2026-11-14T21:45:00+07:00"),
    ("electronics", "HCM-DAD", "2026-11-13T22:00:00+07:00", "2026-11-14T12:10:00+07:00"),
    ("steel", "HCM-BDU", "2026-11-14T13:00:00+07:00", "2026-11-15T14:00:00+07:00"),
]
DISPATCHED = [
    ("retail", "HCM-CTH", "2026-11-14T19:30:00+07:00", "2026-11-15T18:00:00+07:00"),
    ("agri", "HCM-DAD", "2026-11-15T05:00:00+07:00", "2026-11-16T10:00:00+07:00"),
    ("food", "HCM-HAN", "2026-11-15T06:00:00+07:00", "2026-11-17T12:00:00+07:00"),
]
ASSIGNED = [
    ("dairy", "HCM-DAD", "2026-11-15T06:00:00+07:00", "2026-11-16T20:00:00+07:00"),
    ("steel", "HAN-HPH", "2026-11-15T07:00:00+07:00", "2026-11-15T18:00:00+07:00"),
    ("electronics", "HCM-CTH", "2026-11-16T06:00:00+07:00", "2026-11-17T09:00:00+07:00"),
]
NEW = [
    ("food", "HCM-BDU", "2026-11-16T08:00:00+07:00", "2026-11-16T17:00:00+07:00"),
    ("retail", "HCM-DAD", "2026-11-17T06:00:00+07:00", "2026-11-19T12:00:00+07:00"),
]
CANCELLED = [
    ("agri", "HCM-CTH", "2026-11-15T06:00:00+07:00", "2026-11-16T12:00:00+07:00"),
]

TYPE_BY_CUSTOMER = {
    "food": "DRY_VAN",
    "dairy": "REEFER",
    "steel": "FLATBED",
    "electronics": "DRY_VAN",
    "retail": "DRY_VAN",
    "agri": "REEFER",
}
TAX_RATE = {"food": 10, "dairy": 8, "steel": 10, "electronics": 10, "retail": 8, "agri": 10}


def vendor_name(customer_key: str, endpoint_key: str) -> str:
    c = CUSTOMER[customer_key]
    if endpoint_key == c["city"]:
        return c["line1"]
    return f"Kho chi nhánh {c['short']}"


def address(customer_key: str, endpoint_key: str):
    c = CUSTOMER[customer_key]
    geo = CITY[endpoint_key]
    return dict(
        line1=vendor_name(customer_key, endpoint_key),
        line2=c["line2"],
        city=geo["city"],
        state=geo["state"],
        zip=geo["zip"],
        lat=geo["lat"],
        lon=geo["lon"],
    )


def load_cost(route_key: str, idx: int) -> int:
    base = ROUTES[route_key][3]
    factor = 1.0 + (((idx * 5) % 7) - 3) / 100.0  # +/- 3%
    value = int(round(base * factor / 100_000.0)) * 100_000
    return max(16_000_000, min(52_000_000, value))


def money_round(value: float) -> int:
    return int(round(value / 1000.0)) * 1000


# ==========================================================================
# Builders
# ==========================================================================
out: list[str] = []


def stmt(table: str, columns: list[str], values: list, conflict: bool = True):
    cols = ", ".join(f'"{c}"' if c == "order" else c for c in columns)
    if table in {"loads", "trips", "invoices", "expenses"}:
        out.append(
            f"INSERT INTO {table} ({cols}) OVERRIDING SYSTEM VALUE VALUES ({', '.join(values)})"
            + (" ON CONFLICT DO NOTHING;" if conflict else ";")
        )
    else:
        out.append(
            f"INSERT INTO {table} ({cols}) VALUES ({', '.join(values)})"
            + (" ON CONFLICT DO NOTHING;" if conflict else ";")
        )


def build():
    out.append("-- Demo dataset for the logistics app (fictional company: Minh Long Logistics).")
    out.append("-- Generated by scripts/demo/generate_demo_seed.py. Do not edit by hand.")
    out.append("-- Every row is tagged created_by = 'demo-seed-v1' where the column exists.")
    out.append("BEGIN;")
    out.append("")

    # ---------------- customers ----------------
    out.append("-- customers")
    for c in CUSTOMERS:
        geo = CITY[c["city"]]
        stmt("customers",
             ["id", "name", "email", "phone", "status", "notes", "tax_id", "is_vat_exempt",
              "address_line1", "address_line2", "address_city", "address_state", "address_zip_code",
              "address_country", "payment_terms_days", "default_currency", "created_at", "created_by"],
             [q(uid("customer", c["key"])), q(c["name"]), q(c["email"]), q(c["phone"]), q("ACTIVE"),
              q(f"Khách hàng demo ngành {c['industry']}. Điều khoản thanh toán {c['terms']} ngày."),
              q(c["tax"]), q(False), q(c["line1"]), q(c["line2"]), q(geo["city"]), q(geo["state"]),
              q(geo["zip"]), q(COUNTRY), q(c["terms"]), q("VND"), q(ts(2026, 1, 5, 9)), q(SEED_TAG)])

    # ---------------- roles ----------------
    out.append("-- tenant roles (authorization uses tenant_roles.name + employees.role_id)")
    for name, display, claim_type, claim_value in ROLES:
        rid = uid("role", name)
        stmt("tenant_roles", ["id", "name", "display_name", "normalized_name"],
             [q(rid), q(name), q(display), q(name)])
        stmt("tenant_role_claims", ["id", "claim_type", "claim_value", "role_id"],
             [q(uid("roleclaim", name)), q(claim_type), q(claim_value), q(rid)])

    # ---------------- employees ----------------
    out.append("-- office staff")
    for key, first, last, email, role, salary, joined in OFFICE:
        stmt("employees",
             ["id", "email", "first_name", "last_name", "phone_number", "salary_type", "status",
              "joined_date", "role_id", "salary_amount", "salary_currency", "employee_type",
              "address_line1", "address_city", "address_state", "address_zip_code", "address_country",
              "created_at", "created_by"],
             [q(uid("employee", key)), q(email), q(first), q(last), q("0900 000 0" + key[:1]),
              q("MONTHLY"), q("ACTIVE"), q(joined + "T09:00:00+07:00"), q(uid("role", role)),
              money(salary), q("VND"), q("OFFICE_STAFF"), q("Văn phòng Minh Long Logistics"),
              q("Hồ Chí Minh"), q("Hồ Chí Minh"), q("700000"), q(COUNTRY), q(ts(2026, 1, 5, 9)), q(SEED_TAG)])

    out.append("-- drivers")
    for idx, (key, first, last, phone, lic_class, dob, joined, salary) in enumerate(DRIVERS, start=1):
        eid = uid("employee", key)
        stmt("employees",
             ["id", "email", "first_name", "last_name", "phone_number", "salary_type", "status",
              "joined_date", "role_id", "salary_amount", "salary_currency", "employee_type",
              "address_line1", "address_city", "address_state", "address_zip_code", "address_country",
              "created_at", "created_by"],
             [q(eid), q(f"taixe{idx:02d}@minhlong.demo.local"), q(first), q(last), q(phone),
              q("MONTHLY"), q("ACTIVE"), q(joined + "T08:00:00+07:00"), q(uid("role", "DRIVER")),
              money(salary), q("VND"), q("DRIVER"), q(f"Tổ dân phố {idx}, khu vận tải Minh Long"),
              q("Hồ Chí Minh"), q("Hồ Chí Minh"), q("700000"), q(COUNTRY), q(ts(2026, 1, 5, 9)), q(SEED_TAG)])
        stmt("driver_profiles",
             ["id", "employee_id", "date_of_birth", "gender", "nationality", "marital_status",
              "education_level", "permanent_address", "temporary_address", "hometown", "created_by"],
             [q(uid("driverprofile", key)), q(eid), q(dob), q("MALE"), q("Việt Nam"), q("MARRIED"),
              q("Trung học phổ thông"), q(f"Tổ dân phố {idx}, khu vận tải Minh Long"),
              q("Hồ Chí Minh"), q("Hồ Chí Minh"), q(SEED_TAG)])
        stmt("driver_licenses",
             ["id", "employee_id", "license_number", "license_class", "endorsements", "issuing_country",
              "issuing_region", "issued_date", "expires_at", "medical_cert_expires_at", "status",
              "remaining_points", "created_by"],
             [q(uid("license", key)), q(eid), q(f"GPLX-2026-{idx:04d}"), q(lic_class), q(""),
              q("VN"), q("Hồ Chí Minh"), q("2021-03-01T00:00:00+07:00"), q("2031-03-01T00:00:00+07:00"),
              q("2027-03-01T00:00:00+07:00"), q("active"), q(12), q(SEED_TAG)])

    # ---------------- trucks ----------------
    out.append("-- trucks")
    for key, number, ttype, cap, status, make, model, year, plate, state, city, driver, secondary in TRUCKS:
        geo = CITY[city]
        stmt("trucks",
             ["id", "number", "type", "vehicle_capacity", "status", "make", "model", "year", "vin",
              "license_plate", "license_plate_state", "is_hazmat_placarded", "main_driver_id",
              "secondary_driver_id", "adr_equipment_adr_cert_expires_at", "adr_equipment_allowed_classes",
              "adr_equipment_is_adr_certified", "adr_equipment_orange_plate_number",
              "current_address_line1", "current_address_city", "current_address_state",
              "current_address_zip_code", "current_address_country",
              "current_location_latitude", "current_location_longitude", "version"],
             [q(uid("truck", key)), q(number), q(ttype), q(cap), q(status), q(make), q(model), q(year),
              q(f"VIN{number.replace('-', '')}XXXXXXX"), q(plate), q(state), q(False),
              q(uid("employee", driver)), q(uid("employee", secondary) if secondary else None),
              q(None), q(""), q(False), q(None), q(f"Bãi xe Minh Long - {geo['city']}"),
              q(geo["city"]), q(geo["state"]), q(geo["zip"]), q(COUNTRY),
              q(geo["lat"] + 0.01), q(geo["lon"] + 0.01), q(1)])

    # ---------------- terminals ----------------
    out.append("-- terminals")
    for key, name, code, city, line1, line2, lat, lon, opening, closing in TERMINALS:
        geo = CITY[city]
        stmt("terminals",
             ["id", "name", "code", "country_code", "type", "notes",
              "address_line1", "address_line2", "address_city", "address_state", "address_zip_code",
              "address_country", "latitude", "longitude", "working_hours_open", "working_hours_close",
              "created_at", "created_by"],
             [q(uid("terminal", key)), q(name), q(code), q("VN"), q("SEA_PORT"),
              q("Cảng biển tiếp nhận container nội địa."), q(line1), q(line2), q(geo["city"]),
              q(geo["state"]), q(geo["zip"]), q(COUNTRY), q(lat), q(lon), q(opening), q(closing),
              q(ts(2026, 1, 5, 9)), q(SEED_TAG)])

    # ---------------- containers ----------------
    out.append("-- containers")
    for key, number, iso, status, laden, weight, terminal, loaded_at, delivered_at, returned_at in CONTAINERS:
        stmt("containers",
             ["id", "number", "iso_type", "seal_number", "booking_reference", "bill_of_lading_number",
              "is_laden", "gross_weight", "status", "current_terminal_id", "notes",
              "loaded_at", "delivered_at", "returned_at", "created_at", "created_by"],
             [q(uid("container", key)), q(number), q(iso), q(f"SEAL-{number[-4:]}"),
              q(f"BK-2026-{number[-4:]}"), q(f"BL-2026-{number[-4:]}"), q(laden), q(weight), q(status),
              q(uid("terminal", terminal)),
              q("Container demo luân chuyển nội địa, số liệu hư cấu."),
              q(loaded_at), q(delivered_at), q(returned_at), q(ts(2026, 1, 10, 8)), q(SEED_TAG)])

    # ---------------- loads ----------------
    out.append("-- loads")
    load_rows = {}  # number -> dict
    number = 1001

    def add_load(number, customer_key, route_key, status, requested_pickup, requested_delivery,
                 dispatched_at=None, picked_up_at=None, delivered_at=None, cancelled_at=None,
                 truck_key=None, container_key=None, created=None, notes=""):
        origin_key, dest_key, km, _price = ROUTES[route_key]
        o = address(customer_key, origin_key)
        d = address(customer_key, dest_key)
        distance_mi = round(km * MILES_PER_KM, 1)
        cost = load_cost(route_key, number)
        weight_kg = 12_000 + (number * 137) % 7_000
        weight = int(round(weight_kg * 2.20462))
        volume = 1_200 + (number * 53) % 1_600
        origin_terminal = None
        dest_terminal = None
        if container_key:
            origin_terminal = uid("terminal", "catlai")
        load_rows[number] = dict(
            number=number, customer=customer_key, route=route_key, status=status,
            cost=cost, distance=distance_mi, delivered_at=delivered_at,
            requested_delivery=requested_delivery, truck=truck_key,
            requested_pickup=requested_pickup,
            dispatched_at=dispatched_at, picked_up_at=picked_up_at,
        )
        stmt("loads",
             ["id", "number", "name", "type", "status", "distance", "is_in_proximity",
              "dispatched_at", "picked_up_at", "delivered_at", "cancelled_at",
              "customer_id", "assigned_truck_id", "assigned_dispatcher_id", "source",
              "requested_pickup_date", "requested_delivery_date", "notes", "is_hazmat",
              "container_id", "origin_terminal_id", "destination_terminal_id",
              "delivery_cost_amount", "delivery_cost_currency",
              "origin_address_line1", "origin_address_line2", "origin_address_city",
              "origin_address_state", "origin_address_zip_code", "origin_address_country",
              "origin_location_latitude", "origin_location_longitude",
              "destination_address_line1", "destination_address_line2", "destination_address_city",
              "destination_address_state", "destination_address_zip_code", "destination_address_country",
              "destination_location_latitude", "destination_location_longitude",
              "weight_lbs", "volume_cuft", "created_at", "created_by", "version"],
             [q(uid("load", number)), q(number),
              q(f"{number} · {CUSTOMER[customer_key]['short']} {CITY[origin_key]['city']} – {CITY[dest_key]['city']}"),
              q(TYPE_BY_CUSTOMER[customer_key]), q(status), q(distance_mi), q(False),
              q(dispatched_at), q(picked_up_at), q(delivered_at), q(cancelled_at),
              q(uid("customer", customer_key)), q(uid("truck", truck_key) if truck_key else None),
              q(uid("employee", "dispatcher")), q("DEMO_SEED"),
              q(requested_pickup), q(requested_delivery),
              q(notes or "Chuyến hàng demo, lộ trình và chi phí hư cấu nhưng nhất quán."),
              q(False), q(uid("container", container_key) if container_key else None),
              q(origin_terminal), q(dest_terminal), money(cost), q("VND"),
              q(o["line1"]), q(o["line2"]), q(o["city"]), q(o["state"]), q(o["zip"]), q(COUNTRY),
              q(o["lat"]), q(o["lon"]),
              q(d["line1"]), q(d["line2"]), q(d["city"]), q(d["state"]), q(d["zip"]), q(COUNTRY),
              q(d["lat"]), q(d["lon"]), q(weight), q(volume),
              q(created or ts(2026, 5, 1, 8)), q(SEED_TAG), q(1)])

    delivered_numbers = []
    for month, day_n, customer_key, route_key, container_key in DELIVERED:
        pickup_req = day(2026, month, day_n, 6)
        pickup_actual = pickup_req + dt.timedelta(hours=1)
        planned_delivery = pickup_req + dt.timedelta(hours=18 if route_key not in ("HCM-HAN",) else 40)
        late = number in (1004, 1017)  # two late deliveries keep OTD around 94%
        delivered = planned_delivery + (dt.timedelta(hours=5) if late else -dt.timedelta(hours=2))
        dispatched = pickup_actual - dt.timedelta(hours=3)
        add_load(number, customer_key, route_key, "DELIVERED",
                 pickup_req.isoformat(timespec="seconds"),
                 planned_delivery.isoformat(timespec="seconds"),
                 dispatched.isoformat(timespec="seconds"),
                 pickup_actual.isoformat(timespec="seconds"),
                 delivered.isoformat(timespec="seconds"),
                 truck_key=TRUCKS[(len(delivered_numbers)) % 8][0],
                 container_key=container_key,
                 created=(pickup_req - dt.timedelta(days=2)).isoformat(timespec="seconds"))
        delivered_numbers.append(number)
        number += 1

    for idx, (customer_key, route_key, requested_pickup, requested_delivery) in enumerate(IN_TRANSIT):
        pickup = dt.datetime.fromisoformat(requested_pickup)
        picked = pickup + dt.timedelta(hours=1)
        add_load(number, customer_key, route_key, "IN_TRANSIT",
                 requested_pickup, requested_delivery,
                 dispatched_at=(picked - dt.timedelta(hours=2)).isoformat(timespec="seconds"),
                 picked_up_at=picked.isoformat(timespec="seconds"),
                 truck_key=TRUCKS[idx][0],
                 container_key=("c4" if idx == 1 else None),
                 created=ts(2026, 11, 12, 9))
        number += 1

    for idx, (customer_key, route_key, requested_pickup, requested_delivery) in enumerate(DISPATCHED):
        add_load(number, customer_key, route_key, "DISPATCHED",
                 requested_pickup, requested_delivery,
                 dispatched_at=ts(2026, 11, 14, 9),
                 truck_key=TRUCKS[6 + (idx % 2)][0], created=ts(2026, 11, 11, 9))
        number += 1

    for idx, (customer_key, route_key, requested_pickup, requested_delivery) in enumerate(ASSIGNED):
        add_load(number, customer_key, route_key, "ASSIGNED",
                 requested_pickup, requested_delivery,
                 truck_key=TRUCKS[6 + (idx % 2)][0], created=ts(2026, 11, 12, 10))
        number += 1

    for customer_key, route_key, requested_pickup, requested_delivery in NEW:
        add_load(number, customer_key, route_key, "OPEN",
                 requested_pickup, requested_delivery, created=ts(2026, 11, 13, 11))
        number += 1

    for customer_key, route_key, requested_pickup, requested_delivery in CANCELLED:
        add_load(number, customer_key, route_key, "CANCELLED",
                 requested_pickup, requested_delivery,
                 cancelled_at=ts(2026, 11, 14, 15), created=ts(2026, 11, 12, 8))
        number += 1

    # ---------------- trips ----------------
    out.append("-- trips")
    trip_rows = {}

    def add_trip(trip_number, status, load_number, truck_key, dispatched_at, completed_at,
                 planned_miles, actual=None, loaded=None, empty=None):
        trip_id = uid("trip", trip_number)
        first_load = load_rows[load_number]
        trip_rows[trip_number] = dict(id=trip_id, status=status, loads=[load_number],
                                      truck=truck_key, first=first_load)
        stmt("trips",
             ["id", "number", "name", "total_distance", "dispatched_at", "completed_at", "cancelled_at",
              "status", "truck_id", "planned_distance_miles", "actual_distance_miles",
              "loaded_miles", "empty_miles", "created_at", "created_by", "version"],
             [q(trip_id), q(trip_number),
              q(f"Chuyến {trip_number} · {CUSTOMER[first_load['customer']]['short']}"),
              q(actual if actual is not None else planned_miles), q(dispatched_at), q(completed_at), q(None), q(status),
              q(uid("truck", truck_key)), q(round(planned_miles, 3)),
              q(round(actual, 3) if actual is not None else None),
              q(round(loaded, 3) if loaded is not None else None),
              q(round(empty, 3) if empty is not None else None),
              q(ts(2026, 5, 1, 8)), q(SEED_TAG), q(1)])

    completed_loads = [delivered_numbers[i] for i in (0, 5, 10, 15, 20, 25)]
    trip_no = 5001
    for idx, load_number in enumerate(completed_loads):
        lr = load_rows[load_number]
        miles = lr["distance"]
        add_trip(trip_no, "COMPLETED", load_number, lr["truck"],
                 lr["dispatched_at"], lr["delivered_at"],
                 miles, actual=miles * 1.28, loaded=miles, empty=miles * 0.28)
        trip_no += 1

    active_loads = list(range(1033, 1039))
    for idx, load_number in enumerate(active_loads):
        lr = load_rows[load_number]
        add_trip(trip_no, "ACTIVE", load_number, lr["truck"],
                 lr["dispatched_at"], None, lr["distance"])
        trip_no += 1

    # Loads without a truck have no trip yet: they are what the dispatch board shows as waiting.
    planned_loads = list(range(1039, 1043))
    for load_number in planned_loads:
        lr = load_rows[load_number]
        add_trip(trip_no, "PLANNED", load_number, lr["truck"], None, None, lr["distance"])
        trip_no += 1

    # ---------------- trip stops ----------------
    out.append("-- trip stops")
    for trip_number, trip in trip_rows.items():
        lr = trip["first"]
        origin, dest, _km, _price = ROUTES[lr["route"]]
        customer_key = lr["customer"]
        o = address(customer_key, origin)
        d = address(customer_key, dest)
        if trip["status"] == "COMPLETED":
            picked = dt.datetime.fromisoformat(lr["picked_up_at"])
            delivered = dt.datetime.fromisoformat(lr["delivered_at"])
            pickup_times = dict(arrived=(picked - dt.timedelta(minutes=35)).isoformat(timespec="seconds"),
                                started=picked.isoformat(timespec="seconds"),
                                completed=(picked + dt.timedelta(minutes=40)).isoformat(timespec="seconds"),
                                departed=(picked + dt.timedelta(minutes=55)).isoformat(timespec="seconds"),
                                status="DEPARTED")
            delivery_times = dict(arrived=(delivered - dt.timedelta(minutes=45)).isoformat(timespec="seconds"),
                                  started=(delivered - dt.timedelta(minutes=25)).isoformat(timespec="seconds"),
                                  completed=delivered.isoformat(timespec="seconds"),
                                  departed=(delivered + dt.timedelta(minutes=20)).isoformat(timespec="seconds"),
                                  status="DEPARTED")
        elif trip["status"] == "ACTIVE":
            if lr["picked_up_at"]:
                picked = dt.datetime.fromisoformat(lr["picked_up_at"])
                pickup_times = dict(arrived=(picked - dt.timedelta(minutes=30)).isoformat(timespec="seconds"),
                                    started=picked.isoformat(timespec="seconds"),
                                    completed=(picked + dt.timedelta(minutes=45)).isoformat(timespec="seconds"),
                                    departed=(picked + dt.timedelta(minutes=60)).isoformat(timespec="seconds"),
                                    status="DEPARTED")
                delivery_times = dict(arrived=None, started=None, completed=None, departed=None,
                                      status="EN_ROUTE")
            else:
                pickup_times = dict(arrived=None, started=None, completed=None, departed=None,
                                    status="EN_ROUTE")
                delivery_times = dict(arrived=None, started=None, completed=None, departed=None,
                                      status="PENDING")
        else:
            pickup_times = dict(arrived=None, started=None, completed=None, departed=None, status="PENDING")
            delivery_times = dict(arrived=None, started=None, completed=None, departed=None, status="PENDING")

        stops = [("pickup", o, pickup_times), ("delivery", d, delivery_times)]
        if lr["route"] in BREAK_POINT and trip["status"] == "COMPLETED":
            delivered = dt.datetime.fromisoformat(lr["delivered_at"])
            break_base = delivered - dt.timedelta(hours=5)
            stops.insert(1, ("break", BREAK_POINT[lr["route"]],
                             dict(arrived=break_base.isoformat(timespec="seconds"),
                                  started=(break_base + dt.timedelta(minutes=10)).isoformat(timespec="seconds"),
                                  completed=(break_base + dt.timedelta(minutes=40)).isoformat(timespec="seconds"),
                                  departed=(break_base + dt.timedelta(minutes=45)).isoformat(timespec="seconds"),
                                  status="DEPARTED")))
        for order, (stop_type, geo, times) in enumerate(stops, start=1):
            appointment_start = appointment_end = None
            if trip["status"] == "PLANNED":
                anchor = dt.datetime.fromisoformat(
                    lr["requested_pickup"] if stop_type == "pickup" else lr["requested_delivery"])
                appointment_start = anchor.isoformat(timespec="seconds")
                appointment_end = (anchor + dt.timedelta(hours=2)).isoformat(timespec="seconds")
            stmt("trip_stops",
                 ["id", "type", "trip_id", "order", "arrived_at", "load_id",
                  "address_line1", "address_line2", "address_city", "address_state",
                  "address_zip_code", "address_country",
                  "location_latitude", "location_longitude", "status",
                  "appointment_start", "appointment_end", "service_started_at",
                  "service_completed_at", "departed_at"],
                 [q(uid("tripstop", f"{trip_number}-{order}")), q(stop_type), q(trip["id"]), q(order),
                  q(times["arrived"]), q(uid("load", lr["number"])),
                  q(geo["line1"]), q(geo.get("line2")), q(geo["city"]), q(geo["state"]),
                  q(geo["zip"]), q(COUNTRY), q(geo["lat"]), q(geo["lon"]), q(times["status"]),
                  q(appointment_start), q(appointment_end),
                  q(times["started"]), q(times["completed"]), q(times["departed"])])

    # ---------------- trip driver assignments ----------------
    out.append("-- trip driver assignments")
    driver_keys = [d[0] for d in DRIVERS]
    for idx, (trip_number, trip) in enumerate(trip_rows.items()):
        truck_idx = next(i for i, t in enumerate(TRUCKS) if t[0] == trip["truck"])
        driver = TRUCKS[truck_idx][11]
        effective = ts(2026, 11, 14, 5) if trip["status"] == "ACTIVE" else ts(2026, 5, 1, 5)
        if trip["status"] == "PLANNED":
            effective = ts(2026, 11, 15, 5)
        stmt("trip_driver_assignments",
             ["id", "trip_id", "driver_id", "assignment_type", "assigned_at", "effective_from",
              "planned_miles", "actual_miles", "created_by"],
             [q(uid("tripdriver", trip_number)), q(trip["id"]), q(uid("employee", driver)),
              q("PRIMARY"), q(effective), q(effective), q(round(trip["first"]["distance"], 3)),
              q(round(trip["first"]["distance"] * 1.28, 3) if trip["status"] == "COMPLETED" else None),
              q(SEED_TAG)])

    # ---------------- invoices ----------------
    out.append("-- invoices (legacy shape: invoice_purpose IS NULL)")
    invoice_rows = []
    inv_no = 20260001
    issued_count = 0
    for idx, load_number in enumerate(delivered_numbers):
        lr = load_rows[load_number]
        c = CUSTOMER[lr["customer"]]
        delivered_date = dt.datetime.fromisoformat(lr["delivered_at"])
        issue = delivered_date + dt.timedelta(days=1)
        issue = issue.replace(hour=9, minute=0, second=0, microsecond=0)
        status = "SENT" if idx % 2 == 0 else "ISSUED"
        sent_at = issue.isoformat(timespec="seconds") if status == "SENT" else None
        due = issue + dt.timedelta(days=c["terms"])
        if idx == 31:
            due = None  # one open invoice intentionally has no due date
        subtotal = lr["cost"]
        tax = int(round(subtotal * TAX_RATE[lr["customer"]] / 100.0))
        total = subtotal + tax
        inv_id = uid("invoice", inv_no)
        invoice_rows.append(dict(id=inv_id, number=inv_no, load=load_number, customer=lr["customer"],
                                 subtotal=subtotal, tax=tax, total=total, status=status,
                                 issue=issue, due=due, sent_at=sent_at))
        stmt("invoices",
             ["id", "number", "type", "status", "tax_behavior", "notes", "due_date",
              "sent_at", "sent_to_email", "subtotal_amount", "subtotal_currency",
              "tax_total_amount", "tax_total_currency", "total_amount", "total_currency",
              "load_id", "customer_id", "economic_sign", "created_at", "created_by"],
             [q(inv_id), q(inv_no), q("CUSTOMER"), q(status), q("EXCLUSIVE"),
              q(f"Hóa đơn cước vận chuyển lô {load_number}."),
              q(due.isoformat(timespec="seconds") if due else None), q(sent_at), q(c["email"]),
              money(subtotal), q("VND"), money(tax), q("VND"), money(total), q("VND"),
              q(uid("load", load_number)), q(uid("customer", lr["customer"])), q(1),
              q(issue.isoformat(timespec="seconds")), q(SEED_TAG)])
        stmt("invoice_line_items",
             ["id", "invoice_id", "description", "type", "quantity", "order", "notes",
              "tax_rate_percent", "tax_amount", "tax_code", "amount_amount", "amount_currency"],
             [q(uid("invoiceline", inv_no)), q(inv_id),
              q(f"Cước vận chuyển {CITY[ROUTES[lr['route']][0]]['city']} – {CITY[ROUTES[lr['route']][1]]['city']}"),
              q("FREIGHT"), q(1), q(1), q(f"Lô {load_number}"),
              q(TAX_RATE[lr["customer"]]), money(tax), q("VAT"),
              money(subtotal), q("VND")])
        inv_no += 1
        issued_count += 1

    # Draft invoices for live loads, created in the current month.
    for offset, load_number in enumerate(range(1033, 1041)):
        lr = load_rows[load_number]
        c = CUSTOMER[lr["customer"]]
        issue = day(2026, 11, 1 + offset, 10)
        subtotal = lr["cost"]
        tax = int(round(subtotal * TAX_RATE[lr["customer"]] / 100.0))
        total = subtotal + tax
        inv_id = uid("invoice", inv_no)
        invoice_rows.append(dict(id=inv_id, number=inv_no, load=load_number, customer=lr["customer"],
                                 subtotal=subtotal, tax=tax, total=total, status="DRAFT",
                                 issue=issue, due=None, sent_at=None))
        stmt("invoices",
             ["id", "number", "type", "status", "tax_behavior", "notes", "due_date",
              "sent_at", "sent_to_email", "subtotal_amount", "subtotal_currency",
              "tax_total_amount", "tax_total_currency", "total_amount", "total_currency",
              "load_id", "customer_id", "economic_sign", "created_at", "created_by"],
             [q(inv_id), q(inv_no), q("CUSTOMER"), q("DRAFT"), q("EXCLUSIVE"),
              q(f"Hóa đơn nháp cho lô đang khai thác {load_number}."), q(None), q(None), q(c["email"]),
              money(subtotal), q("VND"), money(tax), q("VND"), money(total), q("VND"),
              q(uid("load", load_number)), q(uid("customer", lr["customer"])), q(1),
              q(issue.isoformat(timespec="seconds")), q(SEED_TAG)])
        stmt("invoice_line_items",
             ["id", "invoice_id", "description", "type", "quantity", "order", "notes",
              "tax_rate_percent", "tax_amount", "tax_code", "amount_amount", "amount_currency"],
             [q(uid("invoiceline", inv_no)), q(inv_id),
              q(f"Cước vận chuyển dự kiến lô {load_number}"), q("FREIGHT"), q(1), q(1),
              q("Hóa đơn nháp"), q(TAX_RATE[lr["customer"]]), money(tax), q("VAT"),
              money(subtotal), q("VND")])
        inv_no += 1

    # ---------------- payments (PENDING only: the only state the DB accepts) ----------------
    out.append("-- payments: PENDING with matching CREATE command event (DB forbids settlement states)")
    pay_no = 1
    for inv in invoice_rows:
        if inv["status"] not in ("ISSUED", "SENT"):
            continue
        if pay_no > 28:
            break
        c = CUSTOMER[inv["customer"]]
        geo = CITY[c["city"]]
        amount = int(round(inv["total"] * 0.4 / 1000.0)) * 1000
        recorded_at = inv["issue"] + dt.timedelta(days=10)
        if recorded_at > day(2026, 11, 13, 17):
            recorded_at = day(2026, 11, 13, 17)
        payment_id = uid("payment", pay_no)
        reference = f"UNC-2026-{pay_no:04d}"
        description = f"Đề nghị thanh toán 40% hóa đơn {inv['number']}"
        raw = f"{payment_id}|{amount}|VND"
        input_hash = hashlib.sha256(raw.encode("utf-8")).hexdigest()
        stmt("payments",
             ["id", "status", "description", "reference_number", "recorded_by_user_id", "recorded_at",
              "invoice_id", "amount_amount", "amount_currency",
              "billing_address_line1", "billing_address_line2", "billing_address_city",
              "billing_address_state", "billing_address_zip_code", "billing_address_country",
              "idempotency_key", "input_hash", "input_hash_version", "version", "created_by"],
             [q(payment_id), q("PENDING"), q(description), q(reference),
              q(uid("employee", "accountant")), q(recorded_at.isoformat(timespec="seconds")),
              q(inv["id"]), money(amount), q("VND"),
              q(c["line1"]), q(c["line2"]), q(geo["city"]), q(geo["state"]), q(geo["zip"]),
              q(COUNTRY), q(f"{SEED_TAG}-payment-{pay_no:03d}"), q(input_hash), q(1), q(0), q(SEED_TAG)])
        stmt("payment_command_events",
             ["id", "payment_id", "payment_version", "command_type", "previous_status",
              "new_status", "previous_description", "new_description",
              "previous_reference_number", "new_reference_number", "actor_id", "occurred_at", "reason"],
             [q(uid("paymentevent", pay_no)), q(payment_id), q(0), q("CREATE"), q(None),
              q("PENDING"), q(None), q(description), q(None), q(reference),
              q(uid("employee", "accountant")), q(recorded_at.isoformat(timespec="seconds")), q(None)])
        pay_no += 1

    # ---------------- expenses ----------------
    out.append("-- approved expenses (report cost mix)")
    monthly_revenue: dict[int, int] = {}
    for inv in invoice_rows:
        if inv["status"] in ("ISSUED", "SENT"):
            monthly_revenue[inv["issue"].month] = monthly_revenue.get(inv["issue"].month, 0) + inv["subtotal"]

    shares = [("fuel", 38), ("driver_pay", 27), ("toll", 12), ("maintenance", 10), ("other", 8), ("insurance", 5)]
    rows_per_category = {"fuel": 3, "driver_pay": 2, "toll": 1, "maintenance": 1, "other": 1, "insurance": 1}
    expense_no = 3001
    for month in range(5, 12):
        target = monthly_revenue.get(month, 0)
        ratio = 0.70 if month == 11 else 0.80
        total_expense = target * ratio
        last_day = 13 if month == 11 else 28
        for cat, share in shares:
            cat_total = int(round(total_expense * share / 100.0 / 1000.0)) * 1000
            count = rows_per_category[cat]
            weights = [0.45, 0.33, 0.22] if count == 3 else ([0.6, 0.4] if count == 2 else [1.0])
            for j in range(count):
                amount = int(round(cat_total * weights[j] / 1000.0)) * 1000
                expense_date = day(2026, month, min(last_day, 2 + (expense_no * 5 + j) % (last_day - 1)), 9)
                truck = TRUCKS[expense_no % 8]
                load_number = delivered_numbers[expense_no % len(delivered_numbers)]
                trip = trip_rows[5001 + (expense_no % 6)]
                employee_key = None
                if cat == "driver_pay":
                    employee_key = DRIVERS[expense_no % 12][0]
                stmt("expenses",
                     ["id", "number", "type", "status", "vendor_name", "expense_date",
                      "notes", "approved_by_id", "approved_at", "amount_amount", "amount_currency",
                      "category",
                      "truck_id", "truck_expense_truck_id", "truck_expense_category",
                      "odometer_reading", "quantity", "quantity_unit",
                      "load_id", "trip_id", "employee_id", "created_at", "created_by"],
                     [q(uid("expense", expense_no)), q(expense_no),
                      q("truck" if cat in ("fuel", "toll", "maintenance") else "general"),
                      q("APPROVED"),
                      q({
                          "fuel": "Cửa hàng xăng dầu Minh Long",
                          "driver_pay": "Chi trả lương tài xế",
                          "toll": "Trạm thu phí BOT",
                          "maintenance": "Xưởng bảo dưỡng Minh Long",
                          "other": "Văn phòng phẩm vận tải",
                          "insurance": "Bảo hiểm hư cấu Minh Long",
                      }[cat]),
                      q(expense_date.isoformat(timespec="seconds")),
                      q(f"Chi phí demo tháng {month} - {cat}."),
                      q(uid("employee", "accountant")),
                      q((expense_date + dt.timedelta(hours=3)).isoformat(timespec="seconds")),
                      money(amount), q("VND"), q(cat.upper()),
                      q(uid("truck", truck[0])),
                      q(uid("truck", truck[0]) if cat in ("fuel", "maintenance") else None),
                      q(cat if cat in ("fuel", "maintenance") else None),
                      q(120_000 + expense_no), q(120 if cat == "fuel" else None),
                      q("liter" if cat == "fuel" else None),
                      q(uid("load", load_number) if cat in ("fuel", "toll") else None),
                      q(trip["id"] if cat in ("fuel", "toll") else None),
                      q(uid("employee", employee_key) if employee_key else None),
                      q(ts(2026, 5, 1, 8)), q(SEED_TAG)])
                expense_no += 1

    # ---------------- documents ----------------
    out.append("-- document metadata (no blob is uploaded)")
    doc_no = 1
    for load_number in delivered_numbers[:15]:
        lr = load_rows[load_number]
        dest = ROUTES[lr["route"]][1]
        geo = city_geo = CITY[dest]
        captured = dt.datetime.fromisoformat(lr["delivered_at"]) + dt.timedelta(hours=1)
        stmt("documents",
             ["id", "owner_type", "file_name", "original_file_name", "content_type",
              "file_size_bytes", "blob_path", "blob_container", "type", "status", "description",
              "uploaded_by_id", "load_id", "capture_latitude", "capture_longitude", "captured_at",
              "created_at", "created_by"],
             [q(uid("document", doc_no)), q("load"), q(f"POD_{load_number}.pdf"),
              q(f"BienBanGiaoHang_{load_number}.pdf"), q("application/pdf"),
              q(120_000 + doc_no * 3_700), q(f"demo-seed/loads/{load_number}/pod.pdf"),
              q("demo-seed"), q("proof_of_delivery"), q("active"),
              q(f"Biên bản giao hàng lô {load_number}."),
              q(uid("employee", "dispatcher")), q(uid("load", load_number)),
              q(geo["lat"] + 0.0005), q(geo["lon"] + 0.0005),
              q(captured.isoformat(timespec="seconds")), q(ts(2026, 5, 20, 9)), q(SEED_TAG)])
        doc_no += 1

    for idx, truck in enumerate(TRUCKS[:5]):
        stmt("documents",
             ["id", "owner_type", "file_name", "original_file_name", "content_type",
              "file_size_bytes", "blob_path", "blob_container", "type", "status", "description",
              "uploaded_by_id", "truck_id", "captured_at", "created_at", "created_by"],
             [q(uid("document", doc_no)), q("truck"), q(f"Inspection_{truck[1]}.jpg"),
              q(f"AnhKiemTra_{truck[1]}.jpg"), q("image/jpeg"),
              q(240_000 + doc_no * 5_100), q(f"demo-seed/trucks/{truck[1]}/inspection.jpg"),
              q("demo-seed"), q("inspection"), q("active"),
              q(f"Ảnh kiểm tra tình trạng xe {truck[1]}."),
              q(uid("employee", "dispatcher")), q(uid("truck", truck[0])),
              q(ts(2026, 11, 5 + idx, 8)), q(ts(2026, 11, 5 + idx, 8)), q(SEED_TAG)])
        doc_no += 1

    for idx in range(5):
        load_number = delivered_numbers[-1 - idx]
        stmt("documents",
             ["id", "owner_type", "file_name", "original_file_name", "content_type",
              "file_size_bytes", "blob_path", "blob_container", "type", "status", "description",
              "uploaded_by_id", "load_id", "captured_at", "created_at", "created_by"],
             [q(uid("document", doc_no)), q("load"), q(f"CargoPhoto_{load_number}.jpg"),
              q(f"AnhHangHoa_{load_number}.jpg"), q("image/jpeg"),
              q(180_000 + doc_no * 2_300), q(f"demo-seed/loads/{load_number}/cargo.jpg"),
              q("demo-seed"), q("photo"), q("active"),
              q(f"Ảnh hàng hóa lô {load_number}."),
              q(uid("employee", "cskh")), q(uid("load", load_number)),
              q(ts(2026, 11, 10, 9)), q(ts(2026, 11, 10, 9)), q(SEED_TAG)])
        doc_no += 1

    # ---------------- notifications ----------------
    out.append("-- notifications")
    notes = [
        ("admin", "Lô hàng quá hạn cần xử lý", "Lô 1035 đã trễ hẹn giao 6 giờ. Điều phối cần liên hệ khách hàng.", False, "overdue-1035", "CRITICAL", "LOAD_OVERDUE"),
        ("dispatcher", "Cảnh báo giao hàng trong 4 giờ", "Hai lô 1033 và 1034 sẽ đến hạn giao trong hôm nay.", False, "risk-1033-1034", "HIGH", "LOAD_DELIVERY_RISK"),
        ("accountant", "Hóa đơn chờ đối soát", "Có 8 hóa đơn nháp tháng 11 cần hoàn tất trước khi phát hành.", True, "draft-invoices-nov", "MEDIUM", "INVOICE_DRAFT_PENDING"),
        ("ops", "Báo cáo điều hành tháng 10", "Báo cáo doanh thu và chi phí tháng 10 đã sẵn sàng để xem.", True, "monthly-report-oct", "INFO", "REPORT_READY"),
        ("payroll", "Chốt bảng lương tháng 11", "Kỳ lương tháng 11 sẽ chốt vào ngày 25. Vui lòng kiểm tra giờ chạy.", True, "payroll-nov-reminder", "MEDIUM", "PAYROLL_REMINDER"),
    ]
    for idx, (who, title, message, read, dedupe, severity, event_type) in enumerate(notes, start=1):
        stmt("notifications",
             ["id", "title", "message", "is_read", "created_date", "recipient_employee_id", "dedupe_key",
              "severity", "event_type"],
             [q(uid("notification", idx)), q(title), q(message), q(read),
              q(ts(2026, 11, 12 + (idx % 3), 8 + idx)), q(uid("employee", who)),
              q(f"{SEED_TAG}-{dedupe}"), q(severity), q(event_type)])

    # ---------------- sequence alignment ----------------
    out.append("-- keep identity sequences ahead of the explicit demo numbers")
    out.append("SELECT setval(pg_get_serial_sequence('loads', 'number'), 1045, true);")
    out.append("SELECT setval(pg_get_serial_sequence('trips', 'number'), 5016, true);")
    out.append("SELECT setval(pg_get_serial_sequence('invoices', 'number'), 20260040, true);")
    out.append("SELECT setval(pg_get_serial_sequence('expenses', 'number'), 3061, true);")
    out.append("")
    out.append("COMMIT;")

    return "\n".join(out) + "\n"


if __name__ == "__main__":
    sql = build()
    target = sys.argv[1] if len(sys.argv) > 1 else None
    if target:
        with open(target, "w", encoding="utf-8") as handle:
            handle.write(sql)
        print(f"wrote {target} ({len(sql)} bytes)")
    else:
        sys.stdout.write(sql)
