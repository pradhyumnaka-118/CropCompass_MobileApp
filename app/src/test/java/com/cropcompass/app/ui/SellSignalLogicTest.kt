package com.cropcompass.app.ui

import com.cropcompass.app.data.db.PriceRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SellSignalLogicTest {
    @Test fun thirtyDayAverageUsesMatchingMarketVarietyGradeAndAvailableDates() {
        val history = (0..13).map { day -> price(day, if (day == 13) 106.0 else 100.0) } +
            price(12, 10_000.0, variety = "Other") + price(12, 20_000.0, grade = "B") +
            price(12, 30_000.0, mandiId = 10) + price(12, 40_000.0, priceUnit = "Rs./Unit") +
            price(-40, 50_000.0)
        val result = analyzeSellSignal(history[13], history)
        assertEquals(100.0 + 6.0 / 14.0, result.average30Day!!, 1e-8)
        assertEquals(null, result.estimate7Day)
        assertEquals(null, result.maeLast7Days)
    }

    @Test fun signalThresholdsSeparateAboveNearAndBelowAverage() {
        val reports = (0..13).map { day -> price(day, if (day == 13) 110.0 else 100.0) }
        assertTrue(analyzeSellSignal(reports.last(), reports).phrase.contains("above its 30-day average"))

        val near = reports.mapIndexed { index, row -> if (index == 13) row.copy(modal = 104.0) else row }
        assertEquals("Price is near its 30-day average.", analyzeSellSignal(near.last(), near).phrase)

        val below = reports.mapIndexed { index, row -> if (index == 13) row.copy(modal = 90.0) else row }
        assertTrue(analyzeSellSignal(below.last(), below).phrase.contains("below its 30-day average"))
        assertEquals(5.0, SELL_SIGNAL_THRESHOLD_PERCENT, 0.0)
    }

    @Test fun movingAverageEstimateAndLastSevenReportMaeAreExplainable() {
        val reports = (0..29).map { day -> price(day, 100.0 + day) }
        val result = analyzeSellSignal(reports.last(), reports)
        assertEquals((116.0 + 129.0) / 2.0, result.estimate7Day!!, 0.0)
        assertEquals(7.5, result.maeLast7Days!!, 0.0)
        assertEquals(7, result.backtestCount)
        assertTrue(result.hasEnoughHistory)
    }

    @Test fun fewerThanFiveExactGradeReportsInThirtyDaysIsInsufficient() {
        val today = LocalDate.of(2026, 3, 1)
        val history = listOf(0, 1, 2, 3).map { age ->
            price(age, 100.0, date = today.minusDays(age.toLong()).toString())
        } + (31..40).map { age ->
            price(age, 100.0, date = today.minusDays(age.toLong()).toString())
        }
        val current = history.first()
        val result = analyzeSellSignal(current, history)
        assertEquals("Not enough history yet", result.phrase)
        assertFalse(result.hasEnoughHistory)
        assertEquals(null, result.average30Day)
    }

    @Test fun priceMoreThanTwentyFivePercentFromAverageUsesUnusualMoveMessage() {
        val reports = (0..13).map { day -> price(day, if (day == 13) 200.0 else 100.0) }
        val result = analyzeSellSignal(reports.last(), reports)
        assertEquals("Unusual move, check grade or source", result.phrase)
        assertEquals("⚠ Unusual move, check grade or source", result.shortPhrase)

        val below = reports.mapIndexed { index, row -> if (index == 13) row.copy(modal = 50.0) else row }
        assertEquals("Unusual move, check grade or source", analyzeSellSignal(below.last(), below).phrase)
    }

    @Test fun estimateAndMaeAreHiddenUntilFiveBacktestPointsExist() {
        val reports = (0..17).map { day -> price(day, 100.0 + day) }
        val result = analyzeSellSignal(reports.last(), reports)
        assertEquals(4, result.backtestCount)
        assertEquals(null, result.estimate7Day)
        assertEquals(null, result.maeLast7Days)
    }

    @Test fun fewerThanFourteenReportDaysReturnsNoNumericSignalOrEstimate() {
        val reports = (0..12).map { day -> price(day, 100.0 + day) }
        val result = analyzeSellSignal(reports.last(), reports)
        assertEquals("Not enough history yet", result.phrase)
        assertFalse(result.hasEnoughHistory)
        assertEquals(null, result.estimate7Day)
        assertEquals(null, result.average30Day)
    }

    private fun price(
        day: Int,
        modal: Double,
        variety: String = "Local",
        grade: String = "A",
        mandiId: Long = 9,
        priceUnit: String = "Rs./Quintal",
        date: String = LocalDate.of(2026, 1, 1).plusDays(day.toLong()).toString()
    ) = PriceRecord(
        mandiId = mandiId,
        market = "Test Mandi",
        commodity = "Tomato",
        variety = variety,
        grade = grade,
        date = date,
        min = modal,
        modal = modal,
        max = modal,
        arrivals = 0.0,
        priceUnit = priceUnit
    )
}
