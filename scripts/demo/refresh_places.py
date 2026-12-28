#!/usr/bin/env python3
"""Look up the ward of every place and the road distance between them, and save both.

Reads the hand-written rows of scripts/demo/reference/places.json, asks OpenStreetMap (Nominatim)
for the ward, province and postcode at each coordinate and OSRM for the road distances, and writes
the answers back. Only run it after adding or moving a place: the generator itself never goes online.

    python3 scripts/demo/refresh_places.py
"""
from __future__ import annotations

import datetime as dt
import json
import pathlib
import time
import urllib.parse
import urllib.request

REFERENCE = pathlib.Path(__file__).parent / "reference"
HEADERS = {"User-Agent": "geo-lookup-script/1.0"}
WARD_PREFIXES = ("Phường ", "Xã ", "Thị trấn ")


def fetch(url: str) -> dict:
    with urllib.request.urlopen(urllib.request.Request(url, headers=HEADERS), timeout=60) as answer:
        return json.load(answer)


def ward_and_province(place: dict) -> dict:
    query = urllib.parse.urlencode({
        "lat": place["lat"], "lon": place["lon"], "format": "jsonv2", "zoom": 18, "accept-language": "vi"})
    answer = fetch(f"https://nominatim.openstreetmap.org/reverse?{query}")
    parts = [part.strip() for part in answer["display_name"].split(",")]
    wards = [part for part in parts if part.startswith(WARD_PREFIXES)]
    province = next(part for part in reversed(parts) if part != "Việt Nam" and not part.isdigit())
    return {
        "ward": wards[-1] if wards else None,
        "province": province.removeprefix("Tỉnh ").removeprefix("Thành phố "),
        "postcode": next((part for part in parts if part.isdigit()), None),
    }


def road_distances(places: list[dict]) -> list[list[float]]:
    points = ";".join(f"{place['lon']},{place['lat']}" for place in places)
    answer = fetch(f"https://router.project-osrm.org/table/v1/driving/{points}?annotations=distance")
    return [[round(metres / 1000, 1) for metres in row] for row in answer["distances"]]


def main() -> None:
    path = REFERENCE / "places.json"
    document = json.loads(path.read_text(encoding="utf-8"))
    for place in document["places"]:
        found = ward_and_province(place)
        place.update({key: value for key, value in found.items() if key not in place.get("fixed", [])})
        time.sleep(1.1)  # the public server allows one request a second
    document["looked_up_on"] = dt.date.today().isoformat()
    rows = ",\n".join("    " + json.dumps(place, ensure_ascii=False) for place in document.pop("places"))
    head = json.dumps(document, ensure_ascii=False, indent=2).rstrip("\n}")
    path.write_text(f'{head},\n  "places": [\n{rows}\n  ]\n}}\n', encoding="utf-8")

    places = json.loads(path.read_text(encoding="utf-8"))["places"]
    lines = [
        json.dumps(place["key"]) + ": " + json.dumps(row, separators=(",", ":"))
        for place, row in zip(places, road_distances(places))]
    (REFERENCE / "road-distances.json").write_text("{\n" + ",\n".join(lines) + "\n}\n", encoding="utf-8")


if __name__ == "__main__":
    main()
