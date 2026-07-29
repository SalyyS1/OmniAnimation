package com.omni.animation.vfx

import com.omni.animation.config.SlashStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun times(s: Double) = Vec3(x * s, y * s, z * s)
}

/**
 * Pure-math 3D slash arc point generator.
 * Computes world-space sample coordinates relative to an origin and forward direction vector,
 * allowing unit tests to verify geometry without a Bukkit server runtime.
 */
object SlashGeometry {

    private fun basis(dirX: Double, dirY: Double, dirZ: Double): Triple<Vec3, Vec3, Vec3> {
        val len = sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ).coerceAtLeast(1e-6)
        val forward = Vec3(dirX / len, dirY / len, dirZ / len)

        // World up cross forward gives right vector; handle straight up/down gaze gracefully.
        var rx = -forward.z
        var rz = forward.x
        val rLen = sqrt(rx * rx + rz * rz)
        val right = if (rLen < 1e-4) Vec3(1.0, 0.0, 0.0) else Vec3(rx / rLen, 0.0, rz / rLen)

        // Up = right x forward
        val up = Vec3(
            right.y * forward.z - right.z * forward.y,
            right.z * forward.x - right.x * forward.z,
            right.x * forward.y - right.y * forward.x,
        )
        return Triple(forward, right, up)
    }

    /**
     * Generates 3D world-space sample points for a weapon slash arc.
     *
     * @param stepIndex 0-based combo step
     * @param isFinisher true on the final hit of a combo or a special strike
     */
    fun arcPoints(
        originX: Double,
        originY: Double,
        originZ: Double,
        dirX: Double,
        dirY: Double,
        dirZ: Double,
        style: SlashStyle,
        radius: Double,
        angleDeg: Double,
        stepIndex: Int,
        isFinisher: Boolean,
        samples: Int = 18,
    ): List<Vec3> {
        val (forward, right, up) = basis(dirX, dirY, dirZ)
        val origin = Vec3(originX, originY, originZ)
        val clampedRadius = radius.coerceIn(1.2, 5.5)
        val halfRad = Math.toRadians(angleDeg.coerceIn(30.0, 240.0) / 2.0)
        val n = samples.coerceAtLeast(6)

        return when (style) {
            SlashStyle.SLASH_ARC -> {
                val points = mutableListOf<Vec3>()
                val rollDeg = when {
                    isFinisher -> 0.0
                    stepIndex % 2 == 0 -> -26.0
                    else -> 26.0
                }
                points += buildArc(origin, forward, right, up, clampedRadius * 0.72, halfRad, rollDeg, stepIndex % 2 == 1, n)
                if (isFinisher) {
                    // Add an overhead cleave arc for the finisher strike.
                    points += buildArc(origin, forward, right, up, clampedRadius * 0.82, halfRad * 0.85, 90.0, false, n)
                }
                points
            }

            SlashStyle.CRESCENT_CUT -> {
                val points = mutableListOf<Vec3>()
                val roll = if (stepIndex % 2 == 0) -12.0 else 12.0
                points += buildArc(origin, forward, right, up, clampedRadius * 0.78, halfRad, roll, stepIndex % 2 == 1, n)
                if (isFinisher) {
                    points += buildArc(origin, forward, right, up, clampedRadius * 0.80, halfRad, -42.0, false, n)
                    points += buildArc(origin, forward, right, up, clampedRadius * 0.80, halfRad, 42.0, true, n)
                }
                points
            }

            SlashStyle.REAPING_SWEEP -> {
                val points = mutableListOf<Vec3>()
                val sweepHalf = maxOf(halfRad, Math.toRadians(80.0))
                val roll = if (stepIndex % 2 == 0) -8.0 else 8.0
                points += buildArc(origin, forward, right, up, clampedRadius * 0.82, sweepHalf, roll, stepIndex % 2 == 1, n + 6)
                if (isFinisher) {
                    points += buildArc(origin, forward, right, up, clampedRadius * 0.62, sweepHalf, 0.0, false, n)
                }
                points
            }

            SlashStyle.PIERCING_THRUST -> {
                val points = mutableListOf<Vec3>()
                val thrustLen = clampedRadius * 0.92
                for (i in 1..n) {
                    val t = i.toDouble() / n.toDouble()
                    val spiralAngle = t * PI * (if (isFinisher) 4.0 else 2.0) + stepIndex * 1.1
                    val spiralRadius = if (isFinisher) 0.34 * sin(t * PI) else 0.14 * sin(t * PI)
                    val offset = (forward * (0.6 + thrustLen * t)) +
                        (right * (cos(spiralAngle) * spiralRadius)) +
                        (up * (sin(spiralAngle) * spiralRadius))
                    points.add(origin + offset)
                }
                if (isFinisher) {
                    val tipCenter = origin + (forward * (0.6 + thrustLen * 0.85))
                    val ringSamples = 14
                    for (i in 0 until ringSamples) {
                        val theta = (2.0 * PI * i) / ringSamples
                        val ringOffset = (right * (cos(theta) * 0.75)) + (up * (sin(theta) * 0.75))
                        points.add(tipCenter + ringOffset)
                    }
                }
                points
            }

            SlashStyle.TWIN_CROSS -> {
                val points = mutableListOf<Vec3>()
                val r = clampedRadius * 0.72
                points += buildArc(origin, forward, right, up, r, halfRad * 0.85, -38.0, false, n - 2)
                points += buildArc(origin, forward, right, up, r, halfRad * 0.85, 38.0, true, n - 2)
                if (isFinisher) {
                    points += buildArc(origin, forward, right, up, r * 1.12, halfRad, 0.0, false, n)
                }
                points
            }
        }
    }

    private fun buildArc(
        origin: Vec3,
        forward: Vec3,
        right: Vec3,
        up: Vec3,
        radius: Double,
        halfRad: Double,
        rollDeg: Double,
        reverse: Boolean,
        samples: Int,
    ): List<Vec3> {
        val rollRad = Math.toRadians(rollDeg)
        val cosRoll = cos(rollRad)
        val sinRoll = sin(rollRad)
        val tiltedRight = (right * cosRoll) + (up * sinRoll)

        val result = ArrayList<Vec3>(samples)
        for (i in 0 until samples) {
            val frac = i.toDouble() / (samples - 1).coerceAtLeast(1)
            val t = if (reverse) 1.0 - frac else frac
            val theta = -halfRad + (2.0 * halfRad * t)
            val localForward = cos(theta) * radius
            val localRight = sin(theta) * radius
            result.add(origin + (forward * localForward) + (tiltedRight * localRight))
        }
        return result
    }
}
