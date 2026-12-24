package com.app.finnote.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketGaugeMathTest {

    @Test
    fun level_isClampedAndZeroWithoutLimit() {
        assertEquals(0.625f, PocketGaugeMath.level(2_500_000, 4_000_000), 1e-6f)
        assertEquals(1f, PocketGaugeMath.level(9_000_000, 4_000_000), 0f)
        assertEquals(0f, PocketGaugeMath.level(-5, 4_000_000), 0f)
        assertEquals(0f, PocketGaugeMath.level(100, 0), 0f)
    }

    @Test
    fun stateOf_followsThresholds() {
        val limit = 1_000
        assertEquals(PocketState.Roomy, PocketGaugeMath.stateOf(600, limit, 400))
        assertEquals(PocketState.Thin, PocketGaugeMath.stateOf(400, limit, 600))
        assertEquals(PocketState.Low, PocketGaugeMath.stateOf(150, limit, 850))
        assertEquals(PocketState.AtLimit, PocketGaugeMath.stateOf(50, limit, 950))
        assertEquals(PocketState.AtLimit, PocketGaugeMath.stateOf(0, limit, 1_000))
        assertEquals(PocketState.Over, PocketGaugeMath.stateOf(0, limit, 1_200))
        assertEquals(PocketState.Unset, PocketGaugeMath.stateOf(0, 0, 500))
    }

    @Test
    fun daysLeft_includesToday_andNeverDropsBelowOne() {
        assertEquals(23, PocketGaugeMath.daysLeftInMonth(9, 31))
        assertEquals(1, PocketGaugeMath.daysLeftInMonth(31, 31))
        assertEquals(1, PocketGaugeMath.daysLeftInMonth(40, 31))
    }

    @Test
    fun dailyAllowance_dividesRemaining() {
        assertEquals(100_000, PocketGaugeMath.dailyAllowance(2_300_000, 23))
        assertEquals(0, PocketGaugeMath.dailyAllowance(0, 10))
        assertEquals(500, PocketGaugeMath.dailyAllowance(500, 0))
    }

    @Test
    fun compactRupiah_usesIndonesianUnits() {
        assertEquals("Rp2,5jt", PocketGaugeMath.compactRupiah(2_500_000))
        assertEquals("Rp4jt", PocketGaugeMath.compactRupiah(4_000_000))
        assertEquals("Rp10jt", PocketGaugeMath.compactRupiah(9_960_000))
        assertEquals("Rp114rb", PocketGaugeMath.compactRupiah(113_636))
        assertEquals("Rp1jt", PocketGaugeMath.compactRupiah(999_600))
        assertEquals("Rp950", PocketGaugeMath.compactRupiah(950))
        assertEquals("Rp0", PocketGaugeMath.compactRupiah(-10))
    }

    @Test
    fun mixColor_interpolatesEachChannel() {
        assertEquals(0xFF808080.toInt(), PocketGaugeMath.mixColor(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(0xFF102030.toInt(), PocketGaugeMath.mixColor(0xFF102030.toInt(), 0xFFFFFFFF.toInt(), 0f))
        assertEquals(0xFFFFFFFF.toInt(), PocketGaugeMath.mixColor(0xFF102030.toInt(), 0xFFFFFFFF.toInt(), 2f))
    }

    @Test
    fun colorAt_hitsStopsAndBlendsBetween() {
        val stops = floatArrayOf(0f, 0.5f, 1f)
        val colors = intArrayOf(0xFF000000.toInt(), 0xFF808080.toInt(), 0xFFFFFFFF.toInt())
        assertEquals(0xFF000000.toInt(), PocketGaugeMath.colorAt(0f, stops, colors))
        assertEquals(0xFF808080.toInt(), PocketGaugeMath.colorAt(0.5f, stops, colors))
        assertEquals(0xFFFFFFFF.toInt(), PocketGaugeMath.colorAt(1.4f, stops, colors))
        assertTrue(PocketGaugeMath.colorAt(0.25f, stops, colors) in 0xFF404040.toInt()..0xFF404040.toInt())
    }
}
