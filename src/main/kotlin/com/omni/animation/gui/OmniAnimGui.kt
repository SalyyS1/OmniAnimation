package com.omni.animation.gui

import com.omni.animation.OmniAnimationPlugin
import com.omni.animation.config.FlexMode
import com.omni.animation.config.WeaponCategory
import com.omni.animation.util.TextUtil
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/**
 * Config-driven Chest GUIs for OmniAnimation:
 * - /omnianim gui   : Weapon Category & Combo Style Browser (preview + admin demo weapon giver)
 * - /omnianim admin : Admin Control Panel (toggle categories, particle fallback, mode, damage, reload)
 */
class OmniAnimGui(private val plugin: OmniAnimationPlugin) : Listener {

    private class BrowserHolder(val slotCategories: Map<Int, String>) : InventoryHolder {
        lateinit var inv: Inventory
        override fun getInventory(): Inventory = inv
    }

    private class AdminHolder(val slotCategories: Map<Int, String>) : InventoryHolder {
        lateinit var inv: Inventory
        override fun getInventory(): Inventory = inv
    }

    fun openBrowser(player: Player) {
        val cfg = plugin.flexConfig
        val guiCfg = cfg.gui.browser
        val size = guiCfg.rows * 9
        val categories = cfg.categories.values.toList()
        val slotMap = linkedMapOf<Int, String>()

        val holder = BrowserHolder(slotMap)
        val inv = Bukkit.createInventory(holder, size, TextUtil.component(guiCfg.title))
        holder.inv = inv

        fillBackground(inv, guiCfg.fillerMaterial)

        categories.forEachIndexed { idx, cat ->
            val slot = guiCfg.categorySlots.getOrNull(idx) ?: return@forEachIndexed
            if (slot !in 0 until size) return@forEachIndexed
            slotMap[slot] = cat.id
            inv.setItem(slot, buildBrowserCategoryItem(player, cat))
        }

        val disabled = plugin.heldItemListener.isDisabled(player)
        if (guiCfg.toggleSlot in 0 until size) {
            inv.setItem(
                guiCfg.toggleSlot,
                makeItem(
                    if (disabled) Material.RED_DYE else Material.LIME_DYE,
                    if (disabled) "&cPersonal Animations: OFF" else "&aPersonal Animations: ON",
                    listOf(
                        "&7Toggle weapon animations and slash VFX",
                        "&7for your own client (saved across relogs).",
                        "",
                        "&eClick to toggle",
                    ),
                ),
            )
        }

        if (player.hasPermission("omnianimation.admin") && guiCfg.adminSlot in 0 until size) {
            inv.setItem(
                guiCfg.adminSlot,
                makeItem(
                    Material.COMPARATOR,
                    "&6Admin Control Panel",
                    listOf(
                        "&7Toggle categories, particle fallback,",
                        "&7combat mode, and reload configuration.",
                        "",
                        "&eClick to open /omnianim admin",
                    ),
                ),
            )
        }

        if (guiCfg.closeSlot in 0 until size) {
            inv.setItem(
                guiCfg.closeSlot,
                makeItem(Material.BARRIER, "&cClose", listOf("&7Close this menu.")),
            )
        }

        player.openInventory(inv)
    }

