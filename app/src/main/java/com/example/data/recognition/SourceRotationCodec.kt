package com.example.data.recognition

import com.example.data.local.TrackEntity
import org.json.JSONObject

enum class SourceFieldCategory {
    LYRICS,
    ARTWORK,
    ARTIST,
    METADATA
}

/**
 * Codec interne (jamais affiché dans l'UI) mémorisant la source ayant fourni chaque élément
 * et les sources rejetées par l'utilisateur avec réautorisation automatique après 24 heures.
 */
object SourceRotationCodec {

    /** Exclusion après un premier rejet. */
    const val SOURCE_COOLDOWN_MS: Long = 24L * 60L * 60L * 1000L

    /** Exclusion croissante : 24 h, puis 72 h, puis 7 jours dès le 3e rejet de la même source. */
    private val ESCALATING_COOLDOWNS_MS = longArrayOf(
        SOURCE_COOLDOWN_MS,
        3L * SOURCE_COOLDOWN_MS,
        7L * SOURCE_COOLDOWN_MS
    )

    /** Un rejet est « oublié » (compteur remis à zéro) 30 jours après le dernier. */
    const val STRIKE_MEMORY_MS: Long = 30L * 24L * 60L * 60L * 1000L

    // Compteur de rejets stocké dans le même objet JSON sous la clé "#SOURCE" (absent = 1 rejet) :
    // les anciennes sauvegardes restent lisibles telles quelles.
    private const val STRIKE_PREFIX = "#"

    fun cooldownForStrikes(strikes: Int): Long =
        ESCALATING_COOLDOWNS_MS[(strikes - 1).coerceIn(0, ESCALATING_COOLDOWNS_MS.lastIndex)]

    object Sources {
        const val LRCLIB = "LRCLIB"
        const val LIRIQUO = "LIRIQUO"
        const val LYRICS_OVH = "LYRICS_OVH"
        const val DEEZER = "DEEZER"
        const val ITUNES = "ITUNES"
        const val MUSICBRAINZ = "MUSICBRAINZ"
        const val ANILIST = "ANILIST"
        const val JIKAN = "JIKAN"
        const val ANIMETHEMES = "ANIMETHEMES"
        const val TVMAZE = "TVMAZE"
    }

    fun getResolvedSource(track: TrackEntity, category: SourceFieldCategory): String? {
        if (track.resolvedFieldSourcesJson.isBlank()) return null
        return runCatching {
            val obj = JSONObject(track.resolvedFieldSourcesJson)
            obj.optString(category.name).takeIf { it.isNotBlank() && it != "null" }
        }.getOrNull()
    }

    fun withResolvedSource(
        track: TrackEntity,
        category: SourceFieldCategory,
        sourceId: String?
    ): TrackEntity {
        val obj = parseObjectSafe(track.resolvedFieldSourcesJson)
        val clean = sourceId?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        if (clean == null) {
            obj.remove(category.name)
        } else {
            obj.put(category.name, clean)
        }
        return track.copy(
            resolvedFieldSourcesJson = if (obj.length() == 0) "" else obj.toString()
        )
    }

    fun withResolvedSources(
        track: TrackEntity,
        updates: Map<SourceFieldCategory, String?>
    ): TrackEntity {
        if (updates.isEmpty()) return track
        val obj = parseObjectSafe(track.resolvedFieldSourcesJson)
        updates.forEach { (category, sourceId) ->
            val clean = sourceId?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            if (clean == null) obj.remove(category.name) else obj.put(category.name, clean)
        }
        return track.copy(
            resolvedFieldSourcesJson = if (obj.length() == 0) "" else obj.toString()
        )
    }

    fun withRejectedCurrentSource(
        track: TrackEntity,
        category: SourceFieldCategory,
        nowMs: Long = System.currentTimeMillis()
    ): TrackEntity {
        val current = getResolvedSource(track, category)
        val cleared = withResolvedSource(track, category, null)
        if (current.isNullOrBlank()) return cleared
        return withRejectedSource(cleared, category, current, nowMs)
    }

