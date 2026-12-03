package com.maxinesworld.featurerewards

import org.junit.Assert.assertEquals
import org.junit.Test

class DailyQuestRewardWriterTest {

    @Test
    fun `home phrase completions count toward the daily quest`() {
        val counted = countedQuestCompletionIds(
            completed = listOf("home-phrase:magandang-umaga", "vid-1"),
            passedMediaIds = setOf("vid-1"),
            passedArenaQuestIds = emptySet(),
        )

        assertEquals(setOf("home-phrase:magandang-umaga", "vid-1"), counted)
    }

    @Test
    fun `arena completions still count`() {
        val counted = countedQuestCompletionIds(
            completed = listOf("arena:pack-1"),
            passedMediaIds = emptySet(),
            passedArenaQuestIds = setOf("arena:pack-1"),
        )

        assertEquals(setOf("arena:pack-1"), counted)
    }

    @Test
    fun `completions without evidence are dropped`() {
        val counted = countedQuestCompletionIds(
            completed = listOf("home-phrase:x", "vid-2", "review:c1:math"),
            passedMediaIds = setOf("vid-1"),
            passedArenaQuestIds = emptySet(),
        )

        assertEquals(setOf("home-phrase:x"), counted)
    }
}
