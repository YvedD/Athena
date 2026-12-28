package be.npmiddenkust.athena.data;

import androidx.room.Database;
import androidx.room.RoomDatabase;

@Database(
        entities = {
                SurveyRoundEntity.class,
                SurveyStationEntity.class,
                FieldSurveyVisitEntity.class,
                StationVisitEntity.class,
                ObservationEntity.class,
                SimultaneousLinkEntity.class,
                CoordinatorSubmissionEntity.class,
                CoordinatorObservationEntity.class,
                CoordinatorStationVisitEntity.class,
                CoordinatorSimultaneousLinkEntity.class
        },
        version = 7,
        exportSchema = true
)
public abstract class AthenaDatabase extends RoomDatabase {
    public abstract SurveyDao surveyDao();
    public abstract CoordinatorDao coordinatorDao();
}
