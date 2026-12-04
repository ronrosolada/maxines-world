package com.maxinesworld.featurelessonplayer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

internal data class TtsVoiceSupport(
    val installed: Boolean,
    val networkRequired: Boolean,
)

internal interface TtsEngine {
    fun setLanguage(locale: Locale): Int
    fun isLanguageAvailable(locale: Locale): Int
    fun voiceSupport(locale: Locale): TtsVoiceSupport
    fun speak(text: String, utteranceId: String): Int
    fun stop()
    fun shutdown()
    fun setOnUtteranceProgressListener(listener: UtteranceProgressListener?)
}

internal fun interface TtsEngineFactory {
    fun create(onReady: (TtsEngine?) -> Unit)
}

internal class AndroidTtsEngine(private val tts: TextToSpeech) : TtsEngine {
    override fun setLanguage(locale: Locale): Int = tts.setLanguage(locale)

    override fun isLanguageAvailable(locale: Locale): Int = tts.isLanguageAvailable(locale)

    override fun voiceSupport(locale: Locale): TtsVoiceSupport {
        val voices = tts.voices ?: return TtsVoiceSupport(installed = true, networkRequired = false)
        val exact = voices.firstOrNull {
            it.locale.language == locale.language &&
                (locale.country.isEmpty() || it.locale.country == locale.country)
        }
        val voice = exact ?: voices.firstOrNull { it.locale.language == locale.language }
            ?: return TtsVoiceSupport(installed = false, networkRequired = false)
        return TtsVoiceSupport(
            installed = !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED),
            networkRequired = voice.isNetworkConnectionRequired,
        )
    }

    override fun speak(text: String, utteranceId: String): Int =
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)

    override fun stop() {
        tts.stop()
    }

    override fun shutdown() = tts.shutdown()

    override fun setOnUtteranceProgressListener(listener: UtteranceProgressListener?) {
        tts.setOnUtteranceProgressListener(listener)
    }
}

internal class AndroidTtsEngineFactory(private val context: Context) : TtsEngineFactory {
    override fun create(onReady: (TtsEngine?) -> Unit) {
        var tts: TextToSpeech? = null
        tts = TextToSpeech(context) { status ->
            onReady(if (status == TextToSpeech.SUCCESS) tts?.let(::AndroidTtsEngine) else null)
        }
    }
}

internal interface AudioFocusController {
    fun request(): Boolean
    fun abandon()
}

internal class AndroidAudioFocusController(context: Context) : AudioFocusController {
    private val audioManager = context.applicationContext
        .getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setOnAudioFocusChangeListener { change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS) abandon()
        }
        .build()

    override fun request(): Boolean =
        audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    override fun abandon() {
        audioManager.abandonAudioFocusRequest(request)
    }
}

