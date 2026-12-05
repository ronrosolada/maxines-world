package com.maxinesworld.featurelessonplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
