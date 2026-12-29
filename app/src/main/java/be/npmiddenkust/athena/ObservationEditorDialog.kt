package be.npmiddenkust.athena

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.view.Window
import androidx.activity.ComponentDialog
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.feature.observations.editor.ManualObservationEditorDialog
import be.npmiddenkust.athena.feature.observations.manager.ObservationBehaviorCodes

/**
 * Dunne Android-bridge voor [ManualObservationEditorDialog] (Compose Multiplatform).
 * Blijft beschikbaar zolang `MapFragment` en `CoordinatorOverviewMapActivity` nog
 * niet naar Compose zijn gemigreerd (tot Stap 4.6).
 */
internal object ObservationEditorDialog {

    const val BEHAVIOR_TERRITORIAL_CALL = ObservationBehaviorCodes.TERRITORIAL_CALL
    const val BEHAVIOR_DUET_PAIR = ObservationBehaviorCodes.DUET_PAIR
    const val BEHAVIOR_ALARM_CONTACT = ObservationBehaviorCodes.ALARM_CONTACT
    const val BEHAVIOR_SIGHT = ObservationBehaviorCodes.SIGHT

    fun show(
        context: Context,
        observation: ObservationEntity,
        onSave: (ObservationEntity, (Result<Unit>) -> Unit) -> Unit,
        title: String = context.getString(R.string.obs_editor_default_title),
        onPickLocation: (() -> Unit)? = null,
        fetchWeatherAutomatically: Boolean = false,
        recentVisitObservations: List<ObservationEntity> = emptyList(),
        stationUtmCode: String = "",
        currentSurveyDate: String = "",
        existingRoundDatesByRound: Map<Int, List<String>> = emptyMap(),
        onSaveWithLinks: ((ObservationEntity, List<String>, (Result<Unit>) -> Unit) -> Unit)? = null,
        onStartMultiSimultaneousPlacement: ((ObservationEntity, Int) -> Unit)? = null,
    ) {
        val dialog = ComponentDialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                AthenaGlassTheme {
                    ManualObservationEditorDialog(
                        observation = observation,
                        title = title,
                        fetchWeatherAutomatically = fetchWeatherAutomatically,
                        recentVisitObservations = recentVisitObservations,
                        stationUtmCode = stationUtmCode,
                        currentSurveyDate = currentSurveyDate,
                        existingRoundDatesByRound = existingRoundDatesByRound,
                        onPickLocation = onPickLocation,
                        onStartMultiSimultaneousPlacement = onStartMultiSimultaneousPlacement,
                        onSave = { edited, linkedIds, complete ->
                            if (onSaveWithLinks != null) {
                                onSaveWithLinks(edited, linkedIds, complete)
                            } else {
                                onSave(edited, complete)
                            }
                        },
                        onDismiss = { dialog.dismiss() },
                    )
                }
            }
        }

        dialog.setContentView(composeView)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        dialog.show()
    }
}
