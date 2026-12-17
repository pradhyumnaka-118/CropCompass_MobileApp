#!/usr/bin/env python3
"""Geocode bundled Karnataka mandi names with Nominatim, without guessed coordinates."""

from __future__ import annotations

import csv
import gzip
import json
import ssl
import time
from datetime import datetime, timezone
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen


ROOT = Path(__file__).resolve().parents[1]
BUNDLE = ROOT / "app/src/main/assets/data/market_snapshot.bin"
CACHE_PATH = ROOT / "tools/geocode_cache.json"
OVERRIDES_PATH = ROOT / "tools/manual_coords.csv"
COORDS_PATH = ROOT / "app/src/main/assets/data/mandi_coords.json"
REPORT_PATH = ROOT / "tools/geocode_report.md"
USER_AGENT = "CropCompassMandiGeocoder/1.0 (+https://github.com/pradhyumnaka-118/CropCompass_MobileApp)"
KARNATAKA_BOUNDS = (11.5, 18.5, 74.0, 78.6)  # min_lat, max_lat, min_lng, max_lng
MIN_REQUEST_INTERVAL_SECONDS = 1.0


def bundled_pairs() -> list[tuple[str, str]]:
    pairs: set[tuple[str, str]] = set()
    with gzip.open(BUNDLE, "rt", encoding="utf-8") as snapshot:
        metadata = json.loads(next(snapshot))
        if metadata.get("state") != "Karnataka":
            raise ValueError(f"Expected Karnataka snapshot, got {metadata.get('state')!r}")
        for line_number, line in enumerate(snapshot, start=2):
            row = json.loads(line)
            market = str(row.get("market", "")).strip()
            district = str(row.get("district", "")).strip()
            if not market or not district:
                raise ValueError(f"Missing market/district in bundled row {line_number}")
            pairs.add((market, district))
    return sorted(pairs, key=lambda pair: (pair[1].casefold(), pair[0].casefold()))


def inside_karnataka(lat: float, lng: float) -> bool:
    min_lat, max_lat, min_lng, max_lng = KARNATAKA_BOUNDS
    return min_lat <= lat <= max_lat and min_lng <= lng <= max_lng


def load_overrides() -> dict[tuple[str, str], tuple[float, float]]:
    overrides: dict[tuple[str, str], tuple[float, float]] = {}
    if not OVERRIDES_PATH.exists():
        return overrides
    with OVERRIDES_PATH.open(newline="", encoding="utf-8") as source:
        for row in csv.DictReader(source):
            market = row.get("market", "").strip()
            district = row.get("district", "").strip()
            if not market and not district:
                continue
            key = (market, district)
            lat, lng = float(row["lat"]), float(row["lng"])
            if not market or not district or not inside_karnataka(lat, lng):
                raise ValueError(f"Invalid or out-of-bounds manual coordinate override: {key}")
            overrides[key] = (lat, lng)
    return overrides


def load_cache() -> dict[str, dict[str, object]]:
    if not CACHE_PATH.exists():
        return {}
    data = json.loads(CACHE_PATH.read_text(encoding="utf-8"))
    return data.get("queries", {})


def save_cache(cache: dict[str, dict[str, object]]) -> None:
    payload = {"version": 1, "queries": cache}
    temporary = CACHE_PATH.with_suffix(".json.tmp")
    temporary.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temporary.replace(CACHE_PATH)


class Nominatim:
    def __init__(self, cache: dict[str, dict[str, object]]) -> None:
        self.cache = cache
        self.last_request_started = 0.0
        macos_ca_bundle = Path("/etc/ssl/cert.pem")
        self.ssl_context = ssl.create_default_context(
            cafile=str(macos_ca_bundle) if macos_ca_bundle.exists() else None
        )

    def lookup(self, query: str) -> dict[str, object]:
        cached = self.cache.get(query)
        if cached is not None:
            return cached

        wait = MIN_REQUEST_INTERVAL_SECONDS - (time.monotonic() - self.last_request_started)
        if wait > 0:
            time.sleep(wait)
        params = urlencode({"format": "jsonv2", "limit": 5, "q": query})
        request = Request(
            f"https://nominatim.openstreetmap.org/search?{params}",
            headers={"User-Agent": USER_AGENT, "Accept": "application/json"},
        )
        self.last_request_started = time.monotonic()
        try:
            with urlopen(request, timeout=20, context=self.ssl_context) as response:
                results = json.loads(response.read().decode("utf-8"))
        except (HTTPError, URLError, TimeoutError) as error:
            raise RuntimeError(f"Nominatim request failed for {query!r}: {error}") from error

        selected: dict[str, object] | None = None
        rejected = False
        for result in results:
            try:
                lat, lng = float(result["lat"]), float(result["lon"])
            except (KeyError, TypeError, ValueError):
                continue
            if inside_karnataka(lat, lng):
                selected = {
                    "status": "found",
                    "lat": lat,
                    "lng": lng,
                    "display_name": result.get("display_name", ""),
                    "cached_at": datetime.now(timezone.utc).isoformat(),
                }
                break
            rejected = True
        if selected is None:
            selected = {
                "status": "outside_karnataka" if rejected else "not_found",
                "cached_at": datetime.now(timezone.utc).isoformat(),
            }
        self.cache[query] = selected
        save_cache(self.cache)
        return selected


