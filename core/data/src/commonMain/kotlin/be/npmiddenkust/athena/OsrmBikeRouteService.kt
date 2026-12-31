package be.npmiddenkust.athena

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

enum class RouteMode(
    val osrmService: String,
    val averageSpeedKmh: Double,
    val label: String,
    val fileNamePrefix: String
) {
    BICYCLE("routed-bike", 15.0, "Fiets", "Athena-fietsroute"),
    CAR("routed-car", 40.0, "Auto", "Athena-autoroute")
}

data class CalculatedRoute(
    val mode: RouteMode,
    val points: List<GeoCoordinate>,
    val snappedLocations: List<GeoCoordinate>,
    val orderedStandplaatsIndexes: List<Int>,
    val distanceMeters: Double
)

data class NavigationInstruction(
    val text: String,
    val distanceAlongRouteMeters: Double,
    val segmentDistanceMeters: Double,
    val isContinuous: Boolean
)

data class NavigationLeg(
    val points: List<GeoCoordinate>,
    val instructions: List<NavigationInstruction>,
    val distanceMeters: Double
)

fun geoJsonPoint(longitude: Double, latitude: Double): GeoCoordinate =
    GeoCoordinate(latitude, longitude)

@Serializable
private data class OsrmErrorResponse(
    val code: String? = null,
    val message: String? = null
)

@Serializable
private data class OsrmTripResponse(
    val code: String? = null,
    val message: String? = null,
    val trips: List<OsrmTrip> = emptyList(),
    val waypoints: List<OsrmWaypoint> = emptyList()
)

@Serializable
private data class OsrmTrip(
    val geometry: OsrmGeometry? = null,
    val distance: Double? = null
)

@Serializable
private data class OsrmWaypoint(
    @SerialName("waypoint_index")
    val waypointIndex: Int = -1,
    val location: List<Double> = emptyList()
)

@Serializable
private data class OsrmRouteResponse(
    val code: String? = null,
    val message: String? = null,
    val routes: List<OsrmRoute> = emptyList()
)

@Serializable
private data class OsrmRoute(
    val geometry: OsrmGeometry? = null,
    val legs: List<OsrmLeg> = emptyList(),
    val distance: Double? = null
)

@Serializable
private data class OsrmGeometry(
    val coordinates: List<List<Double>> = emptyList()
)

@Serializable
private data class OsrmLeg(
    val steps: List<OsrmStep> = emptyList()
)

@Serializable
private data class OsrmStep(
    val maneuver: OsrmManeuver? = null,
    val name: String? = null,
    val distance: Double? = null
)

@Serializable
private data class OsrmManeuver(
    val type: String? = null,
    val modifier: String? = null,
    val exit: Int = 0
)

