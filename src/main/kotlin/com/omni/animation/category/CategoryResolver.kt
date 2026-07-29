package com.omni.animation.category

import com.omni.animation.config.WeaponCategory
import org.bukkit.inventory.ItemStack

/** Maps a held ItemStack to its weapon category (null = normal item, no flex). */
interface CategoryResolver {
    fun resolve(item: ItemStack): WeaponCategory?
}
