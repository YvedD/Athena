package be.npmiddenkust.athena

import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.FieldSurveyVisitStore
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyRoundStore
import be.npmiddenkust.athena.databinding.ActivityObservationManagerBinding
import be.npmiddenkust.athena.databinding.DialogGlassConfirmBinding
import com.google.android.material.chip.Chip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

class ObservationManagerActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "ObservationManager"
        const val EXTRA_OBSERVATION_ID = "be.npmiddenkust.athena.EXTRA_OBSERVATION_ID"
        const val EXTRA_STATION_VISIT_ID = "be.npmiddenkust.athena.EXTRA_STATION_VISIT_ID"

        private const val MAX_INDIVIDUAL_COUNT = 20
        private const val COORD_EPSILON = 1e-6
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun createObservationIntent(context: Context, observationId: String): Intent =
            Intent(context, ObservationManagerActivity::class.java)
                .putExtra(EXTRA_OBSERVATION_ID, observationId)

        fun createStationVisitIntent(context: Context, stationVisitId: String): Intent =
            Intent(context, ObservationManagerActivity::class.java)
                .putExtra(EXTRA_STATION_VISIT_ID, stationVisitId)
    }

    private enum class RecordMode {
        OBSERVATION,
        STATION_VISIT
    }

    private data class SpinnerOption(
        val code: String,
        val label: String
    ) {
        override fun toString(): String = label
    }

    private data class LoadedObservationBundle(
        val observation: ObservationEntity,
        val currentVisit: FieldSurveyVisitEntity?,
        val utmYearVisits: List<FieldSurveyVisitEntity>,
        val existingRoundDates: Map<Int, List<String>>,
        val otherRecordsInVisitCount: Int,
        val relatedOwls: List<ObservationEntity>,
        val nightCandidates: List<ObservationEntity>,
        val simultaneousGroupSize: Int
    )

    private data class LoadedStationVisitBundle(
        val stationVisit: StationVisitEntity,
        val currentVisit: FieldSurveyVisitEntity?,
        val utmYearVisits: List<FieldSurveyVisitEntity>,
        val existingRoundDates: Map<Int, List<String>>,
        val otherRecordsInVisitCount: Int
    )

    private lateinit var binding: ActivityObservationManagerBinding
    private lateinit var recordMode: RecordMode
    private var targetRecordId: String = ""

    private var loadedObservation: ObservationEntity? = null
    private var loadedStationVisit: StationVisitEntity? = null
    private var currentFieldVisit: FieldSurveyVisitEntity? = null
    private var utmYearFieldVisits: List<FieldSurveyVisitEntity> = emptyList()
    private var existingRoundDatesByRound: Map<Int, List<String>> = emptyMap()
    private var otherRecordsInVisitCount: Int = 0
    private var simultaneousGroupSize: Int = 0

    private var selectedDateTime: ZonedDateTime = ZonedDateTime.now()
    private var selectedRound: Int = 0
    private var selectedCount: Int = 1
    private var isManualOwlCoordsExpanded: Boolean = false
    private var isManualStationCoordsExpanded: Boolean = false
    private var loadedPartnersSurveyDate: String = ""
    private val simultaneousPartnerChips = mutableListOf<Pair<String, Chip>>()

    private lateinit var triggerPhaseOptions: List<SpinnerOption>
    private lateinit var stationOutcomeOptions: List<SpinnerOption>

    private var isBindingData: Boolean = false
    private var hasUnsavedChanges: Boolean = false
    private var isSavingOrDeleting: Boolean = false

    private val repositionMapLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                setResult(RESULT_OK)
                Toast.makeText(
                    this,
                    getString(R.string.obs_manager_reposition_applied_toast),
                    Toast.LENGTH_SHORT
                ).show()
                loadRecord()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityObservationManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyBackdropBlur(binding.obsManagerBlur)

        ViewCompat.setOnApplyWindowInsetsListener(binding.obsManagerForeground) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                maxOf(systemBars.bottom, ime.bottom)
            )
            insets
        }

        val observationId = intent.getStringExtra(EXTRA_OBSERVATION_ID)?.trim().orEmpty()
        val stationVisitId = intent.getStringExtra(EXTRA_STATION_VISIT_ID)?.trim().orEmpty()
        when {
            observationId.isNotBlank() -> {
                recordMode = RecordMode.OBSERVATION
                targetRecordId = observationId
            }
            stationVisitId.isNotBlank() -> {
                recordMode = RecordMode.STATION_VISIT
                targetRecordId = stationVisitId
            }
            else -> {
                Toast.makeText(this, getString(R.string.obs_manager_record_not_found), Toast.LENGTH_LONG).show()
                finish()
                return
            }
        }

        initSpinnerOptions()
        setupUiListeners()
        setupBackNavigation()
        loadRecord()
    }

    private fun initSpinnerOptions() {
        triggerPhaseOptions = listOf(
            SpinnerOption("", getString(R.string.obs_manager_trigger_none)),
            SpinnerOption(
                ProtocolSessionController.TRIGGER_PLAYBACK,
                getString(R.string.obs_editor_trigger_playback)
            ),
            SpinnerOption(
                ProtocolSessionController.TRIGGER_POST_LISTEN,
                getString(R.string.obs_editor_trigger_post_listen)
            ),
            SpinnerOption(
                ProtocolSessionController.TRIGGER_SPONTANEOUS,
                getString(R.string.obs_editor_trigger_spontaneous)
            )
        )
        binding.spinnerTriggerPhase.adapter = createGlassSpinnerAdapter(
            binding.spinnerTriggerPhase,
            triggerPhaseOptions
        )

        stationOutcomeOptions = listOf(
            SpinnerOption(
                StationVisitEntity.OUTCOME_OBSERVATION,
                getString(R.string.station_visit_outcome_observation)
            ),
            SpinnerOption(
                StationVisitEntity.OUTCOME_NO_RESPONSE,
                getString(R.string.station_visit_outcome_no_response)
            ),
            SpinnerOption(
                StationVisitEntity.OUTCOME_ABORTED_TAWNY_OWL,
                getString(R.string.station_visit_outcome_aborted_tawny_owl)
            ),
            SpinnerOption(
                StationVisitEntity.OUTCOME_ABORTED_WEATHER,
                getString(R.string.station_visit_outcome_aborted_weather)
            ),
            SpinnerOption(
                StationVisitEntity.OUTCOME_IN_PROGRESS,
                getString(R.string.station_visit_outcome_in_progress)
            )
        )
        binding.spinnerStationOutcome.adapter = createGlassSpinnerAdapter(
            binding.spinnerStationOutcome,
            stationOutcomeOptions
        )
    }

    private fun createGlassSpinnerAdapter(
        spinner: Spinner,
        options: List<SpinnerOption>
    ): ArrayAdapter<SpinnerOption> {
        val inflater = LayoutInflater.from(this)
        val selectedBg = ContextCompat.getColor(this, R.color.vt5_glass_tile_recent_bg)
        return object : ArrayAdapter<SpinnerOption>(this, R.layout.item_glass_dropdown, options) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = (convertView ?: inflater.inflate(R.layout.item_glass_dropdown, parent, false)) as TextView
                view.text = getItem(position)?.label.orEmpty()
                view.setBackgroundColor(Color.TRANSPARENT)
                return view
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = (convertView ?: inflater.inflate(R.layout.item_glass_dropdown, parent, false)) as TextView
                view.text = getItem(position)?.label.orEmpty()
                val isSelected = spinner.selectedItemPosition == position
                view.setBackgroundColor(if (isSelected) selectedBg else Color.TRANSPARENT)
                return view
            }
        }
    }

    private fun setupBackNavigation() {
        binding.btnBack.setOnClickListener { handleBackRequested() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackRequested()
            }
        })
    }

    private fun handleBackRequested() {
        if (isSavingOrDeleting) return
        if (hasUnsavedChanges) {
            showGlassConfirmDialog(
                title = getString(R.string.obs_manager_discard_title),
                message = getString(R.string.obs_manager_discard_message),
                positiveLabel = getString(R.string.obs_manager_discard_confirm),
                isDestructive = true,
                onConfirm = { finish() }
            )
        } else {
            finish()
        }
    }

    private fun setupUiListeners() {
        binding.btnPickDate.setOnClickListener { openDatePicker() }
        binding.btnPickTime.setOnClickListener { openTimePicker() }

        binding.chipGroupRound.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isBindingData) return@setOnCheckedStateChangeListener
            selectedRound = when (checkedIds.firstOrNull()) {
                R.id.chip_round_1 -> 1
                R.id.chip_round_2 -> 2
                R.id.chip_round_3 -> 3
                else -> 0
            }
            markDirty()
            updateHeaderBadge()
            updateRoundStatusUi()
        }

        binding.chipGroupSpecies.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isBindingData) return@setOnCheckedStateChangeListener
            val isOther = checkedIds.firstOrNull() == R.id.chip_species_other
            binding.tilSpeciesCustom.isVisible = isOther
            if (!isOther) {
                binding.tilSpeciesCustom.error = null
            }
            markDirty()
            updateHeaderSubtitle()
        }

        binding.btnCountMinus.setOnClickListener {
            if (selectedCount > 1) {
                updateCountUi(selectedCount - 1)
                markDirty()
            }
        }
        binding.btnCountPlus.setOnClickListener {
            if (selectedCount < MAX_INDIVIDUAL_COUNT) {
                updateCountUi(selectedCount + 1)
                markDirty()
            }
        }

        binding.chipGroupBehavior.setOnCheckedStateChangeListener { _, _ ->
            if (isBindingData) return@setOnCheckedStateChangeListener
            markDirty()
        }

        binding.spinnerTriggerPhase.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!isBindingData) markDirty()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        binding.spinnerStationOutcome.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!isBindingData) {
                    markDirty()
                    updateHeaderBadge()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        binding.switchHasTargetLocation.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingData) return@setOnCheckedChangeListener
            binding.btnToggleManualOwlCoords.isEnabled = isChecked
            binding.btnToggleManualOwlCoords.alpha = if (isChecked) 1f else 0.45f
            if (!isChecked) {
                isManualOwlCoordsExpanded = false
                binding.layoutManualOwlCoords.isVisible = false
                binding.btnToggleManualOwlCoords.setText(R.string.obs_manager_manual_coords_show)
            }
            markDirty()
            refreshLocationSummaries()
        }

        binding.btnToggleManualOwlCoords.setOnClickListener {
            isManualOwlCoordsExpanded = !isManualOwlCoordsExpanded
            binding.layoutManualOwlCoords.isVisible = isManualOwlCoordsExpanded
            binding.btnToggleManualOwlCoords.setText(
                if (isManualOwlCoordsExpanded) {
                    R.string.obs_manager_manual_coords_hide
                } else {
                    R.string.obs_manager_manual_coords_show
                }
            )
        }

        binding.btnToggleManualStationCoords.setOnClickListener {
            isManualStationCoordsExpanded = !isManualStationCoordsExpanded
            binding.layoutManualStationCoords.isVisible = isManualStationCoordsExpanded
            binding.btnToggleManualStationCoords.setText(
                if (isManualStationCoordsExpanded) {
                    R.string.obs_manager_manual_station_coords_hide
                } else {
                    R.string.obs_manager_manual_station_coords_show
                }
            )
        }

        binding.btnRepositionOwlsOnMap.setOnClickListener {
            openRepositionMap(LocationRepositionMapActivity.MODE_REPOSITION_OWLS)
        }
        binding.btnRepositionStationOnMap.setOnClickListener {
            openRepositionMap(LocationRepositionMapActivity.MODE_REPOSITION_STATION)
        }

        binding.cbSimultaneous.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingData) return@setOnCheckedChangeListener
            if (!isChecked) {
                isBindingData = true
                simultaneousPartnerChips.forEach { (_, chip) -> chip.isChecked = false }
                isBindingData = false
            }
            markDirty()
            updateHeaderBadge()
        }

        binding.btnDeleteRecord.setOnClickListener { confirmDeleteCurrentRecord() }
        binding.btnSaveRecord.setOnClickListener { saveCurrentRecord() }

        // Dirty listeners voor alle tekstvelden
        val dirtyFields = listOf(
            binding.etObservationCode,
            binding.etPlaybackDuration,
            binding.etSpeciesCustom,
            binding.etResponseLatency,
            binding.etTemperature,
            binding.etPrecipitation,
            binding.etCloudCover,
            binding.etMoonPhase,
            binding.etWind,
            binding.etWindBeaufort,
            binding.etWindSpeed,
            binding.etNotes
        )
        dirtyFields.forEach { editText ->
            editText.doAfterTextChanged {
                if (isBindingData) return@doAfterTextChanged
                markDirty()
                if (editText === binding.etObservationCode || editText === binding.etSpeciesCustom) {
                    updateHeaderSubtitle()
                }
            }
        }

        val coordFields = listOf(
            binding.etOwlLat,
            binding.etOwlLon,
            binding.etStationLat,
            binding.etStationLon
        )
        coordFields.forEach { editText ->
            editText.doAfterTextChanged {
                if (isBindingData) return@doAfterTextChanged
                markDirty()
                refreshLocationSummaries()
            }
        }
    }

    private fun markDirty() {
        hasUnsavedChanges = true
    }

    private fun loadRecord() {
        binding.obsManagerLoading.isVisible = true
        binding.obsManagerScroll.isVisible = false
        binding.btnSaveRecord.isEnabled = false
        binding.btnDeleteRecord.isEnabled = false

        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                when (recordMode) {
                    RecordMode.OBSERVATION -> {
                        val bundle = SurveyDatabaseProvider.withDb(appContext) { db ->
                            val dao = db.surveyDao()
                            val obs = dao.findObservation(targetRecordId) ?: return@withDb null
                            val visit = obs.visitId
                                ?.takeIf(String::isNotBlank)
                                ?.let { dao.findFieldSurveyVisitById(it) }
                            val refMillis = obs.observedAtMillis.takeIf { it > 0L }
                                ?: obs.createdAtMillis.takeIf { it > 0L }
                                ?: System.currentTimeMillis()
                            val surveyYear = SurveyNightClock.surveyNightYear(refMillis)
                            val surveyDate = SurveyNightClock.surveyNightDate(refMillis)
                            val utm = obs.stationUtmCode.ifBlank { obs.utmCode }
                            val yearVisits = if (utm.isNotBlank()) {
                                dao.getFieldSurveyVisitsForUtm(surveyYear, utm)
                            } else {
                                emptyList()
                            }
                            val sameVisitObs = obs.visitId
                                ?.takeIf(String::isNotBlank)
                                ?.let { dao.getObservationsForVisit(it) }
                                .orEmpty()
                            val sameVisitStations = obs.visitId
                                ?.takeIf(String::isNotBlank)
                                ?.let { dao.getStationVisitsForVisit(it) }
                                .orEmpty()
                            val otherCount = sameVisitObs.count { it.id != obs.id } + sameVisitStations.size

                            val sameGroupObs = obs.simultaneousGroupId
                                .takeIf(String::isNotBlank)
                                ?.let { dao.getObservationsInSimultaneousGroup(it) }
                                .orEmpty()
                            val related = (sameVisitObs + sameGroupObs)
                                .filter { it.id != obs.id }
                                .distinctBy { it.id }
                                .sortedWith(compareBy({ it.observationCode }, { it.createdAtMillis }))
                            val candidates = FieldSurveyVisitStore.recentNightObservations(
                                appContext,
                                surveyDate,
                                excludeObservationId = obs.id
                            )
                            val existingRoundDates = if (utm.isNotBlank()) {
                                FieldSurveyVisitStore.existingRoundDatesForUtm(
                                    context = appContext,
                                    year = surveyYear,
                                    utmCode = utm,
                                    excludeObservationId = obs.id
                                )
                            } else {
                                emptyMap()
                            }
                            LoadedObservationBundle(
                                observation = obs,
                                currentVisit = visit,
                                utmYearVisits = yearVisits,
                                existingRoundDates = existingRoundDates,
                                otherRecordsInVisitCount = otherCount,
                                relatedOwls = related,
                                nightCandidates = candidates,
                                simultaneousGroupSize = sameGroupObs.size
                            )
                        }
                        if (isFinishing || isDestroyed) return@launch
                        if (bundle == null) {
                            Toast.makeText(
                                this@ObservationManagerActivity,
                                getString(R.string.obs_manager_record_not_found),
                                Toast.LENGTH_LONG
                            ).show()
                            finish()
                            return@launch
                        }
                        bindObservationBundle(bundle)
                    }
                    RecordMode.STATION_VISIT -> {
                        val bundle = SurveyDatabaseProvider.withDb(appContext) { db ->
                            val dao = db.surveyDao()
                            val visitRecord = dao.findStationVisit(targetRecordId) ?: return@withDb null
                            val fieldVisit = visitRecord.visitId
                                ?.takeIf(String::isNotBlank)
                                ?.let { dao.findFieldSurveyVisitById(it) }
                            val yearVisits = if (visitRecord.utmCode.isNotBlank()) {
                                dao.getFieldSurveyVisitsForUtm(visitRecord.surveyYear, visitRecord.utmCode)
                            } else {
                                emptyList()
                            }
                            val sameVisitObs = visitRecord.visitId
                                ?.takeIf(String::isNotBlank)
                                ?.let { dao.getObservationsForVisit(it) }
                                .orEmpty()
                            val sameVisitStations = visitRecord.visitId
                                ?.takeIf(String::isNotBlank)
                                ?.let { dao.getStationVisitsForVisit(it) }
                                .orEmpty()
                            val otherCount = sameVisitObs.size + sameVisitStations.count { it.id != visitRecord.id }
                            val existingRoundDates = if (visitRecord.utmCode.isNotBlank()) {
                                FieldSurveyVisitStore.existingRoundDatesForUtm(
                                    context = appContext,
                                    year = visitRecord.surveyYear,
                                    utmCode = visitRecord.utmCode,
                                    excludeStationVisitId = visitRecord.id
                                )
                            } else {
                                emptyMap()
                            }
                            LoadedStationVisitBundle(
                                stationVisit = visitRecord,
                                currentVisit = fieldVisit,
                                utmYearVisits = yearVisits,
                                existingRoundDates = existingRoundDates,
                                otherRecordsInVisitCount = otherCount
                            )
                        }
                        if (isFinishing || isDestroyed) return@launch
                        if (bundle == null) {
                            Toast.makeText(
                                this@ObservationManagerActivity,
                                getString(R.string.obs_manager_record_not_found),
                                Toast.LENGTH_LONG
                            ).show()
                            finish()
                            return@launch
                        }
                        bindStationVisitBundle(bundle)
                    }
                }
                binding.obsManagerLoading.isVisible = false
                binding.obsManagerScroll.isVisible = true
                binding.btnSaveRecord.isEnabled = true
                binding.btnDeleteRecord.isEnabled = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Laden van database-record mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@ObservationManagerActivity,
                        getString(R.string.obs_manager_record_not_found),
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                }
            }
        }
    }

    private fun bindObservationBundle(bundle: LoadedObservationBundle) {
        val obs = bundle.observation
        loadedObservation = obs
        loadedStationVisit = null
        currentFieldVisit = bundle.currentVisit
        utmYearFieldVisits = bundle.utmYearVisits
        existingRoundDatesByRound = bundle.existingRoundDates
        otherRecordsInVisitCount = bundle.otherRecordsInVisitCount
        simultaneousGroupSize = bundle.simultaneousGroupSize

        isBindingData = true
        try {
            // Toon waarnemingssecties, verberg standplaatsbezoek-specifieke velden
            binding.tilObservationCode.isVisible = true
            binding.layoutStationVisitFields.isVisible = false
            binding.cardSectionSpeciesBehavior.isVisible = true
            binding.subcardOwlLocation.isVisible = true
            binding.btnRepositionOwlsOnMap.isVisible = true
            binding.cardSectionSimultaneous.isVisible = true

            // Sectie 1: Identiteit, datum/tijd, ronde
            binding.etObservationCode.setText(obs.observationCode)
            selectedDateTime = resolveInitialDateTime(
                epochMillis = obs.observedAtMillis.takeIf { it > 0L } ?: obs.createdAtMillis,
                timeFallback = obs.observationTime
            )
            updateDateTimeButtons()
            selectedRound = obs.roundNumber.takeIf { it in 1..3 } ?: 0
            checkRoundChip(selectedRound)

            // Sectie 2: Soort, aantal, gedrag, reactiefase, latentietijd
            bindSpeciesSelection(obs.species)
            updateCountUi(obs.individualCount.coerceIn(1, MAX_INDIVIDUAL_COUNT))
            bindBehaviorSelection(obs.behaviorType, obs.observationType)
            val savedTrigger = obs.triggerPhase.trim()
            if (savedTrigger.isNotBlank() &&
                triggerPhaseOptions.none { it.code.equals(savedTrigger, ignoreCase = true) }
            ) {
                val legacyLabel = when (savedTrigger.uppercase(Locale.ROOT)) {
                    ProtocolSessionController.TRIGGER_SESSION_1 ->
                        getString(R.string.obs_editor_trigger_session_1)
                    ProtocolSessionController.TRIGGER_INTERVAL_1 ->
                        getString(R.string.obs_editor_trigger_interval_1)
                    ProtocolSessionController.TRIGGER_SESSION_2 ->
                        getString(R.string.obs_editor_trigger_session_2)
                    ProtocolSessionController.TRIGGER_INTERVAL_2 ->
                        getString(R.string.obs_editor_trigger_interval_2)
                    ProtocolSessionController.TRIGGER_SESSION_3 ->
                        getString(R.string.obs_editor_trigger_session_3)
                    else -> savedTrigger
                }
                triggerPhaseOptions = triggerPhaseOptions + SpinnerOption(savedTrigger, legacyLabel)
                binding.spinnerTriggerPhase.adapter = createGlassSpinnerAdapter(
                    binding.spinnerTriggerPhase,
                    triggerPhaseOptions
                )
            }
            val triggerIdx = triggerPhaseOptions.indexOfFirst {
                it.code.equals(savedTrigger, ignoreCase = true)
            }.takeIf { it >= 0 } ?: 0
            binding.spinnerTriggerPhase.setSelection(triggerIdx, false)
            binding.etResponseLatency.setText(
                if (obs.responseLatencySeconds >= 0) obs.responseLatencySeconds.toString() else ""
            )

            // Sectie 3: Locaties & overige roepende exemplaren
            binding.switchHasTargetLocation.isChecked = obs.hasCoordinates
            binding.btnToggleManualOwlCoords.isEnabled = obs.hasCoordinates
            binding.btnToggleManualOwlCoords.alpha = if (obs.hasCoordinates) 1f else 0.45f
            if (obs.hasCoordinates) {
                binding.etOwlLat.setText(String.format(Locale.US, "%.6f", obs.latitude))
                binding.etOwlLon.setText(String.format(Locale.US, "%.6f", obs.longitude))
            } else {
                binding.etOwlLat.setText("")
                binding.etOwlLon.setText("")
            }
            if (obs.hasObserverCoordinates) {
                binding.etStationLat.setText(String.format(Locale.US, "%.6f", obs.observerLatitude))
                binding.etStationLon.setText(String.format(Locale.US, "%.6f", obs.observerLongitude))
            } else {
                binding.etStationLat.setText("")
                binding.etStationLon.setText("")
            }
            bindRelatedOwls(bundle.relatedOwls)
            refreshLocationSummaries()

            // Sectie 4: Simultane waarnemingen
            loadedPartnersSurveyDate = SurveyNightClock.surveyNightDate(selectedDateTime.toInstant().toEpochMilli())
            val preCheckedIds = if (obs.simultaneousGroupId.isNotBlank()) {
                bundle.nightCandidates
                    .filter { it.simultaneousGroupId == obs.simultaneousGroupId }
                    .mapTo(HashSet()) { it.id }
            } else {
                emptySet()
            }
            bindSimultaneousPartners(bundle.nightCandidates, preCheckedIds)
            binding.cbSimultaneous.isChecked = obs.simultaneous || preCheckedIds.isNotEmpty()

            // Sectie 5: Weer & opmerkingen
            binding.etTemperature.setText(obs.temperatureC)
            binding.etPrecipitation.setText(obs.precipitation)
            binding.etCloudCover.setText(obs.cloudCover)
            binding.etMoonPhase.setText(obs.moonPhase)
            binding.etWind.setText(obs.wind)
            binding.etWindBeaufort.setText(
                if (obs.windBeaufort in 0..12) obs.windBeaufort.toString() else ""
            )
            binding.etWindSpeed.setText(
                if (obs.windSpeedMs >= 0.0) String.format(Locale.US, "%.1f", obs.windSpeedMs) else ""
            )
            binding.etNotes.setText(obs.notes)

            updateHeaderSubtitle()
            updateHeaderBadge()
            updateRoundStatusUi()
            hasUnsavedChanges = false
        } finally {
            isBindingData = false
        }
    }

    private fun bindStationVisitBundle(bundle: LoadedStationVisitBundle) {
        val visit = bundle.stationVisit
        loadedObservation = null
        loadedStationVisit = visit
        currentFieldVisit = bundle.currentVisit
        utmYearFieldVisits = bundle.utmYearVisits
        existingRoundDatesByRound = bundle.existingRoundDates
        otherRecordsInVisitCount = bundle.otherRecordsInVisitCount
        simultaneousGroupSize = 0

        isBindingData = true
        try {
            // Verberg waarnemingsspecifieke secties, toon standplaatsbezoek-velden
            binding.tilObservationCode.isVisible = false
            binding.layoutStationVisitFields.isVisible = true
            binding.cardSectionSpeciesBehavior.isVisible = false
            binding.subcardOwlLocation.isVisible = false
            binding.layoutRelatedOwls.isVisible = false
            binding.btnRepositionOwlsOnMap.isVisible = false
            binding.cardSectionSimultaneous.isVisible = false

            // Sectie 1: Uitkomst, afspeelduur, datum/tijd, ronde
            val outcomeIdx = stationOutcomeOptions.indexOfFirst {
                it.code.equals(visit.outcome.trim(), ignoreCase = true)
            }.takeIf { it >= 0 } ?: 1
            binding.spinnerStationOutcome.setSelection(outcomeIdx, false)
            binding.etPlaybackDuration.setText(
                if (visit.playbackDurationSeconds > 0) visit.playbackDurationSeconds.toString() else ""
            )
            selectedDateTime = resolveInitialDateTime(
                epochMillis = visit.startedAtMillis.takeIf { it > 0L } ?: visit.createdAtMillis,
                timeFallback = ""
            )
            updateDateTimeButtons()
            selectedRound = visit.roundNumber.takeIf { it in 1..3 } ?: 0
            checkRoundChip(selectedRound)

            // Sectie 3: Standplaats-locatie
            if (visit.latitude != 0.0 || visit.longitude != 0.0) {
                binding.etStationLat.setText(String.format(Locale.US, "%.6f", visit.latitude))
                binding.etStationLon.setText(String.format(Locale.US, "%.6f", visit.longitude))
            } else {
                binding.etStationLat.setText("")
                binding.etStationLon.setText("")
            }
            refreshLocationSummaries()

            // Sectie 5: Weer & opmerkingen
            binding.etTemperature.setText(visit.temperatureC)
            binding.etPrecipitation.setText(visit.precipitation)
            binding.etCloudCover.setText(visit.cloudCover)
            binding.etMoonPhase.setText(visit.moonPhase)
            binding.etWind.setText(visit.wind)
            binding.etWindBeaufort.setText(
                if (visit.windBeaufort in 0..12) visit.windBeaufort.toString() else ""
            )
            binding.etWindSpeed.setText(
                if (visit.windSpeedMs >= 0.0) String.format(Locale.US, "%.1f", visit.windSpeedMs) else ""
            )
            binding.etNotes.setText(visit.notes)

            updateHeaderSubtitle()
            updateHeaderBadge()
            updateRoundStatusUi()
            hasUnsavedChanges = false
        } finally {
            isBindingData = false
        }
    }

    private fun resolveInitialDateTime(epochMillis: Long, timeFallback: String): ZonedDateTime {
        val zone = ZoneId.systemDefault()
        val baseMillis = epochMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        var zdt = Instant.ofEpochMilli(baseMillis).atZone(zone).withSecond(0).withNano(0)
        if (epochMillis <= 0L && timeFallback.matches(Regex("\\d{1,2}:\\d{2}"))) {
            val parts = timeFallback.split(":")
            val hour = parts[0].toIntOrNull()?.coerceIn(0, 23) ?: zdt.hour
            val minute = parts[1].toIntOrNull()?.coerceIn(0, 59) ?: zdt.minute
            zdt = zdt.withHour(hour).withMinute(minute)
        }
        return zdt
    }

    private fun checkRoundChip(round: Int) {
        when (round) {
            1 -> binding.chipGroupRound.check(R.id.chip_round_1)
            2 -> binding.chipGroupRound.check(R.id.chip_round_2)
            3 -> binding.chipGroupRound.check(R.id.chip_round_3)
            else -> binding.chipGroupRound.clearCheck()
        }
    }

    private fun bindSpeciesSelection(rawSpecies: String) {
        val species = rawSpecies.trim().ifBlank { getString(R.string.obs_editor_species_little_owl) }
        val chipId = when {
            species.equals(getString(R.string.obs_editor_species_little_owl), ignoreCase = true) ->
                R.id.chip_species_little_owl
            species.equals(getString(R.string.obs_editor_species_tawny_owl), ignoreCase = true) ->
                R.id.chip_species_tawny_owl
            species.equals(getString(R.string.obs_editor_species_barn_owl), ignoreCase = true) ->
                R.id.chip_species_barn_owl
            species.equals(getString(R.string.obs_editor_species_long_eared_owl), ignoreCase = true) ->
                R.id.chip_species_long_eared_owl
            species.equals(getString(R.string.obs_editor_species_short_eared_owl), ignoreCase = true) ->
                R.id.chip_species_short_eared_owl
            else -> R.id.chip_species_other
        }
        binding.chipGroupSpecies.check(chipId)
        val isOther = chipId == R.id.chip_species_other
        binding.tilSpeciesCustom.isVisible = isOther
        binding.etSpeciesCustom.setText(if (isOther) species else "")
    }

    private fun bindBehaviorSelection(behaviorType: String, observationType: String) {
        val chipId = when {
            behaviorType.equals(ObservationEditorDialog.BEHAVIOR_DUET_PAIR, ignoreCase = true) ->
                R.id.chip_behavior_duet
            behaviorType.equals(ObservationEditorDialog.BEHAVIOR_ALARM_CONTACT, ignoreCase = true) ->
                R.id.chip_behavior_alarm
            behaviorType.equals(ObservationEditorDialog.BEHAVIOR_SIGHT, ignoreCase = true) ||
                (behaviorType.isBlank() && observationType.equals("Zicht", ignoreCase = true)) ->
                R.id.chip_behavior_sight
            else -> R.id.chip_behavior_territorial
        }
        binding.chipGroupBehavior.check(chipId)
    }

    private fun updateCountUi(count: Int) {
        selectedCount = count.coerceIn(1, MAX_INDIVIDUAL_COUNT)
        binding.tvCountValue.text = selectedCount.toString()
        binding.btnCountMinus.isEnabled = selectedCount > 1
        binding.btnCountMinus.alpha = if (selectedCount > 1) 1f else 0.45f
        binding.btnCountPlus.isEnabled = selectedCount < MAX_INDIVIDUAL_COUNT
        binding.btnCountPlus.alpha = if (selectedCount < MAX_INDIVIDUAL_COUNT) 1f else 0.45f
    }

    private fun bindRelatedOwls(related: List<ObservationEntity>) {
        binding.chipGroupRelatedOwls.removeAllViews()
        if (related.isEmpty()) {
            binding.layoutRelatedOwls.isVisible = false
            return
        }
        binding.layoutRelatedOwls.isVisible = true
        val inflater = LayoutInflater.from(this)
        val minHeightPx = (44 * resources.displayMetrics.density).toInt()
        related.forEach { other ->
            val chip = (inflater.inflate(R.layout.view_chip, binding.chipGroupRelatedOwls, false) as Chip).apply {
                id = View.generateViewId()
                text = getString(
                    R.string.obs_manager_related_owl_chip_format,
                    other.observationCode.ifBlank { "?" },
                    other.species.ifBlank { getString(R.string.species_little_owl) }
                )
                isCheckable = false
                isClickable = false
                chipMinHeight = minHeightPx.toFloat()
                minHeight = minHeightPx
            }
            binding.chipGroupRelatedOwls.addView(chip)
        }
    }

    private fun bindSimultaneousPartners(
        candidates: List<ObservationEntity>,
        preCheckedIds: Set<String>
    ) {
        binding.chipGroupSimultaneousPartners.removeAllViews()
        simultaneousPartnerChips.clear()
        if (candidates.isEmpty()) {
            binding.tvSimultaneousPartnersHint.setText(R.string.obs_manager_simultaneous_hint_empty)
            binding.chipGroupSimultaneousPartners.isVisible = false
            return
        }
        binding.tvSimultaneousPartnersHint.setText(R.string.obs_manager_simultaneous_hint_available)
        binding.chipGroupSimultaneousPartners.isVisible = true
        val inflater = LayoutInflater.from(this)
        val minHeightPx = (44 * resources.displayMetrics.density).toInt()
        candidates.forEach { partner ->
            val timeText = partner.observationTime.ifBlank {
                partner.observedAtMillis.takeIf { it > 0L }?.let { millis ->
                    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(TIME_FORMATTER)
                } ?: "--:--"
            }
            val chip = (inflater.inflate(R.layout.view_chip, binding.chipGroupSimultaneousPartners, false) as Chip).apply {
                id = View.generateViewId()
                text = getString(
                    R.string.obs_manager_simultaneous_partner_chip_format,
                    partner.observationCode.ifBlank { "?" },
                    partner.species.ifBlank { getString(R.string.species_little_owl) },
                    timeText
                )
                isCheckable = true
                isChecked = partner.id in preCheckedIds
                chipMinHeight = minHeightPx.toFloat()
                minHeight = minHeightPx
                setOnCheckedChangeListener { _, checked ->
                    if (isBindingData) return@setOnCheckedChangeListener
                    if (checked && !binding.cbSimultaneous.isChecked) {
                        isBindingData = true
                        binding.cbSimultaneous.isChecked = true
                        isBindingData = false
                    }
                    markDirty()
                    updateHeaderBadge()
                }
            }
            binding.chipGroupSimultaneousPartners.addView(chip)
            simultaneousPartnerChips += partner.id to chip
        }
    }

    private fun openDatePicker() {
        DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                val newDate = LocalDate.of(year, month + 1, dayOfMonth)
                selectedDateTime = ZonedDateTime.of(
                    newDate,
                    selectedDateTime.toLocalTime(),
                    ZoneId.systemDefault()
                )
                updateDateTimeButtons()
                markDirty()
                refreshNightContextIfNeeded()
            },
            selectedDateTime.year,
            selectedDateTime.monthValue - 1,
            selectedDateTime.dayOfMonth
        ).show()
    }

    private fun openTimePicker() {
        TimePickerDialog(
            this,
            { _, hourOfDay, minute ->
                selectedDateTime = ZonedDateTime.of(
                    selectedDateTime.toLocalDate(),
                    LocalTime.of(hourOfDay, minute),
                    ZoneId.systemDefault()
                )
                updateDateTimeButtons()
                markDirty()
                refreshNightContextIfNeeded()
            },
            selectedDateTime.hour,
            selectedDateTime.minute,
            true
        ).show()
    }

    private fun updateDateTimeButtons() {
        binding.btnPickDate.text = getString(
            R.string.obs_manager_date_button_format,
            selectedDateTime.format(DATE_FORMATTER)
        )
        binding.btnPickTime.text = getString(
            R.string.obs_manager_time_button_format,
            selectedDateTime.format(TIME_FORMATTER)
        )
    }

    private fun refreshNightContextIfNeeded() {
        val epochMillis = selectedDateTime.toInstant().toEpochMilli()
        val newSurveyDate = SurveyNightClock.surveyNightDate(epochMillis)
        val newSurveyYear = SurveyNightClock.surveyNightYear(epochMillis)
        val utm = activeUtmCode()
        val appContext = applicationContext

        if (recordMode == RecordMode.OBSERVATION && newSurveyDate != loadedPartnersSurveyDate) {
            val currentlyCheckedIds = simultaneousPartnerChips
                .filter { (_, chip) -> chip.isChecked }
                .mapTo(HashSet()) { it.first }
            val obsId = loadedObservation?.id ?: return
            lifecycleScope.launch {
                try {
                    val (candidates, yearVisits, roundDates) = SurveyDatabaseProvider.withDb(appContext) { db ->
                        val c = FieldSurveyVisitStore.recentNightObservations(
                            appContext,
                            newSurveyDate,
                            excludeObservationId = obsId
                        )
                        val visits = if (utm.isNotBlank()) {
                            db.surveyDao().getFieldSurveyVisitsForUtm(newSurveyYear, utm)
                        } else {
                            emptyList()
                        }
                        val dates = if (utm.isNotBlank()) {
                            FieldSurveyVisitStore.existingRoundDatesForUtm(
                                context = appContext,
                                year = newSurveyYear,
                                utmCode = utm,
                                excludeObservationId = obsId
                            )
                        } else {
                            emptyMap()
                        }
                        Triple(c, visits, dates)
                    }
                    if (isFinishing || isDestroyed) return@launch
                    loadedPartnersSurveyDate = newSurveyDate
                    utmYearFieldVisits = yearVisits
                    existingRoundDatesByRound = roundDates
                    isBindingData = true
                    bindSimultaneousPartners(candidates, currentlyCheckedIds)
                    isBindingData = false
                    updateRoundStatusUi()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Kon nachtwaarnemingen voor nieuwe datum niet herladen", e)
                }
            }
        } else if (utm.isNotBlank()) {
            val excludeObsId = loadedObservation?.id
            val excludeStationId = loadedStationVisit?.id
            lifecycleScope.launch {
                try {
                    val (yearVisits, roundDates) = SurveyDatabaseProvider.withDb(appContext) { db ->
                        val visits = db.surveyDao().getFieldSurveyVisitsForUtm(newSurveyYear, utm)
                        val dates = FieldSurveyVisitStore.existingRoundDatesForUtm(
                            context = appContext,
                            year = newSurveyYear,
                            utmCode = utm,
                            excludeObservationId = excludeObsId,
                            excludeStationVisitId = excludeStationId
                        )
                        visits to dates
                    }
                    if (isFinishing || isDestroyed) return@launch
                    utmYearFieldVisits = yearVisits
                    existingRoundDatesByRound = roundDates
                    updateRoundStatusUi()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun activeUtmCode(): String = when (recordMode) {
        RecordMode.OBSERVATION -> {
            val stationLat = parseCoordinate(binding.etStationLat.text?.toString())
            val stationLon = parseCoordinate(binding.etStationLon.text?.toString())
            val stationCell = if (stationLat != null && stationLon != null &&
                ObservationGeometryHelper.isValidCoordinate(stationLat, stationLon)
            ) {
                UtmUtil.cellFor(stationLat, stationLon)
            } else {
                null
            }
            stationCell?.hok
                ?: loadedObservation?.stationUtmCode?.takeIf(String::isNotBlank)
                ?: loadedObservation?.utmCode.orEmpty()
        }
        RecordMode.STATION_VISIT -> {
            val stationLat = parseCoordinate(binding.etStationLat.text?.toString())
            val stationLon = parseCoordinate(binding.etStationLon.text?.toString())
            val stationCell = if (stationLat != null && stationLon != null &&
                ObservationGeometryHelper.isValidCoordinate(stationLat, stationLon)
            ) {
                UtmUtil.cellFor(stationLat, stationLon)
            } else {
                null
            }
            stationCell?.hok ?: loadedStationVisit?.utmCode.orEmpty()
        }
    }

    private fun updateRoundStatusUi() {
        if (selectedRound in 1..3) {
            binding.ivRoundStatus.setImageResource(R.drawable.ic_round_status_ok)
            binding.ivRoundStatus.contentDescription = getString(R.string.round_status_ok_desc)
            binding.tvRoundStatusHint.text = getString(R.string.round_status_selected_hint_format, selectedRound)
            binding.tvRoundStatusHint.setTextColor(ContextCompat.getColor(this, R.color.vt5_green))
            val currentSurveyDate = SurveyNightClock.surveyNightDate(selectedDateTime.toInstant().toEpochMilli())
            val warning = FieldSurveyVisitStore.formatOtherNightWarning(
                context = this,
                utmCode = activeUtmCode(),
                roundNumber = selectedRound,
                currentSurveyDate = currentSurveyDate,
                existingRoundDates = existingRoundDatesByRound
            )
            if (warning != null) {
                binding.tvRoundProtocolWarning.text = warning
                binding.tvRoundProtocolWarning.isVisible = true
            } else {
                binding.tvRoundProtocolWarning.isVisible = false
            }
        } else {
            binding.ivRoundStatus.setImageResource(R.drawable.ic_round_status_missing)
            binding.ivRoundStatus.contentDescription = getString(R.string.round_status_missing_desc)
            binding.tvRoundStatusHint.text = getString(R.string.round_status_missing_hint)
            binding.tvRoundStatusHint.setTextColor(ContextCompat.getColor(this, R.color.vt5_red))
            binding.tvRoundProtocolWarning.isVisible = false
        }
    }

    private fun validateRoundSelected(): Boolean {
        if (selectedRound in 1..3) return true
        updateRoundStatusUi()
        binding.tvRoundStatusHint.text = getString(R.string.round_required_error)
        binding.tvRoundStatusHint.setTextColor(ContextCompat.getColor(this, R.color.vt5_red))
        binding.obsManagerScroll.post {
            binding.obsManagerScroll.smoothScrollTo(0, 0)
        }
        Toast.makeText(this, getString(R.string.round_required_error), Toast.LENGTH_SHORT).show()
        return false
    }

    private fun updateHeaderSubtitle() {
        binding.tvHeaderSubtitle.text = when (recordMode) {
            RecordMode.OBSERVATION -> {
                val code = binding.etObservationCode.text?.toString()?.trim()
                    .orEmpty()
                    .ifBlank { loadedObservation?.observationCode.orEmpty().ifBlank { "?" } }
                val species = resolveSelectedSpecies().ifBlank { getString(R.string.species_little_owl) }
                getString(R.string.obs_manager_subtitle_obs_format, code, species)
            }
            RecordMode.STATION_VISIT -> {
                val utm = activeUtmCode()
                if (utm.isNotBlank()) {
                    getString(R.string.obs_manager_subtitle_station_format, utm)
                } else {
                    getString(R.string.obs_manager_subtitle_station_no_utm)
                }
            }
        }
    }

    private fun updateHeaderBadge() {
        binding.tvHeaderStatusBadge.text = when (recordMode) {
            RecordMode.OBSERVATION -> {
                if (binding.cbSimultaneous.isChecked) {
                    getString(R.string.observation_simultaneous_short)
                } else if (selectedRound in 1..3) {
                    getString(R.string.obs_manager_badge_round_format, selectedRound)
                } else {
                    getString(R.string.obs_manager_badge_no_round)
                }
            }
            RecordMode.STATION_VISIT -> {
                getString(R.string.obs_manager_badge_station_visit)
            }
        }
    }

    private fun refreshLocationSummaries() {
        val stationLat = parseCoordinate(binding.etStationLat.text?.toString())
        val stationLon = parseCoordinate(binding.etStationLon.text?.toString())
        val validStation = stationLat != null && stationLon != null &&
            ObservationGeometryHelper.isValidCoordinate(stationLat, stationLon)
        val stationCell = if (validStation) UtmUtil.cellFor(stationLat!!, stationLon!!) else null

        if (recordMode == RecordMode.OBSERVATION) {
            val obs = loadedObservation
            val hasTarget = binding.switchHasTargetLocation.isChecked
            val owlLat = parseCoordinate(binding.etOwlLat.text?.toString())
            val owlLon = parseCoordinate(binding.etOwlLon.text?.toString())
            val validOwl = hasTarget && owlLat != null && owlLon != null &&
                ObservationGeometryHelper.isValidCoordinate(owlLat, owlLon)

            binding.tvOwlLocationSummary.text = if (!hasTarget) {
                getString(R.string.obs_manager_no_target_location)
            } else if (validOwl) {
                val cell = UtmUtil.cellFor(owlLat!!, owlLon!!)
                val utmCode = cell?.hok ?: obs?.utmCode.orEmpty()
                val quadrant = cell?.kwadrant ?: obs?.utmQuadrant.orEmpty()
                val mgrs = cell?.mgrs ?: obs?.mgrs.orEmpty()

                val bearingAndDistance = if (validStation) {
                    val temp = ObservationEntity().apply {
                        hasObserverCoordinates = true
                        observerLatitude = stationLat!!
                        observerLongitude = stationLon!!
                    }
                    ObservationGeometryHelper.applyTargetLocation(temp, owlLat, owlLon)
                    temp.directionAndDistance
                } else {
                    obs?.directionAndDistance.orEmpty()
                }

                buildString {
                    append(getString(R.string.obs_manager_coords_line_format, owlLat, owlLon))
                    if (utmCode.isNotBlank()) {
                        append("\n")
                        append(
                            getString(
                                R.string.obs_manager_utm_quadrant_line_format,
                                utmCode,
                                quadrant.ifBlank { "-" }
                            )
                        )
                    }
                    if (mgrs.isNotBlank()) {
                        append("\n")
                        append(getString(R.string.obs_manager_mgrs_line_format, mgrs))
                    }
                    if (bearingAndDistance.isNotBlank()) {
                        append("\n")
                        append(getString(R.string.obs_manager_bearing_distance_line_format, bearingAndDistance))
                    }
                }
            } else {
                getString(R.string.obs_editor_invalid_coordinates)
            }

            binding.tvStationLocationSummary.text = if (validStation) {
                val stationUtm = stationCell?.hok ?: obs?.stationUtmCode.orEmpty()
                buildString {
                    append(getString(R.string.obs_manager_coords_line_format, stationLat!!, stationLon!!))
                    if (stationUtm.isNotBlank()) {
                        append("\n")
                        append(getString(R.string.obs_manager_utm_only_line_format, stationUtm))
                    }
                }
            } else {
                val utmFallback = obs?.stationUtmCode.orEmpty()
                if (utmFallback.isNotBlank()) {
                    getString(R.string.obs_manager_station_utm_only_format, utmFallback)
                } else {
                    getString(R.string.obs_manager_no_station_location)
                }
            }
        } else {
            val visit = loadedStationVisit
            binding.tvStationLocationSummary.text = if (validStation) {
                val stationUtm = stationCell?.hok ?: visit?.utmCode.orEmpty()
                val stationQuad = stationCell?.kwadrant ?: visit?.quadrant.orEmpty()
                buildString {
                    append(getString(R.string.obs_manager_coords_line_format, stationLat!!, stationLon!!))
                    if (stationUtm.isNotBlank()) {
                        append("\n")
                        append(
                            getString(
                                R.string.obs_manager_utm_quadrant_line_format,
                                stationUtm,
                                stationQuad.ifBlank { "-" }
                            )
                        )
                    }
                }
            } else {
                val utmFallback = visit?.utmCode.orEmpty()
                if (utmFallback.isNotBlank()) {
                    getString(R.string.obs_manager_station_utm_only_format, utmFallback)
                } else {
                    getString(R.string.obs_manager_no_station_location)
                }
            }
            updateHeaderSubtitle()
        }
    }

    private fun resolveSelectedSpecies(): String = when (binding.chipGroupSpecies.checkedChipId) {
        R.id.chip_species_little_owl -> getString(R.string.obs_editor_species_little_owl)
        R.id.chip_species_tawny_owl -> getString(R.string.obs_editor_species_tawny_owl)
        R.id.chip_species_barn_owl -> getString(R.string.obs_editor_species_barn_owl)
        R.id.chip_species_long_eared_owl -> getString(R.string.obs_editor_species_long_eared_owl)
        R.id.chip_species_short_eared_owl -> getString(R.string.obs_editor_species_short_eared_owl)
        R.id.chip_species_other -> binding.etSpeciesCustom.text?.toString()?.trim().orEmpty()
        else -> getString(R.string.obs_editor_species_little_owl)
    }

    private fun resolveSelectedBehavior(): Pair<String, String> = when (binding.chipGroupBehavior.checkedChipId) {
        R.id.chip_behavior_duet -> ObservationEditorDialog.BEHAVIOR_DUET_PAIR to "Roepend"
        R.id.chip_behavior_alarm -> ObservationEditorDialog.BEHAVIOR_ALARM_CONTACT to "Roepend"
        R.id.chip_behavior_sight -> ObservationEditorDialog.BEHAVIOR_SIGHT to "Zicht"
        else -> ObservationEditorDialog.BEHAVIOR_TERRITORIAL_CALL to "Roepend"
    }

    private fun clearValidationErrors() {
        binding.tilSpeciesCustom.error = null
        binding.tilResponseLatency.error = null
        binding.tilPlaybackDuration.error = null
        binding.tilOwlLat.error = null
        binding.tilOwlLon.error = null
        binding.tilStationLat.error = null
        binding.tilStationLon.error = null
        binding.tilWindBeaufort.error = null
        binding.tilWindSpeed.error = null
    }

    private fun openRepositionMap(mode: String) {
        if (isSavingOrDeleting) return
        val repositionIntent = when {
            mode == LocationRepositionMapActivity.MODE_REPOSITION_OWLS &&
                recordMode == RecordMode.OBSERVATION -> {
                val obsId = loadedObservation?.id?.takeIf(String::isNotBlank) ?: return
                LocationRepositionMapActivity.createRepositionOwlsIntent(this, obsId)
            }
            mode == LocationRepositionMapActivity.MODE_REPOSITION_STATION &&
                recordMode == RecordMode.OBSERVATION -> {
                val obsId = loadedObservation?.id?.takeIf(String::isNotBlank) ?: return
                LocationRepositionMapActivity.createRepositionStationForObservationIntent(this, obsId)
            }
            mode == LocationRepositionMapActivity.MODE_REPOSITION_STATION &&
                recordMode == RecordMode.STATION_VISIT -> {
                val svId = loadedStationVisit?.id?.takeIf(String::isNotBlank) ?: return
                LocationRepositionMapActivity.createRepositionStationForVisitIntent(this, svId)
            }
            else -> return
        }

        if (hasUnsavedChanges) {
            showGlassConfirmDialog(
                title = getString(R.string.obs_manager_unsaved_before_map_title),
                message = getString(R.string.obs_manager_unsaved_before_map_message),
                positiveLabel = getString(R.string.obs_manager_unsaved_before_map_save_open),
                isDestructive = false,
                onConfirm = {
                    saveCurrentRecord(afterSaveAction = {
                        repositionMapLauncher.launch(repositionIntent)
                    })
                }
            )
        } else {
            repositionMapLauncher.launch(repositionIntent)
        }
    }

    private fun saveCurrentRecord(afterSaveAction: (() -> Unit)? = null) {
        if (isSavingOrDeleting) return
        clearValidationErrors()

        // Gedeelde weer-validatie
        val rawBeaufort = binding.etWindBeaufort.text?.toString()?.trim().orEmpty()
        val windBeaufort = if (rawBeaufort.isEmpty()) {
            -1
        } else {
            val parsed = rawBeaufort.toIntOrNull()
            if (parsed == null || parsed !in 0..12) {
                binding.tilWindBeaufort.error = getString(R.string.obs_manager_wind_beaufort_invalid)
                binding.etWindBeaufort.requestFocus()
                return
            }
            parsed
        }

        val rawWindSpeed = binding.etWindSpeed.text?.toString()?.trim().orEmpty()
        val windSpeedMs = if (rawWindSpeed.isEmpty()) {
            -1.0
        } else {
            val parsed = rawWindSpeed.replace(',', '.').toDoubleOrNull()
            if (parsed == null || !parsed.isFinite() || parsed < 0.0) {
                binding.tilWindSpeed.error = getString(R.string.obs_manager_wind_speed_invalid)
                binding.etWindSpeed.requestFocus()
                return
            }
            parsed
        }

        when (recordMode) {
            RecordMode.OBSERVATION -> saveObservation(windBeaufort, windSpeedMs, afterSaveAction)
            RecordMode.STATION_VISIT -> saveStationVisit(windBeaufort, windSpeedMs, afterSaveAction)
        }
    }

    private fun saveObservation(
        windBeaufort: Int,
        windSpeedMs: Double,
        afterSaveAction: (() -> Unit)? = null
    ) {
        val original = loadedObservation ?: return
        if (!validateRoundSelected()) return

        val species = resolveSelectedSpecies()
        if (species.isBlank()) {
            binding.tilSpeciesCustom.isVisible = true
            binding.tilSpeciesCustom.error = getString(R.string.obs_manager_species_required)
            binding.etSpeciesCustom.requestFocus()
            return
        }

        val rawLatency = binding.etResponseLatency.text?.toString()?.trim().orEmpty()
        val responseLatency = if (rawLatency.isEmpty()) {
            -1
        } else {
            val parsed = rawLatency.toIntOrNull()
            if (parsed == null || parsed < 0) {
                binding.tilResponseLatency.error = getString(R.string.obs_manager_latency_invalid)
                binding.etResponseLatency.requestFocus()
                return
            }
            parsed
        }

        val hasTargetLocation = binding.switchHasTargetLocation.isChecked
        var targetLat = 0.0
        var targetLon = 0.0
        if (hasTargetLocation) {
            val parsedLat = parseCoordinate(binding.etOwlLat.text?.toString())
            val parsedLon = parseCoordinate(binding.etOwlLon.text?.toString())
            if (parsedLat == null || parsedLon == null ||
                !ObservationGeometryHelper.isValidCoordinate(parsedLat, parsedLon)
            ) {
                isManualOwlCoordsExpanded = true
                binding.layoutManualOwlCoords.isVisible = true
                binding.btnToggleManualOwlCoords.setText(R.string.obs_manager_manual_coords_hide)
                binding.tilOwlLat.error = getString(R.string.obs_editor_invalid_coordinates)
                binding.etOwlLat.requestFocus()
                return
            }
            targetLat = parsedLat
            targetLon = parsedLon
        }

        val rawStationLat = binding.etStationLat.text?.toString()?.trim().orEmpty()
        val rawStationLon = binding.etStationLon.text?.toString()?.trim().orEmpty()
        var hasStationCoords = false
        var stationLat = 0.0
        var stationLon = 0.0
        if (rawStationLat.isNotEmpty() || rawStationLon.isNotEmpty()) {
            val parsedLat = parseCoordinate(rawStationLat)
            val parsedLon = parseCoordinate(rawStationLon)
            if (parsedLat == null || parsedLon == null ||
                !ObservationGeometryHelper.isValidCoordinate(parsedLat, parsedLon)
            ) {
                isManualStationCoordsExpanded = true
                binding.layoutManualStationCoords.isVisible = true
                binding.btnToggleManualStationCoords.setText(R.string.obs_manager_manual_station_coords_hide)
                binding.tilStationLat.error = getString(R.string.obs_manager_station_coords_invalid)
                binding.etStationLat.requestFocus()
                return
            }
            hasStationCoords = true
            stationLat = parsedLat
            stationLon = parsedLon
        }

        val (behaviorCode, obsType) = resolveSelectedBehavior()
        val triggerCode = (binding.spinnerTriggerPhase.selectedItem as? SpinnerOption)?.code.orEmpty()
        val observedMillis = selectedDateTime.toInstant().toEpochMilli()
        val formattedTime = selectedDateTime.format(TIME_FORMATTER)

        val edited = cloneObservation(original).apply {
            observationCode = binding.etObservationCode.text?.toString()?.trim().orEmpty()
                .ifBlank { original.observationCode }
            observedAtMillis = observedMillis
            observationTime = formattedTime
            roundNumber = selectedRound
            this.species = species
            individualCount = selectedCount
            behaviorType = behaviorCode
            observationType = obsType
            triggerPhase = triggerCode
            responseLatencySeconds = responseLatency
            simultaneous = binding.cbSimultaneous.isChecked
            temperatureC = binding.etTemperature.text?.toString()?.trim().orEmpty()
            precipitation = binding.etPrecipitation.text?.toString()?.trim().orEmpty()
            cloudCover = binding.etCloudCover.text?.toString()?.trim().orEmpty()
            moonPhase = binding.etMoonPhase.text?.toString()?.trim().orEmpty()
            wind = binding.etWind.text?.toString()?.trim().orEmpty()
            this.windBeaufort = windBeaufort
            this.windSpeedMs = windSpeedMs
            notes = binding.etNotes.text?.toString()?.trim().orEmpty()
        }

        // Geometrie bijwerken via ObservationGeometryHelper
        if (hasStationCoords) {
            val stationChanged = !original.hasObserverCoordinates ||
                abs(original.observerLatitude - stationLat) > COORD_EPSILON ||
                abs(original.observerLongitude - stationLon) > COORD_EPSILON
            if (stationChanged) {
                ObservationGeometryHelper.applyObserverLocation(edited, stationLat, stationLon)
            }
        } else {
            edited.hasObserverCoordinates = false
            edited.observerLatitude = 0.0
            edited.observerLongitude = 0.0
        }

        if (hasTargetLocation) {
            val targetChanged = !original.hasCoordinates ||
                abs(original.latitude - targetLat) > COORD_EPSILON ||
                abs(original.longitude - targetLon) > COORD_EPSILON ||
                (hasStationCoords && (!original.hasObserverCoordinates ||
                    abs(original.observerLatitude - stationLat) > COORD_EPSILON ||
                    abs(original.observerLongitude - stationLon) > COORD_EPSILON))
            if (targetChanged) {
                val source = if (!original.hasCoordinates ||
                    abs(original.latitude - targetLat) > COORD_EPSILON ||
                    abs(original.longitude - targetLon) > COORD_EPSILON
                ) {
                    ObservationGeometryHelper.SOURCE_MANUAL_MAP
                } else {
                    original.coordinateSource.ifBlank { ObservationGeometryHelper.SOURCE_MANUAL_MAP }
                }
                ObservationGeometryHelper.applyTargetLocation(edited, targetLat, targetLon, source)
            }
        } else if (original.hasCoordinates) {
            ObservationGeometryHelper.clearTargetLocation(edited)
        }

        val linkedIds = if (edited.simultaneous) {
            simultaneousPartnerChips
                .filter { (_, chip) -> chip.isChecked }
                .map { it.first }
        } else {
            emptyList()
        }

        isSavingOrDeleting = true
        val progress = ProgressDialogHelper.show(this, getString(R.string.obs_manager_saving_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                SurveyDatabaseProvider.withDb(appContext) { _ ->
                    FieldSurveyVisitStore.updateObservation(
                        context = appContext,
                        observation = edited,
                        linkedSimultaneousIds = linkedIds
                    )
                }
                ProjectDataJsonStore.syncAsync(appContext)
                ObservationDataEvents.notifyChanged()
                if (!isFinishing && !isDestroyed) {
                    loadedObservation = edited
                    hasUnsavedChanges = false
                    setResult(RESULT_OK)
                    Toast.makeText(
                        this@ObservationManagerActivity,
                        getString(R.string.obs_manager_saved_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                    if (afterSaveAction != null) {
                        afterSaveAction()
                    } else {
                        finish()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Waarneming opslaan mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@ObservationManagerActivity,
                        e.message?.takeIf(String::isNotBlank)
                            ?: getString(R.string.obs_manager_save_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isSavingOrDeleting = false
                progress.dismiss()
            }
        }
    }

    private fun saveStationVisit(
        windBeaufort: Int,
        windSpeedMs: Double,
        afterSaveAction: (() -> Unit)? = null
    ) {
        val original = loadedStationVisit ?: return
        if (!validateRoundSelected()) return

        val rawPlayback = binding.etPlaybackDuration.text?.toString()?.trim().orEmpty()
        val playbackSeconds = if (rawPlayback.isEmpty()) {
            0
        } else {
            val parsed = rawPlayback.toIntOrNull()
            if (parsed == null || parsed < 0) {
                binding.tilPlaybackDuration.error = getString(R.string.obs_manager_playback_invalid)
                binding.etPlaybackDuration.requestFocus()
                return
            }
            parsed
        }

        val rawStationLat = binding.etStationLat.text?.toString()?.trim().orEmpty()
        val rawStationLon = binding.etStationLon.text?.toString()?.trim().orEmpty()
        var hasStationCoords = false
        var stationLat = original.latitude
        var stationLon = original.longitude
        if (rawStationLat.isNotEmpty() || rawStationLon.isNotEmpty()) {
            val parsedLat = parseCoordinate(rawStationLat)
            val parsedLon = parseCoordinate(rawStationLon)
            if (parsedLat == null || parsedLon == null ||
                !ObservationGeometryHelper.isValidCoordinate(parsedLat, parsedLon)
            ) {
                isManualStationCoordsExpanded = true
                binding.layoutManualStationCoords.isVisible = true
                binding.btnToggleManualStationCoords.setText(R.string.obs_manager_manual_station_coords_hide)
                binding.tilStationLat.error = getString(R.string.obs_manager_station_coords_invalid)
                binding.etStationLat.requestFocus()
                return
            }
            hasStationCoords = true
            stationLat = parsedLat
            stationLon = parsedLon
        }

        val outcomeCode = (binding.spinnerStationOutcome.selectedItem as? SpinnerOption)?.code
            ?.takeIf(String::isNotBlank)
            ?: original.outcome.ifBlank { StationVisitEntity.OUTCOME_NO_RESPONSE }
        val startedMillis = selectedDateTime.toInstant().toEpochMilli()
        val targetSurveyDate = SurveyNightClock.surveyNightDate(startedMillis)
        val targetSurveyYear = SurveyNightClock.surveyNightYear(startedMillis)
        val targetRound = selectedRound.coerceIn(1, 3)

        val edited = cloneStationVisit(original).apply {
            outcome = outcomeCode
            playbackDurationSeconds = playbackSeconds
            startedAtMillis = startedMillis
            if (original.endedAtMillis > 0L && original.startedAtMillis > 0L) {
                val delta = startedMillis - original.startedAtMillis
                endedAtMillis = maxOf(startedMillis, original.endedAtMillis + delta)
            }
            surveyDate = targetSurveyDate
            surveyYear = targetSurveyYear
            roundNumber = targetRound
            if (hasStationCoords) {
                latitude = stationLat
                longitude = stationLon
                UtmUtil.cellFor(stationLat, stationLon)?.let { cell ->
                    utmCode = cell.hok
                    quadrant = cell.kwadrant
                }
            }
            temperatureC = binding.etTemperature.text?.toString()?.trim().orEmpty()
            precipitation = binding.etPrecipitation.text?.toString()?.trim().orEmpty()
            cloudCover = binding.etCloudCover.text?.toString()?.trim().orEmpty()
            moonPhase = binding.etMoonPhase.text?.toString()?.trim().orEmpty()
            wind = binding.etWind.text?.toString()?.trim().orEmpty()
            this.windBeaufort = windBeaufort
            this.windSpeedMs = windSpeedMs
            notes = binding.etNotes.text?.toString()?.trim().orEmpty()
        }

        isSavingOrDeleting = true
        val progress = ProgressDialogHelper.show(this, getString(R.string.obs_manager_saving_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                SurveyDatabaseProvider.withDb(appContext) { db ->
                    val dao = db.surveyDao()
                    SurveyRoundStore.ensureRound(appContext, targetSurveyYear, targetRound)
                    SurveyDatabaseProvider.withWriteTransaction(db) {
                        val resolvedUtm = edited.utmCode.trim()
                        if (resolvedUtm.isNotBlank()) {
                            val fieldVisit = FieldSurveyVisitStore.ensureFieldVisitInTransaction(
                                dao = dao,
                                year = targetSurveyYear,
                                utmCode = resolvedUtm,
                                surveyDate = targetSurveyDate,
                                roundNumber = targetRound,
                                stationLatitude = edited.latitude,
                                stationLongitude = edited.longitude,
                                startedAtMillis = startedMillis
                            )
                            edited.visitId = fieldVisit.id
                        }
                        val updated = dao.updateStationVisit(edited)
                        check(updated == 1) { "Standplaatsbezoek bestaat niet meer (${edited.id})" }
                    }
                }
                ProjectDataJsonStore.syncAsync(appContext)
                ObservationDataEvents.notifyChanged()
                if (!isFinishing && !isDestroyed) {
                    loadedStationVisit = edited
                    hasUnsavedChanges = false
                    setResult(RESULT_OK)
                    Toast.makeText(
                        this@ObservationManagerActivity,
                        getString(R.string.obs_manager_saved_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                    if (afterSaveAction != null) {
                        afterSaveAction()
                    } else {
                        finish()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Standplaatsbezoek opslaan mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@ObservationManagerActivity,
                        e.message?.takeIf(String::isNotBlank)
                            ?: getString(R.string.obs_manager_save_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isSavingOrDeleting = false
                progress.dismiss()
            }
        }
    }

    private fun confirmDeleteCurrentRecord() {
        if (isSavingOrDeleting) return
        when (recordMode) {
            RecordMode.OBSERVATION -> {
                val obs = loadedObservation ?: return
                val inSimultaneousGroup = obs.simultaneous ||
                    obs.simultaneousGroupId.isNotBlank() ||
                    simultaneousGroupSize > 1
                val message = if (inSimultaneousGroup) {
                    getString(R.string.obs_manager_delete_obs_simultaneous_message)
                } else {
                    getString(R.string.observation_delete_message)
                }
                showGlassConfirmDialog(
                    title = getString(R.string.observation_delete_title),
                    message = message,
                    positiveLabel = getString(R.string.action_delete),
                    isDestructive = true,
                    onConfirm = { performDeleteObservation(obs.id) }
                )
            }
            RecordMode.STATION_VISIT -> {
                val visit = loadedStationVisit ?: return
                showGlassConfirmDialog(
                    title = getString(R.string.station_visit_delete_title),
                    message = getString(R.string.station_visit_delete_message),
                    positiveLabel = getString(R.string.action_delete),
                    isDestructive = true,
                    onConfirm = { performDeleteStationVisit(visit.id) }
                )
            }
        }
    }

    private fun performDeleteObservation(observationId: String) {
        isSavingOrDeleting = true
        val progress = ProgressDialogHelper.show(this, getString(R.string.observation_deleting_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                SurveyDatabaseProvider.withDb(appContext) {
                    val deleted = FieldSurveyVisitStore.deleteObservationSafely(appContext, observationId)
                    check(deleted) { "Waarneming bestaat niet meer ($observationId)" }
                }
                ProjectDataJsonStore.syncAsync(appContext)
                ObservationDataEvents.notifyChanged()
                if (!isFinishing && !isDestroyed) {
                    hasUnsavedChanges = false
                    setResult(RESULT_OK)
                    Toast.makeText(
                        this@ObservationManagerActivity,
                        getString(R.string.obs_manager_deleted_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Waarneming verwijderen mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@ObservationManagerActivity,
                        getString(R.string.observation_delete_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isSavingOrDeleting = false
                progress.dismiss()
            }
        }
    }

    private fun performDeleteStationVisit(stationVisitId: String) {
        isSavingOrDeleting = true
        val progress = ProgressDialogHelper.show(this, getString(R.string.station_visit_deleting_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                SurveyDatabaseProvider.withDb(appContext) { db ->
                    val deleted = db.surveyDao().deleteStationVisit(stationVisitId)
                    check(deleted == 1) { "Standplaatsbezoek bestaat niet meer ($stationVisitId)" }
                }
                ProjectDataJsonStore.syncAsync(appContext)
                ObservationDataEvents.notifyChanged()
                if (!isFinishing && !isDestroyed) {
                    hasUnsavedChanges = false
                    setResult(RESULT_OK)
                    Toast.makeText(
                        this@ObservationManagerActivity,
                        getString(R.string.obs_manager_deleted_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Standplaatsbezoek verwijderen mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@ObservationManagerActivity,
                        getString(R.string.station_visit_delete_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isSavingOrDeleting = false
                progress.dismiss()
            }
        }
    }

    private fun showGlassConfirmDialog(
        title: String,
        message: String,
        positiveLabel: String,
        isDestructive: Boolean,
        onConfirm: () -> Unit
    ) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val dialogBinding = DialogGlassConfirmBinding.inflate(LayoutInflater.from(this))
        dialogBinding.tvConfirmTitle.text = title
        dialogBinding.tvConfirmMessage.text = message
        dialogBinding.btnConfirmNegative.setOnClickListener { dialog.dismiss() }

        if (isDestructive) {
            dialogBinding.btnConfirmPositive.isVisible = false
            dialogBinding.btnConfirmDestructive.isVisible = true
            dialogBinding.btnConfirmDestructive.text = positiveLabel
            dialogBinding.btnConfirmDestructive.setOnClickListener {
                dialog.dismiss()
                onConfirm()
            }
        } else {
            dialogBinding.btnConfirmDestructive.isVisible = false
            dialogBinding.btnConfirmPositive.isVisible = true
            dialogBinding.btnConfirmPositive.text = positiveLabel
            dialogBinding.btnConfirmPositive.setOnClickListener {
                dialog.dismiss()
                onConfirm()
            }
        }

        dialog.setContentView(dialogBinding.root)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val metrics = resources.displayMetrics
            val width = minOf(
                (metrics.widthPixels * 0.90f).toInt(),
                (440 * metrics.density).toInt()
            )
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }

    private fun parseCoordinate(raw: String?): Double? =
        raw?.trim()?.replace(',', '.')?.toDoubleOrNull()

    private fun cloneObservation(source: ObservationEntity): ObservationEntity =
        ObservationEntity().apply {
            id = source.id
            roundId = source.roundId
            visitId = source.visitId
            roundNumber = source.roundNumber
            observationCode = source.observationCode
            observationTime = source.observationTime
            observationType = source.observationType
            simultaneous = source.simultaneous
            directionAndDistance = source.directionAndDistance
            hasDistance = source.hasDistance
            distanceMeters = source.distanceMeters
            headingDegrees = source.headingDegrees
            notes = source.notes
            species = source.species
            stationCode = source.stationCode
            hasCoordinates = source.hasCoordinates
            latitude = source.latitude
            longitude = source.longitude
            hasObserverCoordinates = source.hasObserverCoordinates
            observerLatitude = source.observerLatitude
            observerLongitude = source.observerLongitude
            utmCode = source.utmCode
            utmQuadrant = source.utmQuadrant
            mgrs = source.mgrs
            utmEasting = source.utmEasting
            utmNorthing = source.utmNorthing
            coordinateSource = source.coordinateSource
            temperatureC = source.temperatureC
            precipitation = source.precipitation
            cloudCover = source.cloudCover
            moonPhase = source.moonPhase
            wind = source.wind
            observedAtMillis = source.observedAtMillis
            createdAtMillis = source.createdAtMillis
            stationUtmCode = source.stationUtmCode
            triggerPhase = source.triggerPhase
            responseLatencySeconds = source.responseLatencySeconds
            behaviorType = source.behaviorType
            individualCount = source.individualCount
            simultaneousGroupId = source.simultaneousGroupId
            windBeaufort = source.windBeaufort
            windSpeedMs = source.windSpeedMs
        }

    private fun cloneStationVisit(source: StationVisitEntity): StationVisitEntity =
        StationVisitEntity().apply {
            id = source.id
            visitId = source.visitId
            surveyYear = source.surveyYear
            roundNumber = source.roundNumber
            utmCode = source.utmCode
            quadrant = source.quadrant
            surveyDate = source.surveyDate
            latitude = source.latitude
            longitude = source.longitude
            startedAtMillis = source.startedAtMillis
            endedAtMillis = source.endedAtMillis
            playbackDurationSeconds = source.playbackDurationSeconds
            outcome = source.outcome
            temperatureC = source.temperatureC
            precipitation = source.precipitation
            cloudCover = source.cloudCover
            wind = source.wind
            windBeaufort = source.windBeaufort
            windSpeedMs = source.windSpeedMs
            moonPhase = source.moonPhase
            notes = source.notes
            createdAtMillis = source.createdAtMillis
        }
}
