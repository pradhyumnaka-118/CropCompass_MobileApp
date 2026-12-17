# Three-minute app demo

1. **Welcome:** show the Crop Compass title and tap **Explore markets**. Explain that the button opens the main page with an explicit Intent.
2. **Today:** if a profile is saved, show its mandi name and district, that mandi's latest report date, and preferred crop first. Point out stale ages and the **Older reports** section. With no profile, tap **Choose your mandi** to open Profile.
3. **Profile:** choose a district, then a mandi from its data-backed dropdown (each option includes its latest report date), and select a crop from Room's commodity list. **Save preferences** works in guest mode. The name is optional. The app then opens Today for that mandi.
4. **Find mandi:** the saved crop is prefilled. Search “Rice”, “Wheat”, “Ragi”, or another generated name in `data/crop_selection.txt`; the saved mandi is called out in results when it has a report. Compare varieties and check each market's district, state, and record date.
5. **Compare dates:** choose a commodity and mandi (or All Karnataka mandis). If there are several matching varieties, choose one; the default is the variety with the most records. Use **Today vs 7 days ago**, **30 days ago**, **6 months ago**, or **1 year ago**, then tap **Search**. Verified real examples are Alasande Gram for the shorter windows and Apple for one year. Show the same-variety paired prices and charts; statewide rows are aggregated by mandi first. The Room seed contains 289,649 reports across 414 consecutive statewide report dates (27 Oct 2025–14 Dec 2026). The comparison shows observed reported prices, not forecasts, and stored rows do not currently retain grade.

## Demo note

Use the included debug APK. The Karnataka snapshot and previously refreshed Room reports work offline. Open Profile > Settings · Data & refresh to show the stored record count and actual report-date range. The bundle includes 154 commodities and reported price records through 14 December 2026; later live-refresh rows may extend the Room range. Coverage varies by crop and mandi; a year-old pair is available only when that mandi reported matching prices on both dates. Stage 2 screenshots: [Profile](screenshots/profile-stage2-final.png) and [personalised Today](screenshots/today-stage2-final.png). See [DATASETS.md](DATASETS.md) for sources, licensing, and coverage.

The net-income ranking and sell/hold signal described in the project report are planned work; do not demonstrate or claim them in the current Stage 2 build.

Today freshness screenshot: [today-prestage3-final.png](screenshots/today-prestage3-final.png).
