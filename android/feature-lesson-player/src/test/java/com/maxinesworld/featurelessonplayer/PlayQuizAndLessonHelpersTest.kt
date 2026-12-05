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
}
