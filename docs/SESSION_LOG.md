# Crop Compass implementation session log

## Karnataka-only dataset update (14 December 2026)

- Moved the previous nationwide curated app asset unchanged to `data/raw/market_snapshot_all_india.json`; it was a 622-row subset, not the full source extract.
- Added a reproducible CKAN state-filtered downloader/build script. The only state selection is `data/state_config.json`, defaulting to Karnataka.
- Retrieved all 104,694 Karnataka rows from the public India Data Portal CKAN datastore. The generated offline asset contains 138 commodities, 160 mandis, 31 districts, and dates from 27 October 2025 to 31 May 2026.
- Preserved all report varieties, source IDs, and source price units. The nine repeated logical keys with different prices are separate source reports and are retained.
- Room now migrates to store variety, source identity, and price unit; a versioned seed replaces only mandi and price tables. Existing watchlist or farmer report data is not deleted by this seed logic.
- Updated the on-device search to include all current source commodities and all latest mandi/variety rows. Existing layout and styles are unchanged.
- Verification: `testDebugUnitTest` completed with `NO-SOURCE` (no local JVM test files exist). All 3 emulator instrumentation tests pass, including a Room count/state check. The app APK contains only the compressed Karnataka asset and the presentation copy was refreshed.

## Data expansion

- Replaced the six hand-written Tomato, Onion, and Potato demo records with an offline dataset snapshot from the India Data Portal Agriculture Marketing collection: **APMC Arrivals And Prices (New Source)**, sourced from AGMARKNET / the Ministry of Agriculture and Farmers Welfare, Government of India.
- The source extract contains 3,861,467 market records covering 27 October 2025–31 May 2026. The bundled subset contains **157 crop labels and 622 mandi price rows**.
- For each crop, the snapshot uses that crop's latest available reporting date, keeps the highest-modal-price variety per mandi, and includes up to five mandis with the highest modal prices across India.
- Prices are INR per quintal; arrivals are metric tonnes. Each result displays its market, district, state, and source date.
- Added attribution and license notes: Open Data Commons Attribution License. See [DATASETS.md](DATASETS.md) and the searchable names in [data/crop_selection.txt](../data/crop_selection.txt).

## Where the implementation lives

- Welcome screen and explicit Intent: `app/src/main/java/com/cropcompass/app/ui/OnboardingActivity.kt` and `app/src/main/res/layout/activity_intro.xml`.
- Four tabs, offline snapshot loading, crop search, market ranking, arrivals view, and local profile: `app/src/main/java/com/cropcompass/app/ui/MainActivity.kt`.
- Bundled extract: `app/src/main/assets/market_snapshot.json`.
- Room data model and DAO: `app/src/main/java/com/cropcompass/app/data/db/Entities.kt` and `CropDatabase.kt`.
- Dataset source and scope: `docs/DATASETS.md`.

## Product behavior and limits

- The dataset is packaged inside the app. First launch loads it into Room; searching does not need internet or a user-managed import.
- The app presents the extract as historical snapshot data, not live quotes. Crop reporting dates vary, and the latest source date in this extract is 31 May 2026.
- Find mandi shows up to five of the highest listed modal prices nationwide for a crop. It does not yet sort by distance or the user's district.
- Season summarizes arrivals from those included market listings and is not a seasonal forecast or complete all-market arrival ranking.
- CSV import, mapping, and other previously removed complex flows remain out of the product.

## Build handoff

Run `./gradlew assembleDebug` in Android Studio or from the project terminal. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`; the handoff copy is `CropCompass-debug.apk`.

## Final verification

- `./gradlew assembleDebug` succeeded after the data and search changes.
- Installed the final APK on the Android emulator and launched the welcome screen.
- Manually searched `Ragi(Finger Millet)` in Find mandi; the app showed Chintamani APMC at ₹3,200/quintal and Ranebennur APMC at ₹3,150/quintal, both dated 31 May 2026.
- Current screen captures are in `docs/screenshots/`.
- Automated tests were not run.

## Current Karnataka-only verification (14 December 2026)

This section supersedes the earlier snapshot counts and test note above. The app asset and `CropCompass-debug.apk` now contain only the Karnataka state dataset. The connected Android test suite passed all 3 tests on the API 37 emulator, including assertions for 31 districts, 160 mandis, 138 commodities, 104,694 rows, and Karnataka-only state values. The JVM unit test task completes as `NO-SOURCE` because there are no JVM unit test files in the repository.
