package com.app.finnote.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

internal data class BudgetPeriod(val key: String, val daysLeft: Int) {
    companion object {
        fun current(today: Calendar = Calendar.getInstance()): BudgetPeriod {
            val key = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = today.timeZone }.format(today.time)
            return BudgetPeriod(key, today.getActualMaximum(Calendar.DAY_OF_MONTH) - today.get(Calendar.DAY_OF_MONTH) + 1)
        }
    }
}

internal data class BudgetSnapshot(val period: BudgetPeriod, val limit: Int, val expense: Long, val version: String) {
    fun hasSameBasisAs(other: BudgetSnapshot): Boolean =
        period.key == other.period.key && version == other.version && limit == other.limit && expense == other.expense
}

internal data class BudgetEdit(val base: BudgetSnapshot, val amount: Int, val operationId: String)

internal sealed interface BudgetSave {
    data class Saved(val snapshot: BudgetSnapshot, val changed: Boolean) : BudgetSave
    data class Changed(val snapshot: BudgetSnapshot) : BudgetSave
}

internal object BudgetSpin {
    fun draw(random: Random = Random.Default): Int =
        if (random.nextInt(10) < 9) random.nextInt(1, 1_000_001)
        else random.nextInt(1_000_001, 10_000_000)

    fun daily(remaining: Long, days: Int): Long = (remaining.coerceAtLeast(0) + days / 2) / days
}