    fun openAdmin(player: Player) {
        if (!player.hasPermission("omnianimation.admin")) {
            player.sendMessage(TextUtil.chat("&cYou do not have permission to open the admin panel."))
            return
        }
        val cfg = plugin.flexConfig
        val guiCfg = cfg.gui.admin
        val size = guiCfg.rows * 9
        val categories = cfg.categories.values.toList()
        val slotMap = linkedMapOf<Int, String>()

        val holder = AdminHolder(slotMap)
        val inv = Bukkit.createInventory(holder, size, TextUtil.component(guiCfg.title))
        holder.inv = inv

        fillBackground(inv, guiCfg.fillerMaterial)

        categories.forEachIndexed { idx, cat ->
            val slot = guiCfg.categorySlots.getOrNull(idx) ?: return@forEachIndexed
            if (slot !in 0 until size) return@forEachIndexed
            slotMap[slot] = cat.id
            inv.setItem(slot, buildAdminCategoryItem(cat))
        }

        val pf = cfg.particleFallback
        if (guiCfg.fallbackToggleSlot in 0 until size) {
            inv.setItem(
                guiCfg.fallbackToggleSlot,
                makeItem(
                    if (pf.enabled) Material.BLAZE_POWDER else Material.GUNPOWDER,
                    if (pf.enabled) "&a3D Particle Slash Fallback: ON" else "&c3D Particle Slash Fallback: OFF",
                    listOf(
                        "&7Renders 3D weapon slash arcs, sounds, and",
                        "&7ActionBar combos when ModelEngine rigs are absent.",
                        "&7Backend: &f${plugin.flexModelService.backend.versionInfo}",
                        "",
                        "&eClick to toggle",
                    ),
                ),
            )
        }

        if (guiCfg.alwaysParticlesSlot in 0 until size) {
            inv.setItem(
                guiCfg.alwaysParticlesSlot,
                makeItem(
                    if (pf.alwaysShowWithModel) Material.GLOWSTONE_DUST else Material.COAL,
                    if (pf.alwaysShowWithModel) "&aParticles With ModelEngine: ON" else "&7Particles With ModelEngine: OFF",
                    listOf(
                        "&7Layer 3D slash particles even when a",
                        "&7ModelEngine blueprint is active.",
                        "",
                        "&eClick to toggle",
                    ),
                ),
            )
        }

        if (guiCfg.modeToggleSlot in 0 until size) {
            val modeLabel = if (cfg.mode == FlexMode.ALWAYS_ON) "always-on" else "combat-only"
            inv.setItem(
                guiCfg.modeToggleSlot,
                makeItem(
                    Material.CLOCK,
                    "&eActivation Mode: &f$modeLabel",
                    listOf(
                        "&7always-on: active whenever weapon is held",
                        "&7combat-only: activates on first strike",
                        "",
                        "&eClick to switch mode",
                    ),
                ),
            )
        }

        if (guiCfg.damageToggleSlot in 0 until size) {
            inv.setItem(
                guiCfg.damageToggleSlot,
                makeItem(
                    if (cfg.damageEnabled) Material.DIAMOND_SWORD else Material.WOODEN_SWORD,
                    if (cfg.damageEnabled) "&aCone Combat Damage: ON" else "&cCone Combat Damage: OFF",
                    listOf(
                        "&7When OFF, FlexAttackEvent still fires for",
                        "&7external combat/RPG plugins.",
                        "",
                        "&eClick to toggle",
                    ),
                ),
            )
        }

        if (guiCfg.reloadSlot in 0 until size) {
            inv.setItem(
                guiCfg.reloadSlot,
                makeItem(
                    Material.EMERALD,
                    "&aReload Configuration",
                    listOf(
                        "&7Reload config.yml, re-validate blueprints,",
                        "&7and refresh all online players.",
                        "",
                        "&eClick to reload",
                    ),
                ),
            )
        }

        if (guiCfg.backSlot in 0 until size) {
            inv.setItem(
                guiCfg.backSlot,
                makeItem(Material.ARROW, "&7Back to Weapon Browser", listOf("&7Return to /omnianim gui.")),
            )
        }

        player.openInventory(inv)
    }

    @EventHandler
    fun onClick(event: InventoryClickEvent) {
        val topHolder = event.view.topInventory.holder
        if (topHolder !is BrowserHolder && topHolder !is AdminHolder) return
        event.isCancelled = true

        val player = event.whoClicked as? Player ?: return
        if (event.clickedInventory != event.view.topInventory) return
        val slot = event.rawSlot

        when (topHolder) {
            is BrowserHolder -> handleBrowserClick(player, topHolder, slot, event.click)
            is AdminHolder -> handleAdminClick(player, topHolder, slot)
        }
    }

