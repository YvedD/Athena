package be.npmiddenkust.athena

import android.os.Bundle
import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import be.npmiddenkust.athena.databinding.FragmentProtocolBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ProtocolFragment : Fragment() {

    private var _binding: FragmentProtocolBinding? = null
    private val binding get() = _binding!!

    private var timer: CountDownTimer? = null
    private var playbackCycle: Int = 0
    private var isPlaybackPhase: Boolean = false
    private var skippedPlayback: Boolean = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProtocolBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnPrimaryAction.setOnClickListener {
            skippedPlayback = false
            playbackCycle = 1
            isPlaybackPhase = true
            startCountdown(
                seconds = 60,
                stepTitle = "Stap 1: 1 min acclimatiseren",
                cycleText = "Acclimatisatie actief — luister naar reeds roepende steenuilen",
                recordStartTime = false
            )
        }

        binding.btnAlreadyCalling.setOnClickListener {
            cancelTimer()
            skippedPlayback = true
            playbackCycle = 0
            isPlaybackPhase = false
            binding.tvStepTitle.text = "Geluid overgeslagen (reeds roepend)"
            binding.tvCycleInfo.text = "Ga rechtstreeks naar waarneming registreren of naluisteren"
            binding.tvTimer.text = "00:00"
        }

        binding.btnStopReaction.setOnClickListener {
            cancelTimer()
            val now = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            binding.tvStepTitle.text = "Reactie geregistreerd om $now"
            binding.tvCycleInfo.text = "Geluid gestopt — noteer letter, richting en simultane roepen"
        }

        binding.btnPostListen.setOnClickListener {
            isPlaybackPhase = false
            startCountdown(
                seconds = 300,
                stepTitle = "Stap 8: 5 min naluisteren",
                cycleText = "Bijkomende waarnemingen registreren",
                recordStartTime = false
            )
        }

        binding.btnPrimaryAction.text = "Start acclimatisatie (1m)"
        binding.btnPrimaryAction.setOnClickListener {
            if (playbackCycle == 0 && !isPlaybackPhase && binding.tvStepTitle.text.startsWith("Stap 1")) {
                startCountdown(
                    seconds = 60,
                    stepTitle = "Stap 1: 1 min acclimatiseren",
                    cycleText = "Acclimatisatie actief — wacht op reeds roepende steenuilen",
                    recordStartTime = false
                )
                binding.btnPrimaryAction.text = "Start standaardgeluid (3× 1m/1m)"
            } else {
                startStandardCycle(cycle = 1, playSound = true)
            }
        }
    }

    private fun startStandardCycle(cycle: Int, playSound: Boolean) {
        if (cycle > 3) {
            binding.btnPostListen.performClick()
            return
        }
        playbackCycle = cycle
        isPlaybackPhase = playSound

        val label = if (playSound) "geluid" else "stilte"
        startCountdown(
            seconds = 60,
            stepTitle = "Standaardgeluid · Ronde $cycle/3 ($label)",
            cycleText = "Standaardgeluid: $cycle / 3 herhalingen (1m geluid · 1m stilte)",
            recordStartTime = cycle == 1 && playSound
        ) {
            if (playSound) {
                startStandardCycle(cycle = cycle, playSound = false)
            } else {
                startStandardCycle(cycle = cycle + 1, playSound = true)
            }
        }
    }

    private fun startCountdown(
        seconds: Int,
        stepTitle: String,
        cycleText: String,
        recordStartTime: Boolean,
        onFinish: () -> Unit = {}
    ) {
        cancelTimer()
        binding.tvStepTitle.text = stepTitle
        binding.tvCycleInfo.text = cycleText

        if (recordStartTime) {
            val now = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            binding.tvStartTime.text = "Starttijd geluid: $now"
        }

        timer = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val totalSec = (millisUntilFinished / 1000L).coerceAtLeast(0L)
                val min = totalSec / 60L
                val sec = totalSec % 60L
                binding.tvTimer.text = String.format(Locale.getDefault(), "%02d:%02d", min, sec)
            }

            override fun onFinish() {
                binding.tvTimer.text = "00:00"
                onFinish()
            }
        }.start()
    }

    private fun cancelTimer() {
        timer?.cancel()
        timer = null
    }

    override fun onDestroyView() {
        cancelTimer()
        _binding = null
        super.onDestroyView()
    }
}