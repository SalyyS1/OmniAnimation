package com.omni.animation.model

import org.bukkit.entity.Player

/**
 * Runtime abstraction for an active ModelEngine rig attached to a player.
 * Kept free of ModelEngine types so OmniAnimation boots cleanly without ModelEngine installed.
 */
interface ModelHandle {
    val modelId: String
    val vanillaBodyHidden: Boolean

    fun play(anim: String, priority: Int, lerpInTicks: Int = 0, lerpOutTicks: Int = 0)
    fun stop(anim: String, priority: Int)
    fun lengthTicks(anim: String): Int?
    fun remove(player: Player)
}

/**
 * Backend boundary separating core plugin logic from optional ModelEngine R4 calls.
 */
interface ModelBackend {
    val available: Boolean
    val versionInfo: String

    fun hasBlueprint(modelId: String): Boolean
    fun blueprintAnimations(modelId: String): Set<String>
    fun apply(
        player: Player,
        modelId: String,
        mirrorHeldItem: Boolean,
        viewRangeBlocks: Float,
        selfViewOnly: Boolean,
    ): ModelHandle?
    fun cleanupStray(player: Player, knownModelIds: Set<String>)
}

/** Standalone backend used when ModelEngine is not installed on the server. */
object NoOpModelBackend : ModelBackend {
    override val available: Boolean = false
    override val versionInfo: String = "Not installed (3D Particle Slash Mode)"

    override fun hasBlueprint(modelId: String): Boolean = false
    override fun blueprintAnimations(modelId: String): Set<String> = emptySet()

    override fun apply(
        player: Player,
        modelId: String,
        mirrorHeldItem: Boolean,
        viewRangeBlocks: Float,
        selfViewOnly: Boolean,
    ): ModelHandle? = null

    override fun cleanupStray(player: Player, knownModelIds: Set<String>) {}
}
