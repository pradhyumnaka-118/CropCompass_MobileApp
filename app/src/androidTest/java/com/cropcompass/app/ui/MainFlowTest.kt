package com.cropcompass.app.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.clearText
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.isSelected
import androidx.test.espresso.matcher.ViewMatchers.withHint
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.cropcompass.app.R
import com.cropcompass.app.data.db.CropDatabase
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class MainFlowTest {
    @Test fun signedInAccountPersistsUntilLogout() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val api = com.cropcompass.app.data.AccountApi
        val prefs = context.getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE)
        val oldName = prefs.getString("name", "")
        val oldEmail = prefs.getString("account-email", "")
        val email = "profile-${System.currentTimeMillis()}@example.test"
        val password = "UiTestPassword42"
        api.clearSession(context)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                waitForKarnatakaSeed()
                onView(withId(R.id.nav_profile)).perform(selectTab())
                waitForProfileChoices(scenario)
                fun press(label: String) {
                    onView(allOf(withText(label), isAssignableFrom(com.google.android.material.button.MaterialButton::class.java))).perform(click())
                    Thread.sleep(500) // Allow the dialog/navigation transition to finish before the next action.
                }
                press("Sign up")
                onView(withHint("Your name")).perform(clearText(), typeText("Test Farmer"), closeSoftKeyboard())
                onView(withHint("Email address")).perform(clearText(), typeText(email), closeSoftKeyboard())
                onView(withHint("Password (8+ characters)")).perform(typeText(password), closeSoftKeyboard())
                press("Sign up")
                waitForVisibleText("Test Farmer")
                waitForVisibleText("Synced")
                onView(withText("Log in")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
                onView(withText("Sign up")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
                val token = api.token(context)
                assertTrue(!token.isNullOrBlank())
                val switchAttempt = runBlocking { runCatching { api.logIn(context, com.cropcompass.app.data.AccountRequest("another@example.test", password)) } }
                assertTrue(switchAttempt.exceptionOrNull() is IllegalStateException)
                assertEquals(token, api.token(context))
                scenario.recreate()
                onView(withId(R.id.nav_profile)).perform(selectTab())
                waitForVisibleText("Test Farmer")
                assertEquals(token, api.token(context))
                Thread.sleep(3000) // Wait for account-action toasts before the presentation screenshot.
                saveScreenshot("profile-signed-in-account.png")
                press("Log out")
                waitForVisibleText("Your profile")
                press("Sign up")
                onView(withHint("Your name")).perform(clearText(), typeText("Second Farmer"), closeSoftKeyboard())
                onView(withHint("Email address")).perform(clearText(), typeText("second-$email"), closeSoftKeyboard())
                onView(withHint("Password (8+ characters)")).perform(typeText(password), closeSoftKeyboard())
                press("Sign up")
                waitForVisibleText("Second Farmer")
                waitForVisibleText("Synced")
                press("Log out")
                waitForVisibleText("Your profile")
                assertEquals(null, api.token(context))
                press("Log in")
                onView(withHint("Email address")).perform(clearText(), typeText(email), closeSoftKeyboard())
                onView(withHint("Password")).perform(typeText(password), closeSoftKeyboard())
                press("Log in")
                waitForVisibleText("Test Farmer")
                press("Log out")
                waitForVisibleText("Your profile")
            }
        } finally {
            api.clearSession(context)
            prefs.edit().putString("name", oldName).putString("account-email", oldEmail).commit()
        }
    }

    @Test fun profileKeepsAccountFieldsInSeparateDialogs() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForKarnatakaSeed()
            onView(withId(R.id.nav_profile)).perform(selectTab())
            waitForVisibleText("Your profile")
            waitForProfileChoices(scenario)
            Thread.sleep(3000) // Avoid capturing transient account-action toasts from the preceding test.
            onView(withHint("Email address")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
            onView(withHint("Your name")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
            onView(withHint("Password (8+ characters)")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
            saveScreenshot("profile-simplified-default.png")
            val loginButton = allOf(withText("Log in"), isAssignableFrom(com.google.android.material.button.MaterialButton::class.java))
            onView(loginButton).perform(click())
            onView(withHint("Email address")).check(matches(isDisplayed()))
            onView(withHint("Password")).check(matches(isDisplayed()))
            onView(withHint("Your name")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
            Thread.sleep(400) // Let the Material dialog's entrance animation finish for capture.
            saveScreenshot("profile-login-dialog.png")
            onView(withText("Cancel")).perform(click())
            val signupButton = allOf(withText("Sign up"), isAssignableFrom(com.google.android.material.button.MaterialButton::class.java))
            onView(signupButton).perform(click())
            onView(withHint("Your name")).check(matches(isDisplayed()))
            onView(withHint("Email address")).check(matches(isDisplayed()))
            onView(withHint("Password (8+ characters)")).check(matches(isDisplayed()))
            onView(withText("Passwords are stored as salted hashes by the account service.")).check(matches(isDisplayed()))
            Thread.sleep(400)
            saveScreenshot("profile-signup-dialog.png")
            onView(withText("Cancel")).perform(click())
            onView(withHint("Email address")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
        }
    }

    private fun selectTab() = object : androidx.test.espresso.ViewAction {
        override fun getDescription() = "Select the visible bottom navigation item"
        override fun getConstraints(): org.hamcrest.Matcher<android.view.View> = allOf(isDisplayed(), isEnabled())
        override fun perform(controller: androidx.test.espresso.UiController, view: android.view.View) {
            view.performClick()
            controller.loopMainThreadUntilIdle()
        }
    }

    @Test fun coldLaunchAndRepeatedTabNavigationKeepContentVisible() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE).edit()
            .putString("mandi", "All Karnataka mandis").remove("district").remove("crop").apply()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForVisibleText("Latest prices")
            waitForVisibleButton("Choose your mandi")
            repeat(3) {
                onView(withId(R.id.nav_best)).perform(selectTab())
                onView(withId(R.id.nav_profile)).perform(selectTab())
                onView(withId(R.id.nav_analytics)).perform(selectTab())
                dismissInitialDatePicker()
                onView(withId(R.id.nav_home)).perform(selectTab())
                waitForVisibleText("Latest prices")
            }
            assertEquals(null, context.getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE).getString("mandi", null))
            scenario.recreate()
            waitForVisibleText("Latest prices")
            waitForVisibleButton("Choose your mandi")
            waitForVisibleTextContaining("Search Find mandi for all")
            onView(withText("Latest prices")).perform(scrollTo())
            saveScreenshot("today-startup-smoothness-fix.png")
        }
    }

    @Test fun tabsShowTheFourSimpleSections() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE).edit()
            .remove("mandi").remove("district").remove("crop").apply()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            onView(withId(R.id.nav_best)).check(matches(isDisplayed()))
            onView(withId(R.id.nav_profile)).check(matches(isDisplayed()))
            waitForVisibleButton("Choose your mandi")
            onView(withText("Latest prices")).check(matches(isDisplayed()))
            onView(withId(R.id.nav_best)).perform(selectTab())
            onView(withText("Find a mandi")).check(matches(isDisplayed()))
            onView(withHint("Search crops")).perform(typeText("Rice"))
            waitForVisibleText("Best listed price · Rice")
            onView(withId(R.id.nav_analytics)).perform(selectTab())
            dismissInitialDatePicker()
            onView(withText("Compare dates")).check(matches(isDisplayed()))
            onView(withText("Search")).perform(click())
            waitForVisibleTextContaining("Date A ·")
            saveCompareScreenshot()
            onView(withText("Commodity")).check(matches(isDisplayed()))
            onView(withId(R.id.nav_profile)).perform(selectTab())
            onView(withText("Your profile")).check(matches(isDisplayed()))
        }
    }

    @Test fun homeAndPricesExposeDateComparison() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            waitForVisibleButton("Compare dates")
            onView(withText("Compare dates")).check(matches(isDisplayed()))
            onView(withText("Open prices list")).perform(click())
            val moreMarkets = allOf(withText(org.hamcrest.Matchers.startsWith("Show more (")), isAssignableFrom(com.google.android.material.button.MaterialButton::class.java))
            val moreDeadline = System.currentTimeMillis() + 20_000
            while (true) {
                try { onView(moreMarkets).perform(scrollTo(), click()); break }
                catch (error: Exception) {
                    if (System.currentTimeMillis() >= moreDeadline) throw error
                    Thread.sleep(100)
                }
            }
            onView(isAssignableFrom(android.widget.ScrollView::class.java)).perform(object : androidx.test.espresso.ViewAction {
                override fun getDescription() = "Return the expanded price list to its top without a fling"
                override fun getConstraints(): org.hamcrest.Matcher<android.view.View> = isDisplayed()
                override fun perform(controller: androidx.test.espresso.UiController, view: android.view.View) {
                    (view as android.widget.ScrollView).fling(0)
                    controller.loopMainThreadForAtLeast(300)
                    view.scrollTo(0, 0)
                    controller.loopMainThreadForAtLeast(300)
                }
            })
            onView(withText("Compare dates")).check(matches(isDisplayed()))
            onView(withText("Compare dates")).perform(click())
            dismissInitialDatePicker()
            onView(withText("Compare dates")).check(matches(isDisplayed()))
            onView(withText("Search")).perform(click())
            waitForVisibleTextContaining("Date A ·")
        }
    }

    @Test fun welcomeButtonUsesAnIntentToOpenMarketTabs() {
        ActivityScenario.launch(OnboardingActivity::class.java).use {
            onView(withText("Crop Compass")).check(matches(isDisplayed()))
            onView(withId(R.id.startButton)).perform(click())
            waitForKarnatakaSeed()
            onView(withId(R.id.nav_best)).check(matches(isDisplayed()))
            onView(withId(R.id.nav_profile)).check(matches(isDisplayed()))
        }
    }

    @Test fun profileUsesRoomChoicesAndPersonalizesTodayAndCropSearch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE).edit()
            .remove("district").remove("mandi").remove("crop").remove("name").apply()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForKarnatakaSeed()
            onView(withId(R.id.nav_profile)).perform(selectTab())
            onView(withText("Your profile")).check(matches(isDisplayed()))
            onView(withText("District")).check(matches(isDisplayed()))
            onView(withText("Mandi")).check(matches(isDisplayed()))
            onView(withText("Preferred crop")).check(matches(isDisplayed()))
            waitForProfileChoices(scenario)
            saveScreenshot("profile-stage2-final.png")
            onView(withText("Save preferences")).perform(scrollTo(), click())
            waitForVisibleTextContaining("Your mandi:")
            onView(withId(R.id.nav_home)).check(matches(isSelected()))
            val savedProfile = context.getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE)
            val savedMandi = savedProfile.getString("mandi", null) ?: error("Profile mandi was not saved")
            val savedDistrict = savedProfile.getString("district", null) ?: error("Profile district was not saved")
            val dao = CropDatabase.get(context).dao()
            val reportDate = runBlocking {
                val market = dao.mandis().first { it.name == savedMandi && it.district == savedDistrict }
                dao.latestDateForMandi(market.id) ?: error("Saved mandi has no report date")
            }
            onView(withText("Your mandi's latest report: $reportDate")).check(matches(isDisplayed()))
            Thread.sleep(2200)
            saveScreenshot("today-prestage3-final.png")
            onView(withText("Older reports")).perform(scrollTo()).check(matches(isDisplayed()))
            onView(withId(R.id.nav_best)).perform(selectTab())
            val preferredCrop = savedProfile
                .getString("crop", null) ?: error("Profile crop was not saved")
            waitForVisibleText("Best listed price · $preferredCrop")
            onView(withHint("Search crops")).check(matches(isDisplayed()))
            onView(withHint("Search crops")).check(matches(withText(preferredCrop)))
            savedProfile.edit()
                .remove("district").remove("mandi").remove("crop").remove("name").apply()
        }
    }

    @Test fun bestMandiExplainsMissingFreshCashewReports() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch(MainActivity::class.java).use { waitForKarnatakaSeed() }
        val profile = context.getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE)
        profile.edit().putString("crop", "Cashewnuts").remove("mandi").remove("district").apply()
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                waitForKarnatakaSeed()
                onView(withId(R.id.nav_best)).perform(selectTab())
                waitForVisibleButton("Best mandi for me")
                onView(allOf(withText("Best mandi for me"), isAssignableFrom(com.google.android.material.button.MaterialButton::class.java)))
                    .perform(scrollTo(), click())
                waitForVisibleTextContaining("Fresh net-income ranking is unavailable")
                val latestDate = runBlocking { CropDatabase.get(context).dao().comparisonHistory("Cashewnuts", null).maxOf { row -> row.date } }
                waitForVisibleText("$latestDate · stale, excluded from ranking")
                saveScreenshot("best-mandi-cashew-freshness-fix.png")
            }
        } finally { profile.edit().remove("crop").apply() }
    }

    @Test fun bestMandiScreenCalculatesTransportAdjustedNetIncome() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch(MainActivity::class.java).use { waitForKarnatakaSeed() }
        val profile = context.getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE)
        profile.edit().remove("mandi").remove("district").remove("crop").apply()
        val dao = CropDatabase.get(context).dao()
        var selectedMandi: com.cropcompass.app.data.db.Mandi? = null
        var selectedCrop: String? = null
        runBlocking {
            val mandis = dao.mandis().filter { it.lat != null && it.lng != null }
            for (market in mandis) {
                val cropReport = dao.latestPricesAtMandi(market.id).firstOrNull {
                    it.priceUnit == "Rs./Quintal" && CropCommodityFilter.crops(listOf(it.commodity)).isNotEmpty() &&
                        ReportAge.days(it.date) <= 7
                }
                if (cropReport != null) {
                    selectedMandi = market
                    selectedCrop = cropReport.commodity
                    break
                }
            }
        }
        val market = selectedMandi ?: error("No current crop report with coordinates was available in Room")
        val crop = selectedCrop ?: error("No crop was selected for the transport estimate")
        profile.edit().putString("mandi", market.name).putString("district", market.district).putString("crop", crop).apply()

        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                waitForKarnatakaSeed()
                onView(withId(R.id.nav_best)).perform(selectTab())
                val bestButton = allOf(
                    withText("Best mandi for me"),
                    isAssignableFrom(com.google.android.material.button.MaterialButton::class.java)
                )
                waitForVisibleButton("Best mandi for me")
                onView(bestButton).perform(scrollTo(), click())
                onView(withText("Best mandi for me")).check(matches(isDisplayed()))
                onView(withText("Variety / Grade")).check(matches(isDisplayed()))
                onView(withHint("Quantity in quintals")).check(matches(withText("10")))
                onView(withHint("Enter assumed transport rate")).check(matches(withText("0.25")))
                onView(withHint("Enter assumed transport rate")).perform(scrollTo(), click(), clearText(), typeText("1"))
                onView(withHint("Enter assumed transport rate")).perform(closeSoftKeyboard())
                waitForVisibleButton("Calculate net income")
                onView(withText("Calculate net income")).perform(scrollTo(), click())
                waitForVisibleTextContaining("Best net income")
                waitForVisibleTextContaining("Ranking ·")
                val expectedBest = runBlocking {
                    val current = groupPriceRowsByAge(dao.comparisonHistory(crop, null).filter { row -> row.priceUnit == "Rs./Quintal" }, System.currentTimeMillis()).current
                    val selection = mostReportedVarietyGrade(current)!!
                    val markets = dao.mandis().associateBy { row -> row.id }
                    rankNetIncome(latestRowsForVarietyGrade(current, selection).mapNotNull { row ->
                        markets[row.mandiId]?.let { mandi -> buildMandiOffer(mandi, coordinatesFor(market)!!, row, 10.0, 1.0) }
                    }).first()
                }
                waitForVisibleText("Net ₹${kotlin.math.round(expectedBest.netIncome).toInt()} for 10 quintals")
                saveScreenshot("best-mandi-net-income-fix.png")
                val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
                listOf("android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION").forEach { permission ->
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(
                        automation.executeShellCommand("pm grant ${context.packageName} $permission")
                    ).use { stream -> stream.readBytes() }
                }
                onView(withText("Use current location")).perform(scrollTo(), click())
                val locationStatus = withText(org.hamcrest.Matchers.anyOf(
                    containsString("Device location is outside the supported Karnataka area"),
                    containsString("Origin · current location (")
                ))
                val locationDeadline = System.currentTimeMillis() + 25_000
                while (true) {
                    try { onView(locationStatus).perform(scrollTo()).check(matches(isDisplayed())); break }
                    catch (error: Exception) {
                        if (System.currentTimeMillis() >= locationDeadline) throw error
                        Thread.sleep(100)
                    }
                }
                onView(withText("Calculate net income")).perform(scrollTo(), click())
                waitForVisibleTextContaining("Ranking ·")
                onView(locationStatus).perform(scrollTo())
                saveScreenshot("best-mandi-location-fix.png")
                onView(withId(R.id.nav_best)).perform(selectTab())
                waitForVisibleTextContaining("Best listed price · $crop")
                onView(withId(R.id.nav_home)).perform(selectTab())
                waitForVisibleTextContaining("Your mandi:")
                waitForVisibleText(crop)
                saveScreenshot("today-stage4-sell-signal.png")
                onView(withText(crop)).perform(scrollTo(), click())
                waitForVisibleText("Commodity detail")
                waitForVisibleText("Sell / hold signal")
                saveScreenshot("sell-signal-stage4-fix.png")
            }
        } finally {
            profile.edit().remove("mandi").remove("district").remove("crop")
                .remove("transport-rate-rs-per-quintal-km").apply()
        }
    }

    @Test fun compareFiltersCropsBySubstring() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            onView(withId(R.id.nav_analytics)).perform(selectTab())
            dismissInitialDatePicker()
            waitForVisibleButton("Search")
            onView(withText("Today vs yesterday")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
            onView(withContentDescription("Choose commodity")).perform(click())
            onView(withHint("Search crops")).perform(typeText("angO"), closeSoftKeyboard())
            onView(withText("Mango")).perform(click())
            onView(withContentDescription("Choose commodity")).check(matches(withText("Mango")))
        }
    }

    @Test fun compareDatesKeepsGradeAndFlagsTheReportedMinOutlier() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val profile = context.getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE)
        profile.edit().putString("mandi", "Laxmeshwar APMC").putString("district", "Gadag")
            .putString("crop", "Alasande Gram").apply()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            onView(withId(R.id.nav_analytics)).perform(selectTab())
            dismissInitialDatePicker()
            onView(withContentDescription("Mandi selector")).perform(click())
            waitForVisibleText("Laxmeshwar APMC")
            onView(withText("Laxmeshwar APMC")).perform(click())
            onView(withText("Search")).perform(scrollTo(), click())
            onView(withText("Laxmeshwar APMC · Alasande Gram · Grade: Small")).perform(scrollTo()).check(matches(isDisplayed()))
            onView(withText("Unusual min reported")).perform(scrollTo()).check(matches(isDisplayed()))
            onView(withText("₹11149 / quintal")).perform(scrollTo()).check(matches(isDisplayed()))
            saveScreenshot("compare-grade-outlier-stage3.png")
        }
        profile.edit().remove("mandi").remove("district").remove("crop").apply()
    }

    @Test fun bundledSeedContainsOnlyKarnatakaAndAllSourceRows() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            onView(withText("Latest prices")).check(matches(isDisplayed()))
            val dao = CropDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext).dao()
            runBlocking {
                val mandis = dao.mandis()
                assertTrue("complete bundled seed should be present in Room", dao.priceCount() >= 289730)
                assertTrue("bundled commodity list should remain present", dao.commodities().size >= 138)
                assertTrue("bundled mandis should remain present", mandis.size >= 160)
                assertTrue("bundled district coverage should remain present", mandis.map { it.district }.distinct().size >= 31)
                assertTrue(mandis.all { it.state == "Karnataka" })
                assertTrue("latest price query returned no rows", dao.latestPriceRows().isNotEmpty())
                assertTrue("rice mandi query returned no rows", dao.latestPricesForCommodities(listOf("Rice")).isNotEmpty())
                assertTrue("arrival query returned no rows", dao.arrivalsByCommodity().isNotEmpty())
                assertTrue("bundled source grades should be stored in Room", dao.prices().any { it.grade.isNotBlank() })
            }
        }
    }

    @Test fun roomHistoryAuditAndQuickDateWindowsUseRealReports() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            val dao = CropDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext).dao()
            runBlocking {
                val rows = dao.prices()
                val dates = rows.map { it.date }.distinct().sorted()
                assertTrue("Room should retain the complete grade-aware bundled seed", rows.size >= 289730)
                val mandis = dao.mandis()
                val marketsWithPrices = rows.map { it.mandiId }.toSet()
                val missingDates = dates.first().let { first ->
                    val calendar = Calendar.getInstance().apply { time = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(first)!! }
                    val bundledEnd = "2026-12-14"
                    val end = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(minOf(dates.last(), bundledEnd))!!
                    val present = dates.toHashSet()
                    buildList {
                        while (calendar.time.before(end)) {
                            calendar.add(Calendar.DAY_OF_YEAR, 1)
                            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
                            if (date !in present) add(date)
                        }
                    }
                }
                val mandiWithoutRows = mandis.filter { it.id !in marketsWithPrices }.map { "${it.name} (${it.district})" }
                assertTrue("Room has missing statewide report dates: ${missingDates.joinToString()}", missingDates.isEmpty())
                assertTrue("Room mandis have no price records: ${mandiWithoutRows.joinToString()}", mandiWithoutRows.isEmpty())
                println("ROOM_HISTORY_AUDIT count=${rows.size} dates=${dates.first()}..${dates.last()} distinctDates=${dates.size} missingDates=${missingDates.joinToString()} mandis=${mandis.size} mandisWithoutRows=${mandiWithoutRows.size}")
                mandiWithoutRows.chunked(15).forEachIndexed { index, batch -> println("ROOM_EMPTY_MANDIS_${index + 1}: ${batch.joinToString()}") }

                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val allRowsByCrop = rows.groupBy { it.commodity }
                listOf(7, 30, 182, 365).forEach { daysAgo ->
                    val requested = Calendar.getInstance().apply {
                        time = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(today)!!
                        add(Calendar.DAY_OF_YEAR, -daysAgo)
                    }.let { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(it.time) }
                    val matching = allRowsByCrop.entries.firstNotNullOfOrNull { (crop, cropRows) ->
                        val datesForCrop = cropRows.map { it.date }.distinct().sorted()
                        val firstDate = nearestEarlierDate(datesForCrop, requested) ?: return@firstNotNullOfOrNull null
                        val lastDate = nearestEarlierDate(datesForCrop, today) ?: return@firstNotNullOfOrNull null
                        val comparable = varietiesWithReportsOnBothDates(
                            cropRows.filter { it.date == firstDate }, cropRows.filter { it.date == lastDate }
                        )
                        if (comparable.isEmpty()) null else Triple(crop, firstDate, lastDate)
                    }
                    assertTrue("${daysAgo}-day chip has no real same-mandi variety comparison", matching != null)
                    val match = matching ?: error("No matching reports found for the ${daysAgo}-day chip")
                    println("ROOM_QUICK_WINDOW days=$daysAgo requested=$requested crop=${match.first} selected=${match.second}..${match.third}")
                }
                val allMandisAndDates = dates.first() to dates.last()
                assertEquals("2025-10-27", allMandisAndDates.first)
                assertTrue("live rows should not shorten bundled coverage", allMandisAndDates.second >= "2026-12-14")
            }
            onView(withId(R.id.nav_profile)).perform(selectTab())
            onView(withContentDescription("Settings · Data & refresh")).perform(click())
            waitForVisibleTextContaining("Stored history ·")
            val storedCount = runBlocking { dao.priceCount() }
            onView(withText(containsString("Stored history · ${String.format(Locale.US, "%,d", storedCount)} reports ·"))).check(matches(isDisplayed()))
        }
    }

    private fun waitForKarnatakaSeed() = runBlocking {
        val dao = CropDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext).dao()
        val prefs = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("crop-compass-profile", android.content.Context.MODE_PRIVATE)
        InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("crop-compass-live-data", android.content.Context.MODE_PRIVATE)
            .edit().putLong("refreshed-at", System.currentTimeMillis()).apply()
        withTimeout(180000) {
            while (prefs.getInt("dataset-version", 0) < 5 || prefs.getInt("mandi-coordinates-version", 0) < 2 || dao.priceCount() < 289730) delay(250)
        }
        // Seed completion precedes the UI transaction that replaces preparation content.
        waitForVisibleButton("Compare dates")
    }

    private fun waitForProfileChoices(scenario: ActivityScenario<MainActivity>) {
        val deadline = System.currentTimeMillis() + 20000
        while (System.currentTimeMillis() < deadline) {
            var ready = false
            scenario.onActivity { activity ->
                val root = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
                val district = root.findViewWithTag("profile-district") as? android.widget.Spinner
                val mandi = root.findViewWithTag("profile-mandi") as? android.widget.Spinner
                ready = district?.adapter?.count?.let { it > 0 } == true && mandi?.adapter?.count?.let { it > 0 } == true
            }
            if (ready) return
            Thread.sleep(100)
        }
        throw AssertionError("Room-backed profile choices did not load")
    }

    private fun waitForVisibleText(value: String) {
        val deadline = System.currentTimeMillis() + 15000
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(withText(value)).check(matches(isDisplayed()))
                return
            } catch (_: Exception) {
                Thread.sleep(100)
            }
        }
        onView(withText(value)).check(matches(isDisplayed()))
    }

    private fun waitForVisibleButton(value: String) {
        val matcher = allOf(withText(value), isAssignableFrom(com.google.android.material.button.MaterialButton::class.java))
        val deadline = System.currentTimeMillis() + 20000
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(matcher).check(matches(allOf(isDisplayed(), isEnabled())))
                return
            } catch (_: Exception) {
                Thread.sleep(100)
            }
        }
        onView(matcher).check(matches(allOf(isDisplayed(), isEnabled())))
    }

    private fun dismissInitialDatePicker() {
        repeat(10) {
            try {
                onView(withText("Cancel")).check(matches(isDisplayed()))
                onView(withText("Cancel")).perform(click())
                waitForVisibleButton("Search")
                return
            } catch (_: Exception) {
                try {
                    onView(withText("Search")).check(matches(isDisplayed()))
                    waitForVisibleButton("Search")
                    return
                } catch (_: Exception) {
                    Thread.sleep(200)
                }
            }
        }
        onView(withText("Search")).check(matches(isDisplayed()))
    }

    private fun waitForVisibleTextContaining(value: String) {
        val matcher = allOf(
            withText(containsString(value)),
            not(isAssignableFrom(com.google.android.material.button.MaterialButton::class.java))
        )
        val deadline = System.currentTimeMillis() + 20000
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(matcher).perform(scrollTo()).check(matches(isDisplayed()))
                return
            } catch (_: Exception) {
                Thread.sleep(150)
            }
        }
        onView(matcher).perform(scrollTo()).check(matches(isDisplayed()))
    }

    private fun saveCompareScreenshot() {
        saveScreenshot("compare-dates-stage1.png")
    }

    private fun saveScreenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        FileOutputStream(File(context.filesDir, name)).use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CropCompass")
        }
        val uri = context.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create emulator screenshot in shared Pictures")
        context.contentResolver.openOutputStream(uri).use { output ->
            checkNotNull(output) { "Could not open emulator screenshot output" }
                .also { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
