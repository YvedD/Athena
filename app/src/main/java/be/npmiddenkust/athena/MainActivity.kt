package be.npmiddenkust.athena

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import be.npmiddenkust.athena.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val pickStorage: androidx.activity.result.ActivityResultLauncher<android.content.Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data
            if (uri != null && AthenaStorage.onTreePicked(this, uri)) {
                Toast.makeText(this, getString(R.string.storage_ready_toast), Toast.LENGTH_SHORT).show()
                ProjectDataJsonStore.syncAsync(this)
            } else {
                Toast.makeText(this, getString(R.string.storage_pick_folder_toast), Toast.LENGTH_LONG).show()
                pickStorage.launch(AthenaStorage.createPickerIntent())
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
        applyBackdropBlur(binding.mainBlur)
        binding.toolbar.inflateMenu(R.menu.main_toolbar_menu)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_navigation -> {
                    startActivity(Intent(this, AssignedRouteActivity::class.java))
                    true
                }
                R.id.action_settings -> {
                    startActivity(
                        Intent(this, StartActivity::class.java)
                            .putExtra(StartActivity.EXTRA_OPEN_SETTINGS, true)
                    )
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
                    openFragment(MapFragment())
                    true
                }
                R.id.nav_observations -> {
                    openFragment(ObservationsFragment())
                    true
                }
                R.id.nav_start -> {
                    startActivity(Intent(this, StartActivity::class.java))
                    false
                }
                else -> false
            }
        }

        // Eerste (her)installatie: toegang vragen; daarna mappen altijd controleren/aanmaken.
        if (!AthenaStorage.hasPersistedAccess(this) || !AthenaStorage.ensureStructure(this)) {
            if (savedInstanceState == null) {
                binding.root.post {
                    try {
                        pickStorage.launch(AthenaStorage.createPickerIntent())
                    } catch (e: Exception) {
                        Toast.makeText(this, getString(R.string.storage_picker_unavailable_toast), Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        if (savedInstanceState == null) {
            binding.bottomNav.selectedItemId = R.id.nav_map
        }
    }

    fun openFieldProtocol(latitude: Double, longitude: Double, utmCode: String) {
        binding.bottomNav.visibility = android.view.View.GONE
        openFragment(ProtocolFragment.newInstance(latitude, longitude, utmCode))
    }

    fun completeProtocolObservation(request: Bundle) {
        supportFragmentManager.setFragmentResult(MapFragment.PROTOCOL_RESULT_KEY, request)
        binding.bottomNav.visibility = android.view.View.VISIBLE
        openFragment(MapFragment())
    }

    fun cancelFieldProtocol() {
        binding.bottomNav.visibility = android.view.View.VISIBLE
        openFragment(MapFragment())
    }

    private fun openFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }
}