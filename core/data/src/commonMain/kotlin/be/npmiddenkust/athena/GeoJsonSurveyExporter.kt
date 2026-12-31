package be.npmiddenkust.athena

import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.SurveyNightClock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Pure KMP `kotlinx.serialization`-exporter voor GeoJSON `FeatureCollection`
 * (standplaatsbezoeken, waarnemingen, richtingspijlen en simultane koppelingen)
 * voor zowel eigen data als de geconsolideerde coördinatordataset.
 */
@OptIn(ExperimentalSerializationApi::class)
object GeoJsonSurveyExporter {

    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    fun buildGeoJson(data: SurveyExportSourceData): Pair<String, Int> {
        val features = ArrayList<JsonObject>()

        // 1. Point-features voor bezochte standplaatsen
        data.stationVisits.forEach { visit ->
            if (!CsvSurveyExporter.isValidNonZeroCoord(visit.latitude, visit.longitude)) return@forEach
            val refMillis = visit.startedAtMillis.takeIf { it > 0 } ?: visit.createdAtMillis
            val nightDate = visit.surveyDate.ifBlank {
                if (refMillis > 0) SurveyNightClock.surveyNightDate(refMillis) else ""
            }
            val properties = buildJsonObject {
                put("type", "station_visit")
                put("id", visit.id)
                put("visit_id", visit.visitId.orEmpty())
                put("outcome", visit.outcome)
                put("nachtdatum", nightDate)
                put("tijdstip", CsvSurveyExporter.formatTime(refMillis))
                put("survey_year", visit.surveyYear)
                put("ronde", visit.roundNumber)
                put("utm_hok", visit.utmCode)
                put("kwadrant", visit.quadrant)
                put("playback_duration_sec", visit.playbackDurationSeconds)
                put("temperatuur_c", visit.temperatureC)
                put("neerslag", visit.precipitation)
                put("bewolking", visit.cloudCover)
                put("wind", visit.wind)
                if (visit.windBeaufort >= 0) put("wind_beaufort", visit.windBeaufort) else put("wind_beaufort", JsonNull)
                put("maan", visit.moonPhase)
                put("opmerkingen", visit.notes)
            }
            features += geoJsonFeature(
                geometry = geoJsonPointGeometry(visit.longitude, visit.latitude),
                properties = properties
            )
        }

        // 1b. Point-features voor vooraf verkende afspeelpunten (los van telrondes)
        data.plannedStations.forEach { planned ->
            if (!CsvSurveyExporter.isValidNonZeroCoord(planned.latitude, planned.longitude)) return@forEach
            val properties = buildJsonObject {
                put("type", "planned_station")
                put("id", planned.id)
                put("utm_hok", planned.utmCode)
                put("kwadrant", planned.quadrant)
                put("mgrs", planned.mgrs)
                put("bron", planned.source)
                put("ter_plaatse_geverifieerd", planned.isFieldVerified)
                if (planned.gpsAccuracyMeters >= 0f) {
                    put("gps_nauwkeurigheid_m", planned.gpsAccuracyMeters.toDouble())
                } else {
                    put("gps_nauwkeurigheid_m", JsonNull)
                }
                put("verschuiving_vanaf_gps_m", planned.displacementFromGpsMeters)
            }
            features += geoJsonFeature(
                geometry = geoJsonPointGeometry(planned.longitude, planned.latitude),
                properties = properties
            )
        }

        // 2. Point-features voor elke waargenomen uil + 3. LineString-features voor richtingspijlen
        data.observations.forEach { obs ->
            if (!obs.hasCoordinates || !CsvSurveyExporter.isValidCoord(obs.latitude, obs.longitude)) return@forEach
            val nightDate = CsvSurveyExporter.resolveObservationNightDate(
                obs,
                data.fieldVisitsById,
                data.roundsById
            )
            val time = obs.observationTime.ifBlank {
                CsvSurveyExporter.formatTime(obs.observedAtMillis.takeIf { it > 0 } ?: obs.createdAtMillis)
            }
            val hasHeading = CsvSurveyExporter.hasMeaningfulHeading(obs)
            val stationUtm = obs.stationUtmCode.ifBlank { obs.utmCode }
            val hasValidObserver = obs.hasObserverCoordinates &&
                CsvSurveyExporter.isValidCoord(obs.observerLatitude, obs.observerLongitude)

            val properties = buildJsonObject {
                put("type", "observation")
                put("id", obs.id)
                put("nachtdatum", nightDate)
                put("tijdstip", time)
                put("ronde", obs.roundNumber)
                put("utm_hok", stationUtm)
                put("uil_utm_hok", obs.utmCode)
                put("kwadrant", obs.utmQuadrant)
                put("mgrs", obs.mgrs)
                put("waarneming_code", obs.observationCode)
                put("soort", obs.species)
                put("aantal", obs.individualCount.coerceAtLeast(1))
                put("waarneming_type", obs.observationType)
                put("roeptype", obs.behaviorType.ifBlank { obs.observationType })
                put("reactiefase", obs.triggerPhase)
                if (obs.responseLatencySeconds >= 0) put("latentie_sec", obs.responseLatencySeconds) else put("latentie_sec", JsonNull)
                put("simultaan", obs.simultaneous)
                put("simultaan_groep", obs.simultaneousGroupId)
                if (hasHeading) put("richting_graden", obs.headingDegrees) else put("richting_graden", JsonNull)
                if (obs.hasDistance && obs.distanceMeters.isFinite()) put("afstand_m", obs.distanceMeters) else put("afstand_m", JsonNull)
                put("richting_en_afstand", obs.directionAndDistance)
                if (hasValidObserver) put("standplaats_lat", obs.observerLatitude) else put("standplaats_lat", JsonNull)
                if (hasValidObserver) put("standplaats_lon", obs.observerLongitude) else put("standplaats_lon", JsonNull)
                put("temperatuur_c", obs.temperatureC)
                put("neerslag", obs.precipitation)
                put("bewolking", obs.cloudCover)
                put("wind", obs.wind)
                if (obs.windBeaufort >= 0) put("wind_beaufort", obs.windBeaufort) else put("wind_beaufort", JsonNull)
                put("maan", obs.moonPhase)
                put("opmerkingen", obs.notes)
            }

            features += geoJsonFeature(
                geometry = geoJsonPointGeometry(obs.longitude, obs.latitude),
                properties = properties
            )

            if (hasValidObserver) {
                val arrowProps = buildJsonObject {
                    put("type", "bearing_arrow")
                    put("observation_id", obs.id)
                    put("waarneming_code", obs.observationCode)
                    put("soort", obs.species)
                    put("nachtdatum", nightDate)
                    put("tijdstip", time)
                    put("ronde", obs.roundNumber)
                    put("utm_hok", stationUtm)
                    if (hasHeading) put("richting_graden", obs.headingDegrees) else put("richting_graden", JsonNull)
                    if (obs.hasDistance && obs.distanceMeters.isFinite()) put("afstand_m", obs.distanceMeters) else put("afstand_m", JsonNull)
                }
                features += geoJsonFeature(
                    geometry = geoJsonLineStringGeometry(
                        obs.observerLongitude,
                        obs.observerLatitude,
                        obs.longitude,
                        obs.latitude
                    ),
                    properties = arrowProps
                )
            }
        }

        // 4. Simultane koppelingen: eerst opgeslagen MST-links uit Room, met fallback voor oudere records
        val observationsById = data.observations.associateBy { it.id }
        val persistedGroupIds = HashSet<String>()

        data.simultaneousLinks
            .sortedWith(
                compareBy<SimultaneousLinkEntity>(
                    { it.simultaneousGroupId },
                    { it.fromObservationId },
                    { it.toObservationId },
                    { it.id }
                )
            )
            .forEach { link ->
                if (!CsvSurveyExporter.isValidCoord(link.fromLatitude, link.fromLongitude) ||
                    !CsvSurveyExporter.isValidCoord(link.toLatitude, link.toLongitude)
                ) {
                    return@forEach
                }
                if (link.simultaneousGroupId.isNotBlank()) {
                    persistedGroupIds += link.simultaneousGroupId
                }
                val obsA = observationsById[link.fromObservationId]
                val obsB = observationsById[link.toObservationId]
                val nightDate = obsA?.let {
                    CsvSurveyExporter.resolveObservationNightDate(it, data.fieldVisitsById, data.roundsById)
                } ?: obsB?.let {
                    CsvSurveyExporter.resolveObservationNightDate(it, data.fieldVisitsById, data.roundsById)
                }.orEmpty()
                val species = obsA?.species?.takeIf(String::isNotBlank)
                    ?: obsB?.species.orEmpty()
                val linkProps = buildJsonObject {
                    put("type", "simultaneous_link")
                    put("id", link.id)
                    put("simultaan_groep", link.simultaneousGroupId)
                    put("observation_id_a", link.fromObservationId)
                    put("waarneming_code_a", obsA?.observationCode.orEmpty())
                    put("observation_id_b", link.toObservationId)
                    put("waarneming_code_b", obsB?.observationCode.orEmpty())
                    put("nachtdatum", nightDate)
                    put("soort", species)
                    put("link_style", link.linkStyle.ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW })
                    if (link.distanceMeters.isFinite() && link.distanceMeters >= 0.0) {
                        put("afstand_m", link.distanceMeters)
                    } else {
                        put("afstand_m", JsonNull)
                    }
                }
                features += geoJsonFeature(
                    geometry = geoJsonLineStringGeometry(
                        link.fromLongitude,
                        link.fromLatitude,
                        link.toLongitude,
                        link.toLatitude
                    ),
                    properties = linkProps
                )
            }

