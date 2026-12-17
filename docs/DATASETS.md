# Crop Compass market dataset

## Source and scope

The bundle combines two AGMARKNET / Ministry of Agriculture and Farmers Welfare sources. The recent extract is **APMC Arrivals And Prices (New Source)** through the India Data Portal, resource [`078fd1ea-dab6-4aca-aed9-3a4b8b2c761d`](https://ckandev.indiadataportal.com/dataset/agriculture-marketing/resource/078fd1ea-dab6-4aca-aed9-3a4b8b2c761d). The historical source is the official data.gov.in resource [Variety-wise Daily Market Prices Data of Commodity](https://data.gov.in/resource/variety-wise-daily-market-prices-data-commodity), resource ID `35985678-0d79-46b4-9ed6-6f13308a1d24`. Both sources are published under the Government Open Data License – India (GODL-India). The build filters each source to the state in [`data/state_config.json`](../data/state_config.json), currently Karnataka.

The latest offline bundle contains **289,730 de-duplicated price rows** for **154 commodities** and **282 market/district labels**, dated **27 October 2025 through 14 December 2026**. The 81-row increase over the earlier bundle comes from retaining distinct source grades in its de-duplication key. It includes **277,898 exact report rows** fetched from the historical resource for the 400 days before the build date. Prices are not generated, averaged, or interpolated. Rows retain source grade where provided and are keyed by market, commodity, variety, grade, and date; market-name spelling variants are aligned to recent report names when there is a clear match. The historical source supplies min/modal/max prices but no arrival quantity, so its arrival quantity is stored as zero and is not used in comparison charts. The current extract preserves source price units (`Rs./Quintal`, `Rs./Unit`, or `Rs./Bundle`). `data/crop_selection.txt` is generated from commodity names present in the combined snapshot.

Each bundled price record includes its source `grade` string. The previous snapshot omitted grade and collapsed 81 same-market/crop/variety/date records that had distinct source grades; the regenerated snapshot preserves those rows. Earlier Room rows migrate with blank grade and are not assigned a guessed grade.

This does not claim that every crop traded in Karnataka is represented or that every mandi reports every day. History coverage varies by crop and market; a year-old comparison is available only when the market reported a matching variety on both selected dates. Check the displayed report dates and confirm a quote with the market before making a selling decision.

## Mandi coordinates

`tools/geocode_mandis.py` generated [`app/src/main/assets/data/mandi_coords.json`](../app/src/main/assets/data/mandi_coords.json) from the bundled market/district pairs using OpenStreetMap Nominatim at one request per second. The report is [`tools/geocode_report.md`](../tools/geocode_report.md): 9 exact results, 265 district-centre fallbacks, and 8 failures. Failed pairs have no coordinates and are omitted from distance rankings. No coordinates were inferred or copied from memory. Add checked overrides to [`tools/manual_coords.csv`](../tools/manual_coords.csv), then rerun the geocoder to refresh the asset.

## Build and data files

Run from the project root to fetch all rows for the configured state and regenerate the compressed offline asset:

```sh
python tools/build_state_dataset.py
```

The script paginates all Karnataka rows from the CKAN current extract, then fetches the newest 400 days of historical records from data.gov.in using the API key already stored in `local.properties` (or the `DATA_GOV_API_KEY` environment variable). To rebuild without network access from the downloaded raw rows, run `python tools/build_state_dataset.py --no-download`. If the historical fetch is interrupted, rerun it with `--historical-only --resume-historical` to continue from the saved rows.

```text
data/state_config.json                       # the one state selection; default Karnataka
data/raw/market_snapshot_all_india.json       # previous all-India app snapshot, retained outside assets
data/raw/agmarknet_state.jsonl                # downloaded source rows for the configured state
data/raw/agmarknet_historical_state.jsonl     # historical Karnataka reports used for comparisons
data/crop_selection.txt                       # generated searchable commodity names
app/src/main/assets/data/market_snapshot.bin       # gzip-compressed JSONL; bundled offline state-only records
```

The app reads the compressed JSONL asset a line at a time and seeds Room in batches. Current-source row IDs are retained; historical rows use Room's unique market + commodity + variety + grade + date key. Dataset updates add or replace bundled price rows without clearing previously fetched Room records or profile preferences.

The previous nationwide asset was a curated 622-row subset, not the full 3.86M-row source extract. It was moved intact to `data/raw/market_snapshot_all_india.json`. The Karnataka offline asset contains only rows whose state is Karnataka.
