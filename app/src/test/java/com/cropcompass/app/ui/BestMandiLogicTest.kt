package com.cropcompass.app.ui

import com.cropcompass.app.data.db.Mandi
import com.cropcompass.app.data.db.PriceRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class BestMandiLogicTest {
    @Test fun originMustBeFiniteAndInsideSupportedKarnatakaBounds() {
        assertTrue(isSupportedOrigin(GeoPoint(15.0, 75.0)))
        assertFalse(isSupportedOrigin(GeoPoint(37.0, -122.0)))
        assertFalse(isSupportedOrigin(GeoPoint(Double.NaN, 75.0)))
    }
    @Test fun haversineMeasuresGreatCircleDistance() {
        val distance = haversineKm(GeoPoint(12.9716, 77.5946), GeoPoint(13.9716, 77.5946))
        assertEquals(111.2, distance, 0.3)
        assertEquals(0.0, haversineKm(GeoPoint(12.0, 77.0), GeoPoint(12.0, 77.0)), 0.0)
    }

    @Test fun netIncomeSubtractsRoadTransportForWholeQuantity() {
        assertEquals(9_800.0, netIncome(1_000.0, 10.0, 10.0, 2.0), 0.0)
    }

    @Test fun reportsAreGroupedIntoCurrentStaleAndOlderWindows() {
        val today = utc("2026-12-17")
        val grouped = groupPriceRowsByAge(
            listOf(price("2026-12-10"), price("2026-12-09"), price("2026-11-17"), price("2026-11-16")),
            today
        )
        assertEquals(listOf("2026-12-10"), grouped.current.map { it.date })
        assertEquals(listOf("2026-12-09", "2026-11-17"), grouped.stale.map { it.date })
        assertEquals(listOf("2026-11-16"), grouped.older.map { it.date })
    }

    @Test fun radiusFilterIncludesBoundaryAndAllowsAllKarnataka() {
        assertTrue(withinRadius(50.0, 50.0))
        assertFalse(withinRadius(50.1, 50.0))
        assertTrue(withinRadius(500.0, null))
    }

    @Test fun missingCoordinatesPreventDistanceAndOfferConstruction() {
        val mandi = mandi(id = 1, lat = null, lng = 75.0)
        assertNull(coordinatesFor(mandi))
        assertNull(buildMandiOffer(mandi, GeoPoint(15.0, 75.0), price("2026-12-17"), 10.0, 2.0))
    }

    @Test fun highestNetIncomeRankingUsesComputedNetValues() {
        val origin = GeoPoint(15.0, 75.0)
        val near = mandi(id = 1, name = "Near", lat = 15.1, lng = 75.0)
        val far = mandi(id = 2, name = "Far", lat = 16.0, lng = 75.0)
        val nearOffer = buildMandiOffer(near, origin, price("2026-12-17", 9_000.0), 10.0, 2.0)!!
        val farOffer = buildMandiOffer(far, origin, price("2026-12-17", 9_000.0), 10.0, 2.0)!!
        assertEquals(listOf("Near", "Far"), rankNetIncome(listOf(farOffer, nearOffer)).map { it.mandi.name })
    }

    @Test fun defaultVarietyGradeIsThePairReportedByMostDistinctMandis() {
        val rows = listOf(
            price("2026-12-17", 1_000.0, mandiId = 1, variety = "Local", grade = "A"),
            price("2026-12-17", 1_000.0, mandiId = 1, variety = "Local", grade = "B"),
            price("2026-12-17", 1_000.0, mandiId = 2, variety = "Local", grade = "A"),
            price("2026-12-17", 1_000.0, mandiId = 3, variety = "Hybrid", grade = "A")
        )
        assertEquals(VarietyGrade("Local", "A"), mostReportedVarietyGrade(rows))
        assertEquals(listOf(1L, 2L), latestRowsForVarietyGrade(rows, VarietyGrade("Local", "A")).map { it.mandiId })
        assertEquals(3, availableVarietyGrades(rows).size)
    }

    @Test fun sensitivityThresholdIdentifiesWhichRateDirectionChangesTheTopTwo() {
        val origin = GeoPoint(15.0, 75.0)
        val far = buildMandiOffer(mandi(1, "Far", 16.0, 75.0), origin, price("2026-12-17", 1_200.0), 10.0, 1.0)!!
        val near = buildMandiOffer(mandi(2, "Near", 15.1, 75.0), origin, price("2026-12-17", 1_000.0, mandiId = 2), 10.0, 1.0)!!
        val (direction, threshold) = rankChangeThreshold(far, near)!!
        assertEquals("above", direction)
        assertTrue(threshold > 0.0)
    }

    private fun price(date: String, modal: Double = 1_000.0, mandiId: Long = 1, variety: String = "Local", grade: String = "Local") = PriceRecord(
        mandiId = mandiId, market = "Mandi", commodity = "Tomato", variety = variety, grade = grade,
        date = date, min = modal, modal = modal, max = modal, arrivals = 0.0
    )

    private fun mandi(id: Long, name: String = "Mandi", lat: Double?, lng: Double?) = Mandi(
        id = id, name = name, district = "District", state = "Karnataka", lat = lat, lng = lng, geoConfidence = "EXACT"
    )

    private fun utc(date: String): Long = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.parse(date)!!.time
}
