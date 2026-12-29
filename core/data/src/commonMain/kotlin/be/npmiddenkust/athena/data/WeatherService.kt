package be.npmiddenkust.athena.data

import be.npmiddenkust.athena.AthenaHttpClient
import be.npmiddenkust.athena.UtmUtil
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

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

@Serializable
private data class MetNoForecastResponse(
    val properties: MetNoProperties? = null
)

@Serializable
private data class MetNoProperties(
    val timeseries: List<MetNoTimeseriesEntry> = emptyList()
)

@Serializable
private data class MetNoTimeseriesEntry(
    val data: MetNoData? = null
)

@Serializable
private data class MetNoData(
    val instant: MetNoInstant? = null,
    @SerialName("next_1_hours")
    val next1Hours: MetNoPeriod? = null,
    @SerialName("next_6_hours")
    val next6Hours: MetNoPeriod? = null
)

@Serializable
private data class MetNoInstant(
    val details: MetNoInstantDetails? = null
)

@Serializable
private data class MetNoInstantDetails(
    @SerialName("air_temperature")
    val airTemperature: Double? = null,
    @SerialName("cloud_area_fraction")
    val cloudAreaFraction: Double? = null,
    @SerialName("wind_speed")
    val windSpeed: Double? = null
)

@Serializable
private data class MetNoPeriod(
    val summary: MetNoSummary? = null,
    val details: MetNoPeriodDetails? = null
)

@Serializable
private data class MetNoSummary(
    @SerialName("symbol_code")
    val symbolCode: String? = null
)

@Serializable
private data class MetNoPeriodDetails(
    @SerialName("precipitation_amount")
    val precipitationAmount: Double? = null
)

@OptIn(ExperimentalTime::class)
object WeatherService {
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

    private val callbackScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cacheMutex = Mutex()
    private val locationCache = LinkedHashMap<LocationKey, CachedWeather>()

    private val httpClient by lazy {
        AthenaHttpClient.clientFor(
            readTimeoutSeconds = 15L,
            callTimeoutSeconds = 20L,
            connectTimeoutSeconds = 10L
        )
    }

    suspend fun fetchSuspend(
        latitude: Double,
        longitude: Double
    ): WeatherSnapshot {
        val key = locationKey(latitude, longitude)
        val now = Clock.System.now().toEpochMilliseconds()
        val cached = cacheMutex.withLock { locationCache[key] }
        if (cached != null && now - cached.fetchedAtMillis < CACHE_TTL_MS) {
            return cached.snapshot
        }

        val url = "https://api.met.no/weatherapi/locationforecast/2.0/compact" +
            "?lat=${formatFixed(latitude, 4)}&lon=${formatFixed(longitude, 4)}"

        val response = httpClient.get(url) {
            header(HttpHeaders.UserAgent, USER_AGENT)
            header(HttpHeaders.Accept, "application/json")
        }
        if (!response.status.isSuccess()) {
            throw RuntimeException("YR.no/met.no weerservice mislukt (HTTP ${response.status.value})")
        }
        val body = response.bodyAsText()
        if (body.isBlank()) {
            throw RuntimeException("YR.no/met.no gaf een lege respons terug")
        }
        val parsed = AthenaHttpClient.json.decodeFromString<MetNoForecastResponse>(body)
        val snapshot = mapToSnapshot(parsed)
            ?: throw RuntimeException("YR.no gaf geen weersvoorspelling terug")
        putInCache(key, snapshot, Clock.System.now().toEpochMilliseconds())
        return snapshot
    }

    fun fetch(
        latitude: Double,
        longitude: Double,
        onResult: (Result<WeatherSnapshot>) -> Unit
    ) {
        callbackScope.launch {
            val result = try {
                Result.success(fetchSuspend(latitude, longitude))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Result.failure(error)
            }
            onResult(result)
        }
    }

    private fun locationKey(latitude: Double, longitude: Double): LocationKey =
        LocationKey(
            latCentidegrees = (latitude * 100.0).roundToInt(),
            lonCentidegrees = (longitude * 100.0).roundToInt()
        )

    private suspend fun putInCache(key: LocationKey, snapshot: WeatherSnapshot, now: Long) {
        cacheMutex.withLock {
            if (locationCache.size >= MAX_CACHE_ENTRIES) {
                val expired = locationCache.entries
                    .filter { now - it.value.fetchedAtMillis >= CACHE_TTL_MS }
                    .map { it.key }
                expired.forEach { locationCache.remove(it) }
                if (locationCache.size >= MAX_CACHE_ENTRIES) {
                    val oldestKey = locationCache.entries.minByOrNull { it.value.fetchedAtMillis }?.key
                    if (oldestKey != null) {
                        locationCache.remove(oldestKey)
                    }
                }
            }
            locationCache[key] = CachedWeather(snapshot, now)
        }
    }

    fun windSpeedToBeaufort(windSpeedMs: Double): Int = when {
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

    private fun mapToSnapshot(response: MetNoForecastResponse): WeatherSnapshot? {
        val data = response.properties?.timeseries?.firstOrNull()?.data ?: return null
        val details = data.instant?.details ?: return null
        val temperature = details.airTemperature
        val cloudFraction = details.cloudAreaFraction
        val windSpeedMs = details.windSpeed?.takeIf { it.isFinite() && it >= 0.0 }
        val windBeaufort = windSpeedMs?.let(::windSpeedToBeaufort)
        val next = data.next1Hours ?: data.next6Hours
        val symbol = next?.summary?.symbolCode.orEmpty()
        val precipitationAmount = next?.details?.precipitationAmount ?: 0.0
        val precipitation = when {
            symbol.contains("fog") -> "Mist"
            symbol.contains("snow") || symbol.contains("sleet") -> "Sneeuw"
            symbol.contains("showers") -> "Buien"
            precipitationAmount <= 0.0 -> "Droog"
            precipitationAmount < 0.5 -> "Motregen"
            else -> "Buien"
        }
        val cloudCover = when {
            cloudFraction == null || !cloudFraction.isFinite() -> ""
            cloudFraction < 25.0 -> "Hemel open"
            cloudFraction < 75.0 -> "Hemel half-open"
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
            temperatureC = if (temperature == null || !temperature.isFinite()) {
                ""
            } else {
                formatFixed(temperature, 1)
            },
            precipitation = precipitation,
            cloudCover = cloudCover,
            wind = wind,
            moonPhase = UtmUtil.moonPhase(Clock.System.now().toEpochMilliseconds()),
            windSpeedMs = windSpeedMs,
            windBeaufort = windBeaufort,
            isSuitableForOwlSurvey = isSuitableForOwlSurvey,
            unsuitableReason = unsuitableReason
        )
    }

    private fun formatFixed(value: Double, decimals: Int): String {
        val factor = 10.0.pow(decimals)
        val scaled = (value * factor).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absScaled = abs(scaled)
        val intPart = absScaled / factor.toLong()
        val fracPart = (absScaled % factor.toLong()).toString().padStart(decimals, '0')
        return "$sign$intPart.$fracPart"
    }
}
