# Crop Compass — Project Report

Startup reliability: a visible preparation state precedes the bundled Room seed, which writes prices transactionally. Fragment-view coroutine lifecycles prevent old screens from continuing UI work after navigation. Debounced crop search and batches of 20 other-market cards reduce unnecessary rendering; background refresh preserves the active page. Loading failures offer retry while retaining cached data.

Latest-price queries group report dates once per market/crop/variety before joining price rows, avoiding a repeated history scan for each row. The Prices list also renders in batches of 20. Comparison filters use a separate preference from the farmer's home mandi, fixing an empty-Today case caused by saving the statewide filter as a mandi name.

Best mandi freshness and origin checks: only reports at most seven days old enter the exact variety/grade ranking. Reports 8–30 days old remain visible as stale; absent fresh reports, no ranking is calculated. Current-location lookup has a 20-second timeout and rejects fixes outside the supported Karnataka bounds, retaining a saved mandi as fallback. Net proceeds subtract assumed transport only; district-level coordinates and the road-distance multiplier remain estimates. No extra geocoding or fabricated observations were introduced for the presentation fixes.

## Overview

Crop Compass is an Android app for farmers to check reported crop prices, compare prices across mandis and report dates, and personalise the views with a preferred mandi and crop. Stage 3 adds transport-adjusted net-income comparisons; Stage 4 adds a simple 30-day signal and moving-average estimate.

## Problem statement

Farmers need a quick way to check market quotations and compare reported prices over time before choosing when to sell. Crop Compass bundles a dated, offline AGMARKNET-derived snapshot and refreshes reports when connected, keeping Room data available when offline.

## Decision logic and limits

The product goal is “where and when should this farmer sell?” Best mandi computes `net = reported modal price × quantity − estimated road distance × assumed transport rate × quantity`. A selector defaults to the variety/grade pair reported by the most mandis, and the ranking includes only that exact pair; same-variety alternate grades are listed separately without ranking. It uses Haversine distance multiplied by 1.3, a user-entered rate stored in preferences (default Rs 0.25 per quintal per km), and only Rs./Quintal rows for quintal quantities. Net totals identify the selected quantity. A top-two crossover note estimates the rate at which their order would swap. Road distance is an estimate and the rate is an assumption; values are not offers or guaranteed proceeds. Exact-market coordinates are Nominatim results; 265 market labels use district-centre approximations and 8 have no coordinates and are skipped. The result screen labels these cases.

The sell/hold signal compares a report only with the same mandi/crop/variety/grade/unit history. It requires 14 distinct report dates overall and at least 5 matching reports in the last 30 days. Above +5%/−5% thresholds it shows the sell/hold phrase; a move greater than 25% from the average instead shows “Unusual move, check grade or source”. A 14-report moving average estimates the next 7 days. Both that estimate and backtest MAE appear only when at least 5 eligible points exist; fewer history reports shows “Not enough history yet”. Estimates are descriptive aids and may not predict market changes.

## Screens and flow

1. **Welcome:** app title, one-sentence purpose and Explore markets button.
2. **Today:** latest reports from the saved mandi, with its own latest report date in the banner and preferred crop pinned first. Reports older than 7 days are marked with their age; other reports older than 30 days appear under **Older reports**. Cards add a short arrow and 30-day signal phrase. With no saved mandi, the screen offers a **Choose your mandi** link and shows data from the most recently reporting mandis across districts.
3. **Find mandi:** crop search (prefilled from the preferred crop) followed by prices ranked from highest to lowest; the farmer's mandi is also identified when it reported that crop. **Best mandi for me** ranks estimated net after transport, with editable quantity, origin, radius, and assumed rate (default Rs 0.25 per quintal per km), plus a top-five chart.
4. **Compare dates:** compares two available report dates for a selected crop and mandi, or across Karnataka. It matches market, variety, grade, and price unit on both dates. Statewide comparisons choose a variety and grade, aggregate rows per mandi after filtering, and label the selected values. Cards headline modal price; unusually low min or high max values are flagged. It shows modal-price history and statewide gainers/losers.
6. **Profile:** optional name plus district, dependent mandi and preferred crop dropdowns populated from Room. Mandi options are restricted to those with price records in the chosen district and show their latest stored report date. Guest preferences stay local; signed-in preferences sync with the account API and retain a local offline copy.

