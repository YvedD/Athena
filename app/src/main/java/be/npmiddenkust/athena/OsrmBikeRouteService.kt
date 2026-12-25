package be.npmiddenkust.athena

import android.util.Log
import org.json.JSONException
import org.json.JSONObject
import okhttp3.OkHttpClient
import okhttp3.Request
import org.osmdroid.util.GeoPoint
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

internal enum class RouteMode(
    val osrmService: String,
    val averageSpeedKmh: Double,
    val label: String,
    val fileNamePrefix: String
) {
    BICYCLE("routed-bike", 15.0, "Fiets", "Athena-fietsroute"),
    CAR("routed-car", 40.0, "Auto", "Athena-autoroute")
}

internal data class CalculatedRoute(
    val mode: RouteMode,
    val points: List<GeoPoint>,
    val snappedLocations: List<GeoPoint>,
    val orderedStandplaatsIndexes: List<Int>,
    val distanceMeters: Double
)

internal data class NavigationInstruction(
    val text: String,
    val distanceAlongRouteMeters: Double,
    val segmentDistanceMeters: Double,
    val isContinuous: Boolean
)

internal data class NavigationLeg(
    val points: List<GeoPoint>,
    val instructions: List<NavigationInstruction>,
    val distanceMeters: Double
)

internal fun geoJsonPoint(longitude: Double, latitude: Double): GeoPoint =
    GeoPoint(latitude, longitude)

