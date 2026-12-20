package com.example.domain.discover

import com.example.data.local.TrackEntity
import com.example.domain.model.CollabArtists

/**
 * Découverte 100 % locale (aucun réseau) : morceaux proches d'un titre, jamais écoutés, à redécouvrir,
 * et rapport d'espace disque. Fonctions pures, donc testables.
 */
object DiscoverEngine {

    private const val DAY_MS = 24L * 3600L * 1000L

    /** Titre de départ : le dernier écouté, à défaut le plus écouté. */
    fun pickSeed(all: List<TrackEntity>): TrackEntity? =
        all.filter { it.lastPlayedAt > 0L }.maxByOrNull { it.lastPlayedAt }
            ?: all.filter { it.playCount > 0 }.maxByOrNull { it.playCount }

    /** Score de proximité : artistes communs > même œuvre > même album > genre/mode. */
    fun similarityScore(seed: TrackEntity, other: TrackEntity): Int {
        if (seed.id == other.id) return 0
        var score = 0
        val seedPeople = CollabArtists.participants(seed).map { CollabArtists.key(it) }.toSet()
        val otherPeople = CollabArtists.participants(other).map { CollabArtists.key(it) }.toSet()
        score += 5 * seedPeople.intersect(otherPeople).size
        val seedWork = (seed.animeTitle ?: seed.ostWorkTitle).orEmpty().trim().lowercase()
        val otherWork = (other.animeTitle ?: other.ostWorkTitle).orEmpty().trim().lowercase()
        if (seedWork.isNotBlank() && seedWork == otherWork) score += 4
        if (seed.album.isNotBlank() && seed.album.equals(other.album, ignoreCase = true)) score += 2
        if (seed.genre.isNotBlank() && seed.genre.equals(other.genre, ignoreCase = true)) score += 1
        if (score > 0 && seed.recognitionMode == other.recognitionMode) score += 1
        return score
    }

    fun similarTo(seed: TrackEntity, all: List<TrackEntity>, limit: Int = 20): List<TrackEntity> =
        all.asSequence()
            .map { it to similarityScore(seed, it) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<TrackEntity, Int>> { it.second }.thenByDescending { it.first.playCount })
            .map { it.first }
            .take(limit)
            .toList()

    fun neverPlayed(all: List<TrackEntity>, limit: Int = 30): List<TrackEntity> =
        all.filter { it.playCount == 0 && it.title.isNotBlank() }
            .sortedByDescending { it.addedAt }
            .take(limit)

    /** Des titres aimés (écoutés au moins 2 fois) mais délaissés depuis [staleDays] jours. */
    fun toRediscover(all: List<TrackEntity>, nowMs: Long, staleDays: Int = 30, limit: Int = 30): List<TrackEntity> =
        all.filter { it.playCount >= 2 && it.lastPlayedAt > 0L && nowMs - it.lastPlayedAt > staleDays * DAY_MS }
            .sortedByDescending { it.playCount }
            .take(limit)

    data class SizeSlice(val label: String, val bytes: Long, val count: Int)
    data class StorageReport(val totalBytes: Long, val byFormat: List<SizeSlice>, val byFolder: List<SizeSlice>)

    fun storageReport(all: List<TrackEntity>, topFolders: Int = 8): StorageReport {
        val byFormat = all.groupBy { it.format.ifBlank { "?" }.uppercase() }
            .map { (k, v) -> SizeSlice(k, v.sumOf { it.sizeBytes }, v.size) }
            .sortedByDescending { it.bytes }
        val byFolder = all.groupBy { it.folderPath }
            .map { (k, v) ->
                val name = k.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { k }
                SizeSlice(name, v.sumOf { it.sizeBytes }, v.size)
            }
            .groupBy { it.label }
            .map { (label, parts) -> SizeSlice(label, parts.sumOf { it.bytes }, parts.sumOf { it.count }) }
            .sortedByDescending { it.bytes }
            .take(topFolders)
        return StorageReport(all.sumOf { it.sizeBytes }, byFormat, byFolder)
    }

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1L shl 30 -> "%.1f Go".format(bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1L shl 20 -> "%.0f Mo".format(bytes / (1024.0 * 1024.0))
        bytes >= 1L shl 10 -> "%.0f Ko".format(bytes / 1024.0)
        else -> "$bytes o"
    }
}
