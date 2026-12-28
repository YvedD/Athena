package be.npmiddenkust.athena

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openFirstScreen()
    }

    private fun openFirstScreen() {
        startActivity(
            Intent(this, StartActivity::class.java).apply {
                putExtra(StartActivity.EXTRA_SHOW_WELCOME_ON_LAUNCH, true)
            }
        )
        finish()
    }
}

/** Vervaagt de achtergrondlaag (Android 12+); op oudere toestellen blijft de gedimde afbeelding staan. */
fun applyBackdropBlur(view: ImageView) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        view.setRenderEffect(RenderEffect.createBlurEffect(40f, 40f, Shader.TileMode.CLAMP))
    }
}
