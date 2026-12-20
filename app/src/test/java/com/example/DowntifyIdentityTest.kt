package com.example

import com.example.data.metadata.IsrcTagReader
import com.example.data.recognition.IdentityGate
import com.example.data.remote.ProviderGate
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class DowntifyIdentityTest {

    @get:Rule val tmp = TemporaryFolder()

    @After fun cleanup() {
        ProviderGate.reset()
        ProviderGate.clock = { System.currentTimeMillis() }
    }

    // ── Règles « sûr ou rien » ────────────────────────────────────────────────────────────────

    @Test fun songKeyFoldsFeatRemasterAndAccents() {
        assertEquals("beyonce|halo", IdentityGate.songKey("Beyoncé", "Halo"))
        assertEquals(IdentityGate.songKey("Drake", "Keep The Family Close"), IdentityGate.songKey("Drake feat. Jay", "Keep The Family Close (feat. X)"))
        assertEquals(IdentityGate.songKey("Queen", "Bohemian Rhapsody"), IdentityGate.songKey("Queen", "Bohemian Rhapsody - 2011 Remaster"))
        assertEquals("adele|hello", IdentityGate.songKey("Adele, Someone", "Hello"))
    }

    @Test fun liveAndRemixAreOtherSongs() {
        assertFalse(IdentityGate.songKey("Muse", "Hysteria") == IdentityGate.songKey("Muse", "Hysteria - Live"))
        assertFalse(IdentityGate.songKey("A", "B") == IdentityGate.songKey("A", "B (Remix)"))
    }

    @Test fun sameRecordingNeedsKeyAndThreeSeconds() {
        val c = IdentityGate.Candidate(listOf("Chisway"), "Voodoo", 191_000L)
        assertTrue(IdentityGate.isSameRecording("Chisway", "Voodoo", 190_000L, c))
        assertTrue(IdentityGate.isSameRecording("Chisway", "Voodoo", 193_900L, c))
        assertFalse("4 s d'écart : refusé", IdentityGate.isSameRecording("Chisway", "Voodoo", 195_500L, c))
        assertFalse(IdentityGate.isSameRecording("Autre", "Voodoo", 191_000L, c))
        assertTrue("durée inconnue ne bloque pas", IdentityGate.isSameRecording("Chisway", "Voodoo", 0L, c))
        assertFalse("sans artiste, pas de clé", IdentityGate.isSameRecording("", "Voodoo", 191_000L, c))
    }

    @Test fun isrcIsKeptOnlyWhenEveryMatchAgrees() {
        val a = IdentityGate.Candidate(listOf("A"), "T", isrc = "USA2P2676785")
        val b = IdentityGate.Candidate(listOf("A"), "T", isrc = "usa2p2676785")
        val other = IdentityGate.Candidate(listOf("A"), "T", isrc = "GBAYE0601498")
        assertEquals("USA2P2676785", IdentityGate.unanimousIsrc(listOf(a, b)))
        assertNull(IdentityGate.unanimousIsrc(listOf(a, other)))
        assertNull(IdentityGate.unanimousIsrc(listOf(IdentityGate.Candidate(listOf("A"), "T"))))
    }

    @Test fun isrcNormalization() {
        assertEquals("USCM51600061", IdentityGate.normalizeIsrc("US-CM5-16-00061"))
        assertEquals("USCM51600061", IdentityGate.normalizeIsrc(" uscm51600061 "))
        assertEquals("", IdentityGate.normalizeIsrc("not an isrc"))
        assertEquals("", IdentityGate.normalizeIsrc(null))
    }

    // ── Lecture de l'ISRC dans les tags ───────────────────────────────────────────────────────

    private fun id3(version: Int): File {
        val frame = ByteArrayOutputStream().apply {
            val text = byteArrayOf(0) + "USCM51600061".toByteArray(Charsets.ISO_8859_1)
            if (version == 2) {
                write("TRC".toByteArray()); write(byteArrayOf(0, 0, text.size.toByte()))
            } else {
                write("TSRC".toByteArray())
                write(byteArrayOf(0, 0, 0, text.size.toByte()))
                write(byteArrayOf(0, 0))
            }
            write(text)
        }.toByteArray()
        val padding = ByteArray(20)
        val body = frame + padding
        val header = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), version.toByte(), 0, 0,
            ((body.size shr 21) and 0x7F).toByte(), ((body.size shr 14) and 0x7F).toByte(),
            ((body.size shr 7) and 0x7F).toByte(), (body.size and 0x7F).toByte())
        return tmp.newFile("a$version.mp3").also { it.writeBytes(header + body + ByteArray(64)) }
    }

    @Test fun readsIsrcFromId3v22v23() {
        assertEquals("USCM51600061", IsrcTagReader.read(id3(3), "MP3"))
        assertEquals("USCM51600061", IsrcTagReader.read(id3(2), "mp3"))
    }

    @Test fun readsIsrcFromFlacVorbisComment() {
        fun le(n: Int) = byteArrayOf(n.toByte(), (n shr 8).toByte(), (n shr 16).toByte(), (n shr 24).toByte())
        val vendor = "koto".toByteArray()
        val comment = "ISRC=GBAYE0601498".toByteArray()
        val vc = le(vendor.size) + vendor + le(1) + le(comment.size) + comment
        val streamInfo = ByteArray(34)
        val bytes = "fLaC".toByteArray() +
            byteArrayOf(0, 0, 0, 34) + streamInfo +
            byteArrayOf((0x80 or 4).toByte(), 0, (vc.size shr 8).toByte(), vc.size.toByte()) + vc
        val f = tmp.newFile("a.flac").also { it.writeBytes(bytes) }
        assertEquals("GBAYE0601498", IsrcTagReader.read(f, "FLAC"))
    }

    private fun atom(type: String, payload: ByteArray): ByteArray {
        val size = 8 + payload.size
        return byteArrayOf((size shr 24).toByte(), (size shr 16).toByte(), (size shr 8).toByte(), size.toByte()) + type.toByteArray() + payload
    }

    @Test fun readsIsrcFromMp4FreeformAtom() {
        val mean = atom("mean", byteArrayOf(0, 0, 0, 0) + "com.apple.iTunes".toByteArray())
        val name = atom("name", byteArrayOf(0, 0, 0, 0) + "ISRC".toByteArray())
        val data = atom("data", byteArrayOf(0, 0, 0, 1, 0, 0, 0, 0) + "FRZ112300001".toByteArray())
        val ilst = atom("ilst", atom("----", mean + name + data))
        val meta = atom("meta", byteArrayOf(0, 0, 0, 0) + ilst)
        val moov = atom("moov", atom("udta", meta))
        val bytes = atom("ftyp", "M4A \u0000\u0000\u0000\u0000".toByteArray()) + atom("mdat", ByteArray(50)) + moov
        val f = tmp.newFile("a.m4a").also { it.writeBytes(bytes) }
        assertEquals("FRZ112300001", IsrcTagReader.read(f, "M4A"))
    }

    @Test fun unreadableOrUntaggedFilesHaveNoIsrc() {
        val junk = tmp.newFile("junk.mp3").also { it.writeBytes(ByteArray(300) { 7 }) }
        assertEquals("", IsrcTagReader.read(junk, "MP3"))
        assertEquals("", IsrcTagReader.read(File(tmp.root, "missing.mp3"), "MP3"))
        assertEquals("", IsrcTagReader.read(junk, "WAV"))
    }

    // ── Barrière de fournisseur : reprises, 404, coupe-circuit ────────────────────────────────

    private fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody(null)))

    @Test fun retriesTransientFailuresThenSucceeds() = runBlocking {
        var now = 0L
        ProviderGate.clock = { now }
        ProviderGate.pause = { now += it }
        var calls = 0
        val r = ProviderGate.call("t1", ProviderGate.Policy(minIntervalMs = 100)) {
            calls++
            if (calls < 3) throw http(503)
            "ok"
        }
        assertEquals("ok", r)
        assertEquals(3, calls)
    }

    @Test fun notFoundIsAnAnswerNotAFailure() = runBlocking {
        var now = 0L
        ProviderGate.clock = { now }
        ProviderGate.pause = { now += it }
        var calls = 0
        repeat(6) {
            assertNull(ProviderGate.call("t2", ProviderGate.Policy(minIntervalMs = 0, breakerThreshold = 2)) { calls++; throw http(404) })
        }
        assertEquals("pas de coupe-circuit sur des 404", 6, calls)
        assertFalse(ProviderGate.isOpen("t2"))
    }

    @Test fun breakerOpensAfterRepeatedFailuresThenCloses() = runBlocking {
        var now = 0L
        ProviderGate.clock = { now }
        ProviderGate.pause = { now += it }
        val policy = ProviderGate.Policy(minIntervalMs = 0, maxAttempts = 2, breakerThreshold = 2, breakerCooldownMs = 60_000)
        var calls = 0
        repeat(2) { ProviderGate.call("t3", policy) { calls++; throw IOException("down") } }
        assertTrue(ProviderGate.isOpen("t3"))
        val before = calls
        assertNull(ProviderGate.call("t3", policy) { calls++; "x" })
        assertEquals("source mise de côté : aucun appel", before, calls)
        now += 61_000
        assertEquals("back", ProviderGate.call("t3", policy) { "back" })
    }
}
