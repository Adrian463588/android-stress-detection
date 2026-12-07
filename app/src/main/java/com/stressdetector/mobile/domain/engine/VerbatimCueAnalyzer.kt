package com.stressdetector.mobile.domain.engine

import java.util.Locale

enum class VerbatimCueType(val label: String, val explanation: String) {
    HEDGING("Hedging", "Ungkapan kemungkinan atau pembatas pernyataan; periksa konteks."),
    UNCERTAINTY("Ketidakpastian", "Ungkapan ketidakpastian yang disebutkan pembicara."),
    FILLED_PAUSE("Jeda terisi", "Pengisi jeda yang tertulis pada transkrip."),
    REPETITION("Pengulangan", "Kata diulang berurutan; dengarkan kembali konteksnya."),
    SELF_REPAIR("Koreksi diri", "Pembicara menyatakan koreksi atau perumusan ulang."),
    MEMORY_DISCLAIMER("Penafian memori/kejujuran", "Penafian ingatan atau kejujuran spontan (indikator CBCA); tinjau konteks."),
    TENSE_SHIFT("Pergeseran kala", "Perpindahan acuan waktu lampau ke kini dalam satu ujaran; tinjau konteks."),
    PRONOUN_DISTANCING("Jarak pronomina", "Penurunan pronomina orang pertama dibanding acuan pembicara; bukan bukti kebohongan."),
    COGNITIVE_STRUCTURE("Struktur narasi (CBCA)", "Penanda reproduksi tidak berurutan atau lompatan kronologi (CBCA); tinjau konteks."),
    RESPONSE_PAUSE("Jeda respons", "Jeda antar-ujaran >= 1,5 detik; periksa latensi respons.")
}

enum class VerbatimCueSource { RAW_ASR, USER_EDITED }

data class VerbatimCue(
    val id: String,
    val segmentId: String,
    val type: VerbatimCueType,
    val startChar: Int,
    val endCharExclusive: Int,
    val matchedText: String,
    val startOffsetMs: Long,
    val endOffsetMs: Long,
    val source: VerbatimCueSource,
    val ruleId: String,
    val explanation: String,
    val detectorVersion: String
)

data class VerbatimCueAnalysis(
    val text: String,
    val cues: List<VerbatimCue>,
    val precedingPauseMs: Long? = null,
    val isSpeakerTurnLatency: Boolean = false
)

/** Normalizes presentation whitespace without removing verbatim evidence. */
object VerbatimTranscriptText {
    private val whitespace = Regex("[\\s\\p{Z}]+")

    fun clean(text: String): String = text.replace(whitespace, " ").trim()
}

/**
 * Literal, versioned review cues. No psychological inference or confidence score.
 * Character spans are exact; timing is the real utterance range, not word timing.
 */
class VerbatimCueAnalyzer {
    fun analyze(segment: SpeechSegment): VerbatimCueAnalysis {
        val text = VerbatimTranscriptText.clean(segment.displayText)
        if (!segment.isFinal || segment.language !in supportedLanguages || segment.recognitionReviewReason != null) {
            return VerbatimCueAnalysis(text, emptyList())
        }
        val tokens = tokenPattern.findAll(text).map { match ->
            Token(match.value.lowercase(Locale.ROOT).replace('’', '\''), match.range.first, match.range.last + 1)
        }.toList()
        val quotes = quotedText.findAll(text).map { it.range }.toList()
        val cues = mutableListOf<VerbatimCue>()
        var index = 0
        while (index < tokens.size) {
            val rule = rules.firstOrNull {
                it.language == segment.language &&
                    matches(it, tokens, index, text) &&
                    !suppressed(it, tokens, index, text, quotes)
            }
            val repetitionEnd = if (rule == null) repetitionEnd(tokens, index, text) else null
            when {
                rule != null -> {
                    val endIndex = index + rule.words.lastIndex
                    cues += cue(segment, text, tokens[index].start until tokens[endIndex].end, rule.type, rule.id)
                    index = endIndex + 1
                }
                repetitionEnd != null && quotes.none { tokens[index].start in it } -> {
                    cues += cue(
                        segment,
                        text,
                        tokens[index].start until tokens[repetitionEnd].end,
                        VerbatimCueType.REPETITION,
                        "${segment.language}.repetition.consecutive"
                    )
                    index = repetitionEnd + 1
                }
                else -> index++
            }
        }
        detectTenseShift(segment, text, quotes)?.let { cues += it }
        return VerbatimCueAnalysis(text, cues)
    }

