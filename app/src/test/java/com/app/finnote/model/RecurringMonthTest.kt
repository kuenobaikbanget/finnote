package com.app.finnote.model

import org.junit.Assert.assertEquals
import org.junit.Test

class RecurringMonthTest {
    @Test fun billOnThe31stDoesNotSpillIntoNextMonthOrLoseItsUsualDay() {
        val january = "2028-01"
        val february = RecurringMonth.shift(january, 1)
        assertEquals("2028-02-29", RecurringMonth.date(february, 31))
        assertEquals("2028-03-31", RecurringMonth.date(RecurringMonth.shift(february, 1), 31))
        assertEquals("2027-02-28", RecurringMonth.date(RecurringMonth.shift(february, -12), 31))
    }
}
