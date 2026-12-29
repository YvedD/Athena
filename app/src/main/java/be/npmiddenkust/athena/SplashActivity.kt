package be.npmiddenkust.athena

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.widget.ImageView
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.start.SplashScreen

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private var hasNavigated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AthenaGlassTheme {
                SplashScreen(
                    appTitle = getString(R.string.app_name),
                    owlContentDescription = getString(R.string.splash_owl_desc),
                    onReady = { openFirstScreen() },
                )
            }
        }
    }

    private fun openFirstScreen() {
        if (hasNavigated || isFinishing || isDestroyed) return
        hasNavigated = true
        startActivity(
            Intent(this, StartActivity::class.java).apply {
                putExtra(StartActivity.EXTRA_SHOW_WELCOME_ON_LAUNCH, true)
            },
        )
        finish()
    }
}

/** Vervaagt de achtergrondlaag (Android 12+) voor nog niet-gemigreerde XML-schermen. */
fun applyBackdropBlur(view: ImageView) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        view.setRenderEffect(RenderEffect.createBlurEffect(40f, 40f, Shader.TileMode.CLAMP))
    }
}
