package com.maxinesworld.featurelessonplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArenaExperiencePolicyTest {
    @Test fun `Filipino language uses localized arena copy and TTS`() {
        listOf("fil", "fil-PH", "Filipino", "tagalog").forEach { language ->
            val copy = arenaCopy(language)
            assertTrue(copy.isFilipino)
            assertEquals("Tama! Napakagaling!", copy.correctHeader)
            assertEquals("Pahiwatig ni Milo:", copy.clueHeader)
            assertEquals("Tama! ", copy.correctTtsPrefix)
            assertEquals("Pahiwatig ni Milo: ", copy.clueTtsPrefix)
            assertEquals("Tingnan ang Sagot", copy.checkAnswer)
            assertEquals("Susunod na tanong", copy.nextQuestion)
            assertEquals("Tapusin ang pagsusulit", copy.finishQuiz)
            assertEquals("Muling subukan", copy.retry)
            assertEquals("fil-PH", copy.ttsLanguage)
            assertEquals("Sagot", copy.optionSpeechPrefix)
            assertEquals("Pakinggan", copy.listen)
            assertEquals("Basahin ang Paliwanag", copy.readExplanation)
            assertEquals("Pahiwatig", copy.hint)
            assertEquals("Itago ang Pahiwatig", copy.hideHint)
        }
    }

    @Test fun `English language retains English arena copy`() {
        listOf("en", "en-US", "english", null, "").forEach { language ->
            val copy = arenaCopy(language)
            assertFalse(copy.isFilipino)
            assertEquals("Correct! Awesome job!", copy.correctHeader)
            assertEquals("Milo's learning clue:", copy.clueHeader)
            assertEquals("Check Answer", copy.checkAnswer)
            assertEquals("en-US", copy.ttsLanguage)
            assertEquals("Listen", copy.listen)
            assertEquals("Read Explanation", copy.readExplanation)
            assertEquals("Hint", copy.hint)
            assertEquals("Hide Hint", copy.hideHint)
        }
    }

    @Test fun `pack ids do not decide the language`() {
        listOf("filipino-g3", "makabansa-q1", "gmrc-kindness", "pack-fil-PH").forEach { id ->
            assertFalse("$id must be resolved through its language field", arenaCopy(id).isFilipino)
        }
    }

    @Test fun `failed quiz gets growth feedback and review action without rewards`() {
        val state = arenaCompletionState(isPassed = false, isFilipino = false)
        assertEquals("Great effort! Every try makes you stronger!", state.message)
        assertTrue(state.showRetry)
        assertTrue(state.showReviewClues)
        assertFalse(state.showMasteryRewards)
        assertEquals(ArenaSoundEffect.ENCOURAGEMENT, state.soundEffect)
    }

    @Test fun `Filipino failed quiz gets localized growth feedback`() {
        assertEquals(
            "Magaling na pagsisikap! Sa bawat subok, lalo kang gumagaling!",
            arenaCompletionState(false, true).message,
        )
    }

    @Test fun `passed quiz gets mastery rewards and celebration sound`() {
        val state = arenaCompletionState(isPassed = true, isFilipino = false)
        assertTrue(state.showMasteryRewards)
        assertFalse(state.showReviewClues)
        assertEquals(ArenaSoundEffect.CELEBRATION, state.soundEffect)
    }

    @Test fun `answer transition maps to one sound effect`() {
        assertEquals(ArenaSoundEffect.CORRECT, arenaAnswerSound(isSubmitted = true, isCorrect = true))
        assertEquals(ArenaSoundEffect.ENCOURAGEMENT, arenaAnswerSound(isSubmitted = true, isCorrect = false))
        assertEquals(null, arenaAnswerSound(isSubmitted = false, isCorrect = false))
    }

    @Test fun `Sanctuary copy localizes descriptions`() {
        assertEquals("Mga token ng santuwaryo", sanctuaryTokensDescription("filipino"))
        assertEquals(
            "Nagkaroon ng bagong gamit ang santuwaryo ni Milo: Puno",
            sanctuaryGainedDescription("fil-PH", "Puno"),
        )
        assertEquals("Sanctuary tokens", sanctuaryTokensDescription("english"))
        assertEquals("Milo's sanctuary gained: Tree", sanctuaryGainedDescription("english", "Tree"))
    }
}
