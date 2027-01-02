#!/usr/bin/env python3
"""Check a generated demo dataset without a database.

scripts/demo/verify-demo.sql proves what SQL can see. This script reads the SQL file itself and compares it
with the reference tables, which are not in the database:

* road distances (item 4): every stretch between two stops is driven at a possible speed, no stretch is
  longer than four hours, and the distance of a trip is the sum of its stretches;
* tolls (item 6): what a trip pays is what the stations and expressways on its route charge its toll group;
* places (item 2): every address in the file is a place of the reference table with its own coordinates;
* container numbers (item 5) carry a correct ISO 6346 check digit;
* the text (item 8): no word tells the reader that the data is invented, and the tag stands only in created_by;
* the file (item 1): the same anchor date gives the same bytes, and the committed file is what the generator writes.

Usage:
    python3 scripts/demo/check_demo_seed.py                      # the committed file, default anchor
    python3 scripts/demo/check_demo_seed.py --anchor 2027-01-20  # another anchor date, generated in memory
"""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import math
import pathlib
import re
import sys

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import generate_demo_seed as generator  # noqa: E402

SEED_FILE = HERE.parent.parent / "src/main/resources/db/demo/seed-demo.sql"
KM_PER_MILE = 1.609344
FORBIDDEN = re.compile(r"demo|\btest|\bseed|\bfake|\bsample|hư cấu|giả lập|giả định|dữ liệu mẫu|minh họa", re.IGNORECASE)
CITY_CENTRES = {
    "Hồ Chí Minh": (10.7769, 106.7009), "Hà Nội": (21.0278, 105.8342), "Đà Nẵng": (16.0544, 108.2022),
    "Hải Phòng": (20.8449, 106.6881), "Cần Thơ": (10.0452, 105.7469), "Huế": (16.4637, 107.5909),
    "Biên Hòa": (10.9574, 106.8427), "Thủ Dầu Một": (10.9804, 106.6519), "Nha Trang": (12.2388, 109.1967),
    "Quy Nhơn": (13.7820, 109.2194), "Vĩnh Long": (10.2538, 105.9722), "Mỹ Tho": (10.3600, 106.3600),
    "Bắc Ninh": (21.1861, 106.0763), "Hưng Yên": (20.6464, 106.0511), "Vinh": (18.6796, 105.6813)}
# Provinces that stopped existing on 1 July 2025. A ward may still carry such a name, e.g. Phường Hà Nam in Ninh Bình.
MERGED_AWAY = ("Bình Dương", "Long An", "Tiền Giang", "Bà Rịa", "Bình Định", "Phú Yên", "Quảng Nam", "Thừa Thiên",
               "Hải Dương", "Vĩnh Phúc", "Bắc Giang", "Hà Nam", "Nam Định", "Quảng Bình", "Ninh Thuận", "Bình Thuận")


class Problems(list):
    def expect(self, condition: bool, item: str, message: str) -> None:
        if not condition:
            self.append(f"mục {item}: {message}")


# --------------------------------------------------------------------------
# Reading the file
# --------------------------------------------------------------------------
TOKEN = re.compile(r"'(?:[^']|'')*'|[(),;]|[^\s(),;']+")


def tables(sql: str) -> dict[str, list[dict]]:
    """The rows of every INSERT ... VALUES statement, as text values by column name."""
    found: dict[str, list[dict]] = {}
    for match in re.finditer(r"^INSERT INTO (\w+) \(([^)]*)\)[^;']*?VALUES\s", sql, re.MULTILINE):
        columns = [name.strip().strip('"') for name in match.group(2).split(",")]
        rows, row, depth = found.setdefault(match.group(1), []), [], 0
        for token in TOKEN.finditer(sql, match.end()):
            text = token.group()
            if text == "(":
                depth, row = depth + 1, []
            elif text == ")":
                depth -= 1
                if len(row) != len(columns):
                    raise ValueError(f"{match.group(1)}: {len(row)} values for {len(columns)} columns")
                rows.append(dict(zip(columns, row)))
            elif depth and text != ",":
                row.append(None if text == "NULL" else text[1:-1].replace("''", "'") if text[0] == "'" else text)
            elif text != ",":
                break  # ON CONFLICT, the end of the rows
    return found


def moment(value: str | None) -> dt.datetime | None:
    return dt.datetime.fromisoformat(value) if value else None


def straight_km(a: tuple[float, float], b: tuple[float, float]) -> float:
    (lat1, lon1), (lat2, lon2) = [tuple(map(math.radians, point)) for point in (a, b)]
    return 12742 * math.asin(math.sqrt(math.sin((lat2 - lat1) / 2) ** 2
                                       + math.cos(lat1) * math.cos(lat2) * math.sin((lon2 - lon1) / 2) ** 2))


