package com.app.finnote

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.app.finnote.data.DataStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonthlyBudgetPersistenceTest {
    @Test fun monthlyBudgetIsLockedAndNextMonthIsIndependent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        DataStore.init(context)
        val db = context.openOrCreateDatabase("finnote.db", Context.MODE_PRIVATE, null)
        val months = arrayOf("2098-12", "2099-01", "2099-02")
        try {
            months.forEach { db.delete("monthly_budgets", "month_key = ?", arrayOf(it)) }
            assertTrue(DataStore.setMonthlyLimitIfUnset(months[0], 1200000))
            assertFalse(DataStore.setMonthlyLimitIfUnset(months[0], 1500000))
            assertEquals(1200000, DataStore.getMonthlyLimit(months[0]))
            assertEquals(0, DataStore.getMonthlyLimit(months[1]))
            assertTrue(DataStore.setMonthlyLimitIfUnset(months[1], 1700000))
            assertFalse(DataStore.setMonthlyLimitIfUnset(months[1], 1800000))
            DataStore.init(context)
            assertEquals(1700000, DataStore.getMonthlyLimit(months[1]))
            assertEquals(0, DataStore.getMonthlyLimit(months[2]))
        } finally {
            months.forEach { db.delete("monthly_budgets", "month_key = ?", arrayOf(it)) }
            db.close()
        }
    }
}
