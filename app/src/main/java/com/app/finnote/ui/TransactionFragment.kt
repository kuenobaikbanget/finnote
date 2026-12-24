package com.app.finnote.ui

import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.app.finnote.R
import com.app.finnote.model.Transaction
import com.app.finnote.ui.haptic.AppHaptics
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.app.finnote.ui.chart.OnMonthSelectedListener
import com.app.finnote.ui.chart.TransactionBarChartRenderer
import com.app.finnote.ui.component.RecentTransactionsView
import com.app.finnote.ui.component.TopBarEffects
import com.app.finnote.ui.viewmodel.TransactionViewModel
import com.app.finnote.ui.viewmodel.vmFactory
import com.github.mikephil.charting.charts.BarChart
import com.google.android.material.card.MaterialCardView
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class TransactionFragment : Fragment(), OnMonthSelectedListener {
    companion object {
        private const val TITLE_SHRINK_SCROLL_DISTANCE = 140f
        private const val TITLE_SHRINK_AMOUNT = 0.12f
        private const val TITLE_FADE_AMOUNT = 0.08f
        private const val EXPORT_CONFIRMATION_DURATION_MS = 1_800L
        // SimpleDateFormat isn't thread-safe, but all uses are on the main thread.
        private val monthKeyFormat = SimpleDateFormat("yyyy-MM", Locale.US)
        private val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("id-ID"))
    }

    private var recentView: RecentTransactionsView? = null
    private var barChart: BarChart? = null
    private var tvMonthTitle: TextView? = null
    private var tvExpense: TextView? = null
    private var tvIncome: TextView? = null
    private var exportButton: com.google.android.material.button.MaterialButton? = null
    private var hasCompletedFirstResume = false
    private var pendingCsvContent: String? = null

    private var baseEndMonthIndex = 0 // 0 means current month

    private val viewModel: TransactionViewModel by viewModels { vmFactory }

    private val createCsvDocument = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) writeCsvDocument(uri)
        else pendingCsvContent = null
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_transaction, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        applyTransactionInsets(view)
        setupTitleScrollMotion(view)
        recentView = view.findViewById(R.id.containerRecent)
        recentView?.setFragmentManager(parentFragmentManager, this)
        barChart = view.findViewById(R.id.barChart)
        
        // Card monthly summary views
        tvMonthTitle = view.findViewById(R.id.tvMonthTitle)
        tvExpense = view.findViewById(R.id.tvExpense)
        tvIncome = view.findViewById(R.id.tvIncome)
        exportButton = view.findViewById(R.id.btnExportCsv)
        bindRecurringShortcut(view.findViewById(R.id.statRecurringEntry)) {
            TransactionBarChartRenderer.getSelectedMonthKey()
        }

        
        // Set listener for bar chart month selection
        TransactionBarChartRenderer.setOnMonthSelectedListener(this)

        view.findViewById<View>(R.id.btnStatAllTransactions)?.setOnHapticClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, AllTransactionsFragment())
                .addToBackStack(null)
                .commit()
        }

        setupPaginationControls(view)

        viewModel.transactions.observe(viewLifecycleOwner) { txList ->
            recentView?.bindData(txList)
            renderChart()
            updateMonthlySummary(TransactionBarChartRenderer.getSelectedMonthKey())
        }

        view.findViewById<View>(R.id.btnExportCsv).setOnHapticClickListener {
            acknowledgeExportTap(it)
            exportSelectedMonth()
        }

        updateMonthlySummary(TransactionBarChartRenderer.getSelectedMonthKey())
    }

    private fun setupPaginationControls(view: View) {
        val btnPrev = view.findViewById<View>(R.id.btnPrevMonths)
        val btnNext = view.findViewById<View>(R.id.btnNextMonths)
        val btnYearSelector = view.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnYearSelector)
        
        updatePaginationButtons(btnPrev, btnNext)
        updateYearSelector(btnYearSelector)
        
        btnPrev?.setOnHapticClickListener {
            baseEndMonthIndex += 5
            renderChart()
            updatePaginationButtons(btnPrev, btnNext)
            TransactionBarChartRenderer.resetSelection()
            updateMonthlySummary(TransactionBarChartRenderer.getSelectedMonthKey())
            updateYearSelector(btnYearSelector)
        }
        
        btnNext?.setOnHapticClickListener {
            if (baseEndMonthIndex >= 5) {
                baseEndMonthIndex -= 5
                renderChart()
                updatePaginationButtons(btnPrev, btnNext)
                TransactionBarChartRenderer.resetSelection()
                updateMonthlySummary(TransactionBarChartRenderer.getSelectedMonthKey())
                updateYearSelector(btnYearSelector)
            }
        }
        
        btnYearSelector?.setOnHapticClickListener {
            showYearPopupMenu(btnYearSelector, btnPrev, btnNext)
        }
    }

    private fun updateYearSelector(btn: com.google.android.material.button.MaterialButton?) {
        btn?.let {
            val cal = Calendar.getInstance()
            cal.add(Calendar.MONTH, -baseEndMonthIndex)
            it.text = cal.get(Calendar.YEAR).toString()
        }
    }

    private fun showYearPopupMenu(anchor: View, btnPrev: View?, btnNext: View?) {
        val popup = androidx.appcompat.widget.PopupMenu(
            androidx.appcompat.view.ContextThemeWrapper(requireContext(), R.style.CustomPopupMenu),
            anchor
        )
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        
        for (i in 0..3) {
            val yearOption = currentYear - i
            popup.menu.add(0, yearOption, i, yearOption.toString())
        }
        
        popup.setOnMenuItemClickListener { item ->
            AppHaptics.perform(anchor, HapticEvent.Tap)
            val targetYear = item.itemId
            
            var offsetMonths = 0
            while (true) {
                val testCal = Calendar.getInstance()
                testCal.add(Calendar.MONTH, -offsetMonths)
                if (testCal.get(Calendar.YEAR) <= targetYear) {
                    if (testCal.get(Calendar.YEAR) == targetYear) {
                        var jump = 0
                        val searchCal = Calendar.getInstance()
                        while(searchCal.get(Calendar.YEAR) > targetYear) {
                            searchCal.add(Calendar.MONTH, -1)
                            jump++
                        }
                        baseEndMonthIndex = jump
                    }
                    break
                }
                offsetMonths++
            }
            
            renderChart()
            updatePaginationButtons(btnPrev, btnNext)
            TransactionBarChartRenderer.resetSelection()
            updateMonthlySummary(TransactionBarChartRenderer.getSelectedMonthKey())
            updateYearSelector(anchor as? com.google.android.material.button.MaterialButton)
            true
        }
        popup.show()
    }

    private fun updatePaginationButtons(btnPrev: View?, btnNext: View?) {
        btnNext?.apply {
            isEnabled = baseEndMonthIndex > 0
            alpha = if (baseEndMonthIndex > 0) 1f else 0.3f
        }
        // btnPrev can always go back indefinitely (or until max history if we had one)
        btnPrev?.apply {
            isEnabled = true
            alpha = 1f
        }
    }

    private fun renderChart() {
        val txList = viewModel.transactions.value.orEmpty()
        barChart?.let {
            TransactionBarChartRenderer.render(
                barChart = it,
                transactions = txList,
                animate = !shouldReduceMotion(),
                offsetMonths = baseEndMonthIndex
            )
        }
    }

    private fun applyTransactionInsets(view: View) {
        val header = view.findViewById<View>(R.id.headerContainer)
        val scrollContent = view.findViewById<View>(R.id.transactionContent)
        TopBarEffects.applyPinnedHeaderInsets(header, scrollContent)
    }

    private fun setupTitleScrollMotion(view: View) {
        val scrollView = view.findViewById<NestedScrollView>(R.id.transactionScrollView)
        val headerContent = view.findViewById<View>(R.id.headerContent)
        val leftPill = view.findViewById<MaterialCardView>(R.id.cardStatLeftPill)

        TopBarEffects.bindFloatingHeaderOnScroll(
            scrollView = scrollView,
            headerContent = headerContent,
            leftPill = leftPill
        )
    }

    private fun shouldReduceMotion(): Boolean {
        return try {
            Settings.Global.getFloat(
                requireContext().contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasCompletedFirstResume) {
            viewModel.loadAll()
        } else {
            hasCompletedFirstResume = true
        }
    }

    override fun onMonthSelected(monthKey: String, monthIndex: Int) {
        updateMonthlySummary(monthKey)
    }

    private fun updateMonthlySummary(monthKey: String) {
        val monthTitle = formatMonthYear(monthKey)
        tvMonthTitle?.text = monthTitle

        // Totals come from the chart's single-pass cache — no second filtering pass.
        val (income, expense) = TransactionBarChartRenderer.monthlyTotals(monthKey)
        val expenseText = getString(R.string.currency_rp_format, numberFormat.format(expense))
        val incomeText  = getString(R.string.currency_rp_format, numberFormat.format(income))

        tvExpense?.text = expenseText
        tvIncome?.text = incomeText
        barChart?.contentDescription = getString(
            R.string.transaction_chart_desc,
            monthTitle,
            incomeText,
            expenseText
        )
    }

    private fun exportSelectedMonth() {
        val monthKey = TransactionBarChartRenderer.getSelectedMonthKey()
        val monthlyTransactions = viewModel.transactions.value.orEmpty()
            .filter { it.date.startsWith(monthKey) }
            .sortedBy { it.date }

        if (monthlyTransactions.isEmpty()) {
            showExportMessage(R.string.export_csv_empty)
            return
        }

        pendingCsvContent = buildMonthlyCsv(monthlyTransactions)
        createCsvDocument.launch(getString(R.string.export_csv_filename, monthKey))
    }

    private fun buildMonthlyCsv(transactions: List<Transaction>): String {
        val header = listOf(
            getString(R.string.export_csv_date),
            getString(R.string.export_csv_title),
            getString(R.string.export_csv_category),
            getString(R.string.export_csv_description),
            getString(R.string.export_csv_amount)
        ).joinToString(",") { escapeCsv(it) }

        fun table(title: String, type: String): String = buildString {
            appendLine(escapeCsv(title))
            appendLine(header)
            transactions.filter { it.type == type }.forEach { transaction ->
                appendLine(
                    listOf(
                        escapeCsv(transaction.date),
                        escapeCsv(transaction.title),
                        escapeCsv(transaction.category),
                        escapeCsv(transaction.description),
                        transaction.amount.toString()
                    ).joinToString(",")
                )
            }
        }.trimEnd()

        return buildString {
            // UTF-8 BOM lets Excel recognize Indonesian text without an import dialog.
            append('\uFEFF')
            appendLine(table(getString(R.string.export_csv_income_table), "income"))
            appendLine()
            appendLine()
            appendLine(table(getString(R.string.export_csv_expense_table), "expense"))
        }
    }

    private fun escapeCsv(value: String): String =
        "\"${value.replace("\"", "\"\"")}\""

    private fun writeCsvDocument(uri: Uri) {
        val csvContent = pendingCsvContent ?: return
        pendingCsvContent = null

        viewLifecycleOwner.lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    requireContext().contentResolver.openOutputStream(uri, "w")?.use { stream ->
                        stream.writer(Charsets.UTF_8).buffered().use { it.write(csvContent) }
                    } ?: error("Could not open the selected document")
                }.isSuccess
            }
            if (saved) showExportSuccess() else showExportMessage(R.string.export_csv_error)
        }
    }

    private fun showExportSuccess() {
        exportButton?.let { button ->
            button.setIconResource(R.drawable.ic_check)
            button.text = getString(R.string.export_csv_saved_button)
            button.postDelayed({
                if (view != null) {
                    button.setIconResource(R.drawable.ic_download)
                    button.text = getString(R.string.export_csv)
                }
            }, EXPORT_CONFIRMATION_DURATION_MS)
        }
        showExportMessage(R.string.export_csv_success)
    }

    private fun acknowledgeExportTap(view: View) {
        if (shouldReduceMotion()) return
        view.animate().cancel()
        view.animate()
            .scaleX(0.98f)
            .scaleY(0.98f)
            .setDuration(80L)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
            }
            .start()
    }

    private fun showExportMessage(messageRes: Int) {
        val root = view ?: return
        Snackbar.make(root, messageRes, Snackbar.LENGTH_SHORT).apply {
            activity?.findViewById<View>(R.id.customBottomNav)?.let { anchorView = it }
        }.show()
    }

    private val numberFormat: NumberFormat by lazy {
        NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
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


    override fun onDestroyView() {
        TransactionBarChartRenderer.clearOnMonthSelectedListener(this)
        recentView = null
        barChart = null
        tvMonthTitle = null
        tvExpense = null
        tvIncome = null
        exportButton = null
        pendingCsvContent = null
        super.onDestroyView()
    }
}
