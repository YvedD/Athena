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
        startActivity(
            Intent(this, StartActivity::class.java).apply {
                putExtra(StartActivity.EXTRA_SHOW_WELCOME_ON_LAUNCH, true)
            }
        )
        finish()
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
