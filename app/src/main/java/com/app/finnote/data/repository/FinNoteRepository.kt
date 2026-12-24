package com.app.finnote.data.repository

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.app.finnote.data.DataStore
import com.app.finnote.model.BudgetEdit
import com.app.finnote.model.BudgetSave
import com.app.finnote.model.MonthlySummary
import com.app.finnote.model.RecurringExpense
import com.app.finnote.model.RecurringItem
import com.app.finnote.model.Transaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class FinNoteRepository(
    private val dataStore: DataStore
) {
    // Satu-satunya LiveData untuk list transaksi — semua observer di VM cukup collect ini.
    private val _transactions = MutableLiveData<List<Transaction>>()
    val transactions: LiveData<List<Transaction>> = _transactions

    private val _summary = MutableLiveData<MonthlySummary>()
    val summary: LiveData<MonthlySummary> = _summary

    private val localWrites = Mutex()

    // ── Transactions ──────────────────────────────────────────────────────

    suspend fun loadTransactions() = withContext(Dispatchers.IO) {
        localWrites.withLock {
            _transactions.postValue(dataStore.getAll())
        }
    }

    suspend fun addTransaction(tx: Transaction): Int = withContext(Dispatchers.IO) {
        localWrites.withLock {
            val localId = dataStore.addTransaction(tx).toInt()
            check(localId > 0) { "Could not persist transaction" }
            publishLocalChange()
            localId
        }
    }

    suspend fun updateTransaction(tx: Transaction): Int = withContext(Dispatchers.IO) {
        localWrites.withLock {
            check(dataStore.updateTransaction(tx)) { "Could not update transaction: ${tx.id}" }
            publishLocalChange()
            tx.id
        }
    }

    suspend fun deleteTransaction(localId: Int) = withContext(Dispatchers.IO) {
        localWrites.withLock {
            check(dataStore.deleteTransaction(localId)) { "Could not delete transaction: $localId" }
            publishLocalChange()
            Unit
        }
    }

    // ── Recurring expenses ────────────────────────────────────────────────

    internal suspend fun recurringItems(month: String): List<RecurringItem> = withContext(Dispatchers.IO) {
        dataStore.recurringItems(month)
    }

    internal suspend fun saveRecurring(month: String, id: Long?, expense: RecurringExpense, onlyThisMonth: Boolean) =
        withContext(Dispatchers.IO) {
            localWrites.withLock { dataStore.saveRecurring(month, id, expense, onlyThisMonth) }
        }

    internal suspend fun stopRecurring(month: String, id: Long) = withContext(Dispatchers.IO) {
        localWrites.withLock { dataStore.stopRecurring(month, id) }
    }

    internal suspend fun recordRecurring(month: String, ids: Set<Long>): Int = withContext(Dispatchers.IO) {
        localWrites.withLock {
            val posted = dataStore.recordRecurring(month, ids)
            if (posted.isNotEmpty()) {
                publishLocalChange()
            }
            posted.size
        }
    }

    // ── Monthly summary & budgets ─────────────────────────────────────────

    suspend fun loadSummary(monthKey: String) = withContext(Dispatchers.IO) {
        localWrites.withLock { emitLocalSummary(monthKey) }
    }

    internal suspend fun readBudgetSnapshot() = withContext(Dispatchers.IO) {
        localWrites.withLock { dataStore.readBudgetSnapshot() }
    }

    internal suspend fun applyBudgetEdit(edit: BudgetEdit): BudgetSave = withContext(Dispatchers.IO) {
        localWrites.withLock {
            val result = dataStore.applyBudgetEdit(edit)
            if (result is BudgetSave.Saved) {
                emitLocalSummary(result.snapshot.period.key)
            }
            result
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────

    private fun publishLocalChange() {
        _transactions.postValue(dataStore.getAll())
    }

    private fun emitLocalSummary(monthKey: String) {
        val income = dataStore.getIncomeByMonth(monthKey).toLong()
        val expense = dataStore.getExpenseByMonth(monthKey)
        val limit = dataStore.getMonthlyLimit(monthKey).toLong()
        _summary.postValue(
            MonthlySummary(
                month = monthKey,
                income = income,
                expense = expense,
                limit = limit,
                remaining = (limit - expense).coerceAtLeast(0)
            )
        )
    }
}
