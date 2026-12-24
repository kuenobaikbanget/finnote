package com.app.finnote.ui.component

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.app.finnote.R

/**
 * Draws the bottom-nav active pill at an animated rect.
 *
 * The rect updates invalidate only — no measure/layout passes mid-flight — so the
 * highlight glides at full frame rate while [BottomNavController] morphs the tabs.
 * Corner radius is always half the height: a perfect pill at any width.
 */
class NavIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.nav_tab_active_bg)
    }
    private val rect = RectF()

    val hasRect: Boolean
        get() = !rect.isEmpty

    fun rect(): RectF = RectF(rect)

    fun setRect(rect: RectF) {
        this.rect.set(rect)
        invalidate()
    }

    fun setRect(left: Float, top: Float, right: Float, bottom: Float) {
        rect.set(left, top, right, bottom)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (rect.isEmpty) return
        val radius = rect.height() / 2f
        canvas.drawRoundRect(rect, radius, radius, paint)
    }
}
