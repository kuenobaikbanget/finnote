package com.app.finnote.ui

import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.app.finnote.R
import com.app.finnote.model.RecurringItem
import com.app.finnote.model.RecurringMonth
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.app.finnote.ui.viewmodel.RecurringExpensesViewModel
import com.app.finnote.ui.viewmodel.RecurringExpensesViewModel.Operation
import com.app.finnote.ui.viewmodel.RecurringExpensesViewModel.State
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import java.text.NumberFormat
import java.util.Locale

internal class RecurringExpensesFragment : Fragment(R.layout.fragment_recurring_expenses) {
    private val model: RecurringExpensesViewModel by viewModels()
    private val currency = NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val screen = Screen(view)
        view.limitTransactionContentWidth(view.findViewById(R.id.rutinContent), view.findViewById(R.id.rutinFooter))
        ViewCompat.setOnApplyWindowInsetsListener(view) { target, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val hasRail = requireActivity().findViewById<View>(R.id.navigationRail) != null
            target.setPadding(0, safe.top, 0, if (hasRail) 0 else safe.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.rutinTitle), true)
        ViewCompat.setAccessibilityHeading(screen.month, true)
        view.findViewById<View>(R.id.rutinBack).setOnHapticClickListener { back ->
            if (!parentFragmentManager.isStateSaved) {
                back.isEnabled = false
                parentFragmentManager.popBackStack()
            }
        }
        screen.previous.setOnHapticClickListener { model.changeMonth(-1) }
        screen.next.setOnHapticClickListener { model.changeMonth(1) }
        screen.add.setOnHapticClickListener { showEditor(null) }
        screen.post.setOnHapticClickListener(HapticEvent.PrimaryAction) { model.post() }
        screen.retry.setOnHapticClickListener { model.retry() }
        model.state.observe(viewLifecycleOwner, screen::render)
    }

    private fun showEditor(item: RecurringItem?) {
        if (childFragmentManager.isStateSaved || childFragmentManager.findFragmentByTag(EDITOR) != null) return
        model.clearSaveError()
        RecurringExpenseEditor.newInstance(checkNotNull(model.state.value).month, item).showNow(childFragmentManager, EDITOR)
    }

    private fun options(anchor: View, item: RecurringItem) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, R.string.rutin_edit, 0, R.string.rutin_edit)
        popup.menu.add(0, R.string.rutin_stop, 1, R.string.rutin_stop)
        popup.setOnMenuItemClickListener { action ->
            when (action.itemId) {
                R.string.rutin_edit -> showEditor(item)
                R.string.rutin_stop -> if (!childFragmentManager.isStateSaved) {
                    RecurringStopConfirmation.newInstance(checkNotNull(model.state.value).month, item)
                        .show(childFragmentManager, "stop")
                }
            }
            true
        }
        popup.show()
    }

    private fun amount(value: Long) = getString(R.string.rutin_amount, currency.format(value))

    private class PendingRow(val item: RecurringItem, val card: MaterialCardView, val check: CheckBox)

    private inner class Screen(root: View) {
        val month = root.findViewById<TextView>(R.id.rutinMonth)
        val previous = root.findViewById<ImageButton>(R.id.rutinPrevious)
        val next = root.findViewById<ImageButton>(R.id.rutinNext)
        val add = root.findViewById<MaterialButton>(R.id.rutinAdd)
        val retry = root.findViewById<MaterialButton>(R.id.rutinRetry)
        val post = root.findViewById<MaterialButton>(R.id.rutinPost)
        private val intro = root.findViewById<TextView>(R.id.rutinIntro)
        private val rows = root.findViewById<LinearLayout>(R.id.rutinRows)
        private val feedback = root.findViewById<TextView>(R.id.rutinFeedback)
        private val configuration = root.resources.configuration
        private val stackAmount = configuration.screenWidthDp < 380 || configuration.fontScale > 1.2f
        private val pendingRows = mutableListOf<PendingRow>()
        private var bulkSelection: MaterialButton? = null
        private var rendered: List<RecurringItem>? = null
        private var rowsEnabled = false
        private var pendingCount = 0
        private val rowControls = mutableListOf<View>()

        fun render(state: State) {
            val ready = state.busy == null
            val editable = ready && state.error != Operation.Load
            month.text = RecurringMonth.label(state.month)
            previous.isEnabled = ready && state.month != "0001-01"
            next.isEnabled = ready && state.month != "9999-12"
            add.isEnabled = editable
            if (rendered !== state.items) {
                rendered = state.items
                renderRows(state)
                rowsEnabled = !editable
            }
            if (state.items.isEmpty()) {
                val hint = when {
                    state.busy == Operation.Load -> R.string.rutin_loading
                    state.error == Operation.Load -> R.string.rutin_load_error
                    else -> R.string.rutin_empty_detail
                }
                intro.text = if (hint == R.string.rutin_empty_detail) {
                    getString(R.string.rutin_empty) + ". " + getString(hint)
                } else getString(hint)
            } else intro.setText(if (pendingCount == 0) R.string.recurring_entry_done else R.string.rutin_intro)

            if (rowsEnabled != editable) {
                rowsEnabled = editable
                rowControls.forEach { it.isEnabled = editable }
            }
            for (row in pendingRows) {
                val checked = model.selected(row.item)
                row.check.isChecked = checked
                row.card.isSelected = checked
            }
            bulkSelection?.apply {
                isEnabled = editable
                setText(if (state.chosen == pendingCount) R.string.rutin_clear_selection else R.string.rutin_select_all)
            }
            val problem = when (state.error) {
                Operation.Load -> if (state.notice == 0) 0 else R.string.rutin_load_error
                Operation.Post -> R.string.rutin_post_error
                Operation.Stop -> R.string.rutin_stop_error
                else -> 0
            }
            val notice = when (state.notice) {
                0 -> null
                R.string.rutin_posted -> getString(state.notice, state.posted)
                else -> getString(state.notice)
            }
            val message = when {
                problem != 0 && notice != null -> "$notice\n${getString(problem)}"
                problem != 0 -> getString(problem)
                else -> notice
            }
            if (feedback.text.toString() != message.orEmpty()) feedback.text = message
            feedback.isVisible = message != null
            feedback.setTextColor(requireContext().getColor(if (problem == 0) R.color.deep_teal else R.color.expense_coral_accessible))
            retry.isVisible = state.error != null && state.error != Operation.Save
            post.isVisible = pendingCount > 0
            post.isEnabled = editable && state.chosen > 0
            post.text = when {
                state.busy == Operation.Post -> getString(R.string.rutin_posting)
                state.chosen == 0 -> getString(R.string.rutin_post_empty)
                else -> getString(R.string.rutin_post, state.chosen, amount(state.total))
            }
        }

        private fun renderRows(state: State) {
            rows.removeAllViews()
            rowControls.clear()
            pendingRows.clear()
            bulkSelection = null
            pendingCount = state.items.count { !it.recorded }
            fun section(recorded: Boolean, count: Int) {
                if (count == 0) return
                val header = layoutInflater.inflate(R.layout.item_recurring_section, rows, false)
                val title = header.findViewById<TextView>(R.id.rutinSectionTitle)
                val status = getString(if (recorded) R.string.rutin_recorded else R.string.rutin_pending)
                title.text = getString(R.string.rutin_section, status, count)
                ViewCompat.setAccessibilityHeading(title, true)
                if (!recorded) {
                    bulkSelection = header.findViewById<MaterialButton>(R.id.rutinSelectAll).apply {
                        isVisible = true
                        setOnHapticClickListener { model.selectAll(model.state.value?.chosen != pendingCount) }
                    }
                }
                rows.addView(header)
                for (item in state.items) if (item.recorded == recorded) addRow(state.month, item)
            }
            section(false, pendingCount)
            section(true, state.items.size - pendingCount)
        }

        private fun addRow(key: String, item: RecurringItem) {
            val row = layoutInflater.inflate(R.layout.item_recurring_expense, rows, false) as MaterialCardView
            row.isSaveFromParentEnabled = false
            val expense = item.expense
            val price = amount(expense.amount.toLong())
            val day = RecurringMonth.date(key, expense.day).takeLast(2).toInt()
            val detail = getString(R.string.rutin_date_category, expense.category, day)
            val content = row.findViewById<LinearLayout>(R.id.rutinItemContent)
            val name = row.findViewById<TextView>(R.id.rutinItemName)
            val value = row.findViewById<TextView>(R.id.rutinItemAmount)
            name.text = expense.name
            value.text = price
            row.findViewById<TextView>(R.id.rutinItemDetail).text = detail
            if (stackAmount) {
                content.orientation = LinearLayout.VERTICAL
                row.findViewById<View>(R.id.rutinItemLabels).updateLayoutParams<LinearLayout.LayoutParams> {
                    width = MATCH_PARENT
                    weight = 0f
                }
                value.updateLayoutParams<LinearLayout.LayoutParams> {
                    marginStart = 0
                    topMargin = 2.dp()
                }
            }
            val check = row.findViewById<CheckBox>(R.id.rutinCheck)
            check.isVisible = !item.recorded
            row.findViewById<View>(R.id.rutinRecordedIcon).isVisible = item.recorded
            val manage = row.findViewById<ImageButton>(R.id.rutinManage)
            manage.isVisible = item.active
            if (item.recorded) {
                ViewCompat.setScreenReaderFocusable(content, true)
            } else {
                check.contentDescription = getString(R.string.rutin_select, expense.name, price, detail)
                check.setOnHapticClickListener { model.select(item, check.isChecked) }
                content.setOnHapticClickListener { model.select(item, !model.selected(item)) }
                content.isFocusable = false
                content.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                pendingRows.add(PendingRow(item, row, check))
                rowControls.add(check)
                rowControls.add(content)
            }
            if (item.active) {
                manage.contentDescription = getString(R.string.rutin_manage, expense.name)
                manage.setOnHapticClickListener { options(it, item) }
                rowControls.add(manage)
            }
            rows.addView(row)
        }
    }

    private fun Int.dp() = (this * resources.displayMetrics.density + .5f).toInt()

    companion object {
        private const val EDITOR = "recurring.editor"
        fun newInstance(month: String) = RecurringExpensesFragment().apply {
            arguments = bundleOf(RecurringExpensesViewModel.MONTH to month)
        }
    }
}