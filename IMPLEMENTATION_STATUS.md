# Crop Compass status

## Built

- A welcome page with the Crop Compass title and one **Explore markets** button.
- The button opens the main screen through an explicit Android Intent.
- Four bottom tabs: Today, Find mandi, Compare dates, and Profile.
- An offline Karnataka-only AGMARKNET-derived dataset with 154 searchable commodities and 289,649 de-duplicated mandi price records dated 2025-10-27 through 2026-12-14.
- Find mandi searches the full bundled crop list and ranks available markets by modal price; Stage 2 pre-fills the saved crop and calls out the saved mandi when it has a report.
- Each price record includes its market, district, state, reporting date, and min/modal/max prices.
- Compare dates replaces the Season screen. It compares two report dates, plots min/modal/max and modal history, and ranks statewide gainers/losers. Profile uses Room-backed district, dependent mandi, and crop dropdowns; guest preferences save locally and signed-in profiles sync to the account API.
- The dataset loads into Room on first launch. No CSV import or internet connection is needed to run the demo.

## Data boundary

Prices use a live Karnataka data.gov.in refresh when online and retain the bundled/previously fetched Room data for offline use. The bundle combines the current AGMARKNET extract with 277,898 rows from the historical Variety-wise Daily Market Prices resource, yielding 289,649 de-duplicated rows through 2026-12-14. Mandi reporting may be incomplete; see [DATASETS.md](docs/DATASETS.md) for source, license, build steps, coverage, and limits.

## Removed from the product

CSV import and mapping, reports, notifications, map, camera/gallery, analytics charts, language/theme controls, and the former five-tab navigation.

## Build

`./gradlew assembleDebug` creates the APK at `app/build/outputs/apk/debug/app-debug.apk`; the presentation copy is `CropCompass-debug.apk`.

## Account backend — 2026-12-17

- Added a runnable account API in [backend/server.js](backend/server.js), using Express and SQLite. It supports sign-up, log-in, reading the signed-in profile, and updating profile fields.
- Passwords are salted bcrypt hashes; bearer sessions are signed JWTs. The Android app saves its token with encrypted shared preferences and continues to retain the profile fields locally for offline display.
- Replaced the device-only Profile form with sign-up/log-in controls, using the existing theme and input/button styles. Signed-in users can sync profile fields or log out; Stage 2 adds mandi to the synced profile.
- The Android emulator defaults to `http://10.0.2.2:8000/`. Start the backend with `cd backend && npm install && npm start`. A hosted endpoint is configured with `CROP_COMPASS_BACKEND_URL` in the root `local.properties`.
- The local backend is running on port 8000 in this development environment, and `./gradlew :app:assembleDebug` succeeds with JDK 21. Account flows have not been exercised in the emulator.
- This is a local development backend, not a publicly deployed production service. Public use requires an HTTPS host, a stable secret, persistent managed storage, and production protections such as rate limiting and backups.

## App boundaries

Mandi results show reported prices for each mandi and variety matching the crop. They are not nearest-market recommendations. Accounts sync profile fields; market history and app browsing activity are not uploaded.

## Live Karnataka price API — checked 2026-12-14