        val fallbackSimultaneousGroups = data.observations
            .filter {
                it.hasCoordinates &&
                    CsvSurveyExporter.isValidCoord(it.latitude, it.longitude) &&
                    it.simultaneousGroupId.isNotBlank() &&
                    it.simultaneousGroupId !in persistedGroupIds
            }
            .groupBy { it.simultaneousGroupId }

        fallbackSimultaneousGroups.keys.sorted().forEach { groupId ->
            val groupMembers = fallbackSimultaneousGroups[groupId].orEmpty()
            val membersById = groupMembers.associateBy { it.id }
            val nodes = groupMembers.map { obs ->
                SimultaneousNode(obs.id, obs.latitude, obs.longitude)
            }
            val edges = SimultaneousLinkBuilder.computeNearestEdges(nodes)
            edges.forEach { edge ->
                val a = membersById[edge.fromId]
                val b = membersById[edge.toId]
                val nightDate = a?.let {
                    CsvSurveyExporter.resolveObservationNightDate(it, data.fieldVisitsById, data.roundsById)
                } ?: b?.let {
                    CsvSurveyExporter.resolveObservationNightDate(it, data.fieldVisitsById, data.roundsById)
                }.orEmpty()
                val species = a?.species?.takeIf(String::isNotBlank)
                    ?: b?.species.orEmpty()
                val linkProps = buildJsonObject {
                    put("type", "simultaneous_link")
                    put("simultaan_groep", groupId)
                    put("observation_id_a", edge.fromId)
                    put("waarneming_code_a", a?.observationCode.orEmpty())
                    put("observation_id_b", edge.toId)
                    put("waarneming_code_b", b?.observationCode.orEmpty())
                    put("nachtdatum", nightDate)
                    put("soort", species)
                    put("link_style", SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW)
                    if (edge.distanceMeters.isFinite() && edge.distanceMeters >= 0.0) {
                        put("afstand_m", edge.distanceMeters)
                    } else {
                        put("afstand_m", JsonNull)
                    }
                }
                features += geoJsonFeature(
                    geometry = geoJsonLineStringGeometry(
                        edge.fromLongitude,
                        edge.fromLatitude,
                        edge.toLongitude,
                        edge.toLatitude
                    ),
                    properties = linkProps
                )
            }
        }

