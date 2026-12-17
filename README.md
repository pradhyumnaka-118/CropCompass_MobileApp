# Crop Compass

Crop Compass is an Android app for checking reported mandi prices, comparing prices over time, and personalising crop and market views for a farmer.

## App flow

1. A welcome page introduces Crop Compass.
2. **Explore markets** opens the main app through an explicit Android Intent.
3. Four tabs cover the main tasks:
   - **Today:** dated reports from the saved mandi, with the preferred crop first and that mandi's own latest report date. Reports older than 7 days are marked stale with their age; reports older than 30 days are grouped under **Older reports**. If no mandi is saved, the app prompts the farmer to choose one and shows prices from the most recently reporting mandis.
   - **Find mandi:** search commodities in the Karnataka dataset. The saved preferred crop is prefilled, and its saved mandi is called out in the results when it has a report.
   - **Compare dates:** compare reported prices for two dates at a mandi or across Karnataka.
   - **Profile:** choose a data-backed district, a mandi in that district with its latest report date, and a preferred crop from Room. Preferences save locally in guest mode; signed-in preferences also sync to the account service. Name is optional.

Today and Prices provide a **Compare dates** entry point; commodity details open a prefilled comparison. Profile opens **Settings > Data & refresh**.

Compare dates uses only reports stored in Room. It shows min/modal/max prices for both dates, modal-price history without filling missing dates, and (for All Karnataka mandis) the largest percentage gainers and losers. Comparisons match the same mandi, variety, and price unit on both dates. Statewide comparisons first aggregate rows by mandi and variety, and display the variety used. Quick comparisons fall back to the nearest earlier available report when an exact date is missing. Values are reported prices, not live quotes.

## Decision-tool roadmap

Crop Compass is being extended toward “where and when should I sell?” The transport-adjusted net-income comparison is planned as `modal price × quantity − estimated road distance × assumed transport rate × quantity`. Modal prices are reported values; road distance and transport rate are estimates/assumptions, so this will be a comparison aid, not a guaranteed payout. The planned sell/hold card will compare a mandi/crop's same-variety modal price with its 30-day average using ±5% bands. A separate 7-day estimate will use recent history and show its mean absolute error; it will be labelled “Estimate, not advice” and withheld until there are at least 14 history days. These features are not implemented in the current Stage 2 build.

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

The app bundles Karnataka-only AGMARKNET prices from the India Data Portal current extract and data.gov.in's historical **Variety-wise Daily Market Prices Data of Commodity** resource. The bundle contains 289,649 de-duplicated mandi price records for 154 commodities, dated 27 October 2025 through 14 December 2026. A Room audit after seeding verified 289,649 rows across 414 consecutive statewide report dates and 282 mandis, with no statewide missing report dates and no mandi entries without price rows. The 7-day, 30-day, 6-month, and 1-year chips each resolve to actual paired same-mandi, same-variety reports (the 1-year example is Apple; shorter examples are Alasande Gram). It refreshes from the current data.gov.in mandi price API when online; the bundled and previously fetched Room records remain available offline. The sources may omit mandis or crops that were not reported on a particular date.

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
