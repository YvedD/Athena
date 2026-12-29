package be.npmiddenkust.athena

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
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
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.databinding.ActivityAdministrationBinding
import be.npmiddenkust.athena.databinding.ItemCoordinatorSubmissionBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AdministrationActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "AdministrationActivity"
        const val EXTRA_FOCUS_PROFILE = "be.npmiddenkust.athena.FOCUS_PROFILE"
    }

    private data class YearSpinnerOption(
        val year: Int?,
        val label: String
    )

    private lateinit var binding: ActivityAdministrationBinding

    private var currentProfile: UserProfile = UserProfile()
    private var sourceSnapshot: ExchangeSourceSnapshot? = null
    private var lastLoadedDataVersion: Long = -1L
    private var isBusy: Boolean = false
    private var isBindingUi: Boolean = false

    private var selectedScope: ExportScope = ExportScope.FULL
    private var yearOptions: List<YearSpinnerOption> = emptyList()
    private var selectedYear: Int? = null
    private val selectedRounds: MutableSet<Int> = linkedSetOf()
    private val selectedUtmCodes: MutableSet<String> = linkedSetOf()

    private var pendingManualExchangePackage: ExchangePackageResult? = null
    private var pendingManualSurveyExport: SurveyExportPayload? = null
    private var coordinatorSubmissions: List<CoordinatorSubmissionOverview> = emptyList()
    private lateinit var coordinatorSubmissionAdapter: CoordinatorSubmissionAdapter
    private var activeCoordinatorDialog: Dialog? = null

    private val openImportDocumentsLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) {
                startImportQueue(uris)
            }
        }

    private val createExchangeJsonLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(AthenaExchangeManager.MIME_TYPE_JSON)) { uri ->
            savePendingManualExchangeJson(uri)
        }

    private val createCsvDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(SurveyExportFormat.CSV.mimeType)) { uri ->
            savePendingManualSurveyExport(uri)
        }

    private val createGeoJsonDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument(SurveyExportFormat.GEOJSON.mimeType)) { uri ->
            savePendingManualSurveyExport(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityAdministrationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyBackdropBlur(binding.adminBlur)

        ViewCompat.setOnApplyWindowInsetsListener(binding.adminForeground) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupCoordinatorList()
        setupListeners()
        loadAdministrationData()
    }

    override fun onDestroy() {
        activeCoordinatorDialog?.dismiss()
        activeCoordinatorDialog = null
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        updateCoordinatorSafScanVisibility()
        if (sourceSnapshot != null && lastLoadedDataVersion != ObservationDataEvents.dataVersion.value) {
            loadAdministrationData()
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }
        binding.btnAdminHardReset.setOnClickListener { startHardResetFlow() }

        binding.chipGroupRole.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isBindingUi) return@setOnCheckedStateChangeListener
            val role = if (checkedIds.firstOrNull() == R.id.chip_role_coordinator) {
                UserRole.PROJECT_COORDINATOR
            } else {
                UserRole.OBSERVER
            }
            applyRoleFormState(role)
            updateEmailButtonLabel()
        }

        binding.etProfileFullName.doAfterTextChanged {
            if (!isBindingUi) {
                binding.tilProfileFullName.error = null
            }
        }
        binding.etProfileEmail.doAfterTextChanged {
            if (!isBindingUi) {
                binding.tilProfileEmail.error = null
            }
        }
        binding.etCoordinatorName.doAfterTextChanged {
            if (!isBindingUi) {
                binding.tilCoordinatorName.error = null
                updateEmailButtonLabel()
            }
        }
        binding.etCoordinatorEmail.doAfterTextChanged {
            if (!isBindingUi) {
                binding.tilCoordinatorEmail.error = null
            }
        }

        binding.btnSaveRoleSettings.setOnClickListener { saveRoleSettings() }

        binding.chipGroupExportScope.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isBindingUi) return@setOnCheckedStateChangeListener
            selectedScope = if (checkedIds.firstOrNull() == R.id.chip_scope_partial) {
                ExportScope.PARTIAL
            } else {
                ExportScope.FULL
            }
            updateScopeUi()
            updateLiveExchangePreview()
        }

        binding.spinnerFilterYear.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                if (isBindingUi) return
                selectedYear = yearOptions.getOrNull(position)?.year
                updateLiveExchangePreview()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
                if (isBindingUi) return
                selectedYear = null
                updateLiveExchangePreview()
            }
        }

        binding.btnEmailToCoordinator.setOnClickListener { handleEmailToCoordinator() }
        binding.btnSaveExchangeJson.setOnClickListener { handleSaveExchangeJson() }

        binding.btnAdminExportCsv.setOnClickListener { exportScientificSurvey(SurveyExportFormat.CSV) }
        binding.btnAdminExportGeojson.setOnClickListener { exportScientificSurvey(SurveyExportFormat.GEOJSON) }

        binding.btnCoordinatorImportSubmissions.setOnClickListener {
            launchCoordinatorImportPicker()
        }
        binding.btnCoordinatorScanImports.setOnClickListener {
            scanCoordinatorImportsFolder()
        }
        binding.btnCoordinatorOpenTotalMap.setOnClickListener {
            startActivity(Intent(this, CoordinatorOverviewMapActivity::class.java))
        }
        binding.btnCoordinatorExportCsv.setOnClickListener {
            exportCoordinatorDataset(SurveyExportFormat.CSV)
        }
        binding.btnCoordinatorExportGeojson.setOnClickListener {
            exportCoordinatorDataset(SurveyExportFormat.GEOJSON)
        }
    }

    private fun loadAdministrationData() {
        val appContext = applicationContext
        binding.adminLoading.isVisible = sourceSnapshot == null
        binding.adminScroll.isVisible = sourceSnapshot != null

        lifecycleScope.launch {
            try {
                val dataVersion = ObservationDataEvents.dataVersion.value
                val snapshot = AthenaExchangeManager.loadSourceSnapshot(appContext)
                val submissions = CoordinatorImportManager.loadSubmissionOverviews(appContext)
                if (isFinishing || isDestroyed) return@launch

                lastLoadedDataVersion = dataVersion
                sourceSnapshot = snapshot
                currentProfile = snapshot.profile
                bindLoadedState(snapshot)
                bindCoordinatorSubmissions(submissions)

                binding.adminLoading.isVisible = false
                binding.adminScroll.isVisible = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Laden van administratiegegevens mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    binding.adminLoading.isVisible = false
                    binding.adminScroll.isVisible = true
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.admin_load_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun bindLoadedState(snapshot: ExchangeSourceSnapshot) {
        isBindingUi = true
        try {
            val profile = snapshot.profile
            binding.etProfileFullName.setText(profile.fullName)
            binding.etProfileEmail.setText(profile.email)
            binding.etProfileStreet.setText(profile.streetAndNumber)
            binding.etProfilePostalCode.setText(profile.postalCode)
            binding.etProfileMunicipality.setText(profile.municipality)
            binding.etProfilePhone.setText(profile.phone)
            binding.tilProfileFullName.error = null
            binding.tilProfileEmail.error = null

            binding.etCoordinatorName.setText(profile.coordinatorName)
            binding.etCoordinatorEmail.setText(profile.coordinatorEmail)
            binding.tilCoordinatorName.error = null
            binding.tilCoordinatorEmail.error = null

            if (profile.role == UserRole.PROJECT_COORDINATOR) {
                binding.chipRoleCoordinator.isChecked = true
            } else {
                binding.chipRoleObserver.isChecked = true
            }

            applyRoleFormState(profile.role)
            applyPersistedRoleSections(profile.role)

            val filterOptions = AthenaExchangeManager.extractFilterOptions(snapshot)
            bindFilterControls(filterOptions)

            if (selectedScope == ExportScope.PARTIAL) {
                binding.chipScopePartial.isChecked = true
            } else {
                binding.chipScopeFull.isChecked = true
            }
            updateScopeUi()
            updateEmailButtonLabel()
        } finally {
            isBindingUi = false
        }
        updateLiveExchangePreview()
        if (intent.getBooleanExtra(EXTRA_FOCUS_PROFILE, false)) {
            intent.removeExtra(EXTRA_FOCUS_PROFILE)
            binding.adminScroll.post {
                binding.adminScroll.smoothScrollTo(0, 0)
                if (binding.etProfileFullName.text.isNullOrBlank()) {
                    binding.etProfileFullName.requestFocus()
                } else if (binding.etProfileEmail.text.isNullOrBlank()) {
                    binding.etProfileEmail.requestFocus()
                }
            }
        }
    }

    private fun selectedFormRole(): UserRole =
        if (binding.chipGroupRole.checkedChipId == R.id.chip_role_coordinator) {
            UserRole.PROJECT_COORDINATOR
        } else {
            UserRole.OBSERVER
        }

    private fun applyRoleFormState(role: UserRole) {
        val isObserver = role == UserRole.OBSERVER
        binding.coordinatorFieldsContainer.isVisible = isObserver
        binding.tvCoordinatorStatusBadge.isVisible = !isObserver
        if (!isObserver) {
            binding.tilCoordinatorName.error = null
            binding.tilCoordinatorEmail.error = null
        }
    }

    private fun applyPersistedRoleSections(role: UserRole) {
        val isCoordinator = role == UserRole.PROJECT_COORDINATOR
        binding.cardCoordinatorSection.isVisible = isCoordinator
        updateCoordinatorSafScanVisibility()

        binding.tvHeaderSubtitle.setText(
            if (isCoordinator) R.string.admin_subtitle_coordinator else R.string.admin_subtitle_observer
        )
        binding.tvRoleBadge.setText(
            if (isCoordinator) R.string.admin_role_badge_coordinator else R.string.admin_role_badge_observer
        )
        binding.tvRoleBadge.setBackgroundResource(
            if (isCoordinator) R.drawable.bg_vt5_glass_badge_new else R.drawable.bg_vt5_glass_badge_base
        )
        binding.tvRoleBadge.setTextColor(
            ContextCompat.getColor(
                this,
                if (isCoordinator) R.color.vt5_green else R.color.vt5_glass_cyan_bright
            )
        )
        binding.tvExchangeSubtitle.setText(
            if (isCoordinator) {
                R.string.admin_card_exchange_subtitle_coordinator
            } else {
                R.string.admin_card_exchange_subtitle_observer
            }
        )
    }

    private fun updateScopeUi() {
        val isPartial = selectedScope == ExportScope.PARTIAL
        binding.partialFilterContainer.isVisible = isPartial
        binding.tvScopeExplanation.setText(
            if (isPartial) R.string.admin_scope_partial_explanation else R.string.admin_scope_full_explanation
        )
    }

    private fun updateEmailButtonLabel() {
        val role = selectedFormRole()
        val coordinatorName = binding.etCoordinatorName.text?.toString()?.trim()
            ?.ifBlank { currentProfile.coordinatorName.trim() }
            .orEmpty()

        binding.btnEmailToCoordinator.text = when {
            role == UserRole.PROJECT_COORDINATOR ->
                getString(R.string.admin_email_backup_default)
            coordinatorName.isNotEmpty() ->
                getString(R.string.admin_email_to_coordinator_named_format, coordinatorName)
            else ->
                getString(R.string.admin_email_to_coordinator_default)
        }
    }

    private fun bindFilterControls(options: ExchangeFilterOptions) {
        yearOptions = buildList {
            add(YearSpinnerOption(null, getString(R.string.admin_filter_all_years)))
            options.availableYears.forEach { year ->
                add(YearSpinnerOption(year, year.toString()))
            }
        }
        val spinnerAdapter = createYearSpinnerAdapter(binding.spinnerFilterYear, yearOptions)
        binding.spinnerFilterYear.adapter = spinnerAdapter
        val yearIdx = yearOptions.indexOfFirst { it.year == selectedYear }.takeIf { it >= 0 } ?: 0
        selectedYear = yearOptions.getOrNull(yearIdx)?.year
        binding.spinnerFilterYear.setSelection(yearIdx, false)

        // Rondes: standaard R1, R2, R3 + eventuele extra rondes uit de data.
        val roundsToShow = (setOf(1, 2, 3) + options.availableRounds).sorted()
        selectedRounds.retainAll(roundsToShow.toSet())
        binding.chipGroupFilterRounds.removeAllViews()
        roundsToShow.forEach { roundNumber ->
            val chip = createGlassFilterChip(
                label = getString(R.string.admin_filter_round_chip_format, roundNumber),
                checked = roundNumber in selectedRounds
            )
            chip.setOnCheckedChangeListener { _, isChecked ->
                if (isBindingUi) return@setOnCheckedChangeListener
                if (isChecked) {
                    selectedRounds += roundNumber
                } else {
                    selectedRounds -= roundNumber
                }
                updateLiveExchangePreview()
            }
            binding.chipGroupFilterRounds.addView(chip)
        }

        selectedUtmCodes.retainAll(options.availableUtmCodes.toSet())
        binding.chipGroupFilterUtms.removeAllViews()
        binding.tvFilterUtmsEmpty.isVisible = options.availableUtmCodes.isEmpty()
        options.availableUtmCodes.forEach { utmCode ->
            val chip = createGlassFilterChip(
                label = utmCode,
                checked = utmCode in selectedUtmCodes
            )
            chip.setOnCheckedChangeListener { _, isChecked ->
                if (isBindingUi) return@setOnCheckedChangeListener
                if (isChecked) {
                    selectedUtmCodes += utmCode
                } else {
                    selectedUtmCodes -= utmCode
                }
                updateLiveExchangePreview()
            }
            binding.chipGroupFilterUtms.addView(chip)
        }
    }

    private fun createGlassFilterChip(label: String, checked: Boolean): Chip {
        val chip = layoutInflater.inflate(
            R.layout.view_chip,
            binding.chipGroupFilterUtms,
            false
        ) as Chip
        chip.text = label
        chip.isCheckable = true
        chip.isChecked = checked
        chip.chipMinHeight = resources.displayMetrics.density * 44f
        chip.textSize = 13f
        return chip
    }

    private fun createYearSpinnerAdapter(
        spinner: Spinner,
        options: List<YearSpinnerOption>
    ): ArrayAdapter<YearSpinnerOption> {
        val inflater = LayoutInflater.from(this)
        val selectedBg = ContextCompat.getColor(this, R.color.vt5_glass_tile_recent_bg)
        return object : ArrayAdapter<YearSpinnerOption>(this, R.layout.item_glass_dropdown, options) {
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

    private fun currentExchangeFilter(): ExchangeFilter =
        if (selectedScope == ExportScope.FULL) {
            ExchangeFilter(scope = ExportScope.FULL)
        } else {
            ExchangeFilter(
                scope = ExportScope.PARTIAL,
                surveyYear = selectedYear,
                roundNumbers = selectedRounds.toSet(),
                utmCodes = selectedUtmCodes.toSet()
            )
        }

    private fun updateLiveExchangePreview() {
        val snapshot = sourceSnapshot ?: return
        val stats = AthenaExchangeManager.computePreviewStats(snapshot, currentExchangeFilter())
        binding.tvExchangeLiveSummary.text = getString(
            R.string.admin_live_summary_format,
            stats.observationCount,
            stats.stationVisitCount,
            stats.simultaneousLinkCount,
            stats.countedUtmCodes.size
        )
        if (stats.countedUtmCodes.isNotEmpty()) {
            binding.tvExchangeUtmDetail.isVisible = true
            binding.tvExchangeUtmDetail.text = getString(
                R.string.admin_live_utms_format,
                stats.countedUtmCodes.sorted().joinToString(", ")
            )
        } else {
            binding.tvExchangeUtmDetail.isVisible = false
        }
    }

    private fun validatePersonalInputs(): Pair<String, String>? {
        val fullName = binding.etProfileFullName.text?.toString()?.trim().orEmpty()
        val email = binding.etProfileEmail.text?.toString()?.trim().orEmpty()
        var valid = true

        if (fullName.isEmpty()) {
            binding.tilProfileFullName.error = getString(R.string.profile_error_full_name)
            valid = false
        } else {
            binding.tilProfileFullName.error = null
        }

        if (email.isEmpty()) {
            binding.tilProfileEmail.error = getString(R.string.profile_error_email_empty)
            valid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilProfileEmail.error = getString(R.string.profile_error_email_invalid)
            valid = false
        } else {
            binding.tilProfileEmail.error = null
        }

        return if (valid) fullName to email else null
    }

    private fun validateOptionalCoordinatorEmail(): Boolean {
        val email = binding.etCoordinatorEmail.text?.toString()?.trim().orEmpty()
        if (email.isNotEmpty() && !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilCoordinatorEmail.error = getString(R.string.profile_error_coordinator_email_invalid)
            return false
        }
        binding.tilCoordinatorEmail.error = null
        return true
    }

    private fun validateObserverCoordinatorInputs(): Pair<String, String>? {
        val name = binding.etCoordinatorName.text?.toString()?.trim().orEmpty()
        val email = binding.etCoordinatorEmail.text?.toString()?.trim().orEmpty()
        var valid = true

        if (name.isEmpty()) {
            binding.tilCoordinatorName.error = getString(R.string.profile_error_coordinator_name)
            valid = false
        } else {
            binding.tilCoordinatorName.error = null
        }

        if (email.isEmpty()) {
            binding.tilCoordinatorEmail.error = getString(R.string.profile_error_coordinator_email_empty)
            valid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilCoordinatorEmail.error = getString(R.string.profile_error_coordinator_email_invalid)
            valid = false
        } else {
            binding.tilCoordinatorEmail.error = null
        }

        return if (valid) name to email else null
    }

    private fun saveRoleSettings() {
        if (isBusy) return
        val personal = validatePersonalInputs() ?: run {
            binding.adminScroll.smoothScrollTo(0, 0)
            return
        }
        val role = selectedFormRole()
        if (role == UserRole.OBSERVER && !validateOptionalCoordinatorEmail()) {
            return
        }
        val (fullName, email) = personal
        val street = binding.etProfileStreet.text?.toString()?.trim().orEmpty()
        val postalCode = binding.etProfilePostalCode.text?.toString()?.trim().orEmpty()
        val municipality = binding.etProfileMunicipality.text?.toString()?.trim().orEmpty()
        val phone = binding.etProfilePhone.text?.toString()?.trim().orEmpty()
        val coordinatorName = binding.etCoordinatorName.text?.toString()?.trim().orEmpty()
        val coordinatorEmail = binding.etCoordinatorEmail.text?.toString()?.trim().orEmpty()

        isBusy = true
        setActionButtonsEnabled(false)
        val progress = ProgressDialogHelper.show(this, getString(R.string.admin_role_saving_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                UserProfileStore.updatePersonalAndRole(
                    context = appContext,
                    fullName = fullName,
                    email = email,
                    streetAndNumber = street,
                    postalCode = postalCode,
                    municipality = municipality,
                    phone = phone,
                    role = role,
                    coordinatorName = coordinatorName,
                    coordinatorEmail = coordinatorEmail
                )
                currentProfile = UserProfileStore.read(appContext)
                sourceSnapshot = sourceSnapshot?.copy(profile = currentProfile)
                ProjectDataJsonStore.syncAsync(appContext)

                if (!isFinishing && !isDestroyed) {
                    applyRoleFormState(currentProfile.role)
                    applyPersistedRoleSections(currentProfile.role)
                    updateEmailButtonLabel()
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(R.string.admin_role_saved_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Opslaan van persoonsgegevens & rol mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.admin_role_save_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setActionButtonsEnabled(true)
                }
            }
        }
    }

    private fun handleEmailToCoordinator() {
        if (isBusy) return
        val personal = validatePersonalInputs()
        if (personal == null) {
            Toast.makeText(
                this,
                getString(R.string.profile_fill_personal_first),
                Toast.LENGTH_LONG
            ).show()
            binding.adminScroll.smoothScrollTo(0, 0)
            return
        }
        val (fullName, email) = personal
        val street = binding.etProfileStreet.text?.toString()?.trim().orEmpty()
        val postalCode = binding.etProfilePostalCode.text?.toString()?.trim().orEmpty()
        val municipality = binding.etProfileMunicipality.text?.toString()?.trim().orEmpty()
        val phone = binding.etProfilePhone.text?.toString()?.trim().orEmpty()
        val role = selectedFormRole()
        var effectiveCoordinatorName = binding.etCoordinatorName.text?.toString()?.trim().orEmpty()
        var effectiveCoordinatorEmail = binding.etCoordinatorEmail.text?.toString()?.trim().orEmpty()

        if (role == UserRole.OBSERVER) {
            val validated = validateObserverCoordinatorInputs()
            if (validated == null) {
                Toast.makeText(
                    this,
                    getString(R.string.admin_exchange_missing_coordinator),
                    Toast.LENGTH_LONG
                ).show()
                binding.adminScroll.smoothScrollTo(0, 0)
                return
            }
            effectiveCoordinatorName = validated.first
            effectiveCoordinatorEmail = validated.second
        }

        val snapshot = sourceSnapshot
        val filter = currentExchangeFilter()
        if (snapshot != null) {
            val stats = AthenaExchangeManager.computePreviewStats(snapshot, filter)
            if (stats.observationCount == 0 && stats.stationVisitCount == 0) {
                Toast.makeText(
                    this,
                    getString(R.string.admin_exchange_empty_selection),
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }

        isBusy = true
        setActionButtonsEnabled(false)
        val progress = ProgressDialogHelper.show(this, getString(R.string.admin_exchange_building_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                // Bewaar eventuele aangepaste persoons-, rol- of coördinatorgegevens zodat het JSON-pakket actueel is.
                val needsProfileUpdate = currentProfile.fullName.trim() != fullName ||
                    currentProfile.email.trim() != email ||
                    currentProfile.streetAndNumber.trim() != street ||
                    currentProfile.postalCode.trim() != postalCode ||
                    currentProfile.municipality.trim() != municipality ||
                    currentProfile.phone.trim() != phone ||
                    currentProfile.role != role ||
                    currentProfile.coordinatorName.trim() != effectiveCoordinatorName ||
                    currentProfile.coordinatorEmail.trim() != effectiveCoordinatorEmail
                if (needsProfileUpdate) {
                    UserProfileStore.updatePersonalAndRole(
                        context = appContext,
                        fullName = fullName,
                        email = email,
                        streetAndNumber = street,
                        postalCode = postalCode,
                        municipality = municipality,
                        phone = phone,
                        role = role,
                        coordinatorName = effectiveCoordinatorName,
                        coordinatorEmail = effectiveCoordinatorEmail
                    )
                    currentProfile = UserProfileStore.read(appContext)
                    sourceSnapshot = sourceSnapshot?.copy(profile = currentProfile)
                    ProjectDataJsonStore.syncAsync(appContext)
                    if (!isFinishing && !isDestroyed) {
                        applyPersistedRoleSections(currentProfile.role)
                        updateEmailButtonLabel()
                    }
                }

                val pkg = AthenaExchangeManager.buildExchangePackage(
                    context = appContext,
                    filter = filter,
                    writeArchiveToSaf = true
                )
                if (isFinishing || isDestroyed) return@launch

                if (pkg.observationCount == 0 && pkg.stationVisitCount == 0) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(R.string.admin_exchange_empty_selection),
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                progress.dismiss()
                val launched = AthenaExchangeManager.launchEmailIntent(
                    context = this@AdministrationActivity,
                    profile = currentProfile,
                    pkg = pkg
                )
                if (!launched) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(R.string.admin_email_no_app_found),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Verzenden van uitwisselingspakket per e-mail mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.admin_exchange_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setActionButtonsEnabled(true)
                }
            }
        }
    }

    private fun handleSaveExchangeJson() {
        if (isBusy) return
        val snapshot = sourceSnapshot
        val filter = currentExchangeFilter()
        if (snapshot != null) {
            val stats = AthenaExchangeManager.computePreviewStats(snapshot, filter)
            if (stats.observationCount == 0 && stats.stationVisitCount == 0) {
                Toast.makeText(
                    this,
                    getString(R.string.admin_exchange_empty_selection),
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }

        isBusy = true
        setActionButtonsEnabled(false)
        val progress = ProgressDialogHelper.show(this, getString(R.string.admin_exchange_building_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                val pkg = AthenaExchangeManager.buildExchangePackage(
                    context = appContext,
                    filter = filter,
                    writeArchiveToSaf = true
                )
                if (isFinishing || isDestroyed) return@launch

                if (pkg.observationCount == 0 && pkg.stationVisitCount == 0) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(R.string.admin_exchange_empty_selection),
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                val savedSafPath = pkg.archiveSavedPath
                if (savedSafPath != null) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(
                            R.string.admin_exchange_saved_saf_format,
                            savedSafPath,
                            pkg.observationCount,
                            pkg.stationVisitCount,
                            pkg.simultaneousLinkCount
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    progress.dismiss()
                    launchManualExchangeDestination(pkg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Opslaan van uitwisselingsbestand (.json) mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.admin_exchange_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setActionButtonsEnabled(true)
                }
            }
        }
    }

    private fun launchManualExchangeDestination(pkg: ExchangePackageResult) {
        pendingManualExchangePackage = pkg
        try {
            createExchangeJsonLauncher.launch(pkg.fileName)
        } catch (_: ActivityNotFoundException) {
            pendingManualExchangePackage = null
            // Fallback: deel het JSON-bestand via chooser.
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = AthenaExchangeManager.MIME_TYPE_JSON
                putExtra(Intent.EXTRA_SUBJECT, pkg.fileName)
                putExtra(Intent.EXTRA_STREAM, pkg.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                startActivity(
                    Intent.createChooser(shareIntent, getString(R.string.admin_email_chooser_title))
                )
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(
                    this,
                    getString(R.string.admin_exchange_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun savePendingManualExchangeJson(uri: Uri?) {
        val pkg = pendingManualExchangePackage
        pendingManualExchangePackage = null
        if (pkg == null || uri == null || isFinishing || isDestroyed) return

        val progress = ProgressDialogHelper.show(this, getString(R.string.admin_exchange_building_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                AthenaExchangeManager.writePackageToUri(appContext, pkg.file, uri)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(R.string.admin_exchange_saved_manual_format, pkg.fileName),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handmatig opslaan van uitwisselingsbestand mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.admin_exchange_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
            }
        }
    }

    private fun exportScientificSurvey(format: SurveyExportFormat) {
        if (isBusy) return
        isBusy = true
        setActionButtonsEnabled(false)
        val progressMessage = when (format) {
            SurveyExportFormat.CSV -> getString(R.string.observations_exporting_csv)
            SurveyExportFormat.GEOJSON -> getString(R.string.observations_exporting_geojson)
        }
        val progress = ProgressDialogHelper.show(this, progressMessage)
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                val result = SurveyExportManager.export(appContext, format)
                if (isFinishing || isDestroyed) return@launch
                when (result) {
                    SurveyExportResult.Empty -> {
                        Toast.makeText(
                            this@AdministrationActivity,
                            getString(R.string.observations_export_empty),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    is SurveyExportResult.SavedToSaf -> {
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
                        Toast.makeText(this@AdministrationActivity, message, Toast.LENGTH_LONG).show()
                    }
                    is SurveyExportResult.RequiresManualDestination -> {
                        progress.dismiss()
                        launchManualSurveyExportDestination(result.payload)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Wetenschappelijke export (${format.name}) mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.observations_export_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setActionButtonsEnabled(true)
                }
            }
        }
    }

    private fun launchManualSurveyExportDestination(payload: SurveyExportPayload) {
        pendingManualSurveyExport = payload
        try {
            when (payload.format) {
                SurveyExportFormat.CSV -> createCsvDocumentLauncher.launch(payload.fileName)
                SurveyExportFormat.GEOJSON -> createGeoJsonDocumentLauncher.launch(payload.fileName)
            }
        } catch (_: ActivityNotFoundException) {
            pendingManualSurveyExport = null
            shareSurveyExportAsText(payload)
        }
    }

    private fun savePendingManualSurveyExport(uri: Uri?) {
        val payload = pendingManualSurveyExport
        pendingManualSurveyExport = null
        if (payload == null || uri == null || isFinishing || isDestroyed) return

        val progressMessage = when (payload.format) {
            SurveyExportFormat.CSV -> getString(R.string.observations_exporting_csv)
            SurveyExportFormat.GEOJSON -> getString(R.string.observations_exporting_geojson)
        }
        val progress = ProgressDialogHelper.show(this, progressMessage)
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                SurveyExportManager.writeToUri(appContext, uri, payload.content)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(R.string.observations_export_manual_saved_format, payload.fileName),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handmatige wetenschappelijke export mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.observations_export_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
            }
        }
    }

    private fun shareSurveyExportAsText(payload: SurveyExportPayload) {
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
                this,
                getString(R.string.observations_export_failed),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun setActionButtonsEnabled(enabled: Boolean) {
        binding.btnSaveRoleSettings.isEnabled = enabled
        binding.btnEmailToCoordinator.isEnabled = enabled
        binding.btnSaveExchangeJson.isEnabled = enabled
        binding.btnAdminExportCsv.isEnabled = enabled
        binding.btnAdminExportGeojson.isEnabled = enabled
        binding.btnCoordinatorImportSubmissions.isEnabled = enabled
        binding.btnCoordinatorScanImports.isEnabled = enabled
        binding.btnCoordinatorOpenTotalMap.isEnabled = enabled
        binding.btnCoordinatorExportCsv.isEnabled = enabled
        binding.btnCoordinatorExportGeojson.isEnabled = enabled
        binding.switchCoordinatorIncludeOwnData.isEnabled = enabled
    }

    // -------------------------------------------------------------------------
    // Coördinatorbeheer: import, lijstweergave, verwijderen & geconsolideerde export
    // -------------------------------------------------------------------------

    private fun setupCoordinatorList() {
        coordinatorSubmissionAdapter = CoordinatorSubmissionAdapter { overview ->
            showDeleteSubmissionConfirmation(overview)
        }
        binding.rvCoordinatorSubmissions.apply {
            layoutManager = LinearLayoutManager(this@AdministrationActivity)
            adapter = coordinatorSubmissionAdapter
            isNestedScrollingEnabled = false
        }
    }

    private fun updateCoordinatorSafScanVisibility() {
        val isCoordinator = currentProfile.role == UserRole.PROJECT_COORDINATOR
        binding.btnCoordinatorScanImports.isVisible =
            isCoordinator && AthenaStorage.hasPersistedAccess(applicationContext)
    }

    private fun bindCoordinatorSubmissions(submissions: List<CoordinatorSubmissionOverview>) {
        coordinatorSubmissions = submissions
        coordinatorSubmissionAdapter.submitList(submissions)

        val hasItems = submissions.isNotEmpty()
        binding.tvCoordinatorObserversEmpty.isVisible = !hasItems
        binding.rvCoordinatorSubmissions.isVisible = hasItems
        binding.tvCoordinatorObserversSummaryBadge.isVisible = hasItems
        if (hasItems) {
            val totalObservations = submissions.sumOf { it.submission.observationCount }
            binding.tvCoordinatorObserversSummaryBadge.text = getString(
                R.string.admin_coordinator_observers_badge_format,
                submissions.size,
                totalObservations
            )
        }
    }

    private fun reloadCoordinatorSubmissions() {
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                val submissions = CoordinatorImportManager.loadSubmissionOverviews(appContext)
                if (!isFinishing && !isDestroyed) {
                    bindCoordinatorSubmissions(submissions)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Herladen van coördinatorinzendingen mislukt", e)
            }
        }
    }

    private fun launchCoordinatorImportPicker() {
        if (isBusy) return
        try {
            openImportDocumentsLauncher.launch(
                arrayOf("application/json", "text/plain", "application/octet-stream")
            )
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "Geen bestandsbeheerder beschikbaar voor JSON-import", e)
            Toast.makeText(
                this,
                getString(R.string.admin_load_failed),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun scanCoordinatorImportsFolder() {
        if (isBusy) return
        isBusy = true
        setActionButtonsEnabled(false)
        val progress = ProgressDialogHelper.show(this, getString(R.string.admin_coordinator_scan_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                val scannedFiles = CoordinatorImportManager.scanImportsFolder(appContext)
                progress.dismiss()
                if (isFinishing || isDestroyed) return@launch

                if (scannedFiles.isEmpty()) {
                    isBusy = false
                    setActionButtonsEnabled(true)
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(R.string.admin_coordinator_scan_empty),
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                // Zet isBusy even terug op false zodat startImportQueue de sessie netjes kan overnemen.
                isBusy = false
                startImportQueue(scannedFiles.map { it.uri })
            } catch (e: CancellationException) {
                progress.dismiss()
                throw e
            } catch (e: Exception) {
                progress.dismiss()
                isBusy = false
                Log.e(TAG, "Scannen van Documents/Athena/imports mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    setActionButtonsEnabled(true)
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.admin_coordinator_scan_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun startImportQueue(uris: List<Uri>) {
        if (isBusy || uris.isEmpty()) return
        isBusy = true
        setActionButtonsEnabled(false)
        processNextImportItem(
            uris = uris,
            index = 0,
            importedCount = 0,
            skippedOrFailedCount = 0
        )
    }

    private fun processNextImportItem(
        uris: List<Uri>,
        index: Int,
        importedCount: Int,
        skippedOrFailedCount: Int
    ) {
        if (isFinishing || isDestroyed) {
            isBusy = false
            return
        }
        if (index >= uris.size) {
            isBusy = false
            setActionButtonsEnabled(true)
            reloadCoordinatorSubmissions()
            val message = if (skippedOrFailedCount > 0) {
                getString(
                    R.string.admin_coordinator_import_done_with_errors_format,
                    importedCount,
                    skippedOrFailedCount
                )
            } else {
                getString(R.string.admin_coordinator_import_done_format, importedCount)
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            return
        }

        val uri = uris[index]
        val progress = ProgressDialogHelper.show(this, getString(R.string.admin_coordinator_preview_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                val preview = CoordinatorImportManager.previewImport(appContext, uri)
                progress.dismiss()
                if (isFinishing || isDestroyed) {
                    isBusy = false
                    return@launch
                }
                showCoordinatorImportConfirmDialog(
                    preview = preview,
                    queueIndex = index,
                    queueSize = uris.size,
                    onConfirm = { strategy ->
                        commitCoordinatorImportItem(
                            preview = preview,
                            strategy = strategy,
                            uris = uris,
                            index = index,
                            importedCount = importedCount,
                            skippedOrFailedCount = skippedOrFailedCount
                        )
                    },
                    onSkip = {
                        processNextImportItem(
                            uris = uris,
                            index = index + 1,
                            importedCount = importedCount,
                            skippedOrFailedCount = skippedOrFailedCount + 1
                        )
                    }
                )
            } catch (e: CancellationException) {
                progress.dismiss()
                isBusy = false
                throw e
            } catch (e: Exception) {
                progress.dismiss()
                Log.e(TAG, "Inlezen van inzending mislukt voor $uri", e)
                if (!isFinishing && !isDestroyed) {
                    val fileName = uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "bestand" }
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(
                            R.string.admin_coordinator_import_file_failed_format,
                            fileName,
                            e.message ?: getString(R.string.admin_load_failed)
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                    processNextImportItem(
                        uris = uris,
                        index = index + 1,
                        importedCount = importedCount,
                        skippedOrFailedCount = skippedOrFailedCount + 1
                    )
                } else {
                    isBusy = false
                }
            }
        }
    }

    private fun commitCoordinatorImportItem(
        preview: ImportPreview,
        strategy: ImportStrategy,
        uris: List<Uri>,
        index: Int,
        importedCount: Int,
        skippedOrFailedCount: Int
    ) {
        val progress = ProgressDialogHelper.show(this, getString(R.string.admin_coordinator_import_progress))
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                CoordinatorImportManager.commitImport(appContext, preview, strategy)
                progress.dismiss()
                if (!isFinishing && !isDestroyed) {
                    processNextImportItem(
                        uris = uris,
                        index = index + 1,
                        importedCount = importedCount + 1,
                        skippedOrFailedCount = skippedOrFailedCount
                    )
                } else {
                    isBusy = false
                }
            } catch (e: CancellationException) {
                progress.dismiss()
                isBusy = false
                throw e
            } catch (e: Exception) {
                progress.dismiss()
                Log.e(TAG, "Opslaan van inzending mislukt voor ${preview.sourceFileName}", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        getString(
                            R.string.admin_coordinator_import_file_failed_format,
                            preview.sourceFileName,
                            e.message ?: getString(R.string.admin_load_failed)
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                    processNextImportItem(
                        uris = uris,
                        index = index + 1,
                        importedCount = importedCount,
                        skippedOrFailedCount = skippedOrFailedCount + 1
                    )
                } else {
                    isBusy = false
                }
            }
        }
    }

    private fun showCoordinatorImportConfirmDialog(
        preview: ImportPreview,
        queueIndex: Int,
        queueSize: Int,
        onConfirm: (ImportStrategy) -> Unit,
        onSkip: () -> Unit
    ) {
        activeCoordinatorDialog?.dismiss()

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = layoutInflater.inflate(R.layout.dialog_coordinator_import_confirm, null, false)

        val statusBadge = view.findViewById<TextView>(R.id.tv_import_status_badge)
        val queueProgress = view.findViewById<TextView>(R.id.tv_import_queue_progress)
        val titleView = view.findViewById<TextView>(R.id.tv_import_title)
        val fileInfoView = view.findViewById<TextView>(R.id.tv_import_file_info)
        val incomingSummary = view.findViewById<TextView>(R.id.tv_import_incoming_summary)
        val incomingUtms = view.findViewById<TextView>(R.id.tv_import_incoming_utms)
        val existingContainer = view.findViewById<View>(R.id.container_import_existing_comparison)
        val existingSummary = view.findViewById<TextView>(R.id.tv_import_existing_summary)
        val warningBanner = view.findViewById<TextView>(R.id.tv_import_warning_banner)
        val strategyContainer = view.findViewById<View>(R.id.container_import_strategy)
        val strategyGroup = view.findViewById<RadioGroup>(R.id.rg_import_strategy)
        val rbMerge = view.findViewById<RadioButton>(R.id.rb_import_strategy_merge)
        val rbReplace = view.findViewById<RadioButton>(R.id.rb_import_strategy_replace)
        val rbNewObserver = view.findViewById<RadioButton>(R.id.rb_import_strategy_new_observer)
        val safeReplaceNote = view.findViewById<TextView>(R.id.tv_import_safe_replace_note)
        val btnConfirm = view.findViewById<MaterialButton>(R.id.btn_import_confirm_apply)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btn_import_confirm_cancel)

        if (queueSize > 1) {
            queueProgress.isVisible = true
            queueProgress.text = getString(
                R.string.admin_import_dialog_queue_format,
                queueIndex + 1,
                queueSize
            )
        } else {
            queueProgress.isVisible = false
        }

        when {
            preview.matchedExistingByIdentity -> {
                statusBadge.setText(R.string.admin_import_dialog_badge_identity_match)
                statusBadge.setBackgroundResource(R.drawable.bg_protocol_warning_banner)
                statusBadge.setTextColor(ContextCompat.getColor(this, R.color.vt5_orange))
            }
            preview.isUpdate -> {
                statusBadge.setText(R.string.admin_import_dialog_badge_update)
                statusBadge.setBackgroundResource(R.drawable.bg_vt5_glass_badge_improved)
                statusBadge.setTextColor(ContextCompat.getColor(this, R.color.vt5_glass_cyan_bright))
            }
            else -> {
                statusBadge.setText(R.string.admin_import_dialog_badge_new)
                statusBadge.setBackgroundResource(R.drawable.bg_vt5_glass_badge_new)
                statusBadge.setTextColor(ContextCompat.getColor(this, R.color.vt5_green))
            }
        }

        titleView.text = preview.observerName
        val scopeLabel = if (preview.isPartial) {
            getString(R.string.admin_scope_label_partial)
        } else {
            getString(R.string.admin_scope_label_full)
        }
        fileInfoView.text = getString(
            R.string.admin_import_dialog_file_info_format,
            preview.sourceFileName,
            scopeLabel,
            formatDateTime(preview.exportedAtMillis)
        )

        incomingSummary.text = getString(
            R.string.admin_import_dialog_stats_format,
            preview.observationCount,
            preview.stationVisitCount,
            preview.nullVisitCount,
            preview.simultaneousLinkCount,
            preview.countedUtmCodes.size
        )
        if (preview.countedUtmCodes.isNotEmpty()) {
            incomingUtms.isVisible = true
            incomingUtms.text = getString(
                R.string.admin_live_utms_format,
                formatUtmPreview(preview.countedUtmCodes)
            )
        } else {
            incomingUtms.isVisible = false
        }

        val existing = preview.existingSubmission
        if (existing != null) {
            existingContainer.isVisible = true
            existingSummary.text = getString(
                R.string.admin_import_dialog_existing_stats_format,
                existing.observerName,
                existing.observationCount,
                preview.existingStationVisitCount,
                preview.existingSimultaneousLinkCount,
                preview.existingCountedUtmCodes.size,
                formatDateTime(existing.importedAtMillis)
            )
        } else {
            existingContainer.isVisible = false
        }

        val needsStrategyChoice = existing != null && (preview.isPartial || preview.matchedExistingByIdentity)
        when {
            existing != null && preview.isPartial && preview.matchedExistingByIdentity -> {
                warningBanner.isVisible = true
                warningBanner.text = getString(
                    R.string.admin_import_dialog_warning_partial_and_identity,
                    existing.observerName
                )
                strategyContainer.isVisible = true
                rbMerge.isVisible = true
                rbReplace.isVisible = true
                rbNewObserver.isVisible = true
                rbMerge.isChecked = true
                safeReplaceNote.isVisible = false
            }
            existing != null && preview.isPartial -> {
                warningBanner.isVisible = true
                warningBanner.setText(R.string.admin_import_dialog_warning_partial)
                strategyContainer.isVisible = true
                rbMerge.isVisible = true
                rbReplace.isVisible = true
                rbNewObserver.isVisible = false
                rbMerge.isChecked = true
                safeReplaceNote.isVisible = false
            }
            existing != null && preview.matchedExistingByIdentity -> {
                warningBanner.isVisible = true
                warningBanner.text = getString(
                    R.string.admin_import_dialog_warning_identity,
                    existing.observerName
                )
                strategyContainer.isVisible = true
                rbMerge.isVisible = false
                rbReplace.isVisible = true
                rbNewObserver.isVisible = true
                rbReplace.isChecked = true
                safeReplaceNote.isVisible = false
            }
            existing != null -> {
                warningBanner.isVisible = false
                strategyContainer.isVisible = false
                safeReplaceNote.isVisible = true
            }
            preview.isPartial -> {
                warningBanner.isVisible = true
                warningBanner.setText(R.string.admin_import_dialog_warning_partial)
                strategyContainer.isVisible = false
                safeReplaceNote.isVisible = false
            }
            else -> {
                warningBanner.isVisible = false
                strategyContainer.isVisible = false
                safeReplaceNote.isVisible = false
            }
        }

        btnConfirm.setText(
            if (existing != null) {
                R.string.admin_import_dialog_confirm_update_button
            } else {
                R.string.admin_import_dialog_confirm_button
            }
        )

        var handled = false
        btnConfirm.setOnClickListener {
            if (handled) return@setOnClickListener
            handled = true
            val chosenStrategy = if (needsStrategyChoice) {
                when (strategyGroup.checkedRadioButtonId) {
                    R.id.rb_import_strategy_merge -> ImportStrategy.MERGE_PARTIAL
                    R.id.rb_import_strategy_new_observer -> ImportStrategy.IMPORT_AS_NEW_OBSERVER
                    else -> ImportStrategy.REPLACE_OBSERVER
                }
            } else {
                ImportStrategy.REPLACE_OBSERVER
            }
            dialog.dismiss()
            onConfirm(chosenStrategy)
        }
        btnCancel.setOnClickListener {
            if (handled) return@setOnClickListener
            handled = true
            dialog.dismiss()
            onSkip()
        }
        dialog.setOnCancelListener {
            if (!handled) {
                handled = true
                onSkip()
            }
        }
        dialog.setOnDismissListener {
            if (activeCoordinatorDialog === dialog) {
                activeCoordinatorDialog = null
            }
        }

        dialog.setContentView(view)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(false)
        configureFloatingGlassDialogWindow(dialog)
        activeCoordinatorDialog = dialog
        dialog.show()
    }

    private fun showDeleteSubmissionConfirmation(overview: CoordinatorSubmissionOverview) {
        if (isBusy) return
        activeCoordinatorDialog?.dismiss()

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = layoutInflater.inflate(R.layout.dialog_coordinator_delete_confirm, null, false)

        val messageView = view.findViewById<TextView>(R.id.tv_delete_confirm_message)
        val cancelButton = view.findViewById<MaterialButton>(R.id.btn_delete_confirm_cancel)
        val confirmButton = view.findViewById<MaterialButton>(R.id.btn_delete_confirm_ok)

        messageView.text = getString(
            R.string.admin_coordinator_delete_dialog_message_format,
            overview.submission.observerName,
            overview.submission.observationCount,
            overview.stationVisitCount,
            overview.simultaneousLinkCount
        )

        cancelButton.setOnClickListener { dialog.dismiss() }
        confirmButton.setOnClickListener {
            dialog.dismiss()
            deleteCoordinatorSubmission(overview)
        }
        dialog.setOnDismissListener {
            if (activeCoordinatorDialog === dialog) {
                activeCoordinatorDialog = null
            }
        }

        dialog.setContentView(view)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        configureFloatingGlassDialogWindow(dialog)
        activeCoordinatorDialog = dialog
        dialog.show()
    }

    private fun deleteCoordinatorSubmission(overview: CoordinatorSubmissionOverview) {
        if (isBusy) return
        isBusy = true
        setActionButtonsEnabled(false)
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                val deleted = CoordinatorImportManager.deleteSubmission(
                    appContext,
                    overview.submission.observerKey
                )
                val updatedList = CoordinatorImportManager.loadSubmissionOverviews(appContext)
                if (!isFinishing && !isDestroyed) {
                    bindCoordinatorSubmissions(updatedList)
                    if (deleted) {
                        Toast.makeText(
                            this@AdministrationActivity,
                            getString(
                                R.string.admin_coordinator_deleted_toast_format,
                                overview.submission.observerName
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Verwijderen van waarnemersinzending mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.admin_coordinator_delete_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setActionButtonsEnabled(true)
                }
            }
        }
    }

    private fun exportCoordinatorDataset(format: SurveyExportFormat) {
        if (isBusy) return
        val includeOwnData = binding.switchCoordinatorIncludeOwnData.isChecked
        isBusy = true
        setActionButtonsEnabled(false)
        val progressMessage = when (format) {
            SurveyExportFormat.CSV -> getString(R.string.observations_exporting_csv)
            SurveyExportFormat.GEOJSON -> getString(R.string.observations_exporting_geojson)
        }
        val progress = ProgressDialogHelper.show(this, progressMessage)
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                val result = SurveyExportManager.exportCoordinatorDataset(
                    context = appContext,
                    format = format,
                    includeOwnData = includeOwnData
                )
                if (isFinishing || isDestroyed) return@launch

                when (result) {
                    is SurveyExportResult.Empty -> {
                        Toast.makeText(
                            this@AdministrationActivity,
                            getString(R.string.admin_coordinator_consolidated_empty),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    is SurveyExportResult.SavedToSaf -> {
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
                        Toast.makeText(this@AdministrationActivity, message, Toast.LENGTH_LONG).show()
                    }
                    is SurveyExportResult.RequiresManualDestination -> {
                        progress.dismiss()
                        launchManualSurveyExportDestination(result.payload)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Geconsolideerde export (${format.name}) mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@AdministrationActivity,
                        e.message ?: getString(R.string.observations_export_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setActionButtonsEnabled(true)
                }
            }
        }
    }

    private fun configureFloatingGlassDialogWindow(dialog: Dialog) {
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val metrics = resources.displayMetrics
            val maxWidth = minOf(
                (metrics.widthPixels * 0.92f).toInt(),
                (520 * metrics.density).toInt()
            )
            setLayout(maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun formatDateTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "—"
        return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(epochMillis))
    }

    private fun formatUtmPreview(codes: List<String>): String {
        if (codes.size <= 10) return codes.joinToString(", ")
        return codes.take(10).joinToString(", ") + " (+${codes.size - 10})"
    }

    private inner class CoordinatorSubmissionAdapter(
        private val onDeleteClick: (CoordinatorSubmissionOverview) -> Unit
    ) : RecyclerView.Adapter<CoordinatorSubmissionAdapter.SubmissionViewHolder>() {

        private var items: List<CoordinatorSubmissionOverview> = emptyList()

        fun submitList(newItems: List<CoordinatorSubmissionOverview>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SubmissionViewHolder {
            val itemBinding = ItemCoordinatorSubmissionBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return SubmissionViewHolder(itemBinding)
        }

        override fun onBindViewHolder(holder: SubmissionViewHolder, position: Int) {
            holder.bind(items[position], isLast = position == items.lastIndex)
        }

        override fun getItemCount(): Int = items.size

        inner class SubmissionViewHolder(
            private val itemBinding: ItemCoordinatorSubmissionBinding
        ) : RecyclerView.ViewHolder(itemBinding.root) {

            fun bind(overview: CoordinatorSubmissionOverview, isLast: Boolean) {
                val sub = overview.submission
                val context = itemBinding.root.context

                itemBinding.tvSubmissionObserverName.text = sub.observerName

                val isPartial = sub.exportScope.equals(
                    CoordinatorSubmissionEntity.SCOPE_PARTIAL,
                    ignoreCase = true
                )
                itemBinding.tvSubmissionScopeBadge.setText(
                    if (isPartial) {
                        R.string.admin_coordinator_scope_partial_badge
                    } else {
                        R.string.admin_coordinator_scope_full_badge
                    }
                )
                itemBinding.tvSubmissionScopeBadge.setBackgroundResource(
                    if (isPartial) {
                        R.drawable.bg_protocol_warning_banner
                    } else {
                        R.drawable.bg_vt5_glass_badge_new
                    }
                )
                itemBinding.tvSubmissionScopeBadge.setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (isPartial) R.color.vt5_orange else R.color.vt5_green
                    )
                )

                val metaParts = buildList {
                    if (sub.observerEmail.isNotBlank()) add(sub.observerEmail)
                    if (sub.municipality.isNotBlank()) add(sub.municipality)
                    if (sub.sourceFileName.isNotBlank()) add(sub.sourceFileName)
                }
                itemBinding.tvSubmissionMeta.isVisible = metaParts.isNotEmpty()
                itemBinding.tvSubmissionMeta.text = metaParts.joinToString(" • ")

                itemBinding.tvSubmissionStats.text = context.getString(
                    R.string.admin_coordinator_submission_stats_format,
                    overview.countedUtmCodes.size,
                    sub.observationCount,
                    overview.stationVisitCount,
                    overview.simultaneousLinkCount
                )

                if (overview.countedUtmCodes.isNotEmpty()) {
                    itemBinding.tvSubmissionUtms.isVisible = true
                    itemBinding.tvSubmissionUtms.text = context.getString(
                        R.string.admin_live_utms_format,
                        formatUtmPreview(overview.countedUtmCodes)
                    )
                } else {
                    itemBinding.tvSubmissionUtms.isVisible = false
                }

                itemBinding.tvSubmissionUpdatedAt.text = context.getString(
                    R.string.admin_coordinator_submission_updated_format,
                    formatDateTime(sub.importedAtMillis)
                )

                itemBinding.btnSubmissionDelete.setOnClickListener {
                    onDeleteClick(overview)
                }

                (itemBinding.root.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin =
                    if (isLast) 0 else (10 * resources.displayMetrics.density).toInt()
            }
        }
    }

    private fun startHardResetFlow() {
        if (isBusy) return
        if (AthenaHardResetManager.isProtocolActive()) {
            Toast.makeText(
                this,
                getString(R.string.admin_hard_reset_blocked_protocol),
                Toast.LENGTH_LONG
            ).show()
            return
        }
        showHardResetConfirmStep(step = 1)
    }

    private fun showHardResetConfirmStep(step: Int) {
        if (AthenaHardResetManager.isProtocolActive()) {
            Toast.makeText(
                this,
                getString(R.string.admin_hard_reset_blocked_protocol),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val (badgeRes, titleRes, messageRes, confirmRes) = when (step) {
            1 -> listOf(
                R.string.admin_hard_reset_step_1_badge,
                R.string.admin_hard_reset_step_1_title,
                R.string.admin_hard_reset_step_1_message,
                R.string.admin_hard_reset_step_1_confirm
            )
            2 -> listOf(
                R.string.admin_hard_reset_step_2_badge,
                R.string.admin_hard_reset_step_2_title,
                R.string.admin_hard_reset_step_2_message,
                R.string.admin_hard_reset_step_2_confirm
            )
            else -> listOf(
                R.string.admin_hard_reset_step_3_badge,
                R.string.admin_hard_reset_step_3_title,
                R.string.admin_hard_reset_step_3_message,
                R.string.admin_hard_reset_step_3_confirm
            )
        }

        val dialogView = layoutInflater.inflate(R.layout.dialog_hard_reset_confirm, null)
        dialogView.findViewById<TextView>(R.id.tv_hard_reset_step_badge).setText(badgeRes)
        dialogView.findViewById<TextView>(R.id.tv_hard_reset_title).setText(titleRes)
        dialogView.findViewById<TextView>(R.id.tv_hard_reset_message).setText(messageRes)
        val btnCancel = dialogView.findViewById<com.google.android.material.button.MaterialButton>(
            R.id.btn_hard_reset_cancel
        )
        val btnConfirm = dialogView.findViewById<com.google.android.material.button.MaterialButton>(
            R.id.btn_hard_reset_confirm
        )
        btnConfirm.setText(confirmRes)

        val dialog = Dialog(this).apply {
            setContentView(dialogView)
            setCancelable(true)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.92f).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        btnConfirm.setOnClickListener {
            dialog.dismiss()
            if (step < 3) {
                showHardResetConfirmStep(step + 1)
            } else {
                executeHardResetAndRestart()
            }
        }
        dialog.show()
    }

    private fun executeHardResetAndRestart() {
        if (AthenaHardResetManager.isProtocolActive()) {
            Toast.makeText(
                this,
                getString(R.string.admin_hard_reset_blocked_protocol),
                Toast.LENGTH_LONG
            ).show()
            return
        }
        isBusy = true
        binding.btnAdminHardReset.isEnabled = false
        lifecycleScope.launch {
            val success = AthenaHardResetManager.performHardReset(this@AdministrationActivity)
            if (success) {
                AthenaHardResetManager.restartApp(this@AdministrationActivity)
            } else {
                isBusy = false
                binding.btnAdminHardReset.isEnabled = true
                Toast.makeText(
                    this@AdministrationActivity,
                    getString(R.string.admin_hard_reset_blocked_protocol),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
