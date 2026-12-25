package be.npmiddenkust.athena

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import org.osmdroid.views.overlay.compass.InternalCompassOrientationProvider
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point as ScreenPoint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationCodes
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyRoundStore
import be.npmiddenkust.athena.data.SurveyStationEntity
import be.npmiddenkust.athena.data.FieldSurveyVisitStore
import be.npmiddenkust.athena.data.WeatherService
import be.npmiddenkust.athena.databinding.FragmentMapBinding
import mil.nga.grid.features.Point
import mil.nga.mgrs.MGRS
import mil.nga.mgrs.utm.UTM
import org.osmdroid.config.Configuration
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.floor

class MapFragment : Fragment() {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private var locationOverlay: MyLocationNewOverlay? = null
    private var mapEventsOverlay: MapEventsOverlay? = null
    private val utmGridOverlay = FolderOverlay()
    private val subGrid500mOverlay = FolderOverlay()
    private val assignedBlocksOverlay = FolderOverlay()
    private val assignedQuadrantPointsOverlay = AssignedQuadrantPointsOverlay()
    private val quadrantLabelsOverlay = QuadrantLabelsOverlay()
    private val observationMarkers = mutableMapOf<String, org.osmdroid.views.overlay.Marker>()
    private val observationConnections = mutableMapOf<String, ObservationConnectionOverlay>()
    private var loadedObservations: List<ObservationEntity> = emptyList()
    private var assignedBlocks: List<UtmUtil.AssignedBlock> = emptyList()
    private var pendingLocationPick: PendingObservationDraft? = null
    private var pendingPlaybackPointPick = false

    private var showSubGrid500m: Boolean = true
    private var isOverviewMode: Boolean = false
    private var navigationRoutePlan: NavigationRoutePlan? = null
    private var isDayMode: Boolean = true
    private var isSatelliteMode: Boolean = false
    private var lastCenter: GeoPoint = GeoPoint(51.238, 2.976)
    private var fieldMapCenter: GeoPoint = GeoPoint(51.238, 2.976)

    private data class PendingObservationDraft(
        val observation: ObservationEntity,
        val surveyYear: Int,
        val surveyDate: String,
        val stationUtmCode: String,
        val stationLatitude: Double,
        val stationLongitude: Double,
        val protocolStartedAtMillis: Long,
        val isProtocolObservation: Boolean
    )

    private val topoTileSource = AthenaMapTileSources.openTopoMap

