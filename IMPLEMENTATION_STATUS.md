# Crop Compass status

## Market location update · version 2 — 2026-12-17

- Of 282 bundled market/district entries, 13 use mapped market features, 268 use approximate towns or localities, and one retains a district fallback. These are not verified gate coordinates. Distances are estimates, not routes. Earlier coverage counts below describe version 1.
- Existing installations load the new coordinates in one Room transaction on opening the main tabs. No account reset or price reimport is needed. GPS handling, the 1.3 distance multiplier, freshness, rate and ranking formula are unchanged.
- Verified 30 JVM tests and the net-income instrumentation test. The emulator upgraded from v1 to v2 and all 282 Room entries received coordinates. See [source notes](tools/geocode_report.md).

## Crop Compass identity — 2026-12-17

- Added a logout arrow aligned with Settings and a two-leaf sprout with sunrise and field rows. The welcome screen and adaptive launcher icon share the same vector, with a monochrome variant for themed launchers and a legacy fallback. Verified the welcome screen, signed-in header and themed launcher on the A142 without logging out. Rebuilt the debug APK and ran the JVM suite.
## Appearance and settings — 2026-12-17

- Removed negative header margins that clipped the gear. Settings now groups appearance, automatic and manual refresh, history, default search radius, Android permission management and app information. Theme and search defaults are stored on this device.
- Verified the complete gear, Light and Dark rendering, System selection, Back navigation and synced account on the physical A142. Restored System after testing. Debug APK and test APK built; JVM tests passed.

## Profile settings shortcut — 2026-12-17

- Replaced the bottom text link with a 48 dp gear in the top-right of the Profile header, with a tooltip and accessibility label. Verified on the connected A142 that tapping the gear opens Settings → Data & refresh and returning to Profile retains the synced session. Debug build and JVM tests passed.

## Android phone layout, location and account sync — 2026-12-17

- Forest navigation, outlined icons, adaptive foreground colours, shared rounded headers and system-bar/cutout spacing. Compare has four shortcuts, separated dates and a substring-searchable crop picker.
- Current location is opt-in per Best mandi screen. Each recalculation from that origin requests another fix. The app rejects stale callbacks, displays provider accuracy and gives GPS time to improve network readings. No GPS coordinates are sent to the account service. Distances remain straight-line × 1.3, not actual road routes. District-centre coordinates remain approximate.
- Guest preferences stay in private Android preferences. Signed-in saves PATCH the account before updating the device cache. Logout restores guest choices. Synced is shown only after a successful profile fetch. SQLite keeps separate users and bcrypt hashes; the current token is encrypted on device and expires after seven days.
- Local debug setup: [phone connection script](scripts/connect-phone.sh) installs the [APK](CropCompass-debug.apk) and forwards USB port 8000. See [backend setup](backend/README.md). Installed the update on the physical A142 via USB without clearing data. Verified the guest Profile screen, HTTP 200 from the phone to the local health endpoint and HTTP 401 for an unauthenticated profile request. Personal login remains untested; standalone login requires a deployed HTTPS API. No public deployment or physical GPS verification was performed.
- Verification: 28 JVM tests and 13 API 37 emulator tests passed on the full dark-mode run. The first light-mode run had an existing signed-in session during a guest-only test. Tested signup, login, logout and session recreation with disposable accounts and confirmed separate saved crops after PATCH and re-login against an isolated in-memory server.

## Account identity and authentication forms — 2026-12-17

