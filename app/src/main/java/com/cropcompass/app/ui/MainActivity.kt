package com.cropcompass.app.ui

import androidx.appcompat.app.AppCompatDelegate
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.room.withTransaction
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import com.cropcompass.app.R
import com.cropcompass.app.data.db.CropDatabase
import com.cropcompass.app.data.db.Mandi
import com.cropcompass.app.data.db.PriceRecord
import com.cropcompass.app.data.LivePriceRefresh
import com.cropcompass.app.data.PriceRefreshSchedule
import com.cropcompass.app.data.AccountApi
import com.cropcompass.app.data.AccountRequest
import com.cropcompass.app.databinding.ActivityMainBinding
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.zip.GZIPInputStream
import kotlin.math.roundToInt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Four small market tasks hosted in one activity. */
class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val dao by lazy { CropDatabase.get(this).dao() }
    private val prefs by lazy { getSharedPreferences("crop-compass-profile", MODE_PRIVATE) }
    private var selectedTab = "today"
    private var datasetState = ""
    private var latestReportDate = ""
    private var currentPage = "today"
    private var isRefreshingPrices = false
    private var comparePrefillCommodity: String? = null
    private var comparePrefillMarket: String? = null
    private var detailCommodity = ""
    private var detailMarket = ""
    private var transportCommodity = ""
    private var currentLocationOrigin: GeoPoint? = null
    private var originStatusView: TextView? = null
    private var locationJob: Job? = null
    private val datasetVersion = 5
    private var dataReady = false
    private var setupError = false
    private var setupJob: Job? = null
    private lateinit var pageScope: LifecycleCoroutineScope
    private var activeBody: LinearLayout? = null
    private val pageErrors = CoroutineExceptionHandler { _, error ->
        android.util.Log.e("CropCompass", "Screen loading failed", error)
        activeBody?.let { body ->
            empty(body, "This screen could not finish loading. Cached data is retained.")
            button(body, "Retry") { showTab(currentPage) }
        }
    }

    private val radiusOptions = listOf("50 km", "100 km", "150 km", "200 km", "All Karnataka")
    private val defaultRadius get() = prefs.getInt("default-radius", radiusOptions.lastIndex).coerceIn(radiusOptions.indices)
    private val settingsBack = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { showTab("profile") }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("settings-open", currentPage == "settings")
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            val safe = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            // Material bottom navigation handles its own bottom inset.
            root.setPadding(safe.left, safe.top, safe.right, 0)
            insets
        }
        pageScope = lifecycleScope
        binding.bottomNav.setOnItemSelectedListener { item ->
            selectedTab = when (item.itemId) {
                R.id.nav_best -> "best"
                R.id.nav_analytics -> "compare"
                R.id.nav_profile -> "profile"
                else -> "today"
            }
            showTab()
            true
        }
        onBackPressedDispatcher.addCallback(this, settingsBack)
        if (savedInstanceState?.getBoolean("settings-open") == true) {
            binding.bottomNav.selectedItemId = R.id.nav_profile
            showTab("settings")
        } else showTab()
        prepareData()
    }

    private fun prepareData() {
        if (setupJob?.isActive == true) return
        setupError = false
        setupJob = lifecycleScope.launch {
            runCatching {
                datasetState = readBundledState()
                val hasOtherStateRows = dao.mandis().any { it.state != datasetState }
                if (prefs.getInt("dataset-version", 0) != datasetVersion ||
                    dao.priceCount() == 0 || hasOtherStateRows) {
                    seedBundledSnapshot(clearExisting = hasOtherStateRows)
                    prefs.edit().putInt("dataset-version", datasetVersion).apply()
                }
                loadBundledMandiCoordinates()
                latestReportDate = dao.latestDate().orEmpty()
                val savedMandi = prefs.getString("mandi", null)
                if (!savedMandi.isNullOrBlank() && dao.mandis().none {
                    it.name == savedMandi && it.district.equals(prefs.getString("district", null), true)
                }) {
                    prefs.edit().remove("mandi").apply()
                }
                PriceRefreshSchedule.ensure(this@MainActivity)
            }.onFailure {
                if (it is CancellationException) throw it
                setupError = true
                android.util.Log.e("CropCompass", "Bundled data setup failed", it)
                Toast.makeText(this@MainActivity, "Bundled market data could not be loaded.", Toast.LENGTH_LONG).show()
            }
            dataReady = !setupError
            showTab(currentPage)
            if (dataReady && PriceRefreshSchedule.enabled(this@MainActivity) && System.currentTimeMillis() - LivePriceRefresh.lastRefreshed(this@MainActivity) >= 12 * 60 * 60 * 1000L) {
                lifecycleScope.launch { refreshLivePrices(showMessage = false) }
            }
        }
    }

    private fun showTab(pageOverride: String? = null) {
        locationJob?.cancel()
        val page = when (selectedTab) {
            "best" -> "best"
            "compare" -> "compare"
            "profile" -> "profile"
            else -> "today"
        }
        currentPage = pageOverride ?: page
        settingsBack.isEnabled = currentPage == "settings"
        android.util.Log.d("CropCompassNavigation", "Opening $currentPage")
        supportFragmentManager.beginTransaction()
            .replace(binding.content.id, MainTabFragment.newInstance(currentPage))
            .commit()
    }

    internal fun renderTab(tab: String, body: LinearLayout, swipe: SwipeRefreshLayout? = null, scope: LifecycleCoroutineScope) {
        pageScope = scope
        activeBody = body
        if (!dataReady) {
            heading(body, "Crop Compass")
            if (setupError) {
                empty(body, "Market data could not be prepared. Your saved profile is retained. Please retry.")
                button(body, "Retry loading prices") { prepareData(); showTab(currentPage) }
            } else {
                text(body, "Preparing your market prices…", 16, true)
                text(body, "First launch imports offline history. Please keep the app open; later launches use cached data.", 14, false)
                body.addView(ProgressBar(this))
            }
            return
        }
        when (tab) {
            "best" -> bestMandi(body)
            "transport" -> bestMandiResults(body)
            "compare" -> compareDates(body)
            "detail" -> commodityDetail(body)
            "profile" -> profile(body)
            "prices" -> pricesList(body, swipe)
            "settings" -> settings(body)
            else -> todayPrices(body)
        }
    }

    private fun todayPrices(body: LinearLayout) {
        val savedMandi = prefs.getString("mandi", null)?.takeIf { it.isNotBlank() }
        val savedDistrict = prefs.getString("district", null).orEmpty()
        if (savedMandi == null) {
            heading(body, "Latest prices")
            button(body, "Choose your mandi") { showTab("profile") }
        } else {
            heading(body, "Your mandi: $savedMandi, $savedDistrict")
        }
        val reportBadge = badge(
            body,
            if (savedMandi == null) "${datasetState.uppercase()} · LATEST REPORTED ${latestReportDate.ifBlank { "PRICE DATA" }}"
            else "Your mandi's latest report: Loading…"
        )
        text(body, "A quick look at the latest listed mandi prices cached on this device.", 14, false)
        button(body, "Open prices list") { showTab("prices") }
        button(body, "Compare dates") { openCompareDates() }
        val loadingPrices = TextView(this).apply {
            text = "Loading cached reports…"
            textSize = 14f
            setTextColor(getColor(R.color.muted))
            setPadding(0, 8.dp, 0, 8.dp)
        }
        body.addView(loadingPrices, match())
        pageScope.launch(pageErrors) {
            val markets = dao.mandis().associateBy { it.id }
            val selectedMarket = if (savedMandi != null) {
                markets.values.firstOrNull { it.name == savedMandi && it.district.equals(savedDistrict, true) }
            } else {
                null
            }
            if (savedMandi != null) {
                reportBadge.text = "Your mandi's latest report: ${selectedMarket?.let { dao.latestDateForMandi(it.id) }.orEmpty().ifBlank { "not available" }}"
            }
            val rows = if (savedMandi != null) {
                selectedMarket?.let { dao.latestPricesAtMandi(it.id) }.orEmpty()
            } else {
                val recentMarkets = dao.mandisByLatestDate().take(8).map { it.mandiId }
                if (recentMarkets.isEmpty()) emptyList() else dao.latestPricesAtMandis(recentMarkets)
            }
            val cropNames = CropCommodityFilter.crops(rows.map { it.commodity }.distinct()).toSet()
            val latest = rows.filter { it.commodity in cropNames }.groupBy { it.commodity }.values.mapNotNull { reports ->
                reports.maxWithOrNull(compareBy<PriceRecord> { it.date }.thenBy { it.modal })
            }
            body.removeView(loadingPrices)
            if (latest.isEmpty()) {
                empty(body, "Prices are not available yet.")
                return@launch
            }
            val latestByCrop = latest.associateBy { it.commodity }
            val preferredCrop = prefs.getString("crop", null)
            val pinnedPreferred = preferredCrop?.let { latestByCrop[it] }
            val featured = latest.filter { it.commodity != preferredCrop }
                .sortedWith(compareByDescending<PriceRecord> { it.date }.thenBy { it.commodity })
            val now = System.currentTimeMillis()
            val recentReports = featured.filter { ReportAge.days(it.date, now) <= 30 }
            val olderReports = featured.filter { ReportAge.days(it.date, now) > 30 }
            suspend fun showPrice(row: PriceRecord, stale: Boolean) {
                val mandi = markets[row.mandiId]
                val location = listOfNotNull(mandi?.name, mandi?.district, mandi?.state).joinToString(" · ")
                val ageLabel = if (stale) " · STALE · ${ReportAge.label(row.date, now)}" else ""
                val shortSignal = loadSellSignal(row).shortPhrase
                card(body, row.commodity, "₹${row.modal.roundToInt()} / ${displayUnit(row.priceUnit)}", "$location · ${row.date}$ageLabel\n$shortSignal") {
                    openCommodityDetail(row.commodity, mandi?.name.orEmpty())
                }
            }
            pinnedPreferred?.let { showPrice(it, ReportAge.days(it.date, now) > 7) }
            for (row in recentReports.take(if (pinnedPreferred == null) 8 else 7)) {
                showPrice(row, ReportAge.days(row.date, now) > 7)
            }
            text(body, "Search Find mandi for all ${cropNames.size} crops. Report dates vary by crop.", 12, false)
            if (olderReports.isNotEmpty()) {
                text(body, "Older reports", 16, true)
                for (row in olderReports) {
                    val mandi = markets[row.mandiId]
                    val location = listOfNotNull(mandi?.name, mandi?.district, mandi?.state).joinToString(" · ")
                    val shortSignal = loadSellSignal(row).shortPhrase
                    card(body, row.commodity, "₹${row.modal.roundToInt()} / ${displayUnit(row.priceUnit)}", "$location · ${row.date} · STALE · ${ReportAge.label(row.date, now)}\n$shortSignal") {
                        openCommodityDetail(row.commodity, mandi?.name.orEmpty())
                    }
                }
            }
        }
    }

    private fun bestMandi(body: LinearLayout) {
        heading(body, "Find a mandi")
        text(body, "Search a crop to compare its listed prices.", 14, false)
        val search = AutoCompleteTextView(this).apply {
            hint = "Search crops"
            threshold = 1
            setSingleLine(true)
            minHeight = 52.dp
        }
        body.addView(search, match())
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(results, match())
        pageScope.launch(pageErrors) {
            val crops = CropCommodityFilter.crops(dao.commodities())
            search.setAdapter(ArrayAdapter(this@MainActivity, android.R.layout.simple_dropdown_item_1line, crops))
            suspend fun update(query: String) {
                results.removeAllViews()
                if (query.isBlank()) {
                    empty(results, "Search for a crop to compare available mandis.")
                    return
                }
                val exactCrop = crops.firstOrNull { it.equals(query.trim(), ignoreCase = true) }
                val cropMatches = if (exactCrop != null) setOf(exactCrop) else {
                    crops.filter { it.contains(query.trim(), ignoreCase = true) }.toSet()
                }
                val matches = dao.latestPricesForCommodities(cropMatches.toList())
                    .groupBy { it.commodity }
                    .values.flatMap { rows ->
                        rows.groupBy { it.mandiId to it.variety }.mapNotNull { (_, marketRows) ->
                            marketRows.maxByOrNull { it.date }
                        }
                    }.sortedByDescending { it.modal }
                val markets = dao.mandis().associateBy { it.id }
                if (matches.isEmpty()) {
                    empty(results, "No matching crop. Try a different crop name.")
                    return
                }
                val winner = matches.first()
                val bestMarket = markets[winner.mandiId]
                val bestLocation = listOfNotNull(bestMarket?.name, bestMarket?.district, bestMarket?.state).joinToString(" · ")
                button(results, "Best mandi for me") { openBestMandi(winner.commodity) }
                card(results, "Best listed price · ${winner.commodity}", "₹${winner.modal.roundToInt()} / ${displayUnit(winner.priceUnit)}", "$bestLocation · ${winner.date}") {
                    openCommodityDetail(winner.commodity, bestMarket?.name.orEmpty())
                }
                val preferredMandi = prefs.getString("mandi", null)
                val preferredDistrict = prefs.getString("district", null)
                val personalPrice = matches.firstOrNull { row ->
                    val market = markets[row.mandiId]
                    market != null && market.name == preferredMandi && market.district.equals(preferredDistrict, true)
                }
                if (personalPrice != null && personalPrice.mandiId != winner.mandiId) {
                    val market = markets[personalPrice.mandiId]
                    val location = listOfNotNull(market?.name, market?.district, market?.state).joinToString(" · ")
                    card(results, "Your mandi · ${personalPrice.commodity}", "₹${personalPrice.modal.roundToInt()} / ${displayUnit(personalPrice.priceUnit)}", "$location · ${personalPrice.date}") {
                        openCommodityDetail(personalPrice.commodity, market?.name.orEmpty())
                    }
                }
                text(results, "Other markets", 16, true)
                pagedRows(results, matches.drop(1)) { container, row ->
                    val market = markets[row.mandiId]
                    val location = listOfNotNull(market?.district, market?.state).joinToString(" · ")
                    val varietyLabel = row.variety.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    card(container, (market?.name ?: "Mandi") + varietyLabel, "₹${row.modal.roundToInt()} / ${displayUnit(row.priceUnit)}", "$location · ${row.date}") {
                        openCommodityDetail(row.commodity, market?.name.orEmpty())
                    }
                }
            }
            val preferredCrop = prefs.getString("crop", "").orEmpty()
            search.setText(preferredCrop, false)
            var searchUpdate: Job? = null
            search.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    searchUpdate?.cancel()
                    val query = s?.toString().orEmpty()
                    searchUpdate = pageScope.launch(pageErrors) { delay(250); update(query) }
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
            update(preferredCrop)
        }
    }

    private fun openBestMandi(commodity: String) {
        transportCommodity = commodity
        currentLocationOrigin = null
        showTab("transport")
    }

    private fun bestMandiResults(body: LinearLayout) {
        heading(body, "Best mandi for me")
        text(body, "Commodity · $transportCommodity", 15, true)
        text(body, "Transport-adjusted income estimate", 13, false)
        text(body, "Variety / Grade", 14, true)
        val varietyGradeSelector = Spinner(this)
        var varietyGradeOptions = emptyList<VarietyGrade>()
        varietyGradeSelector.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Loading reported varieties and grades…"))
        body.addView(varietyGradeSelector, match())
        text(body, "Quantity in quintals", 13, false)

        val quantity = EditText(this).apply {
            hint = "Quantity in quintals"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine(true)
            setText("10")
            minHeight = 52.dp
        }
        body.addView(quantity, match())

        val originStatus = TextView(this).apply {
            textSize = 13f
            setTextColor(getColor(R.color.muted))
            setPadding(0, 6.dp, 0, 4.dp)
        }
        originStatusView = originStatus
        body.addView(originStatus, match())
        button(body, "Use current location") { requestCurrentLocation() }

        text(body, "Search radius (estimated road distance)", 14, true)
        val radius = Spinner(this)
        radius.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, radiusOptions)
        radius.setSelection(defaultRadius, false)
        body.addView(radius, match())

        text(body, "Transport rate · Rs per quintal per km · assumption", 13, false)
        val transportRate = EditText(this).apply {
            hint = "Enter assumed transport rate"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine(true)
            setText(prefs.getString("transport-rate-rs-per-quintal-km", null).orEmpty().ifBlank { "0.25" })
            minHeight = 52.dp
        }
        body.addView(transportRate, match())

        val output = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(output, match())
        pageScope.launch(pageErrors) {
            val mandis = withContext(Dispatchers.IO) { dao.mandis() }
            val availableRows = withContext(Dispatchers.IO) {
                groupPriceRowsByAge(
                    dao.comparisonHistory(transportCommodity, null).filter { it.priceUnit == "Rs./Quintal" },
                    System.currentTimeMillis()
                ).let { it.current + it.stale }
            }
            varietyGradeOptions = availableVarietyGrades(availableRows)
            val defaultVarietyGrade = mostReportedVarietyGrade(groupPriceRowsByAge(availableRows, System.currentTimeMillis()).current)
                ?: mostReportedVarietyGrade(availableRows)
            varietyGradeSelector.adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                varietyGradeOptions.map { it.label() }.ifEmpty { listOf("No current variety/grade reports") }
            )
            defaultVarietyGrade?.let { selected ->
                varietyGradeSelector.setSelection(varietyGradeOptions.indexOf(selected).coerceAtLeast(0), false)
            }
            val savedMarket = prefs.getString("mandi", null)
            val savedDistrict = prefs.getString("district", null).orEmpty()
            val savedMandi = mandis.firstOrNull { it.name == savedMarket && it.district.equals(savedDistrict, true) }
            originStatus.text = originDescription(savedMandi)
            val currentReports = groupPriceRowsByAge(availableRows, System.currentTimeMillis()).current
            if (currentReports.isEmpty()) {
                val latestDate = withContext(Dispatchers.IO) {
                    dao.comparisonHistory(transportCommodity, null).maxOfOrNull { it.date }
                }
                empty(output, "No reports in the last 7 days. Latest report: ${latestDate ?: "none"}. Fresh net-income ranking is unavailable.")
                latestPricePerMandi(availableRows).forEach { row ->
                    card(output, "${row.market} · ${row.variety} · Grade ${row.grade.ifBlank { "not reported" }}",
                        "₹${row.modal.roundToInt()} / quintal", "${row.date} · stale, excluded from ranking")
                }
            }

            fun calculate() {
                val quantityValue = quantity.text.toString().toDoubleOrNull()
                val rateValue = transportRate.text.toString().toDoubleOrNull()
                val origin = currentLocationOrigin ?: savedMandi?.let(::coordinatesFor)
                when {
                    quantityValue == null || !quantityValue.isFinite() || quantityValue <= 0.0 -> Toast.makeText(this@MainActivity, "Enter a quantity greater than zero.", Toast.LENGTH_LONG).show()
                    rateValue == null || !rateValue.isFinite() || rateValue < 0.0 -> Toast.makeText(this@MainActivity, "Enter an assumed transport rate.", Toast.LENGTH_LONG).show()
                    currentReports.isEmpty() -> Toast.makeText(this@MainActivity, "No fresh reports; stale prices are shown without ranking.", Toast.LENGTH_LONG).show()
                    origin == null -> Toast.makeText(this@MainActivity, "Choose a mandi in Profile or allow current location.", Toast.LENGTH_LONG).show()
                    else -> {
                        prefs.edit().putString("transport-rate-rs-per-quintal-km", rateValue.toString()).apply()
                        output.removeAllViews()
                        pageScope.launch(pageErrors) {
                            val records = withContext(Dispatchers.IO) {
                                dao.comparisonHistory(transportCommodity, null)
                                    .filter { it.priceUnit == "Rs./Quintal" }
                            }
                            val groups = groupPriceRowsByAge(records, System.currentTimeMillis())
                            val marketsById = mandis.associateBy { it.id }
                            val selectedVarietyGrade = varietyGradeOptions.getOrNull(varietyGradeSelector.selectedItemPosition)
                            if (selectedVarietyGrade == null) {
                                empty(output, "No current variety/grade reports are available for this crop.")
                                return@launch
                            }
                            val selectedRows = latestRowsForVarietyGrade(groups.current, selectedVarietyGrade)
                            val allCurrentOffers = selectedRows.mapNotNull { record ->
                                val market = marketsById[record.mandiId] ?: return@mapNotNull null
                                buildMandiOffer(market, origin, record, quantityValue, rateValue)
                            }
                            val missingCoordinates = selectedRows.count { record ->
                                marketsById[record.mandiId]?.let { coordinatesFor(it) == null } ?: true
                            }
                            val selectedRadius = when (radius.selectedItemPosition) {
                                0 -> 50.0
                                1 -> 100.0
                                2 -> 150.0
                                3 -> 200.0
                                else -> null
                            }
                            val ranked = rankNetIncome(allCurrentOffers.filter { withinRadius(it.roadDistanceKm, selectedRadius) })
                            if (ranked.isEmpty()) {
                                empty(output, "No reports from the last 7 days for ${selectedVarietyGrade.label()} with usable coordinates in this radius. Try a wider radius or another reported variety/grade.")
                            } else {
                                val bestNet = ranked.first()
                                val highestPrice = ranked.maxByOrNull { it.price.modal }!!
                                text(output, "Ranking · ${selectedVarietyGrade.label()}", 12, false)
                                ranked.forEachIndexed { index, offer ->
                                    val isHighest = offer.mandi.id == highestPrice.mandi.id
                                    val badges = buildList {
                                        if (index == 0) add("Best net income")
                                        if (isHighest) add("Highest price")
                                    }
                                    val title = offer.mandi.name
                                    val detail = buildString {
                                        append("Modal ₹${offer.price.modal.roundToInt()} · ")
                                        append("Estimated road distance to ${coordinateLabel(offer.mandi)}: ")
                                        append("${String.format(Locale.getDefault(), "%.1f", offer.roadDistanceKm)} km · ")
                                        append("Transport ₹${offer.transportCost.roundToInt()} · Price ${offer.price.date}")
                                    }
                                    card(output, title, "Net ₹${offer.netIncome.roundToInt()} for ${quantityValue.toIntIfWhole()} quintals", detail, badges = badges)
                                }
                                if (highestPrice.mandi.id != bestNet.mandi.id) {
                                    val difference = (bestNet.netIncome - highestPrice.netIncome).coerceAtLeast(0.0)
                                    text(output, "Higher price at ${highestPrice.mandi.name}, but after transport it nets ₹${difference.roundToInt()} less than ${bestNet.mandi.name}.", 14, false)
                                }
                                if (ranked.size >= 2) {
                                    val sensitivity = rankChangeThreshold(ranked[0], ranked[1])
                                    val sensitivityText = sensitivity?.let { (side, value) ->
                                        "Rank changes if transport rate is $side Rs ${String.format(Locale.getDefault(), "%.2f", value)} per quintal per km."
                                    } ?: "The top-two ranking does not change at any nonnegative transport rate."
                                    text(output, sensitivityText, 12, false)
                                }
                                addNetIncomeChart(output, ranked.take(5))
                            }
                            if (missingCoordinates > 0) text(output, "$missingCoordinates mandis omitted because coordinates are unavailable.", 12, false)
                            val staleRows = latestRowsForVarietyGrade(groups.stale, selectedVarietyGrade).mapNotNull { record ->
                                val market = marketsById[record.mandiId] ?: return@mapNotNull null
                                buildMandiOffer(market, origin, record, quantityValue, rateValue)
                            }.filter { withinRadius(it.roadDistanceKm, selectedRadius) }
                            if (staleRows.isNotEmpty()) {
                                text(output, "Stale prices · 8–30 days · excluded from ranking", 15, true)
                                staleRows.sortedByDescending { it.price.date }.forEach { offer ->
                                    card(output, "${offer.mandi.name} · ${offer.price.variety} · Grade ${offer.price.grade.ifBlank { "not reported" }}", "₹${offer.price.modal.roundToInt()} / quintal", "${offer.price.date} · stale, excluded")
                                }
                            }
                            val otherGradeRows = latestRowsByMandiAndGrade(groups.current, selectedVarietyGrade.variety)
                                .filter { it.grade != selectedVarietyGrade.grade }
                            val otherGradeOffers = otherGradeRows.mapNotNull { record ->
                                val market = marketsById[record.mandiId] ?: return@mapNotNull null
                                buildMandiOffer(market, origin, record, quantityValue, rateValue)
                            }.filter { withinRadius(it.roadDistanceKm, selectedRadius) }
                            if (otherGradeOffers.isNotEmpty()) {
                                text(output, "Other grades · not ranked", 15, true)
                                otherGradeOffers.sortedByDescending { it.price.date }.forEach { offer ->
                                    val gradeLabel = offer.price.grade.ifBlank { "not reported" }
                                    card(output, "${offer.mandi.name} · Grade $gradeLabel", "Modal ₹${offer.price.modal.roundToInt()}", "${offer.price.date} · ${offer.price.variety.ifBlank { "Variety not reported" }} · not included in ranking")
                                }
                            }
                            text(output, "Road distance is straight-line distance × 1.3, not a mapped route. Town and district centres are approximate, not market gates. Only Rs./Quintal rows are included for quintal quantities. Actual prices depend on variety, grade, and quality.", 12, false)
                        }
                    }
                }
            }
            button(body, "Calculate net income") {
                when {
                    locationJob?.isActive == true -> Toast.makeText(this@MainActivity, "Waiting for location…", Toast.LENGTH_SHORT).show()
                    currentLocationOrigin != null -> readCurrentLocation { calculate() }
                    else -> calculate()
                }
            }
        }
    }

    private fun Double.toIntIfWhole(): String = if (this % 1.0 == 0.0) toInt().toString() else toString()

    private fun originDescription(mandi: Mandi?): String {
        if (currentLocationOrigin != null) return "Origin · current location"
        if (mandi == null) return "Origin not set · choose your mandi in Profile or use current location"
        val qualifier = if (coordinatesFor(mandi) == null) " · coordinates unavailable" else " · ${coordinateLabel(mandi)}"
        return "Origin · ${mandi.name}, ${mandi.district}$qualifier"
    }

    private suspend fun loadSellSignal(row: PriceRecord): SellSignalResult = withContext(Dispatchers.IO) {
        val history = dao.sellSignalHistory(row.mandiId, row.commodity, row.variety, row.grade, row.priceUnit)
        analyzeSellSignal(row, history)
    }

    private fun sellEstimateDetail(result: SellSignalResult): String {
        if (!result.hasEnoughHistory) return "Not enough history yet"
        val average = "30-day average ₹${result.average30Day?.roundToInt()}"
        val estimate = result.estimate7Day
        val mae = result.maeLast7Days
        if (estimate == null || mae == null || result.backtestCount < SELL_SIGNAL_MIN_BACKTEST_POINTS) return average
        return "$average · 7-day estimate ₹${estimate.roundToInt()} · Backtest MAE ₹${mae.roundToInt()} (${result.backtestCount} points) · Estimate, not advice"
    }

    private fun addNetIncomeChart(parent: LinearLayout, offers: List<MandiOffer>) {
        if (offers.isEmpty()) return
        text(parent, "Net income · top ${offers.size}", 15, true)
        val chart = com.github.mikephil.charting.charts.BarChart(this)
        val entries = offers.mapIndexed { index, offer -> com.github.mikephil.charting.data.BarEntry(index.toFloat(), offer.netIncome.toFloat()) }
        val set = com.github.mikephil.charting.data.BarDataSet(entries, "Net income (₹)").apply {
            color = getColor(R.color.green)
            valueTextColor = getColor(R.color.ink)
            valueTextSize = 9f
        }
        chart.data = com.github.mikephil.charting.data.BarData(set).apply { barWidth = 0.62f }
        chart.xAxis.apply {
            position = com.github.mikephil.charting.components.XAxis.XAxisPosition.BOTTOM
            granularity = 1f
            valueFormatter = com.github.mikephil.charting.formatter.IndexAxisValueFormatter(offers.map { it.mandi.name })
            textSize = 9f
            setDrawGridLines(false)
        }
        chart.axisRight.isEnabled = false
        chart.axisLeft.valueFormatter = object : com.github.mikephil.charting.formatter.ValueFormatter() {
            override fun getFormattedValue(value: Float) = "₹${value.roundToInt()}"
        }
        chart.description.isEnabled = false
        chart.legend.isEnabled = false
        chart.setScaleEnabled(false)
        chart.setExtraOffsets(12f, 8f, 12f, 10f)
        val container = MaterialCardView(this).apply {
            radius = 18.dp.toFloat()
            cardElevation = 0f
            setCardBackgroundColor(getColor(R.color.card_surface))
            addView(chart, android.view.ViewGroup.LayoutParams(-1, 250.dp))
        }
        parent.addView(container, LinearLayout.LayoutParams(-1, 250.dp).apply { topMargin = 10.dp })
    }

    private fun requestCurrentLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            readCurrentLocation()
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                LOCATION_PERMISSION_REQUEST
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun readCurrentLocation(onReady: () -> Unit = {}) {
        currentLocationOrigin = null
        locationJob?.cancel()
        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        val precise = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val providers = manager.getProviders(true).filter {
            it == LocationManager.NETWORK_PROVIDER || precise && it == LocationManager.GPS_PROVIDER
        }
        if (providers.isEmpty()) {
            originStatusView?.text = "Current location is unavailable; saved origin remains selected."
            return
        }
        originStatusView?.text = "Getting current location…"
        locationJob = pageScope.launch(pageErrors) {
            var best: Location? = null
            val ready = kotlinx.coroutines.CompletableDeferred<Location>()
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    val age = android.os.SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos
                    if (age !in 0L..10_000_000_000L || !location.hasAccuracy() ||
                        !location.accuracy.isFinite() || location.accuracy < 0f) return
                    if (location.accuracy < (best?.accuracy ?: Float.MAX_VALUE)) best = location
                    if (location.accuracy <= 25f || !precise) ready.complete(location)
                }
                @Deprecated("Deprecated by Android") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            val fix = try {
                val registered = providers.count { provider ->
                    runCatching { manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper()) }.isSuccess
                }
                // Give GPS a chance to improve a network fix before accepting it.
                if (registered == 0) null else kotlinx.coroutines.withTimeoutOrNull(6000) { ready.await() }
                    ?: best ?: kotlinx.coroutines.withTimeoutOrNull(14000) {
                        while (best == null) delay(250)
                        best
                    }
            } finally {
                manager.removeUpdates(listener)
            }
            if (fix == null) {
                originStatusView?.text = "No location fix received. Set your mandi in Profile, or enable device location and retry."
            } else {
                setCurrentLocation(fix)
                if (currentLocationOrigin != null) onReady()
            }
        }
    }

    private fun setCurrentLocation(location: Location) {
        val point = GeoPoint(location.latitude, location.longitude)
        if (!isSupportedOrigin(point)) {
            currentLocationOrigin = null
            originStatusView?.text = "Device location is outside the supported Karnataka area. Choose your mandi in Profile; saved origin will be used if available."
            return
        }
        currentLocationOrigin = point
        originStatusView?.text = "Origin · current location (${String.format(Locale.US, "%.5f, %.5f", location.latitude, location.longitude)}) · ±${location.accuracy.roundToInt()} m"
    }

    override fun onStop() {
        locationJob?.cancel()
        super.onStop()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQUEST && grantResults.any { it == PackageManager.PERMISSION_GRANTED }) readCurrentLocation()
        else if (requestCode == LOCATION_PERMISSION_REQUEST) originStatusView?.text = "Location permission not granted; saved origin remains selected."
    }

    private fun profile(body: LinearLayout) {
        val token = runCatching { AccountApi.token(this) }.getOrNull()
        val header = LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        val profileTitle = TextView(this).apply {
            text = if (token == null) "Your profile" else prefs.getString("name", "").orEmpty().ifBlank { "Your account" }
            textSize = 26f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.ink))
        }
        header.addView(profileTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (token != null) {
            com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                text = "Log out"
                setIconResource(R.drawable.ic_logout)
                iconGravity = com.google.android.material.button.MaterialButton.ICON_GRAVITY_END
                iconTint = android.content.res.ColorStateList.valueOf(getColor(R.color.green_dark))
                iconSize = 23.dp
                iconPadding = 7.dp
                setPaddingRelative(10.dp, 0, 12.dp, 0)
                minimumHeight = 48.dp
                setTextColor(getColor(R.color.green_dark))
                setOnClickListener {
                    if (accountRequestRunning) return@setOnClickListener
                    leaveAccount()
                    showTab("profile")
                }
            }.also { header.addView(it) }
        }
        val settingsButton = ImageButton(this).apply {
            setPadding(11.dp, 11.dp, 11.dp, 11.dp)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setImageResource(R.drawable.ic_settings)
            contentDescription = "Settings · Data & refresh"
            androidx.appcompat.widget.TooltipCompat.setTooltipText(this, contentDescription)
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33256B45),
                android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(getColor(R.color.card_surface))
                }, null
            )
            setOnClickListener { showTab("settings") }
        }
        body.pageHeader(header, settingsButton)
        text(body, if (token == null) "Guest · Preferences stay on this device. Log in to sync across devices." else "Save preferences to update your account and this device.", 14, false)
        val email = EditText(this).apply {
            hint = "Email address"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setSingleLine(true)
            if (token != null) setText(prefs.getString("account-email", ""))
            minHeight = 52.dp
        }
        val password = EditText(this).apply {
            hint = "Password (8+ characters)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            minHeight = 52.dp
        }
        val name = EditText(this).apply {
            hint = "Your name"
            setSingleLine(true)
            setText(prefs.getString("name", ""))
            minHeight = 52.dp
        }
        val district = Spinner(this).apply { contentDescription = "Your district"; tag = "profile-district" }
        val mandi = Spinner(this).apply { contentDescription = "Your mandi"; tag = "profile-mandi" }
        val crop = Spinner(this).apply { contentDescription = "Preferred crop" }
        val sync = if (token != null) badge(body, "Checking account…") else null
        val identityLine = if (token != null) TextView(this).apply {
            text = listOf(prefs.getString("name", "").orEmpty(), prefs.getString("account-email", "").orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = 14f
            setTextColor(getColor(R.color.muted))
            setPadding(0, 4.dp, 0, 8.dp)
        }.also { body.addView(it, match()) } else null
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 6.dp, 16.dp, 12.dp)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 18.dp.toFloat()
                setColor(getColor(R.color.card_surface))
                setStroke(1.dp, getColor(R.color.pale_green))
            }
        }
        body.addView(fields, match().apply { topMargin = 6.dp; bottomMargin = 12.dp })
        val selectors = listOf(district, mandi, crop)
        selectors.forEach { it.minimumHeight = 48.dp; it.isEnabled = false }
        text(fields, "District", 14, true)
        fields.addView(district, match())
        text(fields, "Mandi", 14, true)
        fields.addView(mandi, match())
        text(fields, "Preferred crop", 14, true)
        fields.addView(crop, match())
        pageScope.launch(pageErrors) {
            val (crops, districts) = withContext(Dispatchers.IO) { CropCommodityFilter.crops(dao.commodities()) to dao.districtsWithPrices() }
            crop.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, crops)
            crop.setSelection(crops.indexOf(prefs.getString("crop", null)).coerceAtLeast(0))
            district.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, districts)
            val savedDistrictIndex = districts.indexOfFirst { it.equals(prefs.getString("district", null), true) }.coerceAtLeast(0)
            if (districts.isNotEmpty()) district.setSelection(savedDistrictIndex, false)
            suspend fun updateMandis(preferredName: String?) {
                val position = district.selectedItemPosition
                val reports = districts.getOrNull(position)?.let { chosen ->
                    withContext(Dispatchers.IO) { dao.mandisWithLatestDate(chosen) }
                }.orEmpty()
                if (position != district.selectedItemPosition) return
                val entries = reports.map { "${it.name} · latest ${it.latestDate}" }
                mandi.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, entries)
                val index = reports.indexOfFirst { it.name.equals(preferredName, true) }
                if (index >= 0) mandi.setSelection(index, false)
            }
            if (districts.isNotEmpty()) updateMandis(prefs.getString("mandi", null))
            var loadedDistrict = district.selectedItemPosition
            var applyingProfile = true
            district.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    if (!applyingProfile && position != loadedDistrict) {
                        loadedDistrict = position
                        mandi.adapter = null
                        pageScope.launch(pageErrors) { updateMandis(null) }
                    }
                }
            }
            if (token != null) {
                runCatching { AccountApi.getProfile(this@MainActivity) }.onSuccess { user ->
                    profileTitle.text = user.name.ifBlank { "Your account" }
                    name.setText(user.name)
                    identityLine?.text = listOf(user.name, user.email).filter { it.isNotBlank() }.joinToString(" · ")
                    prefs.edit().putBoolean("account-active", true).putString("account-email", user.email).apply()
                    val districtIndex = districts.indexOfFirst { it.equals(user.district, true) }
                    if (districtIndex >= 0) district.setSelection(districtIndex, false)
                    loadedDistrict = district.selectedItemPosition
                    updateMandis(user.mandi)
                    sync?.text = "Synced"
                    crop.setSelection(crops.indexOf(user.preferredCrop).coerceAtLeast(0))
                    saveAccountProfile(user.email, user.name, user.district, user.mandi.orEmpty(), user.preferredCrop)
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    sync?.text = "Offline · Showing last saved preferences"
                    if (error is retrofit2.HttpException && error.code() == 401) {
                        leaveAccount()
                        Toast.makeText(this@MainActivity, "Session expired. Log in again.", Toast.LENGTH_LONG).show()
                        showTab("profile")
                    } else Toast.makeText(this@MainActivity, "Could not sync profile. Check your connection.", Toast.LENGTH_LONG).show()
                }
            }
            applyingProfile = false
            selectors.forEach { it.isEnabled = true }
        }
        if (token == null) {
            button(body, "Save preferences") {
                if (!mandi.isEnabled || mandi.selectedItem == null) return@button
                saveLocalProfile(name, district, mandi, crop)
                Toast.makeText(this, "Preferences saved on this device.", Toast.LENGTH_SHORT).show()
                binding.bottomNav.selectedItemId = R.id.nav_home
            }
            val actions = LinearLayout(this)
            body.addView(actions, match())
            button(actions, "Log in") {
                showAccountDialog(false, name, email, password) { dialog ->
                    val request = AccountRequest(email.text.toString().trim(), password.text.toString())
                    if (request.email.isBlank() || request.password.isNullOrBlank()) {
                        Toast.makeText(this, "Enter your email and password.", Toast.LENGTH_LONG).show()
                    } else accountAction("Logging in…") {
                        val user = AccountApi.logIn(this@MainActivity, request)
                        saveAccountProfile(user.email, user.name, user.district, user.mandi.orEmpty(), user.preferredCrop)
                        dialog.dismiss()
                        Toast.makeText(this@MainActivity, "Logged in. Profile synced.", Toast.LENGTH_SHORT).show()
                        showTab("profile")
                    }
                }
            }
            button(actions, "Sign up") {
                if (!mandi.isEnabled || mandi.selectedItem == null) return@button
                showAccountDialog(true, name, email, password) { dialog ->
                    val request = accountRequest(email.text.toString(), password.text.toString(), name, district, mandi, crop)
                    when {
                        request.email.isBlank() || request.district.isNullOrBlank() || request.preferredCrop.isNullOrBlank() ->
                            Toast.makeText(this, "Choose your district, mandi, and preferred crop.", Toast.LENGTH_LONG).show()
                        (request.password?.length ?: 0) < 8 -> Toast.makeText(this, "Password must be at least 8 characters.", Toast.LENGTH_LONG).show()
                        else -> accountAction("Creating account…") {
                            val user = AccountApi.signUp(this@MainActivity, request)
                            saveAccountProfile(user.email, user.name, user.district, user.mandi.orEmpty(), user.preferredCrop)
                            dialog.dismiss()
                            Toast.makeText(this@MainActivity, "Account created and profile synced.", Toast.LENGTH_SHORT).show()
                            showTab("profile")
                        }
                    }
                }
            }
        } else {
            button(body, "Save preferences") {
                if (!mandi.isEnabled || mandi.selectedItem == null) return@button
                val request = accountRequest(prefs.getString("account-email", "").orEmpty(), "", name, district, mandi, crop)
                if (request.district.isNullOrBlank() || request.preferredCrop.isNullOrBlank()) {
                    Toast.makeText(this, "Choose your district, mandi, and preferred crop.", Toast.LENGTH_LONG).show()
                } else accountAction("Saving profile…") {
                    val user = AccountApi.updateProfile(this@MainActivity, request)
                    saveAccountProfile(user.email, user.name, user.district, user.mandi.orEmpty(), user.preferredCrop)
                    Toast.makeText(this@MainActivity, "Profile synced to your account.", Toast.LENGTH_SHORT).show()
                    showTab("profile")
                }
            }
        }
    }

    private fun showAccountDialog(
        signUp: Boolean,
        name: EditText,
        email: EditText,
        password: EditText,
        submit: (androidx.appcompat.app.AlertDialog) -> Unit
    ) {
        // A signed-in account must be logged out before another auth form can open.
        if (AccountApi.token(this) != null) return
        val originalName = name.text.toString()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp, 8.dp, 20.dp, 8.dp)
        }
        fun field(input: EditText) {
            val layout = com.google.android.material.textfield.TextInputLayout(this).apply {
                boxBackgroundMode = com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE
                hint = input.hint
                if (input === password) endIconMode = com.google.android.material.textfield.TextInputLayout.END_ICON_PASSWORD_TOGGLE

            }
            input.typeface = android.graphics.Typeface.DEFAULT
            input.textSize = 15f
            input.background = null
            input.setPadding(12.dp, 12.dp, 12.dp, 12.dp)
            layout.addView(input, match())
            layout.isHintEnabled = false // Restore hints to the attached input for accessibility.
            panel.addView(layout, match().apply { bottomMargin = 12.dp })
        }
        text(panel, if (signUp) "Create an account with your selected mandi and crop." else "Continue to your saved mandi and crop.", 14, false)
        if (signUp) field(name)
        field(email)
        password.transformationMethod = android.text.method.PasswordTransformationMethod.getInstance()
        password.hint = if (signUp) "Password (8+ characters)" else "Password"
        field(password)
        lateinit var dialog: androidx.appcompat.app.AlertDialog
        button(panel, if (signUp) "Sign up" else "Log in") { submit(dialog) }
        if (signUp) text(panel, "Passwords are stored as salted hashes by the account service.", 12, false)
        val scroll = ScrollView(this).apply { addView(panel) }
        dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle(if (signUp) "Sign up" else "Log in")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnDismissListener {
            listOf(name, email, password).forEach { input ->
                (input.parent as? android.view.ViewGroup)?.removeView(input)
            }
            panel.removeAllViews()
            password.text.clear()
            name.setText(originalName)
        }
        dialog.show()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
    }

    private fun accountRequest(email: String, password: String, name: EditText, district: Spinner, mandi: Spinner, crop: Spinner) =
        AccountRequest(email.trim(), password, name.text.toString().trim(), district.selectedItem?.toString().orEmpty(), crop.selectedItem?.toString().orEmpty(), selectedMandiName(mandi))

    private fun selectedMandiName(mandi: Spinner): String? = mandi.selectedItem?.toString()
        ?.substringBefore(" · latest ")?.takeIf { it.isNotBlank() }

    private fun saveLocalProfile(name: EditText, district: Spinner, mandi: Spinner, crop: Spinner) {
        prefs.edit().putString("name", name.text.toString().trim())
            .putString("district", district.selectedItem?.toString().orEmpty())
            .putString("mandi", selectedMandiName(mandi).orEmpty())
            .putString("crop", crop.selectedItem?.toString().orEmpty()).apply()
    }

    private val profileKeys = listOf("name", "district", "mandi", "crop")

    private fun leaveAccount() {
        AccountApi.clearSession(this)
        val editor = prefs.edit().remove("account-email").remove("account-active")
        for (key in profileKeys) {
            editor.putString(key, prefs.getString("guest-$key", null)).remove("guest-$key")
        }
        editor.apply()
    }

    private fun saveAccountProfile(email: String, name: String, district: String, mandi: String, crop: String) {
        val editor = prefs.edit()
        if (!prefs.getBoolean("account-active", false)) {
            for (key in profileKeys) editor.putString("guest-$key", prefs.getString(key, null))
        }
        editor.putBoolean("account-active", true).putString("account-email", email).putString("name", name)
            .putString("district", district).putString("mandi", mandi).putString("crop", crop).apply()
    }

    private var accountRequestRunning = false

    private fun accountAction(workingMessage: String, action: suspend () -> Unit) {
        if (accountRequestRunning) return
        accountRequestRunning = true
        Toast.makeText(this, workingMessage, Toast.LENGTH_SHORT).show()
        pageScope.launch(pageErrors) {
            try { runCatching { action() }.onFailure { error ->
                if (error is CancellationException) throw error
                android.util.Log.w("CropCompass", "Account request failed", error)
                val message = if (error is retrofit2.HttpException) {
                    when (error.code()) {
                        409 -> "An account with this email already exists. Log in instead."
                        401 -> "Email or password is incorrect."
                        else -> "Account service error (${error.code()})."
                    }
                } else if (error is java.io.IOException && com.cropcompass.app.BuildConfig.BACKEND_BASE_URL.startsWith("http://10.0.2.2:")) {
                    "Local account server unavailable. Check the Mac server and USB debugging connection."
                } else error.message?.takeIf { it.contains("backend URL") }
                    ?: "Could not reach the account service. Check that the backend is running."
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
            } } finally { accountRequestRunning = false }
        }
    }

    private fun pricesList(body: LinearLayout, swipe: SwipeRefreshLayout?) {
        heading(body, "Prices")
        val asOf = TextView(this).apply { textSize = 14f; setTextColor(getColor(R.color.muted)); setPadding(0, 4.dp, 0, 8.dp) }
        val refreshed = TextView(this).apply { textSize = 12f; setTextColor(getColor(R.color.muted)); setPadding(0, 0, 0, 8.dp) }
        body.addView(asOf, match())
        body.addView(refreshed, match())
        button(body, "Data & refresh settings") { showTab("settings") }
        button(body, "Compare dates") { openCompareDates() }
        val rowsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(rowsContainer, match())
        val refreshLayout = swipe
        refreshLayout?.setOnRefreshListener {
            pageScope.launch(pageErrors) {
                refreshLivePrices(showMessage = true)
                refreshLayout.isRefreshing = false
                if (currentPage == "prices") showTab("prices")
            }
        }
        pageScope.launch(pageErrors) {
            val allCrops = CropCommodityFilter.crops(dao.commodities())
            val rows = if (allCrops.isEmpty()) emptyList() else dao.latestPricesForCommodities(allCrops)
            val markets = dao.mandis().associateBy { it.id }
            val latest = rows.sortedWith(compareByDescending<PriceRecord> { it.date }.thenBy { it.commodity }).take(150)
            val newest = latest.maxOfOrNull { it.date }.orEmpty()
            asOf.text = "Prices as of ${newest.ifBlank { "no report yet" }} · Karnataka"
            val refreshedAt = LivePriceRefresh.lastRefreshed(this@MainActivity)
            refreshed.text = if (refreshedAt > 0) "Last refreshed ${SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()).format(Date(refreshedAt))}" else "Last refreshed: not yet"
            if (latest.isEmpty()) {
                empty(rowsContainer, "No cached price reports are available.")
                return@launch
            }
            if (rows.size > latest.size) text(rowsContainer, "Showing the newest ${latest.size} of ${rows.size} market reports.", 12, false)
            val previousReports = withContext(Dispatchers.IO) {
                latest.associateWith { row -> dao.previousReport(row.market, row.commodity, row.variety, row.date) }
            }
            pagedRows(rowsContainer, latest) { container, row ->
                val market = markets[row.mandiId]
                val previous = previousReports[row]
                val delta = previous?.let { row.modal - it.modal }
                val change = when {
                    delta == null -> "No previous report"
                    delta > 0 -> "↑ ₹${delta.roundToInt()} vs previous report"
                    delta < 0 -> "↓ ₹${(-delta).roundToInt()} vs previous report"
                    else -> "No change vs previous report"
                }
                val ageDays = ((System.currentTimeMillis() - parseIsoDate(row.date)) / 86_400_000L).coerceAtLeast(0)
                val stale = if (ageDays >= 7) " · STALE (${ageDays}d)" else ""
                val location = listOfNotNull(market?.name, market?.district).joinToString(" · ")
                card(container, "${row.commodity}${row.variety.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}",
                    "₹${row.modal.roundToInt()} / ${displayUnit(row.priceUnit)}", "$location · ${row.date}$stale\n$change") {
                    openCommodityDetail(row.commodity, market?.name.orEmpty())
                }
            }
        }
    }

    private fun settings(body: LinearLayout) {
        heading(body, "Settings")
        fun section(title: String): LinearLayout {
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(16.dp, 8.dp, 16.dp, 14.dp)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 18.dp.toFloat()
                    setColor(getColor(R.color.card_surface))
                    setStroke(1.dp, getColor(R.color.pale_green))
                }
            }
            body.addView(panel, match().apply { bottomMargin = 14.dp })
            text(panel, title, 18, true)
            return panel
        }

        val appearance = section("Appearance")
        val modes = listOf("Light" to AppCompatDelegate.MODE_NIGHT_NO,
            "Dark" to AppCompatDelegate.MODE_NIGHT_YES, "System" to AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        val themes = com.google.android.material.button.MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val current = AppCompatDelegate.getDefaultNightMode()
        modes.forEach { (label, mode) ->
            val choice = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = android.view.View.generateViewId()
                text = label
                isAllCaps = false
                minWidth = 0
                setPadding(4.dp, 0, 4.dp, 0)
                minHeight = 52.dp
                val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
                backgroundTintList = android.content.res.ColorStateList(states, intArrayOf(getColor(R.color.green), getColor(R.color.card_surface)))
                setTextColor(android.content.res.ColorStateList(states, intArrayOf(getColor(R.color.cream), getColor(R.color.ink))))
                strokeColor = android.content.res.ColorStateList.valueOf(getColor(R.color.green))
                setOnClickListener {
                    if (mode != AppCompatDelegate.getDefaultNightMode()) {
                        prefs.edit().putInt("theme-mode", mode).apply()
                        AppCompatDelegate.setDefaultNightMode(mode)
                    }
                }
            }
            themes.addView(choice, LinearLayout.LayoutParams(0, -2, 1f))
            if (mode == current) themes.check(choice.id)
        }
        appearance.addView(themes, match())
        text(appearance, "System follows your phone’s appearance.", 13, false)

        val data = section("Data & refresh")
        data.addView(com.google.android.material.materialswitch.MaterialSwitch(this).apply {
            text = "Automatic price updates"
            setTextColor(getColor(R.color.ink))
            minHeight = 48.dp
            switchPadding = 12.dp
            isChecked = PriceRefreshSchedule.enabled(context)
            setOnCheckedChangeListener { _, enabled ->
                prefs.edit().putBoolean("automatic-refresh", enabled).apply()
                PriceRefreshSchedule.ensure(context)
            }
        }, match())
        text(data, "Update daily when online and at launch after 12 hours. Manual refresh is always available.", 13, false)
        val status = TextView(this).apply { textSize = 13f; setTextColor(getColor(R.color.muted)); setPadding(0, 8.dp, 0, 8.dp) }
        data.addView(status, match())
        val history = TextView(this).apply { textSize = 13f; setTextColor(getColor(R.color.muted)); setPadding(0, 4.dp, 0, 8.dp) }
        data.addView(history, match())
        renderStoredHistory(history)
        val last = LivePriceRefresh.lastRefreshed(this)
        status.text = when {
            prefs.contains("price-refresh-error") -> "Last refresh failed: ${prefs.getString("price-refresh-error", "Network unavailable")}. Showing cached prices."
            last > 0 -> "Last refreshed ${SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()).format(Date(last))}"
            else -> "Live refresh has not completed. Showing bundled offline prices."
        }
        button(data, "Refresh prices now") {
            pageScope.launch(pageErrors) {
                status.text = "Refreshing Karnataka prices…"
                val result = refreshLivePrices(showMessage = false)
                status.text = if (result) "Refresh complete · ${SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()).format(Date(LivePriceRefresh.lastRefreshed(this@MainActivity)))}"
                else "Last refresh failed. Showing cached prices."
                renderStoredHistory(history)
            }
        }
        val markets = section("Mandi search")
        text(markets, "Default search radius", 14, true)
        markets.addView(Spinner(this).apply {
            contentDescription = "Default search radius"
            minimumHeight = 48.dp
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, radiusOptions)
            setSelection(defaultRadius, false)
            onItemSelectedListener = selectionListener { prefs.edit().putInt("default-radius", it).apply() }
        }, match())
        text(markets, "Distances are estimates, not mapped routes. Your GPS location stays on this phone.", 13, false)
        button(markets, "Manage location permission") {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:$packageName")))
        }
        val about = section("About Crop Compass")
        text(about, "Version ${com.cropcompass.app.BuildConfig.VERSION_NAME} · Karnataka\nMarket prices from AGMARKNET via data.gov.in\nLocations: GeoNames (CC BY 4.0) and © OpenStreetMap contributors (ODbL)", 14, false)
        button(body, "Back to profile") { showTab("profile") }
    }

    private fun renderStoredHistory(view: TextView) {
        view.text = "Loading stored history…"
        pageScope.launch(pageErrors) {
            val stats = withContext(Dispatchers.IO) { Triple(dao.priceCount(), dao.earliestDate(), dao.latestDate()) }
            val (count, firstDate, lastDate) = stats
            view.text = if (count == 0 || firstDate == null || lastDate == null) "No stored price reports yet."
            else {
                val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                val start = dateFormat.format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(firstDate)!!)
                val end = dateFormat.format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(lastDate)!!)
                "Stored history · ${String.format(Locale.getDefault(), "%,d", count)} reports · $start–$end"
            }
        }
    }

    private fun compareDates(body: LinearLayout) {
        CompareDatesScreen(
            context = this,
            body = body,
            dao = dao,
            prefs = prefs,
            scope = pageScope,
            initialCommodity = comparePrefillCommodity,
            initialMarket = comparePrefillMarket,
            openDetail = ::openCommodityDetail
        ).render()
        comparePrefillCommodity = null
        comparePrefillMarket = null
    }

    private fun commodityDetail(body: LinearLayout) {
        heading(body, "Commodity detail")
        text(body, detailCommodity, 18, true)
        pageScope.launch(pageErrors) {
            val found = withContext(Dispatchers.IO) {
                dao.latestPricesForCommodities(listOf(detailCommodity))
                    .filter { it.market == detailMarket }
                    .maxByOrNull { it.date }
            }
            if (found == null) {
                empty(body, "No cached report was found for this commodity and mandi.")
            } else {
                card(body, detailMarket, "₹${found.modal.roundToInt()} / ${displayUnit(found.priceUnit)}", "${found.date} · reported modal price")
                val signal = loadSellSignal(found)
                card(body, "Sell / hold signal", signal.phrase, sellEstimateDetail(signal))
            }
            button(body, "Compare dates") { openCompareDates(detailCommodity, detailMarket) }
            button(body, "Back to prices") { showTab("prices") }
        }
    }

    private fun openCompareDates(commodity: String? = null, market: String? = null) {
        comparePrefillCommodity = commodity
        comparePrefillMarket = market
        showTab("compare")
    }

    private fun openCommodityDetail(commodity: String, market: String) {
        detailCommodity = commodity
        detailMarket = market
        showTab("detail")
    }

    private suspend fun refreshLivePrices(showMessage: Boolean): Boolean {
        if (isRefreshingPrices) return false
        isRefreshingPrices = true
        return try {
            val count = LivePriceRefresh.refresh(this)
            prefs.edit().remove("price-refresh-error").apply()
            latestReportDate = dao.latestDate().orEmpty()
            if (showMessage) Toast.makeText(this, "Updated $count Karnataka records", Toast.LENGTH_SHORT).show()
            // Keep the visible screen and scroll position stable during background refresh.
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("CropCompass", "Live price refresh failed; retaining cached rows", error)
            prefs.edit().putString("price-refresh-error", error.message ?: "Network unavailable").apply()
            if (showMessage) Toast.makeText(this, "Refresh failed. Cached prices remain available.", Toast.LENGTH_LONG).show()
            false
        } finally {
            isRefreshingPrices = false
        }
    }

    private fun parseIsoDate(value: String): Long = runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value)?.time ?: 0L
    }.getOrDefault(0L)

    private suspend fun readBundledState(): String = withContext(Dispatchers.IO) {
        openBundledSnapshot().bufferedReader().use { reader ->
            val metadata = reader.readLine()?.let(::JSONObject)
                ?: error("Bundled Karnataka dataset is empty")
            metadata.getString("state")
        }
    }

    private suspend fun loadBundledMandiCoordinates() = withContext(Dispatchers.IO) {
        if ("mandi_coords.json" !in assets.list("data").orEmpty()) return@withContext
        val bytes = assets.open("data/mandi_coords.json").use { it.readBytes() }
        val assetHash = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte) }
        if (prefs.getString("mandi-coordinates-hash", null) == assetHash) return@withContext
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val version = root.optInt("version", 1)
        if (prefs.getInt("mandi-coordinates-version", 0) >= version) return@withContext
        val rows = root.getJSONArray("mandis")
        CropDatabase.get(this@MainActivity).withTransaction {
            for (index in 0 until rows.length()) {
                val row = rows.getJSONObject(index)
                dao.updateMandiCoordinates(
                    row.getString("market"), row.getString("district"), row.getDouble("lat"), row.getDouble("lng"),
                    row.getString("geoConfidence")
                )
            }
        }
        prefs.edit().putInt("mandi-coordinates-version", version).putString("mandi-coordinates-hash", assetHash).apply()
    }

    private fun openBundledSnapshot() = GZIPInputStream(assets.open("data/market_snapshot.bin"))

    private suspend fun seedBundledSnapshot(clearExisting: Boolean) {
        val markets = withContext(Dispatchers.IO) {
            val found = linkedMapOf<String, Mandi>()
            openBundledSnapshot().bufferedReader().useLines { lines ->
                val iterator = lines.iterator()
                val metadata = JSONObject(iterator.next())
                require(metadata.getString("state") == datasetState) { "Dataset state mismatch" }
                while (iterator.hasNext()) {
                    val row = JSONObject(iterator.next())
                    val state = row.getString("state")
                    require(state == datasetState) { "Non-${datasetState} price row in bundled dataset" }
                    val mandi = Mandi(
                        name = row.getString("market").trim(),
                        district = row.getString("district").trim(),
                        state = state
                    )
                    found["${mandi.name}|${mandi.district}|${mandi.state}"] = mandi
                }
            }
            found.values.toList()
        }
        if (clearExisting) {
            dao.clearPrices()
            dao.clearMandis()
        }
        markets.chunked(100).forEach { dao.addMandis(it) }
        val marketIds = dao.mandis().associateBy { "${it.name}|${it.district}|${it.state}" }
        withContext(Dispatchers.IO) {
            CropDatabase.get(this@MainActivity).withTransaction {
            openBundledSnapshot().bufferedReader().useLines { lines ->
                val iterator = lines.iterator()
                iterator.next() // Metadata line
                val batch = ArrayList<PriceRecord>(500)
                while (iterator.hasNext()) {
                    val row = JSONObject(iterator.next())
                    val key = "${row.getString("market").trim()}|${row.getString("district").trim()}|${row.getString("state")}"
                    val marketId = marketIds[key] ?: continue
                    batch += PriceRecord(
                        mandiId = marketId.id,
                        commodity = row.getString("commodity").trim(),
                        variety = row.optString("variety", "").trim(),
                        grade = row.optString("grade", "").trim(),
                        date = row.getString("date"),
                        min = row.optDouble("min", 0.0),
                        modal = row.getDouble("modal"),
                        max = row.optDouble("max", 0.0),
                        arrivals = row.optDouble("arrivals", 0.0),
                        sourceRecordId = if (row.has("sourceId") && !row.isNull("sourceId")) row.getLong("sourceId") else null,
                        priceUnit = row.optString("unit", "Rs./Quintal"),
                        market = row.getString("market").trim()
                    )
                    if (batch.size == 500) {
                        dao.addPrices(batch.toList())
                        batch.clear()
                    }
                }
                if (batch.isNotEmpty()) dao.addPrices(batch)
                dao.deleteBlankGradeDuplicates()
            }
            }
        }
    }

    private fun heading(parent: LinearLayout, value: String) = parent.pageHeader(value)

    /** Bound initial view inflation while retaining access to every reported row. */
    private fun <T> pagedRows(parent: LinearLayout, rows: List<T>, render: (LinearLayout, T) -> Unit) {
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        parent.addView(container, match())
        var shown = 0
        fun appendPage() {
            val end = (shown + 20).coerceAtMost(rows.size)
            for (index in shown until end) render(container, rows[index])
            shown = end
            if (shown < rows.size) {
                val more = com.google.android.material.button.MaterialButton(this).apply {
                    text = "Show more (${rows.size - shown} remaining)"
                    setOnClickListener { container.removeView(this); appendPage() }
                }
                container.addView(more, match())
            }
        }
        appendPage()
    }
    private fun displayUnit(unit: String): String = when (unit) {
        "Rs./Quintal" -> "quintal"
        "Rs./Bundle" -> "bundle"
        "Rs./Unit" -> "unit"
        else -> unit.removePrefix("Rs./").ifBlank { "unit" }
    }
    private fun text(parent: LinearLayout, value: String, size: Int, bold: Boolean) {
        parent.addView(TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(getColor(R.color.ink))
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 8.dp, 0, 8.dp)
        }, match())
    }

    private fun badge(parent: LinearLayout, value: String): TextView {
        return TextView(this).apply {
            text = value
            textSize = 12f
            setTextColor(getColor(R.color.green_dark))
            setBackgroundColor(getColor(R.color.pale_green))
            setPadding(12.dp, 8.dp, 12.dp, 8.dp)
        }.also { parent.addView(it, match()) }
    }

    private fun card(parent: LinearLayout, title: String, value: String, detail: String, badges: List<String> = emptyList(), action: (() -> Unit)? = null) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16.dp, 14.dp, 16.dp, 14.dp) }
        box.addView(TextView(this).apply { text = title; textSize = 14f; setTextColor(getColor(R.color.muted)) })
        box.addView(TextView(this).apply { text = value; textSize = 21f; setTypeface(typeface, android.graphics.Typeface.BOLD); setTextColor(getColor(R.color.ink)); setPadding(0, 5.dp, 0, 2.dp) })
        box.addView(TextView(this).apply { text = detail; textSize = 13f; setTextColor(getColor(R.color.muted)) })
        if (badges.isNotEmpty()) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 6.dp, 0, 0) }
            badges.forEach { label ->
                row.addView(TextView(this).apply {
                    text = label
                    textSize = 11f
                    setTextColor(getColor(R.color.green_dark))
                    setBackgroundColor(getColor(R.color.pale_green))
                    setPadding(8.dp, 5.dp, 8.dp, 5.dp)
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = 6.dp })
            }
            box.addView(row, match())
        }
        val card = MaterialCardView(this).apply {
            radius = 18.dp.toFloat()
            cardElevation = 0f
            setCardBackgroundColor(getColor(R.color.card_surface))
            addView(box)
            if (action != null) {
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
        }
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 10.dp })
    }

    private fun empty(parent: LinearLayout, message: String) = text(parent, message, 15, false)
    private fun button(parent: LinearLayout, label: String, action: () -> Unit) {
        val view = com.google.android.material.button.MaterialButton(this).apply { text = label; setOnClickListener {
            android.util.Log.d("CropCompassNavigation", "Tapped $label on $currentPage")
            action()
        } }
        if (parent.orientation == LinearLayout.HORIZONTAL && label in listOf("Log in", "Sign up")) {
            view.backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.pale_green))
            view.setTextColor(getColor(R.color.green_dark))
            parent.addView(view, LinearLayout.LayoutParams(0, -2, 1f).apply { if (label == "Log in") marginEnd = 10.dp })
        } else parent.addView(view, match())
    }
    private fun selectionListener(onSelected: (Int) -> Unit) = object : android.widget.AdapterView.OnItemSelectedListener {
        override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) = onSelected(position)
    }
    private fun match() = LinearLayout.LayoutParams(-1, -2)
    private val Int.dp get() = (this * resources.displayMetrics.density).toInt()

    companion object { private const val LOCATION_PERMISSION_REQUEST = 8103 }
}
