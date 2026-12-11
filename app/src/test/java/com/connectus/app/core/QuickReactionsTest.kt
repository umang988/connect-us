package com.connectus.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickReactionsTest {
    private val base = listOf("❤️", "😂", "😮")

    @Test fun replacePutsEmojiInSlot() {
        assertEquals(listOf("❤️", "🔥", "😮"), QuickReactions.replace(base, 1, "🔥"))
    }

    @Test fun replaceWithEmojiAlreadyOnBarSwapsThem() {
        assertEquals(listOf("😮", "😂", "❤️"), QuickReactions.replace(base, 0, "😮"))
    }

    @Test fun replaceWithSameEmojiChangesNothing() {
        assertEquals(base, QuickReactions.replace(base, 2, "😮"))
    }

    @Test fun replaceOutOfRangeChangesNothing() {
        assertEquals(base, QuickReactions.replace(base, 5, "🔥"))
    }

    @Test fun addAppends() {
        assertEquals(base + "🔥", QuickReactions.add(base, "🔥"))
    }

    @Test fun addSkipsDuplicates() {
        assertEquals(base, QuickReactions.add(base, "😂"))
    }

    @Test fun addStopsWhenFull() {
        val full = (1..QuickReactions.MAX).map { "e$it" }
        assertEquals(full, QuickReactions.add(full, "🔥"))
    }

    @Test fun removeTakesSlotAway() {
        assertEquals(listOf("❤️", "😮"), QuickReactions.remove(base, 1))
    }

    @Test fun removeKeepsTheLastOne() {
        assertEquals(listOf("❤️"), QuickReactions.remove(listOf("❤️"), 0))
    }

    @Test fun encodeDecodeRoundTripsJoinedEmoji() {
        // Family (joined with zero-width joiners), a flag and a skin tone.
        val list = listOf("👩‍❤️‍👨", "🇮🇳", "👍🏽", "❤️")
        assertEquals(list, QuickReactions.decode(QuickReactions.encode(list)))
    }

    @Test fun decodeFallsBackToDefault() {
        assertEquals(QuickReactions.Default, QuickReactions.decode(null))
        assertEquals(QuickReactions.Default, QuickReactions.decode(""))
        assertEquals(QuickReactions.Default, QuickReactions.decode("not json"))
        assertEquals(QuickReactions.Default, QuickReactions.decode("[\"\", \"  \"]"))
    }

    @Test fun decodeDropsRepeatsAndCapsLength() {
        val raw = QuickReactions.encode(listOf("❤️", "❤️") + (1..10).map { "e$it" })
        val decoded = QuickReactions.decode(raw)
        assertEquals(QuickReactions.MAX, decoded.size)
        assertEquals(listOf("❤️", "e1"), decoded.take(2))
    }
}
