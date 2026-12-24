package com.app.finnote.ui

import com.app.finnote.model.Transaction

enum class TransactionTypeFilter(val wireValue: String?) {
    ALL(null),
    EXPENSE("expense"),
    INCOME("income")
}

data class AllTransactionsFilter(
    val query: String = "",
    val type: TransactionTypeFilter = TransactionTypeFilter.ALL,
    val category: String? = null
) {
    val isActive: Boolean
        get() = query.isNotBlank() || type != TransactionTypeFilter.ALL || !category.isNullOrBlank()
}

sealed class TransactionListItem {
    data class MonthHeader(
        val monthKey: String,
        val totalIncome: Long,
        val totalExpense: Long,
        val transactionCount: Int,
        val hasTopGap: Boolean
    ) : TransactionListItem()

    data class DayHeader(
        val dateKey: String,
        val dailyNet: Long,
        val transactionCount: Int
    ) : TransactionListItem()

    data class TransactionRow(
        val transaction: Transaction
    ) : TransactionListItem()
}

/**
 * Pure filtering, deterministic sorting, and month/day ledger grouping for [AllTransactionsFragment].
 */
object AllTransactionsListBuilder {
    private const val MONTH_KEY_LENGTH = 7
    private const val DATE_KEY_LENGTH = 10

    fun filterTransactions(
        transactions: List<Transaction>,
        filter: AllTransactionsFilter
    ): List<Transaction> {
        val trimmedQuery = filter.query.trim()
        val expectedType = filter.type.wireValue
        val expectedCategory = filter.category?.trim()?.takeIf { it.isNotEmpty() }

        return transactions.filter { tx ->
            val matchesType = expectedType == null || tx.type == expectedType
            val matchesCategory = expectedCategory == null ||
                tx.category.trim().equals(expectedCategory, ignoreCase = true)
            val matchesQuery = trimmedQuery.isEmpty() ||
                tx.title.contains(trimmedQuery, ignoreCase = true) ||
                tx.category.contains(trimmedQuery, ignoreCase = true) ||
                tx.description.contains(trimmedQuery, ignoreCase = true)
            matchesType && matchesCategory && matchesQuery
        }
    }

    fun buildListItems(transactions: List<Transaction>): List<TransactionListItem> {
        val sorted = transactions
            .filter { it.date.length >= MONTH_KEY_LENGTH }
            .sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.id })

        if (sorted.isEmpty()) return emptyList()

        val groupedByMonth = sorted.groupBy { it.date.take(MONTH_KEY_LENGTH) }
        return buildList {
            groupedByMonth.entries.forEachIndexed { monthIndex, (monthKey, monthTransactions) ->
                var totalIncome = 0L
                var totalExpense = 0L
                monthTransactions.forEach { tx ->
                    if (tx.type == "income") totalIncome += tx.amount else totalExpense += tx.amount
                }
                add(
                    TransactionListItem.MonthHeader(
                        monthKey = monthKey,
                        totalIncome = totalIncome,
                        totalExpense = totalExpense,
                        transactionCount = monthTransactions.size,
                        hasTopGap = monthIndex > 0
                    )
                )

                val groupedByDay = monthTransactions.groupBy { it.date.take(DATE_KEY_LENGTH) }
                groupedByDay.forEach { (dateKey, dayTransactions) ->
                    val dailyNet = dayTransactions.sumOf { tx ->
                        if (tx.type == "income") tx.amount.toLong() else -tx.amount.toLong()
                    }
                    add(
                        TransactionListItem.DayHeader(
                            dateKey = dateKey,
                            dailyNet = dailyNet,
                            transactionCount = dayTransactions.size
                        )
                    )
                    dayTransactions.forEach { tx ->
                        add(TransactionListItem.TransactionRow(tx))
                    }
                }
            }
        }
    }

    fun extractCategories(
        transactions: List<Transaction>,
        typeFilter: TransactionTypeFilter = TransactionTypeFilter.ALL
    ): List<String> {
        val expectedType = typeFilter.wireValue
        return transactions
            .asSequence()
            .filter { expectedType == null || it.type == expectedType }
            .map { it.category.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
            .toList()
    }
}
