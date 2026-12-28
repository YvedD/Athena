package be.npmiddenkust.athena

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val pickStorage: androidx.activity.result.ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data
            if (uri == null) {
                Toast.makeText(this, getString(R.string.storage_pick_folder_toast), Toast.LENGTH_LONG).show()
                launchStoragePicker()
                return@registerForActivityResult
            }
            lifecycleScope.launch {
                val ok = AthenaStorage.onTreePickedSuspend(applicationContext, uri)
                if (ok) {
                    ProjectDataJsonStore.syncAsync(this@MainActivity)
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this@MainActivity, getString(R.string.storage_ready_toast), Toast.LENGTH_SHORT).show()
                    }
                } else if (!isFinishing && !isDestroyed) {
                    Toast.makeText(this@MainActivity, getString(R.string.storage_pick_folder_toast), Toast.LENGTH_LONG).show()
                    launchStoragePicker()
                }
            }
        }

    override fun onResume() {
        super.onResume()
        ProjectDataJsonStore.syncAsync(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.mainBackdropContainer.visibility = View.GONE
        binding.toolbar.inflateMenu(R.menu.main_toolbar_menu)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_administration -> {
                    startActivity(Intent(this, AdministrationActivity::class.java))
                    true
                }
                R.id.action_settings -> {
                    startActivity(Intent(this, SettingsActivity::class.java))
                    true
                }
                R.id.action_app_update -> {
                    startActivity(Intent(this, StartActivity::class.java))
                    true
                }
                else -> false
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_map -> {
                    showMapTab()
                    true
                }
                R.id.nav_observations -> {
                    startActivity(Intent(this, ObservationsActivity::class.java))
                    false
                }
                R.id.nav_start -> {
                    startActivity(Intent(this, StartActivity::class.java))
                    false
                }
                else -> false
            }
        }

        // Eerste (her)installatie: toegang vragen; daarna mappen altijd off-main controleren/aanmaken.
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                val ready = AthenaStorage.isStorageReady(applicationContext)
                if (!ready && !isFinishing && !isDestroyed) {
                    launchStoragePicker()
                }
            }
            binding.bottomNav.selectedItemId = R.id.nav_map
            handleLaunchModeIntent(intent)
        } else {
            syncUiForCurrentFragment()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchModeIntent(intent)
    }

    private fun handleLaunchModeIntent(intent: Intent?) {
        val launchMode = intent?.getStringExtra(EXTRA_LAUNCH_MODE) ?: return
        intent.removeExtra(EXTRA_LAUNCH_MODE)
        if (launchMode != LAUNCH_MODE_START_PROTOCOL && launchMode != LAUNCH_MODE_OVERVIEW) {
            return
        }

        if (binding.bottomNav.selectedItemId != R.id.nav_map) {
            binding.bottomNav.selectedItemId = R.id.nav_map
        } else if (supportFragmentManager.findFragmentByTag(TAG_MAP)?.isHidden != false) {
            showMapTab()
        }
        supportFragmentManager.executePendingTransactions()
        val mapFragment = supportFragmentManager.findFragmentByTag(TAG_MAP) as? MapFragment
        when (launchMode) {
            LAUNCH_MODE_START_PROTOCOL -> mapFragment?.requestStartProtocolFromStartScreen()
            LAUNCH_MODE_OVERVIEW -> mapFragment?.applyLaunchMode(LAUNCH_MODE_OVERVIEW)
        }
    }

    private fun launchStoragePicker() {
        if (isFinishing || isDestroyed) return
        try {
            pickStorage.launch(AthenaStorage.createPickerIntent())
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.storage_picker_unavailable_toast), Toast.LENGTH_LONG).show()
        }
    }

    private fun showMapTab() {
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        val mapFragment = fm.findFragmentByTag(TAG_MAP)
        if (mapFragment == null) {
            tx.add(R.id.fragment_container, MapFragment(), TAG_MAP)
        } else {
            tx.show(mapFragment)
        }
        tx.commit()
    }

    private fun syncUiForCurrentFragment() {
        binding.bottomNav.visibility = View.VISIBLE
        binding.bottomNav.selectedItemId = R.id.nav_map
    }

    companion object {
        const val EXTRA_LAUNCH_MODE = "be.npmiddenkust.athena.LAUNCH_MODE"
        const val LAUNCH_MODE_START_PROTOCOL = "start_protocol"
        const val LAUNCH_MODE_OVERVIEW = "overview"
        private const val TAG_MAP = "tab_map"
    }
}
