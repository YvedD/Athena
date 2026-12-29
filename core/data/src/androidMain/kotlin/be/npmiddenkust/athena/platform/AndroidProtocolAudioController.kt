package be.npmiddenkust.athena.platform

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import be.npmiddenkust.athena.ProtocolPhase
import be.npmiddenkust.athena.ProtocolUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Android-implementatie van [ProtocolAudioController] die `ProtocolAudioService` aanstuurt via
 * expliciete service-acties en de actuele status als [StateFlow]`<`[ProtocolSnapshot]`>` blootstelt.
 */
class AndroidProtocolAudioController(
    context: Context,
    protocolStateFlow: StateFlow<ProtocolUiState> = MutableStateFlow(ProtocolUiState()),
    private val serviceClassName: String = DEFAULT_PROTOCOL_SERVICE_CLASS,
    private val onStartError: ((ProtocolUiState) -> Unit)? = null,
    private val onResetToIdle: (() -> Unit)? = null,
    externalScope: CoroutineScope? = null
) : ProtocolAudioController {

    private val appContext: Context = context.applicationContext ?: context
    private val ownsScope = externalScope == null
    private val scope: CoroutineScope =
        externalScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val snapshot: StateFlow<ProtocolSnapshot> = protocolStateFlow
        .map(ProtocolSnapshot::fromUiState)
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = ProtocolSnapshot.fromUiState(protocolStateFlow.value)
        )

    override fun startProtocol(
        latitude: Double,
        longitude: Double,
        utmCode: String,
        quadrant: String,
        stationVisitId: String
    ) {
        val intent = serviceIntent(ACTION_START_PROTOCOL).apply {
            putExtra(EXTRA_LATITUDE, latitude)
            putExtra(EXTRA_LONGITUDE, longitude)
            putExtra(EXTRA_UTM_CODE, utmCode)
            putExtra(EXTRA_QUADRANT, quadrant)
            putExtra(EXTRA_STATION_VISIT_ID, stationVisitId)
        }
        try {
            ContextCompat.startForegroundService(appContext, intent)
        } catch (error: Exception) {
            onStartError?.invoke(
                ProtocolUiState(
                    phase = ProtocolPhase.ERROR,
                    stationVisitId = stationVisitId,
                    stationLatitude = latitude,
                    stationLongitude = longitude,
                    stationUtmCode = utmCode,
                    stationQuadrant = quadrant,
                    errorMessage = error.message ?: "Protocol-audioservice kon niet worden gestart."
                )
            )
        }
    }

    override fun playOrResume() {
        val phase = snapshot.value.phase
        if (phase != ProtocolPhase.READY && phase != ProtocolPhase.PAUSED) return
        sendServiceAction(ACTION_PLAY_OR_RESUME)
    }

    override fun pause() {
        if (snapshot.value.phase != ProtocolPhase.PLAYBACK) return
        sendServiceAction(ACTION_PAUSE_PLAYBACK)
    }

    override fun stopPlaybackAndPostListen() {
        if (!snapshot.value.phase.isActive) return
        sendServiceAction(ACTION_EMERGENCY_STOP)
    }

    override fun abortForTawnyOwl() {
        if (!snapshot.value.phase.isActive) return
        sendServiceAction(ACTION_ABORT_TAWNY_OWL)
    }

    override fun finishEarly() {
        if (!snapshot.value.phase.isActive) return
        sendServiceAction(ACTION_FINISH_EARLY)
    }

    override fun cancelProtocol() {
        if (!snapshot.value.phase.isActive) {
            resetToIdle()
            return
        }
        sendServiceAction(ACTION_CANCEL_PROTOCOL)
    }

    override fun resetToIdle() {
        if (!snapshot.value.phase.isActive) {
            onResetToIdle?.invoke()
        }
    }

    fun release() {
        if (ownsScope) {
            scope.cancel()
        }
    }

    private fun serviceIntent(action: String): Intent = Intent().apply {
        setClassName(appContext.packageName, serviceClassName)
        this.action = action
    }

    private fun sendServiceAction(action: String) {
        runCatching {
            appContext.startService(serviceIntent(action))
        }
    }

    companion object {
        const val DEFAULT_PROTOCOL_SERVICE_CLASS = "be.npmiddenkust.athena.ProtocolAudioService"
        const val ACTION_START_PROTOCOL = "be.npmiddenkust.athena.action.START_PROTOCOL"
        const val ACTION_PLAY_OR_RESUME = "be.npmiddenkust.athena.action.PLAY_OR_RESUME"
        const val ACTION_PAUSE_PLAYBACK = "be.npmiddenkust.athena.action.PAUSE_PLAYBACK"
        const val ACTION_EMERGENCY_STOP = "be.npmiddenkust.athena.action.EMERGENCY_STOP"
        const val ACTION_ABORT_TAWNY_OWL = "be.npmiddenkust.athena.action.ABORT_TAWNY_OWL"
        const val ACTION_FINISH_EARLY = "be.npmiddenkust.athena.action.FINISH_EARLY"
        const val ACTION_CANCEL_PROTOCOL = "be.npmiddenkust.athena.action.CANCEL_PROTOCOL"

        const val EXTRA_LATITUDE = "extra_latitude"
        const val EXTRA_LONGITUDE = "extra_longitude"
        const val EXTRA_UTM_CODE = "extra_utm_code"
        const val EXTRA_QUADRANT = "extra_quadrant"
        const val EXTRA_STATION_VISIT_ID = "extra_station_visit_id"
    }
}
