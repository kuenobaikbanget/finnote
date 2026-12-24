package com.app.finnote.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketSimTest {

    private fun run(sim: PocketSim, seconds: Float, level: Float, tilt: Float) {
        var t = 0f
        while (t < seconds) {
            sim.advance(1f / 60f, level, tilt)
            t += 1f / 60f
        }
    }

    @Test
    fun level_convergesToTarget_andSettles() {
        val sim = PocketSim()
        run(sim, 4f, 0.6f, 0f)
        assertEquals(0.6f, sim.level.value, 1e-3f)
        assertTrue(sim.isSettled(0.6f, 0f))
    }

    @Test
    fun level_overshootStaysModest() {
        val sim = PocketSim()
        var peak = 0f
        repeat(300) {
            sim.advance(1f / 60f, 0.5f, 0f)
            peak = maxOf(peak, sim.level.value)
        }
        assertTrue("overshoot $peak", peak < 0.56f)
    }

    @Test
    fun waves_poke_ripplesThenCalms() {
        val sim = PocketSim()
        sim.waves.poke(22, -150f)
        sim.advance(1f / 60f, 0f, 0f)
        assertFalse(sim.waves.isCalm())
        run(sim, 8f, 0f, 0f)
        assertTrue(sim.waves.isCalm())
    }

    @Test
    fun waves_stayBounded_underViolentTilt() {
        val sim = PocketSim()
        repeat(600) { i -> sim.advance(1f / 60f, 0.5f, if (i % 20 < 10) 20f else -20f) }
        assertTrue(sim.waves.height.all { it in -14f..14f })
        assertTrue(sim.tilt.value in -40f..40f)
    }

    @Test
    fun snapTo_clearsMotion() {
        val sim = PocketSim()
        sim.waves.poke(10, 100f)
        sim.advance(0.05f, 0.3f, 15f)
        sim.snapTo(0.8f)
        assertEquals(0.8f, sim.level.value, 0f)
        assertEquals(0f, sim.tilt.value, 0f)
        assertTrue(sim.waves.isCalm())
    }

    @Test
    fun advance_ignoresHugeFrameGaps() {
        val sim = PocketSim()
        sim.advance(10f, 1f, 0f)
        assertTrue(sim.level.value < 0.5f)
    }
}
