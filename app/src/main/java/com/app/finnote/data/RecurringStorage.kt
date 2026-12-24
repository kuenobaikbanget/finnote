package com.app.finnote.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.app.finnote.model.RecurringExpense
import com.app.finnote.model.RecurringItem
import com.app.finnote.model.RecurringMonth
import com.app.finnote.model.Transaction

/** Local schedules never enter the ledger until record() commits a transaction and its receipt. */
internal object RecurringStorage {
    fun createTables(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS recurring_templates (
            id INTEGER PRIMARY KEY, start_month TEXT NOT NULL, stop_month TEXT
        )""")
        // A receipt stores the exact fields posted. Its identity deliberately survives a normal
        // transaction edit, deletion, or remote refresh; none should silently allow a second POST.
        db.execSQL("""CREATE TABLE IF NOT EXISTS recurring_entries (
            template_id INTEGER NOT NULL REFERENCES recurring_templates(id),
            kind TEXT NOT NULL CHECK (kind IN ('version', 'override', 'receipt')),
            month TEXT NOT NULL,
            name TEXT NOT NULL, category TEXT NOT NULL,
            amount INTEGER NOT NULL CHECK (amount > 0), day INTEGER NOT NULL CHECK (day BETWEEN 1 AND 31),
            transaction_id INTEGER,
            CHECK ((kind = 'receipt') = (transaction_id IS NOT NULL)),
            PRIMARY KEY (template_id, kind, month)
        )""")
    }

    // Three indexed lookups: an immutable receipt wins, then an exact month override, then the
    // most recent effective version. A stopped template still shows receipts, never unpaid items.
    private const val RESOLVE = """SELECT t.id, e.name, e.category, e.amount, e.day, e.transaction_id,
            (t.stop_month IS NULL OR t.stop_month>?1) AS active
        FROM recurring_templates t JOIN recurring_entries e ON e.rowid = COALESCE(
            (SELECT rowid FROM recurring_entries WHERE template_id=t.id AND kind='receipt' AND month=?1),
            (SELECT rowid FROM recurring_entries WHERE template_id=t.id AND kind='override' AND month=?1),
            (SELECT rowid FROM recurring_entries WHERE template_id=t.id AND kind='version' AND month<=?1
                ORDER BY month DESC LIMIT 1))
        WHERE t.start_month<=?1 AND (t.stop_month IS NULL OR t.stop_month>?1 OR e.kind='receipt')"""

    fun items(db: SQLiteDatabase, month: String): List<RecurringItem> {
        require(RecurringMonth.isValid(month))
        return db.rawQuery("$RESOLVE ORDER BY e.day, t.id", arrayOf(month)).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.item()) }
        }
    }

    private fun Cursor.expense() = RecurringExpense(getString(1), getString(2), getInt(3), getInt(4))

    private fun Cursor.item() = RecurringItem(
        id = getLong(0), expense = expense(),
        recorded = !isNull(5), active = getInt(6) != 0
    )

    /** Called within the same write transaction for validation and both tables. */
    fun save(db: SQLiteDatabase, month: String, id: Long?, expense: RecurringExpense, onlyThisMonth: Boolean) {
        require(RecurringMonth.isValid(month))
        require(id != null || !onlyThisMonth) { "Pengeluaran rutin baru harus berulang setiap bulan." }
        require(expense.name.isNotBlank() && expense.category.isNotBlank())
        require(expense.amount > 0 && expense.day in 1..31)
        val templateId = if (id == null) {
            db.insertOrThrow("recurring_templates", null, ContentValues().apply { put("start_month", month) })
        } else {
            val args = arrayOf(month, id.toString())
            db.rawQuery("$RESOLVE AND t.id=?2 AND (t.stop_month IS NULL OR t.stop_month>?1)", args).use {
                check(it.moveToFirst()) { "Pengeluaran rutin tidak aktif di bulan ini." }
                check(!onlyThisMonth || it.isNull(5)) { "Pengeluaran bulan ini sudah dicatat." }
            }
            if (!onlyThisMonth) {
                db.delete("recurring_entries", "kind='override' AND month=? AND template_id=?", args)
            }
            id
        }
        val values = entry(templateId, month, if (onlyThisMonth) "override" else "version", expense)
        db.replaceOrThrow("recurring_entries", null, values)
    }

    fun stop(db: SQLiteDatabase, month: String, id: Long) {
        require(RecurringMonth.isValid(month))
        val changed = db.update("recurring_templates", ContentValues().apply { put("stop_month", month) },
            "id=? AND start_month<=? AND (stop_month IS NULL OR stop_month>=?)", arrayOf(id.toString(), month, month))
        check(changed == 1) { "Pengeluaran rutin tidak aktif di bulan ini." }
    }

    /** The caller owns one SQLite write transaction around this entire batch. */
    inline fun record(db: SQLiteDatabase, month: String, ids: Set<Long>, insert: (Transaction) -> Long): List<Int> {
        require(RecurringMonth.isValid(month))
        if (ids.isEmpty()) return emptyList()
        val result = ArrayList<Int>(ids.size)
        for (id in ids) {
            val expense = db.rawQuery("$RESOLVE AND t.id=?2 AND e.transaction_id IS NULL", arrayOf(month, id.toString())).use {
                if (it.moveToFirst()) it.expense() else null
            } ?: continue
            val localId = insert(Transaction(title = expense.name, category = expense.category, amount = expense.amount,
                date = RecurringMonth.date(month, expense.day), type = "expense"))
            val receipt = entry(id, month, "receipt", expense).apply { put("transaction_id", localId) }
            db.insertOrThrow("recurring_entries", null, receipt)
            result.add(localId.toInt())
        }
        return result
    }

    private fun entry(id: Long, month: String, kind: String, expense: RecurringExpense) = ContentValues().apply {
        put("template_id", id)
        put("month", month)
        put("kind", kind)
        put("name", expense.name.trim())
        put("category", expense.category.trim())
        put("amount", expense.amount)
        put("day", expense.day)
    }
}
