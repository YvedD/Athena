package be.npmiddenkust.athena.platform

import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.ProtocolPhase
import be.npmiddenkust.athena.ProtocolUiState
import kotlinx.coroutines.flow.StateFlow

/**
 * Snapshot van de actuele toestellocatie (GPS/netwerk/fused).
 */
data class DeviceLocationSnapshot(
    val coordinate: GeoCoordinate,
    val accuracyMeters: Float? = null,
    val timestampMillis: Long = 0L,
    val provider: String = ""
)

/**
 * Status van spraakherkenning voor veldwaarnemingen.
 */
enum class VoiceCaptureState {
    IDLE,
    LISTENING,
    PARSING,
    UNAVAILABLE,
    ERROR
}

/**
 * Foutcategorie voor spraakherkenning.
 */
enum class VoiceCaptureError {
    PERMISSION_DENIED,
    UNAVAILABLE,
    NOTHING_HEARD,
    RECOGNITION_FAILED
}

/**
 * Gereedheidsstatus van spraaksynthese (TTS) voor routenavigatie.
 */
enum class TtsReadiness {
    INITIALIZING,
    READY,
    LANGUAGE_MISSING,
    UNAVAILABLE
}

/**
 * Platformonafhankelijke snapshot van een actieve of afgeronde protocol-audiosessie.
 */
data class ProtocolSnapshot(
    val phase: ProtocolPhase = ProtocolPhase.IDLE,
    val stationVisitId: String = "",
    val stationLatitude: Double = 0.0,
    val stationLongitude: Double = 0.0,
    val stationUtmCode: String = "",
    val stationQuadrant: String = "",
    val protocolStartedAtMillis: Long = 0L,
    val playbackStartedAtMillis: Long = 0L,
    val remainingMillis: Long = 0L,
    val totalPlaybackSecondsElapsed: Int = 0,
    val clipDurationSeconds: Int = 0,
    val isAudioPrepared: Boolean = false,
    val isAudioPlaying: Boolean = false,
    val isVolumeZeroWarning: Boolean = false,
    val lastTriggerPhase: String = "",
    val lastLatencySeconds: Int = -1,
    val errorMessage: String? = null
) {
    fun toUiState(): ProtocolUiState = ProtocolUiState(
        phase = phase,
        stationVisitId = stationVisitId,
        stationLatitude = stationLatitude,
        stationLongitude = stationLongitude,
        stationUtmCode = stationUtmCode,
        stationQuadrant = stationQuadrant,
        protocolStartedAtMillis = protocolStartedAtMillis,
        playbackStartedAtMillis = playbackStartedAtMillis,
        remainingMillis = remainingMillis,
        totalPlaybackSecondsElapsed = totalPlaybackSecondsElapsed,
        clipDurationSeconds = clipDurationSeconds,
        isAudioPrepared = isAudioPrepared,
        isAudioPlaying = isAudioPlaying,
        isVolumeZeroWarning = isVolumeZeroWarning,
        lastTriggerPhase = lastTriggerPhase,
        lastLatencySeconds = lastLatencySeconds,
        errorMessage = errorMessage
    )

    companion object {
        fun fromUiState(state: ProtocolUiState): ProtocolSnapshot = ProtocolSnapshot(
            phase = state.phase,
            stationVisitId = state.stationVisitId,
            stationLatitude = state.stationLatitude,
            stationLongitude = state.stationLongitude,
            stationUtmCode = state.stationUtmCode,
            stationQuadrant = state.stationQuadrant,
            protocolStartedAtMillis = state.protocolStartedAtMillis,
            playbackStartedAtMillis = state.playbackStartedAtMillis,
            remainingMillis = state.remainingMillis,
            totalPlaybackSecondsElapsed = state.totalPlaybackSecondsElapsed,
            clipDurationSeconds = state.clipDurationSeconds,
            isAudioPrepared = state.isAudioPrepared,
            isAudioPlaying = state.isAudioPlaying,
            isVolumeZeroWarning = state.isVolumeZeroWarning,
            lastTriggerPhase = state.lastTriggerPhase,
            lastLatencySeconds = state.lastLatencySeconds,
            errorMessage = state.errorMessage
        )
    }
}

/**
 * KMP-abstractie voor GPS-locatie en kompasrichting (ware noorden inclusief magnetische declinatie).
 */
interface LocationAndCompassProvider {
    val location: StateFlow<DeviceLocationSnapshot?>
    val headingDegrees: StateFlow<Float>

    fun hasLocationPermission(): Boolean
    fun getLastKnownLocation(): DeviceLocationSnapshot?
    suspend fun fetchCurrentLocation(timeoutMillis: Long = 7_000L): DeviceLocationSnapshot?
    fun startUpdates()
    fun stopUpdates()
}

/**
 * KMP-abstractie voor spraakgestuurde waarnemingsinvoer.
 */
interface VoiceCaptureController {
    val state: StateFlow<VoiceCaptureState>

    fun isAvailable(): Boolean
    fun hasRecordPermission(): Boolean
    fun startListening(
        languageTag: String = "nl-BE",
        preferOffline: Boolean = true,
        onReadyForSpeech: () -> Unit = {},
        onSpeechStarted: () -> Unit = {},
        onResults: (List<String>) -> Unit,
        onError: (VoiceCaptureError) -> Unit
    )
    fun stopListening()
    fun release()
}

/**
 * KMP-abstractie voor gesproken navigatie-instructies (Text-to-Speech).
 */
interface TtsSpeakerController {
    val readiness: StateFlow<TtsReadiness>

    fun speak(text: String, flushQueue: Boolean = true)
    fun stop()
    fun release()
}

/**
 * KMP-abstractie voor het aansturen en observeren van de achtergrond-protocolaudio.
 */
interface ProtocolAudioController {
    val snapshot: StateFlow<ProtocolSnapshot>

    fun startProtocol(
        latitude: Double,
        longitude: Double,
        utmCode: String,
        quadrant: String = "",
        stationVisitId: String = ""
    )
    fun playOrResume()
    fun pause()
    fun stopPlaybackAndPostListen()
    fun abortForTawnyOwl()
    fun finishEarly()
    fun cancelProtocol()
    fun resetToIdle()
}
