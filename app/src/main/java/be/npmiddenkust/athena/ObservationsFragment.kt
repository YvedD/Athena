package be.npmiddenkust.athena

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import be.npmiddenkust.athena.databinding.FragmentObservationsBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ObservationsFragment : Fragment() {

    private var _binding: FragmentObservationsBinding? = null
    private val binding get() = _binding!!

    private val observations = mutableListOf<String>()
    private var nextLetter: Char = 'A'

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

        prefillDefaults()

        binding.btnAddObservation.setOnClickListener {
            val code = binding.etObsCode.text?.toString()?.trim().orEmpty()
                .ifEmpty { nextLetter.toString() }
            val time = binding.etObsTime.text?.toString()?.trim().orEmpty()
                .ifEmpty { currentTime() }

            val type = when (binding.rgObsType.checkedRadioButtonId) {
                R.id.rb_type_call -> "Roepend"
                R.id.rb_type_sight -> "Zicht"
                R.id.rb_type_both -> "Beide"
                else -> "Roepend"
            }

            val simultaneous = if (binding.cbSimultaneous.isChecked) " · Simultaan" else ""
            val direction = binding.etObsDirection.text?.toString()?.trim().orEmpty()
            val notes = binding.etObsNotes.text?.toString()?.trim().orEmpty()

            val dirText = if (direction.isNotEmpty()) " · $direction" else ""
            val notesText = if (notes.isNotEmpty()) "\n   $notes" else ""

            val entry = "[$code] $time — $type$simultaneous$dirText$notesText"
            observations.add(0, entry)
            binding.tvObservationsList.text = observations.joinToString("\n\n")

            if (nextLetter < 'Z') nextLetter++
            binding.etObsDirection.text?.clear()
            binding.etObsNotes.text?.clear()
            binding.cbSimultaneous.isChecked = false
            prefillDefaults()
        }
    }

    private fun prefillDefaults() {
        binding.etObsCode.setText(nextLetter.toString())
        binding.etObsTime.setText(currentTime())
    }

    private fun currentTime(): String {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}