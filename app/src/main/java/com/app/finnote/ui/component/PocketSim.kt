package com.app.finnote.ui.component

import kotlin.math.abs

/** Pegas satu dimensi; nilai dan kecepatan dalam satuan bebas. */
class Spring(
    private val stiffness: Float,
    private val damping: Float,
    var value: Float = 0f
) {
    var velocity = 0f

    fun step(dt: Float, target: Float) {
        velocity += (stiffness * (target - value) - damping * velocity) * dt
        value += velocity * dt
    }

    fun isSettled(target: Float, positionEps: Float, velocityEps: Float): Boolean =
        abs(target - value) < positionEps && abs(velocity) < velocityEps

    fun snap(target: Float) {
        value = target
        velocity = 0f
    }
}

/** Permukaan cairan sebagai deretan kolom pegas yang saling menarik. */
class SurfaceWaves(val columns: Int) {
    val height = FloatArray(columns)
    val velocity = FloatArray(columns)

    fun poke(index: Int, impulse: Float) {
        if (index in 0 until columns) velocity[index] += impulse
    }

    fun step(dt: Float, slosh: Float) {
        for (i in 0 until columns) {
            val left = height[if (i > 0) i - 1 else i]
            val right = height[if (i < columns - 1) i + 1 else i]
            val push = slosh * (i / (columns - 1f) - 0.5f) * SLOSH_GAIN
            velocity[i] += (-RESTORE * height[i] - DAMPING * velocity[i] +
                SPREAD * (left + right - 2f * height[i]) + push) * dt
        }
        for (i in 0 until columns) {
            height[i] = (height[i] + velocity[i] * dt).coerceIn(-MAX_HEIGHT, MAX_HEIGHT)
        }
    }

    fun isCalm(): Boolean {
        for (i in 0 until columns) {
            if (abs(height[i]) > CALM_HEIGHT || abs(velocity[i]) > CALM_VELOCITY) return false
        }
        return true
    }

    fun clear() {
        height.fill(0f)
        velocity.fill(0f)
    }

    private companion object {
        const val RESTORE = 30f
        const val DAMPING = 1.4f
        const val SPREAD = 900f
        const val SLOSH_GAIN = 6f
        const val MAX_HEIGHT = 14f
        const val CALM_HEIGHT = 0.05f
        const val CALM_VELOCITY = 0.5f
    }
}

/** Simulasi kantong: level terisi, kemiringan, dan riak permukaan dengan langkah waktu tetap. */
class PocketSim(columns: Int = 44) {
    val level = Spring(stiffness = 60f, damping = 12f)
    val tilt = Spring(stiffness = 90f, damping = 7f)
    val waves = SurfaceWaves(columns)
    private var carry = 0f

    fun advance(dt: Float, levelTarget: Float, tiltTarget: Float) {
        carry += dt.coerceIn(0f, MAX_FRAME)
        while (carry >= STEP) {
            level.step(STEP, levelTarget)
            tilt.step(STEP, tiltTarget)
            waves.step(STEP, tilt.velocity)
            carry -= STEP
        }
        if (level.isSettled(levelTarget, LEVEL_EPS, LEVEL_VELOCITY_EPS)) level.snap(levelTarget)
    }

    fun isSettled(levelTarget: Float, tiltTarget: Float): Boolean =
        level.isSettled(levelTarget, LEVEL_EPS, LEVEL_VELOCITY_EPS) &&
            tilt.isSettled(tiltTarget, 0.05f, 0.5f) &&
            waves.isCalm()

    fun snapTo(levelTarget: Float) {
        level.snap(levelTarget)
        tilt.snap(0f)
        waves.clear()
        carry = 0f
    }

    companion object {
        const val STEP = 1f / 120f
        const val MAX_FRAME = 1f / 30f
        private const val LEVEL_EPS = 4e-4f
        private const val LEVEL_VELOCITY_EPS = 4e-3f
    }
}
