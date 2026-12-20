package com.example.data.lyrics

import com.example.data.local.TrackEntity
import com.example.domain.model.LrcLine
import com.example.domain.model.LrcWord
import com.example.domain.model.LyricsFormat
import java.util.Locale
import kotlin.math.max

/**
 * Codec complet pour les paroles synchronisées multi-formats :
 * LRC (standard & Enhanced <mm:ss.xx>), SRT, VTT, CSV, TXT horodaté, TTML.
 * Rejette strictement tout contenu textuel dépourvu de repères temporels valides.
 */
object SyncedLyricsCodec {

    private val lrcLineTagRegex = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val enhancedWordRegex = Regex("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>([^<\\r\\n]*)")
    private val srtTimeLineRegex = Regex(
        "(\\d{1,2}:\\d{2}:\\d{2}[.,]\\d{1,3}|\\d{1,2}:\\d{2}[.,]\\d{1,3})\\s*-->\\s*(\\d{1,2}:\\d{2}:\\d{2}[.,]\\d{1,3}|\\d{1,2}:\\d{2}[.,]\\d{1,3})"
    )
    private val ttmlSpanRegex = Regex(
        "<p\\b([^>]*)>(.*?)</p>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val ttmlInnerSpanRegex = Regex(
        "<span\\b([^>]*)>(.*?)</span>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val attrBeginRegex = Regex("begin\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val attrEndRegex = Regex("end\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val attrDurRegex = Regex("dur\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val txtTimestampPrefixRegex = Regex("^\\s*(?:\\[?(\\d{1,2}:\\d{2}(?::\\d{2})?(?:[.,:]\\d{1,3})?)]?)\\s*[-|]?\\s*(.+)$")

    private val metaRegex = Regex("^\\[(ti|ar|al|au|by|offset|length|re|ve|la):.*]$", RegexOption.IGNORE_CASE)
    private val htmlTagRegex = Regex("<[^>]+>")

    private val validationCacheLock = Any()
    private val validationCache = object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 1024
    }

    fun hasValidSyncedTimecodes(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        synchronized(validationCacheLock) {
            validationCache[raw]?.let { return it }
        }
        val result = computeHasValidSyncedTimecodes(raw)
        synchronized(validationCacheLock) {
            validationCache[raw] = result
        }
        return result
    }

    private fun computeHasValidSyncedTimecodes(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        // Fast path for canonical LRC stored in Room (avoids full line splitting/sorting/LrcWord allocations)
        if (!trimmed.contains("<tt", ignoreCase = true) &&
            !trimmed.startsWith("WEBVTT", ignoreCase = true) &&
            !srtTimeLineRegex.containsMatchIn(trimmed)
        ) {
            var idx = 0
            val len = trimmed.length
            var hasLrcTag = false
            while (idx < len) {
                val nl = trimmed.indexOf('\n', idx).let { if (it < 0) len else it }
                val line = trimmed.substring(idx, nl).trim()
                idx = nl + 1
                if (line.isEmpty()) continue
                if (metaRegex.matches(line)) continue
                val lastMatch = lrcLineTagRegex.findAll(line).lastOrNull()
                if (lastMatch != null) {
                    hasLrcTag = true
                    val body = line.substring(lastMatch.range.last + 1)
                        .replace(enhancedWordRegex, "$4")
                        .replace(htmlTagRegex, "")
                        .trim()
                    if (body.isNotEmpty()) return true
                }
            }
            if (hasLrcTag) return false
        }
        val parsed = parse(trimmed)
        return parsed.isNotEmpty() && parsed.any { it.text.isNotBlank() }
    }

    fun parseSynced(raw: String?): List<LrcLine> = parse(raw)

    fun parse(raw: String?): List<LrcLine> {
        if (raw.isNullOrBlank()) return emptyList()
        val trimmed = raw.trim()

        val rawLines = when {
            trimmed.contains("<tt", ignoreCase = true) || ttmlSpanRegex.containsMatchIn(trimmed) ->
                parseTtml(trimmed)
            trimmed.startsWith("WEBVTT", ignoreCase = true) || srtTimeLineRegex.containsMatchIn(trimmed) ->
                parseSrtOrVtt(trimmed)
            looksLikeCsv(trimmed) ->
                parseCsv(trimmed)
            lrcLineTagRegex.containsMatchIn(trimmed) ->
                parseLrc(trimmed)
            else ->
                parseTimestampedTxt(trimmed)
        }.filter { it.text.isNotBlank() }
            .sortedBy { it.timestampMs }

        if (rawLines.isEmpty()) return emptyList()
        return finalizeEndTimesAndWords(rawLines)
    }

    fun importAndNormalizeToLrc(raw: String?): Result<String> {
        if (raw.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Le fichier de paroles est vide."))
        }
        val lines = parse(raw)
        if (lines.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Paroles non synchronisées refusées : aucun repère temporel valide trouvé.")
            )
        }
        return Result.success(toCanonicalLrc(lines))
    }

