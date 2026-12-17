package com.cropcompass.app.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Shared crop-list policy for all crop selectors and lists. */
object CropCommodityFilter {
    // Edit this set as additional non-crop commodities appear in the source data.
    val excludedCommodities = setOf(
        "Bull", "Bullar", "Calf", "Cow", "Goat", "He Buffalo", "She Buffalo",
        "Ox", "Ram", "She Goat", "Sheep", "Hen", "Buffalo", "Pig", "Fish",
        "Chicken", "Duck", "Poultry"
    )

    fun crops(values: List<String>): List<String> {
        val excluded = excludedCommodities.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        return values.filterNot { it.trim().lowercase(Locale.ROOT) in excluded }
    }
}

object ReportAge {
    private const val DAY_MILLIS = 86_400_000L

    fun days(date: String, nowMillis: Long = System.currentTimeMillis()): Int {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val reportDate = runCatching { formatter.parse(date)?.time }.getOrNull() ?: return 0
        val today = formatter.format(Date(nowMillis))
        val todayMillis = runCatching { formatter.parse(today)?.time }.getOrNull() ?: nowMillis
        return ((todayMillis - reportDate) / DAY_MILLIS).toInt().coerceAtLeast(0)
    }

    fun label(date: String, nowMillis: Long = System.currentTimeMillis()): String {
        val report = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(date)
        }.getOrNull() ?: return "reported date unavailable"
        val today = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time = Date(nowMillis) }
        val reported = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time = report }
        var months = (today.get(Calendar.YEAR) - reported.get(Calendar.YEAR)) * 12 +
            today.get(Calendar.MONTH) - reported.get(Calendar.MONTH)
        if (today.get(Calendar.DAY_OF_MONTH) < reported.get(Calendar.DAY_OF_MONTH)) months--
        val ageDays = days(date, nowMillis)
        return when {
            ageDays < 30 -> "reported $ageDays days ago"
            months < 12 -> "reported ${months.coerceAtLeast(1)} ${if (months == 1) "month" else "months"} ago"
            else -> {
                val years = months / 12
                "reported $years ${if (years == 1) "year" else "years"} ago"
            }
        }
    }
}
