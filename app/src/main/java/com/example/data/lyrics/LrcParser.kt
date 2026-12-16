package com.example.data.lyrics

import com.example.domain.model.LrcLine

object LrcParser {

    fun parse(rawLrc: String?): List<LrcLine> = SyncedLyricsCodec.parse(rawLrc).map { line ->
        val transliteratedText = if (FrenchTransliterator.needsTransliteration(line.text)) {
            FrenchTransliterator.toFrenchLatin(line.text)
        } else {
            line.text
        }
        val transliteratedWords = if (line.words.any { FrenchTransliterator.needsTransliteration(it.text) }) {
            line.words.map { w ->
                val wt = if (FrenchTransliterator.needsTransliteration(w.text)) {
                    FrenchTransliterator.toFrenchLatin(w.text)
                } else w.text
                w.copy(text = wt)
            }
        } else line.words
        line.copy(text = transliteratedText, words = transliteratedWords)
    }

    fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        val target = positionMs + 100L
        if (lines.first().timestampMs > target) return -1
        var low = 0
        var high = lines.lastIndex
        var active = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= target) {
                active = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return active
    }
}
