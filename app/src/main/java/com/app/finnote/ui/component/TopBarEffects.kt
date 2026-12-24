package com.app.finnote.ui.component

import android.animation.ValueAnimator
import android.graphics.Color
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import com.app.finnote.R
import com.google.android.material.card.MaterialCardView
import kotlin.math.abs

/**
 * Shared edge-to-edge inset and floating-capsule scroll choreography for top headers.
 * Keeps the header background transparent on scroll while lifting the left title/brand
 * into a matching floating capsule so scrolling content never clashes behind it.
 */
object TopBarEffects {
    const val HEADER_HEIGHT_DP = 64
    private const val PILL_ENTER_TRIGGER_DP = 6f
    private const val PILL_EXIT_TRIGGER_DP = 2f
    private const val PILL_ENTER_MS = 280L
    private const val PILL_EXIT_MS = 200L
    private const val PILL_MIN_ANIM_MS = 60L
    private const val COMPACT_TRIGGER_DP = 48f
    private const val COMPACT_SHIFT_DP = -3f
    private const val DIRECTION_THRESHOLD_DP = 3f
    private const val COMPACT_ANIM_MS = 220L
    private const val PILL_ELEVATION_DP = 2f

    val EMPHASIZED_DECEL = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
    val FAST_EXIT = PathInterpolator(0.4f, 0f, 1f, 1f)
    val SMOOTH_EXIT = PathInterpolator(0.2f, 0f, 0.1f, 1f)

