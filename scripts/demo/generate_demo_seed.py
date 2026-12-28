#!/usr/bin/env python3
"""Generate the deterministic demo dataset for a *demo* tenant database.

The script only writes SQL text. It never connects to a database. The emitted
file is applied by scripts/seed-demo.sh, which refuses to run unless the target
database name contains "demo" and DEMO_SEED_CONFIRM=YES.

Design rules:
  * the anchor date is "today" of the dataset; the same anchor gives the same bytes;
  * every identifier is UUIDv5 over a fixed namespace -> deterministic;
  * every row carries created_by = 'demo-seed-v2' where the column exists, and nothing
    a user reads says that the data is not real;
  * one currency only (VND);
  * no real person, company, tax id or phone number is used;
  * payment rows are only created in the one state the database permits
    (PENDING with a matching payment_command_events CREATE row);
  * rows are inserted with ON CONFLICT DO NOTHING so a re-run cannot duplicate.

The content comes from three places: demo_master_data.py (people, trucks, customers, lanes),
reference/*.json (places, road distances, prices) and demo_operations.py (the simulation).

Run:
    python3 scripts/demo/generate_demo_seed.py > src/main/resources/db/demo/seed-demo.sql
    python3 scripts/demo/generate_demo_seed.py --anchor 2027-01-20 /tmp/seed.sql
"""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import math
import pathlib
import random
import sys
import uuid

sys.path.insert(0, str(pathlib.Path(__file__).parent))

import demo_master_data as master  # noqa: E402
from demo_operations import SEED, VN, Load, Stop, Trip, World, at, floor_half_hour, minutes, thousands  # noqa: E402

NS = uuid.UUID("7f2c1f7e-5a6b-5c4d-9e8f-1a2b3c4d5e6f")
SEED_TAG = "demo-seed-v2"
DEFAULT_ANCHOR = dt.date(2026, 12, 28)
COUNTRY = "Việt Nam"
KG_PER_POUND = 0.45359237
CUBIC_FEET_PER_M3 = 35.3147
MILES_PER_KM = 0.621371
NUMBERED = {"loads", "trips", "invoices", "expenses"}  # number is GENERATED ALWAYS
ROWS_PER_INSERT = 100


def uid(kind: str, key: object) -> str:
    return str(uuid.uuid5(NS, f"{kind}:{key}"))


def q(value) -> str:
    if value is None:
        return "NULL"
    if isinstance(value, bool):
        return "TRUE" if value else "FALSE"
    if isinstance(value, (int, float)):
        return str(value)
    if isinstance(value, dt.datetime):
        return "'" + value.replace(second=0, microsecond=0).isoformat(timespec="seconds") + "'"
    return "'" + str(value).replace("'", "''") + "'"


def pounds(kg: float) -> float:
    return round(kg / KG_PER_POUND, 2)


def cubic_feet(m3: float) -> float:
    return round(m3 * CUBIC_FEET_PER_M3, 2)


def miles(km: float) -> float:
    return round(km * MILES_PER_KM, 3)


def phone(serial: int) -> str:
    """Prefixes 060-064 are not allocated in the national numbering plan."""
    digits = f"062{(serial * 7_368_787 + 2_718_281) % 10_000_000:07d}"
    return f"{digits[:4]} {digits[4:7]} {digits[7:]}"


def tax_check_digit(first_nine: str) -> int:
    """The tenth digit of a valid Vietnamese tax code; 10 means that no digit is valid."""
    weights = (31, 29, 23, 19, 17, 13, 7, 5, 3)
    return 10 - sum(int(digit) * weight for digit, weight in zip(first_nine, weights)) % 11


def tax_code(office: str, serial: int) -> str:
    """Ten digits like a tax code, with a check digit that is always wrong."""
    first_nine = f"{office}{(serial * 57_911 + 42_097) % 100_000:05d}"
    return f"{first_nine}{(tax_check_digit(first_nine) + 4) % 10}"


def add_years(day: dt.date, years: int) -> dt.date:
    try:
        return day.replace(year=day.year + years)
    except ValueError:  # 29 February
        return day.replace(year=day.year + years, day=28)


# ==========================================================================
# Builders
# ==========================================================================
class SqlWriter:
    def __init__(self) -> None:
        self.out: list[str] = []

    def note(self, text: str) -> None:
        self.out.append(f"-- {text}")

    def rows(self, table: str, columns: str, rows: list[list]) -> None:
        names = ", ".join(f'"{name}"' if name == "order" else name for name in columns.split())
        override = " OVERRIDING SYSTEM VALUE" if table in NUMBERED else ""
        for first in range(0, len(rows), ROWS_PER_INSERT):
            values = ",\n".join("(" + ",".join(q(value) for value in row) + ")"
                                for row in rows[first:first + ROWS_PER_INSERT])
            self.out.append(f"INSERT INTO {table} ({names}){override} VALUES\n{values}\nON CONFLICT DO NOTHING;")


