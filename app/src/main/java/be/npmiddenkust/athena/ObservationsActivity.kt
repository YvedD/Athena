package be.npmiddenkust.athena

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate

class ObservationsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(
                    android.R.id.content,
                    ObservationsFragment.newInstance(standaloneScreen = true),
                    TAG_OBSERVATIONS,
                )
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
