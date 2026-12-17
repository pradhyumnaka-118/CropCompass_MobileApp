# Three-minute app demo

1. **Welcome:** show the Crop Compass title and tap **Explore markets**. Explain that the button opens the main page with an explicit Intent.
2. **Today:** point out that the app is scoped to Karnataka and show the latest available report date.
3. **Find mandi:** search “Rice”, “Wheat”, “Ragi”, or another generated name in `data/crop_selection.txt`. Compare mandi varieties and check each market's district, state, and record date.
4. **Compare dates:** choose a commodity and mandi (or All Karnataka mandis). Use **Today vs 6 months ago** or **Today vs 1 year ago**, then tap **Search**. Show the paired prices and the aligned charts; explain that missing report dates remain gaps and comparisons describe observed prices, not forecasts.
5. **Profile:** enter a name and district, choose a crop, save, and revisit the tab to show local persistence.

## Demo note

Use the included debug APK. The Karnataka snapshot and previously refreshed Room reports work offline. The bundle includes 154 commodities and reported price records through 14 December 2026. Coverage varies by crop and mandi; a year-old pair is available only when that mandi reported matching prices on both dates. See [DATASETS.md](DATASETS.md) for sources, licensing, and coverage.
