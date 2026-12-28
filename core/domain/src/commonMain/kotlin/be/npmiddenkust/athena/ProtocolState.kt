package be.npmiddenkust.athena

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

object ProtocolConstants {
    /**
     * Standaardduur van het officiële protocolbestand (`volledig_protocol_steenuil.mp3`,
     * inclusief alle ingebouwde pauzes en roepvarianten): 6 min 15 s (375 s).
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
}
