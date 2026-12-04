package com.maxinesworld.featurelessonplayer

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonTtsPlayerTest {
    private class FakeTtsEngine(
        var support: TtsVoiceSupport = TtsVoiceSupport(installed = true, networkRequired = false),
    ) : TtsEngine {
        val spoken = mutableListOf<String>()
        var listener: UtteranceProgressListener? = null
        var stopped = false

        override fun setLanguage(locale: Locale): Int = TextToSpeech.LANG_AVAILABLE

        override fun isLanguageAvailable(locale: Locale): Int = TextToSpeech.LANG_AVAILABLE

        override fun voiceSupport(locale: Locale): TtsVoiceSupport = support

        override fun speak(text: String, utteranceId: String): Int {
            spoken += text
            return TextToSpeech.SUCCESS
        }

        override fun stop() {
            stopped = true
        }

        override fun shutdown() = Unit

        override fun setOnUtteranceProgressListener(listener: UtteranceProgressListener?) {
            this.listener = listener
        }
    }

    private class FakeAudioFocus : AudioFocusController {
        var granted = true
        var abandonCount = 0

        override fun request(): Boolean = granted

        override fun abandon() {
            abandonCount++
        }
    }

    private fun player(
        engine: FakeTtsEngine,
        focus: FakeAudioFocus = FakeAudioFocus(),
        online: Boolean = true,
    ) = LessonTtsPlayer(
        engineFactory = TtsEngineFactory { onReady -> onReady(engine) },
        audioFocus = focus,
        isOnline = { online },
        mainPost = { it.run() },
    )

    @Test
    fun `missing Filipino voice reports unavailable and speaks nothing`() {
        val engine = FakeTtsEngine(TtsVoiceSupport(installed = false, networkRequired = false))
        var unavailable = false
        var completed = false

        player(engine).speak(
            text = "Kumusta?",
            language = "fil-PH",
            onComplete = { completed = true },
            onUnavailable = { unavailable = true },
        )

        assertTrue(unavailable)
        assertFalse(completed)
        assertTrue(engine.spoken.isEmpty())
    }

    @Test
    fun `network-only voice is unavailable offline`() {
        val engine = FakeTtsEngine(TtsVoiceSupport(installed = true, networkRequired = true))
        var unavailable = false

        player(engine, online = false).speak(
            text = "Kumusta?",
            language = "fil-PH",
            onUnavailable = { unavailable = true },
        )

        assertTrue(unavailable)
        assertTrue(engine.spoken.isEmpty())
    }

    @Test
    fun `supported offline voice speaks and completes on the main poster`() {
        val engine = FakeTtsEngine()
        val focus = FakeAudioFocus()
        var completed = false
        var unavailable = false

        player(engine, focus).speak(
            text = "Kumusta?",
            language = "fil-PH",
            onComplete = { completed = true },
            onUnavailable = { unavailable = true },
        )

        assertFalse(unavailable)
        assertEquals(listOf("Kumusta?"), engine.spoken)
        engine.listener?.onDone("lesson_narration")
        assertTrue(completed)
        assertTrue(focus.abandonCount > 0)
    }

    @Test
    fun `unsupported language asks for the read-along fallback`() {
        val engine = FakeTtsEngine()
        var unavailable = false

        player(engine).speak(
            text = "Hola",
            language = "es-ES",
            onUnavailable = { unavailable = true },
        )

        assertTrue(unavailable)
        assertTrue(engine.spoken.isEmpty())
    }
}
