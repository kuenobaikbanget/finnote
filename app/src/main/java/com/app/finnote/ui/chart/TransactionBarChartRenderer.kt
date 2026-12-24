package com.app.finnote.ui.chart

import android.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.app.finnote.R
import com.app.finnote.model.RecurringMonth
import com.app.finnote.model.Transaction
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

interface OnMonthSelectedListener {
    fun onMonthSelected(monthKey: String, monthIndex: Int)
}

object TransactionBarChartRenderer {
    private var monthKeys = listOf<String>()
    private var selectedMonthIndex = 4
    private var onMonthSelectedListener: OnMonthSelectedListener? = null
    private var barChart: BarChart? = null
    private var incomeDataSet: BarDataSet? = null
    private var expenseDataSet: BarDataSet? = null
    // Single-pass aggregates backing both the bars and the monthly summary card,
    // so neither re-filters the full list. Invalidated on every render().
    private var cachedIncome = mapOf<String, Long>()
    private var cachedExpense = mapOf<String, Long>()
    private var lastRenderSignature: String? = null
    private var cachedTypeface: android.graphics.Typeface? = null
    private var typefaceLoaded = false

    /** Income/expense totals for [monthKey] from the last render; (0,0) before first render. */
    fun monthlyTotals(monthKey: String): Pair<Long, Long> =
        (cachedIncome[monthKey] ?: 0L) to (cachedExpense[monthKey] ?: 0L)

    fun setOnMonthSelectedListener(listener: OnMonthSelectedListener) {
        onMonthSelectedListener = listener
    }

    fun clearOnMonthSelectedListener(listener: OnMonthSelectedListener) {
        if (onMonthSelectedListener === listener) {
            onMonthSelectedListener = null
        }
        barChart = null
        incomeDataSet = null
        expenseDataSet = null
    }

    fun getSelectedMonthKey(): String {
        return if (selectedMonthIndex in monthKeys.indices) {
            monthKeys[selectedMonthIndex]
        } else {
            monthKeys.lastOrNull() ?: RecurringMonth.current()
        }
    }

    fun resetSelection() {
        selectedMonthIndex = 4
    }

    private fun updateHighlight() {
        barChart?.let { chart ->
            val context = chart.context
            val incomeFull = ContextCompat.getColor(context, R.color.green)
            val incomeFade = ColorUtils.setAlphaComponent(incomeFull, 153)
            val expenseFull = ContextCompat.getColor(context, R.color.pale_red)
            val expenseFade = ColorUtils.setAlphaComponent(expenseFull, 153)

            incomeDataSet?.colors = monthKeys.indices.map { i ->
                if (i == selectedMonthIndex) incomeFull else incomeFade
            }
            expenseDataSet?.colors = monthKeys.indices.map { i ->
                if (i == selectedMonthIndex) expenseFull else expenseFade
            }

            val x = selectedMonthIndex.toFloat() + 0.5f
            chart.highlightValues(
                arrayOf(
                    Highlight(x, 0f, 0),
                    Highlight(x, 0f, 1)
                )
            )
            chart.invalidate()
        }
    }