        val collection = buildJsonObject {
            put("type", "FeatureCollection")
            put("features", JsonArray(features))
        }
        return prettyJson.encodeToString(JsonObject.serializer(), collection) to features.size
    }

    fun buildCoordinatorGeoJson(data: CoordinatorExportSourceData): Pair<String, Int> {
        val features = ArrayList<JsonObject>()

        // 1. Standplaatsbezoeken
        data.stationVisits.forEach { visit ->
            if (!CsvSurveyExporter.isValidNonZeroCoord(visit.latitude, visit.longitude)) return@forEach
            val properties = buildJsonObject {
                put("type", "station_visit")
                put("id", visit.id)
                put("visit_id", visit.visitId)
                put("observer_key", visit.observerKey)
                put("waarnemer_naam", visit.observerName)
                put("outcome", visit.outcome)
                put("nachtdatum", visit.nightDate)
                put("tijdstip", visit.time)
                put("survey_year", visit.surveyYear)
                put("ronde", visit.roundNumber)
                put("utm_hok", visit.utmCode)
                put("kwadrant", visit.quadrant)
                put("playback_duration_sec", visit.playbackDurationSeconds)
                put("temperatuur_c", visit.temperatureC)
                put("neerslag", visit.precipitation)
                put("bewolking", visit.cloudCover)
                put("wind", visit.wind)
                if (visit.windBeaufort >= 0) put("wind_beaufort", visit.windBeaufort) else put("wind_beaufort", JsonNull)
                put("maan", visit.moonPhase)
                put("opmerkingen", visit.notes)
            }
            features += geoJsonFeature(
                geometry = geoJsonPointGeometry(visit.longitude, visit.latitude),
                properties = properties
            )
        }

        // 2. Waarnemingen + 3. Peilingspijlen (standplaats -> uil)
        data.observations.forEach { obs ->
            if (!obs.hasCoordinates || !CsvSurveyExporter.isValidCoord(obs.latitude, obs.longitude)) return@forEach
            val stationUtm = obs.stationUtmCode.ifBlank { obs.utmCode }
            val hasValidObserver = obs.hasObserverCoordinates &&
                CsvSurveyExporter.isValidCoord(obs.observerLatitude, obs.observerLongitude)

            val properties = buildJsonObject {
                put("type", "observation")
                put("id", obs.id)
                put("observer_key", obs.observerKey)
                put("waarnemer_naam", obs.observerName)
                put("nachtdatum", obs.nightDate)
                put("tijdstip", obs.time)
                put("ronde", obs.roundNumber)
                put("utm_hok", stationUtm)
                put("uil_utm_hok", obs.utmCode)
                put("kwadrant", obs.utmQuadrant)
                put("mgrs", obs.mgrs)
                put("waarneming_code", obs.observationCode)
                put("soort", obs.species)
                put("aantal", obs.individualCount.coerceAtLeast(1))
                put("waarneming_type", obs.observationType)
                put("roeptype", obs.behaviorType.ifBlank { obs.observationType })
                put("reactiefase", obs.triggerPhase)
                if (obs.responseLatencySeconds >= 0) put("latentie_sec", obs.responseLatencySeconds) else put("latentie_sec", JsonNull)
                put("simultaan", obs.simultaneous)
                put("simultaan_groep", obs.simultaneousGroupId)
                if (obs.hasHeading) put("richting_graden", obs.headingDegrees) else put("richting_graden", JsonNull)
                if (obs.hasDistance && obs.distanceMeters.isFinite()) put("afstand_m", obs.distanceMeters) else put("afstand_m", JsonNull)
                put("richting_en_afstand", obs.directionAndDistance)
                if (hasValidObserver) put("standplaats_lat", obs.observerLatitude) else put("standplaats_lat", JsonNull)
                if (hasValidObserver) put("standplaats_lon", obs.observerLongitude) else put("standplaats_lon", JsonNull)
                put("temperatuur_c", obs.temperatureC)
                put("neerslag", obs.precipitation)
                put("bewolking", obs.cloudCover)
                put("wind", obs.wind)
                if (obs.windBeaufort >= 0) put("wind_beaufort", obs.windBeaufort) else put("wind_beaufort", JsonNull)
                put("maan", obs.moonPhase)
                put("opmerkingen", obs.notes)
            }

            features += geoJsonFeature(
                geometry = geoJsonPointGeometry(obs.longitude, obs.latitude),
                properties = properties
            )

            if (hasValidObserver) {
                val arrowProps = buildJsonObject {
                    put("type", "bearing_arrow")
                    put("observation_id", obs.id)
                    put("observer_key", obs.observerKey)
                    put("waarnemer_naam", obs.observerName)
                    put("waarneming_code", obs.observationCode)
                    put("soort", obs.species)
                    put("nachtdatum", obs.nightDate)
                    put("tijdstip", obs.time)
                    put("ronde", obs.roundNumber)
                    put("utm_hok", stationUtm)
                    if (obs.hasHeading) put("richting_graden", obs.headingDegrees) else put("richting_graden", JsonNull)
                    if (obs.hasDistance && obs.distanceMeters.isFinite()) put("afstand_m", obs.distanceMeters) else put("afstand_m", JsonNull)
                }
                features += geoJsonFeature(
                    geometry = geoJsonLineStringGeometry(
                        obs.observerLongitude,
                        obs.observerLatitude,
                        obs.longitude,
                        obs.latitude
                    ),
                    properties = arrowProps
                )
            }
        }

        // 4. Simultane koppelingen (opgeslagen links + MST-fallback per waarnemer & groep)
        val observationsById = data.observations.associateBy { it.id }
        val persistedObserverGroups = HashSet<Pair<String, String>>()

        data.simultaneousLinks
            .sortedWith(
                compareBy<UnifiedSimultaneousLinkRecord>(
                    { it.observerName },
                    { it.simultaneousGroupId },
                    { it.fromObservationId },
                    { it.toObservationId },
                    { it.id }
                )
            )
            .forEach { link ->
                if (!CsvSurveyExporter.isValidCoord(link.fromLatitude, link.fromLongitude) ||
                    !CsvSurveyExporter.isValidCoord(link.toLatitude, link.toLongitude)
                ) {
                    return@forEach
                }
                if (link.simultaneousGroupId.isNotBlank()) {
                    persistedObserverGroups += (link.observerKey to link.simultaneousGroupId)
                }
                val obsA = observationsById[link.fromObservationId]
                val obsB = observationsById[link.toObservationId]
                val nightDate = obsA?.nightDate?.ifBlank { obsB?.nightDate.orEmpty() }
                    ?: obsB?.nightDate.orEmpty()
                val species = obsA?.species?.takeIf(String::isNotBlank)
                    ?: obsB?.species.orEmpty()
                val linkProps = buildJsonObject {
                    put("type", "simultaneous_link")
                    put("id", link.id)
                    put("observer_key", link.observerKey)
                    put("waarnemer_naam", link.observerName)
                    put("simultaan_groep", link.simultaneousGroupId)
                    put("observation_id_a", link.fromObservationId)
                    put("waarneming_code_a", obsA?.observationCode.orEmpty())
                    put("observation_id_b", link.toObservationId)
                    put("waarneming_code_b", obsB?.observationCode.orEmpty())
                    put("nachtdatum", nightDate)
                    put("soort", species)
                    put("link_style", link.linkStyle.ifBlank { SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW })
                    if (link.distanceMeters.isFinite() && link.distanceMeters >= 0.0) {
                        put("afstand_m", link.distanceMeters)
                    } else {
                        put("afstand_m", JsonNull)
                    }
                }
                features += geoJsonFeature(
                    geometry = geoJsonLineStringGeometry(
                        link.fromLongitude,
                        link.fromLatitude,
                        link.toLongitude,
                        link.toLatitude
                    ),
                    properties = linkProps
                )
            }

        val fallbackGroups = data.observations
            .filter {
                it.hasCoordinates &&
                    CsvSurveyExporter.isValidCoord(it.latitude, it.longitude) &&
                    it.simultaneousGroupId.isNotBlank() &&
                    (it.observerKey to it.simultaneousGroupId) !in persistedObserverGroups
            }
            .groupBy { it.observerKey to it.simultaneousGroupId }

        fallbackGroups.entries
            .sortedWith(compareBy({ it.key.first }, { it.key.second }))
            .forEach { (key, groupMembers) ->
                val observerKey = key.first
                val groupId = key.second
                val observerName = groupMembers.firstOrNull()?.observerName.orEmpty()
                val membersById = groupMembers.associateBy { it.id }
                val nodes = groupMembers.map { obs ->
                    SimultaneousNode(obs.id, obs.latitude, obs.longitude)
                }
                val edges = SimultaneousLinkBuilder.computeNearestEdges(nodes)
                edges.forEach { edge ->
                    val a = membersById[edge.fromId]
                    val b = membersById[edge.toId]
                    val nightDate = a?.nightDate?.ifBlank { b?.nightDate.orEmpty() }
                        ?: b?.nightDate.orEmpty()
                    val species = a?.species?.takeIf(String::isNotBlank)
                        ?: b?.species.orEmpty()
                    val linkProps = buildJsonObject {
                        put("type", "simultaneous_link")
                        put("observer_key", observerKey)
                        put("waarnemer_naam", observerName)
                        put("simultaan_groep", groupId)
                        put("observation_id_a", edge.fromId)
                        put("waarneming_code_a", a?.observationCode.orEmpty())
                        put("observation_id_b", edge.toId)
                        put("waarneming_code_b", b?.observationCode.orEmpty())
                        put("nachtdatum", nightDate)
                        put("soort", species)
                        put("link_style", SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW)
                        if (edge.distanceMeters.isFinite() && edge.distanceMeters >= 0.0) {
                            put("afstand_m", edge.distanceMeters)
                        } else {
                            put("afstand_m", JsonNull)
                        }
                    }
                    features += geoJsonFeature(
                        geometry = geoJsonLineStringGeometry(
                            edge.fromLongitude,
                            edge.fromLatitude,
                            edge.toLongitude,
                            edge.toLatitude
                        ),
                        properties = linkProps
                    )
                }
            }

        val collection = buildJsonObject {
            put("type", "FeatureCollection")
            put("features", JsonArray(features))
        }
        return prettyJson.encodeToString(JsonObject.serializer(), collection) to features.size
    }

    private fun geoJsonFeature(geometry: JsonObject, properties: JsonObject): JsonObject =
        buildJsonObject {
            put("type", "Feature")
            put("geometry", geometry)
            put("properties", properties)
        }

    private fun geoJsonPointGeometry(longitude: Double, latitude: Double): JsonObject =
        buildJsonObject {
            put("type", "Point")
            put(
                "coordinates",
                buildJsonArray {
                    add(JsonPrimitive(longitude))
                    add(JsonPrimitive(latitude))
                }
            )
        }

    private fun geoJsonLineStringGeometry(
        startLon: Double,
        startLat: Double,
        endLon: Double,
        endLat: Double
    ): JsonObject = buildJsonObject {
        put("type", "LineString")
        put(
            "coordinates",
            buildJsonArray {
                add(buildJsonArray { add(JsonPrimitive(startLon)); add(JsonPrimitive(startLat)) })
                add(buildJsonArray { add(JsonPrimitive(endLon)); add(JsonPrimitive(endLat)) })
            }
        )
    }
}
