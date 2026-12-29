package be.npmiddenkust.athena.data

import android.content.Context
import be.npmiddenkust.athena.UserProfileStore
import org.json.JSONObject

/**
 * Dunne Android-facade bovenop [SurveyRoundRepository] (`:core:data`).
 */
internal object SurveyRoundStore {

    fun repository(context: Context): SurveyRoundRepository {
        val appContext = context.applicationContext ?: context
        return SurveyRoundRepository(
            database = SurveyDatabaseProvider.database(appContext),
            userProfileRepository = UserProfileStore.repository(appContext)
        )
    }

    suspend fun ensureRound(context: Context, year: Int, number: Int): SurveyRoundEntity =
        repository(context).ensureRound(year, number)

    suspend fun ensureRoundSuspend(
        context: Context,
        year: Int,
        number: Int
    ): SurveyRoundEntity {
        val appContext = context.applicationContext ?: context
        return SurveyDatabaseProvider.withDb(appContext) { db ->
            SurveyRoundRepository(
                database = db,
                userProfileRepository = UserProfileStore.repository(appContext)
            ).ensureRound(year, number)
        }
    }

    suspend fun saveFormRound(context: Context, year: Int, data: JSONObject): SurveyRoundEntity =
        repository(context).saveFormRoundJson(year, data.toString())

    fun toFormJson(
        row: SurveyRoundEntity,
        stations: List<SurveyStationEntity>? = null
    ): JSONObject = JSONObject(SurveyRoundRepository.toFormJsonString(row, stations))
}
