package com.cropcompass.app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.room.withTransaction
import com.cropcompass.app.BuildConfig
import com.cropcompass.app.data.db.CropDatabase
import com.cropcompass.app.data.db.Mandi
import com.cropcompass.app.data.db.PriceRecord
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import okhttp3.OkHttpClient
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

private interface DataGovService {
    @GET("resource/{resourceId}")
    suspend fun records(
        @Path("resourceId") resourceId: String,
        @Query("api-key") apiKey: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
        @QueryMap filters: Map<String, String>
    ): JsonObject
}

object LivePriceRefresh {
    private const val PREFS = "crop-compass-live-data"
    private const val REFRESHED_AT = "refreshed-at"
    private const val PAGE_SIZE = 500
    private const val MAX_PAGES = 40
    private val service by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .callTimeout(150, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder().client(client).baseUrl("https://api.data.gov.in/")
            .addConverterFactory(GsonConverterFactory.create()).build().create(DataGovService::class.java)
    }

    fun lastRefreshed(context: Context): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getLong(REFRESHED_AT, 0L)

    suspend fun refresh(context: Context): Int = withContext(Dispatchers.IO) {
        check(BuildConfig.DATA_GOV_API_KEY.isNotBlank() && BuildConfig.DATA_GOV_RESOURCE_ID.isNotBlank()) {
            "Live data API configuration is missing"
        }
        val fetched = mutableListOf<JsonObject>()
        var offset = 0
        var total = Int.MAX_VALUE
        var pages = 0
        while (offset < total && pages < MAX_PAGES) {
            pages++
            val response = service.records(
                BuildConfig.DATA_GOV_RESOURCE_ID,
                BuildConfig.DATA_GOV_API_KEY,
                limit = PAGE_SIZE,
                offset = offset,
                filters = mapOf("filters[state]" to "Karnataka")
            )
            val records = response.getAsJsonArray("records") ?: error("API response did not contain records")
            total = response.get("total")?.asString?.toIntOrNull()
                ?: error("API response did not contain a numeric total")
            if (records.size() == 0) break
            records.forEach { value ->
                val item = value.asJsonObject
                if (item.string("state").equals("Karnataka", ignoreCase = true)) fetched += item
            }
            offset += records.size()
            if (records.size() < PAGE_SIZE) break
        }
        check(offset >= total || pages < MAX_PAGES) { "API pagination exceeded the safety limit" }
        val mandis = fetched.map { item ->
            Mandi(name = item.string("market"), district = item.string("district"), state = "Karnataka")
        }.distinctBy { "${it.name}|${it.district}|${it.state}" }
        val database = CropDatabase.get(context)
        val dao = database.dao()
        database.withTransaction {
            dao.addMandis(mandis)
            val marketIds = dao.mandis().associateBy { "${it.name}|${it.district}|${it.state}" }
            fetched.mapNotNull { item ->
                val market = item.string("market").trim()
                val district = item.string("district").trim()
                val mandi = marketIds["$market|$district|Karnataka"] ?: return@mapNotNull null
                val date = parseArrivalDate(item.string("arrival_date"))
                PriceRecord(
                    mandiId = mandi.id,
                    market = market,
                    commodity = item.string("commodity").trim(),
                    variety = item.string("variety").trim(),
                    grade = item.string("grade").trim(),
                    date = date,
                    min = item.number("min_price"),
                    modal = item.number("modal_price"),
                    max = item.number("max_price"),
                    arrivals = 0.0,
                    priceUnit = "Rs./Quintal"
                )
            }.chunked(200).forEach { dao.addPrices(it) }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(REFRESHED_AT, System.currentTimeMillis()).apply()
        context.getSharedPreferences("crop-compass-profile", Context.MODE_PRIVATE).edit()
            .remove("price-refresh-error").apply()
        fetched.size
    }

    private fun parseArrivalDate(raw: String): String {
        val input = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }
        val parsed = input.parse(raw) ?: error("Unexpected arrival_date format: $raw")
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parsed)
    }

    private fun JsonObject.string(name: String): String = get(name)?.takeUnless { it.isJsonNull }?.asString.orEmpty()
    private fun JsonObject.number(name: String): Double = get(name)?.takeUnless { it.isJsonNull }
        ?.asString?.toDoubleOrNull() ?: 0.0
}

class PriceRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        if (PriceRefreshSchedule.enabled(applicationContext)) LivePriceRefresh.refresh(applicationContext)
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        applicationContext.getSharedPreferences("crop-compass-profile", Context.MODE_PRIVATE).edit()
            .putString("price-refresh-error", error.message ?: "Network unavailable").apply()
        Result.retry()
    }
}

object PriceRefreshSchedule {
    fun enabled(context: Context) = context.getSharedPreferences("crop-compass-profile", Context.MODE_PRIVATE)
        .getBoolean("automatic-refresh", true)

    fun ensure(context: Context) {
        if (!enabled(context)) {
            WorkManager.getInstance(context).cancelUniqueWork("karnataka-price-refresh")
            return
        }
        val request = PeriodicWorkRequestBuilder<PriceRefreshWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "karnataka-price-refresh", ExistingPeriodicWorkPolicy.KEEP, request
        )
    }
}
