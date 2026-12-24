package com.app.finnote.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TransactionTest {

    @Test
    fun transaction_defaults() {
        val tx = Transaction(
            title = "Test",
            amount = 1000,
            date = "2024-05-01",
            type = "expense"
        )
        assertEquals(0, tx.id)
        assertEquals("", tx.category)
        assertEquals("", tx.description)
    }
}
