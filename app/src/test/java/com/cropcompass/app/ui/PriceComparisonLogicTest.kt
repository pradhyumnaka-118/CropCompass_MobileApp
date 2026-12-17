package com.cropcompass.app.ui

import com.cropcompass.app.data.db.PriceRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceComparisonLogicTest {
    @Test fun calculatesRupeeAndPercentChange() {
        val result = priceChange(200.0, 250.0)
        assertEquals(50.0, result.amount, 0.0)
        assertEquals(25.0, result.percent!!, 0.0)
        assertNull(priceChange(0.0, 20.0).percent)
    }

    @Test fun resolvesNearestEarlierDateAndMissingEarlierDate() {
        val dates = listOf("2026-12-01", "2026-12-03", "2026-12-08")
        assertEquals("2026-12-03", nearestEarlierDate(dates, "2026-12-06"))
        assertNull(nearestEarlierDate(dates, "2026-11-30"))
    }

    @Test fun latestComparablePairFindsNewestMatchingDates() {
        val records = listOf(
            price("A", "V", 100.0).copy(date = "2026-01-01"),
            price("A", "V", 110.0).copy(date = "2026-01-03"),
            price("B", "Other", 120.0).copy(date = "2026-01-04")
        )
        assertEquals("2026-01-01" to "2026-01-03", latestComparableDatePair(records))
    }

    @Test fun latestComparablePairHandlesMissingOverlap() {
        assertNull(latestComparableDatePair(listOf(
            price("A", "V", 100.0).copy(date = "2026-01-01"),
            price("B", "Other", 120.0).copy(date = "2026-01-04")
        )))
    }

    @Test fun ranksOnlyMarketsAndVarietiesReportedOnBothDates() {
        val a = listOf(
            price("A", "V", 100.0), price("B", "V", 200.0), price("C", "V", 100.0),
            price("Missing", "V", 100.0), price("Zero", "V", 0.0)
        )
        val b = listOf(
            price("A", "V", 150.0), price("B", "V", 100.0), price("C", "V", 100.0),
            price("New only", "V", 900.0), price("Zero", "V", 10.0)
        )
        val result = rankMarketMoves(a, b, 5)
        assertEquals("A", result.gainers.single().market)
        assertEquals("B", result.losers.single().market)
        assertTrue((result.gainers + result.losers).none { it.market == "New only" || it.market == "Zero" })
    }

    private fun price(market: String, variety: String, modal: Double) = PriceRecord(
        mandiId = 0, market = market, commodity = "Tomato", variety = variety,
        date = "2026-12-01", min = modal - 10, modal = modal, max = modal + 10, arrivals = 0.0
    )
}
