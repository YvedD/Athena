package be.npmiddenkust.athena

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import be.npmiddenkust.athena.databinding.FragmentSessionsBinding
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyRoundStore
import be.npmiddenkust.athena.data.WeatherService
import be.npmiddenkust.athena.data.WeatherSnapshot
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.button.MaterialButton
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Rondes-scherm: één tabblad per telronde (1-3), gebaseerd op het klassieke waarnemingsformulier. */
class SessionsFragment : Fragment() {

    private var _binding: FragmentSessionsBinding? = null
    private val binding get() = _binding!!

    private val year = 2027
    private val roundCount = 3
    private val rounds = Array(roundCount) { JSONObject() }
    private var current = 0

    private val textFields = LinkedHashMap<String, TextInputEditText>()
    private val chipGroups = LinkedHashMap<String, ChipGroup>()
    private lateinit var standplaatsContainer: LinearLayout

    private val textKeys = listOf(
        "waarnemer_naam" to R.string.sessions_field_observer_name,
        "waarnemer_straat" to R.string.sessions_field_street,
        "waarnemer_postcode" to R.string.sessions_field_postal,
        "waarnemer_gemeente" to R.string.sessions_field_municipality,
        "waarnemer_tel" to R.string.sessions_field_phone,
        "waarnemer_email" to R.string.sessions_field_email,
        "medewaarnemers" to R.string.sessions_field_co_observers,
        "teldatum" to R.string.sessions_field_date,
        "stafkaartnummer" to R.string.sessions_field_map_sheet,
        "gemeente_telgebied" to R.string.sessions_field_area_municipality,
        "temperatuur_c" to R.string.sessions_field_temp
    )

    private val chipOptions = linkedMapOf(
        "neerslag" to (R.string.sessions_chip_precip to listOf("Droog", "Buien", "Sneeuw", "Hagel", "Mist", "Motregen")),
        "bewolking" to (R.string.sessions_chip_cloud to listOf("Hemel open", "Hemel half-open", "Hemel bedekt")),
        "maan" to (R.string.sessions_chip_moon to listOf("Volle maan", "Halve maan", "Nieuwe maan")),
        "wind" to (R.string.sessions_chip_wind to listOf("Windstil", "Lichte wind", "Stevige bries", "Storm"))
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSessionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        loadFromFile()
        current = SurveyRoundStore.activeRound(requireContext()) - 1
        buildForm()

        for (i in 1..roundCount) binding.tabsRounds.addTab(binding.tabsRounds.newTab().setText(getString(R.string.round_number_format, i)))
        binding.tabsRounds.getTabAt(current)?.select()
        populate(current)

        binding.tabsRounds.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                rounds[current] = collect()
                persistRounds()
                current = tab.position
                SurveyRoundStore.setActiveRound(requireContext(), current + 1)
                populate(current)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        binding.btnSaveSession.setOnClickListener {
            rounds[current] = collect()
            binding.tvSessionStatus.text = getString(R.string.sessions_saving_round_format, current + 1)
            try {
                saveToFile()
            } catch (e: Exception) {
                android.util.Log.e("SessionsFragment", "JSON-back-up opslaan mislukt", e)
                binding.tvSessionStatus.setText(R.string.sessions_backup_failed_room_saving)
            }
            persistRounds()
        }

        loadRoundsFromRoom()
    }

    // ---------- UI opbouw ----------

    private fun section(title: String): TextView = TextView(requireContext()).apply {
        text = title
        setTextColor(Color.parseColor("#7FE3F0"))
        textSize = 13f
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        val d = resources.displayMetrics.density
        setPadding(0, (18 * d).toInt(), 0, (2 * d).toInt())
        isAllCaps = true
    }

    private fun field(hint: String): Pair<TextInputLayout, TextInputEditText> {
        val til = layoutInflater.inflate(R.layout.view_field, null, false) as TextInputLayout
        til.hint = hint
        til.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        return til to til.findViewById(R.id.field_edit)
    }

