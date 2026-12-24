package com.app.finnote.ui.component

import android.content.Context
import androidx.core.content.ContextCompat
import com.app.finnote.R

/** Warna cairan per level; nilai terang/gelap datang dari resource sehingga ikut tema. */
class PocketPalette(context: Context) {
    private val colors = intArrayOf(
        R.color.pocket_liquid_empty,
        R.color.pocket_liquid_low,
        R.color.pocket_liquid_thin,
        R.color.pocket_liquid_fair,
        R.color.pocket_liquid_roomy,
        R.color.pocket_liquid_full
    ).map { ContextCompat.getColor(context, it) }.toIntArray()

    val depth: Int = ContextCompat.getColor(context, R.color.pocket_liquid_depth)
    val ink: Int = ContextCompat.getColor(context, R.color.pocket_liquid_ink)

    fun liquid(level: Float): Int = PocketGaugeMath.colorAt(level, STOPS, colors)

    private companion object {
        val STOPS = floatArrayOf(0f, 0.15f, 0.32f, 0.5f, 0.72f, 1f)
    }
}
