package be.npmiddenkust.athena

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.databinding.ActivityNavigationBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class NavigationActivity : AppCompatActivity(), LocationListener {
    companion object {
        const val EXTRA_MODE = "navigation_mode"
        const val EXTRA_TARGET_LATITUDES = "navigation_target_latitudes"
        const val EXTRA_TARGET_LONGITUDES = "navigation_target_longitudes"
        const val EXTRA_TARGET_LABELS = "navigation_target_labels"
        private const val TAG = "NavigationActivity"
        private const val ARRIVAL_RADIUS_METERS = 30.0
        private const val OFF_ROUTE_RADIUS_METERS = 75.0
        private const val REROUTE_COOLDOWN_MILLIS = 10_000L
        private const val OFFLINE_RETRY_COOLDOWN_MILLIS = 30_000L
    }

    private data class NavigationTarget(val point: GeoPoint, val label: String)
    private data class RouteProgress(val distanceAlongMeters: Double, val distanceToRouteMeters: Double)

    private lateinit var binding: ActivityNavigationBinding
    private lateinit var locationManager: LocationManager
    private lateinit var routeMode: RouteMode
    private lateinit var targets: List<NavigationTarget>
    private val markerOverlay = NavigationMarkersOverlay()
    private val distanceResult = FloatArray(1)
    private var currentTargetIndex = 0
    private var activeLeg: NavigationLeg? = null
    private var routeOverlay: Polyline? = null
    private var currentLocation: GeoPoint? = null
    private var nextInstructionIndex = -1
    private var lastSpokenInstructionIndex = -1
    private var isLoadingLeg = false
    private var hasLocationUpdates = false
    private var hasZoomedToLocation = false
    private var nextRetryAtMillis = 0L
    private var lastRerouteAtMillis = 0L
    private var textToSpeech: TextToSpeech? = null
    private var speechReady = false
    private var isNavigationConfigured = false
    private var awaitingProtocolAtTarget = false
    private var isOfflineFallbackActive = false
    private var offlineFallbackToastShown = false
    private var cachedFullRoutePoints: List<GeoPoint> = emptyList()
    private var mapThemeMode: NightVisionHelper.MapThemeMode = NightVisionHelper.MapThemeMode.DAY
    private var isSyncingRedLightChip = false

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                startLocationUpdates()
            } else {
                binding.navigationInstruction.setText(R.string.nav_permission_needed)
                binding.navigationStatus.setText(R.string.nav_permission_retry)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appContext = applicationContext
        OfflineMapCacheManager.applyConfigurationDefaults(appContext)
        lifecycleScope.launch(Dispatchers.IO) {
            OfflineMapCacheManager.configure(appContext)
            val loadedPolyline = OfflineMapCacheManager.loadCachedRoutePolyline(appContext)
            withContext(Dispatchers.Main) {
                if (!isFinishing && !isDestroyed) {
                    cachedFullRoutePoints = loadedPolyline
                    if (isOfflineFallbackActive && !awaitingProtocolAtTarget) {
                        val location = currentLocation
                        val target = if (::targets.isInitialized) {
                            targets.getOrNull(currentTargetIndex)
                        } else {
                            null
                        }
                        if (location != null && target != null) {
                            updateOfflineFallbackGuidance(location, target)
                        }
                    }
                }
            }
        }
        binding = ActivityNavigationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        mapThemeMode = NightVisionHelper.resolveActiveMode(this)
        syncRedLightChip()
        applyNavigationMapTheme()
        binding.chipNavRedLight.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingRedLightChip) return@setOnCheckedChangeListener
            val targetMode = if (isChecked) {
                NightVisionHelper.MapThemeMode.RED_LIGHT
            } else {
                NightVisionHelper.resolveModeAfterDisablingRedLight(this)
            }
            mapThemeMode = targetMode
            NightVisionHelper.setUserSelectedMode(this, targetMode)
            syncRedLightChip()
            applyNavigationMapTheme()
        }

        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val latitudes = intent.getDoubleArrayExtra(EXTRA_TARGET_LATITUDES)
        val longitudes = intent.getDoubleArrayExtra(EXTRA_TARGET_LONGITUDES)
        val labels = intent.getStringArrayListExtra(EXTRA_TARGET_LABELS)
        if (latitudes == null || longitudes == null || labels == null ||
            !configureNavigation(
                intent.getStringExtra(EXTRA_MODE).orEmpty(),
                latitudes.toList(),
                longitudes.toList(),
                labels
            )
        ) {
            Toast.makeText(this, getString(R.string.nav_invalid_points), Toast.LENGTH_LONG).show()
            finish()
            return
        }
        binding.btnSkipToNextStation.setOnClickListener { skipToNextTarget() }
        binding.stopNavigation.setOnClickListener {
            val intent = Intent(this, StartActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
            finish()
        }
        textToSpeech = TextToSpeech(this) { status ->
            if (isFinishing || isDestroyed) return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                val tts = textToSpeech ?: return@TextToSpeech
                val belgianDutch = tts.setLanguage(Locale.forLanguageTag("nl-BE"))
                speechReady = if (
                    belgianDutch == TextToSpeech.LANG_MISSING_DATA ||
                    belgianDutch == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    val dutch = tts.setLanguage(Locale.forLanguageTag("nl"))
                    dutch != TextToSpeech.LANG_MISSING_DATA &&
                        dutch != TextToSpeech.LANG_NOT_SUPPORTED
                } else {
                    true
                }
                if (!speechReady) {
                    binding.navigationStatus.setText(R.string.nav_tts_dutch_missing)
                }
            } else {
                Log.e(TAG, "Tekst-naar-spraak kon niet worden gestart (status $status)")
                binding.navigationStatus.setText(R.string.nav_tts_unavailable)
            }
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        mapThemeMode = NightVisionHelper.resolveActiveMode(this)
        syncRedLightChip()
        applyNavigationMapTheme()
        binding.navigationMap.onResume()
        if (isNavigationConfigured) startLocationUpdates()
    }

    private fun syncRedLightChip() {
        isSyncingRedLightChip = true
        binding.chipNavRedLight.isChecked = mapThemeMode == NightVisionHelper.MapThemeMode.RED_LIGHT
        isSyncingRedLightChip = false
    }

    private fun routeLineColor(): Int = ContextCompat.getColor(
        this,
        if (mapThemeMode == NightVisionHelper.MapThemeMode.RED_LIGHT) {
            R.color.map_navigation_route_line_red_light
        } else {
            R.color.map_navigation_route_line
        }
    )

    private fun applyNavigationMapTheme() {
        val redLight = mapThemeMode == NightVisionHelper.MapThemeMode.RED_LIGHT
        NightVisionHelper.applyToMapView(binding.navigationMap, mapThemeMode)
        routeOverlay?.outlinePaint?.color = routeLineColor()
        markerOverlay.updateTheme(redLight)
        NightVisionHelper.applyWindowNightDimming(window, redLight)
        binding.navigationMap.invalidate()
    }

    private fun configureNavigation(
        modeName: String,
        latitudes: List<Double>,
        longitudes: List<Double>,
        labels: List<String>
    ): Boolean {
        val mode = RouteMode.values().firstOrNull { it.name == modeName } ?: return false
        if (latitudes.size < 2 || latitudes.size != longitudes.size ||
            latitudes.size != labels.size ||
            latitudes.any { !it.isFinite() || it !in -90.0..90.0 } ||
            longitudes.any { !it.isFinite() || it !in -180.0..180.0 } ||
            labels.any { it.isBlank() }
        ) return false

        routeMode = mode
        targets = latitudes.indices.map { index ->
            NavigationTarget(GeoPoint(latitudes[index], longitudes[index]), labels[index])
        }
        currentTargetIndex = 0
        awaitingProtocolAtTarget = false
        setArrivalActionsVisible(false)
        binding.navigationMode.text = getString(R.string.nav_mode_header_format, routeMode.label)
        binding.navigationMap.apply {
            setMultiTouchControls(true)
            controller.setZoom(12.0)
            controller.setCenter(targets[currentTargetIndex].point)
            if (markerOverlay !in overlays) {
                overlays.add(markerOverlay)
            }
        }
        applyNavigationMapTheme()
        isNavigationConfigured = true
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            startLocationUpdates()
        }
        return true
    }

    private fun startLocationUpdates() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            return
        }
        if (hasLocationUpdates) return

        var requested = false
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.requestLocationUpdates(provider, 1_000L, 4f, this)
                    requested = true
                }
            } catch (error: SecurityException) {
                Log.e(TAG, "Geen locatietoestemming voor $provider", error)
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "Locatieprovider niet beschikbaar: $provider", error)
            }
        }
        hasLocationUpdates = requested
        if (!requested) {
            binding.navigationInstruction.setText(R.string.nav_no_location_source)
            binding.navigationStatus.setText(R.string.nav_enable_gps)
        } else if (!awaitingProtocolAtTarget && currentTargetIndex < targets.size) {
            binding.navigationInstruction.setText(R.string.nav_waiting_gps)
            binding.navigationStatus.setText(R.string.nav_preparing_route)
        }
    }

    override fun onLocationChanged(location: Location) {
        val point = GeoPoint(location.latitude, location.longitude)
        currentLocation = point
        markerOverlay.setCurrentLocation(point)
        if (!hasZoomedToLocation) {
            binding.navigationMap.controller.setZoom(16.0)
            hasZoomedToLocation = true
        }
        binding.navigationMap.controller.animateTo(point)

        if (awaitingProtocolAtTarget) {
            binding.navigationMap.invalidate()
            return
        }

        val target = targets.getOrNull(currentTargetIndex) ?: return
        markerOverlay.setTarget(target.point)
        val distanceToTarget = distanceMeters(point, target.point)
        if (distanceToTarget <= ARRIVAL_RADIUS_METERS &&
            (location.accuracy <= 40f || distanceToTarget <= 15.0)
        ) {
            arriveAtTarget(point)
            return
        }

        val leg = activeLeg
        if (leg == null) {
            if (isOfflineFallbackActive) {
                updateOfflineFallbackGuidance(point, target)
                if (!isLoadingLeg && System.currentTimeMillis() >= nextRetryAtMillis) {
                    requestLeg(point, currentTargetIndex)
                }
                return
            }
            if (!isLoadingLeg && System.currentTimeMillis() >= nextRetryAtMillis) {
                requestLeg(point, currentTargetIndex)
            }
            binding.navigationNextStation.text = getString(
                R.string.nav_next_destination_distance_format,
                target.label,
                formatDistance(distanceToTarget)
            )
            return
        }

        val progress = routeProgress(point, leg.points.toGeoPoints())
        if (progress.distanceToRouteMeters > OFF_ROUTE_RADIUS_METERS &&
            System.currentTimeMillis() - lastRerouteAtMillis >= REROUTE_COOLDOWN_MILLIS &&
            !isLoadingLeg
        ) {
            lastRerouteAtMillis = System.currentTimeMillis()
            activeLeg = null
            requestLeg(point, currentTargetIndex)
            binding.navigationStatus.setText(R.string.nav_off_route)
            return
        }
        updateGuidance(leg, progress.distanceAlongMeters, target)
    }

    private fun updateGuidance(
        leg: NavigationLeg,
        progressMeters: Double,
        target: NavigationTarget
    ) {
        val instructions = leg.instructions
        if (nextInstructionIndex !in instructions.indices) {
            nextInstructionIndex = instructions.indexOfFirst {
                it.text != "Aangekomen"
            }.takeIf { it >= 0 } ?: instructions.lastIndex
        }
        while (nextInstructionIndex < instructions.lastIndex) {
            val current = instructions[nextInstructionIndex]
            val completionPoint = current.distanceAlongRouteMeters +
                if (current.isContinuous) current.segmentDistanceMeters else 0.0
            val passedInstruction = if (current.isContinuous) {
                completionPoint <= progressMeters
            } else {
                completionPoint < progressMeters - 25.0
            }
            if (!passedInstruction) break
            nextInstructionIndex = (nextInstructionIndex + 1 until instructions.size)
                .firstOrNull { instructions[it].text != "Aangekomen" }
                ?: instructions.lastIndex
            lastSpokenInstructionIndex = -1
        }

        val instruction = instructions[nextInstructionIndex]
        val metersToManeuver = instruction.distanceAlongRouteMeters - progressMeters
        val metersRemainingInSegment = (
            instruction.distanceAlongRouteMeters +
                instruction.segmentDistanceMeters -
                progressMeters
            ).coerceAtLeast(0.0)
        val instructionText = when {
            instruction.text == "Aangekomen" -> getString(R.string.nav_follow_route)
            instruction.isContinuous && metersToManeuver > 25.0 -> getString(
                R.string.nav_in_distance_for_format,
                formatDistance(metersToManeuver),
                instruction.text.replaceFirstChar { it.lowercase(Locale.getDefault()) },
                formatDistance(instruction.segmentDistanceMeters)
            )
            instruction.isContinuous -> getString(
                R.string.nav_continue_for_format,
                instruction.text,
                formatDistance(metersRemainingInSegment)
            )
            metersToManeuver <= 0.0 -> getString(
                R.string.nav_now_instruction_format,
                instruction.text.lowercase(Locale.getDefault())
            )
            else -> getString(
                R.string.nav_in_distance_format,
                formatDistance(metersToManeuver),
                instruction.text.replaceFirstChar { it.lowercase(Locale.getDefault()) }
            )
        }
        binding.navigationInstruction.text = instructionText
        val targetType = if (target.label == getString(R.string.home_label)) {
            getString(R.string.nav_back_to)
        } else {
            getString(R.string.nav_next_station_prefix)
        }
        binding.navigationNextStation.text = getString(
            R.string.nav_next_target_distance_format,
            targetType,
            target.label,
            formatDistance((leg.distanceMeters - progressMeters).coerceAtLeast(0.0))
        )
        binding.navigationStatus.text = getString(
            R.string.nav_status_heading_format,
            routeMode.label.lowercase(Locale.getDefault()),
            formatDistance(progressMeters)
        )

        if (nextInstructionIndex != lastSpokenInstructionIndex) {
            when {
                instruction.isContinuous && metersToManeuver > 180.0 -> Unit
                instruction.isContinuous -> {
                    val speech = if (metersToManeuver > 25.0) {
                        getString(
                            R.string.nav_speech_in_for_format,
                            formatDistanceForSpeech(metersToManeuver),
                            instruction.text,
                            formatDistanceForSpeech(instruction.segmentDistanceMeters)
                        )
                    } else {
                        getString(
                            R.string.nav_speech_for_format,
                            instruction.text,
                            formatDistanceForSpeech(metersRemainingInSegment)
                        )
                    }
                    speak(speech)
                    lastSpokenInstructionIndex = nextInstructionIndex
                }
                metersToManeuver in 0.0..180.0 -> {
                    if (metersToManeuver <= 10.0) {
                        speak(getString(R.string.nav_speech_now_format, instruction.text))
                    } else {
                        speak(
                            getString(
                                R.string.nav_speech_in_format,
                                formatDistanceForSpeech(metersToManeuver),
                                instruction.text
                            )
                        )
                    }
                    lastSpokenInstructionIndex = nextInstructionIndex
                }
                metersToManeuver < 0.0 -> {
                    speak(instruction.text)
                    lastSpokenInstructionIndex = nextInstructionIndex
                }
            }
        }
    }

    private fun arriveAtTarget(location: GeoPoint) {
        val arrived = targets[currentTargetIndex]
        val isHome = arrived.label == getString(R.string.home_label)
        activeLeg = null
        isOfflineFallbackActive = false
        offlineFallbackToastShown = false
        nextInstructionIndex = -1
        lastSpokenInstructionIndex = -1
        routeOverlay?.let(binding.navigationMap.overlays::remove)
        routeOverlay = null

        if (isHome) {
            awaitingProtocolAtTarget = false
            setArrivalActionsVisible(false)
            speak(getString(R.string.nav_speech_arrived_home))
            currentTargetIndex++

            if (currentTargetIndex >= targets.size) {
                binding.navigationInstruction.setText(R.string.nav_completed_title)
                binding.navigationNextStation.setText(R.string.nav_completed_home)
                binding.navigationStatus.setText(R.string.nav_completed_status)
                markerOverlay.setTarget(null)
                binding.navigationMap.invalidate()
                return
            }

            val nextTarget = targets[currentTargetIndex]
            markerOverlay.setTarget(nextTarget.point)
            binding.navigationInstruction.setText(R.string.nav_station_reached_title)
            binding.navigationNextStation.text = getString(R.string.nav_next_destination_format, nextTarget.label)
            binding.navigationStatus.setText(R.string.nav_calculating_next)
            requestLeg(location, currentTargetIndex)
            return
        }

        awaitingProtocolAtTarget = true
        speak(getString(R.string.nav_speech_arrived_station))
        markerOverlay.setTarget(arrived.point)
        binding.navigationInstruction.setText(R.string.nav_station_reached_title)
        binding.navigationNextStation.text = arrived.label
        binding.navigationStatus.setText(R.string.nav_informative_waypoint_reached_status)
        setArrivalActionsVisible(true)
        binding.navigationMap.invalidate()
    }

    private fun skipToNextTarget() {
        if (!::targets.isInitialized || currentTargetIndex !in targets.indices) return
        val previousPoint = targets[currentTargetIndex].point
        awaitingProtocolAtTarget = false
        setArrivalActionsVisible(false)
        currentTargetIndex++
        activeLeg = null
        isOfflineFallbackActive = false
        offlineFallbackToastShown = false
        nextInstructionIndex = -1
        lastSpokenInstructionIndex = -1
        routeOverlay?.let(binding.navigationMap.overlays::remove)
        routeOverlay = null

        if (currentTargetIndex >= targets.size) {
            binding.navigationInstruction.setText(R.string.nav_completed_title)
            binding.navigationNextStation.setText(R.string.nav_completed_home)
            binding.navigationStatus.setText(R.string.nav_completed_status)
            markerOverlay.setTarget(null)
            binding.navigationMap.invalidate()
            return
        }

        val nextTarget = targets[currentTargetIndex]
        markerOverlay.setTarget(nextTarget.point)
        binding.navigationInstruction.setText(R.string.nav_station_skipped_title)
        binding.navigationNextStation.text = getString(R.string.nav_next_destination_format, nextTarget.label)
        binding.navigationStatus.setText(R.string.nav_calculating_next)
        binding.navigationMap.invalidate()
        requestLeg(currentLocation ?: previousPoint, currentTargetIndex)
    }

    private fun setArrivalActionsVisible(visible: Boolean) {
        val hasNextTarget = ::targets.isInitialized && currentTargetIndex + 1 < targets.size
        binding.btnSkipToNextStation.visibility = if (visible && hasNextTarget) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun requestLeg(origin: GeoPoint, targetIndex: Int) {
        if (isLoadingLeg || targetIndex !in targets.indices) return
        isLoadingLeg = true
        val destination = targets[targetIndex].point
        val currentMode = routeMode
        lifecycleScope.launch {
            try {
                val leg = withContext(Dispatchers.IO) {
                    OsrmRouteService().calculateNavigationLeg(
                        origin.toGeoCoordinate(),
                        destination.toGeoCoordinate(),
                        currentMode
                    )
                }
                if (isFinishing || isDestroyed || targetIndex != currentTargetIndex || awaitingProtocolAtTarget) {
                    return@launch
                }
                nextRetryAtMillis = 0L
                isOfflineFallbackActive = false
                offlineFallbackToastShown = false
                activeLeg = leg
                nextInstructionIndex = -1
                lastSpokenInstructionIndex = -1
                val legGeoPoints = leg.points.toGeoPoints()
                routeOverlay?.let(binding.navigationMap.overlays::remove)
                routeOverlay = Polyline(binding.navigationMap).apply {
                    setPoints(legGeoPoints)
                    outlinePaint.color = routeLineColor()
                    outlinePaint.strokeWidth = 3f * resources.displayMetrics.density
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                }
                binding.navigationMap.overlays.remove(markerOverlay)
                binding.navigationMap.overlays.add(routeOverlay)
                binding.navigationMap.overlays.add(markerOverlay)
                markerOverlay.setTarget(destination)
                binding.navigationMap.invalidate()
                currentLocation?.let { location ->
                    updateGuidance(
                        leg,
                        routeProgress(location, legGeoPoints).distanceAlongMeters,
                        targets[targetIndex]
                    )
                }
            } catch (error: Exception) {
                Log.w(TAG, "Online OSRM-navigatie naar ${targets[targetIndex].label} niet beschikbaar; offline fallback actief", error)
                if (!isFinishing && !isDestroyed &&
                    targetIndex == currentTargetIndex &&
                    !awaitingProtocolAtTarget
                ) {
                    nextRetryAtMillis = System.currentTimeMillis() + OFFLINE_RETRY_COOLDOWN_MILLIS
                    isOfflineFallbackActive = true
                    val liveLocation = currentLocation ?: origin
                    updateOfflineFallbackGuidance(liveLocation, targets[targetIndex])
                    if (!offlineFallbackToastShown) {
                        offlineFallbackToastShown = true
                        Toast.makeText(
                            this@NavigationActivity,
                            getString(R.string.nav_offline_mode_status),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } finally {
                isLoadingLeg = false
            }
        }
    }

    private fun updateOfflineFallbackGuidance(location: GeoPoint, target: NavigationTarget) {
        val fallbackPoints = OfflineMapCacheManager.extractCachedLegPoints(
            cachedFullRoutePoints,
            location,
            target.point
        )
        val isDirectLine = fallbackPoints.size <= 2
        val density = resources.displayMetrics.density

        routeOverlay?.let(binding.navigationMap.overlays::remove)
        routeOverlay = Polyline(binding.navigationMap).apply {
            setPoints(fallbackPoints)
            outlinePaint.color = routeLineColor()
            outlinePaint.strokeWidth = 3f * density
            outlinePaint.strokeCap = Paint.Cap.ROUND
            outlinePaint.strokeJoin = Paint.Join.ROUND
            if (isDirectLine) {
                outlinePaint.pathEffect = DashPathEffect(
                    floatArrayOf(10f * density, 7f * density),
                    0f
                )
            }
        }
        binding.navigationMap.overlays.remove(markerOverlay)
        binding.navigationMap.overlays.add(routeOverlay)
        binding.navigationMap.overlays.add(markerOverlay)
        markerOverlay.setTarget(target.point)
        binding.navigationMap.invalidate()

        val distanceToTarget = distanceMeters(location, target.point)
        val bearingDegrees = initialBearingDegrees(location, target.point)
        val roundedBearing = bearingDegrees.roundToInt() % 360
        val cardinal = cardinalDirectionLabel(bearingDegrees)
        val targetType = if (target.label == getString(R.string.home_label)) {
            getString(R.string.nav_back_to)
        } else {
            getString(R.string.nav_next_station_prefix)
        }

        binding.navigationInstruction.text = getString(
            if (isDirectLine) {
                R.string.nav_offline_instruction_format
            } else {
                R.string.nav_offline_route_instruction_format
            },
            cardinal,
            roundedBearing,
            formatDistance(distanceToTarget)
        )
        binding.navigationNextStation.text = getString(
            R.string.nav_next_target_distance_format,
            targetType,
            target.label,
            formatDistance(distanceToTarget)
        )
        binding.navigationStatus.setText(R.string.nav_offline_mode_status)
    }

    private fun initialBearingDegrees(from: GeoPoint, to: GeoPoint): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val deltaLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(deltaLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(deltaLon)
        val degrees = Math.toDegrees(atan2(y, x))
        return (degrees + 360.0) % 360.0
    }

    private fun cardinalDirectionLabel(bearingDegrees: Double): String {
        val index = (((bearingDegrees + 22.5) % 360.0) / 45.0).toInt().coerceIn(0, 7)
        val resId = when (index) {
            0 -> R.string.nav_cardinal_n
            1 -> R.string.nav_cardinal_ne
            2 -> R.string.nav_cardinal_e
            3 -> R.string.nav_cardinal_se
            4 -> R.string.nav_cardinal_s
            5 -> R.string.nav_cardinal_sw
            6 -> R.string.nav_cardinal_w
            else -> R.string.nav_cardinal_nw
        }
        return getString(resId)
    }

    private fun routeProgress(location: GeoPoint, points: List<GeoPoint>): RouteProgress {
        if (points.size < 2) return RouteProgress(0.0, Double.POSITIVE_INFINITY)
        val metersPerDegLat = 111_320.0
        val metersPerDegLon = 111_320.0 * cos(Math.toRadians(location.latitude))
        val originLat = location.latitude
        val originLon = location.longitude

        var accumulated = 0.0
        var nearestDistance = Double.POSITIVE_INFINITY
        var nearestProgress = 0.0

        var ax = (points[0].longitude - originLon) * metersPerDegLon
        var ay = (points[0].latitude - originLat) * metersPerDegLat

        for (index in 0 until points.lastIndex) {
            val next = points[index + 1]
            val bx = (next.longitude - originLon) * metersPerDegLon
            val by = (next.latitude - originLat) * metersPerDegLat

            val abx = bx - ax
            val aby = by - ay
            val abLenSq = abx * abx + aby * aby
            val segmentLength = sqrt(abLenSq)

            val t = if (abLenSq > 0.0) {
                ((-ax * abx - ay * aby) / abLenSq).coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            val projX = ax + t * abx
            val projY = ay + t * aby
            val distanceToSegment = sqrt(projX * projX + projY * projY)

            if (distanceToSegment < nearestDistance) {
                nearestDistance = distanceToSegment
                nearestProgress = accumulated + t * segmentLength
            }

            accumulated += segmentLength
            ax = bx
            ay = by
        }
        return RouteProgress(nearestProgress, nearestDistance)
    }

    private fun distanceMeters(from: GeoPoint, to: GeoPoint): Double {
        Location.distanceBetween(
            from.latitude,
            from.longitude,
            to.latitude,
            to.longitude,
            distanceResult
        )
        return distanceResult[0].toDouble()
    }

    private fun formatDistance(meters: Double): String =
        if (meters >= 1_000.0) {
            String.format(Locale.getDefault(), "%.1f km", meters / 1_000.0)
        } else {
            "${meters.coerceAtLeast(0.0).toInt()} m"
        }

    private fun formatDistanceForSpeech(meters: Double): String =
        if (meters >= 1_000.0) {
            String.format(Locale.forLanguageTag("nl-BE"), "%.1f kilometer", meters / 1_000.0)
        } else {
            "${meters.coerceAtLeast(0.0).toInt()} meter"
        }

    private fun speak(text: String) {
        if (speechReady) {
            textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "athena-navigation")
        }
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        if (hasLocationUpdates) {
            locationManager.removeUpdates(this)
            hasLocationUpdates = false
        }
        binding.navigationMap.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroy()
    }

    private inner class NavigationMarkersOverlay : Overlay() {
        private val pixel = Point()
        private var current: GeoPoint? = null
        private var target: GeoPoint? = null
        private val currentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 130, 255)
            style = Paint.Style.FILL
        }
        private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            style = Paint.Style.FILL
        }
        private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
        }

        fun updateTheme(isRedLight: Boolean) {
            if (isRedLight) {
                currentPaint.color = ContextCompat.getColor(
                    this@NavigationActivity,
                    R.color.map_navigation_current_red_light
                )
                targetPaint.color = ContextCompat.getColor(
                    this@NavigationActivity,
                    R.color.map_navigation_target_red_light
                )
                outlinePaint.color = ContextCompat.getColor(
                    this@NavigationActivity,
                    R.color.map_navigation_outline_red_light
                )
            } else {
                currentPaint.color = Color.rgb(0, 130, 255)
                targetPaint.color = Color.RED
                outlinePaint.color = Color.WHITE
            }
        }

        fun setCurrentLocation(point: GeoPoint) {
            current = point
        }

        fun setTarget(point: GeoPoint?) {
            target = point
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val density = resources.displayMetrics.density
            outlinePaint.strokeWidth = 2f * density
            current?.let { point ->
                mapView.projection.toPixels(point, pixel)
                drawMarker(canvas, pixel, 7f * density, currentPaint)
            }
            target?.let { point ->
                mapView.projection.toPixels(point, pixel)
                drawMarker(canvas, pixel, 6f * density, targetPaint)
            }
        }

        private fun drawMarker(canvas: Canvas, pixel: Point, radius: Float, paint: Paint) {
            canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, paint)
            canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, outlinePaint)
        }
    }
}
