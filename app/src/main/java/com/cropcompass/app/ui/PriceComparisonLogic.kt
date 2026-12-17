package com.cropcompass.app.ui

data class PriceChange(val amount: Double, val percent: Double?)

data class MarketMove(
    val market: String,
    val variety: String,
    val priceUnit: String,
    val fromModal: Double,
    val toModal: Double,
    val change: PriceChange
)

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
        val newerKeys = byDate.getValue(dates[newerIndex]).mapTo(HashSet()) { "${it.market}|${it.variety}|${it.priceUnit}" }
        for (olderIndex in newerIndex + 1 until dates.size) {
            val olderKeys = byDate.getValue(dates[olderIndex]).mapTo(HashSet()) { "${it.market}|${it.variety}|${it.priceUnit}" }
            if (newerKeys.any { it in olderKeys }) return dates[olderIndex] to dates[newerIndex]
        }
    }
    return null
}

fun rankMarketMoves(dateA: List<com.cropcompass.app.data.db.PriceRecord>, dateB: List<com.cropcompass.app.data.db.PriceRecord>, count: Int = 5): GainerLoserRanking {
    val older = aggregateMarketRecords(dateA).associateBy { it.market to it.variety to it.priceUnit }
    val moves = aggregateMarketRecords(dateB).mapNotNull { later ->
        val earlier = older[later.market to later.variety to later.priceUnit] ?: return@mapNotNull null
        val change = priceChange(earlier.modal, later.modal)
        if (change.percent == null) null else MarketMove(later.market, later.variety, later.priceUnit, earlier.modal, later.modal, change)
    }
    return GainerLoserRanking(
        gainers = moves.filter { it.change.amount > 0 }.sortedByDescending { it.change.percent }.take(count),
        losers = moves.filter { it.change.amount < 0 }.sortedBy { it.change.percent }.take(count)
    )
}

/** Collapses multiple same-market rows (for example separate grades) before statewide comparison. */
fun aggregateMarketRecords(records: List<com.cropcompass.app.data.db.PriceRecord>): List<com.cropcompass.app.data.db.PriceRecord> =
    records.groupBy { Triple(it.market, it.variety, it.priceUnit) }.map { (_, rows) ->
        val first = rows.first()
        if (rows.size == 1) first else first.copy(
            min = rows.map { it.min }.average(),
            modal = rows.map { it.modal }.average(),
            max = rows.map { it.max }.average()
        )
    }

fun varietiesWithReportsOnBothDates(dateA: List<com.cropcompass.app.data.db.PriceRecord>, dateB: List<com.cropcompass.app.data.db.PriceRecord>): List<String> {
    val laterKeys = dateB.mapTo(HashSet()) { Triple(it.market, it.variety, it.priceUnit) }
    return dateA.asSequence().filter { Triple(it.market, it.variety, it.priceUnit) in laterKeys }
        .map { it.variety }.distinct().sorted().toList()
}

fun mostReportedVariety(records: List<com.cropcompass.app.data.db.PriceRecord>, candidates: List<String>): String? =
    candidates.maxWithOrNull(compareBy<String> { variety -> records.count { it.variety == variety } }.thenByDescending { it })
