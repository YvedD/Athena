package be.npmiddenkust.athena

import android.os.Bundle
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.databinding.FragmentObservationsBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ObservationsFragment : Fragment() {

    private var _binding: FragmentObservationsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentObservationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        loadObservations()
    }

    private fun loadObservations() {
        val context = requireContext().applicationContext
        SurveyDatabaseProvider.executeIo {
            try {
                val saved = SurveyDatabaseProvider.database(context).surveyDao()
                    .getAllObservations()
                SurveyDatabaseProvider.onMain {
                    if (_binding == null) return@onMain
                    showObservations(saved)
                }
            } catch (e: Exception) {
                android.util.Log.e("ObservationsFragment", "Waarnemingen laden uit Room mislukt", e)
                SurveyDatabaseProvider.onMain {
                    if (_binding != null) {
                        showMessage("Waarnemingen konden niet uit de database worden geladen.")
                    }
                }
            }
        }
    }

    private fun showObservations(observations: List<ObservationEntity>) {
        val list = binding.observationsList
        list.removeAllViews()
        if (observations.isEmpty()) {
            showMessage("Er zijn nog geen opgeslagen waarnemingen.")
            return
        }
        observations.forEach { observation ->
            val card = com.google.android.material.card.MaterialCardView(requireContext()).apply {
                radius = 16f
                cardElevation = 0f
                setCardBackgroundColor(Color.TRANSPARENT)
                strokeColor = Color.WHITE
                strokeWidth = 1
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 12 }
            }
            val content = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(14, 12, 14, 12)
            }
            val detail = buildString {
                val date = if (observation.observedAtMillis > 0) {
                    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                        .format(Date(observation.observedAtMillis))
                } else {
                    "Datum onbekend"
                }
                append("$date · Ronde ${observation.roundNumber} · ")
                append("[${observation.observationCode}] ${observation.observationTime} — ")
                append("${observation.observationType} · ${observation.species}")
                if (observation.simultaneous) append(" · Simultaan")
                observation.directionAndDistance.takeIf(String::isNotBlank)?.let { append("\n$it") }
                observation.notes.takeIf(String::isNotBlank)?.let { append("\n$it") }
                if (observation.hasCoordinates) {
                    append("\nUTM ${observation.utmCode} · kwadrant ${observation.utmQuadrant}")
                } else {
                    append("\nGeen kaartlocatie")
                }
            }

            content.addView(TextView(requireContext()).apply {
                text = detail
                setTextColor(Color.WHITE)
                textSize = 14f
            })
            val actions = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.END
            }
            actions.addView(Button(requireContext()).apply {
                text = "Bewerken"
                setOnClickListener { editObservation(observation) }
            })
            actions.addView(Button(requireContext()).apply {
                text = "Verwijderen"
                setOnClickListener { confirmDelete(observation) }
            })
            content.addView(actions)
            card.addView(content)
            list.addView(card)
        }
    }

    private fun showMessage(message: String) {
        binding.observationsList.removeAllViews()
        binding.observationsList.addView(TextView(requireContext()).apply {
            text = message
            setTextColor(Color.WHITE)
            setPadding(12, 12, 12, 12)
        })
    }

    private fun editObservation(observation: ObservationEntity) {
        ObservationEditorDialog.show(
            requireContext(),
            observation,
            onSave = { edited, complete ->
                val context = requireContext().applicationContext
                SurveyDatabaseProvider.executeIo {
                    try {
                        val updated = SurveyDatabaseProvider.database(context).surveyDao()
                            .updateObservation(edited)
                        check(updated == 1) { "Waarneming bestaat niet meer (${edited.id})" }
                        ProjectDataJsonStore.syncAsync(context)
                        SurveyDatabaseProvider.onMain {
                            if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                                complete(Result.success(Unit))
                                loadObservations()
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("ObservationsFragment", "Waarneming bewerken mislukt", e)
                        SurveyDatabaseProvider.onMain {
                            if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                                complete(Result.failure(e))
                                android.widget.Toast.makeText(
                                    requireContext(),
                                    "Waarneming kon niet worden bijgewerkt",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                                loadObservations()
                            }
                        }
                    }
                }
            }
        )
    }

    private fun confirmDelete(observation: ObservationEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle("Waarneming verwijderen?")
            .setMessage("Deze actie verwijdert de waarneming definitief.")
            .setNegativeButton("Annuleren", null)
            .setPositiveButton("Verwijderen") { _, _ ->
                val progress = ProgressDialogHelper.show(
                    requireContext(),
                    "Waarneming verwijderen…"
                )
                val context = requireContext().applicationContext
                SurveyDatabaseProvider.executeIo {
                    try {
                        val deleted = SurveyDatabaseProvider.database(context).surveyDao()
                            .deleteObservation(observation.id)
                        check(deleted == 1) { "Waarneming bestaat niet meer (${observation.id})" }
                        ProjectDataJsonStore.syncAsync(context)
                        SurveyDatabaseProvider.onMain {
                            progress.dismiss()
                            if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                                loadObservations()
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("ObservationsFragment", "Waarneming verwijderen mislukt", e)
                        SurveyDatabaseProvider.onMain {
                            progress.dismiss()
                            if (_binding != null && !SurveyDatabaseProvider.isClosing) {
                                android.widget.Toast.makeText(
                                    requireContext(),
                                    "Waarneming kon niet worden verwijderd",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                                loadObservations()
                            }
                        }
                    }
                }
            }
            .show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