    fun withRejectedSource(
        track: TrackEntity,
        category: SourceFieldCategory,
        sourceId: String,
        nowMs: Long = System.currentTimeMillis()
    ): TrackEntity {
        val cleanSource = sourceId.trim().uppercase()
        if (cleanSource.isBlank()) return track
        val root = parseObjectSafe(track.rejectedSourcesJson)
        val catObj = root.optJSONObject(category.name) ?: JSONObject()
        pruneObjectInPlace(catObj, nowMs)
        val previousTs = catObj.optLong(cleanSource, 0L)
        val strikes = if (previousTs > 0L) strikesOf(catObj, cleanSource) + 1 else 1
        catObj.put(cleanSource, nowMs)
        if (strikes > 1) catObj.put(STRIKE_PREFIX + cleanSource, strikes) else catObj.remove(STRIKE_PREFIX + cleanSource)
        root.put(category.name, catObj)
        return track.copy(rejectedSourcesJson = root.toString())
    }

    fun activeRejectedSources(
        track: TrackEntity,
        category: SourceFieldCategory,
        nowMs: Long = System.currentTimeMillis()
    ): Set<String> {
        if (track.rejectedSourcesJson.isBlank()) return emptySet()
        return runCatching {
            val root = JSONObject(track.rejectedSourcesJson)
            val catObj = root.optJSONObject(category.name) ?: return@runCatching emptySet()
            val active = mutableSetOf<String>()
            val keys = catObj.keys()
            while (keys.hasNext()) {
                val src = keys.next()
                if (src.startsWith(STRIKE_PREFIX)) continue
                val ts = catObj.optLong(src, 0L)
                if (ts > 0L && (nowMs - ts) < cooldownForStrikes(strikesOf(catObj, src.uppercase()))) {
                    active += src.uppercase()
                }
            }
            active
        }.getOrDefault(emptySet())
    }

    fun pruneExpiredRejections(
        track: TrackEntity,
        nowMs: Long = System.currentTimeMillis()
    ): TrackEntity {
        if (track.rejectedSourcesJson.isBlank()) return track
        val root = parseObjectSafe(track.rejectedSourcesJson)
        val updatedRoot = JSONObject()
        val cats = root.keys()
        while (cats.hasNext()) {
            val cat = cats.next()
            val catObj = root.optJSONObject(cat) ?: continue
            pruneObjectInPlace(catObj, nowMs)
            if (catObj.length() > 0) {
                updatedRoot.put(cat, catObj)
            }
        }
        return track.copy(
            rejectedSourcesJson = if (updatedRoot.length() == 0) "" else updatedRoot.toString()
        )
    }

    private fun parseObjectSafe(raw: String): JSONObject {
        if (raw.isBlank()) return JSONObject()
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    private fun strikesOf(catObj: JSONObject, source: String): Int =
        catObj.optInt(STRIKE_PREFIX + source, 1).coerceAtLeast(1)

    /**
     * Les entrées restent en mémoire (inactives après leur exclusion) pendant [STRIKE_MEMORY_MS]
     * afin que la durée s'allonge si la même source est rejetée de nouveau.
     */
    private fun pruneObjectInPlace(catObj: JSONObject, nowMs: Long) {
        val expired = mutableListOf<String>()
        val keys = catObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.startsWith(STRIKE_PREFIX)) continue
            val ts = catObj.optLong(k, 0L)
            if (ts <= 0L || (nowMs - ts) >= STRIKE_MEMORY_MS) {
                expired += k
                expired += STRIKE_PREFIX + k
            }
        }
        // compteurs orphelins
        val keys2 = catObj.keys()
        while (keys2.hasNext()) {
            val k = keys2.next()
            if (k.startsWith(STRIKE_PREFIX) && !catObj.has(k.removePrefix(STRIKE_PREFIX))) expired += k
        }
        expired.forEach { catObj.remove(it) }
    }
}
