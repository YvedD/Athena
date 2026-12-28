package be.npmiddenkust.athena

data class ParsedVoiceObservation(
    val species: String,
    val distanceMeters: Double?,
    val explicitBearingDegrees: Double?,
    val behaviorHint: String?,
    val isSimultaneousHint: Boolean,
    val rawTranscript: String
)

object VoiceObservationParser {

    const val DEFAULT_SPECIES = "Steenuil"
    const val BEHAVIOR_TERRITORIAL_CALL = "TERRITORIAL_CALL"
    const val BEHAVIOR_DUET_PAIR = "DUET_PAIR"
    const val BEHAVIOR_ALARM_CONTACT = "ALARM_CONTACT"
    const val BEHAVIOR_SIGHT = "SIGHT"

    private const val MIN_BARE_DISTANCE_METERS = 10.0
    private const val MIN_PREPOSITION_DISTANCE_METERS = 5.0
    private const val MIN_UNIT_DISTANCE_METERS = 1.0
    private const val MAX_DISTANCE_METERS = 2000.0

    private data class SpeciesRule(
        val canonical: String,
        val pattern: Regex
    )

    private data class BearingRule(
        val degrees: Double,
        val pattern: Regex
    )

    private data class ParsedCandidate(
        val observation: ParsedVoiceObservation,
        val speciesMatched: Boolean,
        val score: Int
    )

    private data class TokenNumberMatch(
        val value: Double,
        val nextIndex: Int,
        val isWordOne: Boolean,
        val attachedUnit: String? = null
    )

    private data class DistanceCandidate(
        val meters: Double,
        val priority: Int,
        val tokenIndex: Int
    )

    private val SPECIES_RULES = listOf(
        SpeciesRule(
            canonical = "Steenuil",
            pattern = Regex(
                """\b(?:steenuil(?:en|tjes?)?|steen\s+uil(?:en|tjes?)?|stenuil(?:en)?|sten\s+uil(?:en)?|steenuyl(?:en)?|steen\s+uyl(?:en)?|steenhuil(?:en)?|steen\s+huil(?:en)?|athene\s+noctua)\b"""
            )
        ),
        SpeciesRule(
            canonical = "Bosuil",
            pattern = Regex(
                """\b(?:bosuil(?:en|tjes?)?|bos\s+uil(?:en|tjes?)?|bossuil(?:en)?|bos\s+suil(?:en)?|bosuyl(?:en)?|bos\s+uyl(?:en)?|boshuil(?:en)?|bos\s+huil(?:en)?)\b"""
            )
        ),
        SpeciesRule(
            canonical = "Kerkuil",
            pattern = Regex(
                """\b(?:kerkuil(?:en|tjes?)?|kerk\s+uil(?:en|tjes?)?|kerkuyl(?:en)?|kerk\s+uyl(?:en)?|kerkhuil(?:en)?|kerk\s+huil(?:en)?)\b"""
            )
        ),
        SpeciesRule(
            canonical = "Ransuil",
            pattern = Regex(
                """\b(?:ransuil(?:en|tjes?)?|rans\s+uil(?:en|tjes?)?|randsuil(?:en)?|rands\s+uil(?:en)?|ransuyl(?:en)?|rans\s+uyl(?:en)?|ranshuil(?:en)?|rans\s+huil(?:en)?)\b"""
            )
        ),
        SpeciesRule(
            canonical = "Velduil",
            pattern = Regex(
                """\b(?:velduil(?:en|tjes?)?|veld\s+uil(?:en|tjes?)?|velduyl(?:en)?|veld\s+uyl(?:en)?|veldhuil(?:en)?|veld\s+huil(?:en)?)\b"""
            )
        ),
        SpeciesRule(
            canonical = "Oehoe",
            pattern = Regex(
                """\b(?:oehoes?|oe\s+hoe|uhu)\b"""
            )
        )
    )

