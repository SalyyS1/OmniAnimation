package com.omni.animation.util

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer

object TextUtil {
    private val mini = MiniMessage.miniMessage()
    private val legacy = LegacyComponentSerializer.builder()
        .character('&')
        .hexColors()
        .useUnusualXRepeatedCharacterHexFormat()
        .build()

    fun component(raw: String): Component {
        if (raw.isEmpty()) return Component.empty()
        val parsed = if (raw.contains('<') && raw.contains('>')) {
            runCatching { mini.deserialize(raw) }.getOrElse { legacy.deserialize(raw) }
        } else {
            legacy.deserialize(raw)
        }
        return parsed.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
    }

    fun chat(raw: String): Component {
        if (raw.isEmpty()) return Component.empty()
        return if (raw.contains('<') && raw.contains('>')) {
            runCatching { mini.deserialize(raw) }.getOrElse { legacy.deserialize(raw) }
        } else {
            legacy.deserialize(raw)
        }
    }
}
