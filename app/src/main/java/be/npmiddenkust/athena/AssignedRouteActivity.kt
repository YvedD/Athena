package be.npmiddenkust.athena

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.databinding.ActivityAssignedRouteBinding
import com.google.android.material.chip.Chip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.sqrt

class AssignedRouteActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_SELECTED_BLOCK_CODES = "selected_block_codes"
    }

    private data class RouteCalculationOutcome(
        val route: CalculatedRoute,
        val standplaatsSaveError: Exception?
    )

    private data class LoadedRouteData(
        val home: HomeLocation,
        val blocks: List<AssignedBlockGeometry>,
        val selectedCodes: Set<String>,
        val userSelectedStandplaatsen: Map<Pair<String, Int>, AssignedStandplaats>
    )

    private lateinit var binding: ActivityAssignedRouteBinding
    private var blockGeometry: List<AssignedBlockGeometry> = emptyList()
    private var homeLocation: HomeLocation? = null
    private var userSelectedStandplaatsen: Map<Pair<String, Int>, AssignedStandplaats> = emptyMap()
    private var currentRoute: CalculatedRoute? = null
    private var selectedRouteMode = RouteMode.BICYCLE
    private val selectedBlockCodes = linkedSetOf<String>()
    private val blockPolygons = mutableMapOf<String, Polygon>()
    private val quadrantPolygons = mutableMapOf<String, MutableList<Polygon>>()
    private var isCalculatingRoute = false
    private var routeProgress: androidx.appcompat.app.AlertDialog? = null
    private var pendingExport: Bitmap? = null

    private val savePngLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
            savePendingPng(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = "${packageName}/Athena-Android"
        binding = ActivityAssignedRouteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        binding.assignedRouteMap.apply {
            setTileSource(AthenaMapTileSources.openTopoMap)
            setMultiTouchControls(true)
            controller.setZoom(10.0)
            controller.setCenter(GeoPoint(51.238, 2.976))
        }
        binding.routeBack.setOnClickListener { finish() }
        binding.recalculateRoute.setOnClickListener { calculateRoute() }
        binding.saveRoutePng.setOnClickListener { launchPngExport() }
        binding.startNavigation.setOnClickListener { launchNavigation() }
        binding.routeModeBicycle.isChecked = true
        binding.routeModeSelector.setOnCheckedStateChangeListener { _, checkedIds ->
            val newMode = if (R.id.route_mode_car in checkedIds) {
                RouteMode.CAR
            } else {
                RouteMode.BICYCLE
            }
            if (newMode != selectedRouteMode) {
                selectedRouteMode = newMode
                binding.routeTitle.text = getString(
                    R.string.route_title_format,
                    newMode.label.lowercase(Locale.getDefault())
                )
                if (blockGeometry.isNotEmpty() && !isCalculatingRoute) {
                    calculateRoute()
                }
            }
        }
        binding.routeBlocksGroup.isSingleSelection = false
        binding.routeBlocksGroup.isSelectionRequired = false
        loadAssignedBlocks()
    }

    private fun loadAssignedBlocks() {
        val progress = ProgressDialogHelper.show(this, getString(R.string.route_loading_utm))
        lifecycleScope.launch {
            try {
                val routeData = withContext(Dispatchers.IO) {
                    val profile = UserProfileStore.read(applicationContext)
                    val home = profile.homeLocation
                        ?: throw IllegalStateException(
                            getString(R.string.route_need_home_settings)
                        )
                    val blocks = AssignedRouteGeometry.fromCodes(profile.assignedUtmBlocks)
                    val requestedCodes = intent
                        .getStringArrayListExtra(EXTRA_SELECTED_BLOCK_CODES)
                        ?.toSet()
                        ?: profile.assignedUtmBlocks
                    val selectedCodes = requestedCodes intersect blocks
                        .map { it.block.code }
                        .toSet()
                    require(selectedCodes.isNotEmpty()) {
                        getString(R.string.route_select_utm_settings)
                    }
                    blocks.also {
                        val quadrants = blocks.flatMap { geometry ->
                            geometry.quadrantCenters.mapIndexed { index, point ->
                                AssignedQuadrant(
                                    blockCode = geometry.block.code,
                                    quadrant = index + 1,
                                    latitude = point.latitude,
                                    longitude = point.longitude
                                )
                            }
                        }
                        UserProfileStore.saveAssignedQuadrants(
                            applicationContext,
                            quadrants
                        )
                    }
                    LoadedRouteData(
                        home = home,
                        blocks = blocks,
                        selectedCodes = selectedCodes,
                        userSelectedStandplaatsen = profile.assignedStandplaatsen
                            .filter { it.source == "USER_SELECTED" }
                            .associateBy { it.blockCode to it.quadrant }
                    )
                }
                if (isFinishing || isDestroyed) return@launch
                homeLocation = routeData.home
                blockGeometry = routeData.blocks
                userSelectedStandplaatsen = routeData.userSelectedStandplaatsen
                selectedBlockCodes.clear()
                selectedBlockCodes.addAll(routeData.selectedCodes)
                renderBlockSelection()
                drawAssignedBlocks()
                ProjectDataJsonStore.syncAsync(applicationContext)
                binding.routeStatus.text = getString(
                    R.string.route_status_departure_format,
                    selectedBlockCodes.size,
                    blockGeometry.size
                )
                binding.recalculateRoute.isEnabled = true
                progress.dismiss()
                calculateRoute()
            } catch (error: Exception) {
                android.util.Log.e("AssignedRouteActivity", "UTM-hokken voor route laden mislukt", error)
                binding.routeStatus.text =
                    error.message ?: getString(R.string.route_load_failed)
                Toast.makeText(
                    this@AssignedRouteActivity,
                    binding.routeStatus.text,
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                progress.dismiss()
            }
        }
    }

    private fun drawAssignedBlocks() {
        val map = binding.assignedRouteMap
        blockPolygons.clear()
        quadrantPolygons.clear()
        blockGeometry.forEach { geometry ->
            val polygon = Polygon(map).apply {
                points = geometry.corners
                outlinePaint.strokeWidth = 2f * resources.displayMetrics.density
                title = getString(R.string.route_polygon_title_format, geometry.block.displayCode)
            }
            blockPolygons[geometry.block.code] = polygon
            map.overlays.add(polygon)
            val quadrantShapes = geometry.quadrantCorners.mapIndexed { index, corners ->
                Polygon(map).apply {
                    points = corners
                    outlinePaint.strokeWidth = 1.5f * resources.displayMetrics.density
                    title = "Kwadrant ${index + 1} · ${geometry.block.displayCode}"
                }
            }.toMutableList()
            quadrantPolygons[geometry.block.code] = quadrantShapes
            quadrantShapes.forEach(map.overlays::add)
            updatePolygonSelection(polygon, geometry.block.code)
            quadrantShapes.forEach { updateQuadrantSelection(it, geometry.block.code) }
        }
        map.overlays.add(
            QuadrantCentersOverlay(selectedQuadrantCenters())
        )
        val homePoint = homeLocation?.let { GeoPoint(it.latitude, it.longitude) }
        if (homePoint != null) map.overlays.add(HomeLocationOverlay(homePoint))

        val boundsPoints = blockGeometry.flatMap(AssignedBlockGeometry::corners) +
            listOfNotNull(homePoint)
        val bounds = BoundingBox(
            boundsPoints.maxOf { it.latitude },
            boundsPoints.maxOf { it.longitude },
            boundsPoints.minOf { it.latitude },
            boundsPoints.minOf { it.longitude }
        )
        map.post {
            if (!isFinishing && !isDestroyed) {
                map.zoomToBoundingBox(
                    bounds,
                    true,
                    (36 * resources.displayMetrics.density).toInt()
                )
            }
        }
    }

    private fun renderBlockSelection() {
        binding.routeBlocksGroup.removeAllViews()
        blockGeometry.forEach { geometry ->
            val chip = layoutInflater.inflate(
                R.layout.view_chip,
                binding.routeBlocksGroup,
                false
            ) as Chip
            chip.text = geometry.block.displayCode
            chip.contentDescription = getString(R.string.route_chip_select_desc_format, geometry.block.code)
            chip.isChecked = geometry.block.code in selectedBlockCodes
            chip.setOnCheckedChangeListener { _, checked ->
                if (checked) {
                    selectedBlockCodes.add(geometry.block.code)
                } else {
                    selectedBlockCodes.remove(geometry.block.code)
                }
                onBlockSelectionChanged()
            }
            binding.routeBlocksGroup.addView(chip)
        }
        updateSelectionCount()
    }

    private fun selectedQuadrantCenters(): List<GeoPoint> =
        blockGeometry
            .filter { it.block.code in selectedBlockCodes }
            .flatMap(AssignedBlockGeometry::quadrantCenters)

    private fun updatePolygonSelection(polygon: Polygon, blockCode: String) {
        val selected = blockCode in selectedBlockCodes
        polygon.fillPaint.color = if (selected) {
            Color.argb(60, 0, 120, 255)
        } else {
            Color.argb(12, 0, 120, 255)
        }
        polygon.outlinePaint.color = if (selected) {
            Color.argb(185, 0, 100, 210)
        } else {
            Color.argb(65, 0, 100, 210)
        }
    }

    private fun updateQuadrantSelection(polygon: Polygon, blockCode: String) {
        val selected = blockCode in selectedBlockCodes
        polygon.fillPaint.color = if (selected) {
            Color.argb(18, 0, 220, 255)
        } else {
            Color.TRANSPARENT
        }
        polygon.outlinePaint.color = if (selected) {
            Color.argb(150, 0, 220, 255)
        } else {
            Color.argb(35, 0, 220, 255)
        }
    }

    private fun updateSelectionCount() {
        binding.routeSelectionCount.text = getString(
            R.string.route_selection_count_format,
            selectedBlockCodes.size,
            blockGeometry.size
        )
    }

    private fun onBlockSelectionChanged() {
        blockPolygons.forEach { (code, polygon) -> updatePolygonSelection(polygon, code) }
        quadrantPolygons.forEach { (code, polygons) ->
            polygons.forEach { updateQuadrantSelection(it, code) }
        }
        binding.assignedRouteMap.overlays
            .filterIsInstance<QuadrantCentersOverlay>()
            .forEach { it.setCenters(selectedQuadrantCenters()) }
        currentRoute = null
        binding.saveRoutePng.isEnabled = false
        binding.startNavigation.isEnabled = false
        binding.assignedRouteMap.overlays.removeAll {
            it is RouteLineOverlay || it is RoadStandplaatsOverlay
        }
        binding.assignedRouteMap.invalidate()
        binding.routeStatus.setText(
            if (selectedBlockCodes.isEmpty()) {
                R.string.route_select_min_one
            } else {
                R.string.route_selection_updated
            }
        )
        binding.recalculateRoute.isEnabled =
            selectedBlockCodes.isNotEmpty() && !isCalculatingRoute
        updateSelectionCount()
    }

    private fun calculateRoute() {
        if (blockGeometry.isEmpty()) return
        if (selectedBlockCodes.isEmpty()) {
            binding.routeStatus.setText(R.string.route_select_min_one)
            return
        }
        val home = homeLocation
        if (home == null) {
            binding.routeStatus.setText(R.string.route_need_home_settings)
            return
        }
        val routeMode = selectedRouteMode
        val routeBlocks = blockGeometry.filter { it.block.code in selectedBlockCodes }
        val stationIdentifiers = routeBlocks.flatMap { geometry ->
            geometry.quadrantCenters.indices.map { index ->
                geometry.block.code to (index + 1)
            }
        }
        val manualStandplaatsenForRoute = userSelectedStandplaatsen
        val routePoints = listOf(GeoPoint(home.latitude, home.longitude)) +
            routeBlocks.flatMap { geometry ->
                geometry.quadrantCenters.mapIndexed { index, center ->
                    manualStandplaatsenForRoute[geometry.block.code to (index + 1)]
                        ?.let { GeoPoint(it.latitude, it.longitude) }
                        ?: center
                }
            }
        binding.recalculateRoute.isEnabled = false
        isCalculatingRoute = true
        binding.saveRoutePng.isEnabled = false
        currentRoute = null
        binding.assignedRouteMap.overlays.removeAll {
            it is RouteLineOverlay || it is RoadStandplaatsOverlay
        }
        binding.startNavigation.isEnabled = false
        binding.assignedRouteMap.invalidate()
        binding.routeStatus.text = getString(R.string.route_calculating_status_format, routeMode.label)
        routeProgress?.dismiss()
        routeProgress = ProgressDialogHelper.show(this, getString(R.string.route_calculating_progress))
        lifecycleScope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    val route = OsrmRouteService().calculate(routePoints, routeMode)
                    check(route.snappedLocations.size == stationIdentifiers.size) {
                        "De routeplanner heeft niet voor elke standplaats een locatie teruggegeven."
                    }
                    val effectiveLocations = route.snappedLocations.mapIndexed { index, roadPoint ->
                        val key = stationIdentifiers[index]
                        manualStandplaatsenForRoute[key]?.let {
                            GeoPoint(it.latitude, it.longitude)
                        } ?: roadPoint
                    }
                    val effectiveRoute = route.copy(snappedLocations = effectiveLocations)
                    val standplaatsen = effectiveLocations.mapIndexed { index, point ->
                        val (blockCode, quadrant) = stationIdentifiers[index]
                        AssignedStandplaats(
                            blockCode = blockCode,
                            quadrant = quadrant,
                            latitude = point.latitude,
                            longitude = point.longitude,
                            source = if (manualStandplaatsenForRoute.containsKey(
                                    blockCode to quadrant
                                )
                            ) {
                                "USER_SELECTED"
                            } else {
                                "ROUTE"
                            },
                            updatedAtMillis = manualStandplaatsenForRoute[
                                blockCode to quadrant
                            ]?.updatedAtMillis ?: System.currentTimeMillis()
                        )
                    }
                    val saveError = try {
                        UserProfileStore.saveAssignedStandplaatsen(
                            applicationContext,
                            standplaatsen
                        )
                        null
                    } catch (error: Exception) {
                        error
                    }
                    RouteCalculationOutcome(effectiveRoute, saveError)
                }
                if (routeMode != selectedRouteMode) return@launch
                if (isFinishing || isDestroyed) return@launch
                val navigationPlan = createNavigationRoutePlan(outcome.route)
                if (navigationPlan != null) {
                    try {
                        withContext(Dispatchers.IO) {
                            UserProfileStore.saveNavigationRoutePlan(
                                applicationContext,
                                navigationPlan
                            )
                        }
                    } catch (error: Exception) {
                        android.util.Log.e(
                            "AssignedRouteActivity",
                            "Navigatieplan na routeberekening opslaan mislukt",
                            error
                        )
                        Toast.makeText(
                            this@AssignedRouteActivity,
                            getString(R.string.route_nav_prepare_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                displayRoute(outcome.route)
                ProjectDataJsonStore.syncAsync(applicationContext)
                outcome.standplaatsSaveError?.let { error ->
                    android.util.Log.e(
                        "AssignedRouteActivity",
                        "Standplaatsen opslaan voor de overzichtskaart mislukt",
                        error
                    )
                    Toast.makeText(
                        this@AssignedRouteActivity,
                        error.message
                            ?: getString(R.string.route_standplaats_save_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (error: Exception) {
                android.util.Log.e(
                    "AssignedRouteActivity",
                    "Beste ${routeMode.label.lowercase(Locale.getDefault())}route berekenen mislukt",
                    error
                )
                if (!isFinishing && !isDestroyed) {
                    binding.routeStatus.text =
                        error.message ?: getString(R.string.route_calc_failed)
                    Toast.makeText(
                        this@AssignedRouteActivity,
                        binding.routeStatus.text,
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                routeProgress?.dismiss()
                routeProgress = null
                isCalculatingRoute = false
                if (!isFinishing && !isDestroyed) {
                    if (routeMode != selectedRouteMode) {
                        calculateRoute()
                    } else {
                        binding.recalculateRoute.isEnabled = selectedBlockCodes.isNotEmpty()
                    }
                }
            }
        }
    }

    private fun displayRoute(route: CalculatedRoute) {
        val map = binding.assignedRouteMap
        currentRoute = route
        map.overlays.removeAll {
            it is RouteLineOverlay || it is RoadStandplaatsOverlay
        }
        map.overlays.add(RouteLineOverlay(map, route.points, Color.WHITE, 9f))
        map.overlays.add(
            RouteLineOverlay(
                map,
                route.points,
                ContextCompat.getColor(this, R.color.vt5_glass_cyan_bright),
                5f,
                drawDirectionArrows = true
            )
        )
        map.overlays.removeAll { it is HomeLocationOverlay }
        homeLocation?.let {
            map.overlays.add(HomeLocationOverlay(GeoPoint(it.latitude, it.longitude)))
        }
        map.overlays.add(RoadStandplaatsOverlay(route.snappedLocations))
        binding.routeStatus.text = getString(
            R.string.route_summary_format,
            route.mode.label,
            selectedBlockCodes.size,
            route.snappedLocations.size,
            route.distanceMeters / 1000.0,
            formatEstimatedRoundDuration(route)
        )
        binding.saveRoutePng.isEnabled = true
        binding.startNavigation.isEnabled = route.orderedStandplaatsIndexes.isNotEmpty()
        map.invalidate()
        val selectedQuadrantCorners = blockGeometry
            .filter { it.block.code in selectedBlockCodes }
            .flatMap { it.quadrantCorners.flatten() }
        val boundsPoints = route.points + route.snappedLocations +
            selectedQuadrantCorners +
            listOfNotNull(homeLocation?.let { GeoPoint(it.latitude, it.longitude) })
        val bounds = BoundingBox(
            boundsPoints.maxOf { it.latitude },
            boundsPoints.maxOf { it.longitude },
            boundsPoints.minOf { it.latitude },
            boundsPoints.minOf { it.longitude }
        )
        map.post {
            if (!isFinishing && !isDestroyed) {
                map.zoomToBoundingBox(bounds, true, (36 * resources.displayMetrics.density).toInt())
            }
        }
    }

    private fun formatEstimatedRoundDuration(route: CalculatedRoute): String {
        val travelMinutes = ceil(
            route.distanceMeters / 1000.0 / route.mode.averageSpeedKmh * 60.0
        ).toLong()
        val protocolSeconds = route.snappedLocations.size.toLong() *
            ProtocolFragment.ESTIMATED_STATION_DURATION_SECONDS
        val protocolMinutes = (protocolSeconds + 59L) / 60L
        val totalMinutes = travelMinutes + protocolMinutes
        return getString(
            R.string.route_duration_format,
            totalMinutes / 60L,
            totalMinutes % 60L
        )
    }

    private fun launchNavigation() {
        val route = currentRoute ?: return
        val routePlan = createNavigationRoutePlan(route)
        if (routePlan == null) {
            Toast.makeText(this, getString(R.string.route_invalid_order), Toast.LENGTH_LONG).show()
            return
        }
        val targets = routePlan.targets
        val labels = targets.map { it.label }
        binding.startNavigation.isEnabled = false
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    UserProfileStore.saveNavigationRoutePlan(applicationContext, routePlan)
                }
                startActivity(
                    Intent(this@AssignedRouteActivity, NavigationActivity::class.java)
                        .putExtra(NavigationActivity.EXTRA_MODE, routePlan.mode)
                        .putExtra(
                            NavigationActivity.EXTRA_TARGET_LATITUDES,
                            targets.map { it.latitude }.toDoubleArray()
                        )
                        .putExtra(
                            NavigationActivity.EXTRA_TARGET_LONGITUDES,
                            targets.map { it.longitude }.toDoubleArray()
                        )
                        .putStringArrayListExtra(
                            NavigationActivity.EXTRA_TARGET_LABELS,
                            ArrayList(labels)
                        )
                )
            } catch (error: Exception) {
                android.util.Log.e("AssignedRouteActivity", "Navigatieplan opslaan mislukt", error)
                Toast.makeText(
                    this@AssignedRouteActivity,
                    error.message ?: getString(R.string.route_nav_start_failed),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                binding.startNavigation.isEnabled = true
            }
        }
    }

    private fun createNavigationRoutePlan(route: CalculatedRoute): NavigationRoutePlan? {
        val stationIdentifiers = blockGeometry
            .filter { it.block.code in selectedBlockCodes }
            .flatMap { geometry ->
                geometry.quadrantCenters.indices.map { index ->
                    geometry.block.code to (index + 1)
                }
            }
        if (route.orderedStandplaatsIndexes.isEmpty() ||
            route.orderedStandplaatsIndexes.any { it !in 1..route.snappedLocations.size } ||
            stationIdentifiers.size != route.snappedLocations.size
        ) {
            return null
        }

        val stationTargets = route.orderedStandplaatsIndexes.map { inputIndex ->
            route.snappedLocations[inputIndex - 1]
        }
        val stationLabels = route.orderedStandplaatsIndexes.map { inputIndex ->
            val (blockCode, quadrant) = stationIdentifiers[inputIndex - 1]
            getString(R.string.route_station_label_format, blockCode, quadrant)
        }
        val targets = stationTargets + listOfNotNull(
            homeLocation?.let { GeoPoint(it.latitude, it.longitude) }
        )
        val homeLabel = getString(R.string.home_label)
        val labels = stationLabels + if (homeLocation != null) listOf(homeLabel) else emptyList()
        if (targets.size < 2 || targets.size != labels.size) {
            return null
        }
        val navigationTargets = targets.indices.map { index ->
            NavigationRouteTarget(
                latitude = targets[index].latitude,
                longitude = targets[index].longitude,
                label = labels[index],
                isHome = labels[index] == homeLabel
            )
        }
        return NavigationRoutePlan(
            mode = route.mode.name,
            targets = navigationTargets,
            nextTargetIndex = 0,
            canResume = true
        )
    }

    private fun launchPngExport() {
        val map = binding.assignedRouteMap
        if (currentRoute == null || map.width <= 0 || map.height <= 0) {
            Toast.makeText(this, getString(R.string.route_calc_first), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            pendingExport = renderHighResolutionMap(map)
            val timestamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
            savePngLauncher.launch("${currentRoute!!.mode.fileNamePrefix}-$timestamp.png")
        } catch (error: OutOfMemoryError) {
            android.util.Log.e("AssignedRouteActivity", "PNG-kaart exporteren mislukt", error)
            Toast.makeText(
                this,
                getString(R.string.route_png_too_large),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun renderHighResolutionMap(map: MapView): Bitmap {
        val pixelLimit = 12_000_000.0
        val sourcePixels = map.width.toDouble() * map.height
        val scale = minOf(3.0, sqrt(pixelLimit / sourcePixels)).coerceAtLeast(1.0)
        val width = (map.width * scale).toInt()
        val height = (map.height * scale).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale.toFloat(), scale.toFloat())
        map.draw(canvas)

        val density = resources.displayMetrics.density
        val captionHeight = 24f * density
        val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 8, 14, 20)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, map.height - captionHeight, map.width.toFloat(), map.height.toFloat(), backgroundPaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 12f * density
        }
        val distanceKm = currentRoute!!.distanceMeters / 1000.0
        val caption = getString(R.string.route_png_caption_format, distanceKm)
        canvas.drawText(
            caption,
            10f * density,
            map.height - 8f * density,
            textPaint
        )
        return bitmap
    }

    private fun savePendingPng(uri: Uri?) {
        val bitmap = pendingExport ?: return
        if (uri == null) {
            bitmap.recycle()
            pendingExport = null
            return
        }
        val progress = ProgressDialogHelper.show(this, getString(R.string.route_png_saving_progress))
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = contentResolver.openOutputStream(uri)
                        ?: throw IOException("Het PNG-bestand kon niet worden geopend.")
                    output.use {
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                            throw IOException("De kaart kon niet als PNG worden gecodeerd.")
                        }
                    }
                }
                Toast.makeText(this@AssignedRouteActivity, getString(R.string.route_png_saved), Toast.LENGTH_LONG).show()
            } catch (error: Exception) {
                android.util.Log.e("AssignedRouteActivity", "PNG-kaart opslaan mislukt", error)
                Toast.makeText(
                    this@AssignedRouteActivity,
                    error.message ?: getString(R.string.route_png_save_failed),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                progress.dismiss()
                bitmap.recycle()
                pendingExport = null
            }
        }
    }

    override fun onResume() {
        super.onResume()
        binding.assignedRouteMap.onResume()
    }

    override fun onPause() {
        binding.assignedRouteMap.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        routeProgress?.dismiss()
        pendingExport?.recycle()
        pendingExport = null
        super.onDestroy()
    }

    private inner class QuadrantCentersOverlay(
        private var centers: List<GeoPoint>
    ) : Overlay() {
        private val pixel = Point()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 120, 210)
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * resources.displayMetrics.density
        }

        fun setCenters(newCenters: List<GeoPoint>) {
            centers = newCenters
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val radius = 4f * resources.displayMetrics.density
            centers.forEach { center ->
                mapView.projection.toPixels(center, pixel)
                canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, fillPaint)
                canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, strokePaint)
            }
        }
    }

    private inner class HomeLocationOverlay(
        private val location: GeoPoint
    ) : Overlay() {
        private val pixel = Point()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(this@AssignedRouteActivity, R.color.vt5_orange)
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13f * resources.displayMetrics.density
            isFakeBoldText = true
            setShadowLayer(3f, 1f, 1f, Color.BLACK)
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            mapView.projection.toPixels(location, pixel)
            val density = resources.displayMetrics.density
            val radius = 7f * density
            strokePaint.strokeWidth = 2f * density
            canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, fillPaint)
            canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, strokePaint)
            canvas.drawText("Thuis", pixel.x + 10f * density, pixel.y - 8f * density, labelPaint)
        }
    }

    private inner class RoadStandplaatsOverlay(
        private val locations: List<GeoPoint>
    ) : Overlay() {
        private val pixel = Point()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val density = resources.displayMetrics.density
            val radius = 7f * density
            strokePaint.strokeWidth = 2f * density
            locations.forEach { location ->
                mapView.projection.toPixels(location, pixel)
                canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, fillPaint)
                canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, strokePaint)
            }
        }
    }

    private inner class RouteLineOverlay(
        mapView: MapView,
        private val routePoints: List<GeoPoint>,
        color: Int,
        widthDp: Float,
        private val drawDirectionArrows: Boolean = false
    ) : Polyline(mapView) {
        private val arrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val arrowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.rgb(0, 60, 90)
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        private val arrowPath = Path()

        init {
            setPoints(routePoints)
            outlinePaint.color = color
            outlinePaint.strokeWidth = widthDp * resources.displayMetrics.density
            outlinePaint.strokeCap = Paint.Cap.ROUND
            outlinePaint.strokeJoin = Paint.Join.ROUND
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            super.draw(canvas, mapView, shadow)
            if (shadow || !isEnabled || !drawDirectionArrows || routePoints.size < 2) return

            val density = resources.displayMetrics.density
            val spacing = 110f * density
            val arrowLength = 14f * density
            val arrowHalfWidth = 6f * density
            arrowOutlinePaint.strokeWidth = 1.5f * density
            val startPixel = Point()
            val endPixel = Point()
            var distanceToNextArrow = spacing

            for (index in 0 until routePoints.lastIndex) {
                mapView.projection.toPixels(routePoints[index], startPixel)
                mapView.projection.toPixels(routePoints[index + 1], endPixel)
                val startX = startPixel.x.toFloat()
                val startY = startPixel.y.toFloat()
                val deltaX = endPixel.x - startPixel.x.toFloat()
                val deltaY = endPixel.y - startPixel.y.toFloat()
                val segmentLength = kotlin.math.hypot(deltaX, deltaY)
                if (segmentLength <= 0f) continue

                val directionX = deltaX / segmentLength
                val directionY = deltaY / segmentLength
                var distanceOnSegment = 0f
                while (distanceOnSegment + distanceToNextArrow <= segmentLength) {
                    distanceOnSegment += distanceToNextArrow
                    drawDirectionArrow(
                        canvas,
                        startX + directionX * distanceOnSegment,
                        startY + directionY * distanceOnSegment,
                        directionX,
                        directionY,
                        arrowLength,
                        arrowHalfWidth
                    )
                    distanceToNextArrow = spacing
                }
                distanceToNextArrow -= segmentLength - distanceOnSegment
            }
        }

        private fun drawDirectionArrow(
            canvas: Canvas,
            centerX: Float,
            centerY: Float,
            directionX: Float,
            directionY: Float,
            arrowLength: Float,
            arrowHalfWidth: Float
        ) {
            val tipX = centerX + directionX * arrowLength / 2f
            val tipY = centerY + directionY * arrowLength / 2f
            val baseX = centerX - directionX * arrowLength / 2f
            val baseY = centerY - directionY * arrowLength / 2f
            val perpendicularX = -directionY
            val perpendicularY = directionX

            arrowPath.rewind()
            arrowPath.moveTo(tipX, tipY)
            arrowPath.lineTo(
                baseX + perpendicularX * arrowHalfWidth,
                baseY + perpendicularY * arrowHalfWidth
            )
            arrowPath.lineTo(
                baseX - perpendicularX * arrowHalfWidth,
                baseY - perpendicularY * arrowHalfWidth
            )
            arrowPath.close()
            canvas.drawPath(arrowPath, arrowFillPaint)
            canvas.drawPath(arrowPath, arrowOutlinePaint)
        }
    }
}
