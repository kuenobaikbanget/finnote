package com.app.finnote.ui.haptic

import android.os.SystemClock
import android.view.View
import androidx.annotation.MainThread
import androidx.core.view.ViewCompat
import java.util.WeakHashMap

object AppHaptics {
    private val gates = WeakHashMap<View, HapticGate>()

    @MainThread
    fun perform(view: View, event: HapticEvent) {
        if (!view.isAttachedToWindow || !view.isShown || !view.isEnabled ||
            !view.isHapticFeedbackEnabled || !view.hasWindowFocus()) return

        val gate = gates.getOrPut(view.rootView) { HapticGate() }
        if (gate.accept(event, SystemClock.uptimeMillis())) {
            ViewCompat.performHapticFeedback(view, event.feedbackConstant)
        }
    }
}

fun View.setOnHapticClickListener(
    event: HapticEvent = HapticEvent.Tap,
    onClick: (View) -> Unit
) {
    setOnClickListener { view ->
        if (!view.isEnabled) return@setOnClickListener
        AppHaptics.perform(view, event)
        onClick(view)
    }
}
