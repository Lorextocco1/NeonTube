package com.example.subtitles

import org.json.JSONObject
import java.util.regex.Pattern

object SubtitleParser {

    fun parse(content: String?): List<SubtitleCue> {
        if (content.isNullOrBlank()) return emptyList()
        val trimmed = content.trim()
        val rawCues = when {
            trimmed.startsWith("WEBVTT") || trimmed.contains("-->") -> parseVtt(trimmed)
            trimmed.startsWith("{") && trimmed.contains("\"events\"") -> parseJson3(trimmed)
            trimmed.contains("<tt", ignoreCase = true) ||
                trimmed.contains("xmlns=\"http://www.w3.org/ns/ttml\"", ignoreCase = true) ||
                (trimmed.contains("<p ", ignoreCase = true) && trimmed.contains("begin=", ignoreCase = true)) ->
                parseTtml(trimmed)
            trimmed.contains("<p ", ignoreCase = true) ||
                trimmed.contains("<p\n", ignoreCase = true) ||
                trimmed.contains("<timedtext", ignoreCase = true) ->
                parseTimedTextFormat3(trimmed)
            trimmed.contains("<transcript", ignoreCase = true) ||
                trimmed.contains("<text", ignoreCase = true) ->
                parseXml(trimmed)
            else -> emptyList()
        }
        return normalizeCues(rawCues)
    }

    private fun parseJson3(json: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        try {
            val root = JSONObject(json)
            val events = root.optJSONArray("events") ?: return emptyList()
            for (i in 0 until events.length()) {
                val event = events.optJSONObject(i) ?: continue
                if (!event.has("tStartMs")) continue
                val startMs = event.optLong("tStartMs", -1L)
                if (startMs < 0L) continue
                val durMs = event.optLong("dDurationMs", 2500L).coerceAtLeast(400L)
                val endMs = startMs + durMs
                val segs = event.optJSONArray("segs") ?: continue
                val sb = StringBuilder()
                for (j in 0 until segs.length()) {
                    val seg = segs.optJSONObject(j) ?: continue
                    sb.append(seg.optString("utf8", ""))
                }
                val clean = cleanHtml(sb.toString())
                if (clean.isNotEmpty()) {
                    cues.add(SubtitleCue(startMs, endMs, clean))
                }
            }
        } catch (_: Exception) {
        }
        return cues
    }

    private fun parseTtml(xml: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val pPattern = Pattern.compile("<p\\b([^>]*)>(.*?)</p>", Pattern.DOTALL or Pattern.CASE_INSENSITIVE)
        val beginPattern = Pattern.compile("\\bbegin\\s*=\\s*\"([^\"]+)\"")
        val endPattern = Pattern.compile("\\bend\\s*=\\s*\"([^\"]+)\"")
        val durPattern = Pattern.compile("\\bdur\\s*=\\s*\"([^\"]+)\"")

        val matcher = pPattern.matcher(xml)
        while (matcher.find()) {
            try {
                val attrs = matcher.group(1) ?: continue
                val body = matcher.group(2) ?: continue

                val beginMatcher = beginPattern.matcher(attrs)
                if (!beginMatcher.find()) continue
                val startMs = parseTtmlTime(beginMatcher.group(1)) ?: continue

                val endMatcher = endPattern.matcher(attrs)
                val durMatcher = durPattern.matcher(attrs)
                val endMs = when {
                    endMatcher.find() -> parseTtmlTime(endMatcher.group(1)) ?: (startMs + 2500L)
                    durMatcher.find() -> startMs + (parseTtmlTime(durMatcher.group(1)) ?: 2500L)
                    else -> startMs + 2500L
                }

                val clean = cleanHtml(body)
                if (clean.isNotEmpty()) {
                    cues.add(SubtitleCue(startMs, endMs.coerceAtLeast(startMs + 400L), clean))
                }
            } catch (_: Exception) {
            }
        }
        return cues
    }

