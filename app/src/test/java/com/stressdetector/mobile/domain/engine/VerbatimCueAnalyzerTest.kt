package com.stressdetector.mobile.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerbatimCueAnalyzerTest {
    private val analyzer = VerbatimCueAnalyzer()

    @Test
    fun `Indonesian cues retain literal spans and utterance timing`() {
        val result = analyzer.analyze(segment("Hmm... saya mungkin sampai sekitar delapan, saya tidak yakin."))
        assertEquals(
            listOf(VerbatimCueType.FILLED_PAUSE, VerbatimCueType.HEDGING, VerbatimCueType.UNCERTAINTY),
            result.cues.map {
                it.type
            }
        )
        result.cues.forEach { cue ->
            assertEquals(cue.matchedText, result.text.substring(cue.startChar, cue.endCharExclusive))
            assertEquals(1_200L, cue.startOffsetMs)
            assertEquals(4_800L, cue.endOffsetMs)
            assertEquals(VerbatimCueSource.RAW_ASR, cue.source)
        }
    }

    @Test
    fun `quoted hedges polite prompts and negated possibility do not mark uncertainty`() {
        listOf(
            "Dia berkata \"mungkin\" tadi.",
            "Dia berkata ‘sepertinya’ tadi.",
            "Mungkin Anda bisa menjelaskan?",
            "Tidak mungkin saya datang, saya bukan tidak yakin.",
            "Ya begini, saya tidak datang kemarin.",
            "Ketidakmungkinan itu dibahas."
        ).forEach { assertTrue(it, analyzer.analyze(segment(it)).cues.isEmpty()) }
    }

    @Test
    fun `ordinary reduplication is preserved while actual repetition is marked`() {
        val result = analyzer.analyze(segment("Anak anak jalan jalan, saya, saya melihat mereka."))
        assertEquals(1, result.cues.size)
        assertEquals(VerbatimCueType.REPETITION, result.cues.single().type)
        assertEquals("saya, saya", result.cues.single().matchedText)
    }

    @Test
    fun `longest self repair phrase emits one cue and ordinary negation emits none`() {
        val result = analyzer.analyze(segment("Jam sembilan, eh maksud saya delapan, bukan tujuh."))
        assertEquals(listOf("eh maksud saya"), result.cues.map { it.matchedText })
        assertEquals(VerbatimCueType.SELF_REPAIR, result.cues.single().type)
    }

    @Test
    fun `clean view and edits preserve raw transcript and regenerate exact cues`() {
        val raw = "  Hmm\n saya   saya mungkin.  "
        val speech = segment(raw)
        val result = analyzer.analyze(speech)
        assertEquals("Hmm saya saya mungkin.", result.text)
        assertEquals(raw, speech.rawText)
        val edited = analyzer.analyze(speech.copy(editedText = "Saya tidak yakin."))
        assertEquals(listOf(VerbatimCueType.UNCERTAINTY), edited.cues.map { it.type })
        assertEquals(VerbatimCueSource.USER_EDITED, edited.cues.single().source)
    }

    @Test
    fun `partials unsupported languages and phrases crossing punctuation abstain`() {
        assertTrue(analyzer.analyze(segment("mungkin").copy(isFinal = false)).cues.isEmpty())
        assertTrue(analyzer.analyze(segment("mungkin").copy(language = "unknown")).cues.isEmpty())
        assertTrue(analyzer.analyze(segment("Maksud. Saya datang.")).cues.isEmpty())
    }

    @Test
    fun `English phrases and repeated pronouns use the English lexicon`() {
        val result = analyzer.analyze(segment("Um I I think so, I am not sure.").copy(language = "en"))
        assertEquals(
            listOf(VerbatimCueType.FILLED_PAUSE, VerbatimCueType.REPETITION, VerbatimCueType.UNCERTAINTY),
            result.cues.map {
                it.type
            }
        )
        listOf("I’m not sure.", "I don’t know.").forEach { text ->
            val cue = analyzer.analyze(segment(text).copy(language = "en")).cues.single()
            assertEquals(VerbatimCueType.UNCERTAINTY, cue.type)
            assertEquals(text.substring(cue.startChar, cue.endCharExclusive), cue.matchedText)
        }
    }

    @Test
    fun `questionable raw ASR cannot become a linguistic cue but explicit edits can`() {
        val raw = "mungkin mungkin mungkin mungkin"
        val original = segment(raw)
        assertTrue(analyzer.analyze(original).cues.isEmpty())
        assertEquals(raw, original.rawText)
        val edited = analyzer.analyze(original.copy(editedText = "Saya tidak yakin."))
        assertEquals(VerbatimCueType.UNCERTAINTY, edited.cues.single().type)
        assertEquals(VerbatimCueSource.USER_EDITED, edited.cues.single().source)
    }

    @Test
    fun `cbca memory disclaimers tense shifts response pauses and pronoun distancing are detected`() {
        val disclaimer = analyzer.analyze(segment("Jujur saja saya tidak berada di ruangan itu."))
        assertTrue(disclaimer.cues.any { it.type == VerbatimCueType.MEMORY_DISCLAIMER && it.matchedText.equals("Jujur saja", true) })

        val tenseShift = analyzer.analyze(segment("Kemarin saya menunggu di luar lalu dia langsung pergi tanpa menoleh."))
        assertTrue(tenseShift.cues.any { it.type == VerbatimCueType.TENSE_SHIFT })

        val s1 = segment("Saya pergi ke kantor dan saya menaruh tas saya di meja saya.").copy(
            id = "u1",
            startOffsetMs = 0L,
            endOffsetMs = 3_000L
        )
        val s2 = segment("Lalu saya bertemu teman saya dan saya berbicara dengannya.").copy(
            id = "u2",
            startOffsetMs = 3_500L,
            endOffsetMs = 6_000L
        )
        val s3 = segment("Setelah itu saya kembali ke meja saya untuk mengambil kunci saya.").copy(
            id = "u3",
            startOffsetMs = 6_400L,
            endOffsetMs = 9_000L
        )
        val s4 = segment("Kemudian kendaraan itu terlihat melintas cepat di depan pintu gerbang malam tadi.").copy(
            id = "u4",
            startOffsetMs = 11_400L,
            endOffsetMs = 15_000L
        )

        val sessionAnalysis = analyzer.analyzeSession(listOf(s1, s2, s3, s4))
        val a4 = sessionAnalysis.getValue("u4")
        assertEquals(2_400L, a4.precedingPauseMs)
        assertEquals(false, a4.isSpeakerTurnLatency)
        assertEquals("[jeda 2.4 dtk]", VerbatimCueAnalyzer.formatPauseMarker(a4.precedingPauseMs, a4.isSpeakerTurnLatency))
        assertTrue(a4.cues.any { it.type == VerbatimCueType.PRONOUN_DISTANCING && it.matchedText.equals("kendaraan itu", true) })

        val q = segment("Di mana Anda saat itu?").copy(id = "q1", speakerId = "Psychologist", startOffsetMs = 15_000L, endOffsetMs = 16_000L)
        val ans = segment("Oh iya sebelumnya saya sempat pulang ke rumah.").copy(
            id = "a1",
            speakerId = "Patient",
            startOffsetMs = 18_500L,
            endOffsetMs = 21_000L
        )
        val turnResult = analyzer.analyzeSession(listOf(q, ans)).getValue("a1")
        assertEquals(2_500L, turnResult.precedingPauseMs)
        assertTrue(turnResult.isSpeakerTurnLatency)
        assertEquals(
            "[latensi respons 2.5 dtk]",
            VerbatimCueAnalyzer.formatPauseMarker(turnResult.precedingPauseMs, turnResult.isSpeakerTurnLatency)
        )
        assertTrue(turnResult.cues.any { it.type == VerbatimCueType.COGNITIVE_STRUCTURE })
    }

    private fun segment(text: String) = SpeechSegment(
        id = "utterance", speakerId = "Speaker_0", startOffsetMs = 1_200L, endOffsetMs = 4_800L,
        startTimestampUtc = 1_200L, endTimestampUtc = 4_800L, rawText = text, confidence = 1f, sessionId = "session"
    )
}
