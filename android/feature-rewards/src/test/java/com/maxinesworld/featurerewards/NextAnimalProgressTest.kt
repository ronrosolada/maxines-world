package com.maxinesworld.featurerewards

import com.maxinesworld.coremodel.CollectibleBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextAnimalProgressTest {
    private fun badge(id: String, biome: String, collected: Boolean = false) =
        CollectibleBadge(id, biome, id.replaceFirstChar { it.uppercase() }, "Friend", "", isCollected = collected)

    @Test
    fun `first locked wildlife badge is the next animal`() {
        val hint = nextAnimalHint(
            listOf(
                badge("milestone-1", "milestone", collected = true),
                badge("tarsier", "forest_friends", collected = true),
                badge("eagle", "sky_scouts"),
                badge("dolphin", "river_guardians"),
            ),
            totalAccreditedSeconds = 0,
        )

        assertEquals("eagle", hint!!.badge.id)
        assertEquals(1800, hint.remainingSeconds)
    }

    @Test
    fun `remaining time follows the 30-minute policy remainder`() {
        assertEquals(1500, nextAnimalHint(listOf(badge("eagle", "sky_scouts")), 300)!!.remainingSeconds)
        assertEquals(900, nextAnimalHint(listOf(badge("eagle", "sky_scouts")), 900)!!.remainingSeconds)
        assertEquals(1800, nextAnimalHint(listOf(badge("eagle", "sky_scouts")), 1800)!!.remainingSeconds)
    }

    @Test
    fun `milestones are never proposed as the next animal`() {
        val hint = nextAnimalHint(
            listOf(badge("milestone-2", "milestone"), badge("eagle", "sky_scouts")),
            totalAccreditedSeconds = 0,
        )

        assertEquals("eagle", hint!!.badge.id)
    }

    @Test
    fun `all wildlife collected returns no next animal`() {
        assertNull(nextAnimalHint(listOf(badge("tarsier", "forest_friends", collected = true)), 4000))
    }

    @Test
    fun `negative or zero watch time never yields negative progress`() {
        assertEquals(1800, nextAnimalHint(listOf(badge("eagle", "sky_scouts")), -50)!!.remainingSeconds)
        assertEquals(1800, nextAnimalHint(listOf(badge("eagle", "sky_scouts")), 0)!!.remainingSeconds)
    }
}