- API: data.gov.in resource title **Current Daily Price of Various Commodities from Various Markets (Mandi)**. The request used `format=json`, `filters[state]=Karnataka`, `limit=500`, and `offset=0`.
- The response envelope includes `created`, `updated`, `created_date`, `updated_date`, `status`, `total`, `count`, `limit`, `offset`, and `records`. Each record contains `state`, `district`, `market`, `commodity`, `variety`, `grade`, `arrival_date`, `min_price`, `max_price`, and `modal_price`. The first six are text values, `arrival_date` is the date string, and the three prices are JSON numbers.
- The accepted 500-row page request returned `total=451`, `count=451`, `limit="500"`, and `offset="0"`; all 451 Karnataka records were returned in this single page. This establishes a working page size of 500 for this resource; it does not establish a larger server maximum.
- Pagination was checked with `limit=1, offset=1`; the response echoed `limit="1"`, `offset="1"` and returned the next record. Clients can advance `offset` by the returned record count until the reported `total` is reached.
- The request returned prices as numeric JSON values and `arrival_date` in `dd/MM/yyyy` form (sample: `14/12/2026`). Price unit is treated as Rs./Quintal based on this resource's mandi price values; arrivals are not provided by these API rows.
- All 451 records had `arrival_date=14/12/2026`, so the newest and oldest report dates in this response are both **2026-12-14**. The API metadata `updated_date` was `2026-12-14T17:00:54Z`. These are the dates observed in this specific check, not a guarantee of daily publishing cadence.
- State, district, market, and commodity filters were exercised using `filters[state]`, `filters[district]`, `filters[market]`, and `filters[commodity]`; the market filter was also checked with a no-match value. The app currently applies the Karnataka state filter only. See [column_mapping.json](column_mapping.json) for the verified field mapping and import key.
- Live refresh is implemented with Retrofit and paginated state-filtered requests, Room upsert on market + commodity + variety + date, a 12-hour app-open check, swipe refresh on Prices, and unique daily WorkManager work. The app shows report dates, stale labels, prior-report changes, and last-refresh time. A failed request keeps the bundled or previously refreshed Room data.
- The approved minimal UI adds a Prices list from Today and Settings > Data & refresh from Profile. Existing tab structure and theme are retained.
- JDK 21 is required for this project's Gradle/Kotlin toolchain. `./gradlew assembleDebug` and `./gradlew testDebugUnitTest connectedDebugAndroidTest` both pass on the connected Medium Phone API 37 emulator.

## Suggested UI changes

- Compare dates is the approved replacement for Season. Minimal entry points are present on Home, Prices, and Commodity Detail. The screen uses the existing theme and four-tab navigation; the former arrivals summary is removed.
- Compare dates includes commodity/mandi selection, a saved mandi default (or All Karnataka mandis), data-backed MaterialDatePicker constraints, nearest-earlier quick-select behavior, price cards, grouped bar and modal history charts, and statewide top-five gainers/losers. Queries run on IO and empty/error/loading states preserve cached Room data.
- Historical quick actions now include six-month and one-year comparisons. Graphs use aligned chart cards, concise month ticks over longer periods, paired-date labels, and visually separated gaps; no missing prices are filled in.
- `column_mapping.json` records the API-to-Room fields. Five comparison logic unit tests and four connected emulator tests pass, and `assembleDebug` succeeds. Visual checks and screenshots were captured from the API 37 emulator at [docs/screenshots/compare-dates.png](docs/screenshots/compare-dates.png), [docs/screenshots/compare-dates-charts.png](docs/screenshots/compare-dates-charts.png), and [docs/screenshots/compare-dates-market-moves.png](docs/screenshots/compare-dates-market-moves.png). The screenshots use Room data after live refresh; the chosen example has no statewide gainers/losers for its matched pair. Network loss was not deliberately simulated in this run.

## Karnataka-only dataset verification

- State selection: `data/state_config.json` (default: Karnataka).
- The former all-India app snapshot was moved intact to `data/raw/market_snapshot_all_india.json`; the app now bundles only `assets/data/market_snapshot.bin`.
- The initial state import contained **31 districts, 160 mandis, 138 commodities, 104,694 price records**, dated **2025-10-27 through 2026-05-31**. The updated bundle also contains historical data from data.gov.in resource `35985678-0d79-46b4-9ed6-6f13308a1d24`: 277,898 Karnataka report rows from **2025-11-10 through 2026-12-14**. After merge and market-label normalization, the offline bundle has **289,649 records, 154 commodities, and 282 market/district labels**, dated **2025-10-27 through 2026-12-14**. Historical source rows have no arrivals field; no arrivals are inferred.
- Dataset version 4 loads the expanded bundled rows additively into Room and preserves existing fetched prices. The compressed asset is about 3.03 MB.
- `connectedDebugAndroidTest`: **3 emulator tests passed**, including database assertions for these counts and Karnataka-only states. `testDebugUnitTest` completed successfully but reports `NO-SOURCE` because this repository has no JVM unit test files.
- The rebuilt presentation APK was checked: its only packaged asset is the compressed Karnataka dataset. The Home screen layout and styles were not changed.
- Watchlist and farmer-report features/tables were not present in the inspected source tree. The reseed clears and writes only the existing `Mandi` and `PriceRecord` tables.