    /**
     * Décale de [deltaMs] toutes les lignes situées après [afterIndex] (mots et fins comprises).
     * Une ligne n'est jamais ramenée avant la ligne précédente, ce qui préserve l'ordre.
     */
    fun shiftLinesAfter(lines: List<LrcLine>, afterIndex: Int, deltaMs: Long): List<LrcLine> {
        if (deltaMs == 0L || afterIndex >= lines.lastIndex) return lines
        val out = lines.toMutableList()
        var floor = out[afterIndex].timestampMs
        for (i in afterIndex + 1..out.lastIndex) {
            val l = out[i]
            val newTs = maxOf(l.timestampMs + deltaMs, floor, 0L)
            val applied = newTs - l.timestampMs
            out[i] = l.copy(
                timestampMs = newTs,
                endTimestampMs = l.endTimestampMs?.let { maxOf(it + applied, newTs + 120L) },
                words = l.words.map { w ->
                    val s = (w.startMs + applied).coerceAtLeast(0L)
                    w.copy(startMs = s, endMs = (w.endMs + applied).coerceAtLeast(s + 60L))
                }
            )
            floor = newTs
        }
        return out
    }

    fun toCanonicalLrc(lines: List<LrcLine>): String = buildString {
        lines.sortedBy { it.timestampMs }.forEach { line ->
            val hasNativeWords = line.hasNativeWordTimings && line.words.size > 1
            if (hasNativeWords) {
                append('[').append(formatLrcClock(line.timestampMs)).append(']')
                line.words.forEachIndexed { index, w ->
                    append('<').append(formatLrcClock(w.startMs)).append('>')
                    append(w.text)
                    if (index < line.words.lastIndex) append(' ')
                }
                append('\n')
            } else {
                append('[').append(formatLrcClock(line.timestampMs)).append(']').append(line.text).append('\n')
            }
        }
    }.trimEnd()

