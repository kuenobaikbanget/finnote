package com.app.finnote.ui.component

import com.app.finnote.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class JejakJajanAggregationTest {

    private fun createCalendar(year: Int, month: Int, dayOfMonth: Int): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    @Test
    fun `Dec 29 to Jan 4 crosses year boundary correctly`() {
        // Reference date: Jan 4, 2024
        val referenceDate = createCalendar(2024, 1, 4)
        val period = JejakJajanAggregation.aggregatePeriod(
            transactions = emptyList(),
            referenceDate = referenceDate,
            periodOffset = 0,
            locale = Locale.forLanguageTag("id-ID")
        )

        assertEquals(7, period.days.size)
        val expectedKeys = listOf(
            "2023-12-29",
            "2023-12-30",
            "2023-12-31",
            "2024-01-01",
            "2024-01-02",
            "2024-01-03",
            "2024-01-04"
        )
        val actualKeys = period.days.map { it.dateKey }
        assertEquals(expectedKeys, actualKeys)

        // Range label should contain both years
        assertTrue(period.periodRangeLabel.contains("2023"))
        assertTrue(period.periodRangeLabel.contains("2024"))
    }

    @Test
    fun `two expenses on one day sum using Long, income and malformed dates are ignored`() {
        val referenceDate = createCalendar(2024, 5, 14)
        val transactions = listOf(
            Transaction(id = 1, title = "Kopi", amount = 30000, date = "2024-05-14", type = "expense"),
            Transaction(id = 2, title = "Makan Siang", amount = 45000, date = "2024-05-14", type = "expense"),
            Transaction(id = 3, title = "Gaji", amount = 5000000, date = "2024-05-14", type = "income"),
            Transaction(id = 4, title = "Beli Buku", amount = 10000, date = "invalid-date", type = "expense"),
            Transaction(id = 5, title = "Camilan", amount = 15000, date = "2024-05", type = "expense"),
            Transaction(id = 6, title = "Snack", amount = 20000, date = "2024-13-40", type = "expense")
        )

        val period = JejakJajanAggregation.aggregatePeriod(
            transactions = transactions,
            referenceDate = referenceDate,
            periodOffset = 0,
            locale = Locale.forLanguageTag("id-ID")
        )

        val targetDay = period.days.first { it.dateKey == "2024-05-14" }
        // Income and malformed dates ignored; sum of 30,000 + 45,000 = 75,000
        assertEquals(75000L, targetDay.totalExpense)
        assertEquals(2, targetDay.expenses.size)
        // Descending order of transaction id
        assertEquals(2, targetDay.expenses[0].id)
        assertEquals(1, targetDay.expenses[1].id)
    }

    @Test
    fun `previous period moves seven calendar days and empty days total zero`() {
        val referenceDate = createCalendar(2024, 5, 14)
        val previousPeriod = JejakJajanAggregation.aggregatePeriod(
            transactions = emptyList(),
            referenceDate = referenceDate,
            periodOffset = -1,
            locale = Locale.forLanguageTag("id-ID")
        )

        assertEquals(7, previousPeriod.days.size)
        val expectedKeys = listOf(
            "2024-05-01",
            "2024-05-02",
            "2024-05-03",
            "2024-05-04",
            "2024-05-05",
            "2024-05-06",
            "2024-05-07"
        )
        assertEquals(expectedKeys, previousPeriod.days.map { it.dateKey })

        for (day in previousPeriod.days) {
            assertEquals(0L, day.totalExpense)
            assertTrue(day.expenses.isEmpty())
        }
        assertEquals(0L, previousPeriod.maxPositiveExpense)
        assertTrue(previousPeriod.canNavigateNext)

        // On period change, last date of period is selected
        val selectedDate = JejakJajanAggregation.resolveSelectedDate(previousPeriod, null)
        assertEquals("2024-05-07", selectedDate)
    }

    @Test
    fun `sum above Int MAX_VALUE accumulates without overflow`() {
        val referenceDate = createCalendar(2024, 5, 14)
        val transactions = listOf(
            Transaction(id = 1, title = "Investasi A", amount = Int.MAX_VALUE, date = "2024-05-14", type = "expense"),
            Transaction(id = 2, title = "Investasi B", amount = 1000, date = "2024-05-14", type = "expense")
        )

        val period = JejakJajanAggregation.aggregatePeriod(
            transactions = transactions,
            referenceDate = referenceDate,
            periodOffset = 0,
            locale = Locale.forLanguageTag("id-ID")
        )

        val targetDay = period.days.first { it.dateKey == "2024-05-14" }
        val expectedSum = Int.MAX_VALUE.toLong() + 1000L
        assertEquals(expectedSum, targetDay.totalExpense)
        assertTrue(targetDay.totalExpense > Int.MAX_VALUE.toLong())
        assertEquals(expectedSum, period.maxPositiveExpense)
    }

    @Test
    fun `forward navigation cannot exceed current period and is clamped`() {
        val referenceDate = createCalendar(2024, 5, 14)
        val clampedPeriod = JejakJajanAggregation.aggregatePeriod(
            transactions = emptyList(),
            referenceDate = referenceDate,
            periodOffset = 3, // Future offset attempted
            locale = Locale.forLanguageTag("id-ID")
        )

        // Offset clamped to 0
        assertEquals(0, clampedPeriod.periodOffset)
        assertFalse(clampedPeriod.canNavigateNext)
        assertEquals("2024-05-14", clampedPeriod.days.last().dateKey)
    }

    @Test
    fun `leap year February 29 is correctly included`() {
        // Reference date: Mar 2, 2024 (2024 is a leap year)
        val referenceDate = createCalendar(2024, 3, 2)
        val period = JejakJajanAggregation.aggregatePeriod(
            transactions = emptyList(),
            referenceDate = referenceDate,
            periodOffset = 0,
            locale = Locale.forLanguageTag("id-ID")
        )

        val keys = period.days.map { it.dateKey }
        assertTrue("Expected 2024-02-29 in $keys", keys.contains("2024-02-29"))
        assertEquals("2024-03-02", keys.last())
        assertEquals("2024-02-25", keys.first())
    }

    @Test
    fun `resolveSelectedDate keeps valid candidate and falls back properly`() {
        val referenceDate = createCalendar(2024, 5, 14)
        val period = JejakJajanAggregation.aggregatePeriod(
            transactions = emptyList(),
            referenceDate = referenceDate,
            periodOffset = 0,
            locale = Locale.forLanguageTag("id-ID")
        )

        // Valid candidate in period
        val resolvedValid = JejakJajanAggregation.resolveSelectedDate(period, "2024-05-10")
        assertEquals("2024-05-10", resolvedValid)

        // Invalid candidate outside period -> falls back to today if present
        val resolvedInvalid = JejakJajanAggregation.resolveSelectedDate(period, "2023-01-01")
        assertEquals("2024-05-14", resolvedInvalid)

        // Null candidate -> falls back to today if present
        val resolvedNull = JejakJajanAggregation.resolveSelectedDate(period, null)
        assertEquals("2024-05-14", resolvedNull)

        // In historical period with no today, falls back to last date
        val histPeriod = JejakJajanAggregation.aggregatePeriod(
            transactions = emptyList(),
            referenceDate = referenceDate,
            periodOffset = -1,
            locale = Locale.forLanguageTag("id-ID")
        )
        val resolvedHistNull = JejakJajanAggregation.resolveSelectedDate(histPeriod, null)
        assertEquals("2024-05-07", resolvedHistNull)
    }

    @Test
    fun `formatPeriodRange handles same month, different month, and different year`() {
        val locale = Locale.forLanguageTag("id-ID")
        // Same month
        val start1 = createCalendar(2024, 5, 8)
        val end1 = createCalendar(2024, 5, 14)
        val range1 = JejakJajanAggregation.formatPeriodRange(start1, end1, locale)
        assertEquals("8 – 14 Mei 2024", range1)

        // Different month, same year
        val start2 = createCalendar(2024, 4, 28)
        val end2 = createCalendar(2024, 5, 4)
        val range2 = JejakJajanAggregation.formatPeriodRange(start2, end2, locale)
        assertEquals("28 Apr – 4 Mei 2024", range2)

        // Different year
        val start3 = createCalendar(2023, 12, 29)
        val end3 = createCalendar(2024, 1, 4)
        val range3 = JejakJajanAggregation.formatPeriodRange(start3, end3, locale)
        assertEquals("29 Des 2023 – 4 Jan 2024", range3)
    }
}