    // Intercardinale windrichtingen eerst zodat bv. "noordoost" niet als "noord" matcht
    private val BEARING_RULES = listOf(
        BearingRule(22.5, Regex("""\bnoord\s*noord\s*oost(?:en|elijk)?\b""")),
        BearingRule(67.5, Regex("""\boost\s*noord\s*oost(?:en|elijk)?\b""")),
        BearingRule(112.5, Regex("""\boost\s*zuid\s*oost(?:en|elijk)?\b""")),
        BearingRule(157.5, Regex("""\bzuid\s*zuid\s*oost(?:en|elijk)?\b""")),
        BearingRule(202.5, Regex("""\bzuid\s*zuid\s*west(?:en|elijk)?\b""")),
        BearingRule(247.5, Regex("""\bwest\s*zuid\s*west(?:en|elijk)?\b""")),
        BearingRule(292.5, Regex("""\bwest\s*noord\s*west(?:en|elijk)?\b""")),
        BearingRule(337.5, Regex("""\bnoord\s*noord\s*west(?:en|elijk)?\b""")),
        BearingRule(45.0, Regex("""\bnoord\s*oost(?:en|elijk)?\b""")),
        BearingRule(135.0, Regex("""\bzuid\s*oost(?:en|elijk)?\b""")),
        BearingRule(225.0, Regex("""\bzuid\s*west(?:en|elijk)?\b""")),
        BearingRule(315.0, Regex("""\bnoord\s*west(?:en|elijk)?\b""")),
        BearingRule(0.0, Regex("""\bnoord(?:en|elijk)?\b""")),
        BearingRule(90.0, Regex("""\boost(?:en|elijk)?\b""")),
        BearingRule(180.0, Regex("""\bzuid(?:en|elijk)?\b""")),
        BearingRule(270.0, Regex("""\bwest(?:en|elijk)?\b"""))
    )

    private val SIMULTANEOUS_PATTERN = Regex("""\b(?:simultaan[es]?|gelijktijdige?|tegelijk(?:ertijd)?)\b""")
    private val DUET_PAIR_PATTERN = Regex("""\b(?:duet(?:ten)?|paar(?:tje)?|koppel(?:tje)?)\b""")
    private val ALARM_PATTERN = Regex("""\b(?:alarm(?:roep|erend)?|contact(?:roep)?|waarschuwing)\b""")
    private val SIGHT_PATTERN = Regex("""\b(?:zicht(?:waarneming)?|gezien|visueel)\b""")
    private val TERRITORIAL_PATTERN = Regex("""\b(?:territorium(?:roep)?|balts(?:roep)?)\b""")

    private val DIGIT_WITH_UNIT = Regex("""^(\d+(?:[.,]\d+)?)(m|meter|meters|metres?|km|kilometers?)?$""")
    private val TIME_TOKEN = Regex("""^\d{1,2}:\d{2}$""")

    private val METER_UNITS = setOf("m", "meter", "meters", "metre", "metres")
    private val KILOMETER_UNITS = setOf("km", "kilometer", "kilometers")
    private val DEGREE_UNITS = setOf("graad", "graden")
    private val DISTANCE_PREPOSITIONS = setOf("op", "rond", "circa", "ca", "ongeveer", "pakweg", "zon", "afstand")
    private val NON_DISTANCE_FOLLOWERS = setOf(
        "uur", "uren", "minuut", "minuten", "sec", "seconde", "seconden",
        "steenuil", "steenuilen", "bosuil", "bosuilen", "kerkuil", "kerkuilen",
        "ransuil", "ransuilen", "velduil", "velduilen", "oehoe", "oehoes",
        "uil", "uilen", "vogel", "vogels", "individu", "individuen",
        "exemplaar", "exemplaren", "stuks", "keer", "maal", "ronde", "kwadrant"
    )

    private val UNITS = mapOf(
        "een" to 1,
        "twee" to 2,
        "drie" to 3,
        "vier" to 4,
        "vijf" to 5,
        "zes" to 6,
        "zeven" to 7,
        "acht" to 8,
        "negen" to 9
    )

