# Viva questions and answers

**How is blank startup avoided?** The first fragment is attached immediately and shows preparation progress until Room is ready, with retry on failure. Screen work is cancelled when the view closes. Crop search is debounced, long market lists render in batches, and background refresh does not replace the page being read.

**Why could Today become empty after using Compare?** Compare previously overwrote the profile mandi with its filter, including “All Karnataka mandis”. The settings now have separate keys, and invalid saved mandi selections are repaired on launch.

**Why might Best mandi show no ranking?** It requires a report from the last seven days for the selected variety and grade, a usable origin, and destination coordinates within the chosen radius. Older reports are labelled stale, never silently treated as current. The inspected Cashewnuts data ends on 24 November 2026. The emulator's default California location is rejected; select a saved Karnataka mandi. Net is sale proceeds after assumed transport, not farming profit.

1. **What does Crop Compass do?** It searches reported Karnataka mandi prices, compares reports over time, personalises Today and crop search, and estimates which mandi may yield the highest net after transport using farmer-entered assumptions. It also shows grade-specific sell/hold signals when enough history exists.
2. **How does the first button move to the app?** It starts `MainActivity` using an explicit Android Intent.
3. **Where do the prices come from?** From AGMARKNET through the India Data Portal current extract and the official data.gov.in Variety-wise Daily Market Prices historical resource. See `docs/DATASETS.md` for sources and the offline build method.
4. **How many tabs are there?** Four: Today, Find mandi, Compare dates, and Profile.
5. **How does crop search work?** An AutoCompleteTextView provides crop suggestions and filters the market list.
6. **How does Best mandi rank markets?** It defaults to the variety/grade pair reported by the most mandis, then ranks only exact-pair reports using modal price × quantity minus estimated road distance × farmer-entered transport rate × quantity. Alternate grades are listed separately. The screen labels coordinate approximations and excludes mandis without coordinates.
7. **What does Compare dates help a farmer do?** It compares reported min/modal/max prices for the same mandi, commodity, variety, grade, and unit across two dates. Statewide comparisons use one selected variety/grade and aggregate rows per mandi before ranking; unusual min/max values are flagged.
8. **Does the comparison show live prices or forecasts?** No. It uses reported prices in Room; missing dates remain gaps. It matches grade when the source reports one. Earlier installed rows migrated with blank grade remain ungraded; the bundled snapshot now includes source grades.
9. **How is a profile stored?** District, mandi, and preferred crop are selected from Room-backed data and saved locally. Signed-in profiles also sync to the account API; guest and offline use retain local preferences. The name is optional.
10. **What does Room store?** Karnataka mandi names and districts plus dated price rows, including variety, original price unit, and source record ID.
11. **Which languages are used?** Kotlin for app logic and Android XML for layout resources.
12. **What is the app ID?** `com.cropcompass.app`.
13. **What Android version is required?** API 24 or newer.
14. **Is profile data sent to a server?** When signed in, the profile (name, district, mandi, preferred crop) syncs to the account API. Guest and offline profile use stays on the device. Passwords are stored as salted bcrypt hashes by the backend.
15. **How many crop names are searchable?** The offline Karnataka snapshot currently contains 154 commodity names; online refreshes may add names returned by the price API.
16. **Does it require internet?** No, not for the included screens and bundled dataset.
17. **How do you build the APK?** Run `./gradlew assembleDebug` with Android SDK configured.
18. **What history is actually available in Room?** The grade-aware seed has 289,730 Karnataka price rows across the bundled date range, 27 October 2025–14 December 2026. Live refresh can add newer rows. Individual crop/mandi/grade coverage still varies.
19. **How does Best mandi rank markets?** It estimates `net = modal price × quantity − estimated road distance × assumed transport rate × quantity`. It uses recent Rs./Quintal reports for one selected variety/grade pair; the default pair is reported by the most mandis. The assumed transport rate defaults to Rs 0.25 per quintal per km. A top-two crossover note shows the rate at which their ranking can swap. Modal prices are reported; road distance is Haversine × 1.3 and the rate is an assumption, not a guaranteed sale price. Eight mandis with missing coordinates are excluded.
20. **What does the sell/hold signal mean?** It uses only the same mandi, crop, variety, grade, and unit. It needs at least 5 exact-key reports in the last 30 days and 14 distinct report dates overall. At ±5% it labels above/near/below; beyond 25% it warns “Unusual move, check grade or source”. The 7-day moving-average estimate and backtest MAE are shown only when there are at least 5 backtest points and are labelled “Estimate, not advice”.