5. **Commodity detail:** shows the latest market report, its same-grade 30-day signal, and a 7-day moving-average estimate with eligible backtest MAE. Fewer than 14 report dates shows “Not enough history yet.” The existing detail page is reused; no navigation tab was added.

The button starts the main screen with an explicit Intent. Bottom navigation switches fragments hosted by one main Activity.

## Architecture and data

The UI is Kotlin with Android XML resources and ViewBinding. `MainActivity` hosts the tab fragments and coordinates simple screen actions. Room stores mandi names, districts, coordinates and geocoding confidence, plus dated price records including variety, grade, price unit, and source row identity. On first launch, the app streams the bundled compressed state dataset into Room in batches. Retrofit fetches paginated Karnataka reports and Room upserts them on market, commodity, variety, grade, and report date. Refresh checks run on app open after 12 hours, by swipe, and through daily WorkManager work. SharedPreferences stores profile fields locally. The selected state comes from `data/state_config.json`, defaulting to Karnataka.

```mermaid
flowchart LR
 Welcome[Welcome XML] -->|Explicit Intent| Main[Main Activity]
 Main --> Today[Today tab]
 Main --> Find[Find mandi tab]
 Main --> Compare[Compare Dates]
 Main --> Profile[Profile tab]
 Today --> Room[(Room snapshot prices)]
 Find --> Room
 Find --> Best[Best mandi estimate]
 Best --> Room
 Compare --> Room
Profile --> Room[(Districts, mandis, crops)]
Profile --> Preferences[(Local preferences)]
Profile -. signed in .-> Account[Account API]
```

## MAD concepts

See [CONCEPT_COVERAGE.md](CONCEPT_COVERAGE.md) for the small set of useful concepts in this product and short demo instructions.

## Testing and presentation

Build with `./gradlew assembleDebug` or open in Android Studio with JDK 21 and Android SDK 35+. Current coverage includes comparison grade matching and outlier flags, geospatial distance, net-income ranking, radius/stale filters, missing coordinates, signal thresholds, moving-average forecast, backtest MAE, and insufficient history. Screenshots include [grade/outlier comparison](screenshots/compare-grade-outlier-stage3.png), [Best mandi](screenshots/best-mandi-stage3-confirmed.png), [Today signal](screenshots/today-stage4-sell-signal.png), and the updated [commodity detail signal](screenshots/sell-signal-stage4-fix.png). Current-location permission and signed-in backend profile sync remain unverified end to end.

## Limitations

The current Room schema stores variety, grade, and price unit. Grade-aware comparisons match market + commodity + variety + grade + unit on both dates; statewide rows are averaged per mandi and grade after filtering. Older app rows migrated without source grade are left explicitly blank rather than assigned a guessed grade.

The Karnataka snapshot combines the India Data Portal APMC Arrivals And Prices (New Source) extract with the official data.gov.in Variety-wise Daily Market Prices historical resource. It contains 289,730 grade-aware de-duplicated rows for 154 commodities, spanning 27 October 2025 through 14 December 2026. These are reported prices, not estimated prices. The Settings > Data & refresh screen shows the Room row count and date range. Profile values are kept locally for offline use and sync to the account backend while signed in. See [DATASETS.md](DATASETS.md) and [geocode_report.md](geocode_report.md).

## Karnataka dataset build

The former all-India app snapshot was moved intact from app assets into `data/raw/market_snapshot_all_india.json`. The project fetches the current CKAN extract and a 400-day window from the historical data.gov.in resource, filters both to the configured state, then emits a compressed JSONL bundle under `app/src/main/assets/data/`. Run `python tools/build_state_dataset.py` to fetch and regenerate it; the data.gov.in key is read from `local.properties` or `DATA_GOV_API_KEY`. `data/crop_selection.txt` is generated from the combined Karnataka commodities. A bundled dataset update adds/upserts rows into Room without clearing previously refreshed prices or profile settings.
