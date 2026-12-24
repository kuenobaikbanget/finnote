package com.app.finnote.ui

import android.app.Dialog
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import com.app.finnote.R
import com.app.finnote.model.ExpenseCategories
import com.app.finnote.model.RecurringExpense
import com.app.finnote.model.RecurringItem
import com.app.finnote.model.RecurringMonth
import com.app.finnote.ui.component.NumericKeypadView
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.app.finnote.ui.viewmodel.RecurringExpensesViewModel
import com.app.finnote.ui.viewmodel.RecurringExpensesViewModel.Operation
import com.app.finnote.ui.viewmodel.RecurringExpensesViewModel.State
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import java.util.UUID

internal class RecurringExpenseEditor : BottomSheetDialogFragment(R.layout.bottom_sheet_recurring_expense) {
    private val model: RecurringExpensesViewModel by viewModels(ownerProducer = { requireParentFragment() })
    private val rupiahInput = RupiahAmountInput()
    private val token get() = requireNotNull(requireArguments().getString(TOKEN))
    private var selectedDay = 0

    override fun getTheme() = R.style.ThemeOverlay_FinNote_RecurringSheet

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        (super.onCreateDialog(savedInstanceState) as BottomSheetDialog).apply {
            behavior.skipCollapsed = true
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }

    override fun onViewCreated(fields: View, savedInstanceState: Bundle?) {
        super.onViewCreated(fields, savedInstanceState)
        val args = requireArguments()
        val editing = args.containsKey(ID)
        val date = RecurringMonth.label(requireNotNull(args.getString(MONTH)))
        val title = fields.findViewById<TextView>(R.id.rutinFormTitle)
        title.setText(if (editing) R.string.rutin_edit else R.string.rutin_add)
        ViewCompat.setAccessibilityHeading(title, true)
        ViewCompat.setAccessibilityPaneTitle(fields, title.text)
        val layout = resources.configuration
        if (layout.screenWidthDp < 380 || layout.fontScale > 1.2f) {
            val pair = fields.findViewById<LinearLayout>(R.id.rutinScheduleFields)
            pair.orientation = LinearLayout.VERTICAL
            for (index in 0 until pair.childCount) {
                pair.getChildAt(index).updateLayoutParams<LinearLayout.LayoutParams> {
                    width = MATCH_PARENT
                    weight = 0f
                    if (index > 0) {
                        topMargin = marginStart
                        marginStart = 0
                    }
                }
            }
        }
        val recorded = args.getBoolean(RECORDED)
        fields.findViewById<TextView>(R.id.rutinFormNote).text = getString(when {
            recorded -> R.string.rutin_recorded_note
            editing -> R.string.rutin_edit_note
            else -> R.string.rutin_start_note
        }, date)
        if (recorded) fields.findViewById<RadioButton>(R.id.rutinFromMonth).isChecked = true
        fields.findViewById<View>(R.id.rutinEditScope).isVisible = editing
        fields.findViewById<EditText>(R.id.rutinName).setText(args.getString(NAME))
        fields.findViewById<MaterialAutoCompleteTextView>(R.id.rutinCategory).apply {
            setSimpleItems(ExpenseCategories.all.toTypedArray())
            setText(args.getString(CATEGORY).orEmpty(), false)
        }
        val day = fields.findViewById<MaterialButton>(R.id.rutinDay)
        selectedDay = savedInstanceState?.getInt(DAY) ?: args.getInt(DAY)
        renderDay(fields)
        childFragmentManager.setFragmentResultListener(RecurringDayPicker.RESULT, viewLifecycleOwner) { _, result ->
            selectedDay = result.getInt(RecurringDayPicker.DAY)
            fields.findViewById<View>(R.id.rutinDayError).isVisible = false
            renderDay(fields)
        }
        val keypad = fields.findViewById<NumericKeypadView>(R.id.rutinKeypad)
        val scroll = fields.findViewById<NestedScrollView>(R.id.rutinFormScroll)
        val nameField = fields.findViewById<EditText>(R.id.rutinName)
        val categoryField = fields.findViewById<MaterialAutoCompleteTextView>(R.id.rutinCategory)
        val amountField = fields.findViewById<EditText>(R.id.rutinAmount)

        ViewCompat.setOnApplyWindowInsetsListener(keypad) { _, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            keypad.applyBottomInset(navBars.bottom)
            insets
        }
        val backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                keypad.hide(clearFocus = true, animate = true)
            }
        }
        (dialog as? ComponentDialog)?.onBackPressedDispatcher?.addCallback(viewLifecycleOwner, backCallback)

        day.setOnHapticClickListener {
            keypad.hide(clearFocus = true, animate = false)
            val manager = childFragmentManager
            if (!manager.isStateSaved && manager.findFragmentByTag(RecurringDayPicker.RESULT) == null) {
                requireDialog().window?.let { window ->
                    WindowCompat.getInsetsController(window, day).hide(WindowInsetsCompat.Type.ime())
                }
                RecurringDayPicker.newInstance(selectedDay).showNow(manager, RecurringDayPicker.RESULT)
            }
        }
        categoryField.setOnClickListener {
            keypad.hide(clearFocus = false, animate = false)
        }
        rupiahInput.bind(amountField) { if (amountField.error != null) amountField.error = null }
        if (editing) amountField.setText(rupiahInput.format(args.getInt(AMOUNT).toLong()))
        keypad.attachTo(
            field = amountField,
            maxAmount = Int.MAX_VALUE.toLong(),
            actionLabel = getString(R.string.keypad_next),
            onAction = {
                nameField.requestFocus()
                ContextCompat.getSystemService(requireContext(), InputMethodManager::class.java)
                    ?.showSoftInput(nameField, InputMethodManager.SHOW_IMPLICIT)
            },
            onFocusChanged = { hasFocus ->
                if (hasFocus) {
                    scroll.post { scroll.smoothScrollTo(0, 0) }
                }
            },
            onVisibilityChanged = { visible ->
                backCallback.isEnabled = visible
                if (visible) scroll.post { scroll.smoothScrollTo(0, 0) }
            }
        )
        fields.findViewById<View>(R.id.rutinFormCancel).setOnHapticClickListener { dismiss() }
        fields.findViewById<View>(R.id.rutinFormSave).setOnClickListener { submit() }
        model.state.observe(viewLifecycleOwner, ::render)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(DAY, selectedDay)
    }

    private fun renderDay(fields: View) {
        val day = fields.findViewById<MaterialButton>(R.id.rutinDay)
        day.text = if (selectedDay == 0) getString(R.string.rutin_pick_day) else selectedDay.toString()
        day.setTextColor(requireContext().getColor(
            if (selectedDay == 0) R.color.text_muted_accessible else R.color.black
        ))
        fields.findViewById<View>(R.id.rutinDayNote).isVisible = selectedDay in 29..31
    }

    private fun render(state: State) {
        val fields = requireView()
        if (state.finishedEditor == token) {
            if (!parentFragmentManager.isStateSaved) dismiss()
            return
        }
        val saving = state.busy == Operation.Save
        val failed = state.error == Operation.Save
        if (saving) fields.findViewById<NumericKeypadView>(R.id.rutinKeypad).hide(clearFocus = true, animate = false)
        isCancelable = !saving
        (requireDialog() as BottomSheetDialog).behavior.isDraggable = !saving
        fields.findViewById<View>(R.id.rutinFormCancel).isEnabled = !saving
        fields.findViewById<MaterialButton>(R.id.rutinFormSave).apply {
            isEnabled = state.busy == null && state.error != Operation.Load
            setText(when { saving -> R.string.rutin_saving; failed -> R.string.rutin_retry; else -> R.string.rutin_save })
        }
        fields.findViewById<View>(R.id.rutinFormError).isVisible = failed
        for (id in FORM_INPUTS) fields.findViewById<View>(id).isEnabled = !saving
        fields.findViewById<View>(R.id.rutinOnlyMonth).isEnabled = !saving && !requireArguments().getBoolean(RECORDED)
    }

    private fun submit() {
        val fields = requireView()
        val nameField = fields.findViewById<EditText>(R.id.rutinName)
        val categoryField = fields.findViewById<EditText>(R.id.rutinCategory)
        val amountField = fields.findViewById<EditText>(R.id.rutinAmount)
        val name = nameField.text.toString().trim()
        val category = categoryField.text.toString().trim()
        val amount = amountField.readRupiahAmount()?.takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt()
        fun invalid(field: EditText, message: Int) {
            field.requestFocus()
            field.error = getString(message)
        }
        if (amount == null) return invalid(amountField, R.string.rutin_amount_invalid)
        if (name.isEmpty()) return invalid(nameField, R.string.rutin_name_invalid)
        if (category.isEmpty()) return invalid(categoryField, R.string.rutin_category_invalid)
        if (selectedDay !in 1..31) {
            fields.findViewById<View>(R.id.rutinDay).requestFocus()
            fields.findViewById<View>(R.id.rutinDayError).isVisible = true
            return
        }
        val args = requireArguments()
        val id = if (args.containsKey(ID)) args.getLong(ID) else null
        val onlyThisMonth = id != null && fields.findViewById<RadioButton>(R.id.rutinOnlyMonth).isChecked
        model.save(token, id, RecurringExpense(name, category, amount, selectedDay), onlyThisMonth)
    }

    companion object {
        private const val TOKEN = "editor.token"
        private const val ID = "editor.id"
        private const val MONTH = "editor.month"
        private const val NAME = "editor.name"
        private const val CATEGORY = "editor.category"
        private const val AMOUNT = "editor.amount"
        private const val DAY = "editor.day"
        private const val RECORDED = "editor.recorded"
        private val FORM_INPUTS = intArrayOf(R.id.rutinName, R.id.rutinCategory, R.id.rutinAmount, R.id.rutinDay, R.id.rutinFromMonth)

        fun newInstance(month: String, item: RecurringItem?) = RecurringExpenseEditor().apply {
            arguments = bundleOf(TOKEN to UUID.randomUUID().toString(), MONTH to month).apply {
                if (item != null) {
                    putLong(ID, item.id)
                    putBoolean(RECORDED, item.recorded)
                    putString(NAME, item.expense.name)
                    putString(CATEGORY, item.expense.category)
                    putInt(AMOUNT, item.expense.amount)
                    putInt(DAY, item.expense.day)
                }
            }
        }
    }
}

internal class RecurringStopConfirmation : DialogFragment() {
    private val model: RecurringExpensesViewModel by viewModels(ownerProducer = { requireParentFragment() })

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val args = requireArguments()
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.rutin_stop_title, args.getString(NAME)))
            .setMessage(getString(R.string.rutin_stop_message, RecurringMonth.label(requireNotNull(args.getString(MONTH)))))
            .setNegativeButton(R.string.rutin_cancel, null)
            .setPositiveButton(R.string.rutin_stop) { _, _ -> model.stop(args.getLong(ID)) }
            .create()
    }

    companion object {
        private const val MONTH = "stop.month"
        private const val ID = "stop.id"
        private const val NAME = "stop.name"
        fun newInstance(month: String, item: RecurringItem) = RecurringStopConfirmation().apply {
            arguments = bundleOf(MONTH to month, ID to item.id, NAME to item.expense.name)
        }
    }
}