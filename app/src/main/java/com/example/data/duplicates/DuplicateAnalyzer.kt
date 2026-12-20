package com.example.data.duplicates

import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.NameSimilarity
import com.example.domain.model.ProbableEntityDuplicate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object DuplicateAnalyzer {

    fun canonicalPairKey(kind: String, left: String, right: String): String {
        val a = left.trim().lowercase().ifBlank { NameSimilarity.normalize(left) }
        val b = right.trim().lowercase().ifBlank { NameSimilarity.normalize(right) }
        val sorted = listOf(a, b).sorted()
        return "$kind:${sorted[0]}||${sorted[1]}"
    }

    private data class PreparedArtist(
        val group: ArtistPlaylistGroup,
        val normalizedName: String,
        val works: Set<String>
    )

    fun findProbableArtistDuplicates(
        artists: List<ArtistPlaylistGroup>,
        dismissedPairKeys: Set<String>
    ): List<ProbableEntityDuplicate> {
        if (artists.size < 2) return emptyList()
        val results = mutableListOf<ProbableEntityDuplicate>()
        val prepared = artists
            .filter { it.artistName.isNotBlank() }
            .distinctBy { it.artistName.trim().lowercase() }
            .map { group ->
                PreparedArtist(
                    group = group,
                    normalizedName = NameSimilarity.normalize(group.artistName),
                    works = group.tracks.mapNotNull { (it.animeTitle ?: it.ostWorkTitle)?.trim()?.lowercase() }.toSet()
                )
            }

        for (i in prepared.indices) {
            val left = prepared[i]
            for (j in i + 1 until prepared.size) {
                val right = prepared[j]
                val key = canonicalPairKey("ARTIST", left.group.artistName, right.group.artistName)
                if (key in dismissedPairKeys) continue

                runCatching {
                    val sim = NameSimilarity.evaluatePair(left.group.artistName, right.group.artistName)
                    val sharedWorks = if (left.works.isEmpty() || right.works.isEmpty()) emptySet() else left.works.intersect(right.works)
                    val jw = (NameSimilarity.jaroWinkler(left.normalizedName, right.normalizedName) * 100).toInt()

                    val isProbable = sim != null || (jw >= 76 && sharedWorks.isNotEmpty())
                    if (!isProbable) return@runCatching

                    val pct = max(sim?.similarityPercent ?: 0, jw).coerceIn(70, 100)
                    val reasons = buildList {
                        add("Nom similaire à $pct%")
                        if (sim?.isExactDuplicate == true) add("Orthographe / accents équivalents")
                        if (sharedWorks.isNotEmpty()) add("Même œuvre associée")
                    }

                    results.add(
                        ProbableEntityDuplicate(
                            pairKey = key,
                            entityKind = "ARTIST",
                            leftName = left.group.artistName,
                            rightName = right.group.artistName,
                            similarityPercent = pct,
                            reasons = reasons,
                            leftTrackCount = left.group.tracks.size,
                            rightTrackCount = right.group.tracks.size
                        )
                    )
                }
            }
        }
        return results
            .distinctBy { it.pairKey }
            .sortedByDescending { it.similarityPercent }
    }
}
