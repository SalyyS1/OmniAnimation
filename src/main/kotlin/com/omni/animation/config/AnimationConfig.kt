package com.omni.animation.config

import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import java.util.logging.Logger

/** When the flex session is activated relative to holding a weapon. */
enum class FlexMode { ALWAYS_ON, COMBAT_ONLY }

data class ParticleFallbackConfig(
    val enabled: Boolean = true,
    val alwaysShowWithModel: Boolean = false,
    val actionbarEnabled: Boolean = true,
    val comboFormat: String = "&e%category% &7| &fCombo %step%/%max%",
    val finisherFormat: String = "&6&l%category% &7| &c&lCombo %step%/%max% Finisher",
    val specialFormat: String = "&b&l%category% &7| &fSpecial Strike",
    val inspectFormat: String = "&7%category% | Weapon Inspect",
)

data class UpdateCheckerConfig(
    val enabled: Boolean = true,
    val modrinthSlug: String = "omnianimation",
    val spigotResourceId: String = "",
)

data class BrowserGuiConfig(
    val title: String = "&8OmniAnimation - Weapon Styles",
    val rows: Int = 4,
    val fillerMaterial: Material = Material.GRAY_STAINED_GLASS_PANE,
    val categorySlots: List<Int> = listOf(11, 12, 13, 14, 15),
    val toggleSlot: Int = 29,
    val adminSlot: Int = 31,
    val closeSlot: Int = 33,
)

data class AdminGuiConfig(
    val title: String = "&8OmniAnimation - Admin Panel",
    val rows: Int = 4,
    val fillerMaterial: Material = Material.BLACK_STAINED_GLASS_PANE,
    val categorySlots: List<Int> = listOf(11, 12, 13, 14, 15),
    val fallbackToggleSlot: Int = 20,
    val alwaysParticlesSlot: Int = 21,
    val modeToggleSlot: Int = 22,
    val damageToggleSlot: Int = 23,
    val reloadSlot: Int = 24,
    val backSlot: Int = 31,
)

data class GuiConfig(
    val browser: BrowserGuiConfig = BrowserGuiConfig(),
    val admin: AdminGuiConfig = AdminGuiConfig(),
)

/** Fully parsed plugin configuration. Immutable; rebuilt on /omnianim reload. */
data class FlexConfig(
    val mode: FlexMode,
    val viewRangeBlocks: Float,
    val selfViewOnly: Boolean,
    val preventBlockBreak: Boolean,
    val damageEnabled: Boolean,
    val combatIdleTicks: Int,
    val pdcCategoryKey: String,
    val pdcWeaponKey: String,
    val materialCategories: Map<Material, String>,
    val categories: Map<String, WeaponCategory>,
    val overridesByWeaponId: Map<String, WeaponCategory>,
    val overridesByDisplayName: Map<String, WeaponCategory>,
    val particleFallback: ParticleFallbackConfig = ParticleFallbackConfig(),
    val updateChecker: UpdateCheckerConfig = UpdateCheckerConfig(),
    val gui: GuiConfig = GuiConfig(),
) {
    /** Every model id this plugin may apply, used to clean up stray models on join. */
    val allModelIds: Set<String> by lazy {
        (categories.values + overridesByWeaponId.values).map { it.modelId }.toSet()
    }
}

/** Parses config.yml into [FlexConfig]. Malformed entries are logged and skipped, never fatal. */
object AnimationConfig {

