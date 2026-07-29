package com.omni.animation.api

import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Fired once per target on the damage frame of a flex attack, before damage is applied.
 * Other OmniBundle plugins can cancel it or rescale [damage] (e.g. stat systems).
 */
class FlexAttackEvent(
    val player: Player,
    val target: LivingEntity,
    val categoryId: String,
    val attackAnim: String,
    var damage: Double,
) : Event(), Cancellable {

    private var cancelled = false

    override fun isCancelled(): Boolean = cancelled

    override fun setCancelled(cancel: Boolean) {
        cancelled = cancel
    }

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        private val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS
    }
}