- Signed-in Profile uses the saved user's name as its heading ("Your account" when no name was supplied), keeps the account email visible, and places **Log out** at the top right. Login/signup controls are available only after logout; both API entry points also reject account replacement while a session exists.
- Login and signup now use outlined Material input boxes in the existing themed dialog, retaining the existing fields, validation, green action buttons, Cancel, and the signup password-hash note. Password text is cleared on dismissal. Duplicate account requests are ignored while an account action is running.
- Existing encrypted token persistence, server endpoints, guest preferences, profile sync, other screens, navigation, and data calculations are retained. Server session expiry remains the existing seven days; this task does not change authentication expiry policy.
- **Verified:** debug build and all 28 JVM unit tests passed. Both focused emulator tests passed (API 37): signup, login, name/email display, unchanged encrypted token across activity recreation, rejection of account switching while signed in, logout followed by a second account, and guest/dialog visibility. Emulator animations were disabled for the final automated run and then restored. Screenshots: [signed-in account](docs/screenshots/profile-signed-in-account.png), [login](docs/screenshots/profile-login-dialog.png), [signup](docs/screenshots/profile-signup-dialog.png), [guest Profile](docs/screenshots/profile-simplified-default.png). Updated the root presentation APK. Token expiry and offline backend failures were not simulated in this pass.
- Verification uses a separate temporary backend database and disposable `example.test` accounts. The account instrumentation test requires a running backend at the configured URL. Existing account data is not used or changed by the tests. After verification, the temporary test server was stopped and the normal local backend was started on port 8000; its health endpoint returned OK.

## Profile layout simplification — 2026-12-17

- Guest Profile now contains only the existing district/mandi/crop dropdowns, Save preferences, stacked Log in/Sign up buttons, and a smaller Settings text link. Email, password, and name are no longer attached to the default view.
- Log in opens a themed Material dialog containing email/password, the existing Log in handler, and Cancel. Sign up opens a matching dialog containing name/email/password, the existing Sign up handler, Cancel, and the small salted-hashes note. The password hint is shortened to “8+ characters” so it fits the dialog; the existing eight-character validation is unchanged.
- Signed-in Profile displays one name/email line, a Synced badge, the dropdowns, Save preferences (the existing save-and-sync action), Log out, and Settings. Existing account requests, validation, token handling, backend code, guest preferences, dropdown data, and other screens were not changed by this layout task.
- **Verified:** build and all 28 JVM unit tests passed. Two focused emulator tests passed for default field visibility, dialog contents/cancellation, and existing guest preference saving/personalisation. Screenshots: [default Profile](docs/screenshots/profile-simplified-default.png), [login dialog](docs/screenshots/profile-login-dialog.png), [sign-up dialog](docs/screenshots/profile-signup-dialog.png). Actual backend authentication and the signed-in state were not exercised in this layout-only pass.

## Startup and navigation smoothness — 2026-12-17

- Found an additional real empty-Today cause during navigation testing: Compare dates wrote its market filter, including **All Karnataka mandis**, into the saved profile mandi. Comparison filters now use a separate preference key. Startup removes invalid saved mandi selections left by that bug, so Today returns to its real-data overview and offers the existing profile prompt. No real market is invented or substituted.
- Root cause of the blank launch: MainActivity waited for dataset setup before attaching its first content fragment. It now immediately shows the existing theme's title, a preparation message and progress indicator, with a retry state on setup failure. Tabs selected during setup keep a visible loading state and open after setup completes.
- Bundled price insertion now runs in one Room transaction, reducing per-batch commit overhead and preventing partial price imports. The dataset-version marker is still written only after a successful seed; profile preferences are retained.
- Screen queries, search updates, account UI actions, and Compare work use the fragment view lifecycle, cancelling work when a screen closes. Background refresh retains the visible screen and scroll position instead of replacing the fragment. Live refresh and cached data remain available.
- Crop search is debounced by 250 ms. Other-market cards render 20 at a time with a **Show more** button, retaining access to all results. Screen-load failures show a retry action instead of leaving failed content unexplained. Existing theme, cards, fonts, colours, and bottom navigation remain.
- The Prices list also pages 20 cards at a time and fetches prior-report values away from the UI thread. A rendered-results check exposed slow correlated latest-report queries; these now join once-per-group latest dates instead of recalculating them for every historical row, retaining the same market/crop/variety/date selection semantics.
- Compare now cancels superseded selector/result loads and ignores the spinner's unchanged initial selection event. Search is disabled until report dates are ready, preventing early taps and older loading work from overwriting a completed comparison. UI tests wait for controls to be ready and stop the long-list test's fling before tapping its header action.
- **Verified:** `assembleDebug assembleDebugAndroidTest testDebugUnitTest` passed (28 JVM tests). The final complete on-device instrumentation run passed **all 10 emulator tests** on API 37, including invalid saved-mandi repair, repeated tab navigation, recreation, real history/date comparisons, profile, net income, and expanding the Prices list. The final run used the installed APK and `adb shell am instrument -w -e class com.cropcompass.app.ui.MainFlowTest com.cropcompass.app.test/androidx.test.runner.AndroidJUnitRunner` so cached history was retained. Automation used disabled system animations and direct clicks on visible bottom-navigation items to avoid emulator coordinate-injection flakiness; normal animation settings were restored afterward.
- Fresh screenshot: [Today with loaded reports](docs/screenshots/today-startup-smoothness-fix.png). The root presentation APK was replaced with this build. Real-device frame rates, low-storage/setup failure, and every possible network/GPS failure were not measured or simulated; no universal zero-glitch guarantee is claimed.
- With normal emulator animations restored, ordinary screen taps were also checked on Today → Find mandi → Profile → Compare, including a rendered same-grade comparison after Search, then returning to Today. Today showed real loaded price cards after that round trip; the emulator is left on this populated screen.

