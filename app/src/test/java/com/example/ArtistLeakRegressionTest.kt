package com.example

import com.example.data.recognition.V3TrackParsingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Régressions observées sur la bibliothèque réelle : l'artiste ne doit jamais contenir le titre ni une œuvre. */
class ArtistLeakRegressionTest {
    private fun parse(name: String) = V3TrackParsingEngine.analyzeRaw(fileName = name, folderPath = "/storage/emulated/0/Download")

    @Test fun artistIsNotArtistDashTitle() {
        val r = parse("Alec_Benjamin_-_Let_Me_Down_Slowly__Lyrics_(256k).mp3")
        assertEquals("Alec Benjamin", r.artist)
        assertEquals("Let Me Down Slowly", r.title)
    }

    @Test fun lyricsAndOfficialNeverBecomeTitle() {
        assertEquals("Ordinary", parse("Alex_Warren_-_Ordinary__Official_Video_(256k).mp3").title)
        assertEquals("You Need To Know", parse("Alan_Walker_-_You_Need_To_Know___New_Song_2024__Official_Video_(256k).mp3").title)
        assertEquals("DRIP", parse("BABYMONSTER_-__DRIP__M_V(256k).mp3").title)
    }

    @Test fun animeNameIsNeverAnArtist() {
        val a = parse("Naruto_Shippuden_Opening_20___Kara_no_Kokoro__HD_(256k).mp3")
        assertNull(a.artist); assertEquals("Kara no Kokoro", a.title)
        val b = parse("My_Hero_Academia_Season_6_-_Opening_2___Bokurano(256k).mp3")
        assertNull(b.artist); assertEquals("Bokurano", b.title)
        val c = parse("Fairy_Tail_OP_23_-_power_of_the_dream___4K-24FPS___Creditless(256k).mp3")
        assertNull(c.artist); assertEquals("power of the dream", c.title)
    }

    @Test fun realArtistKeptInThemeSongsWithBy() {
        val r = parse("Kimetsu_no_Yaiba_Season_3_-_Opening_FULL__Kizuna_no_Kiseki__by_MAN_WITH_A_MISSION_x_milet__Lyrics_(256k).mp3")
        assertEquals("MAN WITH A MISSION", r.artist)
        assertEquals("Kizuna no Kiseki", r.title)
    }

    @Test fun edSheeranIsNotMistakenForEndingCue() {
        val r = parse("Ed Sheeran - Sapphire (Official Music Video) (1080p).m4a")
        assertEquals("Ed Sheeran", r.artist)
        assertEquals("Sapphire", r.title)
    }

    @Test fun telegramBotPrefixAndTitleDashSuffix() {
        assertEquals("RADWIMPS", parse("Zenzenzense - movie ver.   RADWIMPS.m4a").artist)
        assertEquals("完璧のペキ", parse("[@download_it_bot mp3] 完璧のペキ - Phonk.mp3").artist)
    }

    @Test fun quotedTitleWithTrailingSoundtrackArtist() {
        val r = parse("“Path”_KPop_Demon_Hunters__Soundtrack_from_the_Netflix_Film____Jokers(0).mp3")
        assertEquals("Path", r.title); assertEquals("Jokers", r.artist)
        val g = parse("“Golden”_Official_Lyric_Video___KPop_Demon_Hunters___Sony_Animation(0).mp3")
        assertEquals("Golden", g.title); assertNull(g.artist)
        val l = parse("“Love,_Maybe”_KPop_Demon_Hunters__Soundtrack_from_the_Netflix_Film____MeloMance(0).mp3")
        assertEquals("Love, Maybe", l.title); assertEquals("MeloMance", l.artist)
        assertEquals("Soda Pop", parse("_Soda_Pop__Official_Lyric_Video___KPop_Demon_Hunters___Sony_Animation(0).mp3").title)
    }

    @Test fun japaneseQuotesNeverEnterArtistOrTitle() {
        val a = parse("ロクデナシ「雨景色」__Rokudenashi_-_The_Shape_of_Rain【Official_Music_Video】(256k).mp3")
        assertEquals("The Shape of Rain", a.title)
        assertEquals(false, a.artist.orEmpty().any { it in "「」\"" })
        val b = parse("LiSA『ReawakeR__feat._Felix_of_Stray_Kids_』MUSiC_CLiP(256k).mp3")
        assertEquals("LiSA", b.artist); assertEquals("ReawakeR", b.title)
        val c = parse("「真夜中のドア〜stay_with_me」__松原みき_Official_Lyric_Video(256k).mp3")
        assertEquals("松原みき", c.artist); assertEquals("真夜中のドア〜stay with me", c.title)
        val d = parse("YOASOBI「夜に駆ける」_Official_Music_Video(256k).mp3")
        assertEquals("YOASOBI", d.artist); assertEquals("夜に駆ける", d.title)
    }

    @Test fun lyricsChannelWordsAreNotArtists() {
        val r = parse("Attack_on_Titan_Season_3_Ending_with_Lyrics__English_Sub_____Requiem_der_Morgenröte_(256k).mp3")
        assertEquals("Requiem der Morgenröte", r.title)
        assertNull(r.artist)
        assertEquals("", V3TrackParsingEngine.cleanArtistName("with Lyrics"))
        assertEquals("Temper City", V3TrackParsingEngine.cleanArtistName("Temper City Lyrics"))
        assertEquals("ロクデナシ", V3TrackParsingEngine.cleanArtistName("ロクデナシ\"雨景色\" Rokudenashi"))
    }

    @Test fun cueWordsAreNotEatenInsideOtherWords() {
        val a = parse("Dororo_OP_(Opening_1)_[1080p_60FPS](256k).mp3")
        assertEquals(false, a.title.contains("ening") && !a.title.contains("Opening"))
        val b = parse("「Creditless」SPY_x_FAMILY_ED___Ending_1「UHD_60FPS」(256k).mp3")
        assertEquals(false, b.title.contains("itless") && !b.title.contains("Creditless"))
        assertEquals(false, b.title.contains("Cr "))
    }

    @Test fun frenchApostropheAndTypographicDash() {
        assertEquals("Parle à ta tête", parse("Indila_-_Parle_à_ta_tête__Short_Version_(251).mp3").title.substringBefore(" Short"))
        val r = parse("Alan_Walker_‒_Darkside___[Bass_Boosted]__ft._Au_Ra___Tomine_Harket_(256k).mp3")
        assertEquals("Alan Walker", r.artist)
        assertEquals(true, r.title.startsWith("Darkside"))
    }

    @Test fun corruptedIdentityDetector() {
        assertEquals(true, V3TrackParsingEngine.looksCorruptedIdentity("with Lyrics", "Requiem"))
        assertEquals(true, V3TrackParsingEngine.looksCorruptedIdentity("Mother's Rosario [", "Courage"))
        assertEquals(true, V3TrackParsingEngine.looksCorruptedIdentity("Path", "from the Netflix Film Jokers"))
        assertEquals(false, V3TrackParsingEngine.looksCorruptedIdentity("Alan Walker", "Alone (Remix)"))
    }
}