class OsrmRouteService(
    private val client: HttpClient = AthenaHttpClient.clientFor(
        readTimeoutSeconds = 45L,
        callTimeoutSeconds = 60L,
        connectTimeoutSeconds = 15L
    )
) {
    suspend fun calculate(
        points: List<GeoCoordinate>,
        mode: RouteMode,
        roundTrip: Boolean = true
    ): CalculatedRoute {
        require(points.size >= 2) {
            "Voor een ${mode.label.lowercase()}route zijn minstens twee punten nodig."
        }
        val coordinates = points.joinToString(";") { point ->
            "${formatCoord(point.longitude)},${formatCoord(point.latitude)}"
        }
        val tripParams = if (roundTrip) {
            "roundtrip=true&source=first"
        } else {
            "roundtrip=false&source=first&destination=any"
        }
        val url =
            "https://routing.openstreetmap.de/${mode.osrmService}/trip/v1/driving/$coordinates" +
                "?overview=full&geometries=geojson&$tripParams"

        val response = client.get(url) {
            header(HttpHeaders.UserAgent, "Athena-KMP")
            header(HttpHeaders.Accept, "application/json")
        }
        val body = response.bodyAsText()
        if (body.isBlank()) {
            throw RuntimeException("De ${mode.label.lowercase()}router gaf geen antwoord terug.")
        }
        if (!response.status.isSuccess()) {
            val detail = runCatching {
                val error = AthenaHttpClient.json.decodeFromString<OsrmErrorResponse>(body)
                listOfNotNull(
                    error.code?.takeIf(String::isNotBlank),
                    error.message?.takeIf(String::isNotBlank)
                ).joinToString(": ")
            }.getOrNull().orEmpty()
            val suffix = detail.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()
            throw RuntimeException(
                "${mode.label}route ophalen mislukt (HTTP ${response.status.value})$suffix."
            )
        }
        return try {
            parseResponse(body, points.size, mode)
        } catch (error: SerializationException) {
            throw RuntimeException(
                "De ${mode.label.lowercase()}router gaf een ongeldige route terug.",
                error
            )
        }
    }

    suspend fun calculateNavigationLeg(
        origin: GeoCoordinate,
        destination: GeoCoordinate,
        mode: RouteMode
    ): NavigationLeg {
        val coordinates = listOf(origin, destination).joinToString(";") { point ->
            "${formatCoord(point.longitude)},${formatCoord(point.latitude)}"
        }
        val url = "https://routing.openstreetmap.de/${mode.osrmService}/route/v1/driving/$coordinates" +
            "?overview=full&geometries=geojson&steps=true"

        val response = client.get(url) {
            header(HttpHeaders.UserAgent, "Athena-KMP")
            header(HttpHeaders.Accept, "application/json")
        }
        val body = response.bodyAsText()
        if (body.isBlank()) {
            throw RuntimeException("De routeplanner gaf geen antwoord terug.")
        }
        if (!response.status.isSuccess()) {
            throw RuntimeException("${mode.label}navigatie mislukt (HTTP ${response.status.value}).")
        }
        return try {
            parseNavigationLeg(body)
        } catch (error: SerializationException) {
            throw RuntimeException("De routeplanner gaf ongeldige navigatie-instructies terug.", error)
        }
    }

    private fun parseResponse(
        body: String,
        inputPointCount: Int,
        mode: RouteMode
    ): CalculatedRoute {
        val response = AthenaHttpClient.json.decodeFromString<OsrmTripResponse>(body)
        if (response.code != "Ok") {
            val code = response.code?.takeIf(String::isNotBlank)
            val message = response.message?.takeIf(String::isNotBlank)
                ?: "De ${mode.label.lowercase()}router kon geen route berekenen."
            throw RuntimeException(listOfNotNull(code, message).joinToString(": "))
        }
        val trip = response.trips.firstOrNull()
            ?: throw RuntimeException("De ${mode.label.lowercase()}router heeft geen route gevonden.")
        val coordinates = trip.geometry?.coordinates
            ?: throw RuntimeException("De routeplanner gaf geen routegeometrie terug.")
        if (coordinates.size < 2) {
            throw RuntimeException("De route bevat onvoldoende kaartpunten.")
        }
        val routePoints = coordinates.map { coordinate ->
            if (coordinate.size < 2) {
                throw RuntimeException("Ongeldig kaartpunt in de route.")
            }
            val longitude = coordinate[0]
            val latitude = coordinate[1]
            if (!GeoMath.isValidCoordinate(latitude, longitude)) {
                throw RuntimeException("Ongeldige coördinaten in de route.")
            }
            geoJsonPoint(longitude, latitude)
        }
        val waypoints = response.waypoints
        if (waypoints.size != inputPointCount) {
            throw RuntimeException("De routeplanner gaf niet voor elk kwadrant een standplaats terug.")
        }
        val waypointIndexes = waypoints.indices.associateWith { index ->
            waypoints[index].waypointIndex
        }
        val visitOrder = waypointIndexes.values
        if (visitOrder.any { it !in 0 until inputPointCount } ||
            visitOrder.toSet().size != inputPointCount
        ) {
            throw RuntimeException("De routeplanner gaf geen geldige volgorde van standplaatsen terug.")
        }
        val snappedLocations = (1 until waypoints.size).map { index ->
            val location = waypoints[index].location
            if (location.size < 2) {
                throw RuntimeException("Ongeldige standplaats in de route.")
            }
            val longitude = location[0]
            val latitude = location[1]
            if (!GeoMath.isValidCoordinate(latitude, longitude)) {
                throw RuntimeException("Ongeldige coördinaten voor een standplaats.")
            }
            geoJsonPoint(longitude, latitude)
        }
        val orderedStandplaatsIndexes = (1 until waypoints.size)
            .sortedBy { waypointIndexes.getValue(it) }
        val distance = trip.distance
        if (distance == null || !distance.isFinite() || distance <= 0.0) {
            throw RuntimeException("De routeplanner gaf geen geldige afstand terug.")
        }
        return CalculatedRoute(
            mode = mode,
            points = routePoints,
            snappedLocations = snappedLocations,
            orderedStandplaatsIndexes = orderedStandplaatsIndexes,
            distanceMeters = distance
        )
    }

    private fun parseNavigationLeg(body: String): NavigationLeg {
        val response = AthenaHttpClient.json.decodeFromString<OsrmRouteResponse>(body)
        if (response.code != "Ok") {
            val message = response.message?.takeIf(String::isNotBlank)
                ?: "De routeplanner kon geen navigatieroute berekenen."
            throw RuntimeException(message)
        }
        val route = response.routes.firstOrNull()
            ?: throw RuntimeException("De routeplanner heeft geen route naar het volgende punt gevonden.")
        val coordinateArray = route.geometry?.coordinates
            ?: throw RuntimeException("De routeplanner gaf geen kaartlijn terug.")
        if (coordinateArray.size < 2) {
            throw RuntimeException("De navigatieroute bevat onvoldoende kaartpunten.")
        }
        val points = coordinateArray.map { coordinate ->
            if (coordinate.size < 2) {
                throw RuntimeException("Ongeldig kaartpunt in de navigatieroute.")
            }
            val longitude = coordinate[0]
            val latitude = coordinate[1]
            if (!GeoMath.isValidCoordinate(latitude, longitude)) {
                throw RuntimeException("Ongeldige coördinaten in de navigatieroute.")
            }
            geoJsonPoint(longitude, latitude)
        }
        val leg = route.legs.firstOrNull()
            ?: throw RuntimeException("De routeplanner gaf geen route-etappe terug.")
        val stepArray = leg.steps
        var distanceAlongRoute = 0.0
        val instructions = stepArray.map { step ->
            val maneuver = step.maneuver
                ?: throw RuntimeException("Navigatiemelding zonder manoeuvre.")
            val maneuverType = maneuver.type.orEmpty()
            val modifier = maneuver.modifier.orEmpty()
            val instruction = formatManeuver(
                type = maneuverType,
                modifier = modifier,
                exit = maneuver.exit,
                roadName = step.name.orEmpty()
            )
            val stepDistance = step.distance
            if (stepDistance == null || !stepDistance.isFinite() || stepDistance < 0.0) {
                throw RuntimeException("De routeplanner gaf een ongeldige afstand bij een manoeuvre.")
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
            throw RuntimeException("De routeplanner gaf geen navigatiemeldingen terug.")
        }
        val distance = route.distance
        if (distance == null || !distance.isFinite() || distance <= 0.0) {
            throw RuntimeException("De routeplanner gaf geen geldige afstand voor de navigatieroute.")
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

    private fun formatCoord(value: Double): String {
        val decimals = 7
        val factor = 10.0.pow(decimals)
        val scaled = (value * factor).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absScaled = abs(scaled)
        val intPart = absScaled / factor.toLong()
        val fracPart = (absScaled % factor.toLong()).toString().padStart(decimals, '0')
        return "$sign$intPart.$fracPart"
    }
}
