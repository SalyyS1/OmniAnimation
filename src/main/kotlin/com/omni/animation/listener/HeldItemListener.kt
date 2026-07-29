package com.omni.animation.listener

import com.omni.animation.category.CategoryResolver
import com.omni.animation.config.FlexConfig
import com.omni.animation.config.FlexMode
import com.omni.animation.config.WeaponCategory
import com.omni.animation.model.FlexModelService
import com.omni.animation.vfx.SlashVfxRenderer
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerItemBreakEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Watches main-hand item changes and converges each player to the active weapon session
 * (ModelEngine rig or standalone 3D particle fallback) or vanilla state.
 */
class HeldItemListener(
    private val plugin: JavaPlugin,
    private val service: FlexModelService,
    private val vfx: SlashVfxRenderer,
    private val resolverProvider: () -> CategoryResolver,
    private val configProvider: () -> FlexConfig,
) : Listener {

    private companion object {
        const val PRIORITY_HOLD = 2
        const val PRIORITY_ACTION = 5
        fun nowTicks(): Long = System.nanoTime() / 50_000_000L
    }

    private val resolver: CategoryResolver get() = resolverProvider()
    private val disabledKey = NamespacedKey(plugin, "disabled")
    private val pendingUnflex = ConcurrentHashMap<UUID, ScheduledTask>()
    private val unflexDelayTicks = 15L

    fun isDisabled(player: Player): Boolean =
        player.persistentDataContainer.has(disabledKey, PersistentDataType.BYTE)

    fun toggleDisabled(player: Player): Boolean {
        val disabled = !isDisabled(player)
        if (disabled) player.persistentDataContainer.set(disabledKey, PersistentDataType.BYTE, 1)
        else player.persistentDataContainer.remove(disabledKey)
        refresh(player)
        return disabled
    }

    fun refresh(player: Player) {
        if (!player.isOnline || player.isDead) return
        val cfg = configProvider()
        val category = if (isDisabled(player)) null else resolver.resolve(player.inventory.itemInMainHand)
        val session = service.session(player)
        when {
            category == null && session != null -> beginUnflex(player)
            category != null && session == null ->
                if (cfg.mode == FlexMode.ALWAYS_ON) flex(player, category)
            category != null && session != null && session.modelId != category.modelId -> flex(player, category)
            category != null && session != null -> {
                if (!session.usingModelEngine && !cfg.particleFallback.enabled) {
                    removeNow(player)
                } else {
                    session.category = category
                }
            }
        }
    }

    fun tryActivateCombat(player: Player): Boolean {
        if (service.isFlexed(player)) return true
        if (isDisabled(player)) return false
        val category = resolver.resolve(player.inventory.itemInMainHand) ?: return false
        flex(player, category)
        return service.isFlexed(player)
    }

    fun sweepCombatIdle() {
        val config = configProvider()
        if (config.mode != FlexMode.COMBAT_ONLY) return
        val now = nowTicks()
        plugin.server.onlinePlayers.forEach { player ->
            val session = service.session(player) ?: return@forEach
            if (now - maxOf(session.lastCombatTick, session.lastFlourishTick) > config.combatIdleTicks) {
                player.scheduler.run(plugin, { _ -> beginUnflex(player) }, null)
            }
        }
    }

    private fun refreshNextTick(player: Player) {
        player.scheduler.runDelayed(plugin, { _ -> refresh(player) }, null, 1L)
    }

    private fun flex(player: Player, category: WeaponCategory) {
        pendingUnflex.remove(player.uniqueId)?.cancel()
        val cfg = configProvider()
        val session = service.apply(
            player = player,
            modelId = category.modelId,
            mirrorHeldItem = category.mirrorHeldItem,
            allowParticleFallback = cfg.particleFallback.enabled,
        ) ?: return
        session.category = category
        session.lastCombatTick = nowTicks()
        session.modelHandle?.play(
            category.hold.anim,
            PRIORITY_HOLD,
            category.hold.lerpInTicks,
            category.hold.lerpOutTicks,
        )
    }

    private fun beginUnflex(player: Player) {
        if (pendingUnflex.containsKey(player.uniqueId)) return
        val session = service.session(player) ?: return
        val unheld = session.category?.unheld
        val handle = session.modelHandle
        if (unheld != null && handle != null) {
            handle.play(unheld.anim, PRIORITY_HOLD, unheld.lerpInTicks, unheld.lerpOutTicks)
            val task = player.scheduler.runDelayed(plugin, { _ ->
                pendingUnflex.remove(player.uniqueId)
                if (resolver.resolve(player.inventory.itemInMainHand) == null) service.remove(player)
            }, null, unflexDelayTicks)
            if (task != null) pendingUnflex[player.uniqueId] = task
        } else {
            service.remove(player)
        }
    }

    private fun removeNow(player: Player) {
        pendingUnflex.remove(player.uniqueId)?.cancel()
        service.remove(player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onHeldSlotChange(event: PlayerItemHeldEvent) = refreshNextTick(event.player)

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onSwapHands(event: PlayerSwapHandItemsEvent) {
        val session = service.session(event.player) ?: return refreshNextTick(event.player)
        val category = session.category
        val flourish = category?.flourish ?: return refreshNextTick(event.player)
        event.isCancelled = true
        val now = nowTicks()
        if (now - session.lastFlourishTick < flourish.cooldownTicks) return
        session.lastFlourishTick = now
        val handle = session.modelHandle
        if (handle != null) {
            handle.play(flourish.anim, PRIORITY_ACTION, flourish.lerpInTicks, flourish.lerpOutTicks)
        }
        val cfg = configProvider()
        if (cfg.particleFallback.enabled && (!session.usingModelEngine || cfg.particleFallback.alwaysShowWithModel)) {
            vfx.renderInspectFlourish(event.player, category)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onDrop(event: PlayerDropItemEvent) = refreshNextTick(event.player)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onInventoryClick(event: InventoryClickEvent) {
        (event.whoClicked as? Player)?.let { refreshNextTick(it) }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onInventoryDrag(event: InventoryDragEvent) {
        (event.whoClicked as? Player)?.let { refreshNextTick(it) }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onItemBreak(event: PlayerItemBreakEvent) = refreshNextTick(event.player)

    @EventHandler(priority = EventPriority.MONITOR)
    fun onDeath(event: PlayerDeathEvent) = removeNow(event.entity)

    @EventHandler(priority = EventPriority.MONITOR)
    fun onRespawn(event: PlayerRespawnEvent) = refreshNextTick(event.player)

    @EventHandler(priority = EventPriority.MONITOR)
    fun onWorldChange(event: PlayerChangedWorldEvent) {
        removeNow(event.player)
        refreshNextTick(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(event: PlayerJoinEvent) {
        service.cleanupStray(event.player, configProvider().allModelIds)
        refreshNextTick(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) = removeNow(event.player)
}
