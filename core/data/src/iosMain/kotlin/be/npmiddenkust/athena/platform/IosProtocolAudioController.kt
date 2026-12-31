package be.npmiddenkust.athena.platform

import be.npmiddenkust.athena.ProtocolConstants
import be.npmiddenkust.athena.ProtocolPhase
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeEnded
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionModeDefault
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.outputVolume
import platform.AVFAudio.setActive
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.darwin.NSObject
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.math.roundToLong

/**
 * Volledige iOS-implementatie van [ProtocolAudioController], 1-op-1 gespiegeld aan
 * Android's `ProtocolAudioService`:
 * - Configureert [AVAudioSession] met [AVAudioSessionCategoryPlayback] zodat audio en timers
 *   betrouwbaar doorlopen met vergrendeld scherm (`UIBackgroundModes = audio`).
 * - Speelt `volledig_protocol_steenuil.mp3` af via [AVAudioPlayer].
 * - Gebruikt een stille 1-seconde in-memory PCM WAV keep-alive speler tijdens stille fasen
 *   (`READY`, `PAUSED`, en de 5 min `POST_LISTEN` luisterfase) zodat iOS het proces niet
 *   pauzeert wanneer het scherm vergrendeld is.
 * - Emitteert identieke [ProtocolSnapshot]-updates via [StateFlow].
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosProtocolAudioController(
    private val externalScope: CoroutineScope? = null,
) : ProtocolAudioController {

    private val ownsScope: Boolean = externalScope == null
    private val scope: CoroutineScope =
        externalScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _snapshot = MutableStateFlow(ProtocolSnapshot())
    override val snapshot: StateFlow<ProtocolSnapshot> = _snapshot.asStateFlow()

    private var activeSessionToken: Long = 0L
    private var audioPlayer: AVAudioPlayer? = null
    private var keepAlivePlayer: AVAudioPlayer? = null
    private var preparedDurationMillis: Long = 0L
    private var isMediaPrepared: Boolean = false
    private var pausedByUser: Boolean = false
    private var pausedByInterruption: Boolean = false

    private var completedPlaybackMillis: Long = 0L
    private var currentPlaybackSegmentStartUptimeMs: Long = 0L
    private var playbackStartedUptimeMs: Long = 0L

    private var phaseTimerJob: Job? = null
    private var interruptionObserver: NSObjectProtocol? = null

    private val playerDelegate = object : NSObject(), AVAudioPlayerDelegateProtocol {
        override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) {
            if (player !== audioPlayer) return
            val token = activeSessionToken
            if (_snapshot.value.phase == ProtocolPhase.PLAYBACK) {
                onProtocolAudioCompleted(token)
            }
        }
    }

    init {
        registerAudioInterruptionObserver()
    }

    override fun startProtocol(
        latitude: Double,
        longitude: Double,
        utmCode: String,
        quadrant: String,
        stationVisitId: String,
    ) {
        val token = ++activeSessionToken
        cancelPhaseTimer()
        stopAndReleaseMainPlayer()
        stopKeepAlivePlayer()

        completedPlaybackMillis = 0L
        currentPlaybackSegmentStartUptimeMs = 0L
        playbackStartedUptimeMs = 0L
        preparedDurationMillis = 0L
        isMediaPrepared = false
        pausedByUser = false
        pausedByInterruption = false

        val audioSessionReady = configureAudioSessionForPlayback()
        if (!audioSessionReady) {
            failProtocol("iOS audiosessie voor achtergrondweergave kon niet worden geactiveerd.")
            return
        }

        val nowWall = currentWallTimeMillis()
        _snapshot.value = ProtocolSnapshot(
            phase = ProtocolPhase.READY,
            stationVisitId = stationVisitId,
            stationLatitude = latitude,
            stationLongitude = longitude,
            stationUtmCode = utmCode,
            stationQuadrant = quadrant,
            protocolStartedAtMillis = nowWall,
            playbackStartedAtMillis = 0L,
            remainingMillis = ProtocolConstants.DEFAULT_PROTOCOL_AUDIO_DURATION_SECONDS * 1_000L,
            totalPlaybackSecondsElapsed = 0,
            clipDurationSeconds = ProtocolConstants.DEFAULT_PROTOCOL_AUDIO_DURATION_SECONDS,
            isAudioPrepared = false,
            isAudioPlaying = false,
            isVolumeZeroWarning = isOutputVolumeLowOrZero(),
            lastTriggerPhase = "",
            lastLatencySeconds = -1,
            errorMessage = null,
        )

        // Start stille keep-alive zodat schermvergrendeling in READY-fase de sessie niet onderbreekt
        startKeepAlivePlayer()

        val audioUrl = resolveProtocolAudioUrl()
        if (audioUrl == null) {
            failProtocol("Protocol-audiobestand ($AUDIO_FILE_NAME.$AUDIO_FILE_EXT) niet gevonden in app-bundel.")
            return
        }

        val player = AVAudioPlayer(contentsOfURL = audioUrl, error = null)
        player.delegate = playerDelegate
        player.numberOfLoops = 0L
        player.volume = FULL_VOLUME
        val prepared = player.prepareToPlay()
        val durationMillis = (player.duration * 1_000.0).roundToLong()

        if (!prepared || durationMillis <= 0L) {
            failProtocol("Protocol-audio kon niet worden voorbereid.")
            return
        }

        if (token != activeSessionToken) {
            player.stop()
            return
        }

        audioPlayer = player
        isMediaPrepared = true
        preparedDurationMillis = durationMillis
        val clipSeconds = ((durationMillis + 500L) / 1_000L).toInt().coerceAtLeast(1)

        _snapshot.update { current ->
            current.copy(
                clipDurationSeconds = clipSeconds,
                isAudioPrepared = true,
                remainingMillis = if (current.phase == ProtocolPhase.READY) durationMillis else current.remainingMillis,
            )
        }

        startPrePostListenTicker(token)
    }

    override fun playOrResume() {
        val current = _snapshot.value
        when (current.phase) {
            ProtocolPhase.READY -> beginPreparedPlayback(activeSessionToken)
            ProtocolPhase.PAUSED -> resumeFromUserPause()
            else -> Unit
        }
    }

    override fun pause() {
        if (_snapshot.value.phase != ProtocolPhase.PLAYBACK) return
        pausedByUser = true
        pausedByInterruption = false
        pauseMainPlayerInternal(transitionToPausedPhase = true)
        startKeepAlivePlayer()
        triggerPhaseHaptic()
    }

    override fun stopPlaybackAndPostListen() {
        val current = _snapshot.value
        if (!current.phase.isActive) return

        val triggerPhase = resolveTriggerPhase(current.phase)
        val latencySeconds = computeLatencySeconds(triggerPhase)

        pausedByUser = false
        pausedByInterruption = false
        stopAndReleaseMainPlayer()

        val playbackSeconds = computeTotalPlaybackSeconds()
        triggerDoublePulseHaptic()

        if (current.phase == ProtocolPhase.POST_LISTEN) {
            _snapshot.update { state ->
                state.copy(
                    isAudioPrepared = false,
                    isAudioPlaying = false,
                    totalPlaybackSecondsElapsed = playbackSeconds,
                    lastTriggerPhase = triggerPhase,
                    lastLatencySeconds = latencySeconds,
                )
            }
        } else {
            cancelPhaseTimer()
            _snapshot.update { state ->
                state.copy(
                    isAudioPrepared = false,
                    isAudioPlaying = false,
                    totalPlaybackSecondsElapsed = playbackSeconds,
                    lastTriggerPhase = triggerPhase,
                    lastLatencySeconds = latencySeconds,
                )
            }
            startPostListenPhase(activeSessionToken)
        }
    }

    override fun abortForTawnyOwl() {
        val current = _snapshot.value
        activeSessionToken++
        cancelPhaseTimer()
        stopAndReleaseMainPlayer()
        stopKeepAlivePlayer()
        deactivateAudioSessionSafely()

        val playbackSeconds = computeTotalPlaybackSeconds()
        triggerDoublePulseHaptic()

        if (current.phase != ProtocolPhase.IDLE) {
            _snapshot.update { state ->
                state.copy(
                    phase = ProtocolPhase.ABORTED_TAWNY_OWL,
                    remainingMillis = 0L,
                    totalPlaybackSecondsElapsed = playbackSeconds,
                    isAudioPlaying = false,
                    errorMessage = null,
                )
            }
        }
    }

    override fun finishEarly() {
        val current = _snapshot.value
        activeSessionToken++
        cancelPhaseTimer()
        stopAndReleaseMainPlayer()
        stopKeepAlivePlayer()
        deactivateAudioSessionSafely()

        val playbackSeconds = computeTotalPlaybackSeconds()
        if (current.phase != ProtocolPhase.IDLE) {
            _snapshot.update { state ->
                state.copy(
                    phase = ProtocolPhase.COMPLETED,
                    remainingMillis = 0L,
                    totalPlaybackSecondsElapsed = playbackSeconds,
                    isAudioPlaying = false,
                    errorMessage = null,
                )
            }
        }
    }

    override fun cancelProtocol() {
        activeSessionToken++
        cancelPhaseTimer()
        stopAndReleaseMainPlayer()
        stopKeepAlivePlayer()
        deactivateAudioSessionSafely()
        completedPlaybackMillis = 0L
        currentPlaybackSegmentStartUptimeMs = 0L
        playbackStartedUptimeMs = 0L
        _snapshot.value = ProtocolSnapshot()
    }

    override fun resetToIdle() {
        if (!_snapshot.value.phase.isActive) {
            _snapshot.value = ProtocolSnapshot()
        }
    }

    fun release() {
        cancelProtocol()
        interruptionObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        interruptionObserver = null
        if (ownsScope) {
            scope.cancel()
        }
    }

    private fun beginPreparedPlayback(token: Long) {
        if (token != activeSessionToken) return
        val player = audioPlayer ?: return
        if (!isMediaPrepared || preparedDurationMillis <= 0L) return

        configureAudioSessionForPlayback()
        stopKeepAlivePlayer()
        player.volume = FULL_VOLUME
        val started = player.play()
        if (!started) {
            failProtocol("Afspelen van het steenuilprotocol kon niet worden gestart.")
            return
        }

        val nowUptime = currentUptimeMillis()
        playbackStartedUptimeMs = nowUptime
        currentPlaybackSegmentStartUptimeMs = nowUptime
        pausedByUser = false
        pausedByInterruption = false

        _snapshot.update { current ->
            current.copy(
                phase = ProtocolPhase.PLAYBACK,
                playbackStartedAtMillis = currentWallTimeMillis(),
                remainingMillis = preparedDurationMillis,
                isAudioPrepared = true,
                isAudioPlaying = true,
                isVolumeZeroWarning = isOutputVolumeLowOrZero(),
            )
        }
        triggerPhaseHaptic()
        startPrePostListenTicker(token)
    }

    private fun resumeFromUserPause() {
        if (_snapshot.value.phase != ProtocolPhase.PAUSED) return
        val player = audioPlayer ?: return
        if (!isMediaPrepared) return

        configureAudioSessionForPlayback()
        stopKeepAlivePlayer()
        player.volume = FULL_VOLUME
        if (!player.play()) {
            failProtocol("Hervatten van het steenuilprotocol is mislukt.")
            return
        }

        pausedByUser = false
        pausedByInterruption = false
        currentPlaybackSegmentStartUptimeMs = currentUptimeMillis()

        _snapshot.update { current ->
            current.copy(
                phase = ProtocolPhase.PLAYBACK,
                isAudioPlaying = true,
                isVolumeZeroWarning = isOutputVolumeLowOrZero(),
            )
        }
        triggerPhaseHaptic()
    }

    private fun startPrePostListenTicker(token: Long) {
        cancelPhaseTimer()
        phaseTimerJob = scope.launch {
            var lastVolumeCheckUptimeMs = 0L
            while (isActive && token == activeSessionToken) {
                val current = _snapshot.value
                if (!current.phase.isPrePostListenActive) return@launch

                val nowUptime = currentUptimeMillis()
                val shouldCheckVolume = (nowUptime - lastVolumeCheckUptimeMs) >= VOLUME_CHECK_INTERVAL_MS

                if (current.phase == ProtocolPhase.PLAYBACK &&
                    isMediaPrepared &&
                    preparedDurationMillis > 0L
                ) {
                    val player = audioPlayer
                    val posMs = player?.let { (it.currentTime * 1_000.0).roundToLong().coerceAtLeast(0L) } ?: 0L
                    val remaining = (preparedDurationMillis - posMs).coerceAtLeast(0L)
                    val volumeWarning = if (shouldCheckVolume) {
                        lastVolumeCheckUptimeMs = nowUptime
                        isOutputVolumeLowOrZero()
                    } else {
                        current.isVolumeZeroWarning
                    }
                    val playbackSeconds = computeTotalPlaybackSeconds()

                    _snapshot.update { state ->
                        if (state.phase != ProtocolPhase.PLAYBACK) {
                            state
                        } else {
                            state.copy(
                                remainingMillis = remaining,
                                totalPlaybackSecondsElapsed = playbackSeconds,
                                isVolumeZeroWarning = volumeWarning,
                            )
                        }
                    }

                    if (posMs >= preparedDurationMillis &&
                        player?.playing != true &&
                        !pausedByInterruption &&
                        !pausedByUser
                    ) {
                        onProtocolAudioCompleted(token)
                        return@launch
                    }
                } else if (shouldCheckVolume) {
                    lastVolumeCheckUptimeMs = nowUptime
                    val volumeWarning = isOutputVolumeLowOrZero()
                    if (volumeWarning != current.isVolumeZeroWarning) {
                        _snapshot.update { state ->
                            if (!state.phase.isPrePostListenActive) state
                            else state.copy(isVolumeZeroWarning = volumeWarning)
                        }
                    }
                }

                delay(TIMER_TICK_MS)
            }
        }
    }

    private fun onProtocolAudioCompleted(token: Long) {
        if (token != activeSessionToken) return
        if (_snapshot.value.phase != ProtocolPhase.PLAYBACK) return

        cancelPhaseTimer()
        pausedByUser = false
        pausedByInterruption = false
        stopAndReleaseMainPlayer()
        triggerPhaseHaptic()
        startPostListenPhase(token)
    }

    private fun startPostListenPhase(token: Long) {
        if (token != activeSessionToken) return
        // Houd de iOS audiosessie actief tijdens de 5 minuten stille luisterfase
        configureAudioSessionForPlayback()
        startKeepAlivePlayer()

        _snapshot.update { current ->
            current.copy(
                phase = ProtocolPhase.POST_LISTEN,
                remainingMillis = ProtocolConstants.POST_LISTEN_SECONDS * 1_000L,
                totalPlaybackSecondsElapsed = computeTotalPlaybackSeconds(),
                isAudioPlaying = false,
            )
        }
        startPostListenCountdown(token)
    }

    private fun startPostListenCountdown(token: Long) {
        cancelPhaseTimer()
        val durationMillis = ProtocolConstants.POST_LISTEN_SECONDS * 1_000L
        phaseTimerJob = scope.launch {
            val endUptimeMs = currentUptimeMillis() + durationMillis
            while (isActive && token == activeSessionToken) {
                val remaining = (endUptimeMs - currentUptimeMillis()).coerceAtLeast(0L)
                val playbackSeconds = computeTotalPlaybackSeconds()

                var stillPostListen = false
                _snapshot.update { current ->
                    if (current.phase != ProtocolPhase.POST_LISTEN) {
                        current
                    } else {
                        stillPostListen = true
                        current.copy(
                            remainingMillis = remaining,
                            totalPlaybackSecondsElapsed = playbackSeconds,
                        )
                    }
                }
                if (!stillPostListen) return@launch

                if (remaining <= 0L) {
                    if (token == activeSessionToken && _snapshot.value.phase == ProtocolPhase.POST_LISTEN) {
                        triggerDoublePulseHaptic()
                        completeProtocolNaturally(token)
                    }
                    return@launch
                }

                delay(minOf(TIMER_TICK_MS, remaining))
            }
        }
    }

    private fun completeProtocolNaturally(token: Long) {
        if (token != activeSessionToken) return
        activeSessionToken++
        cancelPhaseTimer()
        stopAndReleaseMainPlayer()
        stopKeepAlivePlayer()
        deactivateAudioSessionSafely()

        val playbackSeconds = computeTotalPlaybackSeconds()
        _snapshot.update { current ->
            current.copy(
                phase = ProtocolPhase.COMPLETED,
                remainingMillis = 0L,
                totalPlaybackSecondsElapsed = playbackSeconds,
                isAudioPlaying = false,
                errorMessage = null,
            )
        }
    }

    private fun failProtocol(message: String) {
        activeSessionToken++
        cancelPhaseTimer()
        stopAndReleaseMainPlayer()
        stopKeepAlivePlayer()
        deactivateAudioSessionSafely()

        val playbackSeconds = computeTotalPlaybackSeconds()
        _snapshot.update { current ->
            current.copy(
                phase = ProtocolPhase.ERROR,
                remainingMillis = 0L,
                totalPlaybackSecondsElapsed = playbackSeconds,
                isAudioPlaying = false,
                errorMessage = message,
            )
        }
    }

    private fun pauseMainPlayerInternal(transitionToPausedPhase: Boolean) {
        accumulateActivePlaybackSegment()
        val player = audioPlayer
        if (player != null && player.playing) {
            player.pause()
        }
        val posMs = player?.let { (it.currentTime * 1_000.0).roundToLong().coerceAtLeast(0L) } ?: 0L
        val remaining = if (preparedDurationMillis > 0L) {
            (preparedDurationMillis - posMs).coerceAtLeast(0L)
        } else {
            _snapshot.value.remainingMillis
        }
        _snapshot.update { current ->
            current.copy(
                phase = if (transitionToPausedPhase && current.phase == ProtocolPhase.PLAYBACK) {
                    ProtocolPhase.PAUSED
                } else {
                    current.phase
                },
                remainingMillis = if (current.phase == ProtocolPhase.PLAYBACK) remaining else current.remainingMillis,
                isAudioPlaying = false,
                totalPlaybackSecondsElapsed = computeTotalPlaybackSeconds(),
            )
        }
    }

    private fun stopAndReleaseMainPlayer() {
        accumulateActivePlaybackSegment()
        isMediaPrepared = false
        preparedDurationMillis = 0L
        val player = audioPlayer
        audioPlayer = null
        if (player != null) {
            player.delegate = null
            if (player.playing) {
                player.stop()
            }
        }
    }

    private fun configureAudioSessionForPlayback(): Boolean {
        val session = AVAudioSession.sharedInstance()
        val catOk = session.setCategory(
            category = AVAudioSessionCategoryPlayback,
            mode = AVAudioSessionModeDefault,
            options = 0uL,
            error = null,
        )
        val activeOk = session.setActive(active = true, error = null)
        return catOk && activeOk
    }

    private fun deactivateAudioSessionSafely() {
        runCatching {
            AVAudioSession.sharedInstance().setActive(
                active = false,
                withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation,
                error = null,
            )
        }
    }

    /**
     * Start een onhoorbare 1-seconde in-memory PCM WAV loop zodat iOS met `UIBackgroundModes: audio`
     * de protocoltimers ook tijdens stille fasen (`READY`, `PAUSED`, `POST_LISTEN`) actief houdt
     * wanneer het scherm vergrendeld is.
     */
    private fun startKeepAlivePlayer() {
        val existing = keepAlivePlayer
        if (existing != null) {
            if (!existing.playing) existing.play()
            return
        }
        val silentWav = buildSilentWavData()
        val player = AVAudioPlayer(data = silentWav, error = null)
        player.numberOfLoops = -1L
        player.volume = 0.0f
        if (player.prepareToPlay()) {
            player.play()
            keepAlivePlayer = player
        }
    }

    private fun stopKeepAlivePlayer() {
        val player = keepAlivePlayer ?: return
        keepAlivePlayer = null
        if (player.playing) {
            player.stop()
        }
    }

    private fun registerAudioInterruptionObserver() {
        interruptionObserver = NSNotificationCenter.defaultCenter.addObserverForName(
            name = AVAudioSessionInterruptionNotification,
            `object` = AVAudioSession.sharedInstance(),
            queue = NSOperationQueue.mainQueue,
        ) { notification: NSNotification? ->
            val info = notification?.userInfo ?: return@addObserverForName
            val typeNum = info[AVAudioSessionInterruptionTypeKey] as? NSNumber ?: return@addObserverForName
            when (typeNum.unsignedLongValue) {
                AVAudioSessionInterruptionTypeBegan -> {
                    if (_snapshot.value.phase == ProtocolPhase.PLAYBACK && !pausedByUser) {
                        pausedByInterruption = true
                        pauseMainPlayerInternal(transitionToPausedPhase = false)
                    }
                }
                AVAudioSessionInterruptionTypeEnded -> {
                    val optionsNum = info[AVAudioSessionInterruptionOptionKey] as? NSNumber
                    val shouldResume = optionsNum != null &&
                        (optionsNum.unsignedLongValue and AVAudioSessionInterruptionOptionShouldResume) != 0uL
                    if (pausedByInterruption && !pausedByUser && shouldResume) {
                        pausedByInterruption = false
                        configureAudioSessionForPlayback()
                        val player = audioPlayer
                        if (player != null && _snapshot.value.phase == ProtocolPhase.PLAYBACK) {
                            if (player.play()) {
                                currentPlaybackSegmentStartUptimeMs = currentUptimeMillis()
                                _snapshot.update { it.copy(isAudioPlaying = true) }
                            }
                        } else if (_snapshot.value.phase.isActive) {
                            startKeepAlivePlayer()
                        }
                    }
                }
            }
        }
    }

    /**
     * Zoekt `volledig_protocol_steenuil.mp3` in:
     * 1. Main bundle root (`NSBundle.mainBundle.URLForResource`)
     * 2. Compose Multiplatform Resources (`compose-resources/.../files/volledig_protocol_steenuil.mp3`)
     * 3. Lokale `Documents/Athena/sounds/volledig_protocol_steenuil.mp3`
     */
    private fun resolveProtocolAudioUrl(): NSURL? {
        val bundle = NSBundle.mainBundle
        bundle.URLForResource(AUDIO_FILE_NAME, withExtension = AUDIO_FILE_EXT)?.let { return it }

        val resourcePath = bundle.resourcePath
        if (resourcePath != null) {
            val fm = NSFileManager.defaultManager
            val candidates = listOf(
                "$resourcePath/compose-resources/composeResources/be.npmiddenkust.athena.designsystem.resources/files/$AUDIO_FILE_NAME.$AUDIO_FILE_EXT",
                "$resourcePath/composeResources/be.npmiddenkust.athena.designsystem.resources/files/$AUDIO_FILE_NAME.$AUDIO_FILE_EXT",
                "$resourcePath/files/$AUDIO_FILE_NAME.$AUDIO_FILE_EXT",
                "$resourcePath/$AUDIO_FILE_NAME.$AUDIO_FILE_EXT",
            )
            candidates.firstOrNull { fm.fileExistsAtPath(it) }?.let {
                return NSURL.fileURLWithPath(it)
            }
        }

        val docsUrl = NSFileManager.defaultManager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = false,
            error = null,
        )
        val userSoundPath = docsUrl?.path?.let { "$it/Athena/sounds/$AUDIO_FILE_NAME.$AUDIO_FILE_EXT" }
        if (userSoundPath != null && NSFileManager.defaultManager.fileExistsAtPath(userSoundPath)) {
            return NSURL.fileURLWithPath(userSoundPath)
        }
        return null
    }

    private fun isOutputVolumeLowOrZero(): Boolean {
        val vol = AVAudioSession.sharedInstance().outputVolume
        return vol < LOW_VOLUME_RATIO_THRESHOLD
    }

    private fun accumulateActivePlaybackSegment() {
        val started = currentPlaybackSegmentStartUptimeMs
        if (started > 0L) {
            completedPlaybackMillis += (currentUptimeMillis() - started).coerceAtLeast(0L)
            currentPlaybackSegmentStartUptimeMs = 0L
        }
    }

    private fun computeTotalPlaybackSeconds(): Int {
        val activeSegment = currentPlaybackSegmentStartUptimeMs.let { started ->
            if (started > 0L) (currentUptimeMillis() - started).coerceAtLeast(0L) else 0L
        }
        return ((completedPlaybackMillis + activeSegment) / 1_000L).toInt().coerceAtLeast(0)
    }

    private fun resolveTriggerPhase(phase: ProtocolPhase): String = when (phase) {
        ProtocolPhase.READY -> ProtocolConstants.TRIGGER_SPONTANEOUS
        ProtocolPhase.PLAYBACK,
        ProtocolPhase.PAUSED,
        -> ProtocolConstants.TRIGGER_PLAYBACK
        ProtocolPhase.POST_LISTEN -> ProtocolConstants.TRIGGER_POST_LISTEN
        else -> ProtocolConstants.TRIGGER_SPONTANEOUS
    }

    private fun computeLatencySeconds(triggerPhase: String): Int {
        if (triggerPhase == ProtocolConstants.TRIGGER_SPONTANEOUS) return -1
        val start = playbackStartedUptimeMs
        if (start <= 0L) return -1
        return ((currentUptimeMillis() - start) / 1_000L).toInt().coerceAtLeast(0)
    }

    private fun cancelPhaseTimer() {
        phaseTimerJob?.cancel()
        phaseTimerJob = null
    }

    private fun triggerPhaseHaptic() {
        dispatch_async(dispatch_get_main_queue()) {
            val generator = UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium)
            generator.prepare()
            generator.impactOccurred()
        }
    }

    private fun triggerDoublePulseHaptic() {
        dispatch_async(dispatch_get_main_queue()) {
            val generator = UINotificationFeedbackGenerator()
            generator.prepare()
            generator.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
        }
    }

    private fun currentUptimeMillis(): Long =
        (NSProcessInfo.processInfo.systemUptime * 1_000.0).roundToLong()

    private fun currentWallTimeMillis(): Long =
        (NSDate().timeIntervalSince1970 * 1_000.0).roundToLong()

    /**
     * Bouwt een geldige 1-seconde stille mono 16-bit 8 kHz PCM WAV in geheugen (16.044 bytes).
     */
    private fun buildSilentWavData(): NSData {
        val sampleRate = 8_000
        val channels = 1
        val bitsPerSample = 16
        val dataSize = sampleRate * channels * (bitsPerSample / 8)
        val totalSize = 44 + dataSize
        val bytes = ByteArray(totalSize)

        fun writeAscii(offset: Int, text: String) {
            text.forEachIndexed { idx, ch -> bytes[offset + idx] = ch.code.toByte() }
        }

        fun writeIntLE(offset: Int, value: Int) {
            bytes[offset] = (value and 0xFF).toByte()
            bytes[offset + 1] = ((value ushr 8) and 0xFF).toByte()
            bytes[offset + 2] = ((value ushr 16) and 0xFF).toByte()
            bytes[offset + 3] = ((value ushr 24) and 0xFF).toByte()
        }

        fun writeShortLE(offset: Int, value: Int) {
            bytes[offset] = (value and 0xFF).toByte()
            bytes[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        }

        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        writeAscii(0, "RIFF")
        writeIntLE(4, 36 + dataSize)
        writeAscii(8, "WAVE")
        writeAscii(12, "fmt ")
        writeIntLE(16, 16) // PCM chunk size
        writeShortLE(20, 1) // AudioFormat = PCM
        writeShortLE(22, channels)
        writeIntLE(24, sampleRate)
        writeIntLE(28, byteRate)
        writeShortLE(32, blockAlign)
        writeShortLE(34, bitsPerSample)
        writeAscii(36, "data")
        writeIntLE(40, dataSize)
        // Resterende bytes zijn 0x00 (= digitale stilte)

        return bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
    }

    companion object {
        private const val AUDIO_FILE_NAME = "volledig_protocol_steenuil"
        private const val AUDIO_FILE_EXT = "mp3"
        private const val TIMER_TICK_MS = 200L
        private const val VOLUME_CHECK_INTERVAL_MS = 1_000L
        private const val FULL_VOLUME = 1.0f
        private const val LOW_VOLUME_RATIO_THRESHOLD = 0.15f
    }
}
