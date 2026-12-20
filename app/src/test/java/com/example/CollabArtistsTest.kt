package com.example

import com.example.data.local.TrackEntity
import com.example.data.local.featsOrParsed
import com.example.data.local.withLockedManualFields
import com.example.domain.model.CollabArtists
import com.example.domain.model.ManualLockField
import org.junit.Assert.assertEquals
import org.junit.Test

class CollabArtistsTest {

    private fun t(artist: String, feats: String = "") = TrackEntity(
        id = 1, contentUri = "content://t/1", filePath = "/a.mp3", fileName = "a.mp3", folderPath = "/",
        sizeBytes = 1, dateModifiedSec = 1, format = "MP3", mimeType = "audio/mpeg", bitrateKbps = 1,
        durationMs = 1, title = "x", artist = artist, featuredArtists = feats
    )

    @Test fun soloArtistIsOneParticipant() {
        assertEquals(listOf("Zaho"), CollabArtists.participants(t("Zaho")))
    }

    @Test fun featuredArtistsAreSeparateParticipants() {
        assertEquals(listOf("Zaho", "Soolking", "Dadju"), CollabArtists.participants(t("Zaho", "Soolking, Dadju")))
        assertEquals(listOf("YOASOBI", "Ayase", "Ikuta Lilas"), CollabArtists.participants(t("YOASOBI", "Ayase & Ikuta Lilas")))
    }

    @Test fun strongMarkersInArtistFieldSplit() {
        assertEquals(listOf("Zaho", "Soolking"), CollabArtists.participants(t("Zaho feat. Soolking")))
        assertEquals(listOf("A", "B"), CollabArtists.participants(t("A x B")))
    }

    @Test fun bandNamesWithAmpersandOrCommaAreNotSplit() {
        assertEquals(listOf("Earth, Wind & Fire"), CollabArtists.participants(t("Earth, Wind & Fire")))
        assertEquals(listOf("AC/DC"), CollabArtists.participants(t("AC/DC")))
    }

    @Test fun duplicatesAndPlaceholdersAreDropped() {
        assertEquals(listOf("Zaho"), CollabArtists.participants(t("Zaho", "zaho, Unknown")))
        assertEquals(emptyList<String>(), CollabArtists.participants(t("")))
    }

    @Test fun collabKeyIsOrderIndependent() {
        assertEquals(CollabArtists.collabKey(listOf("Zaho", "Soolking")), CollabArtists.collabKey(listOf("soolking", "ZAHO")))
    }

    @Test fun featuredLockPreventsRefillFromFilename() {
        val locked = t("Zaho").withLockedManualFields(ManualLockField.FEATURED)
        assertEquals("", locked.featsOrParsed("Soolking"))
        assertEquals("Soolking", t("Zaho").featsOrParsed("Soolking"))
    }
}
