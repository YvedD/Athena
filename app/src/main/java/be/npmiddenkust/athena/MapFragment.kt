package be.npmiddenkust.athena

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration as AndroidConfiguration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point as ScreenPoint
import android.graphics.drawable.BitmapDrawable
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.appcompat.app.AlertDialog
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationCodes
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyRoundStore
import be.npmiddenkust.athena.data.SurveyStationEntity
import be.npmiddenkust.athena.data.FieldSurveyVisitStore
import be.npmiddenkust.athena.data.WeatherService
import be.npmiddenkust.athena.data.WeatherSnapshot
import be.npmiddenkust.athena.databinding.FragmentMapBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputLayout
import mil.nga.grid.features.Point
import mil.nga.mgrs.MGRS
import mil.nga.mgrs.utm.UTM
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.roundToInt

class MapFragment : Fragment() {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private var locationOverlay: MyLocationNewOverlay? = null
    private var mapEventsOverlay: MapEventsOverlay? = null
    private val utmGridOverlay = UtmGridCanvasOverlay()
    private val completedQuadrantsOverlay = CompletedQuadrantsOverlay()
    private val assignedQuadrantPointsOverlay = AssignedQuadrantPointsOverlay()
    private val quadrantLabelsOverlay = QuadrantLabelsOverlay()
    private val protocolDistanceRingsOverlay = ProtocolDistanceRingsOverlay()
    private val observationConnectionsOverlay = ObservationConnectionsOverlay()
    private val quadrantGeometryCache = HashMap<String, List<List<GeoPoint>>>()
    private var currentDisplayedUtmCode: String = ""
    private val observationMarkers = mutableMapOf<String, org.osmdroid.views.overlay.Marker>()
    private val observationConnections = LinkedHashMap<String, ObservationConnection>()
    private var cachedLocationMarkerDrawable: BitmapDrawable? = null
    private var cachedSubGridDashEffect: DashPathEffect? = null
    private var gridJob: Job? = null
    private var lastGridRequestKey: GridRequestKey? = null
    private var loadedObservations: List<ObservationEntity> = emptyList()
    private var loadedSimultaneousLinks: List<SimultaneousLinkEntity> = emptyList()
    private var allStationVisits: List<StationVisitEntity> = emptyList()
    private var lastLoadedDataVersion: Long = -1L
    private var assignedBlocks: List<UtmUtil.AssignedBlock> = emptyList()
    private var pendingLocationPick: PendingObservationDraft? = null
    private var activeOwlPickRequest: ProtocolOwlPickRequest? = null
    private var simultaneousPlacementSession: SimultaneousPlacementSession? = null
    private val simultaneousPreviewMarkers = mutableListOf<org.osmdroid.views.overlay.Marker>()
    private var isProtocolOverlayCollapsed: Boolean = false
    private var trackedProtocolStartedAtMillis: Long = 0L
    private var lastObservedProtocolPhase: ProtocolPhase = ProtocolPhase.IDLE
    private var protocolSessionObservationCount: Int = 0
    private var protocolSessionInitialTriggerUsed: Boolean = false
    private var stationVisitRecordedForSessionMillis: Long = 0L
    private var pendingProtocolStart: PendingProtocolStart? = null
    private var pendingLaunchMode: String? = null
    private var pendingAutoStartProtocolOnFirstGpsFix: Boolean = false
    private var isStartingProtocol: Boolean = false
    private var isResolvingProtocolStation: Boolean = false
    private var notificationPermissionRequestedThisSession: Boolean = false

    private var showSubGrid500m: Boolean = true
    private var isOverviewMode: Boolean = false
    private var mapThemeMode: NightVisionHelper.MapThemeMode = NightVisionHelper.MapThemeMode.DAY
    private var isSatelliteMode: Boolean = false
    private var isSyncingThemeChips: Boolean = false
    private val isDayMode: Boolean
        get() = mapThemeMode == NightVisionHelper.MapThemeMode.DAY
    private val isRedLightMode: Boolean
        get() = mapThemeMode == NightVisionHelper.MapThemeMode.RED_LIGHT && !isSatelliteMode
    private var lastCenter: GeoPoint = GeoPoint(51.238, 2.976)
    private var fieldMapCenter: GeoPoint = GeoPoint(51.238, 2.976)

    private data class PendingObservationDraft(
        val observation: ObservationEntity,
        val surveyYear: Int,
        val surveyDate: String,
        val stationUtmCode: String,
        val stationQuadrant: String = "",
        val stationLatitude: Double,
        val stationLongitude: Double,
        val protocolStartedAtMillis: Long,
        val isProtocolObservation: Boolean,
        val recentNightObservations: List<ObservationEntity> = emptyList(),
        val existingRoundDatesByRound: Map<Int, List<String>> = emptyMap(),
        val stationVisitId: String = ""
    )

    private data class CompletedQuadrantPolygon(
        val utmCode: String,
        val quadrant: Int,
        val roundNumber: Int,
        val surveyDate: String,
        val corners: List<GeoPoint>
    )

    private data class SimultaneousPlacementSession(
        val stationPoint: GeoPoint,
        val stationUtmCode: String,
        val stationQuadrant: String,
        val stationVisitId: String,
        val surveyYear: Int,
        val surveyDate: String,
        val protocolStartedAtMillis: Long,
        val isProtocolObservation: Boolean,
        val totalExpectedCount: Int,
        val templateObservation: ObservationEntity,
        val placedObservations: MutableList<ObservationEntity>
    )

    private data class ProtocolOwlPickRequest(
        val stationLatitude: Double,
        val stationLongitude: Double,
        val stationUtmCode: String,
        val stationQuadrant: String,
        val protocolStartedAtMillis: Long,
        val observedAtMillis: Long,
        val triggerPhase: String,
        val responseLatencySeconds: Int,
        val species: String,
        val note: String,
        val isProtocolObservation: Boolean,
        val stationVisitId: String = ""
    )

    private data class PendingProtocolStart(
        val latitude: Double,
        val longitude: Double,
        val utmCode: String,
        val quadrant: String
    )

    private data class ResolvedObservationStation(
        val point: GeoPoint,
        val utmCode: String,
        val quadrant: String,
        val stationVisitId: String,
        val isFromActiveProtocol: Boolean
    )

