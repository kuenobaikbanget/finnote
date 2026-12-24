package com.app.finnote

import android.content.Context
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.app.finnote.ui.haptic.AppHaptics
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppHapticsTest {
    @Test fun oneClickProducesOneLightFeedbackAndRunsTheAction() = withView { view ->
        var clicks = 0
        view.setOnHapticClickListener { clicks++ }
        view.performClick()
        assertEquals(1, clicks)
        assertEquals(listOf(HapticFeedbackConstantsCompat.CLOCK_TICK), view.feedback)
    }

    @Test fun disabledButtonsDoNotRunActionsOrFeedback() = withView { view ->
        var clicks = 0
        view.setOnHapticClickListener { clicks++ }
        view.isEnabled = false
        view.performClick()
        assertEquals(0, clicks)
        assertTrue(view.feedback.isEmpty())
    }

    @Test fun viewHapticPreferenceIsRespectedWithoutBlockingTheAction() = withView { view ->
        var clicks = 0
        view.setOnHapticClickListener { clicks++ }
        view.isHapticFeedbackEnabled = false
        view.performClick()
        assertEquals(1, clicks)
        assertTrue(view.feedback.isEmpty())
    }

    @Test fun hiddenAndDetachedViewsDoNotRequestFeedback() = withView { view ->
        view.visibility = View.GONE
        AppHaptics.perform(view, HapticEvent.Tap)
        assertTrue(view.feedback.isEmpty())
        val detached = RecordingInput(view.context)
        AppHaptics.perform(detached, HapticEvent.Tap)
        assertTrue(detached.feedback.isEmpty())
    }

    @Test fun amountFeedbackComesFromClickNotFocusOrFormatting() = withView { view ->
        view.setOnHapticClickListener(HapticEvent.AmountEntry) { }
        view.requestFocus()
        view.setText("25000")
        view.setText("25.000")
        assertTrue(view.feedback.isEmpty())
        view.performClick()
        assertEquals(listOf(HapticFeedbackConstantsCompat.CONTEXT_CLICK), view.feedback)
    }

    @Test fun rapidClicksDoNotRepeatTheHapticButKeepTheActions() = withView { view ->
        var clicks = 0
        view.setOnHapticClickListener { clicks++ }
        view.performClick()
        view.performClick()
        assertEquals(2, clicks)
        assertEquals(1, view.feedback.size)
    }

    private fun withView(test: (RecordingInput) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val view = RecordingInput(activity)
                activity.addContentView(view, FrameLayout.LayoutParams(240, 120))
                assertTrue(view.isAttachedToWindow)
                assertTrue(view.hasWindowFocus())
                test(view)
            }
        }
    }

    private class RecordingInput(context: Context) : EditText(context) {
        val feedback = mutableListOf<Int>()

        override fun performHapticFeedback(feedbackConstant: Int): Boolean {
            feedback += feedbackConstant
            return true
        }
    }
}
