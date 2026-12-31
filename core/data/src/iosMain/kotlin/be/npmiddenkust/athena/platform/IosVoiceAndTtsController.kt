package be.npmiddenkust.athena.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetooth
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryOptionDuckOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionModeMeasurement
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.AVAudioTime
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance
import platform.AVFAudio.AVSpeechUtteranceDefaultSpeechRate
import platform.AVFAudio.setActive
import platform.Foundation.NSLocale
import platform.Foundation.NSThread
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionResult
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.Speech.SFTranscription
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * iOS-implementatie van [VoiceCaptureController] op basis van Apple `SFSpeechRecognizer`
 * (`nl-BE` met terugval op `nl-NL`) en `AVAudioEngine`.
 */
@OptIn(ExperimentalForeignApi::class)
class IosVoiceCaptureController(
    externalScope: CoroutineScope? = null,
) : VoiceCaptureController {

    private val ownsScope: Boolean = externalScope == null
    private val scope: CoroutineScope =
        externalScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(VoiceCaptureState.IDLE)
    override val state: StateFlow<VoiceCaptureState> = _state.asStateFlow()

    private val audioEngine = AVAudioEngine()
    private var speechRecognizer: SFSpeechRecognizer? = null
    private var recognitionRequest: SFSpeechAudioBufferRecognitionRequest? = null
    private var recognitionTask: SFSpeechRecognitionTask? = null
    private var tapInstalled: Boolean = false
    private var sessionActive: Boolean = false
    private var speechStartedNotified: Boolean = false
    private var latestTranscriptions: List<String> = emptyList()
    private var currentOnResults: ((List<String>) -> Unit)? = null
    private var currentOnError: ((VoiceCaptureError) -> Unit)? = null
    private var silenceTimerJob: Job? = null
    private var maxDurationJob: Job? = null

    override fun isAvailable(): Boolean {
        val rec = createRecognizer("nl-BE") ?: createRecognizer("nl-NL")
        return rec?.isAvailable() == true
    }

    override fun hasRecordPermission(): Boolean {
        val speechAuth = SFSpeechRecognizer.authorizationStatus() ==
            SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized
        val micAuth = AVAudioSession.sharedInstance().recordPermission ==
            AVAudioSessionRecordPermissionGranted
        return speechAuth && micAuth
    }

    /**
     * Vraagt zowel microfoon- als spraakherkenningspermissie aan op iOS.
     */
    fun requestPermissions(onResult: (Boolean) -> Unit = {}) {
        AVAudioSession.sharedInstance().requestRecordPermission { micGranted ->
            if (!micGranted) {
                runOnMain { onResult(false) }
                return@requestRecordPermission
            }
            SFSpeechRecognizer.requestAuthorization { status ->
                val granted = status ==
                    SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized
                runOnMain { onResult(granted) }
            }
        }
    }

    override fun startListening(
        languageTag: String,
        preferOffline: Boolean,
        onReadyForSpeech: () -> Unit,
        onSpeechStarted: () -> Unit,
        onResults: (List<String>) -> Unit,
        onError: (VoiceCaptureError) -> Unit,
    ) {
        if (!hasRecordPermission()) {
            _state.value = VoiceCaptureState.ERROR
            onError(VoiceCaptureError.PERMISSION_DENIED)
            return
        }

        val recognizer = createRecognizer(languageTag) ?: createRecognizer("nl-NL")
        if (recognizer == null || !recognizer.isAvailable()) {
            _state.value = VoiceCaptureState.UNAVAILABLE
            onError(VoiceCaptureError.UNAVAILABLE)
            return
        }

        runOnMain {
            teardownAudioPipeline(deactivateSession = false)

            speechRecognizer = recognizer
            speechStartedNotified = false
            latestTranscriptions = emptyList()
            currentOnResults = onResults
            currentOnError = onError

            val audioSession = AVAudioSession.sharedInstance()
            val catOptions = AVAudioSessionCategoryOptionDefaultToSpeaker or
                AVAudioSessionCategoryOptionAllowBluetooth or
                AVAudioSessionCategoryOptionDuckOthers
            val categoryOk = audioSession.setCategory(
                category = AVAudioSessionCategoryPlayAndRecord,
                mode = AVAudioSessionModeMeasurement,
                options = catOptions,
                error = null,
            )
            val activeOk = audioSession.setActive(active = true, error = null)
            if (!categoryOk || !activeOk) {
                _state.value = VoiceCaptureState.IDLE
                onError(VoiceCaptureError.RECOGNITION_FAILED)
                return@runOnMain
            }
            sessionActive = true

            val request = SFSpeechAudioBufferRecognitionRequest().apply {
                shouldReportPartialResults = true
                if (preferOffline && recognizer.supportsOnDeviceRecognition) {
                    requiresOnDeviceRecognition = true
                }
            }
            recognitionRequest = request

            val inputNode = audioEngine.inputNode
            val recordingFormat = inputNode.outputFormatForBus(0uL)
            inputNode.installTapOnBus(
                bus = 0uL,
                bufferSize = 1024u,
                format = recordingFormat,
            ) { buffer: AVAudioPCMBuffer?, _: AVAudioTime? ->
                if (buffer != null) {
                    request.appendAudioPCMBuffer(buffer)
                }
            }
            tapInstalled = true

            audioEngine.prepare()
            val started = audioEngine.startAndReturnError(null)
            if (!started) {
                teardownAudioPipeline(deactivateSession = true)
                _state.value = VoiceCaptureState.IDLE
                onError(VoiceCaptureError.RECOGNITION_FAILED)
                return@runOnMain
            }

            triggerHeadingLockHaptic()
            _state.value = VoiceCaptureState.LISTENING
            onReadyForSpeech()

            // Maximale luistertijd zodat spraakopname nooit oneindig open blijft staan
            maxDurationJob?.cancel()
            maxDurationJob = scope.launch {
                delay(MAX_LISTEN_DURATION_MS)
                finishAndDeliverResults()
            }

            recognitionTask = recognizer.recognitionTaskWithRequest(request) { result: SFSpeechRecognitionResult?, error ->
                if (!sessionActive) return@recognitionTaskWithRequest

                if (result != null) {
                    val candidates = buildList {
                        val best = result.bestTranscription.formattedString.trim()
                        if (best.isNotEmpty()) add(best)
                        result.transcriptions.forEach { item ->
                            val text = (item as? SFTranscription)?.formattedString?.trim().orEmpty()
                            if (text.isNotEmpty() && text !in this) add(text)
                        }
                    }
                    if (candidates.isNotEmpty()) {
                        latestTranscriptions = candidates
                        if (!speechStartedNotified) {
                            speechStartedNotified = true
                            runOnMain { onSpeechStarted() }
                        }
                        scheduleSilenceFinalization()
                    }
                    if (result.isFinal()) {
                        runOnMain { finishAndDeliverResults() }
                    }
                }

                if (error != null && sessionActive) {
                    runOnMain {
                        val delivered = latestTranscriptions
                        if (delivered.isNotEmpty()) {
                            finishAndDeliverResults()
                        } else {
                            val errCb = currentOnError
                            teardownAudioPipeline(deactivateSession = true)
                            _state.value = VoiceCaptureState.IDLE
                            errCb?.invoke(VoiceCaptureError.NOTHING_HEARD)
                        }
                    }
                }
            }
        }
    }

    override fun stopListening() {
        runOnMain {
            if (sessionActive && latestTranscriptions.isNotEmpty()) {
                finishAndDeliverResults()
            } else {
                teardownAudioPipeline(deactivateSession = true)
                _state.value = VoiceCaptureState.IDLE
            }
        }
    }

    override fun release() {
        runOnMain {
            teardownAudioPipeline(deactivateSession = true)
            _state.value = VoiceCaptureState.IDLE
        }
        if (ownsScope) {
            scope.cancel()
        }
    }

    private fun scheduleSilenceFinalization() {
        silenceTimerJob?.cancel()
        silenceTimerJob = scope.launch {
            delay(SILENCE_FINALIZE_DELAY_MS)
            finishAndDeliverResults()
        }
    }

    private fun finishAndDeliverResults() {
        if (!sessionActive) return
        val results = latestTranscriptions
        val onResultsCb = currentOnResults
        val onErrorCb = currentOnError
        _state.value = VoiceCaptureState.PARSING
        teardownAudioPipeline(deactivateSession = true)
        if (results.isNotEmpty()) {
            onResultsCb?.invoke(results)
        } else {
            onErrorCb?.invoke(VoiceCaptureError.NOTHING_HEARD)
        }
        _state.value = VoiceCaptureState.IDLE
    }

    private fun teardownAudioPipeline(deactivateSession: Boolean) {
        silenceTimerJob?.cancel()
        silenceTimerJob = null
        maxDurationJob?.cancel()
        maxDurationJob = null
        sessionActive = false
        currentOnResults = null
        currentOnError = null
        latestTranscriptions = emptyList()

        if (audioEngine.running) {
            audioEngine.stop()
        }
        if (tapInstalled) {
            audioEngine.inputNode.removeTapOnBus(0uL)
            tapInstalled = false
        }
        recognitionRequest?.endAudio()
        recognitionRequest = null
        recognitionTask?.cancel()
        recognitionTask = null

        if (deactivateSession) {
            runCatching {
                AVAudioSession.sharedInstance().setActive(
                    active = false,
                    withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation,
                    error = null,
                )
            }
        }
    }

    private fun createRecognizer(localeIdentifier: String): SFSpeechRecognizer? {
        val locale = NSLocale(localeIdentifier = localeIdentifier)
        return SFSpeechRecognizer(locale = locale)
    }

    private fun triggerHeadingLockHaptic() {
        runOnMain {
            val generator = UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium)
            generator.prepare()
            generator.impactOccurred()
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (NSThread.isMainThread) {
            block()
        } else {
            dispatch_async(dispatch_get_main_queue()) { block() }
        }
    }

    companion object {
        private const val SILENCE_FINALIZE_DELAY_MS = 1_800L
        private const val MAX_LISTEN_DURATION_MS = 10_000L
    }
}