    fun export(lines: List<LrcLine>, track: TrackEntity, format: LyricsFormat): String {
        val sorted = finalizeEndTimesAndWords(lines.sortedBy { it.timestampMs })
        return when (format) {
            LyricsFormat.LRC -> buildString {
                if (track.title.isNotBlank()) appendLine("[ti:${track.title}]")
                if (track.artist.isNotBlank()) appendLine("[ar:${track.artist}]")
                if (track.durationMs > 0L) {
                    val s = track.durationMs / 1000L
                    appendLine(String.format(Locale.US, "[length:%02d:%02d]", s / 60L, s % 60L))
                }
                append(toCanonicalLrc(sorted))
            }.trimEnd()

            LyricsFormat.SRT -> buildString {
                sorted.forEachIndexed { idx, line ->
                    val endMs = line.endTimestampMs ?: (line.timestampMs + 3_500L)
                    appendLine(idx + 1)
                    appendLine("${formatSrtClock(line.timestampMs, ',')} --> ${formatSrtClock(endMs, ',')}")
                    appendLine(line.text)
                    appendLine()
                }
            }.trimEnd()

            LyricsFormat.VTT -> buildString {
                appendLine("WEBVTT")
                appendLine()
                sorted.forEach { line ->
                    val endMs = line.endTimestampMs ?: (line.timestampMs + 3_500L)
                    appendLine("${formatSrtClock(line.timestampMs, '.')} --> ${formatSrtClock(endMs, '.')}")
                    appendLine(line.text)
                    appendLine()
                }
            }.trimEnd()

            LyricsFormat.CSV -> buildString {
                appendLine("start_ms,end_ms,start_tc,text")
                sorted.forEach { line ->
                    val endMs = line.endTimestampMs ?: (line.timestampMs + 3_500L)
                    val escaped = line.text.replace("\"", "\"\"")
                    appendLine("${line.timestampMs},$endMs,\"${formatLrcClock(line.timestampMs)}\",\"$escaped\"")
                }
            }.trimEnd()

            LyricsFormat.TXT -> buildString {
                sorted.forEach { line ->
                    appendLine("[${formatLrcClock(line.timestampMs)}] ${line.text}")
                }
            }.trimEnd()

            LyricsFormat.TTML -> buildString {
                appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
                appendLine("""<tt xmlns="http://www.w3.org/ns/ttml" xml:lang="und">""")
                appendLine("  <body>")
                appendLine("    <div>")
                sorted.forEach { line ->
                    val endMs = line.endTimestampMs ?: (line.timestampMs + 3_500L)
                    val b = formatSrtClock(line.timestampMs, '.')
                    val e = formatSrtClock(endMs, '.')
                    if (line.hasNativeWordTimings && line.words.size > 1) {
                        append("      <p begin=\"$b\" end=\"$e\">")
                        line.words.forEachIndexed { i, w ->
                            val wb = formatSrtClock(w.startMs, '.')
                            val we = formatSrtClock(w.endMs, '.')
                            append("<span begin=\"$wb\" end=\"$we\">${escapeXml(w.text)}</span>")
                            if (i < line.words.lastIndex) append(" ")
                        }
                        appendLine("</p>")
                    } else {
                        appendLine("      <p begin=\"$b\" end=\"$e\">${escapeXml(line.text)}</p>")
                    }
                }
                appendLine("    </div>")
                appendLine("  </body>")
                append("</tt>")
            }
        }
    }

