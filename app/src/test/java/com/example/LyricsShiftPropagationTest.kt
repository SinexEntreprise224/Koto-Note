package com.example

import com.example.data.lyrics.SyncedLyricsCodec
import com.example.domain.model.LrcLine
import com.example.domain.model.LrcWord
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsShiftPropagationTest {

    private fun lines() = listOf(
        LrcLine(1_000L, "a", endTimestampMs = 2_000L),
        LrcLine(3_000L, "b", endTimestampMs = 4_000L, words = listOf(LrcWord(3_000L, 3_500L, "b")), hasNativeWordTimings = true),
        LrcLine(5_000L, "c", endTimestampMs = 6_000L),
        LrcLine(7_000L, "d")
    )

    @Test
    fun laterLinesFollowTheSameOffset() {
        val out = SyncedLyricsCodec.shiftLinesAfter(lines(), afterIndex = 1, deltaMs = 500L)
        assertEquals(listOf(1_000L, 3_000L, 5_500L, 7_500L), out.map { it.timestampMs })
        assertEquals(6_500L, out[2].endTimestampMs)
    }

    @Test
    fun earlierLinesAreUntouchedAndWordsShift() {
        val out = SyncedLyricsCodec.shiftLinesAfter(lines(), afterIndex = 0, deltaMs = -200L)
        assertEquals(1_000L, out[0].timestampMs)
        assertEquals(2_800L, out[1].timestampMs)
        assertEquals(2_800L, out[1].words.first().startMs)
        assertEquals(3_300L, out[1].words.first().endMs)
    }

    @Test
    fun neverReordersEvenOnLargeNegativeShift() {
        val out = SyncedLyricsCodec.shiftLinesAfter(lines(), afterIndex = 1, deltaMs = -10_000L)
        assertEquals(listOf(1_000L, 3_000L, 3_000L, 3_000L), out.map { it.timestampMs })
    }

    @Test
    fun zeroDeltaOrLastLineIsNoOp() {
        val l = lines()
        assertEquals(l, SyncedLyricsCodec.shiftLinesAfter(l, 1, 0L))
        assertEquals(l, SyncedLyricsCodec.shiftLinesAfter(l, 3, 900L))
    }
}
