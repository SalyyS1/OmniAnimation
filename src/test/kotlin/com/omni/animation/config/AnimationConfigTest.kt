package com.omni.animation.config

import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Parses a realistic config.yml and verifies category parsing + override inherit merge. */
class AnimationConfigTest {

    private val yaml = """
        mode: combat-only
        view-range-blocks: 24
        damage:
          enabled: false
        detect:
          materials:
            greatsword: [IRON_SWORD, DIAMOND_SWORD]
            missing_category: [STICK]
        categories:
          greatsword:
            model: flex_greatsword
            hold: {anim: hold, lerp-out-ticks: 8}
            flourish: {anim: flourish, cooldown-ticks: 20}
            sequence: ordered
            reset-ticks: 40
            attacks:
              - {anim: attack_1, damage: 5.0, damage-tick: 5, end-tick: 16, range: 4.0, angle: 120}
              - {anim: attack_2, damage: 5.0, damage-tick: 6, end-tick: 25, range: 4.0, angle: 120}
            special: {anim: special, damage: 8.0, damage-tick: 15, end-tick: 29, cooldown-ticks: 100}
          broken_no_model:
            hold: {anim: hold}
        overrides:
          ice_greatsword:
            display-name: "Ice Greatsword Sword"
            model: ice_greatsword
            use-item-bone: false
            inherit: greatsword
          bad_inherit:
            model: whatever
            inherit: nope
    """.trimIndent()

    private fun parse(): FlexConfig {
        val cfg = YamlConfiguration()
        cfg.loadFromString(yaml)
        return AnimationConfig.parse(cfg, Logger.getAnonymousLogger())
    }

    @Test
    fun `parses top-level settings`() {
        val config = parse()
        assertEquals(FlexMode.COMBAT_ONLY, config.mode)
        assertEquals(24f, config.viewRangeBlocks)
        assertFalse(config.damageEnabled)
        assertTrue(config.preventBlockBreak) // default
    }

    @Test
    fun `parses category with attacks and special`() {
        val category = parse().categories.getValue("greatsword")
        assertEquals("flex_greatsword", category.modelId)
        assertEquals(2, category.attacks.size)
        assertEquals(5, category.attacks[0].damageTick)
        assertEquals(100, category.special?.cooldownTicks)
        assertEquals(8, category.hold.lerpOutTicks)
        assertFalse(category.randomSequence)
    }

    @Test
    fun `category without model is skipped`() {
        assertNull(parse().categories["broken_no_model"])
    }

    @Test
    fun `material map skips unknown categories`() {
        val config = parse()
        assertEquals("greatsword", config.materialCategories[Material.IRON_SWORD])
        assertNull(config.materialCategories[Material.STICK])
    }

    @Test
    fun `override inherits moveset but keeps own model and item-bone flag`() {
        val override = parse().overridesByWeaponId.getValue("ice_greatsword")
        assertEquals("ice_greatsword", override.modelId)
        assertFalse(override.mirrorHeldItem)
        assertEquals(2, override.attacks.size) // inherited from greatsword
        assertEquals("special", override.special?.anim)
        assertEquals(20, override.flourish?.cooldownTicks)
    }

    @Test
    fun `override with unknown inherit is skipped and display-name is indexed`() {
        val config = parse()
        assertNull(config.overridesByWeaponId["bad_inherit"])
        assertNotNull(config.overridesByDisplayName["Ice Greatsword Sword"])
    }

    @Test
    fun `shipped default config parses all five weapon categories cleanly`() {
        val stream = javaClass.classLoader.getResourceAsStream("config.yml")
        assertNotNull(stream, "Default config.yml must be present on test classpath")
        val cfg = YamlConfiguration()
        cfg.loadFromString(stream.bufferedReader().readText())
        val parsed = AnimationConfig.parse(cfg, Logger.getAnonymousLogger())
        assertEquals(5, parsed.categories.size)
        listOf("greatsword", "katana", "scythe", "spear", "dual_daggers").forEach { id ->
            val cat = parsed.categories[id]
            assertNotNull(cat, "Missing default category $id")
            assertTrue(cat.enabled)
            assertEquals(3, cat.attacks.size)
            assertNotNull(cat.special)
        }
        assertTrue(parsed.particleFallback.enabled)
        assertTrue(parsed.updateChecker.enabled)
    }
}
