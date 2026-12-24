package com.app.finnote.ui.component

import com.app.finnote.model.Transaction
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class JejakJajanDay(
    val dateKey: String, // "yyyy-MM-dd"
    val calendar: Calendar,
    val dayOfWeekShort: String, // e.g. "Sen"
    val dayOfMonth: Int, // 1..31
    val fullDateLabel: String, // e.g. "14 Mei 2024"
    val accessibleDateLabel: String, // e.g. "Selasa, 14 Mei 2024"
    val totalExpense: Long,
    val expenses: List<Transaction>, // sorted by id descending
    val isToday: Boolean
)

data class JejakJajanPeriod(
    val anchorDateKey: String,
    val periodOffset: Int,
    val days: List<JejakJajanDay>,
    val maxPositiveExpense: Long,
    val canNavigateNext: Boolean,
    val periodRangeLabel: String
)

object JejakJajanAggregation {
    const val DAYS_IN_PERIOD = 7
    const val ISO_DATE_PATTERN = "yyyy-MM-dd"

    fun createIsoDateFormat(): SimpleDateFormat =
        SimpleDateFormat(ISO_DATE_PATTERN, Locale.US).apply { isLenient = false }

    fun createCurrencyFormatter(locale: Locale = Locale.forLanguageTag("id-ID")): NumberFormat =
        NumberFormat.getCurrencyInstance(locale).apply { maximumFractionDigits = 0 }

    fun normalizeCalendar(calendar: Calendar): Calendar {
        return (calendar.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    fun isValidIsoDate(dateStr: String?): Boolean {
        if (dateStr == null || dateStr.length != 10) return false
        val format = createIsoDateFormat()
        return try {
            val parsed = format.parse(dateStr) ?: return false
            format.format(parsed) == dateStr
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Pure aggregation function.
     * Computes the 7-day period and daily expense totals.
     *
     * @param transactions All transactions to aggregate.
     * @param referenceDate The anchor calendar (today).
     * @param periodOffset Period offset in weeks (0 = current week ending today, -1 = previous week, etc. Clamped to <= 0).
     * @param locale Locale for date labels (defaults to id-ID).
     */
    fun aggregatePeriod(
        transactions: List<Transaction>,
        referenceDate: Calendar,
        periodOffset: Int,
        locale: Locale = Locale.forLanguageTag("id-ID")
    ): JejakJajanPeriod {
        val clampedOffset = periodOffset.coerceAtMost(0)
        val isoFormat = createIsoDateFormat()
        val normalizedAnchor = normalizeCalendar(referenceDate)
        val anchorDateKey = isoFormat.format(normalizedAnchor.time)

        // Period end date = referenceDate + (clampedOffset * 7) days
        val periodEndCal = (normalizedAnchor.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, clampedOffset * DAYS_IN_PERIOD)
        }

        val dayList = ArrayList<JejakJajanDay>(DAYS_IN_PERIOD)
        val dayOfWeekFormat = SimpleDateFormat("EEE", locale)
        val fullDateFormat = SimpleDateFormat("d MMMM yyyy", locale)
        val accessibleDateFormat = SimpleDateFormat("EEEE, d MMMM yyyy", locale)

        for (i in 0 until DAYS_IN_PERIOD) {
            val dayCal = (periodEndCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, i - (DAYS_IN_PERIOD - 1))
            }
            val dateKey = isoFormat.format(dayCal.time)
            val isToday = (dateKey == anchorDateKey && clampedOffset == 0)

            // Filter: only type == "expense", valid date, and date == dateKey
            val dayExpenses = transactions.filter { tx ->
                tx.type == "expense" && isValidIsoDate(tx.date) && tx.date == dateKey
            }.sortedByDescending { it.id }

            var total: Long = 0L
            for (tx in dayExpenses) {
                total += tx.amount.toLong()
            }

            val dayOfWeekShort = dayOfWeekFormat.format(dayCal.time)
                .replace(".", "")
                .capitalizeFirst(locale)
            val dayOfMonth = dayCal.get(Calendar.DAY_OF_MONTH)
            val fullDateLabel = fullDateFormat.format(dayCal.time)
            val accessibleDateLabel = accessibleDateFormat.format(dayCal.time)

            dayList.add(
                JejakJajanDay(
                    dateKey = dateKey,
                    calendar = dayCal,
                    dayOfWeekShort = dayOfWeekShort,
                    dayOfMonth = dayOfMonth,
                    fullDateLabel = fullDateLabel,
                    accessibleDateLabel = accessibleDateLabel,
                    totalExpense = total,
                    expenses = dayExpenses,
                    isToday = isToday
                )
            )
        }

        var maxExpense = 0L
        for (day in dayList) {
            if (day.totalExpense > maxExpense) {
                maxExpense = day.totalExpense
            }
        }

        val canNavigateNext = clampedOffset < 0
        val periodRangeLabel = formatPeriodRange(dayList.first().calendar, dayList.last().calendar, locale)

        return JejakJajanPeriod(
            anchorDateKey = anchorDateKey,
            periodOffset = clampedOffset,
            days = dayList,
            maxPositiveExpense = maxExpense,
            canNavigateNext = canNavigateNext,
            periodRangeLabel = periodRangeLabel
        )
    }

    fun formatPeriodRange(startCal: Calendar, endCal: Calendar, locale: Locale): String {
        val startYear = startCal.get(Calendar.YEAR)
        val endYear = endCal.get(Calendar.YEAR)
        val startMonth = startCal.get(Calendar.MONTH)
        val endMonth = endCal.get(Calendar.MONTH)

        return if (startYear != endYear) {
            val formatWithYear = SimpleDateFormat("d MMM yyyy", locale)
            "${formatWithYear.format(startCal.time)} – ${formatWithYear.format(endCal.time)}"
        } else if (startMonth != endMonth) {
            val formatWithMonth = SimpleDateFormat("d MMM", locale)
            val formatWithYear = SimpleDateFormat("d MMM yyyy", locale)
            "${formatWithMonth.format(startCal.time)} – ${formatWithYear.format(endCal.time)}"
        } else {
            val startDay = startCal.get(Calendar.DAY_OF_MONTH)
            val formatWithYear = SimpleDateFormat("d MMM yyyy", locale)
            "$startDay – ${formatWithYear.format(endCal.time)}"
        }
    }

    fun resolveSelectedDate(period: JejakJajanPeriod, candidateKey: String?): String {
        if (candidateKey != null && period.days.any { it.dateKey == candidateKey }) {
            return candidateKey
        }
        val today = period.days.firstOrNull { it.isToday }
        return today?.dateKey ?: period.days.last().dateKey
    }

    private fun String.capitalizeFirst(locale: Locale): String {
        return if (isNotEmpty()) substring(0, 1).uppercase(locale) + substring(1) else this
    }
}