    private fun parseLrc(raw: String): List<LrcLine> {
        val metaRegex = Regex("^\\[(ti|ar|al|au|by|offset|length|re|ve|la):.*]$", RegexOption.IGNORE_CASE)
        val out = mutableListOf<LrcLine>()
        var offsetMs = 0L

        raw.lineSequence().forEach { line ->
            val t = line.trim()
            if (t.isEmpty()) return@forEach
            if (t.startsWith("[offset:", ignoreCase = true) && t.endsWith("]")) {
                offsetMs = t.substringAfter(':').substringBefore(']').trim().toLongOrNull() ?: 0L
                return@forEach
            }
            if (metaRegex.matches(t)) return@forEach

            val matches = lrcLineTagRegex.findAll(t).toList()
            if (matches.isEmpty()) return@forEach
            val body = t.substring(matches.last().range.last + 1).trim()
            if (body.isBlank()) return@forEach

            val inlineMatches = enhancedWordRegex.findAll(body).toList()
            val cleanText: String
            val words: List<LrcWord>
            if (inlineMatches.isNotEmpty()) {
                val parsedWords = mutableListOf<LrcWord>()
                val sb = StringBuilder()
                inlineMatches.forEachIndexed { idx, wm ->
                    val wStart = (parseLrcGroups(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3]) - offsetMs).coerceAtLeast(0L)
                    val tokenText = wm.groupValues[4].trim()
                    if (tokenText.isNotEmpty()) {
                        if (sb.isNotEmpty()) sb.append(' ')
                        sb.append(tokenText)
                        val nextStart = inlineMatches.getOrNull(idx + 1)?.let { next ->
                            (parseLrcGroups(next.groupValues[1], next.groupValues[2], next.groupValues[3]) - offsetMs).coerceAtLeast(wStart + 80L)
                        } ?: (wStart + max(250L, tokenText.length * 65L))
                        parsedWords += LrcWord(startMs = wStart, endMs = nextStart, text = tokenText)
                    }
                }
                cleanText = sb.toString().trim()
                words = parsedWords
            } else {
                cleanText = body.replace(Regex("<[^>]+>"), "").trim()
                words = emptyList()
            }

            if (cleanText.isNotBlank()) {
                matches.forEach { m ->
                    val ts = (parseLrcGroups(m.groupValues[1], m.groupValues[2], m.groupValues[3]) - offsetMs).coerceAtLeast(0L)
                    out += LrcLine(
                        timestampMs = ts,
                        text = cleanText,
                        words = words,
                        hasNativeWordTimings = inlineMatches.isNotEmpty() && words.isNotEmpty()
                    )
                }
            }
        }
        return out
    }

    private fun parseSrtOrVtt(raw: String): List<LrcLine> {
        val out = mutableListOf<LrcLine>()
        val lines = raw.replace("\r\n", "\n").split('\n')
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            val m = srtTimeLineRegex.find(line)
            if (m != null) {
                val startMs = parseFlexibleClockMs(m.groupValues[1]) ?: 0L
                val endMs = parseFlexibleClockMs(m.groupValues[2])
                val textLines = mutableListOf<String>()
                i++
                while (i < lines.size && lines[i].isNotBlank()) {
                    val clean = lines[i]
                        .replace(Regex("<[^>]+>"), "")
                        .trim()
                    if (clean.isNotEmpty()) textLines += clean
                    i++
                }
                val combined = textLines.joinToString(" ").trim()
                if (combined.isNotEmpty()) {
                    out += LrcLine(
                        timestampMs = startMs,
                        text = combined,
                        endTimestampMs = endMs?.takeIf { it > startMs }
                    )
                }
            }
            i++
        }
        return out
    }

    private fun parseCsv(raw: String): List<LrcLine> {
        val out = mutableListOf<LrcLine>()
        raw.replace("\r\n", "\n").lineSequence().forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachIndexed
            val cols = parseCsvRow(trimmed)
            if (cols.size < 2) return@forEachIndexed
            if (idx == 0 && cols[0].lowercase().contains("start")) return@forEachIndexed

            val startMs = cols[0].toLongOrNull() ?: parseFlexibleClockMs(cols[0])
            if (startMs == null) return@forEachIndexed

            var endMs: Long? = null
            var text = ""
            when {
                cols.size >= 4 -> {
                    endMs = cols[1].toLongOrNull() ?: parseFlexibleClockMs(cols[1])
                    text = cols.last().trim()
                }
                cols.size == 3 -> {
                    val col1AsTime = cols[1].toLongOrNull() ?: parseFlexibleClockMs(cols[1])
                    if (col1AsTime != null && col1AsTime > startMs) {
                        endMs = col1AsTime
                        text = cols[2].trim()
                    } else {
                        text = cols[2].trim().ifEmpty { cols[1].trim() }
                    }
                }
                else -> text = cols[1].trim()
            }
            if (text.isNotBlank()) {
                out += LrcLine(timestampMs = startMs, text = text, endTimestampMs = endMs)
            }
        }
        return out
    }

    private fun parseTtml(raw: String): List<LrcLine> {
        val out = mutableListOf<LrcLine>()
        ttmlSpanRegex.findAll(raw).forEach { match ->
            val attrs = match.groupValues[1]
            val body = match.groupValues[2]
            val beginStr = attrBeginRegex.find(attrs)?.groupValues?.getOrNull(1) ?: return@forEach
            val startMs = parseFlexibleClockMs(beginStr) ?: return@forEach
            val endStr = attrEndRegex.find(attrs)?.groupValues?.getOrNull(1)
            val durStr = attrDurRegex.find(attrs)?.groupValues?.getOrNull(1)
            val endMs = endStr?.let(::parseFlexibleClockMs)
                ?: durStr?.let(::parseFlexibleClockMs)?.let { startMs + it }

            val words = mutableListOf<LrcWord>()
            val wordSpans = ttmlInnerSpanRegex.findAll(body).toList()
            if (wordSpans.isNotEmpty()) {
                wordSpans.forEach { sp ->
                    val spAttrs = sp.groupValues[1]
                    val spText = unescapeXml(sp.groupValues[2].replace(Regex("<[^>]+>"), "")).trim()
                    if (spText.isNotEmpty()) {
                        val wb = attrBeginRegex.find(spAttrs)?.groupValues?.getOrNull(1)?.let(::parseFlexibleClockMs) ?: startMs
                        val we = attrEndRegex.find(spAttrs)?.groupValues?.getOrNull(1)?.let(::parseFlexibleClockMs)
                            ?: (wb + max(200L, spText.length * 60L))
                        words += LrcWord(startMs = wb, endMs = max(wb + 60L, we), text = spText)
                    }
                }
            }
            val cleanText = if (words.isNotEmpty()) {
                words.joinToString(" ") { it.text }
            } else {
                unescapeXml(body.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim())
            }
            if (cleanText.isNotBlank()) {
                out += LrcLine(
                    timestampMs = startMs,
                    text = cleanText,
                    endTimestampMs = endMs?.takeIf { it > startMs },
                    words = words,
                    hasNativeWordTimings = words.size > 1
                )
            }
        }
        return out
    }

    private fun parseTimestampedTxt(raw: String): List<LrcLine> {
        val out = mutableListOf<LrcLine>()
        raw.lineSequence().forEach { rawLine ->
            val m = txtTimestampPrefixRegex.matchEntire(rawLine.trim()) ?: return@forEach
            val ts = parseFlexibleClockMs(m.groupValues[1]) ?: return@forEach
            val body = m.groupValues[2].trim()
            if (body.isNotBlank()) {
                out += LrcLine(timestampMs = ts, text = body)
            }
        }
        return out
    }

    private fun finalizeEndTimesAndWords(sorted: List<LrcLine>): List<LrcLine> {
        return sorted.mapIndexed { idx, line ->
            val nextTs = sorted.getOrNull(idx + 1)?.timestampMs
            val defaultDur = max(1_400L, minOf(5_500L, line.text.length * 75L))
            val computedEnd = when {
                line.endTimestampMs != null && line.endTimestampMs > line.timestampMs ->
                    if (nextTs != null && nextTs > line.timestampMs) minOf(line.endTimestampMs, nextTs) else line.endTimestampMs
                nextTs != null && nextTs > line.timestampMs ->
                    minOf(nextTs, line.timestampMs + max(defaultDur, minOf(6_500L, nextTs - line.timestampMs)))
                else -> line.timestampMs + defaultDur
            }.coerceAtLeast(line.timestampMs + 400L)

            val finalWords = if (line.words.isNotEmpty()) {
                line.words.mapIndexed { wIdx, w ->
                    val nextWStart = line.words.getOrNull(wIdx + 1)?.startMs ?: computedEnd
                    w.copy(endMs = max(w.startMs + 60L, minOf(w.endMs, nextWStart)))
                }
            } else {
                interpolateWordsForLine(line.text, line.timestampMs, computedEnd)
            }
            line.copy(endTimestampMs = computedEnd, words = finalWords)
        }
    }

    fun interpolateWordsForLine(text: String, lineStartMs: Long, lineEndMs: Long): List<LrcWord> {
        val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val span = (lineEndMs - lineStartMs).coerceAtLeast(tokens.size * 120L)
        val totalWeight = tokens.sumOf { max(1, it.count { ch -> ch.isLetterOrDigit() }) }.coerceAtLeast(tokens.size)
        var cursor = lineStartMs
        return tokens.mapIndexed { idx, token ->
            val w = max(1, token.count { ch -> ch.isLetterOrDigit() })
            val dur = if (idx == tokens.lastIndex) {
                (lineStartMs + span - cursor).coerceAtLeast(80L)
            } else {
                ((span * w) / totalWeight).coerceAtLeast(80L)
            }
            val start = cursor
            val end = start + dur
            cursor = end
            LrcWord(startMs = start, endMs = end, text = token)
        }
    }

    private fun hasExplicitDistinctWordTimings(line: LrcLine): Boolean {
        if (line.words.size <= 1) return false
        return line.words.first().startMs != line.timestampMs || line.words.zipWithNext().any { (a, b) -> b.startMs > a.startMs }
    }

    private fun parseLrcGroups(minStr: String, secStr: String, fracStr: String): Long {
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val ms = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return (min * 60_000L) + (sec * 1_000L) + ms
    }

    private fun parseFlexibleClockMs(raw: String): Long? {
        val clean = raw.trim().removeSuffix("s")
        if (raw.trim().endsWith("s", ignoreCase = true) && !clean.contains(":")) {
            val secDouble = clean.toDoubleOrNull() ?: return null
            return (secDouble * 1000.0).toLong().coerceAtLeast(0L)
        }
        val parts = clean.split(':')
        return when (parts.size) {
            2 -> {
                val min = parts[0].toLongOrNull() ?: return null
                val secParts = parts[1].split('.', ',')
                val sec = secParts[0].toLongOrNull() ?: return null
                val ms = parseFractionMs(secParts.getOrNull(1))
                (min * 60_000L) + (sec * 1_000L) + ms
            }
            3 -> {
                val hrs = parts[0].toLongOrNull() ?: return null
                val min = parts[1].toLongOrNull() ?: return null
                val secParts = parts[2].split('.', ',')
                val sec = secParts[0].toLongOrNull() ?: return null
                val ms = parseFractionMs(secParts.getOrNull(1))
                (hrs * 3_600_000L) + (min * 60_000L) + (sec * 1_000L) + ms
            }
            4 -> {
                val min = parts[0].toLongOrNull() ?: return null
                val sec = parts[1].toLongOrNull() ?: return null
                val ms = parseFractionMs(parts[2])
                (min * 60_000L) + (sec * 1_000L) + ms
            }
            else -> null
        }
    }

    private fun parseFractionMs(frac: String?): Long {
        if (frac.isNullOrBlank()) return 0L
        return when (frac.length) {
            1 -> (frac.toLongOrNull() ?: 0L) * 100L
            2 -> (frac.toLongOrNull() ?: 0L) * 10L
            else -> frac.take(3).toLongOrNull() ?: 0L
        }
    }

    private fun formatLrcClock(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1000L
        val min = totalSec / 60L
        val sec = totalSec % 60L
        val centi = (safe % 1000L) / 10L
        return String.format(Locale.US, "%02d:%02d.%02d", min, sec, centi)
    }

    private fun formatSrtClock(ms: Long, decimalSep: Char): String {
        val safe = ms.coerceAtLeast(0L)
        val hrs = safe / 3_600_000L
        val min = (safe % 3_600_000L) / 60_000L
        val sec = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d", hrs, min, sec, decimalSep, millis)
    }

    private fun looksLikeCsv(raw: String): Boolean {
        val firstLine = raw.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: return false
        return firstLine.lowercase().startsWith("start") && firstLine.contains(',') ||
            Regex("^\\d+,\\d+,").containsMatchIn(firstLine)
    }

    private fun parseCsvRow(row: String): List<String> {
        val cols = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < row.length) {
            val ch = row[i]
            when {
                ch == '"' && inQuotes && row.getOrNull(i + 1) == '"' -> {
                    sb.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    cols += sb.toString()
                    sb.clear()
                }
                else -> sb.append(ch)
            }
            i++
        }
        cols += sb.toString()
        return cols
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun unescapeXml(s: String): String = s
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
}
