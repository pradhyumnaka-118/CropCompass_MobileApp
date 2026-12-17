#!/usr/bin/env python3
"""Fetch and build the state-scoped offline AGMARKNET snapshot."""

import json
import subprocess
import sys
import time
import gzip
import os
import re
from collections import Counter, defaultdict
from datetime import date, datetime, timedelta
from pathlib import Path
from urllib.parse import urlencode


ROOT = Path(__file__).resolve().parents[1]
STATE_CONFIG = ROOT / "data/state_config.json"
STATE_DATA = ROOT / "data/raw/agmarknet_state.jsonl"
HISTORICAL_DATA = ROOT / "data/raw/agmarknet_historical_state.jsonl"
ASSET = ROOT / "app/src/main/assets/data/market_snapshot.bin"
CROP_LIST = ROOT / "data/crop_selection.txt"
RESOURCE_ID = "078fd1ea-dab6-4aca-aed9-3a4b8b2c761d"
API = "https://ckandev.indiadataportal.com/api/3/action/datastore_search"
PAGE_SIZE = 5000
HISTORICAL_PAGE_SIZE = 2500
HISTORICAL_RESOURCE_ID = "35985678-0d79-46b4-9ed6-6f13308a1d24"
HISTORICAL_API = f"https://api.data.gov.in/resource/{HISTORICAL_RESOURCE_ID}"


def selected_state() -> str:
    value = json.loads(STATE_CONFIG.read_text(encoding="utf-8"))["state"]
    if not isinstance(value, str) or not value.strip():
        raise ValueError("data/state_config.json must contain a non-empty state")
    return value.strip()


def fetch_state_rows(state: str) -> int:
    """Fetch all rows for the configured state into a local JSONL source file."""
    STATE_DATA.parent.mkdir(parents=True, exist_ok=True)
    offset = 0
    count = 0
    with STATE_DATA.open("w", encoding="utf-8") as output:
        while True:
            query = urlencode({
                "resource_id": RESOURCE_ID,
                "filters": json.dumps({"state_name": state}),
                "limit": PAGE_SIZE,
                "offset": offset,
            })
            request_url = f"{API}?{query}"
            response = subprocess.run(
                ["curl", "--fail", "--silent", "--show-error", "--max-time", "120", request_url],
                check=True, capture_output=True, text=True,
            )
            payload = json.loads(response.stdout)
            if not payload.get("success"):
                raise RuntimeError(f"AGMARKNET source request failed at offset {offset}")
            page = payload["result"]["records"]
            for row in page:
                if row.get("state_name", "").strip().casefold() != state.casefold():
                    raise ValueError("Source returned a row outside the selected state")
                output.write(json.dumps(row, ensure_ascii=False, separators=(",", ":")) + "\n")
            count += len(page)
            print(f"Fetched {count} rows", flush=True)
            if len(page) < PAGE_SIZE:
                break
            offset += len(page)
            time.sleep(0.15)
    return count


def data_gov_api_key() -> str:
    """Read the existing local API key without printing or storing it in the dataset."""
    value = os.environ.get("DATA_GOV_API_KEY", "").strip()
    if value:
        return value
    props = ROOT / "local.properties"
    if props.exists():
        for line in props.read_text(encoding="utf-8").splitlines():
            if line.startswith("DATA_GOV_API_KEY="):
                return line.split("=", 1)[1].strip().strip('"').strip("'")
    raise RuntimeError("Set DATA_GOV_API_KEY or add it to local.properties to fetch historical prices")


