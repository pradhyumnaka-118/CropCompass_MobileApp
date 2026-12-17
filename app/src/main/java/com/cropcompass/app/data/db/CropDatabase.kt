package com.cropcompass.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.ColumnInfo
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Dao
interface CropDao {
    @Query("SELECT * FROM PriceRecord ORDER BY commodity, date DESC")
    suspend fun prices(): List<PriceRecord>

    @Query("SELECT COUNT(*) FROM PriceRecord")
    suspend fun priceCount(): Int

    @Query("SELECT MAX(date) FROM PriceRecord")
    suspend fun latestDate(): String?

    @Query("SELECT MAX(date) FROM PriceRecord WHERE mandiId = :mandiId")
    suspend fun latestDateForMandi(mandiId: Long): String?

    @Query("SELECT MIN(date) FROM PriceRecord")
    suspend fun earliestDate(): String?

    @Query("SELECT * FROM PriceRecord WHERE market = :market AND commodity = :commodity AND variety = :variety AND date < :date ORDER BY date DESC LIMIT 1")
    suspend fun previousReport(market: String, commodity: String, variety: String, date: String): PriceRecord?

    @Query("SELECT DISTINCT date FROM PriceRecord WHERE commodity = :commodity AND (:market IS NULL OR market = :market) ORDER BY date")
    suspend fun datesForSelection(commodity: String, market: String?): List<String>

    @Query("SELECT * FROM PriceRecord WHERE commodity = :commodity AND (:market IS NULL OR market = :market) ORDER BY date DESC, market, variety")
    suspend fun comparisonHistory(commodity: String, market: String?): List<PriceRecord>

    @Query("SELECT * FROM PriceRecord WHERE mandiId = :mandiId AND commodity = :commodity AND variety = :variety AND grade = :grade AND priceUnit = :priceUnit ORDER BY date DESC")
    suspend fun sellSignalHistory(mandiId: Long, commodity: String, variety: String, grade: String, priceUnit: String): List<PriceRecord>

    @Query("SELECT * FROM PriceRecord WHERE commodity = :commodity AND date = :date AND (:market IS NULL OR market = :market) ORDER BY market, variety")
    suspend fun pricesAt(commodity: String, date: String, market: String?): List<PriceRecord>

    @Query("SELECT * FROM PriceRecord WHERE commodity = :commodity AND date BETWEEN :startDate AND :endDate AND (:market IS NULL OR market = :market) ORDER BY date, market, variety")
    suspend fun pricesBetween(commodity: String, startDate: String, endDate: String, market: String?): List<PriceRecord>

    @Query("SELECT p.* FROM PriceRecord p WHERE p.date = (SELECT MAX(q.date) FROM PriceRecord q WHERE q.commodity = p.commodity)")
    suspend fun latestPriceRows(): List<PriceRecord>

    @Query("SELECT p.* FROM PriceRecord p INNER JOIN (SELECT mandiId, commodity, variety, MAX(date) AS latest FROM PriceRecord WHERE commodity IN (:commodities) GROUP BY mandiId, commodity, variety) r ON p.mandiId = r.mandiId AND p.commodity = r.commodity AND p.variety = r.variety AND p.date = r.latest")
    suspend fun latestPricesForCommodities(commodities: List<String>): List<PriceRecord>

    @Query("SELECT p.* FROM PriceRecord p INNER JOIN (SELECT mandiId, commodity, variety, MAX(date) AS latest FROM PriceRecord WHERE mandiId = :mandiId GROUP BY mandiId, commodity, variety) r ON p.mandiId = r.mandiId AND p.commodity = r.commodity AND p.variety = r.variety AND p.date = r.latest")
    suspend fun latestPricesAtMandi(mandiId: Long): List<PriceRecord>

    @Query("SELECT p.* FROM PriceRecord p INNER JOIN (SELECT mandiId, commodity, variety, MAX(date) AS latest FROM PriceRecord WHERE mandiId IN (:mandiIds) GROUP BY mandiId, commodity, variety) r ON p.mandiId = r.mandiId AND p.commodity = r.commodity AND p.variety = r.variety AND p.date = r.latest")
    suspend fun latestPricesAtMandis(mandiIds: List<Long>): List<PriceRecord>

    @Query("SELECT commodity, SUM(arrivals) AS total FROM PriceRecord GROUP BY commodity")
    suspend fun arrivalsByCommodity(): List<CropArrivals>

    @Query("SELECT DISTINCT commodity FROM PriceRecord ORDER BY commodity")
    suspend fun commodities(): List<String>

    @Query("SELECT DISTINCT p.market FROM PriceRecord p INNER JOIN Mandi m ON m.id = p.mandiId WHERE p.commodity = :commodity AND m.state = 'Karnataka' ORDER BY p.market")
    suspend fun latestMarketsForCommodity(commodity: String): List<String>

    @Query("SELECT * FROM Mandi ORDER BY name")
    suspend fun mandis(): List<Mandi>

