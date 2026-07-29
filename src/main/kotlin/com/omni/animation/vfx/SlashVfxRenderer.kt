package com.omni.animation.vfx

import com.omni.animation.config.ParticleFallbackConfig
import com.omni.animation.config.SlashStyle
import com.omni.animation.config.WeaponCategory
import com.omni.animation.util.TextUtil
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

/**
 * Renders crisp 3D particle weapon-slash combo arcs, plays directional swing sounds,
 * and sends ActionBar combo step indicators.
 */
class SlashVfxRenderer(
    private val plugin: JavaPlugin,
    private val fallbackProvider: () -> ParticleFallbackConfig,
) {
    fun renderComboSlash(
        player: Player,
        category: WeaponCategory,
        stepNumber: Int,
        maxSteps: Int,
        range: Double,
        angleDeg: Double,
        isSpecial: Boolean = false,
    ) {
        val cfg = fallbackProvider()
        val isFinisher = isSpecial || (maxSteps > 0 && stepNumber >= maxSteps)
        val color = parseHexColor(if (isFinisher) category.finisherColorHex else category.particleColorHex)
        val dust = Particle.DustOptions(color, if (isFinisher) 1.35f else 1.05f)

        val eye = player.eyeLocation
        val dir = eye.direction
        val anchorY = eye.y - 0.25
        val points = SlashGeometry.arcPoints(
            originX = eye.x,
            originY = anchorY,
            originZ = eye.z,
            dirX = dir.x,
            dirY = dir.y,
            dirZ = dir.z,
            style = category.style,
            radius = range.coerceIn(2.2, 4.8),
            angleDeg = angleDeg,
            stepIndex = (stepNumber - 1).coerceAtLeast(0),
            isFinisher = isFinisher,
        )

        val world = player.world
        points.forEachIndexed { idx, pt ->
            val loc = Location(world, pt.x, pt.y, pt.z)
            world.spawnParticle(Particle.DUST, loc, 1, 0.0, 0.0, 0.0, 0.0, dust)
            if (idx % 4 == 0) {
                val accent = accentParticle(category.style, isFinisher)
                world.spawnParticle(accent, loc, 1, 0.02, 0.02, 0.02, 0.01)
            }
        }

        if (isFinisher) {
            val mid = points.getOrNull(points.size / 2)
            if (mid != null) {
                world.spawnParticle(Particle.SWEEP_ATTACK, Location(world, mid.x, mid.y, mid.z), 1, 0.0, 0.0, 0.0, 0.0)
            }
        }

        val soundName = if (isFinisher) category.finisherSound else category.swingSound
        val sound = resolveSound(soundName)
        val pitch = when {
            isSpecial -> 0.85f
            isFinisher -> 1.18f
            else -> 0.88f + ((stepNumber - 1).coerceAtLeast(0) * 0.12f)
        }.coerceIn(0.5f, 2.0f)
        world.playSound(eye, sound, if (isFinisher) 1.0f else 0.8f, pitch)

        if (cfg.actionbarEnabled) {
            val template = when {
                isSpecial -> cfg.specialFormat
                isFinisher -> cfg.finisherFormat
                else -> cfg.comboFormat
            }
            val rendered = template
                .replace("%category%", category.displayName)
                .replace("%step%", stepNumber.toString())
                .replace("%max%", maxSteps.coerceAtLeast(1).toString())
            player.sendActionBar(TextUtil.chat(rendered))
        }
    }

    fun renderInspectFlourish(player: Player, category: WeaponCategory) {
        val cfg = fallbackProvider()
        val color = parseHexColor(category.particleColorHex)
        val dust = Particle.DustOptions(color, 0.9f)
        val eye = player.eyeLocation
        val dir = eye.direction
        val center = eye.clone().add(dir.clone().multiply(1.4)).subtract(0.0, 0.25, 0.0)
        val world = player.world
        for (i in 0 until 12) {
            val angle = (2.0 * Math.PI * i) / 12.0
            val loc = center.clone().add(Math.cos(angle) * 0.45, Math.sin(angle) * 0.25, Math.sin(angle) * 0.45)
            world.spawnParticle(Particle.DUST, loc, 1, 0.0, 0.0, 0.0, 0.0, dust)
        }
        world.playSound(eye, Sound.ITEM_ARMOR_EQUIP_IRON, 0.7f, 1.35f)
        if (cfg.actionbarEnabled) {
            player.sendActionBar(TextUtil.chat(cfg.inspectFormat.replace("%category%", category.displayName)))
        }
    }

    /** Plays a 3-step live combo demonstration in front of the player (used by /omnianim gui). */
    fun playComboPreview(player: Player, category: WeaponCategory) {
        val total = category.attacks.size.coerceIn(1, 3)
        for (i in 0 until total) {
            val spec = category.attacks.getOrNull(i)
            val range = spec?.range ?: 4.0
            val angle = spec?.angleDeg ?: 120.0
            val delay = (i * 8L)
            if (delay == 0L) {
                player.scheduler.run(plugin, { _ ->
                    if (player.isOnline) {
                        renderComboSlash(player, category, i + 1, total, range, angle, isSpecial = false)
                    }
                }, null)
            } else {
                player.scheduler.runDelayed(plugin, { _ ->
                    if (player.isOnline) {
                        renderComboSlash(player, category, i + 1, total, range, angle, isSpecial = false)
                    }
                }, null, delay)
            }
        }
    }

    private fun accentParticle(style: SlashStyle, isFinisher: Boolean): Particle = when (style) {
        SlashStyle.SLASH_ARC -> if (isFinisher) Particle.FLAME else Particle.CRIT
        SlashStyle.CRESCENT_CUT -> if (isFinisher) Particle.ENCHANTED_HIT else Particle.CRIT
        SlashStyle.REAPING_SWEEP -> if (isFinisher) Particle.SOUL_FIRE_FLAME else Particle.PORTAL
        SlashStyle.PIERCING_THRUST -> if (isFinisher) Particle.END_ROD else Particle.CRIT
        SlashStyle.TWIN_CROSS -> if (isFinisher) Particle.ELECTRIC_SPARK else Particle.CRIT
    }

    private fun resolveSound(name: String): Sound {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Sound.ENTITY_PLAYER_ATTACK_SWEEP
        val normalized = trimmed.lowercase().removePrefix("minecraft:").replace('_', '.')
        val key = NamespacedKey.minecraft(normalized)
        return runCatching { Registry.SOUNDS.get(key) }.getOrNull()
            ?: Sound.ENTITY_PLAYER_ATTACK_SWEEP
    }

    companion object {
        fun parseHexColor(hex: String): Color {
            val clean = hex.trim().removePrefix("#")
            val rgb = clean.toIntOrNull(16) ?: 0xF59E0B
            return Color.fromRGB((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
        }
    }
}
