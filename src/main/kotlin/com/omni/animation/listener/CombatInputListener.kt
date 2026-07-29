package com.omni.animation.listener

import com.omni.animation.combat.FlexComboController
import com.omni.animation.model.FlexModelService
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot

/**
 * Routes LMB/RMB input into the combo controller while a player has an active weapon session
 * and suppresses vanilla melee damage so hits resolve on the configured animation frame.
 */
class CombatInputListener(
    private val service: FlexModelService,
    private val combo: FlexComboController,
    private val preventBlockBreak: () -> Boolean = { true },
    private val activator: (Player) -> Boolean = { false },
) : Listener {

    @EventHandler(priority = EventPriority.HIGH)
    fun onInteract(event: PlayerInteractEvent) {
        if (event.hand != EquipmentSlot.HAND) return
        val player = event.player
        if (!service.isFlexed(player) && !activator(player)) return
        when (event.action) {
            Action.LEFT_CLICK_AIR, Action.LEFT_CLICK_BLOCK -> combo.onLeftClick(player)
            Action.RIGHT_CLICK_AIR, Action.RIGHT_CLICK_BLOCK ->
                if (combo.onRightClick(player)) event.isCancelled = true
            else -> {}
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onMeleeDamage(event: EntityDamageByEntityEvent) {
        val player = event.damager as? Player ?: return
        if (!service.isFlexed(player) && !activator(player)) return
        event.isCancelled = true
        combo.onLeftClick(player)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBlockBreak(event: BlockBreakEvent) {
        if (preventBlockBreak() && service.isFlexed(event.player)) event.isCancelled = true
    }
}