## Blank price lists follow-up

- The Home and Find mandi lists appeared empty because the latest-price queries compared rows against unindexed history columns. Added Room indexes through a version 5→6 migration so lookups over the Karnataka snapshot complete promptly.
- Search refreshes are now cancelled when a newer query arrives, preventing a slower earlier keystroke from replacing the current crop results.
- Verified on Medium Phone API 37: Home displays prices; searching `Rice` displays the Rice result. `connectedDebugAndroidTest` passes all 3 tests, including database query checks and rendered Home/Find mandi row checks.

## Historical comparison refresh — 2026-12-15

- Added 277,898 Karnataka reports from data.gov.in's official Variety-wise Daily Market Prices resource for the 400-day window 2025-11-10 through 2026-12-14. The combined offline bundle now contains 289,649 rows, 154 commodities, and 282 market/district labels, dated 2025-10-27 through 2026-12-14. The compressed asset is 3.03 MB.
- Historical rows are actual government-reported min/modal/max prices; the source does not include arrival quantity. Duplicate report keys are collapsed, and clear market-name variants are aligned to recent report names. Room loads the expanded bundle additively so existing cached prices are retained.
- Added six-month and one-year quick comparisons. Updated chart cards, grouping, date/price labels, and long-period month ticks; missing dates remain unconnected. Refreshed [docs/screenshots/compare-dates-charts.png](docs/screenshots/compare-dates-charts.png).
- Manually installed and opened on the Medium Phone API 37 emulator. The one-year quick selection loaded 15 Dec 2025 and 14 Dec 2026 reported prices for Alasande Gram and rendered both charts. `assembleDebug` passed. Automated tests were not rerun for this update.

## Stage 0 — compare same varieties — 2026-12-17

- Changed compare-date selection to use only varieties that have a report for the same mandi and price unit on both chosen dates. When multiple varieties qualify, the default is the variety with the most stored records; the existing Variety selector is shown for statewide comparisons too.
- Statewide result selection is filtered to that one variety, repeated rows are averaged per mandi + variety + price unit before statewide ranking, and both paired cards identify the mandi and variety. Added unit coverage for cross-date variety mismatches, default variety selection, per-market aggregation, and ranking.
- **Verified:** `:app:assembleDebug` passed under JDK 21. `:app:testDebugUnitTest` passed (7 tests). The picker-aware connected emulator tests now pass, including a rendered comparison after Search. A fresh screenshot is saved as [compare-dates-stage1.png](docs/screenshots/compare-dates-stage1.png).
- **Limitation:** the grade requirement is not fully representable: `PriceRecord` has no grade field, so this fix matches mandi + commodity + variety + price unit only. This is recorded as a current data-model limitation, not a verified grade match.
- README, project report, viva Q&A, and demo script now describe same-variety comparison and this grade limitation. No other stage has started.

## Stage 1 — history backfill

