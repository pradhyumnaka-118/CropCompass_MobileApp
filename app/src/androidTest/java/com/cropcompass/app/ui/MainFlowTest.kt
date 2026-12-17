package com.cropcompass.app.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isSelected
import androidx.test.espresso.matcher.ViewMatchers.withHint
import androidx.test.espresso.matcher.ViewMatchers.withId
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
    @Test fun tabsShowTheFourSimpleSections() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            onView(withId(R.id.nav_best)).check(matches(isDisplayed()))
            onView(withId(R.id.nav_profile)).check(matches(isDisplayed()))
            onView(withText("Choose your mandi")).check(matches(isDisplayed()))
            onView(withText("Latest prices")).check(matches(isDisplayed()))
            onView(withId(R.id.nav_best)).perform(click())
            onView(withText("Find a mandi")).check(matches(isDisplayed()))
            onView(withHint("Search crops")).perform(typeText("Rice"))
            waitForVisibleText("Best listed price · Rice")
            onView(withId(R.id.nav_analytics)).perform(click())
            dismissInitialDatePicker()
            onView(withText("Compare dates")).check(matches(isDisplayed()))
            onView(withText("Search")).perform(click())
            waitForVisibleTextContaining("Date A ·")
            saveCompareScreenshot()
            onView(withText("Commodity")).check(matches(isDisplayed()))
            onView(withId(R.id.nav_profile)).perform(click())
            onView(withText("Your profile")).check(matches(isDisplayed()))
        }
    }

    @Test fun homeAndPricesExposeDateComparison() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            onView(withText("Compare dates")).check(matches(isDisplayed()))
            onView(withText("Open prices list")).perform(click())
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
            onView(withId(R.id.nav_profile)).perform(click())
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
            onView(withId(R.id.nav_best)).perform(click())
            val preferredCrop = savedProfile
                .getString("crop", null) ?: error("Profile crop was not saved")
            onView(withHint("Search crops")).check(matches(isDisplayed()))
            onView(withHint("Search crops")).check(matches(withText(preferredCrop)))
            savedProfile.edit()
                .remove("district").remove("mandi").remove("crop").remove("name").apply()
        }
    }

    @Test fun bundledSeedContainsOnlyKarnatakaAndAllSourceRows() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            onView(withText("Latest prices")).check(matches(isDisplayed()))
            val dao = CropDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext).dao()
            runBlocking {
                val mandis = dao.mandis()
                assertTrue("complete bundled seed should be present in Room", dao.priceCount() >= 289649)
                assertTrue("bundled commodity list should remain present", dao.commodities().size >= 138)
                assertTrue("bundled mandis should remain present", mandis.size >= 160)
                assertTrue("bundled district coverage should remain present", mandis.map { it.district }.distinct().size >= 31)
                assertTrue(mandis.all { it.state == "Karnataka" })
                assertTrue("latest price query returned no rows", dao.latestPriceRows().isNotEmpty())
                assertTrue("rice mandi query returned no rows", dao.latestPricesForCommodities(listOf("Rice")).isNotEmpty())
                assertTrue("arrival query returned no rows", dao.arrivalsByCommodity().isNotEmpty())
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
                assertTrue("Room should retain the complete bundled seed", rows.size >= 289649)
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
            onView(withId(R.id.nav_profile)).perform(click())
            onView(withText("Settings · Data & refresh")).perform(click())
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
            while (prefs.getInt("dataset-version", 0) < 4 || dao.priceCount() < 289649) delay(250)
        }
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

    private fun dismissInitialDatePicker() {
        repeat(10) {
            try {
                onView(withText("Cancel")).check(matches(isDisplayed()))
                onView(withText("Cancel")).perform(click())
                return
            } catch (_: Exception) {
                try {
                    onView(withText("Search")).check(matches(isDisplayed()))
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
    }
}
