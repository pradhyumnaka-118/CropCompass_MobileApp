package com.cropcompass.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayPresentationTest {
    @Test fun cropChoicesExcludeLivestockAndKeepCropNames() {
        val choices = CropCommodityFilter.crops(
            listOf("Rice", "Bull", "Bullar", "Sheep", "Hen", "Goat", "Cow", "Buffalo", "Pig", "Fish", "Calf", "Ox", "Tomato")
        )
        assertEquals(listOf("Rice", "Tomato"), choices)
        assertTrue(CropCommodityFilter.excludedCommodities.contains("Hen"))
    }

    @Test fun reportAgeUsesCalendarDaysAndReadableMonths() {
        val now = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.parse("2026-12-17")!!.time
        assertEquals(7, ReportAge.days("2026-12-10", now))
        assertEquals(8, ReportAge.days("2026-12-09", now))
        assertEquals("reported 4 months ago", ReportAge.label("2026-08-17", now))
    }
}