internal fun androidIsOnline(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/**
 * Small text-to-speech wrapper with explicit failure reporting.
 *
 * A missing language, an uninstalled voice, an offline network voice, denied audio
 * focus, or an engine error all call [onUnavailable] instead of silently doing
 * nothing. The arena uses that to show a readable fallback message.
 */
class LessonTtsPlayer internal constructor(
    private val engineFactory: TtsEngineFactory,
    private val audioFocus: AudioFocusController,
    private val isOnline: () -> Boolean,
    private val mainPost: (Runnable) -> Unit,
) {
    constructor(context: Context) : this(
        engineFactory = AndroidTtsEngineFactory(context.applicationContext),
        audioFocus = AndroidAudioFocusController(context.applicationContext),
        isOnline = { androidIsOnline(context.applicationContext) },
        mainPost = { runnable ->
            android.os.Handler(android.os.Looper.getMainLooper()).post(runnable)
        },
    )

    private val lock = Any()
    private var engine: TtsEngine? = null
    private var initialized = false
    private var initFailed = false
    @Volatile
    private var isSpeaking = false
    private var onDone: (() -> Unit)? = null
    private var pendingRequest: SpeakRequest? = null

    private data class SpeakRequest(
        val text: String,
        val language: String,
        val onComplete: (() -> Unit)?,
        val onUnavailable: (() -> Unit)?,
    )

    init {
        engineFactory.create { newEngine ->
            mainPost {
                synchronized(lock) {
                    if (newEngine == null) {
                        initialized = false
                        initFailed = true
                        val request = pendingRequest
                        pendingRequest = null
                        request?.onUnavailable?.invoke()
                    } else {
                        engine = newEngine
                        initialized = true
                        initFailed = false
                        newEngine.setLanguage(Locale.US)
                        val request = pendingRequest
                        pendingRequest = null
                        request?.let { speakInternal(newEngine, it) }
                    }
                }
            }
        }
    }

    fun speak(
        text: String,
        language: String = "english",
        onComplete: (() -> Unit)? = null,
        onUnavailable: (() -> Unit)? = null,
    ) {
        val request = SpeakRequest(text, language, onComplete, onUnavailable)
        val current: TtsEngine?
        val ready: Boolean
        val failed: Boolean
        synchronized(lock) {
            current = engine
            ready = initialized
            failed = initFailed
            if (!ready && !failed) pendingRequest = request
        }
        if (ready && current != null) {
            speakInternal(current, request)
        } else if (failed) {
            mainPost { onUnavailable?.invoke() }
        }
    }

    private fun speakInternal(engine: TtsEngine, request: SpeakRequest) {
        val locale = resolveLocale(engine, request.language)
        if (locale == null) {
            failSpeech(request.onUnavailable)
            return
        }
        val voice = engine.voiceSupport(locale)
        if (!voice.installed || (voice.networkRequired && !isOnline())) {
            failSpeech(request.onUnavailable)
            return
        }
        val languageResult = engine.setLanguage(locale)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            failSpeech(request.onUnavailable)
            return
        }
        if (!audioFocus.request()) {
            failSpeech(request.onUnavailable)
            return
        }

        synchronized(lock) {
            onDone = request.onComplete
            isSpeaking = true
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                mainPost {
                    val callback = synchronized(lock) {
                        isSpeaking = false
                        onDone.also { onDone = null }
                    }
                    audioFocus.abandon()
                    callback?.invoke()
                }
            }

            @Deprecated("")
            @Suppress("DEPRECATION")
            override fun onError(utteranceId: String?) {
                failSpeech(request.onUnavailable)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                failSpeech(request.onUnavailable)
            }
        })
        if (engine.speak(request.text, "lesson_narration") == TextToSpeech.ERROR) {
            failSpeech(request.onUnavailable)
        }
    }

    private fun resolveLocale(engine: TtsEngine, language: String): Locale? = when {
        language.startsWith("fil", ignoreCase = true) ->
            Locale.Builder().setLanguage("fil").setRegion("PH").build()
        language.startsWith("en", ignoreCase = true) -> {
            val englishPhilippines = Locale.Builder().setLanguage("en").setRegion("PH").build()
            if (engine.isLanguageAvailable(englishPhilippines) >= TextToSpeech.LANG_AVAILABLE) {
                englishPhilippines
            } else {
                Locale.US
            }
        }
        else -> null
    }

    fun stop() {
        synchronized(lock) {
            pendingRequest = null
            isSpeaking = false
            onDone = null
        }
        engine?.stop()
        audioFocus.abandon()
    }

    fun isSpeaking(): Boolean = isSpeaking

    fun shutdown() {
        synchronized(lock) {
            pendingRequest = null
            initialized = false
            initFailed = true
            engine?.stop()
            engine?.shutdown()
            engine = null
            isSpeaking = false
            onDone = null
        }
        audioFocus.abandon()
    }

    private fun failSpeech(onUnavailable: (() -> Unit)?) {
        mainPost {
            synchronized(lock) {
                isSpeaking = false
                onDone = null
            }
            audioFocus.abandon()
            onUnavailable?.invoke()
        }
    }
}
