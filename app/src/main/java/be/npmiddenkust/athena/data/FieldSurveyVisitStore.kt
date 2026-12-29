package be.npmiddenkust.athena.data

import android.content.Context
import be.npmiddenkust.athena.R

/**
 * Dunne Android-facade bovenop [FieldSurveyVisitRepository], [StationVisitRepository]
 * en [ObservationBatchRepository] (`:core:data`).
 */
internal object FieldSurveyVisitStore {

    private fun fieldVisitRepo(context: Context): FieldSurveyVisitRepository =
        FieldSurveyVisitRepository(SurveyDatabaseProvider.database(context.applicationContext ?: context))

    private fun stationVisitRepo(context: Context): StationVisitRepository {
        val appContext = context.applicationContext ?: context
        val db = SurveyDatabaseProvider.database(appContext)
        return StationVisitRepository(
            database = db,
            fieldVisitRepository = FieldSurveyVisitRepository(db),
            surveyRoundRepository = SurveyRoundStore.repository(appContext)
        )
    }

    private fun observationBatchRepo(context: Context): ObservationBatchRepository {
        val appContext = context.applicationContext ?: context
        val db = SurveyDatabaseProvider.database(appContext)
        return ObservationBatchRepository(
            database = db,
            fieldVisitRepository = FieldSurveyVisitRepository(db),
            surveyRoundRepository = SurveyRoundStore.repository(appContext)
        )
    }

    suspend fun saveObservation(
        context: Context,
        year: Int,
        utmCode: String,
        surveyDate: String,
        stationLatitude: Double,
        stationLongitude: Double,
        startedAtMillis: Long,
        observation: ObservationEntity,
        linkedSimultaneousIds: List<String> = emptyList(),
        stationVisitId: String = "",
        roundNumber: Int = observation.roundNumber
    ): List<ObservationEntity> = observationBatchRepo(context).saveObservation(
        year = year,
        utmCode = utmCode,
        surveyDate = surveyDate,
        stationLatitude = stationLatitude,
        stationLongitude = stationLongitude,
        startedAtMillis = startedAtMillis,
        observation = observation,
        linkedSimultaneousIds = linkedSimultaneousIds,
        stationVisitId = stationVisitId,
        roundNumber = roundNumber
    )

    suspend fun saveSimultaneousObservationsBatch(
        context: Context,
        year: Int,
        utmCode: String,
        surveyDate: String,
        stationLatitude: Double,
        stationLongitude: Double,
        startedAtMillis: Long,
        stationVisitId: String? = null,
        observations: List<ObservationEntity>,
        roundNumber: Int = observations.firstOrNull()?.roundNumber ?: 0
    ): SavedSimultaneousBatch = observationBatchRepo(context).saveSimultaneousObservationsBatch(
        year = year,
        utmCode = utmCode,
        surveyDate = surveyDate,
        stationLatitude = stationLatitude,
        stationLongitude = stationLongitude,
        startedAtMillis = startedAtMillis,
        stationVisitId = stationVisitId,
        observations = observations,
        roundNumber = roundNumber
    )

    suspend fun updateObservation(
        context: Context,
        observation: ObservationEntity,
        linkedSimultaneousIds: List<String> = emptyList()
    ): List<ObservationEntity> = observationBatchRepo(context).updateObservation(
        observation = observation,
        linkedSimultaneousIds = linkedSimultaneousIds
    )

    suspend fun updateObservationsBatch(
        context: Context,
        observations: List<ObservationEntity>,
        updatedFieldVisit: FieldSurveyVisitEntity? = null,
        updatedStationVisits: List<StationVisitEntity> = emptyList()
    ) = observationBatchRepo(context).updateObservationsBatch(
        observations = observations,
        updatedFieldVisit = updatedFieldVisit,
        updatedStationVisits = updatedStationVisits
    )

    suspend fun deleteObservationSafely(
        context: Context,
        observationId: String
    ): Boolean = observationBatchRepo(context).deleteObservationSafely(observationId)

    suspend fun recentNightObservations(
        context: Context,
        surveyDate: String,
        excludeObservationId: String? = null
    ): List<ObservationEntity> = observationBatchRepo(context).recentNightObservations(
        surveyDate = surveyDate,
        excludeObservationId = excludeObservationId
    )

    suspend fun startStationVisit(
        context: Context,
        utmCode: String,
        quadrant: String,
        latitude: Double,
        longitude: Double,
        startedAtMillis: Long = System.currentTimeMillis(),
        surveyYear: Int = SurveyNightClock.surveyNightYear(startedAtMillis),
        surveyDate: String = SurveyNightClock.surveyNightDate(startedAtMillis)
    ): StationVisitEntity = stationVisitRepo(context).startStationVisit(
        utmCode = utmCode,
        quadrant = quadrant,
        latitude = latitude,
        longitude = longitude,
        startedAtMillis = startedAtMillis,
        surveyYear = surveyYear,
        surveyDate = surveyDate
    )

