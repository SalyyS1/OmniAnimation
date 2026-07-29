package com.omni.animation

import com.omni.animation.category.CategoryResolver
import com.omni.animation.category.ConfigCategoryResolver
import com.omni.animation.combat.FlexComboController
import com.omni.animation.config.AnimationConfig
import com.omni.animation.config.FlexConfig
import com.omni.animation.gui.OmniAnimGui
import com.omni.animation.listener.CombatInputListener
import com.omni.animation.listener.HeldItemListener
import com.omni.animation.model.BlueprintPreflight
import com.omni.animation.model.FlexModelService
import com.omni.animation.model.ModelBackend
import com.omni.animation.model.ModelEngineBackend
import com.omni.animation.model.NoOpModelBackend
import com.omni.animation.util.TextUtil
import com.omni.animation.util.UpdateChecker
import com.omni.animation.vfx.SlashVfxRenderer
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

/**
 * OmniAnimation: weapon combo animations with built-in 3D particle slash arcs
 * and optional ModelEngine R4.1+ player-arm rig integration.
 */
class OmniAnimationPlugin : JavaPlugin() {

    lateinit var flexConfig: FlexConfig
        private set
    lateinit var flexModelService: FlexModelService
        private set
    lateinit var categoryResolver: CategoryResolver
        private set
    lateinit var heldItemListener: HeldItemListener
        private set
    lateinit var slashVfxRenderer: SlashVfxRenderer
        private set
    lateinit var gui: OmniAnimGui
        private set
    lateinit var updateChecker: UpdateChecker
        private set

    override fun onEnable() {
        saveDefaultConfig()
        flexConfig = AnimationConfig.parse(config, logger)

        val backend: ModelBackend = if (server.pluginManager.isPluginEnabled("ModelEngine")) {
            runCatching { ModelEngineBackend(this) }.getOrElse { ex ->
                logger.warning("ModelEngine detected but could not hook R4 API (${ex.message}); using 3D particle fallback.")
                NoOpModelBackend
            }
        } else {
            NoOpModelBackend
        }

        flexModelService = FlexModelService(this, backend)
        flexModelService.viewRangeBlocks = flexConfig.viewRangeBlocks
        flexModelService.selfViewOnly = flexConfig.selfViewOnly
        categoryResolver = ConfigCategoryResolver(flexConfig)

        slashVfxRenderer = SlashVfxRenderer(this) { flexConfig.particleFallback }
        gui = OmniAnimGui(this)
        updateChecker = UpdateChecker(pluginMeta.version, logger)

        BlueprintPreflight.verify(flexConfig, backend, logger)

        heldItemListener = HeldItemListener(
            plugin = this,
            service = flexModelService,
            vfx = slashVfxRenderer,
            resolverProvider = { categoryResolver },
            configProvider = { flexConfig },
        )
        val comboController = FlexComboController(
            plugin = this,
            service = flexModelService,
            vfx = slashVfxRenderer,
            configProvider = { flexConfig },
        )

        server.pluginManager.registerEvents(heldItemListener, this)
        server.pluginManager.registerEvents(gui, this)
        server.pluginManager.registerEvents(
            CombatInputListener(
                service = flexModelService,
                combo = comboController,
                preventBlockBreak = { flexConfig.preventBlockBreak },
                activator = heldItemListener::tryActivateCombat,
            ),
            this,
        )

        server.onlinePlayers.forEach { player ->
            player.scheduler.run(this, { _ ->
                flexModelService.cleanupStray(player, flexConfig.allModelIds)
                heldItemListener.refresh(player)
            }, null)
        }
        server.globalRegionScheduler.runAtFixedRate(this, { _ -> heldItemListener.sweepCombatIdle() }, 40L, 20L)
        updateChecker.checkAsync(flexConfig.updateChecker)

        logger.info(
            "OmniAnimation ${pluginMeta.version} enabled: ${flexConfig.categories.size} categories, " +
                "${flexConfig.overridesByWeaponId.size} overrides, mode=${flexConfig.mode}, " +
                "backend=${backend.versionInfo}",
        )
    }

    override fun onDisable() {
        if (::flexModelService.isInitialized) flexModelService.removeAll()
        logger.info("OmniAnimation disabled")
    }

