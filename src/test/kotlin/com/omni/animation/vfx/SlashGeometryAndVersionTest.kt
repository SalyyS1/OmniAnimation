package com.omni.animation.vfx

import com.omni.animation.config.SlashStyle
import com.omni.animation.util.UpdateChecker
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SlashGeometryAndVersionTest {

    @Test
    fun `all five slash styles produce non-empty 3D arc coordinates`() {
        SlashStyle.entries.forEach { style ->
            val basic = SlashGeometry.arcPoints(0.0, 1.6, 0.0, 0.0, 0.0, 1.0, style, 4.0, 120.0, 0, false)
            val finisher = SlashGeometry.arcPoints(0.0, 1.6, 0.0, 0.0, 0.0, 1.0, style, 4.0, 120.0, 2, true)
            assertTrue(basic.size >= 12, "Expected >= 12 points for $style")
            assertTrue(finisher.size >= basic.size, "Expected finisher >= basic points for $style")
            assertTrue(basic.all { it.z > -1.0 }, "Expected forward-facing coordinates for $style")
        }
    }

    @Test
    fun `looking straight down still yields finite coordinates`() {
        val pts = SlashGeometry.arcPoints(0.0, 64.0, 0.0, 0.0, -1.0, 0.0, SlashStyle.SLASH_ARC, 3.5, 110.0, 0, false)
        assertTrue(pts.isNotEmpty())
        assertTrue(pts.all { it.x.isFinite() && it.y.isFinite() && it.z.isFinite() })
    }

    @Test
    fun `semver comparison detects newer versions accurately`() {
        assertTrue(UpdateChecker.isNewer("1.0.1", "1.0.0"))
        assertTrue(UpdateChecker.isNewer("v1.2.0", "1.1.9"))
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("0.9.5", "1.0.0"))
    }
}