    private val observationManagerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && _binding != null) {
            loadRoomObservations()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        val pending = pendingProtocolStart
        pendingProtocolStart = null
        if (pending != null && _binding != null) {
            launchProtocolAudioService(pending)
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            enableMyLocation()
            if (pendingAutoStartProtocolOnFirstGpsFix) {
                attachFirstGpsFixAutoStartIfNeeded()
            }
        } else {
            pendingAutoStartProtocolOnFirstGpsFix = false
            updateGpsWaitBannerUi()
            binding.tvGpsStatus.setText(R.string.map_location_denied)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val appContext = requireContext().applicationContext
        OfflineMapCacheManager.applyConfigurationDefaults(appContext)
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            OfflineMapCacheManager.configure(appContext)
        }
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val map = binding.mapView
        map.setMultiTouchControls(true)

        cachedSubGridDashEffect = resolveSubGridLineEffect(getString(R.string.map_subgrid_500m_line_style))
        mapThemeMode = NightVisionHelper.resolveActiveMode(requireContext())
        syncThemeChips()
        applyMapTheme()
        // Startpositie: Bredene (UTM DS9876)
        map.controller.setZoom(14.0)
        map.controller.setCenter(lastCenter)

        mapEventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p == null) return false
                simultaneousPlacementSession?.let { session ->
                    handleSimultaneousPlacementTap(session, p)
                    return true
                }
                activeOwlPickRequest?.let { pickRequest ->
                    activeOwlPickRequest = null
                    updatePickBannerUi()
                    openPickedProtocolObservationDialog(pickRequest, p)
                    return true
                }
                pendingLocationPick?.let { pending ->
                    pendingLocationPick = null
                    setObservationTarget(pending.observation, p)
                    showFieldObservationDialog(pending)
                    return true
                }
                if (isOverviewMode) return true
                observationAtTap(p)?.let {
                    showObservationActions(it)
                    return true
                }
                updateUtmLabel(p)
                showManualObservationDialog(p)
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        map.overlays.add(utmGridOverlay)
        map.overlays.add(completedQuadrantsOverlay)
        map.overlays.add(assignedQuadrantPointsOverlay)
        map.overlays.add(quadrantLabelsOverlay)
        map.overlays.add(protocolDistanceRingsOverlay)
        map.overlays.add(observationConnectionsOverlay)
        map.post {
            if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                val center = map.mapCenter
                drawUtmGridAround(GeoPoint(center.latitude, center.longitude))
            }
        }

        binding.chipGrid500m.setOnCheckedChangeListener { _, isChecked ->
            showSubGrid500m = isChecked
            utmGridOverlay.setShowSubGrid500m(isChecked)
            quadrantLabelsOverlay.setShowQuadrantLabels(isChecked)
            quadrantLabelsOverlay.isEnabled = true
            if (isChecked) {
                drawUtmGridAround(lastCenter)
                binding.mapView.invalidate()
            } else {
                binding.mapView.invalidate()
            }
        }

        binding.btnCompassHelp.setOnClickListener { showCompassCalibrationHelp() }
        binding.btnVoiceHelp.setOnClickListener { showVoiceInputHelp() }

        binding.chipDayMode.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingThemeChips) return@setOnCheckedChangeListener
            val targetMode = if (isChecked) {
                NightVisionHelper.MapThemeMode.DAY
            } else {
                NightVisionHelper.MapThemeMode.DARK
            }
            mapThemeMode = targetMode
            isSatelliteMode = false
            NightVisionHelper.setUserSelectedMode(requireContext(), targetMode)
            syncThemeChips()
            applyMapTheme()
            refreshObserverMarkerIcon()
            drawUtmGridAround(lastCenter)
        }

        binding.chipRedLight.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingThemeChips) return@setOnCheckedChangeListener
            val targetMode = if (isChecked) {
                NightVisionHelper.MapThemeMode.RED_LIGHT
            } else {
                NightVisionHelper.resolveModeAfterDisablingRedLight(requireContext())
            }
            mapThemeMode = targetMode
            if (isChecked) {
                isSatelliteMode = false
            }
            NightVisionHelper.setUserSelectedMode(requireContext(), targetMode)
            syncThemeChips()
            applyMapTheme()
            refreshObserverMarkerIcon()
            drawUtmGridAround(lastCenter)
        }

        binding.chipSatellite.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingThemeChips) return@setOnCheckedChangeListener
            if (isSatelliteMode == isChecked) return@setOnCheckedChangeListener
            isSatelliteMode = isChecked
            if (isChecked && mapThemeMode == NightVisionHelper.MapThemeMode.RED_LIGHT) {
                mapThemeMode = NightVisionHelper.resolveModeAfterDisablingRedLight(requireContext())
                NightVisionHelper.setUserSelectedMode(requireContext(), mapThemeMode)
            }
            syncThemeChips()
            applyMapTheme()
            refreshObserverMarkerIcon()
            drawUtmGridAround(lastCenter)
        }

        map.addMapListener(DelayedMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                val center = map.mapCenter
                drawUtmGridAround(GeoPoint(center.latitude, center.longitude))
                return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean {
                val center = map.mapCenter
                drawUtmGridAround(GeoPoint(center.latitude, center.longitude))
                return false
            }
        }, 200))

        binding.btnCenterGps.setOnClickListener {
            val activeState = ProtocolSessionController.state.value
            val target = if (activeState.phase.isActive &&
                hasValidStationCoordinates(activeState.stationLatitude, activeState.stationLongitude)
            ) {
                GeoPoint(activeState.stationLatitude, activeState.stationLongitude)
            } else {
                locationOverlay?.myLocation
            }
            if (target != null) {
                map.controller.animateTo(target)
                drawUtmGridAround(target)
            } else {
                requestLocationPermissionIfNeeded()
            }
        }

        binding.btnVoice.setOnClickListener { startVoiceInput() }
        binding.protocolOverlay.btnProtocolVoice.setOnClickListener { startVoiceInput() }
        binding.protocolOverlay.btnProtocolVoiceHelp.setOnClickListener { showVoiceInputHelp() }
        updateFieldworkControlsVisibility()
        binding.btnStartProtocol.setOnClickListener {
            requestStartProtocolFromStartScreen()
        }
        binding.btnCancelGpsWaitProtocol.setOnClickListener {
            pendingAutoStartProtocolOnFirstGpsFix = false
            updateGpsWaitBannerUi()
        }
        binding.chipOverview.setOnCheckedChangeListener { _, enabled ->
            isOverviewMode = enabled
            if (enabled && simultaneousPlacementSession != null) {
                clearSimultaneousPlacementSession(showCancelledToast = false)
            }
            if (enabled && pendingAutoStartProtocolOnFirstGpsFix) {
                pendingAutoStartProtocolOnFirstGpsFix = false
            }
            val voiceVisibility = if (enabled) View.GONE else View.VISIBLE
            binding.btnVoice.visibility = voiceVisibility
            binding.btnVoiceHelp.visibility = voiceVisibility
            updateFieldworkControlsVisibility()
            binding.chipOverview.setText(if (enabled) R.string.map_mode_overview else R.string.map_mode_fieldwork)
            locationOverlay?.isEnabled = !enabled
            headingOverlay?.isEnabled = !enabled
            if (enabled) {
                pauseLocationAndCompass()
            } else {
                resumeLocationAndCompassIfAllowed()
            }
            updateMapOrientation()
            if (enabled) {
                refreshStationStatusOverlay()
                fitOverviewToObservations(loadedObservations)
            } else {
                refreshStationStatusOverlay()
                map.controller.setCenter(fieldMapCenter)
                map.controller.setZoom(14.0)
                drawUtmGridAround(fieldMapCenter)
            }
        }
        loadRoomObservations()
        setupProtocolOverlayControls()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                ProtocolSessionController.state.collect { state ->
                    onProtocolStateChanged(state)
                }
            }
        }

        val initialLaunchMode = pendingLaunchMode
        pendingLaunchMode = null
        if (initialLaunchMode != null) {
            consumeLaunchMode(initialLaunchMode)
        } else {
            requestLocationPermissionIfNeeded()
        }
        bringMapEventsOverlayToFront()
    }

    private enum class AsrChipState { IDLE, LISTENING, PARSING }

    private var defaultVoiceChipBg: ColorStateList? = null
    private var defaultVoiceChipStroke: ColorStateList? = null
    private var defaultVoiceChipText: ColorStateList? = null

    private var currentHeading = 0f
    private var frozenVoiceHeading: Float? = null
    private var voiceBeginningHeadingUpdated: Boolean = false
    private var voiceProtocolSnapshot: ProtocolUiState? = null
    private var voiceCaptureTimestampMillis: Long = 0L
    private var recognizer: android.speech.SpeechRecognizer? = null

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceInput()
        else android.widget.Toast.makeText(requireContext(), getString(R.string.map_mic_denied), android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun updateVoiceChipState(state: AsrChipState) {
        val currentBinding = _binding ?: return
        val tintColor = when (state) {
            AsrChipState.LISTENING -> Color.parseColor("#4CAF50")
            AsrChipState.PARSING -> ContextCompat.getColor(requireContext(), R.color.vt5_orange)
            AsrChipState.IDLE -> ContextCompat.getColor(requireContext(), R.color.vt5_glass_cyan_bright)
        }
        val tintList = ColorStateList.valueOf(tintColor)
        currentBinding.btnVoice.imageTintList = tintList
        currentBinding.protocolOverlay.btnProtocolVoice.imageTintList = tintList
    }

    private fun resetVoiceCaptureState() {
        frozenVoiceHeading = null
        voiceBeginningHeadingUpdated = false
        voiceProtocolSnapshot = null
        voiceCaptureTimestampMillis = 0L
    }

    private fun vibrateVoiceHeadingLock() {
        val appContext = context?.applicationContext ?: return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Vibrator::class.java)
            } ?: return
            if (!vibrator.hasVibrator()) return
            vibrator.vibrate(
                VibrationEffect.createOneShot(
                    VOICE_HEADING_LOCK_VIBRATION_MS,
                    VibrationEffect.DEFAULT_AMPLITUDE
                )
            )
        } catch (error: SecurityException) {
            android.util.Log.w("MapFragment", "Trilfeedback bij kompas-lock niet toegestaan", error)
        } catch (error: Exception) {
            android.util.Log.w("MapFragment", "Trilfeedback bij kompas-lock mislukt", error)
        }
    }

    private fun normalizeBearingDegrees(degrees: Double): Double =
        ((degrees % 360.0) + 360.0) % 360.0

    private fun startVoiceInput() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(requireContext())) {
            android.widget.Toast.makeText(requireContext(), getString(R.string.map_voice_unavailable), android.widget.Toast.LENGTH_LONG).show()
            return
        }
        resetVoiceCaptureState()
        voiceProtocolSnapshot = ProtocolSessionController.state.value.takeIf { it.phase.isActive }
        voiceCaptureTimestampMillis = System.currentTimeMillis()

        recognizer?.destroy()
        val sr = android.speech.SpeechRecognizer.createSpeechRecognizer(requireContext())
        recognizer = sr
        sr.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                frozenVoiceHeading = currentHeading
                voiceBeginningHeadingUpdated = false
                voiceCaptureTimestampMillis = System.currentTimeMillis()
                ProtocolSessionController.state.value
                    .takeIf { it.phase.isActive }
                    ?.let { voiceProtocolSnapshot = it }
                vibrateVoiceHeadingLock()
                updateVoiceChipState(AsrChipState.LISTENING)
            }
            override fun onBeginningOfSpeech() {
                if (!voiceBeginningHeadingUpdated) {
                    frozenVoiceHeading = currentHeading
                    voiceBeginningHeadingUpdated = true
                }
            }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                updateVoiceChipState(AsrChipState.PARSING)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onError(error: Int) {
                resetVoiceCaptureState()
                updateVoiceChipState(AsrChipState.IDLE)
                if (_binding != null) {
                    android.widget.Toast.makeText(
                        requireContext(),
                        getString(R.string.map_voice_nothing_heard),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onResults(results: Bundle?) {
                updateVoiceChipState(AsrChipState.PARSING)
                val list = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                handleVoiceCommand(list.orEmpty())
                resetVoiceCaptureState()
                updateVoiceChipState(AsrChipState.IDLE)
            }
        })
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "nl-BE")
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "nl-BE")
            putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        sr.startListening(intent)
    }

    // Ondersteunt soepele NL-uitspraken zoals "Steenuil 80 meter", "Bosuil op 150 meter",
    // "Steenuil noordoost 200 meter", telwoorden ("tachtig") en gedeeltelijke herkenning.
    private fun handleVoiceCommand(candidates: List<String>) {
        val defaultSpecies = activeOwlPickRequest?.species?.takeIf { it.isNotBlank() }
            ?: getString(R.string.species_little_owl)
        val parsed = VoiceObservationParser.parse(candidates, defaultSpecies = defaultSpecies)
        if (parsed != null) {
            placeTargetMarker(parsed)
            return
        }
        resetVoiceCaptureState()
        if (_binding != null) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_voice_not_understood, candidates.firstOrNull().orEmpty()),
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun placeTargetMarker(parsed: ParsedVoiceObservation) {
        val headingToUse = normalizeBearingDegrees(
            parsed.explicitBearingDegrees
                ?: frozenVoiceHeading?.toDouble()
                ?: currentHeading.toDouble()
        )
        val capturedProtocolState = voiceProtocolSnapshot
        val capturedAtMillis = voiceCaptureTimestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        resetVoiceCaptureState()

        val observer = locationOverlay?.myLocation
        val pickRequest = activeOwlPickRequest
        val liveProtocolState = ProtocolSessionController.state.value
        val effectiveProtocolState = when {
            liveProtocolState.phase.isActive -> liveProtocolState
            capturedProtocolState != null &&
                capturedProtocolState.phase.isActive &&
                (liveProtocolState.protocolStartedAtMillis == 0L ||
                    liveProtocolState.protocolStartedAtMillis == capturedProtocolState.protocolStartedAtMillis) ->
                capturedProtocolState
            else -> liveProtocolState
        }

        val resolvedStandaloneStation = resolveAnchoredObservationStation(observer)
        val referenceObserver =
            pickRequest?.takeIf { hasValidStationCoordinates(it.stationLatitude, it.stationLongitude) }
                ?.let { GeoPoint(it.stationLatitude, it.stationLongitude) }
                ?: effectiveProtocolState.takeIf {
                    it.phase.isActive && hasValidStationCoordinates(it.stationLatitude, it.stationLongitude)
                }?.let { GeoPoint(it.stationLatitude, it.stationLongitude) }
                ?: resolvedStandaloneStation?.point
                ?: observer
        if (referenceObserver == null) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_no_gps_yet),
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }
        val target = parsed.distanceMeters?.let { distanceM ->
            referenceObserver.destinationPoint(distanceM, headingToUse)
        }
        val stationCell = UtmUtil.cellFor(referenceObserver.latitude, referenceObserver.longitude)
        if (stationCell == null) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_station_utm_unknown),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        val coordinateSource = if (target != null) "VOICE_ESTIMATED" else "VOICE_PARTIAL"
        val resolvedBehavior = parsed.behaviorHint ?: ObservationEditorDialog.BEHAVIOR_TERRITORIAL_CALL
        val resolvedObservationType = if (resolvedBehavior == ObservationEditorDialog.BEHAVIOR_SIGHT) {
            "Zicht"
        } else {
            "Roepend"
        }
        val resolvedIndividualCount = if (resolvedBehavior == ObservationEditorDialog.BEHAVIOR_DUET_PAIR) 2 else 1

        if (pickRequest != null) {
            activeOwlPickRequest = null
            updatePickBannerUi()
            createFieldObservationDraft(
                target = target,
                observer = GeoPoint(pickRequest.stationLatitude, pickRequest.stationLongitude),
                observedAtMillis = pickRequest.observedAtMillis,
                protocolStartedAtMillis = pickRequest.protocolStartedAtMillis,
                stationUtmCode = pickRequest.stationUtmCode.ifBlank { stationCell.hok },
                transcript = parsed.rawTranscript,
                coordinateSource = coordinateSource,
                species = parsed.species,
                headingDegrees = headingToUse,
                distanceMeters = parsed.distanceMeters,
                triggerPhase = pickRequest.triggerPhase,
                responseLatencySeconds = pickRequest.responseLatencySeconds,
                isProtocolObservation = pickRequest.isProtocolObservation,
                behaviorType = resolvedBehavior,
                observationType = resolvedObservationType,
                individualCount = resolvedIndividualCount,
                simultaneous = parsed.isSimultaneousHint,
                stationVisitId = pickRequest.stationVisitId
            )
            return
        }

        if (effectiveProtocolState.phase.isActive) {
            val triggerPhase = resolveTriggerPhaseForVoice(effectiveProtocolState)
            val latencySeconds = resolveLatencySecondsForVoice(
                state = effectiveProtocolState,
                triggerPhase = triggerPhase,
                observedAtMillis = capturedAtMillis
            )
            if (liveProtocolState.phase.isPrePostListenActive) {
                protocolSessionInitialTriggerUsed = true
                ProtocolSessionController.emergencyStopAndPostListen(requireContext())
            }
            val stationPoint = if (effectiveProtocolState.stationUtmCode.isNotBlank()) {
                GeoPoint(effectiveProtocolState.stationLatitude, effectiveProtocolState.stationLongitude)
            } else {
                referenceObserver
            }
            createFieldObservationDraft(
                target = target,
                observer = stationPoint,
                observedAtMillis = capturedAtMillis,
                protocolStartedAtMillis = effectiveProtocolState.protocolStartedAtMillis.takeIf { it > 0L }
                    ?: capturedAtMillis,
                stationUtmCode = effectiveProtocolState.stationUtmCode.ifBlank { stationCell.hok },
                transcript = parsed.rawTranscript,
                coordinateSource = coordinateSource,
                species = parsed.species,
                headingDegrees = headingToUse,
                distanceMeters = parsed.distanceMeters,
                triggerPhase = triggerPhase,
                responseLatencySeconds = latencySeconds,
                isProtocolObservation = true,
                behaviorType = resolvedBehavior,
                observationType = resolvedObservationType,
                individualCount = resolvedIndividualCount,
                simultaneous = parsed.isSimultaneousHint,
                stationVisitId = effectiveProtocolState.stationVisitId
            )
            return
        }

        createFieldObservationDraft(
            target = target,
            observer = referenceObserver,
            observedAtMillis = capturedAtMillis,
            protocolStartedAtMillis = capturedAtMillis,
            stationUtmCode = resolvedStandaloneStation?.utmCode?.ifBlank { stationCell.hok } ?: stationCell.hok,
            transcript = parsed.rawTranscript,
            coordinateSource = coordinateSource,
            species = parsed.species,
            headingDegrees = headingToUse,
            distanceMeters = parsed.distanceMeters,
            behaviorType = resolvedBehavior,
            observationType = resolvedObservationType,
            individualCount = resolvedIndividualCount,
            simultaneous = parsed.isSimultaneousHint,
            stationVisitId = resolvedStandaloneStation?.stationVisitId.orEmpty()
        )
    }

    private fun resolveAnchoredObservationStation(
        gpsPoint: GeoPoint?
    ): ResolvedObservationStation? {
        val activeProtocol = ProtocolSessionController.state.value
        if (activeProtocol.phase.isActive &&
            hasValidStationCoordinates(activeProtocol.stationLatitude, activeProtocol.stationLongitude)
        ) {
            val cell = UtmUtil.cellFor(activeProtocol.stationLatitude, activeProtocol.stationLongitude)
            return ResolvedObservationStation(
                point = GeoPoint(activeProtocol.stationLatitude, activeProtocol.stationLongitude),
                utmCode = activeProtocol.stationUtmCode.ifBlank { cell?.hok.orEmpty() },
                quadrant = activeProtocol.stationQuadrant.ifBlank { cell?.kwadrant.orEmpty() },
                stationVisitId = activeProtocol.stationVisitId,
                isFromActiveProtocol = true
            )
        }
        val live = gpsPoint?.takeIf { hasValidStationCoordinates(it.latitude, it.longitude) }
            ?: return null
        val snapped = StationAnchorResolver.buildIndex(allStationVisits, loadedObservations)
            .snapStation(live.latitude, live.longitude)
        if (snapped != null) {
            val cell = UtmUtil.cellFor(snapped.latitude, snapped.longitude)
            return ResolvedObservationStation(
                point = GeoPoint(snapped.latitude, snapped.longitude),
                utmCode = snapped.utmCode.ifBlank { cell?.hok.orEmpty() },
                quadrant = snapped.quadrant.ifBlank { cell?.kwadrant.orEmpty() },
                stationVisitId = "",
                isFromActiveProtocol = false
            )
        }
        val cell = UtmUtil.cellFor(live.latitude, live.longitude)
        return ResolvedObservationStation(
            point = live,
            utmCode = cell?.hok.orEmpty(),
            quadrant = cell?.kwadrant.orEmpty(),
            stationVisitId = "",
            isFromActiveProtocol = false
        )
    }

    private fun resolveTriggerPhaseForVoice(state: ProtocolUiState): String = when (state.phase) {
        ProtocolPhase.READY -> ProtocolSessionController.TRIGGER_SPONTANEOUS
        ProtocolPhase.PLAYBACK,
        ProtocolPhase.PAUSED -> ProtocolSessionController.TRIGGER_PLAYBACK
        ProtocolPhase.POST_LISTEN ->
            if (protocolSessionObservationCount == 0 && state.lastTriggerPhase.isNotBlank()) {
                state.lastTriggerPhase
            } else {
                ProtocolSessionController.TRIGGER_POST_LISTEN
            }
        else -> ""
    }

    private fun resolveLatencySecondsForVoice(
        state: ProtocolUiState,
        triggerPhase: String,
        observedAtMillis: Long
    ): Int {
        if (triggerPhase == ProtocolSessionController.TRIGGER_SPONTANEOUS) {
            return -1
        }
        if (state.phase == ProtocolPhase.POST_LISTEN &&
            protocolSessionObservationCount == 0 &&
            state.lastLatencySeconds >= 0
        ) {
            return state.lastLatencySeconds
        }
        return if (state.playbackStartedAtMillis > 0L) {
            ((observedAtMillis - state.playbackStartedAtMillis) / 1_000L).toInt().coerceAtLeast(0)
        } else {
            -1
        }
    }

    private fun setupProtocolOverlayControls() {
        val overlay = binding.protocolOverlay
        overlay.btnProtocolToggleCollapse.setOnClickListener {
            isProtocolOverlayCollapsed = !isProtocolOverlayCollapsed
            renderProtocolOverlay(ProtocolSessionController.state.value)
        }
        overlay.btnProtocolQuickPick.setOnClickListener {
            val state = ProtocolSessionController.state.value
            if (!state.phase.isActive) return@setOnClickListener
            if (state.phase == ProtocolPhase.PLAYBACK) {
                ProtocolSessionController.pausePlayback(requireContext())
            }
            val updatedState = ProtocolSessionController.state.value
            enterProtocolOwlPickMode(
                state = updatedState,
                isExtra = true,
                species = getString(R.string.species_little_owl),
                isProtocolObservation = true
            )
        }
        overlay.btnProtocolStart.setOnClickListener {
            val state = ProtocolSessionController.state.value
            if (state.phase == ProtocolPhase.READY || state.phase == ProtocolPhase.PAUSED) {
                ProtocolSessionController.playOrResumePlayback(requireContext())
            }
        }
        overlay.btnProtocolPause.setOnClickListener {
            val state = ProtocolSessionController.state.value
            if (state.phase == ProtocolPhase.PLAYBACK) {
                ProtocolSessionController.pausePlayback(requireContext())
                showProtocolInfoPopup(
                    titleRes = R.string.protocol_pause_popup_title,
                    messageRes = R.string.protocol_pause_popup_message
                )
            }
        }
        overlay.btnProtocolStop.setOnClickListener {
            val state = ProtocolSessionController.state.value
            if (state.phase.isPrePostListenActive) {
                ProtocolSessionController.stopPlaybackAndPostListen(requireContext())
                showProtocolInfoPopup(
                    titleRes = R.string.protocol_stop_popup_title,
                    messageRes = R.string.protocol_stop_popup_message
                )
            }
        }
        overlay.btnProtocolCancelReady.setOnClickListener {
            val state = ProtocolSessionController.state.value
            if (state.phase == ProtocolPhase.READY) {
                if (state.stationVisitId.isNotBlank() && protocolSessionObservationCount == 0) {
                    deleteStationVisitIfEmptyAsync(state.stationVisitId)
                }
                activeOwlPickRequest = null
                updatePickBannerUi()
                ProtocolSessionController.cancelProtocol(requireContext())
            }
        }
        overlay.btnProtocolTawnyOwl.setOnClickListener {
            val state = ProtocolSessionController.state.value
            if (state.phase.isActive) {
                ProtocolSessionController.abortForTawnyOwl(requireContext())
            }
        }
        overlay.chipProtocolDayMode.setOnClickListener {
            if (isSyncingThemeChips) return@setOnClickListener
            mapThemeMode = NightVisionHelper.MapThemeMode.DAY
            isSatelliteMode = false
            syncThemeChips()
            applyMapTheme()
            refreshObserverMarkerIcon()
            drawUtmGridAround(lastCenter)
        }
        overlay.chipProtocolNightMode.setOnClickListener {
            if (isSyncingThemeChips) return@setOnClickListener
            mapThemeMode = NightVisionHelper.MapThemeMode.DARK
            isSatelliteMode = false
            syncThemeChips()
            applyMapTheme()
            refreshObserverMarkerIcon()
            drawUtmGridAround(lastCenter)
        }
        overlay.btnProtocolAddObservation.setOnClickListener {
            val state = ProtocolSessionController.state.value
            if (state.phase == ProtocolPhase.POST_LISTEN) {
                enterProtocolOwlPickMode(
                    state = state,
                    isExtra = true,
                    species = getString(R.string.species_little_owl),
                    isProtocolObservation = true
                )
            }
        }
        overlay.btnProtocolFinishStation.setOnClickListener {
            val state = ProtocolSessionController.state.value
            if (state.phase.isActive) {
                ProtocolSessionController.finishEarly(requireContext())
            }
        }
        overlay.btnProtocolSaveNull.setOnClickListener {
            val state = ProtocolSessionController.state.value
            saveNullStationVisitAndClose(state)
        }
        overlay.btnProtocolRegisterTawnyOwl.setOnClickListener {
            val state = ProtocolSessionController.state.value
            enterProtocolOwlPickMode(
                state = state,
                isExtra = true,
                species = getString(R.string.obs_editor_species_tawny_owl),
                isProtocolObservation = false
            )
        }
        overlay.btnProtocolClose.setOnClickListener {
            val state = ProtocolSessionController.state.value
            val hasUnsavedInProgressStation = state.stationVisitId.isNotBlank() &&
                protocolSessionObservationCount == 0 &&
                (state.protocolStartedAtMillis == 0L ||
                    stationVisitRecordedForSessionMillis != state.protocolStartedAtMillis)
            if (hasUnsavedInProgressStation && state.phase == ProtocolPhase.COMPLETED) {
                AlertDialog.Builder(requireContext())
                    .setTitle(R.string.map_protocol_discard_title)
                    .setMessage(R.string.map_protocol_discard_message)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.map_protocol_discard_confirm) { _, _ ->
                        deleteStationVisitIfEmptyAsync(state.stationVisitId)
                        activeOwlPickRequest = null
                        updatePickBannerUi()
                        ProtocolSessionController.resetToIdle()
                    }
                    .show()
                return@setOnClickListener
            }
            if (hasUnsavedInProgressStation && state.phase == ProtocolPhase.ERROR) {
                deleteStationVisitIfEmptyAsync(state.stationVisitId)
            }
            activeOwlPickRequest = null
            updatePickBannerUi()
            ProtocolSessionController.resetToIdle()
        }
        overlay.btnProtocolPickUndo.setOnClickListener {
            val session = simultaneousPlacementSession ?: return@setOnClickListener
            if (session.placedObservations.size >= 2) {
                val removedNumber = session.placedObservations.size
                session.placedObservations.removeAt(session.placedObservations.lastIndex)
                refreshSimultaneousSessionPreview()
                updatePickBannerUi()
                android.widget.Toast.makeText(
                    requireContext(),
                    getString(R.string.simultaneous_pick_undone_toast, removedNumber),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
        overlay.btnProtocolPickCancel.setOnClickListener {
            if (simultaneousPlacementSession != null) {
                clearSimultaneousPlacementSession(showCancelledToast = true)
                return@setOnClickListener
            }
            activeOwlPickRequest = null
            isProtocolOverlayCollapsed = false
            updatePickBannerUi()
            renderProtocolOverlay(ProtocolSessionController.state.value)
        }
    }

    private fun onProtocolStateChanged(state: ProtocolUiState) {
        if (_binding == null) return

        if (state.protocolStartedAtMillis > 0L &&
            state.protocolStartedAtMillis != trackedProtocolStartedAtMillis
        ) {
            trackedProtocolStartedAtMillis = state.protocolStartedAtMillis
            protocolSessionObservationCount = 0
            protocolSessionInitialTriggerUsed = false
            stationVisitRecordedForSessionMillis = 0L
            isProtocolOverlayCollapsed = false
            activeOwlPickRequest = null
            lastObservedProtocolPhase = ProtocolPhase.IDLE
            // In het Protocolscherm altijd starten in dagweergave als default
            mapThemeMode = NightVisionHelper.MapThemeMode.DAY
            isSatelliteMode = false
            syncThemeChips()
            applyMapTheme()
            refreshObserverMarkerIcon()
            drawUtmGridAround(lastCenter)
        }

        // Na Noodstop of Reeds roepend: direct naar 5 min POST_LISTEN + uillocatie-prikmodus
        if (state.phase == ProtocolPhase.POST_LISTEN &&
            state.lastTriggerPhase.isNotBlank() &&
            !protocolSessionInitialTriggerUsed &&
            protocolSessionObservationCount == 0 &&
            activeOwlPickRequest == null
        ) {
            protocolSessionInitialTriggerUsed = true
            enterProtocolOwlPickMode(
                state = state,
                isExtra = false,
                species = getString(R.string.species_little_owl),
                isProtocolObservation = true
            )
        }

        // Bosuil-stop: automatisch StationVisitEntity (ABORTED_TAWNY_OWL) opslaan + navigatie doorschuiven
        if (state.phase == ProtocolPhase.ABORTED_TAWNY_OWL) {
            if (lastObservedProtocolPhase != ProtocolPhase.ABORTED_TAWNY_OWL) {
                isProtocolOverlayCollapsed = false
                if (activeOwlPickRequest?.species != getString(R.string.obs_editor_species_tawny_owl)) {
                    activeOwlPickRequest = null
                }
            }
            if (state.protocolStartedAtMillis > 0L &&
                stationVisitRecordedForSessionMillis != state.protocolStartedAtMillis &&
                state.stationUtmCode.isNotBlank()
            ) {
                stationVisitRecordedForSessionMillis = state.protocolStartedAtMillis
                val existingRound = resolveProtocolSessionRound(state)
                val saveTawnyAbort: (Int) -> Unit = { chosenRound ->
                    recordStationVisitAsync(
                        state = state,
                        outcome = StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL,
                        notes = getString(R.string.protocol_status_aborted_tawny_owl),
                        roundNumber = chosenRound,
                        closeProtocolAfterSave = false,
                        toastOnSuccess = { visit ->
                            getString(
                                R.string.protocol_tawny_owl_visit_saved_toast,
                                visit.utmCode,
                                visit.quadrant
                            )
                        }
                    )
                }
                if (existingRound in 1..3) {
                    saveTawnyAbort(existingRound)
                } else {
                    val refMillis = state.protocolStartedAtMillis.takeIf { it > 0L }
                        ?: System.currentTimeMillis()
                    showSelectRoundDialog(
                        title = getString(R.string.round_select_dialog_title),
                        subtitle = getString(
                            R.string.round_select_dialog_tawny_subtitle,
                            state.stationUtmCode,
                            state.stationQuadrant.ifBlank { "-" }
                        ),
                        utmCode = state.stationUtmCode,
                        surveyYear = SurveyNightClock.surveyNightYear(refMillis),
                        surveyDate = SurveyNightClock.surveyNightDate(refMillis),
                        excludeStationVisitId = state.stationVisitId.takeIf(String::isNotBlank),
                        onRoundSelected = saveTawnyAbort
                    )
                }
            }
        }

        // Voltooid met reeds opgeslagen waarneming(en): leg standplaatsbezoek (OBSERVATION) vast
        if (state.phase == ProtocolPhase.COMPLETED) {
            if (lastObservedProtocolPhase != ProtocolPhase.COMPLETED) {
                isProtocolOverlayCollapsed = false
                activeOwlPickRequest = null
            }
            if (protocolSessionObservationCount > 0 &&
                state.protocolStartedAtMillis > 0L &&
                stationVisitRecordedForSessionMillis != state.protocolStartedAtMillis &&
                state.stationUtmCode.isNotBlank()
            ) {
                stationVisitRecordedForSessionMillis = state.protocolStartedAtMillis
                val existingRound = resolveProtocolSessionRound(state)
                val saveObservationStation: (Int) -> Unit = { chosenRound ->
                    recordStationVisitAsync(
                        state = state,
                        outcome = StationVisitEntity.OUTCOME_OBSERVATION,
                        notes = "",
                        roundNumber = chosenRound,
                        closeProtocolAfterSave = false
                    )
                }
                if (existingRound in 1..3) {
                    saveObservationStation(existingRound)
                } else {
                    val refMillis = state.protocolStartedAtMillis.takeIf { it > 0L }
                        ?: System.currentTimeMillis()
                    showSelectRoundDialog(
                        title = getString(R.string.round_select_dialog_title),
                        subtitle = getString(
                            R.string.round_select_dialog_station_subtitle,
                            state.stationUtmCode,
                            state.stationQuadrant.ifBlank { "-" }
                        ),
                        utmCode = state.stationUtmCode,
                        surveyYear = SurveyNightClock.surveyNightYear(refMillis),
                        surveyDate = SurveyNightClock.surveyNightDate(refMillis),
                        excludeStationVisitId = state.stationVisitId.takeIf(String::isNotBlank),
                        onRoundSelected = saveObservationStation
                    )
                }
            }
        }

        if (state.phase == ProtocolPhase.IDLE) {
            activeOwlPickRequest = null
            if (simultaneousPlacementSession?.isProtocolObservation == true) {
                clearSimultaneousPlacementSession(showCancelledToast = false)
            }
            isProtocolOverlayCollapsed = false
        }

        if (state.phase.isActive) {
            if (pendingAutoStartProtocolOnFirstGpsFix) {
                pendingAutoStartProtocolOnFirstGpsFix = false
            }
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        syncHeadingOverlayAnchor(state)
        updateDistanceRingsOverlay(state)
        renderProtocolOverlay(state)
        lastObservedProtocolPhase = state.phase
    }

    private fun enterProtocolOwlPickMode(
        state: ProtocolUiState,
        isExtra: Boolean,
        species: String,
        isProtocolObservation: Boolean
    ) {
        val now = System.currentTimeMillis()
        val triggerPhase = if (!isExtra && state.lastTriggerPhase.isNotBlank()) {
            state.lastTriggerPhase
        } else if (state.phase == ProtocolPhase.POST_LISTEN) {
            ProtocolSessionController.TRIGGER_POST_LISTEN
        } else {
            ""
        }
        val latencySeconds = if (!isExtra && state.lastLatencySeconds >= 0) {
            state.lastLatencySeconds
        } else if (isExtra && state.playbackStartedAtMillis > 0L && isProtocolObservation) {
            ((now - state.playbackStartedAtMillis) / 1_000L).toInt().coerceAtLeast(0)
        } else {
            -1
        }
        val note = when {
            species == getString(R.string.obs_editor_species_tawny_owl) ->
                getString(R.string.protocol_status_aborted_tawny_owl)
            triggerPhase == ProtocolSessionController.TRIGGER_SPONTANEOUS ->
                getString(R.string.map_protocol_skipped_note)
            !isExtra ->
                getString(R.string.map_protocol_emergency_note)
            else -> ""
        }
        activeOwlPickRequest = ProtocolOwlPickRequest(
            stationLatitude = state.stationLatitude,
            stationLongitude = state.stationLongitude,
            stationUtmCode = state.stationUtmCode,
            stationQuadrant = state.stationQuadrant,
            protocolStartedAtMillis = state.protocolStartedAtMillis.takeIf { it > 0L } ?: now,
            observedAtMillis = now,
            triggerPhase = triggerPhase,
            responseLatencySeconds = latencySeconds,
            species = species,
            note = note,
            isProtocolObservation = isProtocolObservation,
            stationVisitId = state.stationVisitId
        )
        isProtocolOverlayCollapsed = true
        updateDistanceRingsOverlay(state)
        updatePickBannerUi()
        renderProtocolOverlay(state)
    }

    private fun openPickedProtocolObservationDialog(
        pickRequest: ProtocolOwlPickRequest,
        target: GeoPoint
    ) {
        val station = GeoPoint(pickRequest.stationLatitude, pickRequest.stationLongitude)
        val start = Location("station").apply {
            latitude = station.latitude
            longitude = station.longitude
        }
        val end = Location("owl").apply {
            latitude = target.latitude
            longitude = target.longitude
        }
        val headingDegrees = ((start.bearingTo(end) + 360f) % 360f).toDouble()
        val distanceMeters = start.distanceTo(end).toDouble()

        createFieldObservationDraft(
            target = target,
            observer = station,
            observedAtMillis = pickRequest.observedAtMillis,
            protocolStartedAtMillis = pickRequest.protocolStartedAtMillis,
            stationUtmCode = pickRequest.stationUtmCode,
            transcript = pickRequest.note,
            coordinateSource = "MAP",
            species = pickRequest.species,
            headingDegrees = headingDegrees,
            distanceMeters = distanceMeters,
            triggerPhase = pickRequest.triggerPhase,
            responseLatencySeconds = pickRequest.responseLatencySeconds,
            isProtocolObservation = pickRequest.isProtocolObservation,
            stationVisitId = pickRequest.stationVisitId
        )
    }

    private fun resolveProtocolSessionRound(state: ProtocolUiState): Int {
        if (state.stationVisitId.isNotBlank()) {
            allStationVisits
                .firstOrNull { it.id == state.stationVisitId }
                ?.roundNumber
                ?.takeIf { it in 1..3 }
                ?.let { return it }
        }
        return 0
    }

    private fun showSelectRoundDialog(
        title: String,
        subtitle: String,
        utmCode: String = "",
        surveyYear: Int = SurveyNightClock.surveyNightYear(System.currentTimeMillis()),
        surveyDate: String = SurveyNightClock.surveyNightDate(System.currentTimeMillis()),
        excludeStationVisitId: String? = null,
        onRoundSelected: (Int) -> Unit,
        onCancelled: () -> Unit = {}
    ) {
        val ctx = context ?: return
        val dialog = android.app.Dialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content = layoutInflater.inflate(R.layout.dialog_select_round, null, false)

        val titleView = content.findViewById<android.widget.TextView>(R.id.tv_select_round_title)
        val subtitleView = content.findViewById<android.widget.TextView>(R.id.tv_select_round_subtitle)
        val chipGroup = content.findViewById<ChipGroup>(R.id.cg_select_round)
        val statusIcon = content.findViewById<android.widget.ImageView>(R.id.iv_select_round_status)
        val statusHint = content.findViewById<android.widget.TextView>(R.id.tv_select_round_status_hint)
        val warningView = content.findViewById<android.widget.TextView>(R.id.tv_select_round_warning)
        val cancelButton = content.findViewById<MaterialButton>(R.id.btn_select_round_cancel)
        val confirmButton = content.findViewById<MaterialButton>(R.id.btn_select_round_confirm)

        titleView.text = title
        subtitleView.text = subtitle

        var selectedRound = 0
        var confirmed = false
        var existingRoundDates: Map<Int, List<String>> = emptyMap()

        fun refreshStatus() {
            if (selectedRound in 1..3) {
                statusIcon.setImageResource(R.drawable.ic_round_status_ok)
                statusIcon.contentDescription = getString(R.string.round_status_ok_desc)
                statusHint.text = getString(R.string.round_status_selected_hint_format, selectedRound)
                statusHint.setTextColor(ContextCompat.getColor(ctx, R.color.vt5_green))
                val warningText = FieldSurveyVisitStore.formatOtherNightWarning(
                    context = ctx,
                    utmCode = utmCode,
                    roundNumber = selectedRound,
                    currentSurveyDate = surveyDate,
                    existingRoundDates = existingRoundDates
                )
                if (warningText != null) {
                    warningView.text = warningText
                    warningView.visibility = View.VISIBLE
                } else {
                    warningView.visibility = View.GONE
                }
            } else {
                statusIcon.setImageResource(R.drawable.ic_round_status_missing)
                statusIcon.contentDescription = getString(R.string.round_status_missing_desc)
                statusHint.text = getString(R.string.round_status_missing_hint)
                statusHint.setTextColor(ContextCompat.getColor(ctx, R.color.vt5_red))
                warningView.visibility = View.GONE
            }
        }

        if (utmCode.isNotBlank()) {
            val appContext = ctx.applicationContext
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                val loadedDates = runCatching {
                    FieldSurveyVisitStore.existingRoundDatesForUtm(
                        context = appContext,
                        year = surveyYear,
                        utmCode = utmCode,
                        excludeStationVisitId = excludeStationVisitId
                    )
                }.getOrDefault(emptyMap())
                withContext(Dispatchers.Main) {
                    if (dialog.isShowing) {
                        existingRoundDates = loadedDates
                        refreshStatus()
                    }
                }
            }
        }

        chipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedRound = when (checkedIds.firstOrNull()) {
                R.id.chip_select_round_1 -> 1
                R.id.chip_select_round_2 -> 2
                R.id.chip_select_round_3 -> 3
                else -> 0
            }
            refreshStatus()
        }
        refreshStatus()

        cancelButton.setOnClickListener { dialog.dismiss() }
        confirmButton.setOnClickListener {
            if (selectedRound !in 1..3) {
                refreshStatus()
                statusHint.text = getString(R.string.round_required_error)
                statusHint.setTextColor(ContextCompat.getColor(ctx, R.color.vt5_red))
                android.widget.Toast.makeText(
                    ctx,
                    getString(R.string.round_required_error),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            confirmed = true
            dialog.dismiss()
            onRoundSelected(selectedRound)
        }
        dialog.setOnDismissListener {
            if (!confirmed) onCancelled()
        }

        dialog.setContentView(content)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            val metrics = resources.displayMetrics
            val maxWidth = minOf(
                (metrics.widthPixels * 0.92f).toInt(),
                (440 * metrics.density).toInt()
            )
            setLayout(maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
            NightVisionHelper.applyWindowNightDimming(this, isRedLightMode)
        }
    }

    private fun saveNullStationVisitAndClose(state: ProtocolUiState) {
        if (state.stationUtmCode.isBlank()) {
            ProtocolSessionController.resetToIdle()
            return
        }
        if (state.protocolStartedAtMillis > 0L &&
            stationVisitRecordedForSessionMillis == state.protocolStartedAtMillis
        ) {
            ProtocolSessionController.resetToIdle()
            return
        }
        val persistNullVisit: (Int) -> Unit = { chosenRound ->
            binding.protocolOverlay.btnProtocolSaveNull.isEnabled = false
            stationVisitRecordedForSessionMillis = state.protocolStartedAtMillis
            recordStationVisitAsync(
                state = state,
                outcome = StationVisitEntity.OUTCOME_NO_RESPONSE,
                notes = "",
                roundNumber = chosenRound,
                closeProtocolAfterSave = true,
                toastOnSuccess = { visit ->
                    getString(
                        R.string.protocol_null_saved_toast,
                        visit.utmCode,
                        visit.quadrant,
                        visit.roundNumber
                    )
                }
            )
        }
        val existingRound = resolveProtocolSessionRound(state)
        if (existingRound in 1..3) {
            persistNullVisit(existingRound)
        } else {
            val refMillis = state.protocolStartedAtMillis.takeIf { it > 0L }
                ?: System.currentTimeMillis()
            showSelectRoundDialog(
                title = getString(R.string.round_select_dialog_title),
                subtitle = getString(
                    R.string.round_select_dialog_null_subtitle,
                    state.stationUtmCode,
                    state.stationQuadrant.ifBlank { "-" }
                ),
                utmCode = state.stationUtmCode,
                surveyYear = SurveyNightClock.surveyNightYear(refMillis),
                surveyDate = SurveyNightClock.surveyNightDate(refMillis),
                excludeStationVisitId = state.stationVisitId.takeIf(String::isNotBlank),
                onRoundSelected = persistNullVisit
            )
        }
    }

    private fun recordStationVisitAsync(
        state: ProtocolUiState,
        outcome: String,
        notes: String,
        roundNumber: Int,
        closeProtocolAfterSave: Boolean,
        toastOnSuccess: ((StationVisitEntity) -> String)? = null
    ) {
        val appContext = requireContext().applicationContext
        val startedAt = state.protocolStartedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        val endedAt = System.currentTimeMillis()
        val stationLat = state.stationLatitude
        val stationLon = state.stationLongitude
        val resolvedCell = UtmUtil.cellFor(stationLat, stationLon)
        val utmCode = state.stationUtmCode.ifBlank { resolvedCell?.hok.orEmpty() }
        val quadrant = state.stationQuadrant.ifBlank { resolvedCell?.kwadrant.orEmpty() }
        if (utmCode.isBlank()) {
            if (closeProtocolAfterSave) ProtocolSessionController.resetToIdle()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val weather: WeatherSnapshot? = try {
                    WeatherService.fetchSuspend(appContext, stationLat, stationLon)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w("MapFragment", "YR.no-weer niet beschikbaar voor standplaatsbezoek", error)
                    null
                }
                val savedVisit = withContext(Dispatchers.IO) {
                    if (state.stationVisitId.isNotBlank()) {
                        FieldSurveyVisitStore.finalizeStationVisit(
                            context = appContext,
                            stationVisitId = state.stationVisitId,
                            endedAtMillis = endedAt,
                            playbackDurationSeconds = state.totalPlaybackSecondsElapsed,
                            outcome = outcome,
                            weather = weather,
                            notes = notes,
                            roundNumber = roundNumber
                        )
                    } else {
                        FieldSurveyVisitStore.recordStationVisit(
                            context = appContext,
                            utmCode = utmCode,
                            quadrant = quadrant,
                            latitude = stationLat,
                            longitude = stationLon,
                            startedAtMillis = startedAt,
                            endedAtMillis = endedAt,
                            playbackDurationSeconds = state.totalPlaybackSecondsElapsed,
                            outcome = outcome,
                            roundNumber = roundNumber,
                            weather = weather,
                            notes = notes
                        )
                    }
                }
                ProjectDataJsonStore.syncAsync(appContext)
                if (_binding != null) {
                    allStationVisits = allStationVisits.filterNot { it.id == savedVisit.id } + savedVisit
                    refreshStationStatusOverlay()
                    binding.mapView.invalidate()
                    toastOnSuccess?.invoke(savedVisit)?.let { msg ->
                        android.widget.Toast.makeText(
                            requireContext(),
                            msg,
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                    if (closeProtocolAfterSave) {
                        ProtocolSessionController.resetToIdle()
                    } else {
                        renderProtocolOverlay(ProtocolSessionController.state.value)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("MapFragment", "Standplaatsbezoek opslaan mislukt", error)
                if (stationVisitRecordedForSessionMillis == startedAt) {
                    stationVisitRecordedForSessionMillis = 0L
                }
                if (_binding != null) {
                    binding.protocolOverlay.btnProtocolSaveNull.isEnabled = true
                    android.widget.Toast.makeText(
                        requireContext(),
                        getString(
                            R.string.protocol_station_visit_save_failed,
                            error.message ?: getString(R.string.map_unknown_error)
                        ),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun deleteStationVisitIfEmptyAsync(stationVisitId: String) {
        if (stationVisitId.isBlank()) return
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val deleted = withContext(Dispatchers.IO) {
                    FieldSurveyVisitStore.deleteStationVisitIfEmpty(appContext, stationVisitId)
                }
                if (deleted) {
                    ProjectDataJsonStore.syncAsync(appContext)
                    if (_binding != null) {
                        allStationVisits = allStationVisits.filterNot { it.id == stationVisitId }
                        refreshStationStatusOverlay()
                        binding.mapView.invalidate()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("MapFragment", "Leeg standplaatsbezoek verwijderen mislukt", error)
            }
        }
    }

    private fun updateDistanceRingsOverlay(state: ProtocolUiState) {
        val simSession = simultaneousPlacementSession
        val pick = activeOwlPickRequest
        val ringCenter = when {
            simSession != null && hasValidStationCoordinates(
                simSession.stationPoint.latitude,
                simSession.stationPoint.longitude
            ) -> simSession.stationPoint
            pick != null && pick.stationUtmCode.isNotBlank() ->
                GeoPoint(pick.stationLatitude, pick.stationLongitude)
            state.phase.isActive && state.stationUtmCode.isNotBlank() ->
                GeoPoint(state.stationLatitude, state.stationLongitude)
            else -> null
        }
        protocolDistanceRingsOverlay.setCenter(ringCenter)
        _binding?.mapView?.invalidate()
    }

    private fun updatePickBannerUi() {
        val overlay = _binding?.protocolOverlay ?: return
        val session = simultaneousPlacementSession
        if (session != null) {
            val nextNumber = (session.placedObservations.size + 1).coerceAtMost(session.totalExpectedCount)
            overlay.tvProtocolPickPrompt.text = getString(
                R.string.simultaneous_pick_banner_format,
                nextNumber,
                session.totalExpectedCount
            )
            overlay.btnProtocolPickUndo.visibility =
                if (session.placedObservations.size >= 2) View.VISIBLE else View.GONE
            overlay.layoutProtocolPickBanner.visibility = View.VISIBLE
            return
        }
        overlay.btnProtocolPickUndo.visibility = View.GONE
        val pick = activeOwlPickRequest
        if (pick == null) {
            overlay.layoutProtocolPickBanner.visibility = View.GONE
            return
        }
        val isTawnyOwl = pick.species == getString(R.string.obs_editor_species_tawny_owl)
        overlay.tvProtocolPickPrompt.setText(
            if (isTawnyOwl) R.string.protocol_pick_tawny_owl_banner
            else R.string.protocol_pick_owl_banner
        )
        overlay.layoutProtocolPickBanner.visibility = View.VISIBLE
    }

    private fun renderProtocolOverlay(state: ProtocolUiState) {
        val b = _binding ?: return
        val overlay = b.protocolOverlay
        val showProtocolCard = state.phase != ProtocolPhase.IDLE
        val showPickBannerStandalone = !showProtocolCard &&
            (simultaneousPlacementSession != null || activeOwlPickRequest != null)
        val showRoot = showProtocolCard || showPickBannerStandalone

        overlay.protocolOverlayRoot.visibility = if (showRoot) View.VISIBLE else View.GONE
        overlay.cardProtocolOverlay.visibility = if (showProtocolCard) View.VISIBLE else View.GONE
        b.cardUtmInfo.visibility = if (showRoot) View.GONE else View.VISIBLE
        b.scrollChips.visibility = if (showRoot) View.GONE else View.VISIBLE
        updateFieldworkControlsVisibility()

        if (!showProtocolCard) {
            updatePickBannerUi()
            return
        }

        val stationLabel = if (state.stationQuadrant.isNotBlank()) {
            getString(
                R.string.protocol_overlay_station_quadrant_format,
                state.stationUtmCode,
                state.stationQuadrant
            )
        } else {
            getString(R.string.protocol_overlay_station_only_format, state.stationUtmCode)
        }
        overlay.tvProtocolStationLabel.text = stationLabel
        updateProtocolOverlayQuadrantProgress(state.stationUtmCode)

        val timerText = formatProtocolTimer(state.remainingMillis)
        val timerColor = ContextCompat.getColor(
            requireContext(),
            if (state.phase == ProtocolPhase.PAUSED) R.color.vt5_orange else R.color.vt5_glass_cyan_bright
        )
        overlay.tvProtocolTimer.text = timerText
        overlay.tvProtocolTimer.setTextColor(timerColor)
        overlay.tvProtocolTimerCompact.text = if (state.phase == ProtocolPhase.PAUSED) {
            "⏸ $timerText"
        } else {
            timerText
        }
        overlay.tvProtocolTimerCompact.setTextColor(timerColor)
        overlay.tvProtocolTimerCompact.visibility =
            if (isProtocolOverlayCollapsed && state.phase.isActive) View.VISIBLE else View.GONE

        overlay.btnProtocolQuickPick.visibility =
            if (state.phase.isActive) View.VISIBLE else View.GONE
        overlay.layoutProtocolBody.visibility =
            if (isProtocolOverlayCollapsed) View.GONE else View.VISIBLE
        overlay.btnProtocolToggleCollapse.setText(
            if (isProtocolOverlayCollapsed) R.string.protocol_overlay_expand_icon
            else R.string.protocol_overlay_collapse_icon
        )
        overlay.btnProtocolToggleCollapse.contentDescription = getString(
            if (isProtocolOverlayCollapsed) R.string.protocol_overlay_expand_desc
            else R.string.protocol_overlay_collapse_desc
        )

        overlay.tvProtocolVolumeWarning.visibility =
            if (state.isVolumeZeroWarning && state.phase.isPrePostListenActive) View.VISIBLE else View.GONE

        val (phaseTitle, _) = resolvePhaseTexts(state)
        overlay.tvProtocolPhaseTitle.text = phaseTitle

        overlay.tvProtocolTimer.visibility =
            if (state.phase.isActive) View.VISIBLE else View.GONE
        overlay.tvProtocolSpeakerHint.visibility =
            if (state.phase.isPlayback) View.VISIBLE else View.GONE

        val showPlaybackControls = state.phase.isPrePostListenActive
        overlay.layoutProtocolPlaybackButtons.visibility =
            if (showPlaybackControls) View.VISIBLE else View.GONE
        overlay.layoutProtocolPlaybackControls.visibility =
            if (state.phase.isActive) View.VISIBLE else View.GONE
        if (showPlaybackControls) {
            val canStart = state.phase == ProtocolPhase.READY || state.phase == ProtocolPhase.PAUSED
            val canPause = state.phase == ProtocolPhase.PLAYBACK
            val canStop = state.phase.isPrePostListenActive

            overlay.btnProtocolStart.setText(
                if (state.phase == ProtocolPhase.PAUSED) {
                    R.string.protocol_overlay_btn_resume
                } else {
                    R.string.protocol_overlay_btn_start
                }
            )
            overlay.btnProtocolStart.isEnabled = canStart
            overlay.btnProtocolStart.alpha = if (canStart) 1.0f else 0.42f

            overlay.btnProtocolPause.isEnabled = canPause
            overlay.btnProtocolPause.alpha = if (canPause) 1.0f else 0.42f

            overlay.btnProtocolStop.isEnabled = canStop
            overlay.btnProtocolStop.alpha = if (canStop) 1.0f else 0.42f

            overlay.btnProtocolCancelReady.visibility =
                if (state.phase == ProtocolPhase.READY) View.VISIBLE else View.GONE
        }

        overlay.btnProtocolTawnyOwl.visibility =
            if (state.phase.isActive) View.VISIBLE else View.GONE
        overlay.layoutProtocolPostListenActions.visibility =
            if (state.phase == ProtocolPhase.POST_LISTEN) View.VISIBLE else View.GONE

        val isTerminal = state.phase.isTerminal
        overlay.layoutProtocolTerminalActions.visibility = if (isTerminal) View.VISIBLE else View.GONE
        val nullNotYetSaved = state.phase == ProtocolPhase.COMPLETED &&
            protocolSessionObservationCount == 0 &&
            (state.protocolStartedAtMillis == 0L ||
                stationVisitRecordedForSessionMillis != state.protocolStartedAtMillis)
        overlay.btnProtocolSaveNull.visibility = if (nullNotYetSaved) View.VISIBLE else View.GONE
        overlay.btnProtocolSaveNull.isEnabled = true
        overlay.btnProtocolRegisterTawnyOwl.visibility =
            if (state.phase == ProtocolPhase.ABORTED_TAWNY_OWL) View.VISIBLE else View.GONE

        updatePickBannerUi()
    }

    private fun resolvePhaseTexts(state: ProtocolUiState): Pair<String, String> = when (state.phase) {
        ProtocolPhase.READY ->
            getString(R.string.protocol_phase_ready_title) to
                getString(R.string.protocol_phase_ready_detail)
        ProtocolPhase.PLAYBACK ->
            getString(R.string.protocol_phase_playback_title) to
                getString(R.string.protocol_phase_playback_detail)
        ProtocolPhase.PAUSED ->
            getString(R.string.protocol_phase_paused_title) to
                getString(R.string.protocol_phase_paused_detail)
        ProtocolPhase.POST_LISTEN ->
            getString(R.string.protocol_post_listen_title) to
                getString(R.string.protocol_post_listen_detail)
        ProtocolPhase.COMPLETED -> {
            val detail = if (protocolSessionObservationCount > 0) {
                getString(
                    R.string.protocol_overlay_completed_with_obs_detail,
                    protocolSessionObservationCount
                )
            } else {
                getString(R.string.protocol_overlay_completed_no_response_detail)
            }
            getString(R.string.protocol_completed_title) to detail
        }
        ProtocolPhase.ABORTED_TAWNY_OWL ->
            getString(R.string.protocol_notif_phase_aborted_tawny_owl) to
                getString(R.string.protocol_overlay_aborted_tawny_owl_detail)
        ProtocolPhase.ERROR ->
            getString(R.string.protocol_notif_phase_error) to
                (state.errorMessage ?: getString(R.string.protocol_audio_playback_error))
        ProtocolPhase.IDLE -> "" to ""
    }

    private fun formatProtocolTimer(remainingMillis: Long): String {
        val totalSeconds = ((remainingMillis + 999L) / 1_000L).coerceAtLeast(0L)
        return String.format(
            Locale.getDefault(),
            "%02d:%02d",
            totalSeconds / 60L,
            totalSeconds % 60L
        )
    }

    fun applyLaunchMode(launchMode: String) {
        if (_binding != null && isAdded) {
            consumeLaunchMode(launchMode)
        } else {
            pendingLaunchMode = launchMode
        }
    }

    private fun consumeLaunchMode(launchMode: String) {
        when (launchMode) {
            MainActivity.LAUNCH_MODE_START_PROTOCOL -> {
                requestStartProtocolFromStartScreen()
            }
            MainActivity.LAUNCH_MODE_OVERVIEW -> {
                pendingAutoStartProtocolOnFirstGpsFix = false
                updateGpsWaitBannerUi()
                if (!binding.chipOverview.isChecked) {
                    binding.chipOverview.isChecked = true
                } else {
                    refreshStationStatusOverlay()
                    fitOverviewToObservations(loadedObservations)
                    binding.mapView.invalidate()
                }
            }
        }
    }

    fun requestStartProtocolFromStartScreen() {
        if (_binding == null || !isAdded) {
            pendingLaunchMode = MainActivity.LAUNCH_MODE_START_PROTOCOL
            return
        }
        if (binding.chipOverview.isChecked) {
            binding.chipOverview.isChecked = false
        } else {
            isOverviewMode = false
            resumeLocationAndCompassIfAllowed()
            updateMapOrientation()
        }

        val activeState = ProtocolSessionController.state.value
        if (activeState.phase.isActive) {
            pendingAutoStartProtocolOnFirstGpsFix = false
            updateGpsWaitBannerUi()
            isProtocolOverlayCollapsed = false
            syncHeadingOverlayAnchor(activeState)
            updateDistanceRingsOverlay(activeState)
            renderProtocolOverlay(activeState)
            if (hasValidStationCoordinates(activeState.stationLatitude, activeState.stationLongitude)) {
                binding.mapView.controller.animateTo(
                    GeoPoint(activeState.stationLatitude, activeState.stationLongitude)
                )
            }
            return
        }
        if (isStartingProtocol || isResolvingProtocolStation) return

        if (!hasLocationPermission()) {
            pendingAutoStartProtocolOnFirstGpsFix = true
            updateGpsWaitBannerUi()
            requestLocationPermissionIfNeeded()
            return
        }

        if (locationOverlay == null) {
            enableMyLocation()
        } else {
            resumeLocationAndCompassIfAllowed()
        }

        val currentFix = locationOverlay?.myLocation
        if (currentFix != null && hasValidStationCoordinates(currentFix.latitude, currentFix.longitude)) {
            pendingAutoStartProtocolOnFirstGpsFix = false
            updateGpsWaitBannerUi()
            startProtocolAt(GeoPoint(currentFix.latitude, currentFix.longitude))
        } else {
            pendingAutoStartProtocolOnFirstGpsFix = true
            updateGpsWaitBannerUi()
            attachFirstGpsFixAutoStartIfNeeded()
        }
    }

    private fun updateGpsWaitBannerUi() {
        val b = _binding ?: return
        val protocolVisible = ProtocolSessionController.state.value.phase != ProtocolPhase.IDLE
        val placingSimultaneous = simultaneousPlacementSession != null
        val showWaitBanner = pendingAutoStartProtocolOnFirstGpsFix &&
            !isOverviewMode &&
            !protocolVisible &&
            !placingSimultaneous
        b.cardGpsWaitProtocol.visibility = if (showWaitBanner) View.VISIBLE else View.GONE
        b.btnStartProtocol.visibility =
            if (isOverviewMode || protocolVisible || placingSimultaneous || showWaitBanner) {
                View.GONE
            } else {
                View.VISIBLE
            }
    }

    private fun attachFirstGpsFixAutoStartIfNeeded() {
        val overlay = locationOverlay ?: return
        val existing = overlay.myLocation
        if (existing != null && hasValidStationCoordinates(existing.latitude, existing.longitude)) {
            onFirstGpsFixAvailable(existing)
            return
        }
        overlay.runOnFirstFix {
            activity?.runOnUiThread {
                val fix = overlay.myLocation
                if (_binding != null && !isOverviewMode && !isHidden && fix != null) {
                    onFirstGpsFixAvailable(fix)
                }
            }
        }
    }

    private fun onFirstGpsFixAvailable(fix: GeoPoint) {
        if (!pendingAutoStartProtocolOnFirstGpsFix) return
        if (!hasValidStationCoordinates(fix.latitude, fix.longitude)) return
        pendingAutoStartProtocolOnFirstGpsFix = false
        updateGpsWaitBannerUi()
        if (!ProtocolSessionController.state.value.phase.isActive &&
            !isStartingProtocol &&
            !isResolvingProtocolStation
        ) {
            startProtocolAt(GeoPoint(fix.latitude, fix.longitude))
        }
    }

    private fun startProtocolAt(point: GeoPoint) {
        if (ProtocolSessionController.state.value.phase.isActive ||
            isStartingProtocol ||
            isResolvingProtocolStation
        ) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.protocol_already_running_toast),
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }
        val cell = UtmUtil.cellFor(point.latitude, point.longitude)
        if (cell == null) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_protocol_utm_unknown),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        if (isOverviewMode) {
            binding.chipOverview.isChecked = false
        }
        isResolvingProtocolStation = true
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val resolution = withContext(Dispatchers.IO) {
                    FieldSurveyVisitStore.resolveProtocolStart(
                        context = appContext,
                        latitude = point.latitude,
                        longitude = point.longitude,
                        utmCode = cell.hok,
                        quadrant = cell.kwadrant
                    )
                }
                if (_binding == null || SurveyDatabaseProvider.isClosing ||
                    ProtocolSessionController.state.value.phase.isActive
                ) {
                    return@launch
                }
                when (resolution) {
                    is StationAnchorResolver.ProtocolStartResolution.ReuseExisting -> {
                        val anchor = resolution.anchor
                        val anchoredUtm = anchor.utmCode.ifBlank { cell.hok }
                        val anchoredQuadrant = anchor.quadrant.ifBlank { cell.kwadrant }
                        android.widget.Toast.makeText(
                            requireContext(),
                            getString(
                                R.string.protocol_reused_station_toast,
                                anchoredUtm,
                                anchoredQuadrant.ifBlank { "-" }
                            ),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        requestNotificationPermissionAndStartProtocol(
                            PendingProtocolStart(
                                latitude = anchor.latitude,
                                longitude = anchor.longitude,
                                utmCode = anchoredUtm,
                                quadrant = anchoredQuadrant
                            )
                        )
                    }
                    is StationAnchorResolver.ProtocolStartResolution.OutsideRegularStation -> {
                        showNewStationConfirmationDialog(
                            regularAnchor = resolution.regularAnchor,
                            distanceMeters = resolution.distanceMeters,
                            onConfirm = {
                                requestNotificationPermissionAndStartProtocol(
                                    PendingProtocolStart(
                                        latitude = point.latitude,
                                        longitude = point.longitude,
                                        utmCode = cell.hok,
                                        quadrant = cell.kwadrant
                                    )
                                )
                            }
                        )
                    }
                    StationAnchorResolver.ProtocolStartResolution.NewStation -> {
                        requestNotificationPermissionAndStartProtocol(
                            PendingProtocolStart(
                                latitude = point.latitude,
                                longitude = point.longitude,
                                utmCode = cell.hok,
                                quadrant = cell.kwadrant
                            )
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("MapFragment", "Standplaatsresolutie bij protocolstart mislukt", error)
                if (_binding != null && !ProtocolSessionController.state.value.phase.isActive) {
                    requestNotificationPermissionAndStartProtocol(
                        PendingProtocolStart(point.latitude, point.longitude, cell.hok, cell.kwadrant)
                    )
                }
            } finally {
                isResolvingProtocolStation = false
            }
        }
    }

    private fun showNewStationConfirmationDialog(
        regularAnchor: StationAnchorResolver.CanonicalStation,
        distanceMeters: Double,
        onConfirm: () -> Unit
    ) {
        val ctx = context ?: return
        val dialog = android.app.Dialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content = layoutInflater.inflate(R.layout.dialog_new_station_confirm, null, false)

        val detailView = content.findViewById<android.widget.TextView>(R.id.tv_new_station_detail)
        val cancelButton = content.findViewById<MaterialButton>(R.id.btn_new_station_cancel)
        val okButton = content.findViewById<MaterialButton>(R.id.btn_new_station_ok)

        detailView.text = getString(
            R.string.protocol_new_station_confirm_distance_format,
            regularAnchor.utmCode.ifBlank { "-" },
            regularAnchor.quadrant.ifBlank { "-" },
            distanceMeters.roundToInt()
        )
        cancelButton.setOnClickListener { dialog.dismiss() }
        okButton.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }

        dialog.setContentView(content)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            val metrics = resources.displayMetrics
            val maxWidth = minOf(
                (metrics.widthPixels * 0.92f).toInt(),
                (440 * metrics.density).toInt()
            )
            setLayout(maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
            NightVisionHelper.applyWindowNightDimming(this, isRedLightMode)
        }
    }

    private fun requestNotificationPermissionAndStartProtocol(request: PendingProtocolStart) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationPermissionRequestedThisSession &&
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionRequestedThisSession = true
            pendingProtocolStart = request
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        launchProtocolAudioService(request)
    }

    private fun launchProtocolAudioService(request: PendingProtocolStart) {
        if (isStartingProtocol || ProtocolSessionController.state.value.phase.isActive) return
        isStartingProtocol = true
        val appContext = requireContext().applicationContext
        val startedAtMillis = System.currentTimeMillis()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val savedStationVisit = withContext(Dispatchers.IO) {
                    FieldSurveyVisitStore.startStationVisit(
                        context = appContext,
                        utmCode = request.utmCode,
                        quadrant = request.quadrant,
                        latitude = request.latitude,
                        longitude = request.longitude,
                        startedAtMillis = startedAtMillis
                    )
                }
                ProjectDataJsonStore.syncAsync(appContext)
                if (_binding == null || SurveyDatabaseProvider.isClosing) return@launch

                allStationVisits = allStationVisits.filterNot { it.id == savedStationVisit.id } + savedStationVisit
                refreshStationStatusOverlay()

                val stationPoint = GeoPoint(request.latitude, request.longitude)
                headingOverlay?.setAnchoredStationPoint(stationPoint)
                val map = binding.mapView
                if (map.zoomLevelDouble < 14.5) {
                    map.controller.setZoom(15.0)
                }
                map.controller.animateTo(stationPoint)
                map.invalidate()

                ProtocolSessionController.startProtocol(
                    context = appContext,
                    latitude = request.latitude,
                    longitude = request.longitude,
                    utmCode = request.utmCode,
                    quadrant = request.quadrant,
                    stationVisitId = savedStationVisit.id
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("MapFragment", "Standplaats vastleggen bij protocolstart mislukt", error)
                if (_binding != null) {
                    android.widget.Toast.makeText(
                        requireContext(),
                        getString(
                            R.string.map_protocol_station_save_failed,
                            error.message ?: getString(R.string.map_unknown_error)
                        ),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isStartingProtocol = false
                if (_binding != null) {
                    updateGpsWaitBannerUi()
                }
            }
        }
    }

    private fun createFieldObservationDraft(
        target: GeoPoint?,
        observer: GeoPoint,
        observedAtMillis: Long,
        protocolStartedAtMillis: Long,
        stationUtmCode: String,
        transcript: String,
        coordinateSource: String,
        species: String = "Steenuil",
        headingDegrees: Double? = null,
        distanceMeters: Double? = null,
        triggerPhase: String = "",
        responseLatencySeconds: Int = -1,
        isProtocolObservation: Boolean = false,
        behaviorType: String = ObservationEditorDialog.BEHAVIOR_TERRITORIAL_CALL,
        observationType: String = "Roepend",
        individualCount: Int = 1,
        simultaneous: Boolean = false,
        stationVisitId: String = ""
    ) {
        val stationCell = UtmUtil.cellFor(observer.latitude, observer.longitude)
        val targetCell = target?.let { UtmUtil.cellFor(it.latitude, it.longitude) }
        if (stationCell == null || (target != null && targetCell == null)) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_location_or_utm_unknown),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        val surveyDate = SurveyNightClock.surveyNightDate(observedAtMillis)
        val surveyYear = SurveyNightClock.surveyNightYear(observedAtMillis)
        val resolvedStationUtm = stationUtmCode.ifBlank { stationCell.hok }
        val context = requireContext().applicationContext
        SurveyDatabaseProvider.executeIo {
            try {
                val codes = FieldSurveyVisitStore.observationCodesForDate(
                    context,
                    resolvedStationUtm,
                    surveyDate
                ).distinct()
                val recentNight = FieldSurveyVisitStore.recentNightObservations(
                    context = context,
                    surveyDate = surveyDate
                )
                val existingRoundDates = FieldSurveyVisitStore.existingRoundDatesForUtm(
                    context = context,
                    year = surveyYear,
                    utmCode = resolvedStationUtm
                )
                val time = java.text.SimpleDateFormat("HH:mm", Locale.getDefault())
                    .format(java.util.Date(observedAtMillis))
                val observation = ObservationEntity().apply {
                    id = UUID.randomUUID().toString()
                    roundId = ""
                    visitId = null
                    roundNumber = 0
                    this.stationUtmCode = resolvedStationUtm
                    observationCode = be.npmiddenkust.athena.data.ObservationCodes.next(codes)
                    observationTime = time
                    this.observationType = observationType
                    this.behaviorType = behaviorType
                    this.individualCount = individualCount.coerceAtLeast(1)
                    this.simultaneous = simultaneous
                    this.species = species
                    notes = transcript
                    this.triggerPhase = triggerPhase
                    this.responseLatencySeconds = responseLatencySeconds
                    hasCoordinates = target != null && targetCell != null
                    if (target != null && targetCell != null) {
                        latitude = target.latitude
                        longitude = target.longitude
                        utmCode = targetCell.hok
                        utmQuadrant = targetCell.kwadrant
                        mgrs = targetCell.mgrs
                        utmEasting = targetCell.easting
                        utmNorthing = targetCell.northing
                    }
                    hasObserverCoordinates = true
                    observerLatitude = observer.latitude
                    observerLongitude = observer.longitude
                    this.coordinateSource = coordinateSource
                    createdAtMillis = System.currentTimeMillis()
                    this.observedAtMillis = observedAtMillis
                    if (headingDegrees != null && distanceMeters != null) {
                        this.headingDegrees = headingDegrees
                        this.distanceMeters = distanceMeters
                        hasDistance = true
                        directionAndDistance = String.format(
                            Locale.getDefault(),
                            "%.0f° · %.0f m",
                            headingDegrees,
                            distanceMeters
                        )
                    } else if (headingDegrees != null) {
                        this.headingDegrees = headingDegrees
                        hasDistance = false
                        directionAndDistance = String.format(
                            Locale.getDefault(),
                            "%.0f°",
                            headingDegrees
                        )
                    }
                }
                val pending = PendingObservationDraft(
                    observation = observation,
                    surveyYear = surveyYear,
                    surveyDate = surveyDate,
                    stationUtmCode = resolvedStationUtm,
                    stationQuadrant = stationCell.kwadrant,
                    stationLatitude = observer.latitude,
                    stationLongitude = observer.longitude,
                    protocolStartedAtMillis = protocolStartedAtMillis,
                    isProtocolObservation = isProtocolObservation,
                    recentNightObservations = recentNight,
                    existingRoundDatesByRound = existingRoundDates,
                    stationVisitId = stationVisitId
                )
                SurveyDatabaseProvider.onMain {
                    if (_binding != null) showFieldObservationDialog(pending)
                }
            } catch (error: Exception) {
                android.util.Log.e("MapFragment", "Waarnemingsformulier voorbereiden mislukt", error)
                SurveyDatabaseProvider.onMain {
                    if (_binding != null) {
                        android.widget.Toast.makeText(
                            requireContext(),
                            error.message ?: getString(R.string.map_form_open_failed),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    private fun showFieldObservationDialog(pending: PendingObservationDraft) {
        if (_binding == null) return
        ObservationEditorDialog.show(
            context = requireContext(),
            observation = pending.observation,
            onSave = { _, _ -> },
            title = getString(R.string.map_register_observation_title),
            onPickLocation = {
                pendingLocationPick = pending
                android.widget.Toast.makeText(
                    requireContext(),
                    getString(R.string.map_pick_owl_location_toast),
                    android.widget.Toast.LENGTH_LONG
                ).show()
            },
            fetchWeatherAutomatically = true,
            recentVisitObservations = pending.recentNightObservations,
            stationUtmCode = pending.stationUtmCode,
            currentSurveyDate = pending.surveyDate,
            existingRoundDatesByRound = pending.existingRoundDatesByRound,
            onSaveWithLinks = { observation, linkedIds, complete ->
                val context = requireContext().applicationContext
                SurveyDatabaseProvider.executeIo {
                    try {
                        val updatedLinked = FieldSurveyVisitStore.saveObservation(
                            context = context,
                            year = pending.surveyYear,
                            utmCode = pending.stationUtmCode,
                            surveyDate = pending.surveyDate,
                            stationLatitude = pending.stationLatitude,
                            stationLongitude = pending.stationLongitude,
                            startedAtMillis = pending.protocolStartedAtMillis,
                            observation = observation,
                            linkedSimultaneousIds = linkedIds,
                            stationVisitId = if (pending.isProtocolObservation) pending.stationVisitId else "",
                            roundNumber = observation.roundNumber
                        )
                        val refreshedLinks = SurveyDatabaseProvider.database(context)
                            .surveyDao()
                            .getAllSimultaneousLinks()
                        ProjectDataJsonStore.syncAsync(context)
                        SurveyDatabaseProvider.onMain {
                            if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                                loadedSimultaneousLinks = refreshedLinks
                                updatedLinked.forEach { partner ->
                                    upsertObservationMarker(partner, updateList = true, refreshMap = false)
                                }
                                if (pending.isProtocolObservation && pending.stationVisitId.isNotBlank()) {
                                    allStationVisits.firstOrNull { it.id == pending.stationVisitId }?.let { visit ->
                                        if (visit.roundNumber !in 1..3 || visit.visitId.isNullOrBlank()) {
                                            visit.roundNumber = observation.roundNumber
                                            visit.visitId = observation.visitId
                                        }
                                        if (visit.outcome != StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL) {
                                            visit.outcome = StationVisitEntity.OUTCOME_OBSERVATION
                                        }
                                    }
                                }
                                addObservationMarker(observation)
                                android.widget.Toast.makeText(
                                    requireContext(),
                                    getString(R.string.map_observation_saved_in_round, observation.observationCode, observation.roundNumber),
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                                complete(Result.success(Unit))
                                if (pending.isProtocolObservation) {
                                    protocolSessionObservationCount++
                                    val currentState = ProtocolSessionController.state.value
                                    if (currentState.phase == ProtocolPhase.POST_LISTEN) {
                                        isProtocolOverlayCollapsed = false
                                    }
                                    renderProtocolOverlay(currentState)
                                }
                            }
                        }
                    } catch (error: Exception) {
                        android.util.Log.e("MapFragment", "Protocolwaarneming opslaan mislukt", error)
                        SurveyDatabaseProvider.onMain {
                            if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                                complete(Result.failure(error))
                            }
                        }
                    }
                }
            },
            onStartMultiSimultaneousPlacement = { firstObservation, totalCount ->
                startSimultaneousPlacementSession(
                    firstObservation = firstObservation,
                    totalExpectedCount = totalCount,
                    stationPoint = GeoPoint(pending.stationLatitude, pending.stationLongitude),
                    stationUtmCode = pending.stationUtmCode,
                    stationQuadrant = pending.stationQuadrant,
                    stationVisitId = if (pending.isProtocolObservation) pending.stationVisitId else "",
                    surveyYear = pending.surveyYear,
                    surveyDate = pending.surveyDate,
                    protocolStartedAtMillis = pending.protocolStartedAtMillis,
                    isProtocolObservation = pending.isProtocolObservation
                )
            }
        )
    }

    private fun cloneObservationEntity(source: ObservationEntity): ObservationEntity =
        ObservationEntity().apply {
            id = source.id
            roundId = source.roundId
            visitId = source.visitId
            roundNumber = source.roundNumber
            observationCode = source.observationCode
            observationTime = source.observationTime
            observationType = source.observationType
            simultaneous = source.simultaneous
            directionAndDistance = source.directionAndDistance
            hasDistance = source.hasDistance
            distanceMeters = source.distanceMeters
            headingDegrees = source.headingDegrees
            notes = source.notes
            species = source.species
            stationCode = source.stationCode
            hasCoordinates = source.hasCoordinates
            latitude = source.latitude
            longitude = source.longitude
            hasObserverCoordinates = source.hasObserverCoordinates
            observerLatitude = source.observerLatitude
            observerLongitude = source.observerLongitude
            utmCode = source.utmCode
            utmQuadrant = source.utmQuadrant
            mgrs = source.mgrs
            utmEasting = source.utmEasting
            utmNorthing = source.utmNorthing
            coordinateSource = source.coordinateSource
            temperatureC = source.temperatureC
            precipitation = source.precipitation
            cloudCover = source.cloudCover
            moonPhase = source.moonPhase
            wind = source.wind
            observedAtMillis = source.observedAtMillis
            createdAtMillis = source.createdAtMillis
            stationUtmCode = source.stationUtmCode
            triggerPhase = source.triggerPhase
            responseLatencySeconds = source.responseLatencySeconds
            behaviorType = source.behaviorType
            individualCount = source.individualCount
            simultaneousGroupId = source.simultaneousGroupId
            windBeaufort = source.windBeaufort
            windSpeedMs = source.windSpeedMs
        }

    private fun startSimultaneousPlacementSession(
        firstObservation: ObservationEntity,
        totalExpectedCount: Int,
        stationPoint: GeoPoint,
        stationUtmCode: String,
        stationQuadrant: String,
        stationVisitId: String,
        surveyYear: Int,
        surveyDate: String,
        protocolStartedAtMillis: Long,
        isProtocolObservation: Boolean
    ) {
        if (_binding == null || totalExpectedCount < 2) return
        activeOwlPickRequest = null
        pendingLocationPick = null
        clearSimultaneousPreviewMarkers()

        val resolvedStationPoint = if (hasValidStationCoordinates(stationPoint.latitude, stationPoint.longitude)) {
            stationPoint
        } else if (hasValidCoordinates(firstObservation)) {
            GeoPoint(firstObservation.latitude, firstObservation.longitude)
        } else {
            lastCenter
        }

        val template = cloneObservationEntity(firstObservation).apply {
            individualCount = 1
            simultaneous = true
            hasObserverCoordinates = true
            observerLatitude = resolvedStationPoint.latitude
            observerLongitude = resolvedStationPoint.longitude
            this.stationUtmCode = stationUtmCode
        }

        val placed = mutableListOf<ObservationEntity>()
        if (hasValidCoordinates(firstObservation)) {
            placed += cloneObservationEntity(template).apply {
                id = firstObservation.id.ifBlank { UUID.randomUUID().toString() }
            }
        }

        simultaneousPlacementSession = SimultaneousPlacementSession(
            stationPoint = resolvedStationPoint,
            stationUtmCode = stationUtmCode,
            stationQuadrant = stationQuadrant,
            stationVisitId = stationVisitId,
            surveyYear = surveyYear,
            surveyDate = surveyDate,
            protocolStartedAtMillis = protocolStartedAtMillis,
            isProtocolObservation = isProtocolObservation,
            totalExpectedCount = totalExpectedCount,
            templateObservation = template,
            placedObservations = placed
        )

        val protocolState = ProtocolSessionController.state.value
        if (protocolState.phase != ProtocolPhase.IDLE) {
            isProtocolOverlayCollapsed = true
        }
        updateDistanceRingsOverlay(protocolState)
        refreshSimultaneousSessionPreview()
        renderProtocolOverlay(protocolState)
    }

    private fun clearSimultaneousPreviewMarkers() {
        val map = _binding?.mapView
        if (map != null) {
            simultaneousPreviewMarkers.forEach { marker ->
                map.overlays.remove(marker)
            }
        }
        simultaneousPreviewMarkers.clear()
    }

    private fun clearSimultaneousPlacementSession(showCancelledToast: Boolean) {
        simultaneousPlacementSession = null
        clearSimultaneousPreviewMarkers()
        val protocolState = ProtocolSessionController.state.value
        if (protocolState.phase == ProtocolPhase.POST_LISTEN) {
            isProtocolOverlayCollapsed = false
        }
        syncObservationConnectionsOverlay()
        updateDistanceRingsOverlay(protocolState)
        renderProtocolOverlay(protocolState)
        _binding?.mapView?.invalidate()
        if (showCancelledToast && isAdded) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.simultaneous_pick_cancelled_toast),
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun refreshSimultaneousSessionPreview() {
        val map = _binding?.mapView ?: return
        clearSimultaneousPreviewMarkers()
        val session = simultaneousPlacementSession
        if (session != null) {
            session.placedObservations.forEachIndexed { index, obs ->
                if (!hasValidCoordinates(obs)) return@forEachIndexed
                val previewMarker = org.osmdroid.views.overlay.Marker(map).apply {
                    position = GeoPoint(obs.latitude, obs.longitude)
                    icon = getLocationMarkerDrawable()
                    setAnchor(
                        org.osmdroid.views.overlay.Marker.ANCHOR_CENTER,
                        org.osmdroid.views.overlay.Marker.ANCHOR_CENTER
                    )
                    title = getString(R.string.simultaneous_preview_label_format, index + 1)
                    snippet = obs.observationTime
                    setOnMarkerClickListener { _, _ -> true }
                }
                map.overlays.add(previewMarker)
                simultaneousPreviewMarkers += previewMarker
            }
        }
        syncObservationConnectionsOverlay()
        bringMapEventsOverlayToFront()
        map.invalidate()
    }

    private fun handleSimultaneousPlacementTap(
        session: SimultaneousPlacementSession,
        target: GeoPoint
    ) {
        val tapMillis = System.currentTimeMillis()
        val tapTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(tapMillis))
        val tapExactTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(tapMillis))
        val cell = UtmUtil.cellFor(target.latitude, target.longitude)
        if (cell == null) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_location_or_utm_unknown),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }

        val liveProtocolState = ProtocolSessionController.state.value
        val responseLatencySeconds = if (session.isProtocolObservation &&
            liveProtocolState.playbackStartedAtMillis > 0L &&
            (liveProtocolState.protocolStartedAtMillis == 0L ||
                liveProtocolState.protocolStartedAtMillis == session.protocolStartedAtMillis)
        ) {
            ((tapMillis - liveProtocolState.playbackStartedAtMillis) / 1_000L).toInt().coerceAtLeast(0)
        } else {
            -1
        }

        val start = Location("station").apply {
            latitude = session.stationPoint.latitude
            longitude = session.stationPoint.longitude
        }
        val end = Location("owl").apply {
            latitude = target.latitude
            longitude = target.longitude
        }
        val distanceMeters = start.distanceTo(end).toDouble()
        val headingDegrees = ((start.bearingTo(end) + 360f) % 360f).toDouble()

        showSimultaneousPointConfirmDialog(
            session = session,
            target = target,
            cell = cell,
            tapMillis = tapMillis,
            tapTime = tapTime,
            tapExactTime = tapExactTime,
            headingDegrees = headingDegrees,
            distanceMeters = distanceMeters,
            responseLatencySeconds = responseLatencySeconds
        )
    }

    private fun showSimultaneousPointConfirmDialog(
        session: SimultaneousPlacementSession,
        target: GeoPoint,
        cell: UtmUtil.Cell,
        tapMillis: Long,
        tapTime: String,
        tapExactTime: String,
        headingDegrees: Double,
        distanceMeters: Double,
        responseLatencySeconds: Int
    ) {
        val ctx = context ?: return
        val exemplarIndex = session.placedObservations.size + 1
        val totalCount = session.totalExpectedCount
        val isLastExemplar = exemplarIndex >= totalCount

        val dialog = android.app.Dialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content = layoutInflater.inflate(R.layout.dialog_simultaneous_point_confirm, null, false)

        val titleView = content.findViewById<android.widget.TextView>(R.id.tv_sim_confirm_title)
        val speciesView = content.findViewById<android.widget.TextView>(R.id.tv_sim_confirm_species)
        val locationView = content.findViewById<android.widget.TextView>(R.id.tv_sim_confirm_location)
        val timeInputLayout = content.findViewById<TextInputLayout>(R.id.til_sim_confirm_time)
        val timeInput = content.findViewById<android.widget.EditText>(R.id.et_sim_confirm_time)
        val exactTimeView = content.findViewById<android.widget.TextView>(R.id.tv_sim_confirm_exact_time)
        val notesInput = content.findViewById<android.widget.EditText>(R.id.et_sim_confirm_notes)
        val acceptButton = content.findViewById<MaterialButton>(R.id.btn_sim_confirm_accept)
        val repickButton = content.findViewById<MaterialButton>(R.id.btn_sim_confirm_repick)

        titleView.text = getString(
            R.string.simultaneous_confirm_title_format,
            exemplarIndex,
            totalCount
        )
        speciesView.text = session.templateObservation.species.ifBlank {
            getString(R.string.species_little_owl)
        }
        locationView.text = if (distanceMeters >= 1.0) {
            getString(
                R.string.simultaneous_confirm_location_with_bearing_format,
                cell.hok,
                cell.kwadrant,
                headingDegrees.roundToInt(),
                distanceMeters.roundToInt()
            )
        } else {
            getString(
                R.string.simultaneous_confirm_location_only_format,
                cell.hok,
                cell.kwadrant
            )
        }
        timeInput.setText(tapTime)
        exactTimeView.text = if (responseLatencySeconds >= 0) {
            getString(
                R.string.simultaneous_confirm_exact_time_latency_format,
                tapExactTime,
                responseLatencySeconds
            )
        } else {
            getString(R.string.simultaneous_confirm_exact_time_format, tapExactTime)
        }
        acceptButton.text = if (isLastExemplar) {
            getString(R.string.simultaneous_confirm_save_all_format, totalCount)
        } else {
            getString(R.string.simultaneous_confirm_next_format, exemplarIndex + 1, totalCount)
        }

        var saveProgress: AlertDialog? = null
        dialog.setOnDismissListener {
            saveProgress?.dismiss()
            saveProgress = null
        }

        repickButton.setOnClickListener {
            dialog.dismiss()
        }

        acceptButton.setOnClickListener {
            val enteredTime = timeInput.text?.toString()?.trim().orEmpty()
            if (!Regex("(?:[01]\\d|2[0-3]):[0-5]\\d").matches(enteredTime)) {
                timeInputLayout.error = getString(R.string.time_format_error)
                return@setOnClickListener
            }
            timeInputLayout.error = null

            val resolvedObservedAtMillis = adjustTimeKeepingSecondsIfUnchanged(
                originalMillis = tapMillis,
                originalFormattedHm = tapTime,
                enteredHm = enteredTime
            )
            val perExemplarNote = notesInput.text?.toString()?.trim().orEmpty()
            val combinedNotes = listOf(
                session.templateObservation.notes.trim(),
                perExemplarNote
            ).filter { it.isNotBlank() }.joinToString(" · ")

            val nextObservation = cloneObservationEntity(session.templateObservation).apply {
                id = UUID.randomUUID().toString()
                observationCode = if (session.placedObservations.isEmpty()) {
                    session.templateObservation.observationCode
                } else {
                    ""
                }
                observationTime = enteredTime
                observedAtMillis = resolvedObservedAtMillis
                createdAtMillis = System.currentTimeMillis()
                individualCount = 1
                simultaneous = true
                simultaneousGroupId = ""
                notes = combinedNotes
                hasCoordinates = true
                latitude = target.latitude
                longitude = target.longitude
                utmCode = cell.hok
                utmQuadrant = cell.kwadrant
                mgrs = cell.mgrs
                utmEasting = cell.easting
                utmNorthing = cell.northing
                coordinateSource = "MAP"
                hasObserverCoordinates = true
                observerLatitude = session.stationPoint.latitude
                observerLongitude = session.stationPoint.longitude
                hasDistance = true
                this.headingDegrees = headingDegrees
                this.distanceMeters = distanceMeters
                directionAndDistance = String.format(
                    Locale.getDefault(),
                    "%.0f° · %.0f m",
                    headingDegrees,
                    distanceMeters
                )
                this.responseLatencySeconds = responseLatencySeconds
            }

            session.placedObservations.add(nextObservation)
            if (session.placedObservations.size < session.totalExpectedCount) {
                dialog.dismiss()
                refreshSimultaneousSessionPreview()
                updatePickBannerUi()
                return@setOnClickListener
            }

            acceptButton.isEnabled = false
            repickButton.isEnabled = false
            saveProgress = ProgressDialogHelper.show(
                ctx,
                getString(R.string.observation_saving_progress)
            )
            saveSimultaneousPlacementSession(
                session = session,
                onSaved = { savedCount ->
                    saveProgress?.dismiss()
                    saveProgress = null
                    dialog.dismiss()
                    if (_binding != null && isAdded) {
                        android.widget.Toast.makeText(
                            requireContext(),
                            getString(R.string.simultaneous_batch_saved_toast, savedCount),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                },
                onFailed = { error ->
                    if (session.placedObservations.isNotEmpty()) {
                        session.placedObservations.removeAt(session.placedObservations.lastIndex)
                    }
                    saveProgress?.dismiss()
                    saveProgress = null
                    acceptButton.isEnabled = true
                    repickButton.isEnabled = true
                    if (_binding != null && isAdded) {
                        android.widget.Toast.makeText(
                            requireContext(),
                            error.message?.takeIf(String::isNotBlank)
                                ?: getString(R.string.simultaneous_batch_save_failed),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            )
        }

        dialog.setContentView(content)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            val metrics = resources.displayMetrics
            val maxWidth = minOf(
                (metrics.widthPixels * 0.92f).toInt(),
                (480 * metrics.density).toInt()
            )
            setLayout(maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
            NightVisionHelper.applyWindowNightDimming(this, isRedLightMode)
        }
    }

    private fun adjustTimeKeepingSecondsIfUnchanged(
        originalMillis: Long,
        originalFormattedHm: String,
        enteredHm: String
    ): Long {
        if (enteredHm == originalFormattedHm) return originalMillis
        val (hour, minute) = enteredHm.split(":").map(String::toInt)
        return Calendar.getInstance().apply {
            timeInMillis = originalMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun saveSimultaneousPlacementSession(
        session: SimultaneousPlacementSession,
        onSaved: (Int) -> Unit,
        onFailed: (Exception) -> Unit
    ) {
        val appContext = requireContext().applicationContext
        val observationsToSave = session.placedObservations.toList()
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val batch = FieldSurveyVisitStore.saveSimultaneousObservationsBatch(
                    context = appContext,
                    year = session.surveyYear,
                    utmCode = session.stationUtmCode,
                    surveyDate = session.surveyDate,
                    stationLatitude = session.stationPoint.latitude,
                    stationLongitude = session.stationPoint.longitude,
                    startedAtMillis = session.protocolStartedAtMillis,
                    stationVisitId = if (session.isProtocolObservation) {
                        session.stationVisitId.ifBlank { null }
                    } else {
                        null
                    },
                    observations = observationsToSave,
                    roundNumber = session.templateObservation.roundNumber
                )
                val dao = SurveyDatabaseProvider.database(appContext).surveyDao()
                val firstSaved = batch.observations.firstOrNull()
                if (firstSaved != null &&
                    firstSaved.stationCode.isNotBlank() &&
                    dao.findStation(firstSaved.roundId, firstSaved.stationCode) == null
                ) {
                    val stations = dao.getStationsForRound(firstSaved.roundId)
                    dao.saveStations(
                        listOf(
                            SurveyStationEntity().apply {
                                id = UUID.randomUUID().toString()
                                roundId = firstSaved.roundId
                                sequenceNumber = (stations.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
                                stationCode = firstSaved.stationCode
                                observationNumber1 = firstSaved.observationCode
                                callFrom1 = firstSaved.observationTime
                                createdAtMillis = System.currentTimeMillis()
                            }
                        )
                    )
                }
                ProjectDataJsonStore.syncAsync(appContext)
                val savedObservations = dao.getAllObservations()
                val stationVisits = dao.getAllStationVisits()
                val simultaneousLinks = dao.getAllSimultaneousLinks()

                withContext(Dispatchers.Main) {
                    if (_binding == null || SurveyDatabaseProvider.isClosing) return@withContext
                    simultaneousPlacementSession = null
                    clearSimultaneousPreviewMarkers()

                    val savedIds = savedObservations.mapTo(HashSet(savedObservations.size)) { it.id }
                    val staleIds = observationMarkers.keys.filterNot { it in savedIds }
                    staleIds.forEach(::removeObservationMarkerInternal)
                    loadedObservations = savedObservations
                    allStationVisits = stationVisits
                    loadedSimultaneousLinks = simultaneousLinks
                    savedObservations.forEach {
                        upsertObservationMarker(it, updateList = false, refreshMap = false)
                    }
                    syncObservationConnectionsOverlay()
                    refreshStationStatusOverlay()
                    bringMapEventsOverlayToFront()

                    if (session.isProtocolObservation) {
                        protocolSessionObservationCount += batch.observations.size
                        val currentState = ProtocolSessionController.state.value
                        if (currentState.phase == ProtocolPhase.POST_LISTEN) {
                            isProtocolOverlayCollapsed = false
                        }
                    }
                    val currentProtocolState = ProtocolSessionController.state.value
                    updateDistanceRingsOverlay(currentProtocolState)
                    renderProtocolOverlay(currentProtocolState)
                    binding.mapView.invalidate()
                    if (isOverviewMode) fitOverviewToObservations(savedObservations)
                    onSaved(batch.observations.size)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("MapFragment", "Simultane batch opslaan mislukt", error)
                withContext(Dispatchers.Main) {
                    if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                        onFailed(error)
                    }
                }
            }
        }
    }

    private fun updateFieldworkControlsVisibility() {
        updateGpsWaitBannerUi()
    }

    private fun setObservationTarget(observation: ObservationEntity, target: GeoPoint) {
        val cell = UtmUtil.cellFor(target.latitude, target.longitude) ?: return
        observation.hasCoordinates = true
        observation.latitude = target.latitude
        observation.longitude = target.longitude
        observation.utmCode = cell.hok
        observation.utmQuadrant = cell.kwadrant
        observation.mgrs = cell.mgrs
        observation.utmEasting = cell.easting
        observation.utmNorthing = cell.northing
        observation.coordinateSource = "MAP"
        if (observation.hasObserverCoordinates) {
            val start = android.location.Location("observer").apply {
                latitude = observation.observerLatitude
                longitude = observation.observerLongitude
            }
            val end = android.location.Location("observation").apply {
                latitude = target.latitude
                longitude = target.longitude
            }
            observation.directionAndDistance = String.format(
                Locale.getDefault(),
                "%.0f° · %.0f m",
                (start.bearingTo(end) + 360f) % 360f,
                start.distanceTo(end)
            )
            observation.headingDegrees = (start.bearingTo(end) + 360.0) % 360.0
            observation.distanceMeters = start.distanceTo(end).toDouble()
            observation.hasDistance = true
        }
    }

    private fun saveMapObservation(
        observation: ObservationEntity,
        stationUtmCode: String,
        stationLatitude: Double,
        stationLongitude: Double,
        stationVisitId: String = "",
        isProtocolObservation: Boolean = false,
        onSaved: (Int) -> Unit,
        onFailed: () -> Unit = {}
    ) {
        val context = requireContext().applicationContext
        SurveyDatabaseProvider.executeIo {
            try {
                val observedAtMillis = observation.observedAtMillis
                val surveyDate = SurveyNightClock.surveyNightDate(observedAtMillis)
                val year = SurveyNightClock.surveyNightYear(observedAtMillis)
                FieldSurveyVisitStore.saveObservation(
                    context = context,
                    year = year,
                    utmCode = stationUtmCode,
                    surveyDate = surveyDate,
                    stationLatitude = stationLatitude,
                    stationLongitude = stationLongitude,
                    startedAtMillis = observedAtMillis,
                    observation = observation,
                    stationVisitId = stationVisitId,
                    roundNumber = observation.roundNumber
                )
                val dao = SurveyDatabaseProvider.database(context).surveyDao()
                if (observation.stationCode.isNotBlank() &&
                    dao.findStation(observation.roundId, observation.stationCode) == null
                ) {
                    val stations = dao.getStationsForRound(observation.roundId)
                    dao.saveStations(
                        listOf(
                            SurveyStationEntity().apply {
                                id = UUID.randomUUID().toString()
                                roundId = observation.roundId
                                sequenceNumber = (stations.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
                                stationCode = observation.stationCode
                                observationNumber1 = observation.observationCode
                                callFrom1 = observation.observationTime
                                createdAtMillis = System.currentTimeMillis()
                            }
                        )
                    )
                }
                ProjectDataJsonStore.syncAsync(context)
                SurveyDatabaseProvider.onMain {
                    if (_binding == null) return@onMain
                    if (stationVisitId.isNotBlank()) {
                        allStationVisits.firstOrNull { it.id == stationVisitId }?.let { visit ->
                            if (visit.roundNumber !in 1..3 || visit.visitId.isNullOrBlank()) {
                                visit.roundNumber = observation.roundNumber
                                visit.visitId = observation.visitId
                            }
                            if (visit.outcome != StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL) {
                                visit.outcome = StationVisitEntity.OUTCOME_OBSERVATION
                            }
                        }
                    }
                    addObservationMarker(observation)
                    if (isProtocolObservation) {
                        protocolSessionObservationCount++
                        val currentState = ProtocolSessionController.state.value
                        if (currentState.phase == ProtocolPhase.POST_LISTEN) {
                            isProtocolOverlayCollapsed = false
                        }
                        renderProtocolOverlay(currentState)
                    }
                    if (isOverviewMode) fitOverviewToObservations(loadedObservations)
                    onSaved(observation.roundNumber)
                }
            } catch (e: Exception) {
                android.util.Log.e("MapFragment", "Waarneming opslaan in Room mislukt", e)
                SurveyDatabaseProvider.onMain {
                    if (_binding != null) onFailed()
                }
            }
        }
    }

    private fun loadRoomObservations() {
        val context = requireContext().applicationContext
        lastLoadedDataVersion = ObservationDataEvents.dataVersion.value
        SurveyDatabaseProvider.executeIo {
            try {
                val dao = SurveyDatabaseProvider.database(context).surveyDao()
                val importedLegacy = importLegacyObservations(context, dao)
                if (importedLegacy) {
                    ProjectDataJsonStore.syncAsync(context)
                    ObservationDataEvents.notifyChanged()
                }
                val loadedVersion = ObservationDataEvents.dataVersion.value
                val saved = dao.getAllObservations()
                val stationVisits = dao.getAllStationVisits()
                val simultaneousLinks = dao.getAllSimultaneousLinks()
                SurveyDatabaseProvider.onMain {
                    if (_binding == null) return@onMain
                    lastLoadedDataVersion = loadedVersion
                    val savedIds = saved.mapTo(HashSet(saved.size)) { it.id }
                    val staleIds = observationMarkers.keys.filterNot { it in savedIds }
                    staleIds.forEach(::removeObservationMarkerInternal)
                    loadedObservations = saved
                    allStationVisits = stationVisits
                    loadedSimultaneousLinks = simultaneousLinks
                    saved.forEach { upsertObservationMarker(it, updateList = false, refreshMap = false) }
                    syncObservationConnectionsOverlay()
                    refreshStationStatusOverlay()
                    bringMapEventsOverlayToFront()
                    binding.mapView.invalidate()
                    if (isOverviewMode) fitOverviewToObservations(saved)
                }
            } catch (e: Exception) {
                android.util.Log.e("MapFragment", "Waarnemingen laden uit Room mislukt", e)
                SurveyDatabaseProvider.onMain {
                    lastLoadedDataVersion = -1L
                    if (_binding != null) {
                        android.widget.Toast.makeText(
                            requireContext(),
                            getString(R.string.map_observations_load_failed),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    private fun importLegacyObservations(
        context: android.content.Context,
        dao: be.npmiddenkust.athena.data.SurveyDao
    ): Boolean {
        val preferences = context.getSharedPreferences("survey_state", android.content.Context.MODE_PRIVATE)
        if (preferences.getBoolean("legacy_observations_imported", false)) return false
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val file = java.io.File(java.io.File(base, "logs"), "waarnemingen.json")
        if (!file.exists()) return false
        val legacy = try {
            org.json.JSONArray(file.readText())
        } catch (e: Exception) {
            android.util.Log.e("MapFragment", "Bestaand waarnemingenbestand is ongeldig", e)
            return false
        }
        val existing = dao.getAllObservations().toMutableList()
        var complete = true
        var importedAny = false
        for (i in 0 until legacy.length()) {
            try {
                val record = legacy.getJSONObject(i)
                val roundNumber = record.optInt("ronde", 1).coerceIn(1, 3)
                val recordYear = try {
                    val instant = java.time.OffsetDateTime.parse(record.optString("tijdstip")).toInstant()
                    SurveyNightClock.surveyNightYear(instant.toEpochMilli())
                } catch (_: Exception) {
                    SurveyNightClock.surveyNightYear(System.currentTimeMillis())
                }
                val round = SurveyRoundStore.ensureRound(context, recordYear, roundNumber)
                val observation = legacyObservation(record, round.id, roundNumber, i)
                if (dao.findObservation(observation.id) == null) {
                    val priorImportIndex = existing.indexOfFirst {
                        isSameLegacyObservation(it, observation)
                    }
                    if (priorImportIndex >= 0) {
                        existing.removeAt(priorImportIndex)
                        continue
                    }
                    dao.insertObservation(observation)
                    existing += observation
                    importedAny = true
                }
            } catch (e: Exception) {
                complete = false
                android.util.Log.e("MapFragment", "Oude waarneming migreren mislukt ($i)", e)
            }
        }
        if (complete) {
            preferences.edit().putBoolean("legacy_observations_imported", true).apply()
        }
        return importedAny
    }

    private fun isSameLegacyObservation(
        existing: ObservationEntity,
        legacy: ObservationEntity
    ): Boolean =
        existing.roundId == legacy.roundId &&
                existing.coordinateSource == legacy.coordinateSource &&
                existing.observationCode == legacy.observationCode &&
                existing.observationTime == legacy.observationTime &&
                existing.species == legacy.species &&
                existing.hasCoordinates == legacy.hasCoordinates &&
                (!legacy.hasCoordinates ||
                        (kotlin.math.abs(existing.latitude - legacy.latitude) < 0.000001 &&
                                kotlin.math.abs(existing.longitude - legacy.longitude) < 0.000001))

    private fun legacyObservation(
        record: org.json.JSONObject,
        roundId: String,
        roundNumber: Int,
        legacyIndex: Int
    ): ObservationEntity {
        val created = try {
            java.time.OffsetDateTime.parse(record.optString("tijdstip"))
                .toInstant().toEpochMilli()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
        val time = record.optString("tijdstip").let {
            if (it.length >= 16) it.substring(11, 16) else currentTime()
        }
        val hasCoordinates = record.has("lat") && record.has("lon")
        val distance = record.optDouble("afstand_m", 0.0)
        val heading = record.optDouble("richting_graden", 0.0)
        return ObservationEntity().apply {
            id = record.optString("id").ifBlank {
                UUID.nameUUIDFromBytes(
                    "athena-legacy-observation:$legacyIndex:$record".toByteArray(Charsets.UTF_8)
                ).toString()
            }
            this.roundId = roundId
            this.roundNumber = roundNumber
            observationCode = record.optString("code")
            observationTime = time
            observationType = "Roepend"
            species = record.optString("soort", "Steenuil")
            hasDistance = record.has("afstand_m")
            distanceMeters = distance
            headingDegrees = heading
            directionAndDistance = if (hasDistance) {
                String.format(Locale.getDefault(), "%.0f° · %.0f m", heading, distance)
            } else {
                ""
            }
            this.hasCoordinates = hasCoordinates
            if (hasCoordinates) {
                latitude = record.getDouble("lat")
                longitude = record.getDouble("lon")
            }
            hasObserverCoordinates = record.has("waarnemer_lat") && record.has("waarnemer_lon")
            if (hasObserverCoordinates) {
                observerLatitude = record.getDouble("waarnemer_lat")
                observerLongitude = record.getDouble("waarnemer_lon")
            }
            utmCode = record.optString("utm")
            mgrs = utmCode
            coordinateSource = if (record.optString("methode") == "manueel") "MAP" else "LEGACY"
            createdAtMillis = created
            observedAtMillis = created
        }
    }

    private fun fitOverviewToObservations(observations: List<ObservationEntity>) {
        val located = observations.filter(::hasValidCoordinates)
        val missingLocationCount = observations.size - located.size
        val stationPoints = collectOverviewStationPoints()
        val allPoints = buildList(located.size + stationPoints.size) {
            located.forEach { add(GeoPoint(it.latitude, it.longitude)) }
            addAll(stationPoints)
        }
        if (allPoints.isEmpty()) {
            binding.tvGpsStatus.setText(R.string.map_no_located_observations)
            return
        }
        val minLatitude = allPoints.minOf { it.latitude }
        val maxLatitude = allPoints.maxOf { it.latitude }
        val minLongitude = allPoints.minOf { it.longitude }
        val maxLongitude = allPoints.maxOf { it.longitude }
        val center = GeoPoint(
            (minLatitude + maxLatitude) / 2.0,
            (minLongitude + maxLongitude) / 2.0
        )
        binding.mapView.post {
            if (_binding == null || !isOverviewMode) return@post
            val map = binding.mapView
            map.controller.setCenter(center)
            val latitudeSpan = maxLatitude - minLatitude
            val longitudeSpan = maxLongitude - minLongitude
            if (latitudeSpan < 0.0005 && longitudeSpan < 0.0005) {
                map.controller.setZoom(14.0)
            } else {
                map.controller.zoomToSpan(
                    maxOf(latitudeSpan * 1.5, 0.01),
                    maxOf(longitudeSpan * 1.5, 0.01)
                )
            }
            binding.tvGpsStatus.text = formatOverviewStatusText(
                stationCount = stationPoints.size,
                locatedObservationCount = located.size,
                missingObservationCount = missingLocationCount
            )
        }
    }

    private fun formatOverviewStatusText(
        stationCount: Int,
        locatedObservationCount: Int,
        missingObservationCount: Int
    ): String {
        return when {
            stationCount > 0 && locatedObservationCount == 0 && missingObservationCount == 0 ->
                getString(R.string.map_overview_stations_only_format, stationCount)
            stationCount > 0 && missingObservationCount > 0 ->
                getString(
                    R.string.map_overview_stations_and_obs_missing_format,
                    stationCount,
                    locatedObservationCount,
                    missingObservationCount
                )
            stationCount > 0 ->
                getString(
                    R.string.map_overview_stations_and_obs_format,
                    stationCount,
                    locatedObservationCount
                )
            missingObservationCount > 0 ->
                getString(
                    R.string.map_overview_count_with_missing_format,
                    locatedObservationCount,
                    missingObservationCount
                )
            else ->
                getString(R.string.map_overview_count_format, locatedObservationCount)
        }
    }

    private fun addObservationMarker(record: ObservationEntity) {
        upsertObservationMarker(record, updateList = true, refreshMap = true)
        refreshStationStatusOverlay()
    }

    private fun upsertObservationMarker(
        record: ObservationEntity,
        updateList: Boolean,
        refreshMap: Boolean
    ) {
        if (updateList) {
            loadedObservations = loadedObservations.filterNot { it.id == record.id } + record
        }
        removeObservationMarkerInternal(record.id)
        if (!hasValidCoordinates(record)) {
            if (refreshMap) {
                syncObservationConnectionsOverlay()
                binding.mapView.invalidate()
            }
            return
        }
        val dateTime = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            .format(java.util.Date(record.observedAtMillis.takeIf { it > 0 } ?: record.createdAtMillis))
        val marker = org.osmdroid.views.overlay.Marker(binding.mapView).apply {
            position = GeoPoint(record.latitude, record.longitude)
            icon = getLocationMarkerDrawable()
            setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_CENTER)
            title = "${record.species} · ${record.observationCode}".trimEnd(' ', '·')
            snippet = buildString {
                append(dateTime)
                if (record.roundNumber in 1..3) append(" · ronde ${record.roundNumber}")
                if (record.utmCode.isNotBlank()) append("\nUTM ${record.utmCode} · kwadrant ${record.utmQuadrant}")
                if (record.notes.isNotBlank()) append("\n${record.notes}")
            }
            setOnMarkerClickListener { _, _ ->
                showObservationActions(record)
                true
            }
        }
        if (record.hasObserverCoordinates &&
            record.observerLatitude.isFinite() &&
            record.observerLongitude.isFinite() &&
            record.observerLatitude in -90.0..90.0 &&
            record.observerLongitude in -180.0..180.0
        ) {
            observationConnections[record.id] = ObservationConnection(
                observationId = record.id,
                from = GeoPoint(record.observerLatitude, record.observerLongitude),
                to = GeoPoint(record.latitude, record.longitude),
                simultaneous = record.simultaneous
            )
        }
        binding.mapView.overlays.add(marker)
        observationMarkers[record.id] = marker
        if (refreshMap) {
            syncObservationConnectionsOverlay()
            bringMapEventsOverlayToFront()
            binding.mapView.invalidate()
        }
    }

    private fun syncObservationConnectionsOverlay() {
        val activeSession = simultaneousPlacementSession
        val stationIndex = buildCurrentStationIndex()
        applySnappedConnections(stationIndex)

        val located = loadedObservations.filter(::hasValidCoordinates)
        val locatedById = located.associateBy { it.id }

        // Groene dashed pijlen (◄- - - -►) uit Room-tabel simultaneous_links (dichtstbijzijnde buren)
        val simultaneousLinks = mutableListOf<SimultaneousLink>()
        val coveredGroupIds = HashSet<String>()
        loadedSimultaneousLinks.forEach { link ->
            val fromObs = locatedById[link.fromObservationId]
            val toObs = locatedById[link.toObservationId]
            val fromPoint = when {
                fromObs != null -> GeoPoint(fromObs.latitude, fromObs.longitude)
                hasValidStationCoordinates(link.fromLatitude, link.fromLongitude) ->
                    GeoPoint(link.fromLatitude, link.fromLongitude)
                else -> null
            }
            val toPoint = when {
                toObs != null -> GeoPoint(toObs.latitude, toObs.longitude)
                hasValidStationCoordinates(link.toLatitude, link.toLongitude) ->
                    GeoPoint(link.toLatitude, link.toLongitude)
                else -> null
            }
            if (fromPoint != null && toPoint != null) {
                simultaneousLinks += SimultaneousLink(from = fromPoint, to = toPoint)
                if (link.simultaneousGroupId.isNotBlank()) {
                    coveredGroupIds += link.simultaneousGroupId
                }
            }
        }

        // Fallback voor oudere simultaneousGroupId-groepen zonder rijen in simultaneous_links
        val legacyGroups = located
            .filter { it.simultaneousGroupId.isNotBlank() && it.simultaneousGroupId !in coveredGroupIds }
            .groupBy { it.simultaneousGroupId }
        legacyGroups.values.forEach { group ->
            if (group.size < 2) return@forEach
            val nodes = group.map { obs ->
                SimultaneousNode(obs.id, obs.latitude, obs.longitude)
            }
            SimultaneousLinkBuilder.computeNearestEdges(nodes).forEach { edge ->
                simultaneousLinks += SimultaneousLink(
                    from = GeoPoint(edge.fromLatitude, edge.fromLongitude),
                    to = GeoPoint(edge.toLatitude, edge.toLongitude)
                )
            }
        }

        // Live preview groene dashed pijlen tijdens het plaatsen van simultane exemplaren
        if (activeSession != null && activeSession.placedObservations.size >= 2) {
            val previewNodes = activeSession.placedObservations.mapIndexedNotNull { index, obs ->
                if (!hasValidCoordinates(obs)) null
                else SimultaneousNode(
                    id = obs.id.ifBlank { "preview_$index" },
                    latitude = obs.latitude,
                    longitude = obs.longitude
                )
            }
            SimultaneousLinkBuilder.computeNearestEdges(previewNodes).forEach { edge ->
                simultaneousLinks += SimultaneousLink(
                    from = GeoPoint(edge.fromLatitude, edge.fromLongitude),
                    to = GeoPoint(edge.toLatitude, edge.toLongitude)
                )
            }
        }
        observationConnectionsOverlay.setSimultaneousLinks(simultaneousLinks)

        // Waarnemingslabels (A, B, ... + live preview Ex. 1, Ex. 2, ...) direct bij de markers
        val labels = located
            .filter { it.observationCode.isNotBlank() }
            .mapTo(ArrayList(located.size + (activeSession?.placedObservations?.size ?: 0))) { obs ->
                ObservationMarkerLabel(
                    position = GeoPoint(obs.latitude, obs.longitude),
                    code = obs.observationCode,
                    isSimultaneous = obs.simultaneous || obs.simultaneousGroupId.isNotBlank()
                )
            }
        if (activeSession != null) {
            activeSession.placedObservations.forEachIndexed { index, obs ->
                if (!hasValidCoordinates(obs)) return@forEachIndexed
                labels += ObservationMarkerLabel(
                    position = GeoPoint(obs.latitude, obs.longitude),
                    code = getString(R.string.simultaneous_preview_label_format, index + 1),
                    isSimultaneous = true
                )
            }
        }
        observationConnectionsOverlay.setMarkerLabels(labels)
        refreshStationStatusOverlay(precomputedIndex = stationIndex, syncConnections = false)
    }

    private fun applySnappedConnections(stationIndex: StationAnchorResolver.StationIndex) {
        val activeSession = simultaneousPlacementSession
        val combinedConnections = ArrayList<ObservationConnection>(
            observationConnections.size + (activeSession?.placedObservations?.size ?: 0)
        )
        observationConnections.values.forEach { conn ->
            val snappedFrom = stationIndex.snapStation(conn.from.latitude, conn.from.longitude)
                ?.let { GeoPoint(it.latitude, it.longitude) }
                ?: conn.from
            combinedConnections += if (snappedFrom === conn.from) {
                conn
            } else {
                conn.copy(from = snappedFrom)
            }
        }
        if (activeSession != null && hasValidStationCoordinates(
                activeSession.stationPoint.latitude,
                activeSession.stationPoint.longitude
            )
        ) {
            val snappedSessionStation = stationIndex.snapStation(
                activeSession.stationPoint.latitude,
                activeSession.stationPoint.longitude
            )?.let { GeoPoint(it.latitude, it.longitude) } ?: activeSession.stationPoint
            activeSession.placedObservations.forEachIndexed { index, obs ->
                if (!hasValidCoordinates(obs)) return@forEachIndexed
                combinedConnections += ObservationConnection(
                    observationId = obs.id.ifBlank { "preview_$index" },
                    from = snappedSessionStation,
                    to = GeoPoint(obs.latitude, obs.longitude),
                    simultaneous = true
                )
            }
        }
        observationConnectionsOverlay.setConnections(combinedConnections)
    }

    private fun normalizeUtmDisplayCode(utmCode: String): String {
        return UtmUtil.parseAssignedBlock(utmCode)?.displayCode
            ?: utmCode.trim().uppercase(Locale.ROOT)
    }

    private fun hasValidStationCoordinates(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0)

    private fun buildCurrentStationIndex(): StationAnchorResolver.StationIndex =
        StationAnchorResolver.buildIndex(allStationVisits, loadedObservations)

    private fun collectOverviewStationPoints(): List<GeoPoint> =
        buildCurrentStationIndex().stations.map { GeoPoint(it.latitude, it.longitude) }

    private fun refreshStationStatusOverlay(
        precomputedIndex: StationAnchorResolver.StationIndex? = null,
        syncConnections: Boolean = true
    ) {
        val stationIndex = precomputedIndex ?: buildCurrentStationIndex()
        assignedQuadrantPointsOverlay.setStandplaatsen(
            stationIndex.stations.map { GeoPoint(it.latitude, it.longitude) }
        )
        if (syncConnections) {
            applySnappedConnections(stationIndex)
        }
        refreshCompletedQuadrantsOverlay()
        updateCurrentUtmQuadrantProgressUi()
        val activeState = ProtocolSessionController.state.value
        if (activeState.phase != ProtocolPhase.IDLE) {
            updateProtocolOverlayQuadrantProgress(activeState.stationUtmCode)
        }
    }

    private data class QuadrantProgressSummary(
        val utmCode: String,
        val completedByQuadrant: Map<Int, Int>
    )

    private fun resolveObservationStationUtmAndQuadrant(obs: ObservationEntity): Pair<String, Int>? {
        val stationCell = if (obs.hasObserverCoordinates &&
            hasValidStationCoordinates(obs.observerLatitude, obs.observerLongitude)
        ) {
            UtmUtil.cellFor(obs.observerLatitude, obs.observerLongitude)
        } else {
            null
        }
        val utmRaw = stationCell?.hok
            ?: obs.stationUtmCode.ifBlank { obs.utmCode }
        val normUtm = normalizeUtmDisplayCode(utmRaw)
        if (normUtm.isEmpty()) return null
        val quadRaw = stationCell?.kwadrant?.takeIf(String::isNotBlank)
            ?: obs.utmQuadrant.takeIf(String::isNotBlank)
            ?: if (hasValidCoordinates(obs)) UtmUtil.cellFor(obs.latitude, obs.longitude)?.kwadrant else null
        val quadrant = quadRaw?.trim()?.toIntOrNull()?.takeIf { it in 1..4 } ?: return null
        return normUtm to quadrant
    }

    private fun resolveStationVisitUtmAndQuadrant(visit: StationVisitEntity): Pair<String, Int>? {
        val fallbackCell = if (hasValidStationCoordinates(visit.latitude, visit.longitude)) {
            UtmUtil.cellFor(visit.latitude, visit.longitude)
        } else {
            null
        }
        val normUtm = normalizeUtmDisplayCode(visit.utmCode.ifBlank { fallbackCell?.hok.orEmpty() })
        if (normUtm.isEmpty()) return null
        val quadrant = visit.quadrant.trim().toIntOrNull()?.takeIf { it in 1..4 }
            ?: fallbackCell?.kwadrant?.trim()?.toIntOrNull()?.takeIf { it in 1..4 }
            ?: return null
        return normUtm to quadrant
    }

    private fun resolveQuadrantCorners(utmCode: String): List<List<GeoPoint>>? {
        val key = normalizeUtmDisplayCode(utmCode)
        if (key.isEmpty()) return null
        quadrantGeometryCache[key]?.let { return it }
        val block = UtmUtil.parseAssignedBlock(key) ?: return null
        return runCatching {
            AssignedRouteGeometry.fromCodes(setOf(block.code)).firstOrNull()?.quadrantCorners
        }.getOrNull()?.also { corners ->
            quadrantGeometryCache[key] = corners
        }
    }

    private fun computeTonightQuadrantProgress(utmCode: String): QuadrantProgressSummary {
        val normTarget = normalizeUtmDisplayCode(utmCode)
        if (normTarget.isEmpty()) return QuadrantProgressSummary("", emptyMap())
        val todayNightDate = SurveyNightClock.surveyNightDate(System.currentTimeMillis())
        val completed = LinkedHashMap<Int, Int>()

        allStationVisits.forEach { visit ->
            if (visit.roundNumber !in 1..3) return@forEach
            if (visit.outcome == StationVisitEntity.OUTCOME_IN_PROGRESS) return@forEach
            val refMillis = visit.startedAtMillis.takeIf { it > 0L } ?: visit.createdAtMillis
            val date = visit.surveyDate.trim().ifBlank {
                if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            if (date != todayNightDate) return@forEach
            val (normUtm, quadrant) = resolveStationVisitUtmAndQuadrant(visit) ?: return@forEach
            if (normUtm == normTarget) {
                val existing = completed[quadrant]
                if (existing == null || visit.roundNumber > existing) {
                    completed[quadrant] = visit.roundNumber
                }
            }
        }

        loadedObservations.forEach { obs ->
            if (obs.roundNumber !in 1..3) return@forEach
            val refMillis = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis
            if (refMillis <= 0L) return@forEach
            val date = SurveyNightClock.surveyNightDate(refMillis)
            if (date != todayNightDate) return@forEach
            val (normUtm, quadrant) = resolveObservationStationUtmAndQuadrant(obs) ?: return@forEach
            if (normUtm == normTarget) {
                val existing = completed[quadrant]
                if (existing == null || obs.roundNumber > existing) {
                    completed[quadrant] = obs.roundNumber
                }
            }
        }

        return QuadrantProgressSummary(normTarget, completed)
    }

    private fun refreshCompletedQuadrantsOverlay() {
        val todayNightDate = SurveyNightClock.surveyNightDate(System.currentTimeMillis())
        val onlyTonight = !isOverviewMode

        // Key: (utmCode, quadrant, surveyDate, roundNumber) in veldwerkmodus (vanavond),
        // of (utmCode, quadrant) met hoogste ronde in overzichtsmodus.
        val entries = LinkedHashMap<Pair<String, Int>, CompletedQuadrantPolygon>()

        fun register(utmCode: String, quadrant: Int, roundNumber: Int, surveyDate: String) {
            if (roundNumber !in 1..3 || quadrant !in 1..4) return
            if (onlyTonight && surveyDate != todayNightDate) return
            val allQuads = resolveQuadrantCorners(utmCode) ?: return
            val corners = allQuads.getOrNull(quadrant - 1) ?: return
            val key = utmCode to quadrant
            val existing = entries[key]
            if (existing == null ||
                surveyDate > existing.surveyDate ||
                (surveyDate == existing.surveyDate && roundNumber > existing.roundNumber)
            ) {
                entries[key] = CompletedQuadrantPolygon(
                    utmCode = utmCode,
                    quadrant = quadrant,
                    roundNumber = roundNumber,
                    surveyDate = surveyDate,
                    corners = corners
                )
            }
        }

        allStationVisits.forEach { visit ->
            if (visit.roundNumber !in 1..3) return@forEach
            if (visit.outcome == StationVisitEntity.OUTCOME_IN_PROGRESS) return@forEach
            val refMillis = visit.startedAtMillis.takeIf { it > 0L } ?: visit.createdAtMillis
            val date = visit.surveyDate.trim().ifBlank {
                if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            val (normUtm, quadrant) = resolveStationVisitUtmAndQuadrant(visit) ?: return@forEach
            register(normUtm, quadrant, visit.roundNumber, date)
        }

        loadedObservations.forEach { obs ->
            if (obs.roundNumber !in 1..3) return@forEach
            val refMillis = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis
            val date = if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else ""
            val (normUtm, quadrant) = resolveObservationStationUtmAndQuadrant(obs) ?: return@forEach
            register(normUtm, quadrant, obs.roundNumber, date)
        }

        completedQuadrantsOverlay.setQuadrants(entries.values.toList())
    }

    private fun formatQuadrantSlotsText(completedByQuadrant: Map<Int, Int>): String =
        (1..4).joinToString(" · ") { q ->
            if (q in completedByQuadrant) "$q ✓" else "$q"
        }

    private fun updateCurrentUtmQuadrantProgressUi() {
        val b = _binding ?: return
        val progressView = b.tvUtmQuadrantProgress
        if (isOverviewMode || currentDisplayedUtmCode.isBlank()) {
            progressView.visibility = View.GONE
            return
        }
        val summary = computeTonightQuadrantProgress(currentDisplayedUtmCode)
        val count = summary.completedByQuadrant.size
        val ctx = requireContext()
        val roundsLabel = summary.completedByQuadrant.values.distinct().sorted()
            .joinToString("/") { "R$it" }
        val slotsText = formatQuadrantSlotsText(summary.completedByQuadrant)
        progressView.visibility = View.VISIBLE
        when {
            count >= 4 -> {
                progressView.text = getString(R.string.map_quadrant_progress_complete, roundsLabel)
                progressView.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (isRedLightMode) R.color.night_vision_red_accent else R.color.vt5_green
                    )
                )
            }
            count > 0 -> {
                progressView.text = getString(
                    R.string.map_quadrant_progress_partial,
                    roundsLabel,
                    count,
                    slotsText
                )
                progressView.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (isRedLightMode) R.color.night_vision_red_accent else R.color.vt5_glass_cyan_bright
                    )
                )
            }
            else -> {
                progressView.text = getString(R.string.map_quadrant_progress_none, slotsText)
                progressView.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (isRedLightMode) R.color.night_vision_red_chip_checked_text else R.color.vt5_glass_subtitle_text
                    )
                )
            }
        }
    }

    private fun updateProtocolOverlayQuadrantProgress(stationUtmCode: String) {
        val b = _binding ?: return
        val progressView = b.protocolOverlay.tvProtocolQuadrantProgress
        if (stationUtmCode.isBlank()) {
            progressView.visibility = View.GONE
            return
        }
        val summary = computeTonightQuadrantProgress(stationUtmCode)
        val count = summary.completedByQuadrant.size
        val ctx = requireContext()
        val roundsLabel = summary.completedByQuadrant.values.distinct().sorted()
            .joinToString("/") { "R$it" }
        val slotsText = formatQuadrantSlotsText(summary.completedByQuadrant)
        progressView.visibility = View.VISIBLE
        when {
            count >= 4 -> {
                progressView.text = getString(R.string.protocol_quadrant_progress_complete, roundsLabel)
                progressView.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (isRedLightMode) R.color.night_vision_red_accent else R.color.vt5_green
                    )
                )
            }
            count > 0 -> {
                progressView.text = getString(
                    R.string.protocol_quadrant_progress_partial,
                    roundsLabel,
                    count,
                    slotsText
                )
                progressView.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (isRedLightMode) R.color.night_vision_red_accent else R.color.vt5_glass_cyan_bright
                    )
                )
            }
            else -> {
                progressView.text = getString(R.string.protocol_quadrant_progress_none)
                progressView.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (isRedLightMode) R.color.night_vision_red_chip_checked_text else R.color.vt5_glass_subtitle_text
                    )
                )
            }
        }
    }

    private fun hasValidCoordinates(record: ObservationEntity): Boolean =
        record.hasCoordinates &&
                record.latitude.isFinite() &&
                record.longitude.isFinite() &&
                record.latitude in -90.0..90.0 &&
                record.longitude in -180.0..180.0

    private fun observationAtTap(point: GeoPoint): ObservationEntity? {
        val map = _binding?.mapView ?: return null
        val tap = ScreenPoint()
        map.projection.toPixels(point, tap)
        val markerScreenPoint = ScreenPoint()
        val hit = observationMarkers.entries.minByOrNull { (_, marker) ->
            map.projection.toPixels(marker.position, markerScreenPoint)
            val dx = markerScreenPoint.x - tap.x
            val dy = markerScreenPoint.y - tap.y
            dx * dx + dy * dy
        } ?: return null
        map.projection.toPixels(hit.value.position, markerScreenPoint)
        val dx = markerScreenPoint.x - tap.x
        val dy = markerScreenPoint.y - tap.y
        val hitRadius = (36 * resources.displayMetrics.density).toInt()
        if (dx * dx + dy * dy > hitRadius * hitRadius) return null
        return loadedObservations.firstOrNull { it.id == hit.key }
    }

    private fun removeObservationMarkerInternal(observationId: String): Boolean {
        val removedConnection = observationConnections.remove(observationId) != null
        val removedMarker = observationMarkers.remove(observationId)?.let { marker ->
            _binding?.mapView?.overlays?.remove(marker)
            true
        } ?: false
        return removedConnection || removedMarker
    }

    private fun showObservationActions(observation: ObservationEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.map_observation_title_format, observation.species, observation.observationCode))
            .setItems(
                arrayOf(
                    getString(R.string.map_action_open_manager),
                    getString(R.string.action_edit),
                    getString(R.string.action_delete)
                )
            ) { _, which ->
                when (which) {
                    0 -> observationManagerLauncher.launch(
                        ObservationManagerActivity.createObservationIntent(requireContext(), observation.id)
                    )
                    1 -> openObservationEditDialog(observation)
                    2 -> confirmDeleteObservation(observation)
                }
            }
            .setNegativeButton(R.string.action_close, null)
            .show()
    }

    private fun openObservationEditDialog(observation: ObservationEntity) {
        val context = requireContext().applicationContext
        val referenceMillis = observation.observedAtMillis.takeIf { it > 0L }
            ?: observation.createdAtMillis.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val surveyDate = SurveyNightClock.surveyNightDate(referenceMillis)
        val surveyYear = SurveyNightClock.surveyNightYear(referenceMillis)
        val utmForWarning = observation.stationUtmCode.ifBlank { observation.utmCode }
        SurveyDatabaseProvider.executeIo {
            val recentNight = try {
                FieldSurveyVisitStore.recentNightObservations(
                    context = context,
                    surveyDate = surveyDate,
                    excludeObservationId = observation.id
                )
            } catch (e: Exception) {
                android.util.Log.w("MapFragment", "Kon recente nachtwaarnemingen niet laden", e)
                emptyList()
            }
            val existingRoundDates = try {
                FieldSurveyVisitStore.existingRoundDatesForUtm(
                    context = context,
                    year = surveyYear,
                    utmCode = utmForWarning,
                    excludeObservationId = observation.id
                )
            } catch (_: Exception) {
                emptyMap()
            }
            SurveyDatabaseProvider.onMain {
                if (_binding == null) return@onMain
                ObservationEditorDialog.show(
                    context = requireContext(),
                    observation = observation,
                    onSave = { _, _ -> },
                    recentVisitObservations = recentNight,
                    stationUtmCode = utmForWarning,
                    currentSurveyDate = surveyDate,
                    existingRoundDatesByRound = existingRoundDates,
                    onSaveWithLinks = { edited, linkedIds, complete ->
                        SurveyDatabaseProvider.executeIo {
                            try {
                                val updatedLinked = FieldSurveyVisitStore.updateObservation(
                                    context = context,
                                    observation = edited,
                                    linkedSimultaneousIds = linkedIds
                                )
                                val refreshedLinks = SurveyDatabaseProvider.database(context)
                                    .surveyDao()
                                    .getAllSimultaneousLinks()
                                ProjectDataJsonStore.syncAsync(context)
                                SurveyDatabaseProvider.onMain {
                                    if (_binding != null) {
                                        loadedSimultaneousLinks = refreshedLinks
                                        updatedLinked.forEach { partner ->
                                            upsertObservationMarker(partner, updateList = true, refreshMap = false)
                                        }
                                        addObservationMarker(edited)
                                        if (isOverviewMode) fitOverviewToObservations(loadedObservations)
                                        complete(Result.success(Unit))
                                    }
                                }
                            } catch (e: Exception) {
                                android.util.Log.e("MapFragment", "Waarneming bewerken mislukt", e)
                                SurveyDatabaseProvider.onMain {
                                    if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                                        complete(Result.failure(e))
                                        android.widget.Toast.makeText(
                                            requireContext(),
                                            getString(R.string.observation_update_failed),
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                        loadRoomObservations()
                                    }
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    private fun confirmDeleteObservation(observation: ObservationEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.observation_delete_title)
            .setMessage(R.string.observation_delete_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                val progress = ProgressDialogHelper.show(
                    requireContext(),
                    getString(R.string.observation_deleting_progress)
                )
                val context = requireContext().applicationContext
                SurveyDatabaseProvider.executeIo {
                    try {
                        val deleted = FieldSurveyVisitStore.deleteObservationSafely(
                            context = context,
                            observationId = observation.id
                        )
                        check(deleted) { "Waarneming bestaat niet meer (${observation.id})" }
                        val dao = SurveyDatabaseProvider.database(context).surveyDao()
                        val refreshedObservations = dao.getAllObservations()
                        val refreshedLinks = dao.getAllSimultaneousLinks()
                        ProjectDataJsonStore.syncAsync(context)
                        SurveyDatabaseProvider.onMain {
                            progress.dismiss()
                            if (_binding != null) {
                                val remainingIds = refreshedObservations.mapTo(HashSet(refreshedObservations.size)) { it.id }
                                observationMarkers.keys
                                    .filterNot { it in remainingIds }
                                    .forEach(::removeObservationMarkerInternal)
                                loadedObservations = refreshedObservations
                                loadedSimultaneousLinks = refreshedLinks
                                refreshedObservations.forEach {
                                    upsertObservationMarker(it, updateList = false, refreshMap = false)
                                }
                                syncObservationConnectionsOverlay()
                                bringMapEventsOverlayToFront()
                                binding.mapView.invalidate()
                                if (isOverviewMode) fitOverviewToObservations(loadedObservations)
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("MapFragment", "Waarneming verwijderen mislukt", e)
                        SurveyDatabaseProvider.onMain {
                            progress.dismiss()
                            if (_binding != null) {
                                android.widget.Toast.makeText(
                                    requireContext(),
                                    getString(R.string.observation_delete_failed),
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }
            }
            .show()
    }

    private fun bringMapEventsOverlayToFront() {
        val map = _binding?.mapView ?: return
        val tapOverlay = mapEventsOverlay ?: return
        map.overlays.remove(tapOverlay)
        map.overlays.add(tapOverlay)
    }

    private fun showManualObservationDialog(point: GeoPoint) {
        val dialog = android.app.Dialog(requireContext())
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        var saveProgress: AlertDialog? = null
        dialog.setOnDismissListener {
            saveProgress?.dismiss()
            saveProgress = null
        }
        val content = layoutInflater.inflate(R.layout.dialog_manual_observation, null)
        val utm = try {
            UTM.from(Point.point(point.longitude, point.latitude))
        } catch (_: Exception) {
            null
        }
        val mgrs = utm?.toMGRS()
        val utmCode = mgrs?.let(::formatBelgianUtm).orEmpty()
        val quadrant = utm?.let(::getQuadrant500m).orEmpty()
        content.findViewById<android.widget.TextView>(R.id.tv_manual_observation_location).text =
            getString(
                R.string.map_manual_obs_location_format,
                utmCode,
                quadrant,
                point.latitude.toString(),
                point.longitude.toString()
            )

        val scrollView = content.findViewById<android.widget.ScrollView>(R.id.scroll_manual_observation)
        val roundSectionTitle = content.findViewById<android.widget.TextView>(R.id.tv_manual_round_section)
        val roundChipGroup = content.findViewById<ChipGroup>(R.id.cg_manual_round)
        val roundStatusIcon = content.findViewById<android.widget.ImageView>(R.id.iv_manual_round_status)
        val roundStatusHint = content.findViewById<android.widget.TextView>(R.id.tv_manual_round_status_hint)
        val roundWarningView = content.findViewById<android.widget.TextView>(R.id.tv_manual_round_warning)

        val initialResolvedStation = resolveAnchoredObservationStation(locationOverlay?.myLocation)
        val initialStationPoint = initialResolvedStation?.point ?: point
        val initialStationUtm = initialResolvedStation?.utmCode?.ifBlank { null }
            ?: UtmUtil.cellFor(initialStationPoint.latitude, initialStationPoint.longitude)?.hok
            ?: utmCode
        val nowForWarning = System.currentTimeMillis()
        val manualSurveyDate = SurveyNightClock.surveyNightDate(nowForWarning)
        val manualSurveyYear = SurveyNightClock.surveyNightYear(nowForWarning)

        var selectedRound = 0
        var manualExistingRoundDates: Map<Int, List<String>> = emptyMap()
        fun refreshManualRoundStatusUi() {
            val ctx = requireContext()
            if (selectedRound in 1..3) {
                roundStatusIcon.setImageResource(R.drawable.ic_round_status_ok)
                roundStatusIcon.contentDescription = getString(R.string.round_status_ok_desc)
                roundStatusHint.text = getString(R.string.round_status_selected_hint_format, selectedRound)
                roundStatusHint.setTextColor(ContextCompat.getColor(ctx, R.color.vt5_green))
                val warningText = FieldSurveyVisitStore.formatOtherNightWarning(
                    context = ctx,
                    utmCode = initialStationUtm,
                    roundNumber = selectedRound,
                    currentSurveyDate = manualSurveyDate,
                    existingRoundDates = manualExistingRoundDates
                )
                if (warningText != null) {
                    roundWarningView.text = warningText
                    roundWarningView.visibility = View.VISIBLE
                } else {
                    roundWarningView.visibility = View.GONE
                }
            } else {
                roundStatusIcon.setImageResource(R.drawable.ic_round_status_missing)
                roundStatusIcon.contentDescription = getString(R.string.round_status_missing_desc)
                roundStatusHint.text = getString(R.string.round_status_missing_hint)
                roundStatusHint.setTextColor(ContextCompat.getColor(ctx, R.color.vt5_red))
                roundWarningView.visibility = View.GONE
            }
        }
        if (initialStationUtm.isNotBlank()) {
            val appContext = requireContext().applicationContext
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                val loadedDates = runCatching {
                    FieldSurveyVisitStore.existingRoundDatesForUtm(
                        context = appContext,
                        year = manualSurveyYear,
                        utmCode = initialStationUtm
                    )
                }.getOrDefault(emptyMap())
                withContext(Dispatchers.Main) {
                    if (dialog.isShowing && _binding != null) {
                        manualExistingRoundDates = loadedDates
                        refreshManualRoundStatusUi()
                    }
                }
            }
        }
        roundChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedRound = when (checkedIds.firstOrNull()) {
                R.id.chip_manual_round_1 -> 1
                R.id.chip_manual_round_2 -> 2
                R.id.chip_manual_round_3 -> 3
                else -> 0
            }
            refreshManualRoundStatusUi()
        }
        refreshManualRoundStatusUi()

        val timeEdit = content.findViewById<android.widget.EditText>(R.id.et_manual_time)
        timeEdit.setText(currentTime())

        val countChipGroup = content.findViewById<ChipGroup>(R.id.cg_manual_count)
        val countMinusButton = content.findViewById<MaterialButton>(R.id.btn_manual_count_minus)
        val countValueView = content.findViewById<android.widget.TextView>(R.id.tv_manual_count_value)
        val countPlusButton = content.findViewById<MaterialButton>(R.id.btn_manual_count_plus)
        val multiInfoContainer = content.findViewById<View>(R.id.layout_manual_multi_info)
        val multiInfoText = content.findViewById<android.widget.TextView>(R.id.tv_manual_multi_info)
        val multiPlaceSwitch = content.findViewById<SwitchMaterial>(R.id.sw_manual_multi_place)
        val simultaneousCheckbox = content.findViewById<android.widget.CheckBox>(R.id.cb_manual_simultaneous)
        val saveButton = content.findViewById<MaterialButton>(R.id.btn_manual_observation_confirm)

        val maxSimultaneousCount = 20
        var selectedCount = 1
        var isSyncingManualCount = false

        fun refreshManualMultiUi() {
            val isMulti = selectedCount > 1
            val timeLabel = timeEdit.text?.toString()?.trim().orEmpty().ifBlank { currentTime() }
            multiInfoContainer.visibility = if (isMulti) View.VISIBLE else View.GONE
            if (isMulti) {
                multiInfoText.text = getString(
                    R.string.obs_editor_multi_simultaneous_info_pinned,
                    selectedCount,
                    timeLabel,
                    selectedCount - 1
                )
                multiPlaceSwitch.text = getString(
                    R.string.obs_editor_multi_simultaneous_toggle,
                    selectedCount
                )
            }
            saveButton.text = if (isMulti && multiPlaceSwitch.isChecked) {
                getString(R.string.obs_editor_multi_simultaneous_action_next, selectedCount)
            } else {
                getString(R.string.action_save)
            }
        }

        fun setManualCount(newCount: Int) {
            selectedCount = newCount.coerceIn(1, maxSimultaneousCount)
            isSyncingManualCount = true
            countValueView.text = selectedCount.toString()
            countMinusButton.isEnabled = selectedCount > 1
            countMinusButton.alpha = if (selectedCount > 1) 1f else 0.45f
            countPlusButton.isEnabled = selectedCount < maxSimultaneousCount
            countPlusButton.alpha = if (selectedCount < maxSimultaneousCount) 1f else 0.45f
            when (selectedCount) {
                1 -> countChipGroup.check(R.id.chip_manual_count_1)
                2 -> countChipGroup.check(R.id.chip_manual_count_2)
                3 -> countChipGroup.check(R.id.chip_manual_count_3)
                4 -> countChipGroup.check(R.id.chip_manual_count_4)
                else -> countChipGroup.clearCheck()
            }
            isSyncingManualCount = false
            if (selectedCount > 1) {
                simultaneousCheckbox.isChecked = true
            }
            refreshManualMultiUi()
        }

        countChipGroup.isSelectionRequired = false
        countChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isSyncingManualCount) return@setOnCheckedStateChangeListener
            when (checkedIds.firstOrNull()) {
                R.id.chip_manual_count_1 -> setManualCount(1)
                R.id.chip_manual_count_2 -> setManualCount(2)
                R.id.chip_manual_count_3 -> setManualCount(3)
                R.id.chip_manual_count_4 -> setManualCount(4)
                null -> if (selectedCount in 1..4) setManualCount(selectedCount)
            }
        }
        countMinusButton.setOnClickListener {
            if (selectedCount > 1) setManualCount(selectedCount - 1)
        }
        countPlusButton.setOnClickListener {
            if (selectedCount < maxSimultaneousCount) setManualCount(selectedCount + 1)
        }
        multiPlaceSwitch.setOnCheckedChangeListener { _, _ ->
            refreshManualMultiUi()
        }
        timeEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                refreshManualMultiUi()
            }
        })
        setManualCount(1)

        content.findViewById<android.view.View>(R.id.btn_manual_observation_cancel)
            .setOnClickListener { dialog.dismiss() }
        saveButton
            .setOnClickListener {
                if (selectedRound !in 1..3) {
                    refreshManualRoundStatusUi()
                    roundStatusHint.text = getString(R.string.round_required_error)
                    roundStatusHint.setTextColor(ContextCompat.getColor(requireContext(), R.color.vt5_red))
                    scrollView?.post {
                        scrollView.smoothScrollTo(0, (roundSectionTitle.top - 16).coerceAtLeast(0))
                    }
                    android.widget.Toast.makeText(
                        requireContext(),
                        getString(R.string.round_required_error),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }
                val time = timeEdit.text?.toString()?.trim().orEmpty()
                if (!Regex("(?:[01]\\d|2[0-3]):[0-5]\\d").matches(time)) {
                    content.findViewById<TextInputLayout>(
                        R.id.til_manual_time
                    )?.error = getString(R.string.time_format_error)
                    return@setOnClickListener
                }
                content.findViewById<TextInputLayout>(R.id.til_manual_time)?.error = null
                val observationCode = content.findViewById<android.widget.EditText>(R.id.et_manual_code)
                    .text?.toString()?.trim().orEmpty()
                val stationCode = content.findViewById<android.widget.EditText>(R.id.et_manual_station)
                    .text?.toString()?.trim().orEmpty()
                val type = when (content.findViewById<android.widget.RadioGroup>(R.id.rg_manual_type).checkedRadioButtonId) {
                    R.id.rb_manual_type_sight -> "Zicht"
                    R.id.rb_manual_type_both -> "Beide"
                    else -> "Roepend"
                }
                val simultaneous = simultaneousCheckbox.isChecked || selectedCount > 1
                val direction = content.findViewById<android.widget.EditText>(R.id.et_manual_direction)
                    .text?.toString()?.trim().orEmpty()
                val notes = content.findViewById<android.widget.EditText>(R.id.et_manual_notes)
                    .text?.toString()?.trim().orEmpty()
                val resolvedStation = resolveAnchoredObservationStation(locationOverlay?.myLocation)
                val stationPoint = resolvedStation?.point ?: point
                val stationCell = UtmUtil.cellFor(stationPoint.latitude, stationPoint.longitude)
                val stationUtmCode = resolvedStation?.utmCode?.ifBlank { null }
                    ?: stationCell?.hok
                    ?: utmCode
                val stationQuadrant = resolvedStation?.quadrant?.ifBlank { null }
                    ?: stationCell?.kwadrant
                    ?: quadrant
                val now = System.currentTimeMillis()
                val observationDate = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                    .format(Date(now))
                val observedAtMillis = observationTimestamp(observationDate, time, now)
                val computedHeadingAndDistance = resolvedStation?.point?.let { obsLoc ->
                    val start = Location("station").apply {
                        latitude = obsLoc.latitude
                        longitude = obsLoc.longitude
                    }
                    val end = Location("owl").apply {
                        latitude = point.latitude
                        longitude = point.longitude
                    }
                    ((start.bearingTo(end) + 360f) % 360f).toDouble() to start.distanceTo(end).toDouble()
                }
                val resolvedBehavior = when {
                    type == "Zicht" -> ObservationEditorDialog.BEHAVIOR_SIGHT
                    selectedCount >= 2 -> ObservationEditorDialog.BEHAVIOR_DUET_PAIR
                    else -> ObservationEditorDialog.BEHAVIOR_TERRITORIAL_CALL
                }
                val observation = ObservationEntity().apply {
                    id = UUID.randomUUID().toString()
                    roundNumber = selectedRound
                    this.observationCode = observationCode
                    observationTime = time
                    observationType = type
                    behaviorType = resolvedBehavior
                    individualCount = selectedCount
                    this.simultaneous = simultaneous
                    if (computedHeadingAndDistance != null) {
                        headingDegrees = computedHeadingAndDistance.first
                        distanceMeters = computedHeadingAndDistance.second
                        hasDistance = true
                        directionAndDistance = direction.ifBlank {
                            String.format(
                                Locale.getDefault(),
                                "%.0f° · %.0f m",
                                computedHeadingAndDistance.first,
                                computedHeadingAndDistance.second
                            )
                        }
                    } else {
                        directionAndDistance = direction
                    }
                    this.notes = notes
                    species = "Steenuil"
                    this.stationCode = stationCode
                    hasCoordinates = true
                    latitude = point.latitude
                    longitude = point.longitude
                    if (resolvedStation != null) {
                        hasObserverCoordinates = true
                        observerLatitude = resolvedStation.point.latitude
                        observerLongitude = resolvedStation.point.longitude
                    }
                    this.utmCode = utmCode
                    utmQuadrant = quadrant
                    this.mgrs = mgrs?.toString().orEmpty()
                    utmEasting = utm?.easting ?: 0.0
                    utmNorthing = utm?.northing ?: 0.0
                    coordinateSource = "MAP"
                    createdAtMillis = now
                    this.observedAtMillis = observedAtMillis
                }
                if (selectedCount > 1 && multiPlaceSwitch.isChecked) {
                    dialog.dismiss()
                    val activeProtocolStart = ProtocolSessionController.state.value.protocolStartedAtMillis
                        .takeIf { resolvedStation?.isFromActiveProtocol == true && it > 0L }
                        ?: observedAtMillis
                    startSimultaneousPlacementSession(
                        firstObservation = observation,
                        totalExpectedCount = selectedCount,
                        stationPoint = stationPoint,
                        stationUtmCode = stationUtmCode,
                        stationQuadrant = stationQuadrant,
                        stationVisitId = resolvedStation?.stationVisitId.orEmpty(),
                        surveyYear = SurveyNightClock.surveyNightYear(observedAtMillis),
                        surveyDate = SurveyNightClock.surveyNightDate(observedAtMillis),
                        protocolStartedAtMillis = activeProtocolStart,
                        isProtocolObservation = resolvedStation?.isFromActiveProtocol == true
                    )
                    return@setOnClickListener
                }
                saveButton.isEnabled = false
                saveProgress = ProgressDialogHelper.show(
                    requireContext(),
                    getString(R.string.observation_saving_progress)
                )
                saveMapObservation(
                    observation = observation,
                    stationUtmCode = stationUtmCode,
                    stationLatitude = stationPoint.latitude,
                    stationLongitude = stationPoint.longitude,
                    stationVisitId = resolvedStation?.stationVisitId.orEmpty(),
                    isProtocolObservation = resolvedStation?.isFromActiveProtocol == true,
                    onSaved = { roundNumber ->
                        saveProgress?.dismiss()
                        saveProgress = null
                        android.widget.Toast.makeText(
                            requireContext(),
                            getString(R.string.map_manual_obs_saved_round, roundNumber),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        dialog.dismiss()
                    },
                    onFailed = {
                        saveProgress?.dismiss()
                        saveProgress = null
                        saveButton.isEnabled = true
                        android.widget.Toast.makeText(
                            requireContext(),
                            getString(R.string.map_manual_obs_save_failed),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }

        dialog.setContentView(content)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            val margin = (32 * resources.displayMetrics.density).toInt()
            val height = (resources.displayMetrics.heightPixels * 0.85).toInt()
            setLayout(resources.displayMetrics.widthPixels - margin, height)
            NightVisionHelper.applyWindowNightDimming(this, isRedLightMode)
        }
    }

    private fun currentTime(): String =
        java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())

    private fun observationTimestamp(date: String, time: String, fallback: Long): Long =
        try {
            java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                .parse("$date $time")?.time ?: fallback
        } catch (_: Exception) {
            fallback
        }

    private fun useLightMapColors(): Boolean = isDayMode && !isSatelliteMode

    private fun showCompassCalibrationHelp() {
        val context = requireContext()
        val density = resources.displayMetrics.density
        val instructions = android.widget.TextView(context).apply {
            setText(R.string.map_compass_help_body)
            setTextColor(ContextCompat.getColor(context, R.color.vt5_glass_title_text))
            textSize = 16f
        }
        val image = android.widget.ImageView(context).apply {
            setImageResource(R.drawable.smartphone_gps_calibratie)
            contentDescription = getString(R.string.map_compass_help_image_desc)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            maxHeight = (220 * density).toInt()
            layoutParams = android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (12 * density).toInt()
            }
        }
        val content = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((24 * density).toInt(), (8 * density).toInt(), (24 * density).toInt(), 0)
            addView(instructions)
            addView(image)
        }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.map_compass_help_title)
            .setView(android.widget.ScrollView(context).apply { addView(content) })
            .setPositiveButton(R.string.action_understood, null)
            .show()
    }

    private fun showProtocolInfoPopup(
        @androidx.annotation.StringRes titleRes: Int,
        @androidx.annotation.StringRes messageRes: Int
    ) {
        val context = requireContext()
        val view = layoutInflater.inflate(R.layout.dialog_protocol_info, null)
        view.findViewById<android.widget.TextView>(R.id.tv_protocol_info_title).setText(titleRes)
        view.findViewById<android.widget.TextView>(R.id.tv_protocol_info_message).setText(messageRes)
        val dialog = AlertDialog.Builder(context)
            .setView(view)
            .create()
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        view.findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_protocol_info_ok)
            .setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showVoiceInputHelp() {
        val context = requireContext()
        val instructions = android.widget.TextView(context).apply {
            setText(R.string.map_voice_help_body)
            setTextColor(ContextCompat.getColor(context, R.color.vt5_glass_title_text))
            textSize = 16f
        }
        val content = android.widget.FrameLayout(context).apply {
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, (8 * resources.displayMetrics.density).toInt(), padding, 0)
            addView(
                android.widget.ScrollView(context).apply {
                    addView(instructions)
                }
            )
        }
        AlertDialog.Builder(context)
            .setTitle(R.string.map_voice_help_title)
            .setView(content)
            .setPositiveButton(R.string.action_understood, null)
            .show()
    }

    private fun syncThemeChips() {
        if (_binding == null) return
        isSyncingThemeChips = true
        binding.chipDayMode.isChecked = isDayMode && !isSatelliteMode
        binding.chipRedLight.isChecked = isRedLightMode
        binding.chipSatellite.isChecked = isSatelliteMode
        binding.protocolOverlay.chipProtocolDayMode.isChecked = isDayMode && !isSatelliteMode
        binding.protocolOverlay.chipProtocolNightMode.isChecked = !isDayMode && !isSatelliteMode
        isSyncingThemeChips = false
    }

    private fun syncThemeFromPreferencesIfNeeded() {
        val ctx = context ?: return
        val resolvedMode = NightVisionHelper.resolveActiveMode(ctx)
        if (resolvedMode != mapThemeMode) {
            mapThemeMode = resolvedMode
            if (resolvedMode == NightVisionHelper.MapThemeMode.RED_LIGHT) {
                isSatelliteMode = false
            }
            syncThemeChips()
            applyMapTheme()
            refreshObserverMarkerIcon()
            drawUtmGridAround(lastCenter)
        } else {
            activity?.window?.let { window ->
                NightVisionHelper.applyWindowNightDimming(window, isRedLightMode && !isHidden && isResumed)
            }
        }
    }

    private fun applyMapTheme() {
        val map = binding.mapView
        NightVisionHelper.applyToMapView(map, mapThemeMode, isSatelliteMode)
        val lightBg = useLightMapColors()
        val redLight = isRedLightMode
        val ctx = requireContext()
        utmGridOverlay.updateStyle(ctx, lightBg, cachedSubGridDashEffect, redLight)
        completedQuadrantsOverlay.updateTheme(ctx, redLight)
        quadrantLabelsOverlay.updateTheme(ctx, lightBg, redLight)
        observationConnectionsOverlay.updateTheme(ctx, redLight)
        updateCurrentUtmQuadrantProgressUi()
        val activeState = ProtocolSessionController.state.value
        if (activeState.phase != ProtocolPhase.IDLE) {
            updateProtocolOverlayQuadrantProgress(activeState.stationUtmCode)
        }
        activity?.window?.let { window ->
            NightVisionHelper.applyWindowNightDimming(window, redLight && !isHidden && isResumed)
        }
        map.invalidate()
    }

    override fun onConfigurationChanged(newConfig: AndroidConfiguration) {
        super.onConfigurationChanged(newConfig)
        if (_binding != null) {
            val lightBg = useLightMapColors()
            val redLight = isRedLightMode
            val ctx = requireContext()
            utmGridOverlay.updateStyle(ctx, lightBg, cachedSubGridDashEffect, redLight)
            completedQuadrantsOverlay.updateTheme(ctx, redLight)
            quadrantLabelsOverlay.updateTheme(ctx, lightBg, redLight)
            observationConnectionsOverlay.updateTheme(ctx, redLight)
            binding.mapView.invalidate()
        }
    }

    private fun hasLocationPermission(): Boolean {
        val ctx = context ?: return false
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestLocationPermissionIfNeeded() {
        val fineGranted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted) {
            enableMyLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private var sensorListener: android.hardware.SensorEventListener? = null
    private var cachedDeclination: Double = 0.0
    private var cachedDeclinationLocation: GeoPoint? = null
    private var cachedDeclinationAtMillis: Long = 0L
    private val declinationDistanceResults = FloatArray(1)

    private fun magneticDeclinationFor(location: GeoPoint?): Double {
        if (location == null) return cachedDeclination
        val previous = cachedDeclinationLocation
        val shouldRecalculate = if (previous == null) {
            true
        } else {
            Location.distanceBetween(
                previous.latitude,
                previous.longitude,
                location.latitude,
                location.longitude,
                declinationDistanceResults
            )
            declinationDistanceResults[0] > DECLINATION_RECALC_DISTANCE_METERS
        }
        if (shouldRecalculate) {
            val now = System.currentTimeMillis()
            cachedDeclination = android.hardware.GeomagneticField(
                location.latitude.toFloat(),
                location.longitude.toFloat(),
                0f,
                now
            ).declination.toDouble()
            cachedDeclinationLocation = GeoPoint(location.latitude, location.longitude)
            cachedDeclinationAtMillis = now
        }
        return cachedDeclination
    }

    private fun angularDeltaDegrees(a: Float, b: Float): Float {
        val diff = (((a - b) % 360f + 540f) % 360f) - 180f
        return abs(diff)
    }

    // Richting van de bovenkant van het toestel via rotatievector-sensor
    private fun startHeadingSensor(overlay: HeadingArrowOverlay) {
        if (sensorListener != null) return
        val ctx = context ?: return
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val sensor = sm.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR) ?: return
        val r = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : android.hardware.SensorEventListener {
            private var sinAvg = 0.0
            private var cosAvg = 1.0
            private var hasSmoothedHeading = false
            private var hasPublishedHeading = false
            private var lastPublishedHeading = 0f
            private var lastOrientationUpdateElapsedMs = 0L

            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                android.hardware.SensorManager.getRotationMatrixFromVector(r, e.values)
                val headingMatrix = if (abs(r[8]) > 0.7f) {
                    r
                } else {
                    if (!android.hardware.SensorManager.remapCoordinateSystem(
                            r,
                            android.hardware.SensorManager.AXIS_X,
                            android.hardware.SensorManager.AXIS_MINUS_Z,
                            remapped
                        )
                    ) {
                        return
                    }
                    remapped
                }
                android.hardware.SensorManager.getOrientation(headingMatrix, orientation)
                val raw = (Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0
                // Declinatie: magnetisch noorden -> ware noorden (gecached tot >5 km verplaatsing)
                val decl = magneticDeclinationFor(locationOverlay?.myLocation)
                val rad = Math.toRadians(raw + decl)
                if (!hasSmoothedHeading) {
                    sinAvg = Math.sin(rad)
                    cosAvg = Math.cos(rad)
                    hasSmoothedHeading = true
                } else {
                    sinAvg += 0.15 * (Math.sin(rad) - sinAvg)
                    cosAvg += 0.15 * (Math.cos(rad) - cosAvg)
                }
                val smooth = ((Math.toDegrees(Math.atan2(sinAvg, cosAvg)) + 360.0) % 360.0).toFloat()
                currentHeading = smooth
                val nowElapsed = SystemClock.elapsedRealtime()
                val deltaDeg = angularDeltaDegrees(smooth, lastPublishedHeading)
                if (!hasPublishedHeading ||
                    (deltaDeg >= HEADING_DEADBAND_DEGREES &&
                        nowElapsed - lastOrientationUpdateElapsedMs >= HEADING_MIN_UPDATE_INTERVAL_MS)
                ) {
                    hasPublishedHeading = true
                    lastPublishedHeading = smooth
                    lastOrientationUpdateElapsedMs = nowElapsed
                    overlay.onOrientationChanged(smooth, null)
                }
            }

            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        sensorListener = listener
        sm.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI)
    }

    private fun stopHeadingSensor() {
        val l = sensorListener ?: return
        (context?.getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager)
            ?.unregisterListener(l)
        sensorListener = null
    }

    private fun resumeLocationAndCompassIfAllowed() {
        if (_binding == null || isHidden || isOverviewMode) return
        if (!hasLocationPermission()) return
        val loc = locationOverlay
        if (loc == null) {
            enableMyLocation()
            return
        }
        if (!loc.isMyLocationEnabled) {
            loc.enableMyLocation()
        }
        headingOverlay?.let(::startHeadingSensor)
    }

    private fun pauseLocationAndCompass() {
        stopHeadingSensor()
        locationOverlay?.disableMyLocation()
    }

    private fun updateMapOrientation() {
        val map = _binding?.mapView ?: return
        map.mapOrientation = if (isOverviewMode) {
            0f
        } else {
            (360f - currentHeading) % 360f
        }
        map.invalidate()
    }

    private var headingOverlay: HeadingArrowOverlay? = null

    private fun syncHeadingOverlayAnchor(state: ProtocolUiState) {
        val anchored = if (state.phase.isActive &&
            hasValidStationCoordinates(state.stationLatitude, state.stationLongitude)
        ) {
            GeoPoint(state.stationLatitude, state.stationLongitude)
        } else {
            null
        }
        headingOverlay?.setAnchoredStationPoint(anchored)
        _binding?.mapView?.invalidate()
    }

    // The location marker and arrow counter-rotate with the map to stay upright on screen.
    private inner class HeadingArrowOverlay(private val loc: MyLocationNewOverlay) :
        Overlay(), org.osmdroid.views.overlay.compass.IOrientationConsumer {
        @Volatile private var observerIcon = createObserverMarkerBitmap()
        @Volatile private var anchoredStationPoint: GeoPoint? = null
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.RED
        }
        private val path = Path()
        private val screenPoint = ScreenPoint()

        fun setObserverIcon(icon: Bitmap) {
            observerIcon = icon
        }

        fun setAnchoredStationPoint(point: GeoPoint?) {
            anchoredStationPoint = point
        }

        override fun onOrientationChanged(
            orientationToMagneticNorth: Float,
            source: org.osmdroid.views.overlay.compass.IOrientationProvider?
        ) {
            currentHeading = orientationToMagneticNorth
            updateMapOrientation()
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val me = anchoredStationPoint ?: loc.myLocation ?: return
            val pt = mapView.projection.toPixels(me, screenPoint)
            val d = resources.displayMetrics.density
            paint.color = if (isRedLightMode) {
                ContextCompat.getColor(mapView.context, R.color.night_vision_red_accent)
            } else {
                Color.RED
            }
            canvas.save()
            canvas.rotate(-mapView.mapOrientation, pt.x.toFloat(), pt.y.toFloat())
            val icon = observerIcon
            canvas.drawBitmap(
                icon,
                pt.x - icon.width / 2f,
                pt.y - icon.height / 2f,
                iconPaint
            )
            path.reset()
            path.moveTo(pt.x.toFloat(), pt.y - 48 * d)
            path.lineTo(pt.x + 7 * d, pt.y - 26 * d)
            path.lineTo(pt.x.toFloat(), pt.y - 31 * d)
            path.lineTo(pt.x - 7 * d, pt.y - 26 * d)
            path.close()
            canvas.drawPath(path, paint)
            paint.strokeWidth = 3 * d
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(pt.x.toFloat(), pt.y - 26 * d, pt.x.toFloat(), pt.y + 38 * d, paint)
            canvas.restore()
        }
    }

    private fun getLocationMarkerDrawable(): BitmapDrawable {
        return cachedLocationMarkerDrawable ?: BitmapDrawable(
            resources,
            createLocationMarkerBitmap()
        ).also { cachedLocationMarkerDrawable = it }
    }

    // Rood bolletje in het midden
    private fun createLocationMarkerBitmap(): Bitmap {
        val d = resources.displayMetrics.density
        val size = (56 * d).toInt()
        val c = size / 2f
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawCircle(c, c, 8 * d, paint)
        paint.color = Color.RED
        canvas.drawCircle(c, c, 6 * d, paint)
        return bmp
    }

    private fun createObserverMarkerBitmap(): Bitmap {
        val size = (32 * resources.displayMetrics.density).toInt()
        val drawable = ContextCompat.getDrawable(requireContext(), R.drawable.ic_bird_hide)
            ?: error("Bird-hide marker icon is unavailable")
        drawable.mutate()
        when {
            isRedLightMode -> drawable.setTint(
                ContextCompat.getColor(requireContext(), R.color.map_utm_code_red_light_center)
            )
            !isDayMode -> drawable.setTint(Color.WHITE)
        }
        drawable.setBounds(0, 0, size, size)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            drawable.draw(Canvas(bitmap))
        }
    }

    private fun refreshObserverMarkerIcon() {
        if (locationOverlay == null) return
        val icon = createObserverMarkerBitmap()
        headingOverlay?.setObserverIcon(icon)
        binding.mapView.invalidate()
    }

    private fun enableMyLocation() {
        if (locationOverlay != null) return

        val provider = GpsMyLocationProvider(requireContext())
        val overlay = MyLocationNewOverlay(provider, binding.mapView).apply {
            val transparentIcon = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            setPersonIcon(transparentIcon)
            setDirectionIcon(transparentIcon)
            setPersonAnchor(0.5f, 0.5f)
            setDirectionAnchor(0.5f, 0.5f)
            isEnabled = !isOverviewMode
        }

        locationOverlay = overlay
        overlay.runOnFirstFix {
            activity?.runOnUiThread {
                val firstFix = overlay.myLocation
                if (_binding != null && !isOverviewMode && !isHidden && firstFix != null) {
                    binding.mapView.controller.animateTo(firstFix)
                    onFirstGpsFixAvailable(firstFix)
                }
            }
        }
        val arrowOverlay = HeadingArrowOverlay(overlay).apply {
            isEnabled = !isOverviewMode
        }
        headingOverlay = arrowOverlay
        syncHeadingOverlayAnchor(ProtocolSessionController.state.value)
        if (!isOverviewMode && !isHidden) {
            overlay.enableMyLocation()
            startHeadingSensor(arrowOverlay)
        }
        binding.mapView.overlays.add(overlay)
        binding.mapView.overlays.add(arrowOverlay)
        bringMapEventsOverlayToFront()
        binding.mapView.invalidate()
        binding.tvGpsStatus.setText(R.string.map_gps_active_center)
    }

    private fun formatBelgianUtm(mgrs: MGRS): String = UtmUtil.hokFor(mgrs)

    // 1 = linksboven (NW), 2 = rechtsboven (NO), 3 = linksonder (ZW), 4 = rechtsonder (ZO)
    private fun getQuadrant500m(utm: UTM): String {
        val modE = ((utm.easting % 1000.0) + 1000.0) % 1000.0
        val modN = ((utm.northing % 1000.0) + 1000.0) % 1000.0
        val isWest = modE < 500.0
        val isNorth = modN >= 500.0
        return when {
            isNorth && isWest -> "1"
            isNorth && !isWest -> "2"
            !isNorth && isWest -> "3"
            else -> "4"
        }
    }

    private fun updateUtmLabel(point: GeoPoint) {
        val utm = try {
            UTM.from(Point.point(point.longitude, point.latitude))
        } catch (_: Exception) {
            return
        }
        val code = formatBelgianUtm(utm.toMGRS())
        currentDisplayedUtmCode = code
        binding.tvUtmCode.text = getString(R.string.map_utm_quadrant_format, code, getQuadrant500m(utm))
        updateCurrentUtmQuadrantProgressUi()
    }

    private fun resolveSubGridLineEffect(style: String): DashPathEffect? {
        return when (style.trim().lowercase(Locale.ROOT)) {
            "solid" -> null
            "dashed" -> DashPathEffect(floatArrayOf(12f, 10f), 0f)
            "long_dashed" -> DashPathEffect(floatArrayOf(24f, 12f), 0f)
            "dotted" -> DashPathEffect(floatArrayOf(4f, 8f), 0f)
            "dash_dot" -> DashPathEffect(floatArrayOf(16f, 8f, 4f, 8f), 0f)
            "dash_dot_dot" -> DashPathEffect(floatArrayOf(16f, 6f, 4f, 6f, 4f, 6f), 0f)
            else -> {
                val intervals = style.split(",")
                    .mapNotNull { it.trim().toFloatOrNull() }
                    .filter { it > 0f }
                if (intervals.size >= 2 && intervals.size % 2 == 0) {
                    DashPathEffect(intervals.toFloatArray(), 0f)
                } else {
                    DashPathEffect(floatArrayOf(12f, 10f), 0f)
                }
            }
        }
    }

    private data class GridRequestKey(
        val centerLatE5: Long,
        val centerLonE5: Long,
        val minLatE5: Long,
        val maxLatE5: Long,
        val minLonE5: Long,
        val maxLonE5: Long,
        val zoomTenths: Int,
        val hasLayout: Boolean,
        val showSubGrid500m: Boolean,
        val isOverviewMode: Boolean,
        val isLightMap: Boolean,
        val assignedBlockCodes: List<String>,
        val overviewCountSignature: Long
    )

    private data class UtmCellQuad(
        val southWest: GeoPoint,
        val southEast: GeoPoint,
        val northEast: GeoPoint,
        val northWest: GeoPoint,
        val isCenterCell: Boolean
    )

    private data class GeoLineSegment(
        val start: GeoPoint,
        val end: GeoPoint,
        val isCenterCell: Boolean
    )

    private data class GridRenderData(
        val centerUtmCode: String,
        val centerQuadrant: String,
        val centerZone: Int,
        val centerBand: Char,
        val centerLat: Double,
        val centerLon: Double,
        val gridCells: List<UtmCellQuad>,
        val subGridSegments: List<GeoLineSegment>,
        val assignedBlockQuads: List<UtmCellQuad>,
        val cellLabels: List<GridCellLabel>,
        val quadrantLabels: List<QuadrantLabel>
    )

    private fun drawUtmGridAround(center: GeoPoint) {
        val map = _binding?.mapView ?: return
        val centerCopy = GeoPoint(center.latitude, center.longitude)
        lastCenter = centerCopy
        if (!isOverviewMode) fieldMapCenter = centerCopy

        val hasLayout = map.width > 1 && map.height > 1
        val screenSamples = ArrayList<GeoPoint>(if (hasLayout) 100 else 1)
        if (hasLayout) {
            val steps = 24
            val projection = map.projection
            fun addPixel(x: Int, y: Int) {
                val point = projection.fromPixels(x, y)
                screenSamples.add(GeoPoint(point.latitude, point.longitude))
            }
            for (step in 0..steps) {
                val x = map.width * step / steps
                val y = map.height * step / steps
                addPixel(x, 0)
                addPixel(x, map.height)
                addPixel(0, y)
                addPixel(map.width, y)
            }
        } else {
            screenSamples.add(centerCopy)
        }

        val minLat = screenSamples.minOf { it.latitude }
        val maxLat = screenSamples.maxOf { it.latitude }
        val minLon = screenSamples.minOf { it.longitude }
        val maxLon = screenSamples.maxOf { it.longitude }
        val zoomLevel = map.zoomLevelDouble
        val includeSubGrid = showSubGrid500m
        val overviewMode = isOverviewMode
        val lightMap = useLightMapColors()
        val blocksSnapshot = assignedBlocks.toList()
        val locatedCount = if (overviewMode) loadedObservations.count(::hasValidCoordinates) else 0
        val missingCount = if (overviewMode) loadedObservations.size - locatedCount else 0
        val stationCount = if (overviewMode) collectOverviewStationPoints().size else 0
        val overviewSig = if (overviewMode) {
            ((stationCount.toLong() and 0xFFFFFL) shl 40) or
                ((locatedCount.toLong() and 0xFFFFFL) shl 20) or
                (missingCount.toLong() and 0xFFFFFL)
        } else {
            0L
        }

        val requestKey = GridRequestKey(
            centerLatE5 = round(centerCopy.latitude * 1e5).toLong(),
            centerLonE5 = round(centerCopy.longitude * 1e5).toLong(),
            minLatE5 = round(minLat * 1e5).toLong(),
            maxLatE5 = round(maxLat * 1e5).toLong(),
            minLonE5 = round(minLon * 1e5).toLong(),
            maxLonE5 = round(maxLon * 1e5).toLong(),
            zoomTenths = (zoomLevel * 10.0).toInt(),
            hasLayout = hasLayout,
            showSubGrid500m = includeSubGrid,
            isOverviewMode = overviewMode,
            isLightMap = lightMap,
            assignedBlockCodes = blocksSnapshot.map { it.code },
            overviewCountSignature = overviewSig
        )
        if (requestKey == lastGridRequestKey) return
        lastGridRequestKey = requestKey

        gridJob?.cancel()
        gridJob = viewLifecycleOwner.lifecycleScope.launch {
            val renderData = withContext(Dispatchers.Default) {
                computeGridRenderData(
                    center = centerCopy,
                    screenSamples = screenSamples,
                    minLat = minLat,
                    maxLat = maxLat,
                    minLon = minLon,
                    maxLon = maxLon,
                    zoomLevel = zoomLevel,
                    includeSubGrid = includeSubGrid,
                    blocksSnapshot = blocksSnapshot
                )
            } ?: return@launch
            if (_binding == null || SurveyDatabaseProvider.isClosing) return@launch
            applyGridRenderData(
                renderData,
                overviewMode,
                stationCount,
                locatedCount,
                missingCount,
                includeSubGrid
            )
        }
    }

    private suspend fun computeGridRenderData(
        center: GeoPoint,
        screenSamples: List<GeoPoint>,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        zoomLevel: Double,
        includeSubGrid: Boolean,
        blocksSnapshot: List<UtmUtil.AssignedBlock>
    ): GridRenderData? {
        val centerUtm = try {
            UTM.from(Point.point(center.longitude, center.latitude))
        } catch (_: Exception) {
            return null
        }

        val centerMgrs = centerUtm.toMGRS()
        val utmCode = formatBelgianUtm(centerMgrs)
        val quadrant = getQuadrant500m(centerUtm)

        val gridCells = ArrayList<UtmCellQuad>()
        val subGridSegments = ArrayList<GeoLineSegment>()
        val cellLabels = ArrayList<GridCellLabel>()
        val quadrantLabels = ArrayList<QuadrantLabel>()

        val zoneSamples = screenSamples.mapNotNull { point ->
            try {
                UTM.from(Point.point(point.longitude, point.latitude))
            } catch (_: Exception) {
                null
            }
        }.toMutableList().apply { add(centerUtm) }
        val zoneGroups = zoneSamples.groupBy { it.zone to it.hemisphere }

        val centerEastingFloor = floor(centerUtm.easting / 1000.0) * 1000.0
        val centerNorthingFloor = floor(centerUtm.northing / 1000.0) * 1000.0
        val computeSubGrid = includeSubGrid && zoomLevel >= 13.0

        zoneGroups.forEach { (zoneKey, samples) ->
            currentCoroutineContext().ensureActive()
            val (zone, hemisphere) = zoneKey
            val firstEasting = floor(samples.minOf { it.easting } / 1000.0) * 1000.0 - 1000.0
            val lastEasting = floor(samples.maxOf { it.easting } / 1000.0) * 1000.0 + 1000.0
            val firstNorthing = floor(samples.minOf { it.northing } / 1000.0) * 1000.0 - 1000.0
            val lastNorthing = floor(samples.maxOf { it.northing } / 1000.0) * 1000.0 + 1000.0
            val columnCount = ((lastEasting - firstEasting) / 1000.0).toInt() + 1
            val rowCount = ((lastNorthing - firstNorthing) / 1000.0).toInt() + 1
            if (columnCount.toLong() * rowCount > 1200L) {
                android.util.Log.w("MapFragment", "UTM-grid te groot om te tekenen voor zone $zone")
                return@forEach
            }
            var e = firstEasting
            while (e <= lastEasting) {
                currentCoroutineContext().ensureActive()
                var n = firstNorthing
                while (n <= lastNorthing) {
                    try {
                        val sw = UTM(zone, hemisphere, e, n).toPoint()
                        val se = UTM(zone, hemisphere, e + 1000.0, n).toPoint()
                        val ne = UTM(zone, hemisphere, e + 1000.0, n + 1000.0).toPoint()
                        val nw = UTM(zone, hemisphere, e, n + 1000.0).toPoint()
                        val cellCenterUtm = UTM(zone, hemisphere, e + 500.0, n + 500.0)
                        val cellCenter = cellCenterUtm.toPoint()
                        val cellMgrs = cellCenterUtm.toMGRS()
                        val cellCode = formatBelgianUtm(cellMgrs)
                        val gridCode = if (zoneGroups.size > 1) {
                            "${cellMgrs.zone}${cellMgrs.band} $cellCode"
                        } else {
                            cellCode
                        }
                        val isCenterCell = centerUtm.zone == zone &&
                                centerEastingFloor == e &&
                                centerNorthingFloor == n
                        val southWest = GeoPoint(sw.latitude, sw.longitude)
                        val southEast = GeoPoint(se.latitude, se.longitude)
                        val northEast = GeoPoint(ne.latitude, ne.longitude)
                        val northWest = GeoPoint(nw.latitude, nw.longitude)
                        gridCells.add(UtmCellQuad(southWest, southEast, northEast, northWest, isCenterCell))

                        val cellCenterGeo = GeoPoint(cellCenter.latitude, cellCenter.longitude)
                        if (cellCenterGeo.latitude in minLat..maxLat &&
                            cellCenterGeo.longitude in minLon..maxLon
                        ) {
                            cellLabels.add(
                                GridCellLabel(
                                    gridCode,
                                    cellCenterGeo,
                                    southWest,
                                    southEast,
                                    isCenterCell
                                )
                            )
                        }

                        if (computeSubGrid) {
                            val midSouth = UTM(zone, hemisphere, e + 500.0, n).toPoint()
                            val midNorth = UTM(zone, hemisphere, e + 500.0, n + 1000.0).toPoint()
                            val midWest = UTM(zone, hemisphere, e, n + 500.0).toPoint()
                            val midEast = UTM(zone, hemisphere, e + 1000.0, n + 500.0).toPoint()
                            subGridSegments.add(
                                GeoLineSegment(
                                    GeoPoint(midSouth.latitude, midSouth.longitude),
                                    GeoPoint(midNorth.latitude, midNorth.longitude),
                                    isCenterCell
                                )
                            )
                            subGridSegments.add(
                                GeoLineSegment(
                                    GeoPoint(midWest.latitude, midWest.longitude),
                                    GeoPoint(midEast.latitude, midEast.longitude),
                                    isCenterCell
                                )
                            )

                            val q1 = UTM(zone, hemisphere, e + 250.0, n + 750.0).toPoint()
                            val q2 = UTM(zone, hemisphere, e + 750.0, n + 750.0).toPoint()
                            val q3 = UTM(zone, hemisphere, e + 250.0, n + 250.0).toPoint()
                            val q4 = UTM(zone, hemisphere, e + 750.0, n + 250.0).toPoint()
                            quadrantLabels.add(QuadrantLabel("1", GeoPoint(q1.latitude, q1.longitude), isCenterCell))
                            quadrantLabels.add(QuadrantLabel("2", GeoPoint(q2.latitude, q2.longitude), isCenterCell))
                            quadrantLabels.add(QuadrantLabel("3", GeoPoint(q3.latitude, q3.longitude), isCenterCell))
                            quadrantLabels.add(QuadrantLabel("4", GeoPoint(q4.latitude, q4.longitude), isCenterCell))
                        }
                    } catch (ex: Exception) {
                        android.util.Log.w("MapFragment", "UTM-hok kon niet worden getekend", ex)
                    }
                    n += 1000.0
                }
                e += 1000.0
            }
        }

        val assignedBlockQuads = ArrayList<UtmCellQuad>(blocksSnapshot.size)
        blocksSnapshot.forEach { block ->
            currentCoroutineContext().ensureActive()
            try {
                val southWest = UTM(
                    block.zone,
                    block.hemisphere,
                    block.easting,
                    block.northing
                ).toPoint()
                val southEast = UTM(
                    block.zone,
                    block.hemisphere,
                    block.easting + 1000.0,
                    block.northing
                ).toPoint()
                val northEast = UTM(
                    block.zone,
                    block.hemisphere,
                    block.easting + 1000.0,
                    block.northing + 1000.0
                ).toPoint()
                val northWest = UTM(
                    block.zone,
                    block.hemisphere,
                    block.easting,
                    block.northing + 1000.0
                ).toPoint()
                assignedBlockQuads.add(
                    UtmCellQuad(
                        GeoPoint(southWest.latitude, southWest.longitude),
                        GeoPoint(southEast.latitude, southEast.longitude),
                        GeoPoint(northEast.latitude, northEast.longitude),
                        GeoPoint(northWest.latitude, northWest.longitude),
                        isCenterCell = false
                    )
                )
            } catch (error: IllegalArgumentException) {
                android.util.Log.e(
                    "MapFragment",
                    "Toegewezen UTM-hok ${block.code} kon niet worden getekend",
                    error
                )
            }
        }

        return GridRenderData(
            centerUtmCode = utmCode,
            centerQuadrant = quadrant,
            centerZone = centerMgrs.zone,
            centerBand = centerMgrs.band,
            centerLat = center.latitude,
            centerLon = center.longitude,
            gridCells = gridCells,
            subGridSegments = subGridSegments,
            assignedBlockQuads = assignedBlockQuads,
            cellLabels = cellLabels,
            quadrantLabels = quadrantLabels
        )
    }

    private fun applyGridRenderData(
        data: GridRenderData,
        overviewMode: Boolean,
        stationCount: Int,
        locatedCount: Int,
        missingCount: Int,
        includeSubGrid: Boolean
    ) {
        currentDisplayedUtmCode = data.centerUtmCode
        binding.tvUtmCode.text = getString(
            R.string.map_utm_quadrant_format,
            data.centerUtmCode,
            data.centerQuadrant
        )
        updateCurrentUtmQuadrantProgressUi()
        binding.tvGpsStatus.text = if (overviewMode) {
            formatOverviewStatusText(
                stationCount = stationCount,
                locatedObservationCount = locatedCount,
                missingObservationCount = missingCount
            )
        } else {
            getString(
                R.string.map_zone_lat_lon_format,
                data.centerZone,
                data.centerBand,
                data.centerLat,
                data.centerLon
            )
        }

        utmGridOverlay.setRenderData(data)
        utmGridOverlay.setShowSubGrid500m(includeSubGrid)
        quadrantLabelsOverlay.setGridCellLabels(data.cellLabels)
        quadrantLabelsOverlay.setLabels(data.quadrantLabels)
        quadrantLabelsOverlay.setShowQuadrantLabels(includeSubGrid)
        quadrantLabelsOverlay.isEnabled = true
        binding.mapView.invalidate()
    }

    private fun loadAssignedBlocks() {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val profile = UserProfileStore.read(context)
                if (_binding == null) return@launch
                assignedBlocks = profile.assignedUtmBlocks.mapNotNull { code ->
                    UtmUtil.parseAssignedBlock(code).also { block ->
                        if (block == null) {
                            android.util.Log.e(
                                "MapFragment",
                                "Ongeldige toegewezen UTM-hokcode in DataStore: $code"
                            )
                        }
                    }
                }.distinctBy { it.code }
                assignedQuadrantPointsOverlay.setPoints(
                    profile.assignedQuadrants.map { GeoPoint(it.latitude, it.longitude) }
                )
                refreshStationStatusOverlay()
                assignedQuadrantPointsOverlay.setHomeLocation(
                    profile.homeLocation?.let { GeoPoint(it.latitude, it.longitude) }
                )
                drawUtmGridAround(lastCenter)
                binding.mapView.invalidate()
            } catch (error: IOException) {
                android.util.Log.e("MapFragment", "UTM-hokken laden uit DataStore mislukt", error)
                if (_binding != null) {
                    android.widget.Toast.makeText(
                        requireContext(),
                        getString(R.string.map_assigned_utm_load_failed),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isHidden) {
            binding.mapView.onResume()
            syncThemeFromPreferencesIfNeeded()
            resumeLocationAndCompassIfAllowed()
            if (ObservationDataEvents.dataVersion.value != lastLoadedDataVersion) {
                loadRoomObservations()
            }
            loadAssignedBlocks()
            pendingLaunchMode?.let { mode ->
                pendingLaunchMode = null
                consumeLaunchMode(mode)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        activity?.window?.let { NightVisionHelper.applyWindowNightDimming(it, false) }
        if (gridJob?.isActive == true) {
            lastGridRequestKey = null
        }
        gridJob?.cancel()
        gridJob = null
        pauseLocationAndCompass()
        binding.mapView.onPause()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (_binding == null) return
        if (hidden) {
            activity?.window?.let { NightVisionHelper.applyWindowNightDimming(it, false) }
            if (gridJob?.isActive == true) {
                lastGridRequestKey = null
            }
            gridJob?.cancel()
            gridJob = null
            pauseLocationAndCompass()
            binding.mapView.onPause()
        } else if (isResumed) {
            binding.mapView.onResume()
            syncThemeFromPreferencesIfNeeded()
            resumeLocationAndCompassIfAllowed()
            if (ObservationDataEvents.dataVersion.value != lastLoadedDataVersion) {
                loadRoomObservations()
            }
            loadAssignedBlocks()
            pendingLaunchMode?.let { mode ->
                pendingLaunchMode = null
                consumeLaunchMode(mode)
            }
        }
    }

    override fun onDestroyView() {
        activity?.window?.let { window ->
            NightVisionHelper.applyWindowNightDimming(window, false)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        gridJob?.cancel()
        gridJob = null
        lastGridRequestKey = null
        recognizer?.destroy()
        recognizer = null
        resetVoiceCaptureState()
        pauseLocationAndCompass()
        locationOverlay = null
        headingOverlay = null
        mapEventsOverlay = null
        observationMarkers.clear()
        observationConnections.clear()
        simultaneousPreviewMarkers.clear()
        simultaneousPlacementSession = null
        observationConnectionsOverlay.setConnections(emptyList())
        observationConnectionsOverlay.setSimultaneousLinks(emptyList())
        observationConnectionsOverlay.setMarkerLabels(emptyList())
        completedQuadrantsOverlay.setQuadrants(emptyList())
        protocolDistanceRingsOverlay.setCenter(null)
        cachedLocationMarkerDrawable = null
        pendingLocationPick = null
        activeOwlPickRequest = null
        pendingProtocolStart = null
        pendingAutoStartProtocolOnFirstGpsFix = false
        isStartingProtocol = false
        _binding = null
        super.onDestroyView()
    }

    private class UtmGridCanvasOverlay : Overlay() {
        private var renderData: GridRenderData? = null
        private var showSubGrid500m: Boolean = true

        private val p0 = ScreenPoint()
        private val p1 = ScreenPoint()
        private val p2 = ScreenPoint()
        private val p3 = ScreenPoint()

        private val otherCellsPath = Path()
        private val centerCellPath = Path()
        private val otherSubGridPath = Path()
        private val centerSubGridPath = Path()
        private val assignedBlocksPath = Path()

        private val centerCellStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.parseColor("#1B5E20")
        }
        private val otherCellStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#801B5E20")
        }
        private val centerCellFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#201B5E20")
        }
        private val subCenterStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        private val subOtherStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        private val assignedBlockStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }

        fun setRenderData(data: GridRenderData) {
            renderData = data
        }

        fun setShowSubGrid500m(show: Boolean) {
            showSubGrid500m = show
        }

        fun updateStyle(
            context: Context,
            lightBg: Boolean,
            dashEffect: DashPathEffect?,
            isRedLight: Boolean = false
        ) {
            if (isRedLight) {
                centerCellStrokePaint.color = ContextCompat.getColor(context, R.color.map_grid_red_light_center)
                otherCellStrokePaint.color = ContextCompat.getColor(context, R.color.map_grid_red_light_other)
                centerCellFillPaint.color = ContextCompat.getColor(context, R.color.map_grid_red_light_fill)
                subCenterStrokePaint.color = ContextCompat.getColor(context, R.color.map_subgrid_500m_red_light_center)
                subOtherStrokePaint.color = ContextCompat.getColor(context, R.color.map_subgrid_500m_red_light_other)
                assignedBlockStrokePaint.color = ContextCompat.getColor(context, R.color.map_assigned_block_red_light_stroke)
            } else {
                centerCellStrokePaint.color = if (lightBg) Color.parseColor("#1B5E20") else Color.parseColor("#8FC99E")
                otherCellStrokePaint.color = if (lightBg) Color.parseColor("#801B5E20") else Color.parseColor("#668FC99E")
                centerCellFillPaint.color = if (lightBg) Color.parseColor("#201B5E20") else Color.parseColor("#268FC99E")
                subCenterStrokePaint.color = ContextCompat.getColor(context, R.color.map_subgrid_500m_center_stroke)
                subOtherStrokePaint.color = ContextCompat.getColor(context, R.color.map_subgrid_500m_other_stroke)
                assignedBlockStrokePaint.color = ContextCompat.getColor(context, R.color.vt5_orange)
            }
            subCenterStrokePaint.pathEffect = dashEffect
            subOtherStrokePaint.pathEffect = dashEffect
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val data = renderData ?: return
            val projection = mapView.projection

            otherCellsPath.reset()
            centerCellPath.reset()
            var hasOtherCells = false
            var hasCenterCell = false

            val cells = data.gridCells
            for (i in 0 until cells.size) {
                val cell = cells[i]
                projection.toPixels(cell.southWest, p0)
                projection.toPixels(cell.southEast, p1)
                projection.toPixels(cell.northEast, p2)
                projection.toPixels(cell.northWest, p3)
                val targetPath = if (cell.isCenterCell) {
                    hasCenterCell = true
                    centerCellPath
                } else {
                    hasOtherCells = true
                    otherCellsPath
                }
                targetPath.moveTo(p0.x.toFloat(), p0.y.toFloat())
                targetPath.lineTo(p1.x.toFloat(), p1.y.toFloat())
                targetPath.lineTo(p2.x.toFloat(), p2.y.toFloat())
                targetPath.lineTo(p3.x.toFloat(), p3.y.toFloat())
                targetPath.close()
            }
            if (hasOtherCells) {
                canvas.drawPath(otherCellsPath, otherCellStrokePaint)
            }
            if (hasCenterCell) {
                canvas.drawPath(centerCellPath, centerCellFillPaint)
                canvas.drawPath(centerCellPath, centerCellStrokePaint)
            }

            if (showSubGrid500m && mapView.zoomLevelDouble >= 13.0) {
                otherSubGridPath.reset()
                centerSubGridPath.reset()
                var hasOtherSub = false
                var hasCenterSub = false
                val segments = data.subGridSegments
                for (i in 0 until segments.size) {
                    val seg = segments[i]
                    projection.toPixels(seg.start, p0)
                    projection.toPixels(seg.end, p1)
                    val targetPath = if (seg.isCenterCell) {
                        hasCenterSub = true
                        centerSubGridPath
                    } else {
                        hasOtherSub = true
                        otherSubGridPath
                    }
                    targetPath.moveTo(p0.x.toFloat(), p0.y.toFloat())
                    targetPath.lineTo(p1.x.toFloat(), p1.y.toFloat())
                }
                if (hasOtherSub) {
                    canvas.drawPath(otherSubGridPath, subOtherStrokePaint)
                }
                if (hasCenterSub) {
                    canvas.drawPath(centerSubGridPath, subCenterStrokePaint)
                }
            }

            val assignedQuads = data.assignedBlockQuads
            if (assignedQuads.isNotEmpty()) {
                assignedBlocksPath.reset()
                for (i in 0 until assignedQuads.size) {
                    val quad = assignedQuads[i]
                    projection.toPixels(quad.southWest, p0)
                    projection.toPixels(quad.southEast, p1)
                    projection.toPixels(quad.northEast, p2)
                    projection.toPixels(quad.northWest, p3)
                    assignedBlocksPath.moveTo(p0.x.toFloat(), p0.y.toFloat())
                    assignedBlocksPath.lineTo(p1.x.toFloat(), p1.y.toFloat())
                    assignedBlocksPath.lineTo(p2.x.toFloat(), p2.y.toFloat())
                    assignedBlocksPath.lineTo(p3.x.toFloat(), p3.y.toFloat())
                    assignedBlocksPath.close()
                }
                canvas.drawPath(assignedBlocksPath, assignedBlockStrokePaint)
            }
        }
    }

    private inner class AssignedQuadrantPointsOverlay : Overlay() {
        private val screenPoint = ScreenPoint()
        private val checkPath = Path()
        private var centers: List<GeoPoint> = emptyList()
        private var standplaatsen: List<GeoPoint> = emptyList()
        private var homeLocation: GeoPoint? = null
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 120, 210)
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
        }
        private val homePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 169, 77)
            style = Paint.Style.FILL
        }
        private val homeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            isFakeBoldText = true
            setShadowLayer(3f, 1f, 1f, Color.BLACK)
        }
        private val standplaatsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val standplaatsStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
        }
        private val checkStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        fun setPoints(points: List<GeoPoint>) {
            centers = points
        }

        fun setStandplaatsen(points: List<GeoPoint>) {
            standplaatsen = points
        }

        fun setHomeLocation(point: GeoPoint?) {
            homeLocation = point
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val ctx = mapView.context
            val density = resources.displayMetrics.density
            val radius = 4f * density
            strokePaint.strokeWidth = 1.5f * density
            standplaatsStrokePaint.strokeWidth = 1.5f * density
            checkStrokePaint.strokeWidth = 2f * density
            homeLabelPaint.textSize = 13f * density
            val projection = mapView.projection
            for (i in 0 until centers.size) {
                projection.toPixels(centers[i], screenPoint)
                canvas.drawCircle(
                    screenPoint.x.toFloat(),
                    screenPoint.y.toFloat(),
                    radius,
                    fillPaint
                )
                canvas.drawCircle(
                    screenPoint.x.toFloat(),
                    screenPoint.y.toFloat(),
                    radius,
                    strokePaint
                )
            }
            homeLocation?.let { location ->
                projection.toPixels(location, screenPoint)
                val homeRadius = 7f * density
                canvas.drawCircle(
                    screenPoint.x.toFloat(),
                    screenPoint.y.toFloat(),
                    homeRadius,
                    homePaint
                )
                canvas.drawCircle(
                    screenPoint.x.toFloat(),
                    screenPoint.y.toFloat(),
                    homeRadius,
                    strokePaint
                )
                canvas.drawText(
                    "Thuis",
                    screenPoint.x + 10f * density,
                    screenPoint.y - 8f * density,
                    homeLabelPaint
                )
            }

            if (!isOverviewMode) return

            val redLight = isRedLightMode
            standplaatsPaint.color = ContextCompat.getColor(
                ctx,
                if (redLight) R.color.night_vision_red_accent else R.color.map_station_visited_observation
            )
            val outlineAndCheckColor = if (redLight) {
                ContextCompat.getColor(ctx, R.color.night_vision_red_chip_checked_text)
            } else {
                Color.WHITE
            }
            standplaatsStrokePaint.color = outlineAndCheckColor
            checkStrokePaint.color = outlineAndCheckColor

            val visitedRadius = 8f * density
            for (i in 0 until standplaatsen.size) {
                projection.toPixels(standplaatsen[i], screenPoint)
                val cx = screenPoint.x.toFloat()
                val cy = screenPoint.y.toFloat()
                canvas.drawCircle(cx, cy, visitedRadius, standplaatsPaint)
                canvas.drawCircle(cx, cy, visitedRadius, standplaatsStrokePaint)
                checkPath.reset()
                checkPath.moveTo(cx - 3.2f * density, cy + 0.2f * density)
                checkPath.lineTo(cx - 0.8f * density, cy + 2.8f * density)
                checkPath.lineTo(cx + 3.8f * density, cy - 2.6f * density)
                canvas.drawPath(checkPath, checkStrokePaint)
            }
        }
    }

    private class ProtocolDistanceRingsOverlay : Overlay() {
        private var stationCenter: GeoPoint? = null
        private val centerPx = ScreenPoint()
        private val edgePx = ScreenPoint()
        private var cachedDensity: Float = -1f

        private val ringFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val ringStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val centerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
        }
        private val labelHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D9080E14")
            style = Paint.Style.STROKE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        private val distancesMeters = listOf(100.0, 250.0, 500.0)
        private val labels = listOf("100 m", "250 m", "500 m")

        fun setCenter(center: GeoPoint?) {
            stationCenter = center
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val center = stationCenter ?: return
            val ctx = mapView.context
            val density = ctx.resources.displayMetrics.density
            if (density != cachedDensity) {
                cachedDensity = density
                ringStrokePaint.color = ContextCompat.getColor(ctx, R.color.map_distance_ring_stroke)
                ringStrokePaint.strokeWidth = 2f * density
                ringStrokePaint.pathEffect = DashPathEffect(floatArrayOf(10f * density, 7f * density), 0f)
                ringFillPaint.color = ContextCompat.getColor(ctx, R.color.map_distance_ring_fill)
                centerDotPaint.color = ContextCompat.getColor(ctx, R.color.vt5_glass_cyan_bright)
                centerStrokePaint.strokeWidth = 2f * density
                labelTextPaint.textSize = 11.5f * density
                labelHaloPaint.textSize = 11.5f * density
                labelHaloPaint.strokeWidth = 3.5f * density
            }

            val projection = mapView.projection
            projection.toPixels(center, centerPx)
            val cx = centerPx.x.toFloat()
            val cy = centerPx.y.toFloat()

            for (index in distancesMeters.indices) {
                val radiusMeters = distancesMeters[index]
                val eastPoint = center.destinationPoint(radiusMeters, 90.0)
                projection.toPixels(eastPoint, edgePx)
                val radiusPx = kotlin.math.hypot(
                    (edgePx.x - centerPx.x).toDouble(),
                    (edgePx.y - centerPx.y).toDouble()
                ).toFloat()
                if (radiusPx < 4f) continue
                if (index == 0) {
                    canvas.drawCircle(cx, cy, radiusPx, ringFillPaint)
                }
                canvas.drawCircle(cx, cy, radiusPx, ringStrokePaint)
                val labelY = cy - radiusPx - 4f * density
                canvas.drawText(labels[index], cx, labelY, labelHaloPaint)
                canvas.drawText(labels[index], cx, labelY, labelTextPaint)
            }

            val dotRadius = 5.5f * density
            canvas.drawCircle(cx, cy, dotRadius, centerDotPaint)
            canvas.drawCircle(cx, cy, dotRadius, centerStrokePaint)
        }
    }

    private data class ObservationConnection(
        val observationId: String,
        val from: GeoPoint,
        val to: GeoPoint,
        val simultaneous: Boolean
    )

    private data class SimultaneousLink(
        val from: GeoPoint,
        val to: GeoPoint
    )

    private data class ObservationMarkerLabel(
        val position: GeoPoint,
        val code: String,
        val isSimultaneous: Boolean
    )

    private class ObservationConnectionsOverlay : Overlay() {
        private var connections: List<ObservationConnection> = emptyList()
        private var simultaneousLinks: List<SimultaneousLink> = emptyList()
        private var markerLabels: List<ObservationMarkerLabel> = emptyList()
        private val startPoint = ScreenPoint()
        private val endPoint = ScreenPoint()
        private val arrowPath = Path()
        private var cachedDensity: Float = -1f
        private var redLightMode: Boolean = false
        private var themeInitialized: Boolean = false
        private val connectionColorDefault = Color.parseColor("#FFFFC107")
        private val solidLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = connectionColorDefault
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = connectionColorDefault
            style = Paint.Style.FILL
        }
        private val simultaneousCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC0D1110")
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val simultaneousDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF22C55E")
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val simultaneousArrowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC0D1110")
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        private val simultaneousArrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF22C55E")
            style = Paint.Style.FILL
        }
        private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6121A24")
            style = Paint.Style.FILL
        }
        private val labelBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF38BDF8")
            style = Paint.Style.STROKE
        }
        private val labelSimBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF22C55E")
            style = Paint.Style.STROKE
        }
        private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        fun updateTheme(context: Context, isRedLight: Boolean) {
            redLightMode = isRedLight
            themeInitialized = true
            applyThemeColors(context)
        }

        private fun applyThemeColors(context: Context) {
            val connColor = if (redLightMode) {
                ContextCompat.getColor(context, R.color.map_navigation_current_red_light)
            } else {
                connectionColorDefault
            }
            val simColor = ContextCompat.getColor(
                context,
                if (redLightMode) R.color.map_simultaneous_line_red_light else R.color.map_simultaneous_line
            )
            val casingColor = if (redLightMode) {
                Color.parseColor("#CC0A0000")
            } else {
                Color.parseColor("#CC0D1110")
            }
            solidLinePaint.color = connColor
            arrowPaint.color = connColor
            simultaneousCasingPaint.color = casingColor
            simultaneousDashedPaint.color = simColor
            simultaneousArrowOutlinePaint.color = casingColor
            simultaneousArrowFillPaint.color = simColor
            labelSimBorderPaint.color = simColor
            labelBorderPaint.color = ContextCompat.getColor(
                context,
                if (redLightMode) R.color.night_vision_red_accent else R.color.vt5_glass_cyan_bright
            )
            labelBgPaint.color = if (redLightMode) {
                Color.parseColor("#E61A0505")
            } else {
                Color.parseColor("#E6121A24")
            }
            labelTextPaint.color = if (redLightMode) {
                ContextCompat.getColor(context, R.color.night_vision_red_chip_checked_text)
            } else {
                Color.WHITE
            }
        }

        fun setConnections(newConnections: List<ObservationConnection>) {
            connections = newConnections
        }

        fun setSimultaneousLinks(newLinks: List<SimultaneousLink>) {
            simultaneousLinks = newLinks
        }

        fun setMarkerLabels(newLabels: List<ObservationMarkerLabel>) {
            markerLabels = newLabels
        }

        private fun drawSimultaneousArrowHead(
            canvas: Canvas,
            tipX: Float,
            tipY: Float,
            dirX: Float,
            dirY: Float,
            headLength: Float,
            halfWidth: Float
        ) {
            val baseX = tipX - dirX * headLength
            val baseY = tipY - dirY * headLength
            val sideX = -dirY * halfWidth
            val sideY = dirX * halfWidth
            arrowPath.reset()
            arrowPath.moveTo(tipX, tipY)
            arrowPath.lineTo(baseX + sideX, baseY + sideY)
            arrowPath.lineTo(baseX - sideX, baseY - sideY)
            arrowPath.close()
            canvas.drawPath(arrowPath, simultaneousArrowOutlinePaint)
            canvas.drawPath(arrowPath, simultaneousArrowFillPaint)
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val items = connections
            val simLinks = simultaneousLinks
            val labels = markerLabels
            if (items.isEmpty() && simLinks.isEmpty() && labels.isEmpty()) return
            val ctx = mapView.context
            if (!themeInitialized) {
                themeInitialized = true
                applyThemeColors(ctx)
            }
            val density = ctx.resources.displayMetrics.density
            if (density != cachedDensity) {
                cachedDensity = density
                solidLinePaint.strokeWidth = 3.5f * density
                val dashPattern = DashPathEffect(floatArrayOf(12f * density, 9f * density), 0f)
                simultaneousCasingPaint.strokeWidth = 6.5f * density
                simultaneousCasingPaint.pathEffect = dashPattern
                simultaneousDashedPaint.strokeWidth = 4f * density
                simultaneousDashedPaint.pathEffect = dashPattern
                simultaneousArrowOutlinePaint.strokeWidth = 2f * density
                labelBorderPaint.strokeWidth = 1.5f * density
                labelSimBorderPaint.strokeWidth = 1.8f * density
                labelTextPaint.textSize = 12f * density
            }
            val headLength = 14f * density
            val halfWidth = 7f * density
            val simRetract = 10f * density
            val simHeadLength = 11f * density
            val simHalfWidth = 5.5f * density
            val projection = mapView.projection

            // 1. Richtingspijl standplaats -> exemplaar: volle gele lijn met pijlpunt bij exemplaar
            for (i in 0 until items.size) {
                val connection = items[i]
                projection.toPixels(connection.from, startPoint)
                projection.toPixels(connection.to, endPoint)
                val sx = startPoint.x.toFloat()
                val sy = startPoint.y.toFloat()
                val ex = endPoint.x.toFloat()
                val ey = endPoint.y.toFloat()
                val dx = ex - sx
                val dy = ey - sy
                val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                if (length < 1f) continue
                canvas.drawLine(sx, sy, ex, ey, solidLinePaint)

                val unitX = dx / length
                val unitY = dy / length
                val baseX = ex - unitX * headLength
                val baseY = ey - unitY * headLength
                val sideX = -unitY * halfWidth
                val sideY = unitX * halfWidth
                arrowPath.reset()
                arrowPath.moveTo(ex, ey)
                arrowPath.lineTo(baseX + sideX, baseY + sideY)
                arrowPath.lineTo(baseX - sideX, baseY - sideY)
                arrowPath.close()
                canvas.drawPath(arrowPath, arrowPaint)
            }

            // 2. Groene 'dashed' pijl (◄- - - -►) tussen elk dichtstbijzijnd simultaan exemplaar
            for (i in 0 until simLinks.size) {
                val link = simLinks[i]
                projection.toPixels(link.from, startPoint)
                projection.toPixels(link.to, endPoint)
                val sx = startPoint.x.toFloat()
                val sy = startPoint.y.toFloat()
                val ex = endPoint.x.toFloat()
                val ey = endPoint.y.toFloat()
                val dx = ex - sx
                val dy = ey - sy
                val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                if (length < 2f) continue

                if (length > simRetract * 2f + 4f * density) {
                    val unitX = dx / length
                    val unitY = dy / length
                    val tipAX = sx + unitX * simRetract
                    val tipAY = sy + unitY * simRetract
                    val tipBX = ex - unitX * simRetract
                    val tipBY = ey - unitY * simRetract

                    val lineInset = if (length > (simRetract + simHeadLength) * 2f) {
                        simHeadLength * 0.7f
                    } else {
                        0f
                    }
                    val lineStartX = tipAX + unitX * lineInset
                    val lineStartY = tipAY + unitY * lineInset
                    val lineEndX = tipBX - unitX * lineInset
                    val lineEndY = tipBY - unitY * lineInset

                    canvas.drawLine(lineStartX, lineStartY, lineEndX, lineEndY, simultaneousCasingPaint)
                    canvas.drawLine(lineStartX, lineStartY, lineEndX, lineEndY, simultaneousDashedPaint)

                    drawSimultaneousArrowHead(
                        canvas = canvas,
                        tipX = tipAX,
                        tipY = tipAY,
                        dirX = -unitX,
                        dirY = -unitY,
                        headLength = simHeadLength,
                        halfWidth = simHalfWidth
                    )
                    drawSimultaneousArrowHead(
                        canvas = canvas,
                        tipX = tipBX,
                        tipY = tipBY,
                        dirX = unitX,
                        dirY = unitY,
                        headLength = simHeadLength,
                        halfWidth = simHalfWidth
                    )
                } else {
                    canvas.drawLine(sx, sy, ex, ey, simultaneousCasingPaint)
                    canvas.drawLine(sx, sy, ex, ey, simultaneousDashedPaint)
                }
            }

            // 3. Waarnemingslabels (A, B, ...) naast/boven elke uilenmarker
            val badgePaddingH = 6f * density
            val badgeHeight = 18f * density
            val badgeRadius = 9f * density
            val offsetX = 16f * density
            val offsetY = -16f * density
            val textYOffset = (labelTextPaint.descent() + labelTextPaint.ascent()) / 2f
            for (i in 0 until labels.size) {
                val label = labels[i]
                projection.toPixels(label.position, startPoint)
                val cx = startPoint.x.toFloat() + offsetX
                val cy = startPoint.y.toFloat() + offsetY
                val textWidth = labelTextPaint.measureText(label.code)
                val halfW = maxOf(badgeRadius, textWidth / 2f + badgePaddingH)
                val halfH = badgeHeight / 2f
                canvas.drawRoundRect(
                    cx - halfW,
                    cy - halfH,
                    cx + halfW,
                    cy + halfH,
                    badgeRadius,
                    badgeRadius,
                    labelBgPaint
                )
                canvas.drawRoundRect(
                    cx - halfW,
                    cy - halfH,
                    cx + halfW,
                    cy + halfH,
                    badgeRadius,
                    badgeRadius,
                    if (label.isSimultaneous) labelSimBorderPaint else labelBorderPaint
                )
                canvas.drawText(label.code, cx, cy - textYOffset, labelTextPaint)
            }
        }
    }

    private data class QuadrantLabel(
        val text: String,
        val position: GeoPoint,
        val isCenterCell: Boolean
    )

    private data class GridCellLabel(
        val text: String,
        val position: GeoPoint,
        val southWest: GeoPoint,
        val southEast: GeoPoint,
        val isCenterCell: Boolean
    )

    private class QuadrantLabelsOverlay : Overlay() {
        private var labels: List<QuadrantLabel> = emptyList()
        private var gridCellLabels: List<GridCellLabel> = emptyList()
        private var showQuadrantLabels: Boolean = true
        private val screenPoint = ScreenPoint()
        private val westPoint = ScreenPoint()
        private val eastPoint = ScreenPoint()
        private var lightBackground: Boolean = false
        private var redLightMode: Boolean = false
        private var themeInitialized: Boolean = false
        private var baseUtmTextSize: Float = 0f
        private var gridCenterColor: Int = Color.BLACK
        private var gridOtherColor: Int = Color.BLACK
        private var gridHaloColor: Int = Color.WHITE
        private var quadrantCenterColor: Int = Color.BLACK
        private var quadrantOtherColor: Int = Color.BLACK
        private var quadrantHaloColor: Int = Color.WHITE

        private val gridTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 20f
            isFakeBoldText = true
        }

        private val gridHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 20f
            isFakeBoldText = true
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 36f
            isFakeBoldText = true
        }

        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 36f
            isFakeBoldText = true
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }

        fun setLabels(newLabels: List<QuadrantLabel>) {
            labels = newLabels
        }

        fun setGridCellLabels(newLabels: List<GridCellLabel>) {
            gridCellLabels = newLabels
        }

        fun setShowQuadrantLabels(show: Boolean) {
            showQuadrantLabels = show
        }

        fun updateTheme(context: Context, isLight: Boolean, isRedLight: Boolean = false) {
            lightBackground = isLight
            redLightMode = isRedLight
            baseUtmTextSize = context.resources.getDimension(R.dimen.map_utm_code_text_size)
            when {
                isRedLight -> {
                    gridCenterColor = ContextCompat.getColor(context, R.color.map_utm_code_red_light_center)
                    gridOtherColor = ContextCompat.getColor(context, R.color.map_utm_code_red_light_other)
                    gridHaloColor = ContextCompat.getColor(context, R.color.map_utm_code_red_light_halo)
                    quadrantCenterColor = ContextCompat.getColor(context, R.color.map_quadrant_label_red_light_center)
                    quadrantOtherColor = ContextCompat.getColor(context, R.color.map_quadrant_label_red_light_other)
                    quadrantHaloColor = ContextCompat.getColor(context, R.color.map_quadrant_label_red_light_halo)
                }
                isLight -> {
                    gridCenterColor = ContextCompat.getColor(context, R.color.map_utm_code_light_center)
                    gridOtherColor = ContextCompat.getColor(context, R.color.map_utm_code_light_other)
                    gridHaloColor = ContextCompat.getColor(context, R.color.map_utm_code_light_halo)
                    quadrantCenterColor = ContextCompat.getColor(context, R.color.map_quadrant_label_light_center)
                    quadrantOtherColor = ContextCompat.getColor(context, R.color.map_quadrant_label_light_other)
                    quadrantHaloColor = ContextCompat.getColor(context, R.color.map_quadrant_label_light_halo)
                }
                else -> {
                    gridCenterColor = ContextCompat.getColor(context, R.color.map_utm_code_dark_center)
                    gridOtherColor = ContextCompat.getColor(context, R.color.map_utm_code_dark_other)
                    gridHaloColor = ContextCompat.getColor(context, R.color.map_utm_code_dark_halo)
                    quadrantCenterColor = ContextCompat.getColor(context, R.color.map_quadrant_label_dark_center)
                    quadrantOtherColor = ContextCompat.getColor(context, R.color.map_quadrant_label_dark_other)
                    quadrantHaloColor = ContextCompat.getColor(context, R.color.map_quadrant_label_dark_halo)
                }
            }
            gridHaloPaint.color = gridHaloColor
            haloPaint.color = quadrantHaloColor
            themeInitialized = true
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            if (!themeInitialized) {
                updateTheme(mapView.context, lightBackground, redLightMode)
            }

            val projection = mapView.projection
            val baseSize = baseUtmTextSize
            val cellItems = gridCellLabels
            for (i in 0 until cellItems.size) {
                val label = cellItems[i]
                projection.toPixels(label.position, screenPoint)
                projection.toPixels(label.southWest, westPoint)
                projection.toPixels(label.southEast, eastPoint)
                val cellWidth = abs(eastPoint.x - westPoint.x).toFloat()
                gridTextPaint.textSize = baseSize
                gridHaloPaint.textSize = baseSize
                val measuredWidth = gridTextPaint.measureText(label.text)
                if (measuredWidth <= 0f) continue
                val scale = minOf(1f, cellWidth * 0.78f / measuredWidth)
                if (baseSize * scale < 12f) continue
                gridTextPaint.textSize *= scale
                gridHaloPaint.textSize = gridTextPaint.textSize
                gridHaloPaint.strokeWidth = maxOf(1.5f, gridTextPaint.textSize * 0.16f)
                gridTextPaint.color = if (label.isCenterCell) gridCenterColor else gridOtherColor
                val yOffset = (gridTextPaint.descent() + gridTextPaint.ascent()) / 2f
                canvas.drawText(
                    label.text,
                    screenPoint.x.toFloat(),
                    screenPoint.y - yOffset,
                    gridHaloPaint
                )
                canvas.drawText(
                    label.text,
                    screenPoint.x.toFloat(),
                    screenPoint.y - yOffset,
                    gridTextPaint
                )
            }
            if (!showQuadrantLabels || mapView.zoomLevelDouble < 13.0) return
            val quadrantItems = labels
            val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
            for (i in 0 until quadrantItems.size) {
                val label = quadrantItems[i]
                projection.toPixels(label.position, screenPoint)
                textPaint.color = if (label.isCenterCell) quadrantCenterColor else quadrantOtherColor
                canvas.drawText(label.text, screenPoint.x.toFloat(), screenPoint.y - yOffset, haloPaint)
                canvas.drawText(label.text, screenPoint.x.toFloat(), screenPoint.y - yOffset, textPaint)
            }
        }
    }

    private class CompletedQuadrantsOverlay : Overlay() {
        @Volatile
        private var quadrants: List<CompletedQuadrantPolygon> = emptyList()
        private var redLightMode: Boolean = false
        private var themeInitialized: Boolean = false
        private var cachedDensity: Float = -1f

        private val polygonPath = Path()
        private val p0 = ScreenPoint()
        private val p1 = ScreenPoint()
        private val p2 = ScreenPoint()
        private val p3 = ScreenPoint()
        private val badgeRect = android.graphics.RectF()

        private val r1FillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val r1StrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val r2FillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val r2StrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val r3FillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val r3StrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val redLightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val redLightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        fun setQuadrants(items: List<CompletedQuadrantPolygon>) {
            quadrants = items
        }

        fun updateTheme(context: Context, isRedLight: Boolean) {
            redLightMode = isRedLight
            r1FillPaint.color = ContextCompat.getColor(context, R.color.map_quadrant_done_r1_fill)
            r1StrokePaint.color = ContextCompat.getColor(context, R.color.map_quadrant_done_r1_stroke)
            r2FillPaint.color = ContextCompat.getColor(context, R.color.map_quadrant_done_r2_fill)
            r2StrokePaint.color = ContextCompat.getColor(context, R.color.map_quadrant_done_r2_stroke)
            r3FillPaint.color = ContextCompat.getColor(context, R.color.map_quadrant_done_r3_fill)
            r3StrokePaint.color = ContextCompat.getColor(context, R.color.map_quadrant_done_r3_stroke)
            redLightFillPaint.color = ContextCompat.getColor(context, R.color.map_quadrant_done_red_light_fill)
            redLightStrokePaint.color = ContextCompat.getColor(context, R.color.map_quadrant_done_red_light_stroke)
            badgeBgPaint.color = ContextCompat.getColor(
                context,
                if (isRedLight) R.color.map_quadrant_done_badge_bg_red_light else R.color.map_quadrant_done_badge_bg
            )
            themeInitialized = true
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val items = quadrants
            if (items.isEmpty()) return
            if (!themeInitialized) {
                updateTheme(mapView.context, redLightMode)
            }

            val density = mapView.context.resources.displayMetrics.density
            if (density != cachedDensity) {
                cachedDensity = density
                val strokePx = 1.6f * density
                r1StrokePaint.strokeWidth = strokePx
                r2StrokePaint.strokeWidth = strokePx
                r3StrokePaint.strokeWidth = strokePx
                redLightStrokePaint.strokeWidth = strokePx
                badgeStrokePaint.strokeWidth = 1.1f * density
                badgeTextPaint.textSize = 11f * density
            }

            val projection = mapView.projection
            val minBadgeQuadrantPx = 64f * density
            val badgePaddingH = 6f * density
            val badgePaddingV = 3f * density
            val badgeCornerRadius = 7f * density
            val badgeInset = 6f * density
            val textYOffset = (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f

            for (i in 0 until items.size) {
                val item = items[i]
                val corners = item.corners
                if (corners.size < 4) continue
                projection.toPixels(corners[0], p0) // SW
                projection.toPixels(corners[1], p1) // SE
                projection.toPixels(corners[2], p2) // NE
                projection.toPixels(corners[3], p3) // NW

                polygonPath.reset()
                polygonPath.moveTo(p0.x.toFloat(), p0.y.toFloat())
                polygonPath.lineTo(p1.x.toFloat(), p1.y.toFloat())
                polygonPath.lineTo(p2.x.toFloat(), p2.y.toFloat())
                polygonPath.lineTo(p3.x.toFloat(), p3.y.toFloat())
                polygonPath.close()

                val fillPaint: Paint
                val strokePaint: Paint
                if (redLightMode) {
                    fillPaint = redLightFillPaint
                    strokePaint = redLightStrokePaint
                } else {
                    when (item.roundNumber) {
                        2 -> {
                            fillPaint = r2FillPaint
                            strokePaint = r2StrokePaint
                        }
                        3 -> {
                            fillPaint = r3FillPaint
                            strokePaint = r3StrokePaint
                        }
                        else -> {
                            fillPaint = r1FillPaint
                            strokePaint = r1StrokePaint
                        }
                    }
                }
                canvas.drawPath(polygonPath, fillPaint)
                canvas.drawPath(polygonPath, strokePaint)

                // Subtiele badge "R1 ✓" linksboven in het kwadrant (buiten het centrum waar het cijfer/punt staat)
                val quadWidthPx = kotlin.math.hypot(
                    (p1.x - p0.x).toDouble(),
                    (p1.y - p0.y).toDouble()
                ).toFloat()
                if (quadWidthPx >= minBadgeQuadrantPx) {
                    val label = "R${item.roundNumber} ✓"
                    val textWidth = badgeTextPaint.measureText(label)
                    val textHeight = badgeTextPaint.descent() - badgeTextPaint.ascent()
                    val left = minOf(p0.x, p1.x, p2.x, p3.x).toFloat() + badgeInset
                    val top = minOf(p0.y, p1.y, p2.y, p3.y).toFloat() + badgeInset
                    val right = left + textWidth + badgePaddingH * 2f
                    val bottom = top + textHeight + badgePaddingV * 2f
                    badgeRect.set(left, top, right, bottom)
                    badgeStrokePaint.color = strokePaint.color
                    badgeTextPaint.color = strokePaint.color
                    canvas.drawRoundRect(badgeRect, badgeCornerRadius, badgeCornerRadius, badgeBgPaint)
                    canvas.drawRoundRect(badgeRect, badgeCornerRadius, badgeCornerRadius, badgeStrokePaint)
                    canvas.drawText(
                        label,
                        badgeRect.centerX(),
                        badgeRect.centerY() - textYOffset,
                        badgeTextPaint
                    )
                }
            }
        }
    }

    companion object {
        private const val DECLINATION_RECALC_DISTANCE_METERS = 5_000f
        private const val HEADING_DEADBAND_DEGREES = 1.2f
        private const val HEADING_MIN_UPDATE_INTERVAL_MS = 35L
        private const val VOICE_HEADING_LOCK_VIBRATION_MS = 40L
    }
}