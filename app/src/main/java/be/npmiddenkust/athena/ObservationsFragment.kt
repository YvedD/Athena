package be.npmiddenkust.athena

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import be.npmiddenkust.athena.data.FieldSurveyVisitStore
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.databinding.FragmentObservationsBinding
import be.npmiddenkust.athena.databinding.ItemObservationBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ObservationsFragment : Fragment() {

    private companion object {
        const val TAG = "ObservationsFragment"
        val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }

    private enum class RecordFilterMode {
        OBSERVATIONS,
        STATION_VISITS
    }

    private sealed class RecordListItem {
        data class ObservationItem(val observation: ObservationEntity) : RecordListItem()
        data class StationVisitItem(val stationVisit: StationVisitEntity) : RecordListItem()
    }

    private var _binding: FragmentObservationsBinding? = null
    private val binding get() = _binding!!
    private lateinit var recordAdapter: RecordAdapter
    private var pendingManualExport: SurveyExportPayload? = null
    private var isExporting = false
    private var allObservations: List<ObservationEntity> = emptyList()
    private var allStationVisits: List<StationVisitEntity> = emptyList()
    private var selectedFilterMode: RecordFilterMode = RecordFilterMode.OBSERVATIONS
    private var searchQuery: String = ""
    private var lastLoadedDataVersion: Long = -1L

    private val createCsvDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(SurveyExportFormat.CSV.mimeType)) { uri ->
            savePendingManualExport(uri)
        }

    private val createGeoJsonDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(SurveyExportFormat.GEOJSON.mimeType)) { uri ->
            savePendingManualExport(uri)
        }

    private val observationManagerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && _binding != null) {
                loadRecords()
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentObservationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        recordAdapter = RecordAdapter(
            onOpenObservation = ::openObservationManager,
            onOpenStationVisit = ::openStationVisitManager,
            onDeleteObservation = ::confirmDeleteObservation,
            onDeleteStationVisit = ::confirmDeleteStationVisit
        )
        binding.observationsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = recordAdapter
        }
        binding.btnExportCsv.setOnClickListener { exportSurvey(SurveyExportFormat.CSV) }
        binding.btnExportGeojson.setOnClickListener { exportSurvey(SurveyExportFormat.GEOJSON) }
        binding.btnOpenAdministration.setOnClickListener {
            startActivity(Intent(requireContext(), AdministrationActivity::class.java))
        }
        binding.chipGroupRecordType.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            selectedFilterMode = if (checkedId == R.id.chip_filter_station_visits) {
                RecordFilterMode.STATION_VISITS
            } else {
                RecordFilterMode.OBSERVATIONS
            }
            applyFilter()
        }
        binding.etObservationsSearch.doAfterTextChanged { text ->
            searchQuery = text?.toString()?.trim().orEmpty()
            applyFilter()
        }
        loadRecords()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null && ObservationDataEvents.dataVersion.value != lastLoadedDataVersion) {
            loadRecords()
        }
    }

    private fun exportSurvey(format: SurveyExportFormat) {
        if (isExporting || _binding == null) return
        val context = context ?: return
        val appContext = context.applicationContext
        isExporting = true
        setExportButtonsEnabled(false)
        val progressMessage = when (format) {
            SurveyExportFormat.CSV -> getString(R.string.observations_exporting_csv)
            SurveyExportFormat.GEOJSON -> getString(R.string.observations_exporting_geojson)
        }
        val progress = ProgressDialogHelper.show(context, progressMessage)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                when (val result = SurveyExportManager.export(appContext, format)) {
                    SurveyExportResult.Empty -> {
                        if (_binding != null) {
                            Toast.makeText(
                                requireContext(),
                                getString(R.string.observations_export_empty),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    is SurveyExportResult.SavedToSaf -> {
                        if (_binding != null) {
                            val message = when (format) {
                                SurveyExportFormat.CSV -> getString(
                                    R.string.observations_export_csv_saved_format,
                                    result.displayPath,
                                    result.observationCount,
                                    result.nullVisitCount
                                )
                                SurveyExportFormat.GEOJSON -> getString(
                                    R.string.observations_export_geojson_saved_format,
                                    result.displayPath,
                                    result.featureCount
                                )
                            }
                            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                        }
                    }
                    is SurveyExportResult.RequiresManualDestination -> {
                        if (_binding != null) {
                            launchManualExportDestination(result.payload)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Export (${format.name}) mislukt", e)
                if (_binding != null) {
                    Toast.makeText(
                        requireContext(),
                        e.message ?: getString(R.string.observations_export_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
                isExporting = false
                if (_binding != null) {
                    setExportButtonsEnabled(true)
                }
            }
        }
    }

    private fun launchManualExportDestination(payload: SurveyExportPayload) {
        pendingManualExport = payload
        try {
            when (payload.format) {
                SurveyExportFormat.CSV -> createCsvDocumentLauncher.launch(payload.fileName)
                SurveyExportFormat.GEOJSON -> createGeoJsonDocumentLauncher.launch(payload.fileName)
            }
        } catch (_: ActivityNotFoundException) {
            pendingManualExport = null
            shareExportAsText(payload)
        }
    }

    private fun savePendingManualExport(uri: Uri?) {
        val payload = pendingManualExport
        pendingManualExport = null
        if (payload == null || uri == null || _binding == null) return
        val appContext = requireContext().applicationContext
        val progressMessage = when (payload.format) {
            SurveyExportFormat.CSV -> getString(R.string.observations_exporting_csv)
            SurveyExportFormat.GEOJSON -> getString(R.string.observations_exporting_geojson)
        }
        val progress = ProgressDialogHelper.show(requireContext(), progressMessage)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                SurveyExportManager.writeToUri(appContext, uri, payload.content)
                if (_binding != null) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.observations_export_manual_saved_format, payload.fileName),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handmatige export naar gekozen locatie mislukt", e)
                if (_binding != null) {
                    Toast.makeText(
                        requireContext(),
                        e.message ?: getString(R.string.observations_export_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
            }
        }
    }

    private fun shareExportAsText(payload: SurveyExportPayload) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = payload.format.mimeType
            putExtra(Intent.EXTRA_SUBJECT, payload.fileName)
            putExtra(Intent.EXTRA_TEXT, payload.content)
        }
        try {
            startActivity(
                Intent.createChooser(
                    shareIntent,
                    getString(R.string.observations_export_share_title)
                )
            )
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "Geen app beschikbaar om export te delen", e)
            Toast.makeText(
                requireContext(),
                getString(R.string.observations_export_failed),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun setExportButtonsEnabled(enabled: Boolean) {
        binding.btnExportCsv.isEnabled = enabled
        binding.btnExportGeojson.isEnabled = enabled
    }

    private fun loadRecords() {
        val appContext = requireContext().applicationContext
        lastLoadedDataVersion = ObservationDataEvents.dataVersion.value
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val (loadedVersion, observations, stationVisits) = SurveyDatabaseProvider.withDb(appContext) { db ->
                    val version = ObservationDataEvents.dataVersion.value
                    val dao = db.surveyDao()
                    val obs = dao.getAllObservations()
                    val visits = dao.getAllStationVisits()
                        .sortedByDescending { maxOf(it.startedAtMillis, it.createdAtMillis) }
                    Triple(version, obs, visits)
                }
                if (_binding == null) return@launch
                lastLoadedDataVersion = loadedVersion
                allObservations = observations
                allStationVisits = stationVisits
                applyFilter()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Waarnemingen en standplaatsen laden uit Room mislukt", e)
                lastLoadedDataVersion = -1L
                if (_binding != null) {
                    showMessage(getString(R.string.observations_load_failed))
                }
            }
        }
    }

    private fun applyFilter() {
        if (_binding == null) return
        val normalizedQuery = searchQuery.lowercase(Locale.ROOT)
        when (selectedFilterMode) {
            RecordFilterMode.OBSERVATIONS -> {
                val filtered = if (normalizedQuery.isEmpty()) {
                    allObservations
                } else {
                    allObservations.filter { obs -> matchesObservationQuery(obs, normalizedQuery) }
                }
                if (allObservations.isEmpty()) {
                    showMessage(getString(R.string.observations_empty))
                    return
                }
                if (filtered.isEmpty()) {
                    showMessage(getString(R.string.observations_search_empty))
                    return
                }
                showItems(filtered.map(RecordListItem::ObservationItem))
            }
            RecordFilterMode.STATION_VISITS -> {
                val context = requireContext()
                val filtered = if (normalizedQuery.isEmpty()) {
                    allStationVisits
                } else {
                    allStationVisits.filter { visit ->
                        matchesStationVisitQuery(context, visit, normalizedQuery)
                    }
                }
                if (allStationVisits.isEmpty()) {
                    showMessage(getString(R.string.observations_station_visits_empty))
                    return
                }
                if (filtered.isEmpty()) {
                    showMessage(getString(R.string.observations_search_empty))
                    return
                }
                showItems(filtered.map(RecordListItem::StationVisitItem))
            }
        }
    }

    private fun matchesObservationQuery(
        observation: ObservationEntity,
        normalizedQuery: String
    ): Boolean {
        return observation.utmCode.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            observation.stationUtmCode.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            observation.species.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            observation.notes.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            observation.observationCode.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            observation.observationType.lowercase(Locale.ROOT).contains(normalizedQuery)
    }

    private fun matchesStationVisitQuery(
        context: Context,
        visit: StationVisitEntity,
        normalizedQuery: String
    ): Boolean {
        val outcomeLabel = formatStationOutcome(context, visit.outcome)
        return visit.utmCode.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            visit.quadrant.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            visit.notes.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            visit.surveyDate.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            visit.outcome.lowercase(Locale.ROOT).contains(normalizedQuery) ||
            outcomeLabel.lowercase(Locale.ROOT).contains(normalizedQuery)
    }

    private fun showItems(items: List<RecordListItem>) {
        binding.observationsEmptyState.isVisible = false
        binding.observationsRecyclerView.isVisible = true
        recordAdapter.submitList(items)
    }

    private fun showMessage(message: String) {
        recordAdapter.submitList(emptyList())
        binding.observationsRecyclerView.isVisible = false
        binding.observationsEmptyState.text = message
        binding.observationsEmptyState.isVisible = true
    }

    /**
     * Centrale klik-handler voor het beheren van een waarneming in `ObservationManagerActivity`.
     */
    private fun openObservationManager(observation: ObservationEntity) {
        val context = context ?: return
        observationManagerLauncher.launch(
            ObservationManagerActivity.createObservationIntent(context, observation.id)
        )
    }

    /**
     * Centrale klik-handler voor het beheren van een standplaatsbezoek / nulwaarneming
     * in `ObservationManagerActivity`.
     */
    private fun openStationVisitManager(stationVisit: StationVisitEntity) {
        val context = context ?: return
        observationManagerLauncher.launch(
            ObservationManagerActivity.createStationVisitIntent(context, stationVisit.id)
        )
    }

    private fun confirmDeleteObservation(observation: ObservationEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.observation_delete_title)
            .setMessage(R.string.observation_delete_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                val progress = ProgressDialogHelper.show(
                    requireContext(),
                    getString(R.string.observation_deleting_progress)
                )
                val appContext = requireContext().applicationContext
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        SurveyDatabaseProvider.withDb(appContext) {
                            val deleted = FieldSurveyVisitStore.deleteObservationSafely(
                                appContext,
                                observation.id
                            )
                            check(deleted) { "Waarneming bestaat niet meer (${observation.id})" }
                        }
                        ProjectDataJsonStore.syncAsync(appContext)
                        ObservationDataEvents.notifyChanged()
                        if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                            loadRecords()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Waarneming verwijderen mislukt", e)
                        if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                            Toast.makeText(
                                requireContext(),
                                getString(R.string.observation_delete_failed),
                                Toast.LENGTH_LONG
                            ).show()
                            loadRecords()
                        }
                    } finally {
                        progress.dismiss()
                    }
                }
            }
            .show()
    }

    private fun confirmDeleteStationVisit(stationVisit: StationVisitEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.station_visit_delete_title)
            .setMessage(R.string.station_visit_delete_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                val progress = ProgressDialogHelper.show(
                    requireContext(),
                    getString(R.string.station_visit_deleting_progress)
                )
                val appContext = requireContext().applicationContext
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        SurveyDatabaseProvider.withDb(appContext) { db ->
                            val deleted = db.surveyDao().deleteStationVisit(stationVisit.id)
                            check(deleted == 1) { "Standplaatsbezoek bestaat niet meer (${stationVisit.id})" }
                        }
                        ProjectDataJsonStore.syncAsync(appContext)
                        ObservationDataEvents.notifyChanged()
                        if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                            loadRecords()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Standplaatsbezoek verwijderen mislukt", e)
                        if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                            Toast.makeText(
                                requireContext(),
                                getString(R.string.station_visit_delete_failed),
                                Toast.LENGTH_LONG
                            ).show()
                            loadRecords()
                        }
                    } finally {
                        progress.dismiss()
                    }
                }
            }
            .show()
    }

    override fun onDestroyView() {
        binding.observationsRecyclerView.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private fun formatStationOutcome(context: Context, outcome: String): String =
        when (outcome) {
            StationVisitEntity.OUTCOME_NO_RESPONSE ->
                context.getString(R.string.station_visit_outcome_no_response)
            StationVisitEntity.OUTCOME_OBSERVATION ->
                context.getString(R.string.station_visit_outcome_observation)
            StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL ->
                context.getString(R.string.station_visit_outcome_aborted_tawny_owl)
            StationVisitEntity.OUTCOME_ABORTED_WEATHER ->
                context.getString(R.string.station_visit_outcome_aborted_weather)
            StationVisitEntity.OUTCOME_IN_PROGRESS ->
                context.getString(R.string.station_visit_outcome_in_progress)
            else -> outcome.ifBlank {
                context.getString(R.string.station_visit_outcome_no_response)
            }
        }

    private fun formatStationVisitDetail(context: Context, visit: StationVisitEntity): String =
        buildString {
            val formattedDate = visit.surveyDate
                .takeIf(String::isNotBlank)
                ?.let { raw ->
                    runCatching { LocalDate.parse(raw).format(DATE_FORMATTER) }.getOrNull()
                }
                ?: visit.startedAtMillis.takeIf { it > 0L }?.let { millis ->
                    Instant.ofEpochMilli(millis)
                        .atZone(ZoneId.systemDefault())
                        .format(DATE_FORMATTER)
                }
                ?: context.getString(R.string.observations_unknown_date)

            val outcomeLabel = formatStationOutcome(context, visit.outcome)
            val roundLabel = if (visit.roundNumber in 1..3) {
                context.getString(R.string.round_number_format, visit.roundNumber)
            } else {
                context.getString(R.string.round_unassigned_label)
            }
            append("$formattedDate · $roundLabel · $outcomeLabel")
            if (visit.utmCode.isNotBlank()) {
                append("\n")
                append(
                    context.getString(
                        R.string.observations_utm_quadrant_format,
                        visit.utmCode,
                        visit.quadrant.ifBlank { "-" }
                    )
                )
            }
            if (visit.startedAtMillis > 0L) {
                val startTime = Instant.ofEpochMilli(visit.startedAtMillis)
                    .atZone(ZoneId.systemDefault())
                    .format(TIME_FORMATTER)
                append("\n")
                if (visit.playbackDurationSeconds > 0) {
                    append(
                        context.getString(
                            R.string.station_visit_time_playback_format,
                            startTime,
                            visit.playbackDurationSeconds
                        )
                    )
                } else {
                    append(
                        context.getString(
                            R.string.station_visit_time_only_format,
                            startTime
                        )
                    )
                }
            }
            if (visit.latitude != 0.0 || visit.longitude != 0.0) {
                append("\n")
                append(
                    context.getString(
                        R.string.station_visit_coords_format,
                        visit.latitude,
                        visit.longitude
                    )
                )
            }
            visit.notes.takeIf(String::isNotBlank)?.let { append("\n$it") }
        }

    private inner class RecordAdapter(
        private val onOpenObservation: (ObservationEntity) -> Unit,
        private val onOpenStationVisit: (StationVisitEntity) -> Unit,
        private val onDeleteObservation: (ObservationEntity) -> Unit,
        private val onDeleteStationVisit: (StationVisitEntity) -> Unit
    ) : ListAdapter<RecordListItem, RecordViewHolder>(RecordDiffCallback) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecordViewHolder {
            val itemBinding = ItemObservationBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return RecordViewHolder(
                itemBinding,
                onOpenObservation,
                onOpenStationVisit,
                onDeleteObservation,
                onDeleteStationVisit
            )
        }

        override fun onBindViewHolder(holder: RecordViewHolder, position: Int) {
            holder.bind(getItem(position))
        }
    }

    private inner class RecordViewHolder(
        private val binding: ItemObservationBinding,
        private val onOpenObservation: (ObservationEntity) -> Unit,
        private val onOpenStationVisit: (StationVisitEntity) -> Unit,
        private val onDeleteObservation: (ObservationEntity) -> Unit,
        private val onDeleteStationVisit: (StationVisitEntity) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: RecordListItem) {
            val context = binding.root.context
            when (item) {
                is RecordListItem.ObservationItem -> {
                    val observation = item.observation
                    binding.observationDetail.text = formatObservationDetail(context, observation)
                    binding.cardObservation.setOnClickListener { onOpenObservation(observation) }
                    binding.btnEditObservation.setOnClickListener { onOpenObservation(observation) }
                    binding.btnDeleteObservation.setOnClickListener { onDeleteObservation(observation) }
                }
                is RecordListItem.StationVisitItem -> {
                    val visit = item.stationVisit
                    binding.observationDetail.text = formatStationVisitDetail(context, visit)
                    binding.cardObservation.setOnClickListener { onOpenStationVisit(visit) }
                    binding.btnEditObservation.setOnClickListener { onOpenStationVisit(visit) }
                    binding.btnDeleteObservation.setOnClickListener { onDeleteStationVisit(visit) }
                }
            }
        }

        private fun formatObservationDetail(context: Context, observation: ObservationEntity): String =
            buildString {
                val date = if (observation.observedAtMillis > 0) {
                    Instant.ofEpochMilli(observation.observedAtMillis)
                        .atZone(ZoneId.systemDefault())
                        .format(DATE_FORMATTER)
                } else {
                    context.getString(R.string.observations_unknown_date)
                }
                val roundLabel = if (observation.roundNumber in 1..3) {
                    context.getString(R.string.round_number_format, observation.roundNumber)
                } else {
                    context.getString(R.string.round_unassigned_label)
                }
                append(
                    "$date · $roundLabel · [${observation.observationCode}] " +
                        "${observation.observationTime} — ${observation.observationType} · ${observation.species}"
                )
                if (observation.simultaneous) {
                    append(context.getString(R.string.observations_simultaneous_suffix))
                }
                observation.directionAndDistance.takeIf(String::isNotBlank)?.let { append("\n$it") }
                observation.notes.takeIf(String::isNotBlank)?.let { append("\n$it") }
                if (observation.hasCoordinates) {
                    append("\n")
                    append(
                        context.getString(
                            R.string.observations_utm_quadrant_format,
                            observation.utmCode,
                            observation.utmQuadrant
                        )
                    )
                } else {
                    append("\n")
                    append(context.getString(R.string.observations_no_location))
                }
            }
    }

    private object RecordDiffCallback : DiffUtil.ItemCallback<RecordListItem>() {
        override fun areItemsTheSame(oldItem: RecordListItem, newItem: RecordListItem): Boolean =
            when {
                oldItem is RecordListItem.ObservationItem && newItem is RecordListItem.ObservationItem ->
                    oldItem.observation.id == newItem.observation.id
                oldItem is RecordListItem.StationVisitItem && newItem is RecordListItem.StationVisitItem ->
                    oldItem.stationVisit.id == newItem.stationVisit.id
                else -> false
            }

        override fun areContentsTheSame(oldItem: RecordListItem, newItem: RecordListItem): Boolean =
            when {
                oldItem is RecordListItem.ObservationItem && newItem is RecordListItem.ObservationItem ->
                    areObservationsEqual(oldItem.observation, newItem.observation)
                oldItem is RecordListItem.StationVisitItem && newItem is RecordListItem.StationVisitItem ->
                    areStationVisitsEqual(oldItem.stationVisit, newItem.stationVisit)
                else -> false
            }

        private fun areObservationsEqual(oldItem: ObservationEntity, newItem: ObservationEntity): Boolean =
            oldItem.roundId == newItem.roundId &&
                oldItem.visitId == newItem.visitId &&
                oldItem.roundNumber == newItem.roundNumber &&
                oldItem.observationCode == newItem.observationCode &&
                oldItem.observationTime == newItem.observationTime &&
                oldItem.observationType == newItem.observationType &&
                oldItem.simultaneous == newItem.simultaneous &&
                oldItem.directionAndDistance == newItem.directionAndDistance &&
                oldItem.hasDistance == newItem.hasDistance &&
                oldItem.distanceMeters == newItem.distanceMeters &&
                oldItem.headingDegrees == newItem.headingDegrees &&
                oldItem.notes == newItem.notes &&
                oldItem.species == newItem.species &&
                oldItem.stationCode == newItem.stationCode &&
                oldItem.stationUtmCode == newItem.stationUtmCode &&
                oldItem.hasCoordinates == newItem.hasCoordinates &&
                oldItem.latitude == newItem.latitude &&
                oldItem.longitude == newItem.longitude &&
                oldItem.hasObserverCoordinates == newItem.hasObserverCoordinates &&
                oldItem.observerLatitude == newItem.observerLatitude &&
                oldItem.observerLongitude == newItem.observerLongitude &&
                oldItem.utmCode == newItem.utmCode &&
                oldItem.utmQuadrant == newItem.utmQuadrant &&
                oldItem.mgrs == newItem.mgrs &&
                oldItem.utmEasting == newItem.utmEasting &&
                oldItem.utmNorthing == newItem.utmNorthing &&
                oldItem.coordinateSource == newItem.coordinateSource &&
                oldItem.temperatureC == newItem.temperatureC &&
                oldItem.precipitation == newItem.precipitation &&
                oldItem.cloudCover == newItem.cloudCover &&
                oldItem.moonPhase == newItem.moonPhase &&
                oldItem.wind == newItem.wind &&
                oldItem.observedAtMillis == newItem.observedAtMillis &&
                oldItem.createdAtMillis == newItem.createdAtMillis &&
                oldItem.triggerPhase == newItem.triggerPhase &&
                oldItem.responseLatencySeconds == newItem.responseLatencySeconds &&
                oldItem.behaviorType == newItem.behaviorType &&
                oldItem.individualCount == newItem.individualCount &&
                oldItem.simultaneousGroupId == newItem.simultaneousGroupId &&
                oldItem.windBeaufort == newItem.windBeaufort &&
                oldItem.windSpeedMs == newItem.windSpeedMs

        private fun areStationVisitsEqual(oldItem: StationVisitEntity, newItem: StationVisitEntity): Boolean =
            oldItem.visitId == newItem.visitId &&
                oldItem.surveyYear == newItem.surveyYear &&
                oldItem.roundNumber == newItem.roundNumber &&
                oldItem.utmCode == newItem.utmCode &&
                oldItem.quadrant == newItem.quadrant &&
                oldItem.surveyDate == newItem.surveyDate &&
                oldItem.latitude == newItem.latitude &&
                oldItem.longitude == newItem.longitude &&
                oldItem.startedAtMillis == newItem.startedAtMillis &&
                oldItem.endedAtMillis == newItem.endedAtMillis &&
                oldItem.playbackDurationSeconds == newItem.playbackDurationSeconds &&
                oldItem.outcome == newItem.outcome &&
                oldItem.temperatureC == newItem.temperatureC &&
                oldItem.precipitation == newItem.precipitation &&
                oldItem.cloudCover == newItem.cloudCover &&
                oldItem.wind == newItem.wind &&
                oldItem.windBeaufort == newItem.windBeaufort &&
                oldItem.windSpeedMs == newItem.windSpeedMs &&
                oldItem.moonPhase == newItem.moonPhase &&
                oldItem.notes == newItem.notes &&
                oldItem.createdAtMillis == newItem.createdAtMillis
    }
}
