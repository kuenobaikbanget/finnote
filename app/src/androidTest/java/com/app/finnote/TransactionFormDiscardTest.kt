package com.app.finnote

import android.widget.EditText
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.app.finnote.ui.TransactionFormFragment
import com.app.finnote.ui.viewmodel.TransactionSaveState
import com.app.finnote.ui.viewmodel.TransactionViewModel
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransactionFormDiscardTest {
    @Test fun emptyFormCanLeaveWithoutConfirmation() = withForm { scenario ->
        assertCanLeave(scenario, true)
    }

    @Test fun emptyTextCallbacksDoNotRequireConfirmation() = withForm { scenario ->
        scenario.onActivity { activity ->
            listOf(R.id.etAmount, R.id.etTitle, R.id.etDescription).forEach { id ->
                activity.findViewById<EditText>(id).setText("")
            }
        }
        assertCanLeave(scenario, true)
    }

    @Test fun clearedFieldsCanLeaveWithoutConfirmation() = withForm { scenario ->
        scenario.onActivity { activity ->
            listOf(R.id.etAmount, R.id.etTitle, R.id.etDescription).forEach { id ->
                val field = activity.findViewById<EditText>(id)
                field.setText(if (id == R.id.etAmount) "25000" else "Makan siang")
                field.setText("")
            }
        }
        assertCanLeave(scenario, true)
    }

    @Test fun whitespaceAndZeroAmountDoNotRequireConfirmation() = withForm { scenario ->
        scenario.onActivity { activity ->
            activity.findViewById<EditText>(R.id.etTitle).setText("   ")
            activity.findViewById<EditText>(R.id.etDescription).setText("  \n ")
            activity.findViewById<EditText>(R.id.etAmount).setText("0")
        }
        assertCanLeave(scenario, true)
    }

    @Test fun revertedTypeAndCategoryCanLeaveWithoutConfirmation() = withForm { scenario ->
        scenario.onActivity { activity ->
            val toggle = activity.findViewById<MaterialButtonToggleGroup>(R.id.typeToggle)
            toggle.check(R.id.btnTypeIncome)
            toggle.check(R.id.btnTypeExpense)
            val categories = activity.findViewById<ChipGroup>(R.id.chipGroupCategory)
            (categories.getChildAt(0) as Chip).isChecked = true
            categories.clearCheck()
        }
        assertCanLeave(scenario, true)
    }

    @Test fun confirmingUnchangedDateCanLeaveWithoutConfirmation() = withForm { scenario ->
        scenario.onActivity { it.findViewById<android.view.View>(R.id.dateCard).performClick() }
        onView(withId(android.R.id.button1)).perform(click())
        assertCanLeave(scenario, true)
    }

    @Test fun enteredTextStillRequiresConfirmation() = withForm { scenario ->
        scenario.onActivity { it.findViewById<EditText>(R.id.etTitle).setText("Makan siang") }
        assertCanLeave(scenario, false)
        onView(withId(R.id.btnDiscardKeepEditing)).perform(click())
        scenario.onActivity {
            assertEquals("Makan siang", it.findViewById<EditText>(R.id.etTitle).text.toString())
        }
    }

    @Test fun changedTypeStillRequiresConfirmation() = withForm { scenario ->
        scenario.onActivity {
            it.findViewById<MaterialButtonToggleGroup>(R.id.typeToggle).check(R.id.btnTypeIncome)
        }
        assertCanLeave(scenario, false)
    }

    @Test fun recreatedEmptyFormCanLeaveWithoutConfirmation() = withForm { scenario ->
        scenario.recreate()
        assertCanLeave(scenario, true)
    }

    @Test fun recreatedDraftKeepsOriginalBaseline() = withForm { scenario ->
        scenario.onActivity { it.findViewById<EditText>(R.id.etTitle).setText("Makan siang") }
        scenario.recreate()
        assertCanLeave(scenario, false)
        onView(withId(R.id.btnDiscardKeepEditing)).perform(click())
        scenario.onActivity { it.findViewById<EditText>(R.id.etTitle).setText("") }
        assertCanLeave(scenario, true)
    }
    @Test fun recreatedFailureKeepsDraftAndRetryAvailable() = withForm { scenario ->
        scenario.onActivity { activity ->
            activity.findViewById<EditText>(R.id.etTitle).setText("Makan siang")
            activity.findViewById<EditText>(R.id.etAmount).setText("25000")
            val form = activity.supportFragmentManager
                .findFragmentById(R.id.fragmentContainer) as TransactionFormFragment
            val viewModel = ViewModelProvider(form)[TransactionViewModel::class.java]
            // Supply a terminal result without touching storage or starting network synchronization.
            (viewModel.saveState as MutableLiveData<TransactionSaveState>).value = TransactionSaveState.Failed
        }
        scenario.recreate()
        scenario.onActivity {
            assertEquals("Makan siang", it.findViewById<EditText>(R.id.etTitle).text.toString())
            assertEquals("25.000", it.findViewById<EditText>(R.id.etAmount).text.toString())
        }
        onView(withId(R.id.tvSaveError)).check(matches(isDisplayed()))
        onView(withId(R.id.statusAction)).check(matches(isDisplayed()))
    }


    private fun withForm(test: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.supportFragmentManager.beginTransaction()
                    .replace(R.id.fragmentContainer, TransactionFormFragment.newInstance())
                    .commitNow()
            }
            test(scenario)
        }
    }

    private fun assertCanLeave(scenario: ActivityScenario<MainActivity>, expected: Boolean) {
        var allowed = false
        scenario.onActivity { activity ->
            val form = activity.supportFragmentManager
                .findFragmentById(R.id.fragmentContainer) as TransactionFormFragment
            form.requestLeave { allowed = true }
        }
        assertEquals(expected, allowed)
        if (!expected) onView(withId(R.id.btnDiscardConfirm)).check(matches(isDisplayed()))
    }
}
