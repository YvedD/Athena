package be.npmiddenkust.athena

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ProtocolAudioService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var isMediaPrepared = false
    private var preparedDurationMillis = 0L
    private var pendingStartWhenPrepared = false
    private var pausedByUser = false
    private var pausedByTransientFocusLoss = false

    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false

    private var isForegroundActive = false
    private var activeSessionToken = 0L

    private var prepareJob: Job? = null
    private var phaseTimerJob: Job? = null

    @Volatile
    private var completedPlaybackMillis = 0L

    @Volatile
    private var currentPlaybackSegmentStartElapsed = 0L

    @Volatile
    private var playbackStartedElapsedRealtime = 0L

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                pausedByTransientFocusLoss = false
                if (ProtocolSessionController.state.value.phase == ProtocolPhase.PLAYBACK) {
                    pausedByUser = true
                    pauseMediaPlayerInternal(transitionToPausedPhase = true)
                    updateNotification(ProtocolSessionController.state.value)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val wasPlaying = isMediaPlayerPlaying()
                if (wasPlaying && !pausedByUser) {
                    pauseMediaPlayerInternal(transitionToPausedPhase = false)
                    pausedByTransientFocusLoss = true
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                setPlayerVolumeSafely(DUCK_VOLUME)
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                setPlayerVolumeSafely(FULL_VOLUME)
                val currentPhase = ProtocolSessionController.state.value.phase
                if (pausedByTransientFocusLoss && !pausedByUser && currentPhase.isPlayback && isMediaPrepared) {
                    pausedByTransientFocusLoss = false
                    resumeMediaPlayerInternal()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_PROTOCOL -> {
                val latitude = intent.getDoubleExtra(EXTRA_LATITUDE, 0.0)
                val longitude = intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0)
                val utmCode = intent.getStringExtra(EXTRA_UTM_CODE).orEmpty()
                val quadrant = intent.getStringExtra(EXTRA_QUADRANT).orEmpty()
                val stationVisitId = intent.getStringExtra(EXTRA_STATION_VISIT_ID).orEmpty()
                handleStartProtocol(latitude, longitude, utmCode, quadrant, stationVisitId)
            }
            ACTION_PLAY_OR_RESUME -> {
                handlePlayOrResume()
            }
            ACTION_PAUSE_PLAYBACK -> {
                handlePausePlayback()
            }
            ACTION_EMERGENCY_STOP -> {
                handleEmergencyStop()
            }
            ACTION_ABORT_TAWNY_OWL -> {
                handleAbortTawnyOwl()
            }
            ACTION_FINISH_EARLY -> {
                handleFinishEarly()
            }
            ACTION_CANCEL_PROTOCOL -> {
                handleCancelProtocol()
            }
            else -> {
                ensureStopIfNotForeground()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        activeSessionToken++
        cancelActiveJobs()
        stopAndReleaseMediaPlayer()
        abandonAudioFocus()
        serviceScope.cancel()
        if (ProtocolSessionController.state.value.phase.isActive) {
            ProtocolSessionController.updateState { current ->
                current.copy(
                    isAudioPlaying = false,
                    totalPlaybackSecondsElapsed = computeTotalPlaybackSeconds()
                )
            }
        }
        isForegroundActive = false
        super.onDestroy()
    }

    private fun handleStartProtocol(
        latitude: Double,
        longitude: Double,
        utmCode: String,
        quadrant: String,
        stationVisitId: String
    ) {
        val token = ++activeSessionToken
        cancelActiveJobs()
        stopAndReleaseMediaPlayer()
        abandonAudioFocus()

        completedPlaybackMillis = 0L
        currentPlaybackSegmentStartElapsed = 0L
        playbackStartedElapsedRealtime = 0L
        preparedDurationMillis = 0L
        pendingStartWhenPrepared = false
        pausedByUser = false
        pausedByTransientFocusLoss = false

        val nowWall = System.currentTimeMillis()
        val volumeWarning = isMediaVolumeLowOrZero()
        val initialState = ProtocolUiState(
            phase = ProtocolPhase.READY,
            stationVisitId = stationVisitId,
            stationLatitude = latitude,
            stationLongitude = longitude,
            stationUtmCode = utmCode,
            stationQuadrant = quadrant,
            protocolStartedAtMillis = nowWall,
            playbackStartedAtMillis = 0L,
            remainingMillis = ProtocolSessionController.DEFAULT_PROTOCOL_AUDIO_DURATION_SECONDS * 1_000L,
            totalPlaybackSecondsElapsed = 0,
            clipDurationSeconds = ProtocolSessionController.DEFAULT_PROTOCOL_AUDIO_DURATION_SECONDS,
            isAudioPrepared = false,
            isAudioPlaying = false,
            isVolumeZeroWarning = volumeWarning,
            lastTriggerPhase = "",
            lastLatencySeconds = -1,
            errorMessage = null
        )
        ProtocolSessionController.setState(initialState)

        if (!promoteToForeground(initialState)) {
            failProtocol(getString(R.string.protocol_service_foreground_failed))
            return
        }

        prepareProtocolAudioAsync(token)
        startPrePostListenTicker(token)
    }

    private fun prepareProtocolAudioAsync(token: Long) {
        prepareJob?.cancel()
        isMediaPrepared = false
        preparedDurationMillis = 0L

        val player = MediaPlayer()
        mediaPlayer = player

        prepareJob = serviceScope.launch {
            val dataSourceReady = withContext(Dispatchers.IO) {
                try {
                    resources.openRawResourceFd(R.raw.volledig_protocol_steenuil).use { afd ->
                        player.setAudioAttributes(audioAttributes)
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        player.isLooping = false
                    }
                    true
                } catch (error: Exception) {
                    Log.e(TAG, "Kon R.raw.volledig_protocol_steenuil niet openen", error)
                    false
                }
            }

            if (token != activeSessionToken ||
                mediaPlayer !== player ||
                !ProtocolSessionController.state.value.phase.isPrePostListenActive
            ) {
                releasePlayerSafely(player)
                return@launch
            }

            if (!dataSourceReady) {
                failProtocol(getString(R.string.protocol_service_audio_open_failed))
                return@launch
            }

            player.setOnPreparedListener { preparedPlayer ->
                if (token != activeSessionToken ||
                    mediaPlayer !== preparedPlayer ||
                    !ProtocolSessionController.state.value.phase.isPrePostListenActive
                ) {
                    releasePlayerSafely(preparedPlayer)
                    return@setOnPreparedListener
                }
                val durationMs = try {
                    preparedPlayer.duration
                } catch (_: IllegalStateException) {
                    0
                }
                if (durationMs <= 0) {
                    failProtocol(getString(R.string.protocol_audio_duration_failed))
                    return@setOnPreparedListener
                }
                isMediaPrepared = true
                val durationMillis = durationMs.toLong()
                preparedDurationMillis = durationMillis
                val clipSeconds = ((durationMs + 500) / 1_000).coerceAtLeast(1)
                ProtocolSessionController.updateState { current ->
                    current.copy(
                        clipDurationSeconds = clipSeconds,
                        isAudioPrepared = true,
                        remainingMillis = if (current.phase == ProtocolPhase.READY) {
                            durationMillis
                        } else {
                            current.remainingMillis
                        }
                    )
                }
                updateNotification(ProtocolSessionController.state.value)
                if (pendingStartWhenPrepared &&
                    ProtocolSessionController.state.value.phase == ProtocolPhase.READY
                ) {
                    pendingStartWhenPrepared = false
                    beginPreparedPlayback(token, durationMillis)
                }
            }

            player.setOnCompletionListener { completedPlayer ->
                if (token != activeSessionToken || mediaPlayer !== completedPlayer) {
                    return@setOnCompletionListener
                }
                if (ProtocolSessionController.state.value.phase == ProtocolPhase.PLAYBACK) {
                    onProtocolAudioCompleted(token)
                }
            }

            player.setOnErrorListener { failedPlayer, what, extra ->
                Log.e(TAG, "MediaPlayer fout ($what/$extra)")
                if (token != activeSessionToken || mediaPlayer !== failedPlayer) {
                    releasePlayerSafely(failedPlayer)
                    return@setOnErrorListener true
                }
                failProtocol(getString(R.string.protocol_audio_playback_error))
                true
            }

            try {
                player.prepareAsync()
            } catch (error: Exception) {
                Log.e(TAG, "prepareAsync() mislukt", error)
                failProtocol(getString(R.string.protocol_service_audio_prepare_failed))
            }
        }
    }

    private fun handlePlayOrResume() {
        val currentState = ProtocolSessionController.state.value
        when (currentState.phase) {
            ProtocolPhase.READY -> {
                if (isMediaPrepared && preparedDurationMillis > 0L) {
                    pendingStartWhenPrepared = false
                    beginPreparedPlayback(activeSessionToken, preparedDurationMillis)
                } else {
                    pendingStartWhenPrepared = true
                }
            }
            ProtocolPhase.PAUSED -> {
                resumeFromUserPause()
            }
            else -> {
                // In PLAYBACK, POST_LISTEN of terminale fase kan het fragment niet opnieuw gestart worden.
            }
        }
    }

    private fun handlePausePlayback() {
        val currentState = ProtocolSessionController.state.value
        if (currentState.phase != ProtocolPhase.PLAYBACK) return

        pausedByUser = true
        pausedByTransientFocusLoss = false
        pauseMediaPlayerInternal(transitionToPausedPhase = true)
        abandonAudioFocus()
        vibratePhaseTransition()
        updateNotification(ProtocolSessionController.state.value)
    }

    private fun beginPreparedPlayback(token: Long, durationMillis: Long) {
        if (token != activeSessionToken) return
        val player = mediaPlayer ?: return
        if (!isMediaPrepared) return
        if (!requestAudioFocus()) {
            failProtocol(getString(R.string.protocol_service_audio_focus_denied))
            return
        }
        try {
            player.seekTo(0)
            player.setVolume(FULL_VOLUME, FULL_VOLUME)
            player.start()
            pausedByUser = false
            pausedByTransientFocusLoss = false
            val nowElapsed = SystemClock.elapsedRealtime()
            playbackStartedElapsedRealtime = nowElapsed
            currentPlaybackSegmentStartElapsed = nowElapsed
            ProtocolSessionController.updateState { current ->
                current.copy(
                    phase = ProtocolPhase.PLAYBACK,
                    playbackStartedAtMillis = System.currentTimeMillis(),
                    remainingMillis = durationMillis,
                    isAudioPrepared = true,
                    isAudioPlaying = true,
                    isVolumeZeroWarning = isMediaVolumeLowOrZero()
                )
            }
            vibratePhaseTransition()
            updateNotification(ProtocolSessionController.state.value)
            startPrePostListenTicker(token)
        } catch (error: IllegalStateException) {
            Log.e(TAG, "MediaPlayer.start() mislukt", error)
            failProtocol(getString(R.string.protocol_audio_playback_error))
        }
    }

    private fun resumeFromUserPause() {
        if (ProtocolSessionController.state.value.phase != ProtocolPhase.PAUSED) return
        val player = mediaPlayer ?: return
        if (!isMediaPrepared) return
        if (!requestAudioFocus()) {
            failProtocol(getString(R.string.protocol_service_audio_focus_denied))
            return
        }
        try {
            player.setVolume(FULL_VOLUME, FULL_VOLUME)
            player.start()
            pausedByUser = false
            pausedByTransientFocusLoss = false
            currentPlaybackSegmentStartElapsed = SystemClock.elapsedRealtime()
            ProtocolSessionController.updateState { current ->
                current.copy(
                    phase = ProtocolPhase.PLAYBACK,
                    isAudioPlaying = true,
                    isVolumeZeroWarning = isMediaVolumeLowOrZero()
                )
            }
            vibratePhaseTransition()
            updateNotification(ProtocolSessionController.state.value)
        } catch (error: IllegalStateException) {
            Log.e(TAG, "MediaPlayer hervatten na pauze mislukt", error)
            failProtocol(getString(R.string.protocol_audio_playback_error))
        }
    }

    private fun startPrePostListenTicker(token: Long) {
        phaseTimerJob?.cancel()
        phaseTimerJob = serviceScope.launch {
            var lastSecondTick = -1L
            var lastVolumeCheckElapsed = 0L

            while (isActive && token == activeSessionToken) {
                val currentState = ProtocolSessionController.state.value
                if (!currentState.phase.isPrePostListenActive) return@launch

                val nowElapsed = SystemClock.elapsedRealtime()
                val shouldCheckVolume = (nowElapsed - lastVolumeCheckElapsed) >= VOLUME_CHECK_INTERVAL_MS

                if (currentState.phase == ProtocolPhase.PLAYBACK &&
                    isMediaPrepared &&
                    preparedDurationMillis > 0L
                ) {
                    val durationMillis = preparedDurationMillis
                    val currentPositionMs = getMediaPlayerCurrentPositionSafely()
                    val remaining = (durationMillis - currentPositionMs).coerceAtLeast(0L)
                    val displaySeconds = remaining / 1_000L
                    val secondChanged = displaySeconds != lastSecondTick
                    val volumeWarning = if (secondChanged || shouldCheckVolume) {
                        if (secondChanged) lastSecondTick = displaySeconds
                        lastVolumeCheckElapsed = nowElapsed
                        isMediaVolumeLowOrZero()
                    } else {
                        null
                    }
                    val playbackSeconds = computeTotalPlaybackSeconds()

                    var updatedSnapshot: ProtocolUiState? = null
                    ProtocolSessionController.updateState { current ->
                        if (current.phase != ProtocolPhase.PLAYBACK) {
                            current
                        } else {
                            current.copy(
                                remainingMillis = remaining,
                                totalPlaybackSecondsElapsed = playbackSeconds,
                                isVolumeZeroWarning = volumeWarning ?: current.isVolumeZeroWarning
                            ).also { updatedSnapshot = it }
                        }
                    }

                    if (updatedSnapshot == null) return@launch

                    if (secondChanged && remaining > 0L) {
                        val snapshot = updatedSnapshot
                        if (token == activeSessionToken && isForegroundActive && snapshot != null) {
                            updateNotification(snapshot)
                        }
                    }

                    if (currentPositionMs >= durationMillis &&
                        !isMediaPlayerPlaying() &&
                        !pausedByTransientFocusLoss &&
                        !pausedByUser
                    ) {
                        onProtocolAudioCompleted(token)
                        return@launch
                    }
                } else if (shouldCheckVolume) {
                    lastVolumeCheckElapsed = nowElapsed
                    val volumeWarning = isMediaVolumeLowOrZero()
                    if (volumeWarning != currentState.isVolumeZeroWarning) {
                        ProtocolSessionController.updateState { current ->
                            if (!current.phase.isPrePostListenActive) {
                                current
                            } else {
                                current.copy(isVolumeZeroWarning = volumeWarning)
                            }
                        }
                        updateNotification(ProtocolSessionController.state.value)
                    }
                }

                delay(TIMER_TICK_MS)
            }
        }
    }

    private fun onProtocolAudioCompleted(token: Long) {
        if (token != activeSessionToken) return
        if (ProtocolSessionController.state.value.phase != ProtocolPhase.PLAYBACK) return

        phaseTimerJob?.cancel()
        phaseTimerJob = null
        pendingStartWhenPrepared = false
        pausedByUser = false
        stopAndReleaseMediaPlayer()
        abandonAudioFocus()
        vibratePhaseTransition()
        startPostListenPhase(token)
    }

    private fun startPostListenPhase(token: Long) {
        if (token != activeSessionToken) return
        ProtocolSessionController.updateState { current ->
            current.copy(
                phase = ProtocolPhase.POST_LISTEN,
                remainingMillis = ProtocolSessionController.POST_LISTEN_SECONDS * 1_000L,
                totalPlaybackSecondsElapsed = computeTotalPlaybackSeconds(),
                isAudioPlaying = false
            )
        }
        val state = ProtocolSessionController.state.value
        if (isForegroundActive) {
            updateNotification(state)
        } else {
            promoteToForeground(state)
        }
        startPostListenCountdown(token)
    }

    private fun startPostListenCountdown(token: Long) {
        phaseTimerJob?.cancel()
        val durationMillis = ProtocolSessionController.POST_LISTEN_SECONDS * 1_000L
        phaseTimerJob = serviceScope.launch(Dispatchers.Default) {
            val phaseEndElapsed = SystemClock.elapsedRealtime() + durationMillis
            var lastSecondTick = -1L

            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val remaining = (phaseEndElapsed - now).coerceAtLeast(0L)
                val displaySeconds = remaining / 1_000L
                val secondChanged = displaySeconds != lastSecondTick
                if (secondChanged) {
                    lastSecondTick = displaySeconds
                }
                val playbackSeconds = computeTotalPlaybackSeconds()

                var updatedSnapshot: ProtocolUiState? = null
                ProtocolSessionController.updateState { current ->
                    if (current.phase != ProtocolPhase.POST_LISTEN) {
                        current
                    } else {
                        current.copy(
                            remainingMillis = remaining,
                            totalPlaybackSecondsElapsed = playbackSeconds
                        ).also { updatedSnapshot = it }
                    }
                }

                if (updatedSnapshot == null) return@launch

                if (secondChanged && remaining > 0L) {
                    val snapshot = updatedSnapshot
                    withContext(Dispatchers.Main.immediate) {
                        if (token == activeSessionToken && isForegroundActive && snapshot != null) {
                            updateNotification(snapshot)
                        }
                    }
                }

                if (remaining <= 0L) {
                    withContext(Dispatchers.Main.immediate) {
                        if (token == activeSessionToken &&
                            ProtocolSessionController.state.value.phase == ProtocolPhase.POST_LISTEN
                        ) {
                            vibrateDoublePulse()
                            completeProtocolNaturally(token)
                        }
                    }
                    return@launch
                }

                delay(minOf(TIMER_TICK_MS, remaining))
            }
        }
    }

    private fun handleEmergencyStop() {
        val currentState = ProtocolSessionController.state.value
        if (!currentState.phase.isActive) {
            ensureStopIfNotForeground()
            return
        }

        val currentPhase = currentState.phase
        val triggerPhase = resolveTriggerPhase(currentPhase)
        val latencySeconds = computeLatencySeconds(triggerPhase)

        // Onmiddellijke 0 ms stop zonder fade-out; fragment kan hierna niet meer afgespeeld worden
        pendingStartWhenPrepared = false
        pausedByUser = false
        prepareJob?.cancel()
        prepareJob = null
        stopAndReleaseMediaPlayer()
        abandonAudioFocus()

        val playbackSeconds = computeTotalPlaybackSeconds()
        vibrateDoublePulse()

        if (currentPhase == ProtocolPhase.POST_LISTEN) {
            ProtocolSessionController.updateState { current ->
                current.copy(
                    isAudioPrepared = false,
                    isAudioPlaying = false,
                    totalPlaybackSecondsElapsed = playbackSeconds,
                    lastTriggerPhase = triggerPhase,
                    lastLatencySeconds = latencySeconds
                )
            }
            updateNotification(ProtocolSessionController.state.value)
        } else {
            phaseTimerJob?.cancel()
            phaseTimerJob = null
            ProtocolSessionController.updateState { current ->
                current.copy(
                    isAudioPrepared = false,
                    isAudioPlaying = false,
                    totalPlaybackSecondsElapsed = playbackSeconds,
                    lastTriggerPhase = triggerPhase,
                    lastLatencySeconds = latencySeconds
                )
            }
            startPostListenPhase(activeSessionToken)
        }
    }

    private fun handleAbortTawnyOwl() {
        val currentState = ProtocolSessionController.state.value
        activeSessionToken++
        cancelActiveJobs()
        stopAndReleaseMediaPlayer()
        abandonAudioFocus()

        val playbackSeconds = computeTotalPlaybackSeconds()
        vibrateDoublePulse()

        if (currentState.phase != ProtocolPhase.IDLE) {
            ProtocolSessionController.updateState { current ->
                current.copy(
                    phase = ProtocolPhase.ABORTED_TAWNY_OWL,
                    remainingMillis = 0L,
                    totalPlaybackSecondsElapsed = playbackSeconds,
                    isAudioPlaying = false,
                    errorMessage = null
                )
            }
        }
        stopServiceGracefully()
    }

    private fun handleFinishEarly() {
        val currentState = ProtocolSessionController.state.value
        activeSessionToken++
        cancelActiveJobs()
        stopAndReleaseMediaPlayer()
        abandonAudioFocus()

        val playbackSeconds = computeTotalPlaybackSeconds()
        if (currentState.phase != ProtocolPhase.IDLE) {
            ProtocolSessionController.updateState { current ->
                current.copy(
                    phase = ProtocolPhase.COMPLETED,
                    remainingMillis = 0L,
                    totalPlaybackSecondsElapsed = playbackSeconds,
                    isAudioPlaying = false,
                    errorMessage = null
                )
            }
        }
        stopServiceGracefully()
    }

    private fun handleCancelProtocol() {
        activeSessionToken++
        cancelActiveJobs()
        stopAndReleaseMediaPlayer()
        abandonAudioFocus()
        completedPlaybackMillis = 0L
        currentPlaybackSegmentStartElapsed = 0L
        playbackStartedElapsedRealtime = 0L
        ProtocolSessionController.setState(ProtocolUiState())
        stopServiceGracefully()
    }

    private fun completeProtocolNaturally(token: Long) {
        if (token != activeSessionToken) return
        activeSessionToken++
        cancelActiveJobs()
        stopAndReleaseMediaPlayer()
        abandonAudioFocus()

        val playbackSeconds = computeTotalPlaybackSeconds()
        ProtocolSessionController.updateState { current ->
            current.copy(
                phase = ProtocolPhase.COMPLETED,
                remainingMillis = 0L,
                totalPlaybackSecondsElapsed = playbackSeconds,
                isAudioPlaying = false,
                errorMessage = null
            )
        }
        stopServiceGracefully()
    }

    private fun failProtocol(message: String) {
        activeSessionToken++
        cancelActiveJobs()
        stopAndReleaseMediaPlayer()
        abandonAudioFocus()

        val playbackSeconds = computeTotalPlaybackSeconds()
        ProtocolSessionController.updateState { current ->
            current.copy(
                phase = ProtocolPhase.ERROR,
                remainingMillis = 0L,
                totalPlaybackSecondsElapsed = playbackSeconds,
                isAudioPlaying = false,
                errorMessage = message
            )
        }
        stopServiceGracefully()
    }

    private fun ensureStopIfNotForeground() {
        if (!isForegroundActive) {
            stopSelf()
        }
    }

    private fun stopServiceGracefully() {
        if (isForegroundActive) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
        }
        notificationManager.cancel(NOTIFICATION_ID)
        stopSelf()
    }

    private fun cancelActiveJobs() {
        prepareJob?.cancel()
        prepareJob = null
        phaseTimerJob?.cancel()
        phaseTimerJob = null
    }

    private fun pauseMediaPlayerInternal(transitionToPausedPhase: Boolean) {
        accumulateActivePlaybackSegment()
        val player = mediaPlayer
        if (player != null) {
            try {
                if (player.isPlaying) {
                    player.pause()
                }
            } catch (error: IllegalStateException) {
                Log.w(TAG, "MediaPlayer pauzeren niet mogelijk in huidige staat", error)
            }
        }
        val remaining = if (preparedDurationMillis > 0L) {
            (preparedDurationMillis - getMediaPlayerCurrentPositionSafely()).coerceAtLeast(0L)
        } else {
            ProtocolSessionController.state.value.remainingMillis
        }
        ProtocolSessionController.updateState { current ->
            current.copy(
                phase = if (transitionToPausedPhase && current.phase == ProtocolPhase.PLAYBACK) {
                    ProtocolPhase.PAUSED
                } else {
                    current.phase
                },
                remainingMillis = if (current.phase == ProtocolPhase.PLAYBACK) remaining else current.remainingMillis,
                isAudioPlaying = false,
                totalPlaybackSecondsElapsed = computeTotalPlaybackSeconds()
            )
        }
    }

    private fun resumeMediaPlayerInternal() {
        val player = mediaPlayer ?: return
        if (!isMediaPrepared) return
        try {
            if (!player.isPlaying) {
                player.start()
                currentPlaybackSegmentStartElapsed = SystemClock.elapsedRealtime()
                ProtocolSessionController.updateState { current ->
                    current.copy(isAudioPlaying = true)
                }
            }
        } catch (error: IllegalStateException) {
            Log.w(TAG, "MediaPlayer hervatten mislukt", error)
        }
    }

    private fun stopAndReleaseMediaPlayer() {
        accumulateActivePlaybackSegment()
        isMediaPrepared = false
        preparedDurationMillis = 0L
        pendingStartWhenPrepared = false
        pausedByUser = false
        pausedByTransientFocusLoss = false
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            releasePlayerSafely(player)
        }
    }

    private fun releasePlayerSafely(player: MediaPlayer) {
        try {
            player.setOnPreparedListener(null)
            player.setOnCompletionListener(null)
            player.setOnErrorListener(null)
            if (player.isPlaying) {
                player.stop()
            }
        } catch (error: IllegalStateException) {
            Log.w(TAG, "MediaPlayer was al gestopt voor release()", error)
        } finally {
            try {
                player.release()
            } catch (error: Exception) {
                Log.w(TAG, "MediaPlayer.release() gaf een fout", error)
            }
        }
    }

    private fun isMediaPlayerPlaying(): Boolean {
        val player = mediaPlayer ?: return false
        return try {
            player.isPlaying
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun getMediaPlayerCurrentPositionSafely(): Long {
        val player = mediaPlayer ?: return 0L
        if (!isMediaPrepared) return 0L
        return try {
            player.currentPosition.toLong().coerceAtLeast(0L)
        } catch (_: IllegalStateException) {
            0L
        }
    }

    private fun setPlayerVolumeSafely(volume: Float) {
        val player = mediaPlayer ?: return
        try {
            player.setVolume(volume, volume)
        } catch (_: IllegalStateException) {
            // Speler is mogelijk al vrijgegeven
        }
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true
        val request = audioFocusRequest ?: AudioFocusRequest.Builder(
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        )
            .setAudioAttributes(audioAttributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(audioFocusChangeListener)
            .build()
            .also { audioFocusRequest = it }

        val result = audioManager.requestAudioFocus(request)
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        val request = audioFocusRequest
        if (request != null) {
            try {
                audioManager.abandonAudioFocusRequest(request)
            } catch (error: Exception) {
                Log.w(TAG, "AudioFocus vrijgeven mislukt", error)
            }
        }
        hasAudioFocus = false
        pausedByTransientFocusLoss = false
    }

    private fun isMediaVolumeLowOrZero(): Boolean {
        return try {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            current <= 0 || (max > 0 && (current.toFloat() / max.toFloat()) < LOW_VOLUME_RATIO_THRESHOLD)
        } catch (error: Exception) {
            Log.w(TAG, "Mediavolume controleren mislukt", error)
            false
        }
    }

    private fun accumulateActivePlaybackSegment() {
        val started = currentPlaybackSegmentStartElapsed
        if (started > 0L) {
            completedPlaybackMillis += (SystemClock.elapsedRealtime() - started).coerceAtLeast(0L)
            currentPlaybackSegmentStartElapsed = 0L
        }
    }

    private fun computeTotalPlaybackSeconds(): Int {
        val activeSegment = currentPlaybackSegmentStartElapsed.let { started ->
            if (started > 0L) (SystemClock.elapsedRealtime() - started).coerceAtLeast(0L) else 0L
        }
        return ((completedPlaybackMillis + activeSegment) / 1_000L).toInt().coerceAtLeast(0)
    }

    private fun resolveTriggerPhase(phase: ProtocolPhase): String = when (phase) {
        ProtocolPhase.READY -> ProtocolSessionController.TRIGGER_SPONTANEOUS
        ProtocolPhase.PLAYBACK,
        ProtocolPhase.PAUSED -> ProtocolSessionController.TRIGGER_PLAYBACK
        ProtocolPhase.POST_LISTEN -> ProtocolSessionController.TRIGGER_POST_LISTEN
        else -> ProtocolSessionController.TRIGGER_SPONTANEOUS
    }

    private fun computeLatencySeconds(triggerPhase: String): Int {
        if (triggerPhase == ProtocolSessionController.TRIGGER_SPONTANEOUS) return -1
        val playbackStart = playbackStartedElapsedRealtime
        if (playbackStart <= 0L) return -1
        return ((SystemClock.elapsedRealtime() - playbackStart) / 1_000L).toInt().coerceAtLeast(0)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.protocol_notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.protocol_notif_channel_desc)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun promoteToForeground(state: ProtocolUiState): Boolean {
        return try {
            val notification = buildNotification(state)
            val foregroundServiceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                foregroundServiceType
            )
            isForegroundActive = true
            true
        } catch (error: Exception) {
            Log.e(TAG, "startForeground() mislukt", error)
            false
        }
    }

    private fun updateNotification(state: ProtocolUiState) {
        if (!isForegroundActive) return
        try {
            notificationManager.notify(NOTIFICATION_ID, buildNotification(state))
        } catch (error: SecurityException) {
            Log.w(TAG, "Notificatie bijwerken geweigerd (geen POST_NOTIFICATIONS)", error)
        } catch (error: Exception) {
            Log.w(TAG, "Notificatie bijwerken mislukt", error)
        }
    }

    private fun buildNotification(state: ProtocolUiState): Notification {
        val title = if (state.stationUtmCode.isNotBlank()) {
            getString(R.string.protocol_notif_title_utm_format, state.stationUtmCode)
        } else {
            getString(R.string.protocol_notif_title_default)
        }

        val phaseLabel = phaseDisplayLabel(state)
        val baseText = if (state.phase.isActive) {
            getString(
                R.string.protocol_notif_phase_timer_format,
                phaseLabel,
                formatCountdown(state.remainingMillis)
            )
        } else {
            phaseLabel
        }
        val contentText = if (state.isVolumeZeroWarning && state.phase.isPrePostListenActive) {
            baseText + getString(R.string.protocol_notif_volume_warning_suffix)
        } else {
            baseText
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(contentPendingIntent)
            .setOngoing(state.phase.isActive)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (state.phase == ProtocolPhase.POST_LISTEN) {
            val finishIntent = Intent(this, ProtocolAudioService::class.java).apply {
                action = ACTION_FINISH_EARLY
            }
            val finishPendingIntent = PendingIntent.getService(
                this,
                REQUEST_FINISH_EARLY,
                finishIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.protocol_notif_action_finish),
                finishPendingIntent
            )
        }

        return builder.build()
    }

    private fun phaseDisplayLabel(state: ProtocolUiState): String {
        return when (state.phase) {
            ProtocolPhase.READY -> getString(R.string.protocol_notif_phase_ready)
            ProtocolPhase.PLAYBACK -> getString(R.string.protocol_notif_phase_playback)
            ProtocolPhase.PAUSED -> getString(R.string.protocol_notif_phase_paused)
            ProtocolPhase.POST_LISTEN -> getString(R.string.protocol_notif_phase_post_listen)
            ProtocolPhase.COMPLETED -> getString(R.string.protocol_notif_phase_completed)
            ProtocolPhase.ABORTED_TAWNY_OWL -> getString(R.string.protocol_notif_phase_aborted_tawny_owl)
            ProtocolPhase.ERROR -> state.errorMessage ?: getString(R.string.protocol_notif_phase_error)
            ProtocolPhase.IDLE -> getString(R.string.protocol_notif_title_default)
        }
    }

    private fun formatCountdown(millis: Long): String {
        val totalSeconds = (millis / 1_000L).coerceAtLeast(0L)
        return String.format(Locale.getDefault(), "%02d:%02d", totalSeconds / 60L, totalSeconds % 60L)
    }

    private fun vibratePhaseTransition() {
        vibrateEffect(VibrationEffect.createOneShot(PHASE_VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun vibrateDoublePulse() {
        vibrateEffect(
            VibrationEffect.createWaveform(
                longArrayOf(0L, DOUBLE_PULSE_MS, DOUBLE_PULSE_GAP_MS, DOUBLE_PULSE_MS),
                -1
            )
        )
    }

    private fun vibrateEffect(effect: VibrationEffect) {
        try {
            val vibrator = obtainVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            vibrator.vibrate(effect)
        } catch (error: SecurityException) {
            Log.w(TAG, "Trilfeedback niet toegestaan", error)
        } catch (error: Exception) {
            Log.w(TAG, "Trilfeedback mislukt", error)
        }
    }

    private fun obtainVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
    }

    companion object {
        private const val TAG = "ProtocolAudioService"
        private const val NOTIFICATION_CHANNEL_ID = "athena_protocol_playback"
        private const val NOTIFICATION_ID = 2201
        private const val REQUEST_OPEN_APP = 2201
        private const val REQUEST_FINISH_EARLY = 2203

        private const val TIMER_TICK_MS = 200L
        private const val VOLUME_CHECK_INTERVAL_MS = 1_000L
        private const val FULL_VOLUME = 1.0f
        private const val DUCK_VOLUME = 0.2f
        private const val LOW_VOLUME_RATIO_THRESHOLD = 0.15f

        private const val PHASE_VIBRATION_MS = 60L
        private const val DOUBLE_PULSE_MS = 50L
        private const val DOUBLE_PULSE_GAP_MS = 80L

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

        val state: StateFlow<ProtocolUiState>
            get() = ProtocolSessionController.state

        fun startProtocol(
            context: Context,
            latitude: Double,
            longitude: Double,
            utmCode: String,
            quadrant: String = "",
            stationVisitId: String = ""
        ) = ProtocolSessionController.startProtocol(
            context,
            latitude,
            longitude,
            utmCode,
            quadrant,
            stationVisitId
        )

        fun playOrResumePlayback(context: Context) =
            ProtocolSessionController.playOrResumePlayback(context)

        fun pausePlayback(context: Context) =
            ProtocolSessionController.pausePlayback(context)

        fun stopPlaybackAndPostListen(context: Context) =
            ProtocolSessionController.stopPlaybackAndPostListen(context)

        fun emergencyStopAndPostListen(context: Context) =
            ProtocolSessionController.emergencyStopAndPostListen(context)

        fun abortForTawnyOwl(context: Context) =
            ProtocolSessionController.abortForTawnyOwl(context)

        fun finishEarly(context: Context) =
            ProtocolSessionController.finishEarly(context)

        fun cancelProtocol(context: Context) =
            ProtocolSessionController.cancelProtocol(context)
    }
}
