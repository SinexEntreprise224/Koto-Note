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
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timestampMs <= positionMs + 100L) {
                active = i
            } else {
                break
            }
        }
        return active
    }
}
