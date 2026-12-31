package be.npmiddenkust.athena.feature.scout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.map.AthenaMapProjectionBridge
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * 120 fps interactieve Compose-overlay bovenop [be.npmiddenkust.athena.map.AthenaMapSurface]
 * voor het dynamisch vastpakken en verslepen ("Grip & Glide") van een afspeelpunt:
 *
 * - 64×64 dp aanraakzone rondom de concept-pin (laat kaartbewegingen elders volledig door)
 * - Finger-Clearance Lift (~38 dp omhoog bij aanraken) met scherp grondkruisje op het exacte punt
 * - Live 250 m & 500 m akoestische dekkingsringen op 120 fps (via `metersPerDpAtLatitude`)
 * - Kleurcodering: groen (historische snap), oranje (overlap < 300 m of buiten toegewezen hokken),
 *   cyaan (optimaal) of roodlicht-accent in nachtzichtmodus
 * - Elastische GPS-tether met live afstands- en windrichting-badge (`+24 m NO`)
 * - Auto-edge-panning wanneer de pin tegen de rand van het scherm wordt gesleept
 * - Korte groene bevestigingspuls na het opslaan.
 */
@Composable
fun ScoutDraggablePinOverlay(
    draftPin: ScoutDraftPin?,
    savedPulseCoordinate: GeoCoordinate?,
    savedPulseRequestId: Long,
    isRedLight: Boolean,
    projectionBridge: AthenaMapProjectionBridge,
    onGrabPin: () -> Unit,
    onDragPin: (GeoCoordinate, Boolean) -> Unit,
    onReleasePin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val density = LocalDensity.current

    val currentBridge by rememberUpdatedState(projectionBridge)
    val currentOnGrab by rememberUpdatedState(onGrabPin)
    val currentOnDrag by rememberUpdatedState(onDragPin)
    val currentOnRelease by rememberUpdatedState(onReleasePin)

    // Lokale schermpositie tijdens actief slepen (0 ms lag op 120 fps)
    var activeDragScreenOffset by remember { mutableStateOf<DpOffset?>(null) }
    var isLocalDragging by remember { mutableStateOf(false) }

    // Wis lokale drag-state zodra de draft-pin verdwijnt
    LaunchedEffect(draftPin == null) {
        if (draftPin == null) {
            isLocalDragging = false
            activeDragScreenOffset = null
        }
    }

    // Auto-Edge-Panning terwijl de gebruiker de pin bij de rand van de kaart houdt
    LaunchedEffect(isLocalDragging) {
        if (!isLocalDragging) return@LaunchedEffect
        while (isLocalDragging) {
            delay(16.milliseconds)
            val screenPos = activeDragScreenOffset ?: continue
            val bridge = currentBridge
            if (!bridge.isReady) continue
            val w = bridge.viewportWidthDp
            val h = bridge.viewportHeightDp
            if (w <= 0.dp || h <= 0.dp) continue

            val leftMargin = 48.dp
            val rightMargin = 48.dp
            val topMargin = 104.dp
            val bottomMargin = 168.dp

            var panX = 0f
            var panY = 0f
            if (screenPos.x < leftMargin) {
                val ratio = ((leftMargin - screenPos.x) / leftMargin).coerceIn(0f, 1f)
                panX = -ratio * EDGE_PAN_MAX_DP_PER_FRAME
            } else if (screenPos.x > w - rightMargin) {
                val ratio = ((screenPos.x - (w - rightMargin)) / rightMargin).coerceIn(0f, 1f)
                panX = ratio * EDGE_PAN_MAX_DP_PER_FRAME
            }
            if (screenPos.y < topMargin) {
                val ratio = ((topMargin - screenPos.y) / topMargin).coerceIn(0f, 1f)
                panY = -ratio * EDGE_PAN_MAX_DP_PER_FRAME
            } else if (screenPos.y > h - bottomMargin) {
                val ratio = ((screenPos.y - (h - bottomMargin)) / bottomMargin).coerceIn(0f, 1f)
                panY = ratio * EDGE_PAN_MAX_DP_PER_FRAME
            }

            if (panX != 0f || panY != 0f) {
                bridge.panCameraByScreenDelta(panX.dp, panY.dp)
                val updatedCoord = bridge.coordinateFromScreenOffset(screenPos)
                if (updatedCoord != null) {
                    currentOnDrag(updatedCoord, true)
                }
            }
        }
    }

    // Korte groene bevestigingspuls na opslaan
    val savedPulseProgress = remember { Animatable(1f) }
    LaunchedEffect(savedPulseRequestId) {
        if (savedPulseRequestId > 0L && savedPulseCoordinate != null) {
            savedPulseProgress.snapTo(0f)
            savedPulseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "scoutPinPulse")
    val idlePulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "idlePulse",
    )

    val fingerClearanceLiftDp by animateDpAsState(
        targetValue = if (isLocalDragging) 38.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "fingerLift",
    )

    val pinScreenOffset: DpOffset? = if (draftPin != null) {
        if (isLocalDragging && activeDragScreenOffset != null) {
            activeDragScreenOffset
        } else {
            projectionBridge.screenOffsetFromCoordinate(draftPin.coordinate)
        }
    } else {
        null
    }

    val gpsScreenOffset: DpOffset? = draftPin?.originGpsCoordinate?.let {
        projectionBridge.screenOffsetFromCoordinate(it)
    }

    val accentColor = when {
        isRedLight -> colors.nightVisionRedAccent
        draftPin?.snappedHistoricalPoint != null -> colors.green
        draftPin?.isOverlapWarning == true || draftPin?.isOutsideAssignedBlocks == true -> colors.orange
        else -> colors.cyanBright
    }

    val metersPerDp = draftPin?.let { projectionBridge.metersPerDpAtLatitude(it.coordinate.latitude) }
        ?.takeIf { it.isFinite() && it > 0.0 }

    val currentPinScreenOffset by rememberUpdatedState(pinScreenOffset)

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(draftPin != null) {
                if (draftPin == null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    val pinNow = currentPinScreenOffset ?: return@awaitEachGesture
                    val pinCenterPx = Offset(pinNow.x.toPx(), (pinNow.y - 18.dp).toPx())
                    val hitRadiusPx = 42.dp.toPx()
                    if ((down.position - pinCenterPx).getDistance() > hitRadiusPx) {
                        // Buiten de 84 dp pin-grijpzone: laat pan/zoom/tap ongestoord naar MapLibre door.
                        return@awaitEachGesture
                    }

                    down.consume()
                    val grabOffsetPx = Offset(pinNow.x.toPx(), pinNow.y.toPx()) - down.position
                    activeDragScreenOffset = pinNow
                    isLocalDragging = true
                    currentOnGrab()

                    val pointerId = down.id
                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            val bridge = currentBridge
                            val targetPx = change.position + grabOffsetPx
                            val maxW = (bridge.viewportWidthDp - 16.dp).coerceAtLeast(32.dp)
                            val maxH = (bridge.viewportHeightDp - 16.dp).coerceAtLeast(32.dp)
                            val nextScreen = DpOffset(
                                x = targetPx.x.toDp().coerceIn(16.dp, maxW),
                                y = targetPx.y.toDp().coerceIn(16.dp, maxH),
                            )
                            activeDragScreenOffset = nextScreen
                            val nextCoord = bridge.coordinateFromScreenOffset(nextScreen)
                            if (nextCoord != null) {
                                currentOnDrag(nextCoord, true)
                            }
                        }
                    } finally {
                        isLocalDragging = false
                        activeDragScreenOffset = null
                        currentOnRelease()
                    }
                }
            },
    ) {
        // 1. Live 120 fps Canvas: 250 m / 500 m akoestische ringen, GPS-tether, grondkruisje & opgeslagen-puls
        Canvas(modifier = Modifier.fillMaxSize()) {
            // 1a. Groene bevestigingspuls na opslaan
            if (savedPulseCoordinate != null && savedPulseProgress.value < 0.99f) {
                val savedPos = projectionBridge.screenOffsetFromCoordinate(savedPulseCoordinate)
                if (savedPos != null) {
                    val center = Offset(savedPos.x.toPx(), savedPos.y.toPx())
                    val p = savedPulseProgress.value
                    val pulseColor = if (isRedLight) colors.nightVisionRedAccent else colors.green
                    drawCircle(
                        color = pulseColor.copy(alpha = (1f - p) * 0.45f),
                        radius = (14.dp + 54.dp * p).toPx(),
                        center = center,
                    )
                    drawCircle(
                        color = pulseColor.copy(alpha = (1f - p) * 0.92f),
                        radius = (14.dp + 54.dp * p).toPx(),
                        center = center,
                        style = Stroke(width = 2.6.dp.toPx()),
                    )
                }
            }

            if (draftPin == null || pinScreenOffset == null) return@Canvas
            val groundPx = Offset(pinScreenOffset.x.toPx(), pinScreenOffset.y.toPx())

            // 1b. Live 250 m & 500 m akoestische dekkingsringen (exact op schaal)
            if (metersPerDp != null) {
                val radius250Px = (250.0 / metersPerDp).toFloat().dp.toPx()
                val radius500Px = (500.0 / metersPerDp).toFloat().dp.toPx()
                val dashPattern = PathEffect.dashPathEffect(
                    floatArrayOf(8.dp.toPx(), 6.dp.toPx()),
                    0f,
                )

                if (radius500Px in 28f..size.maxDimension * 2.5f) {
                    drawCircle(
                        color = accentColor.copy(alpha = 0.06f),
                        radius = radius500Px,
                        center = groundPx,
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = 0.55f),
                        radius = radius500Px,
                        center = groundPx,
                        style = Stroke(width = 1.6.dp.toPx(), pathEffect = dashPattern),
                    )
                }
                if (radius250Px in 16f..size.maxDimension * 2f) {
                    drawCircle(
                        color = accentColor.copy(alpha = 0.13f),
                        radius = radius250Px,
                        center = groundPx,
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = 0.85f),
                        radius = radius250Px,
                        center = groundPx,
                        style = Stroke(width = 2.0.dp.toPx(), pathEffect = dashPattern),
                    )
                }
            }

            // 1c. Elastische GPS-tether vanaf huidige GPS-stip naar grondkruisje
            if (gpsScreenOffset != null && draftPin.hasMeaningfulGpsDisplacement) {
                val gpsPx = Offset(gpsScreenOffset.x.toPx(), gpsScreenOffset.y.toPx())
                val tetherDash = PathEffect.dashPathEffect(
                    floatArrayOf(6.dp.toPx(), 5.dp.toPx()),
                    0f,
                )
                drawLine(
                    color = colors.overlayBgStrong.copy(alpha = 0.78f),
                    start = gpsPx,
                    end = groundPx,
                    strokeWidth = 4.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = accentColor.copy(alpha = 0.92f),
                    start = gpsPx,
                    end = groundPx,
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = tetherDash,
                )
            }

            // 1d. Pulserende anker-ring (in rust) of scherp grondkruisje + schaduw (tijdens slepen)
            if (isLocalDragging) {
                // Grondschaduw & haarscherp doelvizier onder opgetilde pin
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f),
                    radius = 8.dp.toPx(),
                    center = groundPx,
                )
                drawCircle(
                    color = accentColor,
                    radius = 4.2.dp.toPx(),
                    center = groundPx,
                )
                val crossOuter = 15.dp.toPx()
                val crossInner = 7.dp.toPx()
                val strokeW = 2.dp.toPx()
                drawLine(accentColor, Offset(groundPx.x - crossOuter, groundPx.y), Offset(groundPx.x - crossInner, groundPx.y), strokeW, StrokeCap.Round)
                drawLine(accentColor, Offset(groundPx.x + crossInner, groundPx.y), Offset(groundPx.x + crossOuter, groundPx.y), strokeW, StrokeCap.Round)
                drawLine(accentColor, Offset(groundPx.x, groundPx.y - crossOuter), Offset(groundPx.x, groundPx.y - crossInner), strokeW, StrokeCap.Round)
                drawLine(accentColor, Offset(groundPx.x, groundPx.y + crossInner), Offset(groundPx.x, groundPx.y + crossOuter), strokeW, StrokeCap.Round)
            } else {
                val pulseRadius = (12.dp + 22.dp * idlePulse).toPx()
                drawCircle(
                    color = accentColor.copy(alpha = (1f - idlePulse) * 0.42f),
                    radius = pulseRadius,
                    center = groundPx,
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.40f),
                    radius = 6.dp.toPx(),
                    center = groundPx,
                )
            }

            // 1e. Zwevende Glassmorph-pin (opgetild met fingerClearanceLiftDp tijdens slepen!)
            val liftPx = fingerClearanceLiftDp.toPx()
            val tipCenter = Offset(groundPx.x, groundPx.y - liftPx)
            val headRadius = if (isLocalDragging) 18.dp.toPx() else 16.dp.toPx()
            val pinStemHeight = 22.dp.toPx()
            val headCenter = Offset(tipCenter.x, tipCenter.y - pinStemHeight - headRadius * 0.35f)

            // Verbindingslijn tijdens optillen zodat het grondpunt visueel vast blijft hangen
            if (liftPx > 2f) {
                drawLine(
                    color = accentColor.copy(alpha = 0.65f),
                    start = groundPx,
                    end = tipCenter,
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f),
                )
            }

            // Druppel-vorm van de Glassmorph-pin
            val pinPath = Path().apply {
                moveTo(tipCenter.x, tipCenter.y)
                cubicTo(
                    tipCenter.x - headRadius * 0.85f,
                    tipCenter.y - pinStemHeight * 0.55f,
                    headCenter.x - headRadius,
                    headCenter.y + headRadius * 0.65f,
                    headCenter.x - headRadius,
                    headCenter.y,
                )
                cubicTo(
                    headCenter.x - headRadius,
                    headCenter.y - headRadius * 1.15f,
                    headCenter.x + headRadius,
                    headCenter.y - headRadius * 1.15f,
                    headCenter.x + headRadius,
                    headCenter.y,
                )
                cubicTo(
                    headCenter.x + headRadius,
                    headCenter.y + headRadius * 0.65f,
                    tipCenter.x + headRadius * 0.85f,
                    tipCenter.y - pinStemHeight * 0.55f,
                    tipCenter.x,
                    tipCenter.y,
                )
                close()
            }

            val pinFill = if (isRedLight) colors.nightVisionRedChipBg else colors.cardBg.copy(alpha = 0.94f)
            drawPath(path = pinPath, color = pinFill)
            drawPath(
                path = pinPath,
                color = accentColor,
                style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round),
            )

            // Binnenste doel-symbool in de pin-kop
            val innerRing = headRadius * 0.44f
            drawCircle(
                color = colors.titleText,
                radius = innerRing,
                center = headCenter,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = accentColor,
                radius = headRadius * 0.18f,
                center = headCenter,
            )
        }

        // 2. Zwevende badges (250 m label, elastische GPS-tether afstand, overlap-waarschuwing)
        if (draftPin != null && pinScreenOffset != null) {
            if (metersPerDp != null) {
                val radius250Dp = (250.0 / metersPerDp).toFloat().dp
                if (radius250Dp in 36.dp..260.dp) {
                    val labelX = with(density) { (pinScreenOffset.x - 24.dp).roundToPx() }
                    val labelY = with(density) { (pinScreenOffset.y - radius250Dp - 12.dp).roundToPx() }
                    OverlayMicroPill(
                        text = "250 m",
                        borderColor = accentColor.copy(alpha = 0.75f),
                        textColor = colors.titleText,
                        modifier = Modifier.offset { IntOffset(labelX, labelY) },
                    )
                }
            }

            // GPS-tether midden-badge (+24 m NO)
            if (gpsScreenOffset != null && draftPin.hasMeaningfulGpsDisplacement) {
                val midX = with(density) { ((gpsScreenOffset.x + pinScreenOffset.x) / 2f - 34.dp).roundToPx() }
                val midY = with(density) { ((gpsScreenOffset.y + pinScreenOffset.y) / 2f - 12.dp).roundToPx() }
                OverlayMicroPill(
                    text = draftPin.gpsDisplacementBadge,
                    borderColor = accentColor,
                    textColor = colors.titleText,
                    modifier = Modifier.offset { IntOffset(midX, midY) },
                )
            }

            // Overlap mini-badge boven de opgetilde pin wanneer < 300 m van buurpunt
            if (draftPin.isOverlapWarning && draftPin.nearestOtherPlannedDistanceMeters != null) {
                val badgeX = with(density) { (pinScreenOffset.x - 66.dp).roundToPx() }
                val badgeY = with(density) {
                    (pinScreenOffset.y - fingerClearanceLiftDp - 78.dp).roundToPx()
                }
                OverlayMicroPill(
                    text = "${draftPin.nearestOtherPlannedDistanceMeters.roundToInt()} m van ${draftPin.nearestOtherPlannedLabel}",
                    borderColor = if (isRedLight) colors.nightVisionRedAccent else colors.orange,
                    textColor = if (isRedLight) colors.nightVisionRedChipText else colors.orange,
                    modifier = Modifier.offset { IntOffset(badgeX, badgeY) },
                )
            }
        }
    }
}

@Composable
private fun OverlayMicroPill(
    text: String,
    borderColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GlassRadii.Pill),
        color = colors.cardBg.copy(alpha = 0.90f),
        border = BorderStroke(1.2.dp, borderColor),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = textColor,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
    }
}

private const val EDGE_PAN_MAX_DP_PER_FRAME = 7.5f
