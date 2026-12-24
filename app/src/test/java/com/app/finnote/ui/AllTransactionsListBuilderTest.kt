package com.app.finnote.ui

import com.app.finnote.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllTransactionsListBuilderTest {
    private val sampleTransactions = listOf(
        Transaction(
            id = 1,
            title = "Kopi Susu",
            amount = 23_000,
            date = "2026-11-14",
            type = "expense",
            category = "Makan & Minum",
            description = "Beskabean"
        ),
        Transaction(
            id = 2,
            title = "Gaji Part-time",
            amount = 1_500_000,
            date = "2026-11-14",
            type = "income",
            category = "Gaji",
            description = "Asisten lab"
        ),
        Transaction(
            id = 3,
            title = "Ojol Kampus",
            amount = 18_000,
            date = "2026-11-13",
            type = "expense",
            category = "Transport",
            description = ""
        ),
        Transaction(
            id = 4,
            title = "Listrik Kos",
            amount = 150_000,
            date = "2026-10-28",
            type = "expense",
            category = "Tagihan",
            description = "Token PLN"
        )
    )

    @Test
    fun `buildListItems groups by month and day with deterministic id tie-breaker and totals`() {
        val items = AllTransactionsListBuilder.buildListItems(sampleTransactions)

        val novHeader = items[0] as TransactionListItem.MonthHeader
        assertEquals("2026-11", novHeader.monthKey)
        assertEquals(1_500_000L, novHeader.totalIncome)
        assertEquals(41_000L, novHeader.totalExpense)
        assertEquals(3, novHeader.transactionCount)
        assertFalse(novHeader.hasTopGap)

        val nov14Header = items[1] as TransactionListItem.DayHeader
        assertEquals("2026-11-14", nov14Header.dateKey)
        assertEquals(1_477_000L, nov14Header.dailyNet)
        assertEquals(2, nov14Header.transactionCount)

        // Same-day items ordered by id descending (id=2 before id=1)
        val firstRow = items[2] as TransactionListItem.TransactionRow
        val secondRow = items[3] as TransactionListItem.TransactionRow
        assertEquals(2, firstRow.transaction.id)
        assertEquals(1, secondRow.transaction.id)

        val nov13Header = items[4] as TransactionListItem.DayHeader
        assertEquals("2026-11-13", nov13Header.dateKey)
        assertEquals(-18_000L, nov13Header.dailyNet)

        val octHeader = items[6] as TransactionListItem.MonthHeader
        assertEquals("2026-10", octHeader.monthKey)
        assertEquals(0L, octHeader.totalIncome)
        assertEquals(150_000L, octHeader.totalExpense)
        assertTrue(octHeader.hasTopGap)
    }

    @Test
    fun `filterTransactions matches query across title category and description`() {
        val byDesc = AllTransactionsListBuilder.filterTransactions(
            sampleTransactions,
            AllTransactionsFilter(query = "beskabean")
        )
        assertEquals(listOf(1), byDesc.map { it.id })

        val byCategory = AllTransactionsListBuilder.filterTransactions(
            sampleTransactions,
            AllTransactionsFilter(query = "transport")
        )
        assertEquals(listOf(3), byCategory.map { it.id })
    }

    @Test
    fun `filterTransactions combines type and category filters`() {
        val expensesInTagihan = AllTransactionsListBuilder.filterTransactions(
            sampleTransactions,
            AllTransactionsFilter(type = TransactionTypeFilter.EXPENSE, category = "Tagihan")
        )
        assertEquals(listOf(4), expensesInTagihan.map { it.id })

        val incomeInTagihan = AllTransactionsListBuilder.filterTransactions(
            sampleTransactions,
            AllTransactionsFilter(type = TransactionTypeFilter.INCOME, category = "Tagihan")
        )
        assertTrue(incomeInTagihan.isEmpty())
    }

    @Test
    fun `extractCategories respects active type filter and deduplicates`() {
        assertEquals(
            listOf("Makan & Minum", "Tagihan", "Transport"),
            AllTransactionsListBuilder.extractCategories(sampleTransactions, TransactionTypeFilter.EXPENSE)
        )
        assertEquals(
            listOf("Gaji"),
            AllTransactionsListBuilder.extractCategories(sampleTransactions, TransactionTypeFilter.INCOME)
        )
    }
}