internal class OsrmRouteService(
    private val client: OkHttpClient = defaultClient
) {
    fun calculate(points: List<GeoPoint>, mode: RouteMode): CalculatedRoute {
        require(points.size >= 2) {
            "Voor een ${mode.label.lowercase(Locale.getDefault())}route zijn minstens twee punten nodig."
        }
        val coordinates = points.joinToString(";") { point ->
            String.format(Locale.US, "%.7f,%.7f", point.longitude, point.latitude)
        }
        val url =
            "https://routing.openstreetmap.de/${mode.osrmService}/trip/v1/driving/$coordinates" +
                "?overview=full&geometries=geojson&roundtrip=true&source=first"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Athena-Android")
            .header("Accept", "application/json")
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                    ?: throw IOException("De ${mode.label.lowercase(Locale.getDefault())}router gaf geen antwoord terug.")
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        val error = JSONObject(body)
                        listOf(
                            error.optString("code").takeIf(String::isNotBlank),
                            error.optString("message").takeIf(String::isNotBlank)
                        ).filterNotNull().joinToString(": ")
                    }.getOrNull().orEmpty()
                    val suffix = detail.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()
                    Log.e(TAG, "OSRM HTTP ${response.code}$suffix")
                    throw IOException(
                        "${mode.label}route ophalen mislukt (HTTP ${response.code})$suffix."
                    )
                }
                parseResponse(body, points.size, mode)
            }
        } catch (error: IOException) {
            Log.e(TAG, "OSRM ${mode.label.lowercase(Locale.getDefault())}route ophalen mislukt", error)
            throw error
        } catch (error: JSONException) {
            Log.e(TAG, "Ongeldige OSRM-route ontvangen", error)
            throw IOException("De ${mode.label.lowercase(Locale.getDefault())}router gaf een ongeldige route terug.", error)
        }
    }

    fun calculateNavigationLeg(
        origin: GeoPoint,
        destination: GeoPoint,
        mode: RouteMode
    ): NavigationLeg {
        val coordinates = listOf(origin, destination).joinToString(";") { point ->
            String.format(Locale.US, "%.7f,%.7f", point.longitude, point.latitude)
        }
        val request = Request.Builder()
            .url(
                "https://routing.openstreetmap.de/${mode.osrmService}/route/v1/driving/$coordinates" +
                    "?overview=full&geometries=geojson&steps=true"
            )
            .header("User-Agent", "Athena-Android")
            .header("Accept", "application/json")
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                    ?: throw IOException("De routeplanner gaf geen antwoord terug.")
                if (!response.isSuccessful) {
                    throw IOException("${mode.label}navigatie mislukt (HTTP ${response.code}).")
                }
                parseNavigationLeg(body)
            }
        } catch (error: IOException) {
            Log.e(TAG, "OSRM ${mode.label.lowercase(Locale.getDefault())}navigatie mislukt", error)
            throw error
        } catch (error: JSONException) {
            Log.e(TAG, "Ongeldige OSRM-navigatieroute ontvangen", error)
            throw IOException("De routeplanner gaf ongeldige navigatie-instructies terug.", error)
        }
    }

    private fun parseResponse(
        body: String,
        inputPointCount: Int,
        mode: RouteMode
    ): CalculatedRoute {
        val response = JSONObject(body)
        if (response.optString("code") != "Ok") {
            val code = response.optString("code").takeIf(String::isNotBlank)
            val message = response.optString("message")
                .takeIf(String::isNotBlank)
                ?: "De ${mode.label.lowercase(Locale.getDefault())}router kon geen route berekenen."
            throw IOException(listOfNotNull(code, message).joinToString(": "))
        }
        val trip = response.optJSONArray("trips")
            ?.optJSONObject(0)
            ?: throw IOException("De ${mode.label.lowercase(Locale.getDefault())}router heeft geen route gevonden.")
        val coordinates = trip.optJSONObject("geometry")
            ?.optJSONArray("coordinates")
            ?: throw IOException("De routeplanner gaf geen routegeometrie terug.")
        if (coordinates.length() < 2) {
            throw IOException("De route bevat onvoldoende kaartpunten.")
        }
        val routePoints = (0 until coordinates.length()).map { index ->
            val coordinate = coordinates.optJSONArray(index)
                ?: throw IOException("Ongeldig kaartpunt in de route.")
            if (coordinate.length() < 2) {
                throw IOException("Ongeldig kaartpunt in de route.")
            }
            val longitude = coordinate.optDouble(0, Double.NaN)
            val latitude = coordinate.optDouble(1, Double.NaN)
            if (!longitude.isFinite() || !latitude.isFinite() ||
                longitude !in -180.0..180.0 || latitude !in -90.0..90.0
            ) {
                throw IOException("Ongeldige coördinaten in de route.")
            }
            geoJsonPoint(longitude, latitude)
        }
        val waypoints = response.optJSONArray("waypoints")
            ?: throw IOException("De routeplanner gaf geen gesnapte standplaatsen terug.")
        if (waypoints.length() != inputPointCount) {
            throw IOException("De routeplanner gaf niet voor elk kwadrant een standplaats terug.")
        }
        val waypointIndexes = (0 until waypoints.length()).associateWith { index ->
            val waypoint = waypoints.optJSONObject(index)
                ?: throw IOException("Ongeldig routepunt van de routeplanner.")
            waypoint.optInt("waypoint_index", -1)
        }
        val visitOrder = waypointIndexes.values
        if (visitOrder.any { it !in 0 until inputPointCount } ||
            visitOrder.toSet().size != inputPointCount
        ) {
            throw IOException("De routeplanner gaf geen geldige volgorde van standplaatsen terug.")
        }
        val snappedLocations = (1 until waypoints.length()).map { index ->
            val location = waypoints.optJSONObject(index)
                ?.optJSONArray("location")
                ?: throw IOException("Ongeldige standplaats in de route.")
            if (location.length() < 2) {
                throw IOException("Ongeldige standplaats in de route.")
            }
            val longitude = location.optDouble(0, Double.NaN)
            val latitude = location.optDouble(1, Double.NaN)
            if (!longitude.isFinite() || !latitude.isFinite() ||
                longitude !in -180.0..180.0 || latitude !in -90.0..90.0
            ) {
                throw IOException("Ongeldige coördinaten voor een standplaats.")
            }
            geoJsonPoint(longitude, latitude)
        }
        val orderedStandplaatsIndexes = (1 until waypoints.length())
            .sortedBy { waypointIndexes.getValue(it) }
        val distance = trip.optDouble("distance", Double.NaN)
        if (!distance.isFinite() || distance <= 0.0) {
            throw IOException("De routeplanner gaf geen geldige afstand terug.")
        }
        return CalculatedRoute(
            mode,
            routePoints,
            snappedLocations,
            orderedStandplaatsIndexes,
            distance
        )
    }

    private fun parseNavigationLeg(body: String): NavigationLeg {
        val response = JSONObject(body)
        if (response.optString("code") != "Ok") {
            val message = response.optString("message")
                .takeIf(String::isNotBlank)
                ?: "De routeplanner kon geen navigatieroute berekenen."
            throw IOException(message)
        }
        val route = response.optJSONArray("routes")
            ?.optJSONObject(0)
            ?: throw IOException("De routeplanner heeft geen route naar het volgende punt gevonden.")
        val coordinateArray = route.optJSONObject("geometry")
            ?.optJSONArray("coordinates")
            ?: throw IOException("De routeplanner gaf geen kaartlijn terug.")
        if (coordinateArray.length() < 2) {
            throw IOException("De navigatieroute bevat onvoldoende kaartpunten.")
        }
        val points = (0 until coordinateArray.length()).map { index ->
            val coordinate = coordinateArray.optJSONArray(index)
                ?: throw IOException("Ongeldig kaartpunt in de navigatieroute.")
            if (coordinate.length() < 2) {
                throw IOException("Ongeldig kaartpunt in de navigatieroute.")
            }
            val longitude = coordinate.optDouble(0, Double.NaN)
            val latitude = coordinate.optDouble(1, Double.NaN)
            if (!longitude.isFinite() || longitude !in -180.0..180.0 ||
                !latitude.isFinite() || latitude !in -90.0..90.0
            ) {
                throw IOException("Ongeldige coördinaten in de navigatieroute.")
            }
            geoJsonPoint(longitude, latitude)
        }
        val legs = route.optJSONArray("legs")
            ?: throw IOException("De routeplanner gaf geen route-etappes terug.")
        val leg = legs.optJSONObject(0)
            ?: throw IOException("De routeplanner gaf geen route-etappe terug.")
        val stepArray = leg.optJSONArray("steps")
            ?: throw IOException("De routeplanner gaf geen afslagmeldingen terug.")
        var distanceAlongRoute = 0.0
        val instructions = (0 until stepArray.length()).map { index ->
            val step = stepArray.optJSONObject(index)
                ?: throw IOException("Ongeldige navigatiemelding.")
            val maneuver = step.optJSONObject("maneuver")
                ?: throw IOException("Navigatiemelding zonder manoeuvre.")
            val maneuverType = maneuver.optString("type")
            val modifier = maneuver.optString("modifier")
            val instruction = formatManeuver(
                type = maneuverType,
                modifier = modifier,
                exit = maneuver.optInt("exit", 0),
                roadName = step.optString("name")
            )
            val stepDistance = step.optDouble("distance", Double.NaN)
            if (!stepDistance.isFinite() || stepDistance < 0.0) {
                throw IOException("De routeplanner gaf een ongeldige afstand bij een manoeuvre.")
            }
            val item = NavigationInstruction(
                text = instruction,
                distanceAlongRouteMeters = distanceAlongRoute,
                segmentDistanceMeters = stepDistance,
                isContinuous = maneuverType == "depart" ||
                    maneuverType == "continue" ||
                    modifier == "straight"
            )
            distanceAlongRoute += stepDistance
            item
        }
        if (instructions.isEmpty()) {
            throw IOException("De routeplanner gaf geen navigatiemeldingen terug.")
        }
        val distance = route.optDouble("distance", Double.NaN)
        if (!distance.isFinite() || distance <= 0.0) {
            throw IOException("De routeplanner gaf geen geldige afstand voor de navigatieroute.")
        }
        return NavigationLeg(points, instructions, distance)
    }

    private fun formatManeuver(
        type: String,
        modifier: String,
        exit: Int,
        roadName: String
    ): String {
        val action = when (type) {
            "depart" -> "Rijd rechtdoor"
            "arrive" -> "Aangekomen"
            "roundabout", "rotary" ->
                if (exit > 0) "Neem de rotonde en neem afslag $exit" else "Neem de rotonde"
            "merge" -> "Voeg in"
            "on ramp" -> "Neem de oprit"
            "off ramp", "exit" -> "Neem de afrit"
            else -> when (modifier) {
                "sharp left" -> "Sla scherp linksaf"
                "left", "uturn" -> if (modifier == "uturn") "Keer om" else "Sla linksaf"
                "slight left" -> "Houd links aan"
                "sharp right" -> "Sla scherp rechtsaf"
                "right" -> "Sla rechtsaf"
                "slight right" -> "Houd rechts aan"
                "straight" -> "Rijd rechtdoor"
                else -> if (type == "continue") "Volg de weg" else "Volg de route"
            }
        }
        if (roadName.isBlank() || type == "depart" || type == "arrive") return action
        return when {
            type == "continue" -> "Volg $roadName"
            modifier == "straight" -> "$action op $roadName"
            else -> "$action naar $roadName"
        }
    }

    private companion object {
        const val TAG = "OsrmRoute"
        val defaultClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