    // Satellietbeelden (Esri World Imagery)
    private val satelliteTileSource = object : OnlineTileSourceBase(
        "EsriWorldImagery",
        0,
        19,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/")
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "$baseUrl$z/$y/$x"
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            enableMyLocation()
        } else {
            binding.tvGpsStatus.setText(R.string.map_location_denied)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        Configuration.getInstance().userAgentValue = requireContext().packageName
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val map = binding.mapView
        map.setMultiTouchControls(true)

        binding.chipDayMode.isChecked = true
        applyMapTheme()
        binding.btnNavigateNext.visibility = View.GONE
        binding.btnNavigateNext.setOnClickListener {
            if (navigationRoutePlan?.canResume != true) {
                android.widget.Toast.makeText(
                    requireContext(),
                    getString(R.string.map_navigate_need_route),
                    android.widget.Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }
            startActivity(android.content.Intent(requireContext(), NavigationActivity::class.java))
        }
        // Startpositie: Bredene (UTM DS9876)
        map.controller.setZoom(14.0)
        map.controller.setCenter(lastCenter)

        mapEventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p == null) return false
                pendingLocationPick?.let { pending ->
                    pendingLocationPick = null
                    setObservationTarget(pending.observation, p)
                    showFieldObservationDialog(pending)
                    return true
                }
                if (pendingPlaybackPointPick) {
                    pendingPlaybackPointPick = false
                    startProtocolAt(p, manuallySelectedStandplaats = true)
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
        map.overlays.add(subGrid500mOverlay)
        map.overlays.add(assignedBlocksOverlay)
        map.overlays.add(assignedQuadrantPointsOverlay)
        map.overlays.add(quadrantLabelsOverlay)
        drawUtmGridAround(lastCenter)
        map.post {
            if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                val center = map.mapCenter
                drawUtmGridAround(GeoPoint(center.latitude, center.longitude))
            }
        }

        binding.chipGrid500m.setOnCheckedChangeListener { _, isChecked ->
            showSubGrid500m = isChecked
            subGrid500mOverlay.isEnabled = isChecked
            quadrantLabelsOverlay.isEnabled = true
            if (isChecked) {
                drawUtmGridAround(lastCenter)
            } else {
                binding.mapView.invalidate()
            }
        }

        binding.btnCompassHelp.setOnClickListener { showCompassCalibrationHelp() }
        binding.btnVoiceHelp.setOnClickListener { showVoiceInputHelp() }

        binding.chipDayMode.setOnCheckedChangeListener { _, isChecked ->
            isDayMode = isChecked
            if (isSatelliteMode) {
                isSatelliteMode = false
                binding.chipSatellite.isChecked = false
            }
            applyMapTheme()
            refreshObserverMarkerIcon()
            drawUtmGridAround(lastCenter)
        }

        binding.chipSatellite.setOnCheckedChangeListener { _, isChecked ->
            if (isSatelliteMode == isChecked) return@setOnCheckedChangeListener
            isSatelliteMode = isChecked
            applyMapTheme()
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
            val myLoc = locationOverlay?.myLocation
            if (myLoc != null) {
                map.controller.animateTo(myLoc)
                drawUtmGridAround(myLoc)
            } else {
                requestLocationPermissionIfNeeded()
            }
        }

        defaultVoiceChipBg = binding.chipVoice.chipBackgroundColor
        defaultVoiceChipStroke = binding.chipVoice.chipStrokeColor
        defaultVoiceChipText = binding.chipVoice.textColors
        binding.chipVoice.setOnClickListener { startVoiceInput() }
        updateFieldworkControlsVisibility()
        binding.btnStartProtocol.setOnClickListener {
            val observer = locationOverlay?.myLocation
            if (observer == null) {
                requestLocationPermissionIfNeeded()
                android.widget.Toast.makeText(
                    requireContext(),
                    getString(R.string.map_protocol_wait_gps),
                    android.widget.Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }
            val cell = UtmUtil.cellFor(observer.latitude, observer.longitude)
            if (cell == null) {
                android.widget.Toast.makeText(
                    requireContext(),
                    getString(R.string.map_protocol_utm_unknown),
                    android.widget.Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }
            startProtocolAt(GeoPoint(observer.latitude, observer.longitude))
        }
        binding.btnPickPlaybackPoint.setOnClickListener {
            pendingPlaybackPointPick = true
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_pick_playback_toast),
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
        binding.chipOverview.setOnCheckedChangeListener { _, enabled ->
            isOverviewMode = enabled
            binding.chipVoice.visibility = if (enabled) View.GONE else View.VISIBLE
            updateFieldworkControlsVisibility()
            displayNavigationButton(navigationRoutePlan)
            binding.chipOverview.setText(if (enabled) R.string.map_mode_overview else R.string.map_mode_fieldwork)
            locationOverlay?.isEnabled = !enabled
            headingOverlay?.isEnabled = !enabled
            updateMapOrientation()
            if (enabled) {
                fitOverviewToObservations(loadedObservations)
            } else {
                map.controller.setCenter(fieldMapCenter)
                map.controller.setZoom(14.0)
                drawUtmGridAround(fieldMapCenter)
            }
        }
        loadRoomObservations()

        parentFragmentManager.setFragmentResultListener(
            PROTOCOL_RESULT_KEY,
            viewLifecycleOwner
        ) { _, request ->
            val stationLatitude = request.getDouble(RESULT_STATION_LATITUDE)
            val stationLongitude = request.getDouble(RESULT_STATION_LONGITUDE)
            val observedAt = request.getLong(RESULT_OBSERVED_AT, System.currentTimeMillis())
            val startedAt = request.getLong(RESULT_PROTOCOL_STARTED_AT, observedAt)
            val stationUtmCode = request.getString(RESULT_STATION_UTM).orEmpty()
            val station = GeoPoint(stationLatitude, stationLongitude)
            createFieldObservationDraft(
                target = station,
                observer = station,
                observedAtMillis = observedAt,
                protocolStartedAtMillis = startedAt,
                stationUtmCode = stationUtmCode,
                transcript = if (request.getBoolean(RESULT_PLAYBACK_SKIPPED)) {
                    getString(R.string.map_protocol_skipped_note)
                } else {
                    getString(R.string.map_protocol_emergency_note)
                },
                coordinateSource = "PROTOCOL"
            )
        }

        requestLocationPermissionIfNeeded()
        bringMapEventsOverlayToFront()
    }

    private enum class AsrChipState { IDLE, LISTENING, PARSING }

    private var defaultVoiceChipBg: ColorStateList? = null
    private var defaultVoiceChipStroke: ColorStateList? = null
    private var defaultVoiceChipText: ColorStateList? = null

    private var currentHeading = 0f
    private var recognizer: android.speech.SpeechRecognizer? = null

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceInput()
        else android.widget.Toast.makeText(requireContext(), getString(R.string.map_mic_denied), android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun updateVoiceChipState(state: AsrChipState) {
        val chip = _binding?.chipVoice ?: return
        when (state) {
            AsrChipState.LISTENING -> {
                chip.setText(R.string.map_voice_listening)
                chip.chipBackgroundColor = ColorStateList.valueOf(Color.parseColor("#2E7D32"))
                chip.chipStrokeColor = ColorStateList.valueOf(Color.parseColor("#4CAF50"))
                chip.setTextColor(Color.WHITE)
            }
            AsrChipState.PARSING -> {
                chip.setText(R.string.map_voice_parsing)
                chip.chipBackgroundColor = ColorStateList.valueOf(Color.parseColor("#EF6C00"))
                chip.chipStrokeColor = ColorStateList.valueOf(Color.parseColor("#FFA726"))
                chip.setTextColor(Color.WHITE)
            }
            AsrChipState.IDLE -> {
                chip.setText(R.string.map_voice_input)
                chip.chipBackgroundColor = defaultVoiceChipBg
                chip.chipStrokeColor = defaultVoiceChipStroke
                defaultVoiceChipText?.let { chip.setTextColor(it) }
            }
        }
    }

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
        recognizer?.destroy()
        val sr = android.speech.SpeechRecognizer.createSpeechRecognizer(requireContext())
        recognizer = sr
        sr.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                updateVoiceChipState(AsrChipState.LISTENING)
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                updateVoiceChipState(AsrChipState.PARSING)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onError(error: Int) {
                updateVoiceChipState(AsrChipState.IDLE)
                android.widget.Toast.makeText(requireContext(), getString(R.string.map_voice_nothing_heard), android.widget.Toast.LENGTH_SHORT).show()
            }

            override fun onResults(results: Bundle?) {
                updateVoiceChipState(AsrChipState.PARSING)
                val list = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                handleVoiceCommand(list.orEmpty())
                updateVoiceChipState(AsrChipState.IDLE)
            }
        })
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "nl-BE")
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "nl-BE")
            putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        sr.startListening(intent)
    }

    // Verwacht bv. "Steenuil op 200m" / "steenuil op 200 meter"
    private fun handleVoiceCommand(candidates: List<String>) {
        val regex = Regex("(.+?)\\s+op\\s+(\\d+(?:[.,]\\d+)?)\\s*(?:m|meter|metres?)?\\b", RegexOption.IGNORE_CASE)
        for (text in candidates) {
            val m = regex.find(text.trim()) ?: continue
            val name = m.groupValues[1].trim().replaceFirstChar { it.uppercase() }
            val dist = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: continue
            placeTargetMarker(name, dist, text.trim())
            return
        }
        android.widget.Toast.makeText(
            requireContext(),
            getString(R.string.map_voice_not_understood, candidates.firstOrNull().orEmpty()),
            android.widget.Toast.LENGTH_LONG
        ).show()
    }

    private val surveyYear = 2027

    private fun placeTargetMarker(name: String, distanceM: Double, transcript: String) {
        val observer = locationOverlay?.myLocation
        if (observer == null) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_no_gps_yet),
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }
        val target = observer.destinationPoint(distanceM, currentHeading.toDouble())
        val stationCell = UtmUtil.cellFor(observer.latitude, observer.longitude)
        if (stationCell == null) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_station_utm_unknown),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        val now = System.currentTimeMillis()
        createFieldObservationDraft(
            target = target,
            observer = observer,
            observedAtMillis = now,
            protocolStartedAtMillis = now,
            stationUtmCode = stationCell.hok,
            transcript = transcript,
            coordinateSource = "VOICE_ESTIMATED",
            species = name,
            headingDegrees = currentHeading.toDouble(),
            distanceMeters = distanceM
        )
    }

    private fun startProtocolAt(
        point: GeoPoint,
        manuallySelectedStandplaats: Boolean = false
    ) {
        val cell = UtmUtil.cellFor(point.latitude, point.longitude)
        if (cell == null) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_playback_utm_unknown),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        val mainActivity = activity as? MainActivity ?: return
        if (!manuallySelectedStandplaats) {
            mainActivity.openFieldProtocol(point.latitude, point.longitude, cell.hok)
            return
        }

        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) {
                    UserProfileStore.read(context)
                }
                val assignedBlock = profile.assignedUtmBlocks
                    .mapNotNull(UtmUtil::parseAssignedBlock)
                    .firstOrNull { it.displayCode == cell.hok }
                val updated = assignedBlock?.let { block ->
                    withContext(Dispatchers.IO) {
                        UserProfileStore.replaceAssignedStandplaatsFromUser(
                            context,
                            AssignedStandplaats(
                                blockCode = block.code,
                                quadrant = cell.kwadrant.toInt(),
                                latitude = point.latitude,
                                longitude = point.longitude,
                                source = "USER_SELECTED"
                            )
                        )
                    }
                } ?: false
                if (updated) {
                    loadAssignedBlocks()
                    ProjectDataJsonStore.syncAsync(context)
                } else {
                    android.widget.Toast.makeText(
                        requireContext(),
                        getString(R.string.map_playback_outside_utm),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            } catch (error: Exception) {
                android.util.Log.e("MapFragment", "Handmatige standplaats opslaan mislukt", error)
                android.widget.Toast.makeText(
                    requireContext(),
                    getString(R.string.map_station_update_failed, error.message ?: getString(R.string.map_unknown_error)),
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
            mainActivity.openFieldProtocol(point.latitude, point.longitude, cell.hok)
        }
    }

    private fun createFieldObservationDraft(
        target: GeoPoint,
        observer: GeoPoint,
        observedAtMillis: Long,
        protocolStartedAtMillis: Long,
        stationUtmCode: String,
        transcript: String,
        coordinateSource: String,
        species: String = "Steenuil",
        headingDegrees: Double? = null,
        distanceMeters: Double? = null
    ) {
        val stationCell = UtmUtil.cellFor(observer.latitude, observer.longitude)
        val targetCell = UtmUtil.cellFor(target.latitude, target.longitude)
        if (stationCell == null || targetCell == null) {
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.map_location_or_utm_unknown),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        val surveyDate = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
            .format(java.util.Date(observedAtMillis))
        val surveyYear = java.util.Calendar.getInstance().apply {
            timeInMillis = observedAtMillis
        }.get(java.util.Calendar.YEAR)
        val context = requireContext().applicationContext
        SurveyDatabaseProvider.executeIo {
            try {
                val plan = FieldSurveyVisitStore.propose(
                    context,
                    surveyYear,
                    stationUtmCode.ifBlank { stationCell.hok },
                    surveyDate
                )
                val round = SurveyRoundStore.ensureRound(context, surveyYear, plan.roundNumber)
                val dao = SurveyDatabaseProvider.database(context).surveyDao()
                val codes = (
                        plan.existingVisitId?.let(dao::getObservationCodesForVisit).orEmpty() +
                                FieldSurveyVisitStore.observationCodesForDate(
                                    context,
                                    stationUtmCode.ifBlank { stationCell.hok },
                                    surveyDate
                                )
                        ).distinct()
                val time = java.text.SimpleDateFormat("HH:mm", Locale.getDefault())
                    .format(java.util.Date(observedAtMillis))
                val observation = ObservationEntity().apply {
                    id = UUID.randomUUID().toString()
                    roundId = round.id
                    visitId = plan.existingVisitId
                    roundNumber = plan.roundNumber
                    observationCode = be.npmiddenkust.athena.data.ObservationCodes.next(codes)
                    observationTime = time
                    observationType = "Roepend"
                    simultaneous = false
                    this.species = species
                    notes = transcript
                    hasCoordinates = true
                    latitude = target.latitude
                    longitude = target.longitude
                    hasObserverCoordinates = true
                    observerLatitude = observer.latitude
                    observerLongitude = observer.longitude
                    utmCode = targetCell.hok
                    utmQuadrant = targetCell.kwadrant
                    mgrs = targetCell.mgrs
                    utmEasting = targetCell.easting
                    utmNorthing = targetCell.northing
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
                    }
                }
                val pending = PendingObservationDraft(
                    observation = observation,
                    surveyYear = surveyYear,
                    surveyDate = surveyDate,
                    stationUtmCode = stationUtmCode.ifBlank { stationCell.hok },
                    stationLatitude = observer.latitude,
                    stationLongitude = observer.longitude,
                    protocolStartedAtMillis = protocolStartedAtMillis,
                    isProtocolObservation = coordinateSource == "PROTOCOL"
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
            requireContext(),
            pending.observation,
            onSave = { observation, complete ->
                if (observation.coordinateSource == "PROTOCOL") {
                    complete(Result.failure(
                        IllegalArgumentException(getString(R.string.map_pick_location_first))
                    ))
                    return@show
                }
                val context = requireContext().applicationContext
                SurveyDatabaseProvider.executeIo {
                    try {
                        FieldSurveyVisitStore.saveObservation(
                            context = context,
                            year = pending.surveyYear,
                            utmCode = pending.stationUtmCode,
                            surveyDate = pending.surveyDate,
                            stationLatitude = pending.stationLatitude,
                            stationLongitude = pending.stationLongitude,
                            startedAtMillis = pending.protocolStartedAtMillis,
                            observation = observation
                        )
                        ProjectDataJsonStore.syncAsync(context)
                        SurveyDatabaseProvider.onMain {
                            if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                                addObservationMarker(observation)
                                android.widget.Toast.makeText(
                                    requireContext(),
                                    getString(R.string.map_observation_saved_in_round, observation.observationCode, observation.roundNumber),
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                                complete(Result.success(Unit))
                                if (pending.isProtocolObservation) {
                                    updateNavigationAfterProtocol(pending)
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
            allowRoundSelection = false
        )
    }

    private fun updateNavigationAfterProtocol(pending: PendingObservationDraft) {
        val applicationContext = requireContext().applicationContext
        lifecycleScope.launch {
            try {
                val plan = withContext(Dispatchers.IO) {
                    UserProfileStore.advanceNavigationAfterProtocol(
                        applicationContext,
                        pending.stationLatitude,
                        pending.stationLongitude
                    )
                }
                ProjectDataJsonStore.syncAsync(applicationContext)
                if (_binding != null) displayNavigationButton(plan)
            } catch (error: Exception) {
                android.util.Log.e("MapFragment", "Navigatievoortgang bijwerken mislukt", error)
                if (_binding != null) {
                    android.widget.Toast.makeText(
                        requireContext(),
                        getString(R.string.map_nav_next_prepare_failed),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun displayNavigationButton(plan: NavigationRoutePlan?) {
        navigationRoutePlan = plan
        binding.btnNavigateNext.setText(R.string.map_navigate_next_station)
        binding.btnNavigateNext.visibility = if (
            plan?.canResume == true &&
            plan.nextTargetIndex < plan.targets.size
        ) View.VISIBLE else View.GONE
    }

    private fun updateFieldworkControlsVisibility() {
        val visibility = if (isOverviewMode) View.GONE else View.VISIBLE
        binding.btnPickPlaybackPoint.visibility = visibility
        binding.btnStartProtocol.visibility = visibility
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
        onSaved: (Int) -> Unit,
        onFailed: () -> Unit = {}
    ) {
        val context = requireContext().applicationContext
        SurveyDatabaseProvider.executeIo {
            try {
                val observedAtMillis = observation.observedAtMillis
                val surveyDate = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                    .format(Date(observedAtMillis))
                val year = java.util.Calendar.getInstance().apply {
                    timeInMillis = observedAtMillis
                }.get(java.util.Calendar.YEAR)
                FieldSurveyVisitStore.saveObservation(
                    context = context,
                    year = year,
                    utmCode = stationUtmCode,
                    surveyDate = surveyDate,
                    stationLatitude = stationLatitude,
                    stationLongitude = stationLongitude,
                    startedAtMillis = observedAtMillis,
                    observation = observation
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
                    addObservationMarker(observation)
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
        SurveyDatabaseProvider.executeIo {
            try {
                val dao = SurveyDatabaseProvider.database(context).surveyDao()
                importLegacyObservations(context, dao)
                val saved = dao.getAllObservations()
                ProjectDataJsonStore.syncAsync(context)
                SurveyDatabaseProvider.onMain {
                    if (_binding == null) return@onMain
                    loadedObservations = saved
                    saved.forEach(::addObservationMarker)
                    if (isOverviewMode) fitOverviewToObservations(saved)
                }
            } catch (e: Exception) {
                android.util.Log.e("MapFragment", "Waarnemingen laden uit Room mislukt", e)
                SurveyDatabaseProvider.onMain {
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
    ) {
        val preferences = context.getSharedPreferences("survey_state", android.content.Context.MODE_PRIVATE)
        if (preferences.getBoolean("legacy_observations_imported", false)) return
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val file = java.io.File(java.io.File(base, "logs"), "waarnemingen.json")
        if (!file.exists()) return
        val legacy = try {
            org.json.JSONArray(file.readText())
        } catch (e: Exception) {
            android.util.Log.e("MapFragment", "Bestaand waarnemingenbestand is ongeldig", e)
            return
        }
        val existing = dao.getAllObservations().toMutableList()
        var complete = true
        for (i in 0 until legacy.length()) {
            try {
                val record = legacy.getJSONObject(i)
                val roundNumber = record.optInt(
                    "ronde",
                    SurveyRoundStore.activeRound(context)
                ).coerceIn(1, 3)
                val round = SurveyRoundStore.ensureRound(context, surveyYear, roundNumber)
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
                }
            } catch (e: Exception) {
                complete = false
                android.util.Log.e("MapFragment", "Oude waarneming migreren mislukt ($i)", e)
            }
        }
        if (complete) {
            preferences.edit().putBoolean("legacy_observations_imported", true).apply()
        }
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
        if (located.isEmpty()) {
            binding.tvGpsStatus.setText(R.string.map_no_located_observations)
            return
        }
        val minLatitude = located.minOf { it.latitude }
        val maxLatitude = located.maxOf { it.latitude }
        val minLongitude = located.minOf { it.longitude }
        val maxLongitude = located.maxOf { it.longitude }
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
            binding.tvGpsStatus.text = if (missingLocationCount > 0) {
                getString(R.string.map_overview_count_with_missing_format, located.size, missingLocationCount)
            } else {
                getString(R.string.map_overview_count_format, located.size)
            }
        }
    }

    private fun addObservationMarker(record: ObservationEntity) {
        loadedObservations = loadedObservations.filterNot { it.id == record.id } + record
        removeObservationMarker(record.id)
        if (!hasValidCoordinates(record)) return
        val dateTime = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            .format(java.util.Date(record.observedAtMillis.takeIf { it > 0 } ?: record.createdAtMillis))
        val marker = org.osmdroid.views.overlay.Marker(binding.mapView).apply {
            position = GeoPoint(record.latitude, record.longitude)
            icon = android.graphics.drawable.BitmapDrawable(resources, createLocationMarkerBitmap())
            setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_CENTER)
            title = "${record.species} · ${record.observationCode}".trimEnd(' ', '·')
            snippet = buildString {
                append("$dateTime · ronde ${record.roundNumber}")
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
            val connection = ObservationConnectionOverlay(
                GeoPoint(record.observerLatitude, record.observerLongitude),
                GeoPoint(record.latitude, record.longitude),
                record.simultaneous
            )
            binding.mapView.overlays.add(connection)
            observationConnections[record.id] = connection
        }
        binding.mapView.overlays.add(marker)
        observationMarkers[record.id] = marker
        bringMapEventsOverlayToFront()
        binding.mapView.invalidate()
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

    private fun removeObservationMarker(observationId: String) {
        observationConnections.remove(observationId)?.let { connection ->
            _binding?.mapView?.overlays?.remove(connection)
        }
        observationMarkers.remove(observationId)?.let { marker ->
            _binding?.mapView?.overlays?.remove(marker)
            _binding?.mapView?.invalidate()
        }
    }

    private fun showObservationActions(observation: ObservationEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.map_observation_title_format, observation.species, observation.observationCode))
            .setItems(arrayOf(getString(R.string.action_edit), getString(R.string.action_delete))) { _, which ->
                when (which) {
                    0 -> ObservationEditorDialog.show(
                        requireContext(),
                        observation,
                        onSave = { edited, complete ->
                            val context = requireContext().applicationContext
                            SurveyDatabaseProvider.executeIo {
                                try {
                                    val updated = SurveyDatabaseProvider.database(context).surveyDao()
                                        .updateObservation(edited)
                                    check(updated == 1) { "Waarneming bestaat niet meer (${edited.id})" }
                                    ProjectDataJsonStore.syncAsync(context)
                                    SurveyDatabaseProvider.onMain {
                                        if (_binding != null) {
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
                    1 -> confirmDeleteObservation(observation)
                }
            }
            .setNegativeButton(R.string.action_close, null)
            .show()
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
                        val deleted = SurveyDatabaseProvider.database(context).surveyDao()
                            .deleteObservation(observation.id)
                        check(deleted == 1) { "Waarneming bestaat niet meer (${observation.id})" }
                        ProjectDataJsonStore.syncAsync(context)
                        SurveyDatabaseProvider.onMain {
                            progress.dismiss()
                            if (_binding != null) {
                                loadedObservations = loadedObservations.filterNot { it.id == observation.id }
                                removeObservationMarker(observation.id)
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

        content.findViewById<android.widget.EditText>(R.id.et_manual_time).setText(currentTime())

        content.findViewById<android.view.View>(R.id.btn_manual_observation_cancel)
            .setOnClickListener { dialog.dismiss() }
        val saveButton = content.findViewById<android.view.View>(R.id.btn_manual_observation_confirm)
        saveButton
            .setOnClickListener {
                val time = content.findViewById<android.widget.EditText>(R.id.et_manual_time)
                    .text?.toString()?.trim().orEmpty()
                if (!Regex("(?:[01]\\d|2[0-3]):[0-5]\\d").matches(time)) {
                    content.findViewById<com.google.android.material.textfield.TextInputLayout>(
                        R.id.til_manual_time
                    )?.error = getString(R.string.time_format_error)
                    return@setOnClickListener
                }
                val observationCode = content.findViewById<android.widget.EditText>(R.id.et_manual_code)
                    .text?.toString()?.trim().orEmpty()
                val stationCode = content.findViewById<android.widget.EditText>(R.id.et_manual_station)
                    .text?.toString()?.trim().orEmpty()
                val type = when (content.findViewById<android.widget.RadioGroup>(R.id.rg_manual_type).checkedRadioButtonId) {
                    R.id.rb_manual_type_sight -> "Zicht"
                    R.id.rb_manual_type_both -> "Beide"
                    else -> "Roepend"
                }
                val simultaneous = content.findViewById<android.widget.CheckBox>(
                    R.id.cb_manual_simultaneous
                ).isChecked
                val direction = content.findViewById<android.widget.EditText>(R.id.et_manual_direction)
                    .text?.toString()?.trim().orEmpty()
                val notes = content.findViewById<android.widget.EditText>(R.id.et_manual_notes)
                    .text?.toString()?.trim().orEmpty()
                val observer = locationOverlay?.myLocation
                val stationPoint = observer?.let { GeoPoint(it.latitude, it.longitude) } ?: point
                val stationUtmCode = UtmUtil.cellFor(
                    stationPoint.latitude,
                    stationPoint.longitude
                )?.hok ?: utmCode
                val now = System.currentTimeMillis()
                val observationDate = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                    .format(Date(now))
                val observedAtMillis = observationTimestamp(observationDate, time, now)
                val observation = ObservationEntity().apply {
                    id = UUID.randomUUID().toString()
                    this.observationCode = observationCode
                    observationTime = time
                    observationType = type
                    this.simultaneous = simultaneous
                    directionAndDistance = direction
                    this.notes = notes
                    species = "Steenuil"
                    this.stationCode = stationCode
                    hasCoordinates = true
                    latitude = point.latitude
                    longitude = point.longitude
                    if (observer != null) {
                        hasObserverCoordinates = true
                        observerLatitude = observer.latitude
                        observerLongitude = observer.longitude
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

    private fun applyMapTheme() {
        val map = binding.mapView
        when {
            isSatelliteMode -> {
                map.setTileSource(satelliteTileSource)
                map.overlayManager.tilesOverlay.setColorFilter(null)
            }
            !isDayMode -> {
                map.setTileSource(TileSourceFactory.MAPNIK)
                map.overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
            }
            else -> {
                map.setTileSource(topoTileSource)
                map.overlayManager.tilesOverlay.setColorFilter(null)
            }
        }
        quadrantLabelsOverlay.setLightBackground(useLightMapColors())
        map.invalidate()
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

    // Richting van de bovenkant van het toestel via rotatievector-sensor
    private fun startHeadingSensor(overlay: HeadingArrowOverlay) {
        val sm = requireContext().getSystemService(android.content.Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val sensor = sm.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR) ?: return
        val r = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : android.hardware.SensorEventListener {
            private var sinAvg = 0.0
            private var cosAvg = 1.0
            private var hasSmoothedHeading = false

            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                android.hardware.SensorManager.getRotationMatrixFromVector(r, e.values)
                val headingMatrix = if (Math.abs(r[8]) > 0.7f) {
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
                // Declinatie: magnetisch noorden -> ware noorden
                val me = locationOverlay?.myLocation
                val decl = if (me != null) android.hardware.GeomagneticField(
                    me.latitude.toFloat(), me.longitude.toFloat(), 0f, System.currentTimeMillis()
                ).declination.toDouble() else 0.0
                val rad = Math.toRadians(raw + decl)
                if (!hasSmoothedHeading) {
                    sinAvg = Math.sin(rad)
                    cosAvg = Math.cos(rad)
                    hasSmoothedHeading = true
                } else {
                    sinAvg += 0.15 * (Math.sin(rad) - sinAvg)
                    cosAvg += 0.15 * (Math.cos(rad) - cosAvg)
                }
                val smooth = (Math.toDegrees(Math.atan2(sinAvg, cosAvg)) + 360) % 360
                currentHeading = smooth.toFloat()
                overlay.onOrientationChanged(smooth.toFloat(), null)
            }

            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        sensorListener = listener
        sm.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI)
    }

    private fun stopHeadingSensor() {
        val l = sensorListener ?: return
        (requireContext().getSystemService(android.content.Context.SENSOR_SERVICE) as android.hardware.SensorManager).unregisterListener(l)
        sensorListener = null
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

    private var compassProvider: InternalCompassOrientationProvider? = null
    private var headingOverlay: HeadingArrowOverlay? = null

    // The location marker and arrow counter-rotate with the map to stay upright on screen.
    private inner class HeadingArrowOverlay(private val loc: MyLocationNewOverlay) :
        Overlay(), org.osmdroid.views.overlay.compass.IOrientationConsumer {
        @Volatile private var observerIcon = createObserverMarkerBitmap()
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.RED
        }
        private val path = Path()

        fun setObserverIcon(icon: Bitmap) {
            observerIcon = icon
        }

        override fun onOrientationChanged(orientationToMagneticNorth: Float, source: org.osmdroid.views.overlay.compass.IOrientationProvider?) {
            activity?.runOnUiThread {
                currentHeading = orientationToMagneticNorth
                updateMapOrientation()
            }
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow) return
            val me = loc.myLocation ?: return
            val pt = mapView.projection.toPixels(me, null)
            val d = resources.displayMetrics.density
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
        if (!isDayMode) drawable.setTint(Color.WHITE)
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
            enableMyLocation()
        }

        locationOverlay = overlay
        overlay.runOnFirstFix {
            activity?.runOnUiThread {
                val firstFix = overlay.myLocation
                if (_binding != null && !isOverviewMode && firstFix != null) {
                    binding.mapView.controller.animateTo(firstFix)
                }
            }
        }
        val arrowOverlay = HeadingArrowOverlay(overlay)
        headingOverlay = arrowOverlay
        startHeadingSensor(arrowOverlay)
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
        binding.tvUtmCode.text = getString(R.string.map_utm_quadrant_format, code, getQuadrant500m(utm))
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

    private fun drawUtmGridAround(center: GeoPoint) {
        lastCenter = center
        if (!isOverviewMode) fieldMapCenter = center
        val centerUtm = try {
            UTM.from(Point.point(center.longitude, center.latitude))
        } catch (_: Exception) {
            return
        }

        val centerMgrs = centerUtm.toMGRS()
        val utmCode = formatBelgianUtm(centerMgrs)
        val quadrant = getQuadrant500m(centerUtm)

        binding.tvUtmCode.text = getString(R.string.map_utm_quadrant_format, utmCode, quadrant)
        binding.tvGpsStatus.text = getString(
            R.string.map_zone_lat_lon_format,
            centerMgrs.zone,
            centerMgrs.band,
            center.latitude,
            center.longitude
        )
        if (isOverviewMode) {
            val locatedCount = loadedObservations.count(::hasValidCoordinates)
            val missingCount = loadedObservations.size - locatedCount
            binding.tvGpsStatus.text = if (missingCount > 0) {
                getString(R.string.map_overview_count_with_missing_format, locatedCount, missingCount)
            } else {
                getString(R.string.map_overview_count_format, locatedCount)
            }
        }

        utmGridOverlay.items.clear()
        subGrid500mOverlay.items.clear()
        assignedBlocksOverlay.items.clear()
        val labels = mutableListOf<QuadrantLabel>()
        val cellLabels = mutableListOf<GridCellLabel>()
        val map = binding.mapView
        val screenSamples = mutableListOf<GeoPoint>()
        if (map.width > 1 && map.height > 1) {
            val steps = 24
            fun addPixel(x: Int, y: Int) {
                val point = map.projection.fromPixels(x, y)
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
            screenSamples += center
        }
        val viewportBounds = screenSamples.let { points ->
            listOf(
                points.minOf { it.latitude },
                points.maxOf { it.latitude },
                points.minOf { it.longitude },
                points.maxOf { it.longitude }
            )
        }
        val zoneSamples = screenSamples.mapNotNull { point ->
            try {
                UTM.from(Point.point(point.longitude, point.latitude))
            } catch (_: Exception) {
                null
            }
        }.toMutableList().apply { add(centerUtm) }
        val zoneGroups = zoneSamples.groupBy { it.zone to it.hemisphere }
        val dashEffect = resolveSubGridLineEffect(getString(R.string.map_subgrid_500m_line_style))

        val lightBg = useLightMapColors()
        val centerStroke = if (lightBg) Color.parseColor("#1B5E20") else Color.parseColor("#8FC99E")
        val otherStroke = if (lightBg) Color.parseColor("#801B5E20") else Color.parseColor("#668FC99E")
        val centerFill = if (lightBg) Color.parseColor("#201B5E20") else Color.parseColor("#268FC99E")
        val subCenterStroke = ContextCompat.getColor(requireContext(), R.color.map_subgrid_500m_center_stroke)
        val subOtherStroke = ContextCompat.getColor(requireContext(), R.color.map_subgrid_500m_other_stroke)

        zoneGroups.forEach { (zoneKey, samples) ->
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
                                floor(centerUtm.easting / 1000.0) * 1000.0 == e &&
                                floor(centerUtm.northing / 1000.0) * 1000.0 == n
                        val southWest = GeoPoint(sw.latitude, sw.longitude)
                        val southEast = GeoPoint(se.latitude, se.longitude)
                        val northEast = GeoPoint(ne.latitude, ne.longitude)
                        val northWest = GeoPoint(nw.latitude, nw.longitude)
                        val polygon = Polygon(map).apply {
                            points = listOf(southWest, southEast, northEast, northWest)
                            outlinePaint.color = if (isCenterCell) centerStroke else otherStroke
                            outlinePaint.strokeWidth = if (isCenterCell) 4f else 2f
                            fillPaint.color = if (isCenterCell) centerFill else Color.TRANSPARENT
                            title = "UTM $gridCode"
                        }
                        utmGridOverlay.add(polygon)
                        val cellCenterGeo = GeoPoint(cellCenter.latitude, cellCenter.longitude)
                        if (cellCenterGeo.latitude in viewportBounds[0]..viewportBounds[1] &&
                            cellCenterGeo.longitude in viewportBounds[2]..viewportBounds[3]
                        ) {
                            cellLabels += GridCellLabel(
                                gridCode,
                                cellCenterGeo,
                                southWest,
                                southEast,
                                isCenterCell
                            )
                        }

                        if (showSubGrid500m && map.zoomLevelDouble >= 13.0) {
                            val midSouth = UTM(zone, hemisphere, e + 500.0, n).toPoint()
                            val midNorth = UTM(zone, hemisphere, e + 500.0, n + 1000.0).toPoint()
                            val midWest = UTM(zone, hemisphere, e, n + 500.0).toPoint()
                            val midEast = UTM(zone, hemisphere, e + 1000.0, n + 500.0).toPoint()
                            val subColor = if (isCenterCell) subCenterStroke else subOtherStroke
                            val verticalLine = Polyline(map).apply {
                                setPoints(
                                    listOf(
                                        GeoPoint(midSouth.latitude, midSouth.longitude),
                                        GeoPoint(midNorth.latitude, midNorth.longitude)
                                    )
                                )
                                outlinePaint.color = subColor
                                outlinePaint.strokeWidth = 3f
                                outlinePaint.pathEffect = dashEffect
                            }
                            val horizontalLine = Polyline(map).apply {
                                setPoints(
                                    listOf(
                                        GeoPoint(midWest.latitude, midWest.longitude),
                                        GeoPoint(midEast.latitude, midEast.longitude)
                                    )
                                )
                                outlinePaint.color = subColor
                                outlinePaint.strokeWidth = 3f
                                outlinePaint.pathEffect = dashEffect
                            }
                            subGrid500mOverlay.add(verticalLine)
                            subGrid500mOverlay.add(horizontalLine)

                            val q1 = UTM(zone, hemisphere, e + 250.0, n + 750.0).toPoint()
                            val q2 = UTM(zone, hemisphere, e + 750.0, n + 750.0).toPoint()
                            val q3 = UTM(zone, hemisphere, e + 250.0, n + 250.0).toPoint()
                            val q4 = UTM(zone, hemisphere, e + 750.0, n + 250.0).toPoint()
                            labels += QuadrantLabel("1", GeoPoint(q1.latitude, q1.longitude), isCenterCell)
                            labels += QuadrantLabel("2", GeoPoint(q2.latitude, q2.longitude), isCenterCell)
                            labels += QuadrantLabel("3", GeoPoint(q3.latitude, q3.longitude), isCenterCell)
                            labels += QuadrantLabel("4", GeoPoint(q4.latitude, q4.longitude), isCenterCell)
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("MapFragment", "UTM-hok kon niet worden getekend", e)
                    }
                    n += 1000.0
                }
                e += 1000.0
            }
        }

        drawAssignedBlocks(map)
        quadrantLabelsOverlay.setGridCellLabels(cellLabels)
        quadrantLabelsOverlay.setLabels(labels)
        subGrid500mOverlay.isEnabled = showSubGrid500m
        quadrantLabelsOverlay.isEnabled = true
        binding.mapView.invalidate()
    }

    private fun drawAssignedBlocks(map: MapView) {
        assignedBlocks.forEach { block ->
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
                assignedBlocksOverlay.add(Polygon(map).apply {
                    points = listOf(
                        GeoPoint(southWest.latitude, southWest.longitude),
                        GeoPoint(southEast.latitude, southEast.longitude),
                        GeoPoint(northEast.latitude, northEast.longitude),
                        GeoPoint(northWest.latitude, northWest.longitude)
                    )
                    outlinePaint.color = ContextCompat.getColor(
                        requireContext(),
                        R.color.vt5_orange
                    )
                    outlinePaint.strokeWidth = 5f
                    fillPaint.color = Color.TRANSPARENT
                    title = "Toegewezen UTM-hok ${block.displayCode}"
                })
            } catch (error: IllegalArgumentException) {
                android.util.Log.e(
                    "MapFragment",
                    "Toegewezen UTM-hok ${block.code} kon niet worden getekend",
                    error
                )
            }
        }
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
                assignedQuadrantPointsOverlay.setStandplaatsen(
                    profile.assignedStandplaatsen.map { GeoPoint(it.latitude, it.longitude) }
                )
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
        binding.mapView.onResume()
        loadAssignedBlocks()
        refreshNavigationRoutePlan()
    }

    private fun refreshNavigationRoutePlan() {
        val applicationContext = context?.applicationContext ?: return
        lifecycleScope.launch {
            try {
                val plan = withContext(Dispatchers.IO) {
                    UserProfileStore.readNavigationRoutePlan(applicationContext)
                }
                if (_binding != null) displayNavigationButton(plan)
            } catch (error: Exception) {
                android.util.Log.e("MapFragment", "Opgeslagen navigatieroute laden mislukt", error)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    override fun onDestroyView() {
        recognizer?.destroy()
        recognizer = null
        stopHeadingSensor()
        locationOverlay?.disableMyLocation()
        mapEventsOverlay = null
        observationMarkers.clear()
        observationConnections.clear()
        pendingLocationPick = null
        _binding = null
        super.onDestroyView()
    }

    private inner class AssignedQuadrantPointsOverlay : Overlay() {
        private val screenPoint = ScreenPoint()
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
            color = Color.RED
            style = Paint.Style.FILL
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
            val density = resources.displayMetrics.density
            val radius = 4f * density
            strokePaint.strokeWidth = 1.5f * density
            homeLabelPaint.textSize = 13f * density
            centers.forEach { center ->
                mapView.projection.toPixels(center, screenPoint)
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
                mapView.projection.toPixels(location, screenPoint)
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
            val standplaatsRadius = 4.5f * density
            standplaatsen.forEach { location ->
                mapView.projection.toPixels(location, screenPoint)
                canvas.drawCircle(
                    screenPoint.x.toFloat(),
                    screenPoint.y.toFloat(),
                    standplaatsRadius,
                    standplaatsPaint
                )
                canvas.drawCircle(
                    screenPoint.x.toFloat(),
                    screenPoint.y.toFloat(),
                    standplaatsRadius,
                    strokePaint
                )
            }
        }
    }

    private inner class ObservationConnectionOverlay(
        private val from: GeoPoint,
        private val to: GeoPoint,
        private val simultaneous: Boolean
    ) : Overlay() {
        private val startPoint = ScreenPoint()
        private val endPoint = ScreenPoint()
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFFC107")
            style = Paint.Style.STROKE
            strokeWidth = 3.5f * resources.displayMetrics.density
            strokeCap = Paint.Cap.ROUND
            if (simultaneous) pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = linePaint.color
            style = Paint.Style.FILL
        }
        private val arrowPath = Path()

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            mapView.projection.toPixels(from, startPoint)
            mapView.projection.toPixels(to, endPoint)
            val sx = startPoint.x.toFloat()
            val sy = startPoint.y.toFloat()
            val ex = endPoint.x.toFloat()
            val ey = endPoint.y.toFloat()
            val dx = ex - sx
            val dy = ey - sy
            val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (length < 1f) return
            canvas.drawLine(sx, sy, ex, ey, linePaint)

            val unitX = dx / length
            val unitY = dy / length
            val density = resources.displayMetrics.density
            val headLength = 14f * density
            val halfWidth = 7f * density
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
        private val screenPoint = ScreenPoint()
        private val westPoint = ScreenPoint()
        private val eastPoint = ScreenPoint()
        private var lightBackground: Boolean = false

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

        fun setLightBackground(isLight: Boolean) {
            lightBackground = isLight
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return

            val projection = mapView.projection
            val baseUtmTextSize = mapView.context.resources.getDimension(R.dimen.map_utm_code_text_size)
            for (label in gridCellLabels) {
                projection.toPixels(label.position, screenPoint)
                projection.toPixels(label.southWest, westPoint)
                projection.toPixels(label.southEast, eastPoint)
                val cellWidth = kotlin.math.abs(eastPoint.x - westPoint.x).toFloat()
                gridTextPaint.textSize = baseUtmTextSize
                gridHaloPaint.textSize = baseUtmTextSize
                val scale = minOf(1f, cellWidth * 0.78f / gridTextPaint.measureText(label.text))
                if (baseUtmTextSize * scale < 12f) continue
                gridTextPaint.textSize *= scale
                gridHaloPaint.textSize = gridTextPaint.textSize
                gridHaloPaint.strokeWidth = maxOf(1.5f, gridTextPaint.textSize * 0.16f)
                if (lightBackground) {
                    gridTextPaint.color = ContextCompat.getColor(
                        mapView.context,
                        if (label.isCenterCell) R.color.map_utm_code_light_center else R.color.map_utm_code_light_other
                    )
                    gridHaloPaint.color = ContextCompat.getColor(mapView.context, R.color.map_utm_code_light_halo)
                } else {
                    gridTextPaint.color = ContextCompat.getColor(
                        mapView.context,
                        if (label.isCenterCell) R.color.map_utm_code_dark_center else R.color.map_utm_code_dark_other
                    )
                    gridHaloPaint.color = ContextCompat.getColor(mapView.context, R.color.map_utm_code_dark_halo)
                }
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
            if (mapView.zoomLevelDouble < 13.0) return
            for (label in labels) {
                projection.toPixels(label.position, screenPoint)

                if (lightBackground) {
                    textPaint.color = ContextCompat.getColor(
                        mapView.context,
                        if (label.isCenterCell) R.color.map_quadrant_label_light_center else R.color.map_quadrant_label_light_other
                    )
                    haloPaint.color = ContextCompat.getColor(mapView.context, R.color.map_quadrant_label_light_halo)
                } else {
                    textPaint.color = ContextCompat.getColor(
                        mapView.context,
                        if (label.isCenterCell) R.color.map_quadrant_label_dark_center else R.color.map_quadrant_label_dark_other
                    )
                    haloPaint.color = ContextCompat.getColor(mapView.context, R.color.map_quadrant_label_dark_halo)
                }

                val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(label.text, screenPoint.x.toFloat(), screenPoint.y - yOffset, haloPaint)
                canvas.drawText(label.text, screenPoint.x.toFloat(), screenPoint.y - yOffset, textPaint)
            }
        }
    }

    companion object {
        const val PROTOCOL_RESULT_KEY = "field_protocol_observation"
        const val RESULT_STATION_LATITUDE = "station_latitude"
        const val RESULT_STATION_LONGITUDE = "station_longitude"
        const val RESULT_STATION_UTM = "station_utm"
        const val RESULT_PROTOCOL_STARTED_AT = "protocol_started_at"
        const val RESULT_OBSERVED_AT = "observed_at"
        const val RESULT_PLAYBACK_SKIPPED = "playback_skipped"
    }
}