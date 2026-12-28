package be.npmiddenkust.athena.data

import android.content.Context
import be.npmiddenkust.athena.AthenaHttpClient
import be.npmiddenkust.athena.UtmUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class WeatherSnapshot(
    val temperatureC: String,
    val precipitation: String,
    val cloudCover: String,
    val wind: String,
    val moonPhase: String,
    val windSpeedMs: Double? = null,
    val windBeaufort: Int? = null,
    val isSuitableForOwlSurvey: Boolean = true,
    val unsuitableReason: String? = null
)

internal object WeatherService {
    private const val USER_AGENT =
        "AthenaSteenuil/1.0 (+https://github.com/YvedD/Athena; be.npmiddenkust.athena)"
    private const val CACHE_TTL_MS = 30L * 60L * 1000L
    private const val MAX_CACHE_ENTRIES = 64

    private data class LocationKey(
        val latCentidegrees: Int,
        val lonCentidegrees: Int
    )

    private data class CachedWeather(
        val snapshot: WeatherSnapshot,
        val fetchedAtMillis: Long
    )

    private val callbackScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val locationCache = ConcurrentHashMap<LocationKey, CachedWeather>()

    suspend fun fetchSuspend(
        context: Context,
        latitude: Double,
        longitude: Double
    ): WeatherSnapshot = fetchSuspendInternal(context, latitude, longitude)

    fun fetch(
        context: Context?,
        latitude: Double,
        longitude: Double,
        onResult: (Result<WeatherSnapshot>) -> Unit
    ) {
        callbackScope.launch {
            val result = try {
                Result.success(fetchSuspendInternal(context, latitude, longitude))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Result.failure(error)
            }
            onResult(result)
        }
    }

    fun fetch(
        latitude: Double,
        longitude: Double,
        onResult: (Result<WeatherSnapshot>) -> Unit
    ) {
        fetch(
            context = null,
            latitude = latitude,
            longitude = longitude,
            onResult = onResult
        )
    }

