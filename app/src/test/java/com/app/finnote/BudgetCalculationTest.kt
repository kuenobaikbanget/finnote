package com.app.finnote

import com.app.finnote.model.MonthlySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetCalculationTest {

    @Test
    fun monthlySummary_remainingCalculation() {
        val summary = MonthlySummary(
            month = "2024-05",
            income = 10000000L,
            expense = 3500000L,
            limit = 5000000L,
            remaining = 1500000L
        )

        assertEquals(1500000L, summary.limit - summary.expense)
        assertTrue(summary.remaining >= 0)
    }

    @Test
    fun budgetExceeded_calculation() {
        val limit = 5000000L
        val expense = 6000000L
        val remaining = limit - expense

        assertTrue(remaining < 0)
        assertEquals(-1000000L, remaining)
    }
}
