package com.app.finnote

import androidx.core.view.HapticFeedbackConstantsCompat
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.HapticGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticGateTest {
    @Test fun eventsUseCompatiblePresets() {
        assertEquals(HapticFeedbackConstantsCompat.CLOCK_TICK, HapticEvent.Tap.feedbackConstant)
        assertEquals(HapticFeedbackConstantsCompat.CONTEXT_CLICK, HapticEvent.AmountEntry.feedbackConstant)
        assertEquals(HapticFeedbackConstantsCompat.CONTEXT_CLICK, HapticEvent.PrimaryAction.feedbackConstant)
        assertEquals(HapticFeedbackConstantsCompat.CLOCK_TICK, HapticEvent.ReelTick.feedbackConstant)
        assertEquals(HapticFeedbackConstantsCompat.LONG_PRESS, HapticEvent.ReelLock.feedbackConstant)
        assertEquals(HapticFeedbackConstantsCompat.LONG_PRESS, HapticEvent.ReelResult.feedbackConstant)
        assertEquals(HapticFeedbackConstantsCompat.LONG_PRESS, HapticEvent.DestructiveAction.feedbackConstant)
        assertEquals(HapticFeedbackConstantsCompat.CONFIRM, HapticEvent.Success.feedbackConstant)
        assertEquals(HapticFeedbackConstantsCompat.REJECT, HapticEvent.Error.feedbackConstant)
    }

    @Test fun firstTapIsAcceptedEvenAtZeroUptime() {
        assertTrue(HapticGate().accept(HapticEvent.Tap, 0L))
    }

    @Test fun rapidRepeatedTapsProduceOnlyOnePulse() {
        val gate = HapticGate()
        assertTrue(gate.accept(HapticEvent.Tap, 1_000L))
        assertFalse(gate.accept(HapticEvent.Tap, 1_001L))
        assertFalse(gate.accept(HapticEvent.Tap, 1_099L))
        assertTrue(gate.accept(HapticEvent.Tap, 1_100L))
    }

    @Test fun rejectedTapsDoNotExtendTheCooldown() {
        val gate = HapticGate()
        gate.accept(HapticEvent.Tap, 1_000L)
        assertFalse(gate.accept(HapticEvent.Tap, 1_090L))
        assertTrue(gate.accept(HapticEvent.Tap, 1_100L))
    }

    @Test fun importantActionsAreNotBlockedByAnOrdinaryTap() {
        val gate = HapticGate()
        gate.accept(HapticEvent.Tap, 1_000L)
        assertTrue(gate.accept(HapticEvent.PrimaryAction, 1_010L))
        assertTrue(gate.accept(HapticEvent.DestructiveAction, 1_020L))
    }

    @Test fun reelStopsOverrideRollingAndTicksCannotInterruptAStop() {
        val gate = HapticGate()
        assertTrue(gate.accept(HapticEvent.ReelTick, 0L))
        assertTrue(gate.accept(HapticEvent.ReelLock, 1L))
        assertFalse(gate.accept(HapticEvent.ReelTick, 2L))
        assertTrue(gate.accept(HapticEvent.ReelResult, 3L))
    }

    @Test fun instantSpinResultsOverrideTheInitialButtonPulse() {
        val gate = HapticGate()
        assertTrue(gate.accept(HapticEvent.PrimaryAction, 0L))
        assertTrue(gate.accept(HapticEvent.ReelResult, 0L))
    }

    @Test fun instantSaveSuccessDoesNotDoubleTheSubmitPulse() {
        val gate = HapticGate()
        gate.accept(HapticEvent.PrimaryAction, 1_000L)
        assertFalse(gate.accept(HapticEvent.Success, 1_030L))
    }

    @Test fun instantDeleteSuccessDoesNotDoubleTheConfirmationPulse() {
        val gate = HapticGate()
        gate.accept(HapticEvent.DestructiveAction, 1_000L)
        assertFalse(gate.accept(HapticEvent.Success, 1_030L))
    }

    @Test fun delayedSuccessGetsItsOwnFeedback() {
        val gate = HapticGate()
        gate.accept(HapticEvent.PrimaryAction, 1_000L)
        assertTrue(gate.accept(HapticEvent.Success, 1_100L))
    }

    @Test fun failureAlwaysOverridesTheSubmitCooldown() {
        val gate = HapticGate()
        gate.accept(HapticEvent.DestructiveAction, 1_000L)
        assertTrue(gate.accept(HapticEvent.Error, 1_001L))
        assertFalse(gate.accept(HapticEvent.Error, 1_002L))
    }

    @Test fun weakerTapsDoNotInterruptResultFeedback() {
        val gate = HapticGate()
        gate.accept(HapticEvent.Success, 1_000L)
        assertFalse(gate.accept(HapticEvent.Tap, 1_020L))
        assertFalse(gate.accept(HapticEvent.AmountEntry, 1_030L))
    }
}
