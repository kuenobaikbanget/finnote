package com.app.finnote.ui.component

import com.app.finnote.ui.component.NumericKeypadEditor.InsertOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumericKeypadEditorTest {

    @Test
    fun insertingTripleZeroOnEmptyFieldProducesNoChange() {
        val outcome = NumericKeypadEditor.insertDigits("", 0, 0, "000")
        assertEquals(InsertOutcome.NoChange, outcome)
    }

    @Test
    fun insertingSingleZeroOnEmptyFieldProducesNoChange() {
        val outcome = NumericKeypadEditor.insertDigits("", 0, 0, "0")
        assertEquals(InsertOutcome.NoChange, outcome)
    }

    @Test
    fun insertingDigitsAndTripleZeroFormatsQuickly() {
        val step1 = NumericKeypadEditor.insertDigits("", 0, 0, "1") as InsertOutcome.Updated
        assertEquals("1", step1.result.significantDigits)
        assertEquals(1, step1.result.cursorDigitIndex)

        val step2 = NumericKeypadEditor.insertDigits("1", 1, 1, "5") as InsertOutcome.Updated
        assertEquals("15", step2.result.significantDigits)
        assertEquals(2, step2.result.cursorDigitIndex)

        val step3 = NumericKeypadEditor.insertDigits("15", 2, 2, "000") as InsertOutcome.Updated
        assertEquals("15000", step3.result.significantDigits)
        assertEquals(5, step3.result.cursorDigitIndex)
        assertEquals(6, NumericKeypadEditor.formattedSelectionIndex("15.000", 5))
    }

    @Test
    fun insertingTripleZeroInMiddleOfFormattedTextPreservesCursorPosition() {
        val outcome = NumericKeypadEditor.insertDigits("15.000", 2, 2, "000") as InsertOutcome.Updated
        assertEquals("15000000", outcome.result.significantDigits)
        assertEquals(5, outcome.result.cursorDigitIndex)
        assertEquals(6, NumericKeypadEditor.formattedSelectionIndex("15.000.000", 5))
    }

    @Test
    fun insertingLeadingZerosBeforeExistingNumberProducesNoChange() {
        val outcome = NumericKeypadEditor.insertDigits("5.000", 0, 0, "000")
        assertEquals(InsertOutcome.NoChange, outcome)
    }

    @Test
    fun insertingDigitsBeyondMaxAmountReturnsExceedsMax() {
        val outcome = NumericKeypadEditor.insertDigits(
            currentText = "5.000.000",
            selectionStart = 9,
            selectionEnd = 9,
            digitsToInsert = "000",
            maxAmount = 999_999_999L
        )
        assertEquals(InsertOutcome.ExceedsMax, outcome)
    }

    @Test
    fun insertingTripleZeroWithinIntMaxSucceedsForBudgetAndRecurringLimit() {
        val outcome = NumericKeypadEditor.insertDigits(
            currentText = "2.000.000",
            selectionStart = 9,
            selectionEnd = 9,
            digitsToInsert = "000",
            maxAmount = Int.MAX_VALUE.toLong()
        )
        assertTrue(outcome is InsertOutcome.Updated)
        assertEquals("2000000000", (outcome as InsertOutcome.Updated).result.significantDigits)
    }

    @Test
    fun backspaceAfterThousandSeparatorDeletesPreviousDigit() {
        // Cursor right after '.' in "15.|000" (index 3)
        val result = NumericKeypadEditor.deleteBackward("15.000", 3, 3)
        assertEquals("1000", result?.significantDigits)
        assertEquals(1, result?.cursorDigitIndex)
        assertEquals(1, NumericKeypadEditor.formattedSelectionIndex("1.000", 1))
    }

    @Test
    fun backspaceDeletesLastDigitToEmpty() {
        val result = NumericKeypadEditor.deleteBackward("5", 1, 1)
        assertEquals("", result?.significantDigits)
        assertEquals(0, result?.cursorDigitIndex)
    }

    @Test
    fun backspaceAtStartReturnsNull() {
        assertNull(NumericKeypadEditor.deleteBackward("15.000", 0, 0))
    }

    @Test
    fun backspaceWithSelectedRangeDeletesSelectedDigits() {
        // Select ".00" inside "15.000" (indices 2..5)
        val result = NumericKeypadEditor.deleteBackward("15.000", 2, 5)
        assertEquals("150", result?.significantDigits)
        assertEquals(2, result?.cursorDigitIndex)
    }
}
