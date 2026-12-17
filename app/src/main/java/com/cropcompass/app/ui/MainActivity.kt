package com.cropcompass.app.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlinx.coroutines.Job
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
    private val datasetVersion = 4

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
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
        lifecycleScope.launch {
            runCatching {
                datasetState = readBundledState()
                val hasOtherStateRows = dao.mandis().any { it.state != datasetState }
                if (prefs.getInt("dataset-version", 0) != datasetVersion ||
                    dao.priceCount() == 0 || hasOtherStateRows) {
                    seedBundledSnapshot(clearExisting = hasOtherStateRows)
                    prefs.edit().putInt("dataset-version", datasetVersion).apply()
                }
                latestReportDate = dao.latestDate().orEmpty()
                PriceRefreshSchedule.ensure(this@MainActivity)
            }.onFailure {
                android.util.Log.e("CropCompass", "Bundled data setup failed", it)
                Toast.makeText(this@MainActivity, "Bundled market data could not be loaded.", Toast.LENGTH_LONG).show()
            }
            showTab()
            if (System.currentTimeMillis() - LivePriceRefresh.lastRefreshed(this@MainActivity) >= 12 * 60 * 60 * 1000L) {
                lifecycleScope.launch { refreshLivePrices(showMessage = false) }
            }
        }
    }

    private fun showTab(pageOverride: String? = null) {
        val page = when (selectedTab) {
            "best" -> "best"
            "compare" -> "compare"
            "profile" -> "profile"
            else -> "today"
        }
        currentPage = pageOverride ?: page
        supportFragmentManager.beginTransaction()
            .replace(binding.content.id, MainTabFragment.newInstance(currentPage))
            .commit()
    }

    internal fun renderTab(tab: String, body: LinearLayout, swipe: SwipeRefreshLayout? = null) {
        when (tab) {
            "best" -> bestMandi(body)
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
        lifecycleScope.launch {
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
            fun showPrice(row: PriceRecord, stale: Boolean) {
                val mandi = markets[row.mandiId]
                val location = listOfNotNull(mandi?.name, mandi?.district, mandi?.state).joinToString(" · ")
                val ageLabel = if (stale) " · STALE · ${ReportAge.label(row.date, now)}" else ""
                card(body, row.commodity, "₹${row.modal.roundToInt()} / ${displayUnit(row.priceUnit)}", "$location · ${row.date}$ageLabel") {
                    openCommodityDetail(row.commodity, mandi?.name.orEmpty())
                }
            }
            pinnedPreferred?.let { showPrice(it, ReportAge.days(it.date, now) > 7) }
            recentReports.take(if (pinnedPreferred == null) 8 else 7).forEach { row ->
                showPrice(row, ReportAge.days(row.date, now) > 7)
            }
            text(body, "Search Find mandi for all ${cropNames.size} crops. Report dates vary by crop.", 12, false)
            if (olderReports.isNotEmpty()) {
                text(body, "Older reports", 16, true)
                olderReports.forEach { row ->
                    val mandi = markets[row.mandiId]
                    val location = listOfNotNull(mandi?.name, mandi?.district, mandi?.state).joinToString(" · ")
                    card(body, row.commodity, "₹${row.modal.roundToInt()} / ${displayUnit(row.priceUnit)}", "$location · ${row.date} · STALE · ${ReportAge.label(row.date, now)}") {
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
        lifecycleScope.launch {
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
                matches.drop(1).forEach { row ->
                    val market = markets[row.mandiId]
                    val location = listOfNotNull(market?.district, market?.state).joinToString(" · ")
                    val varietyLabel = row.variety.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    card(results, (market?.name ?: "Mandi") + varietyLabel, "₹${row.modal.roundToInt()} / ${displayUnit(row.priceUnit)}", "$location · ${row.date}") {
                        openCommodityDetail(row.commodity, market?.name.orEmpty())
                    }
                }
            }
            var searchUpdate: Job? = null
            search.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    searchUpdate?.cancel()
                    val query = s?.toString().orEmpty()
                    searchUpdate = lifecycleScope.launch { update(query) }
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
            val preferredCrop = prefs.getString("crop", "").orEmpty()
            search.setText(preferredCrop, false)
            update(preferredCrop)
        }
    }

    private fun profile(body: LinearLayout) {
        heading(body, "Your profile")
        val token = runCatching { AccountApi.token(this) }.getOrNull()
        text(body, if (token == null) "Create an account or log in to sync your profile." else "Your account and saved farming preferences.", 14, false)
        val email = EditText(this).apply {
            hint = "Email address"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setSingleLine(true)
            setText(prefs.getString("account-email", ""))
            minHeight = 52.dp
        }
        val password = EditText(this).apply {
            hint = "Password (at least 8 characters)"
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
        if (token == null) {
            body.addView(email, match())
            body.addView(password, match())
        } else {
            body.addView(TextView(this).apply {
                text = prefs.getString("account-email", "Signed in")
                textSize = 14f
                setTextColor(getColor(R.color.muted))
                setPadding(0, 4.dp, 0, 8.dp)
            }, match())
        }
        body.addView(name, match())
        text(body, "District", 14, true)
        body.addView(district, match())
        text(body, "Mandi", 14, true)
        body.addView(mandi, match())
        text(body, "Preferred crop", 14, true)
        body.addView(crop, match())
        lifecycleScope.launch {
            val (crops, districts) = withContext(Dispatchers.IO) { CropCommodityFilter.crops(dao.commodities()) to dao.districtsWithPrices() }
            crop.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, crops)
            crop.setSelection(crops.indexOf(prefs.getString("crop", null)).coerceAtLeast(0))
            district.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, districts)
            val savedDistrictIndex = districts.indexOfFirst { it.equals(prefs.getString("district", null), true) }.coerceAtLeast(0)
            if (districts.isNotEmpty()) district.setSelection(savedDistrictIndex, false)
            suspend fun updateMandis(preferredName: String?) {
                val reports = districts.getOrNull(district.selectedItemPosition)?.let { chosen ->
                    withContext(Dispatchers.IO) { dao.mandisWithLatestDate(chosen) }
                }.orEmpty()
                val entries = reports.map { "${it.name} · latest ${it.latestDate}" }
                mandi.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, entries)
                val index = reports.indexOfFirst { it.name.equals(preferredName, true) }
                if (index >= 0) mandi.setSelection(index, false)
            }
            if (districts.isNotEmpty()) updateMandis(prefs.getString("mandi", null))
            var applyingProfile = true
            district.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    if (!applyingProfile) lifecycleScope.launch { updateMandis(null) }
                }
            }
            if (token != null) {
                runCatching { AccountApi.getProfile(this@MainActivity) }.onSuccess { user ->
                    name.setText(user.name)
                    prefs.edit().putString("account-email", user.email).apply()
                    val districtIndex = districts.indexOfFirst { it.equals(user.district, true) }
                    if (districtIndex >= 0) district.setSelection(districtIndex, false)
                    updateMandis(user.mandi)
                    crop.setSelection(crops.indexOf(user.preferredCrop).coerceAtLeast(0))
                    saveAccountProfile(user.email, user.name, user.district, user.mandi.orEmpty(), user.preferredCrop)
                }.onFailure { error ->
                    if (error is retrofit2.HttpException && error.code() == 401) {
                        AccountApi.clearSession(this@MainActivity)
                        Toast.makeText(this@MainActivity, "Session expired. Log in again.", Toast.LENGTH_LONG).show()
                        showTab("profile")
                    } else Toast.makeText(this@MainActivity, "Could not sync profile. Check your connection.", Toast.LENGTH_LONG).show()
                }
            }
            applyingProfile = false
        }
        if (token == null) {
            button(body, "Save preferences") {
                saveLocalProfile(name, district, mandi, crop)
                Toast.makeText(this, "Preferences saved on this device.", Toast.LENGTH_SHORT).show()
                binding.bottomNav.selectedItemId = R.id.nav_home
            }
            button(body, "Sign up") {
                val request = accountRequest(email.text.toString(), password.text.toString(), name, district, mandi, crop)
                when {
                    request.email.isBlank() || request.district.isNullOrBlank() || request.preferredCrop.isNullOrBlank() ->
                        Toast.makeText(this, "Choose your district, mandi, and preferred crop.", Toast.LENGTH_LONG).show()
                    (request.password?.length ?: 0) < 8 -> Toast.makeText(this, "Password must be at least 8 characters.", Toast.LENGTH_LONG).show()
                    else -> accountAction("Creating account…") {
                        val user = AccountApi.signUp(this@MainActivity, request)
                        saveAccountProfile(user.email, user.name, user.district, user.mandi.orEmpty(), user.preferredCrop)
                        Toast.makeText(this@MainActivity, "Account created and profile synced.", Toast.LENGTH_SHORT).show()
                        showTab("profile")
                    }
                }
            }
            button(body, "Log in") {
                val request = AccountRequest(email.text.toString().trim(), password.text.toString())
                if (request.email.isBlank() || request.password.isNullOrBlank()) {
                    Toast.makeText(this, "Enter your email and password.", Toast.LENGTH_LONG).show()
                } else accountAction("Logging in…") {
                    val user = AccountApi.logIn(this@MainActivity, request)
                    saveAccountProfile(user.email, user.name, user.district, user.mandi.orEmpty(), user.preferredCrop)
                    Toast.makeText(this@MainActivity, "Logged in. Profile synced.", Toast.LENGTH_SHORT).show()
                    showTab("profile")
                }
            }
        } else {
            button(body, "Save profile") {
                saveLocalProfile(name, district, mandi, crop)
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
            button(body, "Log out") {
                AccountApi.clearSession(this)
                showTab("profile")
            }
        }
        button(body, "Settings · Data & refresh") { showTab("settings") }
        text(body, if (token == null) "Passwords are stored as salted hashes by the account service." else "Your profile is synced with the CropCompass account service.", 12, false)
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

    private fun saveAccountProfile(email: String, name: String, district: String, mandi: String, crop: String) {
        prefs.edit().putString("account-email", email).putString("name", name)
            .putString("district", district).putString("mandi", mandi).putString("crop", crop).apply()
    }

    private fun accountAction(workingMessage: String, action: suspend () -> Unit) {
        Toast.makeText(this, workingMessage, Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            runCatching { action() }.onFailure { error ->
                android.util.Log.w("CropCompass", "Account request failed", error)
                val message = if (error is retrofit2.HttpException) {
                    when (error.code()) {
                        409 -> "An account with this email already exists. Log in instead."
                        401 -> "Email or password is incorrect."
                        else -> "Account service error (${error.code()})."
                    }
                } else error.message?.takeIf { it.contains("backend URL") }
                    ?: "Could not reach the account service. Check that the backend is running."
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
            }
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
            lifecycleScope.launch {
                refreshLivePrices(showMessage = true)
                refreshLayout.isRefreshing = false
                if (currentPage == "prices") showTab("prices")
            }
        }
        lifecycleScope.launch {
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
            latest.forEach { row ->
                val market = markets[row.mandiId]
                val previous = dao.previousReport(row.market, row.commodity, row.variety, row.date)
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
                card(rowsContainer, "${row.commodity}${row.variety.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}",
                    "₹${row.modal.roundToInt()} / ${displayUnit(row.priceUnit)}", "$location · ${row.date}$stale\n$change") {
                    openCommodityDetail(row.commodity, market?.name.orEmpty())
                }
            }
        }
    }

    private fun settings(body: LinearLayout) {
        heading(body, "Settings")
        text(body, "Data & refresh", 18, true)
        text(body, "Karnataka mandi prices refresh when online. Cached reports stay available offline.", 14, false)
        val status = TextView(this).apply { textSize = 13f; setTextColor(getColor(R.color.muted)); setPadding(0, 8.dp, 0, 8.dp) }
        body.addView(status, match())
        val history = TextView(this).apply { textSize = 13f; setTextColor(getColor(R.color.muted)); setPadding(0, 4.dp, 0, 8.dp) }
        body.addView(history, match())
        renderStoredHistory(history)
        val last = LivePriceRefresh.lastRefreshed(this)
        status.text = when {
            prefs.contains("price-refresh-error") -> "Last refresh failed: ${prefs.getString("price-refresh-error", "Network unavailable")}. Showing cached prices."
            last > 0 -> "Last refreshed ${SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()).format(Date(last))}"
            else -> "Live refresh has not completed. Showing bundled offline prices."
        }
        button(body, "Refresh prices now") {
            lifecycleScope.launch {
                status.text = "Refreshing Karnataka prices…"
                val result = refreshLivePrices(showMessage = false)
                status.text = if (result) "Refresh complete · ${SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()).format(Date(LivePriceRefresh.lastRefreshed(this@MainActivity)))}"
                else "Last refresh failed. Showing cached prices."
                renderStoredHistory(history)
            }
        }
        button(body, "Back to profile") { showTab("profile") }
    }

    private fun renderStoredHistory(view: TextView) {
        view.text = "Loading stored history…"
        lifecycleScope.launch {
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
            scope = lifecycleScope,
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
        lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) {
                dao.latestPricesForCommodities(listOf(detailCommodity))
                    .filter { it.market == detailMarket }
                    .maxByOrNull { it.date }
            }
            if (found == null) {
                empty(body, "No cached report was found for this commodity and mandi.")
            } else {
                card(body, detailMarket, "₹${found.modal.roundToInt()} / ${displayUnit(found.priceUnit)}", "${found.date} · reported modal price")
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
            if (!showMessage && currentPage in setOf("today", "prices")) showTab(currentPage)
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
            }
        }
    }

    private fun heading(parent: LinearLayout, value: String) = text(parent, value, 26, true)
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

    private fun card(parent: LinearLayout, title: String, value: String, detail: String, action: (() -> Unit)? = null) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16.dp, 14.dp, 16.dp, 14.dp) }
        box.addView(TextView(this).apply { text = title; textSize = 14f; setTextColor(getColor(R.color.muted)) })
        box.addView(TextView(this).apply { text = value; textSize = 21f; setTypeface(typeface, android.graphics.Typeface.BOLD); setTextColor(getColor(R.color.ink)); setPadding(0, 5.dp, 0, 2.dp) })
        box.addView(TextView(this).apply { text = detail; textSize = 13f; setTextColor(getColor(R.color.muted)) })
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
        val view = com.google.android.material.button.MaterialButton(this).apply { text = label; setOnClickListener { action() } }
        parent.addView(view, match())
    }
    private fun selectionListener(onSelected: (Int) -> Unit) = object : android.widget.AdapterView.OnItemSelectedListener {
        override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) = onSelected(position)
    }
    private fun match() = LinearLayout.LayoutParams(-1, -2)
    private val Int.dp get() = (this * resources.displayMetrics.density).toInt()
}
