"""Simulate six months of work for the demo fleet.

Every truck runs its own calendar: it leaves where the last trip ended, at a time its drivers may
drive, over measured road distances. Trips, stops, loads and costs all come out of that one run, so
they cannot contradict each other. Nothing here goes online or reads the clock.
"""
from __future__ import annotations

import datetime as dt
import json
import math
import pathlib
import random
from dataclasses import dataclass, field

import demo_master_data as master

SEED = "khue-phong-2026"
WINDOW_DAYS = 180
VN = dt.timezone(dt.timedelta(hours=7))
REFERENCE = pathlib.Path(__file__).parent / "reference"

MAX_LEG_MINUTES = 228            # law: 4 hours in one go
MAX_DAY_MINUTES = 585            # per driver, under the 10 hours the labour rules allow
MAX_WEEK_MINUTES = 47 * 60       # per driver, under 48 hours
LATE_SHARE = 0.078
CANCELLED_SHARE = 0.036
SMALL_INCIDENT_SHARE = 0.028


def minutes(value: float) -> dt.timedelta:
    return dt.timedelta(minutes=value)


def thousands(value: float) -> str:
    """1234567 as a Vietnamese reader writes it: 1.234.567."""
    return f"{int(value):,}".replace(",", ".")


def decimal(value: float) -> str:
    """12.5 as a Vietnamese reader writes it: 12,5."""
    return f"{value:g}".replace(".", ",")


def at(day: dt.date, hour: int, minute: int = 0) -> dt.datetime:
    return dt.datetime(day.year, day.month, day.day, hour, minute, tzinfo=VN)


def floor_half_hour(moment: dt.datetime) -> dt.datetime:
    return moment.replace(minute=0 if moment.minute < 30 else 30, second=0, microsecond=0)


def ceil_half_hour(moment: dt.datetime) -> dt.datetime:
    floored = floor_half_hour(moment)
    return floored if floored == moment else floored + minutes(30)


# --------------------------------------------------------------------------
# Reference data
# --------------------------------------------------------------------------
class Places:
    def __init__(self) -> None:
        rows = json.loads((REFERENCE / "places.json").read_text(encoding="utf-8"))["places"]
        self.by_key = {row["key"]: row for row in rows}
        self._column = {row["key"]: index for index, row in enumerate(rows)}
        self._km = json.loads((REFERENCE / "road-distances.json").read_text(encoding="utf-8"))
        self._rests = sorted((row for row in rows if row["zone"] == "corridor"), key=lambda row: row["corridor_km"])

    def __getitem__(self, key: str) -> dict:
        return self.by_key[key]

    def always_open(self, key: str) -> bool:
        return self[key]["kind"] == "port" or self[key].get("always_open", False)

    def km(self, a: str, b: str) -> float:
        """Road distance; the shorter direction, because a rest area lies on one side of the road."""
        return min(self._km[a][self._column[b]], self._km[b][self._column[a]])

    def route(self, a: str, b: str) -> list[tuple[str, float]]:
        """Places passed from a to b with the distance of each leg; rest stops where they are needed."""
        if a == b:
            return [(b, 0.0)]
        start, end = self[a]["corridor_km"], self[b]["corridor_km"]
        if abs(start - end) > 60 and self.km(a, b) > 170:
            return self._along_corridor(a, b, start, end)
        direct = self.km(a, b)
        mekong = {"vinhlong", "cantho"}
        if direct > 130 and (self[a]["zone"] in mekong) != (self[b]["zone"] in mekong):
            return [("rest_mekong", self.km(a, "rest_mekong")), (b, self.km("rest_mekong", b))]
        return [(b, direct)]

    def _along_corridor(self, a: str, b: str, start: float, end: float) -> list[tuple[str, float]]:
        low, high = min(start, end) + 8, max(start, end) - 8
        between = [row["key"] for row in self._rests if low < row["corridor_km"] < high]
        nodes = [a, *(between if start < end else reversed(between)), b]
        best = {a: (0.0, None)}
        for j, node in enumerate(nodes[1:], start=1):
            options = [
                (best[prior][0] + self.km(prior, node) + 28, prior)  # 28 km keeps out needless stops
                for prior in nodes[:j] if prior in best and self.km(prior, node) <= 197]
            if options:
                best[node] = min(options)
        path, node = [], b
        while node != a:
            prior = best[node][1]
            path.append((node, self.km(prior, node)))
            node = prior
        return path[::-1]

    def road_km(self, a: str, b: str) -> float:
        return round(sum(km for _, km in self.route(a, b)), 1)


class Prices:
    def __init__(self) -> None:
        self.data = json.loads((REFERENCE / "prices.json").read_text(encoding="utf-8"))
        self._diesel = [(dt.datetime.fromisoformat(row["since"]).replace(tzinfo=VN), row["price"])
                        for row in self.data["diesel_per_litre"]]
        self._holidays = {dt.date.fromisoformat(day) for day in self.data["holidays"]}

    def diesel(self, moment: dt.datetime) -> int:
        price = self._diesel[0][1]
        for since, value in self._diesel:
            if since <= moment:
                price = value
        return price

    def vat(self, day: dt.date) -> int:
        return [row["rate"] for row in self.data["vat"] if dt.date.fromisoformat(row["since"]) <= day][-1]

    def is_holiday(self, day: dt.date) -> bool:
        return day in self._holidays

    def is_off(self, day: dt.date) -> bool:
        return day.weekday() == 6 or day in self._holidays

    def tolls(self, a: dict, b: dict, group: int, day: dt.date) -> list[tuple[str, int]]:
        """Toll stations and expressways between two places, with the amount for a toll group."""
        tables = self.data["tolls"]
        start, end = sorted((a["corridor_km"], b["corridor_km"]))
        if start != end:
            passed = []
            for section in tables["corridor"]:
                since = dt.date.fromisoformat(section.get("since", "2018-01-01"))
                if since > day:
                    continue
                if "at_km" in section:
                    share = 1.0 if start <= section["at_km"] <= end else 0.0
                else:
                    overlap = min(end, section["to_km"]) - max(start, section["from_km"])
                    share = max(0.0, overlap) / (section["to_km"] - section["from_km"])
                if share > 0.05:
                    passed.append((section["name"], int(round(section["rates"][group - 1] * share, -3))))
            return passed
        for row in tables["regional"]:
            if {a["zone"], b["zone"]} == set(row["between"]):
                return [(item["name"], int(round(item["rates"][group - 1], -3))) for item in row["items"]]
        return []

    def freight(self, km: float, freight_class: str, cold: bool, southbound: bool, day: dt.date) -> float:
        table = self.data["freight"]
        points = table["base_15t"]
        for (km_a, price_a), (km_b, price_b) in zip(points, points[1:]):
            if km <= km_b:
                base = price_a + (price_b - price_a) * (km - km_a) / (km_b - km_a)
                break
        else:
            base = points[-1][1] * km / points[-1][0]
        base *= table["truck_factor"][freight_class]
        if cold:
            base *= table["reefer_factor"]
        if southbound:
            base *= table["southbound_factor"]
        base *= 1 + table["fuel_share"] * (self.diesel(at(day, 0)) / table["fuel_reference"] - 1)
        if day.month in table["peak_months"]:
            base *= table["peak_factor"]
        return base


