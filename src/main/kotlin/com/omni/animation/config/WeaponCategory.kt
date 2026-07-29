package com.omni.animation.config

import org.bukkit.Material

/** Visual geometry pattern for built-in 3D particle weapon-slash arcs. */
enum class SlashStyle {
    SLASH_ARC,
    CRESCENT_CUT,
    REAPING_SWEEP,
    PIERCING_THRUST,
    TWIN_CROSS,
}

/** A non-damaging animation entry (hold/unheld/flourish/inspect). Lerp values are in ticks. */
data class AnimationSpec(
    val anim: String,
    val lerpInTicks: Int = 0,
    val lerpOutTicks: Int = 0,
    val cooldownTicks: Int = 0,
)

/** A damaging attack: animation plus frame-synced cone damage window. Timing is in ticks. */
data class AttackSpec(
    val anim: String,
    val damage: Double,
    val damageTick: Int,
    val endTick: Int,
    val range: Double,
    val angleDeg: Double,
    val cooldownTicks: Int = 0,
)

/**
 * A weapon category: shared model, particle VFX style, and moveset applied to matching items.
 * Bespoke overrides use the same schema with [mirrorHeldItem] = false for baked meshes.
 */
data class WeaponCategory(
    val id: String,
    val modelId: String,
    val mirrorHeldItem: Boolean = true,
    val enabled: Boolean = true,
    val displayName: String = id.replace('_', ' ').replaceFirstChar { it.uppercaseChar() },
    val description: String = "Configured weapon combo style.",
    val icon: Material = Material.IRON_SWORD,
    val demoMaterial: Material = Material.IRON_SWORD,
    val style: SlashStyle = SlashStyle.SLASH_ARC,
    val particleColorHex: String = "#F59E0B",
    val finisherColorHex: String = "#EF4444",
    val swingSound: String = "ENTITY_PLAYER_ATTACK_SWEEP",
    val finisherSound: String = "ENTITY_PLAYER_ATTACK_CRIT",
    val hold: AnimationSpec,
    val unheld: AnimationSpec? = null,
    val flourish: AnimationSpec? = null,
    val inspect: AnimationSpec? = null,
    val attacks: List<AttackSpec> = emptyList(),
    val special: AttackSpec? = null,
    val randomSequence: Boolean = false,
    val resetTicks: Int = 40,
)
