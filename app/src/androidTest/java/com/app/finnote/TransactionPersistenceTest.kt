package com.app.finnote

import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.app.finnote.data.DataStore
import com.app.finnote.data.FinNoteDatabaseHelper
import com.app.finnote.data.repository.FinNoteRepository
import com.app.finnote.model.BudgetEdit
import com.app.finnote.model.BudgetSave
import com.app.finnote.model.RecurringExpense
import com.app.finnote.model.Transaction
import com.app.finnote.ui.viewmodel.TransactionDeleteState
import com.app.finnote.ui.viewmodel.TransactionSaveState
import com.app.finnote.ui.viewmodel.TransactionViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TransactionPersistenceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var context: IsolatedDatabaseContext
    private lateinit var repository: FinNoteRepository

    @Before fun setUp() {
        context = IsolatedDatabaseContext(instrumentation.targetContext)
        DataStore.init(context)
        DataStore.getAll() // Open the isolated schema before tests install failure triggers.
        repository = FinNoteRepository(DataStore)
    }

    @After fun tearDown() {
        DataStore.init(instrumentation.targetContext)
        context.deleteDatabase("finnote.db")
        context.directory.deleteRecursively()
    }

    @Test fun recurringVersionsOverridesAndStopPreservePostedMonths() = scenario {
        val rent = RecurringExpense("Kos", "Rumah", 900000, 31)
        repository.saveRecurring("2027-12", null, rent, false)
        val id = repository.recurringItems("2027-12").single().id
        assertTrue(repository.recurringItems("2027-11").isEmpty())
        val january = rent.copy(amount = 950000)
        val february = rent.copy(name = "Sewa kos", category = "Tempat tinggal", amount = 980000)
        repository.saveRecurring("2028-01", id, january, true)
        assertEquals(rent, repository.recurringItems("2028-02").single().expense)
        assertTrue(DataStore.getAll().isEmpty())
        assertEquals(0L, DataStore.getExpenseByMonth("2028-01"))

        assertEquals(1, repository.recordRecurring("2028-01", setOf(id)))
        repository.saveRecurring("2028-02", id, rent.copy(amount = 930000), true)
        repository.saveRecurring("2028-02", id, february, false)
        assertEquals(rent, repository.recurringItems("2027-12").single().expense)
        assertEquals(january, repository.recurringItems("2028-01").single().expense)
        assertEquals(february, repository.recurringItems("2028-02").single().expense)
        assertEquals(february, repository.recurringItems("2028-03").single().expense)
        assertFalse(repository.recurringItems("2028-02").single().recorded)
        assertEquals(1, repository.recordRecurring("2028-02", setOf(id)))
        val posted = DataStore.getAll()
        assertEquals(listOf("2028-01-31", "2028-02-29"), posted.map { it.date })
        assertEquals(listOf(950000, 980000), posted.map { it.amount })
        assertEquals("Sewa kos", posted.last().title)
        assertEquals("Tempat tinggal", posted.last().category)
        assertTrue(posted.all { it.type == "expense" })
        repository.saveRecurring("2028-02", id, rent, false)
        assertEquals(february, repository.recurringItems("2028-02").single().expense)
        assertEquals(rent, repository.recurringItems("2028-03").single().expense)

        // A retroactive stop hides unposted months only; both receipts and ledger rows survive.
        repository.stopRecurring("2028-01", id)
        assertTrue(repository.recurringItems("2028-01").single().recorded)
        assertTrue(repository.recurringItems("2028-02").single().recorded)
        assertTrue(repository.recurringItems("2028-03").isEmpty())
        assertEquals(0, repository.recordRecurring("2028-03", setOf(id)))
        assertEquals(posted, DataStore.getAll())
    }

    @Test fun recurringSubsetAndConcurrentRepeatPostUseDurableMonthlyIdentity() = scenario {
        val month = "2028-03"
        val internet = RecurringExpense("Internet", "Tagihan", 150000, 5)
        val gym = RecurringExpense("Gym", "Olahraga", 200000, 8)
        repository.saveRecurring(month, null, internet, false)
        repository.saveRecurring(month, null, gym, false)
        val (first, second) = repository.recurringItems(month)
        val taps = List(2) { async { repository.recordRecurring(month, setOf(first.id)) } }
        assertEquals(listOf(0, 1), taps.awaitAll().sorted())
        val original = DataStore.getAll().single()
        assertEquals(first.expense.name, original.title)
        assertEquals(150000L, DataStore.getExpenseByMonth(month))
        assertEquals(listOf(true, false), repository.recurringItems(month).map { it.recorded })

        repository.updateTransaction(original.copy(title = "Manual", amount = 123, date = "2028-04-01"))
        assertEquals(internet, repository.recurringItems(month).first().expense)
        assertEquals(1, repository.recordRecurring(month, setOf(first.id, second.id)))
        assertEquals(2, DataStore.getAll().size)
        assertEquals("Manual", row(original.id).title)
        assertEquals(200000L, DataStore.getExpenseByMonth(month))
        assertTrue(repository.recurringItems("2028-04").none { it.recorded })
        DataStore.init(context)
        assertEquals(0, repository.recordRecurring(month, setOf(first.id, second.id)))
        assertTrue(repository.recurringItems(month).all { it.recorded })
    }

    @Test fun recurringBatchFailureRollsBackLedgerAndReceipts() = scenario {
        val month = "2028-04"
        repository.saveRecurring(month, null, RecurringExpense("Kos", "Rumah", 100, 1), false)
        repository.saveRecurring(month, null, RecurringExpense("Listrik", "Tagihan", 200, 2), false)
        val ids = repository.recurringItems(month).map { it.id }.toSet()
        context.openDatabase().use {
            it.execSQL("""CREATE TRIGGER reject_receipt BEFORE INSERT ON recurring_entries
                WHEN NEW.kind='receipt' AND NEW.name='Listrik'
                BEGIN SELECT RAISE(ABORT, 'No space'); END""")
        }
        try {
            repository.recordRecurring(month, ids)
            fail("Partial recurring batch must not report success")
        } catch (_: android.database.SQLException) {
            assertTrue(DataStore.getAll().isEmpty())
            assertTrue(repository.recurringItems(month).none { it.recorded })
        }
        context.openDatabase().use { it.execSQL("DROP TRIGGER reject_receipt") }
        assertEquals(2, repository.recordRecurring(month, ids))
        assertEquals(0, repository.recordRecurring(month, ids))
        assertEquals(300L, DataStore.getExpenseByMonth(month))
    }

    @Test fun recurringValidationNeverPersistsAnInvalidTemplate() = scenario {
        val valid = RecurringExpense("Kos", "Rumah", 100, 1)
        for (invalid in listOf(valid.copy(name = " "), valid.copy(category = ""), valid.copy(amount = 0),
            valid.copy(day = 0), valid.copy(day = 32))) {
            try {
                repository.saveRecurring("2028-01", null, invalid, false)
                fail("Invalid expense accepted")
            } catch (_: IllegalArgumentException) {
                assertTrue(repository.recurringItems("2028-01").isEmpty())
            }
        }
        try {
            repository.saveRecurring("2028-13", null, valid, false)
            fail("Invalid month accepted")
        } catch (_: IllegalArgumentException) {
            assertTrue(DataStore.getAll().isEmpty())
        }
    }

    @Test fun recurringMigrationFromVersionSixPreservesExistingData() = scenario {
        val id = DataStore.addTransaction(transaction()).toInt()
        assertTrue(DataStore.setMonthlyLimitIfUnset("2026-10", 560000))
        DataStore.setUserName("Ayu")
        context.openDatabase().use {
            it.execSQL("DROP TABLE recurring_entries")
            it.execSQL("DROP TABLE recurring_templates")
            it.version = 6
        }
        FinNoteDatabaseHelper(context).use { helper -> assertEquals(7, helper.writableDatabase.version) }
        assertEquals("Lunch", row(id).title)
        assertEquals(560000, DataStore.getMonthlyLimit("2026-10"))
        assertEquals("Ayu", DataStore.getUserName())
        repository.saveRecurring("2026-10", null, RecurringExpense("Air", "Tagihan", 12000, 1), false)
        assertEquals(1, repository.recurringItems("2026-10").size)
        assertEquals(1, DataStore.getAll().size)
    }

    @Test fun spinCanSetAnUnsetBudgetBelowExistingSpending() = scenario {
        val month = DataStore.getCurrentMonthKey()
        DataStore.addTransaction(transaction().copy(date = "$month-01"))
        val base = repository.readBudgetSnapshot()
        assertEquals(0, base.limit)
        assertEquals(25000L, base.expense)

        val edit = BudgetEdit(base, 1, "first-spin")
        val saved = repository.applyBudgetEdit(edit) as BudgetSave.Saved
        assertTrue(saved.changed)
        assertEquals(1, DataStore.getMonthlyLimit(month))
        assertEquals(base.expense, saved.snapshot.expense)
        assertFalse((repository.applyBudgetEdit(edit) as BudgetSave.Saved).changed)
    }

    @Test fun failedBudgetApplyLeavesAnActiveBudgetIntactAndCanRetry() = scenario {
        val month = DataStore.getCurrentMonthKey()
        assertTrue(DataStore.setMonthlyLimitIfUnset(month, 750000))
        val edit = BudgetEdit(repository.readBudgetSnapshot(), 800000, "spin-1")
        context.openDatabase().use {
            it.execSQL("CREATE TRIGGER reject_budget BEFORE UPDATE ON monthly_budgets BEGIN SELECT RAISE(ABORT, 'Disk full'); END")
        }
        try {
            repository.applyBudgetEdit(edit)
            fail("Failed local write must not report success")
        } catch (_: android.database.SQLException) {
            assertEquals(750000, DataStore.getMonthlyLimit(month))
        }
        context.openDatabase().use { it.execSQL("DROP TRIGGER reject_budget") }
        assertTrue((repository.applyBudgetEdit(edit) as BudgetSave.Saved).changed)
        assertEquals(800000, DataStore.getMonthlyLimit(month))
    }

    @Test fun budgetApplyRejectsStalePeriodExpensesAndVersion() = scenario {
        val month = DataStore.getCurrentMonthKey()
        assertTrue(DataStore.setMonthlyLimitIfUnset(month, 4464814))
        val base = repository.readBudgetSnapshot()
        val edit = BudgetEdit(base, 4900000, "spin-1")
        val expired = edit.copy(base = base.copy(period = base.period.copy(key = "2000-01")))
        assertTrue(repository.applyBudgetEdit(expired) is BudgetSave.Changed)
        val expense = DataStore.addTransaction(transaction().copy(date = "$month-01")).toInt()
        val changed = repository.applyBudgetEdit(edit) as BudgetSave.Changed
        assertEquals(25000L, changed.snapshot.expense)
        assertEquals(base.limit, changed.snapshot.limit)
        assertTrue(DataStore.deleteTransaction(expense))
        assertEquals(0L, repository.readBudgetSnapshot().expense)

        val saved = DataStore.applyBudgetEdit(edit) as BudgetSave.Saved
        val restored = DataStore.applyBudgetEdit(BudgetEdit(saved.snapshot, base.limit, "spin-2"))
        assertTrue(restored is BudgetSave.Saved)
        assertTrue(repository.applyBudgetEdit(edit) is BudgetSave.Changed)
        assertEquals(base.limit, DataStore.getMonthlyLimit(month))
    }

    @Test fun failedInsertKeepsTheViewModelOutOfSuccess() = scenario {
        context.openDatabase().use {
            it.execSQL("CREATE TRIGGER reject_save BEFORE INSERT ON transactions BEGIN SELECT RAISE(FAIL, 'Storage unavailable'); END")
        }
        val terminal = CompletableDeferred<TransactionSaveState>()
        val viewModel = TransactionViewModel(repository, DataStore)
        val store = ViewModelStore()
        val observer = Observer<TransactionSaveState> {
            if (it is TransactionSaveState.Saved || it is TransactionSaveState.Failed) terminal.complete(it)
        }
        instrumentation.runOnMainSync {
            store.put("save", viewModel)
            viewModel.saveState.observeForever(observer)
            viewModel.saveTransaction(transaction(), isEdit = false)
        }
        try {
            assertEquals(TransactionSaveState.Failed, terminal.await())
            instrumentation.runOnMainSync {
                assertEquals(TransactionSaveState.Failed, viewModel.consumeSaveFeedback())
                assertNull(viewModel.consumeSaveFeedback())
            }
            assertTrue(DataStore.getAll().isEmpty())
        } finally {
            instrumentation.runOnMainSync {
                viewModel.saveState.removeObserver(observer)
                store.clear()
            }
        }
    }

    @Test fun missingUpdateCannotReportSuccess() = scenario {
        val failed = try {
            repository.updateTransaction(transaction().copy(id = Int.MAX_VALUE))
            false
        } catch (_: IllegalStateException) {
            true
        }
        assertTrue(failed)
        assertTrue(DataStore.getAll().isEmpty())
    }

    @Test fun repeatedSaveWhileSavingAndAfterSuccessCreatesOnlyOneRow() = scenario {
        val terminal = CompletableDeferred<TransactionSaveState>()
        val viewModel = TransactionViewModel(repository, DataStore)
        val store = ViewModelStore()
        val observer = Observer<TransactionSaveState> {
            if (it is TransactionSaveState.Saved) terminal.complete(it)
        }
        instrumentation.runOnMainSync {
            store.put("save", viewModel)
            viewModel.saveState.observeForever(observer)
            viewModel.saveTransaction(transaction(), isEdit = false)
            viewModel.saveTransaction(transaction(), isEdit = false)
        }
        try {
            val saved = terminal.await() as TransactionSaveState.Saved
            instrumentation.runOnMainSync {
                assertEquals(saved, viewModel.consumeSaveFeedback())
                assertNull(viewModel.consumeSaveFeedback())
                viewModel.saveTransaction(transaction(), isEdit = false)
                assertNull(viewModel.consumeSaveFeedback())
            }
            assertEquals(1, DataStore.getAll().size)
            assertEquals(saved.localId, DataStore.getAll().single().id)
        } finally {
            instrumentation.runOnMainSync {
                viewModel.saveState.removeObserver(observer)
                store.clear()
            }
        }
    }

    @Test fun repeatedDeleteRemovesRowAndEmitsFeedbackOnce() = scenario {
        val id = DataStore.addTransaction(transaction()).toInt()
        val terminal = CompletableDeferred<TransactionDeleteState>()
        val viewModel = TransactionViewModel(repository, DataStore)
        val store = ViewModelStore()
        val observer = Observer<TransactionDeleteState> {
            if (it == TransactionDeleteState.Deleted || it == TransactionDeleteState.Failed) terminal.complete(it)
        }
        instrumentation.runOnMainSync {
            store.put("delete", viewModel)
            viewModel.deleteState.observeForever(observer)
            viewModel.deleteTransaction(id)
            viewModel.deleteTransaction(id)
        }
        try {
            assertEquals(TransactionDeleteState.Deleted, terminal.await())
            assertNull(DataStore.getTransactionById(id))
            instrumentation.runOnMainSync {
                assertEquals(TransactionDeleteState.Deleted, viewModel.consumeDeleteFeedback())
                assertNull(viewModel.consumeDeleteFeedback())
                viewModel.deleteTransaction(id)
                assertNull(viewModel.consumeDeleteFeedback())
            }
        } finally {
            instrumentation.runOnMainSync {
                viewModel.deleteState.removeObserver(observer)
                store.clear()
            }
        }
    }

    @Test fun failedDeleteKeepsTheRowAndCanRetryWithoutFalseSuccess() = scenario {
        val id = DataStore.addTransaction(transaction()).toInt()
        context.openDatabase().use {
            it.execSQL("CREATE TRIGGER reject_delete BEFORE DELETE ON transactions BEGIN SELECT RAISE(FAIL, 'Storage unavailable'); END")
        }
        val terminal = Channel<TransactionDeleteState>(Channel.UNLIMITED)
        val viewModel = TransactionViewModel(repository, DataStore)
        val store = ViewModelStore()
        val observer = Observer<TransactionDeleteState> {
            if (it == TransactionDeleteState.Deleted || it == TransactionDeleteState.Failed) terminal.trySend(it)
        }
        instrumentation.runOnMainSync {
            store.put("delete", viewModel)
            viewModel.deleteState.observeForever(observer)
            viewModel.deleteTransaction(id)
        }
        try {
            assertEquals(TransactionDeleteState.Failed, terminal.receive())
            assertEquals(1, DataStore.getAll().size)
            instrumentation.runOnMainSync {
                assertEquals(TransactionDeleteState.Failed, viewModel.consumeDeleteFeedback())
                assertNull(viewModel.consumeDeleteFeedback())
            }
            context.openDatabase().use { it.execSQL("DROP TRIGGER reject_delete") }
            instrumentation.runOnMainSync { viewModel.deleteTransaction(id) }
            assertEquals(TransactionDeleteState.Deleted, terminal.receive())
            assertTrue(DataStore.getAll().isEmpty())
            instrumentation.runOnMainSync {
                assertEquals(TransactionDeleteState.Deleted, viewModel.consumeDeleteFeedback())
                assertNull(viewModel.consumeDeleteFeedback())
            }
        } finally {
            instrumentation.runOnMainSync {
                viewModel.deleteState.removeObserver(observer)
                store.clear()
            }
        }
    }

    private fun scenario(block: suspend CoroutineScope.() -> Unit) = runBlocking {
        withTimeout(10_000) { block() }
    }

    private fun row(id: Int) = requireNotNull(DataStore.getTransactionById(id))
    private fun transaction() = Transaction(title = "Lunch", amount = 25000, date = "2026-10-25", type = "expense", category = "Makan & Minum")

    private class IsolatedDatabaseContext(base: Context) : ContextWrapper(base) {
        val directory = File(base.cacheDir, "transaction-test-${UUID.randomUUID()}").apply { mkdirs() }
        override fun getApplicationContext(): Context = this
        override fun getDatabasePath(name: String) = File(directory, name)
        override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?): SQLiteDatabase =
            SQLiteDatabase.openDatabase(getDatabasePath(name).path, factory, SQLiteDatabase.CREATE_IF_NECESSARY)
        override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?, errorHandler: DatabaseErrorHandler?): SQLiteDatabase =
            SQLiteDatabase.openDatabase(getDatabasePath(name).path, factory, SQLiteDatabase.CREATE_IF_NECESSARY, errorHandler)
        override fun deleteDatabase(name: String) = SQLiteDatabase.deleteDatabase(getDatabasePath(name))
        fun openDatabase() = openOrCreateDatabase("finnote.db", 0, null)
    }
}