## Best mandi presentation fixes — 2026-12-17

- Investigated Cashewnuts: the bundle has 456 rows, latest **2026-11-24** (Karwar APMC). These are stale on 17 December. Variety/grade choices now include the last 30 days, while the default prefers the most-reported fresh pair. With no fresh rows, the screen immediately explains the latest date and displays stale reports without requiring location or inventing a ranking.
- Location lookup tries permitted GPS/network providers, uses a recent cached fix, times out after 20 seconds, and removes listeners on completion, navigation, or stop. The emulator returned its California default, causing roughly 18,000 km estimates. Device fixes outside the configured Karnataka bounds are now rejected explicitly; saved mandi remains the fallback. No geocoding was performed.
- Nonfinite quantity/rate values are rejected. Styles, navigation, exact variety/grade matching, and the transport formula are retained. District-centre distances remain approximate. Net is sale proceeds after transport, not profit after cultivation costs.
- Verification: build and 28 JVM tests passed; two focused emulator cases cover stale Cashewnuts and fresh-crop net income, including the displayed net amount against Room prices and transport costs, plus rejection of the emulator's out-of-area location with saved-origin fallback. Real-device GPS, permission denial, and no-fix timeout were not exercised. Screenshots: [fresh ranking](docs/screenshots/best-mandi-net-income-fix.png), [location handling](docs/screenshots/best-mandi-location-fix.png), [stale Cashewnuts](docs/screenshots/best-mandi-cashew-freshness-fix.png).

## Built

- A welcome page with the Crop Compass title and one **Explore markets** button.
- The button opens the main screen through an explicit Android Intent.
- Four bottom tabs: Today, Find mandi, Compare dates, and Profile.
- An offline Karnataka-only AGMARKNET-derived dataset with 154 searchable commodities and 289,730 de-duplicated mandi price records (including source grade) dated 2025-10-27 through 2026-12-14.
- Find mandi searches the bundled crop list and ranks reported prices; Stage 2 pre-fills the saved crop, and Stage 3 adds a transport-adjusted **Best mandi for me** comparison.
- Each price record includes its market, district, state, reporting date, min/modal/max prices, and source grade when supplied. Compare matches grade and flags unusual reported ranges.
- Compare dates replaces the Season screen. It compares two report dates, plots min/modal/max and modal history, and ranks statewide gainers/losers. Profile uses Room-backed district, dependent mandi, and crop dropdowns; guest preferences save locally and signed-in profiles sync to the account API. Best mandi estimates net income using reported modal prices, geocoded/fallback coordinates, and a farmer-entered transport-rate assumption.
- Stage 4 adds a grade-specific 30-day sell/hold signal and a moving-average 7-day estimate with eligible backtest MAE; Today shows a short signal phrase. Best mandi defaults its assumption rate to Rs 0.25/quintal/km.
- The dataset loads into Room on first launch. No CSV import or internet connection is needed to run the demo.

## Data boundary

