package com.omni.animation.category

import com.omni.animation.config.FlexConfig
import com.omni.animation.config.WeaponCategory
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/**
 * Config-driven resolution, in priority order:
 * 1. bespoke override via PDC weapon key
 * 2. bespoke override via exact display name (legacy fallback)
 * 3. category via PDC category key
 * 4. category via material mapping
 */
class ConfigCategoryResolver(private val config: FlexConfig) : CategoryResolver {

    private val categoryKey: NamespacedKey? = NamespacedKey.fromString(config.pdcCategoryKey)
    private val weaponKey: NamespacedKey? = NamespacedKey.fromString(config.pdcWeaponKey)
    private val plain = PlainTextComponentSerializer.plainText()

    override fun resolve(item: ItemStack): WeaponCategory? {
        if (item.type.isAir) return null
        val meta = if (item.hasItemMeta()) item.itemMeta else null

        if (meta != null) {
            weaponKey?.let { key ->
                meta.persistentDataContainer.get(key, PersistentDataType.STRING)
                    ?.let { config.overridesByWeaponId[it] }
                    ?.takeIf { it.enabled }
                    ?.let { return it }
            }
            if (config.overridesByDisplayName.isNotEmpty()) {
                meta.displayName()?.let { name ->
                    config.overridesByDisplayName[plain.serialize(name)]
                        ?.takeIf { it.enabled }
                        ?.let { return it }
                }
            }
            categoryKey?.let { key ->
                meta.persistentDataContainer.get(key, PersistentDataType.STRING)
                    ?.let { config.categories[it] }
                    ?.takeIf { it.enabled }
                    ?.let { return it }
            }
        }

        return config.materialCategories[item.type]
            ?.let { config.categories[it] }
            ?.takeIf { it.enabled }
    }
}