def fetch_historical_rows(state: str, resume: bool = False) -> int:
    """Fetch the latest 400 days of exact mandi reports from the official history resource."""
    start_date = date.today() - timedelta(days=400)
    HISTORICAL_DATA.parent.mkdir(parents=True, exist_ok=True)
    api_key = data_gov_api_key()
    count = 0
    if resume and HISTORICAL_DATA.exists():
        with HISTORICAL_DATA.open(encoding="utf-8") as existing:
            count = sum(1 for _ in existing)
    offset = count
    mode = "a" if resume and HISTORICAL_DATA.exists() else "w"
    with HISTORICAL_DATA.open(mode, encoding="utf-8") as output:
        while True:
            query = urlencode({
                "api-key": api_key,
                "format": "json",
                "filters[State]": state,
                "sort[Arrival_Date]": "desc",
                "limit": HISTORICAL_PAGE_SIZE,
                "offset": offset,
            })
            response = subprocess.run(
                ["curl", "--fail", "--silent", "--show-error", "--retry", "3", "--retry-delay", "2", "--retry-all-errors", "--max-time", "300", f"{HISTORICAL_API}?{query}"],
                check=True, capture_output=True, text=True,
            )
            try:
                payload = json.loads(response.stdout)
            except json.JSONDecodeError:
                raise RuntimeError(f"Historical AGMARKNET returned invalid JSON at offset {offset}") from None
            if payload.get("status") != "ok":
                raise RuntimeError(f"Historical AGMARKNET request failed at offset {offset}")
            page = payload.get("records", [])
            if not page:
                break
            oldest = None
            for row in page:
                if row.get("State", "").strip().casefold() != state.casefold():
                    raise ValueError("Historical source returned a row outside the selected state")
                parsed_date = datetime.strptime(row["Arrival_Date"], "%d/%m/%Y").date()
                oldest = parsed_date if oldest is None else min(oldest, parsed_date)
                if parsed_date >= start_date:
                    output.write(json.dumps(row, ensure_ascii=False, separators=(",", ":")) + "\n")
                    count += 1
            print(f"Fetched {count} recent historical rows", flush=True)
            if oldest is not None and oldest < start_date:
                break
            if len(page) < HISTORICAL_PAGE_SIZE:
                break
            offset += len(page)
            time.sleep(0.15)
    return count


def valid_price(value) -> float:
    try:
        parsed = float(value)
        return parsed if parsed > 0 else 0.0
    except (TypeError, ValueError):
        return 0.0


def market_key(name: str) -> str:
    tokens = re.findall(r"[a-z0-9]+", name.casefold())
    return " ".join(sorted(token for token in tokens if token not in {"apmc", "market", "mandi"}))


