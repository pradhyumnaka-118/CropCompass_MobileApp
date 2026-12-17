# Viva questions and answers

1. **What does Crop Compass do?** It searches reported Karnataka mandi prices, compares reports over time, and personalises Today and crop search using a farmer's saved mandi and preferred crop. Transport-adjusted recommendations and sell/hold signals are planned later stages.
2. **How does the first button move to the app?** It starts `MainActivity` using an explicit Android Intent.
3. **Where do the prices come from?** From AGMARKNET through the India Data Portal current extract and the official data.gov.in Variety-wise Daily Market Prices historical resource. See `docs/DATASETS.md` for sources and the offline build method.
4. **How many tabs are there?** Four: Today, Find mandi, Compare dates, and Profile.
5. **How does crop search work?** An AutoCompleteTextView provides crop suggestions and filters the market list.
6. **How is the best mandi selected?** Markets are sorted by the modal price stored for the selected crop.
7. **What does Compare dates help a farmer do?** It compares reported min/modal/max prices for the same mandi, commodity, variety, and unit across two dates. Statewide comparisons use one selected variety and aggregate rows per mandi before ranking.
8. **Does the comparison show live prices or forecasts?** No. It uses reported prices in Room, including bundled and fetched reports; it does not forecast prices. Missing dates remain gaps. The current Room schema does not store grade, so grade-level matching cannot be guaranteed.
9. **How is a profile stored?** District, mandi, and preferred crop are selected from Room-backed data and saved locally. Signed-in profiles also sync to the account API; guest and offline use retain local preferences. The name is optional.
10. **What does Room store?** Karnataka mandi names and districts plus dated price rows, including variety, original price unit, and source record ID.
11. **Which languages are used?** Kotlin for app logic and Android XML for layout resources.
12. **What is the app ID?** `com.cropcompass.app`.
13. **What Android version is required?** API 24 or newer.
14. **Is profile data sent to a server?** When signed in, the profile (name, district, mandi, preferred crop) syncs to the account API. Guest and offline profile use stays on the device. Passwords are stored as salted bcrypt hashes by the backend.
15. **How many crop names are searchable?** The offline Karnataka snapshot currently contains 154 commodity names; online refreshes may add names returned by the price API.
16. **Does it require internet?** No, not for the included screens and bundled dataset.
17. **How do you build the APK?** Run `./gradlew assembleDebug` with Android SDK configured.
18. **What history is actually available in Room?** The completed seed has 289,649 Karnataka price rows across 414 consecutive statewide dates, 27 October 2025–14 December 2026. All 282 Room mandis have at least one row. The 7-day, 30-day, 6-month, and 1-year comparisons each found real same-mandi, same-variety reports; individual crop/mandi coverage still varies.
19. **How will “best mandi” account for transport?** In a later stage, estimated net proceeds are `modal price × quantity − estimated road distance × assumed transport rate × quantity`. Modal prices are reported values; distance is estimated and the transport rate is an assumption. This is not implemented in Stage 2 or a guaranteed sale price.
20. **What does the planned sell/hold signal mean?** It will compare the same mandi, crop, and variety's current modal price against its 30-day average: above +5%, within ±5%, or below −5%. A simple 7-day estimate will show its backtest MAE and say “Estimate, not advice”; fewer than 14 days of history means no numeric signal. It is a limited historical indicator, not financial advice or a certainty.
