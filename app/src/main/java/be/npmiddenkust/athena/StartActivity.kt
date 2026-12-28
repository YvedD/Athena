package be.npmiddenkust.athena

import android.app.ActivityManager
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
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
import com.google.android.material.checkbox.MaterialCheckBox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class StartActivity : AppCompatActivity() {
    private class StartViews(val root: FrameLayout) {
        val startBlur: ImageView = root.findViewById(R.id.start_blur)
        val welcomeInfo: FloatingActionButton = root.findViewById(R.id.welcome_info)
        val whatsNewInfo: FloatingActionButton = root.findViewById(R.id.whats_new_info)
        val whatsNewBadge: TextView = root.findViewById(R.id.whats_new_badge)
        val settings: FloatingActionButton = root.findViewById(R.id.profile_settings)
        val profileSummary: TextView = root.findViewById(R.id.profile_summary)
        val startNavigation: MaterialButton = root.findViewById(R.id.btn_start_navigation)
        val startProtocol: MaterialButton = root.findViewById(R.id.btn_start_protocol)
        val saveAndContinue: MaterialButton = root.findViewById(R.id.save_and_continue)
        val openCoordinatorMap: MaterialButton = root.findViewById(R.id.btn_open_coordinator_map)
        val openAdministration: MaterialButton = root.findViewById(R.id.btn_open_administration)
        val exitApp: MaterialButton = root.findViewById(R.id.exit_app)
        val checkUpdates: MaterialButton = root.findViewById(R.id.check_updates)
        val updateAvailableBadge: TextView = root.findViewById(R.id.update_available_badge)
    }

    private var _views: StartViews? = null
    private val views get() = checkNotNull(_views)
    private var availableUpdate: AvailableAppUpdate? = null
    private var pendingApk: java.io.File? = null
    private var currentProfile = UserProfile()
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var isClosing = false
    private var updateCheckProgress: AlertDialog? = null
    private var safeExitProgress: AlertDialog? = null
    private var welcomeDialog: Dialog? = null
    private var whatsNewDialog: Dialog? = null

    private val installSourceSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val apk = pendingApk
            if (apk != null && AppUpdateManager.canInstallPackages(this)) {
                openInstaller(apk)
            } else if (apk != null) {
                Toast.makeText(this, getString(R.string.install_permission_denied), Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SurveyDatabaseProvider.ensureOpen()
        enableEdgeToEdge()

        setContentView(R.layout.activity_start)
        _views = StartViews(findViewById(R.id.start_root))
        applyBackdropBlur(views.startBlur)

        ViewCompat.setOnApplyWindowInsetsListener(views.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        views.welcomeInfo.setOnClickListener {
            lifecycleScope.launch {
                val hidden = isWelcomeDialogHidden()
                if (!isFinishing && !isDestroyed && !isClosing) {
                    showWelcomeDialog(hidden)
                }
            }
        }
        views.whatsNewInfo.setOnClickListener {
            lifecycleScope.launch {
                val state = WhatsNewPreferences.readState(this@StartActivity)
                if (!isFinishing && !isDestroyed && !isClosing) {
                    showWhatsNewDialog(state.isLatestDismissed)
                }
            }
        }
        views.startNavigation.setOnClickListener { openNavigationFlow() }
        views.startProtocol.setOnClickListener {
            openMainWithProfileCheck(MainActivity.LAUNCH_MODE_START_PROTOCOL)
        }
        views.saveAndContinue.setOnClickListener {
            openMainWithProfileCheck(MainActivity.LAUNCH_MODE_OVERVIEW)
        }
        views.openCoordinatorMap.setOnClickListener { openCoordinatorOverviewMap() }
        views.openAdministration.setOnClickListener { openAdministration() }
        views.settings.setOnClickListener { showProfileSettings() }
        views.exitApp.setOnClickListener { closeApplication() }
        views.checkUpdates.setOnClickListener {
            checkForAppUpdate(showUpToDate = true, promptIfAvailable = true)
        }
        loadSavedProfile()

        val shouldShowDialogsOnLaunch = savedInstanceState == null &&
            intent.getBooleanExtra(EXTRA_SHOW_WELCOME_ON_LAUNCH, false)
        if (shouldShowDialogsOnLaunch) {
            intent.removeExtra(EXTRA_SHOW_WELCOME_ON_LAUNCH)
        }
        lifecycleScope.launch {
            val whatsNewState = WhatsNewPreferences.readState(this@StartActivity)
            if (isFinishing || isDestroyed || isClosing) return@launch
            views.whatsNewBadge.visibility = if (whatsNewState.hasUnreadBadge) {
                android.view.View.VISIBLE
            } else {
                android.view.View.GONE
            }
            if (!shouldShowDialogsOnLaunch) return@launch
            if (whatsNewState.shouldAutoShow) {
                showWhatsNewDialog(isLatestDismissed = false)
            } else {
                val welcomeHidden = isWelcomeDialogHidden()
                if (!welcomeHidden && !isFinishing && !isDestroyed && !isClosing) {
                    showWelcomeDialog(isHidden = false)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSavedProfileSummary()
        checkForAppUpdate(showUpToDate = false, promptIfAvailable = false)
    }

    private fun checkForAppUpdate(showUpToDate: Boolean, promptIfAvailable: Boolean) {
        if (isClosing) return
        if (updateCheckJob?.isActive == true) {
            if (!showUpToDate || updateCheckProgress?.isShowing == true) return
            updateCheckJob?.cancel()
        }
        if (showUpToDate && updateCheckProgress?.isShowing != true) {
            updateCheckProgress = ProgressDialogHelper.show(this, getString(R.string.update_checking_progress))
        }
        val appContext = applicationContext
        updateCheckJob = lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val checkResult = AppUpdateManager.checkForUpdate(appContext, force = showUpToDate)
                    if (checkResult is UpdateCheckResult.UpToDate) {
                        AppUpdateManager.cleanupDownloadedApk(appContext)
                    }
                    checkResult
                }
                if (isFinishing || isDestroyed || isClosing) return@launch
                when (result) {
                    is UpdateCheckResult.Available -> {
                        availableUpdate = result.update
                        views.updateAvailableBadge.visibility = android.view.View.VISIBLE
                        if (promptIfAvailable) {
                            showUpdateAvailable(result.update)
                        }
                    }
                    UpdateCheckResult.UpToDate -> {
                        availableUpdate = null
                        views.updateAvailableBadge.visibility = android.view.View.GONE
                        if (showUpToDate) {
                            Toast.makeText(
                                this@StartActivity,
                                getString(R.string.update_none_found),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    UpdateCheckResult.Skipped -> Unit
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (isFinishing || isDestroyed || isClosing) return@launch
                if (showUpToDate) {
                    Toast.makeText(
                        this@StartActivity,
                        error.message ?: getString(R.string.update_check_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                if (showUpToDate) {
                    updateCheckProgress?.dismiss()
                    updateCheckProgress = null
                }
            }
        }
    }

    private fun showUpdateAvailable(update: AvailableAppUpdate) {
        AlertDialog.Builder(this)
            .setTitle(R.string.update_available_title)
            .setMessage(getString(R.string.update_available_message, update.versionName, update.buildNumber))
            .setNegativeButton(R.string.action_later, null)
            .setPositiveButton(R.string.update_download_install) { _, _ ->
                downloadAndInstall(update)
            }
            .show()
    }

    private fun downloadAndInstall(update: AvailableAppUpdate) {
        if (isClosing) return
        val progress = ProgressDialogHelper.show(this, getString(R.string.update_downloading_progress))
        val appContext = applicationContext
        updateDownloadJob?.cancel()
        updateDownloadJob = lifecycleScope.launch {
            try {
                val apk = withContext(Dispatchers.IO) {
                    AppUpdateManager.downloadApk(appContext, update)
                }
                if (isFinishing || isDestroyed || isClosing) return@launch
                progress.dismiss()
                pendingApk = apk
                if (!AppUpdateManager.canInstallPackages(this@StartActivity)) {
                    installSourceSettings.launch(
                        AppUpdateManager.installSourceSettingsIntent(this@StartActivity)
                    )
                } else {
                    openInstaller(apk)
                }
            } catch (error: CancellationException) {
                progress.dismiss()
                throw error
            } catch (error: Exception) {
                progress.dismiss()
                if (isFinishing || isDestroyed || isClosing) return@launch
                Toast.makeText(
                    this@StartActivity,
                    error.message ?: getString(R.string.update_download_failed),
                    Toast.LENGTH_LONG
                ).show()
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
                    openSettingsScreen()
                }
            } catch (error: IOException) {
                Toast.makeText(
                    this@StartActivity,
                    getString(R.string.profile_load_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun openNavigationFlow() {
        val progress = ProgressDialogHelper.show(this, getString(R.string.profile_loading_progress))
        lifecycleScope.launch {
            try {
                currentProfile = UserProfileStore.read(this@StartActivity)
                progress.dismiss()
                updateProfileSummary()
                when {
                    !isProfileComplete(currentProfile) -> {
                        Toast.makeText(
                            this@StartActivity,
                            getString(R.string.profile_fill_personal_first),
                            Toast.LENGTH_LONG
                        ).show()
                        openAdministration(focusProfile = true)
                    }
                    currentProfile.homeLocation == null -> {
                        Toast.makeText(
                            this@StartActivity,
                            getString(R.string.profile_route_need_home),
                            Toast.LENGTH_LONG
                        ).show()
                        openSettingsScreen()
                    }
                    currentProfile.assignedUtmBlocks.isEmpty() -> {
                        Toast.makeText(
                            this@StartActivity,
                            getString(R.string.profile_add_utm_first),
                            Toast.LENGTH_LONG
                        ).show()
                        openSettingsScreen()
                    }
                    else -> {
                        startActivity(Intent(this@StartActivity, AssignedRouteActivity::class.java))
                    }
                }
            } catch (error: IOException) {
                progress.dismiss()
                Toast.makeText(
                    this@StartActivity,
                    getString(R.string.profile_base_load_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun openMainWithProfileCheck(launchMode: String) {
        val progress = ProgressDialogHelper.show(this, getString(R.string.profile_loading_progress))
        lifecycleScope.launch {
            try {
                currentProfile = UserProfileStore.read(this@StartActivity)
                progress.dismiss()
                updateProfileSummary()
                when {
                    !isProfileComplete(currentProfile) -> {
                        Toast.makeText(
                            this@StartActivity,
                            getString(R.string.profile_fill_personal_first),
                            Toast.LENGTH_LONG
                        ).show()
                        openAdministration(focusProfile = true)
                    }
                    currentProfile.assignedUtmBlocks.isEmpty() -> {
                        Toast.makeText(
                            this@StartActivity,
                            getString(R.string.profile_add_utm_first),
                            Toast.LENGTH_LONG
                        ).show()
                        openSettingsScreen()
                    }
                    else -> {
                        openMainActivity(launchMode)
                    }
                }
            } catch (error: IOException) {
                progress.dismiss()
                Toast.makeText(
                    this@StartActivity,
                    getString(R.string.profile_base_load_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun showProfileSettings() {
        openSettingsScreen()
    }

    private fun openSettingsScreen() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun openAdministration(focusProfile: Boolean = false) {
        val intent = Intent(this, AdministrationActivity::class.java).apply {
            if (focusProfile) {
                putExtra(AdministrationActivity.EXTRA_FOCUS_PROFILE, true)
            }
        }
        startActivity(intent)
    }

    private fun refreshSavedProfileSummary() {
        if (isClosing) return
        lifecycleScope.launch {
            try {
                currentProfile = UserProfileStore.read(this@StartActivity)
                if (!isFinishing && !isDestroyed && !isClosing) {
                    updateProfileSummary()
                }
            } catch (_: IOException) {
                // Stil negeren bij achtergrondverversing; loadSavedProfile handelt initiële fout af.
            }
        }
    }

    private fun isProfileComplete(profile: UserProfile): Boolean =
        UserProfileStore.isComplete(profile)

    private fun updateProfileSummary() {
        val statusLine = when {
            !isProfileComplete(currentProfile) ->
                getString(R.string.profile_summary_missing_personal)
            currentProfile.assignedUtmBlocks.isEmpty() ->
                getString(R.string.profile_summary_missing_utm)
            else -> getString(R.string.profile_summary_complete)
        }
        val roleLine = when (currentProfile.role) {
            UserRole.PROJECT_COORDINATOR ->
                getString(R.string.profile_summary_role_coordinator)
            UserRole.OBSERVER -> {
                val coordinatorName = currentProfile.coordinatorName.trim()
                if (coordinatorName.isNotEmpty()) {
                    getString(
                        R.string.profile_summary_role_observer_with_coordinator,
                        coordinatorName
                    )
                } else {
                    getString(R.string.profile_summary_role_observer_no_coordinator)
                }
            }
        }
        views.profileSummary.text = getString(
            R.string.profile_summary_with_role_format,
            statusLine,
            roleLine
        )
        val isCoordinator = currentProfile.role == UserRole.PROJECT_COORDINATOR
        views.openCoordinatorMap.visibility = if (isCoordinator) {
            android.view.View.VISIBLE
        } else {
            android.view.View.GONE
        }
        views.openAdministration.setText(
            if (isCoordinator) {
                R.string.start_open_administration_coordinator
            } else {
                R.string.start_open_administration
            }
        )
    }

    private fun openCoordinatorOverviewMap() {
        if (isClosing) return
        startActivity(Intent(this, CoordinatorOverviewMapActivity::class.java))
    }

    private fun openMainActivity(launchMode: String) {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_LAUNCH_MODE, launchMode)
            }
        )
        finish()
    }

    private fun closeApplication() {
        if (isClosing) return
        isClosing = true
        views.exitApp.isEnabled = false
        views.exitApp.setText(R.string.exit_saving_progress)
        safeExitProgress?.dismiss()
        safeExitProgress = ProgressDialogHelper.show(
            this,
            getString(R.string.exit_saving_progress)
        )
        val context = applicationContext
        updateCheckJob?.cancel()
        updateDownloadJob?.cancel()
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ProjectDataJsonStore.awaitPendingSync()
                    SurveyDatabaseProvider.flushAndClose()
                    UserProfileStore.flush(context)
                    flushSharedPreferences(context)
                }
                removeAllTasksAndExit(context)
            } catch (error: CancellationException) {
                SurveyDatabaseProvider.resumeAfterFailedClose()
                throw error
            } catch (error: Exception) {
                android.util.Log.e("StartActivity", "Athena veilig afsluiten mislukt", error)
                SurveyDatabaseProvider.resumeAfterFailedClose()
                if (isDestroyed || isFinishing) return@launch
                safeExitProgress?.dismiss()
                safeExitProgress = null
                isClosing = false
                views.exitApp.isEnabled = true
                views.exitApp.setText(R.string.exit_app)
                Toast.makeText(
                    this@StartActivity,
                    getString(R.string.exit_failed_toast),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun removeAllTasksAndExit(context: Context) {
        safeExitProgress?.dismiss()
        safeExitProgress = null
        welcomeDialog?.dismiss()
        welcomeDialog = null
        whatsNewDialog?.dismiss()
        whatsNewDialog = null
        updateCheckProgress?.dismiss()
        updateCheckProgress = null

        var removedViaAppTasks = false
        val appTasks = context.getSystemService(ActivityManager::class.java)?.appTasks.orEmpty()
        appTasks.forEach { task ->
            runCatching { task.setExcludeFromRecents(true) }
            if (runCatching { task.finishAndRemoveTask() }.isSuccess) {
                removedViaAppTasks = true
            }
        }
        if (!removedViaAppTasks && !isDestroyed) {
            finishAffinity()
            finishAndRemoveTask()
        }
    }

    private suspend fun isWelcomeDialogHidden(): Boolean = withContext(Dispatchers.IO) {
        applicationContext.getSharedPreferences(PREFS_START_UI, MODE_PRIVATE)
            .getBoolean(KEY_HIDE_WELCOME_DIALOG, false)
    }

    private fun setWelcomeDialogHidden(hidden: Boolean) {
        applicationContext.getSharedPreferences(PREFS_START_UI, MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HIDE_WELCOME_DIALOG, hidden)
            .apply()
    }

    private fun showWelcomeDialog(isHidden: Boolean) {
        if (welcomeDialog?.isShowing == true) return
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content = layoutInflater.inflate(R.layout.dialog_welcome_guide, null, false)
        val openProtocolPdfButton =
            content.findViewById<MaterialButton>(R.id.btn_welcome_open_protocol_pdf)
        val dontShowAgain = content.findViewById<MaterialCheckBox>(R.id.cb_welcome_dont_show_again)
        val closeButton = content.findViewById<MaterialButton>(R.id.btn_welcome_close)

        openProtocolPdfButton.setOnClickListener { button ->
            ProtocolDocumentOpener.open(this, button)
        }
        dontShowAgain.isChecked = isHidden
        dontShowAgain.setOnCheckedChangeListener { _, isChecked ->
            setWelcomeDialogHidden(isChecked)
        }
        closeButton.setOnClickListener {
            setWelcomeDialogHidden(dontShowAgain.isChecked)
            dialog.dismiss()
        }

        dialog.setContentView(content)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener {
            if (welcomeDialog === dialog) {
                welcomeDialog = null
            }
        }
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val metrics = resources.displayMetrics
            val maxWidth = minOf(
                (metrics.widthPixels * 0.92f).toInt(),
                (520 * metrics.density).toInt()
            )
            val maxHeight = (metrics.heightPixels * 0.84f).toInt()
            setLayout(maxWidth, maxHeight)
        }
        welcomeDialog = dialog
        dialog.show()
    }

    private fun showWhatsNewDialog(isLatestDismissed: Boolean) {
        if (whatsNewDialog?.isShowing == true) return
        WhatsNewPreferences.markSeen(this)
        _views?.whatsNewBadge?.visibility = android.view.View.GONE
        var createdDialog: Dialog? = null
        createdDialog = WhatsNewDialogHelper.show(
            activity = this,
            isLatestDismissed = isLatestDismissed,
            onDismissedChanged = { dismissed ->
                WhatsNewPreferences.setLatestDismissed(this, dismissed)
            },
            onDialogDismissed = {
                if (whatsNewDialog === createdDialog) {
                    whatsNewDialog = null
                }
            }
        )
        whatsNewDialog = createdDialog
    }

    private fun flushSharedPreferences(context: Context) {
        listOf("athena_storage", "app_updates", "survey_state", PREFS_START_UI).forEach { name ->
            val saved = context.getSharedPreferences(name, MODE_PRIVATE).edit().commit()
            if (!saved) throw IOException("Voorkeuren '$name' konden niet worden weggeschreven")
        }
    }

    override fun onDestroy() {
        updateCheckProgress?.dismiss()
        safeExitProgress?.dismiss()
        welcomeDialog?.dismiss()
        welcomeDialog = null
        whatsNewDialog?.dismiss()
        whatsNewDialog = null
        _views?.root?.let { ViewCompat.setOnApplyWindowInsetsListener(it, null) }
        _views = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "be.npmiddenkust.athena.OPEN_SETTINGS"
        const val EXTRA_SHOW_WELCOME_ON_LAUNCH = "be.npmiddenkust.athena.SHOW_WELCOME_ON_LAUNCH"
        private const val PREFS_START_UI = "athena_start_ui"
        private const val KEY_HIDE_WELCOME_DIALOG = "hide_welcome_dialog"
    }
}
