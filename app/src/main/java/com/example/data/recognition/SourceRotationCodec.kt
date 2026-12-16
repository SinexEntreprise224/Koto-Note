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

    const val SOURCE_COOLDOWN_MS: Long = 24L * 60L * 60L * 1000L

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
        catObj.put(cleanSource, nowMs)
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
                val ts = catObj.optLong(src, 0L)
                if (ts > 0L && (nowMs - ts) < SOURCE_COOLDOWN_MS) {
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

    private fun pruneObjectInPlace(catObj: JSONObject, nowMs: Long) {
        val expired = mutableListOf<String>()
        val keys = catObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val ts = catObj.optLong(k, 0L)
            if (ts <= 0L || (nowMs - ts) >= SOURCE_COOLDOWN_MS) {
                expired += k
            }
        }
        expired.forEach { catObj.remove(it) }
    }
}
