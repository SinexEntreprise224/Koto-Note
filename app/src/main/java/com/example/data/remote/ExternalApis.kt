package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// ==================== LRCLIB ====================

@JsonClass(generateAdapter = true)
data class LrclibResponse(
    val id: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null
)

interface LrclibApi {
    @GET("api/get")
    suspend fun getExact(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String,
        @Query("album_name") albumName: String? = null,
        @Query("duration") durationSeconds: Int? = null
    ): LrclibResponse

    @GET("api/search")
    suspend fun search(
        @Query("q") query: String? = null,
        @Query("track_name") trackName: String? = null,
        @Query("artist_name") artistName: String? = null
    ): List<LrclibResponse>
}

// ==================== MUSICBRAINZ ====================

@JsonClass(generateAdapter = true)
data class MusicBrainzSearchResponse(
    val recordings: List<MbRecording> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MbRecording(
    val id: String = "",
    val title: String = "",
    val score: Int = 0,
    val length: Long? = null,
    @Json(name = "artist-credit") val artistCredit: List<MbArtistCredit> = emptyList(),
    val releases: List<MbRelease> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MbArtistCredit(
    val name: String? = null,
    val artist: MbArtist? = null
)

@JsonClass(generateAdapter = true)
data class MbArtist(
    val id: String? = null,
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class MbRelease(
    val id: String = "",
    val title: String? = null,
    val date: String? = null,
    @Json(name = "cover-art-archive") val coverArtArchive: MbCoverArtInfo? = null
)

@JsonClass(generateAdapter = true)
data class MbCoverArtInfo(
    val artwork: Boolean? = null,
    val front: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class MbRelation(
    val type: String? = null,
    val artist: MbArtist? = null,
    val attributes: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MbRecordingDetail(
    val id: String = "",
    val title: String = "",
    val length: Long? = null,
    @Json(name = "artist-credit") val artistCredit: List<MbArtistCredit> = emptyList(),
    val releases: List<MbRelease> = emptyList(),
    val relations: List<MbRelation> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MbArtistSearchResponse(
    val artists: List<MbArtistDetail> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MbArtistDetail(
    val id: String = "",
    val name: String = "",
    val type: String? = null,
    val country: String? = null,
    val disambiguation: String? = null,
    val score: Int = 0,
    val area: MbArea? = null,
    @Json(name = "life-span") val lifeSpan: MbLifeSpan? = null,
    val tags: List<MbTag> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MbArea(
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class MbLifeSpan(
    val begin: String? = null,
    val end: String? = null,
    val ended: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class MbTag(
    val name: String? = null,
    val count: Int? = null
)

interface MusicBrainzApi {
    @GET("ws/2/recording/")
    suspend fun searchRecordings(
        @Query("query") query: String,
        @Query("inc") inc: String = "releases",
        @Query("limit") limit: Int = 5,
        @Query("fmt") fmt: String = "json"
    ): MusicBrainzSearchResponse

    @GET("ws/2/recording/{id}")
    suspend fun getRecordingDetails(
        @Path("id") mbid: String,
        @Query("inc") inc: String = "artists+releases+artist-rels",
        @Query("fmt") fmt: String = "json"
    ): MbRecordingDetail

    @GET("ws/2/artist/")
    suspend fun searchArtists(
        @Query("query") query: String,
        @Query("limit") limit: Int = 5,
        @Query("fmt") fmt: String = "json"
    ): MbArtistSearchResponse
}

// ==================== ITUNES SEARCH ====================

@JsonClass(generateAdapter = true)
data class ITunesSearchResponse(
    val resultCount: Int = 0,
    val results: List<ITunesItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ITunesItem(
    val wrapperType: String? = null,
    val kind: String? = null,
    val artistName: String? = null,
    val collectionName: String? = null,
    val trackName: String? = null,
    val releaseDate: String? = null,
    val primaryGenreName: String? = null,
    val artworkUrl100: String? = null,
    val previewUrl: String? = null,
    val trackTimeMillis: Long? = null
)

interface ITunesApi {
    @GET("search")
    suspend fun search(
        @Query("term") term: String,
        @Query("media") media: String = "music",
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 5
    ): ITunesSearchResponse

    @GET("lookup")
    suspend fun lookup(
        @Query("id") id: Long,
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 50
    ): ITunesSearchResponse
}

// ==================== ANIMETHEMES ====================

@JsonClass(generateAdapter = true)
data class AnimeThemesResponse(
    val anime: List<AtAnime> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AtAnime(
    val id: Int = 0,
    val name: String = "",
    val slug: String = "",
    val year: Int? = null,
    val season: String? = null,
    val animethemes: List<AtTheme> = emptyList(),
    val images: List<AtImage> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AtTheme(
    val id: Int = 0,
    val type: String? = null,
    val sequence: Int? = null,
    val slug: String? = null,
    val song: AtSong? = null,
    val animethemesentries: List<AtEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AtSong(
    val id: Int = 0,
    val title: String? = null,
    val artists: List<AtArtist> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AtArtist(
    val id: Int = 0,
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class AtEntry(
    val id: Int = 0,
    val version: Int? = null,
    val episodes: String? = null,
    val videos: List<AtVideo> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AtVideo(
    val id: Int = 0,
    val basename: String? = null,
    val resolution: Int? = null,
    val nc: Boolean? = null,
    val source: String? = null,
    val link: String? = null
)

@JsonClass(generateAdapter = true)
data class AtImage(
    val id: Int = 0,
    val facet: String? = null,
    val link: String? = null
)

@JsonClass(generateAdapter = true)
data class AnimeThemesSongSearchResponse(
    val songs: List<AtSongWithThemes> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AtSongWithThemes(
    val id: Int = 0,
    val title: String? = null,
    val artists: List<AtArtist> = emptyList(),
    val animethemes: List<AtThemeWithAnime> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AtThemeWithAnime(
    val id: Int = 0,
    val type: String? = null,
    val sequence: Int? = null,
    val slug: String? = null,
    val anime: AtAnime? = null,
    val animethemesentries: List<AtEntry> = emptyList()
)

interface AnimeThemesApi {
    @GET("anime")
    suspend fun searchAnime(
        @Query("q") query: String,
        @Query("include") include: String = "animethemes.song.artists,images",
        @Query("page[size]") pageSize: Int = 5
    ): AnimeThemesResponse

    @GET("song")
    suspend fun searchSong(
        @Query("q") query: String,
        @Query("include") include: String = "artists,animethemes.anime.images",
        @Query("page[size]") pageSize: Int = 5
    ): AnimeThemesSongSearchResponse
}

// ==================== JIKAN V4 (MyAnimeList) ====================

@JsonClass(generateAdapter = true)
data class JikanSearchResponse(
    val data: List<JikanAnime> = emptyList()
)

@JsonClass(generateAdapter = true)
data class JikanAnime(
    @Json(name = "mal_id") val malId: Int = 0,
    val title: String = "",
    @Json(name = "title_english") val titleEnglish: String? = null,
    val type: String? = null,
    val year: Int? = null,
    val season: String? = null,
    val synopsis: String? = null,
    val images: JikanImages? = null
)

@JsonClass(generateAdapter = true)
data class JikanImages(
    val jpg: JikanImageSet? = null
)

@JsonClass(generateAdapter = true)
data class JikanImageSet(
    @Json(name = "large_image_url") val largeImageUrl: String? = null,
    @Json(name = "image_url") val imageUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class JikanThemesResponse(
    val data: JikanThemesData? = null
)

@JsonClass(generateAdapter = true)
data class JikanThemesData(
    val openings: List<String> = emptyList(),
    val endings: List<String> = emptyList()
)

interface JikanApi {
    @GET("v4/anime")
    suspend fun searchAnime(
        @Query("q") query: String,
        @Query("limit") limit: Int = 5
    ): JikanSearchResponse

    @GET("v4/anime/{id}/themes")
    suspend fun getAnimeThemes(@Path("id") malId: Int): JikanThemesResponse
}

// ==================== TVMAZE (Series OST) ====================

@JsonClass(generateAdapter = true)
data class TvMazeSearchItem(
    val score: Double = 0.0,
    val show: TvMazeShow? = null
)

@JsonClass(generateAdapter = true)
data class TvMazeShow(
    val id: Int = 0,
    val name: String = "",
    val type: String? = null,
    val premiered: String? = null,
    val summary: String? = null,
    val image: TvMazeImage? = null
)

@JsonClass(generateAdapter = true)
data class TvMazeImage(
    val medium: String? = null,
    val original: String? = null
)

interface TvMazeApi {
    @GET("search/shows")
    suspend fun searchShows(@Query("q") query: String): List<TvMazeSearchItem>
}

// ==================== DEEZER PUBLIC SEARCH ====================

@JsonClass(generateAdapter = true)
data class DeezerSearchResponse(
    val data: List<DeezerTrack> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeezerTrack(
    val id: Long = 0,
    val title: String? = null,
    @Json(name = "title_short") val titleShort: String? = null,
    val duration: Int? = null,
    val preview: String? = null,
    val artist: DeezerArtist? = null,
    val album: DeezerAlbum? = null
)

@JsonClass(generateAdapter = true)
data class DeezerArtist(
    val id: Long = 0,
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class DeezerAlbum(
    val id: Long = 0,
    val title: String? = null,
    @Json(name = "cover_big") val coverBig: String? = null,
    @Json(name = "cover_xl") val coverXl: String? = null
)

@JsonClass(generateAdapter = true)
data class DeezerArtistSearchResponse(
    val data: List<DeezerArtistDetail> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeezerArtistDetail(
    val id: Long = 0,
    val name: String? = null,
    @Json(name = "picture_big") val pictureBig: String? = null,
    @Json(name = "picture_xl") val pictureXl: String? = null,
    @Json(name = "nb_album") val nbAlbum: Int? = null,
    @Json(name = "nb_fan") val nbFan: Int? = null
)

@JsonClass(generateAdapter = true)
data class DeezerAlbumSearchResponse(
    val data: List<DeezerAlbum> = emptyList()
)

interface DeezerApi {
    @GET("search")
    suspend fun searchTracks(
        @Query("q") query: String,
        @Query("limit") limit: Int = 5
    ): DeezerSearchResponse

    @GET("search/artist")
    suspend fun searchArtists(
        @Query("q") query: String,
        @Query("limit") limit: Int = 5
    ): DeezerArtistSearchResponse

    @GET("artist/{id}/top")
    suspend fun getArtistTopTracks(
        @Path("id") artistId: Long,
        @Query("limit") limit: Int = 100
    ): DeezerSearchResponse

    @GET("search/album")
    suspend fun searchAlbums(
        @Query("q") query: String,
        @Query("limit") limit: Int = 10
    ): DeezerAlbumSearchResponse

    @GET("album/{id}/tracks")
    suspend fun getAlbumTracks(
        @Path("id") albumId: Long,
        @Query("limit") limit: Int = 100
    ): DeezerSearchResponse
}

// ==================== WIKIPEDIA SUMMARY ====================

@JsonClass(generateAdapter = true)
data class WikiSearchResponse(
    val query: WikiSearchQuery? = null
)

@JsonClass(generateAdapter = true)
data class WikiSearchQuery(
    val search: List<WikiSearchHit> = emptyList()
)

@JsonClass(generateAdapter = true)
data class WikiSearchHit(
    val title: String = "",
    val snippet: String? = null
)

@JsonClass(generateAdapter = true)
data class WikiSummaryResponse(
    val title: String? = null,
    val description: String? = null,
    val extract: String? = null,
    val thumbnail: WikiImage? = null,
    val originalimage: WikiImage? = null
)

@JsonClass(generateAdapter = true)
data class WikiImage(
    val source: String? = null
)

interface WikipediaApi {
    @GET("w/api.php")
    suspend fun searchPages(
        @Query("srsearch") search: String,
        @Query("action") action: String = "query",
        @Query("list") list: String = "search",
        @Query("srlimit") limit: Int = 4,
        @Query("format") format: String = "json",
        @Query("utf8") utf8: Int = 1
    ): WikiSearchResponse

    @GET("api/rest_v1/page/summary/{title}")
    suspend fun getPageSummary(@Path("title") title: String): WikiSummaryResponse
}

// ==================== ANILIST GRAPHQL ====================

@JsonClass(generateAdapter = true)
data class AniListGraphQlRequest(
    val query: String,
    val variables: AniListVariables
)

@JsonClass(generateAdapter = true)
data class AniListVariables(
    val search: String,
    val perPage: Int = 5
)

@JsonClass(generateAdapter = true)
data class AniListResponse(
    val data: AniListData? = null
)

@JsonClass(generateAdapter = true)
data class AniListData(
    @Json(name = "Page") val page: AniListPage? = null
)

@JsonClass(generateAdapter = true)
data class AniListPage(
    val media: List<AniListMedia> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AniListMedia(
    val id: Int = 0,
    val format: String? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val startDate: AniListFuzzyDate? = null,
    val title: AniListTitle? = null,
    val coverImage: AniListCoverImage? = null
)

@JsonClass(generateAdapter = true)
data class AniListFuzzyDate(
    val year: Int? = null
)

@JsonClass(generateAdapter = true)
data class AniListTitle(
    val romaji: String? = null,
    val english: String? = null,
    val native: String? = null
)

@JsonClass(generateAdapter = true)
data class AniListCoverImage(
    val extraLarge: String? = null,
    val large: String? = null,
    val medium: String? = null
)

interface AniListApi {
    @POST("/")
    suspend fun queryAnime(@Body body: AniListGraphQlRequest): AniListResponse
}

// ==================== LYRICS.OVH ====================

@JsonClass(generateAdapter = true)
data class LyricsOvhSuggestResponse(
    val data: List<LyricsOvhSuggestItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class LyricsOvhSuggestItem(
    val id: Long = 0,
    val title: String? = null,
    val artist: DeezerArtist? = null
)

@JsonClass(generateAdapter = true)
data class LyricsOvhLyricsResponse(
    val lyrics: String? = null,
    val error: String? = null
)

interface LyricsOvhApi {
    @GET("suggest/{search}")
    suspend fun suggest(@Path("search") search: String): LyricsOvhSuggestResponse

    @GET("{artist}/{title}")
    suspend fun getLyrics(
        @Path("artist") artist: String,
        @Path("title") title: String
    ): LyricsOvhLyricsResponse
}

// ==================== LIRIQO MULTI-SOURCE ====================

@JsonClass(generateAdapter = true)
data class LiriQoLineWord(
    val time: Long? = null,
    val startTimeMs: Long? = null,
    val duration: Long? = null,
    val words: String? = null,
    val text: String? = null
)

@JsonClass(generateAdapter = true)
data class LiriQoLineItem(
    val time: Long? = null,
    val startTimeMs: Long? = null,
    val words: String? = null,
    val text: String? = null,
    val line: String? = null,
    val syllables: List<LiriQoLineWord> = emptyList(),
    val wordTimings: List<LiriQoLineWord> = emptyList()
)

@JsonClass(generateAdapter = true)
data class LiriQoResponse(
    val error: Boolean? = null,
    val syncType: String? = null,
    val syncedLyrics: String? = null,
    val lrc: String? = null,
    val lines: List<LiriQoLineItem> = emptyList(),
    val artist: String? = null,
    val title: String? = null
)

interface LiriQoApi {
    @GET("lyrics")
    suspend fun fetchLyricsJson(
        @Query("title") title: String,
        @Query("artist") artist: String,
        @Query("duration") durationSeconds: Int? = null,
        @Query("format") format: String = "json"
    ): LiriQoResponse

    @GET("lyrics")
    suspend fun fetchLyricsLrc(
        @Query("title") title: String,
        @Query("artist") artist: String,
        @Query("duration") durationSeconds: Int? = null,
        @Query("format") format: String = "lrc"
    ): okhttp3.ResponseBody
}

// ==================== CLIENT PROVIDER ====================

object NetworkModule {
    private const val USER_AGENT = "KotoNote/1.0 (https://kotonote.local; music-library-app)"

    private const val ANILIST_SEARCH_QUERY = """
        query (${'$'}search: String, ${'$'}perPage: Int) {
          Page(page: 1, perPage: ${'$'}perPage) {
            media(search: ${'$'}search, type: ANIME, sort: POPULARITY_DESC) {
              id
              format
              season
              seasonYear
              startDate { year }
              title { romaji english native }
              coverImage { extraLarge large medium }
            }
          }
        }
    """

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .header("X-Client-ID", "KotoNote-Android")
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(req)
            }
            .addInterceptor(logging)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun buildRetrofit(baseUrl: String): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    val lrclibApi: LrclibApi by lazy { buildRetrofit("https://lrclib.net/").create(LrclibApi::class.java) }
    val lyricsOvhApi: LyricsOvhApi by lazy { buildRetrofit("https://api.lyrics.ovh/v1/").create(LyricsOvhApi::class.java) }
    val liriQoApi: LiriQoApi by lazy { buildRetrofit("https://api.liriqo-alfarrizi.my.id/v1/").create(LiriQoApi::class.java) }
    val musicBrainzApi: MusicBrainzApi by lazy { buildRetrofit("https://musicbrainz.org/").create(MusicBrainzApi::class.java) }
    val itunesApi: ITunesApi by lazy { buildRetrofit("https://itunes.apple.com/").create(ITunesApi::class.java) }
    val animeThemesApi: AnimeThemesApi by lazy { buildRetrofit("https://api.animethemes.moe/").create(AnimeThemesApi::class.java) }
    val jikanApi: JikanApi by lazy { buildRetrofit("https://api.jikan.moe/").create(JikanApi::class.java) }
    val tvMazeApi: TvMazeApi by lazy { buildRetrofit("https://api.tvmaze.com/").create(TvMazeApi::class.java) }
    val deezerApi: DeezerApi by lazy { buildRetrofit("https://api.deezer.com/").create(DeezerApi::class.java) }
    val wikiFrApi: WikipediaApi by lazy { buildRetrofit("https://fr.wikipedia.org/").create(WikipediaApi::class.java) }
    val wikiEnApi: WikipediaApi by lazy { buildRetrofit("https://en.wikipedia.org/").create(WikipediaApi::class.java) }
    val aniListApi: AniListApi by lazy { buildRetrofit("https://graphql.anilist.co/").create(AniListApi::class.java) }

    suspend fun searchAniListAnime(query: String, perPage: Int = 5): List<AniListMedia> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        return aniListApi.queryAnime(
            AniListGraphQlRequest(
                query = ANILIST_SEARCH_QUERY.trimIndent(),
                variables = AniListVariables(search = clean, perPage = perPage)
            )
        ).data?.page?.media.orEmpty()
    }
}
