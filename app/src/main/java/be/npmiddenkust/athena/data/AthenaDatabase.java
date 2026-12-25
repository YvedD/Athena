package be.npmiddenkust.athena.data;

import androidx.room.Database;
import androidx.room.RoomDatabase;

@Database(
        entities = {
                SurveyRoundEntity.class,
                SurveyStationEntity.class,
                FieldSurveyVisitEntity.class,
                ObservationEntity.class
        },
        version = 3,
        exportSchema = false
)
public abstract class AthenaDatabase extends RoomDatabase {
    public abstract SurveyDao surveyDao();
}
