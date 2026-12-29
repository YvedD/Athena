package be.npmiddenkust.athena

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.core.content.ContextCompat
import be.npmiddenkust.athena.data.AthenaPreferencesProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

object NightVisionHelper {

    enum class MapThemeMode {
        DAY,
        DARK,
        RED_LIGHT
    }

    private const val RED_LIGHT_SCREEN_BRIGHTNESS = 0.12f
    private const val RED_SCRIM_TAG = "athena_night_vision_red_scrim"

    // Referentiecoördinaten België / Middenkust (~51.23°N, 2.98°E) voor schemeringsschatting
    private const val BELGIUM_LATITUDE_DEG = 51.23
    private const val BELGIUM_LONGITUDE_DEG = 2.98
    private const val EVENING_FALLBACK_START_HOUR = 17
    private const val MORNING_FALLBACK_END_HOUR = 7

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var hasManualSelectionInSession: Boolean = false

    @Volatile
    private var cachedSavedMode: MapThemeMode? = null

    @Volatile
    private var cachedLastNonRedMode: MapThemeMode? = null

    @Volatile
    private var cacheLoaded: Boolean = false

    private fun preferencesRepository(context: Context): NightVisionPreferencesRepository =
        NightVisionPreferencesRepository(
            AthenaPreferencesProvider(context.applicationContext ?: context).nightVisionDataStore
        )

    private fun ensureCacheLoaded(context: Context) {
        if (cacheLoaded) return
        val repo = preferencesRepository(context)
        val (savedRaw, lastNonRedRaw) = runBlocking(Dispatchers.IO) {
            repo.getSavedModeName() to repo.getLastNonRedModeName()
        }
        cachedSavedMode = savedRaw?.let { runCatching { MapThemeMode.valueOf(it) }.getOrNull() }
        cachedLastNonRedMode = lastNonRedRaw?.let { runCatching { MapThemeMode.valueOf(it) }.getOrNull() }
        cacheLoaded = true
    }

    /**
     * Schat op basis van de zonshoogte voor België (~51°N) of het avond/nacht is
     * (zon op of onder de horizon). Valt bij onverwachte waarden terug op 17:00–07:00.
     */
    fun isEveningOrNight(now: ZonedDateTime = ZonedDateTime.now()): Boolean {
        val altitudeDeg = estimateSolarAltitudeDegrees(now)
        if (!altitudeDeg.isFinite()) {
            return now.hour !in MORNING_FALLBACK_END_HOUR until EVENING_FALLBACK_START_HOUR
        }
        return altitudeDeg <= 0.0
    }

    fun smartDefaultMode(now: ZonedDateTime = ZonedDateTime.now()): MapThemeMode =
        if (isEveningOrNight(now)) MapThemeMode.DARK else MapThemeMode.DAY

    fun getSavedMode(context: Context): MapThemeMode? {
        ensureCacheLoaded(context)
        return cachedSavedMode
    }

    /**
     * Bepaalt de actieve kaartmodus:
     * - Als de gebruiker tijdens de huidige sessie handmatig gekozen heeft, geldt die keuze.
     * - Anders geldt de slimme standaard: overdag [MapThemeMode.DAY], en 's avonds/'s nachts
     *   [MapThemeMode.DARK] (of [MapThemeMode.RED_LIGHT] indien de gebruiker die eerder voor
     *   nachtwerk actief had).
     */
    fun resolveActiveMode(
        context: Context,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): MapThemeMode {
        val saved = getSavedMode(context)
        if (hasManualSelectionInSession && saved != null) {
            return saved
        }
        val defaultMode = smartDefaultMode(now)
        return if (defaultMode == MapThemeMode.DARK && saved == MapThemeMode.RED_LIGHT) {
            MapThemeMode.RED_LIGHT
        } else {
            defaultMode
        }
    }

    fun setUserSelectedMode(context: Context, mode: MapThemeMode) {
        hasManualSelectionInSession = true
        cachedSavedMode = mode
        if (mode != MapThemeMode.RED_LIGHT) {
            cachedLastNonRedMode = mode
        }
        cacheLoaded = true
        val repo = preferencesRepository(context)
        ioScope.launch {
            repo.saveSelectedModeName(
                modeName = mode.name,
                isRedLight = mode == MapThemeMode.RED_LIGHT
            )
        }
    }

    /**
     * Veilige terugvalmodus bij het uitschakelen van Roodlicht:
     * in het donker altijd [MapThemeMode.DARK] (geen verblindende witte dagkaart),
     * overdag de laatst gekozen niet-roodlichtmodus of [MapThemeMode.DAY].
     */
    fun resolveModeAfterDisablingRedLight(
        context: Context,
        now: ZonedDateTime = ZonedDateTime.now()
    ): MapThemeMode {
        if (isEveningOrNight(now)) {
            return MapThemeMode.DARK
        }
        ensureCacheLoaded(context)
        return if (cachedLastNonRedMode == MapThemeMode.DARK) MapThemeMode.DARK else MapThemeMode.DAY
    }

    /**
     * Stelt in roodlicht-modus een subtiele schermdimming ([RED_LIGHT_SCREEN_BRIGHTNESS])
     * en optionele zachte rode scrim over de root-layout in.
     * Bij uitschakelen of in `onPause()` wordt de helderheid altijd teruggezet naar
     * [WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE].
     */
    fun applyWindowNightDimming(
        window: Window,
        redLightEnabled: Boolean,
        includeRedScrim: Boolean = true
    ) {
        val params = window.attributes
        val targetBrightness = if (redLightEnabled) {
            RED_LIGHT_SCREEN_BRIGHTNESS
        } else {
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        if (params.screenBrightness != targetBrightness) {
            params.screenBrightness = targetBrightness
            window.attributes = params
        }

        val contentRoot = window.decorView.findViewById<ViewGroup>(android.R.id.content) ?: return
        val existingScrim = contentRoot.findViewWithTag<View>(RED_SCRIM_TAG)
        if (redLightEnabled && includeRedScrim) {
            val scrim = existingScrim ?: View(window.context).apply {
                tag = RED_SCRIM_TAG
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setBackgroundColor(ContextCompat.getColor(context, R.color.night_vision_red_scrim))
                elevation = 64f * context.resources.displayMetrics.density
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                contentRoot.addView(this)
            }
            scrim.visibility = View.VISIBLE
            scrim.bringToFront()
        } else {
            existingScrim?.visibility = View.GONE
        }
    }

    private fun estimateSolarAltitudeDegrees(now: ZonedDateTime): Double {
        val utc = now.withZoneSameInstant(ZoneOffset.UTC)
        val utcHours = utc.hour + utc.minute / 60.0 + utc.second / 3600.0
        val gamma = (2.0 * Math.PI / 365.0) * (utc.dayOfYear - 1 + (utcHours - 12.0) / 24.0)

        val eqTimeMinutes = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )
        val declinationRad = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

        val trueSolarTimeMinutes = utcHours * 60.0 + eqTimeMinutes + 4.0 * BELGIUM_LONGITUDE_DEG
        val hourAngleRad = Math.toRadians((trueSolarTimeMinutes / 4.0) - 180.0)
        val latRad = Math.toRadians(BELGIUM_LATITUDE_DEG)

        val sinAltitude = (
            sin(latRad) * sin(declinationRad) +
                cos(latRad) * cos(declinationRad) * cos(hourAngleRad)
            ).coerceIn(-1.0, 1.0)
        return Math.toDegrees(asin(sinAltitude))
    }
}
