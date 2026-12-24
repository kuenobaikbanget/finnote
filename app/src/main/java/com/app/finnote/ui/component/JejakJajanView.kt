package com.app.finnote.ui.component
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import android.util.AttributeSet
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewParent
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.app.finnote.R
import com.app.finnote.model.Transaction
import com.app.finnote.ui.TransactionDetailFragment
import com.app.finnote.ui.haptic.setOnHapticClickListener
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class JejakJajanView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    interface Listener {
        fun onPeriodChangeRequested(newOffset: Int)
        fun onDaySelected(dateKey: String)
    }

    private var fragmentManager: FragmentManager? = null
    private var currentFragment: Fragment? = null
    var listener: Listener? = null

    private val tvTitle: TextView
    private val tvRange: TextView
    private val btnPrevWeek: ImageView
    private val btnNextWeek: ImageView
    private val layoutHeader: LinearLayout
    private val scrollChart: HorizontalScrollView
    private val layoutDaysContainer: LinearLayout
    private val layoutSelectedDayContent: LinearLayout
    private val layoutSelectedSummary: LinearLayout
    private val tvSelectedDate: TextView
    private val tvSelectedCount: TextView
    private val tvSelectedTotal: TextView
    private val layoutDayExpenseList: androidx.recyclerview.widget.RecyclerView
    private val tvEmptyDayExpense: TextView
    private val btnAllTransactions: com.google.android.material.button.MaterialButton
    private val expenseAdapter = DayExpenseAdapter()

    private val currencyFormatter: NumberFormat = JejakJajanAggregation.createCurrencyFormatter()

    private var currentPeriod: JejakJajanPeriod? = null
    private var currentSelectedDateKey: String? = null
    private val dp4: Int = dpToPx(4)
    private val dp80: Int = dpToPx(80)
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop
    private var headerDownX: Float = 0f
    private var headerDownY: Float = 0f
    private var isHeaderSwiping: Boolean = false
    private val activeColorAnimators = mutableMapOf<TextView, ValueAnimator>()
    private val fontBold: Typeface? by lazy {
        ResourcesCompat.getFont(context, R.font.inter_bold)
    }
    private val fontMedium: Typeface? by lazy {
        ResourcesCompat.getFont(context, R.font.inter_medium)
    }
    private val colorSelected: Int
        get() = ContextCompat.getColor(context, R.color.black)
    private val colorMuted: Int
        get() = ContextCompat.getColor(context, R.color.text_muted_accessible)

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        LayoutInflater.from(context).inflate(R.layout.view_jejak_jajan, this, true)

        layoutHeader = findViewById(R.id.layoutJejakHeader)
        tvTitle = findViewById(R.id.tvJejakTitle)
        tvRange = findViewById(R.id.tvJejakRange)
        btnPrevWeek = findViewById(R.id.btnPrevWeek)
        btnNextWeek = findViewById(R.id.btnNextWeek)
        scrollChart = findViewById(R.id.scrollChart)
        layoutDaysContainer = findViewById(R.id.layoutDaysContainer)
        tvSelectedDate = findViewById(R.id.tvSelectedDate)
        layoutSelectedDayContent = findViewById(R.id.layoutSelectedDayContent)
        layoutSelectedSummary = findViewById(R.id.layoutSelectedSummary)
        tvSelectedCount = findViewById(R.id.tvSelectedCount)
        tvSelectedTotal = findViewById(R.id.tvSelectedTotal)
        layoutDayExpenseList = findViewById(R.id.layoutDayExpenseList)
        layoutDayExpenseList.layoutManager =
            androidx.recyclerview.widget.LinearLayoutManager(context)
        layoutDayExpenseList.isNestedScrollingEnabled = false
        layoutDayExpenseList.adapter = expenseAdapter
        tvEmptyDayExpense = findViewById(R.id.tvEmptyDayExpense)
        btnAllTransactions = findViewById(R.id.btnAllTransactions)
        btnAllTransactions.setOnHapticClickListener {
            fragmentManager?.let { fm ->
                currentFragment?.let { _ ->
                    val allTransactionsFragment = com.app.finnote.ui.AllTransactionsFragment()
                    fm.beginTransaction()
                        .replace(R.id.fragmentContainer, allTransactionsFragment)
                        .addToBackStack(null)
                        .commit()
                }
            }
        }

        setupNavigation()
    }

    fun setFragmentManager(fm: FragmentManager, fragment: Fragment) {
        this.fragmentManager = fm
        this.currentFragment = fragment
    }

    private fun setupNavigation() {
        btnPrevWeek.setOnHapticClickListener {
            val period = currentPeriod ?: return@setOnHapticClickListener
            listener?.onPeriodChangeRequested(period.periodOffset - 1)
        }

        btnNextWeek.setOnHapticClickListener {
            val period = currentPeriod ?: return@setOnHapticClickListener
            if (period.canNavigateNext) {
                listener?.onPeriodChangeRequested(period.periodOffset + 1)
            }
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        val inHeader = (ev.y >= layoutHeader.top && ev.y <= layoutHeader.bottom)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                headerDownX = ev.x
                headerDownY = ev.y
                isHeaderSwiping = false
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (inHeader && !isHeaderSwiping) {
                    val dx = ev.x - headerDownX
                    val dy = ev.y - headerDownY
                    if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                        isHeaderSwiping = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    } else if (abs(dy) > touchSlop) {
                        parent?.requestDisallowInterceptTouchEvent(false)
                        return false
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isHeaderSwiping = false
            }
        }
        return isHeaderSwiping
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val inHeader = (ev.y >= layoutHeader.top && ev.y <= layoutHeader.bottom)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (inHeader) {
                    headerDownX = ev.x
                    headerDownY = ev.y
                    isHeaderSwiping = false
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (inHeader || isHeaderSwiping) {
                    val dx = ev.x - headerDownX
                    val dy = ev.y - headerDownY
                    if (!isHeaderSwiping) {
                        if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                            isHeaderSwiping = true
                            parent?.requestDisallowInterceptTouchEvent(true)
                        } else if (abs(dy) > touchSlop) {
                            parent?.requestDisallowInterceptTouchEvent(false)
                            return false
                        }
                    }
                    if (isHeaderSwiping) {
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (isHeaderSwiping) {
                    val dx = ev.x - headerDownX
                    parent?.requestDisallowInterceptTouchEvent(false)
                    if (abs(dx) > touchSlop * 2) {
                        val period = currentPeriod
                        if (period != null) {
                            if (dx > 0) {
                                // Swiped right -> go to previous week
                                listener?.onPeriodChangeRequested(period.periodOffset - 1)
                            } else {
                                // Swiped left -> go to next week if allowed
                                if (period.canNavigateNext) {
                                    listener?.onPeriodChangeRequested(period.periodOffset + 1)
                                }
                            }
                        }
                    }
                    isHeaderSwiping = false
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                if (isHeaderSwiping) {
                    isHeaderSwiping = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
        }
        return super.onTouchEvent(ev)
    }

    fun bind(
        period: JejakJajanPeriod,
        selectedDateKey: String
    ) {
        val oldPeriod = this.currentPeriod
        val oldSelectedDateKey = this.currentSelectedDateKey
        this.currentPeriod = period
        this.currentSelectedDateKey = selectedDateKey

        // 1. Update Header
        tvRange.text = period.periodRangeLabel
        btnNextWeek.isEnabled = period.canNavigateNext
        btnNextWeek.alpha = if (period.canNavigateNext) 1.0f else 0.38f

        val isSamePeriod = oldPeriod != null &&
            oldPeriod.periodOffset == period.periodOffset &&
            oldPeriod.days.size == period.days.size &&
            layoutDaysContainer.childCount == period.days.size &&
            oldPeriod.days.firstOrNull()?.dateKey == period.days.firstOrNull()?.dateKey

        val selectedDay = period.days.firstOrNull { it.dateKey == selectedDateKey }
            ?: period.days.last()

        if (isSamePeriod) {
            val daySelectionChanged = (oldSelectedDateKey != selectedDateKey)
            var selectedDayView: View? = null

            for (i in 0 until period.days.size) {
                val day = period.days[i]
                val isSelected = (day.dateKey == selectedDateKey)
                val wasSelected = (day.dateKey == oldSelectedDateKey)
                val dayView = layoutDaysContainer.getChildAt(i) ?: continue

                val viewBar = dayView.findViewById<View>(R.id.viewBar)
                val tvWeekday = dayView.findViewById<TextView>(R.id.tvWeekday)
                val viewUnderline = dayView.findViewById<View>(R.id.viewUnderline)

                // Scale Bar Height
                val barHeight = if (period.maxPositiveExpense > 0L && day.totalExpense > 0L) {
                    val fraction = (day.totalExpense.toDouble() / period.maxPositiveExpense.toDouble()).coerceIn(0.0, 1.0)
                    (dp4 + (dp80 - dp4) * fraction).roundToInt()
                } else {
                    dp4
                }

                val currentHeight = viewBar.layoutParams.height
                if (currentHeight != barHeight) {
                    if (ValueAnimator.areAnimatorsEnabled()) {
                        ValueAnimator.ofInt(currentHeight, barHeight).apply {
                            duration = 200
                            interpolator = FastOutSlowInInterpolator()
                            addUpdateListener { anim ->
                                val p = viewBar.layoutParams
                                p.height = anim.animatedValue as Int
                                viewBar.layoutParams = p
                            }
                            start()
                        }
                    } else {
                        val p = viewBar.layoutParams
                        p.height = barHeight
                        viewBar.layoutParams = p
                    }
                }

                // Accessibility description
                val expenseDesc = if (day.totalExpense > 0L) {
                    context.getString(R.string.jejak_jajan_day_desc_expense, currencyFormatter.format(day.totalExpense))
                } else {
                    context.getString(R.string.jejak_jajan_day_desc_no_expense)
                }

                dayView.contentDescription = if (isSelected) {
                    context.getString(R.string.jejak_jajan_day_desc_selected, day.accessibleDateLabel, expenseDesc)
                } else {
                    context.getString(R.string.jejak_jajan_day_desc, day.accessibleDateLabel, expenseDesc)
                }

                if (daySelectionChanged) {
                    if (wasSelected && !isSelected) {
                        viewBar.setBackgroundResource(R.drawable.bg_jejak_bar_normal)
                        tvWeekday.typeface = fontMedium
                        if (ValueAnimator.areAnimatorsEnabled()) {
                            viewUnderline.animate().cancel()
                            viewUnderline.animate()
                                .alpha(0f)
                                .scaleX(0f)
                                .setDuration(INDICATOR_EXIT_DURATION_MS)
                                .setStartDelay(0L)
                                .setInterpolator(FastOutSlowInInterpolator())
                                .withEndAction { viewUnderline.visibility = View.INVISIBLE }
                                .start()
                            animateTextColor(tvWeekday, colorSelected, colorMuted, INDICATOR_EXIT_DURATION_MS, startDelay = 0L)
                        } else {
                            viewUnderline.visibility = View.INVISIBLE
                            viewUnderline.alpha = 0f
                            viewUnderline.scaleX = 0f
                            tvWeekday.setTextColor(colorMuted)
                        }
                    } else if (isSelected && !wasSelected) {
                        viewBar.setBackgroundResource(R.drawable.bg_jejak_bar_selected)
                        tvWeekday.typeface = fontBold
                        selectedDayView = dayView
                        if (ValueAnimator.areAnimatorsEnabled()) {
                            viewUnderline.animate().cancel()
                            viewUnderline.visibility = View.VISIBLE
                            viewUnderline.alpha = 0f
                            viewUnderline.scaleX = 0f
                            viewUnderline.animate()
                                .alpha(1f)
                                .scaleX(1f)
                                .setDuration(INDICATOR_ENTER_DURATION_MS)
                                .setStartDelay(INDICATOR_ANIM_DELAY_MS)
                                .setInterpolator(FastOutSlowInInterpolator())
                                .start()
                            animateTextColor(tvWeekday, colorMuted, colorSelected, INDICATOR_ENTER_DURATION_MS, startDelay = INDICATOR_ANIM_DELAY_MS)
                            viewBar.scaleY = 1f
                        } else {
                            viewUnderline.visibility = View.VISIBLE
                            viewUnderline.alpha = 1f
                            viewUnderline.scaleX = 1f
                            tvWeekday.setTextColor(colorSelected)
                            viewBar.scaleY = 1f
                        }
                    }
                }
            }

            selectedDayView?.post {
                val rect = android.graphics.Rect(0, 0, selectedDayView.width, selectedDayView.height)
                selectedDayView.requestRectangleOnScreen(rect, false)
            }

            if (daySelectionChanged) {
                val oldIndex = oldPeriod?.days?.indexOfFirst { it.dateKey == oldSelectedDateKey } ?: -1
                val newIndex = period.days.indexOfFirst { it.dateKey == selectedDateKey }
                val direction = if (oldIndex != -1 && newIndex != -1) {
                    if (newIndex > oldIndex) 1 else if (newIndex < oldIndex) -1 else 0
                } else {
                    0
                }
                transitionSelectedDayDetails(selectedDay, direction)
            } else {
                layoutSelectedDayContent.animate().cancel()
                layoutSelectedDayContent.alpha = 1f
                layoutSelectedDayContent.translationX = 0f
                bindSelectedDayDetails(selectedDay)
            }
        } else {
            // Rebuild days
            layoutDaysContainer.removeAllViews()
            val inflater = LayoutInflater.from(context)
            val maxExpense = period.maxPositiveExpense

            var selectedDayView: View? = null

            for (day in period.days) {
                val isSelected = (day.dateKey == selectedDateKey)
                val dayView = inflater.inflate(R.layout.item_jejak_day, layoutDaysContainer, false)

                val viewBar = dayView.findViewById<View>(R.id.viewBar)
                val tvWeekday = dayView.findViewById<TextView>(R.id.tvWeekday)
                val viewUnderline = dayView.findViewById<View>(R.id.viewUnderline)

                tvWeekday.text = day.dayOfWeekShort

                // Scale Bar Height
                val barHeight = if (maxExpense > 0L && day.totalExpense > 0L) {
                    val fraction = (day.totalExpense.toDouble() / maxExpense.toDouble()).coerceIn(0.0, 1.0)
                    (dp4 + (dp80 - dp4) * fraction).roundToInt()
                } else {
                    dp4
                }

                val barParams = viewBar.layoutParams
                barParams.height = barHeight
                viewBar.layoutParams = barParams

                if (isSelected) {
                    viewBar.setBackgroundResource(R.drawable.bg_jejak_bar_selected)
                    selectedDayView = dayView
                    tvWeekday.typeface = fontBold
                    if (oldPeriod != null && ValueAnimator.areAnimatorsEnabled()) {
                        viewUnderline.visibility = View.VISIBLE
                        viewUnderline.alpha = 0f
                        viewUnderline.scaleX = 0f
                        viewUnderline.animate().cancel()
                        viewUnderline.animate()
                            .alpha(1f)
                            .scaleX(1f)
                            .setDuration(INDICATOR_ENTER_DURATION_MS)
                            .setStartDelay(INDICATOR_ANIM_DELAY_MS)
                            .setInterpolator(FastOutSlowInInterpolator())
                            .start()
                        tvWeekday.setTextColor(colorMuted)
                        animateTextColor(tvWeekday, colorMuted, colorSelected, INDICATOR_ENTER_DURATION_MS, startDelay = INDICATOR_ANIM_DELAY_MS)
                    } else {
                        viewUnderline.visibility = View.VISIBLE
                        viewUnderline.alpha = 1f
                        viewUnderline.scaleX = 1f
                        tvWeekday.setTextColor(colorSelected)
                    }
                } else {
                    viewBar.setBackgroundResource(R.drawable.bg_jejak_bar_normal)
                    viewUnderline.visibility = View.INVISIBLE
                    viewUnderline.alpha = 0f
                    viewUnderline.scaleX = 0f
                    tvWeekday.setTextColor(colorMuted)
                    tvWeekday.typeface = fontMedium
                }

                // Accessibility description
                val expenseDesc = if (day.totalExpense > 0L) {
                    context.getString(R.string.jejak_jajan_day_desc_expense, currencyFormatter.format(day.totalExpense))
                } else {
                    context.getString(R.string.jejak_jajan_day_desc_no_expense)
                }

                dayView.contentDescription = if (isSelected) {
                    context.getString(R.string.jejak_jajan_day_desc_selected, day.accessibleDateLabel, expenseDesc)
                } else {
                    context.getString(R.string.jejak_jajan_day_desc, day.accessibleDateLabel, expenseDesc)
                }

                dayView.setOnHapticClickListener {
                    if (currentSelectedDateKey != day.dateKey) {
                        listener?.onDaySelected(day.dateKey)
                    }
                }

                layoutDaysContainer.addView(dayView)
            }

            selectedDayView?.post {
                val rect = android.graphics.Rect(0, 0, selectedDayView.width, selectedDayView.height)
                selectedDayView.requestRectangleOnScreen(rect, false)
            }

            if (oldPeriod != null && ValueAnimator.areAnimatorsEnabled()) {
                val slideOffset = dpToPx(32).toFloat()
                val fromX = if (period.periodOffset < oldPeriod.periodOffset) -slideOffset else slideOffset
                layoutDaysContainer.translationX = fromX
                layoutDaysContainer.animate()
                    .translationX(0f)
                    .setDuration(220)
                    .setInterpolator(FastOutSlowInInterpolator())
                    .start()

                val direction = if (period.periodOffset < oldPeriod.periodOffset) -1 else 1
                transitionSelectedDayDetails(selectedDay, direction)
            } else {
                layoutSelectedDayContent.animate().cancel()
                layoutSelectedDayContent.alpha = 1f
                layoutSelectedDayContent.translationX = 0f
                bindSelectedDayDetails(selectedDay)
            }
        }
    }


    private fun animateTextColor(
        textView: TextView,
        fromColor: Int,
        toColor: Int,
        duration: Long,
        startDelay: Long = 0L
    ) {
        activeColorAnimators[textView]?.cancel()
        val anim = ValueAnimator.ofArgb(fromColor, toColor).apply {
            this.duration = duration
            this.startDelay = startDelay
            addUpdateListener { animator ->
                textView.setTextColor(animator.animatedValue as Int)
            }
        }
        activeColorAnimators[textView] = anim
        anim.start()
    }

    private fun transitionSelectedDayDetails(day: JejakJajanDay, direction: Int) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            layoutSelectedDayContent.animate().cancel()
            layoutSelectedDayContent.alpha = 1f
            layoutSelectedDayContent.translationX = 0f
            layoutSelectedDayContent.translationY = 0f
            bindSelectedDayDetails(day)
            return
        }

        val slideOffset = dpToPx(12).toFloat()
        val exitTargetX = if (direction > 0) -slideOffset else if (direction < 0) slideOffset else 0f
        val enterStartX = if (direction > 0) slideOffset else if (direction < 0) -slideOffset else 0f

        layoutSelectedDayContent.animate().cancel()

        layoutSelectedDayContent.animate()
            .alpha(0f)
            .translationX(exitTargetX)
            .setDuration(DETAILS_EXIT_DURATION_MS)
            .setStartDelay(0L)
            .setInterpolator(FastOutSlowInInterpolator())
            .withEndAction {
                bindSelectedDayDetails(day)
                if (isAttachedToWindow) {
                    layoutSelectedDayContent.alpha = 0f
                    layoutSelectedDayContent.translationX = enterStartX
                    layoutSelectedDayContent.animate()
                        .alpha(1f)
                        .translationX(0f)
                        .setDuration(DETAILS_ENTER_DURATION_MS)
                        .setStartDelay(0L)
                        .setInterpolator(FastOutSlowInInterpolator())
                        .start()
                } else {
                    layoutSelectedDayContent.alpha = 1f
                    layoutSelectedDayContent.translationX = 0f
                }
            }
            .start()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        clipChildren = false
        clipToPadding = false
        var current: ViewParent? = parent
        while (current is ViewGroup) {
            current.clipChildren = false
            current.clipToPadding = false
            if (current is androidx.core.widget.NestedScrollView) break
            current = current.parent
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        layoutSelectedDayContent.animate().cancel()
        activeColorAnimators.values.forEach { it.cancel() }
        activeColorAnimators.clear()
    }

    companion object {
        private const val INDICATOR_ANIM_DELAY_MS = 100L
        private const val INDICATOR_ENTER_DURATION_MS = 220L
        private const val INDICATOR_EXIT_DURATION_MS = 120L
        private const val DETAILS_EXIT_DURATION_MS = 100L
        private const val DETAILS_ENTER_DURATION_MS = 220L
    }

    private fun bindSelectedDayDetails(day: JejakJajanDay) {
        // Selected Date label
        tvSelectedDate.text = if (day.isToday) {
            context.getString(R.string.jejak_jajan_today_prefix, day.fullDateLabel)
        } else {
            day.accessibleDateLabel
        }

        // Selected Total
        tvSelectedTotal.text = currencyFormatter.format(day.totalExpense)

        // Selected Count
        val count = day.expenses.size
        tvSelectedCount.text = if (count == 0) {
            context.getString(R.string.jejak_jajan_no_expense_count)
        } else {
            context.getString(R.string.jejak_jajan_expense_count, count)
        }

        // Expense rows — RecyclerView recycles holders instead of inflating per bind.
        val expenses = day.expenses

        if (expenses.isEmpty()) {
            tvEmptyDayExpense.visibility = View.VISIBLE
            tvEmptyDayExpense.text = if (day.isToday) {
                context.getString(R.string.jejak_jajan_empty_today)
            } else {
                context.getString(R.string.jejak_jajan_empty_other_day)
            }
            expenseAdapter.submit(emptyList())
            return
        }

        tvEmptyDayExpense.visibility = View.GONE
        expenseAdapter.submit(expenses)

    }


    private inner class DayExpenseAdapter :
        androidx.recyclerview.widget.RecyclerView.Adapter<DayExpenseAdapter.ExpenseHolder>() {
        private var items: List<Transaction> = emptyList()
        private val coralColor by lazy {
            ContextCompat.getColor(context, R.color.expense_coral_accessible)
        }
        private val expenseTint by lazy {
            ColorStateList.valueOf(ContextCompat.getColor(context, R.color.expense_tint))
        }

        fun submit(newItems: List<Transaction>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(
            parent: android.view.ViewGroup,
            viewType: Int
        ): ExpenseHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_transaction, parent, false)
            return ExpenseHolder(view)
        }

        override fun onBindViewHolder(holder: ExpenseHolder, position: Int) {
            holder.bind(items[position])
        }

        inner class ExpenseHolder(itemView: View) :
            androidx.recyclerview.widget.RecyclerView.ViewHolder(itemView) {
            private val layoutIcon: View? = itemView.findViewById(R.id.layoutTransactionIcon)
            private val tvDate: TextView = itemView.findViewById(R.id.tvItemDate)
            private val tvTitle: TextView = itemView.findViewById(R.id.tvItemTitle)
            private val tvAmount: TextView = itemView.findViewById(R.id.tvItemAmount)
            private val ivIcon: ImageView? = itemView.findViewById(R.id.ivIcon)

            fun bind(tx: Transaction) {
                tvDate.text = formatTransactionDate(tx.date)
                tvTitle.text = tx.title
                tvAmount.text = "-${currencyFormatter.format(tx.amount)}"

                tvAmount.setTextColor(coralColor)
                layoutIcon?.backgroundTintList = expenseTint
                ivIcon?.setColorFilter(coralColor)
                ivIcon?.setImageResource(R.drawable.ic_arrow_down)
                ivIcon?.rotation = 0f
                val typeLabel = context.getString(R.string.home_expense_label)

                itemView.contentDescription = context.getString(
                    R.string.transaction_item_desc,
                    tx.title,
                    typeLabel,
                    tvAmount.text.toString(),
                    tvDate.text
                )

                itemView.setOnHapticClickListener {
                    fragmentManager?.let { fm ->
                        currentFragment?.let { _ ->
                            val detailFragment = TransactionDetailFragment.newInstance(tx.id)
                            fm.beginTransaction()
                                .replace(R.id.fragmentContainer, detailFragment)
                                .addToBackStack(null)
                                .commit()
                        }
                    }
                }
            }
        }
    }


    // SimpleDateFormat isn't thread-safe, but all binds run on the main thread.
    private val txInputDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val txOutputDateFormat = SimpleDateFormat("dd MMM", Locale.forLanguageTag("id-ID"))

    private fun formatTransactionDate(date: String): String {
        return try {
            val parsedDate = txInputDateFormat.parse(date)
            if (parsedDate != null) txOutputDateFormat.format(parsedDate) else date
        } catch (_: Exception) {
            date
        }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