    @EventHandler
    fun onDrag(event: InventoryDragEvent) {
        val topHolder = event.view.topInventory.holder
        if (topHolder is BrowserHolder || topHolder is AdminHolder) {
            event.isCancelled = true
        }
    }

    private fun handleBrowserClick(player: Player, holder: BrowserHolder, slot: Int, click: ClickType) {
        val cfg = plugin.flexConfig
        val guiCfg = cfg.gui.browser

        val catId = holder.slotCategories[slot]
        if (catId != null) {
            val cat = cfg.categories[catId] ?: return
            if (click.isRightClick && player.hasPermission("omnianimation.admin")) {
                giveDemoWeapon(player, cat)
                player.playSound(player.location, Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f)
            } else {
                player.closeInventory()
                player.sendMessage(TextUtil.chat("&ePreviewing &f${cat.displayName} &ecombo style..."))
                plugin.slashVfxRenderer.playComboPreview(player, cat)
            }
            return
        }

        when (slot) {
            guiCfg.toggleSlot -> {
                val disabled = plugin.heldItemListener.toggleDisabled(player)
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.7f, 1.1f)
                player.sendMessage(
                    TextUtil.chat(if (disabled) "&cWeapon animations disabled for you." else "&aWeapon animations enabled for you."),
                )
                openBrowser(player)
            }
            guiCfg.adminSlot -> if (player.hasPermission("omnianimation.admin")) {
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.7f, 1.1f)
                openAdmin(player)
            }
            guiCfg.closeSlot -> player.closeInventory()
        }
    }

    private fun handleAdminClick(player: Player, holder: AdminHolder, slot: Int) {
        if (!player.hasPermission("omnianimation.admin")) {
            player.closeInventory()
            return
        }
        val cfg = plugin.flexConfig
        val guiCfg = cfg.gui.admin

        val catId = holder.slotCategories[slot]
        if (catId != null) {
            val cat = cfg.categories[catId] ?: return
            val next = !cat.enabled
            plugin.config.set("categories.$catId.enabled", next)
            plugin.saveConfig()
            plugin.reloadPluginConfig()
            player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.7f, if (next) 1.25f else 0.85f)
            player.sendMessage(
                TextUtil.chat("&7Category &f${cat.displayName} &7is now " + if (next) "&aENABLED" else "&cDISABLED"),
            )
            openAdmin(player)
            return
        }

        when (slot) {
            guiCfg.fallbackToggleSlot -> {
                val next = !cfg.particleFallback.enabled
                plugin.config.set("particle-fallback.enabled", next)
                plugin.saveConfig()
                plugin.reloadPluginConfig()
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.7f, 1.1f)
                openAdmin(player)
            }
            guiCfg.alwaysParticlesSlot -> {
                val next = !cfg.particleFallback.alwaysShowWithModel
                plugin.config.set("particle-fallback.always-show-with-model", next)
                plugin.saveConfig()
                plugin.reloadPluginConfig()
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.7f, 1.1f)
                openAdmin(player)
            }
            guiCfg.modeToggleSlot -> {
                val nextMode = if (cfg.mode == FlexMode.ALWAYS_ON) "combat-only" else "always-on"
                plugin.config.set("mode", nextMode)
                plugin.saveConfig()
                plugin.reloadPluginConfig()
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.7f, 1.1f)
                openAdmin(player)
            }
            guiCfg.damageToggleSlot -> {
                val next = !cfg.damageEnabled
                plugin.config.set("damage.enabled", next)
                plugin.saveConfig()
                plugin.reloadPluginConfig()
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.7f, 1.1f)
                openAdmin(player)
            }
            guiCfg.reloadSlot -> {
                val ok = plugin.reloadPluginConfig()
                player.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f)
                player.sendMessage(
                    TextUtil.chat(
                        if (ok) "&aOmniAnimation reloaded cleanly."
                        else "&eOmniAnimation reloaded with blueprint notes (see console).",
                    ),
                )
                openAdmin(player)
            }
            guiCfg.backSlot -> {
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.7f, 1.0f)
                openBrowser(player)
            }
        }
    }

    fun giveDemoWeapon(player: Player, category: WeaponCategory) {
        val item = ItemStack(category.demoMaterial)
        val meta = item.itemMeta
        meta.displayName(TextUtil.component("&6${category.displayName} &7(Demo)"))
        meta.lore(
            listOf(
                TextUtil.component("&7${category.description}"),
                TextUtil.component("&7Style: &f${category.style.name}"),
                TextUtil.component("&7Combos: &f${category.attacks.size}-hit chain + Special"),
                TextUtil.component("&8Tag: ${plugin.flexConfig.pdcCategoryKey}=${category.id}"),
            ),
        )
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
        val key = NamespacedKey.fromString(plugin.flexConfig.pdcCategoryKey)
            ?: NamespacedKey(plugin, "category")
        meta.persistentDataContainer.set(key, PersistentDataType.STRING, category.id)
        item.itemMeta = meta

        val leftover = player.inventory.addItem(item)
        if (leftover.isNotEmpty()) {
            player.world.dropItemNaturally(player.location, item)
        }
        player.sendMessage(TextUtil.chat("&aReceived demo weapon: &f${category.displayName}&a."))
    }

    private fun buildBrowserCategoryItem(player: Player, cat: WeaponCategory): ItemStack {
        val backend = plugin.flexModelService.backend
        val renderMode = when {
            !cat.enabled -> "&cDisabled"
            backend.available && backend.hasBlueprint(cat.modelId) -> "&aModelEngine Rig (${cat.modelId})"
            plugin.flexConfig.particleFallback.enabled -> "&b3D Particle Slash"
            else -> "&eWaiting for Blueprint"
        }
        val lore = mutableListOf(
            "&7${cat.description}",
            "",
            "&7Style: &f${cat.style.name}",
            "&7Combo Hits: &f${cat.attacks.size}",
            "&7Renderer: $renderMode",
            "",
            "&eLeft-Click: &fPreview 3D combo arc",
        )
        if (player.hasPermission("omnianimation.admin")) {
            lore.add("&6Right-Click: &fGive tagged demo weapon")
        }
        return makeItem(cat.icon, "&e&l${cat.displayName}", lore)
    }

    private fun buildAdminCategoryItem(cat: WeaponCategory): ItemStack {
        val status = if (cat.enabled) "&aENABLED" else "&cDISABLED"
        val bpLoaded = plugin.flexModelService.backend.hasBlueprint(cat.modelId)
        return makeItem(
            cat.icon,
            "&e${cat.displayName} &7[$status&7]",
            listOf(
                "&7Category ID: &f${cat.id}",
                "&7Model Blueprint: &f${cat.modelId} " + if (bpLoaded) "&a(Loaded)" else "&7(Particle Fallback)",
                "&7Combo Chain: &f${cat.attacks.size} strikes",
                "",
                "&eClick to toggle enabled/disabled",
            ),
        )
    }

    private fun fillBackground(inv: Inventory, material: Material) {
        val pane = makeItem(material, " ", emptyList())
        for (i in 0 until inv.size) {
            inv.setItem(i, pane)
        }
    }

    private fun makeItem(material: Material, name: String, lore: List<String>): ItemStack {
        val item = ItemStack(material)
        val meta = item.itemMeta
        meta.displayName(TextUtil.component(name))
        if (lore.isNotEmpty()) {
            meta.lore(lore.map { TextUtil.component(it) })
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
        item.itemMeta = meta
        return item
    }
}