Prices use a live Karnataka data.gov.in refresh when online and retain the bundled/previously fetched Room data for offline use. The grade-aware bundle combines the current AGMARKNET extract with 277,898 rows from the historical Variety-wise Daily Market Prices resource, yielding 289,730 de-duplicated rows through 2026-12-14. Mandi reporting may be incomplete; see [DATASETS.md](docs/DATASETS.md) for source, license, build steps, coverage, and limits.

## Removed from the product

CSV import and mapping, reports, notifications, map, camera/gallery, analytics charts, language/theme controls, and the former five-tab navigation.

## Build

`./gradlew assembleDebug` creates the APK at `app/build/outputs/apk/debug/app-debug.apk`; the presentation copy is `CropCompass-debug.apk`.

## Account backend — 2026-12-17

- Added a runnable account API in [backend/server.js](backend/server.js), using Express and SQLite. It supports sign-up, log-in, reading the signed-in profile, and updating profile fields.
- Passwords are salted bcrypt hashes; bearer sessions are signed JWTs. The Android app saves its token with encrypted shared preferences and continues to retain the profile fields locally for offline display.
- Replaced the device-only Profile form with sign-up/log-in controls, using the existing theme and input/button styles. Signed-in users can sync profile fields or log out; Stage 2 adds mandi to the synced profile.
- The Android emulator defaults to `http://10.0.2.2:8000/`. Start the backend with `cd backend && npm install && npm start`. A hosted endpoint is configured with `CROP_COMPASS_BACKEND_URL` in the root `local.properties`.
- The local backend is running on port 8000 in this development environment, and `./gradlew :app:assembleDebug` succeeds with JDK 21. Account flows have not been exercised in the emulator.
- This is a local development backend, not a publicly deployed production service. Public use requires an HTTPS host, a stable secret, persistent managed storage, and production protections such as rate limiting and backups.

## App boundaries

Mandi results show reported prices for each mandi and variety matching the crop. They are not nearest-market recommendations. Accounts sync profile fields; market history and app browsing activity are not uploaded.

## Live Karnataka price API — checked 2026-12-14

- API: data.gov.in resource title **Current Daily Price of Various Commodities from Various Markets (Mandi)**. The request used `format=json`, `filters[state]=Karnataka`, `limit=500`, and `offset=0`.
- The response envelope includes `created`, `updated`, `created_date`, `updated_date`, `status`, `total`, `count`, `limit`, `offset`, and `records`. Each record contains `state`, `district`, `market`, `commodity`, `variety`, `grade`, `arrival_date`, `min_price`, `max_price`, and `modal_price`. The first six are text values, `arrival_date` is the date string, and the three prices are JSON numbers.
- The accepted 500-row page request returned `total=451`, `count=451`, `limit="500"`, and `offset="0"`; all 451 Karnataka records were returned in this single page. This establishes a working page size of 500 for this resource; it does not establish a larger server maximum.
- Pagination was checked with `limit=1, offset=1`; the response echoed `limit="1"`, `offset="1"` and returned the next record. Clients can advance `offset` by the returned record count until the reported `total` is reached.
- The request returned prices as numeric JSON values and `arrival_date` in `dd/MM/yyyy` form (sample: `14/12/2026`). Price unit is treated as Rs./Quintal based on this resource's mandi price values; arrivals are not provided by these API rows.
- All 451 records had `arrival_date=14/12/2026`, so the newest and oldest report dates in this response are both **2026-12-14**. The API metadata `updated_date` was `2026-12-14T17:00:54Z`. These are the dates observed in this specific check, not a guarantee of daily publishing cadence.
- State, district, market, and commodity filters were exercised using `filters[state]`, `filters[district]`, `filters[market]`, and `filters[commodity]`; the market filter was also checked with a no-match value. The app currently applies the Karnataka state filter only. See [column_mapping.json](column_mapping.json) for the verified field mapping and import key.
- Live refresh is implemented with Retrofit and paginated state-filtered requests, Room upsert on market + commodity + variety + date, a 12-hour app-open check, swipe refresh on Prices, and unique daily WorkManager work. The app shows report dates, stale labels, prior-report changes, and last-refresh time. A failed request keeps the bundled or previously refreshed Room data.
- The approved minimal UI adds a Prices list from Today and Settings > Data & refresh from Profile. Existing tab structure and theme are retained.
- JDK 21 is required for this project's Gradle/Kotlin toolchain. `./gradlew assembleDebug` and `./gradlew testDebugUnitTest connectedDebugAndroidTest` both pass on the connected Medium Phone API 37 emulator.

