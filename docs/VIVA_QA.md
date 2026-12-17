# Viva questions and answers

1. **What does Crop Compass do?** It searches reported Karnataka mandi prices, compares prices across selected report dates, and stores a few profile details.
2. **How does the first button move to the app?** It starts `MainActivity` using an explicit Android Intent.
3. **Where do the prices come from?** From AGMARKNET through the India Data Portal current extract and the official data.gov.in Variety-wise Daily Market Prices historical resource. See `docs/DATASETS.md` for sources and the offline build method.
4. **How many tabs are there?** Four: Today, Find mandi, Compare dates, and Profile.
5. **How does crop search work?** An AutoCompleteTextView provides crop suggestions and filters the market list.
6. **How is the best mandi selected?** Markets are sorted by the modal price stored for the selected crop.
7. **What does Compare dates help a farmer do?** It compares reported min/modal/max prices and modal-price history between two available report dates, helping the farmer assess price direction before selling.
8. **Does the comparison show live prices or forecasts?** No. It uses reported prices in Room, including the bundled offline extract and fetched reports; it does not forecast prices. Missing dates remain gaps.
9. **Where is profile data saved?** SharedPreferences on the current device.
10. **What does Room store?** Karnataka mandi names and districts plus dated price rows, including variety, original price unit, and source record ID.
11. **Which languages are used?** Kotlin for app logic and Android XML for layout resources.
12. **What is the app ID?** `com.cropcompass.app`.
13. **What Android version is required?** API 24 or newer.
14. **Is user data sent to a server?** No. There is no backend or cloud sync in this demo.
15. **How many crop names are searchable?** The offline Karnataka snapshot currently contains 154 commodity names; online refreshes may add names returned by the price API.
16. **Does it require internet?** No, not for the included screens and bundled dataset.
17. **How do you build the APK?** Run `./gradlew assembleDebug` with Android SDK configured.
