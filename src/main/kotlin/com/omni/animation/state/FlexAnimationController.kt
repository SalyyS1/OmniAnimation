package com.omni.animation.state

import com.ticxo.modelengine.api.animation.BlueprintAnimation
import com.ticxo.modelengine.api.animation.handler.IStateMachineHandler
import com.ticxo.modelengine.api.animation.property.IAnimationProperty
import com.ticxo.modelengine.api.model.ActiveModel

/**
 * Thin stateless wrapper over ModelEngine's AnimationHandler using priority layering.
 * Lerp inputs are in ticks; the ModelEngine API takes seconds.
 */
class FlexAnimationController(private val model: ActiveModel) {

    companion object {
        const val PRIORITY_HOLD = 2
        const val PRIORITY_ACTION = 5

        private fun ticksToSeconds(ticks: Int): Double = ticks / 20.0
    }

    fun play(
        name: String,
        priority: Int,
        lerpInTicks: Int = 0,
        lerpOutTicks: Int = 0,
        speed: Double = 1.0,
        loop: BlueprintAnimation.LoopMode? = null,
        force: Boolean = true,
    ): IAnimationProperty? {
        val handler = model.animationHandler
        val lerpIn = ticksToSeconds(lerpInTicks)
        val lerpOut = ticksToSeconds(lerpOutTicks)
        val property = if (handler is IStateMachineHandler) {
            handler.playAnimation(priority, name, lerpIn, lerpOut, speed, force)
        } else {
            handler.playAnimation(name, lerpIn, lerpOut, speed, force)
        }
        loop?.let { property?.setForceLoopMode(it) }
        property?.setForceOverride(BlueprintAnimation.OverrideMode.OVERRIDE)
        return property
    }

    fun stop(name: String, priority: Int) {
        val handler = model.animationHandler
        if (handler is IStateMachineHandler) handler.stopAnimation(priority, name)
        else handler.stopAnimation(name)
    }

    fun isPlaying(name: String, priority: Int): Boolean {
        val handler = model.animationHandler
        return if (handler is IStateMachineHandler) handler.isPlayingAnimation(priority, name)
        else handler.isPlayingAnimation(name)
    }

    /** Animation length in ticks from the blueprint, or null when the animation is missing. */
    fun lengthTicks(name: String): Int? =
        model.blueprint.animations[name]?.let { (it.length * 20.0).toInt() }
}
