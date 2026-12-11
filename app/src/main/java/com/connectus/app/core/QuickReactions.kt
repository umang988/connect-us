package com.connectus.app.core

import org.json.JSONArray

/**
 * The emojis on the bar that opens when you hold a message. They can be changed in
 * Settings › Reactions, or by holding one on the bar. Any emoji can still be sent with the bar's
 * + button: the partner's phone shows whatever arrives, so these are only a local shortcut.
 */
object QuickReactions {
    val Default = listOf("❤️", "😂", "😮", "😢", "🙏", "👍")
    const val MAX = 8

    /** Put [emoji] in slot [index]. If it is already in another slot, the two swap places. */
    fun replace(list: List<String>, index: Int, emoji: String): List<String> {
        if (index !in list.indices) return list
        val out = list.toMutableList()
        val existing = out.indexOf(emoji)
        if (existing >= 0) out[existing] = out[index]
        out[index] = emoji
        return out
    }

    /** Add [emoji] at the end, unless it's already there or the bar is full. */
    fun add(list: List<String>, emoji: String): List<String> =
        if (emoji in list || list.size >= MAX) list else list + emoji

    /** Take slot [index] away, always keeping at least one. */
    fun remove(list: List<String>, index: Int): List<String> =
        if (list.size <= 1 || index !in list.indices) list else list.filterIndexed { i, _ -> i != index }

    fun encode(list: List<String>): String = JSONArray(list).toString()

    /** Tolerates anything stored: blanks and repeats are dropped, and nothing usable gives [Default]. */
    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return Default
        val parsed = runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.optString(it).trim() }
        }.getOrDefault(emptyList())
        return parsed.filter { it.isNotEmpty() }.distinct().take(MAX).ifEmpty { Default }
    }
}
