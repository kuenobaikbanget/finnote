package com.app.finnote.model

data class MonthlySummary(
    val month: String,
    val income: Long,
    val expense: Long,
    val limit: Long,
    val remaining: Long
)
