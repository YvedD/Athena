package be.npmiddenkust.athena

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeUIViewController
import be.npmiddenkust.athena.designsystem.GlassColors
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import platform.UIKit.UIViewController

/**
 * Entry point voor de SwiftUI-host (`iosApp/iosApp/ContentView.swift`).
 *
 * Bouwt één [IosAthenaAppContainer], koppelt [AthenaRootApp] en toont platformmeldingen
 * als zwevende Glassmorph-toast onderaan het scherm.
 */
@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController = ComposeUIViewController {
    val container = remember { IosAthenaAppContainer() }
    val activeToast by container.toastMessage.collectAsState()
    val glassColors = GlassColors.Default

    DisposableEffect(container) {
        onDispose {
            container.release()
        }
    }

    LaunchedEffect(activeToast?.id) {
        val current = activeToast ?: return@LaunchedEffect
        delay(if (current.isLong) 4_200.milliseconds else 2_400.milliseconds)
        container.dismissToast(current.id)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AthenaRootApp(
            dependencies = container.dependencies,
            platformHost = container.platformHost,
            resetTrigger = container.resetTrigger,
        )

        AnimatedVisibility(
            visible = activeToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            val toast = activeToast
            if (toast != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = glassColors.cardBg,
                    border = BorderStroke(1.5.dp, glassColors.cyanStroke),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp),
                ) {
                    Text(
                        text = toast.message,
                        color = glassColors.titleText,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}