    /**
     * Session-aware verbatim + CBCA linguistic pass: adds measurable inter-utterance pause markers
     * (>= 1.5 s) and speaker-relative pronoun distancing indicators without modifying ASR rawText.
     */
    fun analyzeSession(segments: List<SpeechSegment>): Map<String, VerbatimCueAnalysis> {
        if (segments.isEmpty()) return emptyMap()
        val sortedFinal = segments
            .filter { it.isFinal && it.language in supportedLanguages && it.recognitionReviewReason == null }
            .sortedBy { it.startOffsetMs }
        val pauseBySegment = mutableMapOf<String, Pair<Long, Boolean>>()
        for (i in 1 until sortedFinal.size) {
            val prev = sortedFinal[i - 1]
            val curr = sortedFinal[i]
            val gap = (curr.startOffsetMs - prev.endOffsetMs).coerceAtLeast(0L)
            if (gap >= MIN_RESPONSE_PAUSE_MS) {
                val speakerTurn = prev.speakerId != curr.speakerId &&
                    !prev.speakerId.equals("Unknown", ignoreCase = true) &&
                    !curr.speakerId.equals("Unknown", ignoreCase = true)
                pauseBySegment[curr.id] = gap to speakerTurn
            }
        }

        // Baseline first-person pronoun ratio per speaker across initial >= 3 final segments (>= 20 words).
        val speakerBaselines = sortedFinal
            .groupBy { it.speakerId }
            .mapValues { (_, list) -> computeSpeakerFirstPersonBaseline(list) }

        return segments.associate { seg ->
            val base = analyze(seg)
            if (!seg.isFinal || seg.language !in supportedLanguages || seg.recognitionReviewReason != null) {
                return@associate seg.id to base
            }
            val extraCues = mutableListOf<VerbatimCue>()
            val pauseEntry = pauseBySegment[seg.id]
            val baseline = speakerBaselines[seg.speakerId]
            if (baseline != null && seg.id !in baseline.baselineSegmentIds) {
                detectPronounDistancing(seg, base.text, baseline.ratio)?.let { extraCues += it }
            }
            val combined = if (extraCues.isEmpty()) base.cues else base.cues + extraCues
            seg.id to base.copy(
                cues = combined,
                precedingPauseMs = pauseEntry?.first,
                isSpeakerTurnLatency = pauseEntry?.second == true
            )
        }
    }

    private data class PronounBaseline(val ratio: Double, val baselineSegmentIds: Set<String>)

    private fun computeSpeakerFirstPersonBaseline(segments: List<SpeechSegment>): PronounBaseline? {
        if (segments.size < 4) return null
        val baselineSegments = mutableListOf<SpeechSegment>()
        var totalWords = 0
        var firstPersonCount = 0
        for (seg in segments.take(3)) {
            val words = tokenPattern.findAll(VerbatimTranscriptText.clean(seg.displayText)).map {
                it.value.lowercase(Locale.ROOT).replace('’', '\'')
            }.toList()
            val lexicon = firstPersonPronouns[seg.language].orEmpty()
            totalWords += words.size
            firstPersonCount += words.count { it in lexicon }
            baselineSegments += seg
        }
        if (totalWords < 12) return null
        val ratio = firstPersonCount.toDouble() / totalWords.toDouble()
        if (ratio < 0.08) return null
        return PronounBaseline(ratio, baselineSegments.map { it.id }.toSet())
    }

    private fun detectPronounDistancing(segment: SpeechSegment, text: String, baselineRatio: Double): VerbatimCue? {
        val tokens = tokenPattern.findAll(text).map { match ->
            Token(match.value.lowercase(Locale.ROOT).replace('’', '\''), match.range.first, match.range.last + 1)
        }.toList()
        if (tokens.size < 8) return null
        val pronouns = firstPersonPronouns[segment.language].orEmpty()
        val currRatio = tokens.count { it.word in pronouns }.toDouble() / tokens.size.toDouble()
        if (currRatio > baselineRatio * 0.30) return null
        val distancing = distancingRules.firstOrNull { rule ->
            rule.language == segment.language &&
                (0 until tokens.size).any { idx -> matches(rule, tokens, idx, text) }
        } ?: return null
        val matchIdx = (0 until tokens.size).first { idx -> matches(distancing, tokens, idx, text) }
        val span = tokens[matchIdx].start until tokens[matchIdx + distancing.words.lastIndex].end
        return cue(segment, text, span, VerbatimCueType.PRONOUN_DISTANCING, distancing.id)
    }

