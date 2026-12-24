package com.app.finnote.ui.viewmodel

/** Saving is local persistence only; remote synchronization runs independently. */
sealed interface TransactionSaveState {
    data object Idle : TransactionSaveState
    data object Saving : TransactionSaveState
    data class Saved(val localId: Int) : TransactionSaveState
    data object Failed : TransactionSaveState
}
