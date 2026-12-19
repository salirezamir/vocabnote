package com.example.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.data.settings.AppSettings
import com.example.data.settings.VoicePriority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "WordAudioPlayer"

data class VoiceOption(
    val id: String,
    val displayName: String,
    val locale: Locale
)

class WordAudioPlayer(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(defaultFallbackVoices())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _speakingKey = MutableStateFlow<String?>(null)
    val speakingKey: StateFlow<String?> = _speakingKey.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                tts?.language = Locale.US
                loadInstalledEnglishVoices()
            } else {
                Log.w(TAG, "TextToSpeech initialization failed with status=$status")
            }
        }
    }

    private fun defaultFallbackVoices(): List<VoiceOption> = listOf(
        VoiceOption("locale:en-US", "English (United States)", Locale.US),
        VoiceOption("locale:en-GB", "English (United Kingdom)", Locale.UK),
        VoiceOption("locale:en-AU", "English (Australia)", Locale("en", "AU")),
        VoiceOption("locale:en-CA", "English (Canada)", Locale.CANADA)
    )

    private fun loadInstalledEnglishVoices() {
        try {
            val engineVoices = tts?.voices
                ?.filter { it.locale.language.equals("en", ignoreCase = true) && !it.isNetworkConnectionRequired }
                ?.sortedWith(compareBy({ it.locale.displayCountry }, { it.name }))
                ?.take(14)
                .orEmpty()

            if (engineVoices.isNotEmpty()) {
                val options = buildList {
                    add(VoiceOption("locale:en-US", "Default US English", Locale.US))
                    add(VoiceOption("locale:en-GB", "Default UK English", Locale.UK))
                    engineVoices.forEach { v ->
                        val country = v.locale.displayCountry.ifBlank { v.locale.country }
                        val shortName = v.name.substringAfterLast('-').uppercase(Locale.US)
                        add(
                            VoiceOption(
                                id = v.name,
                                displayName = "English ($country) · $shortName",
                                locale = v.locale
                            )
                        )
                    }
                }.distinctBy { it.id }
                _availableVoices.value = options
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enumerate TTS voices: ${e.message}")
        }
    }

    fun speakWord(
        text: String,
        audioUrl: String,
        settings: AppSettings,
        itemKey: String,
        onError: (String) -> Unit = {}
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        stopPlayback()
        _speakingKey.value = itemKey

        val shouldTryDictionaryMp3 = settings.voicePriority == VoicePriority.DICTIONARY_FIRST &&
            audioUrl.isNotBlank() &&
            (audioUrl.startsWith("https://") || audioUrl.startsWith("http://"))

        if (shouldTryDictionaryMp3) {
            playUrlAudio(
                url = audioUrl,
                speed = settings.ttsSpeechRate,
                onComplete = { _speakingKey.value = null },
                onFallback = {
                    speakViaTtsOrCustom(cleanText, settings, itemKey, onError)
                }
            )
        } else {
            speakViaTtsOrCustom(cleanText, settings, itemKey, onError)
        }
    }

    fun speakSentence(
        sentence: String,
        settings: AppSettings,
        itemKey: String,
        onError: (String) -> Unit = {}
    ) {
        val clean = sentence.trim()
        if (clean.isEmpty()) return
        stopPlayback()
        _speakingKey.value = itemKey
        speakViaTtsOrCustom(clean, settings, itemKey, onError)
    }

    private fun speakViaTtsOrCustom(
        text: String,
        settings: AppSettings,
        itemKey: String,
        onError: (String) -> Unit
    ) {
        if (settings.customTtsUrl.isNotBlank()) {
            scope.launch {
                val played = tryCustomTtsApi(text, settings)
                if (!played) {
                    speakWithAndroidTts(text, settings, itemKey, onError)
                }
            }
        } else {
            speakWithAndroidTts(text, settings, itemKey, onError)
        }
    }

    private suspend fun tryCustomTtsApi(text: String, settings: AppSettings): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("input", text)
                    put("text", text)
                    put("speed", settings.ttsSpeechRate.toDouble())
                }
                val builder = Request.Builder()
                    .url(settings.customTtsUrl.trim())
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                if (settings.customTtsKey.isNotBlank()) {
                    builder.addHeader("Authorization", "Bearer ${settings.customTtsKey.trim()}")
                }
                httpClient.newCall(builder.build()).execute().use { response ->
                    if (!response.isSuccessful) return@withContext false
                    val bytes = response.body?.bytes() ?: return@withContext false
                    if (bytes.isEmpty()) return@withContext false
                    val tempFile = File(context.cacheDir, "custom_tts_${System.currentTimeMillis()}.mp3")
                    tempFile.writeBytes(bytes)
                    withContext(Dispatchers.Main) {
                        playLocalFile(tempFile, settings.ttsSpeechRate) {
                            _speakingKey.value = null
                            tempFile.delete()
                        }
                    }
                    true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Custom TTS failed, falling back to Android TTS: ${e.message}")
                false
            }
        }

    private fun playUrlAudio(
        url: String,
        speed: Float,
        onComplete: () -> Unit,
        onFallback: () -> Unit
    ) {
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { player ->
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            player.playbackParams = player.playbackParams.setSpeed(speed.coerceIn(0.5f, 1.5f))
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Playback speed unsupported for stream: ${e.message}")
                    }
                    player.start()
                }
                setOnCompletionListener {
                    releasePlayer()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    releasePlayer()
                    onFallback()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.w(TAG, "MediaPlayer stream setup failed: ${e.message}")
            releasePlayer()
            onFallback()
        }
    }

    private fun playLocalFile(file: File, speed: Float, onComplete: () -> Unit) {
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    releasePlayer()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    releasePlayer()
                    onComplete()
                    true
                }
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching { playbackParams = playbackParams.setSpeed(speed.coerceIn(0.5f, 1.5f)) }
                }
                start()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.w(TAG, "Local file playback failed: ${e.message}")
            onComplete()
        }
    }

    private fun speakWithAndroidTts(
        text: String,
        settings: AppSettings,
        itemKey: String,
        onError: (String) -> Unit
    ) {
        val engine = tts
        if (engine == null || !ttsReady) {
            _speakingKey.value = null
            onError("Text-to-Speech engine is initializing. Please tap again.")
            return
        }

        try {
            applySelectedVoice(engine, settings.ttsVoiceName)
            engine.setSpeechRate(settings.ttsSpeechRate.coerceIn(0.5f, 1.5f))
            val utteranceId = "${itemKey}_${UUID.randomUUID()}"
            engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    scope.launch { _speakingKey.value = null }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    scope.launch { _speakingKey.value = null }
                }
            })
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (e: Exception) {
            Log.e(TAG, "Android TTS playback error", e)
            _speakingKey.value = null
            onError("Could not play voice audio.")
        }
    }

    private fun applySelectedVoice(engine: TextToSpeech, selectedVoiceId: String) {
        if (selectedVoiceId.isBlank()) {
            engine.language = Locale.US
            return
        }
        if (selectedVoiceId.startsWith("locale:")) {
            val tag = selectedVoiceId.removePrefix("locale:")
            engine.language = Locale.forLanguageTag(tag)
            return
        }
        val match = engine.voices?.firstOrNull { it.name == selectedVoiceId }
        if (match != null) {
            engine.voice = match
        } else {
            engine.language = Locale.US
        }
    }

    fun stopPlayback() {
        releasePlayer()
        runCatching { tts?.stop() }
        _speakingKey.value = null
    }

    private fun releasePlayer() {
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
    }

    fun shutdown() {
        stopPlayback()
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
    }
}
