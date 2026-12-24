package com.app.finnote.model

internal object ExpenseCategories {
    val primary = listOf("Makan & Minum", "Transport", "Belanja", "Tagihan")
    val secondary = listOf("Kos/Sewa", "Pendidikan", "Hiburan", "Kesehatan", "Hadiah", "Lainnya")
    val all = primary + secondary
}
