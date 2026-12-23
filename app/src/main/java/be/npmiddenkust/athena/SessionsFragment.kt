package be.npmiddenkust.athena

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import be.npmiddenkust.athena.databinding.FragmentSessionsBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SessionsFragment : Fragment() {

    private var _binding: FragmentSessionsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSessionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val today = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
        binding.etDate.setText(today)

        binding.btnSaveSession.setOnClickListener {
            val round = when (binding.rgRound.checkedRadioButtonId) {
                R.id.rb_round_1 -> 1
                R.id.rb_round_2 -> 2
                R.id.rb_round_3 -> 3
                else -> 1
            }

            val observer = binding.etObserver.text?.toString()?.trim().orEmpty()
            val date = binding.etDate.text?.toString()?.trim().orEmpty()
            val utm = binding.etUtmGrid.text?.toString()?.trim().orEmpty()

            if (observer.isEmpty()) {
                binding.tvSessionStatus.text = "Vul minstens de naam van de waarnemer in."
                return@setOnClickListener
            }

            val utmLabel = if (utm.isNotEmpty()) " · UTM: $utm" else ""
            binding.tvSessionStatus.text = "Opgeslagen: Ronde $round ($date) · $observer$utmLabel"
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}