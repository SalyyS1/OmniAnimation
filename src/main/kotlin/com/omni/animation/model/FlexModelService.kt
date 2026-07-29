package com.omni.animation.model

import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages active weapon animation sessions per player.
 * Delegates optional 3D rig rendering to [backend] and falls back cleanly to lightweight
 * particle-driven sessions when ModelEngine or a specific blueprint is absent.
 */
class FlexModelService(
    private val plugin: JavaPlugin,
    val backend: ModelBackend,
) {
    private val sessions = ConcurrentHashMap<UUID, FlexSession>()

    var viewRangeBlocks: Float = 32f
    var selfViewOnly: Boolean = true

    fun session(player: Player): FlexSession? = sessions[player.uniqueId]

    fun isFlexed(player: Player): Boolean = sessions.containsKey(player.uniqueId)

    /**
     * Activate a session for [modelId].
     * Uses ModelEngine when [backend] is available and the blueprint exists; otherwise creates a
     * standalone particle-fallback session if [allowParticleFallback] is true.
     */
    fun apply(
        player: Player,
        modelId: String,
        mirrorHeldItem: Boolean = true,
        allowParticleFallback: Boolean = true,
    ): FlexSession? {
        val existing = sessions[player.uniqueId]
        if (existing != null) {
            if (existing.modelId == modelId) return existing
            remove(player)
        }

        val handle = if (backend.available && backend.hasBlueprint(modelId)) {
            backend.apply(player, modelId, mirrorHeldItem, viewRangeBlocks, selfViewOnly)
        } else {
            null
        }

        if (handle == null && !allowParticleFallback) {
            return null
        }

        val session = FlexSession(player.uniqueId, modelId, handle)
        sessions[player.uniqueId] = session
        return session
    }

    /** Remove the active session and restore vanilla rendering if ModelEngine was attached. */
    fun remove(player: Player) {
        val session = sessions.remove(player.uniqueId) ?: return
        session.cancelPendingTasks()
        session.modelHandle?.remove(player)
    }

    /** Removes leftover ModelEngine rigs after a crash or reload. Safe no-op without ModelEngine. */
    fun cleanupStray(player: Player, knownModelIds: Set<String>) {
        if (sessions.containsKey(player.uniqueId)) return
        if (!backend.available) return
        backend.cleanupStray(player, knownModelIds)
    }

    /** Full teardown for plugin disable; never throws. */
    fun removeAll() {
        sessions.keys.toList().forEach { id ->
            plugin.server.getPlayer(id)?.let { runCatching { remove(it) } }
                ?: sessions.remove(id)
        }
    }
}
