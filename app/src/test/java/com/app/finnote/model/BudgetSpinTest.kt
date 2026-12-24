package com.app.finnote.model

import java.util.Calendar
import java.util.GregorianCalendar
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class BudgetSpinTest {
    @Test fun nineTicketsDrawThroughOneMillionAndOneDrawsStrictlyAbove() {
        for (ticket in 0..9) {
            val first = if (ticket < 9) 1 else 1_000_001
            val last = if (ticket < 9) 1_000_000 else 9_999_999
            for (amount in listOf(first, last)) {
                val random = object : Random() {
                    override fun nextInt(until: Int): Int {
                        assertEquals(10, until)
                        return ticket
                    }

                    override fun nextInt(from: Int, until: Int): Int {
                        assertEquals(first, from)
                        assertEquals(last + 1, until)
                        return amount
                    }

                    override fun nextBits(bitCount: Int): Int = error("Unexpected RNG call")
                }
                assertEquals(amount, BudgetSpin.draw(random))
                assertEquals(amount, BudgetSpin.draw(random))
            }
        }
    }

    @Test fun dailyAverageRoundsToRupiahAndIncludesToday() {
        val today = GregorianCalendar(2028, Calendar.FEBRUARY, 20)
        val period = BudgetPeriod.current(today)
        assertEquals(BudgetPeriod("2028-02", 10), period)
        assertEquals(446_481L, BudgetSpin.daily(4_464_814, period.daysLeft))
        assertEquals(1L, BudgetSpin.daily(5, period.daysLeft))
        today.set(Calendar.DAY_OF_MONTH, 29)
        assertEquals(1, BudgetPeriod.current(today).daysLeft)
    }
}
