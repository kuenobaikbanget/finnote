package com.app.finnote.ui.viewmodel

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.finnote.data.repository.FinNoteRepository
import com.app.finnote.model.BudgetEdit
import com.app.finnote.model.BudgetSave
import com.app.finnote.model.BudgetSnapshot
import com.app.finnote.model.BudgetSpin
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class BudgetSpinViewModel(private val repository: FinNoteRepository) : ViewModel() {
    sealed interface State {
        data object Loading : State
        data object Unavailable : State
        data class Ready(val base: BudgetSnapshot) : State
        data class Spinning(val edit: BudgetEdit) : State
        data class Result(val edit: BudgetEdit, val review: Review = Review.Closed) : State
        data class Changed(val previous: Result, val latest: BudgetSnapshot) : State
        data class Applied(val snapshot: BudgetSnapshot) : State
    }

    enum class Review { Closed, Confirm, Saving, Failed }

    private val _state = MutableStateFlow<State>(State.Loading)
    val state = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.value = State.Loading
        viewModelScope.launch {
            _state.value = try {
                State.Ready(repository.readBudgetSnapshot())
            } catch (_: SQLException) {
                State.Unavailable
            }
        }
    }

    fun spin() {
        val base = when (val state = _state.value) {
            is State.Ready -> state.base
            is State.Result -> if (state.review == Review.Closed) state.edit.base else return
            else -> return
        }
        _state.value = State.Spinning(BudgetEdit(base, BudgetSpin.draw(), UUID.randomUUID().toString()))
    }

    fun finishSpin(spin: State.Spinning) {
        if (_state.value == spin) _state.value = State.Result(spin.edit)
    }

    fun review() {
        val result = _state.value as? State.Result ?: return
        if (result.review == Review.Closed) _state.value = result.copy(review = Review.Confirm)
    }

    fun dismissReview() {
        val result = _state.value as? State.Result ?: return
        if (result.review == Review.Confirm || result.review == Review.Failed) {
            _state.value = result.copy(review = Review.Closed)
        }
    }

    fun applyResult() {
        val result = _state.value as? State.Result ?: return
        if (result.review != Review.Confirm && result.review != Review.Failed) return
        _state.value = result.copy(review = Review.Saving)
        viewModelScope.launch {
            _state.value = try {
                when (val saved = repository.applyBudgetEdit(result.edit)) {
                    is BudgetSave.Saved -> State.Applied(saved.snapshot)
                    is BudgetSave.Changed -> State.Changed(result, saved.snapshot)
                }
            } catch (_: SQLException) {
                result.copy(review = Review.Failed)
            }
        }
    }
}
