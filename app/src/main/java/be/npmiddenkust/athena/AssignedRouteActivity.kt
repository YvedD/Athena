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
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.databinding.ActivityAssignedRouteBinding
import com.google.android.material.chip.Chip
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
        private const val QUADRANTS_PER_UTM_BLOCK = 4
    }

    private data class InMemoryNavigationTarget(
        val latitude: Double,
        val longitude: Double,
        val label: String
    )

    private data class InMemoryNavigationPlan(
        val mode: String,
        val targets: List<InMemoryNavigationTarget>
    )

    private data class LoadedRouteData(
        val home: HomeLocation,
        val blocks: List<AssignedBlockGeometry>,
        val selectedCodes: Set<String>
    )

    private lateinit var binding: ActivityAssignedRouteBinding
    private var blockGeometry: List<AssignedBlockGeometry> = emptyList()
    private var homeLocation: HomeLocation? = null
    private var currentRoute: CalculatedRoute? = null
    private var selectedRouteMode = RouteMode.BICYCLE
    private val selectedBlockCodes = linkedSetOf<String>()
    private val blockPolygons = mutableMapOf<String, Polygon>()
    private val quadrantPolygons = mutableMapOf<String, MutableList<Polygon>>()
    private var isCalculatingRoute = false
    private var routeProgress: AlertDialog? = null
    private var tileDownloadJob: Job? = null
    private var tileDownloadDialog: AlertDialog? = null
    private var pendingExport: Bitmap? = null
    private var mapThemeMode: NightVisionHelper.MapThemeMode = NightVisionHelper.MapThemeMode.DAY

    private val savePngLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
            savePendingPng(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appContext = applicationContext
        OfflineMapCacheManager.applyConfigurationDefaults(appContext)
        lifecycleScope.launch(Dispatchers.IO) {
            OfflineMapCacheManager.configure(appContext)
        }
        binding = ActivityAssignedRouteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        mapThemeMode = NightVisionHelper.resolveActiveMode(this)
        binding.assignedRouteMap.apply {
            setMultiTouchControls(true)
            controller.setZoom(10.0)
            controller.setCenter(GeoPoint(51.238, 2.976))
        }
        NightVisionHelper.applyToMapView(binding.assignedRouteMap, mapThemeMode)
        binding.routeBack.setOnClickListener { finish() }
        binding.recalculateRoute.setOnClickListener { calculateRoute() }
        binding.saveRoutePng.setOnClickListener { launchPngExport() }
        binding.startNavigation.setOnClickListener { launchNavigation() }
        binding.btnCacheOfflineMap.setOnClickListener { startOfflineMapDownload() }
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
                if (currentRoute != null && hasValidSelection() && !isCalculatingRoute) {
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
                    require(
                        blocks.isNotEmpty() &&
                            blocks.all { it.quadrantCenters.size == QUADRANTS_PER_UTM_BLOCK }
                    ) {
                        getString(R.string.route_select_utm_settings)
                    }
                    val selectedCodes = blocks.map { it.block.code }.toSet()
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
                        selectedCodes = selectedCodes
                    )
                }
                if (isFinishing || isDestroyed) return@launch
                homeLocation = routeData.home
                blockGeometry = routeData.blocks
                selectedBlockCodes.clear()
                selectedBlockCodes.addAll(routeData.selectedCodes)
                renderBlockSelection()
                drawAssignedBlocks()
                val validSelection = hasValidSelection()
                binding.routeStatus.setText(
                    if (validSelection) {
                        R.string.route_select_blocks_instruction
                    } else {
                        R.string.route_select_min_one
                    }
                )
                binding.recalculateRoute.isEnabled = validSelection
                binding.saveRoutePng.isEnabled = false
                binding.startNavigation.isEnabled = false
                binding.btnCacheOfflineMap.isEnabled =
                    validSelection && tileDownloadJob?.isActive != true
                progress.dismiss()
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
                points = geometry.corners.toGeoPoints()
                outlinePaint.strokeWidth = 2f * resources.displayMetrics.density
                title = getString(R.string.route_polygon_title_format, geometry.block.displayCode)
            }
            blockPolygons[geometry.block.code] = polygon
            map.overlays.add(polygon)
            val quadrantShapes = geometry.quadrantCorners.mapIndexed { index, corners ->
                Polygon(map).apply {
                    points = corners.toGeoPoints()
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

        val boundsPoints = blockGeometry.flatMap { it.corners.toGeoPoints() } +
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
            .flatMap { it.quadrantCenters.toGeoPoints() }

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

    private fun selectedBlocks(): List<AssignedBlockGeometry> =
        blockGeometry.filter { it.block.code in selectedBlockCodes }

    private fun selectedQuadrantCount(blocks: List<AssignedBlockGeometry> = selectedBlocks()): Int =
        blocks.sumOf { it.quadrantCenters.size }

    private fun hasValidSelection(blocks: List<AssignedBlockGeometry> = selectedBlocks()): Boolean =
        blocks.isNotEmpty() &&
            blocks.all { it.quadrantCenters.size == QUADRANTS_PER_UTM_BLOCK } &&
            selectedQuadrantCount(blocks) >= QUADRANTS_PER_UTM_BLOCK

    private fun updateSelectionCount() {
        val blocks = selectedBlocks()
        binding.routeSelectionCount.text = getString(
            R.string.route_selection_count_format,
            blocks.size,
            blockGeometry.size,
            selectedQuadrantCount(blocks)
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
        val validSelection = hasValidSelection()
        binding.routeStatus.setText(
            if (!validSelection) {
                R.string.route_select_min_one
            } else {
                R.string.route_selection_updated
            }
        )
        binding.recalculateRoute.isEnabled = validSelection && !isCalculatingRoute
        binding.btnCacheOfflineMap.isEnabled =
            validSelection && tileDownloadJob?.isActive != true
        updateSelectionCount()
    }

    private fun calculateRoute() {
        if (blockGeometry.isEmpty()) return
        val routeBlocks = selectedBlocks()
        if (!hasValidSelection(routeBlocks)) {
            binding.routeStatus.setText(R.string.route_select_min_one)
            binding.recalculateRoute.isEnabled = false
            binding.startNavigation.isEnabled = false
            return
        }
        val home = homeLocation
        if (home == null) {
            binding.routeStatus.setText(R.string.route_need_home_settings)
            return
        }
        val routeMode = selectedRouteMode
        val expectedStationCount = selectedQuadrantCount(routeBlocks)
        val routePoints = listOf(GeoCoordinate(home.latitude, home.longitude)) +
            routeBlocks.flatMap(AssignedBlockGeometry::quadrantCenters)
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
                val route = withContext(Dispatchers.IO) {
                    val calculated = OsrmRouteService().calculate(routePoints, routeMode)
                    check(calculated.snappedLocations.size == expectedStationCount) {
                        "De routeplanner heeft niet voor elke standplaats een locatie teruggegeven."
                    }
                    OfflineMapCacheManager.saveCachedRoutePolyline(
                        applicationContext,
                        calculated.points.toGeoPoints(),
                        calculated.mode
                    )
                    calculated
                }
                if (routeMode != selectedRouteMode) return@launch
                if (isFinishing || isDestroyed) return@launch
                displayRoute(route)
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
                    if (routeMode != selectedRouteMode && hasValidSelection()) {
                        calculateRoute()
                    } else {
                        binding.recalculateRoute.isEnabled = hasValidSelection()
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
        val routeGeoPoints = route.points.toGeoPoints()
        val snappedGeoPoints = route.snappedLocations.toGeoPoints()
        map.overlays.add(RouteLineOverlay(map, routeGeoPoints, Color.WHITE, 9f))
        map.overlays.add(
            RouteLineOverlay(
                map,
                routeGeoPoints,
                ContextCompat.getColor(this, R.color.vt5_glass_cyan_bright),
                5f,
                drawDirectionArrows = true
            )
        )
        map.overlays.removeAll { it is HomeLocationOverlay }
        homeLocation?.let {
            map.overlays.add(HomeLocationOverlay(GeoPoint(it.latitude, it.longitude)))
        }
        map.overlays.add(RoadStandplaatsOverlay(snappedGeoPoints))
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
            .flatMap { it.quadrantCorners.flatten().toGeoPoints() }
        val boundsPoints = routeGeoPoints + snappedGeoPoints +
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
            ProtocolSessionController.ESTIMATED_STATION_DURATION_SECONDS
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
        val routePlan = createInMemoryNavigationPlan(route)
        if (routePlan == null) {
            Toast.makeText(this, getString(R.string.route_invalid_order), Toast.LENGTH_LONG).show()
            return
        }
        val targets = routePlan.targets
        val labels = targets.map { it.label }
        startActivity(
            Intent(this, NavigationActivity::class.java)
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
    }

    private fun createInMemoryNavigationPlan(route: CalculatedRoute): InMemoryNavigationPlan? {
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
            homeLocation?.let { GeoCoordinate(it.latitude, it.longitude) }
        )
        val homeLabel = getString(R.string.home_label)
        val labels = stationLabels + if (homeLocation != null) listOf(homeLabel) else emptyList()
        if (targets.size < 2 || targets.size != labels.size) {
            return null
        }
        val navigationTargets = targets.indices.map { index ->
            InMemoryNavigationTarget(
                latitude = targets[index].latitude,
                longitude = targets[index].longitude,
                label = labels[index]
            )
        }
        return InMemoryNavigationPlan(
            mode = route.mode.name,
            targets = navigationTargets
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
        val pixelLimit = 6_000_000.0
        val sourcePixels = map.width.toDouble() * map.height
        val scale = minOf(2.0, sqrt(pixelLimit / sourcePixels)).coerceAtLeast(1.0)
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

    private fun startOfflineMapDownload() {
        if (tileDownloadJob?.isActive == true) return
        val selectedBlocks = blockGeometry.filter { it.block.code in selectedBlockCodes }
        if (selectedBlocks.isEmpty()) {
            Toast.makeText(
                this,
                getString(R.string.route_cache_select_blocks_first),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val density = resources.displayMetrics.density
        val padding = (20 * density).toInt()
        val statusView = TextView(this).apply {
            text = getString(R.string.route_cache_preparing)
            setTextColor(ContextCompat.getColor(this@AssignedRouteActivity, R.color.vt5_glass_title_text))
            textSize = 15f
        }
        val progressBar = LinearProgressIndicator(this).apply {
            isIndeterminate = true
            setIndicatorColor(
                ContextCompat.getColor(this@AssignedRouteActivity, R.color.vt5_glass_cyan_bright)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (14 * density).toInt()
            }
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            addView(statusView)
            addView(progressBar)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.route_cache_dialog_title)
            .setView(container)
            .setCancelable(false)
            .setNegativeButton(R.string.action_cancel) { _, _ ->
                tileDownloadJob?.cancel()
            }
            .create()
        tileDownloadDialog?.dismiss()
        tileDownloadDialog = dialog
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_vt5_glass_dialog)

        binding.btnCacheOfflineMap.isEnabled = false
        tileDownloadJob = lifecycleScope.launch {
            try {
                val result = OfflineMapCacheManager.downloadTilesForBlocks(
                    context = applicationContext,
                    mapView = binding.assignedRouteMap,
                    blocks = selectedBlocks,
                    zoomMin = 13,
                    zoomMax = 16
                ) { completed, total ->
                    if (!isFinishing && !isDestroyed) {
                        if (total > 0) {
                            progressBar.isIndeterminate = false
                            progressBar.max = total
                            progressBar.progress = completed.coerceIn(0, total)
                            statusView.text = getString(
                                R.string.route_cache_progress_format,
                                completed,
                                total
                            )
                        }
                    }
                }
                if (!isFinishing && !isDestroyed) {
                    val message = if (result.failedTiles > 0) {
                        getString(
                            R.string.route_cache_completed_partial_format,
                            result.downloadedTiles,
                            result.alreadyCachedTiles,
                            result.failedTiles
                        )
                    } else {
                        getString(
                            R.string.route_cache_completed_format,
                            result.downloadedTiles,
                            result.alreadyCachedTiles
                        )
                    }
                    Toast.makeText(this@AssignedRouteActivity, message, Toast.LENGTH_LONG).show()
                }
            } catch (_: CancellationException) {
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AssignedRouteActivity,
                        getString(R.string.route_cache_cancelled),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (error: Exception) {
                android.util.Log.e("AssignedRouteActivity", "Offline kaart opslaan mislukt", error)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AssignedRouteActivity,
                        error.message ?: getString(R.string.route_cache_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                if (tileDownloadDialog === dialog) {
                    dialog.dismiss()
                    tileDownloadDialog = null
                }
                tileDownloadJob = null
                if (!isFinishing && !isDestroyed) {
                    binding.btnCacheOfflineMap.isEnabled = selectedBlockCodes.isNotEmpty()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        mapThemeMode = NightVisionHelper.resolveActiveMode(this)
        NightVisionHelper.applyToMapView(binding.assignedRouteMap, mapThemeMode)
        NightVisionHelper.applyWindowNightDimming(
            window,
            mapThemeMode == NightVisionHelper.MapThemeMode.RED_LIGHT
        )
        binding.assignedRouteMap.onResume()
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        binding.assignedRouteMap.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        tileDownloadJob?.cancel()
        tileDownloadDialog?.dismiss()
        tileDownloadDialog = null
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
