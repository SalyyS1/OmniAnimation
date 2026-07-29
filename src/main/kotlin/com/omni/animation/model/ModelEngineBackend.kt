package com.omni.animation.model

import com.omni.animation.state.FlexAnimationController
import com.ticxo.modelengine.api.ModelEngineAPI
import com.ticxo.modelengine.api.entity.data.BukkitEntityData
import com.ticxo.modelengine.api.model.ActiveModel
import com.ticxo.modelengine.api.model.ModeledEntity
import com.ticxo.modelengine.api.model.bone.BoneBehaviorTypes
import com.ticxo.modelengine.api.model.operation.ModelOperation
import com.ticxo.modelengine.api.model.operation.OperationType
import com.ticxo.modelengine.api.nms.entity.wrapper.TrackedEntity
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.function.Predicate

/**
 * Optional ModelEngine R4.1+ integration. Only loaded when ModelEngine is enabled.
 */
class ModelEngineBackend(private val plugin: JavaPlugin) : ModelBackend {

    private companion object {
        const val MAX_BODY_ANGLE = 180f
    }

    override val available: Boolean = true

    override val versionInfo: String
        get() = "ModelEngine ${plugin.server.pluginManager.getPlugin("ModelEngine")?.pluginMeta?.version ?: "R4"}"

    var itemTransform: ItemDisplay.ItemDisplayTransform = ItemDisplay.ItemDisplayTransform.THIRDPERSON_RIGHTHAND

    override fun hasBlueprint(modelId: String): Boolean =
        runCatching { ModelEngineAPI.getBlueprint(modelId) != null }.getOrDefault(false)

    override fun blueprintAnimations(modelId: String): Set<String> =
        runCatching { ModelEngineAPI.getBlueprint(modelId)?.animations?.keys ?: emptySet() }.getOrDefault(emptySet())

    override fun apply(
        player: Player,
        modelId: String,
        mirrorHeldItem: Boolean,
        viewRangeBlocks: Float,
        selfViewOnly: Boolean,
    ): ModelHandle? {
        if (!hasBlueprint(modelId)) return null
        return try {
            applyUnsafe(player, modelId, mirrorHeldItem, viewRangeBlocks, selfViewOnly)
        } catch (t: Throwable) {
            plugin.logger.severe("Failed to apply flex model $modelId to ${player.name}: $t")
            runCatching { restoreVanilla(player) }
            null
        }
    }

    private fun replacesWholeBody(modelId: String): Boolean {
        val blueprint = ModelEngineAPI.getBlueprint(modelId) ?: return false
        val bones = runCatching { blueprint.flatMap.values }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: blueprint.bones.values
        val limbKinds = bones.flatMap { bone ->
            val behaviors = runCatching { bone.behaviors }.getOrNull() ?: return@flatMap emptyList()
            listOf(
                behaviors[BoneBehaviorTypes.PLAYER_LIMB.id]?.get("limb")?.toString(),
                behaviors[BoneBehaviorTypes.USER_LIMB.id]?.get("type")?.toString(),
            )
        }
        return BodyCoverage.replacesWholeBody(limbKinds)
    }

    private fun applyUnsafe(
        player: Player,
        modelId: String,
        mirrorHeldItem: Boolean,
        viewRangeBlocks: Float,
        selfViewOnly: Boolean,
    ): ModelHandle {
        val hideVanillaBody = replacesWholeBody(modelId)
        val viewRangeUnits = maxOf(viewRangeBlocks / 64f, 0.05f)

        val result = ModelOperation.builder()
            .bukkitEntity(player)
            .modelId(modelId)
            .baseInvisible(hideVanillaBody)
            .useStateMachine(true)
            .useBaseAsPivot(true)
            .invisibleUpdate(false)
            .viewSelf(true)
            .playerPredicate(
                if (selfViewOnly && !hideVanillaBody) Predicate { false }
                else TrackedEntity.DEFAULT_PREDICATE,
            )
            .viewRange(viewRangeUnits)
            .viewRadius(0)
            .showHitbox(false)
            .showShadow(false)
            .shouldSave(false)
            .overrideHitbox(false)
            .operate(OperationType.ADD_MODEL)

        result.exception()?.let { throw it }
        val modeled = result.modeledEntity()
            ?: error("ModelEngine returned no modeled entity for '$modelId'")
        val model = result.model()
            ?: error("ModelEngine returned no active model for '$modelId'")

        tightenBodyTracking(modeled)

        model.bones.values.forEach { bone ->
            bone.getBoneBehavior(BoneBehaviorTypes.PLAYER_LIMB).ifPresent { it.setTexture(player) }
            bone.getBoneBehavior(BoneBehaviorTypes.USER_LIMB).ifPresent { it.setTexture(player) }
            if (mirrorHeldItem) {
                bone.getBoneBehavior(BoneBehaviorTypes.ITEM).ifPresent { held ->
                    held.setItemProvider { player.inventory.itemInMainHand }
                    held.setDisplay(itemTransform)
                }
            }
        }

        return ModelEngineHandle(modelId, modeled, model, hideVanillaBody)
    }

