package be.npmiddenkust.athena

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.activity.OnBackPressedCallback
import be.npmiddenkust.athena.databinding.FragmentProtocolBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ProtocolFragment : Fragment() {
    private var _binding: FragmentProtocolBinding? = null
    private val binding get() = checkNotNull(_binding)
    private var phaseTimer: CountDownTimer? = null
    private var mediaPlayer: MediaPlayer? = null
    private var phaseEndElapsed = 0L
    private var protocolStartedAtMillis = 0L
    private var playbackSession = 0
    private var isRunning = false
    private var eventHandled = false
    private var stationLatitude = 0.0
    private var stationLongitude = 0.0
    private var stationUtmCode = ""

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
        stationLatitude = requireArguments().getDouble(ARG_LATITUDE)
        stationLongitude = requireArguments().getDouble(ARG_LONGITUDE)
        stationUtmCode = requireArguments().getString(ARG_UTM_CODE).orEmpty()
        binding.tvStationLabel.text = getString(R.string.protocol_station_utm_format, stationUtmCode)
        binding.btnPrimaryAction.setOnClickListener { startProtocol() }
        binding.btnAlreadyCalling.setOnClickListener { requestObservation(skippedPlayback = true) }
        binding.btnStopReaction.setOnClickListener { requestObservation(skippedPlayback = false) }
        binding.btnPostListen.setOnClickListener { startPostListening() }
        binding.btnPostListen.visibility = View.GONE
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    stopProtocolUi()
                    (activity as? MainActivity)?.cancelFieldProtocol()
                }
            }
        )

        if (requireArguments().getBoolean(ARG_AUTO_START)) {
            startProtocol()
        }
    }

    private fun startProtocol() {
        if (isRunning || eventHandled) return
        isRunning = true
        protocolStartedAtMillis = System.currentTimeMillis()
        requireActivity().window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        binding.btnPrimaryAction.isEnabled = false
        binding.btnAlreadyCalling.isEnabled = true
        binding.tvStartTime.text = getString(R.string.protocol_start_time_format, formatTime(protocolStartedAtMillis))
        startTimedPhase(
            seconds = ACCLIMATIZATION_SECONDS,
            title = getString(R.string.protocol_phase_acclimatize_title),
            detail = getString(R.string.protocol_phase_acclimatize_detail)
        ) { startPlaybackSession(1) }
    }

    private fun startPlaybackSession(session: Int) {
        if (!isAdded || eventHandled) return
        playbackSession = session
        val player = try {
            MediaPlayer.create(requireContext(), R.raw.steenuil)
                ?: error("Het geluidsfragment kon niet worden geopend")
        } catch (error: Exception) {
            android.util.Log.e(TAG, "Geluidsfragment starten mislukt", error)
            stopProtocolUi()
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.protocol_audio_play_failed),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        val clipDuration = player.duration
        if (clipDuration <= 0) {
            player.release()
            stopProtocolUi()
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.protocol_audio_duration_failed),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }

        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.isLooping = true
            player.setOnErrorListener { failedPlayer, what, extra ->
                android.util.Log.e(TAG, "Audio playback fout ($what/$extra)")
                failedPlayer.release()
                if (mediaPlayer === failedPlayer) mediaPlayer = null
                stopProtocolUi()
                if (isAdded) {
                    android.widget.Toast.makeText(
                        requireContext(),
                        getString(R.string.protocol_audio_playback_error),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
                true
            }
            mediaPlayer = player
            player.start()
        } catch (error: Exception) {
            android.util.Log.e(TAG, "Geluidsfragment starten mislukt", error)
            player.release()
            mediaPlayer = null
            stopProtocolUi()
            android.widget.Toast.makeText(
                requireContext(),
                getString(R.string.protocol_audio_play_failed),
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }

        binding.btnStopReaction.isEnabled = true
        binding.tvStartTime.text = getString(
            R.string.protocol_session_start_time_format,
            session,
            formatTime(System.currentTimeMillis()),
            clipDuration / 1000
        )
        startTimedPhase(
            seconds = PLAYBACK_SECONDS,
            title = getString(R.string.protocol_session_title_format, session),
            detail = getString(R.string.protocol_session_detail)
        ) {
            stopPlayback()
            if (session < SESSION_COUNT) {
                startTimedPhase(
                    seconds = INTERVAL_SECONDS,
                    title = getString(R.string.protocol_interval_title),
                    detail = getString(R.string.protocol_interval_detail_format, session + 1)
                ) { startPlaybackSession(session + 1) }
            } else {
                startPostListening()
            }
        }
    }

    private fun startTimedPhase(
        seconds: Int,
        title: String,
        detail: String,
        onPhaseFinished: () -> Unit
    ) {
        phaseTimer?.cancel()
        phaseEndElapsed = SystemClock.elapsedRealtime() + seconds * 1_000L
        binding.tvStepTitle.text = title
        binding.tvCycleInfo.text = detail
        updateTimerText(seconds * 1_000L)
        phaseTimer = object : CountDownTimer(seconds * 1_000L, 200L) {
            override fun onTick(millisUntilFinished: Long) {
                updateTimerText((phaseEndElapsed - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            }

            override fun onFinish() {
                binding.tvTimer.setText(R.string.protocol_timer_zero)
                onPhaseFinished()
            }
        }.start()
    }

    private fun startPostListening() {
        stopPlayback()
        binding.btnPostListen.visibility = View.GONE
        startTimedPhase(
            seconds = POST_LISTEN_SECONDS,
            title = getString(R.string.protocol_post_listen_title),
            detail = getString(R.string.protocol_post_listen_detail)
        ) {
            stopProtocolUi()
            binding.tvStepTitle.setText(R.string.protocol_completed_title)
            binding.tvCycleInfo.setText(R.string.protocol_completed_detail)
            binding.tvTimer.setText(R.string.protocol_timer_zero)
        }
    }

    private fun requestObservation(skippedPlayback: Boolean) {
        if (eventHandled) return
        eventHandled = true
        val eventTime = System.currentTimeMillis()
        stopProtocolUi()
        val result = Bundle().apply {
            putDouble(MapFragment.RESULT_STATION_LATITUDE, stationLatitude)
            putDouble(MapFragment.RESULT_STATION_LONGITUDE, stationLongitude)
            putString(MapFragment.RESULT_STATION_UTM, stationUtmCode)
            putLong(MapFragment.RESULT_PROTOCOL_STARTED_AT, protocolStartedAtMillis.takeIf { it > 0 } ?: eventTime)
            putLong(MapFragment.RESULT_OBSERVED_AT, eventTime)
            putBoolean(MapFragment.RESULT_PLAYBACK_SKIPPED, skippedPlayback)
        }
        (activity as? MainActivity)?.completeProtocolObservation(result)
    }

    private fun stopProtocolUi() {
        phaseTimer?.cancel()
        phaseTimer = null
        stopPlayback()
        isRunning = false
        if (isAdded) {
            requireActivity().window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            _binding?.btnPrimaryAction?.isEnabled = true
        }
    }

    private fun stopPlayback() {
        mediaPlayer?.let { player ->
            mediaPlayer = null
            try {
                if (player.isPlaying) player.stop()
            } catch (error: IllegalStateException) {
                android.util.Log.w(TAG, "Audio stopte al voordat de stop werd verwerkt", error)
            } finally {
                player.release()
            }
        }
    }

    private fun updateTimerText(millis: Long) {
        val totalSeconds = (millis / 1_000L).coerceAtLeast(0L)
        binding.tvTimer.text = String.format(
            Locale.getDefault(),
            "%02d:%02d",
            totalSeconds / 60L,
            totalSeconds % 60L
        )
    }

    private fun formatTime(timeMillis: Long): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timeMillis))

    override fun onStop() {
        if (isRunning) {
            stopProtocolUi()
            _binding?.tvStepTitle?.setText(R.string.protocol_interrupted_title)
            _binding?.tvCycleInfo?.setText(R.string.protocol_interrupted_detail)
        }
        super.onStop()
    }

    override fun onDestroyView() {
        stopProtocolUi()
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val TAG = "ProtocolFragment"
        private const val ACCLIMATIZATION_SECONDS = 60
        private const val PLAYBACK_SECONDS = 60
        private const val INTERVAL_SECONDS = 60
        private const val POST_LISTEN_SECONDS = 300
        private const val SESSION_COUNT = 3
        internal const val ESTIMATED_STATION_DURATION_SECONDS =
            ACCLIMATIZATION_SECONDS +
                SESSION_COUNT * PLAYBACK_SECONDS +
                (SESSION_COUNT - 1) * INTERVAL_SECONDS +
                POST_LISTEN_SECONDS
        private const val ARG_LATITUDE = "station_latitude"
        private const val ARG_LONGITUDE = "station_longitude"
        private const val ARG_UTM_CODE = "station_utm_code"
        private const val ARG_AUTO_START = "auto_start"

        fun newInstance(
            latitude: Double,
            longitude: Double,
            utmCode: String,
            autoStart: Boolean = true
        ) = ProtocolFragment().apply {
            arguments = Bundle().apply {
                putDouble(ARG_LATITUDE, latitude)
                putDouble(ARG_LONGITUDE, longitude)
                putString(ARG_UTM_CODE, utmCode)
                putBoolean(ARG_AUTO_START, autoStart)
            }
        }
    }
}
