package be.npmiddenkust.athena.feature.start

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBackdrops
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import org.jetbrains.compose.resources.painterResource

/**
 * Multiplatform opstartscherm (`SplashScreen`) met exacte look-and-feel uit `activity_splash.xml`:
 * - Telefoon (`< 600.dp`): ongewijzigde full-screen steenuil + "Athena" onderaan.
 * - Tablet/iPad (`>= 600.dp`): zachte tablet-blur/dim en gecentreerde Glassmorph hero-kaart (`max = 560.dp`).
 */
@Composable
fun SplashScreen(
    modifier: Modifier = Modifier,
    appTitle: String = "Athena",
    owlContentDescription: String = "Steenuil",
    onReady: (() -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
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
                .blur(if (isTablet) GlassDimensions.BackdropBlurTablet else GlassDimensions.BackdropBlurPhone),
        )

        if (isTablet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = GlassDimensions.BackdropDimAlphaTablet)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard(
                    modifier = Modifier
                        .widthIn(max = GlassDimensions.TabletHeroCardMaxWidth)
                        .fillMaxWidth(),
                    cornerRadius = 24.dp,
                    borderWidth = 1.dp,
                    borderColor = colors.cyanStroke,
                    containerColor = colors.cardBg,
                    contentPadding = PaddingValues(28.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Image(
                            painter = owlPainter,
                            contentDescription = owlContentDescription,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.35f)
                                .clip(RoundedCornerShape(GlassRadii.Card)),
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = appTitle,
                            color = colors.white,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }
        } else {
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

        NightVisionRedScrim()
    }
}
