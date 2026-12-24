package com.app.finnote.ui

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Keep entry and receipt content readable without stretching across expanded windows. */
internal fun View.limitTransactionContentWidth(
    content: View,
    footer: View,
    header: View? = null,
    back: View? = null
) {
    // In a short window, fixed actions plus system/navigation bars can consume the
    // entire viewport at large font sizes. Keep every field and action scrollable.
    if (resources.configuration.screenHeightDp < 480) {
        (footer.parent as ViewGroup).removeView(footer)
        footer.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (16 * resources.displayMetrics.density).toInt() }
        (content as ViewGroup).addView(footer)
    }
    val maxWidth = (600 * resources.displayMetrics.density).toInt()
    val backGutter = (8 * resources.displayMetrics.density).toInt()
    fun constrain(child: View?, available: Int) {
        if (child == null) return
        val params = child.layoutParams
        val margins = params as? ViewGroup.MarginLayoutParams
        val targetWidth = (minOf(available, maxWidth) -
            (margins?.leftMargin ?: 0) - (margins?.rightMargin ?: 0)).coerceAtLeast(0)
        if (params.width == targetWidth) return
        params.width = targetWidth
        when (params) {
            is LinearLayout.LayoutParams -> params.gravity = Gravity.CENTER_HORIZONTAL
            is FrameLayout.LayoutParams -> params.gravity = Gravity.CENTER_HORIZONTAL
        }
        child.layoutParams = params
    }
    addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        val available = width - paddingLeft - paddingRight
        constrain(header, available)
        constrain(content, available)
        val footerSpace = if (footer.parent === content) {
            minOf(available, maxWidth) - content.paddingLeft - content.paddingRight
        } else {
            available
        }
        constrain(footer, footerSpace)
        back?.let {
            val params = it.layoutParams as ViewGroup.MarginLayoutParams
            val margin = (available - minOf(available, maxWidth)) / 2 + backGutter
            if (params.marginStart != margin) {
                params.marginStart = margin
                it.layoutParams = params
            }
        }
    }
}
