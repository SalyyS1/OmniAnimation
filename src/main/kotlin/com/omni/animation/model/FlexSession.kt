package com.omni.animation.model

import com.omni.animation.config.WeaponCategory
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import java.util.UUID

/**
 * Per-player active animation session.
 * Works both with a live ModelEngine [modelHandle] and in standalone 3D particle fallback mode (modelHandle = null).
 */
class FlexSession(
    val playerId: UUID,
    val modelId: String,
    val modelHandle: ModelHandle? = null,
) {
    val usingModelEngine: Boolean
        get() = modelHandle != null

    val vanillaBodyHidden: Boolean
        get() = modelHandle?.vanillaBodyHidden ?: false

    /** Resolved category driving this session's moveset (null only for raw /omnianim test). */
    var category: WeaponCategory? = null

    /** Combo chain position (0-based index into the category's attack list). */
    var comboIndex: Int = 0

    /** Monotonic 50ms-tick stamp of the last flourish, for its cooldown. */
    var lastFlourishTick: Long = 0L

    /** Monotonic 50ms-tick stamps of last use per attack anim (special cooldown, inspect cooldown). */
    val lastUseTick: MutableMap<String, Long> = mutableMapOf()

    /** Last 50ms-tick an attack trigger was accepted to deduplicate Interact + Damage events of one swing. */
    var lastTriggerAcceptTick: Long = -1L

    /** Monotonic 50ms-tick stamp of the last combat action; drives combo reset and combat-only mode. */
    var lastCombatTick: Long = 0L

    /** True while an attack animation is running; blocks overlapping attacks. */
    var attackLocked: Boolean = false

    /** Scheduled damage/unlock tasks; cancelled when the session is removed mid-attack. */
    val pendingTasks: MutableList<ScheduledTask> = mutableListOf()

    fun cancelPendingTasks() {
        pendingTasks.forEach { runCatching { it.cancel() } }
        pendingTasks.clear()
    }
}