    private suspend fun fetchSuspendInternal(
        context: Context?,
        latitude: Double,
        longitude: Double
    ): WeatherSnapshot {
        val key = locationKey(latitude, longitude)
        val now = System.currentTimeMillis()
        val cached = locationCache[key]
        if (cached != null && now - cached.fetchedAtMillis < CACHE_TTL_MS) {
            return cached.snapshot
        }

        return withContext(Dispatchers.IO) {
            val url = String.format(
                Locale.US,
                "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f",
                latitude,
                longitude
            )
            val client = AthenaHttpClient.clientFor(
                context = context,
                readTimeoutSeconds = 15L,
                callTimeoutSeconds = 20L,
                connectTimeoutSeconds = 10L
            )
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("YR.no/met.no weerservice mislukt (HTTP ${response.code})")
                }
                val body = response.body?.string()
                    ?: throw IOException("YR.no/met.no gaf een lege respons terug")
                val snapshot = parse(JSONObject(body))
                    ?: throw IOException("YR.no gaf geen weersvoorspelling terug")
                putInCache(key, snapshot, System.currentTimeMillis())
                snapshot
            }
        }
    }

    private fun locationKey(latitude: Double, longitude: Double): LocationKey =
        LocationKey(
            latCentidegrees = (latitude * 100.0).roundToInt(),
            lonCentidegrees = (longitude * 100.0).roundToInt()
        )

    private fun putInCache(key: LocationKey, snapshot: WeatherSnapshot, now: Long) {
        if (locationCache.size >= MAX_CACHE_ENTRIES) {
            locationCache.entries.removeIf { now - it.value.fetchedAtMillis >= CACHE_TTL_MS }
            if (locationCache.size >= MAX_CACHE_ENTRIES) {
                val oldestKey = locationCache.entries.minByOrNull { it.value.fetchedAtMillis }?.key
                if (oldestKey != null) {
                    locationCache.remove(oldestKey)
                }
            }
        }
        locationCache[key] = CachedWeather(snapshot, now)
    }

    internal fun windSpeedToBeaufort(windSpeedMs: Double): Int = when {
        windSpeedMs < 0.3 -> 0
        windSpeedMs < 1.6 -> 1
        windSpeedMs < 3.4 -> 2
        windSpeedMs < 5.5 -> 3
        windSpeedMs < 8.0 -> 4
        windSpeedMs < 10.8 -> 5
        windSpeedMs < 13.9 -> 6
        windSpeedMs < 17.2 -> 7
        windSpeedMs < 20.8 -> 8
        windSpeedMs < 24.5 -> 9
        windSpeedMs < 28.5 -> 10
        windSpeedMs < 32.7 -> 11
        else -> 12
    }

    private fun beaufortDescription(beaufort: Int): String = when (beaufort) {
        0 -> "Windstil"
        1, 2 -> "Zwakke wind"
        3, 4 -> "Matige wind"
        5 -> "Vrij krachtige wind"
        6 -> "Krachtige wind"
        7 -> "Harde wind"
        8 -> "Stormachtige wind"
        9 -> "Storm"
        10 -> "Zware storm"
        11 -> "Zeer zware storm"
        else -> "Orkaan"
    }

    private fun parse(json: JSONObject): WeatherSnapshot? {
        val timeseries = json.getJSONObject("properties").getJSONArray("timeseries")
        if (timeseries.length() == 0) return null
        val data = timeseries.getJSONObject(0).getJSONObject("data")
        val details = data.getJSONObject("instant").getJSONObject("details")
        val temperature = details.optDouble("air_temperature", Double.NaN)
        val cloudFraction = details.optDouble("cloud_area_fraction", Double.NaN)
        val rawWindSpeed = details.optDouble("wind_speed", Double.NaN)
        val windSpeedMs = rawWindSpeed.takeIf { it.isFinite() && it >= 0.0 }
        val windBeaufort = windSpeedMs?.let(::windSpeedToBeaufort)
        val next = data.optJSONObject("next_1_hours") ?: data.optJSONObject("next_6_hours")
        val symbol = next?.optJSONObject("summary")?.optString("symbol_code").orEmpty()
        val precipitationAmount =
            next?.optJSONObject("details")?.optDouble("precipitation_amount", 0.0) ?: 0.0
        val precipitation = when {
            symbol.contains("fog") -> "Mist"
            symbol.contains("snow") || symbol.contains("sleet") -> "Sneeuw"
            symbol.contains("showers") -> "Buien"
            precipitationAmount <= 0.0 -> "Droog"
            precipitationAmount < 0.5 -> "Motregen"
            else -> "Buien"
        }
        val cloudCover = when {
            cloudFraction.isNaN() -> ""
            cloudFraction < 25 -> "Hemel open"
            cloudFraction < 75 -> "Hemel half-open"
            else -> "Hemel bedekt"
        }
        val wind = windBeaufort?.let { "$it Bft · ${beaufortDescription(it)}" }.orEmpty()
        val hasPrecipitationOrFog = precipitation != "Droog"
        val tooWindy = windBeaufort != null && windBeaufort > 2
        val isSuitableForOwlSurvey = !hasPrecipitationOrFog && !tooWindy
        val unsuitableReason = buildList {
            if (windBeaufort != null && windBeaufort > 2) {
                add("Wind $windBeaufort Bft (te veel wind voor betrouwbaar steenuilprotocol, max. 2 Bft)")
            }
            if (hasPrecipitationOrFog) {
                add("Neerslag/mist ($precipitation): roepactiviteit sterk onderdrukt")
            }
        }.takeIf { it.isNotEmpty() }?.joinToString("; ")

        return WeatherSnapshot(
            temperatureC = if (temperature.isNaN()) "" else String.format(Locale.US, "%.1f", temperature),
            precipitation = precipitation,
            cloudCover = cloudCover,
            wind = wind,
            moonPhase = UtmUtil.moonPhase(System.currentTimeMillis()),
            windSpeedMs = windSpeedMs,
            windBeaufort = windBeaufort,
            isSuitableForOwlSurvey = isSuitableForOwlSurvey,
            unsuitableReason = unsuitableReason
        )
    }
}
