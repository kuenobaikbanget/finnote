package com.app.finnote.ui.component

import kotlin.math.roundToInt

enum class PocketState { Roomy, Thin, Low, AtLimit, Over, Unset }

object PocketGaugeMath {
    private const val ROOMY_ABOVE = 0.5f
    private const val THIN_ABOVE = 0.25f
    private const val LOW_ABOVE = 0.08f

    fun level(remaining: Int, limit: Int): Float {
        if (limit <= 0) return 0f
        return (remaining.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
    }

    fun stateOf(remaining: Int, limit: Int, expense: Int): PocketState {
        if (limit <= 0) return PocketState.Unset
        if (expense > limit) return PocketState.Over
        val level = level(remaining, limit)
        return when {
            level > ROOMY_ABOVE -> PocketState.Roomy
            level > THIN_ABOVE -> PocketState.Thin
            level > LOW_ABOVE -> PocketState.Low
            else -> PocketState.AtLimit
        }
    }

    fun daysLeftInMonth(dayOfMonth: Int, lengthOfMonth: Int): Int =
        (lengthOfMonth - dayOfMonth + 1).coerceAtLeast(1)

    fun dailyAllowance(remaining: Int, daysLeft: Int): Int =
        if (remaining <= 0) 0 else remaining / daysLeft.coerceAtLeast(1)

    fun compactRupiah(amount: Int): String {
        val value = amount.coerceAtLeast(0)
        return when {
            value >= 1_000_000 -> {
                val tenths = (value / 100_000.0).roundToInt()
                val whole = tenths / 10
                val decimal = tenths % 10
                if (decimal == 0) "Rp${whole}jt" else "Rp$whole,${decimal}jt"
            }
            value >= 1_000 -> {
                val thousands = (value / 1_000.0).roundToInt()
                if (thousands >= 1_000) "Rp1jt" else "Rp${thousands}rb"
            }
            else -> "Rp$value"
        }
    }

    /** Interpolasi linear ARGB per kanal. */
    fun mixColor(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        fun channel(shift: Int): Int {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            return (a + (b - a) * f).roundToInt().coerceIn(0, 255)
        }
        return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Warna cairan untuk level [level] dari daftar [colors] yang diletakkan pada [stops]. */
    fun colorAt(level: Float, stops: FloatArray, colors: IntArray): Int {
        require(stops.size == colors.size && stops.isNotEmpty())
        val l = level.coerceIn(0f, 1f)
        for (i in 1 until stops.size) {
            if (l <= stops[i]) {
                val span = stops[i] - stops[i - 1]
                return mixColor(colors[i - 1], colors[i], if (span <= 0f) 1f else (l - stops[i - 1]) / span)
            }
        }
        return colors.last()
    }
}
