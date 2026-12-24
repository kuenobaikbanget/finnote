package com.app.finnote.ui

import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import java.text.NumberFormat
import java.util.Locale

internal class RupiahAmountInput {
    private val formatter = NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))

    fun format(amount: Long): String = formatter.format(amount)

    fun bind(field: EditText, onChanged: () -> Unit = {}) {
        var formatting = false
        field.doAfterTextChanged { text ->
            if (formatting || text == null) return@doAfterTextChanged
            val digits = text.filter(Char::isDigit).toString()
            val significant = digits.trimStart('0')
            val formatted = significant.toLongOrNull()?.let(::format) ?: significant
            if (!formatted.contentEquals(text)) {
                val cursor = field.selectionStart.takeIf { it >= 0 } ?: text.length
                var digitsBeforeCursor = 0
                for (index in 0 until cursor) if (text[index].isDigit()) digitsBeforeCursor++
                val keep = (digitsBeforeCursor - (digits.length - significant.length)).coerceAtLeast(0)
                var position = 0
                var remaining = keep
                while (position < formatted.length && remaining > 0) {
                    if (formatted[position++].isDigit()) remaining--
                }
                formatting = true
                field.setText(formatted)
                field.setSelection(position)
                formatting = false
            }
            onChanged()
        }
    }
}

internal fun EditText.readRupiahAmount(): Long? = text?.filter(Char::isDigit)?.toString()?.toLongOrNull()