/**
 * iOS-implementatie van [TtsSpeakerController] op basis van Apple `AVSpeechSynthesizer`
 * met voorkeur voor Belgisch Nederlands (`nl-BE`) en terugval naar `nl-NL`.
 */
@OptIn(ExperimentalForeignApi::class)
class IosTtsSpeakerController : TtsSpeakerController {

    private val synthesizer = AVSpeechSynthesizer()
    private val selectedVoice: AVSpeechSynthesisVoice? =
        AVSpeechSynthesisVoice.voiceWithLanguage("nl-BE")
            ?: AVSpeechSynthesisVoice.voiceWithLanguage("nl-NL")
            ?: AVSpeechSynthesisVoice.voiceWithLanguage("nl")

    private val _readiness = MutableStateFlow(
        if (selectedVoice != null) TtsReadiness.READY else TtsReadiness.LANGUAGE_MISSING,
    )
    override val readiness: StateFlow<TtsReadiness> = _readiness.asStateFlow()

    private var released: Boolean = false

    override fun speak(text: String, flushQueue: Boolean) {
        if (released || text.isBlank()) return
        if (_readiness.value == TtsReadiness.UNAVAILABLE) return

        val speakBlock = {
            if (!released) {
                if (flushQueue && synthesizer.speaking) {
                    synthesizer.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
                }
                val utterance = AVSpeechUtterance.speechUtteranceWithString(text).apply {
                    voice = selectedVoice
                    rate = AVSpeechUtteranceDefaultSpeechRate
                }
                synthesizer.speakUtterance(utterance)
            }
        }
        if (NSThread.isMainThread) {
            speakBlock()
        } else {
            dispatch_async(dispatch_get_main_queue()) { speakBlock() }
        }
    }

    override fun stop() {
        val stopBlock = {
            if (synthesizer.speaking) {
                synthesizer.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
            }
        }
        if (NSThread.isMainThread) {
            stopBlock()
        } else {
            dispatch_async(dispatch_get_main_queue()) { stopBlock() }
        }
    }

    override fun release() {
        released = true
        stop()
        _readiness.value = TtsReadiness.UNAVAILABLE
    }
}
