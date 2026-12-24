package com.app.finnote.ui.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.finnote.data.DataStore
import com.app.finnote.data.repository.FinNoteRepository
import com.app.finnote.model.MonthlySummary
import com.app.finnote.model.RecurringItem
import com.app.finnote.model.Transaction
import kotlinx.coroutines.launch

class HomeViewModel(
    private val repo: FinNoteRepository,
    private val dataStore: DataStore
) : ViewModel() {

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    val transactions: LiveData<List<Transaction>> = repo.transactions
    val summary: LiveData<MonthlySummary> = repo.summary

    internal suspend fun recurringItems(month: String): List<RecurringItem> = repo.recurringItems(month)

    fun loadHomeData(monthKey: String) {
        viewModelScope.launch {
            _isLoading.value = true
            repo.loadTransactions()
            repo.loadSummary(monthKey)
            _isLoading.value = false
        }
    }

    // ── Profile data (user prefs) — accessed via DataStore, exposed from VM ──

    fun getUserName(): String = dataStore.getUserName()
    fun getAvatarUri(): String? = dataStore.getAvatarUri()
    fun getCurrentMonthKey(): String = dataStore.getCurrentMonthKey()
}
