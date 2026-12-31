package be.npmiddenkust.athena

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.feature.navigation.AssignedRouteEvent
import be.npmiddenkust.athena.feature.navigation.AssignedRouteScreen
import be.npmiddenkust.athena.feature.navigation.AssignedRouteViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AssignedRouteActivity : AppCompatActivity() {

    private var tileDownloadJob: Job? = null
    private var pendingExport: Bitmap? = null

    private val viewModel: AssignedRouteViewModel by viewModels {
        val initialMode = resolveComposeNightMode()
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appContext = applicationContext
                return AssignedRouteViewModel(
                    userProfileRepository = UserProfileStore.repository(appContext),
                    surveyDao = SurveyDatabaseProvider.database(appContext).surveyDao(),
                    initialNightVisionMode = initialMode,
                    onPersistCachedRoute = { points, mode ->
                        OfflineMapCacheManager.saveCachedRoutePolyline(
                            context = appContext,
                            points = points,
                            mode = mode,
                        )
                    },
                ) as T
            }
        }
    }

    private val savePngLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
            savePendingPng(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        OfflineMapCacheManager.applyConfigurationDefaults(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) { OfflineMapCacheManager.configure(applicationContext) }

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.nightVisionMode) {
                NightVisionHelper.applyWindowNightDimming(
                    window = window,
                    redLightEnabled = uiState.nightVisionMode == NightVisionMode.RED_LIGHT,
                    includeRedScrim = false,
                )
            }
            LaunchedEffect(Unit) {
                viewModel.events.collect(::handleEvent)
            }
            AthenaGlassTheme(nightVisionMode = uiState.nightVisionMode) {
                AssignedRouteScreen(
                    uiState = uiState,
                    onBackClick = viewModel::onBackClick,
                    onSelectRouteMode = viewModel::onSelectRouteMode,
                    onSelectRoundTrip = viewModel::onSelectRoundTrip,
                    onToggleBlockSelection = viewModel::onToggleBlockSelection,
                    onCalculateRouteClick = viewModel::onCalculateRouteClick,
                    onSavePngClick = viewModel::onSavePngClick,
                    onStartNavigationClick = viewModel::onStartNavigationClick,
                    onCacheOfflineMapClick = viewModel::onCacheOfflineMapClick,
                    onCancelOfflineDownloadClick = viewModel::onCancelOfflineDownloadClick,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val mode = resolveComposeNightMode()
        viewModel.syncNightVisionMode(mode)
        NightVisionHelper.applyWindowNightDimming(
            window = window,
            redLightEnabled = mode == NightVisionMode.RED_LIGHT,
            includeRedScrim = false,
        )
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onPause()
    }

    override fun onDestroy() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        tileDownloadJob?.cancel()
        pendingExport?.recycle()
        pendingExport = null
        super.onDestroy()
    }

    private fun handleEvent(event: AssignedRouteEvent) {
        when (event) {
            AssignedRouteEvent.NavigateBack -> finish()
            is AssignedRouteEvent.LaunchNavigation -> startActivity(
                Intent(this, NavigationActivity::class.java)
                    .putExtra(NavigationActivity.EXTRA_MODE, event.modeName)
                    .putExtra(NavigationActivity.EXTRA_TARGET_LATITUDES, event.targets.map { it.latitude }.toDoubleArray())
                    .putExtra(NavigationActivity.EXTRA_TARGET_LONGITUDES, event.targets.map { it.longitude }.toDoubleArray())
                    .putStringArrayListExtra(NavigationActivity.EXTRA_TARGET_LABELS, ArrayList(event.targets.map { it.label })),
            )
            is AssignedRouteEvent.RequestPngExport -> launchPngExport(event.fileNamePrefix, event.distanceKm)
            is AssignedRouteEvent.RequestOfflineTileDownload -> startOfflineDownload(event.selectedBlocks.mapTo(linkedSetOf()) { it.block.code })
            AssignedRouteEvent.CancelOfflineTileDownload -> tileDownloadJob?.cancel()
            is AssignedRouteEvent.ShowMessage ->
                Toast.makeText(this, event.message, if (event.isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchPngExport(fileNamePrefix: String, distanceKm: Double) {
        lifecycleScope.launch {
            try {
                val caption = getString(R.string.route_png_caption_format, distanceKm)
                val bitmap = RouteMapPngExporter.captureHighResolutionMap(window, caption)
                if (bitmap == null) {
                    Toast.makeText(
                        this@AssignedRouteActivity,
                        getString(R.string.route_calc_first),
                        Toast.LENGTH_SHORT,
                    ).show()
                    return@launch
                }
                pendingExport?.recycle()
                pendingExport = bitmap
                val timestamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                savePngLauncher.launch("$fileNamePrefix-$timestamp.png")
            } catch (error: OutOfMemoryError) {
                Log.e("AssignedRouteActivity", "PNG-kaart exporteren mislukt", error)
                Toast.makeText(
                    this@AssignedRouteActivity,
                    getString(R.string.route_png_too_large),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun savePendingPng(uri: Uri?) {
        val bitmap = pendingExport ?: return
        if (uri == null) {
            bitmap.recycle()
            pendingExport = null
            return
        }
        viewModel.setExternalProgress(getString(R.string.route_png_saving_progress))
        lifecycleScope.launch {
            try {
                RouteMapPngExporter.writeBitmapToUri(this@AssignedRouteActivity, uri, bitmap)
                Toast.makeText(this@AssignedRouteActivity, getString(R.string.route_png_saved), Toast.LENGTH_LONG).show()
            } catch (error: Exception) {
                Log.e("AssignedRouteActivity", "PNG-kaart opslaan mislukt", error)
                Toast.makeText(this@AssignedRouteActivity, error.message ?: getString(R.string.route_png_save_failed), Toast.LENGTH_LONG).show()
            } finally {
                viewModel.setExternalProgress(null)
                bitmap.recycle()
                pendingExport = null
            }
        }
    }

    private fun startOfflineDownload(blockCodes: Set<String>) {
        if (tileDownloadJob?.isActive == true) return
        viewModel.updateOfflineDownloadProgress(isDownloading = true, completed = 0, total = 0)
        tileDownloadJob = lifecycleScope.launch {
            try {
                val result = OfflineMapCacheManager.downloadTilesForBlockCodes(
                    context = applicationContext,
                    blockCodes = blockCodes,
                ) { done, total ->
                    viewModel.updateOfflineDownloadProgress(isDownloading = true, completed = done, total = total)
                }
                val msg = if (result.failedTiles > 0) {
                    getString(R.string.route_cache_completed_partial_format, result.downloadedTiles, result.alreadyCachedTiles, result.failedTiles)
                } else {
                    getString(R.string.route_cache_completed_format, result.downloadedTiles, result.alreadyCachedTiles)
                }
                Toast.makeText(this@AssignedRouteActivity, msg, Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                Toast.makeText(this@AssignedRouteActivity, getString(R.string.route_cache_cancelled), Toast.LENGTH_SHORT).show()
                throw e
            } catch (error: Exception) {
                Log.e("AssignedRouteActivity", "Offline kaart opslaan mislukt", error)
                Toast.makeText(this@AssignedRouteActivity, error.message ?: getString(R.string.route_cache_failed), Toast.LENGTH_LONG).show()
            } finally {
                tileDownloadJob = null
                viewModel.updateOfflineDownloadProgress(isDownloading = false)
            }
        }
    }

    private fun resolveComposeNightMode(): NightVisionMode =
        when (NightVisionHelper.resolveActiveMode(this)) {
            NightVisionHelper.MapThemeMode.DAY -> NightVisionMode.DAY
            NightVisionHelper.MapThemeMode.DARK -> NightVisionMode.DARK
            NightVisionHelper.MapThemeMode.RED_LIGHT -> NightVisionMode.RED_LIGHT
        }
}
