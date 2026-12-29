package be.npmiddenkust.athena.feature.coordinator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.NightVisionRedScrim
import be.npmiddenkust.athena.map.AthenaMapSurface
import be.npmiddenkust.athena.map.BoundingBoxData

/**
 * Coördinator-Totaalkaart in Compose Multiplatform bovenop [AthenaMapSurface].
 * Toont alle getelde UTM-hokken, groene `✓`-standplaatsen, peilingspijlen, groene dashed
 * simultaanpijlen, zwevende glazen bovenbalk met uitklapbare filters, lege-staat kaart en
 * zwevende Glassmorph popup met paginering bij overlappende markers.
 */
@Composable
fun CoordinatorOverviewScreen(
    uiState: CoordinatorOverviewUiState,
    onBackClick: () -> Unit,
    onToggleFilterPanel: () -> Unit,
    onFitToBoundsClick: () -> Unit,
    onSelectLayerStyle: (CoordinatorMapLayerStyle) -> Unit,
    onSelectYear: (YearOption) -> Unit,
    onSelectObserver: (ObserverOption) -> Unit,
    onSelectRound: (Int?) -> Unit,
    onToggleOwnSurveys: () -> Unit,
    onToggleStations: () -> Unit,
    onToggleArrows: () -> Unit,
    onMapTap: (GeoCoordinate) -> Unit,
    onCameraChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit,
    onViewportSizeChanged: (Float, Float) -> Unit,
    onPopupPrevClick: () -> Unit,
    onPopupNextClick: () -> Unit,
    onDismissPopup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backdropBottom),
    ) {
        val widthDp = maxWidth.value
        val heightDp = maxHeight.value
        LaunchedEffect(widthDp, heightDp) {
            onViewportSizeChanged(widthDp, heightDp)
        }

        // Volledige interactieve kaartlaag
        AthenaMapSurface(
            scene = uiState.mapScene,
            camera = uiState.camera,
            onTap = onMapTap,
            onCameraChanged = onCameraChanged,
            modifier = Modifier.fillMaxSize(),
        )

        // Zwevende Glassmorph UI binnen veilige systeembalk-marges
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            // Glazen bovenbalk: navigatie, live samenvatting, kaartlaag & uitklapbaar filterpaneel
            GlassCard(
                modifier = Modifier
                    .align(if (isTablet) Alignment.TopStart else Alignment.TopCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(start = if (isTablet) 14.dp else 10.dp, top = 10.dp, end = 10.dp),
                cornerRadius = GlassRadii.DialogCompact,
                borderWidth = GlassBorders.Dialog,
                showTopHighlight = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                // Rij 1: Terug, Titel, Filters-toggle, Passend zoomen
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GlassOutlinedButton(
                        text = "Terug",
                        onClick = onBackClick,
                        minHeight = GlassDimensions.MinTouchTarget,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    )
                    Text(
                        text = "Totaalkaart",
                        color = colors.titleText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                    )
                    GlassOutlinedButton(
                        text = uiState.filterButtonLabel,
                        onClick = onToggleFilterPanel,
                        selected = uiState.isFilterPanelExpanded || uiState.activeFilterCount > 0,
                        minHeight = GlassDimensions.MinTouchTarget,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    )
                    GlassOutlinedButton(
                        text = "Passend",
                        onClick = onFitToBoundsClick,
                        minHeight = GlassDimensions.MinTouchTarget,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    )
                }

                // Rij 2: Live samenvattingsteller
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = uiState.summaryText,
                    color = colors.cyanBright,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )

                // Rij 3: Kaartlaag-chips
                Spacer(modifier = Modifier.height(6.dp))
                CoordinatorMapLayerStrip(
                    activeLayerStyle = uiState.activeLayerStyle,
                    onSelectLayerStyle = onSelectLayerStyle,
                )

                // Uitklapbaar filterpaneel
                AnimatedVisibility(
                    visible = uiState.isFilterPanelExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    CoordinatorFilterPanel(
                        uiState = uiState,
                        onSelectYear = onSelectYear,
                        onSelectObserver = onSelectObserver,
                        onSelectRound = onSelectRound,
                        onToggleOwnSurveys = onToggleOwnSurveys,
                        onToggleStations = onToggleStations,
                        onToggleArrows = onToggleArrows,
                    )
                }
            }

            // Centraal zwevende laadindicator
            if (uiState.isLoading) {
                GlassCard(
                    modifier = Modifier.align(Alignment.Center),
                    cornerRadius = GlassRadii.Panel,
                    borderWidth = GlassBorders.Dialog,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = colors.cyanBright,
                            trackColor = colors.divider,
                            strokeWidth = 2.6.dp,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Totaalkaart laden…",
                            color = colors.titleText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }

            // Lege-staat melding wanneer geen gegevens zichtbaar zijn
            if (uiState.isCompletelyEmpty && !uiState.isLoading && uiState.popupSelection == null) {
                GlassCard(
                    modifier = Modifier
                        .align(if (isTablet) Alignment.BottomStart else Alignment.BottomCenter)
                        .then(
                            if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                        )
                        .fillMaxWidth()
                        .padding(14.dp),
                    cornerRadius = GlassRadii.DialogCompact,
                    borderWidth = GlassBorders.Dialog,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column {
                        Text(
                            text = "Geen gegevens om op de kaart te tonen",
                            color = colors.titleText,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Importeer eerst waarnemersinzendingen via Administratie of schakel \"Eigen tellingen\" in, of verruim de actieve filters.",
                            color = colors.subtitleText,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        )
                    }
                }
            }

            // Zwevende Glassmorph popup onderaan voor geselecteerde waarneming(en) of UTM-hok
            AnimatedVisibility(
                visible = uiState.popupSelection != null,
                enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut(),
                modifier = Modifier
                    .align(if (isTablet) Alignment.BottomEnd else Alignment.BottomCenter)
                    .then(
                        if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
                    )
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = if (isTablet) 14.dp else 10.dp, bottom = 12.dp),
            ) {
                uiState.popupSelection?.let { selection ->
                    CoordinatorMarkerPopupSheet(
                        selection = selection,
                        simultaneousPartnersByObsId = uiState.simultaneousPartnersByObsId,
                        onPreviousClick = onPopupPrevClick,
                        onNextClick = onPopupNextClick,
                        onDismissClick = onDismissPopup,
                    )
                }
            }
        }

        NightVisionRedScrim()
    }
}
