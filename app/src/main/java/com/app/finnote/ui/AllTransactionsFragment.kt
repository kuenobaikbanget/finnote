package com.app.finnote.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.app.finnote.MainActivity
import com.app.finnote.R
import com.app.finnote.model.RecurringMonth
import com.app.finnote.model.Transaction
import com.app.finnote.ui.haptic.AppHaptics
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.app.finnote.ui.viewmodel.TransactionViewModel
import com.app.finnote.ui.viewmodel.vmFactory
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AllTransactionsFragment : Fragment() {
    companion object {
        private const val ARG_INITIAL_TYPE = "arg_initial_type"
        private const val ARG_INITIAL_CATEGORY = "arg_initial_category"
        private const val KEY_QUERY = "key_search_query"
        private const val KEY_TYPE = "key_type_filter"
        private const val KEY_CATEGORY = "key_category_filter"
        private const val KEY_SEARCH_OPEN = "key_search_open"

        // SimpleDateFormat isn't thread-safe, but all binds run on the main thread.
        private val monthKeyFormat = SimpleDateFormat("yyyy-MM", Locale.US)
        private val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("id-ID"))
        private val inputDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        private val outputDateFormat = SimpleDateFormat("dd MMM", Locale.forLanguageTag("id-ID"))

        fun newInstance(
            initialType: TransactionTypeFilter = TransactionTypeFilter.ALL,
            initialCategory: String? = null
        ): AllTransactionsFragment {
            return AllTransactionsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_INITIAL_TYPE, initialType.name)
                    if (!initialCategory.isNullOrBlank()) {
                        putString(ARG_INITIAL_CATEGORY, initialCategory)
                    }
                }
            }
        }
    }

    private val currencyFormatter by lazy {
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID")).apply {
            maximumFractionDigits = 0
        }
    }

    private val viewModel: TransactionViewModel by viewModels { vmFactory }
    private val adapter by lazy { TransactionsAdapter() }

    private var allTransactions: List<Transaction> = emptyList()
    private var currentFilter = AllTransactionsFilter()
    private var isSearchOpen = false
    private var isUpdatingChipsProgrammatically = false

    private lateinit var headerContainer: View
    private lateinit var searchContainer: View
    private lateinit var etSearch: EditText
    private lateinit var btnClearSearch: View
    private lateinit var chipGroupFilter: ChipGroup
    private lateinit var chipFilterAll: Chip
    private lateinit var chipFilterExpense: Chip
    private lateinit var chipFilterIncome: Chip
    private lateinit var chipFilterCategory: Chip
    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyLayout: View
    private lateinit var filterEmptyLayout: View

    private val searchBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            closeSearch(clearQuery = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            currentFilter = AllTransactionsFilter(
                query = savedInstanceState.getString(KEY_QUERY, ""),
                type = savedInstanceState.getString(KEY_TYPE)?.let {
                    runCatching { TransactionTypeFilter.valueOf(it) }.getOrNull()
                } ?: TransactionTypeFilter.ALL,
                category = savedInstanceState.getString(KEY_CATEGORY)
            )
            isSearchOpen = savedInstanceState.getBoolean(KEY_SEARCH_OPEN, false)
        } else {
            val initialType = arguments?.getString(ARG_INITIAL_TYPE)?.let {
                runCatching { TransactionTypeFilter.valueOf(it) }.getOrNull()
            } ?: TransactionTypeFilter.ALL
            val initialCategory = arguments?.getString(ARG_INITIAL_CATEGORY)
            currentFilter = AllTransactionsFilter(type = initialType, category = initialCategory)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_all_transactions, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        bindViews(view)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, searchBackCallback)

        applyInsets(view)
        setupHeaderActions()
        setupSearchInput()
        setupFilters()
        setupRecyclerView()
        syncFilterUi()
        if (isSearchOpen) {
            showSearchBar(focusInput = false)
        }

        viewModel.transactions.observe(viewLifecycleOwner) { txList ->
            allTransactions = txList
            renderFilteredList()
        }
        viewModel.loadAll()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_QUERY, currentFilter.query)
        outState.putString(KEY_TYPE, currentFilter.type.name)
        outState.putString(KEY_CATEGORY, currentFilter.category)
        outState.putBoolean(KEY_SEARCH_OPEN, isSearchOpen)
    }

    private fun bindViews(view: View) {
        headerContainer = view.findViewById(R.id.headerContainer)
        searchContainer = view.findViewById(R.id.searchContainer)
        etSearch = view.findViewById(R.id.etSearch)
        btnClearSearch = view.findViewById(R.id.btnClearSearch)
        chipGroupFilter = view.findViewById(R.id.chipGroupFilter)
        chipFilterAll = view.findViewById(R.id.chipFilterAll)
        chipFilterExpense = view.findViewById(R.id.chipFilterExpense)
        chipFilterIncome = view.findViewById(R.id.chipFilterIncome)
        chipFilterCategory = view.findViewById(R.id.chipFilterCategory)
        recyclerView = view.findViewById(R.id.allTransactionsRecyclerView)
        emptyLayout = view.findViewById(R.id.layoutAllTransactionsEmpty)
        filterEmptyLayout = view.findViewById(R.id.layoutAllTransactionsFilterEmpty)
    }

    private fun applyInsets(view: View) {
        val headerWrapper = view.findViewById<View>(R.id.headerWrapper)
        val initialHeaderPadTop = headerWrapper.paddingTop
        val initialListPadBottom = recyclerView.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or
                    WindowInsetsCompat.Type.navigationBars() or
                    WindowInsetsCompat.Type.displayCutout()
            )
            headerWrapper.setPadding(
                headerWrapper.paddingLeft,
                initialHeaderPadTop + bars.top,
                headerWrapper.paddingRight,
                headerWrapper.paddingBottom
            )
            recyclerView.setPadding(
                recyclerView.paddingLeft,
                recyclerView.paddingTop,
                recyclerView.paddingRight,
                initialListPadBottom + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    private fun setupHeaderActions() {
        bindRecurringShortcut(requireView().findViewById(R.id.emptyRecurringEntry), RecurringMonth::current)
        requireView().findViewById<View>(R.id.btnBack).setOnHapticClickListener {
            parentFragmentManager.popBackStack()
        }
        requireView().findViewById<View>(R.id.btnSearch).setOnHapticClickListener {
            showSearchBar(focusInput = true)
        }
        requireView().findViewById<View>(R.id.btnCloseSearch).setOnHapticClickListener {
            closeSearch(clearQuery = true)
        }
        requireView().findViewById<View>(R.id.btnEmptyAddTransaction).setOnHapticClickListener {
            (activity as? MainActivity)?.openAddTransaction()
        }
        requireView().findViewById<View>(R.id.btnResetFilters).setOnHapticClickListener {
            resetFilters()
        }
    }

    private fun setupSearchInput() {
        etSearch.setText(currentFilter.query)
        btnClearSearch.visibility = if (currentFilter.query.isNotEmpty()) View.VISIBLE else View.GONE

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString().orEmpty()
                btnClearSearch.visibility = if (query.isNotEmpty()) View.VISIBLE else View.GONE
                if (currentFilter.query != query) {
                    currentFilter = currentFilter.copy(query = query)
                    renderFilteredList()
                }
            }
        })

        etSearch.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard(v)
                true
            } else {
                false
            }
        }

        btnClearSearch.setOnHapticClickListener {
            etSearch.text?.clear()
            etSearch.requestFocus()
        }
    }

    private fun showSearchBar(focusInput: Boolean) {
        isSearchOpen = true
        searchBackCallback.isEnabled = true
        headerContainer.visibility = View.GONE
        searchContainer.visibility = View.VISIBLE
        if (focusInput) {
            etSearch.requestFocus()
            etSearch.setSelection(etSearch.text?.length ?: 0)
            val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun closeSearch(clearQuery: Boolean) {
        isSearchOpen = false
        searchBackCallback.isEnabled = false
        hideKeyboard(etSearch)
        if (clearQuery && etSearch.text?.isNotEmpty() == true) {
            etSearch.text?.clear()
        }
        searchContainer.visibility = View.GONE
        headerContainer.visibility = View.VISIBLE
    }

    private fun hideKeyboard(target: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(target.windowToken, 0)
    }

    private fun setupFilters() {
        chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isUpdatingChipsProgrammatically) return@setOnCheckedStateChangeListener
            AppHaptics.perform(chipGroupFilter, HapticEvent.Tap)
            val nextType = when (checkedIds.firstOrNull()) {
                R.id.chipFilterExpense -> TransactionTypeFilter.EXPENSE
                R.id.chipFilterIncome -> TransactionTypeFilter.INCOME
                else -> TransactionTypeFilter.ALL
            }
            if (currentFilter.type != nextType) {
                val validCategories = AllTransactionsListBuilder.extractCategories(allTransactions, nextType)
                val nextCategory = currentFilter.category?.takeIf { active ->
                    validCategories.any { it.equals(active, ignoreCase = true) }
                }
                currentFilter = currentFilter.copy(type = nextType, category = nextCategory)
                syncCategoryChipUi()
                renderFilteredList()
            }
        }

        chipFilterCategory.setOnHapticClickListener {
            // Keep checked state strictly coupled to whether a category filter is active.
            syncCategoryChipUi()
            showCategoryMenu()
        }
    }

    private fun showCategoryMenu() {
        val categories = AllTransactionsListBuilder.extractCategories(allTransactions, currentFilter.type)
        val popup = PopupMenu(
            ContextThemeWrapper(requireContext(), R.style.CustomPopupMenu),
            chipFilterCategory
        )
        popup.menu.add(0, 0, 0, getString(R.string.all_transactions_filter_category_all_desc))
        categories.forEachIndexed { index, category ->
            popup.menu.add(0, index + 1, index + 1, category)
        }
        popup.setOnMenuItemClickListener { item ->
            AppHaptics.perform(chipFilterCategory, HapticEvent.Tap)
            val chosen = if (item.itemId == 0) null else categories.getOrNull(item.itemId - 1)
            if (currentFilter.category != chosen) {
                currentFilter = currentFilter.copy(category = chosen)
                syncCategoryChipUi()
                renderFilteredList()
            }
            true
        }
        popup.show()
    }

    private fun resetFilters() {
        currentFilter = AllTransactionsFilter()
        if (isSearchOpen) {
            closeSearch(clearQuery = true)
        } else if (etSearch.text?.isNotEmpty() == true) {
            etSearch.text?.clear()
        }
        syncFilterUi()
        renderFilteredList()
    }

    private fun syncFilterUi() {
        isUpdatingChipsProgrammatically = true
        val targetId = when (currentFilter.type) {
            TransactionTypeFilter.ALL -> R.id.chipFilterAll
            TransactionTypeFilter.EXPENSE -> R.id.chipFilterExpense
            TransactionTypeFilter.INCOME -> R.id.chipFilterIncome
        }
        chipGroupFilter.check(targetId)
        isUpdatingChipsProgrammatically = false
        syncCategoryChipUi()
    }

    private fun syncCategoryChipUi() {
        val activeCategory = currentFilter.category?.takeIf { it.isNotBlank() }
        val label = activeCategory ?: getString(R.string.all_transactions_filter_category_all)
        val descLabel = activeCategory ?: getString(R.string.all_transactions_filter_category_all_desc)
        chipFilterCategory.text = label
        chipFilterCategory.isChecked = activeCategory != null
        chipFilterCategory.contentDescription = getString(
            R.string.all_transactions_filter_category_desc,
            descLabel
        )
    }

    private fun setupRecyclerView() {
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter
        if (!areAnimatorsEnabled()) {
            recyclerView.itemAnimator = null
        }
    }

    private fun areAnimatorsEnabled(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()
    }

    private fun renderFilteredList() {
        val hasAnyTransactions = allTransactions.isNotEmpty()
        val filtered = AllTransactionsListBuilder.filterTransactions(allTransactions, currentFilter)
        val items = AllTransactionsListBuilder.buildListItems(filtered)

        adapter.submitList(items)

        val showList = items.isNotEmpty()
        val showGlobalEmpty = !hasAnyTransactions
        val showFilterEmpty = hasAnyTransactions && !showList

        recyclerView.visibility = if (showList) View.VISIBLE else View.GONE
        emptyLayout.visibility = if (showGlobalEmpty) View.VISIBLE else View.GONE
        filterEmptyLayout.visibility = if (showFilterEmpty) View.VISIBLE else View.GONE
    }

    private fun formatMonthHeader(monthKey: String): String {
        return try {
            val parsedDate = monthKeyFormat.parse(monthKey)
            if (parsedDate != null) monthYearFormat.format(parsedDate) else monthKey
        } catch (_: Exception) {
            monthKey
        }
    }

    private fun formatDayHeader(dateKey: String): String {
        val shortDate = formatDate(dateKey)
        val todayCal = Calendar.getInstance()
        val todayKey = inputDateFormat.format(todayCal.time)
        if (dateKey == todayKey) {
            return getString(R.string.all_transactions_day_today, shortDate)
        }
        todayCal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayKey = inputDateFormat.format(todayCal.time)
        if (dateKey == yesterdayKey) {
            return getString(R.string.all_transactions_day_yesterday, shortDate)
        }
        return shortDate
    }

    private fun formatDate(date: String): String {
        return try {
            val parsedDate = inputDateFormat.parse(date)
            if (parsedDate != null) outputDateFormat.format(parsedDate) else date
        } catch (_: Exception) {
            date
        }
    }

    private fun openTransactionDetail(transaction: Transaction) {
        hideKeyboard(etSearch)
        val detailFragment = TransactionDetailFragment.newInstance(transaction.id)
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, detailFragment)
            .addToBackStack(null)
            .commit()
    }

    private inner class TransactionsAdapter :
        ListAdapter<TransactionListItem, RecyclerView.ViewHolder>(ListItemDiffCallback) {

        private val incomeColor by lazy { ContextCompat.getColor(requireContext(), R.color.chart_income_green) }
        private val expenseColor by lazy { ContextCompat.getColor(requireContext(), R.color.expense_coral_accessible) }
        private val incomeTint by lazy { ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.income_tint)) }
        private val expenseTint by lazy { ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.expense_tint)) }
        private val mutedColor by lazy { ContextCompat.getColor(requireContext(), R.color.text_muted_accessible) }

        override fun getItemViewType(position: Int): Int {
            return when (getItem(position)) {
                is TransactionListItem.MonthHeader -> R.layout.item_month_header
                is TransactionListItem.DayHeader -> R.layout.item_day_header
                is TransactionListItem.TransactionRow -> R.layout.item_transaction
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(viewType, parent, false)
            return when (viewType) {
                R.layout.item_month_header -> MonthHeaderViewHolder(view)
                R.layout.item_day_header -> DayHeaderViewHolder(view)
                else -> TransactionRowViewHolder(view)
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val item = getItem(position)) {
                is TransactionListItem.MonthHeader -> (holder as MonthHeaderViewHolder).bind(item)
                is TransactionListItem.DayHeader -> (holder as DayHeaderViewHolder).bind(item)
                is TransactionListItem.TransactionRow -> (holder as TransactionRowViewHolder).bind(item.transaction)
            }
        }

        private inner class MonthHeaderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvMonth: TextView = itemView.findViewById(R.id.tvMonth)
            private val tvMonthCount: TextView = itemView.findViewById(R.id.tvMonthCount)
            private val layoutMonthSummary: View = itemView.findViewById(R.id.layoutMonthSummary)
            private val tvMonthIncome: TextView = itemView.findViewById(R.id.tvMonthIncome)
            private val tvMonthExpense: TextView = itemView.findViewById(R.id.tvMonthExpense)
            private val recurring: View = itemView.findViewById(R.id.monthRecurringEntry)

            fun bind(item: TransactionListItem.MonthHeader) {
                tvMonth.text = formatMonthHeader(item.monthKey)
                tvMonthCount.text = getString(R.string.all_transactions_month_count, item.transactionCount)
                recurring.visibility = if (RecurringMonth.isValid(item.monthKey)) View.VISIBLE else View.GONE
                recurring.contentDescription = getString(R.string.recurring_entry_month, tvMonth.text)
                bindRecurringShortcut(recurring) { item.monthKey }

                val hasIncome = item.totalIncome > 0L
                val hasExpense = item.totalExpense > 0L
                tvMonthIncome.visibility = if (hasIncome) View.VISIBLE else View.GONE
                tvMonthExpense.visibility = if (hasExpense) View.VISIBLE else View.GONE
                if (hasIncome) {
                    tvMonthIncome.text = getString(
                        R.string.transaction_amount_format,
                        "+",
                        currencyFormatter.format(item.totalIncome)
                    )
                }
                if (hasExpense) {
                    tvMonthExpense.text = getString(
                        R.string.transaction_amount_format,
                        "-",
                        currencyFormatter.format(item.totalExpense)
                    )
                }
                layoutMonthSummary.visibility = if (hasIncome || hasExpense) View.VISIBLE else View.GONE

                itemView.setPadding(
                    itemView.paddingLeft,
                    if (item.hasTopGap) resources.getDimensionPixelSize(R.dimen.space_xl) else 0,
                    itemView.paddingRight,
                    itemView.paddingBottom
                )
            }
        }

        private inner class DayHeaderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvDayLabel: TextView = itemView.findViewById(R.id.tvDayLabel)
            private val tvDayTotal: TextView = itemView.findViewById(R.id.tvDayTotal)

            fun bind(item: TransactionListItem.DayHeader) {
                tvDayLabel.text = formatDayHeader(item.dateKey)
                when {
                    item.dailyNet > 0L -> {
                        tvDayTotal.visibility = View.VISIBLE
                        tvDayTotal.text = getString(
                            R.string.transaction_amount_format,
                            "+",
                            currencyFormatter.format(item.dailyNet)
                        )
                        tvDayTotal.setTextColor(incomeColor)
                    }
                    item.dailyNet < 0L -> {
                        tvDayTotal.visibility = View.VISIBLE
                        tvDayTotal.text = getString(
                            R.string.transaction_amount_format,
                            "-",
                            currencyFormatter.format(-item.dailyNet)
                        )
                        tvDayTotal.setTextColor(mutedColor)
                    }
                    else -> {
                        tvDayTotal.visibility = View.GONE
                    }
                }
            }
        }

        private inner class TransactionRowViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val layoutIcon: View? = itemView.findViewById(R.id.layoutTransactionIcon)
            private val ivIcon: ImageView? = itemView.findViewById(R.id.ivIcon)
            private val tvTitle: TextView = itemView.findViewById(R.id.tvItemTitle)
            private val tvSubtitle: TextView = itemView.findViewById(R.id.tvItemDate)
            private val tvAmount: TextView = itemView.findViewById(R.id.tvItemAmount)

            fun bind(transaction: Transaction) {
                val isIncome = transaction.type == "income"
                val typeLabel = getString(
                    if (isIncome) R.string.home_income_label else R.string.home_expense_label
                )
                val categoryText = transaction.category.trim().ifEmpty { typeLabel }
                val sign = if (isIncome) "+" else "-"
                val amountText = getString(
                    R.string.transaction_amount_format,
                    sign,
                    currencyFormatter.format(transaction.amount)
                )

                tvTitle.text = transaction.title
                tvSubtitle.text = categoryText
                tvAmount.text = amountText

                val color = if (isIncome) incomeColor else expenseColor
                tvAmount.setTextColor(color)
                layoutIcon?.backgroundTintList = if (isIncome) incomeTint else expenseTint
                ivIcon?.setColorFilter(color)
                ivIcon?.setImageResource(R.drawable.ic_arrow_down)
                ivIcon?.rotation = if (isIncome) 180f else 0f

                itemView.contentDescription = getString(
                    R.string.transaction_item_desc,
                    transaction.title,
                    categoryText,
                    amountText,
                    formatDate(transaction.date)
                )
                itemView.setOnHapticClickListener { openTransactionDetail(transaction) }
            }
        }
    }

    private object ListItemDiffCallback : DiffUtil.ItemCallback<TransactionListItem>() {
        override fun areItemsTheSame(oldItem: TransactionListItem, newItem: TransactionListItem): Boolean {
            return when {
                oldItem is TransactionListItem.MonthHeader && newItem is TransactionListItem.MonthHeader ->
                    oldItem.monthKey == newItem.monthKey
                oldItem is TransactionListItem.DayHeader && newItem is TransactionListItem.DayHeader ->
                    oldItem.dateKey == newItem.dateKey
                oldItem is TransactionListItem.TransactionRow && newItem is TransactionListItem.TransactionRow ->
                    oldItem.transaction.id == newItem.transaction.id
                else -> false
            }
        }

        override fun areContentsTheSame(oldItem: TransactionListItem, newItem: TransactionListItem): Boolean {
            return oldItem == newItem
        }
    }
}
