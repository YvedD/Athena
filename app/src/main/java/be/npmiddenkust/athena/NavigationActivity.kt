package be.npmiddenkust.athena

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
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
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import java.util.Locale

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
    }

    private data class NavigationTarget(val point: GeoPoint, val label: String)
    private data class RouteProgress(val distanceAlongMeters: Double, val distanceToRouteMeters: Double)

    private lateinit var binding: ActivityNavigationBinding
    private lateinit var locationManager: LocationManager
    private lateinit var routeMode: RouteMode
    private lateinit var targets: List<NavigationTarget>
    private val markerOverlay = NavigationMarkersOverlay()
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
        Configuration.getInstance().userAgentValue = "${packageName}/Athena-Android"
        binding = ActivityNavigationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val latitudes = intent.getDoubleArrayExtra(EXTRA_TARGET_LATITUDES)
        val longitudes = intent.getDoubleArrayExtra(EXTRA_TARGET_LONGITUDES)
        val labels = intent.getStringArrayListExtra(EXTRA_TARGET_LABELS)
        if (latitudes != null || longitudes != null || labels != null) {
            if (latitudes == null || longitudes == null || labels == null ||
                !configureNavigation(
                    intent.getStringExtra(EXTRA_MODE).orEmpty(),
                    latitudes.toList(),
                    longitudes.toList(),
                    labels,
                    0
                )
            ) {
                Toast.makeText(this, getString(R.string.nav_invalid_points), Toast.LENGTH_LONG).show()
                finish()
                return
            }
        } else {
            lifecycleScope.launch {
                try {
                    val plan = withContext(Dispatchers.IO) {
                        UserProfileStore.readNavigationRoutePlan(applicationContext)
                    }
                    if (plan == null || !plan.canResume ||
                        plan.nextTargetIndex >= plan.targets.size ||
                        !configureNavigation(
                            plan.mode,
                            plan.targets.map { it.latitude },
                            plan.targets.map { it.longitude },
                            ArrayList(plan.targets.map { it.label }),
                            plan.nextTargetIndex
                        )
                    ) {
                        Toast.makeText(
                            this@NavigationActivity,
                            getString(R.string.nav_no_next_station),
                            Toast.LENGTH_LONG
                        ).show()
                        finish()
                    }
                } catch (error: Exception) {
                    Log.e(TAG, "Opgeslagen navigatieroute laden mislukt", error)
                    Toast.makeText(
                        this@NavigationActivity,
                        error.message ?: getString(R.string.nav_load_failed),
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                }
            }
        }
        binding.stopNavigation.setOnClickListener { finish() }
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
        binding.navigationMap.onResume()
        if (isNavigationConfigured) startLocationUpdates()
    }

    private fun configureNavigation(
        modeName: String,
        latitudes: List<Double>,
        longitudes: List<Double>,
        labels: List<String>,
        nextTargetIndex: Int
    ): Boolean {
        val mode = RouteMode.values().firstOrNull { it.name == modeName } ?: return false
        if (latitudes.size < 2 || latitudes.size != longitudes.size ||
            latitudes.size != labels.size ||
            nextTargetIndex !in 0 until latitudes.size ||
            latitudes.any { !it.isFinite() || it !in -90.0..90.0 } ||
            longitudes.any { !it.isFinite() || it !in -180.0..180.0 } ||
            labels.any { it.isBlank() }
        ) return false

        routeMode = mode
        targets = latitudes.indices.map { index ->
            NavigationTarget(GeoPoint(latitudes[index], longitudes[index]), labels[index])
        }
        currentTargetIndex = nextTargetIndex
        binding.navigationMode.text = getString(R.string.nav_mode_header_format, routeMode.label)
        binding.navigationMap.apply {
            setTileSource(AthenaMapTileSources.openTopoMap)
            setMultiTouchControls(true)
            controller.setZoom(12.0)
            controller.setCenter(targets[currentTargetIndex].point)
            overlays.add(markerOverlay)
        }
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
        } else {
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

        val progress = routeProgress(point, leg.points)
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
        speak(
            getString(
                if (isHome) R.string.nav_speech_arrived_home else R.string.nav_speech_arrived_station
            )
        )
        currentTargetIndex++
        persistNavigationProgress()
        activeLeg = null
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
        binding.navigationInstruction.setText(R.string.nav_station_reached_title)
        binding.navigationNextStation.text = getString(R.string.nav_next_destination_format, nextTarget.label)
        binding.navigationStatus.setText(R.string.nav_calculating_next)
        requestLeg(location, currentTargetIndex)
    }

    private fun persistNavigationProgress() {
        if (!::routeMode.isInitialized || !::targets.isInitialized) return
        val nextTargetIndex = currentTargetIndex
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    UserProfileStore.updateNavigationProgress(
                        applicationContext,
                        nextTargetIndex
                    )
                }
                ProjectDataJsonStore.syncAsync(applicationContext)
            } catch (error: Exception) {
                Log.e(TAG, "Navigatievoortgang opslaan mislukt", error)
            }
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
                    OsrmRouteService().calculateNavigationLeg(origin, destination, currentMode)
                }
                if (isFinishing || isDestroyed || targetIndex != currentTargetIndex) return@launch
                nextRetryAtMillis = 0L
                activeLeg = leg
                nextInstructionIndex = -1
                lastSpokenInstructionIndex = -1
                routeOverlay?.let(binding.navigationMap.overlays::remove)
                routeOverlay = Polyline(binding.navigationMap).apply {
                    setPoints(leg.points)
                    outlinePaint.color =
                        ContextCompat.getColor(this@NavigationActivity, R.color.vt5_purple)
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
                        routeProgress(location, leg.points).distanceAlongMeters,
                        targets[targetIndex]
                    )
                }
            } catch (error: Exception) {
                Log.e(TAG, "Navigatieroute naar ${targets[targetIndex].label} berekenen mislukt", error)
                if (!isFinishing && !isDestroyed) {
                    nextRetryAtMillis = System.currentTimeMillis() + 15_000L
                    binding.navigationInstruction.setText(R.string.nav_leg_failed_title)
                    binding.navigationStatus.text =
                        error.message ?: getString(R.string.nav_leg_failed_retry)
                    Toast.makeText(
                        this@NavigationActivity,
                        binding.navigationStatus.text,
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isLoadingLeg = false
            }
        }
    }

    private fun routeProgress(location: GeoPoint, points: List<GeoPoint>): RouteProgress {
        if (points.size < 2) return RouteProgress(0.0, Double.POSITIVE_INFINITY)
        var distanceAlong = 0.0
        var nearestDistance = Double.POSITIVE_INFINITY
        var nearestProgress = 0.0
        for (index in points.indices) {
            val distanceToPoint = distanceMeters(location, points[index])
            if (distanceToPoint < nearestDistance) {
                nearestDistance = distanceToPoint
                nearestProgress = distanceAlong
            }
            if (index < points.lastIndex) {
                distanceAlong += distanceMeters(points[index], points[index + 1])
            }
        }
        return RouteProgress(nearestProgress, nearestDistance)
    }

    private fun distanceMeters(from: GeoPoint, to: GeoPoint): Double {
        val result = FloatArray(1)
        Location.distanceBetween(
            from.latitude,
            from.longitude,
            to.latitude,
            to.longitude,
            result
        )
        return result[0].toDouble()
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
        if (hasLocationUpdates) {
            locationManager.removeUpdates(this)
            hasLocationUpdates = false
        }
        binding.navigationMap.onPause()
        super.onPause()
    }

    override fun onDestroy() {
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
