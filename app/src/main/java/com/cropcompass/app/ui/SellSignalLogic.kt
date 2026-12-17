package com.cropcompass.app.ui

import com.cropcompass.app.data.db.PriceRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

const val SELL_SIGNAL_THRESHOLD_PERCENT = 5.0
const val SELL_SIGNAL_UNUSUAL_MOVE_PERCENT = 25.0
const val SELL_SIGNAL_MIN_HISTORY_DAYS = 14
const val SELL_SIGNAL_MIN_REPORTS_IN_WINDOW = 5
const val SELL_SIGNAL_MIN_BACKTEST_POINTS = 5
const val SELL_SIGNAL_AVERAGE_DAYS = 30
const val SELL_SIGNAL_FORECAST_WINDOW = 14
const val SELL_SIGNAL_BACKTEST_DAYS = 7

data class SellSignalResult(
    val phrase: String,
    val shortPhrase: String,
    val percentFromAverage: Double? = null,
    val average30Day: Double? = null,
    val estimate7Day: Double? = null,
    val maeLast7Days: Double? = null,
    val backtestCount: Int = 0,
    val hasEnoughHistory: Boolean = false
)

private data class DailyModal(val date: String, val modal: Double)

fun analyzeSellSignal(current: PriceRecord, history: List<PriceRecord>): SellSignalResult {
    val identity = listOf(current.mandiId, current.commodity, current.variety, current.grade, current.priceUnit)
    val daily = history.asSequence()
        .filter { row ->
            listOf(row.mandiId, row.commodity, row.variety, row.grade, row.priceUnit) == identity &&
                row.date <= current.date && row.modal > 0.0 && row.modal.isFinite()
        }
        .groupBy { it.date }
        .map { (date, rows) -> DailyModal(date, rows.map { it.modal }.average()) }
        .sortedBy { it.date }
    if (daily.map { it.date }.distinct().size < SELL_SIGNAL_MIN_HISTORY_DAYS) {
        return SellSignalResult("Not enough history yet", "Not enough history yet")
    }

    val startDate = shiftIsoDate(current.date, -(SELL_SIGNAL_AVERAGE_DAYS - 1))
    val inAverageWindow = daily.filter { it.date >= startDate && it.date <= current.date }
    if (inAverageWindow.size < SELL_SIGNAL_MIN_REPORTS_IN_WINDOW) {
        return SellSignalResult("Not enough history yet", "Not enough history yet")
    }
    val average = inAverageWindow.map { it.modal }.average()
    if (!average.isFinite() || average <= 0.0) return SellSignalResult("Not enough history yet", "Not enough history yet")
    val percent = (current.modal - average) / average * 100.0
    val (phrase, shortPhrase) = when {
        kotlin.math.abs(percent) > SELL_SIGNAL_UNUSUAL_MOVE_PERCENT ->
            "Unusual move, check grade or source" to "⚠ Unusual move, check grade or source"
        percent > SELL_SIGNAL_THRESHOLD_PERCENT ->
            "Price is ${formatPercent(percent)}% above its 30-day average. Good time to sell." to "↑ Above 30-day average"
        percent < -SELL_SIGNAL_THRESHOLD_PERCENT ->
            "Price is ${formatPercent(kotlin.math.abs(percent))}% below its 30-day average. Consider waiting if you can store it." to "↓ Below 30-day average"
        else -> "Price is near its 30-day average." to "→ Near 30-day average"
    }

    val forecastWindow = daily.takeLast(SELL_SIGNAL_FORECAST_WINDOW)
    val estimate = forecastWindow.map { it.modal }.average()
    val backtestStartDate = shiftIsoDate(current.date, -(SELL_SIGNAL_BACKTEST_DAYS - 1))
    val backtestTargets = daily.filter { it.date >= backtestStartDate && it.date <= current.date }.takeLast(SELL_SIGNAL_BACKTEST_DAYS)
    val errors = backtestTargets.mapNotNull { target ->
        val prior = daily.filter { it.date < target.date }.takeLast(SELL_SIGNAL_FORECAST_WINDOW)
        if (prior.size < SELL_SIGNAL_MIN_HISTORY_DAYS) null else kotlin.math.abs(target.modal - prior.map { it.modal }.average())
    }
    val hasBacktest = errors.size >= SELL_SIGNAL_MIN_BACKTEST_POINTS
    return SellSignalResult(
        phrase = phrase,
        shortPhrase = shortPhrase,
        percentFromAverage = percent,
        average30Day = average,
        estimate7Day = estimate.takeIf { hasBacktest },
        maeLast7Days = errors.takeIf { hasBacktest }?.average(),
        backtestCount = errors.size,
        hasEnoughHistory = true
    )
}

private fun shiftIsoDate(date: String, days: Int): String {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        time = format.parse(date) ?: Date(0)
        add(Calendar.DAY_OF_YEAR, days)
    }
    return format.format(calendar.time)
}

private fun formatPercent(value: Double): String = String.format(Locale.getDefault(), "%.1f", value)
