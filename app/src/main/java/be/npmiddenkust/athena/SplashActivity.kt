package be.npmiddenkust.athena

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.IOException

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val openFirstScreen = Runnable { openFirstScreen() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        applyBackdropBlur(findViewById(R.id.splash_blur))

        handler.postDelayed(openFirstScreen, 1800)
    }

    private fun openFirstScreen() {
        lifecycleScope.launch {
            val destination = try {
                val profile = UserProfileStore.read(this@SplashActivity)
                if (UserProfileStore.isComplete(profile) &&
                    profile.assignedUtmBlocks.isNotEmpty()
                ) {
                    MainActivity::class.java
                } else {
                    StartActivity::class.java
                }
            } catch (error: IOException) {
                android.util.Log.e("SplashActivity", "Profielstatus kon niet worden geladen", error)
                StartActivity::class.java
            }
            startActivity(
                Intent(this@SplashActivity, destination).apply {
                    if (destination == StartActivity::class.java) {
                        putExtra(StartActivity.EXTRA_OPEN_SETTINGS, true)
                    }
                }
            )
            finish()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(openFirstScreen)
        super.onDestroy()
    }
}

/** Vervaagt de achtergrondlaag (Android 12+); op oudere toestellen blijft de gedimde afbeelding staan. */
fun applyBackdropBlur(view: ImageView) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        view.setRenderEffect(RenderEffect.createBlurEffect(40f, 40f, Shader.TileMode.CLAMP))
    }
}
