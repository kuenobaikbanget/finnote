package com.app.finnote.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FinNoteDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_TABLE_TRANSACTIONS)
        db.execSQL(CREATE_TABLE_MONTHLY_BUDGETS)
        db.execSQL(CREATE_TABLE_PREFERENCES)
        RecurringStorage.createTables(db)
        seedData(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Migrasi inkremental — data user tidak hilang
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE monthly_budgets ADD COLUMN last_operation TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 7) RecurringStorage.createTables(db)
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Mencegah crash jika database di device lebih baru dari kode (misal saat pindah branch).
        // Default super.onDowngrade() melempar SQLiteException.
    }

    private fun seedData(db: SQLiteDatabase) {
        val today = SimpleDateFormat("dd MMMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())

        listOf(
            "notification_count" to "0",
            "user_name" to "",
            "avatar_uri" to "",
            "joined_date" to today
        ).forEach { (key, value) ->
            db.insertWithOnConflict(
                "preferences", null,
                ContentValues().apply { put("key", key); put("value", value) },
                SQLiteDatabase.CONFLICT_IGNORE
            )
        }
    }

    companion object {
        private const val DATABASE_NAME = "finnote.db"
        private const val DATABASE_VERSION = 7

        private const val CREATE_TABLE_TRANSACTIONS = """
            CREATE TABLE transactions (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                title       TEXT NOT NULL,
                amount      INTEGER NOT NULL,
                date        TEXT NOT NULL,
                type        TEXT NOT NULL,
                category    TEXT DEFAULT '',
                description TEXT DEFAULT ''
            )
        """

        private const val CREATE_TABLE_MONTHLY_BUDGETS = """
            CREATE TABLE monthly_budgets (
                month_key      TEXT PRIMARY KEY,
                limit_amount   INTEGER NOT NULL,
                last_operation TEXT NOT NULL DEFAULT ''
            )
        """

        private const val CREATE_TABLE_PREFERENCES = """
            CREATE TABLE preferences (
                key   TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
        """
    }
}
