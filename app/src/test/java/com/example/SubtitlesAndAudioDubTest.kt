package com.example

import com.example.player.AudioDubExtractor
import com.example.player.AudioTrackOption
import com.example.subtitles.SubtitleExtractor
import com.example.subtitles.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitlesAndAudioDubTest {

    @Test
    fun buildSubtitleFetchUrl_replacesExistingFmtAndTlang() {
        val raw = "https://www.youtube.com/api/timedtext?v=abc123&lang=en&fmt=ttml&tlang=fr"
        val vttUrl = SubtitleExtractor.buildSubtitleFetchUrl(raw, fmt = "vtt", translateTo = "it")
        assertTrue(vttUrl.contains("fmt=vtt"))
        assertTrue(vttUrl.contains("tlang=it"))
        assertFalse(vttUrl.contains("fmt=ttml"))
        assertFalse(vttUrl.contains("tlang=fr"))

        val rawUrlNoFmt = SubtitleExtractor.buildSubtitleFetchUrl(raw, fmt = null, translateTo = null)
        assertFalse(rawUrlNoFmt.contains("fmt="))
        assertFalse(rawUrlNoFmt.contains("tlang="))
        assertTrue(rawUrlNoFmt.contains("v=abc123"))
    }

    @Test
    fun parseTtml_extractsCuesCorrectly() {
        val ttml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body>
                <div>
                  <p begin="00:00:01.250" end="00:00:04.500">Ciao mondo<br/>come va?</p>
                  <p xml:id="p2" dur="2.5s" begin="00:00:05.000">Secondo &amp; sottotitolo &#39;ok&#39;</p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val cues = SubtitleParser.parse(ttml)
        assertEquals(2, cues.size)
        assertEquals(1250L, cues[0].startMs)
        assertEquals(4500L, cues[0].endMs)
        assertEquals("Ciao mondo come va?", cues[0].text)
        assertEquals(5000L, cues[1].startMs)
        assertEquals(7500L, cues[1].endMs)
        assertEquals("Secondo & sottotitolo 'ok'", cues[1].text)
    }

    @Test
    fun parseVtt_withInlineTagsAndDuplicates_cleansAndMerges() {
        val vtt = """
            WEBVTT
            Kind: captions
            Language: en

            00:00:01.000 --> 00:00:03.200 align:start position:0%
            Hello<00:00:01.500><c> world</c>

            00:00:03.200 --> 00:00:05.000
            Hello world
            Second line
        """.trimIndent()

        val cues = SubtitleParser.parse(vtt)
        assertEquals(2, cues.size)
        assertEquals("Hello world", cues[0].text)
        assertEquals("Hello world Second line", cues[1].text)
    }

    @Test
    fun parseSrv3_handlesAttributesInAnyOrder() {
        val srv3 = """
            <timedtext format="3">
              <body>
                <p w="1" t="1500" d="2000"><s>Prima</s> <s>parte</s></p>
              </body>
            </timedtext>
        """.trimIndent()

        val cues = SubtitleParser.parse(srv3)
        assertEquals(1, cues.size)
        assertEquals(1500L, cues[0].startMs)
        assertEquals(3500L, cues[0].endMs)
        assertEquals("Prima parte", cues[0].text)
    }

    @Test
    fun chooseInitialAudioTrack_prefersDubWhenOriginalIsForeignAndKeepsItalianOriginal() {
        val englishOriginal = AudioTrackOption(
            trackKey = "ORIGINAL",
            displayName = "Originale (Inglese)",
            languageTag = "en",
            isOriginal = true,
            isAutoDubbed = false,
            streamUrl = "https://example.com/en.m4a",
            formatName = "M4A",
            codec = "mp4a.40.2",
            bitrateKbps = 128
        )
        val italianDub = AudioTrackOption(
            trackKey = "DUB_it",
            displayName = "Italiano (Autodoppiato)",
            languageTag = "it",
            isOriginal = false,
            isAutoDubbed = true,
            streamUrl = "https://example.com/it.m4a",
            formatName = "M4A",
            codec = "mp4a.40.2",
            bitrateKbps = 128
        )

        val pickedAuto = AudioDubExtractor.chooseInitialAudioTrack(
            tracks = listOf(englishOriginal, italianDub),
            autoDubEnabled = true,
            preferredLanguageTag = "it"
        )
        assertEquals("DUB_it", pickedAuto?.trackKey)

        val pickedOff = AudioDubExtractor.chooseInitialAudioTrack(
            tracks = listOf(englishOriginal, italianDub),
            autoDubEnabled = false,
            preferredLanguageTag = "it"
        )
        assertEquals("ORIGINAL", pickedOff?.trackKey)

        val italianOriginal = englishOriginal.copy(languageTag = "it", displayName = "Originale (Italiano)")
        val englishDub = italianDub.copy(trackKey = "DUB_en", languageTag = "en", displayName = "Inglese (Autodoppiato)")
        val keptItalianOriginal = AudioDubExtractor.chooseInitialAudioTrack(
            tracks = listOf(italianOriginal, englishDub),
            autoDubEnabled = true,
            preferredLanguageTag = "it"
        )
        assertTrue(keptItalianOriginal?.isOriginal == true)
    }

    @Test
    fun findActiveCueText_binarySearchHandlesAdjacentOverlappingAndGaps() {
        val cues = listOf(
            com.example.subtitles.SubtitleCue(startMs = 1000L, endMs = 2500L, text = "Primo"),
            com.example.subtitles.SubtitleCue(startMs = 2500L, endMs = 4000L, text = "Secondo"),
            com.example.subtitles.SubtitleCue(startMs = 3800L, endMs = 5200L, text = "Terzo"),
            com.example.subtitles.SubtitleCue(startMs = 7000L, endMs = 9000L, text = "Quarto")
        )

        assertEquals(null, SubtitleExtractor.findActiveCueText(emptyList(), 1500L))
        assertEquals(null, SubtitleExtractor.findActiveCueText(cues, 500L))
        assertEquals("Primo", SubtitleExtractor.findActiveCueText(cues, 1000L))
        assertEquals("Primo", SubtitleExtractor.findActiveCueText(cues, 2499L))
        assertEquals("Secondo", SubtitleExtractor.findActiveCueText(cues, 2500L))
        assertEquals("Terzo", SubtitleExtractor.findActiveCueText(cues, 3900L))
        assertEquals(null, SubtitleExtractor.findActiveCueText(cues, 6000L))
        assertEquals("Quarto", SubtitleExtractor.findActiveCueText(cues, 8999L))
        assertEquals("Quarto", SubtitleExtractor.findActiveCueText(cues, 9000L))
        assertEquals(null, SubtitleExtractor.findActiveCueText(cues, 9001L))
    }
}
