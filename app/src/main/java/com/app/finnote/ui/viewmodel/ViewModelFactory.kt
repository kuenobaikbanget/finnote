package com.app.finnote.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.app.finnote.data.DataStore
import com.app.finnote.data.repository.FinNoteRepository

/** Satu factory untuk semua ViewModel yang butuh FinNoteRepository. */
class ViewModelFactory(
    private val repo: FinNoteRepository,
    private val dataStore: DataStore
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java)        -> HomeViewModel(repo, dataStore) as T
        modelClass.isAssignableFrom(TransactionViewModel::class.java) -> TransactionViewModel(repo, dataStore) as T
        modelClass.isAssignableFrom(BudgetSpinViewModel::class.java)   -> BudgetSpinViewModel(repo) as T
        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}