    private fun buildForm() {
        val c = binding.formContainer
        c.removeAllViews()
        textFields.clear()
        chipGroups.clear()

        c.addView(section(getString(R.string.sessions_section_observer)))
        for (k in listOf("waarnemer_naam", "waarnemer_straat", "waarnemer_postcode", "waarnemer_gemeente", "waarnemer_tel", "waarnemer_email", "medewaarnemers", "teldatum")) {
            addTextField(c, k)
        }
        c.addView(section(getString(R.string.sessions_section_area)))
        c.addView(outlinedButton(getString(R.string.sessions_btn_gps_utm)) {
            withLocation { loc ->
                val cell = UtmUtil.cellFor(loc.latitude, loc.longitude)
                if (cell == null) {
                    binding.tvSessionStatus.setText(R.string.sessions_utm_unknown)
                } else {
                    textFields["stafkaartnummer"]?.setText(cell.hok)
                    binding.tvSessionStatus.text = getString(R.string.sessions_location_format, cell.hok, cell.kwadrant)
                }
            }
        })
        for (k in listOf("stafkaartnummer", "gemeente_telgebied")) addTextField(c, k)

        c.addView(section(getString(R.string.sessions_section_weather)))
        c.addView(outlinedButton(getString(R.string.sessions_btn_auto_weather)) { fetchWeather() })
        addTextField(c, "temperatuur_c")
        for ((key, pair) in chipOptions) {
            val label = TextView(requireContext()).apply {
                setText(pair.first)
                setTextColor(Color.parseColor("#B8C7C0"))
                textSize = 12f
                setPadding(0, 12, 0, 0)
            }
            c.addView(label)
            val group = ChipGroup(requireContext()).apply {
                isSingleSelection = true
                isSelectionRequired = false
            }
            for (opt in pair.second) {
                val chip = layoutInflater.inflate(R.layout.view_chip, group, false) as Chip
                chip.text = opt
                chip.id = View.generateViewId()
                group.addView(chip)
            }
            chipGroups[key] = group
            c.addView(group)
        }

        c.addView(section(getString(R.string.sessions_section_stations)))
        standplaatsContainer = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        c.addView(standplaatsContainer)
        val add = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.sessions_btn_add_station)
            setOnClickListener { addStandplaats(null) }
        }
        c.addView(add)
    }

    private fun addTextField(parent: LinearLayout, key: String) {
        val hint = getString(textKeys.first { it.first == key }.second)
        val (til, edit) = field(hint)
        if (key == "temperatuur_c") edit.inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_SIGNED or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        if (key == "waarnemer_tel") edit.inputType = android.text.InputType.TYPE_CLASS_PHONE
        if (key == "waarnemer_postcode") edit.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        if (key == "waarnemer_email") edit.inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        textFields[key] = edit
        parent.addView(til)
    }

    /** Eén standplaats: code, startuur casette en 3 waarnemingen (nr + roept vanaf), zoals op het formulier. */
    private fun addStandplaats(data: JSONObject?) {
        val ctx = requireContext()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_vt5_glass_subpanel)
            val p = (10 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = p }
        }
        fun tagged(hint: String, tag: String, value: String?): TextInputLayout {
            val (til, edit) = field(hint)
            edit.tag = tag
            edit.setText(value.orEmpty())
            box.addView(til)
            return til
        }
        tagged(getString(R.string.sessions_field_station_code), "code", data?.optString("code"))
        val savedLocation = JSONObject().apply {
            if (data?.has("lat") == true && data.has("lon")) {
                put("lat", data.optDouble("lat"))
                put("lon", data.optDouble("lon"))
                put("utm", data.optString("utm"))
                put("quadrant", data.optString("kwadrant"))
            }
        }
        box.addView(TextView(ctx).apply {
            tag = "location_data"
            visibility = View.GONE
            text = savedLocation.toString()
        })
        box.addView(outlinedButton(getString(R.string.sessions_btn_gps_station)) {
            withLocation { loc ->
                val cell = UtmUtil.cellFor(loc.latitude, loc.longitude)
                if (cell != null) {
                    box.findViewWithTag<TextInputEditText>("code")?.setText(cell.hok + cell.kwadrant)
                    box.findViewWithTag<TextView>("location_data")?.text = JSONObject()
                        .put("lat", loc.latitude)
                        .put("lon", loc.longitude)
                        .put("utm", cell.hok)
                        .put("quadrant", cell.kwadrant)
                        .toString()
                    binding.tvSessionStatus.text = getString(R.string.sessions_station_location_format, cell.hok, cell.kwadrant)
                }
            }
        })
        tagged(getString(R.string.sessions_field_cassette_start), "startuur_casette", data?.optString("startuur_casette"))
        val obs = data?.optJSONArray("waarnemingen")
        for (i in 0 until 3) {
            val o = obs?.optJSONObject(i)
            tagged(getString(R.string.sessions_field_obs_nr_format, i + 1), "nr_$i", o?.optString("nr"))
            tagged(getString(R.string.sessions_field_calling_from_format, i + 1), "roept_$i", o?.optString("roept_vanaf"))
        }
        val remove = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.sessions_btn_remove_station)
            setOnClickListener { standplaatsContainer.removeView(box) }
        }
        box.addView(remove)
        standplaatsContainer.addView(box)
    }

    // ---------- GPS & weer ----------

    private var pendingLocationAction: ((android.location.Location) -> Unit)? = null

    private val locationPermLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        if (res.values.any { it }) pendingLocationAction?.let { withLocation(it) }
        else binding.tvSessionStatus.setText(R.string.sessions_location_denied)
        pendingLocationAction = null
    }

    private fun outlinedButton(label: String, onClick: () -> Unit): MaterialButton =
        MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = label
            setOnClickListener { onClick() }
        }

    @android.annotation.SuppressLint("MissingPermission")
    private fun withLocation(action: (android.location.Location) -> Unit) {
        val ctx = requireContext()
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            ctx, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) {
            pendingLocationAction = action
            locationPermLauncher.launch(arrayOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ))
            return
        }
        val lm = ctx.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val provider = when {
            lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) -> android.location.LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER) -> android.location.LocationManager.NETWORK_PROVIDER
            else -> {
                binding.tvSessionStatus.setText(R.string.sessions_location_disabled)
                return
            }
        }
        binding.tvSessionStatus.setText(R.string.sessions_location_fetching)
        val progress = ProgressDialogHelper.show(ctx, getString(R.string.sessions_location_fetching))
        val deliver = { loc: android.location.Location? ->
            progress.dismiss()
            if (_binding != null) {
                if (loc == null) binding.tvSessionStatus.setText(R.string.sessions_location_not_found)
                else action(loc)
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            lm.getCurrentLocation(provider, null, androidx.core.content.ContextCompat.getMainExecutor(ctx)) { loc -> deliver(loc) }
        } else {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(provider, { loc -> deliver(loc) }, android.os.Looper.getMainLooper())
        }
    }

    private fun fetchWeather() {
        withLocation { loc ->
            binding.tvSessionStatus.setText(R.string.weather_fetching_progress)
            val progress = ProgressDialogHelper.show(
                requireContext(),
                getString(R.string.weather_fetching_progress)
            )
            WeatherService.fetch(loc.latitude, loc.longitude) { result ->
                progress.dismiss()
                if (_binding == null) return@fetch
                result.fold(
                    onSuccess = ::applyWeather,
                    onFailure = {
                        android.util.Log.e("SessionsFragment", "YR.no weersgegevens ophalen mislukt", it)
                        binding.tvSessionStatus.setText(R.string.sessions_weather_failed)
                    }
                )
            }
        }
    }

    private fun selectChip(key: String, label: String?) {
        val g = chipGroups[key] ?: return
        g.clearCheck()
        if (label.isNullOrEmpty()) return
        for (i in 0 until g.childCount) {
            val chip = g.getChildAt(i) as Chip
            if (chip.text.toString() == label) chip.isChecked = true
        }
    }

    private fun applyWeather(weather: WeatherSnapshot) {
        weather.temperatureC.takeIf(String::isNotBlank)?.let {
            textFields["temperatuur_c"]?.setText(it)
        }
        selectChip("neerslag", weather.precipitation)
        selectChip("bewolking", weather.cloudCover)
        selectChip("wind", weather.wind)
        selectChip("maan", weather.moonPhase)
        binding.tvSessionStatus.text = getString(
            R.string.sessions_weather_filled_format,
            weather.precipitation,
            weather.cloudCover,
            weather.temperatureC.ifBlank { "?" }
        )
    }

    // ---------- Data <-> formulier ----------

    private fun collect(): JSONObject {
        val o = JSONObject()
        o.put("ronde", current + 1)
        for ((k, e) in textFields) o.put(k, e.text?.toString()?.trim().orEmpty())
        for ((k, g) in chipGroups) {
            val chip = g.findViewById<Chip?>(g.checkedChipId)
            o.put(k, chip?.text?.toString() ?: "")
        }
        val arr = JSONArray()
        for (i in 0 until standplaatsContainer.childCount) {
            val box = standplaatsContainer.getChildAt(i) as ViewGroup
            fun v(tag: String) = (box.findViewWithTag<TextInputEditText>(tag))?.text?.toString()?.trim().orEmpty()
            val sp = JSONObject()
            sp.put("code", v("code"))
            sp.put("startuur_casette", v("startuur_casette"))
            try {
                val location = JSONObject(
                    box.findViewWithTag<TextView>("location_data")?.text?.toString().orEmpty()
                )
                if (location.has("lat") && location.has("lon")) {
                    sp.put("lat", location.getDouble("lat"))
                    sp.put("lon", location.getDouble("lon"))
                    sp.put("utm", location.optString("utm"))
                    sp.put("kwadrant", location.optString("quadrant"))
                }
            } catch (e: Exception) {
                android.util.Log.e("SessionsFragment", "Standplaatscoördinaten verwerken mislukt", e)
            }
            val obs = JSONArray()
            for (j in 0 until 3) {
                val nr = v("nr_$j")
                val roept = v("roept_$j")
                if (nr.isNotEmpty() || roept.isNotEmpty()) {
                    obs.put(JSONObject().put("nr", nr).put("roept_vanaf", roept))
                }
            }
            sp.put("waarnemingen", obs)
            arr.put(sp)
        }
        o.put("standplaatsen", arr)
        return o
    }

    private fun populate(index: Int) {
        val d = rounds[index]
        val today = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        for ((k, e) in textFields) {
            var value = d.optString(k)
            if (value.isEmpty() && k.startsWith("waarnemer_") || value.isEmpty() && k == "medewaarnemers") {
                // waarnemergegevens overnemen uit een andere ronde
                value = rounds.map { it.optString(k) }.firstOrNull { it.isNotEmpty() }.orEmpty()
            }
            if (value.isEmpty() && k == "teldatum") value = today
            e.setText(value)
        }
        for ((k, g) in chipGroups) {
            g.clearCheck()
            val wanted = d.optString(k)
            for (i in 0 until g.childCount) {
                val chip = g.getChildAt(i) as Chip
                if (chip.text.toString() == wanted && wanted.isNotEmpty()) chip.isChecked = true
            }
        }
        standplaatsContainer.removeAllViews()
        val sps = d.optJSONArray("standplaatsen")
        if (sps != null && sps.length() > 0) {
            for (i in 0 until sps.length()) addStandplaats(sps.getJSONObject(i))
        } else {
            addStandplaats(null)
        }
    }

    // ---------- Opslag ----------

    private fun file(): File {
        val base = requireContext().getExternalFilesDir(null) ?: requireContext().filesDir
        return File(File(base, "logs").apply { mkdirs() }, "rondes_$year.json")
    }

    private fun loadFromFile() {
        try {
            val f = file()
            if (!f.exists()) return
            val arr = JSONObject(f.readText()).optJSONArray("rondes") ?: return
            for (i in 0 until minOf(arr.length(), roundCount)) rounds[i] = arr.getJSONObject(i)
        } catch (e: Exception) {
            android.util.Log.e("SessionsFragment", "Bestaande ronde-back-up laden mislukt", e)
        }
    }

    private fun saveToFile() {
        val arr = JSONArray()
        rounds.forEachIndexed { i, r -> if (!r.has("ronde")) r.put("ronde", i + 1); arr.put(r) }
        val root = JSONObject().put("project", "Steenuil $year").put("jaar", year).put("rondes", arr)
        FileOutputStream(file()).use { output ->
            output.write(root.toString(2).toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
    }

    private fun loadRoundsFromRoom() {
        val context = requireContext().applicationContext
        val yearToLoad = year
        val legacy = rounds.mapIndexed { index, round ->
            JSONObject(round.toString()).put("ronde", index + 1)
        }
        SurveyDatabaseProvider.executeIo {
            try {
                val dao = SurveyDatabaseProvider.database(context).surveyDao()
                val stored = dao.getRoundsForYear(yearToLoad)
                if (stored.isEmpty()) {
                    legacy.forEach { SurveyRoundStore.saveFormRound(context, yearToLoad, it) }
                    val migrated = dao.getRoundsForYear(yearToLoad)
                    val migratedForms = migrated.associate {
                        it.roundNumber to SurveyRoundStore.toFormJson(
                            it,
                            dao.getStationsForRound(it.id)
                        )
                    }
                    SurveyDatabaseProvider.onMain {
                        if (_binding == null) return@onMain
                        migrated.forEach { row ->
                            val index = row.roundNumber - 1
                            if (index !in rounds.indices) return@forEach
                            val merged = JSONObject(rounds[index].toString())
                            val fromRoom = migratedForms[row.roundNumber] ?: return@forEach
                            listOf(
                                "waarnemer_naam",
                                "waarnemer_straat",
                                "waarnemer_postcode",
                                "waarnemer_gemeente",
                                "waarnemer_tel",
                                "waarnemer_email"
                            ).forEach { key ->
                                if (merged.optString(key).isBlank() &&
                                    fromRoom.optString(key).isNotBlank()
                                ) {
                                    merged.put(key, fromRoom.optString(key))
                                }
                            }
                            rounds[index] = merged
                        }
                        for (key in listOf(
                            "waarnemer_naam",
                            "waarnemer_straat",
                            "waarnemer_postcode",
                            "waarnemer_gemeente",
                            "waarnemer_tel",
                            "waarnemer_email"
                        )) {
                            val field = textFields[key] ?: continue
                            val value = rounds[current].optString(key)
                            if (field.text.isNullOrBlank() && value.isNotBlank()) field.setText(value)
                        }
                    }
                    return@executeIo
                }
                val storedForms = stored.associate {
                    it.roundNumber to SurveyRoundStore.toFormJson(
                        it,
                        dao.getStationsForRound(it.id)
                    )
                }
                SurveyDatabaseProvider.onMain {
                    if (_binding == null) return@onMain
                    stored.forEach {
                        if (it.roundNumber in 1..roundCount) {
                            rounds[it.roundNumber - 1] = storedForms[it.roundNumber]!!
                        }
                    }
                    populate(current)
                    binding.tvSessionStatus.setText(R.string.sessions_rounds_loaded)
                }
            } catch (e: Exception) {
                android.util.Log.e("SessionsFragment", "Rondes laden uit Room mislukt", e)
                SurveyDatabaseProvider.onMain {
                    if (_binding != null) {
                        binding.tvSessionStatus.setText(R.string.sessions_rounds_load_failed)
                    }
                }
            }
        }
    }

    private fun persistRounds() {
        val context = context?.applicationContext ?: return
        val yearToSave = year
        val snapshots = rounds.mapIndexed { index, round ->
            JSONObject(round.toString()).put("ronde", index + 1)
        }
        SurveyDatabaseProvider.executeIo {
            try {
                snapshots.forEach { SurveyRoundStore.saveFormRound(context, yearToSave, it) }
                SurveyDatabaseProvider.onMain {
                    if (_binding != null) {
                        binding.tvSessionStatus.text = getString(
                            R.string.sessions_round_saved_format,
                            current + 1,
                            rounds[current].optString("teldatum")
                        )
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("SessionsFragment", "Rondes opslaan in Room mislukt", e)
                SurveyDatabaseProvider.onMain {
                    if (_binding != null) {
                        binding.tvSessionStatus.setText(R.string.sessions_rounds_save_failed)
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (_binding != null) {
            rounds[current] = collect()
            try {
                saveToFile()
            } catch (e: Exception) {
                android.util.Log.e("SessionsFragment", "JSON-back-up opslaan bij pauzeren mislukt", e)
            }
            persistRounds()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
