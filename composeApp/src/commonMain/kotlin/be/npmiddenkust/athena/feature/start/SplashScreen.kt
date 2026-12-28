package be.npmiddenkust.athena.feature.start

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import be.npmiddenkust.athena.designsystem.GlassDimensions
import org.jetbrains.compose.resources.painterResource

/**
 * Multiplatform opstartscherm (`SplashScreen`) met exacte look-and-feel uit `activity_splash.xml`:
 * - Achtergrondlaag `backdropBottom`
 * - Gevulde, vervaagde achtergrondfoto (`steenuil.webp`, `ContentScale.Crop` + blur)
 * - Scherpe gecentreerde steenuilfoto (`ContentScale.Fit`)
 * - Onderaan gecentreerd "Athena" in 28sp Bold wit.
 */
@Composable
fun SplashScreen(
    modifier: Modifier = Modifier,
    appTitle: String = "Athena",
    owlContentDescription: String = "Steenuil",
    onReady: (() -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    val owlPainter = painterResource(GlassBackdrops.Steenuil)

    if (onReady != null) {
        LaunchedEffect(Unit) {
            onReady()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backdropBottom),
    ) {
        Image(
            painter = owlPainter,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(GlassDimensions.BackdropBlurPhone),
        )

        Image(
            painter = owlPainter,
            contentDescription = owlContentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )

        Text(
            text = appTitle,
            color = colors.white,
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .systemBarsPadding()
                .padding(bottom = 48.dp),
        )
    }
}