    fun render(
        barChart: BarChart,
        transactions: List<Transaction>,
        animate: Boolean = true,
        offsetMonths: Int = 0
    ) {
        this.barChart = barChart
        val context = barChart.context
        if (!typefaceLoaded) {
            cachedTypeface = ResourcesCompat.getFont(context, R.font.inter)
            typefaceLoaded = true
        }
        val typeface = cachedTypeface
        val incomeColor = ContextCompat.getColor(context, R.color.green)
        val expenseColor = ContextCompat.getColor(context, R.color.pale_red)
        val mutedTextColor = ContextCompat.getColor(context, R.color.text_muted_accessible)
        val inkColor = ContextCompat.getColor(context, R.color.black)
        val dividerColor = ContextCompat.getColor(context, R.color.divider_mist)

        val monthLabels = mutableListOf<String>()
        val generatedMonthKeys = mutableListOf<String>()
        val labelFormat = SimpleDateFormat("MMM", Locale.forLanguageTag("id-ID"))
        val keyFormat = SimpleDateFormat("yyyy-MM", Locale.US)

        for (i in 4 downTo 0) {
            val calendar = Calendar.getInstance()
            calendar.add(Calendar.MONTH, -(i + offsetMonths))
            monthLabels.add(labelFormat.format(calendar.time))
            generatedMonthKeys.add(keyFormat.format(calendar.time))
        }
        monthKeys = generatedMonthKeys
        selectedMonthIndex = selectedMonthIndex.coerceIn(monthKeys.indices)

        // One pass over the list; the old code filtered it 10x (2 types x 5 months).
        val incomeSums = mutableMapOf<String, Long>()
        val expenseSums = mutableMapOf<String, Long>()
        for (tx in transactions) {
            if (tx.date.length < 7) continue
            val key = tx.date.take(7)
            if (key !in monthKeys) continue
            if (tx.type == "income") incomeSums[key] = (incomeSums[key] ?: 0L) + tx.amount
            else if (tx.type == "expense") expenseSums[key] = (expenseSums[key] ?: 0L) + tx.amount
        }
        cachedIncome = incomeSums
        cachedExpense = expenseSums

        val signature = buildString {
            append(offsetMonths).append('|')
            monthKeys.joinTo(this, ",")
            append('|')
            monthKeys.joinTo(this, ",") { (incomeSums[it] ?: 0L).toString() }
            append('|')
            monthKeys.joinTo(this, ",") { (expenseSums[it] ?: 0L).toString() }
        }
        // Same months, same totals (e.g. revisit or duplicate emit): keep pixels, skip rebuild.
        if (signature == lastRenderSignature && barChart.data != null) {
            updateHighlight()
            barChart.invalidate()
            return
        }
        lastRenderSignature = signature

        val incomeEntries = monthKeys.mapIndexed { index, key ->
            BarEntry(index.toFloat(), (incomeSums[key] ?: 0L).toFloat())
        }

        val expenseEntries = monthKeys.mapIndexed { index, key ->
            BarEntry(index.toFloat(), (expenseSums[key] ?: 0L).toFloat())
        }

        incomeDataSet = BarDataSet(incomeEntries, context.getString(R.string.home_income_label)).apply {
            color = incomeColor
            valueTextColor = Color.TRANSPARENT
            setDrawValues(false)
            highLightAlpha = 0
        }

        expenseDataSet = BarDataSet(expenseEntries, context.getString(R.string.home_expense_label)).apply {
            color = expenseColor
            valueTextColor = Color.TRANSPARENT
            setDrawValues(false)
            highLightAlpha = 0
        }

        val groupSpace = 0.3f
        val barSpace = 0.05f
        val barWidth = 0.3f
        val barData = BarData(incomeDataSet, expenseDataSet).apply {
            this.barWidth = barWidth
        }

        barChart.apply {
            data = barData
            xAxis.axisMinimum = 0f
            groupBars(0f, groupSpace, barSpace)

            setDrawGridBackground(false)
            setDrawBarShadow(false)
            setDrawValueAboveBar(false)
            setDrawBorders(false)
            description.isEnabled = false
            setTouchEnabled(true)
            setPinchZoom(false)
            setScaleEnabled(false)
            extraBottomOffset = 20f

            setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                override fun onValueSelected(e: com.github.mikephil.charting.data.Entry?, h: Highlight?) {
                    h?.let {
                        val index = it.x.toInt()
                        if (index in monthKeys.indices) {
                            selectedMonthIndex = index
                            updateHighlight()
                            onMonthSelectedListener?.onMonthSelected(monthKeys[index], index)
                        }
                    }
                }

                override fun onNothingSelected() = Unit
            })

            // MPAndroidChart textSize is dp-based, so scale it like the rest of the UI.
            val scaledText = 11f * minOf(context.resources.configuration.fontScale, 1.3f)

            typeface?.let {
                xAxis.typeface = it
                axisLeft.typeface = it
                legend.typeface = it
            }
            xAxis.apply {
                valueFormatter = IndexAxisValueFormatter(monthLabels)
                position = XAxis.XAxisPosition.BOTTOM
                granularity = 1f
                setCenterAxisLabels(true)
                setDrawGridLines(false)
                setDrawAxisLine(false)
                textColor = mutedTextColor
                textSize = scaledText
                yOffset = 10f
                axisMinimum = 0f
                axisMaximum = barData.getGroupWidth(groupSpace, barSpace) * monthLabels.size
            }

            axisLeft.apply {
                setDrawGridLines(true)
                gridColor = dividerColor
                setDrawAxisLine(false)
                textColor = mutedTextColor
                textSize = scaledText
                xOffset = 10f
                axisMinimum = 0f
                granularity = 500000f
                isGranularityEnabled = true
                valueFormatter = object : com.github.mikephil.charting.formatter.ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return when {
                            value >= 1000000f -> {
                                val millions = value / 1000000f
                                if (millions % 1 == 0f) "${millions.toInt()}jt"
                                else "${String.format(Locale.US, "%.1f", millions).replace(".", ",")}jt"
                            }
                            value >= 1000f -> "${(value / 1000f).toInt()}rb"
                            else -> value.toInt().toString()
                        }
                    }
                }
            }

            axisRight.isEnabled = false

            legend.apply {
                isEnabled = true
                verticalAlignment = com.github.mikephil.charting.components.Legend.LegendVerticalAlignment.TOP
                horizontalAlignment = com.github.mikephil.charting.components.Legend.LegendHorizontalAlignment.RIGHT
                orientation = com.github.mikephil.charting.components.Legend.LegendOrientation.HORIZONTAL
                setDrawInside(false)
                yOffset = 10f
                form = com.github.mikephil.charting.components.Legend.LegendForm.CIRCLE
                textSize = scaledText
                textColor = inkColor

                val incomeEntry = com.github.mikephil.charting.components.LegendEntry().apply {
                    label = context.getString(R.string.home_income_label)
                    formColor = incomeColor
                    form = com.github.mikephil.charting.components.Legend.LegendForm.CIRCLE
                }
                val expenseEntry = com.github.mikephil.charting.components.LegendEntry().apply {
                    label = context.getString(R.string.home_expense_label)
                    formColor = expenseColor
                    form = com.github.mikephil.charting.components.Legend.LegendForm.CIRCLE
                }
                setCustom(listOf(incomeEntry, expenseEntry))
            }

            xAxis.labelRotationAngle = 0f
            if (animate) {
                animateY(240, com.github.mikephil.charting.animation.Easing.EaseOutQuart)
            }

            updateHighlight()
            invalidate()
        }
    }
}
