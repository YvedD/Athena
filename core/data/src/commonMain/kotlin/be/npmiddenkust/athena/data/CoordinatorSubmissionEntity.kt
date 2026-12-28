package be.npmiddenkust.athena.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "coordinator_submissions")
class CoordinatorSubmissionEntity(
    @PrimaryKey
    var observerKey: String = "",
    var dataSetId: String = "",
    var observerName: String = "",
    var observerEmail: String = "",
    var observerPhone: String = "",
    var municipality: String = "",
    var exportScope: String = SCOPE_FULL,
    var exportedAtMillis: Long = 0L,
    var importedAtMillis: Long = 0L,
    var sourceFileName: String = "",
    var assignedUtmBlocksJson: String = "[]",
    var countedUtmBlocksJson: String = "[]",
    var observationCount: Int = 0,
    var nullVisitCount: Int = 0,
) {
    companion object {
        const val SCOPE_FULL: String = "FULL"
        const val SCOPE_PARTIAL: String = "PARTIAL"
    }
}
