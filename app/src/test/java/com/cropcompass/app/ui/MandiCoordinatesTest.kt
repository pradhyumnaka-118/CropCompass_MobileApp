package com.cropcompass.app.ui

import com.google.gson.JsonParser
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class MandiCoordinatesTest {
    private val rows = JsonParser.parseString(File("src/main/assets/data/mandi_coords.json").readText())
        .asJsonObject.getAsJsonArray("mandis").map { it.asJsonObject }

    @Test fun allMarketDistrictPairsHaveAttributedLocations() {
        assertEquals(282, rows.size)
        assertEquals(rows.size, rows.distinctBy { it["market"].asString to it["district"].asString }.size)
        for (row in rows) {
            assertTrue(isSupportedOrigin(GeoPoint(row["lat"].asDouble, row["lng"].asDouble)))
            assertTrue(row["source"].asString.isNotBlank())
            assertTrue(row["geoConfidence"].asString in setOf("MARKET", "TOWN", "DISTRICT", "EXACT"))
        }
    }

    @Test fun sameDistrictTownsAreSeparatedAndSedamAliasesAgree() {
        fun point(name: String, district: String): GeoPoint {
            val row = rows.single { it["market"].asString == name && it["district"].asString == district }
            return GeoPoint(row["lat"].asDouble, row["lng"].asDouble)
        }
        val distance = haversineKm(point("Badami APMC", "Bagalkot"), point("Bagalkot APMC", "Bagalkot"))
        assertTrue(distance in 28.0..33.0)
        assertEquals(point("sedam", "Kalburgi"), point("sedam", "Kalaburagi"))
    }
}
