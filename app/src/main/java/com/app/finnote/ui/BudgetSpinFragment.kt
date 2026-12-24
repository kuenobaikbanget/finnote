package com.app.finnote.ui

import android.animation.ValueAnimator
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.app.finnote.R
import com.app.finnote.model.BudgetEdit
import com.app.finnote.model.BudgetPeriod
import com.app.finnote.model.BudgetSnapshot
import com.app.finnote.model.BudgetSpin
import com.app.finnote.ui.component.BudgetReelView
import com.app.finnote.ui.haptic.AppHaptics
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.app.finnote.ui.viewmodel.BudgetSpinViewModel
import com.app.finnote.ui.viewmodel.BudgetSpinViewModel.Review
import com.app.finnote.ui.viewmodel.BudgetSpinViewModel.State
import com.app.finnote.ui.viewmodel.vmFactory
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal class BudgetSpinFragment : Fragment(R.layout.fragment_budget_spin) {
    private val model: BudgetSpinViewModel by viewModels { vmFactory }
    private var sheet: Sheet? = null
    private var helpOpen = false
    private var leaving = false
    private val locale = Locale.forLanguageTag("id-ID")
    private val number = NumberFormat.getIntegerInstance(locale)
    private val monthKey = SimpleDateFormat("yyyy-MM", Locale.US)
    private val monthName = SimpleDateFormat("MMMM", locale)
    private val monthYear = SimpleDateFormat("MMMM yyyy", locale)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        leaving = false
        helpOpen = savedInstanceState?.getBoolean(HELP_OPEN) == true
        val screen = Screen(view)
        val content = view.findViewById<View>(R.id.spinScreen)
        ViewCompat.setOnApplyWindowInsetsListener(content) { target, inset ->
            val safe = inset.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            // The activity handles horizontal cutouts and the bottom inset of wide rail layouts.
            val bottom = if (requireActivity().findViewById<View>(R.id.navigationRail) == null) safe.bottom else 0
            target.setPadding(target.paddingLeft, safe.top, target.paddingRight, bottom + dp(10))
            inset
        }
        ViewCompat.requestApplyInsets(content)
        screen.back.setOnHapticClickListener { closeScreen() }
        screen.info.setOnHapticClickListener {
            helpOpen = true
            showHelp()
        }
        ViewCompat.setAccessibilityHeading(screen.heading, true)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                model.state.collect { state ->
                    when (state) {
                        State.Loading, State.Unavailable -> screen.loading(state == State.Unavailable)
                        is State.Ready -> screen.session(state.base)
                        is State.Spinning -> screen.session(state.edit.base, state.edit, state)
                        is State.Result -> screen.session(state.edit.base, state.edit)
                        is State.Changed -> screen.session(state.previous.edit.base, state.previous.edit)
                        is State.Applied -> {
                            closeSheet()
                            parentFragmentManager.setFragmentResult(APPLIED_RESULT, Bundle().apply {
                                putString(APPLIED_MONTH, month(state.snapshot.period))
                            })
                            closeScreen()
                            return@collect
                        }
                    }
                    when (state) {
                        is State.Result -> if (state.review == Review.Closed) showHelpOrClose() else showReview(state)
                        is State.Changed -> showChanged(state)
                        else -> showHelpOrClose()
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(HELP_OPEN, helpOpen)
    }

    override fun onDestroyView() {
        closeSheet()
        super.onDestroyView()
    }

    private fun closeScreen() {
        if (leaving || parentFragmentManager.isStateSaved) return
        leaving = true
        parentFragmentManager.popBackStack()
    }

    private fun showHelpOrClose() {
        if (helpOpen) {
            if (sheet?.kind != Panel.Help) showHelp()
        } else closeSheet()
    }

    private fun showReview(result: State.Result) {
        val edit = result.edit
        val saving = result.review == Review.Saving
        val failed = result.review == Review.Failed
        val panel = obtainSheet(Panel.Review, model::dismissReview)
        panel.header(
            when {
                saving -> R.string.spin_saving_title
                failed -> R.string.spin_save_failed_title
                else -> R.string.spin_confirm_title
            },
            when {
                saving -> getString(R.string.spin_saving_body, month(edit.base.period))
                failed -> getString(R.string.spin_save_failed_body, rupiah(edit.amount))
                else -> getString(R.string.spin_confirm_body, month(edit.base.period))
            }
        )
        if (panel.body.childCount == 0) panel.body.card { change ->
            if (edit.base.limit > 0) {
                change.row(getString(R.string.spin_active), rupiah(edit.base.limit))
                change.divider()
            }
            change.row(getString(R.string.spin_new_limit), rupiah(edit.amount), valueColor = R.color.deep_teal)
        }
        panel.actions(
            when {
                saving -> R.string.spin_saving
                failed -> R.string.spin_retry_save
                else -> R.string.spin_apply
            }, R.string.spin_back_to_result, saving, apply = model::applyResult
        )
        panel.show()
    }

    private fun showChanged(state: State.Changed) {
        val panel = obtainSheet(Panel.Changed, model::load)
        val latest = state.latest
        panel.header(R.string.spin_changed_title, getString(R.string.spin_changed_body))
        if (panel.body.childCount == 0) panel.body.card { values ->
            values.row(getString(R.string.spin_active), rupiah(latest.limit))
            values.divider()
            values.row(getString(R.string.spin_spent), rupiah(latest.expense))
        }
        panel.actions(R.string.spin_retry_load, R.string.spin_dashboard, apply = model::load, cancel = ::closeScreen)
        panel.show()
    }

    private fun showHelp() {
        val panel = obtainSheet(Panel.Help) { helpOpen = false }
        panel.header(R.string.spin_help_title, getString(R.string.spin_help_description))
        if (panel.body.childCount == 0) {
            panel.body.explanation(R.string.spin_help_options, R.string.spin_help_options_body)
            panel.body.divider()
            panel.body.explanation(R.string.spin_help_choice, R.string.spin_help_choice_body)
        }
        panel.actions(R.string.spin_help_done, apply = { panel.dialog.dismiss() })
        panel.show()
    }

    private fun obtainSheet(kind: Panel, onDismiss: () -> Unit): Sheet {
        sheet?.let { if (it.kind == kind) return it }
        closeSheet()
        return Sheet(kind, onDismiss).also { sheet = it }
    }

    private fun closeSheet() {
        sheet?.dialog?.let {
            it.setOnDismissListener(null)
            it.dismiss()
        }
        sheet = null
    }

    private inner class Sheet(val kind: Panel, onDismiss: () -> Unit) {
        private val content = layoutInflater.inflate(R.layout.view_budget_spin_sheet, null)
        val body = content.findViewById<LinearLayout>(R.id.spinSheetBody)
        private val heading = content.findViewById<TextView>(R.id.spinSheetHeading)
        private val description = content.findViewById<TextView>(R.id.spinSheetDescription)
        private val primary = content.findViewById<MaterialButton>(R.id.spinSheetPrimary)
        private val secondary = content.findViewById<MaterialButton>(R.id.spinSheetSecondary)
        val dialog = BottomSheetDialog(requireContext(), R.style.ThemeOverlay_FinNote_SpinSheet).apply {
            setContentView(content)
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            setOnDismissListener {
                if (sheet === this@Sheet) {
                    sheet = null
                    onDismiss()
                }
            }
        }

        fun show() {
            if (!dialog.isShowing) dialog.show()
        }

        fun header(@StringRes title: Int, message: String) {
            heading.setText(title)
            ViewCompat.setAccessibilityHeading(heading, true)
            ViewCompat.setAccessibilityPaneTitle(content, heading.text)
            description.text = message
        }

        fun actions(@StringRes action: Int, @StringRes alternative: Int = 0, saving: Boolean = false,
                    apply: () -> Unit, cancel: () -> Unit = { dialog.dismiss() }) {
            dialog.setCancelable(!saving)
            dialog.behavior.isDraggable = !saving
            primary.setText(action)
            primary.isEnabled = !saving
            primary.alpha = if (saving) 0.62f else 1f
            primary.setOnHapticClickListener(HapticEvent.PrimaryAction) { apply() }
            secondary.isVisible = alternative != 0 && !saving
            if (alternative != 0) secondary.setText(alternative)
            secondary.setOnHapticClickListener { cancel() }
        }
    }

    private inner class Screen(root: View) {
        val back = root.findViewById<ImageButton>(R.id.spinBack)
        val info = root.findViewById<ImageButton>(R.id.spinInfo)
        val heading = root.findViewById<TextView>(R.id.spinHeading)
        private val description = root.findViewById<TextView>(R.id.spinDescription)
        private val machineTitle = root.findViewById<TextView>(R.id.spinMachineTitle)
        private val machineStatus = root.findViewById<TextView>(R.id.spinMachineStatus)
        private val machine = root.findViewById<View>(R.id.spinMachine)
        private val reels = root.findViewById<BudgetReelView>(R.id.spinReels)
        private val active = root.findViewById<LinearLayout>(R.id.spinActive)
        private val details = root.findViewById<LinearLayout>(R.id.spinDetails)
        private val actionNote = root.findViewById<TextView>(R.id.spinActionNote)
        private val primary = root.findViewById<MaterialButton>(R.id.spinPrimary)
        private val secondary = root.findViewById<MaterialButton>(R.id.spinSecondary)
        private var lastBase: BudgetSnapshot? = null
        private var lastEdit: BudgetEdit? = null
        private var wasSpinning = false

        fun loading(failed: Boolean) {
            lastBase = null
            heading.setText(if (failed) R.string.spin_load_failed else R.string.spin_loading)
            description.isVisible = false
            active.isVisible = false
            machine.isVisible = false
            details.isVisible = false
            actionNote.isVisible = false
            primary.isVisible = failed
            primary.isEnabled = failed
            primary.alpha = 1f
            primary.setIconResource(0)
            primary.setText(R.string.spin_retry_load)
            primary.setOnHapticClickListener { model.load() }
            secondary.isVisible = failed
            secondary.setText(R.string.spin_dashboard)
            secondary.setOnHapticClickListener { closeScreen() }
        }

        fun session(base: BudgetSnapshot, edit: BudgetEdit? = null, spinning: State.Spinning? = null) {
            val moving = spinning != null
            if (lastBase == base && lastEdit == edit && wasSpinning == moving) return
            val justFinished = wasSpinning && edit != null && !moving
            lastBase = base
            lastEdit = edit
            wasSpinning = moving
            val missing = base.limit <= 0
            val result = edit != null && !moving
            machine.isVisible = true
            details.isVisible = true
            description.isVisible = true
            info.isEnabled = !moving
            active.isVisible = !missing
            active.removeAllViews()
            if (!missing) active.card(10) { it.row(getString(R.string.spin_active), rupiah(base.limit), compact = true) }
            machineTitle.setText(if (result) R.string.spin_simulated_budget else R.string.spin_simulation)
            machineStatus.contentDescription = if (result) getString(R.string.spin_result_amount, rupiah(edit!!.amount)) else null
            heading.setText(when {
                moving -> R.string.spin_running_title
                result -> R.string.spin_result_title
                missing -> R.string.spin_missing_title
                else -> R.string.spin_ready_title
            })
            description.text = when {
                moving -> getString(R.string.spin_running_description)
                result -> getString(R.string.spin_result_description, month(base.period))
                missing -> getString(R.string.spin_missing_description, monthYear(base.period))
                else -> getString(R.string.spin_ready_description, monthYear(base.period))
            }
            machineStatus.setText(when {
                moving -> R.string.spin_running_status
                result -> R.string.spin_result_status
                else -> R.string.spin_ready_status
            })

            details.animate().cancel()
            details.alpha = 1f
            details.removeAllViews()
            when {
                result -> {
                    val amount = edit!!.amount
                    val days = base.period.daysLeft
                    val remainder = amount.toLong() - base.expense
                    if (!missing) {
                        val delta = amount.toLong() - base.limit
                        val sign = when {
                            delta > 0 -> "+"
                            delta < 0 -> "−"
                            else -> ""
                        }
                        details.row(getString(R.string.spin_impact), sign + rupiah(kotlin.math.abs(delta)), labelStrong = true,
                            valueColor = when {
                                delta > 0 -> R.color.chart_income_green
                                delta < 0 -> R.color.expense_coral_accessible
                                else -> R.color.black
                            },
                            badge = when {
                                delta > 0 -> R.color.income_tint
                                delta < 0 -> R.color.expense_tint
                                else -> null
                            })
                    }
                    details.row(getString(R.string.spin_remaining), rupiah(remainder))
                    details.divider()
                    details.row(getString(R.string.spin_average, days), daily(remainder, days))
                    if (!missing) details.addView(label(getString(R.string.spin_previous_average,
                        rupiah(BudgetSpin.daily(base.limit - base.expense, days))), 12, R.color.text_muted_accessible))
                }
                else -> {
                    details.addView(label(getString(R.string.spin_context), 16, R.color.black, true))
                    details.row(getString(R.string.spin_spent), rupiah(base.expense))
                    details.divider()
                    details.row(getString(R.string.spin_time_left), getString(R.string.spin_days, base.period.daysLeft))
                    if (!moving) details.note(getString(R.string.spin_note_title), getString(R.string.spin_note_body), 10)
                }
            }
            primary.isVisible = true
            primary.isEnabled = !moving
            primary.alpha = if (moving) 0.68f else 1f
            primary.setIconResource(if (result) R.drawable.ic_check else R.drawable.ic_budget_spin)
            primary.text = when {
                moving -> getString(R.string.spin_running_action)
                result -> getString(R.string.spin_review)
                else -> getString(R.string.spin_action)
            }
            primary.setOnHapticClickListener(HapticEvent.PrimaryAction) {
                if (result) model.review() else {
                    if (animationsEnabled()) {
                        primary.animate().scaleX(0.97f).scaleY(0.97f).translationY(dp(1).toFloat())
                            .setDuration(45).withEndAction {
                                primary.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(45).start()
                            }.start()
                    }
                    model.spin()
                }
            }
            secondary.isVisible = result
            secondary.setIconResource(R.drawable.ic_budget_spin)
            secondary.setText(R.string.spin_again)
            secondary.setOnHapticClickListener { model.spin() }
            actionNote.isVisible = !result
            actionNote.text = if (moving && !missing) getString(R.string.spin_running_note, rupiah(base.limit))
                else getString(R.string.spin_period_note, monthYear(base.period))

            if (spinning != null) {
                val announce = {
                    model.finishSpin(spinning)
                    if (isResumed && reels.hasWindowFocus()) {
                        if (reels.isVisibleForFeedback) AppHaptics.perform(reels, HapticEvent.ReelResult)
                        reels.announceForAccessibility(getString(R.string.spin_result_amount, rupiah(spinning.edit.amount)))
                    }
                }
                if (animationsEnabled()) reels.spinTo(spinning.edit.amount, announce) else announce()
            } else {
                reels.show(edit?.amount ?: base.limit, result)
                if (justFinished && animationsEnabled()) {
                    details.alpha = 0f
                    details.animate().alpha(1f).setDuration(160L).start()
                }
            }
        }
    }

    private fun LinearLayout.card(radius: Int = 12, margin: Int = 0, populate: (LinearLayout) -> Unit) {
        val group = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(R.color.spin_tint, radius)
            setPadding(dp(12), dp(2), dp(12), dp(2))
        }
        addView(group, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(margin) })
        populate(group)
    }

    private fun LinearLayout.row(label: String, value: String, compact: Boolean = false, labelStrong: Boolean = false,
                                 valueColor: Int = R.color.black, badge: Int? = null) {
        val line = LinearLayout(context).apply {
            setBaselineAligned(false)
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(if (compact) 38 else 36)
            setPadding(0, dp(6), 0, dp(6))
        }
        line.addView(label(label, if (labelStrong) 16 else 13,
            if (labelStrong) R.color.black else R.color.text_muted_accessible, labelStrong || compact),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        val amountView = label(value, if (badge != null) 12 else 14, valueColor, true).apply {
            gravity = Gravity.END
            maxWidth = dp(200)
            if (badge != null) {
                background = rounded(badge, 8)
                setPadding(dp(8), dp(5), dp(8), dp(5))
            }
        }
        line.addView(amountView, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        addView(line, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun LinearLayout.divider() = addView(View(context).apply {
        setBackgroundColor(color(R.color.divider_mist))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LinearLayout.LayoutParams(MATCH_PARENT, dp(1)))

    private fun LinearLayout.note(title: String, text: String, margin: Int = 0) = card(14, margin) {
        it.setPadding(dp(12), dp(10), dp(12), dp(10))
        it.addView(label(title, 14, R.color.black, true))
        it.addView(label(text, 13, R.color.text_muted_accessible).apply { setPadding(0, dp(3), 0, 0) })
    }

    private fun LinearLayout.explanation(@StringRes title: Int, @StringRes message: Int) {
        addView(label(getString(title), 14, R.color.black, true).apply { setPadding(0, dp(10), 0, dp(3)) })
        addView(label(getString(message), 13, R.color.text_muted_accessible).apply { setPadding(0, 0, 0, dp(10)) })
    }

    private fun label(text: String, size: Int, color: Int, strong: Boolean = false) =
        TextView(requireContext()).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color(color))
            if (strong) typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.inter_medium)
        }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color(color))
        cornerRadius = dp(radius).toFloat()
    }

    private fun daily(remaining: Long, days: Int) = getString(R.string.spin_per_day, rupiah(BudgetSpin.daily(remaining, days)))
    private fun rupiah(amount: Number) = getString(R.string.spin_currency) + number.format(amount)
    private fun month(period: BudgetPeriod) = monthName.format(checkNotNull(monthKey.parse(period.key)))
    private fun monthYear(period: BudgetPeriod) = monthYear.format(checkNotNull(monthKey.parse(period.key)))
    private fun color(id: Int) = ContextCompat.getColor(requireContext(), id)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun animationsEnabled() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ValueAnimator.areAnimatorsEnabled()
        else Settings.Global.getFloat(requireContext().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

    private enum class Panel { Help, Review, Changed }

    companion object {
        const val APPLIED_RESULT = "budget_spin_applied"
        const val APPLIED_MONTH = "budget_spin_month"
        private const val HELP_OPEN = "budget_spin_help_open"
    }
}
