package com.app.finnote.ui.component

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.provider.Settings
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import com.app.finnote.R
import com.google.android.material.button.MaterialButton
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min

/** A single transaction's feedback, kept outside the fragment so completion survives navigation. */
class StatusPillView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {
    enum class Status { Loading, Success, Error }

    private val density = resources.displayMetrics.density
    private val content: View
    private val titleView: TextView
    private val detailView: TextView
    private val actionView: MaterialButton
    private val glyph = StatusGlyphView(context)
    private val surface = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.white)
    }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.divider_mist)
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val shape = RectF()
    private val clip = Path()
    private val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    private val exitEasing = PathInterpolator(0.4f, 0f, 1f, 1f)
    private var status: Status? = null
    private var maxVisualWidth = 0f
    private var action: (() -> Unit)? = null
    private var motion: ValueAnimator? = null
    private var generation = 0
    private var visualWidth = 0f
    private var visualHeight = 0f
    private var timeoutPosted = false
    private val timeout = Runnable {
        timeoutPosted = false
        dismiss()
    }

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        visibility = GONE
        LayoutInflater.from(context).inflate(R.layout.view_status_pill, this, true)
        content = findViewById(R.id.statusContent)
        titleView = findViewById(R.id.statusTitle)
        detailView = findViewById(R.id.statusDetail)
        actionView = findViewById(R.id.statusAction)
        findViewById<FrameLayout>(R.id.statusIconSlot).addView(glyph,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        content.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        content.accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
        titleView.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        detailView.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        actionView.setOnClickListener { action?.invoke() }
    }

    fun show(
        status: Status,
        title: CharSequence,
        detail: CharSequence? = null,
        actionLabel: CharSequence? = null,
        action: (() -> Unit)? = null
    ) {
        this.action = action
        val hasAction = action != null && !actionLabel.isNullOrBlank()
        if (this.status == status && visibility == VISIBLE && titleView.text == title &&
            detailView.text == (detail ?: "") && actionView.isShown == hasAction) return
        val entering = visibility != VISIBLE || this.status == null
        val ticket = ++generation
        cancelTimeout()
        motion?.cancel()
        this.status = status
        titleView.text = title
        detailView.text = detail ?: ""
        detailView.visibility = if (detail.isNullOrBlank()) GONE else VISIBLE
        actionView.text = actionLabel ?: ""
        actionView.visibility = if (hasAction) VISIBLE else GONE
        content.contentDescription = if (detail.isNullOrBlank()) title else "$title. $detail"
        glyph.setStatus(status)
        visibility = VISIBLE
        content.alpha = if (motionEnabled()) 0f else 1f
        requestLayout()
        doOnLayout {
            if (ticket != generation || this.status == null) return@doOnLayout
            morph(entering, ticket)
        }
    }

    fun dismiss(immediate: Boolean = false) {
        cancelTimeout()
        if (visibility != VISIBLE) return
        val ticket = ++generation
        motion?.cancel()
        status = null
        action = null
        glyph.stop()
        if (immediate || !motionEnabled() || !isShown) {
            finishDismissal()
            return
        }
        val fromWidth = visualWidth
        val fromHeight = visualHeight
        val fromAlpha = alpha
        motion = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 180L
            interpolator = exitEasing
            addUpdateListener {
                val p = it.animatedValue as Float
                visualWidth = fromWidth + (40f * density - fromWidth) * p
                visualHeight = fromHeight + (8f * density - fromHeight) * p
                alpha = fromAlpha * (1f - p)
                content.alpha = 1f - p
                translationY = -6f * density * p
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (ticket == generation) finishDismissal()
                }
            })
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxWidth = (360f * density).toInt()
        val available = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) maxWidth
            else min(MeasureSpec.getSize(widthMeasureSpec), maxWidth)
        maxVisualWidth = available.toFloat()
        super.onMeasure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST), heightMeasureSpec)
    }

    override fun onDraw(canvas: Canvas) {
        shape.set((width - visualWidth) / 2f, 0f, (width + visualWidth) / 2f, visualHeight)
        val radius = min(28f * density, visualHeight / 2f)
        canvas.drawRoundRect(shape, radius, radius, surface)
        shape.inset(density / 2f, density / 2f)
        canvas.drawRoundRect(shape, radius, radius, border)
    }

    override fun dispatchDraw(canvas: Canvas) {
        val save = canvas.save()
        clip.reset()
        clip.addRoundRect(shape, min(28f * density, visualHeight / 2f),
            min(28f * density, visualHeight / 2f), Path.Direction.CW)
        canvas.clipPath(clip)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }

    private fun morph(entering: Boolean, ticket: Int) {
        val targetWidth = width.toFloat()
        val targetHeight = height.toFloat()
        val fromWidth = if (entering) 44f * density else visualWidth
        val fromHeight = if (entering) 12f * density else visualHeight
        val fromAlpha = if (entering) 0f else alpha
        if (!motionEnabled() || windowVisibility != VISIBLE) {
            visualWidth = targetWidth
            visualHeight = targetHeight
            alpha = 1f
            translationY = 0f
            content.alpha = 1f
            glyph.reveal = 1f
            invalidate()
            scheduleTimeout()
            return
        }
        motion = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (entering) 460L else 360L
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener {
                val p = it.animatedValue as Float
                // One restrained, damped overshoot. Text never stretches with the container.
                val spring = if (p == 1f) 1f else (1.0 - exp(-8.0 * p) * cos(10.0 * p)).toFloat()
                visualWidth = (fromWidth + (targetWidth - fromWidth) * spring).coerceAtMost(maxVisualWidth)
                visualHeight = fromHeight + (targetHeight - fromHeight) * spring
                alpha = fromAlpha + (1f - fromAlpha) * (p * 5f).coerceAtMost(1f)
                translationY = if (entering) -10f * density * (1f - spring) else 0f
                content.alpha = ((p - 0.12f) / 0.5f).coerceIn(0f, 1f)
                glyph.reveal = ((p - 0.24f) / 0.65f).coerceIn(0f, 1f)
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (ticket != generation) return
                    visualWidth = targetWidth
                    visualHeight = targetHeight
                    content.alpha = 1f
                    glyph.reveal = 1f
                    invalidate()
                    scheduleTimeout()
                }
            })
            start()
        }
    }

    private fun scheduleTimeout() {
        if (timeoutPosted || !isShown || windowVisibility != VISIBLE) return
        val current = status ?: return
        if (current == Status.Loading || (current == Status.Error && accessibility.isTouchExplorationEnabled)) return
        val base = if (current == Status.Success) 3_000 else 8_000
        val flags = AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_ICONS or
            (if (action != null) AccessibilityManager.FLAG_CONTENT_CONTROLS else 0)
        val duration = if (Build.VERSION.SDK_INT >= 29) accessibility.getRecommendedTimeoutMillis(base, flags) else base
        timeoutPosted = true
        postDelayed(timeout, duration.toLong())
    }

    private fun cancelTimeout() {
        removeCallbacks(timeout)
        timeoutPosted = false
    }

    private fun finishDismissal() {
        visibility = GONE
        alpha = 1f
        translationY = 0f
        visualWidth = 0f
        visualHeight = 0f
        motion = null
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        // View's constructor can dispatch this before child initialization.
        if (childCount == 0) return
        if (visibility != VISIBLE) {
            ++generation
            motion?.cancel()
            cancelTimeout()
            glyph.stop()
            if (status == null) finishDismissal() else {
                visualWidth = width.toFloat()
                visualHeight = height.toFloat()
                alpha = 1f
                translationY = 0f
                content.alpha = 1f
                glyph.reveal = 1f
            }
        } else if (status != null) {
            glyph.resume()
            scheduleTimeout()
        }
    }

    override fun onDetachedFromWindow() {
        ++generation
        motion?.cancel()
        cancelTimeout()
        glyph.stop()
        action = null
        super.onDetachedFromWindow()
    }

    private fun motionEnabled(): Boolean = if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
        else Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
}
