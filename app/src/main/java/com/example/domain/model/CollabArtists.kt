package com.example.domain.model

import com.example.data.local.TrackEntity

/**
 * Découpe les crédits d'un morceau en artistes distincts (artiste principal d'abord).
 * Prudent : le champ `artist` n'est découpé que sur des marqueurs sans ambiguïté
 * (feat./ft./x/×/vs, « 、 », « / » entouré d'espaces) pour ne pas casser « Earth, Wind & Fire » ou « AC/DC ».
 * Les artistes supplémentaires viennent surtout de `featuredArtists`, déjà séparé par l'analyse V3.
 */
object CollabArtists {

    private val strongMarkers = Regex("""(?i)\s+(?:feat\.?|ft\.?|featuring|x|×|vs\.?)\s+|\s*、\s*|\s+/\s+""")
    private val featuredSplit = Regex("""(?i)\s*(?:,|;|&|、|\s+and\s+|\s+x\s+|\s+×\s+|\s+feat\.?\s+|\s+ft\.?\s+)\s*""")
    private val placeholders = setOf("unknown", "<unknown>", "unknown artist", "artiste inconnu", "various artists", "various", "va", "v.a.")

    fun participants(track: TrackEntity): List<String> {
        val main = track.artist.trim()
        if (main.isBlank()) return emptyList()
        val raw = strongMarkers.split(main) + featuredSplit.split(track.featuredArtists)
        val seen = LinkedHashMap<String, String>()
        raw.map { it.trim().trim('(', ')', '[', ']').trim() }
            .filter { it.isNotBlank() && it.lowercase() !in placeholders }
            .forEach { seen.putIfAbsent(it.lowercase(), it) }
        return seen.values.toList()
    }

    fun key(name: String): String = name.trim().lowercase()

    fun collabDisplayName(participants: List<String>): String = participants.joinToString(" & ")

    fun collabKey(participants: List<String>): String =
        "collab:" + participants.map { key(it) }.sorted().joinToString("|")
}
