package be.npmiddenkust.athena

import android.Manifest
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.location.Location
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.Window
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
import be.npmiddenkust.athena.databinding.ActivitySettingsBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

class SettingsActivity : AppCompatActivity() {

    private companion object {
        const val TAG = "SettingsActivity"
    }

    private lateinit var binding: ActivitySettingsBinding
    private var currentProfile: UserProfile = UserProfile()
    private val assignedBlocks: MutableSet<String> = linkedSetOf()
    private var activeDialog: Dialog? = null
    private var isBusy: Boolean = false

    private val utmPickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val selected = result.data
                ?.getStringArrayListExtra(UtmBlockPickerMapActivity.EXTRA_SELECTED_UTM_BLOCKS)
                ?: return@registerForActivityResult
            val cleaned = selected
                .mapNotNull { UtmUtil.parseAssignedBlock(it)?.code }
                .toSet()
            persistAssignedBlocks(cleaned, showSavedToast = true)
        }

    private val homeLocationPickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val data = result.data ?: return@registerForActivityResult
            val lat = data.getDoubleExtra(HomeLocationPickerMapActivity.EXTRA_LATITUDE, Double.NaN)
            val lon = data.getDoubleExtra(HomeLocationPickerMapActivity.EXTRA_LONGITUDE, Double.NaN)
            val label = data.getStringExtra(HomeLocationPickerMapActivity.EXTRA_ADDRESS_LABEL)
                .orEmpty()
                .trim()
            if (!lat.isFinite() || !lon.isFinite()) return@registerForActivityResult
            val fallbackLabel = buildCoordinateHomeLabel(lat, lon, fromMap = true)
            saveHomeLocation(
                HomeLocation(
                    latitude = lat,
                    longitude = lon,
                    addressLabel = label.ifBlank { fallbackLabel }
                )
            )
        }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                proposeCurrentGpsHomeLocation()
            } else {
                showNoGpsHomeProposalDialog(permissionDenied = true)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyBackdropBlur(binding.settingsBlur)

        ViewCompat.setOnApplyWindowInsetsListener(binding.settingsForeground) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupListeners()
        loadProfile()
    }

    override fun onResume() {
        super.onResume()
        if (binding.settingsScroll.isVisible) {
            refreshProfileQuietly()
        }
    }

    override fun onDestroy() {
        activeDialog?.dismiss()
        activeDialog = null
        super.onDestroy()
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.assignedBlockInput.doAfterTextChanged {
            binding.assignedBlockLayout.error = null
        }

        binding.btnPickUtmOnMap.setOnClickListener {
            if (isBusy) return@setOnClickListener
            openUtmBlockPicker()
        }

        binding.addAssignedBlock.setOnClickListener {
            if (isBusy) return@setOnClickListener
            handleManualAddUtmBlock()
        }

        binding.saveHomeLocation.setOnClickListener {
            if (isBusy) return@setOnClickListener
            handleUpdateHomeLocationClick()
        }

        binding.btnPickHomeOnMap.setOnClickListener {
            if (isBusy) return@setOnClickListener
            openHomeLocationPicker(
                initialLat = currentProfile.homeLocation?.latitude,
                initialLon = currentProfile.homeLocation?.longitude
            )
        }

        binding.btnOpenAdminProfile.setOnClickListener {
            startActivity(
                Intent(this, AdministrationActivity::class.java)
                    .putExtra(AdministrationActivity.EXTRA_FOCUS_PROFILE, true)
            )
        }
    }

    private fun loadProfile() {
        binding.settingsLoading.isVisible = true
        binding.settingsScroll.isVisible = false
        lifecycleScope.launch {
            try {
                currentProfile = UserProfileStore.read(applicationContext)
                if (isFinishing || isDestroyed) return@launch
                assignedBlocks.clear()
                assignedBlocks.addAll(currentProfile.assignedUtmBlocks)
                renderAll()
                binding.settingsLoading.isVisible = false
                binding.settingsScroll.isVisible = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.e(TAG, "Instellingen laden mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    binding.settingsLoading.isVisible = false
                    binding.settingsScroll.isVisible = true
                    Toast.makeText(
                        this@SettingsActivity,
                        getString(R.string.profile_base_load_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun refreshProfileQuietly() {
        lifecycleScope.launch {
            try {
                val latest = UserProfileStore.read(applicationContext)
                if (isFinishing || isDestroyed) return@launch
                currentProfile = latest
                assignedBlocks.clear()
                assignedBlocks.addAll(latest.assignedUtmBlocks)
                renderAll()
            } catch (_: IOException) {
                // Stil negeren bij achtergrondverversing
            }
        }
    }

    private fun renderAll() {
        renderAssignedBlocks()
        renderHomeLocation()
        renderProfileSummary()
    }

    private fun renderAssignedBlocks() {
        binding.assignedBlocksList.removeAllViews()
        assignedBlocks.sorted().forEach { code ->
            val block = UtmUtil.parseAssignedBlock(code)
            val label = block?.let { "${code.take(3)} ${it.displayCode}" } ?: code
            val chip = layoutInflater.inflate(
                R.layout.view_chip,
                binding.assignedBlocksList,
                false
            ) as Chip
            chip.apply {
                text = label
                isCheckable = false
                isCloseIconVisible = true
                contentDescription = getString(R.string.profile_utm_chip_desc, label)
                setOnCloseIconClickListener {
                    if (isBusy) return@setOnCloseIconClickListener
                    val updated = assignedBlocks.toMutableSet().apply { remove(code) }
                    persistAssignedBlocks(updated, showSavedToast = false)
                }
            }
            binding.assignedBlocksList.addView(chip)
        }
        binding.assignedBlocksSelectionStatus.text = if (assignedBlocks.isEmpty()) {
            getString(R.string.profile_utm_none_assigned)
        } else {
            getString(R.string.profile_utm_assigned_count_format, assignedBlocks.size)
        }
    }

    private fun renderHomeLocation() {
        val home = currentProfile.homeLocation
        binding.homeLocationStatus.text = if (home == null) {
            getString(R.string.profile_home_location_prompt)
        } else {
            getString(
                R.string.profile_home_location_saved_format,
                home.addressLabel,
                home.latitude,
                home.longitude
            )
        }
        binding.saveHomeLocation.setText(
            if (home == null) {
                R.string.profile_home_save_button
            } else {
                R.string.profile_home_update_button
            }
        )
    }

    private fun renderProfileSummary() {
        if (UserProfileStore.isComplete(currentProfile)) {
            val roleLabel = if (currentProfile.role == UserRole.PROJECT_COORDINATOR) {
                getString(R.string.profile_role_coordinator)
            } else {
                getString(R.string.profile_role_observer)
            }
            binding.tvSettingsProfileSummary.text = getString(
                R.string.settings_profile_card_summary_complete,
                currentProfile.fullName.trim(),
                currentProfile.email.trim(),
                roleLabel
            )
            binding.tvSettingsProfileSummary.setTextColor(
                ContextCompat.getColor(this, R.color.vt5_glass_subtitle_text)
            )
        } else {
            binding.tvSettingsProfileSummary.text =
                getString(R.string.settings_profile_card_summary_incomplete)
            binding.tvSettingsProfileSummary.setTextColor(
                ContextCompat.getColor(this, R.color.vt5_orange)
            )
        }
    }

    private fun handleManualAddUtmBlock() {
        val block = UtmUtil.parseAssignedBlock(
            binding.assignedBlockInput.text?.toString().orEmpty()
        )
        if (block == null) {
            binding.assignedBlockLayout.error = getString(R.string.profile_utm_invalid_code)
            return
        }
        if (block.code in assignedBlocks) {
            binding.assignedBlockLayout.error = getString(R.string.profile_utm_duplicate_code)
            return
        }
        binding.assignedBlockLayout.error = null
        binding.assignedBlockInput.text?.clear()
        val updated = assignedBlocks.toMutableSet().apply { add(block.code) }
        persistAssignedBlocks(updated, showSavedToast = true)
    }

    private fun persistAssignedBlocks(updatedBlocks: Set<String>, showSavedToast: Boolean) {
        isBusy = true
        setControlsEnabled(false)
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                UserProfileStore.saveAssignedUtmBlocks(appContext, updatedBlocks)
                ProjectDataJsonStore.syncAsync(appContext)
                currentProfile = UserProfileStore.read(appContext)
                if (!isFinishing && !isDestroyed) {
                    assignedBlocks.clear()
                    assignedBlocks.addAll(currentProfile.assignedUtmBlocks)
                    renderAssignedBlocks()
                    if (showSavedToast) {
                        Toast.makeText(
                            this@SettingsActivity,
                            getString(R.string.profile_utm_updated_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "UTM-hokken opslaan mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@SettingsActivity,
                        getString(R.string.profile_save_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setControlsEnabled(true)
                }
            }
        }
    }

    private fun openUtmBlockPicker() {
        val intent = Intent(this, UtmBlockPickerMapActivity::class.java).apply {
            putStringArrayListExtra(
                UtmBlockPickerMapActivity.EXTRA_SELECTED_UTM_BLOCKS,
                ArrayList(assignedBlocks.sorted())
            )
            currentProfile.homeLocation?.let { home ->
                putExtra(UtmBlockPickerMapActivity.EXTRA_HOME_LATITUDE, home.latitude)
                putExtra(UtmBlockPickerMapActivity.EXTRA_HOME_LONGITUDE, home.longitude)
            }
        }
        utmPickerLauncher.launch(intent)
    }

    private fun openHomeLocationPicker(initialLat: Double?, initialLon: Double?) {
        val intent = Intent(this, HomeLocationPickerMapActivity::class.java).apply {
            if (initialLat != null && initialLon != null &&
                initialLat.isFinite() && initialLon.isFinite()
            ) {
                putExtra(HomeLocationPickerMapActivity.EXTRA_INITIAL_LATITUDE, initialLat)
                putExtra(HomeLocationPickerMapActivity.EXTRA_INITIAL_LONGITUDE, initialLon)
            }
        }
        homeLocationPickerLauncher.launch(intent)
    }

    private fun hasCompleteAddress(profile: UserProfile): Boolean =
        profile.streetAndNumber.isNotBlank() &&
            profile.postalCode.isNotBlank() &&
            profile.municipality.isNotBlank()

    private fun handleUpdateHomeLocationClick() {
        if (!hasCompleteAddress(currentProfile)) {
            // Geen adres ingevuld: stel initieel altijd de huidige locatie voor (+ optie kaart).
            if (DeviceLocationHelper.hasLocationPermission(this)) {
                proposeCurrentGpsHomeLocation()
            } else {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        } else {
            showHomeMethodSelectionDialog()
        }
    }

    private fun proposeCurrentGpsHomeLocation() {
        isBusy = true
        setControlsEnabled(false)
        val progress = ProgressDialogHelper.show(this, getString(R.string.profile_home_gps_progress))
        lifecycleScope.launch {
            val location: Location? = try {
                DeviceLocationHelper.fetchCurrentLocation(applicationContext)
            } catch (e: CancellationException) {
                progress.dismiss()
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Huidige locatie bepalen mislukt", e)
                null
            } finally {
                progress.dismiss()
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setControlsEnabled(true)
                }
            }

            if (isFinishing || isDestroyed) return@launch
            if (location != null) {
                showGpsProposalDialog(location)
            } else {
                showNoGpsHomeProposalDialog(permissionDenied = false)
            }
        }
    }

    private fun showGpsProposalDialog(location: Location) {
        val lat = location.latitude
        val lon = location.longitude
        val label = buildCoordinateHomeLabel(lat, lon, fromMap = false)
        val coordsDetail = String.format(Locale.US, "%s (%.5f, %.5f)", label, lat, lon)
        showGlassHomeOptionsDialog(
            message = getString(R.string.settings_home_gps_proposal_message, coordsDetail),
            primaryText = getString(R.string.settings_home_use_current_location),
            onPrimary = {
                saveHomeLocation(HomeLocation(lat, lon, label))
            },
            secondaryText = getString(R.string.settings_home_pick_map_option),
            onSecondary = {
                openHomeLocationPicker(initialLat = lat, initialLon = lon)
            },
            tertiaryText = null,
            onTertiary = null
        )
    }

    private fun showNoGpsHomeProposalDialog(permissionDenied: Boolean) {
        val message = if (permissionDenied) {
            getString(R.string.settings_home_gps_permission_denied)
        } else {
            getString(R.string.settings_home_gps_proposal_no_fix)
        }
        showGlassHomeOptionsDialog(
            message = message,
            primaryText = getString(R.string.settings_home_pick_map_option),
            onPrimary = {
                openHomeLocationPicker(
                    initialLat = currentProfile.homeLocation?.latitude,
                    initialLon = currentProfile.homeLocation?.longitude
                )
            },
            secondaryText = null,
            onSecondary = null,
            tertiaryText = null,
            onTertiary = null
        )
    }

    private fun showHomeMethodSelectionDialog() {
        val addressLabel = listOf(
            currentProfile.streetAndNumber.trim(),
            currentProfile.postalCode.trim(),
            currentProfile.municipality.trim()
        ).filter(String::isNotBlank).joinToString(", ")

        showGlassHomeOptionsDialog(
            message = getString(R.string.settings_home_choose_method_message, addressLabel),
            primaryText = getString(R.string.settings_home_use_address_option),
            onPrimary = { geocodeEnteredAddressAsHome() },
            secondaryText = getString(R.string.settings_home_pick_map_option),
            onSecondary = {
                openHomeLocationPicker(
                    initialLat = currentProfile.homeLocation?.latitude,
                    initialLon = currentProfile.homeLocation?.longitude
                )
            },
            tertiaryText = getString(R.string.settings_home_use_gps_option),
            onTertiary = {
                if (DeviceLocationHelper.hasLocationPermission(this)) {
                    proposeCurrentGpsHomeLocation()
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }
        )
    }

    private fun geocodeEnteredAddressAsHome() {
        isBusy = true
        setControlsEnabled(false)
        val progress = ProgressDialogHelper.show(this, getString(R.string.profile_home_geocoding_progress))
        val street = currentProfile.streetAndNumber.trim()
        val postalCode = currentProfile.postalCode.trim()
        val municipality = currentProfile.municipality.trim()
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                val location = withContext(Dispatchers.IO) {
                    HomeAddressGeocoder.geocode(
                        street = street,
                        postalCode = postalCode,
                        municipality = municipality,
                        context = appContext
                    )
                }
                UserProfileStore.saveHomeLocation(appContext, location)
                ProjectDataJsonStore.syncAsync(appContext)
                currentProfile = currentProfile.copy(homeLocation = location)
                if (!isFinishing && !isDestroyed) {
                    renderHomeLocation()
                    Toast.makeText(
                        this@SettingsActivity,
                        getString(R.string.profile_home_saved_toast),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Thuislocatie via adres opslaan mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@SettingsActivity,
                        e.message ?: getString(R.string.profile_home_save_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                progress.dismiss()
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setControlsEnabled(true)
                }
            }
        }
    }

    private fun saveHomeLocation(location: HomeLocation) {
        isBusy = true
        setControlsEnabled(false)
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                UserProfileStore.saveHomeLocation(appContext, location)
                ProjectDataJsonStore.syncAsync(appContext)
                currentProfile = currentProfile.copy(homeLocation = location)
                if (!isFinishing && !isDestroyed) {
                    renderHomeLocation()
                    Toast.makeText(
                        this@SettingsActivity,
                        getString(R.string.profile_home_saved_toast),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Thuislocatie opslaan mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@SettingsActivity,
                        e.message ?: getString(R.string.profile_home_save_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isBusy = false
                if (!isFinishing && !isDestroyed) {
                    setControlsEnabled(true)
                }
            }
        }
    }

    private fun buildCoordinateHomeLabel(lat: Double, lon: Double, fromMap: Boolean): String {
        val hok = UtmUtil.cellFor(lat, lon)?.hok?.takeIf { it.isNotBlank() }
        return if (fromMap) {
            if (hok != null) {
                getString(R.string.settings_home_label_map_pick_utm, hok)
            } else {
                getString(R.string.settings_home_label_map_pick)
            }
        } else {
            if (hok != null) {
                getString(R.string.settings_home_label_current_location_utm, hok)
            } else {
                getString(R.string.settings_home_label_current_location)
            }
        }
    }

    private fun showGlassHomeOptionsDialog(
        message: String,
        primaryText: String,
        onPrimary: () -> Unit,
        secondaryText: String?,
        onSecondary: (() -> Unit)?,
        tertiaryText: String?,
        onTertiary: (() -> Unit)?
    ) {
        activeDialog?.dismiss()
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = layoutInflater.inflate(R.layout.dialog_home_location_options, null, false)
        view.findViewById<TextView>(R.id.tv_home_dialog_message).text = message

        val btnPrimary = view.findViewById<MaterialButton>(R.id.btn_home_option_primary)
        val btnSecondary = view.findViewById<MaterialButton>(R.id.btn_home_option_secondary)
        val btnTertiary = view.findViewById<MaterialButton>(R.id.btn_home_option_tertiary)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btn_home_option_cancel)

        btnPrimary.text = primaryText
        btnPrimary.setOnClickListener {
            dialog.dismiss()
            onPrimary()
        }

        if (secondaryText != null && onSecondary != null) {
            btnSecondary.visibility = View.VISIBLE
            btnSecondary.text = secondaryText
            btnSecondary.setOnClickListener {
                dialog.dismiss()
                onSecondary()
            }
        } else {
            btnSecondary.visibility = View.GONE
        }

        if (tertiaryText != null && onTertiary != null) {
            btnTertiary.visibility = View.VISIBLE
            btnTertiary.text = tertiaryText
            btnTertiary.setOnClickListener {
                dialog.dismiss()
                onTertiary()
            }
        } else {
            btnTertiary.visibility = View.GONE
        }

        btnCancel.setOnClickListener { dialog.dismiss() }

        dialog.setContentView(view)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener {
            if (activeDialog === dialog) activeDialog = null
        }
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val metrics = resources.displayMetrics
            val maxWidth = minOf(
                (metrics.widthPixels * 0.92f).toInt(),
                (480 * metrics.density).toInt()
            )
            setLayout(maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        activeDialog = dialog
        dialog.show()
    }

    private fun setControlsEnabled(enabled: Boolean) {
        binding.btnPickUtmOnMap.isEnabled = enabled
        binding.addAssignedBlock.isEnabled = enabled
        binding.saveHomeLocation.isEnabled = enabled
        binding.btnPickHomeOnMap.isEnabled = enabled
        binding.btnOpenAdminProfile.isEnabled = enabled
    }
}
