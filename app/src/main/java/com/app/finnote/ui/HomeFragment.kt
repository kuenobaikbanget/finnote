package com.app.finnote.ui

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.ImageView
import com.google.android.material.imageview.ShapeableImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnPreDraw
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.app.finnote.MainActivity
import com.app.finnote.R
import com.app.finnote.ui.component.PocketGaugeMath
import com.app.finnote.ui.component.PocketGaugeView
import com.app.finnote.ui.component.PocketMiniView
import com.app.finnote.model.Transaction
import com.app.finnote.ui.component.JejakJajanAggregation
import com.app.finnote.ui.component.JejakJajanView
import com.app.finnote.ui.component.PocketState
import com.app.finnote.ui.component.TopBarEffects
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.app.finnote.ui.viewmodel.HomeViewModel
import com.app.finnote.ui.viewmodel.vmFactory
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class HomeFragment : Fragment() {
    private var jejakJajanView: JejakJajanView? = null
    private var jejakAnchorDateKey: String = ""
    private var jejakPeriodOffset: Int = 0
    private var jejakSelectedDateKey: String = ""
    private var lastSystemTodayKey: String = ""
    private var currentTransactions: List<Transaction> = emptyList()
    private var hasBoundHomeData = false
    private val viewModel: HomeViewModel by viewModels { vmFactory }
    private var openingBudgetSpin = false
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        openingBudgetSpin = false
        bindRecurringShortcut(view.findViewById(R.id.homeRecurringEntry)) { viewModel.getCurrentMonthKey() }
        view.findViewById<View>(R.id.btnBudgetSpin).setOnHapticClickListener { openBudgetSpin() }
        parentFragmentManager.setFragmentResultListener(BudgetSpinFragment.APPLIED_RESULT, viewLifecycleOwner) { _, result ->
            val month = result.getString(BudgetSpinFragment.APPLIED_MONTH) ?: return@setFragmentResultListener
            view.doOnPreDraw {
                if (!isResumed) return@doOnPreDraw
                Snackbar.make(view, getString(R.string.spin_applied, month), Snackbar.LENGTH_SHORT).apply {
                    requireActivity().findViewById<View>(R.id.customBottomNav)?.takeIf(View::isShown)?.let { anchorView = it }
                }.show()
            }
        }

        val tvWelcome = view.findViewById<TextView>(R.id.tvWelcome)
        val ivHomeProfile = view.findViewById<ShapeableImageView>(R.id.ivHomeProfile)
        val btnHomeProfile = view.findViewById<View>(R.id.btnHomeProfile)
        val btnHomeTransactions = view.findViewById<View>(R.id.btnHomeTransactions)
        applyHomeInsets(view)
        setupStickyHeaderMotion(view)

        val todayKey = JejakJajanAggregation.createIsoDateFormat().format(Calendar.getInstance().time)
        lastSystemTodayKey = todayKey

        if (savedInstanceState != null) {
            val savedAnchor = savedInstanceState.getString(KEY_JEJAK_ANCHOR_DATE)
            val savedOffset = savedInstanceState.getInt(KEY_JEJAK_PERIOD_OFFSET, 0)
            val savedSelected = savedInstanceState.getString(KEY_JEJAK_SELECTED_DATE)

            if (JejakJajanAggregation.isValidIsoDate(savedAnchor) && savedOffset <= 0) {
                val cal = parseIsoDate(savedAnchor!!)
                val period = JejakJajanAggregation.aggregatePeriod(emptyList(), cal, savedOffset)
                if (period.days.any { it.dateKey == savedSelected }) {
                    jejakAnchorDateKey = savedAnchor
                    jejakPeriodOffset = savedOffset
                    jejakSelectedDateKey = savedSelected!!
                } else {
                    resetJejakToToday(todayKey)
                }
            } else {
                resetJejakToToday(todayKey)
            }
        } else {
            resetJejakToToday(todayKey)
        }

        jejakJajanView = view.findViewById(R.id.containerJejakJajan)
        jejakJajanView?.setFragmentManager(parentFragmentManager, this)
        jejakJajanView?.listener = object : JejakJajanView.Listener {
            override fun onPeriodChangeRequested(newOffset: Int) {
                val clampedOffset = newOffset.coerceAtMost(0)
                if (clampedOffset == 0) {
                    jejakAnchorDateKey = lastSystemTodayKey
                }
                jejakPeriodOffset = clampedOffset
                val anchorCal = parseIsoDate(jejakAnchorDateKey)
                val period = JejakJajanAggregation.aggregatePeriod(currentTransactions, anchorCal, jejakPeriodOffset)
                jejakSelectedDateKey = period.days.last().dateKey
                updateJejakJajan()
            }

            override fun onDaySelected(dateKey: String) {
                jejakSelectedDateKey = dateKey
                updateJejakJajan()
            }
        }

        btnHomeProfile.setOnHapticClickListener {
            (requireActivity() as? MainActivity)?.openProfile()
        }
        val openAllTransactions = {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, AllTransactionsFragment())
                .addToBackStack(null)
                .commit()
            Unit
        }
        btnHomeTransactions.setOnHapticClickListener { openAllTransactions() }
        view.findViewById<View>(R.id.layoutFlow).setOnHapticClickListener { openAllTransactions() }


        val monthKey = viewModel.getCurrentMonthKey()
        tvWelcome.text = formatMonthYear(monthKey)
        bindAvatar(ivHomeProfile)
        val swipeRefresh = view.findViewById<SwipeRefreshLayout>(R.id.swipeRefresh)
        
        // Sesuaikan warna spinner SwipeRefreshLayout dengan palet aplikasi
        swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(requireContext(), R.color.action_green_accessible),
            ContextCompat.getColor(requireContext(), R.color.deep_teal),
            ContextCompat.getColor(requireContext(), R.color.darker_green)
        )
        swipeRefresh.setProgressBackgroundColorSchemeColor(
            ContextCompat.getColor(requireContext(), R.color.white)
        )
        
        viewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            swipeRefresh.isRefreshing = isLoading
        }
        
        swipeRefresh.setOnRefreshListener {
            viewModel.loadHomeData(viewModel.getCurrentMonthKey())
            bindRecurringSummary(view)
        }

        viewModel.summary.observe(viewLifecycleOwner) { summary ->
            if (summary.month == viewModel.getCurrentMonthKey()) {
                bindHomeData(view, summary.income.toInt(), summary.expense, summary.limit.toInt())
            }
        }
        viewModel.transactions.observe(viewLifecycleOwner) { txList ->
            currentTransactions = txList
            updateJejakJajan()
        }
        viewModel.loadHomeData(monthKey)
    }


    private fun bindAvatar(iv: ShapeableImageView) {
        val uri = viewModel.getAvatarUri()
        if (uri != null) {
            try { iv.setImageURI(Uri.parse(uri)) } catch (_: Exception) {
                iv.setImageResource(R.drawable.ic_photo_profile_round)
            }
        } else {
            iv.setImageResource(R.drawable.ic_photo_profile_round)
        }
    }

    private fun applyHomeInsets(view: View) {
        val homeContent = view.findViewById<View>(R.id.homeContent)
        val layoutLogo = view.findViewById<View>(R.id.layoutLogo)
        val swipeRefresh = view.findViewById<SwipeRefreshLayout>(R.id.swipeRefresh)
        TopBarEffects.applyPinnedHeaderInsets(
            header = layoutLogo,
            scrollContent = homeContent,
            headerHeightDp = STICKY_HEADER_HEIGHT_DP
        ) { statusTop ->
            swipeRefresh.setProgressViewOffset(
                false,
                statusTop,
                statusTop + STICKY_HEADER_HEIGHT_DP.dpToPx() + 24.dpToPx()
            )
        }
    }

    private fun setupStickyHeaderMotion(view: View) {
        val homeScrollView = view.findViewById<NestedScrollView>(R.id.homeScrollView)
        val layoutLogo = view.findViewById<View>(R.id.layoutLogo)
        val headerContent = view.findViewById<View>(R.id.headerContent)
        val cardTopLeftPill = view.findViewById<MaterialCardView>(R.id.cardTopLeftPill)
        val ivHomeLogo = view.findViewById<ImageView>(R.id.ivHomeLogo)
        val tvHomeLogoTitle = view.findViewById<TextView>(R.id.tvHomeLogoTitle)
        val pocketGauge = view.findViewById<View>(R.id.pocketGauge)
        val layoutHomeMini = view.findViewById<MaterialCardView>(R.id.layoutHomeMini)
        val miniContent = (layoutHomeMini as ViewGroup).getChildAt(0)

        val compactRangePx = STICKY_HEADER_COMPACT_SCROLL_RANGE_DP.dpToPx().toFloat()
        val miniEnterOffsetPx = 8.dpToPx().toFloat()
        val titleYieldTranslationPx = 6.dpToPx().toFloat()
        val titleMargins = tvHomeLogoTitle.layoutParams as ViewGroup.MarginLayoutParams
        val titleMarginStart = titleMargins.marginStart
        val titleMarginEnd = titleMargins.marginEnd
        tvHomeLogoTitle.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val titleFullWidth = tvHomeLogoTitle.measuredWidth

        layoutHomeMini.setOnHapticClickListener {
            if (areSystemAnimatorsEnabled()) {
                homeScrollView.smoothScrollTo(0, 0)
            } else {
                homeScrollView.scrollTo(0, 0)
            }
        }
        layoutHomeMini.isClickable = false
        layoutHomeMini.isFocusable = false
        layoutHomeMini.translationY = miniEnterOffsetPx
        layoutHomeMini.scaleX = MINI_COLLAPSED_SCALE
        layoutHomeMini.scaleY = MINI_COLLAPSED_SCALE

        var showingMini = false
        var miniAnimator: ValueAnimator? = null
        var titleAnimator: ValueAnimator? = null

        layoutLogo.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                miniAnimator?.cancel()
                titleAnimator?.cancel()
                miniAnimator = null
                titleAnimator = null
            }
        })

        fun applyTitleMetrics(width: Int, marginStart: Int, marginEnd: Int) {
            val lp = tvHomeLogoTitle.layoutParams as ViewGroup.MarginLayoutParams
            if (lp.width != width || lp.marginStart != marginStart || lp.marginEnd != marginEnd) {
                lp.width = width
                lp.marginStart = marginStart
                lp.marginEnd = marginEnd
                tvHomeLogoTitle.layoutParams = lp
            }
        }

        fun transitionMiniPill(show: Boolean) {
            if (showingMini == show) return
            showingMini = show
            miniAnimator?.cancel()
            titleAnimator?.cancel()

            layoutHomeMini.isClickable = show
            layoutHomeMini.isFocusable = show

            if (!areSystemAnimatorsEnabled()) {
                layoutHomeMini.alpha = if (show) 1f else 0f
                layoutHomeMini.translationY = 0f
                layoutHomeMini.scaleX = 1f
                layoutHomeMini.scaleY = 1f
                miniContent?.alpha = 1f
                tvHomeLogoTitle.visibility = if (show) View.GONE else View.VISIBLE
                tvHomeLogoTitle.alpha = if (show) 0f else 1f
                tvHomeLogoTitle.translationX = 0f
                applyTitleMetrics(ViewGroup.LayoutParams.WRAP_CONTENT, titleMarginStart, titleMarginEnd)
                return
            }

            val fromMiniAlpha = layoutHomeMini.alpha
            val fromMiniY = layoutHomeMini.translationY
            val fromMiniScale = layoutHomeMini.scaleX
            val fromTitleAlpha = tvHomeLogoTitle.alpha
            val fromTitleX = tvHomeLogoTitle.translationX
            val lp = tvHomeLogoTitle.layoutParams as ViewGroup.MarginLayoutParams
            val fromTitleWidth = if (tvHomeLogoTitle.visibility == View.VISIBLE) {
                if (lp.width >= 0) lp.width else tvHomeLogoTitle.width.takeIf { it > 0 } ?: titleFullWidth
            } else {
                0
            }
            val fromMarginStart = lp.marginStart
            val fromMarginEnd = lp.marginEnd

            if (show) {
                // Collapse wordmark inside left pill so [F FinNote] morphs into circular [F].
                titleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = TITLE_EXIT_MS
                    interpolator = TopBarEffects.FAST_EXIT
                    addUpdateListener { anim ->
                        val t = anim.animatedValue as Float
                        tvHomeLogoTitle.alpha = lerp(fromTitleAlpha, 0f, TopBarEffects.smoothRange(t, 0f, 0.65f))
                        tvHomeLogoTitle.translationX = lerp(fromTitleX, -titleYieldTranslationPx, t)
                        applyTitleMetrics(
                            width = lerp(fromTitleWidth.toFloat(), 0f, t).toInt(),
                            marginStart = lerp(fromMarginStart.toFloat(), 0f, t).toInt(),
                            marginEnd = lerp(fromMarginEnd.toFloat(), 0f, t).toInt()
                        )
                    }
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            if (showingMini) tvHomeLogoTitle.visibility = View.GONE
                        }
                    })
                    start()
                }
                miniAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = MINI_ENTER_MS
                    interpolator = TopBarEffects.EMPHASIZED_DECEL
                    addUpdateListener { anim ->
                        val t = anim.animatedValue as Float
                        layoutHomeMini.alpha = lerp(fromMiniAlpha, 1f, TopBarEffects.smoothRange(t, 0f, 0.55f))
                        layoutHomeMini.translationY = lerp(fromMiniY, 0f, t)
                        val s = lerp(fromMiniScale, 1f, t)
                        layoutHomeMini.scaleX = s
                        layoutHomeMini.scaleY = s
                        miniContent?.alpha = TopBarEffects.smoothRange(t, 0.16f, 0.78f)
                    }
                    start()
                }
            } else {
                miniAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = MINI_EXIT_MS
                    interpolator = TopBarEffects.FAST_EXIT
                    addUpdateListener { anim ->
                        val t = anim.animatedValue as Float
                        layoutHomeMini.alpha = lerp(fromMiniAlpha, 0f, t)
                        layoutHomeMini.translationY = lerp(fromMiniY, miniEnterOffsetPx, t)
                        val s = lerp(fromMiniScale, MINI_COLLAPSED_SCALE, t)
                        layoutHomeMini.scaleX = s
                        layoutHomeMini.scaleY = s
                        miniContent?.alpha = 1f - t
                    }
                    start()
                }
                tvHomeLogoTitle.visibility = View.VISIBLE
                titleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = TITLE_ENTER_MS
                    interpolator = TopBarEffects.EMPHASIZED_DECEL
                    addUpdateListener { anim ->
                        val t = anim.animatedValue as Float
                        tvHomeLogoTitle.alpha = lerp(fromTitleAlpha, 1f, TopBarEffects.smoothRange(t, 0.25f, 1f))
                        tvHomeLogoTitle.translationX = lerp(fromTitleX, 0f, t)
                        applyTitleMetrics(
                            width = lerp(fromTitleWidth.toFloat(), titleFullWidth.toFloat(), t).toInt(),
                            marginStart = lerp(fromMarginStart.toFloat(), titleMarginStart.toFloat(), t).toInt(),
                            marginEnd = lerp(fromMarginEnd.toFloat(), titleMarginEnd.toFloat(), t).toInt()
                        )
                    }
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            if (!showingMini) {
                                applyTitleMetrics(ViewGroup.LayoutParams.WRAP_CONTENT, titleMarginStart, titleMarginEnd)
                            }
                        }
                    })
                    start()
                }
            }
        }

        TopBarEffects.bindFloatingHeaderOnScroll(
            scrollView = homeScrollView,
            headerContent = headerContent,
            leftPill = cardTopLeftPill
        ) { scrollY ->
            if (areSystemAnimatorsEnabled()) {
                val progress = (scrollY / compactRangePx).coerceIn(0f, 1f)
                val easedProgress = 1f - ((1f - progress) * (1f - progress))
                val logoScale = lerp(1f, 0.92f, easedProgress)
                ivHomeLogo.scaleX = logoScale
                ivHomeLogo.scaleY = logoScale
            } else {
                ivHomeLogo.scaleX = 1f
                ivHomeLogo.scaleY = 1f
            }

            if (pocketGauge.height > 0) {
                val miniTriggerY = pocketGauge.top + (pocketGauge.height * MINI_ANCHOR_FRACTION).toInt() -
                    layoutLogo.height
                transitionMiniPill(scrollY >= miniTriggerY)
            }
        }
    }


    private fun lerp(start: Float, end: Float, progress: Float): Float {
        return start + ((end - start) * progress)
    }

    private fun bindHomeData(view: View, monthlyIncome: Int, expense: Long, monthlyLimit: Int) {
        val monthlyExpense = expense.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        val gauge = view.findViewById<PocketGaugeView>(R.id.pocketGauge)
        val pocketMini = view.findViewById<PocketMiniView>(R.id.pocketMini)
        val tvMiniAmount = view.findViewById<TextView>(R.id.tvHomeMiniAmount)
        val tvStatus = view.findViewById<TextView>(R.id.tvBudgetStatus)
        val tvAllowance = view.findViewById<TextView>(R.id.tvBudgetAllowance)
        val tvBudgetEdit = view.findViewById<TextView>(R.id.tvBudgetEdit)
        tvBudgetEdit.setText(if (monthlyLimit > 0) R.string.spin_see_budget else R.string.pocket_edit_limit)
        val remaining = (monthlyLimit - monthlyExpense).coerceAtLeast(0)
        val overBy = if (monthlyLimit > 0) (monthlyExpense - monthlyLimit).coerceAtLeast(0) else 0
        val state = PocketGaugeMath.stateOf(remaining, monthlyLimit, monthlyExpense)
        val level = PocketGaugeMath.level(remaining, monthlyLimit)


        val formattedIncome = currencyFormatter.format(monthlyIncome)
        val formattedExpense = currencyFormatter.format(expense)
        view.findViewById<TextView>(R.id.tvIncome).text = formattedIncome
        view.findViewById<TextView>(R.id.tvExpense).text = formattedExpense
        view.findViewById<View>(R.id.layoutFlow).contentDescription = getString(
            R.string.home_flow_desc,
            formattedIncome,
            formattedExpense
        )
        view.findViewById<TextView>(R.id.tvMonthlyActivityTitle).visibility = View.GONE

        gauge.bind(remaining, monthlyLimit, monthlyExpense, animate = areSystemAnimatorsEnabled())
        pocketMini.setLevel(level)
        tvMiniAmount.text = if (overBy > 0) {
            getString(R.string.pocket_mini_over, PocketGaugeMath.compactRupiah(overBy))
        } else {
            PocketGaugeMath.compactRupiah(remaining)
        }

        tvStatus.setText(
            when (state) {
                PocketState.Roomy -> R.string.pocket_state_roomy
                PocketState.Thin -> R.string.pocket_state_thin
                PocketState.Low -> R.string.pocket_state_low
                PocketState.AtLimit -> R.string.pocket_state_limit
                PocketState.Over -> R.string.pocket_state_over
                PocketState.Unset -> R.string.pocket_state_unset
            }
        )
        val statusTint = when (state) {
            PocketState.Roomy -> R.color.status_safe_tint
            PocketState.Thin -> R.color.status_caution_tint
            PocketState.Low, PocketState.AtLimit, PocketState.Over -> R.color.status_exceeded_tint
            PocketState.Unset -> R.color.status_safe_tint
        }
        tvStatus.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), statusTint))

        tvAllowance.text = when {
            state == PocketState.Unset -> getString(R.string.pocket_allowance_unset)
            overBy > 0 -> getString(R.string.pocket_allowance_over, currencyFormatter.format(overBy))
            remaining <= 0 -> getString(R.string.pocket_allowance_none)
            else -> {
                val calendar = Calendar.getInstance()
                val daysLeft = PocketGaugeMath.daysLeftInMonth(
                    calendar.get(Calendar.DAY_OF_MONTH),
                    calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
                )
                getString(
                    R.string.pocket_allowance_format,
                    PocketGaugeMath.compactRupiah(PocketGaugeMath.dailyAllowance(remaining, daysLeft))
                )
            }
        }

        tvBudgetEdit.setOnHapticClickListener {
            if (monthlyLimit == 0) openBudgetSpin()
            else MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.spin_active)
                .setMessage(currencyFormatter.format(monthlyLimit))
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }

    private fun openBudgetSpin() {
        if (openingBudgetSpin || parentFragmentManager.isStateSaved) return
        openingBudgetSpin = true
        parentFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.fragmentContainer, BudgetSpinFragment())
            .addToBackStack(null)
            .commit()
    }

    private fun areSystemAnimatorsEnabled(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ValueAnimator.areAnimatorsEnabled()
        } else {
            android.provider.Settings.Global.getFloat(
                requireContext().contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
            ) != 0f
        }
    }

    private val currencyFormatter: NumberFormat by lazy {
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID")).apply {
            maximumFractionDigits = 0
        }
    }

    private fun formatMonthYear(monthKey: String): String {
        return try {
            val parsedMonth = monthKeyFormat.parse(monthKey)
            if (parsedMonth != null) {
                monthYearFormat.format(parsedMonth)
            } else {
                monthKey
            }
        } catch (_: Exception) {
            monthKey
        }
    }

    private fun Int.dpToPx(): Int {
        return (this * resources.displayMetrics.density).toInt()
    }

    private fun bindRecurringSummary(view: View) {
        val month = viewModel.getCurrentMonthKey()
        val entry = view.findViewById<View>(R.id.homeRecurringEntry)
        val title = entry.findViewById<TextView>(R.id.recurringEntryTitle)
        val status = entry.findViewById<TextView>(R.id.recurringEntryStatus)
        viewLifecycleOwner.lifecycleScope.launch {
            val items = try {
                viewModel.recurringItems(month)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The shortcut still opens the review screen, which can retry the read.
                title.setText(R.string.recurring_entry_name)
                status.setText(R.string.recurring_entry_open)
                status.visibility = View.VISIBLE
                return@launch
            }
            if (items.isEmpty()) {
                title.setText(R.string.recurring_entry_setup)
                status.visibility = View.GONE
            } else {
                var pendingCount = 0
                var pendingAmount = 0L
                for (item in items) if (!item.recorded) {
                    pendingCount++
                    pendingAmount += item.expense.amount
                }
                title.text = getString(R.string.recurring_entry_month, formatMonthYear(month))
                status.text = if (pendingCount == 0) getString(R.string.recurring_entry_done)
                    else getString(R.string.recurring_entry_pending, pendingCount, currencyFormatter.format(pendingAmount))
                status.visibility = View.VISIBLE
            }
        }
    }

    override fun onResume() {
        super.onResume()
        bindRecurringSummary(requireView())
        val currentTodayKey = JejakJajanAggregation.createIsoDateFormat().format(Calendar.getInstance().time)
        if (currentTodayKey != lastSystemTodayKey) {
            lastSystemTodayKey = currentTodayKey
            if (jejakPeriodOffset == 0) {
                resetJejakToToday(currentTodayKey)
                updateJejakJajan()
            }
        }
        if (hasBoundHomeData) {
            view?.findViewById<TextView>(R.id.tvWelcome)?.text = formatMonthYear(viewModel.getCurrentMonthKey())
            viewModel.loadHomeData(viewModel.getCurrentMonthKey())
        } else {
            hasBoundHomeData = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_JEJAK_ANCHOR_DATE, jejakAnchorDateKey)
        outState.putInt(KEY_JEJAK_PERIOD_OFFSET, jejakPeriodOffset)
        outState.putString(KEY_JEJAK_SELECTED_DATE, jejakSelectedDateKey)
    }

    private fun resetJejakToToday(todayKey: String) {
        jejakAnchorDateKey = todayKey
        jejakPeriodOffset = 0
        jejakSelectedDateKey = todayKey
    }

    private fun parseIsoDate(dateKey: String): Calendar {
        val cal = Calendar.getInstance()
        try {
            val parsed = JejakJajanAggregation.createIsoDateFormat().parse(dateKey)
            if (parsed != null) cal.time = parsed
        } catch (_: Exception) { }
        return JejakJajanAggregation.normalizeCalendar(cal)
    }

    private fun updateJejakJajan() {
        val anchorCal = parseIsoDate(jejakAnchorDateKey)
        val period = JejakJajanAggregation.aggregatePeriod(
            transactions = currentTransactions,
            referenceDate = anchorCal,
            periodOffset = jejakPeriodOffset
        )

        jejakSelectedDateKey = JejakJajanAggregation.resolveSelectedDate(period, jejakSelectedDateKey)
        jejakJajanView?.bind(period, jejakSelectedDateKey)
    }
    companion object {
        private const val STICKY_HEADER_HEIGHT_DP = TopBarEffects.HEADER_HEIGHT_DP
        private const val STICKY_HEADER_COMPACT_SCROLL_RANGE_DP = 96
        private const val MINI_ANCHOR_FRACTION = 0.42f
        private const val MINI_COLLAPSED_SCALE = 0.92f
        private const val MINI_ENTER_MS = 280L
        private const val MINI_EXIT_MS = 180L
        private const val TITLE_ENTER_MS = 240L
        private const val TITLE_EXIT_MS = 140L
        private const val KEY_JEJAK_ANCHOR_DATE = "key_jejak_anchor_date"
        private const val KEY_JEJAK_PERIOD_OFFSET = "key_jejak_period_offset"
        private const val KEY_JEJAK_SELECTED_DATE = "key_jejak_selected_date"
        // SimpleDateFormat isn't thread-safe, but all uses are on the main thread.
        private val monthKeyFormat = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US)
        private val monthYearFormat =
            java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.forLanguageTag("id-ID"))
    }
}
