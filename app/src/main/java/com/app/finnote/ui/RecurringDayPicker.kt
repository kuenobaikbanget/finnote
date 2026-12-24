package com.app.finnote.ui

import android.app.Dialog
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.fragment.app.DialogFragment
import com.app.finnote.R
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder

internal class RecurringDayPicker : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setBackground(requireContext().getDrawable(R.drawable.bg_dialog_delete))
            .setBackgroundInsetStart(0)
            .setBackgroundInsetEnd(0)
        val inflater = layoutInflater.cloneInContext(builder.context)
        val content = inflater.inflate(R.layout.dialog_recurring_day_picker, null)
        val grid = content.findViewById<LinearLayout>(R.id.rutinDayGrid)
        val width = dialogWidth()
        val columns = ((width - grid.paddingStart - grid.paddingEnd) / dp(48)).coerceIn(1, 7)
        val selected = requireArguments().getInt(DAY)
        val selectedBackground = ColorStateList.valueOf(requireContext().getColor(R.color.selected_action))
        val selectedText = requireContext().getColor(R.color.on_action)

        for (start in 1..31 step columns) {
            val row = LinearLayout(builder.context).apply { weightSum = columns.toFloat() }
            grid.addView(row)
            for (day in start..minOf(31, start + columns - 1)) {
                val cell = inflater.inflate(R.layout.item_recurring_day, row, false) as MaterialButton
                cell.text = day.toString()
                cell.contentDescription = getString(R.string.rutin_day_value, day)
                if (day == selected) {
                    cell.isChecked = true
                    cell.backgroundTintList = selectedBackground
                    cell.setTextColor(selectedText)
                }
                cell.setOnHapticClickListener {
                    if (!parentFragmentManager.isStateSaved) {
                        parentFragmentManager.setFragmentResult(RESULT, Bundle().apply { putInt(DAY, day) })
                        dismiss()
                    }
                }
                row.addView(cell)
            }
        }
        return builder.setView(content).create()
    }

    override fun onStart() {
        super.onStart()
        requireDialog().window?.setLayout(dialogWidth(), WRAP_CONTENT)
    }

    private fun dialogWidth() = dp((resources.configuration.screenWidthDp - 32).coerceIn(48, 400))
    private fun dp(value: Int) = (resources.displayMetrics.density * value + .5f).toInt()

    companion object {
        const val RESULT = "recurring.dayPicker"
        const val DAY = "recurring.dayPicker.day"

        fun newInstance(day: Int) = RecurringDayPicker().apply {
            arguments = Bundle().apply { putInt(DAY, day) }
        }
    }
}