def build_snapshot(state: str) -> dict:
    # Historical data is added first; the newer source extract wins when the
    # same market, crop, variety, and day occurs in both resources.
    by_key = {}
    sources = []
    if HISTORICAL_DATA.exists():
        sources.append((HISTORICAL_DATA, True))
    if STATE_DATA.exists():
        sources.append((STATE_DATA, False))
    latest_market_names = defaultdict(Counter)
    newest_date = None
    for source_path, historical in sources:
        for line in source_path.read_text(encoding="utf-8").splitlines():
            row = json.loads(line)
            row_state = (row.get("State") if historical else row.get("state_name") or "").strip()
            if row_state.casefold() != state.casefold():
                continue
            raw_date = row.get("Arrival_Date") if historical else row.get("date") or ""
            date_value = datetime.strptime(raw_date, "%d/%m/%Y").strftime("%Y-%m-%d") if historical else raw_date.strip()[:10]
            newest_date = max(newest_date or date_value, date_value)
    if newest_date:
        recent_cutoff = (date.fromisoformat(newest_date) - timedelta(days=30)).isoformat()
        for source_path, historical in sources:
            for line in source_path.read_text(encoding="utf-8").splitlines():
                row = json.loads(line)
                row_state = (row.get("State") if historical else row.get("state_name") or "").strip()
                if row_state.casefold() != state.casefold():
                    continue
                raw_date = row.get("Arrival_Date") if historical else row.get("date") or ""
                date_value = datetime.strptime(raw_date, "%d/%m/%Y").strftime("%Y-%m-%d") if historical else raw_date.strip()[:10]
                if date_value < recent_cutoff:
                    continue
                market_name = (row.get("Market") if historical else row.get("market_center_name") or "").strip()
                latest_market_names[market_key(market_name)][market_name] += 1
    canonical_markets = {
        key: counts.most_common(1)[0][0]
        for key, counts in latest_market_names.items()
        if key
    }
    for source_path, historical in sources:
        for line in source_path.read_text(encoding="utf-8").splitlines():
            row = json.loads(line)
            row_state = (row.get("State") if historical else row.get("state_name") or "").strip()
            if row_state.casefold() != state.casefold():
                continue
            commodity = (row.get("Commodity") if historical else row.get("commodity_name") or "").strip()
            market = (row.get("Market") if historical else row.get("market_center_name") or "").strip()
            market = canonical_markets.get(market_key(market), market)
            district = (row.get("District") if historical else row.get("district_name") or "").strip()
            raw_date = row.get("Arrival_Date") if historical else row.get("date") or ""
            date_value = datetime.strptime(raw_date, "%d/%m/%Y").strftime("%Y-%m-%d") if historical else raw_date.strip()[:10]
            modal = valid_price(row.get("Modal_Price") if historical else row.get("modal_price"))
            if not all((commodity, market, district, date_value)) or not modal:
                continue
            source_id = None if historical else row.get("_id")
            record = {
                "commodity": commodity,
                "variety": (row.get("Variety") if historical else row.get("variety") or "").strip(),
                "grade": (row.get("Grade") if historical else row.get("grade") or "").strip(),
                "date": date_value,
                "market": market,
                "district": district,
                "state": state,
                "min": valid_price(row.get("Min_Price") if historical else row.get("min_price")),
                "modal": modal,
                "max": valid_price(row.get("Max_Price") if historical else row.get("max_price")),
                "arrivals": 0.0 if historical else valid_price(row.get("arrival_quantity")),
                "unit": "Rs./Quintal" if historical else (row.get("price_unit") or "Rs./Quintal").strip(),
            }
            if source_id is not None:
                record["sourceId"] = int(source_id)
            key = (market.casefold(), commodity.casefold(), record["variety"].casefold(), record["grade"].casefold(), date_value)
            by_key[key] = record
    records = list(by_key.values())
    if not records:
        raise ValueError(f"No valid price records found for {state}")
    records.sort(key=lambda item: (
        item["district"].casefold(), item["market"].casefold(),
        item["commodity"].casefold(), item["variety"].casefold(), item["grade"].casefold(), item["date"]
    ))
    metadata = {
        "_metadata": True,
        "dataset": "AGMARKNET historical and current APMC arrivals and prices",
        "source": "AGMARKNET / Ministry of Agriculture and Farmers Welfare via data.gov.in and India Data Portal",
        "resource_id": RESOURCE_ID,
        "historical_resource_id": HISTORICAL_RESOURCE_ID,
        "state": state,
    }
    return metadata, records


def main() -> None:
    state = selected_state()
    try:
        if "--no-download" not in sys.argv:
            if "--historical-only" not in sys.argv:
                count = fetch_state_rows(state)
                print(f"Fetched {count} source rows for {state}")
            history_count = fetch_historical_rows(state, resume="--resume-historical" in sys.argv)
            print(f"Fetched {history_count} historical rows for {state}")
        metadata, records = build_snapshot(state)
    except subprocess.CalledProcessError as error:
        raise SystemExit(f"Could not fetch AGMARKNET source (curl exit {error.returncode}); retry the fetch to continue") from None
    except json.JSONDecodeError as error:
        raise SystemExit(f"Could not parse the AGMARKNET response: {error}") from error
    ASSET.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(ASSET, "wt", encoding="utf-8", newline="\n", compresslevel=9) as output:
        output.write(json.dumps(metadata, ensure_ascii=False, separators=(",", ":")) + "\n")
        for record in records:
            output.write(json.dumps(record, ensure_ascii=False, separators=(",", ":")) + "\n")
    commodities = sorted({record["commodity"] for record in records}, key=str.casefold)
    CROP_LIST.write_text("\n".join(commodities) + "\n", encoding="utf-8")
    dates = [record["date"] for record in records]
    print(f"Wrote {ASSET.relative_to(ROOT)}: {len(records)} records, "
          f"{len(commodities)} commodities, "
          f"{min(dates)} through {max(dates)}")


if __name__ == "__main__":
    main()
