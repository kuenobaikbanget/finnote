package com.app.finnote.ui

import android.view.View
import androidx.fragment.app.Fragment
import com.app.finnote.R
import com.app.finnote.ui.haptic.setOnHapticClickListener

internal fun Fragment.bindRecurringShortcut(button: View, month: () -> String) {
    button.isEnabled = true
    button.setOnHapticClickListener {
        val manager = parentFragmentManager
        if (manager.isStateSaved || !isResumed) return@setOnHapticClickListener
        button.isEnabled = false
        manager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.fragmentContainer, RecurringExpensesFragment.newInstance(month()))
            .addToBackStack(null)
            .commit()
    }
}