## Suggested UI changes

- Compare dates is the approved replacement for Season. Minimal entry points are present on Home, Prices, and Commodity Detail. The screen uses the existing theme and four-tab navigation; the former arrivals summary is removed.
- Compare dates includes commodity/mandi selection, a saved mandi default (or All Karnataka mandis), data-backed MaterialDatePicker constraints, nearest-earlier quick-select behavior, price cards, grouped bar and modal history charts, and statewide top-five gainers/losers. Queries run on IO and empty/error/loading states preserve cached Room data.
- Historical quick actions now include six-month and one-year comparisons. Graphs use aligned chart cards, concise month ticks over longer periods, paired-date labels, and visually separated gaps; no missing prices are filled in.
- `column_mapping.json` records the API-to-Room fields. Five comparison logic unit tests and four connected emulator tests pass, and `assembleDebug` succeeds. Visual checks and screenshots were captured from the API 37 emulator at [docs/screenshots/compare-dates.png](docs/screenshots/compare-dates.png), [docs/screenshots/compare-dates-charts.png](docs/screenshots/compare-dates-charts.png), and [docs/screenshots/compare-dates-market-moves.png](docs/screenshots/compare-dates-market-moves.png). The screenshots use Room data after live refresh; the chosen example has no statewide gainers/losers for its matched pair. Network loss was not deliberately simulated in this run.

## Karnataka-only dataset verification

- State selection: `data/state_config.json` (default: Karnataka).
- The former all-India app snapshot was moved intact to `data/raw/market_snapshot_all_india.json`; the app now bundles only `assets/data/market_snapshot.bin`.
- The initial state import contained **31 districts, 160 mandis, 138 commodities, 104,694 price records**, dated **2025-10-27 through 2026-05-31**. The updated bundle also contains historical data from data.gov.in resource `35985678-0d79-46b4-9ed6-6f13308a1d24`: 277,898 Karnataka report rows from **2025-11-10 through 2026-12-14**. After merge and market-label normalization, the offline bundle has **289,649 records, 154 commodities, and 282 market/district labels**, dated **2025-10-27 through 2026-12-14**. Historical source rows have no arrivals field; no arrivals are inferred.
- Dataset version 4 loads the expanded bundled rows additively into Room and preserves existing fetched prices. The compressed asset is about 3.03 MB.
- `connectedDebugAndroidTest`: **3 emulator tests passed**, including database assertions for these counts and Karnataka-only states. `testDebugUnitTest` completed successfully but reports `NO-SOURCE` because this repository has no JVM unit test files.
- The rebuilt presentation APK was checked: its only packaged asset is the compressed Karnataka dataset. The Home screen layout and styles were not changed.
- Watchlist and farmer-report features/tables were not present in the inspected source tree. The reseed clears and writes only the existing `Mandi` and `PriceRecord` tables.

## Blank price lists follow-up

- The Home and Find mandi lists appeared empty because the latest-price queries compared rows against unindexed history columns. Added Room indexes through a version 5→6 migration so lookups over the Karnataka snapshot complete promptly.
- Search refreshes are now cancelled when a newer query arrives, preventing a slower earlier keystroke from replacing the current crop results.
- Verified on Medium Phone API 37: Home displays prices; searching `Rice` displays the Rice result. `connectedDebugAndroidTest` passes all 3 tests, including database query checks and rendered Home/Find mandi row checks.

## Historical comparison refresh — 2026-12-15

