# Crop Compass

## Demo and live builds

The checked-in [demo APK](CropCompass-debug.apk) includes offline history and location data but no data.gov.in API key. For live refresh, set `DATA_GOV_API_KEY` and `DATA_GOV_RESOURCE_ID=9ef84268-d588-465a-a308-a864a43d0070` in the ignored root `local.properties`, then run `./gradlew assembleDebug`. The [USB helper](scripts/connect-phone.sh) prefers the local debug output if present, otherwise it installs the demo. Never commit a locally keyed build.

[Light screenshots](output/pdf/Crop_Compass_Light_Screenshots_v2.pdf) · [Presentation guide](output/pdf/Crop_Compass_Presentation_Guide_v2.pdf) · [Implementation notes](IMPLEMENTATION_STATUS.md)

Startup shows preparation progress while offline history loads, with retry on failure. Tab work cancels when its view closes; background refresh keeps the visible screen stable. Crop search waits 250 ms after typing and long other-market lists use **Show more** batches of 20.

Compare filters are stored separately from the profile mandi. Invalid saved market selections from earlier versions are repaired on launch, restoring the Today overview.

Latest-price lookups use grouped report dates; the Prices list also renders 20 cards at a time to keep the initial view small.

Best mandi ranks only exact variety/grade reports from the last seven days. When none exist, it explains the latest available date and displays 8–30-day reports as stale without ranking. Choose a mandi in Profile for a reliable presentation origin; device locations outside the supported Karnataka bounds are rejected. Net means reported sale proceeds minus assumed transport cost, not farming profit.

Crop Compass is an Android app for checking reported mandi prices, comparing prices over time, and personalising crop and market views for a farmer.

## App flow

1. A welcome page introduces Crop Compass.
2. **Explore markets** opens the main app through an explicit Android Intent.
3. Four tabs cover the main tasks:
   - **Today:** dated reports from the saved mandi, with the preferred crop first and that mandi's own latest report date. Reports older than 7 days are marked stale with their age; reports older than 30 days are grouped under **Older reports**. If no mandi is saved, the app prompts the farmer to choose one and shows prices from the most recently reporting mandis.
   - **Find mandi:** search commodities in the Karnataka dataset. The saved preferred crop is prefilled, its saved mandi is called out when it has a report, and **Best mandi for me** compares estimated net income after transport.
   - **Compare dates:** compare reported prices for two dates at a mandi or across Karnataka.
   - **Profile:** choose a data-backed district, a mandi in that district with its latest report date, and a preferred crop from Room. Preferences save locally in guest mode; signed-in preferences also sync to the account service. Name is optional.

Today and Prices provide a **Compare dates** entry point; commodity details open a prefilled comparison. Profile opens **Settings > Data & refresh**.

Compare dates uses only reports stored in Room. It shows modal price as the headline, min/max as secondary values, modal-price history without filling missing dates, and (for All Karnataka mandis) the largest percentage gainers and losers. Comparisons match the same mandi, variety, grade, and price unit on both dates. Statewide comparisons first aggregate rows by mandi, variety, and grade, and identify the selected variety/grade. Unusually low min or high max values are flagged. Quick comparisons fall back to the nearest earlier available report when an exact date is missing. Values are reported prices, not live quotes.

## Decision tool

The sell/hold signal and estimate use only the same mandi, commodity, variety, grade, and unit as the current report. They require 14 distinct report dates overall and at least 5 matching reports in the last 30 days. A move greater than 25% from the 30-day average is labelled “Unusual move, check grade or source”. The 7-day estimate and backtest MAE appear only with at least 5 eligible backtest points; the estimate is a moving average and is labelled “Estimate, not advice”.

On **Best mandi for me**, estimated net income is `modal price × quantity − estimated road distance × assumed transport rate × quantity`. A Variety / Grade selector defaults to the exact pair reported by the most mandis for that crop; only exact-pair reports are ranked, and same-variety alternate grades are listed separately. It uses Rs./Quintal modal reports from the last 7 days and Haversine distance × 1.3. Reports 8–30 days old are marked stale; older reports are excluded. Net totals state the selected quintal quantity, and a note gives the transport-rate crossover for the top two markets. The rate defaults to Rs 0.25 per quintal per km and is labelled an assumption. Of 282 bundled market/district entries, 13 use mapped market features, 268 use approximate towns or localities, and one retains a district fallback. These are not verified gate coordinates. Distances are estimates, not routes. These estimates are comparisons, not guaranteed payouts. The signal appears on commodity detail and as a short phrase on Today cards.

## Account backend

The account API is in [backend/](backend/). It stores email, password hashes (bcrypt), and name, district, mandi, and preferred crop in SQLite; passwords are never stored in plain text. Access tokens are signed JWTs, and the Android app stores its session token using Android encrypted preferences. Profile fields also stay in local preferences for offline and guest use.

To run the local development API, install Node.js 20 or newer, then run:

```sh
cd backend
npm install
npm start
```

The Android emulator reaches the host API at `http://10.0.2.2:8000/` by default. Set `CROP_COMPASS_BACKEND_URL=https://your-api-host/` in the root `local.properties` to connect to a hosted API. The local SQLite database and signing key are generated in `backend/` and ignored by version control. The API is a development backend: before public deployment, use a host with HTTPS, set a stable random `JWT_SECRET`, and configure persistent database storage and operational protections such as rate limiting and backups.

## Market data

The app bundles Karnataka-only AGMARKNET prices from the India Data Portal current extract and data.gov.in's historical **Variety-wise Daily Market Prices Data of Commodity** resource. The grade-aware bundle contains 289,730 de-duplicated mandi price records for 154 commodities, dated 27 October 2025 through 14 December 2026. The Grade field is preserved where the source supplies it and participates in comparison matching. It refreshes from the current data.gov.in mandi price API when online; bundled and previously fetched Room records remain available offline. Some reports have unusual ranges; result cards flag min below half the modal or max above 1.5 times the modal. Mandi coordinates are Nominatim results or district-centre fallbacks; see [geocode_report.md](tools/geocode_report.md) for coverage and failures. Source coverage varies by crop and mandi.

See [the dataset notes](docs/DATASETS.md) for the sources, license, build command, coverage limits, and searchable names in [data/crop_selection.txt](data/crop_selection.txt). The single state setting is [data/state_config.json](data/state_config.json); the previous nationwide app snapshot is retained in `data/raw/` and excluded from app assets.

## Build and run

Open the project in Android Studio with JDK 21 and Android SDK 35 or newer, sync Gradle, and run the `app` configuration on an emulator/device. From a terminal configured with `JAVA_HOME` and `ANDROID_HOME`:

```sh
./gradlew assembleDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk`. A copy is included at `CropCompass-debug.apk`.

## Project structure

- `app/src/main/java/com/cropcompass/app/ui/`: welcome flow, tabs, and crop search.
- `app/src/main/java/com/cropcompass/app/data/db/`: Room schema and queries.
- `app/src/main/java/com/cropcompass/app/data/AccountApi.kt`: Android account API client and encrypted session storage.
- `backend/server.js`: account API routes and local SQLite storage.
- `app/src/main/assets/data/market_snapshot.bin`: gzip-compressed Karnataka-only JSONL dataset bundled in the app.
- `data/crop_selection.txt`: crop names included in the snapshot.
- `data/state_config.json`: state filter used by the dataset build step.
- `tools/build_state_dataset.py`: downloads, filters, and builds the state snapshot.
- `docs/DATASETS.md`: data source and selection notes.
- `docs/SESSION_LOG.md`: implementation and handoff notes.
- `docs/screenshots/`: screen captures.
