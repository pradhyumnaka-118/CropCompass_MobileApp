# Crop Compass — Project Report

## Overview

Crop Compass is a small Android app for farmers to check reported crop prices, compare prices across mandis and report dates, and personalise the views with a preferred mandi and crop. It is being developed toward a farmer decision tool; this stage implements profile-based personalisation, while transport-adjusted recommendations and sell/hold signals are later stages.

## Problem statement

Farmers need a quick way to check market quotations and compare reported prices over time before choosing when to sell. Crop Compass bundles a dated, offline AGMARKNET-derived snapshot and refreshes reports when connected, keeping Room data available when offline.

## Planned decision logic (not implemented in Stage 2)

The product goal is “where and when should this farmer sell?” The planned mandi comparison computes `net = modal price × quantity − estimated road distance × assumed transport rate × quantity`; the reported modal price is the source value, while road distance and transport rate are estimates/assumptions. It should be read as an estimate of relative proceeds, not an offer or guaranteed income. The planned sell/hold signal compares today's modal price with the same mandi/crop/variety 30-day average: more than 5% above, within ±5%, or more than 5% below. A simple 7-day estimate will be accompanied by its backtest MAE and labelled “Estimate, not advice”; with fewer than 14 history days, no numeric signal/estimate will be shown. Sparse reports, variety/grade/quality differences, market conditions, storage and transport variability limit both ideas. Neither feature is present in Stage 2.

## Screens and flow

1. **Welcome:** app title, one-sentence purpose and Explore markets button.
2. **Today:** latest reports from the saved mandi, with its own latest report date in the banner and preferred crop pinned first. Reports older than 7 days are marked with their age; other reports older than 30 days appear under **Older reports**. With no saved mandi, the screen offers a **Choose your mandi** link and shows data from the most recently reporting mandis across districts.
3. **Find mandi:** crop search (prefilled from the preferred crop) followed by prices ranked from highest to lowest; the farmer's mandi is also identified when it reported that crop.
4. **Compare dates:** compares two available report dates for a selected crop and mandi, or across Karnataka. It matches the same market, variety, and price unit on both dates. Statewide comparisons choose one variety, aggregate multiple rows by mandi and variety first, and label the selected variety on the result. The screen presents min/modal/max prices, modal-price history, and statewide gainers/losers. These reported prices help compare observed changes; this stage does not forecast future prices.
5. **Profile:** optional name plus district, dependent mandi and preferred crop dropdowns populated from Room. Mandi options are restricted to those with price records in the chosen district and show their latest stored report date. Guest preferences stay local; signed-in preferences sync with the account API and retain a local offline copy.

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
Profile --> Room[(Districts, mandis, crops)]
Profile --> Preferences[(Local preferences)]
Profile -. signed in .-> Account[Account API]
```

## MAD concepts

See [CONCEPT_COVERAGE.md](CONCEPT_COVERAGE.md) for the small set of useful concepts in this product and short demo instructions.

## Testing and presentation

Build with `./gradlew assembleDebug` or open in Android Studio with JDK 21 and Android SDK 35+. `testDebugUnitTest` covers price deltas, nearest-earlier dates, comparable-date selection, and market ranking. `connectedDebugAndroidTest` covers the four-tab flow, comparison entry points, onboarding, Room history, and guest profile selection affecting Today and crop-search defaults. The history audit checks that at least the bundled 289,649 Room rows remain and that the original bundled date range has no missing statewide dates; live refresh can add newer rows. The Stage 2 emulator screenshots are saved as [profile-stage2-final.png](screenshots/profile-stage2-final.png) and [today-stage2-final.png](screenshots/today-stage2-final.png). Backend API profile sync was not exercised through the emulator in this stage.

## Limitations

The comparison Room schema currently stores variety and price unit but not grade. Comparisons therefore cannot enforce grade equality when source rows contain separate grades; statewide duplicate rows are averaged per mandi, variety, and unit before ranking.

The Karnataka snapshot combines the India Data Portal APMC Arrivals And Prices (New Source) extract with the official data.gov.in Variety-wise Daily Market Prices historical resource. This build contains 289,649 de-duplicated rows for 154 commodities, spanning 27 October 2025 through 14 December 2026. The historical source adds actual older min/modal/max reports for the comparison screen; it does not add estimated prices. When online, the app refreshes from the Karnataka current-price API and keeps Room data for offline use. Compare Dates calculates only from stored reports, leaves missing periods visibly unconnected, and labels values as reported modal prices. The six-month and one-year quick selections help farmers compare reported prices before choosing when to sell; they are not forecasts. Statewide coverage has a report on every calendar date in the verified range, and all 282 Room mandi entries have at least one price row, but source coverage for an individual crop and mandi remains sparse. The Settings > Data & refresh screen shows the Room row count and current date range. Profile values are kept locally for offline use and sync to the account backend while signed in. See [DATASETS.md](DATASETS.md).

## Karnataka dataset build

The former all-India app snapshot was moved intact from app assets into `data/raw/market_snapshot_all_india.json`. The project fetches the current CKAN extract and a 400-day window from the historical data.gov.in resource, filters both to the configured state, then emits a compressed JSONL bundle under `app/src/main/assets/data/`. Run `python tools/build_state_dataset.py` to fetch and regenerate it; the data.gov.in key is read from `local.properties` or `DATA_GOV_API_KEY`. `data/crop_selection.txt` is generated from the combined Karnataka commodities. A bundled dataset update adds/upserts rows into Room without clearing previously refreshed prices or profile settings.
