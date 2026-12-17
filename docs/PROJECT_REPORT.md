# Crop Compass — Project Report

## Overview

Crop Compass is a small Android app for farmers to compare listed crop prices across mandis and report dates, and save basic profile details. A welcome screen leads to four simple tabs.

## Problem statement

Farmers need a quick way to check market quotations and compare reported prices over time before choosing when to sell. Crop Compass bundles a dated, offline AGMARKNET-derived snapshot and refreshes reports when connected, keeping Room data available when offline.

## Screens and flow

1. **Welcome:** app title, one-sentence purpose and Explore markets button.
2. **Today:** a short list of latest available prices with market and reporting date.
3. **Find mandi:** crop search followed by prices ranked from highest to lowest.
4. **Compare dates:** compares two available report dates for a selected crop and mandi, or across Karnataka. The screen presents min/modal/max prices, modal-price history, and statewide gainers/losers. Farmers can use the reported history to judge recent direction when deciding when to sell; it does not forecast future prices.
5. **Profile:** name, district and preferred crop saved on the device.

The button starts the main screen with an explicit Intent. Bottom navigation switches fragments hosted by one main Activity.

## Architecture and data

The UI is Kotlin with Android XML resources and ViewBinding. `MainActivity` hosts the tab fragments and coordinates simple screen actions. Two Room entities store Karnataka market names and dated price records, including variety and source row identity. On first launch, the app streams the bundled compressed state dataset into Room in batches. Retrofit fetches paginated Karnataka reports and Room upserts them on market, commodity, variety, and report date. Refresh checks run on app open after 12 hours, by swipe, and through daily WorkManager work. SharedPreferences stores profile fields locally. The selected state comes from `data/state_config.json`, defaulting to Karnataka.

```mermaid
flowchart LR
 Welcome[Welcome XML] -->|Explicit Intent| Main[Main Activity]
 Main --> Today[Today tab]
 Main --> Find[Find mandi tab]
 Main --> Compare[Compare Dates]
 Main --> Profile[Profile tab]
 Today --> Room[(Room snapshot prices)]
 Find --> Room
 Compare --> Room
 Profile --> Preferences[(SharedPreferences)]
```

## MAD concepts

See [CONCEPT_COVERAGE.md](CONCEPT_COVERAGE.md) for the small set of useful concepts in this product and short demo instructions.

## Testing and presentation

Build with `./gradlew assembleDebug` or open in Android Studio with JDK 21 and Android SDK 35+. `testDebugUnitTest` covers price deltas, nearest-earlier dates, comparable-date selection, and market ranking. `connectedDebugAndroidTest` covers the four-tab flow, comparison entry points, onboarding, and Karnataka data retention. Emulator screenshots are saved in `screenshots/`. Network loss was not separately forced during verification; the fallback retains previously cached Room rows.

## Limitations

The Karnataka snapshot combines the India Data Portal APMC Arrivals And Prices (New Source) extract with the official data.gov.in Variety-wise Daily Market Prices historical resource. This build contains 289,649 de-duplicated rows for 154 commodities, spanning 27 October 2025 through 14 December 2026. The historical source adds actual older min/modal/max reports for the comparison screen; it does not add estimated prices. When online, the app refreshes from the Karnataka current-price API and keeps Room data for offline use. Compare Dates calculates only from stored reports, leaves missing periods visibly unconnected, and labels values as reported modal prices. The six-month and one-year quick selections help farmers compare reported prices before choosing when to sell; they are not forecasts. Source coverage depends on mandi reporting, so a matching historical variety may not exist for every market/date pair. Profile values remain local. There is no account or cloud sync. See [DATASETS.md](DATASETS.md).

## Karnataka dataset build

The former all-India app snapshot was moved intact from app assets into `data/raw/market_snapshot_all_india.json`. The project fetches the current CKAN extract and a 400-day window from the historical data.gov.in resource, filters both to the configured state, then emits a compressed JSONL bundle under `app/src/main/assets/data/`. Run `python tools/build_state_dataset.py` to fetch and regenerate it; the data.gov.in key is read from `local.properties` or `DATA_GOV_API_KEY`. `data/crop_selection.txt` is generated from the combined Karnataka commodities. A bundled dataset update adds/upserts rows into Room without clearing previously refreshed prices or profile settings.