class Seed:
    def __init__(self, anchor: dt.date) -> None:
        self.world = World(anchor)
        self.sql = SqlWriter()
        self.now = self.world.now
        self.places = self.world.places
        self.rng = random.Random(f"{SEED}-paperwork")
        self.customer = {row.key: row for row in master.CUSTOMERS}
        self.staff = {row[0]: uid("employee", row[0]) for row in master.OFFICE}
        self.driver_name = {row.key: f"{row.first} {row.last}" for row in master.DRIVERS}
        self.invoices = self._plan_invoices()

    # ---- helpers ---------------------------------------------------------
    def past(self, moment: dt.datetime | None) -> dt.datetime | None:
        return moment if moment and moment <= self.now else None

    def address(self, key: str) -> list:
        """line1, line2, city, state, zip, country"""
        place = self.places[key]
        return [place["line1"], place["ward"], place["province"], place["province"], place["postcode"], COUNTRY]

    def point(self, key: str) -> list:
        return [self.places[key]["lat"], self.places[key]["lon"]]

    def workday(self, moment: dt.datetime, days: int) -> dt.datetime:
        day = moment.date()
        while days:
            day += dt.timedelta(days=1)
            if not self.world.prices.is_off(day):
                days -= 1
        return at(day, self.rng.randint(8, 16), self.rng.randint(0, 59))

    # ---- people and customers --------------------------------------------
    def customers(self) -> None:
        self.sql.note("customers")
        rows = []
        for index, row in enumerate(master.CUSTOMERS, start=1):
            rows.append([uid("customer", row.key), row.code, row.name, f"vantai@{row.domain}", phone(100 + index), "ACTIVE",
                         row.notes, tax_code(row.tax_office, index), False, *self.address(row.site), row.terms, "VND",
                         row.contact, phone(200 + index), at(dt.date.fromisoformat(row.since), 9, index * 3), SEED_TAG])
        self.sql.rows("customers",
                      "id code name email phone status notes tax_id is_vat_exempt address_line1 address_line2 address_city "
                      "address_state address_zip_code address_country payment_terms_days default_currency contact_name "
                      "contact_phone created_at created_by", rows)

    def roles(self) -> None:
        self.sql.note("tenant roles (authorization uses tenant_roles.name + employees.role_id)")
        self.sql.rows("tenant_roles", "id name display_name normalized_name",
                      [[uid("role", name), name, display, name] for name, display, _, _ in master.ROLES])
        self.sql.rows("tenant_role_claims", "id claim_type claim_value role_id",
                      [[uid("roleclaim", name), kind, value, uid("role", name)] for name, _, kind, value in master.ROLES])

    def employees(self) -> None:
        self.sql.note("office staff and drivers")
        depot = self.address("depot_hcm")
        rows = []
        for index, (key, first, last, mailbox, role, salary, joined) in enumerate(master.OFFICE, start=1):
            rows.append([uid("employee", key), f"{mailbox}@{master.CARRIER_DOMAIN}", first, last, phone(300 + index), "MONTHLY",
                         "ACTIVE", at(dt.date.fromisoformat(joined), 8), uid("role", role), salary, "VND", "OFFICE_STAFF",
                         f"Văn phòng {master.CARRIER}", *depot[1:], at(dt.date.fromisoformat(joined), 9), SEED_TAG])
        for index, driver in enumerate(master.DRIVERS, start=1):
            home = self.address("depot_hph" if driver.key == "d12" else "depot_hcm")
            street = "Đình Vũ" if driver.key == "d12" else "Nguyễn Thị Định"
            rows.append([uid("employee", driver.key), f"taixe{index:02d}@{master.CARRIER_DOMAIN}", driver.first, driver.last,
                         phone(400 + index), "MONTHLY", "ACTIVE", at(dt.date.fromisoformat(driver.joined), 8),
                         uid("role", "DRIVER"), driver.base_salary, "VND", "DRIVER",
                         f"{37 + index * 23}/{index % 7 + 2} đường {street}", *home[1:],
                         at(dt.date.fromisoformat(driver.joined), 9), SEED_TAG])
        self.sql.rows("employees",
                      "id email first_name last_name phone_number salary_type status joined_date role_id salary_amount "
                      "salary_currency employee_type address_line1 address_line2 address_city address_state address_zip_code "
                      "address_country created_at created_by", rows)

        kind_of = {key: truck for truck in master.TRUCKS for key in truck.drivers}
        profiles, licences = [], []
        for index, driver in enumerate(master.DRIVERS, start=1):
            home = "Phường Đông Hải, Hải Phòng" if driver.key == "d12" else "Phường Cát Lái, Hồ Chí Minh"
            profiles.append([uid("driverprofile", driver.key), uid("employee", driver.key), driver.born, "MALE", COUNTRY,
                             "SINGLE" if index % 5 == 4 else "MARRIED",
                             "Trung cấp nghề lái xe" if index % 3 == 0 else "Trung học phổ thông",
                             driver.hometown, home, driver.hometown, SEED_TAG])
            issued = self.world.anchor - dt.timedelta(days=driver.licence_age_days)
            truck = kind_of[driver.key]
            new_law = issued >= dt.date(2025, 1, 1)
            if truck.is_tractor:
                licence_class, years = ("CE" if new_law else "FC"), 5
            elif truck.gross_kg > 7_500:
                licence_class, years = "C", 5
            else:
                licence_class, years = ("C1", 10) if new_law else ("C", 5)
            by_police = issued >= dt.date(2025, 3, 1)
            licences.append([uid("license", driver.key), uid("employee", driver.key),
                             f"99{(index * 412_345_677 + 1_234_567) % 10 ** 10:010d}", licence_class, "", "VN", "Hồ Chí Minh",
                             "Phòng Cảnh sát giao thông Hồ Chí Minh" if by_police else "Sở Giao thông vận tải Hồ Chí Minh",
                             at(issued, 0), at(add_years(issued, years), 0),
                             at(self.world.anchor + dt.timedelta(days=38 + index * 19), 0), "active",
                             {3: 10, 9: 8, 11: 10}.get(index, 12), at(max(issued, dt.date.fromisoformat(driver.joined)), 9),
                             SEED_TAG])
        self.sql.rows("driver_profiles",
                      "id employee_id date_of_birth gender nationality marital_status education_level permanent_address "
                      "temporary_address hometown created_by", profiles)
        self.sql.rows("driver_licenses",
                      "id employee_id license_number license_class endorsements issuing_country issuing_region issued_place "
                      "issued_date expires_at medical_cert_expires_at status remaining_points created_at created_by", licences)

    # ---- fleet -----------------------------------------------------------
    def _where_is(self, truck: master.Truck) -> tuple[str, str]:
        """Status and last known place of a truck at the anchor."""
        for trip in self.world.trips:
            if trip.truck is truck and trip.status == "ACTIVE":
                reached = [stop.place for stop in trip.stops if stop.arrived <= self.now]
                return "IN_USE", reached[-1] if reached else trip.start_place
        workshop = any(row.truck is truck and "chạy thử" in row.work for row in self.world.services)
        return ("MAINTENANCE" if workshop else "AVAILABLE"), self.world.position[truck.key]

    def trucks(self) -> None:
        self.sql.note("trucks")
        rows = []
        for index, truck in enumerate(master.TRUCKS):
            status, place = self._where_is(truck)
            lat, lon = self.point(place)
            bought = dt.date(truck.year, 3 + index % 9, 4 + index)
            if truck.starts_day > 30:
                bought = self.world.start + dt.timedelta(days=truck.starts_day - 6)
            vin = "RLK" + "".join("ABCDEFGHJKLMNPRSTUVWXYZ0123456789"[byte % 33] for byte in uuid.UUID(uid("vin", truck.key)).bytes[:8])
            rows.append([uid("truck", truck.key), truck.number, truck.kind, truck.payload_kg, status, truck.make, truck.model,
                         truck.year, f"{vin}{200_113 + index * 7_919}", truck.plate, "Hải Phòng" if truck.depot == "depot_hph" else "Hồ Chí Minh",
                         False, uid("employee", truck.drivers[0]),
                         uid("employee", truck.drivers[1]) if len(truck.drivers) > 1 else None, "", False,
                         *self.address(place), round(lat + (index % 4 - 1.5) * 0.00018, 6), round(lon + (index % 3 - 1) * 0.00021, 6),
                         1, at(bought, 9)])
        self.sql.rows("trucks",
                      "id number type vehicle_capacity status make model year vin license_plate license_plate_state "
                      "is_hazmat_placarded main_driver_id secondary_driver_id adr_equipment_allowed_classes "
                      "adr_equipment_is_adr_certified current_address_line1 current_address_line2 current_address_city "
                      "current_address_state current_address_zip_code current_address_country current_location_latitude "
                      "current_location_longitude version created_at", rows)

    def terminals(self) -> None:
        self.sql.note("terminals")
        rows = []
        for key, code, opening, closing, note in master.TERMINALS:
            rows.append([uid("terminal", key), self.places[key]["name"], code, "VN", "SEA_PORT", note, *self.address(key),
                         *self.point(key), opening, closing, at(dt.date(2021, 3, 2), 9), SEED_TAG])
        self.sql.rows("terminals",
                      "id name code country_code type notes address_line1 address_line2 address_city address_state "
                      "address_zip_code address_country latitude longitude working_hours_open working_hours_close "
                      "created_at created_by", rows)

    def containers(self) -> None:
        self.sql.note("containers")
        rows = []
        for box in self.world.containers:
            tare = master.CONTAINERS[box.iso][0]
            first, last = box.loads[0], box.loads[-1]
            aboard = [load for load in box.loads if load.picked_up_at and not load.delivered_at]
            serial = int(box.number[4:10])
            terminal, laden, gross = uid("terminal", box.terminal), False, tare
            if first.status in ("ASSIGNED", "DISPATCHED"):
                status = "available"
            elif aboard:
                status, laden, gross, terminal = "in_transit", True, tare + round(aboard[0].kg), None
            elif not last.delivered_at:
                status, terminal = "in_transit", None  # empty, on the way to the next cargo
            elif self.places[last.lane.destination]["kind"] == "port":
                status, laden, gross = "delivered", True, tare + round(last.kg)
            elif box.returned_at:
                status = "empty"
            else:
                status, terminal = "delivered", None
            imported = self.places[first.lane.origin]["kind"] == "port"
            exported = self.places[last.lane.destination]["kind"] == "port"
            rows.append([uid("container", box.number), box.number, box.iso, f"VN{serial * 37 % 900_000 + 100_000}",
                         f"BKG{serial * 53 % 9_000_000 + 1_000_000}" if exported else None,
                         f"HCM{serial * 71 % 9_000_000 + 1_000_000}" if imported else None, laden, gross, status, terminal,
                         "Dùng lại vỏ nhập để đóng hàng xuất." if imported and exported else None,
                         first.picked_up_at, last.delivered_at, box.returned_at, first.created_at, SEED_TAG])
        self.sql.rows("containers",
                      "id number iso_type seal_number booking_reference bill_of_lading_number is_laden gross_weight status "
                      "current_terminal_id notes loaded_at delivered_at returned_at created_at created_by", rows)

    # ---- loads and trips -------------------------------------------------
    def _load_status(self, load: Load) -> str:
        invoice = self.invoices.get(load.number)
        return "COMPLETED" if invoice and invoice["status"] in ("ISSUED", "SENT") else load.status

    def loads(self) -> None:
        self.sql.note("loads and their cargo lines")
        rows, lines = [], []
        terminals = {row[0] for row in master.TERMINALS}
        for load in self.world.loads:
            lane, chooser = load.lane, random.Random(f"{SEED}-source-{load.number}")
            weights = [pounds(item.kg) for item in load.items]
            volumes = [cubic_feet(item.m3) for item in load.items]
            source = chooser.choices(("MANUAL", "CUSTOMER_PORTAL", "EDI"), (58, 30, 12) if lane.customer == "food" else (74, 26, 0))[0]
            on_truck = load.trip is not None
            rows.append([
                uid("load", load.number), load.number, f"{self.customer[lane.customer].short}: {self.world.lane_name(load)}",
                lane.load_type, self._load_status(load), round(load.km * MILES_PER_KM, 1), False,
                load.dispatched_at, load.picked_up_at, load.delivered_at, load.cancelled_at,
                uid("customer", lane.customer), uid("truck", load.truck.key) if on_truck else None, self.staff["dispatcher"], source,
                load.requested_pickup, load.requested_delivery, load.note or None, False,
                uid("container", load.container.number) if load.container else None,
                uid("terminal", lane.origin) if lane.origin in terminals else None,
                uid("terminal", lane.destination) if lane.destination in terminals else None,
                load.price, "VND", *self.address(lane.origin), *self.point(lane.origin),
                *self.address(lane.destination), *self.point(lane.destination),
                round(sum(weights), 2), round(sum(volumes), 2), load.created_at, SEED_TAG, 1])
            for number, (item, weight, volume) in enumerate(zip(load.items, weights, volumes), start=1):
                lines.append([uid("loaditem", f"{load.number}-{number}"), uid("load", load.number), number, item.description,
                              item.sku, item.quantity, item.unit, weight, volume, load.created_at])
        place = "address_line1 {0}_address_line2 {0}_address_city {0}_address_state {0}_address_zip_code {0}_address_country " \
                "{0}_location_latitude {0}_location_longitude "
        self.sql.rows("loads",
                      "id number name type status distance is_in_proximity dispatched_at picked_up_at delivered_at cancelled_at "
                      "customer_id assigned_truck_id assigned_dispatcher_id source requested_pickup_date requested_delivery_date "
                      "notes is_hazmat container_id origin_terminal_id destination_terminal_id delivery_cost_amount "
                      "delivery_cost_currency origin_" + place.format("origin") + "destination_" + place.format("destination")
                      + "weight_lbs volume_cuft created_at created_by version", rows)
        self.sql.rows("load_items", "id load_id line_no description sku quantity unit weight_lbs volume_cuft created_at", lines)

    def trip_name(self, trip: Trip) -> str:
        name = self.world.lane_name(trip.loads[0])
        if trip.shape == "round":
            return f"{name}, chở hàng chiều về"
        if trip.shape == "share":
            stops = ", ".join(self.places[load.lane.destination]["area"] for load in trip.loads)
            return f"{self.places[trip.loads[0].lane.origin]['area']} – ghép {len(trip.loads)} điểm: {stops}"
        return name

    def _stop_row(self, trip: Trip, order: int, stop: Stop) -> list:
        opens = closes = None
        if stop.kind == "PICKUP":
            opens = stop.load.requested_pickup
            closes = opens + minutes(120)
        elif stop.kind == "DELIVERY":
            closes = stop.load.requested_delivery
            opens = min(floor_half_hour(stop.planned), closes - minutes(60))
        previous = trip.stops[order - 2] if order > 1 else None
        if trip.status == "PLANNED":
            status = "PENDING"
        elif self.past(stop.departed):
            status = "DEPARTED"
        elif self.past(stop.completed):
            status = "SERVICE_COMPLETED"
        elif self.past(stop.started):
            status = "SERVICE_STARTED"
        elif self.past(stop.arrived):
            status = "ARRIVED"
        elif previous is None or self.past(previous.departed):
            status = "EN_ROUTE"
        else:
            status = "PENDING"
        return [uid("tripstop", f"{trip.number}-{order}"), stop.kind, uid("trip", trip.number), order, uid("load", stop.load.number),
                *self.address(stop.place), *self.point(stop.place), status, opens, closes, self.past(stop.arrived),
                self.past(stop.started), self.past(stop.completed), self.past(stop.departed)]

    def trips(self) -> None:
        self.sql.note("trips, stops and drivers")
        rows, stops, drivers = [], [], []
        for trip in self.world.trips:
            done, planned = trip.status == "COMPLETED", trip.status == "PLANNED"
            plan = miles(trip.planned_km)
            loaded = miles(trip.loaded_km) if done else None
            actual = miles(trip.km) if done else None
            rows.append([uid("trip", trip.number), trip.number, self.trip_name(trip), actual if done else plan,
                         None if planned else trip.dispatched_at, trip.completed_at if done else None, trip.status,
                         uid("truck", trip.truck.key), plan, actual, loaded,
                         round(actual - loaded, 3) if done else None, trip.created_at, SEED_TAG, 1])
            stops += [self._stop_row(trip, order, stop) for order, stop in enumerate(trip.stops, start=1)]
            crew = trip.truck.drivers
            for index, key in enumerate(crew):
                drivers.append([uid("tripdriver", f"{trip.number}-{key}"), uid("trip", trip.number), uid("employee", key),
                                "SECONDARY" if index else "PRIMARY", trip.created_at, trip.dispatched_at,
                                trip.completed_at if done else None, round(plan / len(crew), 3),
                                round(actual / len(crew), 3) if done else None, trip.created_at, SEED_TAG])
        self.sql.rows("trips",
                      "id number name total_distance dispatched_at completed_at status truck_id planned_distance_miles "
                      "actual_distance_miles loaded_miles empty_miles created_at created_by version", rows)
        self.sql.rows("trip_stops",
                      "id type trip_id order load_id address_line1 address_line2 address_city address_state address_zip_code "
                      "address_country location_latitude location_longitude status appointment_start appointment_end arrived_at "
                      "service_started_at service_completed_at departed_at", stops)
        self.sql.rows("trip_driver_assignments",
                      "id trip_id driver_id assignment_type assigned_at effective_from effective_to planned_miles actual_miles "
                      "created_at created_by", drivers)

    def incidents(self) -> None:
        self.sql.note("problems on the road")
        rows = []
        for index, row in enumerate(self.world.incidents, start=1):
            driver = row.load.truck.drivers[0]
            solved = self.past(row.resolved_at)
            rows.append([uid("exception", index), uid("load", row.load.number), row.kind, row.reason, row.occurred_at, solved,
                         uid("employee", driver), self.driver_name[driver], row.resolution if solved else None,
                         row.occurred_at + minutes(8), SEED_TAG])
        self.sql.rows("load_exceptions",
                      "id load_id type reason occurred_at resolved_at reported_by_id reported_by_name resolution created_at "
                      "created_by", rows)

    # ---- money in --------------------------------------------------------
    def _plan_invoices(self) -> dict[int, dict]:
        """One invoice per delivered load, issued a few working days later."""
        plans = []
        waited = {row.load.number: row for row in self.world.incidents if row.cause in ("queue", "gate")}
        for load in sorted((load for load in self.world.loads if load.delivered_at), key=lambda row: row.delivered_at):
            issued = self.workday(load.delivered_at, self.rng.choice((1, 2, 2, 3, 3, 4, 5)))
            status = "SENT" if self.rng.random() < 0.9 else "ISSUED"
            if issued > self.now:
                issued = load.delivered_at + dt.timedelta(hours=self.rng.uniform(3, 20))
                status = "DRAFT"
                if issued > self.now:
                    continue
            lines = [("FREIGHT", f"Cước vận chuyển {self.world.lane_name(load)}", load.price)]
            if load.number in waited:
                hours = (waited[load.number].resolved_at - waited[load.number].occurred_at).total_seconds() / 3600
                per_hour = 60_000 if load.truck.payload_kg < 6_000 else 120_000
                lines.append(("ACCESSORIAL", f"Phí chờ dỡ hàng {int(hours)} giờ", int(hours) * per_hour))
            plans.append(dict(load=load, issued=issued.replace(second=0, microsecond=0), status=status, lines=lines))
        plans.sort(key=lambda plan: (plan["issued"], plan["load"].number))
        serials: dict[int, int] = {}
        for plan in plans:
            year = plan["issued"].year
            serials[year] = serials.get(year, 0) + 1
            rate = self.world.prices.vat(plan["issued"].date())
            plan["number"] = year * 10_000 + serials[year]
            plan["rate"] = rate
            plan["taxes"] = [int(round(amount * rate / 100)) for _, _, amount in plan["lines"]]
            plan["subtotal"] = sum(amount for _, _, amount in plan["lines"])
            plan["tax"] = sum(plan["taxes"])
            plan["due"] = plan["issued"] + dt.timedelta(days=self.customer[plan["load"].customer].terms)
        return {plan["load"].number: plan for plan in plans}

    def invoice_rows(self) -> None:
        self.sql.note("invoices (legacy shape: invoice_purpose IS NULL)")
        rows, lines = [], []
        for plan in sorted(self.invoices.values(), key=lambda row: row["number"]):
            load, number, draft = plan["load"], plan["number"], plan["status"] == "DRAFT"
            customer = self.customer[load.customer]
            sent = plan["issued"] + minutes(35) if plan["status"] == "SENT" else None
            rows.append([uid("invoice", number), number, "CUSTOMER", plan["status"], "EXCLUSIVE",
                         f"Đơn {load.number}, xe {load.truck.plate}, giao ngày {load.delivered_at:%d/%m/%Y}.",
                         None if draft else plan["due"], sent, f"ketoan@{customer.domain}", plan["subtotal"], "VND",
                         plan["tax"], "VND", plan["subtotal"] + plan["tax"], "VND", uid("load", load.number),
                         uid("customer", load.customer), 1, plan["issued"], SEED_TAG])
            for order, ((kind, text, amount), tax) in enumerate(zip(plan["lines"], plan["taxes"]), start=1):
                lines.append([uid("invoiceline", f"{number}-{order}"), uid("invoice", number), text, kind, 1, order,
                              f"Đơn {load.number}", plan["rate"], tax, "VAT", amount, "VND"])
        self.sql.rows("invoices",
                      "id number type status tax_behavior notes due_date sent_at sent_to_email subtotal_amount "
                      "subtotal_currency tax_total_amount tax_total_currency total_amount total_currency load_id customer_id "
                      "economic_sign created_at created_by", rows)
        self.sql.rows("invoice_line_items",
                      "id invoice_id description type quantity order notes tax_rate_percent tax_amount tax_code amount_amount "
                      "amount_currency", lines)

    def payments(self) -> None:
        self.sql.note("payments: PENDING with matching CREATE command event (DB forbids settlement states)")
        rows, events = [], []
        plans = sorted((plan for plan in self.invoices.values() if plan["status"] in ("SENT", "ISSUED")), key=lambda row: row["number"])
        for plan in plans:
            chooser = random.Random(f"{SEED}-payment-{plan['number']}")
            told = plan["due"] + dt.timedelta(days=chooser.randint(-6, 12))
            while self.world.prices.is_off(told.date()):
                told += dt.timedelta(days=1)
            told = at(told.date(), chooser.randint(8, 16), chooser.randint(0, 59))
            if told > self.now or chooser.random() > 0.9:
                continue
            customer, serial = self.customer[plan["load"].customer], len(rows) + 1
            payment, amount = uid("payment", plan["number"]), plan["subtotal"] + plan["tax"]
            text = f"Khách báo đã chuyển khoản hóa đơn {plan['number']}, chờ đối chiếu sao kê."
            reference = f"UNC{told:%y%m%d}-{serial:03d}"
            digest = hashlib.sha256(f"{payment}|{amount}|VND".encode()).hexdigest()
            rows.append([payment, "PENDING", text, reference, self.staff["accountant"], told, uid("invoice", plan["number"]),
                         amount, "VND", *self.address(customer.site), f"payment-{plan['number']}-1", digest, 1, 0, told, SEED_TAG])
            events.append([uid("paymentevent", plan["number"]), payment, 0, "CREATE", None, "PENDING", None, text, None, reference,
                           self.staff["accountant"], told, None])
        self.sql.rows("payments",
                      "id status description reference_number recorded_by_user_id recorded_at invoice_id amount_amount "
                      "amount_currency billing_address_line1 billing_address_line2 billing_address_city billing_address_state "
                      "billing_address_zip_code billing_address_country idempotency_key input_hash input_hash_version version "
                      "created_at created_by", rows)
        self.sql.rows("payment_command_events",
                      "id payment_id payment_version command_type previous_status new_status previous_description "
                      "new_description previous_reference_number new_reference_number actor_id occurred_at reason", events)

    # ---- money out -------------------------------------------------------
    def maintenance(self) -> None:
        self.sql.note("maintenance history")
        rows = [[uid("service", index), uid("truck", row.truck.key), row.kind, row.at, row.odometer, row.vendor,
                 f"HD{row.at:%y%m}-{index:03d}", row.labour, row.parts, row.labour + row.parts, row.description, row.work,
                 row.at + minutes(240), SEED_TAG] for index, row in enumerate(self.world.services, start=1)]
        self.sql.rows("maintenance_records",
                      "id truck_id maintenance_type service_date odometer_reading vendor_name invoice_number labor_cost "
                      "parts_cost total_cost description work_performed created_at created_by", rows)

    def expenses(self) -> None:
        self.sql.note("expenses")
        services = {id(row): uid("service", index) for index, row in enumerate(self.world.services, start=1)}
        rows, accountant = [], self.staff["accountant"]
        for number, cost in enumerate(self.world.costs, start=3001):
            chooser = random.Random(f"{SEED}-approval-{number}")
            approved = cost.at + dt.timedelta(hours=chooser.uniform(5, 40))
            approved = approved if approved <= self.now else None
            truck, trip, load = (uid("truck", cost.truck.key) if cost.truck else None,
                                 uid("trip", cost.trip.number) if cost.trip else None,
                                 uid("load", cost.load.number) if cost.load else None)
            driver = uid("employee", cost.driver) if cost.driver else None
            on_truck = truck and cost.category not in ("DRIVER_PAY", "LUMPER")
            rows.append([uid("expense", number), number, "truck" if on_truck else "general", "APPROVED" if approved else "PENDING",
                         cost.vendor, cost.at, cost.note, accountant if approved else None, approved, cost.amount, "VND",
                         cost.category, truck, truck if on_truck else None, cost.category.lower() if on_truck else None,
                         cost.odometer, cost.litres, "liter" if cost.litres else None, load, trip, driver,
                         services.get(id(cost.service)) if cost.service else None, cost.at + minutes(chooser.randint(5, 180)), SEED_TAG])
        self.sql.rows("expenses",
                      "id number type status vendor_name expense_date notes approved_by_id approved_at amount_amount "
                      "amount_currency category truck_id truck_expense_truck_id truck_expense_category odometer_reading quantity "
                      "quantity_unit load_id trip_id employee_id maintenance_record_id created_at created_by", rows)
        self.last_expense = 3000 + len(rows)

    def shipment_costs(self) -> None:
        """The rows ApprovedExpenseProjector writes when an expense of a load is approved."""
        self.sql.note("shipment costs, derived from the approved expenses the way the application does it")
        self.sql.out.append(f"""INSERT INTO shipment_costs (id, load_id, trip_id, truck_id, driver_id, category, cost_basis, status, source_type,
  source_id, amount, currency, incurred_at, verified_at, verified_by, approved_at, approved_by, version, created_at, created_by)
SELECT md5('shipment-cost:' || e.id)::uuid, e.load_id, e.trip_id, e.truck_id, e.employee_id,
  CASE e.category WHEN 'PARKING' THEN 'TOLL' WHEN 'DRIVER_PAY' THEN 'DRIVER' WHEN 'LUMPER' THEN 'ACCESSORIAL' ELSE e.category END,
  'ACTUAL', 'APPROVED', 'EXPENSE', e.id, e.amount_amount, e.amount_currency, e.expense_date, e.approved_at,
  e.approved_by_id::uuid, e.approved_at, e.approved_by_id::uuid, 0, e.approved_at, e.created_by
FROM expenses e
WHERE e.created_by = '{SEED_TAG}' AND e.status = 'APPROVED' AND e.load_id IS NOT NULL
ON CONFLICT DO NOTHING;""")

    # ---- papers and alerts -----------------------------------------------
    def documents(self) -> None:
        self.sql.note("document metadata (no file is uploaded)")
        signed, papers = [], []
        for load in self.world.loads:
            if not load.delivered_at:
                continue
            chooser = random.Random(f"{SEED}-pod-{load.number}")
            lat, lon = self.point(load.lane.destination)
            captured = load.delivered_at + minutes(chooser.randint(3, 15))
            receiver = chooser.choice(master.RECEIVERS)
            signed.append([uid("pod", load.number), "load", f"BBGN-{load.number}.pdf", f"Bien-ban-giao-nhan-{load.number}.pdf",
                           "application/pdf", chooser.randint(140, 620) * 1024, f"loads/{load.number}/bien-ban-giao-nhan.pdf",
                           "documents", "proof_of_delivery", "active", f"Biên bản giao nhận đơn {load.number}, {receiver} ký nhận.",
                           uid("employee", load.truck.drivers[0]), uid("load", load.number), receiver[0].upper() + receiver[1:],
                           round(lat + chooser.uniform(-0.0004, 0.0004), 6), round(lon + chooser.uniform(-0.0004, 0.0004), 6),
                           captured, captured, SEED_TAG])
        for index, truck in enumerate(master.TRUCKS):
            tested = self.world.anchor - dt.timedelta(days=(index * 29 + 11) % 150 + 6)
            if truck.starts_day > 30:
                tested = self.world.start + dt.timedelta(days=truck.starts_day - 5)
            expires = tested + dt.timedelta(days=182 if self.world.anchor.year - truck.year > 5 else 365)
            length, width, height = (thousands(value) for value in truck.body_mm)
            if truck.is_tractor:
                size = f"mooc {truck.trailer_plate} kích thước {length} × {width} mm"
                gross = f"khối lượng toàn bộ đoàn xe {thousands(truck.gross_kg)} kg"
            else:
                size = f"kích thước lòng thùng {length} × {width} × {height} mm"
                gross = f"khối lượng toàn bộ {thousands(truck.gross_kg)} kg"
            papers.append([uid("inspection", truck.key), "truck", f"Dang-kiem-{truck.number}.pdf", f"Dang-kiem-{truck.plate}.pdf",
                           "application/pdf", (310 + index * 17) * 1024, f"trucks/{truck.number}/dang-kiem.pdf", "documents",
                           "inspection", "active",
                           f"Giấy chứng nhận kiểm định {truck.plate}: {gross}, tải trọng {thousands(truck.payload_kg)} kg, {truck.body_note}, {size}.",
                           self.staff["dispatcher"], uid("truck", truck.key), expires.isoformat(), at(tested, 10, 20), at(tested, 14, 5),
                           SEED_TAG])
        self.sql.rows("documents",
                      "id owner_type file_name original_file_name content_type file_size_bytes blob_path blob_container type "
                      "status description uploaded_by_id load_id recipient_name capture_latitude capture_longitude captured_at "
                      "created_at created_by", signed)
        self.sql.rows("documents",
                      "id owner_type file_name original_file_name content_type file_size_bytes blob_path blob_container type "
                      "status description uploaded_by_id truck_id expiry_date captured_at created_at created_by", papers)

    def notifications(self) -> None:
        self.sql.note("notifications")
        now, loads = self.now, self.world.loads
        drafts = [plan for plan in self.invoices.values() if plan["status"] == "DRAFT"]
        waiting = [load for load in loads if load.status == "OPEN"]
        overdue = [plan for plan in self.invoices.values() if plan["status"] in ("SENT", "ISSUED") and plan["due"] <= now]
        due = min((load for load in loads if load.status in ("IN_TRANSIT", "PICKED_UP", "DISPATCHED")),
                  key=lambda load: load.requested_delivery, default=None)
        late = [row for row in self.world.incidents if row.delay][-1]
        texts = [
            ("dispatcher", f"{len(waiting)} đơn chưa có xe", f"Đơn {', '.join(str(load.number) for load in waiting)} cần xếp xe trong 3 ngày tới.",
             False, "HIGH", "LOAD_WAITING_FOR_TRUCK", 5),
            ("ops", f"Đơn {late.load.number} giao trễ", late.reason, True, "MEDIUM", "LOAD_EXCEPTION_REPORTED", None),
            ("accountant", f"{len(overdue)} hóa đơn đã tới hạn thanh toán", "Đối chiếu sao kê ngân hàng rồi xác nhận các khoản khách đã báo chuyển.",
             False, "HIGH", "INVOICE_OVERDUE", 8),
            ("ops", "Xe KP-07 đang sửa máy lạnh", "Xưởng hẹn chạy thử nhiệt độ xong mới giao xe, tạm thời không xếp hàng lạnh nhỏ.",
             False, "MEDIUM", "TRUCK_IN_MAINTENANCE", 26),
            ("payroll", "Sắp tới kỳ lương", "Kiểm tra khoán chuyến của tài xế trước ngày 05.", True, "INFO", "PAYROLL_REMINDER", 31),
        ]
        if drafts:
            texts.append(("accountant", f"{len(drafts)} hóa đơn nháp chờ phát hành",
                          "Kiểm tra biên bản giao nhận rồi phát hành cho khách.", False, "MEDIUM", "INVOICE_DRAFT_PENDING", 3))
        if due:
            texts.append(("dispatcher", f"Đơn {due.number} sắp tới giờ giao",
                          f"Hẹn giao {due.requested_delivery:%H:%M ngày %d/%m} tại {self.places[due.lane.destination]['name']}.",
                          False, "HIGH", "LOAD_DELIVERY_RISK", 1))
        rows = []
        for index, (who, title, message, read, severity, kind, hours) in enumerate(texts, start=1):
            moment = late.occurred_at + minutes(9) if hours is None else now - dt.timedelta(hours=hours, minutes=index * 4)
            rows.append([uid("notification", index), title, message, read, moment, self.staff[who], f"{kind}:{moment:%Y%m%d}", severity, kind])
        self.sql.rows("notifications",
                      "id title message is_read created_date recipient_employee_id dedupe_key severity event_type", rows)

    def _guard(self) -> str:
        """Refuse to mix this dataset with an older one: rows cannot be told apart afterwards."""
        newest = max(load.created_at for load in self.world.loads)
        return f"""DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM customers WHERE created_by LIKE 'demo-seed-%' AND created_by <> '{SEED_TAG}')
     OR (SELECT max(created_at) FROM loads WHERE created_by = '{SEED_TAG}') <> {q(newest)}::timestamptz THEN
    RAISE EXCEPTION 'This database holds another version of the dataset. Run seed-demo.sh with DEMO_SEED_REBUILD=YES to replace it.';
  END IF;
END $$;"""

    def build(self) -> str:
        out = self.sql.out
        out.append(f"-- Demo dataset for the logistics app (invented company: {master.CARRIER}).")
        out.append("-- Generated by scripts/demo/generate_demo_seed.py. Do not edit by hand.")
        out.append(f"-- Anchor date: {self.world.anchor.isoformat()}.")
        out.append(f"-- Every row is tagged created_by = '{SEED_TAG}' where the column exists.")
        out.append("BEGIN;")
        out.append(self._guard())
        self.customers()
        self.roles()
        self.employees()
        self.trucks()
        self.terminals()
        self.containers()
        self.loads()
        self.trips()
        self.incidents()
        self.maintenance()
        self.invoice_rows()
        self.payments()
        self.expenses()
        self.shipment_costs()
        self.documents()
        self.notifications()
        self.sql.note("keep identity sequences ahead of the explicit numbers")
        for table, last in (("loads", self.world.loads[-1].number), ("trips", self.world.trips[-1].number),
                            ("invoices", max(plan["number"] for plan in self.invoices.values())), ("expenses", self.last_expense)):
            out.append(f"SELECT setval(pg_get_serial_sequence('{table}', 'number'), {last}, true);")
        out.append("COMMIT;")
        return "\n".join(out) + "\n"


def build(anchor: dt.date = DEFAULT_ANCHOR) -> str:
    return Seed(anchor).build()


def main(arguments: list[str] | None = None) -> None:
    parser = argparse.ArgumentParser(description="Write the demo dataset as SQL.")
    parser.add_argument("--anchor", type=dt.date.fromisoformat, default=DEFAULT_ANCHOR,
                        help="the dataset's 'today', YYYY-MM-DD (default: %(default)s)")
    parser.add_argument("target", nargs="?", help="output file (default: standard output)")
    options = parser.parse_args(arguments)
    sql = build(options.anchor)
    if options.target:
        pathlib.Path(options.target).write_text(sql, encoding="utf-8")
        print(f"wrote {options.target} ({len(sql.encode())} bytes)")
    else:
        sys.stdout.reconfigure(encoding="utf-8")
        sys.stdout.write(sql)


if __name__ == "__main__":
    main()
