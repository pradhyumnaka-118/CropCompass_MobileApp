package com.cropcompass.app.ui

import com.cropcompass.app.data.db.Mandi
import com.cropcompass.app.data.db.PriceRecord
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_RADIUS_KM = 6371.0088
const val ESTIMATED_ROAD_DISTANCE_FACTOR = 1.3

data class GeoPoint(val lat: Double, val lng: Double)

fun isSupportedOrigin(point: GeoPoint): Boolean =
    point.lat.isFinite() && point.lng.isFinite() && point.lat in 11.5..18.5 && point.lng in 74.0..78.6

data class PriceAgeGroups(
    val current: List<PriceRecord>,
    val stale: List<PriceRecord>,
    val older: List<PriceRecord>
)

data class MandiOffer(
    val mandi: Mandi,
    val price: PriceRecord,
    val straightDistanceKm: Double,
    val roadDistanceKm: Double,
    val grossIncome: Double,
    val transportCost: Double,
    val netIncome: Double,
    val approximateDistance: Boolean
)

data class VarietyGrade(val variety: String, val grade: String) {
    fun label(): String = "${variety.ifBlank { "Variety not reported" }} · Grade ${grade.ifBlank { "not reported" }}"
}

fun coordinateLabel(mandi: Mandi): String = when (mandi.geoConfidence) {
    "MARKET", "EXACT" -> "market area"
    "TOWN" -> "town centre"
    "DISTRICT" -> "district centre"
    else -> "approximate location"
}

fun coordinatesFor(mandi: Mandi): GeoPoint? {
    val lat = mandi.lat ?: return null
    val lng = mandi.lng ?: return null
    if (!lat.isFinite() || !lng.isFinite() || lat !in 11.5..18.5 || lng !in 74.0..78.6) return null
    return GeoPoint(lat, lng)
}

fun haversineKm(origin: GeoPoint, destination: GeoPoint): Double {
    val lat1 = Math.toRadians(origin.lat)
    val lat2 = Math.toRadians(destination.lat)
    val dLat = lat2 - lat1
    val dLng = Math.toRadians(destination.lng - origin.lng)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(lat1) * cos(lat2) * sin(dLng / 2) * sin(dLng / 2)
    return 2 * EARTH_RADIUS_KM * atan2(sqrt(a), sqrt(1 - a))
}

fun netIncome(modalPrice: Double, quantityQuintals: Double, roadDistanceKm: Double, ratePerQuintalKm: Double): Double =
    modalPrice * quantityQuintals - roadDistanceKm * ratePerQuintalKm * quantityQuintals

fun withinRadius(distanceKm: Double, radiusKm: Double?): Boolean = radiusKm == null || distanceKm <= radiusKm

fun groupPriceRowsByAge(records: List<PriceRecord>, todayMillis: Long): PriceAgeGroups {
    val current = mutableListOf<PriceRecord>()
    val stale = mutableListOf<PriceRecord>()
    val older = mutableListOf<PriceRecord>()
    records.forEach { record ->
        when {
            ReportAge.days(record.date, todayMillis) <= 7 -> current += record
            ReportAge.days(record.date, todayMillis) <= 30 -> stale += record
            else -> older += record
        }
    }
    return PriceAgeGroups(current, stale, older)
}

/** Picks each market's latest report, preferring the most-reported variety/grade when tied by date. */
fun latestPricePerMandi(records: List<PriceRecord>): List<PriceRecord> = records
    .groupBy { it.mandiId }
    .values
    .mapNotNull { marketRows ->
        val latestDate = marketRows.maxOfOrNull { it.date } ?: return@mapNotNull null
        val latestRows = marketRows.filter { it.date == latestDate }
        latestRows.maxWithOrNull(
            compareBy<PriceRecord> { selected ->
                marketRows.count { it.variety == selected.variety && it.grade == selected.grade }
            }.thenBy { it.variety }.thenBy { it.grade }.thenBy { it.modal }
        )
    }

/** Counts a variety/grade pair once per mandi and prefers the pair reported by most mandis. */
fun mostReportedVarietyGrade(records: List<PriceRecord>): VarietyGrade? = records
    .groupBy { VarietyGrade(it.variety, it.grade) }
    .entries
    .sortedWith(
        compareByDescending<Map.Entry<VarietyGrade, List<PriceRecord>>> { entry -> entry.value.map { it.mandiId }.distinct().size }
            .thenBy { it.key.variety }
            .thenBy { it.key.grade }
    )
    .firstOrNull()?.key

fun availableVarietyGrades(records: List<PriceRecord>): List<VarietyGrade> = records
    .map { VarietyGrade(it.variety, it.grade) }
    .distinct()
    .sortedWith(compareBy<VarietyGrade> { it.variety }.thenBy { it.grade })

/** Latest row per mandi for an exact variety/grade pair. */
fun latestRowsForVarietyGrade(records: List<PriceRecord>, selection: VarietyGrade): List<PriceRecord> = records
    .filter { it.variety == selection.variety && it.grade == selection.grade }
    .groupBy { it.mandiId }
    .values
    .mapNotNull { rows -> rows.maxWithOrNull(compareBy<PriceRecord> { it.date }.thenBy { it.modal }) }

fun latestRowsByMandiAndGrade(records: List<PriceRecord>, variety: String): List<PriceRecord> = records
    .filter { it.variety == variety }
    .groupBy { it.mandiId to it.grade }
    .values
    .mapNotNull { rows -> rows.maxWithOrNull(compareBy<PriceRecord> { it.date }.thenBy { it.modal }) }

/** Current winner and runner-up swap at this transport rate, when a nonnegative crossover exists. */
fun rankChangeThreshold(first: MandiOffer, second: MandiOffer): Pair<String, Double>? {
    val distanceDelta = first.roadDistanceKm - second.roadDistanceKm
    if (kotlin.math.abs(distanceDelta) < 1e-9) return null
    val crossover = (first.price.modal - second.price.modal) / distanceDelta
    if (!crossover.isFinite() || crossover < 0.0) return null
    val direction = if (distanceDelta > 0.0) "above" else "below"
    return direction to crossover
}

fun buildMandiOffer(
    mandi: Mandi,
    origin: GeoPoint,
    price: PriceRecord,
    quantityQuintals: Double,
    ratePerQuintalKm: Double
): MandiOffer? {
    val target = coordinatesFor(mandi) ?: return null
    val straightDistance = haversineKm(origin, target)
    val roadDistance = straightDistance * ESTIMATED_ROAD_DISTANCE_FACTOR
    val gross = price.modal * quantityQuintals
    val transport = roadDistance * ratePerQuintalKm * quantityQuintals
    return MandiOffer(
        mandi = mandi,
        price = price,
        straightDistanceKm = straightDistance,
        roadDistanceKm = roadDistance,
        grossIncome = gross,
        transportCost = transport,
        netIncome = netIncome(price.modal, quantityQuintals, roadDistance, ratePerQuintalKm),
        approximateDistance = mandi.geoConfidence !in setOf("MARKET", "EXACT")
    )
}

fun rankNetIncome(offers: List<MandiOffer>): List<MandiOffer> = offers.sortedWith(
    compareByDescending<MandiOffer> { it.netIncome }
        .thenByDescending { it.price.modal }
        .thenBy { it.roadDistanceKm }
        .thenBy { it.mandi.name }
)