# --------------------------------------------------------------------------
# What the run produces
# --------------------------------------------------------------------------
@dataclass
class Item:
    sku: str
    description: str
    unit: str
    quantity: int
    kg: float
    m3: float


@dataclass
class Container:
    number: str
    iso: str
    terminal: str
    loads: list = field(default_factory=list)
    returned_at: dt.datetime | None = None


@dataclass
class Load:
    lane: master.Lane
    truck: master.Truck
    items: list[Item]
    km: float
    price: int = 0
    note: str = ""
    created_at: dt.datetime | None = None
    requested_pickup: dt.datetime | None = None
    requested_delivery: dt.datetime | None = None
    dispatched_at: dt.datetime | None = None
    picked_up_at: dt.datetime | None = None
    delivered_at: dt.datetime | None = None
    cancelled_at: dt.datetime | None = None
    trip: Trip | None = None
    container: Container | None = None
    status: str = "OPEN"
    number: int = 0

    @property
    def kg(self) -> float:
        return sum(item.kg for item in self.items)

    @property
    def m3(self) -> float:
        return sum(item.m3 for item in self.items)

    @property
    def customer(self) -> str:
        return self.lane.customer


@dataclass
class Stop:
    kind: str                  # PICKUP, DELIVERY or BREAK
    place: str
    load: Load
    km: float                  # driven to get here
    drive: int                 # minutes of driving to get here
    laden: bool                # whether cargo was on board on the way here
    wait: int = 0
    work: int = 0
    leave: int = 0
    jitter: int = 0
    waits_for_workday: bool = False
    arrived: dt.datetime | None = None
    started: dt.datetime | None = None
    completed: dt.datetime | None = None
    departed: dt.datetime | None = None
    planned: dt.datetime | None = None
    road_km: float = 0.0       # measured road distance of the leg, before small detours


@dataclass
class Incident:
    load: Load
    kind: str
    reason: str
    resolution: str
    occurred_at: dt.datetime
    resolved_at: dt.datetime
    delay: bool
    cause: str = ""


@dataclass
class Trip:
    truck: master.Truck
    shape: str
    loads: list[Load]
    stops: list[Stop]
    start_place: str
    return_km: float = 0.0
    return_drive: int = 0
    dispatched_at: dt.datetime | None = None
    completed_at: dt.datetime | None = None
    created_at: dt.datetime | None = None
    status: str = "COMPLETED"
    number: int = 0
    odometer_start: float = 0.0
    fuel_noise: float = 1.0
    return_road_km: float = 0.0
    breakdown: tuple | None = None  # (stop index, Service)

    @property
    def km(self) -> float:
        return sum(stop.km for stop in self.stops) + self.return_km

    @property
    def planned_km(self) -> float:
        return sum(stop.road_km for stop in self.stops) + self.return_road_km

    @property
    def loaded_km(self) -> float:
        return sum(stop.km for stop in self.stops if stop.laden)

    @property
    def drive_minutes(self) -> int:
        return sum(stop.drive for stop in self.stops) + self.return_drive


@dataclass
class Cost:
    category: str
    amount: int
    at: dt.datetime
    vendor: str
    note: str
    truck: master.Truck | None = None
    trip: Trip | None = None
    load: Load | None = None
    driver: str | None = None
    litres: float | None = None
    odometer: int | None = None
    service: Service | None = None


@dataclass
class Service:
    truck: master.Truck
    kind: str
    at: dt.datetime
    odometer: int
    vendor: str
    labour: int
    parts: int
    description: str
    work: str


