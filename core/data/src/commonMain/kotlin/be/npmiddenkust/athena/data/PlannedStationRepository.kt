package be.npmiddenkust.athena.data

import be.npmiddenkust.athena.UtmUtil
import kotlinx.coroutines.flow.Flow
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Resultaat van het opslaan of bijwerken van een vooraf verkend afspeelpunt.
 */
data class PlannedStationSaveResult(
    val station: PlannedStationEntity,
    val replacedExisting: Boolean,
)

/**
 * Repository voor vooraf verkende afspeelpunten ([PlannedStationEntity]).
 * Handhaaft strikt één actief afspeelpunt per `(utmCode, quadrant)` en laat ook punten
 * buiten toegewezen UTM-hokken toe (bv. gunstige standplaats aan de rand van een waterpartij).
 */
@OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)
class PlannedStationRepository(
    private val database: AthenaDatabase,
) {
    private val dao: SurveyDao
        get() = database.surveyDao()

    fun observeAll(): Flow<List<PlannedStationEntity>> = dao.observeAllPlannedStations()

    suspend fun getAll(): List<PlannedStationEntity> = dao.getAllPlannedStations()

    suspend fun findByUtmQuadrant(utmCode: String, quadrant: String): PlannedStationEntity? {
        val normUtm = StationAnchorResolver.normalizeUtm(utmCode)
        val normQuad = StationAnchorResolver.normalizeQuadrant(quadrant)
        if (normUtm.isEmpty() || normQuad.isEmpty()) return null
        return dao.findPlannedStationByUtmQuadrant(normUtm, normQuad)
    }

    /**
     * Slaat een afspeelpunt op voor het `(utmCode, quadrant)` van `(latitude, longitude)`.
     * Bestaat er al een afspeelpunt in dat kwadrant, dan wordt dit netjes bijgewerkt (of vervangen
     * wanneer [editingStationId] naar een ander kwadrant verplaatst is).
     */
    suspend fun saveOrReplace(
        latitude: Double,
        longitude: Double,
        source: String,
        gpsAccuracyMeters: Float? = null,
        displacementFromGpsMeters: Double = 0.0,
        editingStationId: String? = null,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): PlannedStationSaveResult {
        require(StationAnchorResolver.isValidNonZeroCoordinate(latitude, longitude)) {
            "Ongeldige GPS-coördinaten voor afspeelpunt."
        }
        val cell = UtmUtil.cellFor(latitude, longitude)
            ?: throw IllegalArgumentException("Het UTM-hok voor deze positie kon niet worden bepaald.")
        val normUtm = StationAnchorResolver.normalizeUtm(cell.hok)
        val normQuad = StationAnchorResolver.normalizeQuadrant(cell.kwadrant)
        require(normUtm.isNotEmpty() && normQuad.isNotEmpty()) {
            "UTM-hok of kwadrant ontbreekt voor deze positie."
        }

        val result = database.runWriteTransaction {
            val existingInTarget = dao.findPlannedStationByUtmQuadrant(normUtm, normQuad)
            val editingRecord = editingStationId
                ?.takeIf(String::isNotBlank)
                ?.let { dao.findPlannedStationById(it) }

            // Als een bestaand punt naar een ander kwadrant verplaatst werd, verwijder het oude record.
            if (editingRecord != null &&
                (editingRecord.utmCode != normUtm || editingRecord.quadrant != normQuad)
            ) {
                dao.deletePlannedStation(editingRecord.id)
            }

            val replaced = existingInTarget != null && existingInTarget.id != editingRecord?.id
            val resolvedId = existingInTarget?.id ?: editingRecord?.id ?: Uuid.random().toString()
            val resolvedCreatedAt = existingInTarget?.createdAtMillis?.takeIf { it > 0L }
                ?: editingRecord?.createdAtMillis?.takeIf { it > 0L }
                ?: nowMillis

            val entity = PlannedStationEntity(
                id = resolvedId,
                utmCode = normUtm,
                quadrant = normQuad,
                latitude = latitude,
                longitude = longitude,
                mgrs = cell.mgrs,
                source = source,
                gpsAccuracyMeters = gpsAccuracyMeters?.takeIf { it.isFinite() && it >= 0f } ?: -1f,
                displacementFromGpsMeters = displacementFromGpsMeters
                    .takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                createdAtMillis = resolvedCreatedAt,
                updatedAtMillis = nowMillis,
            )
            dao.upsertPlannedStation(entity)
            PlannedStationSaveResult(station = entity, replacedExisting = replaced)
        }

        ObservationDataEvents.notifyChanged()
        return result
    }

    suspend fun deleteById(id: String): Boolean {
        if (id.isBlank()) return false
        val deleted = database.runWriteTransaction {
            dao.deletePlannedStation(id) > 0
        }
        if (deleted) {
            ObservationDataEvents.notifyChanged()
        }
        return deleted
    }
}
