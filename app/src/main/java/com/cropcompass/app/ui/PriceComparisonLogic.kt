package com.cropcompass.app.ui

data class PriceChange(val amount: Double, val percent: Double?)

data class MarketMove(
    val market: String,
    val variety: String,
    val grade: String,
    val priceUnit: String,
    val fromModal: Double,
    val toModal: Double,
    val change: PriceChange
)

const val UNUSUAL_MIN_MODAL_RATIO = 0.5
const val UNUSUAL_MAX_MODAL_RATIO = 1.5

fun unusualRangeNote(record: com.cropcompass.app.data.db.PriceRecord): String? {
    if (record.modal <= 0.0) return null
    val unusualMin = record.min < record.modal * UNUSUAL_MIN_MODAL_RATIO
    val unusualMax = record.max > record.modal * UNUSUAL_MAX_MODAL_RATIO
    return when {
        unusualMin && unusualMax -> "Unusual min/max reported"
        unusualMin -> "Unusual min reported"
        unusualMax -> "Unusual max reported"
        else -> null
    }
}

data class GainerLoserRanking(val gainers: List<MarketMove>, val losers: List<MarketMove>)

fun priceChange(dateA: Double, dateB: Double): PriceChange = PriceChange(
    amount = dateB - dateA,
    percent = if (dateA == 0.0) null else (dateB - dateA) / dateA * 100.0
)

fun nearestEarlierDate(availableDates: Collection<String>, requestedDate: String): String? =
    availableDates.asSequence().filter { it <= requestedDate }.maxOrNull()

/** Returns the newest older/newer date pair with at least one same market, variety, and unit. */
fun latestComparableDatePair(records: List<com.cropcompass.app.data.db.PriceRecord>): Pair<String, String>? {
    val byDate = records.groupBy { it.date }.toSortedMap(compareByDescending { it })
    val dates = byDate.keys.toList()
    for (newerIndex in dates.indices) {
        val newerKeys = byDate.getValue(dates[newerIndex]).mapTo(HashSet()) { ReportKey(it.market, it.variety, it.grade, it.priceUnit) }
        for (olderIndex in newerIndex + 1 until dates.size) {
            val olderKeys = byDate.getValue(dates[olderIndex]).mapTo(HashSet()) { ReportKey(it.market, it.variety, it.grade, it.priceUnit) }
            if (newerKeys.any { it in olderKeys }) return dates[olderIndex] to dates[newerIndex]
        }
    }
    return null
}

fun rankMarketMoves(dateA: List<com.cropcompass.app.data.db.PriceRecord>, dateB: List<com.cropcompass.app.data.db.PriceRecord>, count: Int = 5): GainerLoserRanking {
    val older = aggregateMarketRecords(dateA).associateBy { ReportKey(it.market, it.variety, it.grade, it.priceUnit) }
    val moves = aggregateMarketRecords(dateB).mapNotNull { later ->
        val earlier = older[ReportKey(later.market, later.variety, later.grade, later.priceUnit)] ?: return@mapNotNull null
        val change = priceChange(earlier.modal, later.modal)
        if (change.percent == null) null else MarketMove(later.market, later.variety, later.grade, later.priceUnit, earlier.modal, later.modal, change)
    }
    return GainerLoserRanking(
        gainers = moves.filter { it.change.amount > 0 }.sortedByDescending { it.change.percent }.take(count),
        losers = moves.filter { it.change.amount < 0 }.sortedBy { it.change.percent }.take(count)
    )
}

/** Collapses multiple same-market rows (for example separate grades) before statewide comparison. */
fun aggregateMarketRecords(records: List<com.cropcompass.app.data.db.PriceRecord>): List<com.cropcompass.app.data.db.PriceRecord> =
    records.groupBy { ReportKey(it.market, it.variety, it.grade, it.priceUnit) }.map { (_, rows) ->
        val first = rows.first()
        if (rows.size == 1) first else first.copy(
            min = rows.map { it.min }.average(),
            modal = rows.map { it.modal }.average(),
            max = rows.map { it.max }.average()
        )
    }

fun varietiesWithReportsOnBothDates(dateA: List<com.cropcompass.app.data.db.PriceRecord>, dateB: List<com.cropcompass.app.data.db.PriceRecord>): List<String> {
    val laterKeys = dateB.mapTo(HashSet()) { ReportKey(it.market, it.variety, it.grade, it.priceUnit) }
    return dateA.asSequence().filter { ReportKey(it.market, it.variety, it.grade, it.priceUnit) in laterKeys }
        .map { it.variety }.distinct().sorted().toList()
}

fun gradesWithReportsOnBothDates(
    dateA: List<com.cropcompass.app.data.db.PriceRecord>,
    dateB: List<com.cropcompass.app.data.db.PriceRecord>,
    variety: String
): List<String> {
    val laterKeys = dateB.asSequence().filter { it.variety == variety }
        .mapTo(HashSet()) { listOf(it.market, it.grade, it.priceUnit) }
    return dateA.asSequence().filter { it.variety == variety && listOf(it.market, it.grade, it.priceUnit) in laterKeys }
        .map { it.grade }.distinct().sorted().toList()
}

fun mostReportedGrade(records: List<com.cropcompass.app.data.db.PriceRecord>, candidates: List<String>, variety: String): String? =
    candidates.maxWithOrNull(compareBy<String> { grade -> records.count { it.variety == variety && it.grade == grade } }.thenByDescending { it })

private data class ReportKey(val market: String, val variety: String, val grade: String, val priceUnit: String)

fun mostReportedVariety(records: List<com.cropcompass.app.data.db.PriceRecord>, candidates: List<String>): String? =
    candidates.maxWithOrNull(compareBy<String> { variety -> records.count { it.variety == variety } }.thenByDescending { it })
