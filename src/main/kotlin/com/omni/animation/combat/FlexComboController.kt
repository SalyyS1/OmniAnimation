package com.omni.animation.combat

import com.omni.animation.api.FlexAttackEvent
import com.omni.animation.config.AnimationSpec
import com.omni.animation.config.AttackSpec
import com.omni.animation.config.FlexConfig
import com.omni.animation.model.FlexModelService
import com.omni.animation.model.FlexSession
import com.omni.animation.vfx.SlashVfxRenderer
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import kotlin.random.Random

/**
 * Executes the combo state machine: LMB cycles the category's attack chain,
 * RMB plays inspect or fires the special. Damage lands on the configured animation frame
 * through a cone check routed via FlexAttackEvent.
 */
class FlexComboController(
    private val plugin: JavaPlugin,
    private val service: FlexModelService,
    private val vfx: SlashVfxRenderer,
    private val configProvider: () -> FlexConfig,
) {
    private companion object {
        const val PRIORITY_ACTION = 5
        const val DEFAULT_INSPECT_TICKS = 40
        fun nowTicks(): Long = System.nanoTime() / 50_000_000L
    }

    /** @return true when the click was consumed by a flex attack (caller should cancel vanilla behavior). */
    fun onLeftClick(player: Player): Boolean {
        val session = service.session(player) ?: return false
        val category = session.category ?: return false
        if (!category.enabled || category.attacks.isEmpty()) return false
        if (!acceptTrigger(session)) return true

        if (nowTicks() - session.lastCombatTick > category.resetTicks) {
            session.comboIndex = 0
        }
        val maxSteps = category.attacks.size
        val stepIndex = if (category.randomSequence) {
            Random.nextInt(maxSteps)
        } else {
            session.comboIndex % maxSteps
        }
        val attack = category.attacks[stepIndex]
        session.comboIndex = (stepIndex + 1) % maxSteps
        execute(player, session, attack, stepNumber = stepIndex + 1, maxSteps = maxSteps, isSpecial = false)
        return true
    }

    /**
     * Right-click: plain click plays the weapon-inspect pose, sneak + click fires the special.
     * Categories without an inspect animation fire the special on plain right-click.
     */
    fun onRightClick(player: Player): Boolean {
        val session = service.session(player) ?: return false
        val category = session.category ?: return false
        if (!category.enabled) return false

        val inspect = category.inspect
        if (inspect != null && !player.isSneaking) {
            return playInspect(player, session, inspect)
        }
        val special = category.special ?: return inspect?.let { playInspect(player, session, it) } ?: false
        if (!acceptTrigger(session)) return true

        val now = nowTicks()
        val lastUse = session.lastUseTick[special.anim] ?: Long.MIN_VALUE
        if (now - lastUse < special.cooldownTicks) return true
        session.lastUseTick[special.anim] = now

        val maxSteps = category.attacks.size.coerceAtLeast(1)
        execute(player, session, special, stepNumber = maxSteps, maxSteps = maxSteps, isSpecial = true)
        return true
    }

    private fun playInspect(player: Player, session: FlexSession, inspect: AnimationSpec): Boolean {
        if (!acceptTrigger(session)) return true
        val now = nowTicks()
        val lastUse = session.lastUseTick[inspect.anim] ?: Long.MIN_VALUE
        if (now - lastUse < inspect.cooldownTicks) return true
        session.lastUseTick[inspect.anim] = now

        val handle = session.modelHandle
        val lengthTicks = if (handle != null) {
            handle.play(inspect.anim, PRIORITY_ACTION, inspect.lerpInTicks, inspect.lerpOutTicks)
            handle.lengthTicks(inspect.anim) ?: DEFAULT_INSPECT_TICKS
        } else {
            20
        }

        val category = session.category
        val cfg = configProvider()
        if (category != null && cfg.particleFallback.enabled && (!session.usingModelEngine || cfg.particleFallback.alwaysShowWithModel)) {
            vfx.renderInspectFlourish(player, category)
        }

        session.attackLocked = true
        schedule(player, session, lengthTicks.toLong()) {
            session.attackLocked = false
            if (service.session(player) === session) {
                session.modelHandle?.stop(inspect.anim, PRIORITY_ACTION)
            }
        }
        return true
    }

    private fun acceptTrigger(session: FlexSession): Boolean {
        val now = nowTicks()
        if (session.lastTriggerAcceptTick == now) return false
        session.lastTriggerAcceptTick = now
        if (session.attackLocked) return false
        return true
    }

    private fun execute(
        player: Player,
        session: FlexSession,
        attack: AttackSpec,
        stepNumber: Int,
        maxSteps: Int,
        isSpecial: Boolean,
    ) {
        val now = nowTicks()
        session.attackLocked = true
        session.lastCombatTick = now

        session.modelHandle?.play(attack.anim, PRIORITY_ACTION, 0, 5)

        val category = session.category
        val cfg = configProvider()
        val renderParticles = category != null &&
            cfg.particleFallback.enabled &&
            (!session.usingModelEngine || cfg.particleFallback.alwaysShowWithModel)

        if (renderParticles) {
            vfx.renderComboSlash(
                player = player,
                category = category!!,
                stepNumber = stepNumber,
                maxSteps = maxSteps,
                range = attack.range,
                angleDeg = attack.angleDeg,
                isSpecial = isSpecial,
            )
        }

        schedule(player, session, attack.damageTick.toLong()) {
            if (player.isOnline && service.session(player) === session) {
                applyDamage(player, session, attack, playDefaultSound = !renderParticles)
            }
        }
        schedule(player, session, attack.endTick.toLong()) {
            session.attackLocked = false
            if (service.session(player) === session) {
                session.modelHandle?.stop(attack.anim, PRIORITY_ACTION)
            }
        }
    }

    private fun applyDamage(player: Player, session: FlexSession, attack: AttackSpec, playDefaultSound: Boolean) {
        if (playDefaultSound) {
            player.world.playSound(player.location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.6f + Random.nextFloat() * 0.2f)
        }
        val categoryId = session.category?.id ?: return
        val damageEnabled = configProvider().damageEnabled
        ConeDamage.targets(player, attack.range, attack.angleDeg).forEach { target ->
            val event = FlexAttackEvent(player, target, categoryId, attack.anim, attack.damage)
            Bukkit.getPluginManager().callEvent(event)
            if (damageEnabled && !event.isCancelled && event.damage > 0) {
                target.damage(event.damage, player)
            }
        }
    }

    private fun schedule(player: Player, session: FlexSession, delayTicks: Long, action: () -> Unit) {
        val taskRef = player.scheduler.runDelayed(plugin, { task ->
            session.pendingTasks.remove(task)
            action()
        }, null, delayTicks.coerceAtLeast(1L))
        if (taskRef != null) {
            session.pendingTasks.add(taskRef)
        }
    }
}
