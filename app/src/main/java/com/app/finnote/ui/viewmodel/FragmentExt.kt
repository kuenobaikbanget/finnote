package com.app.finnote.ui.viewmodel

import androidx.fragment.app.Fragment
import com.app.finnote.FinNoteApp

/** Shortcut: dapatkan factory dari Application tanpa cast berulang di setiap Fragment. */
val Fragment.vmFactory: ViewModelFactory
    get() = (requireActivity().application as FinNoteApp).viewModelFactory