- Audited Room only after the complete bundled seed finished. Room contains **289,649 rows** dated **2025-10-27 through 2026-12-14**, across **414 consecutive statewide report dates**. There are **no missing calendar dates** in that statewide range and **0 of 282 Room mandi entries** have no price rows. This matches the README's bundle count and date range; no data file was needed and no rows were imported or fabricated.
- Data files checked: `app/src/main/assets/data/market_snapshot.bin` (the Karnataka-only bundled output); `data/raw/agmarknet_state.jsonl` (104,694 Karnataka source rows, 2025-10-27–2026-05-31); and `data/raw/agmarknet_historical_state.jsonl` (277,898 Karnataka historical source rows, 2025-11-10–2026-12-14). The merged bundle and Room seed contain 289,649 de-duplicated Karnataka records across those ranges.
- The Room audit confirmed same-mandi/same-variety paired data for each comparison chip: 7 days (`Alasande Gram`, 2026-12-10 to 2026-12-14), 30 days (`Alasande Gram`, 2026-11-17 to 2026-12-14), 6 months (`Alasande Gram`, 2026-06-18 to 2026-12-14), and 1 year (`Apple`, 2025-12-17 to 2026-12-14). These are examples whose actual Room rows overlap; availability still varies by crop and mandi.
- Added the requested compact stored-history line to Settings > Data & refresh, populated from Room's row count and MIN/MAX report dates. The existing live refresh status/action remain in place.
- The connected test suite now has 5 passing emulator tests. The picker-dependent tests dismiss the modal if it is present, submit Search, and assert rendered paired results. The audit test checks the Room dates/count, mandis, all four chip windows, and Settings summary. Fresh emulator screenshot: [compare-dates-stage1.png](docs/screenshots/compare-dates-stage1.png).
- README, project report, viva Q&A, and demo script now report the Room-verified coverage. No additional historical import was made because the data already spans the requested period without statewide date gaps.

## Stage 2 — profile personalisation — 2026-12-17

- Replaced free-text district input with a Room-backed district dropdown. The dependent mandi dropdown only lists markets with price records in that district and labels each with its latest stored report date. Preferred crop choices come from `PriceRecord`; name remains optional.
- Added local guest save and retained local preferences while signed in. Account request/response and backend profile storage now include mandi; the backend adds the SQLite column during startup for existing installations without changing login endpoints or tokens.
- Today now opens with `Your mandi: <name>, <district>`, shows that mandi's newest crop records with preferred crop first, and includes a **Choose your mandi** link when none is saved. Without a saved mandi, it selects the eight most recently reporting mandis across districts. Find mandi pre-fills preferred crop and calls out the saved mandi when it has matching data; Compare dates already reads the saved crop and mandi.
- Added a Room index and migration 7→8 to support per-mandi report queries without scanning unrelated records. This leaves existing price/profile data and live refresh behavior intact.
- **Verified:** `assembleDebug`, `testDebugUnitTest`, and all 6 `connectedDebugAndroidTest` emulator tests pass. The connected profile test checks dropdown availability, local saving, Today personalization, the selected Today navigation item, and the preferred crop search default. Fresh screenshots: [profile-stage2-final.png](docs/screenshots/profile-stage2-final.png) and [today-stage2-final.png](docs/screenshots/today-stage2-final.png).
- **Not verified:** signed-in profile sync was not exercised end-to-end on the emulator; only the client/server schema and request fields were updated. Network/offline account behavior was not simulated. Live data refresh remains in the app and the audit test tolerates genuinely appended live rows.
- README, project report, viva Q&A, and demo script now describe Stage 2's actual behavior. Stage 3 has not started.

## Today freshness fixes before Stage 3 — 2026-12-17

- For a saved mandi, Today now displays that market's own latest stored report date in the banner, pins the preferred crop first when it has a report, and sorts the remaining cards by report date descending.
- Reports more than 7 days old show **STALE** and a readable age (days, months, or years). Other reports more than 30 days old are grouped under **Older reports** at the bottom. The preferred-crop card stays pinned first to honor the crop preference, and is still marked stale when old.
- Added one editable crop exclusion set shared by Today, Prices, Find mandi, Profile, and Compare dates. It removes the named livestock/non-crop entries found in the bundle, including Bull, Bullar, Calf, Cow, Goat, He/She Buffalo, Ox, Ram, He/She Goat, Sheep, and the requested Hen, Pig, and Fish examples.
- **Verified:** `assembleDebug` and `testDebugUnitTest` pass (9 JVM tests); all 6 connected emulator tests pass. Added coverage for livestock filtering and report-age calculation. Fresh Today screenshot: [today-prestage3-final.png](docs/screenshots/today-prestage3-final.png).
- Stage 3 has not started.
