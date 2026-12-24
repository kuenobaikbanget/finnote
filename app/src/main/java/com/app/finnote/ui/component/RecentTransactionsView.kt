package com.app.finnote.ui.component

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.app.finnote.R
import com.app.finnote.model.Transaction
import com.app.finnote.ui.TransactionDetailFragment
import com.app.finnote.ui.haptic.setOnHapticClickListener
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

class RecentTransactionsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val list: RecyclerView
    private var fragmentManager: FragmentManager? = null
    private var currentFragment: Fragment? = null
    private val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID")).apply {
        maximumFractionDigits = 0
    }
    private val adapter = TxAdapter()

    init {
        orientation = VERTICAL
        LayoutInflater.from(context).inflate(R.layout.view_recent_transactions, this, true)
        list = findViewById(R.id.recentListContainer)
        list.layoutManager = LinearLayoutManager(context)
        list.isNestedScrollingEnabled = false
        list.adapter = adapter

        val tvSeeAll = findViewById<TextView>(R.id.tvSeeAll)
        tvSeeAll.setOnHapticClickListener {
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
    }

    fun setFragmentManager(fm: FragmentManager, fragment: Fragment) {
        fragmentManager = fm
        currentFragment = fragment
    }

    fun bindData(transactions: List<Transaction>, maxItems: Int = 6) {
        adapter.submit(transactions.takeLast(maxItems).reversed())
    }

    private fun openDetail(transaction: Transaction) {
        fragmentManager?.let { fm ->
            currentFragment?.let { _ ->
                val detailFragment = TransactionDetailFragment.newInstance(transaction.id)
                fm.beginTransaction()
                    .replace(R.id.fragmentContainer, detailFragment)
                    .addToBackStack(null)
                    .commit()
            }
        }
    }

    private inner class TxAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private var items: List<Transaction> = emptyList()
        private val incomeColor by lazy { ContextCompat.getColor(context, R.color.chart_income_green) }
        private val expenseColor by lazy { ContextCompat.getColor(context, R.color.expense_coral_accessible) }
        private val incomeTint by lazy { ColorStateList.valueOf(ContextCompat.getColor(context, R.color.income_tint)) }
        private val expenseTint by lazy { ColorStateList.valueOf(ContextCompat.getColor(context, R.color.expense_tint)) }
        private val mutedColor by lazy { ContextCompat.getColor(context, R.color.text_muted_accessible) }

        fun submit(newItems: List<Transaction>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int =
            if (items.isEmpty()) VIEW_EMPTY else VIEW_ROW

        override fun getItemCount(): Int = if (items.isEmpty()) 1 else items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return if (viewType == VIEW_EMPTY) {
                object : RecyclerView.ViewHolder(createEmptyView(parent)) {}
            } else {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_transaction, parent, false)
                RowHolder(view)
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is RowHolder) holder.bind(items[position])
        }

        private fun createEmptyView(parent: ViewGroup): View {
            val density = context.resources.displayMetrics.density
            val dp = { v: Int -> (v * density).toInt() }
            return LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = android.view.Gravity.CENTER
                setPadding(0, dp(32), 0, dp(32))
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
                )
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_empty_wallet)
                    setColorFilter(mutedColor)
                    alpha = 0.4f
                    layoutParams = LayoutParams(dp(48), dp(48)).apply {
                        bottomMargin = dp(12)
                    }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                })
                addView(TextView(context).apply {
                    text = context.getString(R.string.recent_transactions_empty)
                    textSize = 14f
                    gravity = android.view.Gravity.CENTER
                    setTextColor(mutedColor)
                })
            }
        }

        private inner class RowHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val layoutIcon: View? = itemView.findViewById(R.id.layoutTransactionIcon)
            private val tvDate: TextView = itemView.findViewById(R.id.tvItemDate)
            private val tvTitle: TextView = itemView.findViewById(R.id.tvItemTitle)
            private val tvAmount: TextView = itemView.findViewById(R.id.tvItemAmount)
            private val ivIcon: ImageView? = itemView.findViewById(R.id.ivIcon)

            fun bind(transaction: Transaction) {
                tvDate.text = formatDate(transaction.date)
                tvTitle.text = transaction.title
                val isIncome = transaction.type == "income"
                val sign = if (isIncome) "+" else "-"
                val amountText = context.getString(
                    R.string.transaction_amount_format, sign, formatter.format(transaction.amount)
                )
                tvAmount.text = amountText

                val color = if (isIncome) incomeColor else expenseColor
                val typeLabel = context.getString(
                    if (isIncome) R.string.home_income_label else R.string.home_expense_label
                )
                tvAmount.setTextColor(color)
                layoutIcon?.backgroundTintList = if (isIncome) incomeTint else expenseTint
                ivIcon?.setColorFilter(color)
                ivIcon?.setImageResource(R.drawable.ic_arrow_down)
                ivIcon?.rotation = if (isIncome) 180f else 0f
                itemView.contentDescription = context.getString(
                    R.string.transaction_item_desc,
                    transaction.title,
                    typeLabel,
                    amountText,
                    tvDate.text
                )
                itemView.setOnHapticClickListener { openDetail(transaction) }
            }
        }
    }

    private val inputDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val outputDateFormat = SimpleDateFormat("dd MMM", Locale.forLanguageTag("id-ID"))

    private fun formatDate(date: String): String {
        return try {
            val parsedDate = inputDateFormat.parse(date)
            if (parsedDate != null) outputDateFormat.format(parsedDate) else date
        } catch (_: Exception) {
            date
        }
    }

    private companion object {
        const val VIEW_EMPTY = 0
        const val VIEW_ROW = 1
    }
}
