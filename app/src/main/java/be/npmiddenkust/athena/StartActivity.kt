package be.npmiddenkust.athena

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Patterns
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

class StartActivity : AppCompatActivity() {
    private class StartViews(val root: FrameLayout) {
        val startBlur: ImageView = root.findViewById(R.id.start_blur)
        val navigation: FloatingActionButton = root.findViewById(R.id.start_navigation)
        val settings: FloatingActionButton = root.findViewById(R.id.profile_settings)
        val profileSummary: TextView = root.findViewById(R.id.profile_summary)
        val saveAndContinue: MaterialButton = root.findViewById(R.id.save_and_continue)
        val exitApp: MaterialButton = root.findViewById(R.id.exit_app)
        val checkUpdates: MaterialButton = root.findViewById(R.id.check_updates)
        val updateAvailableBadge: TextView = root.findViewById(R.id.update_available_badge)
    }

    private var _views: StartViews? = null
    private val views get() = checkNotNull(_views)
    private var availableUpdate: AvailableAppUpdate? = null
    private var pendingApk: java.io.File? = null
    private var currentProfile = UserProfile()
    private var updateExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var isClosing = false
    private var updateCheckProgress: AlertDialog? = null
    private var safeExitProgress: AlertDialog? = null

    private val installSourceSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val apk = pendingApk
            if (apk != null && AppUpdateManager.canInstallPackages(this)) {
                openInstaller(apk)
            } else if (apk != null) {
                Toast.makeText(this, "Installatietoestemming is niet verleend", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContentView(R.layout.activity_start)
        _views = StartViews(findViewById(R.id.start_root))
        applyBackdropBlur(views.startBlur)

        ViewCompat.setOnApplyWindowInsetsListener(views.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        views.saveAndContinue.setOnClickListener { saveProfileAndContinue() }
        views.navigation.setOnClickListener {
            startActivity(Intent(this, AssignedRouteActivity::class.java))
        }
        views.settings.setOnClickListener { showProfileSettings() }
        views.exitApp.setOnClickListener { closeApplication() }
        views.checkUpdates.setOnClickListener {
            val update = availableUpdate
            if (update != null) showUpdateAvailable(update)
            else checkForAppUpdate(showUpToDate = true)
        }
        loadSavedProfile()
    }

    override fun onResume() {
        super.onResume()
        checkForAppUpdate(showUpToDate = false)
    }

    private fun checkForAppUpdate(showUpToDate: Boolean) {
        if (showUpToDate && updateCheckProgress?.isShowing != true) {
            updateCheckProgress = ProgressDialogHelper.show(this, "Op updates controleren…")
        }
        updateExecutor.execute {
            try {
                val update = AppUpdateManager.checkForUpdate(this, force = true)
                runOnUiThread {
                    if (showUpToDate) {
                        updateCheckProgress?.dismiss()
                        updateCheckProgress = null
                    }
                    if (isFinishing || isDestroyed || isClosing) return@runOnUiThread
                    availableUpdate = update
                    views.updateAvailableBadge.visibility =
                        if (update != null) android.view.View.VISIBLE else android.view.View.GONE
                    if (update == null && showUpToDate) {
                        Toast.makeText(
                            this,
                            "Geen nieuwere Athena-versie gevonden",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (showUpToDate) {
                        updateCheckProgress?.dismiss()
                        updateCheckProgress = null
                    }
                    if (isFinishing || isDestroyed || isClosing) return@runOnUiThread
                    Toast.makeText(
                        this,
                        error.message ?: "Updatecontrole mislukt",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun showUpdateAvailable(update: AvailableAppUpdate) {
        AlertDialog.Builder(this)
            .setTitle("Nieuwe Athena-versie")
            .setMessage("${update.versionName} (build ${update.buildNumber}) is beschikbaar.")
            .setNegativeButton("Later", null)
            .setPositiveButton("Download en installeer") { _, _ ->
                downloadAndInstall(update)
            }
            .show()
    }

    private fun downloadAndInstall(update: AvailableAppUpdate) {
        val progress = ProgressDialogHelper.show(this, "Update downloaden…")
        updateExecutor.execute {
            try {
                val apk = AppUpdateManager.downloadApk(this, update)
                runOnUiThread {
                    if (isFinishing || isDestroyed || isClosing) return@runOnUiThread
                    progress.dismiss()
                    pendingApk = apk
                    if (!AppUpdateManager.canInstallPackages(this)) {
                        installSourceSettings.launch(
                            AppUpdateManager.installSourceSettingsIntent(this)
                        )
                    } else {
                        openInstaller(apk)
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed || isClosing) return@runOnUiThread
                    progress.dismiss()
                    Toast.makeText(
                        this,
                        error.message ?: "Download of installatie mislukt",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun openInstaller(apk: java.io.File) {
        pendingApk = null
        val uri = androidx.core.content.FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(intent)
    }

    private fun loadSavedProfile() {
        lifecycleScope.launch {
            try {
                currentProfile = UserProfileStore.read(this@StartActivity)
                updateProfileSummary()
                if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) {
                    intent.removeExtra(EXTRA_OPEN_SETTINGS)
                    displayProfileSettings(currentProfile)
                }
            } catch (error: IOException) {
                Toast.makeText(
                    this@StartActivity,
                    "Opgeslagen gegevens konden niet worden geladen",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun saveProfileAndContinue() {
        val progress = ProgressDialogHelper.show(this, "Basisgegevens laden…")
        lifecycleScope.launch {
            try {
                currentProfile = UserProfileStore.read(this@StartActivity)
                progress.dismiss()
                updateProfileSummary()
                if (!isProfileComplete(currentProfile) ||
                    currentProfile.assignedUtmBlocks.isEmpty()
                ) {
                    Toast.makeText(
                        this@StartActivity,
                        if (!isProfileComplete(currentProfile)) {
                            "Vul eerst je persoonsgegevens in via Instellingen."
                        } else {
                            "Voeg eerst minstens één UTM-hok toe via Instellingen."
                        },
                        Toast.LENGTH_LONG
                    ).show()
                    showProfileSettings(currentProfile)
                } else {
                    openMainActivity()
                }
            } catch (error: IOException) {
                progress.dismiss()
                Toast.makeText(
                    this@StartActivity,
                    "Basisgegevens konden niet worden geladen",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun showProfileSettings(profile: UserProfile? = null) {
        if (profile != null) {
            displayProfileSettings(profile)
            return
        }
        val progress = ProgressDialogHelper.show(this, "Basisgegevens laden…")
        lifecycleScope.launch {
            try {
                currentProfile = UserProfileStore.read(this@StartActivity)
                progress.dismiss()
                displayProfileSettings(currentProfile)
            } catch (error: IOException) {
                progress.dismiss()
                Toast.makeText(
                    this@StartActivity,
                    "Basisgegevens konden niet worden geladen",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun displayProfileSettings(profile: UserProfile) {
        val content = layoutInflater.inflate(R.layout.dialog_profile_settings, null, false)
        val fullName = content.findViewById<TextInputEditText>(R.id.full_name_input)
        val street = content.findViewById<TextInputEditText>(R.id.street_input)
        val postalCode = content.findViewById<TextInputEditText>(R.id.postal_code_input)
        val municipality = content.findViewById<TextInputEditText>(R.id.municipality_input)
        val phone = content.findViewById<TextInputEditText>(R.id.phone_input)
        val email = content.findViewById<TextInputEditText>(R.id.email_input)
        val assignedBlockInput = content.findViewById<TextInputEditText>(R.id.assigned_block_input)
        val fullNameLayout = content.findViewById<TextInputLayout>(R.id.full_name_layout)
        val streetLayout = content.findViewById<TextInputLayout>(R.id.street_layout)
        val postalCodeLayout = content.findViewById<TextInputLayout>(R.id.postal_code_layout)
        val municipalityLayout = content.findViewById<TextInputLayout>(R.id.municipality_layout)
        val phoneLayout = content.findViewById<TextInputLayout>(R.id.phone_layout)
        val emailLayout = content.findViewById<TextInputLayout>(R.id.email_layout)
        val assignedBlockLayout = content.findViewById<TextInputLayout>(R.id.assigned_block_layout)
        val assignedBlocksList = content.findViewById<ChipGroup>(R.id.assigned_blocks_list)
        val assignedBlocksSelectionStatus =
            content.findViewById<TextView>(R.id.assigned_blocks_selection_status)
        val addAssignedBlock = content.findViewById<MaterialButton>(R.id.add_assigned_block)
        val generateAssignedRoute =
            content.findViewById<MaterialButton>(R.id.generate_assigned_route)
        val routeGenerationStatus =
            content.findViewById<TextView>(R.id.route_generation_status)
        val homeLocationStatus = content.findViewById<TextView>(R.id.home_location_status)
        val saveHomeLocationButton =
            content.findViewById<MaterialButton>(R.id.save_home_location)
        val assignedBlocks = profile.assignedUtmBlocks.toMutableSet()
        val selectedAssignedBlocks = assignedBlocks.toMutableSet()
        var savedHomeLocation = profile.homeLocation
        val settingsScroll = content as android.widget.ScrollView

        fullName.setText(profile.fullName)
        street.setText(profile.streetAndNumber)
        postalCode.setText(profile.postalCode)
        municipality.setText(profile.municipality)
        phone.setText(profile.phone)
        email.setText(profile.email)

        fun renderHomeLocation() {
            val home = savedHomeLocation
            homeLocationStatus.text = if (home == null) {
                "Sla je woonadres eenmalig op als vertrekpunt Thuis."
            } else {
                String.format(
                    Locale.getDefault(),
                    "Thuis opgeslagen: %s (%.5f, %.5f)",
                    home.addressLabel,
                    home.latitude,
                    home.longitude
                )
            }
            saveHomeLocationButton.setText(
                if (home == null) "Woonadres opslaan als Thuis" else "Thuis bijwerken"
            )
        }

        renderHomeLocation()

        fun updateAssignedBlockSelectionStatus() {
            assignedBlocksSelectionStatus.text =
                "${selectedAssignedBlocks.size} van ${assignedBlocks.size} UTM-hokken geselecteerd voor deze route"
            generateAssignedRoute.isEnabled = selectedAssignedBlocks.isNotEmpty()
        }

        fun renderAssignedBlocks() {
            assignedBlocksList.removeAllViews()
            assignedBlocks.sorted().forEach { code ->
                val block = UtmUtil.parseAssignedBlock(code)
                val label = block?.let { "${code.take(3)} ${it.displayCode}" } ?: code
                val chip = layoutInflater.inflate(
                    R.layout.view_chip,
                    assignedBlocksList,
                    false
                ) as Chip
                chip.apply {
                    text = label
                    isCheckable = true
                    isChecked = code in selectedAssignedBlocks
                    isCloseIconVisible = true
                    contentDescription = "Selecteer UTM-hok $label voor deze route"
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) {
                            selectedAssignedBlocks.add(code)
                        } else {
                            selectedAssignedBlocks.remove(code)
                        }
                        updateAssignedBlockSelectionStatus()
                    }
                    setOnCloseIconClickListener {
                        assignedBlocks.remove(code)
                        selectedAssignedBlocks.remove(code)
                        renderAssignedBlocks()
                    }
                }
                assignedBlocksList.addView(chip)
            }
            updateAssignedBlockSelectionStatus()
        }

        renderAssignedBlocks()
        addAssignedBlock.setOnClickListener {
            val block = UtmUtil.parseAssignedBlock(
                assignedBlockInput.text?.toString().orEmpty()
            )
            if (block == null) {
                assignedBlockLayout.error =
                    "Gebruik een code zoals DS9876 of 31U DS9876 (1 km)"
                return@setOnClickListener
            }
            if (!assignedBlocks.add(block.code)) {
                assignedBlockLayout.error = "Dit hok is al toegevoegd"
                return@setOnClickListener
            }
            selectedAssignedBlocks.add(block.code)
            assignedBlockLayout.error = null
            assignedBlockInput.text?.clear()
            renderAssignedBlocks()
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Instellingen")
            .setView(content)
            .setNegativeButton("Annuleren", null)
            .setPositiveButton("Bewaren", null)
            .create()
        saveHomeLocationButton.setOnClickListener {
            val enteredStreet = street.text?.toString()?.trim().orEmpty()
            val enteredPostalCode = postalCode.text?.toString()?.trim().orEmpty()
            val enteredMunicipality = municipality.text?.toString()?.trim().orEmpty()
            if (enteredStreet.isBlank() || enteredPostalCode.isBlank() ||
                enteredMunicipality.isBlank()
            ) {
                streetLayout.error = if (enteredStreet.isBlank()) "Vul straat en nummer in" else null
                postalCodeLayout.error =
                    if (enteredPostalCode.isBlank()) "Vul je postnummer in" else null
                municipalityLayout.error =
                    if (enteredMunicipality.isBlank()) "Vul je woonplaats in" else null
                return@setOnClickListener
            }
            saveHomeLocationButton.isEnabled = false
            val progress = ProgressDialogHelper.show(this, "Thuislocatie opzoeken…")
            lifecycleScope.launch {
                try {
                    val location = withContext(Dispatchers.IO) {
                        HomeAddressGeocoder.geocode(
                            enteredStreet,
                            enteredPostalCode,
                            enteredMunicipality
                        )
                    }
                    UserProfileStore.saveHomeLocation(this@StartActivity, location)
                    ProjectDataJsonStore.syncAsync(this@StartActivity)
                    savedHomeLocation = location
                    currentProfile = currentProfile.copy(homeLocation = location)
                    renderHomeLocation()
                    Toast.makeText(
                        this@StartActivity,
                        "Vertrekplaats Thuis opgeslagen",
                        Toast.LENGTH_LONG
                    ).show()
                } catch (error: Exception) {
                    android.util.Log.e("StartActivity", "Thuislocatie opslaan mislukt", error)
                    Toast.makeText(
                        this@StartActivity,
                        error.message ?: "Thuislocatie kon niet worden opgeslagen",
                        Toast.LENGTH_LONG
                    ).show()
                } finally {
                    progress.dismiss()
                    saveHomeLocationButton.isEnabled = true
                }
            }
        }
        generateAssignedRoute.setOnClickListener {
            if (savedHomeLocation == null) {
                homeLocationStatus.text =
                    "Sla eerst je woonadres op als vertrekpunt Thuis."
                settingsScroll.post {
                    settingsScroll.smoothScrollTo(0, homeLocationStatus.top)
                }
                Toast.makeText(
                    this,
                    "Sla eerst je woonadres op als vertrekpunt Thuis.",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }
            if (!assignedBlockInput.text.isNullOrBlank()) {
                assignedBlockLayout.error = "Voeg dit hok eerst toe met de knop hierboven"
                settingsScroll.post {
                    settingsScroll.smoothScrollTo(0, assignedBlockLayout.top)
                }
                return@setOnClickListener
            }
            if (assignedBlocks.isEmpty()) {
                assignedBlockLayout.error = "Voeg minstens één UTM-hok toe"
                settingsScroll.post {
                    settingsScroll.smoothScrollTo(0, assignedBlockLayout.top)
                }
                return@setOnClickListener
            }
            if (selectedAssignedBlocks.isEmpty()) {
                routeGenerationStatus.text = "Selecteer minstens één UTM-hok voor deze route."
                settingsScroll.post {
                    settingsScroll.smoothScrollTo(0, assignedBlocksList.top)
                }
                return@setOnClickListener
            }
            val selectedBlocksForRoute = selectedAssignedBlocks.toSet()
            val routeProfile = profile.copy(assignedUtmBlocks = assignedBlocks.toSet())
            generateAssignedRoute.isEnabled = false
            routeGenerationStatus.text = "UTM-hokken opslaan en routekaart openen…"
            val progress = ProgressDialogHelper.show(this, "UTM-hokken opslaan…")
            lifecycleScope.launch {
                try {
                    UserProfileStore.save(this@StartActivity, routeProfile)
                    currentProfile = routeProfile
                    progress.dismiss()
                    generateAssignedRoute.isEnabled = true
                    startActivity(
                        Intent(this@StartActivity, AssignedRouteActivity::class.java).putStringArrayListExtra(
                            AssignedRouteActivity.EXTRA_SELECTED_BLOCK_CODES,
                            ArrayList(selectedBlocksForRoute.sorted())
                        )
                    )
                } catch (error: IOException) {
                    progress.dismiss()
                    generateAssignedRoute.isEnabled = true
                    android.util.Log.e("StartActivity", "UTM-hokken voor route opslaan mislukt", error)
                    routeGenerationStatus.text =
                        error.message ?: "De routekaart kon niet worden geopend."
                    Toast.makeText(
                        this@StartActivity,
                        routeGenerationStatus.text,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (!assignedBlockInput.text.isNullOrBlank()) {
                    assignedBlockLayout.error = "Voeg dit hok eerst toe met de knop hierboven"
                    return@setOnClickListener
                }
                val enteredEmail = email.text?.toString()?.trim().orEmpty()
                fullNameLayout.error = if (fullName.text.isNullOrBlank()) "Vul je volledige naam in" else null
                streetLayout.error = if (street.text.isNullOrBlank()) "Vul straat en nummer in" else null
                postalCodeLayout.error = if (postalCode.text.isNullOrBlank()) "Vul je postnummer in" else null
                municipalityLayout.error = if (municipality.text.isNullOrBlank()) "Vul je woonplaats in" else null
                phoneLayout.error = if (phone.text.isNullOrBlank()) "Vul je telefoonnummer of GSM in" else null
                emailLayout.error = when {
                    enteredEmail.isBlank() -> "Vul je e-mailadres in"
                    !Patterns.EMAIL_ADDRESS.matcher(enteredEmail).matches() -> "Vul een geldig e-mailadres in"
                    else -> null
                }
                val invalid = listOf(
                    fullNameLayout, streetLayout, postalCodeLayout,
                    municipalityLayout, phoneLayout, emailLayout
                ).any { it.error != null }
                if (invalid) return@setOnClickListener

                val savedProfile = UserProfile(
                    fullName = fullName.text?.toString()?.trim().orEmpty(),
                    streetAndNumber = street.text?.toString()?.trim().orEmpty(),
                    postalCode = postalCode.text?.toString()?.trim().orEmpty(),
                    municipality = municipality.text?.toString()?.trim().orEmpty(),
                    email = enteredEmail,
                    phone = phone.text?.toString()?.trim().orEmpty(),
                    assignedUtmBlocks = assignedBlocks.toSet(),
                    assignedQuadrants = profile.assignedQuadrants,
                    homeLocation = savedHomeLocation
                )
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                val savingProgress = ProgressDialogHelper.show(
                    this@StartActivity,
                    "Instellingen bewaren…"
                )
                lifecycleScope.launch {
                    try {
                        UserProfileStore.save(this@StartActivity, savedProfile)
                        ProjectDataJsonStore.syncAsync(this@StartActivity)
                        currentProfile = savedProfile
                        updateProfileSummary()
                        savingProgress.dismiss()
                        dialog.dismiss()
                        Toast.makeText(
                            this@StartActivity,
                            "Instellingen bewaard op dit toestel",
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (error: IOException) {
                        savingProgress.dismiss()
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                        Toast.makeText(
                            this@StartActivity,
                            "Basisgegevens konden niet worden opgeslagen",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun isProfileComplete(profile: UserProfile): Boolean =
        UserProfileStore.isComplete(profile)

    private fun updateProfileSummary() {
        views.profileSummary.text = when {
            !isProfileComplete(currentProfile) ->
                "Stel je persoonsgegevens in via Instellingen."
            currentProfile.assignedUtmBlocks.isEmpty() ->
                "Voeg minstens één UTM-hok toe via Instellingen."
            else -> "Je gegevens en UTM-hokken zijn ingesteld."
        }
    }

    private fun openMainActivity() {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        )
        finish()
    }

    private fun closeApplication() {
        if (isClosing) return
        isClosing = true
        views.exitApp.isEnabled = false
        views.exitApp.setText("Gegevens veilig wegschrijven…")
        safeExitProgress = ProgressDialogHelper.show(
            this,
            "Gegevens veilig wegschrijven…"
        )
        val context = applicationContext
        val executor = updateExecutor
        executor.shutdownNow()
        Thread({
            try {
                if (!executor.awaitTermination(60, TimeUnit.SECONDS)) {
                    throw IOException("De updatecontrole wordt nog niet afgesloten")
                }
                SurveyDatabaseProvider.flushAndClose()
                kotlinx.coroutines.runBlocking { UserProfileStore.flush(context) }
                flushSharedPreferences(context)
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    finishAndRemoveTask()
                    Handler(Looper.getMainLooper()).postDelayed({
                        android.os.Process.killProcess(android.os.Process.myPid())
                    }, 300L)
                }
            } catch (error: Exception) {
                android.util.Log.e("StartActivity", "Athena veilig afsluiten mislukt", error)
                SurveyDatabaseProvider.resumeAfterFailedClose()
                runOnUiThread {
                    if (isDestroyed || isFinishing) return@runOnUiThread
                    safeExitProgress?.dismiss()
                    safeExitProgress = null
                    updateExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
                    isClosing = false
                    views.exitApp.isEnabled = true
                    views.exitApp.setText(R.string.exit_app)
                    Toast.makeText(
                        this,
                        "Gegevens konden niet veilig worden weggeschreven. Probeer opnieuw.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }, "athena-safe-exit").start()
    }

    private fun flushSharedPreferences(context: android.content.Context) {
        listOf("athena_storage", "app_updates", "survey_state").forEach { name ->
            val saved = context.getSharedPreferences(name, MODE_PRIVATE).edit().commit()
            if (!saved) throw IOException("Voorkeuren '$name' konden niet worden weggeschreven")
        }
    }

    override fun onDestroy() {
        updateExecutor.shutdownNow()
        updateCheckProgress?.dismiss()
        safeExitProgress?.dismiss()
        _views?.root?.let { ViewCompat.setOnApplyWindowInsetsListener(it, null) }
        _views = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "be.npmiddenkust.athena.OPEN_SETTINGS"
    }
}
