package com.app.finnote.ui.component

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import com.app.finnote.R
import kotlin.math.max

/**
 * Pill container that sizes itself from the tab row only. The sliding indicator
 * ([NavIndicatorView]) fills the pill but is excluded from measurement — otherwise its
 * match_parent size stretches the pill full-width and leaves dead space around the tabs.
 */
class NavPillLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val indicator = findViewById<View>(R.id.navIndicator)
        if (indicator == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        var maxWidth = 0
        var maxHeight = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child === indicator) continue
            measureChildWithMargins(child, widthMeasureSpec, 0, heightMeasureSpec, 0)
            val lp = child.layoutParams as LayoutParams
            maxWidth = max(maxWidth, child.measuredWidth + lp.leftMargin + lp.rightMargin)
            maxHeight = max(maxHeight, child.measuredHeight + lp.topMargin + lp.bottomMargin)
        }
        maxWidth += paddingLeft + paddingRight
        maxHeight += paddingTop + paddingBottom
        maxWidth = max(maxWidth, suggestedMinimumWidth)
        maxHeight = max(maxHeight, suggestedMinimumHeight)
        val width = resolveSize(maxWidth, widthMeasureSpec)
        val height = resolveSize(maxHeight, heightMeasureSpec)
        setMeasuredDimension(width, height)
        indicator.measure(
            MeasureSpec.makeMeasureSpec(max(0, width - paddingLeft - paddingRight), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(max(0, height - paddingTop - paddingBottom), MeasureSpec.EXACTLY),
        )
    }
}