    private val TEENS = mapOf(
        "tien" to 10,
        "elf" to 11,
        "twaalf" to 12,
        "dertien" to 13,
        "veertien" to 14,
        "vijftien" to 15,
        "zestien" to 16,
        "zeventien" to 17,
        "achttien" to 18,
        "negentien" to 19
    )

    private val TENS = mapOf(
        "twintig" to 20,
        "dertig" to 30,
        "veertig" to 40,
        "vijftig" to 50,
        "zestig" to 60,
        "zeventig" to 70,
        "tachtig" to 80,
        "negentig" to 90
    )

    fun parse(
        candidates: List<String>,
        defaultSpecies: String = DEFAULT_SPECIES
    ): ParsedVoiceObservation? {
        val fallbackSpecies = defaultSpecies.trim().ifBlank { DEFAULT_SPECIES }
        var best: ParsedCandidate? = null
        var bestWeightedScore = Int.MIN_VALUE
        candidates.forEachIndexed { index, raw ->
            val candidate = parseCandidate(raw, fallbackSpecies) ?: return@forEachIndexed
            // Geef lichte voorkeur aan hogere ASR-positie bij gelijke inhoudsscore
            val weightedScore = candidate.score * 100 - index
            if (best == null || weightedScore > bestWeightedScore) {
                best = candidate
                bestWeightedScore = weightedScore
            }
        }
        return best?.observation
    }

    fun parseSingle(
        transcript: String,
        defaultSpecies: String = DEFAULT_SPECIES
    ): ParsedVoiceObservation? {
        val fallbackSpecies = defaultSpecies.trim().ifBlank { DEFAULT_SPECIES }
        return parseCandidate(transcript, fallbackSpecies)?.observation
    }

    private fun parseCandidate(
        transcript: String,
        defaultSpecies: String
    ): ParsedCandidate? {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) return null

        val normalized = normalize(trimmed)
        if (normalized.isEmpty()) return null

        val matchedSpecies = detectSpecies(normalized)
        val compassBearing = detectCompassBearing(normalized)
        val isSimultaneous = SIMULTANEOUS_PATTERN.containsMatchIn(normalized)
        val behaviorHint = detectBehaviorHint(normalized)
        val (distanceMeters, explicitDegreeBearing) = detectDistanceAndDegrees(normalized)

        val bearingDegrees = compassBearing ?: explicitDegreeBearing
        val hasStructuredSignal = matchedSpecies != null ||
            distanceMeters != null ||
            bearingDegrees != null ||
            behaviorHint != null ||
            isSimultaneous

        if (!hasStructuredSignal) return null

        val observation = ParsedVoiceObservation(
            species = matchedSpecies ?: defaultSpecies,
            distanceMeters = distanceMeters,
            explicitBearingDegrees = bearingDegrees,
            behaviorHint = behaviorHint,
            isSimultaneousHint = isSimultaneous,
            rawTranscript = trimmed
        )

        var score = 0
        if (distanceMeters != null) score += 10
        if (matchedSpecies != null) score += 4
        if (bearingDegrees != null) score += 2
        if (behaviorHint != null) score += 1
        if (isSimultaneous) score += 1

