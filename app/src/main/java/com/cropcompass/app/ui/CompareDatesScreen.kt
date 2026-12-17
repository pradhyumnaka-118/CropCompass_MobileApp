package com.cropcompass.app.ui

import androidx.core.widget.doAfterTextChanged
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Parcel
import android.os.Parcelable
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import androidx.lifecycle.LifecycleCoroutineScope
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.HorizontalBarChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import com.github.mikephil.charting.highlight.Highlight
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.MaterialDatePicker
import com.cropcompass.app.R
import com.cropcompass.app.data.db.CropDao
import com.cropcompass.app.data.db.PriceRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/** Builds the comparison screen in the same XML-hosted, programmatic tab style as the existing app. */
class CompareDatesScreen(
    private val context: Context,
    private val body: LinearLayout,
    private val dao: CropDao,
    private val prefs: SharedPreferences,
    private val scope: LifecycleCoroutineScope,
    private val initialCommodity: String?,
    private val initialMarket: String?,
    private val openDetail: (String, String) -> Unit
) {
    private val ink get() = context.getColor(R.color.ink)
    private val muted get() = context.getColor(R.color.muted)
    private val green get() = context.getColor(R.color.green)
    private val darkGreen get() = context.getColor(R.color.green_dark)
    private val gold get() = context.getColor(R.color.gold)
    private var commodity = ""
    private var market: String? = null
    private var selectedA: String? = null
    private var selectedB: String? = null
    private var requestedA: String? = null
    private var requestedB: String? = null
    private var variety: String? = null
    private var grade: String? = null
    private var availableDates: List<String> = emptyList()
    private var availableMandis: List<String> = emptyList()
    private var availableGrades: List<String> = emptyList()
    private var suppressSelection = true
    private var initialDatePickersPending = true
    private var openDateBAfterDateA = false
    private var loadJob: Job? = null
    private lateinit var cropPicker: MaterialButton
    private lateinit var marketSpinner: Spinner
    private lateinit var varietySpinner: Spinner
    private lateinit var varietyLabel: TextView
    private lateinit var gradeSpinner: Spinner
    private lateinit var gradeLabel: TextView
    private lateinit var dateAButton: MaterialButton
    private lateinit var dateBButton: MaterialButton
    private lateinit var searchButton: MaterialButton
    private lateinit var loading: ProgressBar
    private lateinit var results: LinearLayout
    private lateinit var emptyState: TextView
    private lateinit var errorState: TextView
    private lateinit var dateNote: TextView

    fun render() {
        body.removeAllViews()
        heading("Compare dates")
        text(body, "Compare reported prices between two dates to help plan when to sell.", 14, false)
        if (prefs.getBoolean("sample-data", false)) badge("SAMPLE DATA")

        labeled("Commodity")
        cropPicker = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            contentDescription = "Choose commodity"
            isEnabled = false
            isAllCaps = false
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            icon = context.getDrawable(R.drawable.ic_menu_search)
            iconGravity = MaterialButton.ICON_GRAVITY_END
            minHeight = 52.dp
        }.also { body.addView(it, match()) }
        labeled("Mandi")
        marketSpinner = spinner().apply { contentDescription = "Mandi selector" }.also { body.addView(it, match()) }
        varietyLabel = labeled("Variety")
        varietySpinner = spinner().also { body.addView(it, match()) }
        varietyLabel.visibility = View.GONE
        varietySpinner.visibility = View.GONE
        gradeLabel = labeled("Grade")
        gradeSpinner = spinner().also { body.addView(it, match()) }
        gradeLabel.visibility = View.GONE
        gradeSpinner.visibility = View.GONE

        val dateRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        dateAButton = MaterialButton(context).apply { text = "Date A"; isAllCaps = false }
        dateBButton = MaterialButton(context).apply { text = "Date B"; isAllCaps = false }
        dateRow.addView(dateAButton, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = 6.dp })
        dateRow.addView(dateBButton, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = 6.dp })
        body.addView(dateRow, match().apply { topMargin = 18.dp })
        dateNote = text(body, "Choose report dates.", 12, false)

        val chips = ChipGroup(context).apply {
            isSingleLine = false
            chipSpacingHorizontal = 6.dp
            chipSpacingVertical = 2.dp
        }
        listOf(
            "Today vs 7 days ago" to 7,
            "Today vs 30 days ago" to 30,
            "Today vs 6 months ago" to 182,
            "Today vs 1 year ago" to 365
        ).forEach { (title, offset) ->
            val chip = Chip(context).apply {
                text = title
                isCheckable = false
                setOnClickListener { chooseQuickDates(offset) }
            }
            chips.addView(chip)
        }
        body.addView(chips, match().apply { topMargin = 4.dp })

        searchButton = MaterialButton(context).apply {
            text = "Search"
            isAllCaps = false
            setOnClickListener { refreshVarietiesAndResults() }
        }
        body.addView(searchButton, match().apply { topMargin = 4.dp })

        loading = ProgressBar(context).apply { visibility = View.GONE }
        body.addView(loading, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = 12.dp })
        errorState = text(body, "", 14, false).apply { visibility = View.GONE }
        emptyState = text(body, "", 14, false).apply { visibility = View.GONE }
        results = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        body.addView(results, match())

        dateAButton.setOnClickListener { showDatePicker(true) }
        dateBButton.setOnClickListener { showDatePicker(false) }
        loadSelectors()
    }

    private fun loadSelectors() {
        setLoading(true)
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                val (crops, mandis) = withContext(Dispatchers.IO) {
                    CropCommodityFilter.crops(dao.commodities()) to dao.mandis().filter { it.state == "Karnataka" }
                }
                if (crops.isEmpty() || mandis.isEmpty()) {
                    showEmpty("No Karnataka price reports are available yet.")
                    return@launch
                }
                val allOption = "All Karnataka mandis"
                val savedCrop = initialCommodity ?: prefs.getString("crop", null)
                val cropIndex = crops.indexOfFirst { it.equals(savedCrop, true) }.takeIf { it >= 0 } ?: 0
                cropPicker.text = crops[cropIndex]
                cropPicker.isEnabled = true
                commodity = crops[cropIndex]

                val savedMarket = initialMarket
                    ?: prefs.getString("mandi", null)
                    ?: prefs.getString("compare-mandi", null)
                    ?: prefs.getString("market", null)
                val savedDistrict = prefs.getString("district", null)
                val districtMarket = mandis.firstOrNull { it.district.equals(savedDistrict, true) }?.name
                val defaultMarket = savedMarket ?: districtMarket
                updateMandiOptions(defaultMarket)

                cropPicker.setOnClickListener {
                    pickCrop(crops) { selected ->
                        if (!suppressSelection && commodity != selected) {
                            commodity = selected
                            cropPicker.text = selected
                            selectedA = null
                            selectedB = null
                            requestedA = null
                            requestedB = null
                            variety = null
                            grade = null
                            gradeLabel.visibility = View.GONE
                            gradeSpinner.visibility = View.GONE
                            clearResultsForSearch()
                            loadJob?.cancel()
                            loadJob = scope.launch {
                                updateMandiOptions(market)
                                refreshAvailability()
                            }
                        }
                    }
                }
                marketSpinner.onItemSelectedListener = selectionListener { index ->
                    if (!suppressSelection) {
                        val selectedMarket = availableMandis[index].takeUnless { it == allOption }
                        if (market == selectedMarket) return@selectionListener
                        market = selectedMarket
                        prefs.edit().putString("compare-mandi", market ?: allOption).apply()
                        selectedA = null
                        selectedB = null
                        requestedA = null
                        requestedB = null
                        variety = null
                        grade = null
                        gradeLabel.visibility = View.GONE
                        gradeSpinner.visibility = View.GONE
                        clearResultsForSearch()
                        refreshAvailability()
                    }
                }
                suppressSelection = false
                refreshAvailability()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setLoading(false)
                showError("Could not load the comparison selectors. Please try again.")
            }
        }
    }

    private fun refreshAvailability() {
        setLoading(true)
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                val selection = withContext(Dispatchers.IO) {
                    dao.datesForSelection(commodity, market) to dao.comparisonHistory(commodity, market)
                }
                availableDates = selection.first
                if (availableDates.isEmpty()) {
                    val statewide = if (market == null) emptyList() else withContext(Dispatchers.IO) { dao.datesForSelection(commodity, null) }
                    val available = statewide.takeIf { it.isNotEmpty() }?.let { " Dates available elsewhere in Karnataka: ${it.first()}–${it.last()}." }
                        ?: " No report dates are available for this commodity yet."
                    setLoading(false)
                    showEmpty("No reports for $commodity${market?.let { " at $it" }.orEmpty()}.$available")
                    updateDateLabels()
                    return@launch
                }
                if (selectedA !in availableDates || selectedB !in availableDates) {
                    val comparable = latestComparableDatePair(selection.second)
                    selectedA = comparable?.first ?: availableDates.getOrNull(availableDates.size - 2) ?: availableDates.last()
                    selectedB = comparable?.second ?: availableDates.last()
                }
                updateDateLabels()
                setLoading(false)
                showEmpty("Choose Date A and Date B, then tap Search to compare reported prices.")
                if (initialDatePickersPending) {
                    initialDatePickersPending = false
                    openDateBAfterDateA = true
                    showDatePicker(true)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setLoading(false)
                showError("Could not read price reports from this device.")
            }
        }
    }

    private fun refreshVarietiesAndResults() {
        val dateA = selectedA ?: return
        val dateB = selectedB ?: return
        setLoading(true)
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                val (commonVarieties, history) = withContext(Dispatchers.IO) {
                    val a = dao.pricesAt(commodity, dateA, market)
                    val b = dao.pricesAt(commodity, dateB, market)
                    val paired = varietiesWithReportsOnBothDates(a, b)
                    paired to dao.comparisonHistory(commodity, market)
                }
                if (commonVarieties.isEmpty()) {
                    setLoading(false)
                    showEmpty("No same-variety price report exists${market?.let { " at $it" }.orEmpty()} on both selected dates. Available dates: ${availableDates.joinToString()}")
                    return@launch
                }
                val selectedIndex = commonVarieties.indexOf(variety).takeIf { it >= 0 }
                    ?: commonVarieties.indexOf(mostReportedVariety(history, commonVarieties)).takeIf { it >= 0 }
                    ?: 0
                variety = commonVarieties[selectedIndex]
                varietySpinner.adapter = adapter(commonVarieties)
                varietySpinner.setSelection(selectedIndex, false)
                varietyLabel.visibility = if (commonVarieties.size > 1) View.VISIBLE else View.GONE
                varietySpinner.visibility = if (commonVarieties.size > 1) View.VISIBLE else View.GONE
                varietySpinner.onItemSelectedListener = if (commonVarieties.size > 1) selectionListener { index ->
                    if (!suppressSelection && variety != commonVarieties[index]) {
                        variety = commonVarieties[index]
                        clearResultsForSearch()
                    }
                } else null
                refreshGradeSelection()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setLoading(false)
                showError("Could not prepare this date comparison.")
            }
        }
    }

    private fun refreshGradeSelection() {
        val dateA = selectedA ?: return
        val dateB = selectedB ?: return
        val selectedVariety = variety ?: return
        setLoading(true)
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                val (grades, history) = withContext(Dispatchers.IO) {
                    val a = dao.pricesAt(commodity, dateA, market)
                    val b = dao.pricesAt(commodity, dateB, market)
                    gradesWithReportsOnBothDates(a, b, selectedVariety) to dao.comparisonHistory(commodity, market)
                }
                if (grades.isEmpty()) {
                    grade = null
                    setLoading(false)
                    showEmpty("No same-grade report exists for $selectedVariety on both selected dates.")
                    return@launch
                }
                availableGrades = grades
                val selectedIndex = grades.indexOf(grade).takeIf { it >= 0 }
                    ?: grades.indexOf(mostReportedGrade(history, grades, selectedVariety)).takeIf { it >= 0 }
                    ?: 0
                grade = grades[selectedIndex]
                gradeSpinner.adapter = adapter(grades.map(::displayGrade))
                gradeSpinner.setSelection(selectedIndex, false)
                gradeLabel.visibility = if (grades.size > 1) View.VISIBLE else View.GONE
                gradeSpinner.visibility = if (grades.size > 1) View.VISIBLE else View.GONE
                gradeSpinner.onItemSelectedListener = if (grades.size > 1) selectionListener { index ->
                    val selected = availableGrades[index]
                    if (!suppressSelection && grade != selected) {
                        grade = selected
                        clearResultsForSearch()
                    }
                } else null
                renderComparison()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setLoading(false)
                showError("Could not load grades for these reports.")
            }
        }
    }

    private fun renderComparison() {
        val dateA = selectedA ?: return
        val dateB = selectedB ?: return
        setLoading(true)
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val rawA = dao.pricesAt(commodity, dateA, market)
                    val rawB = dao.pricesAt(commodity, dateB, market)
                    val recordsA = if (market == null) aggregateMarketRecords(rawA.filter { it.variety == variety && it.grade == grade }) else rawA.filter { it.variety == variety && it.grade == grade }
                    val recordsB = if (market == null) aggregateMarketRecords(rawB.filter { it.variety == variety && it.grade == grade }) else rawB.filter { it.variety == variety && it.grade == grade }
                    val ranking = if (market == null) rankMarketMoves(recordsA, recordsB) else GainerLoserRanking(emptyList(), emptyList())
                    val focusMove = if (market == null) {
                        ranking.gainers.firstOrNull() ?: ranking.losers.firstOrNull()
                            ?: recordsB.firstNotNullOfOrNull { later ->
                                recordsA.firstOrNull { it.market == later.market && it.variety == later.variety && it.grade == later.grade && it.priceUnit == later.priceUnit }
                                    ?.let { earlier -> MarketMove(later.market, later.variety, later.grade, later.priceUnit, earlier.modal, later.modal, priceChange(earlier.modal, later.modal)) }
                            }
                    } else null
                    val focusMarket = market ?: focusMove?.market
                    val focusVariety = if (market == null) focusMove?.variety else variety
                    val focusGrade = if (market == null) focusMove?.grade else grade
                    val focusUnit = focusMove?.priceUnit
                    val first = recordsA.firstOrNull { it.market == focusMarket && it.variety == focusVariety && it.grade == focusGrade && (focusUnit == null || it.priceUnit == focusUnit) }
                    val second = recordsB.firstOrNull { it.market == focusMarket && it.variety == focusVariety && it.grade == focusGrade && (focusUnit == null || it.priceUnit == focusUnit) }
                    val start = minOf(dateA, dateB)
                    val end = maxOf(dateA, dateB)
                    val period = if (focusMarket == null) emptyList() else aggregateMarketRecords(dao.pricesBetween(commodity, start, end, focusMarket)
                        .filter { it.variety == focusVariety && it.grade == focusGrade && (focusUnit == null || it.priceUnit == focusUnit) })
                    val allMandis = if (market == null) dao.mandis().associateBy { it.name } else emptyMap()
                    ComparisonData(first, second, focusMarket, focusVariety, focusGrade, period, ranking, allMandis, recordsA, recordsB)
                }
                setLoading(false)
                hideMessages()
                results.removeAllViews()
                if (loaded.first == null || loaded.second == null) {
                    showEmpty("No same-market variety has reports on both selected dates. Available reports span ${displayDate(availableDates.first())}–${displayDate(availableDates.last())}; choose another date pair.")
                    return@launch
                }
                val gradeText = displayGrade(loaded.focusGrade.orEmpty())
                val moveTitle = if (market == null) "Karnataka comparison · ${loaded.focusMarket} · ${loaded.focusVariety} · Grade: $gradeText" else "${loaded.focusMarket} · ${loaded.focusVariety} · Grade: $gradeText"
                text(results, moveTitle, 15, true)
                comparisonCard(loaded.first!!, "Date A · ${loaded.focusMarket} · ${loaded.focusVariety} · Grade: $gradeText")
                comparisonCard(loaded.second!!, "Date B · ${loaded.focusMarket} · ${loaded.focusVariety} · Grade: $gradeText")
                val change = priceChange(loaded.first!!.modal, loaded.second!!.modal)
                showChange(change, loaded.focusMarket.orEmpty(), dateA, dateB)
                text(results, "Modal price is the headline; min and max are reported secondary values in ₹ per ${unitLabel(loaded.first!!.priceUnit)}.", 12, false)
                text(results, "Price range · ₹ per ${unitLabel(loaded.first!!.priceUnit)}", 15, true)
                addGroupedBarChart(loaded.first!!, loaded.second!!)
                text(results, "Reported modal price · gaps are left open", 15, true)
                text(results, "Green segments show consecutive reports; gold rings mark Date A and Date B.", 12, false)
                addModalLineChart(loaded.period, dateA, dateB, loaded.first!!.priceUnit)
                if (market == null) {
                    text(results, "Top 5 gainers and losers · matched market varieties", 15, true)
                    addMoverChart(loaded.ranking)
                    addMoverRows(loaded.ranking, loaded.allMandis)
                }
                text(results, "Source: data.gov.in Current Daily Price of Various Commodities from Various Markets (Mandi). Prices are reported modal prices, not live.", 12, false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setLoading(false)
                showError("Could not compare these reports. Please change the dates and try again.")
            }
        }
    }

    private fun chooseQuickDates(daysAgo: Int) {
        if (availableDates.isEmpty()) return
        val today = todayIso()
        val earlierRequest = if (daysAgo == 365) addDays(today, -1, year = true) else addDays(today, -daysAgo)
        val todayRequest = today
        selectedA = nearestEarlierDate(availableDates, earlierRequest)
        selectedB = nearestEarlierDate(availableDates, todayRequest)
        requestedA = earlierRequest
        requestedB = todayRequest
        updateDateLabels()
        clearResultsForSearch()
        if (selectedA == null || selectedB == null) {
            showEmpty("No earlier report is available for $commodity in the selected mandi. Available dates: ${availableDates.first()}–${availableDates.last()}.")
            return
        }
    }

    private fun showDatePicker(isDateA: Boolean) {
        if (availableDates.isEmpty()) return
        val min = isoToUtcMillis(availableDates.first())
        val max = isoToUtcMillis(availableDates.last())
        val selected = (if (isDateA) selectedA else selectedB)?.let(::isoToUtcMillis) ?: max
        val constraints = CalendarConstraints.Builder()
            .setStart(min)
            .setEnd(max)
            .setValidator(AvailableDateValidator(availableDates.map(::isoToUtcMillis).toLongArray()))
            .build()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(if (isDateA) "Choose Date A" else "Choose Date B")
            .setSelection(selected)
            .setCalendarConstraints(constraints)
            .build()
        picker.addOnPositiveButtonClickListener { millis ->
            val chosen = utcMillisToIso(millis)
            if (isDateA) {
                selectedA = chosen
                requestedA = null
            } else {
                selectedB = chosen
                requestedB = null
            }
            updateDateLabels()
            clearResultsForSearch()
            if (isDateA && openDateBAfterDateA) {
                openDateBAfterDateA = false
                dateBButton.post { showDatePicker(false) }
            }
        }
        picker.show((context as androidx.fragment.app.FragmentActivity).supportFragmentManager, "compare-date-${if (isDateA) "a" else "b"}")
    }

    private suspend fun updateMandiOptions(preferredMarket: String?) {
        val markets = withContext(Dispatchers.IO) { dao.latestMarketsForCommodity(commodity) }
        val allOption = "All Karnataka mandis"
        availableMandis = listOf(allOption) + markets.distinct().sorted()
        val selected = preferredMarket?.takeIf { it in availableMandis }
        val index = selected?.let(availableMandis::indexOf) ?: 0
        suppressSelection = true
        marketSpinner.adapter = adapter(availableMandis)
        marketSpinner.setSelection(index, false)
        market = availableMandis[index].takeUnless { it == allOption }
        prefs.edit().putString("compare-mandi", market ?: allOption).apply()
        suppressSelection = false
    }

    private fun clearResultsForSearch() {
        if (!::results.isInitialized) return
        results.removeAllViews()
        setLoading(false)
        showEmpty("Choose dates and tap Search to compare reported prices.")
    }

    private fun updateDateLabels() {
        dateAButton.text = selectedA?.let { "Date A · ${displayDate(it)}" } ?: "Date A"
        dateBButton.text = selectedB?.let { "Date B · ${displayDate(it)}" } ?: "Date B"
        val notes = listOfNotNull(fallbackNote(requestedA, selectedA), fallbackNote(requestedB, selectedB))
        dateNote.text = notes.joinToString("\n").ifBlank { "Select dates with a reported price for this commodity and mandi." }
    }

    private fun fallbackNote(requested: String?, actual: String?): String? =
        if (requested != null && actual != null && requested != actual) "Showing ${displayDate(actual)} (no report on ${displayDate(requested)})" else null

    private fun comparisonCard(record: PriceRecord, title: String) {
        card(
            results,
            title,
            "₹${format(record.modal)} / ${unitLabel(record.priceUnit)}",
            "Min ₹${format(record.min)} · Max ₹${format(record.max)} · ${displayDate(record.date)}"
        )
        unusualRangeNote(record)?.let { text(results, it, 12, false) }
    }

    private fun showChange(change: PriceChange, market: String, dateA: String, dateB: String) {
        val direction = when {
            change.amount > 0 -> "↑ Higher"
            change.amount < 0 -> "↓ Lower"
            else -> "→ Unchanged"
        }
        val percentage = change.percent?.let { " (${format(abs(it))}%)" }.orEmpty()
        val color = when {
            change.amount > 0 -> green
            change.amount < 0 -> gold
            else -> muted
        }
        val summary = when {
            change.amount > 0 -> "$commodity at $market is ₹${format(abs(change.amount))}$percentage higher on ${displayDate(dateB)} than on ${displayDate(dateA)}."
            change.amount < 0 -> "$commodity at $market is ₹${format(abs(change.amount))}$percentage lower on ${displayDate(dateB)} than on ${displayDate(dateA)}."
            else -> "$commodity at $market had the same modal price on ${displayDate(dateA)} and ${displayDate(dateB)}."
        }
        card(results, "Change · Date B vs Date A", "$direction · ₹${format(abs(change.amount))}$percentage", summary, color)
    }

    private fun addGroupedBarChart(a: PriceRecord, b: PriceRecord) {
        val chart = BarChart(context)
        val first = BarDataSet(listOf(BarEntry(0f, a.min.toFloat()), BarEntry(1f, a.modal.toFloat()), BarEntry(2f, a.max.toFloat())), "A · ${displayShortDate(a.date)}").apply { color = green; valueTextColor = ink; valueTextSize = 9f }
        val second = BarDataSet(listOf(BarEntry(0f, b.min.toFloat()), BarEntry(1f, b.modal.toFloat()), BarEntry(2f, b.max.toFloat())), "B · ${displayShortDate(b.date)}").apply { color = gold; valueTextColor = ink; valueTextSize = 9f }
        chart.data = BarData(first, second).apply { barWidth = 0.36f }
        chart.groupBars(0f, 0.24f, 0.06f)
        chart.setFitBars(true)
        chart.xAxis.apply {
            position = XAxis.XAxisPosition.BOTTOM
            granularity = 1f
            axisMinimum = 0f
            axisMaximum = 3f
            setCenterAxisLabels(true)
            valueFormatter = IndexAxisValueFormatter(listOf("Min", "Modal", "Max"))
            textColor = muted
            textSize = 10f
            setDrawGridLines(false)
        }
        chart.axisLeft.apply { axisMinimum = 0f; textColor = muted; textSize = 10f; valueFormatter = rupeeFormatter(a.priceUnit); setLabelCount(5, true) }
        chart.axisRight.isEnabled = false
        chart.description.isEnabled = false
        chart.setDrawGridBackground(false)
        chart.setScaleEnabled(false)
        chart.setExtraOffsets(10f, 24f, 10f, 8f)
        chart.setNoDataText("No paired reports for these dates.")
        chart.legend.apply {
            textColor = muted
            textSize = 10f
            verticalAlignment = com.github.mikephil.charting.components.Legend.LegendVerticalAlignment.TOP
            horizontalAlignment = com.github.mikephil.charting.components.Legend.LegendHorizontalAlignment.CENTER
            orientation = com.github.mikephil.charting.components.Legend.LegendOrientation.HORIZONTAL
            setDrawInside(false)
        }
        chart.animateY(500)
        chart.invalidate()
        addChartCard(chart, 278)
    }

    private fun addModalLineChart(records: List<PriceRecord>, dateA: String, dateB: String, priceUnit: String) {
        val chart = LineChart(context)
        val daily = records.groupBy { it.date }.toSortedMap().map { (date, rows) -> date to rows.first().modal }
        val segments = mutableListOf<MutableList<Pair<String, Double>>>()
        daily.forEach { point ->
            val current = segments.lastOrNull()
            if (current == null || dayNumber(point.first) - dayNumber(current.last().first) > 1) segments += mutableListOf(point)
            else current += point
        }
        val lineSets = mutableListOf<com.github.mikephil.charting.interfaces.datasets.ILineDataSet>()
        segments.forEach { points ->
            lineSets += LineDataSet(points.map { Entry(dayNumber(it.first).toFloat(), it.second.toFloat()) }, "Reported modal price").apply {
                color = green
                lineWidth = 2f
                setCircleColor(green)
                circleRadius = 3f
                setDrawValues(false)
                valueTextColor = ink
            }
        }
        val markers = daily.filter { it.first == dateA || it.first == dateB }
        if (markers.isNotEmpty()) {
            lineSets += LineDataSet(markers.map { Entry(dayNumber(it.first).toFloat(), it.second.toFloat()) }, "Selected dates").apply {
                color = Color.TRANSPARENT
                lineWidth = 0f
                setDrawValues(false)
                setDrawCircles(true)
                setCircleColor(gold)
                circleRadius = 6f
                setDrawCircleHole(true)
                circleHoleColor = context.getColor(R.color.card_surface)
            }
        }
        chart.data = LineData(lineSets)
        val spanDays = abs(dayNumber(dateB) - dayNumber(dateA)).coerceAtLeast(1L)
        chart.xAxis.apply {
            position = XAxis.XAxisPosition.BOTTOM
            granularity = (spanDays / 5f).coerceAtLeast(1f)
            isGranularityEnabled = true
            axisMinimum = minOf(dayNumber(dateA), dayNumber(dateB)).toFloat() - 1f
            axisMaximum = maxOf(dayNumber(dateA), dayNumber(dateB)).toFloat() + 1f
            setLabelCount(6, false)
            textColor = muted
            textSize = 10f
            setDrawGridLines(false)
            valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    val date = epochDayToIso(value.toLong())
                    return if (spanDays > 120) displayMonth(date) else displayDate(date)
                }
            }
            labelRotationAngle = 0f
        }
        chart.axisLeft.apply { axisMinimum = 0f; textColor = muted; textSize = 10f; valueFormatter = rupeeFormatter(priceUnit); setLabelCount(5, true) }
        chart.axisRight.isEnabled = false
        chart.description.isEnabled = false
        chart.setDrawGridBackground(false)
        chart.setScaleEnabled(false)
        chart.setExtraOffsets(10f, 22f, 10f, 12f)
        chart.legend.isEnabled = false
        chart.setNoDataText("No modal price reports are available in this period.")
        chart.animateX(500)
        addChartCard(chart, 290)
    }

    private fun addMoverChart(ranking: GainerLoserRanking) {
        val moves = ranking.gainers + ranking.losers
        if (moves.isEmpty()) {
            text(results, "No gainers or losers: matched market reports had no modal-price change, or no paired reports were available.", 13, false)
            return
        }
        val chart = HorizontalBarChart(context)
        val labels = moves.map { "${it.market} · ${it.variety} · ${displayGrade(it.grade)}" }
        val entries = moves.mapIndexed { index, move -> BarEntry(index.toFloat(), (move.change.percent ?: 0.0).toFloat()) }
        val set = BarDataSet(entries, "% modal-price change").apply {
            colors = moves.map { if (it.change.amount >= 0) green else gold }
            valueTextColor = ink
            valueTextSize = 9f
            valueFormatter = object : ValueFormatter() { override fun getBarLabel(barEntry: BarEntry) = "${format(barEntry.y.toDouble())}%" }
        }
        chart.data = BarData(set).apply { barWidth = 0.62f }
        chart.xAxis.apply {
            position = XAxis.XAxisPosition.BOTTOM
            granularity = 1f
            axisMinimum = minOf(0f, moves.minOf { it.change.percent!!.toFloat() } - 2f)
            axisMaximum = maxOf(0f, moves.maxOf { it.change.percent!!.toFloat() } + 2f)
            valueFormatter = object : ValueFormatter() { override fun getFormattedValue(value: Float) = "${format(value.toDouble())}%" }
            textColor = muted
        }
        chart.axisLeft.apply {
            axisMinimum = -0.5f
            axisMaximum = moves.size - 0.5f
            granularity = 1f
            valueFormatter = IndexAxisValueFormatter(labels)
            textColor = muted
        }
        chart.axisRight.isEnabled = false
        chart.description.isEnabled = false
        chart.setDrawGridBackground(false)
        chart.setScaleEnabled(false)
        chart.setExtraOffsets(8f, 12f, 10f, 12f)
        chart.legend.isEnabled = false
        chart.setNoDataText("No paired market reports to rank.")
        chart.animateY(500)
        chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
            override fun onValueSelected(entry: Entry?, highlight: Highlight?) {
                val index = entry?.x?.toInt() ?: return
                moves.getOrNull(index)?.let { openDetail(commodity, it.market) }
            }
            override fun onNothingSelected() = Unit
        })
        addChartCard(chart, 315)
    }

    private fun addMoverRows(ranking: GainerLoserRanking, mandis: Map<String, com.cropcompass.app.data.db.Mandi>) {
        val rows = ranking.gainers.map { it to true } + ranking.losers.map { it to false }
        rows.forEach { (move, isGainer) ->
            val district = mandis[move.market]?.district.orEmpty()
            val arrow = if (isGainer) "↑" else "↓"
            card(results, "$arrow ${move.market} · ${move.variety} · ${displayGrade(move.grade)}", "${format(move.change.percent ?: 0.0)}% · ₹${format(abs(move.change.amount))}", "$district · tap to view commodity details", if (isGainer) green else gold) {
                openDetail(commodity, move.market)
            }
        }
    }

    private fun selectionListener(onSelected: (Int) -> Unit) = object : android.widget.AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) = onSelected(position)
        override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
    }

    private fun adapter(values: List<String>) = ArrayAdapter(context, android.R.layout.simple_spinner_item, values).also {
        it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
    }

    private fun pickCrop(crops: List<String>, select: (String) -> Unit) {
        val query = android.widget.EditText(context).apply {
            hint = "Search crops"
            setSingleLine(true)
        }
        val choices = ArrayAdapter(context, android.R.layout.simple_list_item_1, crops.toMutableList())
        val list = android.widget.ListView(context).apply { adapter = choices }
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp, 8.dp, 20.dp, 0)
            addView(query, match())
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
            .setTitle("Choose a crop").setView(panel).setNegativeButton("Cancel", null).show()
        query.doAfterTextChanged { value ->
            val term = value.toString().trim()
            choices.setNotifyOnChange(false)
            choices.clear()
            choices.addAll(crops.filter { it.contains(term, ignoreCase = true) })
            choices.notifyDataSetChanged()
            query.error = if (choices.isEmpty) "No matching crops" else null
        }
        list.setOnItemClickListener { _, _, index, _ ->
            choices.getItem(index)?.let(select)
            dialog.dismiss()
        }
    }

    private fun spinner() = Spinner(context).apply { minimumHeight = 48.dp }

    private fun setLoading(value: Boolean) {
        searchButton.isEnabled = !value && selectedA != null && selectedB != null
        loading.visibility = if (value) View.VISIBLE else View.GONE
        if (::results.isInitialized) results.visibility = if (value) View.GONE else View.VISIBLE
        hideMessages()
    }

    private fun hideMessages() {
        if (::emptyState.isInitialized) emptyState.visibility = View.GONE
        if (::errorState.isInitialized) errorState.visibility = View.GONE
    }

    private fun showEmpty(message: String) {
        hideMessages()
        emptyState.text = message
        emptyState.visibility = View.VISIBLE
    }

    private fun showError(message: String) {
        hideMessages()
        errorState.text = message
        errorState.visibility = View.VISIBLE
    }

    private fun heading(value: String) = body.pageHeader(value)
    private fun labeled(value: String) = text(body, value, 14, true)
    private fun text(parent: LinearLayout, value: String, size: Int, bold: Boolean): TextView = TextView(context).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(ink)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, 6.dp, 0, 6.dp)
        parent.addView(this, match())
    }

    private fun badge(value: String) {
        val view = TextView(context).apply {
            text = value
            textSize = 12f
            setTextColor(context.getColor(R.color.green_dark))
            setBackgroundColor(context.getColor(R.color.pale_green))
            setPadding(12.dp, 8.dp, 12.dp, 8.dp)
        }
        body.addView(view, match())
    }

    private fun card(parent: LinearLayout, title: String, value: String, detail: String, valueColor: Int = ink, click: (() -> Unit)? = null) {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(16.dp, 14.dp, 16.dp, 14.dp) }
        box.addView(TextView(context).apply { text = title; textSize = 14f; setTextColor(muted) })
        box.addView(TextView(context).apply { text = value; textSize = 20f; setTypeface(typeface, android.graphics.Typeface.BOLD); setTextColor(valueColor); setPadding(0, 5.dp, 0, 2.dp) })
        box.addView(TextView(context).apply { text = detail; textSize = 13f; setTextColor(muted) })
        val card = MaterialCardView(context).apply {
            radius = 18.dp.toFloat()
            cardElevation = 0f
            setCardBackgroundColor(context.getColor(R.color.card_surface))
            addView(box)
            if (click != null) {
                isClickable = true
                isFocusable = true
                setOnClickListener { click() }
            }
        }
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 10.dp })
    }

    private fun rupeeFormatter(unit: String) = object : ValueFormatter() {
        override fun getFormattedValue(value: Float) = "₹${NumberFormat.getIntegerInstance(Locale.getDefault()).format(value.toInt())}"
    }
    private fun unitLabel(unit: String): String = when (unit) {
        "Rs./Quintal" -> "quintal"
        "Rs./Bundle" -> "bundle"
        "Rs./Unit" -> "unit"
        else -> unit.removePrefix("Rs./").ifBlank { "unit" }
    }
    private fun addChartCard(chart: View, height: Int) {
        val container = MaterialCardView(context).apply {
            radius = 18.dp.toFloat()
            cardElevation = 0f
            setCardBackgroundColor(context.getColor(R.color.card_surface))
            setContentPadding(8.dp, 8.dp, 8.dp, 8.dp)
            addView(chart, LinearLayout.LayoutParams(-1, -1))
        }
        results.addView(container, LinearLayout.LayoutParams(-1, height.dp).apply { topMargin = 6.dp; bottomMargin = 10.dp })
    }
    private fun match() = LinearLayout.LayoutParams(-1, -2)
    private val Int.dp get() = (this * context.resources.displayMetrics.density).toInt()

    private fun displayDate(iso: String): String = try { SimpleDateFormat("dd MMM yy", Locale.getDefault()).format(isoToDate(iso)) } catch (_: Exception) { iso }
    private fun displayShortDate(iso: String): String = try { SimpleDateFormat("dd MMM", Locale.getDefault()).format(isoToDate(iso)) } catch (_: Exception) { iso }
    private fun displayMonth(iso: String): String = try { SimpleDateFormat("MMM yy", Locale.getDefault()).format(isoToDate(iso)) } catch (_: Exception) { iso }
    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    private fun addDays(date: String, days: Int, year: Boolean = false): String {
        val calendar = Calendar.getInstance().apply { time = isoToDate(date) }
        if (year) calendar.add(Calendar.YEAR, days) else calendar.add(Calendar.DAY_OF_YEAR, days)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
    }
    private fun isoToDate(date: String): Date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!
    private fun isoToUtcMillis(date: String): Long = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(date)!!.time
    private fun utcMillisToIso(value: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(value))
    private fun dayNumber(date: String): Long = isoToUtcMillis(date) / DAY_MS
    private fun epochDayToIso(day: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(day * DAY_MS))
    private fun format(value: Double): String = String.format(Locale.getDefault(), "%.0f", value)
    private fun displayGrade(grade: String): String = grade.ifBlank { "Not reported" }

    private data class ComparisonData(
        val first: PriceRecord?, val second: PriceRecord?, val focusMarket: String?, val focusVariety: String?, val focusGrade: String?,
        val period: List<PriceRecord>, val ranking: GainerLoserRanking,
        val allMandis: Map<String, com.cropcompass.app.data.db.Mandi>,
        val recordsA: List<PriceRecord>, val recordsB: List<PriceRecord>
    )

    private class AvailableDateValidator(private val allowedDates: LongArray) : CalendarConstraints.DateValidator {
        override fun isValid(date: Long): Boolean = allowedDates.binarySearch(date) >= 0
        override fun describeContents(): Int = 0
        override fun writeToParcel(dest: Parcel, flags: Int) { dest.writeLongArray(allowedDates) }

        companion object CREATOR : Parcelable.Creator<AvailableDateValidator> {
            override fun createFromParcel(source: Parcel) = AvailableDateValidator(source.createLongArray() ?: longArrayOf())
            override fun newArray(size: Int): Array<AvailableDateValidator?> = arrayOfNulls(size)
        }
    }

    companion object { private const val DAY_MS = 86_400_000L }
}
