package be.npmiddenkust.athena

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ProtocolPhase {
    IDLE,
    READY,
    PLAYBACK,
    PAUSED,
    POST_LISTEN,
    COMPLETED,
    ABORTED_TAWNY_OWL,
    ERROR;

    val isActive: Boolean
        get() = this == READY || this == PLAYBACK || this == PAUSED || this == POST_LISTEN

    val isPrePostListenActive: Boolean
        get() = this == READY || this == PLAYBACK || this == PAUSED

    val isPlayback: Boolean
        get() = this == PLAYBACK

    val isTerminal: Boolean
        get() = this == COMPLETED || this == ABORTED_TAWNY_OWL || this == ERROR
}

data class ProtocolUiState(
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
)

object ProtocolSessionController {
    private const val TAG = "ProtocolSessionCtrl"

    /**
     * Standaardduur van het officiële protocolbestand (`res/raw/volledig_protocol_steenuil.mp3`,
     * inclusief alle ingebouwde pauzes en roepvarianten): 6 min 15 s (375 s).
     * Tijdens het afspelen wordt de exacte duur uit MediaPlayer gebruikt.
     */
    const val DEFAULT_PROTOCOL_AUDIO_DURATION_SECONDS = 375
    const val POST_LISTEN_SECONDS = 300
    const val ESTIMATED_STATION_DURATION_SECONDS =
        DEFAULT_PROTOCOL_AUDIO_DURATION_SECONDS + POST_LISTEN_SECONDS

    const val TRIGGER_SPONTANEOUS = "SPONTANEOUS"
    const val TRIGGER_PLAYBACK = "PLAYBACK"
    const val TRIGGER_POST_LISTEN = "POST_LISTEN"

    // Historische reactiefasen voor weergave en compatibiliteit met oudere opgeslagen waarnemingen
    const val TRIGGER_SESSION_1 = "SESSION_1"
    const val TRIGGER_INTERVAL_1 = "INTERVAL_1"
    const val TRIGGER_SESSION_2 = "SESSION_2"
    const val TRIGGER_INTERVAL_2 = "INTERVAL_2"
    const val TRIGGER_SESSION_3 = "SESSION_3"

    private val _state = MutableStateFlow(ProtocolUiState())
    val state: StateFlow<ProtocolUiState> = _state.asStateFlow()

    internal fun setState(newState: ProtocolUiState) {
        _state.value = newState
    }

    internal fun updateState(transform: (ProtocolUiState) -> ProtocolUiState) {
        _state.update(transform)
    }

    fun startProtocol(
        context: Context,
        latitude: Double,
        longitude: Double,
        utmCode: String,
        quadrant: String = "",
        stationVisitId: String = ""
    ) {
        val appContext = context.applicationContext
        val intent = Intent(appContext, ProtocolAudioService::class.java).apply {
            action = ProtocolAudioService.ACTION_START_PROTOCOL
            putExtra(ProtocolAudioService.EXTRA_LATITUDE, latitude)
            putExtra(ProtocolAudioService.EXTRA_LONGITUDE, longitude)
            putExtra(ProtocolAudioService.EXTRA_UTM_CODE, utmCode)
            putExtra(ProtocolAudioService.EXTRA_QUADRANT, quadrant)
            putExtra(ProtocolAudioService.EXTRA_STATION_VISIT_ID, stationVisitId)
        }
        try {
            ContextCompat.startForegroundService(appContext, intent)
        } catch (error: Exception) {
            Log.e(TAG, "Kon ProtocolAudioService niet starten", error)
            setState(
                ProtocolUiState(
                    phase = ProtocolPhase.ERROR,
                    stationVisitId = stationVisitId,
                    stationLatitude = latitude,
                    stationLongitude = longitude,
                    stationUtmCode = utmCode,
                    stationQuadrant = quadrant,
                    errorMessage = appContext.getString(R.string.protocol_service_foreground_failed)
                )
            )
        }
    }

    fun playOrResumePlayback(context: Context) {
        val phase = _state.value.phase
        if (phase != ProtocolPhase.READY && phase != ProtocolPhase.PAUSED) return
        val appContext = context.applicationContext
        val intent = Intent(appContext, ProtocolAudioService::class.java).apply {
            action = ProtocolAudioService.ACTION_PLAY_OR_RESUME
        }
        sendServiceAction(appContext, intent)
    }

    fun pausePlayback(context: Context) {
        if (_state.value.phase != ProtocolPhase.PLAYBACK) return
        val appContext = context.applicationContext
        val intent = Intent(appContext, ProtocolAudioService::class.java).apply {
            action = ProtocolAudioService.ACTION_PAUSE_PLAYBACK
        }
        sendServiceAction(appContext, intent)
    }

    fun stopPlaybackAndPostListen(context: Context) {
        emergencyStopAndPostListen(context)
    }

    fun emergencyStopAndPostListen(context: Context) {
        if (!_state.value.phase.isActive) return
        val appContext = context.applicationContext
        val intent = Intent(appContext, ProtocolAudioService::class.java).apply {
            action = ProtocolAudioService.ACTION_EMERGENCY_STOP
        }
        sendServiceAction(appContext, intent)
    }

    fun abortForTawnyOwl(context: Context) {
        val current = _state.value
        if (!current.phase.isActive) {
            if (current.phase != ProtocolPhase.IDLE) {
                updateState {
                    it.copy(
                        phase = ProtocolPhase.ABORTED_TAWNY_OWL,
                        isAudioPlaying = false,
                        remainingMillis = 0L
                    )
                }
            }
            return
        }
        val appContext = context.applicationContext
        val intent = Intent(appContext, ProtocolAudioService::class.java).apply {
            action = ProtocolAudioService.ACTION_ABORT_TAWNY_OWL
        }
        sendServiceAction(appContext, intent)
    }

    fun finishEarly(context: Context) {
        val current = _state.value
        if (!current.phase.isActive) {
            if (current.phase != ProtocolPhase.IDLE) {
                updateState {
                    it.copy(
                        phase = ProtocolPhase.COMPLETED,
                        isAudioPlaying = false,
                        remainingMillis = 0L
                    )
                }
            }
            return
        }
        val appContext = context.applicationContext
        val intent = Intent(appContext, ProtocolAudioService::class.java).apply {
            action = ProtocolAudioService.ACTION_FINISH_EARLY
        }
        sendServiceAction(appContext, intent)
    }

    fun cancelProtocol(context: Context) {
        val current = _state.value
        if (!current.phase.isActive) {
            resetToIdle()
            return
        }
        val appContext = context.applicationContext
        val intent = Intent(appContext, ProtocolAudioService::class.java).apply {
            action = ProtocolAudioService.ACTION_CANCEL_PROTOCOL
        }
        sendServiceAction(appContext, intent)
    }

    fun resetToIdle() {
        if (!_state.value.phase.isActive) {
            _state.value = ProtocolUiState()
        }
    }

    private fun sendServiceAction(appContext: Context, intent: Intent) {
        try {
            appContext.startService(intent)
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Service-actie ${intent.action} kon niet via startService worden afgeleverd", error)
        }
    }
}
