package com.maxinesworld.featurelessonplayer

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayQuizAndLessonHelpersTest {

    @Test
    fun displayLessonTitle_stripsPrefixBeforeFirstColon() {
        assertEquals(
            "Lesson in a Diary",
            displayLessonTitle("English Q1 Ep5: Lesson in a Diary"),
        )
    }

    @Test
    fun displayLessonTitle_keepsTextAfterFirstColonWhenMultipleColonsExist() {
        assertEquals(
            "Part 1: Reading Together",
            displayLessonTitle("English Q1 Ep2: Part 1: Reading Together"),
        )
    }

    @Test
    fun displayLessonTitle_keepsWholeTitleWithoutColon() {
        assertEquals(
            "Noting Details",
            displayLessonTitle("Noting Details"),
        )
    }

    @Test
    fun splitPromptAndSentence_liftsQuotedSentenceAndStripsLeadIn() {
        val (prompt, sentence) = splitPromptAndSentence(
            "Choose the correct verb form. Read the sentence: \"Maxine and Milo ___ to the library yesterday.\"",
        )
        assertEquals("Choose the correct verb form.", prompt)
        assertEquals("Maxine and Milo ___ to the library yesterday.", sentence)
    }

    @Test
    fun splitPromptAndSentence_returnsNullSentenceWhenUnquoted() {
        val (prompt, sentence) = splitPromptAndSentence("Which planet is closest to the Sun?")
        assertEquals("Which planet is closest to the Sun?", prompt)
        assertNull(sentence)
    }

    @Test
    fun isArenaHubWide_usesStackedSingleColumnFor840Through1099Dp() {
        assertFalse(isArenaHubWide(840.dp, fontScale = 1.0f))
        assertFalse(isArenaHubWide(900.dp, fontScale = 1.0f))
        assertFalse(isArenaHubWide(1099.dp, fontScale = 1.0f))
    }

    @Test
    fun isArenaHubWide_usesWideLayoutAt1100DpWhenFontScaleBelow13() {
        assertTrue(isArenaHubWide(1100.dp, fontScale = 1.0f))
        assertTrue(isArenaHubWide(1100.dp, fontScale = 1.29f))
    }

    @Test
    fun isArenaHubWide_fallsBackToSingleColumnAtFontScale13AndAbove() {
        assertFalse(isArenaHubWide(1100.dp, fontScale = 1.3f))
        assertFalse(isArenaHubWide(1280.dp, fontScale = 1.3f))
    }

    /** L13 (F07): 600–1099 dp takes the two-column hub, not the scrollable strip. */
    @Test
    fun isArenaHubTwoColumn_startsAtTheSixHundredDpNarrowFloor() {
        assertFalse(isArenaHubTwoColumn(599.dp, fontScale = 1.0f))
        assertTrue(isArenaHubTwoColumn(600.dp, fontScale = 1.0f))
        assertTrue(isArenaHubTwoColumn(731.dp, fontScale = 1.0f))
        assertTrue(isArenaHubTwoColumn(840.dp, fontScale = 1.0f))
        assertTrue(isArenaHubTwoColumn(1099.dp, fontScale = 1.0f))
    }

    /** Wide keeps its own 3-column layout, so the two-column branch stops there. */
    @Test
    fun isArenaHubTwoColumn_stopsWhereWideStarts() {
        assertFalse(isArenaHubTwoColumn(1100.dp, fontScale = 1.0f))
        assertFalse(isArenaHubTwoColumn(1158.dp, fontScale = 1.0f))
        assertTrue(isArenaHubWide(1158.dp, fontScale = 1.0f))
    }

    /** A large font scale already goes two-column at 1100 dp, so it keeps the strip. */
    @Test
    fun isArenaHubTwoColumn_yieldsToTheStripAtFontScale13() {
        assertFalse(isArenaHubTwoColumn(731.dp, fontScale = 1.3f))
        assertFalse(isArenaHubTwoColumn(1158.dp, fontScale = 1.4f))
    }
}
