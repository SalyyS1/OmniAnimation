package com.omni.animation.model

/**
 * Decides whether a flex model replaces the whole player silhouette or only parts of it.
 *
 * Hiding the real player for an arm-only rig leaves the player invisible (two floating arms).
 * Kept free of ModelEngine types so it stays unit-testable.
 */
object BodyCoverage {

    val BODY_LIMB_KINDS: Set<String> = setOf(
        "head", "body", "chest", "waist", "root",
        "left_leg", "right_leg", "left_foreleg", "right_foreleg",
    )

    fun replacesWholeBody(limbKinds: Iterable<String?>): Boolean =
        limbKinds.any { it != null && it.trim().lowercase() in BODY_LIMB_KINDS }
}