class Duty:
    """Driving minutes already used per day and week, shared by the drivers of one truck."""

    def __init__(self, drivers: int) -> None:
        self.drivers = drivers
        self.days: dict[dt.date, int] = {}
        self.weeks: dict[tuple[int, int], int] = {}

    def copy(self) -> Duty:
        twin = Duty(self.drivers)
        twin.days, twin.weeks = dict(self.days), dict(self.weeks)
        return twin

    @staticmethod
    def _split(start: dt.datetime, length: int) -> list[tuple[dt.date, int]]:
        end = start + minutes(length)
        if end.date() == start.date():
            return [(start.date(), length)]
        first = int((at(end.date(), 0) - start).total_seconds() // 60)
        return [(start.date(), first), (end.date(), length - first)]

    def add(self, start: dt.datetime, length: int) -> None:
        for day, used in self._split(start, length):
            self.days[day] = self.days.get(day, 0) + used
            week = day.isocalendar()[:2]
            self.weeks[week] = self.weeks.get(week, 0) + used

    def next_start(self, moment: dt.datetime, length: int, jitter: int) -> dt.datetime:
        """The first time from moment on at which a leg of this length may be driven."""
        while True:
            day = moment.date()
            tomorrow = day + dt.timedelta(days=1)
            if self.drivers == 1:
                if moment < at(day, 4, 40):
                    moment = at(day, 4, 45) + minutes(jitter)
                if moment + minutes(length) > at(day, 23, 0):
                    moment = at(tomorrow, 4, 45) + minutes(jitter)
                    continue
            parts = self._split(moment, length)
            if any(self.days.get(d, 0) + used > MAX_DAY_MINUTES * self.drivers for d, used in parts):
                moment = at(tomorrow, 4 if self.drivers == 1 else 0, 45) + minutes(jitter)
                continue
            if any(self.weeks.get(d.isocalendar()[:2], 0) + used > MAX_WEEK_MINUTES * self.drivers
                   for d, used in parts):
                moment = at(day + dt.timedelta(days=7 - day.weekday()), 4, 45) + minutes(jitter)
                continue
            return moment


class Rotation:
    """Picks among weighted choices in an uneven order, yet each gets its share: no customer is left out by chance."""

    def __init__(self, choices: tuple, rng: random.Random) -> None:
        self.rng = rng
        self.choices = [choice for _, choice in choices]
        self.weights = [weight / sum(weight for weight, _ in choices) for weight, _ in choices]
        self.credit = [rng.uniform(0.0, 0.5) for _ in choices]

    def next(self) -> tuple:
        self.credit = [credit + weight for credit, weight in zip(self.credit, self.weights)]
        pick = max(range(len(self.choices)), key=lambda index: self.credit[index] + self.rng.uniform(0.0, 0.25))
        self.credit[pick] -= 1.0
        return self.choices[pick]


class Quota:
    """Hands out an event to a fixed share of the calls, at uneven intervals."""

    def __init__(self, share: float, rng: random.Random) -> None:
        self.share, self.rng, self.credit = share, rng, 0.0
        self.threshold = rng.uniform(0.3, 1.0)

    def hit(self) -> bool:
        self.credit += self.share
        if self.credit < self.threshold:
            return False
        self.credit -= 1.0
        self.threshold = self.rng.uniform(0.0, 1.0)
        return True


def container_number(serial: int) -> str:
    """An ISO 6346 number with a correct check digit; the owner code is invented."""
    letters = dict(zip("ABCDEFGHIJKLMNOPQRSTUVWXYZ",
                       [n for n in range(10, 39) if n % 11 != 0]))
    body = f"KQHU{serial:06d}"
    total = sum((letters[c] if c.isalpha() else int(c)) * 2 ** i for i, c in enumerate(body))
    return f"{body}{total % 11 % 10}"


# --------------------------------------------------------------------------
# The simulation
# --------------------------------------------------------------------------
class World:
    def __init__(self, anchor: dt.date) -> None:
        self.anchor = anchor
        self.now = at(anchor, 17)
        self.start = anchor - dt.timedelta(days=WINDOW_DAYS)
        self.places = Places()
        self.prices = Prices()
        self.trips: list[Trip] = []
        self.loads: list[Load] = []
        self.incidents: list[Incident] = []
        self.costs: list[Cost] = []
        self.services: list[Service] = []
        self.containers: list[Container] = []
        self.position: dict[str, str] = {}
        self.odometer: dict[str, float] = {}
        shared = random.Random(f"{SEED}-shared")
        self._late = Quota(LATE_SHARE, shared)
        self._cancel = Quota(CANCELLED_SHARE, shared)
        self._incident = Quota(SMALL_INCIDENT_SHARE, shared)
        self._shared = shared
        for truck in master.TRUCKS:
            self._run_truck(truck)
        self._open_loads()
        self._fixed_costs()
        self._finish()

    # ---- cargo -----------------------------------------------------------
    def _cargo(self, lane: master.Lane, truck: master.Truck, rng: random.Random, share: int) -> list[Item]:
        low, high = lane.kg
        limit = min(high, truck.payload_kg)
        target = rng.uniform(low, limit)
        room = master.CONTAINERS[lane.iso][1] if lane.iso else truck.body_m3
        if truck.kind == "FLATBED":
            room = 200.0  # an open bed: weight is the limit
        room = room * 0.9 / share
        goods = master.GOODS[lane.goods]
        count = min(rng.randint(*lane.lines), len(goods))
        chosen = sorted(rng.sample(range(len(goods)), count))
        parts = [rng.uniform(0.6, 1.4) for _ in chosen]
        items = []
        for index, part in zip(chosen, parts):
            sku, description, unit, kg, m3 = goods[index]
            quantity = target * part / sum(parts) / kg
            step = 10 if quantity >= 200 else 5 if quantity >= 40 else 1
            quantity = max(1, int(quantity // step * step))
            items.append([sku, description, unit, quantity, kg, m3, step])
        while sum(i[3] * i[5] for i in items) > room:
            largest = max(items, key=lambda i: i[3] * i[5])
            largest[3] -= largest[6]
        while sum(i[3] * i[4] for i in items) > limit:  # a single coil can outweigh its part
            spare = [i for i in items if i[3] > i[6]]
            if spare:
                min(spare, key=lambda i: i[4])[3] -= min(spare, key=lambda i: i[4])[6]
            else:
                items.remove(max(items, key=lambda i: i[4]))
        # Fill up with the lightest line when rounding down left the load below its range.
        light = min(items, key=lambda i: i[4])
        while (sum(i[3] * i[4] for i in items) + light[4] * light[6] <= limit
               and sum(i[3] * i[4] for i in items) < target - light[4] * light[6]
               and sum(i[3] * i[5] for i in items) + light[5] * light[6] <= room):
            light[3] += light[6]
        return [Item(sku, description, unit, quantity, quantity * kg, quantity * m3)
                for sku, description, unit, quantity, kg, m3, _ in items]

    def _load(self, lane_key: str, truck: master.Truck, rng: random.Random, share: int = 1) -> Load:
        lane = master.LANES[lane_key]
        load = Load(lane, truck, self._cargo(lane, truck, rng, share), self.places.road_km(lane.origin, lane.destination))
        load.note = rng.choice(lane.notes) if lane.notes and rng.random() < 0.7 else ""
        return load

    def _price(self, load: Load, day: dt.date, rng: random.Random) -> int:
        lane = load.lane
        origin, destination = self.places[lane.origin], self.places[lane.destination]
        price = self.prices.freight(
            load.km, load.truck.freight_class, cold=load.truck.kind == "REEFER",
            southbound=origin["corridor_km"] - destination["corridor_km"] > 150, day=day)
        if lane.load_type == "LTL":
            table = self.prices.data["freight"]["ltl_factor"]  # small lots pay more per kilogram
            size = min(1.0, load.kg / table["large_from_kg"])
            price *= load.kg / load.truck.payload_kg * (table["small"] + (table["large"] - table["small"]) * size)
            price = max(price, 350_000)
        price *= rng.uniform(0.96, 1.04)
        step = 10_000 if price < 2_000_000 else 50_000
        return int(round(price / step)) * step

    # ---- building a trip -------------------------------------------------
    @staticmethod
    def _speed(km: float, rng: random.Random) -> float:
        if km < 25:
            speed = rng.uniform(36, 40)
        elif km < 60:
            speed = rng.uniform(38, 46)
        elif km < 120:
            speed = rng.uniform(44, 52)
        else:
            speed = rng.uniform(49, 57)
        return max(speed, km / (MAX_LEG_MINUTES / 60))

    def _leg(self, km: float, rng: random.Random) -> tuple[float, int]:
        """Kilometres really driven and the minutes they took."""
        if km == 0:
            return 0.0, 0
        driven = round(km * rng.uniform(1.0, 1.012), 1)
        return driven, max(1, int(driven / self._speed(driven, rng) * 60))

    def _stops_to(self, a: str, stop: Stop, truck: master.Truck, rng: random.Random) -> list[Stop]:
        stops = []
        path = self.places.route(a, stop.place)
        for place, km in path[:-1]:
            driven, drive = self._leg(km, rng)
            meal = rng.random() < 0.35
            rest = rng.randint(50, 85) if meal else rng.randint(25, 45)
            if len(truck.drivers) == 2 and rng.random() < 0.18:
                rest += rng.randint(90, 180)  # both drivers sleep for a while
            stops.append(Stop("BREAK", place, stop.load, driven, drive, stop.laden, work=rest,
                              jitter=rng.randint(0, 70), road_km=km))
        stop.road_km = path[-1][1]
        stop.km, stop.drive = self._leg(stop.road_km, rng)
        return [*stops, stop]

    def _call(self, kind: str, load: Load, place: str, laden: bool, rng: random.Random) -> Stop:
        port = self.places[place]["kind"] == "port"
        tonnes = load.kg / 1000
        if port or load.lane.iso and kind == "PICKUP" and place in ("catlai", "caimep", "dinhvu"):
            work, wait = rng.randint(25, 55), rng.randint(20, 75)
        elif load.truck.kind in ("FLATBED",):
            work, wait = int(25 + 2.2 * tonnes * rng.uniform(0.8, 1.2)), rng.randint(12, 45)
        else:
            work, wait = int(18 + 5.5 * tonnes * rng.uniform(0.8, 1.2)), rng.randint(8, 45)
            if tonnes > 16:
                work = rng.randint(95, 160)
        return Stop(kind, place, load, 0, 0, laden, wait=wait, work=work, leave=rng.randint(6, 20),
                    jitter=rng.randint(0, 60), waits_for_workday=kind == "PICKUP" and rng.random() < 0.6)

    def _build(self, truck: master.Truck, shape: str, lanes: tuple[str, ...], position: str,
               rng: random.Random) -> Trip:
        share = len(lanes) if shape == "share" else 1
        loads = [self._load(key, truck, rng, share) for key in lanes]
        calls: list[Stop] = []
        if shape == "share":
            calls += [self._call("PICKUP", load, load.lane.origin, index > 0, rng) for index, load in enumerate(loads)]
            calls += [self._call("DELIVERY", load, load.lane.destination, True, rng) for load in loads]
        else:
            for load in loads:
                calls.append(self._call("PICKUP", load, load.lane.origin, False, rng))
                calls.append(self._call("DELIVERY", load, load.lane.destination, True, rng))
        stops: list[Stop] = []
        here = position
        for call in calls:
            stops += self._stops_to(here, call, truck, rng)
            here = call.place
        if shape == "share":  # the second order is loaded at the same dock
            for index, stop in enumerate(stops[1:], start=1):
                if stop.km == 0 and stop.kind == "PICKUP" and stops[index - 1].place == stop.place:
                    stop.wait = rng.randint(2, 8)
        trip = Trip(truck, shape, loads, stops, position, fuel_noise=rng.uniform(0.97, 1.045))
        if self.places.km(here, truck.depot) <= 200:
            trip.return_road_km = self.places.km(here, truck.depot)
            trip.return_km, trip.return_drive = self._leg(trip.return_road_km, rng)
        for load in loads:
            load.trip = trip
        return trip

    def _opening(self, moment: dt.datetime, stop: Stop) -> dt.datetime:
        """Warehouses serve trucks from 6:30 to 18:45, ports and the wholesale market day and night."""
        if not self.places.always_open(stop.place):
            if moment < at(moment.date(), 6, 30):
                moment = at(moment.date(), 6, 45) + minutes(stop.jitter)
            elif moment > at(moment.date(), 18, 45):
                moment = at(moment.date() + dt.timedelta(days=1), 6, 45) + minutes(stop.jitter)
        if stop.waits_for_workday and self.prices.is_off(moment.date()):
            day = moment.date()
            while self.prices.is_off(day):
                day += dt.timedelta(days=1)
            moment = at(day, 6, 50) + minutes(stop.jitter)
        return moment

    def _run(self, trip: Trip, start: dt.datetime, duty: Duty, extra: dict[int, tuple[str, int]]) -> None:
        """Fill in every time of the trip; extra holds delays as stop index -> (cause, minutes)."""
        moment = start
        for index, stop in enumerate(trip.stops):
            leaving = duty.next_start(moment, stop.drive, stop.jitter) if stop.drive else moment
            duty.add(leaving, stop.drive)
            if index == 0:
                trip.dispatched_at = leaving
            else:
                previous = trip.stops[index - 1]
                previous.departed = leaving
                if previous.kind == "BREAK":
                    previous.completed = leaving
            cause, lost = extra.get(index, ("", 0))
            stop.arrived = leaving + minutes(stop.drive)
            if stop.kind == "BREAK":
                stop.started = stop.arrived
                stop.completed = stop.arrived + minutes(stop.work + lost)
                moment = stop.completed
            else:
                ready = self._opening(stop.arrived + minutes(stop.wait), stop)
                stop.started = ready + minutes(lost if cause in ("queue", "gate", "port") else 0)
                stop.completed = stop.started + minutes(stop.work + (0 if cause in ("queue", "gate", "port") else lost))
                moment = stop.completed + minutes(stop.leave)
        last = trip.stops[-1]
        if trip.return_drive:
            last.departed = duty.next_start(moment, trip.return_drive, last.jitter)
            duty.add(last.departed, trip.return_drive)
            trip.completed_at = last.departed + minutes(trip.return_drive)
        else:
            last.departed = moment
            trip.completed_at = moment + minutes(8)

    # ---- running one truck -----------------------------------------------
    def _pickup_day(self, day: dt.date, rng: random.Random) -> dt.date:
        while (self.prices.is_holiday(day) and rng.random() < 0.92) or (day.weekday() == 6 and rng.random() < 0.72):
            day += dt.timedelta(days=2 if rng.random() < 0.4 else 1)
        return day

    @staticmethod
    def _office_hour(moment: dt.datetime, rng: random.Random) -> dt.datetime:
        """Customers send orders by day: move a moment at night to the afternoon before it."""
        if moment.hour < 7:
            moment = at(moment.date() - dt.timedelta(days=1), rng.randint(14, 17), rng.randint(0, 59))
        elif moment.hour >= 20:
            moment = at(moment.date(), rng.randint(14, 17), rng.randint(0, 59))
        return moment.replace(second=0, microsecond=0)

    @staticmethod
    def _working_hour(moment: dt.datetime) -> dt.datetime:
        """The half hour after a moment, or the next morning if warehouses are closed by then."""
        moment = ceil_half_hour(moment)
        if moment.hour >= 20:
            return at(moment.date() + dt.timedelta(days=1), 9)
        return at(moment.date(), 9) if moment.hour < 7 else moment

    def _first_departure(self, trip: Trip, free_at: dt.datetime, rng: random.Random) -> dt.datetime:
        """Leave so that the truck reaches the first pickup at a sensible hour of a working day."""
        first = next(index for index, stop in enumerate(trip.stops) if stop.kind == "PICKUP")
        lead = sum(stop.drive for stop in trip.stops[:first + 1]) + sum(stop.work for stop in trip.stops[:first])
        earliest = free_at + minutes(lead)
        day = self._pickup_day(earliest.date(), rng)
        arrival = at(day, 6, 30) + minutes(int(rng.triangular(0, 510, 90)))
        while arrival < earliest:
            day = self._pickup_day(day + dt.timedelta(days=1), rng)
            arrival = at(day, 6, 30) + minutes(int(rng.triangular(0, 510, 90)))
        return arrival - minutes(lead)

    def _delay(self, trip: Trip, rng: random.Random) -> tuple[int, str]:
        """Choose where and why the last load of the trip gets held up."""
        load = trip.loads[-1]
        delivery = len(trip.stops) - 1
        previous = max((i for i, stop in enumerate(trip.stops) if stop.kind == "DELIVERY" and i != delivery), default=-1)
        pickup = next(i for i, stop in enumerate(trip.stops) if stop.kind == "PICKUP" and stop.load is load)
        breaks = [i for i in range(max(previous, pickup) + 1, delivery) if trip.stops[i].kind == "BREAK"]
        at_port = self.places[trip.stops[delivery].place]["kind"] == "port"
        causes = [("gate" if at_port else "queue", delivery)] * 3
        if trip.shape != "share":
            causes.append(("crane" if load.truck.kind == "FLATBED" else "loading", pickup))
            if trip.stops[pickup].place in ("catlai", "caimep", "dinhvu"):
                causes += [("port", pickup)] * 2
        if breaks:
            causes += [("breakdown", rng.choice(breaks))] * 3
            month = trip.stops[breaks[0]].arrived.month
            central = [i for i in breaks if 380 < self.places[trip.stops[i].place]["corridor_km"] < 1_450]
            if central and month in (9, 10, 11, 12):
                causes += [("weather", rng.choice(central))] * 4
        cause, index = rng.choice(causes)
        return index, cause

    def _run_truck(self, truck: master.Truck) -> None:
        rng = random.Random(f"{SEED}-{truck.key}")
        duty = Duty(len(truck.drivers))
        position = truck.depot
        self.odometer[truck.key] = float(truck.odometer_km)
        free_at = at(self.start + dt.timedelta(days=truck.starts_day), 5) + minutes(rng.randint(0, 240))
        ready_at = free_at
        next_service = truck.odometer_km + (3_000 if truck.starts_day > 30 else rng.randint(1_500, 9_000))
        cycles = Rotation(truck.cycles, rng)
        workshop = self.now - dt.timedelta(days=2, hours=9) if truck.key == "t07" else None
        while True:
            cycle = cycles.next()
            for order, (shape, lanes) in enumerate(cycle):
                trip = self._build(truck, shape, lanes, position, rng)
                start = self._first_departure(trip, free_at, rng)
                if truck.key in master.ON_THE_ROAD_TODAY and start > self.now:
                    start = self._leave_before_now(trip, start, ready_at, rng)
                if workshop and start > workshop - dt.timedelta(days=4):
                    self._workshop(truck, workshop)
                    self.position[truck.key] = position
                    return
                self._schedule(trip, start, duty, rng)
                if trip.dispatched_at > self.now + dt.timedelta(hours=52):
                    self.position[truck.key] = position
                    return
                self._commit(trip, rng)
                if trip.status != "COMPLETED":
                    self.position[truck.key] = position
                    return
                self._maybe_cancelled(truck, trip, rng)
                position = truck.depot if trip.return_drive else trip.stops[-1].place
                ready_at = trip.completed_at + dt.timedelta(hours=12)
                free_at = trip.completed_at + dt.timedelta(hours=rng.uniform(8, 26) if order + 1 < len(cycle) else 9)
                if self.odometer[truck.key] >= next_service and trip.return_drive:
                    free_at = self._service(truck, trip.completed_at, rng)
                    next_service = self.odometer[truck.key] + rng.randint(9_000, 11_500)
            free_at += dt.timedelta(days=rng.uniform(*truck.gap_days))

    def _leave_before_now(self, trip: Trip, planned: dt.datetime, ready_at: dt.datetime, rng: random.Random) -> dt.datetime:
        """Shorten the last idle time of a truck, so that the control room has trips to follow on the anchor day."""
        for hours in (10, 34, 58):
            start = self._first_departure(trip, max(ready_at, self.now - dt.timedelta(hours=hours)), rng)
            if start < self.now - dt.timedelta(hours=2):
                return start
        return planned

    def _schedule(self, trip: Trip, start: dt.datetime, duty: Duty, rng: random.Random) -> None:
        self._run(trip, start, duty.copy(), {})
        for stop in trip.stops:
            stop.planned = stop.arrived
        for load in trip.loads:
            pickup, delivery = self._calls(trip, load)
            load.requested_pickup = floor_half_hour(pickup.started if pickup.started - pickup.arrived > minutes(180)
                                                    else pickup.arrived)
            slack = rng.randint(170, 330) if load.km > 250 else rng.randint(50, 130)
            load.requested_delivery = ceil_half_hour(delivery.completed + minutes(slack))
            if not self.places.always_open(delivery.place):  # nobody promises a delivery to a closed warehouse
                closing = at(delivery.completed.date(), 20)
                load.requested_delivery = min(load.requested_delivery, max(closing, ceil_half_hour(delivery.completed + minutes(20))))
            load.price = self._price(load, load.requested_pickup.date(), rng)
        hits = [load for load in trip.loads if self._late.hit()]
        if not hits:
            self._run(trip, start, duty, {})
            return
        index, cause = self._delay(trip, rng)
        load = trip.loads[-1]
        tight = ceil_half_hour(self._calls(trip, load)[1].completed + minutes(25))  # late loads had little time to spare
        load.requested_delivery = min(load.requested_delivery, tight)
        lost = rng.randint(130, 300)
        breaks = [i for i, stop in enumerate(trip.stops) if stop.kind == "BREAK" and i > trip.stops.index(self._calls(trip, load)[0])]
        while True:
            if lost > 420 and breaks and cause not in ("breakdown", "weather"):  # nobody waits all day for a forklift
                index, cause = rng.choice(breaks), "breakdown"
            trial = duty.copy()
            self._run(trip, start, trial, {index: (cause, lost)})
            if load.trip.stops[-1].completed > load.requested_delivery + minutes(35):
                break
            lost += 40
        duty.days, duty.weeks = trial.days, trial.weeks
        self._explain(trip, load, index, cause, lost, rng)

    @staticmethod
    def _calls(trip: Trip, load: Load) -> tuple[Stop, Stop]:
        mine = [stop for stop in trip.stops if stop.load is load]
        return (next(stop for stop in mine if stop.kind == "PICKUP"),
                next(stop for stop in mine if stop.kind == "DELIVERY"))

    def _explain(self, trip: Trip, load: Load, index: int, cause: str, lost: int, rng: random.Random) -> None:
        stop = trip.stops[index]
        kind, texts = master.DELAY_REASONS[cause]
        reason, resolution = rng.choice(texts)
        hours, rest = divmod(int(round(lost / 15) * 15), 60)
        length = f"{hours} tiếng" + (f" {rest} phút" if rest else "")
        begins = stop.arrived + minutes(stop.wait) if stop.kind != "BREAK" else stop.arrived + minutes(5)
        ends = stop.started if cause in ("queue", "gate", "port") else stop.completed
        self.incidents.append(Incident(
            load, kind, reason.format(hours=length, place=self.places[stop.place]["name"]), resolution,
            begins, max(ends, begins + minutes(30)), True, cause))
        if cause == "breakdown":
            tyre = "lốp" in reason
            parts = rng.randint(38, 62) * 100_000 if tyre else rng.randint(12, 46) * 100_000
            service = Service(
                trip.truck, "tire_service" if tyre else "repair", begins + minutes(lost * 0.6), 0,
                f"Thợ lưu động khu vực {self.places[stop.place]['name']}", rng.randint(4, 9) * 100_000, parts,
                "Thay lốp sau bên phải trên đường" if tyre else reason.split(",")[0],
                "Thay 1 lốp, cân chỉnh áp suất" if tyre else resolution.split(",")[0])
            self.services.append(service)
            trip.breakdown = (index, service)

    def _commit(self, trip: Trip, rng: random.Random) -> None:
        truck = trip.truck
        trip.odometer_start = self.odometer[truck.key]
        self._statuses(trip)
        ordered = trip.loads[0].requested_pickup
        for load in trip.loads:
            wanted = ordered - dt.timedelta(days=rng.uniform(0.9, 3.6))
            created = at(wanted.date(), rng.randint(7, 17), rng.randint(0, 59))
            if created.weekday() == 6:
                created -= dt.timedelta(days=1)
            latest = min(trip.dispatched_at, self.now) - dt.timedelta(hours=rng.uniform(1.5, 9))
            load.created_at = self._office_hour(min(created, latest), rng)
        trip.created_at = max(load.created_at for load in trip.loads) + minutes(rng.randint(12, 75))
        self._containers(trip, rng)
        self.trips.append(trip)
        self.loads += trip.loads
        if trip.breakdown:
            index, service = trip.breakdown
            service.odometer = int(trip.odometer_start + sum(stop.km for stop in trip.stops[:index + 1]))
        self._trip_costs(trip, rng)
        self.odometer[truck.key] += self._driven(trip)
        if trip.status == "COMPLETED":
            for load in trip.loads:
                late = any(incident.load is load for incident in self.incidents)
                if not late and self._incident.hit():
                    self._small_incident(load, rng)

    def _driven(self, trip: Trip) -> float:
        done = sum(stop.km for stop in trip.stops if stop.arrived <= self.now)
        return done + (trip.return_km if trip.completed_at <= self.now else 0)

    def _statuses(self, trip: Trip) -> None:
        now = self.now
        trip.status = ("COMPLETED" if trip.completed_at <= now else
                       "ACTIVE" if trip.dispatched_at <= now else "PLANNED")
        for load in trip.loads:
            pickup, delivery = self._calls(trip, load)
            load.dispatched_at = trip.dispatched_at if trip.dispatched_at <= now else None
            load.picked_up_at = pickup.completed if pickup.completed <= now else None
            load.delivered_at = delivery.completed if delivery.completed <= now else None
            load.status = ("DELIVERED" if load.delivered_at else "IN_TRANSIT" if pickup.departed <= now else
                           "PICKED_UP" if load.picked_up_at else "DISPATCHED" if load.dispatched_at else "ASSIGNED")

    def _containers(self, trip: Trip, rng: random.Random) -> None:
        lanes = [load.lane for load in trip.loads if load.lane.iso]
        if not lanes:
            return
        port = next(place for lane in lanes for place in (lane.origin, lane.destination)
                    if self.places[place]["kind"] == "port")
        box = Container(container_number(rng.randint(120_000, 989_999)), lanes[0].iso, port, trip.loads)
        last = trip.loads[-1]
        if last.delivered_at and self.places[last.lane.destination]["kind"] != "port":
            returned = last.delivered_at + dt.timedelta(days=rng.uniform(1.2, 4.0))
            box.returned_at = returned if returned <= self.now else None
        for load in trip.loads:
            load.container = box
        self.containers.append(box)

    def _small_incident(self, load: Load, rng: random.Random) -> None:
        fitting = [row for row in master.SMALL_INCIDENTS if row[1] == load.customer]
        if not fitting:
            return
        kind, _, reason, resolution = rng.choice(fitting)
        count = rng.randint(20, 60) if "kg" in reason else rng.randint(2, 7)
        _, delivery = self._calls(load.trip, load)
        found = delivery.started + (delivery.completed - delivery.started) * 0.5
        solved = delivery.completed + dt.timedelta(hours=rng.uniform(1, 30))
        if solved <= self.now:
            self.incidents.append(Incident(load, kind, reason.format(n=count), resolution, found, solved, False))

    def _maybe_cancelled(self, truck: master.Truck, trip: Trip, rng: random.Random) -> None:
        for _ in trip.loads:
            if not self._cancel.hit():
                continue
            lanes = [keys[0] for _, cycle in truck.cycles for shape, keys in cycle if shape != "share"]
            load = self._load(rng.choice(lanes), truck, rng)
            pickup = at(self._pickup_day(trip.completed_at.date() + dt.timedelta(days=2), rng), rng.randint(7, 14))
            load.requested_pickup = pickup
            hours = load.km / 45 + 12 * int(load.km / 450) + 5
            load.requested_delivery = self._working_hour(pickup + dt.timedelta(hours=hours))
            load.created_at = self._office_hour(pickup - dt.timedelta(days=2, hours=rng.randint(0, 5), minutes=rng.randint(0, 59)), rng)
            load.cancelled_at = load.created_at + dt.timedelta(hours=rng.uniform(3, 26))
            load.cancelled_at = at(load.cancelled_at.date(), rng.randint(8, 16), rng.randint(0, 59))
            load.cancelled_at = max(load.cancelled_at, load.created_at + minutes(95))
            if load.cancelled_at > self.now:
                continue
            load.price = self._price(load, pickup.date(), rng)
            load.note = rng.choice(master.CANCEL_REASONS + [master.CANCEL_CONTAINER] * (2 if load.lane.iso else 0))
            load.status = "CANCELLED"
            self.loads.append(load)

    def _open_loads(self) -> None:
        rng = random.Random(f"{SEED}-open")
        by_key = {truck.key: truck for truck in master.TRUCKS}
        for lane, truck, days in (("food_hn", "t01", 2), ("dairy_vl", "t06", 1), ("steel_vsip", "t08", 1),
                                  ("retail_dna", "t04", 2), ("cosm_dn", "t03", 3)):
            load = self._load(lane, by_key[truck], rng)
            day = self.anchor + dt.timedelta(days=days)
            while self.prices.is_off(day):
                day += dt.timedelta(days=1)
            load.requested_pickup = at(day, rng.randint(7, 13), rng.choice((0, 30)))
            hours = load.km / 45 + 12 * int(load.km / 450) + 6
            load.requested_delivery = self._working_hour(load.requested_pickup + dt.timedelta(hours=hours))
            load.created_at = self.now - dt.timedelta(hours=rng.uniform(0.6, 8.5))
            load.price = self._price(load, load.requested_pickup.date(), rng)
            self.loads.append(load)

    # ---- costs -----------------------------------------------------------
    def _phases(self, trip: Trip) -> list[tuple[list[Load], list[int]]]:
        """Group the legs by the load(s) that must carry their cost: (loads, stop indexes)."""
        if trip.shape == "share":
            return [(trip.loads, list(range(len(trip.stops))))]
        phases, first = [], 0
        for load in trip.loads:
            last = trip.stops.index(self._calls(trip, load)[1])
            phases.append(([load], list(range(first, last + 1))))
            first = last + 1
        return phases

    @staticmethod
    def _split_amount(amount: int, loads: list[Load], step: int = 1) -> list[tuple[Load, int]]:
        """Divide by weight; the last load takes the rest, so the parts add up."""
        total = sum(load.kg for load in loads)
        parts, left = [], amount
        for load in loads[:-1]:
            part = int(round(amount * load.kg / total / step)) * step
            parts.append((load, part))
            left -= part
        return [*parts, (loads[-1], left)]

    def _trip_costs(self, trip: Trip, rng: random.Random) -> None:
        if trip.status == "PLANNED":
            return
        phases = self._phases(trip)
        for number, (loads, indexes) in enumerate(phases):
            final = number == len(phases) - 1
            self._fuel(trip, loads, indexes, final)
            self._tolls(trip, loads, indexes, final)
            self._driver_pay(trip, loads, indexes, final, rng)
            self._handling(trip, loads, indexes, rng)

    def _fuel(self, trip: Trip, loads: list[Load], indexes: list[int], final: bool) -> None:
        truck = trip.truck
        legs = []  # (time the leg starts, place it starts from, km before it, litres)
        km_before = sum(stop.km for stop in trip.stops[:indexes[0]])
        for index in indexes:
            stop = trip.stops[index]
            start = trip.dispatched_at if index == 0 else trip.stops[index - 1].departed
            place = trip.start_place if index == 0 else trip.stops[index - 1].place
            norm = truck.litres_loaded if stop.laden else truck.litres_empty
            legs.append((start, place, km_before, stop.km * norm / 100 * trip.fuel_noise))
            km_before += stop.km
        if final and trip.return_km:
            legs.append((trip.stops[-1].departed, trip.stops[-1].place, km_before,
                         trip.return_km * truck.litres_empty / 100 * trip.fuel_noise))
        fills, current = [], None
        for start, place, before, litres in legs:
            if litres == 0:
                continue
            if current is None or current[3] + litres > truck.tank_litres:
                current = [start, place, before, 0.0]
                fills.append(current)
            current[3] += litres
        for start, place, before, litres in fills:
            moment = start - minutes(7)
            if moment > self.now:
                continue
            total = sum(load.kg for load in loads)
            area = self.places[place]
            vendor = area["name"] if place == "rest_vanninh" else f"Cửa hàng xăng dầu {area.get('area') or area['name']}"
            for load in loads:
                share = round(litres * load.kg / total, 1)
                price = self.prices.diesel(moment)
                note = f"Đổ {decimal(share)} lít dầu DO 0,05S, giá {thousands(price)} đ/lít."
                if len(loads) > 1:
                    note += " Chia theo trọng lượng hàng ghép."
                self.costs.append(Cost("FUEL", int(round(share * price)), moment, vendor, note, truck, trip, load,
                                       litres=share, odometer=int(trip.odometer_start + before)))

    def toll_places(self, trip: Trip, indexes: list[int], final: bool) -> list[tuple[str, str]]:
        """The stretches a phase drives, without the rest stops in between."""
        places = [trip.start_place if indexes[0] == 0 else trip.stops[indexes[0] - 1].place]
        places += [trip.stops[index].place for index in indexes if trip.stops[index].kind != "BREAK"]
        if final and trip.return_km:
            places.append(trip.truck.depot)
        return [(a, b) for a, b in zip(places, places[1:]) if a != b]

    def _tolls(self, trip: Trip, loads: list[Load], indexes: list[int], final: bool) -> None:
        moment = trip.stops[indexes[-1]].arrived
        if moment > self.now:
            return
        amount = sum(price for a, b in self.toll_places(trip, indexes, final)
                     for _, price in self.prices.tolls(self.places[a], self.places[b], trip.truck.toll_group, moment.date()))
        if not amount:
            return
        for load, part in self._split_amount(amount, loads, 1_000):
            self.costs.append(Cost(
                "TOLL", part, moment, "Thu phí không dừng VETC",
                f"Phí cao tốc và trạm thu phí, xe nhóm {trip.truck.toll_group}, chặng {self.lane_name(load)}.",
                trip.truck, trip, load))

    def _driver_pay(self, trip: Trip, loads: list[Load], indexes: list[int], final: bool, rng: random.Random) -> None:
        if trip.status != "COMPLETED":
            return
        km = sum(trip.stops[index].km for index in indexes) + (trip.return_km if final else 0)
        crew = trip.truck.drivers
        rate = 950 if len(crew) == 2 else 1_250
        if trip.truck.is_tractor:
            rate += 250
        amount = max(250_000 if trip.truck.payload_kg > 3_000 else 180_000, km * rate + rng.randint(0, 6) * 10_000)
        amount = int(round(amount / 10_000)) * 10_000
        for driver in crew:
            for load, part in self._split_amount(amount, loads, 10_000):
                self.costs.append(Cost(
                    "DRIVER_PAY", part, trip.completed_at + minutes(25), "Khoán chuyến tài xế",
                    f"Khoán chuyến {self.lane_name(load)}, {round(km):d} km.", trip.truck, trip, load, driver))

    def _handling(self, trip: Trip, loads: list[Load], indexes: list[int], rng: random.Random) -> None:
        nights = [trip.stops[index] for index in indexes
                  if trip.stops[index].kind == "BREAK"
                  and trip.stops[index].departed - trip.stops[index].arrived > dt.timedelta(hours=5)
                  and trip.stops[index].departed.date() > trip.stops[index].arrived.date()
                  and trip.stops[index].departed <= self.now]
        if nights:
            amount = sum(rng.randint(5, 9) * 10_000 for _ in nights)
            self.costs.append(Cost("PARKING", amount, nights[-1].departed, "Bãi đậu xe qua đêm",
                                   f"Gửi xe {len(nights)} đêm dọc đường.", trip.truck, trip, loads[-1]))
        for load in loads:
            by_hand = all(item.unit in ("CARTON", "BAG") for item in load.items) and not load.lane.iso
            if load.delivered_at and by_hand and load.kg > 3_000 and rng.random() < 0.38:
                amount = int(round(load.kg / 1000 * rng.randint(55, 75))) * 1_000
                self.costs.append(Cost("LUMPER", int(round(amount, -4)), load.delivered_at, "Tổ bốc xếp kho nhận",
                                       f"Bốc xếp {load.kg / 1000:.1f} tấn tại {self.places[load.lane.destination]['area']}."
                                       .replace(".", ",", 1), trip.truck, trip, load))

    def _service(self, truck: master.Truck, after: dt.datetime, rng: random.Random) -> dt.datetime:
        day = after.date() + dt.timedelta(days=1)
        while self.prices.is_off(day):
            day += dt.timedelta(days=1)
        moment = at(day, rng.randint(8, 10), rng.choice((0, 15, 30, 45)))
        if moment > self.now:
            return after + dt.timedelta(hours=9)
        heavy = truck.payload_kg > 6_000
        odometer = int(self.odometer[truck.key])
        self.services.append(Service(
            truck, "oil_change", moment, odometer, "Xưởng sửa chữa xe tải khu vực Cát Lái"
            if truck.depot == "depot_hcm" else "Xưởng sửa chữa xe tải khu vực Đình Vũ",
            rng.randint(4, 7) * 100_000, (rng.randint(34, 58) if heavy else rng.randint(12, 21)) * 100_000,
            f"Bảo dưỡng định kỳ ở {thousands(odometer)} km",
            "Thay dầu động cơ, lọc dầu, lọc nhiên liệu; bơm mỡ, kiểm tra phanh"))
        return moment + dt.timedelta(hours=6)

    def _workshop(self, truck: master.Truck, moment: dt.datetime) -> None:
        self.services.append(Service(
            truck, "repair", at(moment.date(), 8, 30), int(self.odometer[truck.key]),
            "Xưởng điện lạnh ô tô khu vực Cát Lái", 1_800_000, 9_600_000,
            "Máy lạnh thùng không xuống đủ nhiệt độ", "Thay lốc lạnh, nạp ga; đang chạy thử nhiệt độ"))

    def _fixed_costs(self) -> None:
        rng = random.Random(f"{SEED}-fixed")
        for service in sorted(self.services, key=lambda row: (row.at, row.truck.key)):
            category = {"tire_service": "TIRE", "repair": "REPAIR"}.get(service.kind, "MAINTENANCE")
            self.costs.append(Cost(category, service.labour + service.parts, service.at, service.vendor,
                                   service.description + ".", service.truck, odometer=service.odometer, service=service))
        for truck in master.TRUCKS:
            first = self.start + dt.timedelta(days=max(truck.starts_day - 3, rng.randint(5, 165)))
            premium = int(round((3_200_000 + truck.payload_kg * 520 + (6_000_000 if truck.is_tractor else 0)), -4))
            self.costs.append(Cost("INSURANCE", premium, at(first, 10, 15), "Đại lý bảo hiểm xe cơ giới",
                                   f"Bảo hiểm trách nhiệm dân sự và vật chất xe {truck.plate}, kỳ 12 tháng.", truck))
        year, month = self.start.year, self.start.month
        while True:
            label = f"{month:02d}/{year}"
            year, month = (year + 1, 1) if month == 12 else (year, month + 1)
            payday = at(dt.date(year, month, 5), 9, 30)
            if payday > self.now:
                break
            for truck in master.TRUCKS:
                if at(self.start + dt.timedelta(days=truck.starts_day), 0) > payday - dt.timedelta(days=20):
                    continue
                for key in truck.drivers:
                    driver = next(row for row in master.DRIVERS if row.key == key)
                    self.costs.append(Cost("DRIVER_PAY", driver.base_salary, payday, "Lương cơ bản tài xế",
                                           f"Lương cơ bản tháng {label}, chưa gồm khoán chuyến.", driver=key))
            office = sum(row[5] for row in master.OFFICE)
            self.costs.append(Cost("OTHER", office, payday, "Khối văn phòng", f"Lương khối văn phòng tháng {label}."))
            self.costs.append(Cost("OTHER", 22_000_000, payday, "Chủ cho thuê bãi xe",
                                   f"Tiền thuê bãi xe và văn phòng tháng {label}."))
            self.costs.append(Cost("OTHER", rng.randint(62, 98) * 100_000, payday - dt.timedelta(days=2),
                                   "Chi phí văn phòng", f"Điện, nước, internet và định vị xe tháng {label}."))

    # ---- names, numbers and order ----------------------------------------
    def lane_name(self, load: Load) -> str:
        return f"{self.places[load.lane.origin]['area']} – {self.places[load.lane.destination]['area']}"

    def _finish(self) -> None:
        self.loads.sort(key=lambda load: (load.created_at, load.lane.key, load.truck.key))
        for number, load in enumerate(self.loads, start=1001):
            load.number = number
        self.trips.sort(key=lambda trip: (trip.created_at, trip.truck.key))
        for number, trip in enumerate(self.trips, start=5001):
            trip.number = number
        self.costs = sorted((cost for cost in self.costs if cost.at <= self.now and cost.amount > 0),
                            key=lambda cost: (cost.at, cost.category, cost.load.number if cost.load else 0, cost.driver or ""))
        self.incidents = sorted((row for row in self.incidents if row.occurred_at <= self.now),
                                key=lambda row: (row.occurred_at, row.load.number))
        self.services = sorted((row for row in self.services if row.at <= self.now), key=lambda row: (row.at, row.truck.key))


def straight_km(a: dict, b: dict) -> float:
    lat_a, lat_b = math.radians(a["lat"]), math.radians(b["lat"])
    half = (math.sin((lat_b - lat_a) / 2) ** 2
            + math.cos(lat_a) * math.cos(lat_b) * math.sin(math.radians(b["lon"] - a["lon"]) / 2) ** 2)
    return 2 * 6371 * math.asin(math.sqrt(half))