    fun parse(root: ConfigurationSection, logger: Logger): FlexConfig {
        val categories = linkedMapOf<String, WeaponCategory>()
        root.getConfigurationSection("categories")?.getKeys(false)?.forEach { id ->
            val section = root.getConfigurationSection("categories.$id") ?: return@forEach
            parseCategory(id, section, parent = null, logger = logger)?.let { categories[id] = it }
        }

        val materialCategories = mutableMapOf<Material, String>()
        root.getConfigurationSection("detect.materials")?.getKeys(false)?.forEach { id ->
            if (id !in categories) {
                logger.warning("detect.materials.$id references unknown category; skipped")
                return@forEach
            }
            root.getStringList("detect.materials.$id").forEach { name ->
                Material.matchMaterial(name)?.let { materialCategories[it] = id }
                    ?: logger.warning("Unknown material '$name' in detect.materials.$id")
            }
        }

        val byWeaponId = mutableMapOf<String, WeaponCategory>()
        val byDisplayName = mutableMapOf<String, WeaponCategory>()
        root.getConfigurationSection("overrides")?.getKeys(false)?.forEach { id ->
            val section = root.getConfigurationSection("overrides.$id") ?: return@forEach
            val parent = section.getString("inherit")?.let { categories[it] }
            if (section.getString("inherit") != null && parent == null) {
                logger.warning("overrides.$id inherits unknown category '${section.getString("inherit")}'; skipped")
                return@forEach
            }
            val category = parseCategory(id, section, parent, logger) ?: return@forEach
            byWeaponId[id] = category
            section.getString("display-name")?.let { byDisplayName[it] = category }
        }

        val pf = root.getConfigurationSection("particle-fallback")
        val particleFallback = ParticleFallbackConfig(
            enabled = pf?.getBoolean("enabled", true) ?: true,
            alwaysShowWithModel = pf?.getBoolean("always-show-with-model", false) ?: false,
            actionbarEnabled = pf?.getBoolean("actionbar-enabled", true) ?: true,
            comboFormat = pf?.getString("combo-format") ?: "&e%category% &7| &fCombo %step%/%max%",
            finisherFormat = pf?.getString("finisher-format") ?: "&6&l%category% &7| &c&lCombo %step%/%max% Finisher",
            specialFormat = pf?.getString("special-format") ?: "&b&l%category% &7| &fSpecial Strike",
            inspectFormat = pf?.getString("inspect-format") ?: "&7%category% | Weapon Inspect",
        )

        val uc = root.getConfigurationSection("update-checker")
        val updateChecker = UpdateCheckerConfig(
            enabled = uc?.getBoolean("enabled", true) ?: true,
            modrinthSlug = uc?.getString("modrinth-slug") ?: "omnianimation",
            spigotResourceId = uc?.getString("spigot-resource-id") ?: "",
        )

        val browserSec = root.getConfigurationSection("gui.browser")
        val browser = BrowserGuiConfig(
            title = browserSec?.getString("title") ?: "&8OmniAnimation - Weapon Styles",
            rows = (browserSec?.getInt("rows", 4) ?: 4).coerceIn(2, 6),
            fillerMaterial = parseMaterial(browserSec?.getString("filler-material"), Material.GRAY_STAINED_GLASS_PANE),
            categorySlots = browserSec?.getIntegerList("category-slots")?.takeIf { it.isNotEmpty() }
                ?: listOf(11, 12, 13, 14, 15),
            toggleSlot = browserSec?.getInt("toggle-slot", 29) ?: 29,
            adminSlot = browserSec?.getInt("admin-slot", 31) ?: 31,
            closeSlot = browserSec?.getInt("close-slot", 33) ?: 33,
        )

        val adminSec = root.getConfigurationSection("gui.admin")
        val admin = AdminGuiConfig(
            title = adminSec?.getString("title") ?: "&8OmniAnimation - Admin Panel",
            rows = (adminSec?.getInt("rows", 4) ?: 4).coerceIn(2, 6),
            fillerMaterial = parseMaterial(adminSec?.getString("filler-material"), Material.BLACK_STAINED_GLASS_PANE),
            categorySlots = adminSec?.getIntegerList("category-slots")?.takeIf { it.isNotEmpty() }
                ?: listOf(11, 12, 13, 14, 15),
            fallbackToggleSlot = adminSec?.getInt("fallback-toggle-slot", 20) ?: 20,
            alwaysParticlesSlot = adminSec?.getInt("always-particles-slot", 21) ?: 21,
            modeToggleSlot = adminSec?.getInt("mode-toggle-slot", 22) ?: 22,
            damageToggleSlot = adminSec?.getInt("damage-toggle-slot", 23) ?: 23,
            reloadSlot = adminSec?.getInt("reload-slot", 24) ?: 24,
            backSlot = adminSec?.getInt("back-slot", 31) ?: 31,
        )

        return FlexConfig(
            mode = if (root.getString("mode", "always-on").equals("combat-only", true)) FlexMode.COMBAT_ONLY else FlexMode.ALWAYS_ON,
            viewRangeBlocks = root.getDouble("view-range-blocks", 32.0).toFloat(),
            selfViewOnly = root.getBoolean("self-view-only", true),
            preventBlockBreak = root.getBoolean("prevent-block-break", true),
            damageEnabled = root.getBoolean("damage.enabled", true),
            combatIdleTicks = root.getInt("combat-idle-ticks", 200),
            pdcCategoryKey = root.getString("detect.pdc-category-key") ?: "omnianimation:category",
            pdcWeaponKey = root.getString("detect.pdc-weapon-key") ?: "omnianimation:weapon",
            materialCategories = materialCategories,
            categories = categories,
            overridesByWeaponId = byWeaponId,
            overridesByDisplayName = byDisplayName,
            particleFallback = particleFallback,
            updateChecker = updateChecker,
            gui = GuiConfig(browser = browser, admin = admin),
        )
    }

