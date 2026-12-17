# MAD concepts used in the simple app

The supplied screenshot listed Android course topics. This version keeps the concepts that fit the requested four-screen product without adding demo-only workflows.

| Concept | Where it appears | Quick demo |
|---|---|---|
| XML layouts and ViewBinding | `activity_intro.xml`, `activity_main.xml`, `ActivityIntroBinding`, `ActivityMainBinding` | Show the welcome XML and main shell bindings. |
| Button click listener | Welcome CTA and Profile save in `OnboardingActivity.kt` / `MainActivity.kt` | Tap Explore markets, then save a profile. |
| Explicit Intent | Welcome → main screen in `OnboardingActivity.kt` | Tap Explore markets. |
| Activity and Fragment | `OnboardingActivity`, `MainActivity`, `MainTabFragment` | Open the main page and move between tab fragments. |
| Bottom navigation | `bottom_nav.xml` and `MainActivity.kt` | Switch Today, Find mandi, Compare dates, and Profile. |
| AutoCompleteTextView | Crop search in Find mandi | Type “tom” and choose Tomato. |
| Spinner | Preferred crop selector in Profile | Choose a crop and save. |
| SharedPreferences | Profile name, district, preferred crop | Save details, leave the tab, return and see them retained. |
| Room / SQLite | `Mandi` and `PriceRecord` entities in `data/db/` | Review the Room entities and local price seed. |

Features removed from the simplified product—CSV import, maps, notifications, camera reports, charts and alert controls—are intentionally not presented as demos.
