package com.cropcompass.app.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withHint
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.cropcompass.app.R
import com.cropcompass.app.data.db.CropDatabase
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.hamcrest.Matchers.containsString
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainFlowTest {
    @Test fun tabsShowTheFourSimpleSections() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            onView(withId(R.id.nav_best)).check(matches(isDisplayed()))
            onView(withId(R.id.nav_profile)).check(matches(isDisplayed()))
            waitForVisibleText("Wheat")
            onView(withId(R.id.nav_best)).perform(click())
            onView(withText("Find a mandi")).check(matches(isDisplayed()))
            onView(withHint("Search crops")).perform(typeText("Rice"))
            waitForVisibleText("Best listed price · Rice")
            onView(withId(R.id.nav_analytics)).perform(click())
            onView(withText("Compare dates")).check(matches(isDisplayed()))
            onView(withText(containsString("Date A ·"))).check(matches(isDisplayed()))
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
            onView(withText(containsString("Date A ·"))).check(matches(isDisplayed()))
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

    @Test fun bundledSeedContainsOnlyKarnatakaAndAllSourceRows() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForKarnatakaSeed()
            onView(withText("Latest prices")).check(matches(isDisplayed()))
            val dao = CropDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext).dao()
            runBlocking {
                val mandis = dao.mandis()
                assertTrue("bundled seed rows should remain available after live refresh", dao.priceCount() >= 104694)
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

    private fun waitForKarnatakaSeed() = runBlocking {
        val dao = CropDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext).dao()
        withTimeout(90000) {
            while (dao.priceCount() < 104694) delay(250)
        }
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
}