    suspend fun finalizeStationVisit(
        context: Context,
        stationVisitId: String,
        endedAtMillis: Long = System.currentTimeMillis(),
        playbackDurationSeconds: Int = 0,
        outcome: String,
        weather: WeatherSnapshot? = null,
        notes: String = "",
        roundNumber: Int? = null
    ): StationVisitEntity = stationVisitRepo(context).finalizeStationVisit(
        stationVisitId = stationVisitId,
        endedAtMillis = endedAtMillis,
        playbackDurationSeconds = playbackDurationSeconds,
        outcome = outcome,
        weather = weather,
        notes = notes,
        roundNumber = roundNumber
    )

    suspend fun deleteStationVisitIfEmpty(
        context: Context,
        stationVisitId: String
    ): Boolean = stationVisitRepo(context).deleteStationVisitIfEmpty(stationVisitId)

    suspend fun recordStationVisit(
        context: Context,
        utmCode: String,
        quadrant: String,
        latitude: Double,
        longitude: Double,
        startedAtMillis: Long,
        endedAtMillis: Long = System.currentTimeMillis(),
        playbackDurationSeconds: Int = 0,
        outcome: String,
        roundNumber: Int,
        weather: WeatherSnapshot? = null,
        notes: String = "",
        surveyYear: Int = SurveyNightClock.surveyNightYear(startedAtMillis),
        surveyDate: String = SurveyNightClock.surveyNightDate(startedAtMillis)
    ): StationVisitEntity = stationVisitRepo(context).recordStationVisit(
        utmCode = utmCode,
        quadrant = quadrant,
        latitude = latitude,
        longitude = longitude,
        startedAtMillis = startedAtMillis,
        endedAtMillis = endedAtMillis,
        playbackDurationSeconds = playbackDurationSeconds,
        outcome = outcome,
        roundNumber = roundNumber,
        weather = weather,
        notes = notes,
        surveyYear = surveyYear,
        surveyDate = surveyDate
    )

    suspend fun ensureFieldVisitInTransaction(
        dao: SurveyDao,
        year: Int,
        utmCode: String,
        surveyDate: String,
        roundNumber: Int,
        stationLatitude: Double,
        stationLongitude: Double,
        startedAtMillis: Long
    ): FieldSurveyVisitEntity {
        // Gebruikt dezelfde deterministische logica als FieldSurveyVisitRepository
        require(roundNumber in 1..3) { "Kies eerst een telronde (Ronde 1, 2 of 3)" }
        val existing = dao.findFieldSurveyVisitByRound(year, utmCode, roundNumber)
        if (existing != null) return existing
        return FieldSurveyVisitEntity().apply {
            id = java.util.UUID.randomUUID().toString()
            surveyYear = year
            this.roundNumber = roundNumber
            this.utmCode = utmCode
            this.surveyDate = surveyDate
            this.stationLatitude = stationLatitude
            this.stationLongitude = stationLongitude
            this.startedAtMillis = startedAtMillis
            createdAtMillis = System.currentTimeMillis()
        }.also { dao.insertFieldSurveyVisit(it) }
    }

    suspend fun observationCodesForDate(
        context: Context,
        utmCode: String,
        surveyDate: String
    ): List<String> = fieldVisitRepo(context).observationCodesForDate(utmCode, surveyDate)

    suspend fun existingRoundDatesForUtm(
        context: Context,
        year: Int,
        utmCode: String,
        excludeObservationId: String? = null,
        excludeStationVisitId: String? = null
    ): Map<Int, List<String>> = fieldVisitRepo(context).existingRoundDatesForUtm(
        year = year,
        utmCode = utmCode,
        excludeObservationId = excludeObservationId,
        excludeStationVisitId = excludeStationVisitId
    )

    fun formatOtherNightWarning(
        context: Context,
        utmCode: String,
        roundNumber: Int,
        currentSurveyDate: String,
        existingRoundDates: Map<Int, List<String>>
    ): String? {
        val formattedDates = FieldSurveyVisitRepository.formatOtherNightDates(
            roundNumber = roundNumber,
            utmCode = utmCode,
            currentSurveyDate = currentSurveyDate,
            existingRoundDates = existingRoundDates
        ) ?: return null
        return context.getString(
            R.string.round_other_night_warning_format,
            roundNumber,
            utmCode.trim(),
            formattedDates
        )
    }

    suspend fun resolveProtocolStart(
        context: Context,
        latitude: Double,
        longitude: Double,
        utmCode: String,
        quadrant: String
    ): StationAnchorResolver.ProtocolStartResolution = fieldVisitRepo(context).resolveProtocolStart(
        latitude = latitude,
        longitude = longitude,
        utmCode = utmCode,
        quadrant = quadrant
    )
}