def write_outputs(pairs: list[tuple[str, str]], overrides: dict[tuple[str, str], tuple[float, float]]) -> None:
    cache = load_cache()
    nominatim = Nominatim(cache)
    coordinates: list[dict[str, object]] = []
    exact: list[tuple[str, str]] = []
    district_level: list[tuple[str, str]] = []
    failed: list[tuple[str, str]] = []
    district_cache: dict[str, dict[str, object]] = {}

    for index, (market, district) in enumerate(pairs, start=1):
        manual = overrides.get((market, district))
        if manual is not None:
            lat, lng = manual
            confidence = "EXACT"
            source = "manual override"
            exact.append((market, district))
        else:
            market_query = f"{market}, {district}, Karnataka, India"
            result = nominatim.lookup(market_query)
            if result["status"] == "found":
                lat, lng = float(result["lat"]), float(result["lng"])
                confidence = "EXACT"
                source = "Nominatim market query"
                exact.append((market, district))
            else:
                if district not in district_cache:
                    district_cache[district] = nominatim.lookup(f"{district}, Karnataka, India")
                fallback = district_cache[district]
                if fallback["status"] == "found":
                    lat, lng = float(fallback["lat"]), float(fallback["lng"])
                    confidence = "DISTRICT"
                    source = "Nominatim district fallback"
                    district_level.append((market, district))
                else:
                    failed.append((market, district))
                    print(f"[{index}/{len(pairs)}] FAILED {market}, {district}", flush=True)
                    continue

        if not inside_karnataka(lat, lng):
            failed.append((market, district))
            print(f"[{index}/{len(pairs)}] REJECTED out-of-bounds {market}, {district}", flush=True)
            continue
        coordinates.append({
            "market": market,
            "district": district,
            "lat": lat,
            "lng": lng,
            "geoConfidence": confidence,
            "source": source,
        })
        print(f"[{index}/{len(pairs)}] {confidence} {market}, {district}", flush=True)

    COORDS_PATH.parent.mkdir(parents=True, exist_ok=True)
    COORDS_PATH.write_text(
        json.dumps({"version": 1, "mandis": coordinates}, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    write_report(len(pairs), len(overrides), exact, district_level, failed)


def write_report(
    total: int,
    override_count: int,
    exact: list[tuple[str, str]],
    district_level: list[tuple[str, str]],
    failed: list[tuple[str, str]],
) -> None:
    lines = [
        "# Mandi geocoding report",
        "",
        f"- Distinct bundled market/district pairs: **{total}**",
        f"- Exact coordinates: **{len(exact)}** (includes {override_count} manual overrides)",
        f"- District-centre fallback: **{len(district_level)}**",
        f"- Failed: **{len(failed)}**",
        "- Provider: OpenStreetMap Nominatim; queries use `market, district, Karnataka, India`.",
        "- Coordinates outside latitude 11.5–18.5 or longitude 74.0–78.6 were rejected.",
        "",
        "## District-level fallbacks",
        "",
    ]
    lines.extend(f"- {market}, {district}" for market, district in district_level)
    lines.extend(["", "## Failed pairs", ""])
    lines.extend(f"- {market}, {district}" for market, district in failed)
    if not failed:
        lines.append("- None")
    REPORT_PATH.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    pairs = bundled_pairs()
    overrides = load_overrides()
    write_outputs(pairs, overrides)


if __name__ == "__main__":
    main()
