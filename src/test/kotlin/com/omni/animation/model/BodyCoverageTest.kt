package com.omni.animation.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Guards the decision that caused the "player turns invisible while holding a weapon" bug:
 * an arm-only rig must never let the plugin hide the real player body.
 */
class BodyCoverageTest {

    /** Limb kinds present in the shipped flex_greatsword rig (arms + item bone only). */
    private val armOnlyRig = listOf(
        "right_arm", "left_arm", "right_forearm", "left_forearm", null, null,
    )

    /** Limb kinds of ModelEngine's full player_model.bbmodel. */
    private val fullPlayerRig = listOf(
        "head", "body", "chest", "waist", "root",
        "right_arm", "left_arm", "right_forearm", "left_forearm",
        "right_leg", "left_leg", "right_foreleg", "left_foreleg",
    )

    @Test
    fun `arm-only rig keeps the vanilla body visible`() {
        assertFalse(BodyCoverage.replacesWholeBody(armOnlyRig))
    }

    @Test
    fun `full player rig may hide the vanilla body`() {
        assertTrue(BodyCoverage.replacesWholeBody(fullPlayerRig))
    }

    @Test
    fun `a rig with no limb bones at all keeps the body visible`() {
        assertFalse(BodyCoverage.replacesWholeBody(emptyList()))
        assertFalse(BodyCoverage.replacesWholeBody(listOf(null, null)))
    }

    @Test
    fun `PLAYER_LIMB enum names and padded values are matched case-insensitively`() {
        // PLAYER_LIMB stores a PlayerLimb.Limb enum; toString() yields e.g. "BODY".
        assertTrue(BodyCoverage.replacesWholeBody(listOf("BODY")))
        assertTrue(BodyCoverage.replacesWholeBody(listOf(" Head ")))
        assertFalse(BodyCoverage.replacesWholeBody(listOf("RIGHT_ARM")))
    }

    @Test
    fun `legs alone are enough to cover the silhouette`() {
        assertTrue(BodyCoverage.replacesWholeBody(listOf("right_arm", "right_leg")))
    }

    @Test
    fun `forearms are arms, not body parts`() {
        assertFalse(BodyCoverage.replacesWholeBody(listOf("left_forearm", "right_forearm")))
        // ...while forelegs are legs.
        assertTrue(BodyCoverage.replacesWholeBody(listOf("left_foreleg")))
    }
}