    private fun detectTenseShift(segment: SpeechSegment, text: String, quotes: List<IntRange>): VerbatimCue? {
        val pastSet = pastAnchors[segment.language].orEmpty()
        val presentPattern = presentNarrativeShifts[segment.language] ?: return null
        val lower = text.lowercase(Locale.ROOT)
        val hasPast = pastSet.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(lower) }
        if (!hasPast) return null
        val match = presentPattern.find(text) ?: return null
        if (quotes.any { match.range.first <= it.last && match.range.last + 1 > it.first }) return null
        return cue(
            segment,
            text,
            match.range.first..(match.range.last),
            VerbatimCueType.TENSE_SHIFT,
            "${segment.language}.cbca.tense_shift"
        )
    }

    private fun matches(rule: Rule, tokens: List<Token>, index: Int, text: String): Boolean {
        if (index + rule.words.size > tokens.size) return false
        return rule.words.indices.all { offset ->
            tokens[index + offset].word == rule.words[offset] &&
                (offset == 0 || phraseGap.matches(text.substring(tokens[index + offset - 1].end, tokens[index + offset].start)))
        }
    }

    private fun suppressed(rule: Rule, tokens: List<Token>, index: Int, text: String, quotes: List<IntRange>): Boolean {
        val first = tokens[index]
        val last = tokens[index + rule.words.lastIndex]
        val quoted = quotes.any { first.start <= it.last && last.end > it.first }
        val previous = tokens.getOrNull(index - 1)?.takeIf {
            phraseGap.matches(text.substring(it.end, first.start))
        }?.word
        val negatedHedge = rule.type == VerbatimCueType.HEDGING && previous in negators
        val negatedUncertainty = rule.type == VerbatimCueType.UNCERTAINTY && previous in setOf("bukan", "not")
        val negated = negatedHedge || negatedUncertainty
        val polite = rule.type == VerbatimCueType.HEDGING && politeRequest.containsMatchIn(text.substring(first.start))
        return quoted || negated || polite
    }

    private fun repetitionEnd(tokens: List<Token>, index: Int, text: String): Int? {
        val first = tokens[index]
        if (first.word in ordinaryReduplications || first.word.all(Char::isDigit)) return null
        var end = index
        while (end + 1 < tokens.size &&
            tokens[end + 1].word == first.word &&
            repetitionGap.matches(text.substring(tokens[end].end, tokens[end + 1].start))
        ) {
            end++
        }
        return end.takeIf { it > index }
    }

    private fun cue(segment: SpeechSegment, text: String, span: IntRange, type: VerbatimCueType, ruleId: String) = VerbatimCue(
        id = "${segment.id}:${type.name}:${span.first}:${span.last + 1}",
        segmentId = segment.id,
        type = type,
        startChar = span.first,
        endCharExclusive = span.last + 1,
        matchedText = text.substring(span),
        startOffsetMs = segment.startOffsetMs,
        endOffsetMs = segment.endOffsetMs,
        source = if (segment.editedText == null) VerbatimCueSource.RAW_ASR else VerbatimCueSource.USER_EDITED,
        ruleId = ruleId,
        explanation = type.explanation,
        detectorVersion = VERSION
    )

    private data class Token(val word: String, val start: Int, val end: Int)
    private data class Rule(val language: String, val type: VerbatimCueType, val words: List<String>, val id: String)

    companion object {
        const val VERSION = "verbatim-forensic-cbca-id-en-v3"
        const val MIN_RESPONSE_PAUSE_MS = 1_500L

        fun formatPauseMarker(pauseMs: Long?, speakerTurn: Boolean = false): String? =
            pauseMs?.takeIf { it >= MIN_RESPONSE_PAUSE_MS }?.let {
                val prefix = if (speakerTurn) "latensi respons" else "jeda"
                String.format(Locale.US, "[$prefix %.1f dtk]", it / 1_000.0)
            }
        private val supportedLanguages = setOf("id", "en")
        private val tokenPattern = Regex("[\\p{L}\\p{M}\\p{N}]+(?:[-’'][\\p{L}\\p{M}\\p{N}]+)*")
        private val phraseGap = Regex("[\\s\\p{Z}]+")
        private val repetitionGap = Regex("[,\\s\\p{Z}]+")
        private val quotedText = Regex("\"[^\"]*\"|“[^”]*”|‘[^’]*’|(?<![\\p{L}\\p{N}])'[^']*'(?![\\p{L}\\p{N}])")
        private val negators = setOf("tidak", "tak", "nggak", "gak", "bukan", "not", "never")
        private val ordinaryReduplications = setOf("anak", "hati", "baik", "sama", "jalan", "hari", "apa", "siapa", "kira", "laki")
        private val politeRequest = Regex(
            "^(?:mungkin|barangkali|perhaps|maybe)\\s+" +
                "(?:(?:anda|kamu|bapak|ibu)\\s+(?:bisa|boleh)|(?:bisa|boleh)\\s+(?:anda|kamu|bapak|ibu)|you\\s+(?:can|could))\\s+" +
                "(?:menjelaskan|jelaskan|menceritakan|ceritakan|explain|tell)\\b",
            RegexOption.IGNORE_CASE
        )
        private val firstPersonPronouns = mapOf(
            "id" to setOf("saya", "aku", "gue", "ku", "diriku"),
            "en" to setOf("i", "me", "my", "mine", "myself")
        )
        private val pastAnchors = mapOf(
            "id" to listOf("kemarin", "tadi malam", "waktu itu", "minggu lalu", "bulan lalu", "tahun lalu", "dulu"),
            "en" to listOf("yesterday", "last night", "back then", "last week", "last month", "ago")
        )
        private val presentNarrativeShifts = mapOf(
            "id" to Regex("\\b(?:sekarang\\s+dia|tiba-tiba\\s+dia\\s+bilang|dia\\s+langsung\\s+pergi)\\b", RegexOption.IGNORE_CASE),
            "en" to Regex("\\b(?:she\\s+says|he\\s+says|she\\s+tells\\s+me|he\\s+tells\\s+me|he\\s+walks\\s+in|she\\s+walks\\s+in)\\b", RegexOption.IGNORE_CASE)
        )
        private val distancingRules = buildList {
            addRules(
                "id",
                VerbatimCueType.PRONOUN_DISTANCING,
                "orang tersebut",
                "orang itu",
                "hal tersebut",
                "pihak itu",
                "kendaraan itu",
                "wanita itu",
                "pria itu"
            )
            addRules(
                "en",
                VerbatimCueType.PRONOUN_DISTANCING,
                "that person",
                "that woman",
                "that man",
                "the vehicle",
                "that individual",
                "one does"
            )
        }.sortedByDescending { it.words.size }

        private val rules = buildList {
            addRules(
                "id", VerbatimCueType.HEDGING,
                "mungkin", "kayaknya", "sepertinya", "barangkali", "agaknya", "tampaknya", "seingat saya", "setahu saya",
                "kalau tidak salah", "kira-kira", "kira kira", "kurang lebih", "bisa jadi"
            )
            addRules(
                "id", VerbatimCueType.UNCERTAINTY,
                "tidak yakin", "nggak yakin", "gak yakin", "tak yakin", "kurang yakin", "tidak pasti", "kurang pasti",
                "saya ragu", "saya tidak tahu", "saya kurang tahu", "saya tidak ingat", "saya lupa", "entahlah", "apa ya"
            )
            addRules("id", VerbatimCueType.FILLED_PAUSE, "hmm", "hm", "emm", "eee", "ee", "anu")
            addRules("id", VerbatimCueType.SELF_REPAIR, "eh maksud saya", "maksud saya", "lebih tepatnya", "ralat")
            addRules(
                "id", VerbatimCueType.MEMORY_DISCLAIMER,
                "jujur saja", "sejujurnya", "demi tuhan", "sepanjang ingatan saya", "sumpah", "sungguh mati"
            )
            addRules(
                "id", VerbatimCueType.COGNITIVE_STRUCTURE,
                "oh iya sebelumnya", "tunggu sebelum itu", "kembali ke tadi", "lupa saya sebut"
            )
            addRules(
                "en", VerbatimCueType.HEDGING,
                "maybe", "perhaps", "probably", "possibly", "i think", "i suppose", "as far as i know",
                "approximately", "roughly", "sort of", "kind of"
            )
            addRules(
                "en", VerbatimCueType.UNCERTAINTY,
                "i don't know", "i do not know", "i am not sure", "i'm not sure", "i cannot remember",
                "i don't remember", "i am uncertain"
            )
            addRules("en", VerbatimCueType.FILLED_PAUSE, "um", "uh", "hmm", "erm")
            addRules("en", VerbatimCueType.SELF_REPAIR, "i mean", "let me correct", "more precisely", "rather i")
            addRules(
                "en", VerbatimCueType.MEMORY_DISCLAIMER,
                "to the best of my recollection", "honestly", "to be honest", "truthfully", "i swear"
            )
            addRules(
                "en", VerbatimCueType.COGNITIVE_STRUCTURE,
                "oh wait before that", "actually earlier", "going back to", "i forgot to mention"
            )
        }.sortedByDescending { it.words.size }

        private fun MutableList<Rule>.addRules(language: String, type: VerbatimCueType, vararg phrases: String) {
            phrases.forEach { phrase ->
                add(Rule(language, type, phrase.split(' '), "$language.${type.name.lowercase(Locale.ROOT)}.${phrase.replace(' ', '_')}"))
            }
        }
    }
}