class Reference:
    """The reference tables, read here on their own: nothing below calls the simulation."""

    def __init__(self) -> None:
        self.places = json.loads((HERE / "reference/places.json").read_text(encoding="utf-8"))["places"]
        self.prices = json.loads((HERE / "reference/prices.json").read_text(encoding="utf-8"))
        self.matrix = json.loads((HERE / "reference/road-distances.json").read_text(encoding="utf-8"))
        self.index = {place["key"]: position for position, place in enumerate(self.places)}
        self.by_point = {(place["lat"], place["lon"]): place for place in self.places}

    def km(self, a: dict, b: dict) -> float:
        return min(self.matrix[a["key"]][self.index[b["key"]]], self.matrix[b["key"]][self.index[a["key"]]])

    def toll(self, a: dict, b: dict, group: int, day: dt.date) -> float:
        """What the road from a to b charges a truck of a toll group on a day."""
        low, high = sorted((a["corridor_km"], b["corridor_km"]))
        if low == high:
            rows = [row["items"] for row in self.prices["tolls"]["regional"] if {a["zone"], b["zone"]} == set(row["between"])]
            return sum(item["rates"][group - 1] for item in rows[0]) if rows else 0
        total = 0.0
        for section in self.prices["tolls"]["corridor"]:
            if section.get("since", "") > day.isoformat():
                continue
            if "at_km" in section:
                total += section["rates"][group - 1] * (low <= section["at_km"] <= high)
            else:
                length = section["to_km"] - section["from_km"]
                total += section["rates"][group - 1] * max(0, min(high, section["to_km"]) - max(low, section["from_km"])) / length
        return total


# --------------------------------------------------------------------------
# Checks
# --------------------------------------------------------------------------
def check_places(rows: dict, reference: Reference, problems: Problems) -> None:
    points = {(place["lat"], place["lon"]) for place in reference.places}
    problems.expect(len(points) == len(reference.places), "2", "hai địa điểm trùng tọa độ")
    for place in reference.places:
        point = (place["lat"], place["lon"])
        problems.expect(bool(re.match(r"(Phường|Xã|Đặc khu) ", place["ward"] or "")), "2", f"{place['name']} thiếu phường, xã")
        near = [city for city, centre in CITY_CENTRES.items() if straight_km(point, centre) < 1]
        problems.expect(not near, "2", f"{place['name']} dùng tọa độ trung tâm {near}")
    for stop in rows["trip_stops"]:
        place = reference.by_point.get((float(stop["location_latitude"]), float(stop["location_longitude"])))
        problems.expect(place is not None and (place["line1"], place["ward"], place["province"])
                        == (stop["address_line1"], stop["address_line2"], stop["address_state"]),
                        "2", f"điểm dừng {stop['address_line1']} không có trong bảng địa điểm")
    for table, lines in rows.items():
        for line in lines:
            for column, value in line.items():
                if value and re.search("address|hometown", column) and not column.endswith("address_line2"):
                    old = [name for name in MERGED_AWAY if name in value]
                    problems.expect(not old, "2", f"{table}.{column} còn tên tỉnh cũ {old}: {value}")


def check_driving(rows: dict, reference: Reference, problems: Problems) -> dict:
    trips = {trip["id"]: trip for trip in rows["trips"]}
    stops: dict[str, list[dict]] = {}
    for stop in rows["trip_stops"]:
        stops.setdefault(stop["trip_id"], []).append(stop)
    slowest, fastest, longest = math.inf, 0.0, 0.0
    for trip_id, calls in stops.items():
        trip, km, hours = trips[trip_id], 0.0, 0.0
        calls.sort(key=lambda stop: int(stop["order"]))
        for before, after in zip(calls, calls[1:]):
            arrived, left = moment(after["arrived_at"]), moment(before["departed_at"])
            if arrived is None or left is None:
                continue
            a, b = (reference.by_point[(float(s["location_latitude"]), float(s["location_longitude"]))] for s in (before, after))
            road = 0.0 if a is b else reference.km(a, b)
            drive = (arrived - left).total_seconds() / 3600
            km, hours, longest = km + road, hours + drive, max(longest, drive)
            problems.expect(drive <= 4, "4", f"chuyến {trip['number']} lái liền {drive:.2f} giờ")
            problems.expect(road <= 62 * drive + 1, "4", f"chuyến {trip['number']} đi {road:.0f} km trong {drive:.2f} giờ")
        if trip["status"] != "COMPLETED":
            continue
        actual = float(trip["actual_distance_miles"]) * KM_PER_MILE
        problems.expect(km <= actual * 1.02 and actual - km < 420, "4", f"chuyến {trip['number']}: tổng chặng {km:.0f} km, ghi {actual:.0f} km")
        if km > 5:
            slowest, fastest = min(slowest, km / hours), max(fastest, km / hours)
            problems.expect(30 <= km / hours <= 60, "4", f"chuyến {trip['number']} chạy trung bình {km / hours:.0f} km/h giữa các điểm")
    return {"km/h chậm nhất": round(slowest, 1), "km/h nhanh nhất": round(fastest, 1), "giờ lái liền dài nhất": round(longest, 2)}


