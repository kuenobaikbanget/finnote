package com.app.finnote.ui.viewmodel

import android.app.Application
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.app.finnote.FinNoteApp
import com.app.finnote.R
import com.app.finnote.model.RecurringExpense
import com.app.finnote.model.RecurringItem
import com.app.finnote.model.RecurringMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class RecurringExpensesViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    enum class Operation { Load, Save, Stop, Post }

    data class State(
        val month: String,
        val items: List<RecurringItem> = emptyList(),
        val chosen: Int = 0,
        val total: Long = 0,
        val busy: Operation? = null,
        val error: Operation? = null,
        val notice: Int = 0,
        val posted: Int = 0,
        val finishedEditor: String? = null
    )

    private val repo = (app as FinNoteApp).repository
    private val selectedIds = saved.get<Bundle>(CHOICES)?.getLongArray(SELECTED_IDS)?.toMutableSet() ?: mutableSetOf()
    private var retryStopId: Long? = null
    private val data = MutableLiveData(State(checkNotNull(saved[MONTH])))
    val state: LiveData<State> = data
    private var current: State
        get() = checkNotNull(data.value)
        set(value) { data.value = value }

    init {
        saved.setSavedStateProvider(CHOICES) { Bundle().apply { putLongArray(SELECTED_IDS, selectedIds.toLongArray()) } }
        refresh()
    }

    fun changeMonth(delta: Int) {
        if (current.busy != null) return
        val month = RecurringMonth.shift(current.month, delta)
        if (!RecurringMonth.isValid(month)) return
        saved[MONTH] = month
        selectedIds.clear()
        retryStopId = null
        current = State(month)
        refresh()
    }

    fun selected(item: RecurringItem): Boolean = !item.recorded && item.id in selectedIds

    fun select(item: RecurringItem, checked: Boolean) {
        if (item.recorded || current.busy != null || current.error == Operation.Load) return
        val changed = if (checked) selectedIds.add(item.id) else selectedIds.remove(item.id)
        if (!changed) return
        val delta = if (checked) 1 else -1
        current = current.copy(chosen = current.chosen + delta, total = current.total + delta * item.expense.amount.toLong(),
            error = null, notice = 0)
    }

    fun selectAll(checked: Boolean) {
        if (current.busy != null || current.error == Operation.Load) return
        selectedIds.clear()
        var total = 0L
        if (checked) {
            for (item in current.items) if (!item.recorded) {
                selectedIds.add(item.id)
                total += item.expense.amount
            }
        }
        current = current.copy(chosen = selectedIds.size, total = total, error = null, notice = 0)
    }

    fun post() {
        if (current.busy != null || current.chosen == 0 || current.error == Operation.Load) return
        val ids = current.items.mapNotNullTo(mutableSetOf()) { if (selected(it)) it.id else null }
        mutate(Operation.Post) { month ->
            val count = repo.recordRecurring(month, ids)
            current.copy(posted = count, notice = if (count == 0) R.string.rutin_no_new else R.string.rutin_posted)
        }
    }

    fun save(token: String, id: Long?, expense: RecurringExpense, onlyThisMonth: Boolean) {
        mutate(Operation.Save) { month ->
            repo.saveRecurring(month, id, expense, onlyThisMonth)
            current.copy(finishedEditor = token, notice = R.string.rutin_saved)
        }
    }

    fun stop(id: Long) {
        if (current.busy != null) return
        retryStopId = id
        mutate(Operation.Stop) { month ->
            repo.stopRecurring(month, id)
            current.copy(notice = R.string.rutin_stopped)
        }
    }

    fun retry() {
        when (current.error) {
            Operation.Load -> refresh()
            Operation.Post -> post()
            Operation.Stop -> retryStopId?.let(::stop)
            // A save is retried from the editor using its current fields.
            else -> Unit
        }
    }

    fun clearSaveError() {
        if (current.error == Operation.Save) current = current.copy(error = null)
    }

    private fun mutate(kind: Operation, action: suspend (String) -> State) {
        if (current.busy != null || current.error == Operation.Load) return
        val month = current.month
        current = current.copy(busy = kind, error = null, notice = 0)
        viewModelScope.launch {
            val success = try {
                action(month)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                current = current.copy(busy = null, error = kind)
                return@launch
            }
            // Once a mutation has committed, a failed reread must only retry the read.
            current = success.copy(busy = Operation.Load)
            readMonth(month)
        }
    }

    private fun refresh() {
        if (current.busy != null) return
        current = current.copy(busy = Operation.Load, error = null)
        viewModelScope.launch { readMonth(current.month) }
    }

    private suspend fun readMonth(month: String) {
        try {
            val items = repo.recurringItems(month)
            var count = 0
            var total = 0L
            for (item in items) if (selected(item)) {
                count++
                total += item.expense.amount
            }
            current = current.copy(items = items, chosen = count, total = total, busy = null, error = null)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            current = current.copy(items = emptyList(), chosen = 0, total = 0, busy = null, error = Operation.Load)
        }
    }

    companion object {
        const val MONTH = "recurring.month"
        private const val CHOICES = "recurring.choices"
        private const val SELECTED_IDS = "checked"
    }
}