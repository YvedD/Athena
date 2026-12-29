package be.npmiddenkust.athena.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Android-implementatie van [VoiceCaptureController] rond Android [SpeechRecognizer]
 * met korte trilfeedback op kompas-lock en voorkeur voor offline Nederlands (`nl-BE`).
 */
class AndroidVoiceCaptureController(
    context: Context
) : VoiceCaptureController {

    private val appContext: Context = context.applicationContext ?: context
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(VoiceCaptureState.IDLE)
    override val state: StateFlow<VoiceCaptureState> = _state.asStateFlow()

    override fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    override fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    override fun startListening(
        languageTag: String,
        preferOffline: Boolean,
        onReadyForSpeech: () -> Unit,
        onSpeechStarted: () -> Unit,
        onResults: (List<String>) -> Unit,
        onError: (VoiceCaptureError) -> Unit
    ) {
        if (!hasRecordPermission()) {
            _state.value = VoiceCaptureState.ERROR
            onError(VoiceCaptureError.PERMISSION_DENIED)
            return
        }
        if (!isAvailable()) {
            _state.value = VoiceCaptureState.UNAVAILABLE
            onError(VoiceCaptureError.UNAVAILABLE)
            return
        }

        recognizer?.destroy()
        val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                vibrateHeadingLock()
                _state.value = VoiceCaptureState.LISTENING
                onReadyForSpeech()
            }

            override fun onBeginningOfSpeech() {
                onSpeechStarted()
            }

            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _state.value = VoiceCaptureState.PARSING
            }

            override fun onError(error: Int) {
                _state.value = VoiceCaptureState.IDLE
                val mapped = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceCaptureError.NOTHING_HEARD
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceCaptureError.PERMISSION_DENIED
                    else -> VoiceCaptureError.RECOGNITION_FAILED
                }
                onError(mapped)
            }

            override fun onResults(results: Bundle?) {
                _state.value = VoiceCaptureState.PARSING
                val matches = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                onResults(matches)
                _state.value = VoiceCaptureState.IDLE
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        sr.startListening(intent)
    }

    override fun stopListening() {
        runCatching { recognizer?.stopListening() }
        _state.value = VoiceCaptureState.IDLE
    }

    override fun release() {
        runCatching { recognizer?.destroy() }
        recognizer = null
        _state.value = VoiceCaptureState.IDLE
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun vibrateHeadingLock() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Vibrator::class.java)
            } ?: return
            if (!vibrator.hasVibrator()) return
            vibrator.vibrate(
                VibrationEffect.createOneShot(40L, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    }
}

/**
 * Android-implementatie van [TtsSpeakerController] rond Android [TextToSpeech]
 * met voorkeur voor Belgisch Nederlands (`nl-BE`) en terugval naar `nl`.
 */
class AndroidTtsSpeakerController(
    context: Context
) : TtsSpeakerController {

    private val appContext: Context = context.applicationContext ?: context
    private val _readiness = MutableStateFlow(TtsReadiness.INITIALIZING)
    override val readiness: StateFlow<TtsReadiness> = _readiness.asStateFlow()

    @Volatile
    private var released = false

    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            if (released) return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                _readiness.value = TtsReadiness.UNAVAILABLE
                return@TextToSpeech
            }
            val engine = tts ?: return@TextToSpeech
            val nlBe = engine.setLanguage(Locale.forLanguageTag("nl-BE"))
            val ready = if (
                nlBe == TextToSpeech.LANG_MISSING_DATA ||
                nlBe == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                val nl = engine.setLanguage(Locale.forLanguageTag("nl"))
                nl != TextToSpeech.LANG_MISSING_DATA &&
                    nl != TextToSpeech.LANG_NOT_SUPPORTED
            } else {
                true
            }
            _readiness.value = if (ready) TtsReadiness.READY else TtsReadiness.LANGUAGE_MISSING
        }
    }

    override fun speak(text: String, flushQueue: Boolean) {
        if (released || _readiness.value != TtsReadiness.READY || text.isBlank()) return
        val mode = if (flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts?.speak(text, mode, null, "athena-tts")
    }

    override fun stop() {
        tts?.stop()
    }

    override fun release() {
        released = true
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        _readiness.value = TtsReadiness.UNAVAILABLE
    }
}
