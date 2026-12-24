package com.app.finnote.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TopBarEffectsTest {

    @Test
    fun pillStaging_endpointsMatchBounds() {
        assertEquals(0f, TopBarEffects.pillFillProgress(0f), 1e-5f)
        assertEquals(0f, TopBarEffects.pillBorderProgress(0f), 1e-5f)
        assertEquals(0f, TopBarEffects.pillElevationProgress(0f), 1e-5f)

        assertEquals(1f, TopBarEffects.pillFillProgress(1f), 1e-5f)
        assertEquals(1f, TopBarEffects.pillBorderProgress(1f), 1e-5f)
        assertEquals(1f, TopBarEffects.pillElevationProgress(1f), 1e-5f)
    }

    @Test
    fun pillStaging_fillSolidifiesBeforeElevationLifts() {
        // While fill is still translucent (< 0.60), elevation must stay 0 so shadow never bleeds through.
        for (step in 0..60) {
            val t = step / 100f
            assertEquals("elevation at t=$t", 0f, TopBarEffects.pillElevationProgress(t), 1e-5f)
        }
        // By the time elevation starts lifting past 0.65, fill is already fully opaque.
        assertEquals(1f, TopBarEffects.pillFillProgress(0.65f), 1e-5f)
        assertTrue(TopBarEffects.pillElevationProgress(0.8f) > 0f)
    }

    @Test
    fun pillStaging_allCurvesAreMonotonic() {
        var prevFill = 0f
        var prevBorder = 0f
        var prevElev = 0f
        for (step in 1..100) {
            val t = step / 100f
            val fill = TopBarEffects.pillFillProgress(t)
            val border = TopBarEffects.pillBorderProgress(t)
            val elev = TopBarEffects.pillElevationProgress(t)
            assertTrue("fill monotonic at t=$t", fill >= prevFill)
            assertTrue("border monotonic at t=$t", border >= prevBorder)
            assertTrue("elevation monotonic at t=$t", elev >= prevElev)
            prevFill = fill
            prevBorder = border
            prevElev = elev
        }
    }
}
