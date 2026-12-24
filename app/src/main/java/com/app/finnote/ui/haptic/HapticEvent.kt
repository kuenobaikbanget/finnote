package com.app.finnote.ui.haptic

import androidx.core.view.HapticFeedbackConstantsCompat

enum class HapticEvent(internal val feedbackConstant: Int, internal val priority: Int) {
    Tap(HapticFeedbackConstantsCompat.CLOCK_TICK, 0),
    AmountEntry(HapticFeedbackConstantsCompat.CONTEXT_CLICK, 1),
    PrimaryAction(HapticFeedbackConstantsCompat.CONTEXT_CLICK, 1),
    ReelTick(HapticFeedbackConstantsCompat.CLOCK_TICK, 0),
    ReelLock(HapticFeedbackConstantsCompat.LONG_PRESS, 2),
    ReelResult(HapticFeedbackConstantsCompat.LONG_PRESS, 3),
    DestructiveAction(HapticFeedbackConstantsCompat.LONG_PRESS, 2),
    Success(HapticFeedbackConstantsCompat.CONFIRM, 3),
    Error(HapticFeedbackConstantsCompat.REJECT, 4)
}

internal class HapticGate {
    private var lastEvent: HapticEvent? = null
    private var lastPlayedAt = 0L

    fun accept(event: HapticEvent, now: Long): Boolean {
        val elapsed = now - lastPlayedAt
        val previous = lastEvent
        if (previous != null && elapsed in 0 until MIN_INTERVAL_MS) {
            // Hasil instan tidak menumpuk pulsa submit; error tetap mendapat prioritas.
            if (event == HapticEvent.Success &&
                (previous == HapticEvent.PrimaryAction || previous == HapticEvent.DestructiveAction)) return false
            if (event.priority <= previous.priority) return false
        }
        lastEvent = event
        lastPlayedAt = now
        return true
    }

    private companion object {
        const val MIN_INTERVAL_MS = 100L
    }
}
