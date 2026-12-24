package com.app.finnote.ui.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.finnote.data.DataStore
import com.app.finnote.data.repository.FinNoteRepository
import com.app.finnote.model.Transaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TransactionViewModel(
    private val repo: FinNoteRepository,
    private val dataStore: DataStore
) : ViewModel() {

    val transactions: LiveData<List<Transaction>> = repo.transactions

    fun loadAll() {
        viewModelScope.launch(Dispatchers.IO) { repo.loadTransactions() }
    }

    fun loadSummary(monthKey: String) {
        viewModelScope.launch(Dispatchers.IO) { repo.loadSummary(monthKey) }
    }

    /** Always read the authoritative persisted row, never a possibly stale list snapshot. */
    suspend fun getTransactionById(localId: Int): Transaction? = withContext(Dispatchers.IO) {
        dataStore.getTransactionById(localId)
    }

    private val _saveState = MutableLiveData<TransactionSaveState>(TransactionSaveState.Idle)
    val saveState: LiveData<TransactionSaveState> = _saveState
    private var saveFeedbackPending = false

    fun saveTransaction(
        transaction: Transaction,
        isEdit: Boolean
    ) {
        when (_saveState.value) {
            TransactionSaveState.Saving, is TransactionSaveState.Saved -> return
            else -> Unit
        }
        saveFeedbackPending = false
        _saveState.value = TransactionSaveState.Saving
        viewModelScope.launch {
            try {
                val localId = if (isEdit) repo.updateTransaction(transaction)
                              else repo.addTransaction(transaction)
                saveFeedbackPending = true
                _saveState.value = TransactionSaveState.Saved(localId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                saveFeedbackPending = true
                _saveState.value = TransactionSaveState.Failed
            }
        }
    }

    fun consumeSaveFeedback(): TransactionSaveState? {
        if (!saveFeedbackPending) return null
        saveFeedbackPending = false
        return _saveState.value
    }

    fun consumeSaveResult() {
        saveFeedbackPending = false
        when (_saveState.value) {
            is TransactionSaveState.Saved, TransactionSaveState.Failed ->
                _saveState.value = TransactionSaveState.Idle
            else -> Unit
        }
    }

    private val _deleteState = MutableLiveData<TransactionDeleteState>(TransactionDeleteState.Idle)
    val deleteState: LiveData<TransactionDeleteState> = _deleteState
    private var deleteFeedbackPending = false

    fun deleteTransaction(localId: Int) {
        if (_deleteState.value == TransactionDeleteState.Deleting ||
            _deleteState.value == TransactionDeleteState.Deleted) return
        deleteFeedbackPending = false
        _deleteState.value = TransactionDeleteState.Deleting
        viewModelScope.launch {
            try {
                repo.deleteTransaction(localId)
                deleteFeedbackPending = true
                _deleteState.value = TransactionDeleteState.Deleted
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                deleteFeedbackPending = true
                _deleteState.value = TransactionDeleteState.Failed
            }
        }
    }

    fun consumeDeleteFeedback(): TransactionDeleteState? {
        if (!deleteFeedbackPending) return null
        deleteFeedbackPending = false
        return _deleteState.value
    }

    // ── Profile data (user prefs) — accessed via DataStore, exposed from VM ──

    fun getUserName(): String = dataStore.getUserName()
    fun setUserName(name: String) = dataStore.setUserName(name)
    fun getAvatarUri(): String? = dataStore.getAvatarUri()
    fun setAvatarUri(uri: String) = dataStore.setAvatarUri(uri)
    fun getJoinedDate(): String = dataStore.getJoinedDate()
    fun getThemeMode(): String = dataStore.getThemeMode()
    fun setThemeMode(mode: String) = dataStore.setThemeMode(mode)
    fun getCurrentMonthKey(): String = dataStore.getCurrentMonthKey()
}