def check_tolls(rows: dict, reference: Reference, problems: Problems) -> dict:
    """Compare the toll slips of one-way trips with the reference; the slip names the toll group."""
    paid: dict[str, list[dict]] = {}
    for slip in rows["expenses"]:
        if slip["category"] == "TOLL":
            paid.setdefault(slip["trip_id"], []).append(slip)
    stops: dict[str, list[dict]] = {}
    for stop in rows["trip_stops"]:
        stops.setdefault(stop["trip_id"], []).append(stop)
    compared = 0
    for trip in rows["trips"]:
        calls = sorted(stops[trip["id"]], key=lambda stop: int(stop["order"]))
        work = [stop for stop in calls if stop["type"] != "BREAK"]
        slips = paid.get(trip["id"], [])
        if trip["status"] != "COMPLETED" or not slips:
            continue
        group = int(re.search(r"nhóm (\d)", slips[0]["notes"]).group(1))
        # Some expressways began to charge during the period, so each stretch counts on the day it was driven.
        places = [(reference.by_point[(float(s["location_latitude"]), float(s["location_longitude"]))],
                   moment(s["arrived_at"]).date()) for s in work]
        between = sum(reference.toll(a, b, group, day) for (a, _), (b, day) in zip(places, places[1:]) if a is not b)
        total = sum(float(slip["amount_amount"]) for slip in slips)
        if between > 1_000_000:  # the way to the first stop and home is small on these
            compared += 1
            problems.expect(between * 0.97 <= total <= between * 1.25, "6",
                            f"chuyến {trip['number']} trả {total:,.0f} đ, bảng phí {between:,.0f} đ")
    problems.expect(compared >= 20, "6", f"chỉ so được phí đường bộ của {compared} chuyến")
    return {"số chuyến đã so phí đường bộ": compared}


def check_containers(rows: dict, problems: Problems) -> None:
    letters = {}
    value = 10
    for letter in "ABCDEFGHIJKLMNOPQRSTUVWXYZ":
        value += value % 11 == 0
        letters[letter] = value
        value += 1
    for box in rows["containers"]:
        number = box["number"]
        total = sum((letters[c] if c.isalpha() else int(c)) * 2 ** position for position, c in enumerate(number[:10]))
        problems.expect(bool(re.fullmatch(r"[A-Z]{3}U\d{7}", number)) and total % 11 % 10 == int(number[10]), "5", f"số container {number} sai số kiểm tra")


def check_text(sql: str, rows: dict, problems: Problems) -> None:
    for table, lines in rows.items():
        for line in lines:
            for column, value in line.items():
                if value and column == "created_by":
                    problems.expect(value == generator.SEED_TAG, "8", f"{table}.created_by = {value}")
                elif value:
                    problems.expect(not FORBIDDEN.search(value), "8", f"{table}.{column}: {value}")
                    problems.expect(not re.search(r"\d\.\d{1,2} (lít|tấn|kg|km)\b", value), "8", f"{table}.{column} viết số kiểu Anh: {value}")
    for word in ("DISABLE TRIGGER", "session_replication_role", "ALTER TABLE", "TRUNCATE", "DELETE FROM", "DROP "):
        problems.expect(word.lower() not in sql.lower(), "8", f"file seed có lệnh {word}")


def check(sql: str) -> tuple[Problems, dict]:
    problems, rows, reference = Problems(), tables(sql), Reference()
    check_places(rows, reference, problems)
    facts = check_driving(rows, reference, problems)
    facts |= check_tolls(rows, reference, problems)
    check_containers(rows, problems)
    check_text(sql, rows, problems)
    return problems, facts


def main() -> int:
    parser = argparse.ArgumentParser(description="Check the demo dataset file.")
    parser.add_argument("--anchor", type=dt.date.fromisoformat, default=generator.DEFAULT_ANCHOR)
    options = parser.parse_args()
    sql, again = generator.build(options.anchor), generator.build(options.anchor)
    problems, facts = check(sql)
    digest = hashlib.sha256(sql.encode()).hexdigest()
    problems.expect(sql == again, "1", "hai lần sinh cho hai nội dung khác nhau")
    if options.anchor == generator.DEFAULT_ANCHOR:
        problems.expect(SEED_FILE.read_text(encoding="utf-8") == sql, "1", f"{SEED_FILE.name} không phải do generator hiện tại sinh ra")
    print(f"mốc {options.anchor}, sha256 {digest}")
    for name, value in facts.items():
        print(f"  {name}: {value}")
    for problem in problems[:20]:
        print(f"KHÔNG ĐẠT {problem}")
    print("ĐẠT" if not problems else f"{len(problems)} lỗi")
    return 1 if problems else 0


if __name__ == "__main__":
    raise SystemExit(main())
