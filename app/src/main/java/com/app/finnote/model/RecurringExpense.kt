package com.app.finnote.model

import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

internal data class RecurringExpense(val name: String, val category: String, val amount: Int, val day: Int)
internal data class RecurringItem(
    val id: Long,
    val expense: RecurringExpense,
    val recorded: Boolean,
    val active: Boolean = true
)

/** ISO month keys sort chronologically in SQLite, independently of the display locale. */
internal object RecurringMonth {
    private val monthNames = DateFormatSymbols(Locale.forLanguageTag("id-ID")).months
    private val isoMonth = Regex("[0-9]{4}-(0[1-9]|1[0-2])")

    fun current(): String = key(GregorianCalendar())

    fun isValid(month: String): Boolean = isoMonth.matches(month) && !month.startsWith("0000")

    fun shift(month: String, offset: Int): String = key(calendar(month).apply { add(Calendar.MONTH, offset) })

    fun label(month: String): String = "${monthNames[month.substring(5).toInt() - 1]} ${month.take(4)}"

    fun date(month: String, day: Int): String {
        require(day in 1..31)
        val actualDay = day.coerceAtMost(calendar(month).getActualMaximum(Calendar.DAY_OF_MONTH))
        return "$month-${actualDay.toString().padStart(2, '0')}"
    }

    private fun calendar(month: String): GregorianCalendar {
        require(isValid(month)) { "Expected yyyy-MM" }
        return GregorianCalendar(month.substring(0, 4).toInt(), month.substring(5).toInt() - 1, 1)
    }

    private fun key(calendar: Calendar): String =
        "${calendar.get(Calendar.YEAR).toString().padStart(4, '0')}-${(calendar.get(Calendar.MONTH) + 1).toString().padStart(2, '0')}"
}
