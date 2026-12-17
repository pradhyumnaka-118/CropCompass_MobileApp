# Local database

Room stores the bundled AGMARKNET-derived market snapshot in `app/src/main/java/com/cropcompass/app/data/db/Entities.kt`.

| Table | Fields | Use |
|---|---|---|
| `Mandi` | generated ID, market name, district, state | Identifies each market. |
| `PriceRecord` | generated ID, mandi ID, crop label, variety, reporting date, min/modal/max price, arrivals, price unit, source record ID | Powers Today, Find mandi, and the arrivals summary. |

```mermaid
erDiagram
 Mandi ||--o{ PriceRecord : has
```

On first launch the app reads the gzip-compressed JSONL asset at `app/src/main/assets/data/market_snapshot.bin` and saves Karnataka mandi and price records to Room in batches. The snapshot contains 104,694 source rows across 138 commodities; each row retains its variety and source record ID. A versioned one-time reseed replaces only mandi and price rows, while a Room migration preserves pre-existing price data until that reseed. Search is offline. See [DATASETS.md](DATASETS.md) for source, license and date coverage.
