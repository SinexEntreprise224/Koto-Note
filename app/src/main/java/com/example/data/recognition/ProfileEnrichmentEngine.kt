package com.example.data.recognition

import com.example.data.local.AnimeProfileEntity
import com.example.data.local.ArtistProfileEntity
import com.example.data.local.TrackEntity
import com.example.data.remote.NetworkModule
import com.example.data.remote.WikipediaApi
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.WorkCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ProfileEnrichmentEngine(
    private val recognitionEngine: RecognitionEngine
) {

    suspend fun enrichAnimeProfile(profile: AnimeProfileEntity): AnimeProfileEntity =
        withContext(Dispatchers.IO) {
            val query = profile.displayName.trim()
            if (query.isBlank()) return@withContext profile
            val attempt = profile.researchAttempts + 1
            if (!recognitionEngine.isNetworkAvailable()) {
                return@withContext profile.copy(
                    description = "",
                    researchAttempts = attempt,
                    lastResearchedAt = System.currentTimeMillis()
                )
            }

            var resolvedName = profile.displayName
            var resolvedImageUrl = profile.imageRemoteUrl
            var resolvedYear = profile.year
            var resolvedType = profile.mediaType
            val hasUserLocalArt = !profile.imageLocalPath.isNullOrBlank() && File(profile.imageLocalPath).exists()

            when (profile.workCategory) {
                WorkCategory.ANIME -> {
                    // 1. Jikan (MyAnimeList) — title, image, year, type
                    if (resolvedImageUrl.isNullOrBlank() || resolvedYear == null) {
                        runCatching {
                            val res = NetworkModule.jikanApi.searchAnime(query, limit = 5)
                            val hit = res.data.firstOrNull { a ->
                                recognitionEngine.titleMatches(query, a.title) ||
                                    recognitionEngine.titleMatches(query, a.titleEnglish.orEmpty())
                            } ?: res.data.firstOrNull()
                            if (hit != null) {
                                if (!profile.isManual && resolvedName.isBlank()) {
                                    resolvedName = hit.titleEnglish?.takeIf { it.isNotBlank() } ?: hit.title
                                }
                                if (resolvedImageUrl.isNullOrBlank()) {
                                    resolvedImageUrl = hit.images?.jpg?.largeImageUrl ?: hit.images?.jpg?.imageUrl
                                }
                                if (resolvedYear == null) resolvedYear = hit.year
                                if (resolvedType.isNullOrBlank()) resolvedType = hit.type ?: "Animé"
                            }
                        }
                    }

                    // 2. AnimeThemes fallback cover & year
                    if (resolvedImageUrl.isNullOrBlank() || resolvedYear == null) {
                        runCatching {
                            val res = NetworkModule.animeThemesApi.searchAnime(query)
                            val hit = res.anime.firstOrNull { recognitionEngine.titleMatches(query, it.name) }
                                ?: res.anime.firstOrNull()
                            if (hit != null) {
                                if (resolvedImageUrl.isNullOrBlank()) {
                                    resolvedImageUrl = hit.images.firstOrNull { it.facet.equals("Large Cover", true) }?.link
                                        ?: hit.images.firstOrNull()?.link
                                }
                                if (resolvedYear == null) resolvedYear = hit.year
                                if (resolvedType.isNullOrBlank()) resolvedType = "Animé"
                            }
                        }
                    }

                    // 3. AniList GraphQL — high-res cover, year & format (TV/Movie/OVA)
                    if (resolvedImageUrl.isNullOrBlank() || resolvedYear == null || resolvedType.isNullOrBlank()) {
                        runCatching {
                            val mediaList = NetworkModule.searchAniListAnime(query, perPage = 5)
                            val hit = mediaList.firstOrNull { m ->
                                recognitionEngine.titleMatches(query, m.title?.romaji.orEmpty()) ||
                                    recognitionEngine.titleMatches(query, m.title?.english.orEmpty())
                            } ?: mediaList.firstOrNull()
                            if (hit != null) {
                                if (!profile.isManual && resolvedName.isBlank()) {
                                    resolvedName = hit.title?.english?.takeIf { it.isNotBlank() }
                                        ?: hit.title?.romaji?.takeIf { it.isNotBlank() }
                                        ?: resolvedName
                                }
                                if (resolvedImageUrl.isNullOrBlank()) {
                                    resolvedImageUrl = hit.coverImage?.extraLarge
                                        ?: hit.coverImage?.large
                                        ?: hit.coverImage?.medium
                                }
                                if (resolvedYear == null) {
                                    resolvedYear = hit.seasonYear ?: hit.startDate?.year
                                }
                                if (resolvedType.isNullOrBlank()) {
                                    resolvedType = when (hit.format?.uppercase()) {
                                        "MOVIE" -> "Film"
                                        "OVA", "ONA", "SPECIAL" -> hit.format
                                        else -> "Animé"
                                    }
                                }
                            }
                        }
                    }

                    // 4. Wikipedia FR / EN fallback image
                    if (resolvedImageUrl.isNullOrBlank()) {
                        resolvedImageUrl = fetchWikiImage(
                            queries = listOf("$query (anime)", "$query (manga)", query),
                            targetName = query
                        )
                    }
                }

                WorkCategory.SERIES -> {
                    // 1. TVMaze — poster & year
                    if (resolvedImageUrl.isNullOrBlank() || resolvedYear == null) {
                        runCatching {
                            val shows = NetworkModule.tvMazeApi.searchShows(query)
                            val show = shows.firstOrNull {
                                it.show != null && recognitionEngine.titleMatches(query, it.show.name)
                            }?.show ?: shows.firstOrNull()?.show
                            if (show != null) {
                                if (resolvedImageUrl.isNullOrBlank()) {
                                    resolvedImageUrl = show.image?.original ?: show.image?.medium
                                }
                                if (resolvedYear == null) resolvedYear = show.premiered?.take(4)?.toIntOrNull()
                                if (resolvedType.isNullOrBlank()) resolvedType = "Série"
                            }
                        }
                    }
                    // 2. Wikipedia FR / EN image fallback
                    if (resolvedImageUrl.isNullOrBlank()) {
                        resolvedImageUrl = fetchWikiImage(
                            queries = listOf("$query (série télévisée)", "$query (TV series)", query),
                            targetName = query
                        )
                    }
                    // 3. iTunes soundtrack cover fallback
                    if (resolvedImageUrl.isNullOrBlank()) {
                        resolvedImageUrl = fetchItunesArtwork("$query soundtrack")
                    }
                }

                WorkCategory.FILM -> {
                    // 1. iTunes Movie / Soundtrack cover
                    if (resolvedImageUrl.isNullOrBlank()) {
                        runCatching {
                            val res = NetworkModule.itunesApi.search(term = query, media = "movie", entity = "movie", limit = 4)
                            val hit = res.results.firstOrNull {
                                recognitionEngine.titleMatches(query, it.trackName ?: it.collectionName.orEmpty()) &&
                                    !it.artworkUrl100.isNullOrBlank()
                            } ?: res.results.firstOrNull { !it.artworkUrl100.isNullOrBlank() }
                            if (hit != null) {
                                resolvedImageUrl = hit.artworkUrl100?.replace("100x100bb", "600x600bb")
                                if (resolvedYear == null) resolvedYear = hit.releaseDate?.take(4)?.toIntOrNull()
                                if (resolvedType.isNullOrBlank()) resolvedType = "Film"
                            }
                        }
                    }
                    // 2. Wikipedia FR / EN film poster fallback
                    if (resolvedImageUrl.isNullOrBlank()) {
                        resolvedImageUrl = fetchWikiImage(
                            queries = listOf("$query (film)", query),
                            targetName = query
                        )
                    }
                    // 3. AniList GraphQL for animated movies
                    if (resolvedImageUrl.isNullOrBlank()) {
                        runCatching {
                            val mediaList = NetworkModule.searchAniListAnime(query, perPage = 5)
                            val movie = mediaList.firstOrNull { m ->
                                m.format.equals("MOVIE", ignoreCase = true) &&
                                    (recognitionEngine.titleMatches(query, m.title?.romaji.orEmpty()) ||
                                        recognitionEngine.titleMatches(query, m.title?.english.orEmpty()))
                            } ?: mediaList.firstOrNull { it.format.equals("MOVIE", ignoreCase = true) }
                            if (movie != null) {
                                resolvedImageUrl = movie.coverImage?.extraLarge
                                    ?: movie.coverImage?.large
                                    ?: movie.coverImage?.medium
                                if (resolvedYear == null) {
                                    resolvedYear = movie.seasonYear ?: movie.startDate?.year
                                }
                                if (resolvedType.isNullOrBlank()) resolvedType = "Film"
                            }
                        }
                    }
                    // 4. iTunes soundtrack fallback
                    if (resolvedImageUrl.isNullOrBlank()) {
                        resolvedImageUrl = fetchItunesArtwork("$query soundtrack")
                    }
                }
            }

            val cachedPath = if (hasUserLocalArt) {
                profile.imageLocalPath
            } else {
                recognitionEngine.downloadAndCacheArt(
                    resolvedImageUrl,
                    "anime_profile_${profile.normalizedKey.hashCode()}"
                ) ?: profile.imageLocalPath
            }

            profile.copy(
                displayName = resolvedName.ifBlank { profile.displayName },
                description = "",
                imageRemoteUrl = resolvedImageUrl,
                imageLocalPath = cachedPath,
                year = null,
                mediaType = resolvedType ?: profile.workCategory.singularFr,
                researchAttempts = attempt,
                lastResearchedAt = System.currentTimeMillis()
            )
        }

    suspend fun enrichArtistProfile(profile: ArtistProfileEntity): ArtistProfileEntity =
        withContext(Dispatchers.IO) {
            val query = profile.displayName.trim()
            if (query.isBlank()) return@withContext profile
            val attempt = profile.researchAttempts + 1
            if (!recognitionEngine.isNetworkAvailable()) {
                return@withContext profile.copy(
                    description = "",
                    researchAttempts = attempt,
                    lastResearchedAt = System.currentTimeMillis()
                )
            }

            var resolvedImageUrl = profile.imageRemoteUrl
            val hasUserLocalArt = !profile.imageLocalPath.isNullOrBlank() && File(profile.imageLocalPath).exists()

            // 1. Deezer Artist Search — high resolution portrait
            if (resolvedImageUrl.isNullOrBlank()) {
                runCatching {
                    val res = NetworkModule.deezerApi.searchArtists(query, limit = 5)
                    val hit = res.data.firstOrNull { recognitionEngine.artistMatches(query, it.name.orEmpty()) }
                        ?: res.data.firstOrNull()
                    if (hit != null) {
                        resolvedImageUrl = hit.pictureXl ?: hit.pictureBig
                    }
                }
            }

            // 2. Wikipedia FR / EN portrait fallback
            if (resolvedImageUrl.isNullOrBlank()) {
                resolvedImageUrl = fetchWikiImage(
                    queries = listOf("$query (chanteur)", "$query (groupe)", "$query (band)", "$query (singer)", query),
                    targetName = query
                )
            }

            // 3. iTunes song artwork fallback
            if (resolvedImageUrl.isNullOrBlank()) {
                runCatching {
                    val res = NetworkModule.itunesApi.search(term = query, media = "music", entity = "song", limit = 3)
                    val hit = res.results.firstOrNull {
                        recognitionEngine.artistMatches(query, it.artistName.orEmpty()) && !it.artworkUrl100.isNullOrBlank()
                    }
                    resolvedImageUrl = hit?.artworkUrl100?.replace("100x100bb", "600x600bb")
                }
            }

            val cachedPath = if (hasUserLocalArt) {
                profile.imageLocalPath
            } else {
                recognitionEngine.downloadAndCacheArt(
                    resolvedImageUrl,
                    "artist_profile_${profile.normalizedKey.hashCode()}"
                ) ?: profile.imageLocalPath
            }

            profile.copy(
                description = "",
                imageRemoteUrl = resolvedImageUrl,
                imageLocalPath = cachedPath,
                researchAttempts = attempt,
                lastResearchedAt = System.currentTimeMillis()
            )
        }

    suspend fun suggestOfficialSongsForAnime(animeName: String): Set<String> = withContext(Dispatchers.IO) {
        if (animeName.isBlank() || !recognitionEngine.isNetworkAvailable()) return@withContext emptySet()
        val titles = linkedSetOf<String>()
        runCatching {
            val res = NetworkModule.animeThemesApi.searchAnime(animeName)
            res.anime.firstOrNull { recognitionEngine.titleMatches(animeName, it.name) }
                ?.animethemes
                ?.mapNotNull { it.song?.title?.trim()?.lowercase() }
                ?.forEach { titles.add(it) }
        }
        titles
    }

    private suspend fun fetchWikiImage(
        queries: List<String>,
        targetName: String
    ): String? {
        val apis = listOf(NetworkModule.wikiFrApi, NetworkModule.wikiEnApi)
        for (api in apis) {
            val img = fetchWikiImageFromApi(api, queries, targetName)
            if (!img.isNullOrBlank()) return img
        }
        return null
    }

    private suspend fun fetchWikiImageFromApi(
        api: WikipediaApi,
        queries: List<String>,
        targetName: String
    ): String? = runCatching {
        for (q in queries) {
            val search = api.searchPages(search = q, limit = 3)
            val bestHit = search.query?.search?.firstOrNull { hit ->
                recognitionEngine.titleMatches(targetName, hit.title) ||
                    hit.title.contains(targetName, ignoreCase = true)
            } ?: continue
            val summary = api.getPageSummary(bestHit.title.replace(' ', '_'))
            val img = summary.originalimage?.source ?: summary.thumbnail?.source
            if (!img.isNullOrBlank()) return@runCatching img
        }
        null
    }.getOrNull()

    private suspend fun fetchItunesArtwork(term: String): String? = runCatching {
        val res = NetworkModule.itunesApi.search(term = term, media = "music", entity = "album", limit = 4)
        res.results.firstOrNull { !it.artworkUrl100.isNullOrBlank() }
            ?.artworkUrl100
            ?.replace("100x100bb", "600x600bb")
    }.getOrNull()

    companion object {
        fun inferSuggestedRoleForAnime(track: TrackEntity): AnimeThemeType {
            val combined = "${track.fileName} ${track.title} ${track.folderPath}".lowercase()
            return when {
                track.animeThemeType != null -> track.animeThemeType
                Regex("\\b(op|opening)\\b").containsMatchIn(combined) -> AnimeThemeType.OPENING
                Regex("\\b(ed|ending)\\b").containsMatchIn(combined) -> AnimeThemeType.ENDING
                else -> AnimeThemeType.OST
            }
        }
    }
}
