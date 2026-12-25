package be.npmiddenkust.athena.data

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.Locale

data class WeatherSnapshot(
    val temperatureC: String,
    val precipitation: String,
    val cloudCover: String,
    val wind: String,
    val moonPhase: String
)

internal object WeatherService {
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun fetch(
        latitude: Double,
        longitude: Double,
        onResult: (Result<WeatherSnapshot>) -> Unit
    ) {
        executor.execute {
            val result = try {
                Result.success(fetchNow(latitude, longitude))
            } catch (error: Exception) {
                Result.failure(error)
            }
            mainHandler.post { onResult(result) }
        }
    }

    private fun fetchNow(latitude: Double, longitude: Double): WeatherSnapshot {
        val url = URL(
            String.format(
                Locale.US,
                "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f",
                latitude,
                longitude
            )
        )
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.setRequestProperty("User-Agent", "AthenaSteenuil/1.0 be.npmiddenkust.athena")
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return parse(JSONObject(body)) ?: error("YR.no gaf geen weersvoorspelling terug")
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(json: JSONObject): WeatherSnapshot? {
        val timeseries = json.getJSONObject("properties").getJSONArray("timeseries")
        if (timeseries.length() == 0) return null
        val data = timeseries.getJSONObject(0).getJSONObject("data")
        val details = data.getJSONObject("instant").getJSONObject("details")
        val temperature = details.optDouble("air_temperature", Double.NaN)
        val cloudFraction = details.optDouble("cloud_area_fraction", Double.NaN)
        val windSpeed = details.optDouble("wind_speed", Double.NaN)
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
        val wind = when {
            windSpeed.isNaN() -> ""
            windSpeed < 1.5 -> "Windstil"
            windSpeed < 5.5 -> "Lichte wind"
            windSpeed < 14 -> "Stevige bries"
            else -> "Storm"
        }
        return WeatherSnapshot(
            temperatureC = if (temperature.isNaN()) "" else String.format(Locale.US, "%.1f", temperature),
            precipitation = precipitation,
            cloudCover = cloudCover,
            wind = wind,
            moonPhase = be.npmiddenkust.athena.UtmUtil.moonPhase(System.currentTimeMillis())
        )
    }
}