    private fun tightenBodyTracking(modeled: ModeledEntity) {
        val controller = modeled.base.bodyRotationController
        controller.setPlayerMode(true)
        runCatching {
            controller.rotationDelay = 0
            controller.rotationDuration = 0
            controller.stableAngle = 0f
            controller.maxBodyAngle = MAX_BODY_ANGLE
            controller.minBodyAngle = -MAX_BODY_ANGLE
        }.onFailure {
            plugin.logger.fine("Could not tune body rotation tracking: $it")
        }
    }

    private fun restoreVanilla(player: Player) {
        runCatching {
            ModelEngineAPI.getModeledEntity(player.uniqueId)?.let { modeled ->
                modeled.isBaseEntityVisible = true
                (modeled.base.data as? BukkitEntityData)?.tracked?.let { tracked ->
                    tracked.removeForcedPairing(player.uniqueId)
                    tracked.setPlayerPredicate(TrackedEntity.DEFAULT_PREDICATE)
                }
            }
        }
        runCatching { ModelEngineAPI.getEntityHandler().setForcedInvisible(player, false) }
        runCatching { ModelEngineAPI.getPivotOverrideRegistry().remove(player.uniqueId) }
    }

    override fun cleanupStray(player: Player, knownModelIds: Set<String>) {
        val modeled = runCatching { ModelEngineAPI.getModeledEntity(player.uniqueId) }.getOrNull()
        if (modeled == null) {
            runCatching { ModelEngineAPI.getEntityHandler().setForcedInvisible(player, false) }
            return
        }
        val stray = modeled.models.keys.filter { it in knownModelIds }
        if (stray.isNotEmpty()) {
            plugin.logger.info("Removing stray flex model(s) $stray from ${player.name}")
            stray.forEach { id ->
                runCatching { modeled.removeModel(id).ifPresent { model -> model.destroy() } }
            }
        }
        if (modeled.models.isEmpty()) {
            runCatching {
                modeled.markRemoved()
                ModelEngineAPI.removeModeledEntity(player.uniqueId)
            }
            restoreVanilla(player)
        }
    }

    private inner class ModelEngineHandle(
        override val modelId: String,
        private val modeledEntity: ModeledEntity,
        private val activeModel: ActiveModel,
        override val vanillaBodyHidden: Boolean,
    ) : ModelHandle {

        private val controller = FlexAnimationController(activeModel)

        override fun play(anim: String, priority: Int, lerpInTicks: Int, lerpOutTicks: Int) {
            controller.play(anim, priority, lerpInTicks, lerpOutTicks)
        }

        override fun stop(anim: String, priority: Int) {
            controller.stop(anim, priority)
        }

        override fun lengthTicks(anim: String): Int? = controller.lengthTicks(anim)

        override fun remove(player: Player) {
            runCatching {
                modeledEntity.removeModel(modelId).ifPresent { it.destroy() }
                if (modeledEntity.models.isEmpty()) {
                    modeledEntity.markRemoved()
                    ModelEngineAPI.removeModeledEntity(player.uniqueId)
                }
            }.onFailure { plugin.logger.warning("Flex model teardown issue for ${player.name}: $it") }
            restoreVanilla(player)
        }
    }
}
