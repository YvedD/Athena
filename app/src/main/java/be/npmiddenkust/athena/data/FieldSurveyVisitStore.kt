package be.npmiddenkust.athena.data

import android.content.Context
import be.npmiddenkust.athena.UtmUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

internal data class FieldVisitPlan(
    val existingVisitId: String?,
    val roundNumber: Int
)

internal object FieldSurveyVisitStore {
    fun propose(
        context: Context,
        year: Int,
        utmCode: String,
        surveyDate: String
    ): FieldVisitPlan {
        require(utmCode.isNotBlank()) { "UTM-hok ontbreekt" }
        val dao = SurveyDatabaseProvider.database(context).surveyDao()
        val existing = dao.findFieldSurveyVisit(year, utmCode, surveyDate)
        if (existing != null) return FieldVisitPlan(existing.id, existing.roundNumber)

        val visits = dao.getFieldSurveyVisitsForUtm(year, utmCode)
        val legacyObservations = legacyObservationsForUtm(dao, utmCode)
        val roundsByDate = visits.associate { it.surveyDate to it.roundNumber }.toMutableMap()
        legacyObservations
            .filter { observationYear(it.observedAtMillis) == year }
            .forEach { observation ->
                roundsByDate.putIfAbsent(
                    observationDate(observation.observedAtMillis),
                    observation.roundNumber.coerceIn(1, 3)
                )
            }
        val roundNumber = FieldSurveyRoundPolicy.roundForDate(roundsByDate, surveyDate)
        check(roundNumber != null) {
            "UTM-hok $utmCode heeft al drie verschillende teldatums in $year"
        }
        return FieldVisitPlan(null, roundNumber)
    }

    fun saveObservation(
        context: Context,
        year: Int,
        utmCode: String,
        surveyDate: String,
        stationLatitude: Double,
        stationLongitude: Double,
        startedAtMillis: Long,
        observation: ObservationEntity
    ) {
        val appContext = context.applicationContext
        val database = SurveyDatabaseProvider.database(appContext)
        val dao = database.surveyDao()
        val expectedPlan = propose(appContext, year, utmCode, surveyDate)
        val assignedRound = expectedPlan.roundNumber
        val surveyRound = SurveyRoundStore.ensureRound(appContext, year, assignedRound)

        database.runInTransaction {
            val existing = dao.findFieldSurveyVisit(year, utmCode, surveyDate)
            val visits = dao.getFieldSurveyVisitsForUtm(year, utmCode)
            val visit = if (existing != null) {
                check(existing.roundNumber == assignedRound) {
                    "Ronde van UTM-hok $utmCode is ondertussen gewijzigd; probeer opnieuw"
                }
                existing
            } else {
                val transactionPlan = propose(appContext, year, utmCode, surveyDate)
                check(transactionPlan.roundNumber == assignedRound) {
                    "De ronde van UTM-hok $utmCode is ondertussen gewijzigd; probeer opnieuw"
                }
                check(visits.none { it.roundNumber == assignedRound }) {
                    "Ronde $assignedRound is al aan een andere teldatum van UTM-hok $utmCode gekoppeld"
                }
                FieldSurveyVisitEntity().apply {
                    id = UUID.randomUUID().toString()
                    surveyYear = year
                    roundNumber = assignedRound
                    this.utmCode = utmCode
                    this.surveyDate = surveyDate
                    this.stationLatitude = stationLatitude
                    this.stationLongitude = stationLongitude
                    this.startedAtMillis = startedAtMillis
                    createdAtMillis = System.currentTimeMillis()
                }.also(dao::insertFieldSurveyVisit)
            }

            observation.visitId = visit.id
            observation.roundNumber = visit.roundNumber
            observation.roundId = surveyRound.id
            val usedCodes = (
                dao.getObservationCodesForVisit(visit.id) +
                    codesForDate(dao, utmCode, surveyDate)
                ).distinct()
            if (observation.observationCode.isBlank() ||
                usedCodes.any { it.equals(observation.observationCode, ignoreCase = true) }
            ) {
                observation.observationCode = ObservationCodes.next(usedCodes)
            }
            dao.insertObservation(observation)
        }
    }

    private fun observationDate(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(timestamp))

    private fun observationYear(timestamp: Long): Int =
        java.util.Calendar.getInstance().apply { timeInMillis = timestamp }
            .get(java.util.Calendar.YEAR)

    fun observationCodesForDate(
        context: Context,
        utmCode: String,
        surveyDate: String
    ): List<String> = codesForDate(
        SurveyDatabaseProvider.database(context.applicationContext).surveyDao(),
        utmCode,
        surveyDate
    )

    private fun codesForDate(
        dao: SurveyDao,
        utmCode: String,
        surveyDate: String
    ): List<String> {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(surveyDate)
            ?: error("Ongeldige teldatum: $surveyDate")
        val start = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMillis = start.timeInMillis
        start.add(Calendar.DAY_OF_YEAR, 1)
        return legacyObservationsForUtm(dao, utmCode)
            .filter { it.observedAtMillis in startMillis until start.timeInMillis }
            .map { it.observationCode }
    }

    private fun legacyObservationsForUtm(
        dao: SurveyDao,
        utmCode: String
    ): List<ObservationEntity> = dao.getAllObservations().filter { observation ->
        val observationUtm = if (observation.hasObserverCoordinates) {
            UtmUtil.cellFor(observation.observerLatitude, observation.observerLongitude)?.hok
                ?: observation.utmCode
        } else {
            observation.utmCode
        }
        observationUtm == utmCode
    }
}