    fun applyPinnedHeaderInsets(
        header: View,
        scrollContent: View,
        headerHeightDp: Int = HEADER_HEIGHT_DP,
        onStatusBarTopApplied: (Int) -> Unit = {}
    ) {
        val contentPadLeft = scrollContent.paddingLeft
        val contentPadTop = scrollContent.paddingTop
        val contentPadRight = scrollContent.paddingRight
        val contentPadBottom = scrollContent.paddingBottom

        val density = header.resources.displayMetrics.density
        val baseHeightPx = (headerHeightDp * density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(header) { target, insets ->
            val statusTop = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            target.layoutParams = target.layoutParams.apply {
                height = baseHeightPx + statusTop
            }
            scrollContent.setPadding(
                contentPadLeft,
                contentPadTop + statusTop,
                contentPadRight,
                contentPadBottom
            )
            onStatusBarTopApplied(statusTop)
            insets
        }
        ViewCompat.requestApplyInsets(header)
    }

    fun bindFloatingHeaderOnScroll(
        scrollView: NestedScrollView,
        headerContent: View,
        leftPill: MaterialCardView,
        onScrolled: ((scrollY: Int) -> Unit)? = null
    ) {
        val context = scrollView.context
        val density = scrollView.resources.displayMetrics.density
        val pillEnterTriggerPx = PILL_ENTER_TRIGGER_DP * density
        val pillExitTriggerPx = PILL_EXIT_TRIGGER_DP * density
        val compactTriggerPx = COMPACT_TRIGGER_DP * density
        val compactShiftPx = COMPACT_SHIFT_DP * density
        val dirThresholdPx = DIRECTION_THRESHOLD_DP * density
        val pillElevationPx = PILL_ELEVATION_DP * density

        val pillBgColor = ContextCompat.getColor(context, R.color.nav_pill_background)
        val pillBorderColor = ContextCompat.getColor(context, R.color.nav_pill_border)
        val targetBgAlpha = Color.alpha(pillBgColor)
        val targetBorderAlpha = Color.alpha(pillBorderColor)

        var currentPillProgress = 0f
        var isPillShown = false
        var pillAnimator: ValueAnimator? = null

        fun applyLeftPillProgress(progress: Float) {
            val clamped = progress.coerceIn(0f, 1f)
            currentPillProgress = clamped
            val fillFactor = pillFillProgress(clamped)
            val borderFactor = pillBorderProgress(clamped)
            val elevationFactor = pillElevationProgress(clamped)

            leftPill.setCardBackgroundColor(
                ColorUtils.setAlphaComponent(pillBgColor, (targetBgAlpha * fillFactor).toInt())
            )
            leftPill.strokeColor =
                ColorUtils.setAlphaComponent(pillBorderColor, (targetBorderAlpha * borderFactor).toInt())
            leftPill.cardElevation = lerp(0f, pillElevationPx, elevationFactor)
        }

        fun setPillShown(targetShown: Boolean, animate: Boolean = true) {
            if (isPillShown == targetShown && (animate || pillAnimator == null)) return
            isPillShown = targetShown
            pillAnimator?.cancel()
            pillAnimator = null
            val targetProgress = if (targetShown) 1f else 0f
            if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
                applyLeftPillProgress(targetProgress)
                return
            }
            val startProgress = currentPillProgress
            val distance = abs(targetProgress - startProgress)
            if (distance < 0.001f) {
                applyLeftPillProgress(targetProgress)
                return
            }
            val baseDuration = if (targetShown) PILL_ENTER_MS else PILL_EXIT_MS
            val durationMs = (baseDuration * distance).toLong().coerceAtLeast(PILL_MIN_ANIM_MS)
            pillAnimator = ValueAnimator.ofFloat(startProgress, targetProgress).apply {
                duration = durationMs
                interpolator = if (targetShown) EMPHASIZED_DECEL else SMOOTH_EXIT
                addUpdateListener { anim ->
                    applyLeftPillProgress(anim.animatedValue as Float)
                }
                start()
            }
        }

        // Start completely unboxed at rest over the top canvas.
        applyLeftPillProgress(0f)

        if (scrollView.isLaidOut) {
            if (scrollView.scrollY >= pillEnterTriggerPx) {
                setPillShown(true, animate = false)
            }
        } else {
            scrollView.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(
                    v: View, left: Int, top: Int, right: Int, bottom: Int,
                    oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int
                ) {
                    scrollView.removeOnLayoutChangeListener(this)
                    if (scrollView.scrollY >= pillEnterTriggerPx) {
                        setPillShown(true, animate = false)
                    }
                }
            })
        }

        var isCompacted = false
        var compactAnimator: ValueAnimator? = null

        fun setCompacted(targetCompact: Boolean) {
            if (isCompacted == targetCompact) return
            isCompacted = targetCompact
            compactAnimator?.cancel()
            val targetY = if (targetCompact) compactShiftPx else 0f
            if (!ValueAnimator.areAnimatorsEnabled()) {
                headerContent.translationY = 0f
                return
            }
            val startY = headerContent.translationY
            compactAnimator = ValueAnimator.ofFloat(startY, targetY).apply {
                duration = COMPACT_ANIM_MS
                interpolator = EMPHASIZED_DECEL
                addUpdateListener { anim ->
                    headerContent.translationY = anim.animatedValue as Float
                }
                start()
            }
        }

        headerContent.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                pillAnimator?.cancel()
                pillAnimator = null
                compactAnimator?.cancel()
                compactAnimator = null
            }
        })

        scrollView.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                if (!isPillShown && scrollY >= pillEnterTriggerPx) {
                    setPillShown(true)
                } else if (isPillShown && scrollY <= pillExitTriggerPx) {
                    setPillShown(false)
                }

                val dy = scrollY - oldScrollY
                if (scrollY <= compactTriggerPx) {
                    setCompacted(false)
                } else if (dy > dirThresholdPx) {
                    setCompacted(true)
                } else if (dy < -dirThresholdPx) {
                    setCompacted(false)
                }

                onScrolled?.invoke(scrollY)
            }
        )
    }

    /** Fill solidifies before elevation lifts so shadow never bleeds through a translucent pill. */
    internal fun pillFillProgress(progress: Float): Float = smoothRange(progress, 0f, 0.65f)

    internal fun pillBorderProgress(progress: Float): Float = smoothRange(progress, 0.20f, 0.85f)

    internal fun pillElevationProgress(progress: Float): Float = smoothRange(progress, 0.60f, 1.0f)

    fun smoothstep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun smoothRange(t: Float, start: Float, end: Float): Float {
        return smoothstep((t - start) / (end - start))
    }

    fun lerp(start: Float, end: Float, t: Float): Float = start + ((end - start) * t)
}
