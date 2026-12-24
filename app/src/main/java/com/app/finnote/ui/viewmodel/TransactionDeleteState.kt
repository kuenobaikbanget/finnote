package com.app.finnote.ui.viewmodel

sealed interface TransactionDeleteState {
    data object Idle : TransactionDeleteState
    data object Deleting : TransactionDeleteState
    data object Deleted : TransactionDeleteState
    data object Failed : TransactionDeleteState
}
