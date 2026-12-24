package com.app.finnote.ui.component

import com.app.finnote.ui.haptic.HapticEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReelTimelineTest {
    @Test fun rollingTicksBeginAfterMotionAndDoNotRepeatOnAdjacentFrames() {
        assertNull(ReelTimeline.feedbackBetween(0f, 0f))
        assertNull(ReelTimeline.feedbackBetween(0f, 159f))
        assertEquals(HapticEvent.ReelTick, ReelTimeline.feedbackBetween(159f, 161f))
        assertNull(ReelTimeline.feedbackBetween(161f, 177f))
        assertEquals(HapticEvent.ReelTick, ReelTimeline.feedbackBetween(177f, 321f))
    }

    @Test fun eachIntermediateLockOverridesMissedTicksAndResetsTheirRhythm() {
        for (index in 0..1) {
            val stop = ReelTimeline.stopMs(index).toFloat()
            assertEquals(HapticEvent.ReelLock, ReelTimeline.feedbackBetween(stop - 200f, stop))
            assertNull(ReelTimeline.feedbackBetween(stop, stop + 16f))
            assertEquals(HapticEvent.ReelTick, ReelTimeline.feedbackBetween(stop + 16f, stop + 160f))
        }
    }

    @Test fun landingAtTheEndLeavesTheFinalPulseToTheCompletionCallback() {
        val end = ReelTimeline.durationMs.toFloat()
        assertNull(ReelTimeline.feedbackBetween(end - 16f, end))
        assertNull(ReelTimeline.feedbackBetween(0f, end))
    }
}
