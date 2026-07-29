package com.omni.animation.combat

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Pure-math checks for the cone hit detection (origin at 0,0,0 facing +Z, 120-degree cone, range 4). */
class ConeDamageTest {

    private fun hit(tx: Double, ty: Double, tz: Double, range: Double = 4.0, angle: Double = 120.0) =
        ConeDamage.isInCone(0.0, 0.0, 0.0, 0.0, 1.0, tx, ty, tz, range, angle)

    @Test
    fun `target directly in front is hit`() = assertTrue(hit(0.0, 0.0, 3.0))

    @Test
    fun `target behind is missed`() = assertFalse(hit(0.0, 0.0, -3.0))

    @Test
    fun `target beyond range is missed`() = assertFalse(hit(0.0, 0.0, 4.5))

    @Test
    fun `target inside 60 degree edge is hit`() {
        // 50 deg off-axis < 60 deg half-angle
        val rad = Math.toRadians(50.0)
        assertTrue(hit(Math.sin(rad) * 3.0, 0.0, Math.cos(rad) * 3.0))
    }

    @Test
    fun `target outside 60 degree edge is missed`() {
        val rad = Math.toRadians(70.0)
        assertFalse(hit(Math.sin(rad) * 3.0, 0.0, Math.cos(rad) * 3.0))
    }

    @Test
    fun `target slightly above still hits within range`() = assertTrue(hit(0.0, 1.5, 3.0))

    @Test
    fun `target directly above within range counts as hit`() = assertTrue(hit(0.0, 2.0, 0.0))

    @Test
    fun `vertical distance contributes to range check`() = assertFalse(hit(0.0, 3.5, 3.0))
}
