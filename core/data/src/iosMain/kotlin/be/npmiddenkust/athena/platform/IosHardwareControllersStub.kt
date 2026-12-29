package be.npmiddenkust.athena.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Compileerbare iOS-placeholders voor de hardware-abstracties in `HardwareControllers.kt`.
 * Worden in Fase 5 vervangen door CoreLocation, Speech, AVSpeechSynthesizer en AVAudioEngine.
 */
class IosLocationAndCompassProviderStub : LocationAndCompassProvider {
    private val _location = MutableStateFlow<DeviceLocationSnapshot?>(null)
    override val location: StateFlow<DeviceLocationSnapshot?> = _location.asStateFlow()

    private val _headingDegrees = MutableStateFlow(0f)
    override val headingDegrees: StateFlow<Float> = _headingDegrees.asStateFlow()

    override fun hasLocationPermission(): Boolean = false
    override fun getLastKnownLocation(): DeviceLocationSnapshot? = _location.value
    override suspend fun fetchCurrentLocation(timeoutMillis: Long): DeviceLocationSnapshot? = _location.value
    override fun startUpdates() = Unit
    override fun stopUpdates() = Unit
}

class IosVoiceCaptureControllerStub : VoiceCaptureController {
    private val _state = MutableStateFlow(VoiceCaptureState.UNAVAILABLE)
    override val state: StateFlow<VoiceCaptureState> = _state.asStateFlow()

    override fun isAvailable(): Boolean = false
    override fun hasRecordPermission(): Boolean = false
    override fun startListening(
        languageTag: String,
        preferOffline: Boolean,
        onReadyForSpeech: () -> Unit,
        onSpeechStarted: () -> Unit,
        onResults: (List<String>) -> Unit,
        onError: (VoiceCaptureError) -> Unit
    ) {
        onError(VoiceCaptureError.UNAVAILABLE)
    }

    override fun stopListening() = Unit
    override fun release() = Unit
}

class IosTtsSpeakerControllerStub : TtsSpeakerController {
    private val _readiness = MutableStateFlow(TtsReadiness.UNAVAILABLE)
    override val readiness: StateFlow<TtsReadiness> = _readiness.asStateFlow()

    override fun speak(text: String, flushQueue: Boolean) = Unit
    override fun stop() = Unit
    override fun release() = Unit
}

class IosProtocolAudioControllerStub : ProtocolAudioController {
    private val _snapshot = MutableStateFlow(ProtocolSnapshot())
    override val snapshot: StateFlow<ProtocolSnapshot> = _snapshot.asStateFlow()

    override fun startProtocol(
        latitude: Double,
        longitude: Double,
        utmCode: String,
        quadrant: String,
        stationVisitId: String
    ) = Unit

    override fun playOrResume() = Unit
    override fun pause() = Unit
    override fun stopPlaybackAndPostListen() = Unit
    override fun abortForTawnyOwl() = Unit
    override fun finishEarly() = Unit
    override fun cancelProtocol() = Unit
    override fun resetToIdle() = Unit
}
