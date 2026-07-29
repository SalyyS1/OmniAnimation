package com.omni.animation.model

import com.omni.animation.config.FlexConfig
import com.omni.animation.config.WeaponCategory
import java.util.logging.Logger

/**
 * Startup validation for configured weapon categories and optional ModelEngine blueprints.
 */
object BlueprintPreflight {

    /**
     * @return true when ModelEngine is absent (running in standalone 3D particle fallback mode)
     * or every enabled blueprint resolved with all required animations.
     */
    fun verify(config: FlexConfig, backend: ModelBackend, logger: Logger): Boolean {
        if (!backend.available) {
            if (config.particleFallback.enabled) {
                logger.info(
                    "ModelEngine not detected: running in standalone 3D particle slash mode " +
                        "for ${config.categories.values.count { it.enabled }} enabled weapon categories.",
                )
            } else {
                logger.warning(
                    "ModelEngine not detected and particle-fallback.enabled is false: " +
                        "enable particle-fallback in config.yml or install ModelEngine R4.1+.",
                )
            }
            return true
        }

        val categories = (config.categories.values + config.overridesByWeaponId.values)
            .distinctBy { it.id }
            .filter { it.enabled }

        var allPresent = true
        categories.forEach { category ->
            if (!backend.hasBlueprint(category.modelId)) {
                allPresent = false
                if (config.particleFallback.enabled) {
                    logger.info(
                        "Category '${category.id}' blueprint '${category.modelId}' not loaded in ModelEngine; " +
                            "using built-in 3D particle slash fallback until .bbmodel is added.",
                    )
                } else {
                    logger.warning(
                        "Category '${category.id}' uses model '${category.modelId}', which ModelEngine has not loaded. " +
                            "Copy its .bbmodel into plugins/ModelEngine/blueprints/ and run /meg reload.",
                    )
                }
                return@forEach
            }
            val available = backend.blueprintAnimations(category.modelId)
            val missing = requiredAnimations(category).filterNot { it in available }
            if (missing.isNotEmpty()) {
                allPresent = false
                logger.warning(
                    "Model '${category.modelId}' is missing animation(s) ${missing.joinToString()} " +
                        "required by category '${category.id}'. Available: ${available.joinToString()}",
                )
            }
        }
        return allPresent
    }

    private fun requiredAnimations(category: WeaponCategory): List<String> = buildList {
        add(category.hold.anim)
        category.unheld?.let { add(it.anim) }
        category.flourish?.let { add(it.anim) }
        category.inspect?.let { add(it.anim) }
        category.attacks.forEach { add(it.anim) }
        category.special?.let { add(it.anim) }
    }.distinct()
}