    @Query("SELECT DISTINCT m.district FROM Mandi m INNER JOIN PriceRecord p ON p.mandiId = m.id ORDER BY m.district")
    suspend fun districtsWithPrices(): List<String>

    @Query("SELECT m.id AS mandiId, m.name AS name, MAX(p.date) AS latestDate FROM Mandi m INNER JOIN PriceRecord p ON p.mandiId = m.id GROUP BY m.id, m.name ORDER BY latestDate DESC")
    suspend fun mandisByLatestDate(): List<MandiLatestReport>

    @Query("SELECT m.id AS mandiId, m.name AS name, MAX(p.date) AS latestDate FROM Mandi m INNER JOIN PriceRecord p ON p.mandiId = m.id WHERE m.district = :district GROUP BY m.id, m.name ORDER BY m.name")
    suspend fun mandisWithLatestDate(district: String): List<MandiLatestReport>

    @Query("UPDATE Mandi SET lat = :lat, lng = :lng, geoConfidence = :geoConfidence WHERE name = :market AND district = :district AND state = 'Karnataka'")
    suspend fun updateMandiCoordinates(market: String, district: String, lat: Double, lng: Double, geoConfidence: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addMandi(mandi: Mandi): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMandis(mandis: List<Mandi>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addPrices(prices: List<PriceRecord>)

    @Query("DELETE FROM PriceRecord")
    suspend fun clearPrices()

    @Query("DELETE FROM PriceRecord WHERE grade = '' AND EXISTS (SELECT 1 FROM PriceRecord rated WHERE rated.market = PriceRecord.market AND rated.commodity = PriceRecord.commodity AND rated.variety = PriceRecord.variety AND rated.date = PriceRecord.date AND rated.grade != '')")
    suspend fun deleteBlankGradeDuplicates()

    @Query("DELETE FROM Mandi")
    suspend fun clearMandis()
}

data class MandiLatestReport(val mandiId: Long, val name: String, val latestDate: String)

data class CropArrivals(
    val commodity: String,
    @ColumnInfo(name = "total") val total: Double
)

@Database(entities = [Mandi::class, PriceRecord::class], version = 10, exportSchema = true)
abstract class CropDatabase : RoomDatabase() {
    abstract fun dao(): CropDao

    companion object {
        @Volatile private var instance: CropDatabase? = null

        fun get(context: Context): CropDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                CropDatabase::class.java,
                "crop-compass.db"
            ).addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10).fallbackToDestructiveMigration().build().also { instance = it }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE PriceRecord ADD COLUMN variety TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE PriceRecord ADD COLUMN sourceRecordId INTEGER")
                database.execSQL("DROP INDEX IF EXISTS index_PriceRecord_mandiId_commodity_date")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_PriceRecord_sourceRecordId ON PriceRecord (sourceRecordId)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE PriceRecord ADD COLUMN priceUnit TEXT NOT NULL DEFAULT 'Rs./Quintal'")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE INDEX IF NOT EXISTS index_PriceRecord_commodity_date ON PriceRecord (commodity, date)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_PriceRecord_commodity_mandiId_variety_date ON PriceRecord (commodity, mandiId, variety, date)")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE PriceRecord ADD COLUMN market TEXT NOT NULL DEFAULT ''")
                database.execSQL("UPDATE PriceRecord SET market = (SELECT name FROM Mandi WHERE Mandi.id = PriceRecord.mandiId)")
                database.execSQL("DELETE FROM PriceRecord WHERE id NOT IN (SELECT MAX(id) FROM PriceRecord GROUP BY market, commodity, variety, date)")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_PriceRecord_market_commodity_variety_date ON PriceRecord (market, commodity, variety, date)")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE INDEX IF NOT EXISTS index_PriceRecord_mandiId_commodity_variety_date ON PriceRecord (mandiId, commodity, variety, date)")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE PriceRecord ADD COLUMN grade TEXT NOT NULL DEFAULT ''")
                database.execSQL("DROP INDEX IF EXISTS index_PriceRecord_commodity_mandiId_variety_date")
                database.execSQL("DROP INDEX IF EXISTS index_PriceRecord_mandiId_commodity_variety_date")
                database.execSQL("DROP INDEX IF EXISTS index_PriceRecord_market_commodity_variety_date")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_PriceRecord_commodity_mandiId_variety_grade_date ON PriceRecord (commodity, mandiId, variety, grade, date)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_PriceRecord_mandiId_commodity_variety_grade_date ON PriceRecord (mandiId, commodity, variety, grade, date)")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_PriceRecord_market_commodity_variety_grade_date ON PriceRecord (market, commodity, variety, grade, date)")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE Mandi ADD COLUMN lat REAL")
                database.execSQL("ALTER TABLE Mandi ADD COLUMN lng REAL")
                database.execSQL("ALTER TABLE Mandi ADD COLUMN geoConfidence TEXT NOT NULL DEFAULT 'NONE'")
            }
        }
    }
}
