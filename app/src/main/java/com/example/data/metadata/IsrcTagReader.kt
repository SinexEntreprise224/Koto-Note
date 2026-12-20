package com.example.data.metadata

import com.example.data.recognition.IdentityGate
import java.io.File
import java.io.RandomAccessFile

/**
 * Lit l'ISRC écrit dans les tags d'un fichier audio, comme Downtify (metadata/isrc.py) :
 * `TSRC` en MP3 (ID3v2), `ISRC` en FLAC, atome iTunes `ISRC` en M4A.
 * Retourne "" sans ISRC valide, sans jamais lever d'erreur : un fichier illisible n'a simplement pas d'ISRC.
 */
object IsrcTagReader {

    fun read(file: File, format: String): String {
        if (!file.isFile || !file.canRead()) return ""
        return runCatching {
            when (format.trim().lowercase()) {
                "mp3" -> readId3(file)
                "flac" -> readFlac(file)
                "m4a", "mp4", "aac", "alac" -> readMp4(file)
                else -> ""
            }
        }.getOrDefault("").let(IdentityGate::normalizeIsrc)
    }

    // ── MP3 : ID3v2 (2.2, 2.3, 2.4) ───────────────────────────────────────────────────────────

    private fun readId3(file: File): String = RandomAccessFile(file, "r").use { raf ->
        val head = ByteArray(10)
        if (raf.read(head) < 10 || head[0] != 'I'.code.toByte() || head[1] != 'D'.code.toByte() || head[2] != '3'.code.toByte()) return ""
        val major = head[3].toInt()
        val flags = head[5].toInt()
        val tagSize = syncsafe(head, 6)
        if (tagSize <= 0 || tagSize > 16 * 1024 * 1024) return ""
        val body = ByteArray(tagSize)
        raf.readFully(body)
        var pos = 0
        if (flags and 0x40 != 0 && major >= 3 && body.size >= 4) {
            val ext = if (major == 4) syncsafe(body, 0) else readInt(body, 0) + 4
            pos = ext.coerceIn(0, body.size)
        }
        val idLen = if (major == 2) 3 else 4
        val headerLen = if (major == 2) 6 else 10
        val wanted = if (major == 2) "TRC" else "TSRC"
        while (pos + headerLen <= body.size) {
            if (body[pos].toInt() == 0) break
            val id = String(body, pos, idLen, Charsets.ISO_8859_1)
            val size = when (major) {
                2 -> ((body[pos + 3].toInt() and 0xFF) shl 16) or ((body[pos + 4].toInt() and 0xFF) shl 8) or (body[pos + 5].toInt() and 0xFF)
                4 -> syncsafe(body, pos + 4)
                else -> readInt(body, pos + 4)
            }
            val start = pos + headerLen
            if (size < 0 || start + size > body.size) break
            if (id == wanted && size >= 2) return decodeText(body, start, size)
            pos = start + size
        }
        ""
    }

    private fun decodeText(b: ByteArray, start: Int, size: Int): String {
        val enc = b[start].toInt()
        val charset = when (enc) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(b, start + 1, size - 1, charset).trim('\u0000', ' ', '﻿').substringBefore('\u0000')
    }

    private fun syncsafe(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or (b[off + 3].toInt() and 0x7F)

    private fun readInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or (b[off + 3].toInt() and 0xFF)

    // ── FLAC : bloc VORBIS_COMMENT ────────────────────────────────────────────────────────────

    private fun readFlac(file: File): String = RandomAccessFile(file, "r").use { raf ->
        val magic = ByteArray(4)
        if (raf.read(magic) < 4 || String(magic, Charsets.ISO_8859_1) != "fLaC") return ""
        while (true) {
            val h = raf.read()
            if (h < 0) return ""
            val last = h and 0x80 != 0
            val type = h and 0x7F
            val len = (raf.read() shl 16) or (raf.read() shl 8) or raf.read()
            if (type == 4) {
                if (len <= 0 || len > 8 * 1024 * 1024) return ""
                val block = ByteArray(len)
                raf.readFully(block)
                return vorbisIsrc(block)
            }
            raf.seek(raf.filePointer + len)
            if (last) return ""
        }
        @Suppress("UNREACHABLE_CODE") ""
    }

    private fun le32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun vorbisIsrc(b: ByteArray): String {
        var pos = 0
        if (b.size < 8) return ""
        pos += 4 + le32(b, 0)
        if (pos + 4 > b.size) return ""
        val count = le32(b, pos)
        pos += 4
        repeat(count) {
            if (pos + 4 > b.size) return ""
            val n = le32(b, pos)
            pos += 4
            if (n < 0 || pos + n > b.size) return ""
            val entry = String(b, pos, n, Charsets.UTF_8)
            pos += n
            val eq = entry.indexOf('=')
            if (eq > 0 && entry.substring(0, eq).equals("ISRC", ignoreCase = true)) return entry.substring(eq + 1)
        }
        return ""
    }

    // ── M4A : moov/udta/meta/ilst/----  (mean=com.apple.iTunes, name=ISRC) ───────────────────

    private fun readMp4(file: File): String = RandomAccessFile(file, "r").use { raf ->
        findIsrcAtoms(raf, 0L, raf.length(), listOf("moov", "udta", "meta", "ilst"))
    }

    private fun findIsrcAtoms(raf: RandomAccessFile, start: Long, end: Long, path: List<String>): String {
        var pos = start
        while (pos + 8 <= end) {
            raf.seek(pos)
            val sizeRaw = raf.readInt().toLong() and 0xFFFFFFFFL
            val typeBytes = ByteArray(4)
            raf.readFully(typeBytes)
            val type = String(typeBytes, Charsets.ISO_8859_1)
            var header = 8L
            var size = sizeRaw
            if (sizeRaw == 1L) {
                size = raf.readLong()
                header = 16L
            } else if (sizeRaw == 0L) {
                size = end - pos
            }
            if (size < header || pos + size > end) return ""
            if (path.isNotEmpty() && type == path.first()) {
                val inner = if (type == "meta") pos + header + 4 else pos + header
                val found = findIsrcAtoms(raf, inner, pos + size, path.drop(1))
                if (found.isNotEmpty()) return found
            } else if (path.isEmpty() && type == "----") {
                val found = freeformIsrc(raf, pos + header, pos + size)
                if (found.isNotEmpty()) return found
            }
            pos += size
        }
        return ""
    }

    private fun freeformIsrc(raf: RandomAccessFile, start: Long, end: Long): String {
        var pos = start
        var name = ""
        var value = ""
        while (pos + 8 <= end) {
            raf.seek(pos)
            val size = (raf.readInt().toLong() and 0xFFFFFFFFL)
            val typeBytes = ByteArray(4)
            raf.readFully(typeBytes)
            val type = String(typeBytes, Charsets.ISO_8859_1)
            if (size < 8 || pos + size > end) break
            val payloadLen = (size - 8).toInt()
            if (payloadLen in 0..4096) {
                val payload = ByteArray(payloadLen)
                raf.readFully(payload)
                when (type) {
                    "name" -> if (payloadLen > 4) name = String(payload, 4, payloadLen - 4, Charsets.UTF_8)
                    "data" -> if (payloadLen > 8) value = String(payload, 8, payloadLen - 8, Charsets.UTF_8)
                }
            }
            pos += size
        }
        return if (name.equals("ISRC", ignoreCase = true)) value else ""
    }
}