- Added 277,898 Karnataka reports from data.gov.in's official Variety-wise Daily Market Prices resource for the 400-day window 2025-11-10 through 2026-12-14. The combined offline bundle now contains 289,649 rows, 154 commodities, and 282 market/district labels, dated 2025-10-27 through 2026-12-14. The compressed asset is 3.03 MB.
- Historical rows are actual government-reported min/modal/max prices; the source does not include arrival quantity. Duplicate report keys are collapsed, and clear market-name variants are aligned to recent report names. Room loads the expanded bundle additively so existing cached prices are retained.
- Added six-month and one-year quick comparisons. Updated chart cards, grouping, date/price labels, and long-period month ticks; missing dates remain unconnected. Refreshed [docs/screenshots/compare-dates-charts.png](docs/screenshots/compare-dates-charts.png).
- Manually installed and opened on the Medium Phone API 37 emulator. The one-year quick selection loaded 15 Dec 2025 and 14 Dec 2026 reported prices for Alasande Gram and rendered both charts. `assembleDebug` passed. Automated tests were not rerun for this update.

## Stage 0 — compare same varieties — 2026-12-17

- Changed compare-date selection to use only varieties that have a report for the same mandi and price unit on both chosen dates. When multiple varieties qualify, the default is the variety with the most stored records; the existing Variety selector is shown for statewide comparisons too.
- Statewide result selection is filtered to that one variety, repeated rows are averaged per mandi + variety + price unit before statewide ranking, and both paired cards identify the mandi and variety. Added unit coverage for cross-date variety mismatches, default variety selection, per-market aggregation, and ranking.
- **Verified:** `:app:assembleDebug` passed under JDK 21. `:app:testDebugUnitTest` passed (7 tests). The picker-aware connected emulator tests now pass, including a rendered comparison after Search. A fresh screenshot is saved as [compare-dates-stage1.png](docs/screenshots/compare-dates-stage1.png).
- **At the time:** `PriceRecord` had no grade field, so this first fix matched market + commodity + variety + price unit only. The pre-Stage-3 correction below resolves that schema limitation for grade-aware source rows.

## Stage 1 — history backfill

- Audited Room only after the complete bundled seed finished. Room contains **289,649 rows** dated **2025-10-27 through 2026-12-14**, across **414 consecutive statewide report dates**. There are **no missing calendar dates** in that statewide range and **0 of 282 Room mandi entries** have no price rows. This matches the README's bundle count and date range; no data file was needed and no rows were imported or fabricated.
- Data files checked: `app/src/main/assets/data/market_snapshot.bin` (the Karnataka-only bundled output); `data/raw/agmarknet_state.jsonl` (104,694 Karnataka source rows, 2025-10-27–2026-05-31); and `data/raw/agmarknet_historical_state.jsonl` (277,898 Karnataka historical source rows, 2025-11-10–2026-12-14). The merged bundle and Room seed contain 289,649 de-duplicated Karnataka records across those ranges.
- The Room audit confirmed same-mandi/same-variety paired data for each comparison chip: 7 days (`Alasande Gram`, 2026-12-10 to 2026-12-14), 30 days (`Alasande Gram`, 2026-11-17 to 2026-12-14), 6 months (`Alasande Gram`, 2026-06-18 to 2026-12-14), and 1 year (`Apple`, 2025-12-17 to 2026-12-14). These are examples whose actual Room rows overlap; availability still varies by crop and mandi.
- Added the requested compact stored-history line to Settings > Data & refresh, populated from Room's row count and MIN/MAX report dates. The existing live refresh status/action remain in place.
- The connected test suite now has 5 passing emulator tests. The picker-dependent tests dismiss the modal if it is present, submit Search, and assert rendered paired results. The audit test checks the Room dates/count, mandis, all four chip windows, and Settings summary. Fresh emulator screenshot: [compare-dates-stage1.png](docs/screenshots/compare-dates-stage1.png).
- README, project report, viva Q&A, and demo script now report the Room-verified coverage. No additional historical import was made because the data already spans the requested period without statewide date gaps.

## Stage 2 — profile personalisation — 2026-12-17