    /** Parses a category (or override) section; unset keys fall back to [parent]'s values. */
    fun parseCategory(id: String, section: ConfigurationSection, parent: WeaponCategory?, logger: Logger): WeaponCategory? {
        val modelId = section.getString("model") ?: parent?.modelId
        if (modelId == null) {
            logger.warning("Category '$id' has no model; skipped")
            return null
        }
        val attacks = if (section.contains("attacks")) {
            section.getMapList("attacks").mapNotNull { parseAttack(it, "$id.attacks", logger) }
        } else parent?.attacks ?: emptyList()

        val defaultDisplayName = id.replace('_', ' ').split(' ')
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercaseChar() } }
        val styleName = section.getString("style")?.uppercase()
        val parsedStyle = styleName?.let { runCatching { SlashStyle.valueOf(it) }.getOrNull() }
            ?: parent?.style ?: SlashStyle.SLASH_ARC

        return WeaponCategory(
            id = id,
            modelId = modelId,
            mirrorHeldItem = if (section.contains("use-item-bone")) section.getBoolean("use-item-bone")
            else parent?.mirrorHeldItem ?: true,
            enabled = if (section.contains("enabled")) section.getBoolean("enabled")
            else parent?.enabled ?: true,
            displayName = section.getString("display-name") ?: parent?.displayName ?: defaultDisplayName,
            description = section.getString("description") ?: parent?.description ?: "Configured weapon combo style.",
            icon = parseMaterial(section.getString("icon"), parent?.icon ?: Material.IRON_SWORD),
            demoMaterial = parseMaterial(section.getString("demo-material"), parent?.demoMaterial ?: Material.IRON_SWORD),
            style = parsedStyle,
            particleColorHex = section.getString("particle-color") ?: parent?.particleColorHex ?: "#F59E0B",
            finisherColorHex = section.getString("finisher-color") ?: parent?.finisherColorHex ?: "#EF4444",
            swingSound = section.getString("swing-sound") ?: parent?.swingSound ?: "ENTITY_PLAYER_ATTACK_SWEEP",
            finisherSound = section.getString("finisher-sound") ?: parent?.finisherSound ?: "ENTITY_PLAYER_ATTACK_CRIT",
            hold = parseAnimSpec(section.getConfigurationSection("hold")) ?: parent?.hold ?: AnimationSpec("hold", lerpOutTicks = 8),
            unheld = parseAnimSpec(section.getConfigurationSection("unheld")) ?: parent?.unheld,
            flourish = parseAnimSpec(section.getConfigurationSection("flourish")) ?: parent?.flourish,
            inspect = parseAnimSpec(section.getConfigurationSection("inspect")) ?: parent?.inspect,
            attacks = attacks,
            special = section.getConfigurationSection("special")?.let { parseAttackSection(it) } ?: parent?.special,
            randomSequence = if (section.contains("sequence")) section.getString("sequence").equals("random", true)
            else parent?.randomSequence ?: false,
            resetTicks = if (section.contains("reset-ticks")) section.getInt("reset-ticks") else parent?.resetTicks ?: 40,
        )
    }

    private fun parseMaterial(name: String?, fallback: Material): Material =
        name?.let { Material.matchMaterial(it.uppercase()) } ?: fallback

    private fun parseAnimSpec(section: ConfigurationSection?): AnimationSpec? {
        val anim = section?.getString("anim") ?: return null
        return AnimationSpec(
            anim = anim,
            lerpInTicks = section.getInt("lerp-in-ticks", 0),
            lerpOutTicks = section.getInt("lerp-out-ticks", 0),
            cooldownTicks = section.getInt("cooldown-ticks", 0),
        )
    }

    private fun parseAttackSection(section: ConfigurationSection): AttackSpec? {
        val anim = section.getString("anim") ?: return null
        return AttackSpec(
            anim = anim,
            damage = section.getDouble("damage", 0.0),
            damageTick = section.getInt("damage-tick", 0),
            endTick = section.getInt("end-tick", 10),
            range = section.getDouble("range", 4.0),
            angleDeg = section.getDouble("angle", 120.0),
            cooldownTicks = section.getInt("cooldown-ticks", 0),
        )
    }

    private fun parseAttack(map: Map<*, *>, where: String, logger: Logger): AttackSpec? {
        val anim = map["anim"] as? String
        if (anim == null) {
            logger.warning("Attack without 'anim' in $where; skipped")
            return null
        }
        fun num(key: String, default: Double) = (map[key] as? Number)?.toDouble() ?: default
        return AttackSpec(
            anim = anim,
            damage = num("damage", 0.0),
            damageTick = num("damage-tick", 0.0).toInt(),
            endTick = num("end-tick", 10.0).toInt(),
            range = num("range", 4.0),
            angleDeg = num("angle", 120.0),
            cooldownTicks = num("cooldown-ticks", 0.0).toInt(),
        )
    }
}
