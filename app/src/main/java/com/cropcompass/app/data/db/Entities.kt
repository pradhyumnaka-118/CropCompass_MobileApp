package com.cropcompass.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(indices = [Index(value = ["name", "district", "state"], unique = true)])
data class Mandi(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val district: String,
    val state: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val geoConfidence: String = "NONE"
)

@Entity(indices = [
    Index(value = ["sourceRecordId"], unique = true),
    Index(value = ["commodity", "date"]),
    Index(value = ["commodity", "mandiId", "variety", "grade", "date"]),
    Index(value = ["mandiId", "commodity", "variety", "grade", "date"]),
    Index(value = ["market", "commodity", "variety", "grade", "date"], unique = true)
])
data class PriceRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mandiId: Long,
    val commodity: String,
    val variety: String = "",
    val grade: String = "",
    val date: String,
    val min: Double,
    val modal: Double,
    val max: Double,
    val arrivals: Double,
    val sourceRecordId: Long? = null,
    val priceUnit: String = "Rs./Quintal",
    val market: String = ""
)
