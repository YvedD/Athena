package be.npmiddenkust.athena.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp

/**
 * Multiplatform vensterbreedte-klasse (Android + iOS/iPad), zonder platform-specifieke imports:
 * - [COMPACT]: `< 600.dp` (telefoon, bestaande layout blijft 100% ongewijzigd)
 * - [MEDIUM]: `600.dp..839.dp` (kleine tablet / iPad portrait / split-screen)
 * - [EXPANDED]: `>= 840.dp` (tablet landscape / grote iPad)
 */
enum class AthenaWindowSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
    ;

    val isTabletLayout: Boolean
        get() = this != COMPACT

    val isExpandedLayout: Boolean
        get() = this == EXPANDED

    companion object {
        fun fromWidth(width: Dp): AthenaWindowSizeClass {
            if (!width.value.isFinite()) return COMPACT
            return when {
                width >= GlassDimensions.ExpandedBreakpoint -> EXPANDED
                width >= GlassDimensions.TabletBreakpoint -> MEDIUM
                else -> COMPACT
            }
        }
    }
}

val LocalAthenaWindowSizeClass = staticCompositionLocalOf { AthenaWindowSizeClass.COMPACT }