    private fun parseTtmlTime(raw: String?): Long? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (value.endsWith("ms", ignoreCase = true)) {
            return value.dropLast(2).toDoubleOrNull()?.toLong()
        }
        if (value.endsWith("s", ignoreCase = true)) {
            return value.dropLast(1).toDoubleOrNull()?.let { (it * 1000.0).toLong() }
        }
        val normalized = value.replace(',', '.')
        val parts = normalized.split(":")
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toDoubleOrNull() ?: return null
                ((h * 3600L + m * 60L) * 1000L) + (s * 1000.0).toLong()
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toDoubleOrNull() ?: return null
                (m * 60_000L) + (s * 1000.0).toLong()
            }
            1 -> {
                normalized.toDoubleOrNull()?.let { (it * 1000.0).toLong() }
            }
            else -> null
        }
    }

    private fun parseTimedTextFormat3(xml: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val pPattern = Pattern.compile("<p\\b([^>]*)>(.*?)</p>", Pattern.DOTALL or Pattern.CASE_INSENSITIVE)
        val tPattern = Pattern.compile("\\bt\\s*=\\s*\"([0-9]+)\"")
        val dPattern = Pattern.compile("\\bd\\s*=\\s*\"([0-9]+)\"")

        val matcher = pPattern.matcher(xml)
        while (matcher.find()) {
            try {
                val attrs = matcher.group(1) ?: continue
                val body = matcher.group(2) ?: continue
                val tMatcher = tPattern.matcher(attrs)
                if (!tMatcher.find()) continue
                val startMs = tMatcher.group(1)?.toLongOrNull() ?: continue
                val dMatcher = dPattern.matcher(attrs)
                val durMs = if (dMatcher.find()) {
                    dMatcher.group(1)?.toLongOrNull() ?: 2500L
                } else {
                    2500L
                }
                val endMs = startMs + durMs.coerceAtLeast(400L)
                val clean = cleanHtml(body)
                if (clean.isNotEmpty()) {
                    cues.add(SubtitleCue(startMs, endMs, clean))
                }
            } catch (_: Exception) {
            }
        }
        return cues
    }

    private fun parseXml(xml: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val pPattern = Pattern.compile("<text\\b([^>]*)>(.*?)</text>", Pattern.DOTALL or Pattern.CASE_INSENSITIVE)
        val startPattern = Pattern.compile("\\bstart\\s*=\\s*\"([0-9.]+)\"")
        val durPattern = Pattern.compile("\\bdur\\s*=\\s*\"([0-9.]+)\"")

        val matcher = pPattern.matcher(xml)
        while (matcher.find()) {
            try {
                val attrs = matcher.group(1) ?: continue
                val body = matcher.group(2) ?: continue
                val startMatcher = startPattern.matcher(attrs)
                if (!startMatcher.find()) continue
                val startSec = startMatcher.group(1)?.toDoubleOrNull() ?: continue
                val durMatcher = durPattern.matcher(attrs)
                val durSec = if (durMatcher.find()) {
                    durMatcher.group(1)?.toDoubleOrNull() ?: 2.5
                } else {
                    2.5
                }
                val startMs = (startSec * 1000.0).toLong()
                val endMs = startMs + (durSec * 1000.0).toLong().coerceAtLeast(400L)
                val clean = cleanHtml(body)
                if (clean.isNotEmpty()) {
                    cues.add(SubtitleCue(startMs, endMs, clean))
                }
            } catch (_: Exception) {
            }
        }
        return cues
    }

    private fun parseVtt(vtt: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val timePattern = Pattern.compile(
            "(?:([0-9]{1,2}):)?([0-9]{1,2}):([0-9]{2})[.,]([0-9]{1,3})\\s*-->\\s*(?:([0-9]{1,2}):)?([0-9]{1,2}):([0-9]{2})[.,]([0-9]{1,3})"
        )
        val lines = vtt.split(Regex("\r?\n"))
        var currentStart = -1L
        var currentEnd = -1L
        val currentLines = mutableListOf<String>()

        fun flushCurrent() {
            if (currentStart != -1L && currentLines.isNotEmpty()) {
                val joined = currentLines
                    .distinct()
                    .joinToString(" ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (joined.isNotEmpty()) {
                    cues.add(
                        SubtitleCue(
                            startMs = currentStart,
                            endMs = currentEnd.coerceAtLeast(currentStart + 400L),
                            text = joined
                        )
                    )
                }
            }
            currentStart = -1L
            currentEnd = -1L
            currentLines.clear()
        }

        for (line in lines) {
            val trimmedLine = line.trim()
            val matcher = timePattern.matcher(trimmedLine)
            if (matcher.find()) {
                flushCurrent()
                currentStart = parseTime(matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4))
                currentEnd = parseTime(matcher.group(5), matcher.group(6), matcher.group(7), matcher.group(8))
            } else if (trimmedLine.isEmpty()) {
                flushCurrent()
            } else if (currentStart != -1L) {
                if (!trimmedLine.matches(Regex("^[0-9]+$")) &&
                    !trimmedLine.startsWith("NOTE") &&
                    !trimmedLine.startsWith("STYLE") &&
                    !trimmedLine.startsWith("REGION")
                ) {
                    val cleanedLine = cleanHtml(trimmedLine)
                    if (cleanedLine.isNotEmpty()) {
                        currentLines.add(cleanedLine)
                    }
                }
            }
        }
        flushCurrent()
        return cues
    }

    private fun normalizeCues(raw: List<SubtitleCue>): List<SubtitleCue> {
        if (raw.isEmpty()) return emptyList()
        return raw.sortedWith(compareBy<SubtitleCue>({ it.startMs }, { it.endMs }))
    }

    private fun parseTime(hours: String?, minutes: String?, seconds: String?, millis: String?): Long {
        val h = hours?.toLongOrNull() ?: 0L
        val m = minutes?.toLongOrNull() ?: 0L
        val s = seconds?.toLongOrNull() ?: 0L
        val paddedMs = (millis ?: "0").padEnd(3, '0').take(3)
        val ms = paddedMs.toLongOrNull() ?: 0L
        return ((h * 3600L + m * 60L + s) * 1000L) + ms
    }

    private fun cleanHtml(text: String): String {
        val withBreaks = text
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " ")
            .replace("\n", " ")
        val stripped = withBreaks.replace(Regex("<[^>]+>"), "")
        val decoded = stripped
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&#10;", " ")
        return decodeNumericEntities(decoded)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun decodeNumericEntities(input: String): String {
        if (!input.contains("&#")) return input
        return Regex("&#(x?[0-9a-fA-F]+);").replace(input) { match ->
            val token = match.groupValues[1]
            val codePoint = if (token.startsWith("x", ignoreCase = true)) {
                token.drop(1).toIntOrNull(16)
            } else {
                token.toIntOrNull()
            }
            if (codePoint != null && codePoint in 32..0x10FFFF) {
                String(Character.toChars(codePoint))
            } else {
                ""
            }
        }
    }
}
