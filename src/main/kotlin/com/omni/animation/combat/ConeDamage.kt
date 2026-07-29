package com.omni.animation.combat

import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Horizontal cone hit detection (yaw-based, like the sample's EntitiesInCone{a;r}).
 * The math core is Bukkit-free so it stays unit-testable.
 */
object ConeDamage {

    /**
     * True when the target position lies within [range] of the origin and inside the
     * horizontal cone of [angleDeg] opening centered on direction (dirX, dirZ).
     * Vertical offset counts toward range but not toward the angle (melee sweeps hit
     * slightly above/below eye level).
     */
    fun isInCone(
        originX: Double, originY: Double, originZ: Double,
        dirX: Double, dirZ: Double,
        targetX: Double, targetY: Double, targetZ: Double,
        range: Double, angleDeg: Double,
    ): Boolean {
        val dx = targetX - originX
        val dy = targetY - originY
        val dz = targetZ - originZ
        if (dx * dx + dy * dy + dz * dz > range * range) return false

        val horizontal = sqrt(dx * dx + dz * dz)
        if (horizontal < 1e-6) return true // directly above/below within range: count as hit

        val dirLen = sqrt(dirX * dirX + dirZ * dirZ)
        if (dirLen < 1e-6) return false // looking straight up/down: no horizontal cone

        val dot = (dx / horizontal) * (dirX / dirLen) + (dz / horizontal) * (dirZ / dirLen)
        return dot >= cos(Math.toRadians(angleDeg / 2.0))
    }

    /** Living entities inside the player's view cone with line of sight, excluding the player. */
    fun targets(player: Player, range: Double, angleDeg: Double): List<LivingEntity> {
        val eye = player.eyeLocation
        val dir = eye.direction
        return player.getNearbyEntities(range, range, range)
            .filterIsInstance<LivingEntity>()
            .filter { it != player && !it.isDead }
            .filter {
                isInCone(
                    eye.x, eye.y, eye.z,
                    dir.x, dir.z,
                    it.location.x, it.location.y + it.height / 2.0, it.location.z,
                    range, angleDeg,
                )
            }
            .filter { player.hasLineOfSight(it) }
    }
}