- Replaced free-text district input with a Room-backed district dropdown. The dependent mandi dropdown only lists markets with price records in that district and labels each with its latest stored report date. Preferred crop choices come from `PriceRecord`; name remains optional.
- Added local guest save and retained local preferences while signed in. Account request/response and backend profile storage now include mandi; the backend adds the SQLite column during startup for existing installations without changing login endpoints or tokens.
- Today now opens with `Your mandi: <name>, <district>`, shows that mandi's newest crop records with preferred crop first, and includes a **Choose your mandi** link when none is saved. Without a saved mandi, it selects the eight most recently reporting mandis across districts. Find mandi pre-fills preferred crop and calls out the saved mandi when it has matching data; Compare dates already reads the saved crop and mandi.
- Added a Room index and migration 7→8 to support per-mandi report queries without scanning unrelated records. This leaves existing price/profile data and live refresh behavior intact.
- **Verified:** `assembleDebug`, `testDebugUnitTest`, and all 6 `connectedDebugAndroidTest` emulator tests pass. The connected profile test checks dropdown availability, local saving, Today personalization, the selected Today navigation item, and the preferred crop search default. Fresh screenshots: [profile-stage2-final.png](docs/screenshots/profile-stage2-final.png) and [today-stage2-final.png](docs/screenshots/today-stage2-final.png).
- **Not verified:** signed-in profile sync was not exercised end-to-end on the emulator; only the client/server schema and request fields were updated. Network/offline account behavior was not simulated. Live data refresh remains in the app and the audit test tolerates genuinely appended live rows.
- README, project report, viva Q&A, and demo script now describe Stage 2's actual behavior. Stage 3 has not started.

## Today freshness fixes before Stage 3 — 2026-12-17

- For a saved mandi, Today now displays that market's own latest stored report date in the banner, pins the preferred crop first when it has a report, and sorts the remaining cards by report date descending.
- Reports more than 7 days old show **STALE** and a readable age (days, months, or years). Other reports more than 30 days old are grouped under **Older reports** at the bottom. The preferred-crop card stays pinned first to honor the crop preference, and is still marked stale when old.
- Added one editable crop exclusion set shared by Today, Prices, Find mandi, Profile, and Compare dates. It removes the named livestock/non-crop entries found in the bundle, including Bull, Bullar, Calf, Cow, Goat, He/She Buffalo, Ox, Ram, He/She Goat, Sheep, and the requested Hen, Pig, and Fish examples.
- **Verified:** `assembleDebug` and `testDebugUnitTest` pass (9 JVM tests); all 6 connected emulator tests pass. Added coverage for livestock filtering and report-age calculation. Fresh Today screenshot: [today-prestage3-final.png](docs/screenshots/today-prestage3-final.png).
- Stage 3 has not started.

## Grade-aware comparison correction before Stage 3 — 2026-12-17

- Inspected the raw historical source and bundled row for Laxmeshwar APMC, Alasande Gram. Both 12 Dec and 14 Dec source rows are Grade **Small**. The 12 Dec values are min ₹7,219, modal ₹11,142, max ₹11,408; the 14 Dec values are min ₹2,560, modal ₹11,149, max ₹12,229. The two minima are same-grade; ₹2,560 is a source-reported outlier (22.96% of its modal), not a grade mix-up.
- The previous `market_snapshot.bin` omitted grade even though the raw data.gov.in rows include it. `tools/build_state_dataset.py` now preserves grade and de-duplicates on market + commodity + variety + grade + date. The regenerated bundle has **289,730 rows**; the 81-row increase consists of source rows previously collapsed across grades. The snapshot now contains the `grade` field.
- Room migration 8→9 adds a blank default grade to existing installs, changes report uniqueness and indices to include grade, and the seed removes only blank-grade duplicates where the new bundle has a grade-specific copy. Live refresh stores the API's `grade`; comparisons and statewide aggregates match and group by it. Empty legacy grades display as “Not reported.”
- Comparison cards now headline modal price, show min/max as secondary values, and mark min below 50% of modal or max above 150% with an unusual-range note. Thresholds are named constants.
- **Verified:** `assembleDebug`, all 18 JVM unit tests, and all 8 connected emulator tests passed. The emulator comparison asserts the same-grade pair and unusual-min note; Stage 3 interaction and estimate are also covered. Screenshots: [grade/outlier comparison](docs/screenshots/compare-grade-outlier-stage3.png) and [Best mandi](docs/screenshots/best-mandi-stage3-confirmed.png).

