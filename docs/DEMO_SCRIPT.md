# Three-minute app demo

On a fresh installation, explain the **Preparing your market prices…** state while offline history is loaded; allow this to finish before the presentation. Subsequent launches retain cached Room history. Find mandi initially renders 20 other-market cards; **Show more** reveals the rest. Background refresh keeps the active screen in place.

Updated Today screenshot after the startup/navigation fixes: [Today with loaded reports](screenshots/today-startup-smoothness-fix.png).

For the transport demo, save a real mandi in Profile and search a crop with reports from the last seven days (Alasande Gram was verified on 17 December). Cashewnuts last reported on 24 November in the inspected data, so demonstrate its honest stale-data message rather than a fresh ranking. The emulator's default California location is rejected; use the saved mandi. Net is proceeds after transport, not cultivation profit. Fresh screenshots: [ranking](screenshots/best-mandi-net-income-fix.png), [location handling](screenshots/best-mandi-location-fix.png), [stale data](screenshots/best-mandi-cashew-freshness-fix.png).

1. **Welcome:** show the Crop Compass title and tap **Explore markets**. Explain that the button opens the main page with an explicit Intent.
2. **Today:** if a profile is saved, show its mandi name and district, that mandi's latest report date, and preferred crop first. Point out stale ages, the **Older reports** section, and the short signal phrase under price cards. With no profile, tap **Choose your mandi** to open Profile.
3. **Profile:** choose a district, then a mandi from its data-backed dropdown (each option includes its latest report date), and select a crop from Room's commodity list. **Save preferences** works in guest mode. The name is optional. The app then opens Today for that mandi.
4. **Find mandi:** the saved crop is prefilled. Search “Rice”, “Wheat”, “Ragi”, or another name in `data/crop_selection.txt`; the saved mandi is called out when it has a report. Tap **Best mandi for me**. The rate defaults to Rs 0.25 per quintal per km and remains labelled an assumption; keep the default 10 quintals or change quantity. Review net income, distance, cost, and price date. The variety/grade selector defaults to the pair reported by the most mandis; only matching pairs are ranked. District-centre distances are approximate; the eight geocoding failures are omitted.
5. **Compare dates:** choose a commodity and mandi (or All Karnataka mandis). If there are several matching varieties/grades, choose them; defaults use the most-reported. Use **Today vs 7 days ago**, **30 days ago**, **6 months ago**, or **1 year ago**, then tap **Search**. Verified real examples are Alasande Gram for the shorter windows and Apple for one year. The grade-aware Room seed contains 289,730 reports dated 27 Oct 2025–14 Dec 2026. Modal is the headline; suspicious reported min/max ranges carry a note.

## Demo note

Use the included debug APK. The Karnataka snapshot and previously refreshed Room reports work offline. Open Profile > Settings · Data & refresh to show the stored record count and actual report-date range. The bundle includes 154 commodities and reported price records through 14 December 2026; later live-refresh rows may extend the Room range. Coverage varies by crop and mandi; a year-old pair is available only when that mandi reported matching prices on both dates. Stage 2 screenshots: [Profile](screenshots/profile-stage2-final.png) and [personalised Today](screenshots/today-stage2-final.png). See [DATASETS.md](DATASETS.md) for sources, licensing, and coverage.

On commodity detail, show the 30-day signal and the moving-average estimate with its eligible backtest MAE. Today cards show only the short signal phrase. The transport result is an estimate: modal prices are reported, the road-distance multiplier is an estimate, and the Rs 0.25/quintal/km rate is an assumption.

Stage 3 screenshots: [Best mandi estimate](screenshots/best-mandi-stage3-confirmed.png) and [grade/outlier comparison](screenshots/compare-grade-outlier-stage3.png). The Best mandi screenshot uses an entered test rate of ₹1 per quintal per km to exercise the calculation; it is not a recommended transport rate.

Stage 4 screenshots: [Today signal line](screenshots/today-stage4-sell-signal.png) and [updated commodity detail signal](screenshots/sell-signal-stage4-fix.png).
