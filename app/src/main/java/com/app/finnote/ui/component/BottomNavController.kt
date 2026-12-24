package com.app.finnote.ui.component

import android.animation.ValueAnimator
import android.graphics.RectF
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.TextView
import androidx.core.view.doOnNextLayout
import com.app.finnote.R
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener

/**
 * Floating pill bottom nav: the active tab expands to icon + label while idle tabs stay
 * icon-only, and a rounded highlight glides between tabs.
 *
 * One [ValueAnimator] drives the whole switch — highlight rect, label widths, fades —
 * on a Material emphasized easing, so nothing snaps first and chases later. The
 * highlight is drawn by [NavIndicatorView] (invalidate only, no layout passes
 * mid-flight). When the system disables animations (reduced motion), selection snaps
 * instantly with no crossfade.
 */
class BottomNavController(
    private val root: View,
    private val onTabSelected: (tabId: Int) -> Unit,
    onAddClicked: () -> Unit,
) {
    private val indicator: NavIndicatorView = root.findViewById(R.id.navIndicator)
    private val tabsRow: View = root.findViewById(R.id.navTabs)

    private data class Tab(val id: Int, val view: View, val label: TextView)

    private val tabs: List<Tab> = listOf(
        Triple(R.id.btnNavHome, R.id.btnNavHome, R.id.tvNavHomeLabel),
        Triple(R.id.btnNavTransaction, R.id.btnNavTransaction, R.id.tvNavTransactionLabel),
        Triple(R.id.btnNavProfile, R.id.btnNavProfile, R.id.tvNavProfileLabel),
    ).map { (id, viewId, labelId) ->
        val view: View = root.findViewById(viewId)
        Tab(id, view, view.findViewById(labelId))
    }

    private var selectedId: Int = R.id.btnNavHome
    private var flight: ValueAnimator? = null
    /** Destination of the running flight, if any; visuals land here when it ends. */
    private var flyingTo: Tab? = null
    /** Resting label margin from XML; the morph shrinks toward 0 and restores this. */
    private val labelMargin: Int = tabs.first().label.marginStartCompat()

    init {
        tabs.forEach { tab ->
            tab.view.setOnHapticClickListener {
                if (tab.id != selectedId) {
                    onTabSelected(tab.id)
                }
            }
        }
        root.findViewById<View>(R.id.btnNavAdd)
            .setOnHapticClickListener(HapticEvent.PrimaryAction) { onAddClicked() }
        tabsRow.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (flight?.isRunning == true) return@addOnLayoutChangeListener
            snapIndicator()
        }
        // First frame: place the highlight under the default tab with no animation.
        tabsRow.doOnNextLayout { snapIndicator() }
    }

    fun setSelected(tabId: Int, animate: Boolean = true) {
        val target = tabs.firstOrNull { it.id == tabId } ?: return
        // Same tab (e.g. the fragment-resume callback echoing the tap): never interrupt
        // a flight already heading there, and never reland a settled indicator.
        // Only the very first selection (no rect yet) falls through to land.
        if (tabId == selectedId && (flyingTo?.id == tabId || indicator.hasRect)) return
        // Land any running flight first so label states are definitive, not mid-morph.
        finishFlight()
        val previous = tabs.firstOrNull { it.id == selectedId }
        selectedId = tabId
        tabs.forEach { tab -> tab.view.isSelected = tab.id == tabId }
        val start = indicator.rect()
        val laidOut = tabsRow.width > 0 && tabsRow.height > 0 && target.view.width > 0
        if (!ValueAnimator.areAnimatorsEnabled() || !animate || !laidOut || start.isEmpty) {
            landOn(target)
            return
        }
        // Prediction below reads settled bounds; the normal layout pass covers pending
        // changes, and the layout-change listener re-snaps the indicator if a frame lags.
        runFlight(previous, target, start)
    }

    /** Definitive resting state: active label shown at full size, the rest gone. */
    private fun landOn(active: Tab) {
        flyingTo = null
        tabs.forEach { tab ->
            setLabelFull(tab.label, tab.id == active.id)
        }
        snapIndicator()
    }

    /** Cancels the running flight and applies its destination state immediately. */
    private fun finishFlight() {
        val destination = flyingTo ?: return
        flight?.cancel()
        flight = null
        landOn(destination)
    }

    private fun runFlight(previous: Tab?, target: Tab, start: RectF) {
        val density = root.resources.displayMetrics.density
        val enterLabel = target.label
        val exitLabel = previous?.takeIf { it.id != target.id }?.label

        val enterWidth = measureLabel(enterLabel)
        val exitWidth = exitLabel?.let { measureLabel(it) } ?: 0
        val exitMargin = if (exitLabel == null) 0 else labelMargin

        // The pill wraps its content, so tabs pack from the start edge with no centering
        // slack: only width freed *before* the target shifts it. (Tabs carry no minWidth
        // slack either — icon-only tabs are exactly 48dp from padding + icon — so the
        // entering/exiting label widths map 1:1 to tab growth/shrink.)
        val prevIndex = previous?.let(tabs::indexOf) ?: -1
        val targetIndex = tabs.indexOf(target)
        val freedBefore = exitLabel != null && prevIndex < targetIndex
        val endLeft = target.view.left - (if (freedBefore) exitWidth + labelMargin else 0)

        val inset = 2 * density
        val top = tabsRow.top + tabsRow.paddingTop.toFloat()
        val bottom = tabsRow.top + tabsRow.height - tabsRow.paddingBottom.toFloat()
        val end = RectF(
            tabsRow.left + endLeft + inset,
            top,
            tabsRow.left + endLeft + target.view.width + enterWidth + labelMargin - inset,
            bottom,
        )

        // Morph setup: entering starts collapsed and invisible, exiting starts full.
        enterLabel.setLabelWidth(0)
        enterLabel.setLabelMargin(0)
        enterLabel.visibility = View.VISIBLE
        enterLabel.alpha = 0f
        exitLabel?.let {
            it.setLabelWidth(exitWidth)
            it.visibility = View.VISIBLE
        }

        flyingTo = target
        val interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
        flight = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FLIGHT_MS
            this.interpolator = interpolator
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                indicator.setRect(
                    lerp(start.left, end.left, t),
                    start.top,
                    lerp(start.right, end.right, t),
                    start.bottom,
                )
                enterLabel.setLabelWidth((enterWidth * t).toInt())
                enterLabel.setLabelMargin((labelMargin * t).toInt())
                val enterAlpha = smoothRange(t, 0.25f, 0.75f)
                enterLabel.alpha = enterAlpha
                enterLabel.translationX = (1f - enterAlpha) * 6 * density
                if (exitLabel != null) {
                    val rt = 1f - t
                    exitLabel.setLabelWidth((exitWidth * rt).toInt())
                    exitLabel.setLabelMargin((exitMargin * rt).toInt())
                    val exitAlpha = 1f - smoothRange(t, 0f, 0.35f)
                    exitLabel.alpha = exitAlpha
                    exitLabel.translationX = -smoothRange(t, 0f, 0.35f) * 6 * density
                }
            }
            doOnEnd {
                flight = null
                landOn(target)
            }
            start()
        }
    }

    private fun ValueAnimator.doOnEnd(action: () -> Unit) {
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) = action()
        })
    }

    private fun snapIndicator() {
        val target = tabs.firstOrNull { it.id == selectedId } ?: return
        if (target.view.width == 0 || tabsRow.height == 0) return
        val density = root.resources.displayMetrics.density
        val inset = 2 * density
        indicator.setRect(
            tabsRow.left + target.view.left + inset,
            tabsRow.top + tabsRow.paddingTop.toFloat(),
            tabsRow.left + target.view.left + target.view.width - inset,
            tabsRow.top + tabsRow.height - tabsRow.paddingBottom.toFloat(),
        )
    }


    private fun setLabelFull(label: TextView, show: Boolean) {
        label.alpha = 1f
        label.translationX = 0f
        val lp = label.layoutParams as ViewGroup.MarginLayoutParams
        if (lp.width != ViewGroup.LayoutParams.WRAP_CONTENT || lp.marginStart != labelMargin) {
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            lp.marginStart = labelMargin
            label.layoutParams = lp
        }
        val want = if (show) View.VISIBLE else View.GONE
        if (label.visibility != want) label.visibility = want
    }

    /** Full text width regardless of current visibility or animated width. */
    private fun measureLabel(label: TextView): Int {
        label.measure(
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        return label.measuredWidth
    }

    private fun TextView.setLabelWidth(width: Int) {
        val lp = layoutParams as ViewGroup.MarginLayoutParams
        if (lp.width != width) {
            lp.width = width
            layoutParams = lp
        }
    }

    private fun TextView.setLabelMargin(margin: Int) {
        val lp = layoutParams as ViewGroup.MarginLayoutParams
        if (lp.marginStart != margin) {
            lp.marginStart = margin
            layoutParams = lp
        }
    }

    private fun View.marginStartCompat(): Int =
        (layoutParams as ViewGroup.MarginLayoutParams).marginStart

    private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t

    /** 0 before [start], 1 after [end], smoothstep between. */
    private fun smoothRange(t: Float, start: Float, end: Float): Float {
        val x = ((t - start) / (end - start)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private companion object {
        const val FLIGHT_MS = 420L
    }
}