## Stage 3 — Best mandi after transport — 2026-12-17

- Added **Best mandi for me** after a crop search. Inputs are commodity, quantity (10 quintals initially), origin from saved mandi/district or optional current location, radius (50/100/150/200 km or all Karnataka), and an editable assumed transport rate. The rate starts blank until the farmer enters and saves one; no default rate was invented.
- Candidate prices are Rs./Quintal modal reports from the last 7 days. Reports 8–30 days old are shown in a stale section, and older reports are excluded. A Variety / Grade selector defaults to the exact pair reported by the most mandis; only mandis with that pair are ranked, while same-variety alternate grades appear separately. Estimated road distance is Haversine × 1.3; net income is `modal × quantity − distance × rate × quantity`. Net totals name the selected quintal quantity. Results show net, modal, distance, cost, date, best-net/highest-price badges, a top-five net chart, a top-two rate crossover note, and the required estimate disclaimer.
- Added `tools/geocode_mandis.py`. It queried OpenStreetMap Nominatim at one request per second with a User-Agent, used a local cache and manual override CSV, and rejected coordinates outside the specified Karnataka bounds. Of 282 market/district pairs, 9 received exact market coordinates, 265 use district-centre fallback coordinates, and 8 failed and have no coordinates. No coordinates were guessed. See [geocode_report.md](tools/geocode_report.md); missing-coordinate mandis are omitted from distance ranking.
- Room migration 9→10 stores latitude, longitude, and EXACT/DISTRICT confidence. DISTRICT results are labelled approximate. Current-location permission and one-shot location support are implemented but were not exercised in emulator verification.
- **Verified:** final `assembleDebug testDebugUnitTest connectedDebugAndroidTest` passed (20 JVM tests and all 8 emulator tests), including the selector and ranking-label checks. Unit coverage includes Haversine, ranking, stale filtering, radius, missing coordinates, most-mandis variety/grade selection, and rate crossover direction. The screenshot uses a test-entered rate of ₹1/quintal/km solely to exercise the calculation; it is not a recommended rate. Fresh screenshots: [Best mandi](docs/screenshots/best-mandi-stage3-confirmed.png), [grade/outlier comparison](docs/screenshots/compare-grade-outlier-stage3.png).
- Backend profile sync and current-location permission flow were not verified end to end. Stage 4 is completed below; no further geocoding was done.

## Stage 4 — sell / hold signal — 2026-12-17

- Commodity detail compares the current report only with the same mandi + commodity + variety + grade + unit. In addition to 14 distinct dates overall, at least 5 exact-key reports must fall in the latest 30-day window. Thresholds are named constants in `SellSignalLogic.kt`: above +5% says “Good time to sell”, below −5% suggests waiting if storage is possible, and the middle band says the price is near its average. A deviation greater than 25% in either direction shows “Unusual move, check grade or source” instead of sell/hold advice.
- A 14-report simple moving average provides the 7-day estimate. The estimate and MAE are both withheld until at least 5 backtest points are available from the trailing seven days; MAE is calculated from eligible exact-key reports and displayed with its point count. Fewer than 5 exact-key reports in 30 days (or fewer than 14 report dates overall) shows “Not enough history yet”.
- Today cards append only a short arrow phrase. Commodity detail uses the existing card style for the full signal and forecast text. Best mandi's initial transport-rate value is now Rs 0.25 per quintal per km and the field keeps its “assumption” label; previously saved nonblank values continue to load.
- Also corrected Compare's crop market choices to include mandis with historical rows, so a saved market remains selectable even when it did not report on the latest statewide date.
- **Verified:** `assembleDebug testDebugUnitTest` passed (27 unit tests); the focused Best mandi/detail emulator test passed and produced the fresh screenshot. Tests cover exact-key 30-day averaging, minimum five reports, ±5% and 25% thresholds, moving-average estimate, five-point MAE gate, and insufficient history. Screenshot: [signal rule fix](docs/screenshots/sell-signal-stage4-fix.png).
- Notebook attachment review found only an overview of descriptive analytics and an empty output file; the repository has no Stage 5 specification. Stage 5 remains pending user definition. No geocoding work was performed.
