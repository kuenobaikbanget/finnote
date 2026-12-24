package com.app.finnote.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.app.finnote.model.BudgetEdit
import com.app.finnote.model.BudgetPeriod
import com.app.finnote.model.BudgetSave
import com.app.finnote.model.BudgetSnapshot
import com.app.finnote.model.RecurringExpense
import com.app.finnote.model.Transaction
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object DataStore {
    private const val DEFAULT_MONTHLY_LIMIT = 0
    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"

    private lateinit var dbHelper: FinNoteDatabaseHelper

    fun init(context: Context) {
        dbHelper = FinNoteDatabaseHelper(context.applicationContext)
    }

    // ── Preferences helpers ───────────────────────────────

    private fun getPref(key: String, default: String = ""): String {
        return try {
            val cursor = dbHelper.readableDatabase.rawQuery(
                "SELECT value FROM preferences WHERE key = ?", arrayOf(key)
            )
            cursor.use {
                if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow("value")) ?: default
                else default
            }
        } catch (_: Exception) { default }
    }

    private fun setPref(key: String, value: String) {
        val values = ContentValues().apply { put("key", key); put("value", value) }
        dbHelper.writableDatabase.insertWithOnConflict(
            "preferences", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    // ── User profile ──────────────────────────────────────

    fun getUserName(): String = getPref("user_name")
    fun setUserName(name: String) = setPref("user_name", name.trim())

    fun getAvatarUri(): String? = getPref("avatar_uri").ifBlank { null }
    fun setAvatarUri(uri: String) = setPref("avatar_uri", uri)

    fun getJoinedDate(): String = getPref("joined_date")

    // ── Theme ───────────────────────────────────────────
    // "system" (default, ikuti sistem) | "light" | "dark". Disimpan di tabel preferences yang sama.
    fun getThemeMode(): String = getPref("theme_mode", THEME_SYSTEM)
    fun setThemeMode(mode: String) = setPref("theme_mode", mode)

    // ── Transactions ──────────────────────────────────────

    fun getAll(): List<Transaction> {
        return try {
            val cursor = dbHelper.readableDatabase.rawQuery(
                "SELECT * FROM transactions ORDER BY date ASC", null
            )
            cursor.use {
                val list = mutableListOf<Transaction>()
                while (it.moveToNext()) list.add(Transaction.fromCursor(it))
                list
            }
        } catch (_: Exception) { emptyList() }
    }

    fun addTransaction(transaction: Transaction): Long =
        insertTransaction(dbHelper.writableDatabase, transaction)

    private fun insertTransaction(db: SQLiteDatabase, transaction: Transaction): Long {
        val localId = db.insertOrThrow("transactions", null, transactionValues(transaction))
        check(localId in 1..Int.MAX_VALUE.toLong()) { "Invalid transaction ID: $localId" }
        return localId
    }

    private fun transactionValues(transaction: Transaction) = ContentValues().apply {
        put("title", transaction.title)
        put("amount", transaction.amount)
        put("date", transaction.date)
        put("type", transaction.type)
        put("category", transaction.category)
        put("description", transaction.description)
    }

    fun getTransactionById(id: Int): Transaction? {
        return try {
            val cursor = dbHelper.readableDatabase.rawQuery(
                "SELECT * FROM transactions WHERE id = ?", arrayOf(id.toString())
            )
            cursor.use { if (it.moveToFirst()) Transaction.fromCursor(it) else null }
        } catch (_: Exception) { null }
    }

    fun updateTransaction(transaction: Transaction): Boolean {
        val values = transactionValues(transaction)
        return dbHelper.writableDatabase.update(
            "transactions", values, "id = ?",
            arrayOf(transaction.id.toString())
        ) == 1
    }

    fun deleteTransaction(id: Int): Boolean {
        return try {
            dbHelper.writableDatabase.delete(
                "transactions", "id = ?", arrayOf(id.toString())
            ) > 0
        } catch (_: Exception) { false }
    }

    // ── Recurring monthly expenses ────────────────────────

    internal fun recurringItems(month: String) =
        RecurringStorage.items(dbHelper.readableDatabase, month)

    internal fun saveRecurring(month: String, id: Long?, expense: RecurringExpense, onlyThisMonth: Boolean) =
        writeTransaction { db -> RecurringStorage.save(db, month, id, expense, onlyThisMonth) }

    internal fun stopRecurring(month: String, id: Long) =
        RecurringStorage.stop(dbHelper.writableDatabase, month, id)

    internal fun recordRecurring(month: String, ids: Set<Long>): List<Int> = writeTransaction { db ->
        RecurringStorage.record(db, month, ids) { insertTransaction(db, it) }
    }

    // ── Monthly Budgets ───────────────────────────────────

    fun getMonthlyLimit(monthKey: String): Int {
        return try {
            val cursor = dbHelper.readableDatabase.rawQuery(
                "SELECT limit_amount FROM monthly_budgets WHERE month_key = ?", arrayOf(monthKey)
            )
            cursor.use {
                if (it.moveToFirst()) it.getInt(it.getColumnIndexOrThrow("limit_amount"))
                else DEFAULT_MONTHLY_LIMIT
            }
        } catch (_: Exception) { DEFAULT_MONTHLY_LIMIT }
    }

    internal fun readBudgetSnapshot(): BudgetSnapshot = writeTransaction { db ->
        db.readBudget(BudgetPeriod.current())
    }

    internal fun applyBudgetEdit(edit: BudgetEdit): BudgetSave = writeTransaction { db ->
        val period = BudgetPeriod.current()
        val current = db.readBudget(period)
        when {
            period.key == edit.base.period.key && current.version == edit.operationId ->
                BudgetSave.Saved(current, changed = false)
            !current.hasSameBasisAs(edit.base) ->
                BudgetSave.Changed(current)
            else -> {
                val values = ContentValues().apply {
                    put("month_key", period.key)
                    put("limit_amount", edit.amount)
                    put("last_operation", edit.operationId)
                }
                if (db.update("monthly_budgets", values, "month_key = ?", arrayOf(period.key)) == 0) {
                    db.insertOrThrow("monthly_budgets", null, values)
                }
                BudgetSave.Saved(current.copy(limit = edit.amount, version = edit.operationId), changed = true)
            }
        }
    }

    private inline fun <T> writeTransaction(block: (SQLiteDatabase) -> T): T {
        val db = dbHelper.writableDatabase
        db.beginTransactionNonExclusive()
        try {
            val result = block(db)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    private fun SQLiteDatabase.readBudget(period: BudgetPeriod): BudgetSnapshot {
        val expense = sumExpense(period.key)
        return rawQuery(
            "SELECT limit_amount, last_operation FROM monthly_budgets WHERE month_key = ?",
            arrayOf(period.key)
        ).use {
            if (it.moveToFirst()) BudgetSnapshot(period, it.getInt(0), expense, it.getString(1))
            else BudgetSnapshot(period, DEFAULT_MONTHLY_LIMIT, expense, "")
        }
    }

    /** Atomically set an unset month; a positive existing limit is never replaced. */
    fun setMonthlyLimitIfUnset(monthKey: String, limit: Int): Boolean {
        require(limit > 0)
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("month_key", monthKey)
                put("limit_amount", limit)
            }
            val inserted = db.insertWithOnConflict("monthly_budgets", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
            val updated = if (!inserted) db.update("monthly_budgets", values, "month_key = ? AND limit_amount <= 0", arrayOf(monthKey)) > 0 else false
            db.setTransactionSuccessful()
            return inserted || updated
        } finally {
            db.endTransaction()
        }
    }

    // ── Monthly Summaries ─────────────────────────────────

    internal fun getExpenseByMonth(monthKey: String): Long = try {
        dbHelper.readableDatabase.sumExpense(monthKey)
    } catch (_: android.database.SQLException) {
        0L
    }

    private fun SQLiteDatabase.sumExpense(monthKey: String): Long = rawQuery(
        "SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = 'expense' AND date LIKE ?",
        arrayOf("$monthKey%")
    ).use { it.moveToFirst(); it.getLong(0) }

    fun getIncomeByMonth(monthKey: String): Int {
        return try {
            val cursor = dbHelper.readableDatabase.rawQuery(
                "SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = 'income' AND date LIKE ?",
                arrayOf("$monthKey%")
            )
            cursor.use { it.moveToFirst(); it.getInt(0) }
        } catch (_: Exception) { 0 }
    }

    fun getLatestTransactionMonth(): String {
        val cursor = dbHelper.readableDatabase.rawQuery(
            "SELECT MAX(date) FROM transactions", null
        )
        return cursor.use {
            if (it.moveToFirst()) {
                val date = it.getString(0)
                if (!date.isNullOrBlank() && date.length >= 7) date.substring(0, 7)
                else getCurrentMonthKey()
            } else getCurrentMonthKey()
        }
    }

    fun getCurrentMonthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Calendar.getInstance().time)
}
