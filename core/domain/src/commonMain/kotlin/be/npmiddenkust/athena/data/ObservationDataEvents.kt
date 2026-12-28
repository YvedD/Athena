package be.npmiddenkust.athena.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Thread-safe versieteller waarmee schermen direct detecteren dat waarnemingen,
 * standplaatsbezoeken of simultane verbindingen in de database zijn gewijzigd.
 */
object ObservationDataEvents {
    private val _dataVersion = MutableStateFlow(0L)
    val dataVersion: StateFlow<Long> = _dataVersion.asStateFlow()

    fun notifyChanged() {
        _dataVersion.update { it + 1L }
    }
}
