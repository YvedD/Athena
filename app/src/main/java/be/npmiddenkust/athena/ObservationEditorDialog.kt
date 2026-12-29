package be.npmiddenkust.athena

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import be.npmiddenkust.athena.data.FieldSurveyVisitStore
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.WeatherService
import android.view.ContextThemeWrapper
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

internal object ObservationEditorDialog {
    private const val TAG = "ObservationEditorDialog"

    const val BEHAVIOR_TERRITORIAL_CALL = "TERRITORIAL_CALL"
    const val BEHAVIOR_DUET_PAIR = "DUET_PAIR"
    const val BEHAVIOR_ALARM_CONTACT = "ALARM_CONTACT"
    const val BEHAVIOR_SIGHT = "SIGHT"

    private data class BehaviorOption(
        val code: String,
        val labelRes: Int,
        val observationType: String
    )

    private val BEHAVIOR_OPTIONS = listOf(
        BehaviorOption(BEHAVIOR_TERRITORIAL_CALL, R.string.obs_editor_behavior_territorial, "Roepend"),
        BehaviorOption(BEHAVIOR_DUET_PAIR, R.string.obs_editor_behavior_duet, "Roepend"),
        BehaviorOption(BEHAVIOR_ALARM_CONTACT, R.string.obs_editor_behavior_alarm, "Roepend"),
        BehaviorOption(BEHAVIOR_SIGHT, R.string.obs_editor_behavior_sight, "Zicht")
    )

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
        onStartMultiSimultaneousPlacement: ((ObservationEntity, Int) -> Unit)? = null
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val titleColor = ContextCompat.getColor(context, R.color.vt5_glass_title_text)
        val subtitleColor = ContextCompat.getColor(context, R.color.vt5_glass_subtitle_text)
        val accentColor = ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright)
        val orangeColor = ContextCompat.getColor(context, R.color.vt5_orange)
        val redColor = ContextCompat.getColor(context, R.color.vt5_red)
        val greenColor = ContextCompat.getColor(context, R.color.vt5_green)
        val inflater = LayoutInflater.from(context)

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(12))
        }

        fun sectionHeader(text: String) {
            TextView(context).apply {
                this.text = text.uppercase()
                setTextColor(accentColor)
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                letterSpacing = 0.08f
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(12)
                    bottomMargin = dp(4)
                }
            }.also(content::addView)
        }

        fun createVt5Chip(group: ChipGroup, label: String, tagValue: Any): Chip =
            (inflater.inflate(R.layout.view_chip, group, false) as Chip).apply {
                id = View.generateViewId()
                text = label
                tag = tagValue
                isCheckable = true
                chipMinHeight = dp(44).toFloat()
                minHeight = dp(44)
                ensureAccessibleTouchTarget(dp(44))
            }

        fun field(hint: String, value: String, inputType: Int = InputType.TYPE_CLASS_TEXT): EditText {
            val themedContext = ContextThemeWrapper(context, R.style.Widget_VT5_TextInputLayout_Glass)
            val inputLayout = TextInputLayout(themedContext).apply {
                this.hint = hint
                boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(8)
                }
            }
            val editText = TextInputEditText(inputLayout.context).apply {
                setText(value)
                setTextColor(titleColor)
                setHintTextColor(subtitleColor)
                textSize = 14f
                minHeight = dp(44)
                this.inputType = inputType
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            inputLayout.addView(editText)
            content.addView(inputLayout)
            return editText
        }

        // Optionele protocol-metadata badge (triggerPhase + latentietijd)
        if (observation.triggerPhase.isNotBlank()) {
            val triggerLabel = formatTriggerPhase(context, observation.triggerPhase)
            val metaText = if (observation.responseLatencySeconds >= 0) {
                context.getString(
                    R.string.obs_editor_protocol_meta_latency_format,
                    triggerLabel,
                    observation.responseLatencySeconds
                )
            } else {
                context.getString(R.string.obs_editor_protocol_meta_format, triggerLabel)
            }
            TextView(context).apply {
                text = metaText
                setTextColor(accentColor)
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_vt5_glass_subpanel)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(8)
                }
            }.also(content::addView)
        }

        val code = field(context.getString(R.string.obs_editor_code_hint), observation.observationCode)

        // Verplichte telronde-selectie via Glassmorph chips met visuele indicator (rood kruisje / groen vinkje)
        val roundSectionAnchor = TextView(context).apply {
            text = context.getString(R.string.obs_editor_round_label).uppercase()
            setTextColor(accentColor)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.08f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(4)
            }
        }.also(content::addView)

        val roundRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }.also(content::addView)

        val roundChipGroup = ChipGroup(context).apply {
            isSingleSelection = true
            isSelectionRequired = false
            chipSpacingHorizontal = dp(6)
            chipSpacingVertical = dp(4)
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            )
        }.also(roundRow::addView)

        val roundChips = LinkedHashMap<Int, Chip>()
        (1..3).forEach { round ->
            val chip = createVt5Chip(
                roundChipGroup,
                context.getString(R.string.round_number_format, round),
                round
            )
            roundChipGroup.addView(chip)
            roundChips[round] = chip
        }

        val roundStatusIcon = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply {
                marginStart = dp(8)
            }
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }.also(roundRow::addView)

        val roundStatusHint = TextView(context).apply {
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
        }.also(content::addView)

        val roundProtocolWarning = TextView(context).apply {
            setTextColor(orangeColor)
            textSize = 12f
            setLineSpacing(dp(2).toFloat(), 1f)
            setBackgroundResource(R.drawable.bg_vt5_glass_subpanel)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(6)
            }
        }.also(content::addView)

        val resolvedUtmForWarning = stationUtmCode.ifBlank {
            observation.stationUtmCode.ifBlank { observation.utmCode }
        }
        var selectedRound = observation.roundNumber.takeIf { it in 1..3 } ?: 0

        fun refreshRoundStatusUi() {
            if (selectedRound in 1..3) {
                roundStatusIcon.setImageResource(R.drawable.ic_round_status_ok)
                roundStatusIcon.contentDescription = context.getString(R.string.round_status_ok_desc)
                roundStatusHint.text = context.getString(R.string.round_status_selected_hint_format, selectedRound)
                roundStatusHint.setTextColor(greenColor)
                val warningText = FieldSurveyVisitStore.formatOtherNightWarning(
                    context = context,
                    utmCode = resolvedUtmForWarning,
                    roundNumber = selectedRound,
                    currentSurveyDate = currentSurveyDate,
                    existingRoundDates = existingRoundDatesByRound
                )
                if (warningText != null) {
                    roundProtocolWarning.text = warningText
                    roundProtocolWarning.visibility = View.VISIBLE
                } else {
                    roundProtocolWarning.visibility = View.GONE
                }
            } else {
                roundStatusIcon.setImageResource(R.drawable.ic_round_status_missing)
                roundStatusIcon.contentDescription = context.getString(R.string.round_status_missing_desc)
                roundStatusHint.text = context.getString(R.string.round_status_missing_hint)
                roundStatusHint.setTextColor(redColor)
                roundProtocolWarning.visibility = View.GONE
            }
        }

        if (selectedRound in 1..3) {
            roundChips[selectedRound]?.let { roundChipGroup.check(it.id) }
        }
        refreshRoundStatusUi()

        roundChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            selectedRound = roundChips.entries.firstOrNull { it.value.id == checkedId }?.key ?: 0
            refreshRoundStatusUi()
        }
        val time = field(
            context.getString(R.string.obs_editor_time_hint),
            observation.observationTime,
            InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
        )

        // 1-tap Soort ChipGroup (tekstveld alleen zichtbaar bij "Andere")
        sectionHeader(context.getString(R.string.obs_editor_species_section))
        val presetSpecies = listOf(
            context.getString(R.string.obs_editor_species_little_owl),
            context.getString(R.string.obs_editor_species_tawny_owl),
            context.getString(R.string.obs_editor_species_barn_owl),
            context.getString(R.string.obs_editor_species_long_eared_owl),
            context.getString(R.string.obs_editor_species_short_eared_owl)
        )
        val otherSpeciesKey = "__OTHER__"
        val speciesChipGroup = ChipGroup(context).apply {
            isSingleSelection = true
            isSelectionRequired = true
            chipSpacingHorizontal = dp(6)
            chipSpacingVertical = dp(4)
        }.also(content::addView)
        val speciesChips = LinkedHashMap<String, Chip>()
        presetSpecies.forEach { preset ->
            val chip = createVt5Chip(speciesChipGroup, preset, preset)
            speciesChipGroup.addView(chip)
            speciesChips[preset] = chip
        }
        val otherSpeciesChip = createVt5Chip(
            speciesChipGroup,
            context.getString(R.string.obs_editor_species_other),
            otherSpeciesKey
        )
        speciesChipGroup.addView(otherSpeciesChip)

        val currentSpecies = observation.species.trim()
        val matchedPreset = presetSpecies.firstOrNull { it.equals(currentSpecies, ignoreCase = true) }
        val speciesCustomField = field(
            context.getString(R.string.obs_editor_species_hint),
            if (matchedPreset == null && currentSpecies.isNotBlank()) currentSpecies else ""
        )
        if (currentSpecies.isBlank()) {
            speciesChipGroup.check(speciesChips.getValue(presetSpecies.first()).id)
            speciesCustomField.visibility = View.GONE
        } else if (matchedPreset != null) {
            speciesChipGroup.check(speciesChips.getValue(matchedPreset).id)
            speciesCustomField.visibility = View.GONE
        } else {
            speciesChipGroup.check(otherSpeciesChip.id)
            speciesCustomField.visibility = View.VISIBLE
        }
        speciesChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val isOther = otherSpeciesChip.id in checkedIds
            speciesCustomField.visibility = if (isOther) View.VISIBLE else View.GONE
            if (isOther) {
                speciesCustomField.requestFocus()
            }
        }

        // 1-tap Roeptype / gedrag ChipGroup
        sectionHeader(context.getString(R.string.obs_editor_behavior_section))
        val behaviorChipGroup = ChipGroup(context).apply {
            isSingleSelection = true
            isSelectionRequired = true
            chipSpacingHorizontal = dp(6)
            chipSpacingVertical = dp(4)
        }.also(content::addView)
        val behaviorChips = LinkedHashMap<String, Chip>()
        BEHAVIOR_OPTIONS.forEach { option ->
            val chip = createVt5Chip(behaviorChipGroup, context.getString(option.labelRes), option.code)
            behaviorChipGroup.addView(chip)
            behaviorChips[option.code] = chip
        }
        val initialBehaviorCode = when {
            behaviorChips.containsKey(observation.behaviorType) -> observation.behaviorType
            observation.observationType.equals("Zicht", ignoreCase = true) -> BEHAVIOR_SIGHT
            else -> BEHAVIOR_TERRITORIAL_CALL
        }
        behaviorChipGroup.check(behaviorChips.getValue(initialBehaviorCode).id)

        // Exact aantal simultaan roepende exemplaren: chips 1, 2, 3, 4 + Glassmorph stepper (- / aantal / +)
        sectionHeader(context.getString(R.string.obs_editor_count_section))
        val countChipGroup = ChipGroup(context).apply {
            isSingleSelection = true
            isSelectionRequired = false
            chipSpacingHorizontal = dp(6)
            chipSpacingVertical = dp(4)
        }.also(content::addView)
        val countChip1 = createVt5Chip(countChipGroup, context.getString(R.string.obs_editor_count_one), 1)
        val countChip2 = createVt5Chip(countChipGroup, context.getString(R.string.obs_editor_count_two), 2)
        val countChip3 = createVt5Chip(countChipGroup, context.getString(R.string.obs_editor_count_three), 3)
        val countChip4 = createVt5Chip(countChipGroup, context.getString(R.string.obs_editor_count_four), 4)
        countChipGroup.addView(countChip1)
        countChipGroup.addView(countChip2)
        countChipGroup.addView(countChip3)
        countChipGroup.addView(countChip4)

        val cyanStrokeColor = ContextCompat.getColor(context, R.color.vt5_glass_cyan_stroke)
        val subcardBgColor = ContextCompat.getColor(context, R.color.vt5_glass_subcard_bg)
        val dividerColor = ContextCompat.getColor(context, R.color.vt5_glass_divider)

        fun createGlassStepperButton(symbol: String, contentDesc: String): MaterialButton =
            MaterialButton(
                context,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = symbol
                contentDescription = contentDesc
                setTextColor(titleColor)
                textSize = 18f
                setTypeface(typeface, Typeface.BOLD)
                isAllCaps = false
                cornerRadius = dp(14)
                strokeWidth = (1.5f * density).toInt().coerceAtLeast(1)
                strokeColor = ColorStateList.valueOf(cyanStrokeColor)
                backgroundTintList = ColorStateList.valueOf(subcardBgColor)
                insetTop = 0
                insetBottom = 0
                minWidth = dp(44)
                minHeight = dp(44)
                minimumWidth = dp(44)
                minimumHeight = dp(44)
                setPadding(0, 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(44))
            }

        val stepperRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
        }.also(content::addView)

        TextView(context).apply {
            text = context.getString(R.string.obs_editor_count_exact_label)
            setTextColor(subtitleColor)
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }.also(stepperRow::addView)

        val countMinusButton = createGlassStepperButton(
            context.getString(R.string.obs_editor_count_minus_symbol),
            context.getString(R.string.obs_editor_count_minus_desc)
        ).also(stepperRow::addView)

        val countValueView = TextView(context).apply {
            setTextColor(titleColor)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = dp(44)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }.also(stepperRow::addView)

        val countPlusButton = createGlassStepperButton(
            context.getString(R.string.obs_editor_count_plus_symbol),
            context.getString(R.string.obs_editor_count_plus_desc)
        ).also(stepperRow::addView)

        // Glassmorph-melding + schakelaar bij > 1 simultaan roepend exemplaar
        val multiSimultaneousCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_vt5_glass_subpanel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
            visibility = View.GONE
        }.also(content::addView)

        val multiSimultaneousInfo = TextView(context).apply {
            setTextColor(titleColor)
            textSize = 12f
            setLineSpacing(dp(2).toFloat(), 1f)
        }.also(multiSimultaneousCard::addView)

        val multiSimultaneousSwitch = SwitchMaterial(context).apply {
            isChecked = true
            minHeight = dp(44)
            setTextColor(accentColor)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            thumbTintList = ColorStateList.valueOf(accentColor)
            trackTintList = ColorStateList.valueOf(dividerColor)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }.also(multiSimultaneousCard::addView)

        val maxSimultaneousCount = 20
        var selectedCount = observation.individualCount.coerceIn(1, maxSimultaneousCount)
        var userTouchedCount = false
        var isSyncingCountUi = false
        var isLocationPinnedProvider: () -> Boolean = { observation.hasCoordinates }
        var positiveButtonProvider: () -> Button? = { null }
        var simultaneousCheckboxRef: CheckBox? = null

        fun refreshMultiSimultaneousUi() {
            val multiAvailable = onStartMultiSimultaneousPlacement != null && selectedCount > 1
            val pinned = isLocationPinnedProvider()
            val timeLabel = time.text?.toString()?.trim().orEmpty()
                .ifBlank { observation.observationTime.ifBlank { "--:--" } }
            multiSimultaneousCard.visibility = if (multiAvailable) View.VISIBLE else View.GONE
            if (multiAvailable) {
                multiSimultaneousInfo.text = if (pinned) {
                    context.getString(
                        R.string.obs_editor_multi_simultaneous_info_pinned,
                        selectedCount,
                        timeLabel,
                        selectedCount - 1
                    )
                } else {
                    context.getString(
                        R.string.obs_editor_multi_simultaneous_info_unpinned,
                        selectedCount
                    )
                }
                multiSimultaneousSwitch.text = context.getString(
                    R.string.obs_editor_multi_simultaneous_toggle,
                    selectedCount
                )
            }
            positiveButtonProvider()?.text = if (multiAvailable && multiSimultaneousSwitch.isChecked) {
                if (pinned) {
                    context.getString(
                        R.string.obs_editor_multi_simultaneous_action_next,
                        selectedCount
                    )
                } else {
                    context.getString(
                        R.string.obs_editor_multi_simultaneous_action_first,
                        selectedCount
                    )
                }
            } else {
                context.getString(R.string.action_save)
            }
        }

        fun setSelectedCount(newCount: Int, fromUser: Boolean) {
            selectedCount = newCount.coerceIn(1, maxSimultaneousCount)
            if (fromUser) userTouchedCount = true
            isSyncingCountUi = true
            countValueView.text = selectedCount.toString()
            countMinusButton.isEnabled = selectedCount > 1
            countMinusButton.alpha = if (selectedCount > 1) 1f else 0.45f
            countPlusButton.isEnabled = selectedCount < maxSimultaneousCount
            countPlusButton.alpha = if (selectedCount < maxSimultaneousCount) 1f else 0.45f
            when (selectedCount) {
                1 -> countChipGroup.check(countChip1.id)
                2 -> countChipGroup.check(countChip2.id)
                3 -> countChipGroup.check(countChip3.id)
                4 -> countChipGroup.check(countChip4.id)
                else -> countChipGroup.clearCheck()
            }
            isSyncingCountUi = false
            if (selectedCount > 1) {
                simultaneousCheckboxRef?.isChecked = true
            }
            refreshMultiSimultaneousUi()
        }

        countChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isSyncingCountUi) return@setOnCheckedStateChangeListener
            val checkedId = checkedIds.firstOrNull()
            when (checkedId) {
                countChip1.id -> setSelectedCount(1, fromUser = true)
                countChip2.id -> setSelectedCount(2, fromUser = true)
                countChip3.id -> setSelectedCount(3, fromUser = true)
                countChip4.id -> setSelectedCount(4, fromUser = true)
                null -> if (selectedCount in 1..4) {
                    // Voorkom onbedoeld deselecteren van actieve 1..4 chip
                    setSelectedCount(selectedCount, fromUser = false)
                }
            }
        }
        countMinusButton.setOnClickListener {
            if (selectedCount > 1) {
                setSelectedCount(selectedCount - 1, fromUser = true)
            }
        }
        countPlusButton.setOnClickListener {
            if (selectedCount < maxSimultaneousCount) {
                setSelectedCount(selectedCount + 1, fromUser = true)
            }
        }
        multiSimultaneousSwitch.setOnCheckedChangeListener { _, _ ->
            refreshMultiSimultaneousUi()
        }
        time.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                refreshMultiSimultaneousUi()
            }
        })
        behaviorChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val duetSelected = behaviorChips[BEHAVIOR_DUET_PAIR]?.id in checkedIds
            if (duetSelected && !userTouchedCount && selectedCount == 1) {
                setSelectedCount(2, fromUser = false)
            }
        }

        // Simultaan koppelen aan eerdere waarnemingen van dezelfde nacht/bezoek
        val linkableObservations = recentVisitObservations
            .filter { it.id != observation.id }
            .distinctBy { it.id }
        val simultaneousChipGroup: ChipGroup?
        val simultaneousLinkChips = mutableListOf<Pair<String, Chip>>()
        if (linkableObservations.isNotEmpty()) {
            sectionHeader(context.getString(R.string.obs_editor_simultaneous_section))
            simultaneousChipGroup = ChipGroup(context).apply {
                isSingleSelection = false
                chipSpacingHorizontal = dp(6)
                chipSpacingVertical = dp(4)
            }.also(content::addView)
            linkableObservations.forEach { other ->
                val labelCode = other.observationCode.ifBlank { "?" }
                val chip = createVt5Chip(
                    simultaneousChipGroup,
                    context.getString(R.string.obs_editor_simultaneous_with_format, labelCode),
                    other.id
                )
                if (observation.simultaneousGroupId.isNotBlank() &&
                    other.simultaneousGroupId == observation.simultaneousGroupId
                ) {
                    chip.isChecked = true
                }
                simultaneousChipGroup.addView(chip)
                simultaneousLinkChips += other.id to chip
            }
        } else {
            simultaneousChipGroup = null
        }

        val simultaneous = CheckBox(context).apply {
            text = context.getString(R.string.observation_simultaneous_short)
            setTextColor(titleColor)
            isChecked = observation.simultaneous ||
                selectedCount > 1 ||
                simultaneousLinkChips.any { it.second.isChecked }
        }
        simultaneousCheckboxRef = simultaneous
        content.addView(simultaneous)
        setSelectedCount(selectedCount, fromUser = false)

        simultaneousChipGroup?.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                simultaneous.isChecked = true
            }
        }

        val direction = field(context.getString(R.string.obs_editor_direction_hint), observation.directionAndDistance)
        val notes = field(
            context.getString(R.string.obs_editor_notes_hint),
            observation.notes,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        )

        // Weer (niet-blokkerend, met inline status + Beaufort-waarschuwing in vt5_orange)
        sectionHeader(context.getString(R.string.obs_editor_weather_header))
        val weatherStatus = TextView(context).apply {
            text = ""
            setTextColor(subtitleColor)
            textSize = 12f
            visibility = View.GONE
            content.addView(this)
        }
        val weatherWarning = TextView(context).apply {
            text = ""
            setTextColor(orangeColor)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setBackgroundResource(R.drawable.bg_protocol_warning_banner)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(6)
            }
            visibility = View.GONE
            content.addView(this)
        }
        if (observation.windBeaufort > 2) {
            weatherWarning.text = context.getString(
                R.string.obs_editor_weather_warning_format,
                "Wind ${observation.windBeaufort} Bft (max. 2 Bft aanbevolen)"
            )
            weatherWarning.visibility = View.VISIBLE
        }
        val temperature = field(context.getString(R.string.obs_editor_temp_hint), observation.temperatureC)
        val precipitation = field(context.getString(R.string.obs_editor_precip_hint), observation.precipitation)
        val cloudCover = field(context.getString(R.string.obs_editor_cloud_hint), observation.cloudCover)
        val moonPhase = field(context.getString(R.string.obs_editor_moon_hint), observation.moonPhase)
        val wind = field(context.getString(R.string.obs_editor_wind_hint), observation.wind)

        val fetchWeatherButton = MaterialButton(
            ContextThemeWrapper(context, R.style.Widget_VT5_Button_Outlined),
            null,
            0
        ).apply {
            text = context.getString(R.string.obs_editor_fetch_weather_button)
            minHeight = dp(44)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(4)
            }
        }.also(content::addView)

        var fetchedWindBeaufort: Int? = observation.windBeaufort.takeIf { it >= 0 }
        var fetchedWindSpeedMs: Double? = observation.windSpeedMs.takeIf { it >= 0.0 }
        var activeWeatherJob: Job? = null

        val pickLocationButton = onPickLocation?.let { pickCallback ->
            Button(context).apply {
                text = context.getString(R.string.obs_editor_pick_location)
                tag = pickCallback
            }.also(content::addView)
        }
        val hasCoordinates = CheckBox(context).apply {
            text = context.getString(R.string.obs_editor_has_coordinates)
            setTextColor(titleColor)
            isChecked = observation.hasCoordinates
        }
        isLocationPinnedProvider = { hasCoordinates.isChecked }
        hasCoordinates.setOnCheckedChangeListener { _, _ ->
            refreshMultiSimultaneousUi()
        }
        content.addView(hasCoordinates)
        val coordinateInputType = InputType.TYPE_CLASS_NUMBER or
            InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        val latitude = field(
            context.getString(R.string.obs_editor_latitude_hint),
            observation.latitude.takeIf { observation.hasCoordinates }?.toString().orEmpty(),
            coordinateInputType
        )
        val longitude = field(
            context.getString(R.string.obs_editor_longitude_hint),
            observation.longitude.takeIf { observation.hasCoordinates }?.toString().orEmpty(),
            coordinateInputType
        )

        val saveStatus = TextView(context).apply {
            setTextColor(subtitleColor)
            textSize = 12f
        }
        content.addView(saveStatus)

        val scrollContainer = ScrollView(context).apply { addView(content) }
        val dialogScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(scrollContainer)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save, null)
            .create()
        var saveProgress: AlertDialog? = null
        dialog.setOnDismissListener {
            saveProgress?.dismiss()
            dialogScope.cancel()
        }

        fun selectedLinkedIds(): List<String> =
            simultaneousLinkChips.filter { it.second.isChecked }.map { it.first }

        fun applyFieldsToObservation(requireRound: Boolean): Boolean {
            if (requireRound && selectedRound !in 1..3) {
                refreshRoundStatusUi()
                roundStatusHint.text = context.getString(R.string.round_required_error)
                roundStatusHint.setTextColor(redColor)
                scrollContainer.post {
                    scrollContainer.smoothScrollTo(0, (roundSectionAnchor.top - dp(8)).coerceAtLeast(0))
                }
                Toast.makeText(
                    context,
                    context.getString(R.string.round_required_error),
                    Toast.LENGTH_SHORT
                ).show()
                return false
            }
            val enteredTime = time.text.toString().trim()
            if (!Regex("(?:[01]\\d|2[0-3]):[0-5]\\d").matches(enteredTime)) {
                time.error = context.getString(R.string.time_format_error)
                return false
            }
            val enteredLatitude = if (hasCoordinates.isChecked) {
                parseCoordinate(latitude.text.toString())
            } else {
                null
            }
            val enteredLongitude = if (hasCoordinates.isChecked) {
                parseCoordinate(longitude.text.toString())
            } else {
                null
            }
            val cell = if (enteredLatitude != null && enteredLongitude != null &&
                enteredLatitude.isFinite() && enteredLongitude.isFinite() &&
                enteredLatitude in -90.0..90.0 && enteredLongitude in -180.0..180.0
            ) {
                UtmUtil.cellFor(enteredLatitude, enteredLongitude)
            } else {
                null
            }
            if (hasCoordinates.isChecked && cell == null) {
                latitude.error = context.getString(R.string.obs_editor_invalid_coordinates)
                longitude.error = " "
                return false
            }

            val selectedSpeciesChipId = speciesChipGroup.checkedChipId
            val resolvedSpecies = if (selectedSpeciesChipId == otherSpeciesChip.id) {
                speciesCustomField.text.toString().trim()
                    .ifBlank { context.getString(R.string.species_little_owl) }
            } else {
                speciesChips.entries
                    .firstOrNull { it.value.id == selectedSpeciesChipId }
                    ?.key
                    ?: context.getString(R.string.species_little_owl)
            }

            val selectedBehaviorOption = BEHAVIOR_OPTIONS.firstOrNull { option ->
                behaviorChips[option.code]?.id == behaviorChipGroup.checkedChipId
            } ?: BEHAVIOR_OPTIONS.first()

            val locationChanged = observation.hasCoordinates != hasCoordinates.isChecked ||
                (hasCoordinates.isChecked &&
                    (observation.latitude != enteredLatitude ||
                        observation.longitude != enteredLongitude))

            observation.observationCode = code.text.toString().trim()
            observation.roundNumber = selectedRound
            observation.observationTime = enteredTime
            observation.species = resolvedSpecies
            observation.behaviorType = selectedBehaviorOption.code
            if (observation.observationType != "Beide" ||
                selectedBehaviorOption.code != initialBehaviorCode
            ) {
                observation.observationType = selectedBehaviorOption.observationType
            }
            observation.individualCount = selectedCount
            val linkedIds = selectedLinkedIds()
            observation.simultaneous = simultaneous.isChecked || linkedIds.isNotEmpty()
            if (linkableObservations.isNotEmpty() && linkedIds.isEmpty()) {
                observation.simultaneousGroupId = ""
            }
            observation.directionAndDistance = direction.text.toString().trim()
            observation.notes = notes.text.toString().trim()
            observation.temperatureC = temperature.text.toString().trim()
            observation.precipitation = precipitation.text.toString().trim()
            observation.cloudCover = cloudCover.text.toString().trim()
            observation.moonPhase = moonPhase.text.toString().trim()
            observation.wind = wind.text.toString().trim()
            fetchedWindBeaufort?.let { observation.windBeaufort = it }
            fetchedWindSpeedMs?.let { observation.windSpeedMs = it }
            observation.hasCoordinates = hasCoordinates.isChecked
            if (hasCoordinates.isChecked) {
                observation.latitude = enteredLatitude!!
                observation.longitude = enteredLongitude!!
                observation.utmCode = cell!!.hok
                observation.utmQuadrant = cell.kwadrant
                observation.mgrs = cell.mgrs
                observation.utmEasting = cell.easting
                observation.utmNorthing = cell.northing
            } else {
                observation.latitude = 0.0
                observation.longitude = 0.0
                observation.utmCode = ""
                observation.utmQuadrant = ""
                observation.mgrs = ""
                observation.utmEasting = 0.0
                observation.utmNorthing = 0.0
            }
            if (locationChanged) observation.coordinateSource = "EDITED"
            observation.observedAtMillis = updateTime(observation.observedAtMillis, enteredTime)
            return true
        }

        pickLocationButton?.setOnClickListener {
            if (!applyFieldsToObservation(requireRound = false)) return@setOnClickListener
            dialog.dismiss()
            onPickLocation?.invoke()
        }

        fun startWeatherFetch(overwriteExisting: Boolean): Job {
            activeWeatherJob?.cancel()
            weatherStatus.text = context.getString(R.string.weather_fetching_progress)
            weatherStatus.visibility = View.VISIBLE
            fetchWeatherButton.isEnabled = false
            val appContext = context.applicationContext
            val job = dialogScope.launch {
                try {
                    // Altijd eerst de actuele GPS-locatie opvragen, daarna pas terugvallen op
                    // opgeslagen waarnemer- of kaartcoördinaten.
                    val gpsLoc = runCatching {
                        DeviceLocationHelper.fetchCurrentLocation(appContext, timeoutMillis = 5_000L)
                    }.getOrNull()
                    val (weatherLat, weatherLon) = when {
                        gpsLoc != null -> gpsLoc.latitude to gpsLoc.longitude
                        observation.hasObserverCoordinates ->
                            observation.observerLatitude to observation.observerLongitude
                        observation.hasCoordinates ->
                            observation.latitude to observation.longitude
                        else -> null to null
                    }
                    if (!dialog.isShowing) return@launch
                    if (weatherLat == null || weatherLon == null) {
                        weatherStatus.text = context.getString(R.string.obs_editor_weather_no_location)
                        return@launch
                    }

                    val weather = WeatherService.fetchSuspend(appContext, weatherLat, weatherLon)
                    if (!dialog.isShowing) return@launch
                    if (overwriteExisting || temperature.text.isNullOrBlank()) {
                        temperature.setText(weather.temperatureC)
                    }
                    if (overwriteExisting || precipitation.text.isNullOrBlank()) {
                        precipitation.setText(weather.precipitation)
                    }
                    if (overwriteExisting || cloudCover.text.isNullOrBlank()) {
                        cloudCover.setText(weather.cloudCover)
                    }
                    if (overwriteExisting || moonPhase.text.isNullOrBlank()) {
                        moonPhase.setText(weather.moonPhase)
                    }
                    if (overwriteExisting || wind.text.isNullOrBlank()) {
                        wind.setText(weather.wind)
                    }
                    if (weather.windBeaufort != null) fetchedWindBeaufort = weather.windBeaufort
                    if (weather.windSpeedMs != null) fetchedWindSpeedMs = weather.windSpeedMs
                    weatherStatus.text = context.getString(R.string.obs_editor_weather_filled)
                    if (!weather.isSuitableForOwlSurvey && !weather.unsuitableReason.isNullOrBlank()) {
                        weatherWarning.text = context.getString(
                            R.string.obs_editor_weather_warning_format,
                            weather.unsuitableReason
                        )
                        weatherWarning.visibility = View.VISIBLE
                    } else if (overwriteExisting) {
                        weatherWarning.visibility = View.GONE
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.e(TAG, "YR.no weersgegevens ophalen mislukt", error)
                    if (dialog.isShowing) {
                        weatherStatus.text = context.getString(R.string.obs_editor_weather_failed)
                    }
                } finally {
                    if (dialog.isShowing) {
                        fetchWeatherButton.isEnabled = true
                    }
                }
            }
            activeWeatherJob = job
            return job
        }

        fetchWeatherButton.setOnClickListener {
            startWeatherFetch(overwriteExisting = true)
        }

        dialog.setOnShowListener {
            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            positiveButtonProvider = { saveButton }
            refreshMultiSimultaneousUi()
            saveButton.setOnClickListener {
                fun proceedSave() {
                    if (!applyFieldsToObservation(requireRound = true)) {
                        saveButton.isEnabled = true
                        return
                    }
                    if (onStartMultiSimultaneousPlacement != null &&
                        selectedCount > 1 &&
                        multiSimultaneousSwitch.isChecked
                    ) {
                        observation.simultaneous = true
                        dialog.dismiss()
                        onStartMultiSimultaneousPlacement(observation, selectedCount)
                        return
                    }
                    saveButton.isEnabled = false
                    saveStatus.text = context.getString(R.string.observation_saving_progress)
                    saveProgress = ProgressDialogHelper.show(
                        context,
                        context.getString(R.string.observation_saving_progress)
                    )
                    val linkedIds = selectedLinkedIds()
                    val complete: (Result<Unit>) -> Unit = { result ->
                        if (!dialog.isShowing) {
                            saveProgress?.dismiss()
                        } else {
                            saveProgress?.dismiss()
                            saveProgress = null
                            result.fold(
                                onSuccess = { dialog.dismiss() },
                                onFailure = { error ->
                                    if (error !is IllegalArgumentException) {
                                        Log.e(TAG, "Waarneming opslaan mislukt", error)
                                    }
                                    saveButton.isEnabled = true
                                    saveStatus.text = error.message
                                        ?.takeIf(String::isNotBlank)
                                        ?: context.getString(R.string.obs_editor_save_failed)
                                    Toast.makeText(context, saveStatus.text, Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    }
                    if (onSaveWithLinks != null) {
                        onSaveWithLinks(observation, linkedIds, complete)
                    } else {
                        onSave(observation, complete)
                    }
                }

                val pendingWeather = activeWeatherJob
                if (pendingWeather != null && pendingWeather.isActive) {
                    saveButton.isEnabled = false
                    saveStatus.text = context.getString(R.string.weather_fetching_progress)
                    dialogScope.launch {
                        withTimeoutOrNull(4_000L) { pendingWeather.join() }
                        if (!dialog.isShowing) return@launch
                        saveStatus.text = ""
                        proceedSave()
                    }
                } else {
                    proceedSave()
                }
            }
        }

        dialog.show()

        // Ad-hoc YR.no-weer ophalen (vraagt eerst actuele GPS-locatie op)
        if (fetchWeatherAutomatically) {
            startWeatherFetch(overwriteExisting = false)
        }
    }

    private fun formatTriggerPhase(context: Context, triggerPhase: String): String = when (triggerPhase) {
        ProtocolSessionController.TRIGGER_PLAYBACK ->
            context.getString(R.string.obs_editor_trigger_playback)
        ProtocolSessionController.TRIGGER_SPONTANEOUS ->
            context.getString(R.string.obs_editor_trigger_spontaneous)
        ProtocolSessionController.TRIGGER_SESSION_1 ->
            context.getString(R.string.obs_editor_trigger_session_1)
        ProtocolSessionController.TRIGGER_INTERVAL_1 ->
            context.getString(R.string.obs_editor_trigger_interval_1)
        ProtocolSessionController.TRIGGER_SESSION_2 ->
            context.getString(R.string.obs_editor_trigger_session_2)
        ProtocolSessionController.TRIGGER_INTERVAL_2 ->
            context.getString(R.string.obs_editor_trigger_interval_2)
        ProtocolSessionController.TRIGGER_SESSION_3 ->
            context.getString(R.string.obs_editor_trigger_session_3)
        ProtocolSessionController.TRIGGER_POST_LISTEN ->
            context.getString(R.string.obs_editor_trigger_post_listen)
        else -> triggerPhase
    }

    private fun updateTime(timestamp: Long, time: String): Long {
        val (hour, minute) = time.split(":").map(String::toInt)
        return Calendar.getInstance().apply {
            timeInMillis = timestamp.takeIf { it > 0 } ?: System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun parseCoordinate(value: String): Double? =
        value.trim().replace(',', '.').toDoubleOrNull()
}