    fun reloadPluginConfig(): Boolean {
        reloadConfig()
        flexConfig = AnimationConfig.parse(config, logger)
        flexModelService.viewRangeBlocks = flexConfig.viewRangeBlocks
        flexModelService.selfViewOnly = flexConfig.selfViewOnly
        categoryResolver = ConfigCategoryResolver(flexConfig)
        val modelsOk = BlueprintPreflight.verify(flexConfig, flexModelService.backend, logger)
        server.onlinePlayers.forEach { player ->
            player.scheduler.run(this, { _ -> heldItemListener.refresh(player) }, null)
        }
        return modelsOk
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        when (args.getOrNull(0)?.lowercase() ?: "gui") {
            "gui", "styles", "menu" -> {
                if (!sender.hasPermission("omnianimation.use")) {
                    sender.sendMessage(TextUtil.chat("&cYou do not have permission to use this command."))
                    return true
                }
                val player = sender as? Player ?: run {
                    sender.sendMessage(TextUtil.chat("&cPlayers only."))
                    return true
                }
                gui.openBrowser(player)
            }
            "admin" -> {
                if (!sender.hasPermission("omnianimation.admin")) {
                    sender.sendMessage(TextUtil.chat("&cYou do not have permission to open the admin panel."))
                    return true
                }
                val player = sender as? Player ?: run {
                    sender.sendMessage(TextUtil.chat("&cPlayers only."))
                    return true
                }
                gui.openAdmin(player)
            }
            "version", "ver", "info" -> {
                if (!sender.hasPermission("omnianimation.use")) {
                    sender.sendMessage(TextUtil.chat("&cYou do not have permission to use this command."))
                    return true
                }
                sender.sendMessage(TextUtil.chat("&6OmniAnimation &fv${pluginMeta.version}"))
                sender.sendMessage(TextUtil.chat("&7Server: &f${server.name} ${server.minecraftVersion}"))
                sender.sendMessage(TextUtil.chat("&7Backend: &f${flexModelService.backend.versionInfo}"))
                sender.sendMessage(TextUtil.chat("&7Particle Fallback: " + if (flexConfig.particleFallback.enabled) "&aEnabled" else "&cDisabled"))
                sender.sendMessage(TextUtil.chat(updateChecker.statusLine()))
            }
            "toggle" -> {
                if (!sender.hasPermission("omnianimation.use")) {
                    sender.sendMessage(TextUtil.chat("&cYou do not have permission to use this command."))
                    return true
                }
                val player = sender as? Player ?: run {
                    sender.sendMessage(TextUtil.chat("&cPlayers only."))
                    return true
                }
                val disabled = heldItemListener.toggleDisabled(player)
                player.sendMessage(
                    TextUtil.chat(if (disabled) "&cWeapon animations disabled for you." else "&aWeapon animations enabled for you."),
                )
            }
            "reload" -> {
                if (!sender.hasPermission("omnianimation.admin")) {
                    sender.sendMessage(TextUtil.chat("&cYou do not have permission to reload OmniAnimation."))
                    return true
                }
                val modelsOk = reloadPluginConfig()
                sender.sendMessage(
                    TextUtil.chat(
                        "&aOmniAnimation reloaded: &f${flexConfig.categories.size} &acategories, " +
                            "&f${flexConfig.overridesByWeaponId.size} &aoverrides" +
                            if (modelsOk) "." else " &e(check console for blueprint notes).",
                    ),
                )
            }
            "test" -> {
                if (!sender.hasPermission("omnianimation.admin")) {
                    sender.sendMessage(TextUtil.chat("&cYou do not have permission to run test commands."))
                    return true
                }
                val player = sender as? Player ?: run {
                    sender.sendMessage(TextUtil.chat("&cPlayers only."))
                    return true
                }
                val arg = args.getOrNull(1)
                val cat = arg?.let { flexConfig.categories[it] } ?: flexConfig.categories.values.firstOrNull()
                if (!flexModelService.backend.available) {
                    if (cat != null) {
                        player.sendMessage(TextUtil.chat("&eRunning 3D particle combo preview for &f${cat.displayName}&e..."))
                        slashVfxRenderer.playComboPreview(player, cat)
                    } else {
                        player.sendMessage(TextUtil.chat("&cNo weapon categories configured."))
                    }
                    return true
                }
                val modelId = arg ?: cat?.modelId ?: "flex_greatsword"
                if (flexModelService.isFlexed(player)) {
                    flexModelService.remove(player)
                    player.sendMessage(TextUtil.chat("&7Flex session removed."))
                } else {
                    val session = flexModelService.apply(player, modelId, allowParticleFallback = false)
                    player.sendMessage(
                        TextUtil.chat(
                            if (session != null) "&aFlex model '$modelId' applied."
                            else "&cBlueprint '$modelId' not found in ModelEngine; use /omnianim gui for particle preview.",
                        ),
                    )
                }
            }
            else -> sender.sendMessage(
                TextUtil.chat("&eUsage: &f/omnianim <gui|admin|toggle|version|reload|test> [args]"),
            )
        }
        return true
    }

    override fun onTabComplete(
        sender: CommandSender,
        command: Command,
        alias: String,
        args: Array<out String>,
    ): List<String> {
        if (args.size == 1) {
            val subs = mutableListOf("gui", "toggle", "version")
            if (sender.hasPermission("omnianimation.admin")) {
                subs.addAll(listOf("admin", "reload", "test"))
            }
            return subs.filter { it.startsWith(args[0], ignoreCase = true) }
        }
        if (args.size == 2 && args[0].equals("test", ignoreCase = true) && sender.hasPermission("omnianimation.admin")) {
            return flexConfig.categories.keys.filter { it.startsWith(args[1], ignoreCase = true) }
        }
        return emptyList()
    }
}