        return ParsedCandidate(
            observation = observation,
            speciesMatched = matchedSpecies != null,
            score = score
        )
    }

    private fun normalize(text: String): String {
        val withoutDiacritics = foldDiacritics(text.lowercase())
        val cleaned = StringBuilder(withoutDiacritics.length)
        for (i in withoutDiacritics.indices) {
            val ch = withoutDiacritics[i]
            val keepPunctuation = when (ch) {
                ',', '.' -> {
                    val prevIsDigit = i > 0 && withoutDiacritics[i - 1].isDigit()
                    val nextIsDigit = i + 1 < withoutDiacritics.length && withoutDiacritics[i + 1].isDigit()
                    prevIsDigit && nextIsDigit
                }
                ':' -> {
                    val prevIsDigit = i > 0 && withoutDiacritics[i - 1].isDigit()
                    val nextIsDigit = i + 1 < withoutDiacritics.length && withoutDiacritics[i + 1].isDigit()
                    prevIsDigit && nextIsDigit
                }
                else -> false
            }
            if (ch.isLetterOrDigit() || keepPunctuation) {
                cleaned.append(ch)
            } else {
                cleaned.append(' ')
            }
        }
        return cleaned.toString().trim().replace(Regex("""\s+"""), " ")
    }

    private fun foldDiacritics(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val mapped = when (ch) {
                'á', 'à', 'ä', 'â', 'ã', 'å' -> 'a'
                'é', 'è', 'ë', 'ê' -> 'e'
                'í', 'ì', 'ï', 'î' -> 'i'
                'ó', 'ò', 'ö', 'ô', 'õ' -> 'o'
                'ú', 'ù', 'ü', 'û' -> 'u'
                'ý', 'ÿ' -> 'y'
                'ç' -> 'c'
                'ñ' -> 'n'
                else -> ch
            }
            if (mapped.code !in 0x0300..0x036F) {
                sb.append(mapped)
            }
        }
        return sb.toString()
    }

    private fun detectSpecies(normalized: String): String? {
        var earliestStart = Int.MAX_VALUE
        var matched: String? = null
        for (rule in SPECIES_RULES) {
            val match = rule.pattern.find(normalized) ?: continue
            if (match.range.first < earliestStart) {
                earliestStart = match.range.first
                matched = rule.canonical
            }
        }
        return matched
    }

    private fun detectCompassBearing(normalized: String): Double? {
        for (rule in BEARING_RULES) {
            if (rule.pattern.containsMatchIn(normalized)) {
                return rule.degrees
            }
        }
        return null
    }

    private fun detectBehaviorHint(normalized: String): String? = when {
        SIGHT_PATTERN.containsMatchIn(normalized) -> BEHAVIOR_SIGHT
        DUET_PAIR_PATTERN.containsMatchIn(normalized) -> BEHAVIOR_DUET_PAIR
        ALARM_PATTERN.containsMatchIn(normalized) -> BEHAVIOR_ALARM_CONTACT
        TERRITORIAL_PATTERN.containsMatchIn(normalized) -> BEHAVIOR_TERRITORIAL_CALL
        else -> null
    }

    private fun detectDistanceAndDegrees(normalized: String): Pair<Double?, Double?> {
        val tokens = normalized.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null to null

        val distanceCandidates = mutableListOf<DistanceCandidate>()
        var explicitDegrees: Double? = null

        var i = 0
        while (i < tokens.size) {
            val token = tokens[i]
            if (TIME_TOKEN.matches(token)) {
                i++
                continue
            }

            // Speciale Nederlandse breuk-uitdrukkingen met kilometer ("halve kilometer", "anderhalve kilometer")
            if ((token == "half" || token == "halve") && tokens.getOrNull(i + 1) in KILOMETER_UNITS) {
                distanceCandidates += DistanceCandidate(meters = 500.0, priority = 3, tokenIndex = i)
                i += 2
                continue
            }
            if ((token == "anderhalf" || token == "anderhalve") && tokens.getOrNull(i + 1) in KILOMETER_UNITS) {
                distanceCandidates += DistanceCandidate(meters = 1500.0, priority = 3, tokenIndex = i)
                i += 2
                continue
            }

            val parsedNumber = parseNumberAt(tokens, i)
            if (parsedNumber == null) {
                i++
                continue
            }

            val nextToken = tokens.getOrNull(parsedNumber.nextIndex)
            val attachedUnit = parsedNumber.attachedUnit

            // Check of dit graden betreft (bv. "90 graden") zodat dit nooit als afstand geldt
            if (attachedUnit == null && nextToken in DEGREE_UNITS) {
                if (parsedNumber.value in 0.0..360.0 && explicitDegrees == null) {
                    explicitDegrees = ((parsedNumber.value % 360.0) + 360.0) % 360.0
                }
                i = parsedNumber.nextIndex + 1
                continue
            }

            val hasMeterUnit = attachedUnit in METER_UNITS || (attachedUnit == null && nextToken in METER_UNITS)
            val hasKmUnit = attachedUnit in KILOMETER_UNITS || (attachedUnit == null && nextToken in KILOMETER_UNITS)
            val hasDistanceUnit = hasMeterUnit || hasKmUnit

            if (!hasDistanceUnit && nextToken in NON_DISTANCE_FOLLOWERS) {
                i = parsedNumber.nextIndex
                continue
            }

            val meters = if (hasKmUnit) parsedNumber.value * 1000.0 else parsedNumber.value
            val hasPreposition = hasDistancePrepositionBefore(tokens, i)

            if (meters <= MAX_DISTANCE_METERS) {
                when {
                    hasDistanceUnit && meters >= MIN_UNIT_DISTANCE_METERS -> {
                        distanceCandidates += DistanceCandidate(meters = meters, priority = 3, tokenIndex = i)
                    }
                    !parsedNumber.isWordOne && hasPreposition && meters >= MIN_PREPOSITION_DISTANCE_METERS -> {
                        distanceCandidates += DistanceCandidate(meters = meters, priority = 2, tokenIndex = i)
                    }
                    !parsedNumber.isWordOne && meters >= MIN_BARE_DISTANCE_METERS -> {
                        distanceCandidates += DistanceCandidate(meters = meters, priority = 1, tokenIndex = i)
                    }
                }
            }

            i = if (attachedUnit == null && hasDistanceUnit) {
                parsedNumber.nextIndex + 1
            } else {
                parsedNumber.nextIndex
            }
        }

        val bestDistance = distanceCandidates
            .maxWithOrNull(compareBy<DistanceCandidate> { it.priority }.thenByDescending { it.tokenIndex })
            ?.meters

        return bestDistance to explicitDegrees
    }

    private fun hasDistancePrepositionBefore(tokens: List<String>, index: Int): Boolean {
        val prev1 = tokens.getOrNull(index - 1) ?: return false
        if (prev1 in DISTANCE_PREPOSITIONS) return true
        val prev2 = tokens.getOrNull(index - 2) ?: return false
        if (prev1 in setOf("ongeveer", "circa", "ca", "pakweg", "zon", "zo", "n") && prev2 in DISTANCE_PREPOSITIONS) {
            return true
        }
        return false
    }

    private fun parseNumberAt(tokens: List<String>, index: Int): TokenNumberMatch? {
        val token = tokens[index]

        // 1. Cijfers (evt. met aangeplakte eenheid zoals "200m" of "1,5km")
        val digitMatch = DIGIT_WITH_UNIT.matchEntire(token)
        if (digitMatch != null) {
            val number = digitMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            val unit = digitMatch.groupValues[2].takeIf { it.isNotEmpty() }
            return TokenNumberMatch(
                value = number,
                nextIndex = index + 1,
                isWordOne = false,
                attachedUnit = unit
            )
        }

        // 2. "anderhalf honderd" / "anderhalve honderd" -> 150
        if ((token == "anderhalf" || token == "anderhalve") && tokens.getOrNull(index + 1) == "honderd") {
            return TokenNumberMatch(value = 150.0, nextIndex = index + 2, isWordOne = false)
        }

        // 3. "<eenheid> honderd..." (bv. "twee honderd", "twee honderd vijftig", "drie honderd vijf en twintig")
        val leadingUnit = UNITS[token]
        if (leadingUnit != null) {
            val next = tokens.getOrNull(index + 1)
            if (next != null && next.startsWith("honderd")) {
                val honderdParsed = parseSingleDutchNumberToken(next)
                if (honderdParsed != null && honderdParsed in 100..199) {
                    val base = leadingUnit * 100 + (honderdParsed - 100)
                    var cursor = index + 2
                    var total = base
                    if (honderdParsed == 100) {
                        val tail = parseTrailingUnder100(tokens, cursor)
                        if (tail != null) {
                            total += tail.first
                            cursor = tail.second
                        }
                    }
                    return TokenNumberMatch(value = total.toDouble(), nextIndex = cursor, isWordOne = false)
                }
            }
            if (next == "duizend") {
                return TokenNumberMatch(value = (leadingUnit * 1000).toDouble(), nextIndex = index + 2, isWordOne = false)
            }
            // "<eenheid> en <tiental>" (bv. "vijf en twintig", "drie en tachtig")
            if (next == "en") {
                val tensValue = tokens.getOrNull(index + 2)?.let { TENS[it] }
                if (tensValue != null) {
                    return TokenNumberMatch(
                        value = (tensValue + leadingUnit).toDouble(),
                        nextIndex = index + 3,
                        isWordOne = false
                    )
                }
            }
        }

        // 4. Enkel telwoord (inclusief samengestelde honderdtallen zoals "honderdvijftig", "tweehonderdvijftig")
        val singleValue = parseSingleDutchNumberToken(token) ?: return null
        var cursor = index + 1
        var total = singleValue
        if (token.contains("honderd") && singleValue % 100 == 0) {
            val tail = parseTrailingUnder100(tokens, cursor)
            if (tail != null) {
                total += tail.first
                cursor = tail.second
            }
        }
        return TokenNumberMatch(
            value = total.toDouble(),
            nextIndex = cursor,
            isWordOne = token == "een" && cursor == index + 1
        )
    }

    private fun parseTrailingUnder100(tokens: List<String>, startIndex: Int): Pair<Int, Int>? {
        var cursor = startIndex
        if (tokens.getOrNull(cursor) == "en") {
            cursor++
        }
        val first = tokens.getOrNull(cursor) ?: return null
        val unitVal = UNITS[first]
        if (unitVal != null && tokens.getOrNull(cursor + 1) == "en") {
            val tensVal = tokens.getOrNull(cursor + 2)?.let { TENS[it] }
            if (tensVal != null) {
                return (tensVal + unitVal) to (cursor + 3)
            }
        }
        val single = parseDutchUnder100(first) ?: return null
        // Voorkom dat "honderd een steenuil" onbedoeld 101 wordt als "een" een lidwoord is
        if (first == "een" && tokens.getOrNull(cursor + 1) !in METER_UNITS && cursor == startIndex) {
            return null
        }
        return single to (cursor + 1)
    }

    private fun parseSingleDutchNumberToken(token: String): Int? {
        if (token == "duizend") return 1000
        if (token.contains("honderd")) {
            val before = token.substringBefore("honderd")
            val after = token.substringAfter("honderd")
            val hundreds = when {
                before.isEmpty() -> 1
                before in UNITS -> UNITS.getValue(before)
                before == "anderhalf" || before == "anderhalve" -> return if (after.isEmpty()) 150 else null
                else -> return null
            }
            val remainder = when {
                after.isEmpty() -> 0
                else -> parseDutchUnder100(after)
                    ?: after.takeIf { it.startsWith("en") }?.let { parseDutchUnder100(it.removePrefix("en")) }
                    ?: return null
            }
            return hundreds * 100 + remainder
        }
        return parseDutchUnder100(token)
    }

    private fun parseDutchUnder100(token: String): Int? {
        UNITS[token]?.let { return it }
        TEENS[token]?.let { return it }
        TENS[token]?.let { return it }
        for ((tensWord, tensValue) in TENS) {
            if (token.endsWith(tensWord) && token.length > tensWord.length + 2) {
                val prefixWithEn = token.removeSuffix(tensWord)
                if (prefixWithEn.endsWith("en")) {
                    val unitWord = prefixWithEn.removeSuffix("en")
                    val unitValue = UNITS[unitWord]
                    if (unitValue != null) {
                        return tensValue + unitValue
                    }
                }
            }
        }
        return null
    }
}
