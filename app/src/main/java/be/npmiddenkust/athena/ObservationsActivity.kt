package be.npmiddenkust.athena

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import be.npmiddenkust.athena.databinding.ActivityObservationsBinding

class ObservationsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityObservationsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityObservationsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyBackdropBlur(binding.observationsBlur)

        ViewCompat.setOnApplyWindowInsetsListener(binding.observationsForeground) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        binding.btnBack.setOnClickListener {
            finish()
        }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.observations_fragment_container, ObservationsFragment(), TAG_OBSERVATIONS)
                .commit()
        }
    }

    override fun onResume() {
        super.onResume()
        ProjectDataJsonStore.syncAsync(this)
    }

    companion object {
        private const val TAG_OBSERVATIONS = "observations_page"
    }
}
