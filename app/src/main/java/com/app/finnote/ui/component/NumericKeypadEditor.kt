package com.app.finnote.ui.component

internal object NumericKeypadEditor {
    const val DEFAULT_MAX_AMOUNT = 999_999_999L

    data class EditResult(
        val significantDigits: String,
        val cursorDigitIndex: Int
    )

    sealed interface InsertOutcome {
        data object NoChange : InsertOutcome
        data object ExceedsMax : InsertOutcome
        data class Updated(val result: EditResult) : InsertOutcome
    }

    fun insertDigits(
        currentText: String,
        selectionStart: Int,
        selectionEnd: Int,
        digitsToInsert: String,
        maxAmount: Long = DEFAULT_MAX_AMOUNT
    ): InsertOutcome {
        if (digitsToInsert.isEmpty() || digitsToInsert.any { !it.isDigit() }) return InsertOutcome.NoChange
        val safeStart = minOf(selectionStart, selectionEnd).coerceIn(0, currentText.length)
        val safeEnd = maxOf(selectionStart, selectionEnd).coerceIn(0, currentText.length)

        val digitStart = currentText.substring(0, safeStart).count(Char::isDigit)
        val digitEnd = currentText.substring(0, safeEnd).count(Char::isDigit)
        val allDigits = currentText.filter(Char::isDigit)

        val raw = allDigits.substring(0, digitStart) + digitsToInsert + allDigits.substring(digitEnd)
        val rawCursor = digitStart + digitsToInsert.length

        val normalized = normalizeDigits(raw, rawCursor)
        val currentSignificant = allDigits.trimStart('0')
        if (normalized.significantDigits.isEmpty() || normalized.significantDigits == currentSignificant) {
            return InsertOutcome.NoChange
        }

        val amount = normalized.significantDigits.toLongOrNull() ?: return InsertOutcome.ExceedsMax
        if (amount > maxAmount) return InsertOutcome.ExceedsMax

        return InsertOutcome.Updated(normalized)
    }

    fun deleteBackward(
        currentText: String,
        selectionStart: Int,
        selectionEnd: Int
    ): EditResult? {
        val allDigits = currentText.filter(Char::isDigit)
        if (allDigits.isEmpty()) return null

        val safeStart = minOf(selectionStart, selectionEnd).coerceIn(0, currentText.length)
        val safeEnd = maxOf(selectionStart, selectionEnd).coerceIn(0, currentText.length)
        val digitStart = currentText.substring(0, safeStart).count(Char::isDigit)
        val digitEnd = currentText.substring(0, safeEnd).count(Char::isDigit)

        val raw: String
        val rawCursor: Int
        if (safeStart != safeEnd && digitStart < digitEnd) {
            raw = allDigits.removeRange(digitStart, digitEnd)
            rawCursor = digitStart
        } else {
            if (digitStart <= 0) return null
            raw = allDigits.removeRange(digitStart - 1, digitStart)
            rawCursor = digitStart - 1
        }

        return normalizeDigits(raw, rawCursor)
    }

    fun formattedSelectionIndex(formattedText: String, cursorDigitIndex: Int): Int {
        if (cursorDigitIndex <= 0) return 0
        var seenDigits = 0
        for (index in formattedText.indices) {
            if (formattedText[index].isDigit()) {
                seenDigits++
                if (seenDigits == cursorDigitIndex) return index + 1
            }
        }
        return formattedText.length
    }

    private fun normalizeDigits(rawDigits: String, rawCursor: Int): EditResult {
        var firstNonZero = 0
        while (firstNonZero < rawDigits.length && rawDigits[firstNonZero] == '0') {
            firstNonZero++
        }
        val significant = rawDigits.substring(firstNonZero)
        val cursorDigitIndex = (rawCursor - firstNonZero).coerceIn(0, significant.length)
        return EditResult(significantDigits = significant, cursorDigitIndex = cursorDigitIndex)
    }
}
