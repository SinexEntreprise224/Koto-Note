package com.example.data.recognition

import com.example.data.local.TrackEntity
import com.example.data.metadata.ExtractedAudioMetadata
import com.example.domain.model.MusicTypeV3
import com.example.domain.model.StructuredTrackAnalysis
import com.example.domain.model.WorkTypeV3
import java.util.Locale

/**
 * KotoNote V3 Modular Track Recognition Engine.
 * Evaluates independent, specialized rule sets for Openings, Endings, Insert Songs,
 * Anime/Film/Series OSTs, and Artist/Collaboration tracks without inventing missing values.
 */
object V3TrackParsingEngine {

    private data class ThemeCue(
        val musicType: MusicTypeV3,
        val number: Int? = null,
        val season: Int? = null,
        val version: String? = null,
        val rawMatched: String
    )

    private data class VersionExtraction(
        val version: String?,
        val cleaned: String
    )

    private val genericFolders = setOf(
        "music", "musique", "audio", "downloads", "download", "telechargements", "téléchargements",
        "mp3", "flac", "songs", "tracks", "storage", "emulated", "0", "sd", "sdcard", "internal",
        "documents", "ringtones", "notifications", "podcasts", "sound", "sounds", "kotonote",
        "media", "files", "my music", "anime", "ost", "soundtracks", "films", "series"
    )

    private val collabSplitRegex = Regex(
        """(?i)\s+(?:feat\.?|ft\.?|featuring|avec|cv\.?|vs\.?|x|&)\s+|\s*,\s*"""
    )

    private val inlineFeatRegex = Regex(
        """(?i)\s+(?:feat\.?|ft\.?|featuring|cv\.?)\s+(.+)$"""
    )

    private val versionBracketRegex = Regex(
        """(?i)[\(\[\{]\s*((?:tv[\s_-]*size|full(?:\s+ver(?:sion)?)?|sped[\s_-]*up|slowed(?:\s*\+\s*reverb)?|nightcore|remix|acoustic(?:\s+ver(?:sion)?)?|live(?:\s+ver(?:sion)?)?|instrumental|inst\.?|off\s*vocal|piano(?:\s+ver(?:sion)?)?|orchestral(?:\s+ver(?:sion)?)?|alternate\s+(?:opening|ending|ver(?:sion)?)|creditless(?:\s+(?:opening|ending))?|ver(?:sion)?\.?\s*\d+))\s*[\)\]\}]"""
    )

    private val inlineVersionSuffixRegex = Regex(
        """(?i)(?:^|[\s\-_])(tv[\s_-]*size|sped[\s_-]*up|slowed(?:\s*\+\s*reverb)?|nightcore|acoustic\s+version|piano\s+version|orchestral\s+version|creditless|alternate\s+(?:opening|ending)|ver(?:sion)?\.?\s*\d+)\s*$"""
    )

    private val filmCueRegex = Regex(
        """(?i)(?:\b(?:original\s+motion\s+picture\s+soundtrack|motion\s+picture\s+soundtrack|film\s+ost|movie\s+(?:ost|soundtrack)|netflix\s+film|bande\s+originale\s+du\s+film)\b)"""
    )

    private val seriesCueRegex = Regex(
        """(?i)(?:\b(?:tv\s+series\s+(?:ost|soundtrack)|series\s+(?:ost|soundtrack)|s[ée]rie\s+(?:ost|soundtrack)|season\s+\d+\s+soundtrack|episode\s+\d+\s+soundtrack)\b)"""
    )

    private val ostCueRegex = Regex(
        """(?i)(?:(?:^|[\s\-_(\[【])(?:ost|original\s+soundtrack|original\s+score|soundtrack|bande\s+originale|bgm|background\s+music|main\s+theme|character\s+theme)(?:$|[\s\-_)\]】.:])|サウンドトラック|劇伴)"""
    )

    private val insertCueRegex = Regex(
        """(?i)(?:\binsert\s*song\b|\binsertion\s*song\b|\bep(?:isode)?\.?\s*\d+\s*insert\b|挿入歌)"""
    )

    // Strict OP rules: never match "Hop", "Drop", "KPop", "Top", "Stop" or "Open Your Eyes"
    private val opPatterns = listOf(
        // "Season 2 Opening 4" / "Saison 2 Opening" / "S2 OP 1"
        Regex("""(?i)\b(?:season|saison|s)\s*(\d{1,2})\s*(?:official\s+)?(?:opening|openings|op\.?)(?:\s*(?:#|no\.?)?\s*(\d{1,2}))?\b"""),
        // "Opening 20" / "Opening 01" / "OP 1" / "OP01" / "OP.20" / "Opening Version 2"
        Regex("""(?i)(?:^|[\s\-_(\[【])(?:(?:official|creditless|tv\s*size|full|alternate)\s+)*(?:opening(?:\s+theme)?|op\.?)\s*(?:(?:#|no\.?|ver(?:sion)?\.?)\s*)?(\d{1,2})?(?:$|[\s\-_)\]】.:])"""),
        // "Open 1" (requires explicit number/theme so generic "Open" in English song titles doesn't false-positive)
        Regex("""(?i)(?:^|[\s\-_(\[])open\s+(\d{1,2})(?:$|[\s\-_)\]])"""),
        // Japanese オープニング (+ optional number)
        Regex("""オープニング\s*(?:テーマ|主題歌)?\s*(\d{1,2})?""")
    )

    // Strict ED rules: never match "Red", "Sped Up", "Slowed", "Need", "Bed", "Speed"
    private val edPatterns = listOf(
        // "Season 6 Ending 11" / "S5 ED"
        Regex("""(?i)\b(?:season|saison|s)\s*(\d{1,2})\s*(?:official\s+)?(?:ending|endings|ed\.?)(?:\s*(?:#|no\.?)?\s*(\d{1,2}))?\b"""),
        // "Ending 22" / "ED01" / "ED 11" / "ED.2" / "Ending Version 2"
        Regex("""(?i)(?:^|[\s\-_(\[【])(?:(?:official|creditless|tv\s*size|full|alternate)\s+)*(?:ending(?:\s+theme)?|ed\.?)\s*(?:(?:#|no\.?|ver(?:sion)?\.?)\s*)?(\d{1,2})?(?:$|[\s\-_)\]】.:])"""),
        // Japanese エンディング (+ optional number)
        Regex("""エンディング\s*(?:テーマ|主題歌)?\s*(\d{1,2})?""")
    )

    private val seasonStandaloneRegex = Regex("""(?i)\b(?:season|saison)\s*(\d{1,2})\b|\bs(\d{1,2})\b""")

    private val trackLeadNumRegex = Regex("""^\s*(?:\d{1,3}\s*[-._)]\s*)""")

    fun analyzeTrack(
        track: TrackEntity,
        extracted: ExtractedAudioMetadata? = null
    ): StructuredTrackAnalysis {
        return analyzeRaw(
            fileName = track.fileName,
            folderPath = track.folderPath,
            metaTitle = extracted?.title ?: track.title,
            metaArtist = extracted?.artist ?: track.artist.takeIf { it.isNotBlank() },
            metaAlbumArtist = extracted?.albumArtist ?: track.albumArtist,
            metaAlbum = extracted?.album ?: track.album.takeIf { it.isNotBlank() },
            metaGenre = extracted?.genre ?: track.genre.takeIf { it.isNotBlank() },
            metaComposer = extracted?.composer ?: track.composer,
            metaComment = extracted?.comment,
            metaGrouping = extracted?.grouping ?: track.grouping,
            metaSourceLabel = extracted?.metadataSource ?: track.metadataSource
        )
    }

    fun analyzeRaw(
        fileName: String,
        folderPath: String = "",
        metaTitle: String? = null,
        metaArtist: String? = null,
        metaAlbumArtist: String? = null,
        metaAlbum: String? = null,
        metaGenre: String? = null,
        metaComposer: String? = null,
        metaComment: String? = null,
        metaGrouping: String? = null,
        metaSourceLabel: String? = null
    ): StructuredTrackAnalysis {
        val baseFileName = fileName.substringBeforeLast('.').ifBlank { fileName }
        val normalizedFile = V3NormalizationEngine.normalizeForAnalysis(baseFileName)
        val folderLeaf = folderPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
        val cleanFolderLeaf = folderLeaf.takeIf {
            it.isNotBlank() && it.lowercase(Locale.ROOT) !in genericFolders
        }

        // Combined context for rule detection (filename + non-KotoNote metadata + folder)
        val cleanComment = metaComment?.takeUnless { it.startsWith("KotoNote|") }.orEmpty()
        val combinedMetaText = listOfNotNull(
            metaTitle, metaAlbum, metaAlbumArtist, metaGenre, metaComposer, metaGrouping, cleanComment, cleanFolderLeaf
        ).map { V3NormalizationEngine.normalizeForAnalysis(it) }.joinToString(" | ")
        val fullAnalysisContext = "$normalizedFile | $combinedMetaText".trim()

        // 1. Extract version tags carefully (e.g., Remix, Acoustic, Sped Up, TV Size, Full, Slowed, Live, Instrumental)
        val fileVersion = extractVersion(normalizedFile)
        val metaVersion = metaTitle?.let { extractVersion(V3NormalizationEngine.normalizeForAnalysis(it)) }
        val resolvedVersion = fileVersion.version ?: metaVersion?.version

        // 2. Specialized Type Rules (strictly ordered to prevent false positives)
        val opCue = parseOpeningCue(normalizedFile) ?: parseOpeningCue(combinedMetaText)
        val edCue = parseEndingCue(normalizedFile) ?: parseEndingCue(combinedMetaText)
        val insertCue = parseInsertCue(normalizedFile) ?: parseInsertCue(combinedMetaText)
        val isFilmCue = filmCueRegex.containsMatchIn(fullAnalysisContext)
        val isSeriesCue = seriesCueRegex.containsMatchIn(fullAnalysisContext)
        val hasOstCue = ostCueRegex.containsMatchIn(fullAnalysisContext) || isFilmCue || isSeriesCue

        // 3. Work / Anime / Film / Series discovery across alias dictionary & structure
        val knownWorkHit = V3NormalizationEngine.resolveWorkAlias(normalizedFile)
            ?: metaAlbum?.let { V3NormalizationEngine.resolveWorkAlias(it) }
            ?: cleanFolderLeaf?.let { V3NormalizationEngine.resolveWorkAlias(it) }
            ?: metaGrouping?.let { V3NormalizationEngine.resolveWorkAlias(it) }

        val workType: WorkTypeV3 = when {
            isFilmCue || knownWorkHit?.workType == WorkTypeV3.FILM -> WorkTypeV3.FILM
            isSeriesCue || knownWorkHit?.workType == WorkTypeV3.SERIES -> WorkTypeV3.SERIES
            opCue != null || edCue != null || insertCue != null || knownWorkHit != null -> WorkTypeV3.ANIME
            hasOstCue -> inferWorkTypeFromOstContext(fullAnalysisContext, metaGenre)
            else -> WorkTypeV3.UNKNOWN
        }

        // Strict distinction OP vs ED vs INSERT_SONG vs OST vs STANDARD
        val musicType: MusicTypeV3 = when {
            workType == WorkTypeV3.FILM || workType == WorkTypeV3.SERIES -> {
                if (hasOstCue || knownWorkHit != null) MusicTypeV3.OST else MusicTypeV3.STANDARD
            }
            opCue != null && edCue == null -> MusicTypeV3.OP
            edCue != null && opCue == null -> MusicTypeV3.ED
            opCue != null && edCue != null -> {
                // Prefer filename cue over album/comment cue if both somehow exist
                if (parseOpeningCue(normalizedFile) != null) MusicTypeV3.OP else MusicTypeV3.ED
            }
            insertCue != null -> MusicTypeV3.INSERT_SONG
            hasOstCue -> MusicTypeV3.OST
            else -> MusicTypeV3.STANDARD
        }

        // 4. Parse structured parts from filename (e.g., [Artist] Title, Artist - Title, Artist__Title, Work - OP 20 - Title - Artist)
        val parsedFilenameParts = parseFilenameSegments(fileVersion.cleaned, knownWorkHit?.canonicalTitle)

        // 5. Determine Work Title (without inventing from generic folder names!)
        var resolvedWorkTitle: String? = knownWorkHit?.canonicalTitle
        if (resolvedWorkTitle == null && (musicType != MusicTypeV3.STANDARD || hasOstCue)) {
            resolvedWorkTitle = extractWorkTitleFromStructure(
                segments = parsedFilenameParts.segments,
                metaAlbum = metaAlbum,
                metaGrouping = metaGrouping,
                folderLeaf = cleanFolderLeaf
            )
        }

        // 6. Season & Theme Numbers (NEVER from trackNumberTag!)
        val seasonNumber = when (musicType) {
            MusicTypeV3.OP -> opCue?.season ?: extractStandaloneSeason(fullAnalysisContext)
            MusicTypeV3.ED -> edCue?.season ?: extractStandaloneSeason(fullAnalysisContext)
            else -> extractStandaloneSeason(fullAnalysisContext)
        }
        val openingNumber = if (musicType == MusicTypeV3.OP) opCue?.number else null
        val endingNumber = if (musicType == MusicTypeV3.ED) edCue?.number else null

        // 7. Clean Song Title & Artist + Featured Artists
        val rawSongTitleCandidate = selectCleanSongTitle(
            metaTitle = metaVersion?.cleaned?.takeIf { !isGenericOrRawFilenameTitle(it, baseFileName) },
            filenameCandidate = parsedFilenameParts.songTitle,
            opCue = opCue,
            edCue = edCue,
            workTitle = resolvedWorkTitle
        )
        val (titleWithoutInlineFeat, inlineFeatArtists) = extractInlineFeaturedArtists(rawSongTitleCandidate)
        val cleanTitle = cleanTitleNoise(titleWithoutInlineFeat)
            .ifBlank { cleanTitleNoise(fileVersion.cleaned) }
            .ifBlank { baseFileName }

        val rawArtistCandidate = metaArtist?.takeIf { it.isNotBlank() }
            ?: parsedFilenameParts.artist
            ?: metaAlbumArtist?.takeIf { it.isNotBlank() && !it.equals("Various Artists", ignoreCase = true) }

        val (primaryArtist, splitFeats) = if (!rawArtistCandidate.isNullOrBlank()) {
            splitArtistsAndCollaborations(V3NormalizationEngine.normalizeForAnalysis(rawArtistCandidate))
        } else {
            null to emptyList()
        }
        val allFeatured = (splitFeats + inlineFeatArtists)
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals(primaryArtist, ignoreCase = true) }
            .distinct()

        // Never treat a known Anime/Film title as Artist
        val sanitizedPrimaryArtist = primaryArtist?.takeUnless { a ->
            resolvedWorkTitle != null && V3NormalizationEngine.foldForComparison(a) ==
                V3NormalizationEngine.foldForComparison(resolvedWorkTitle)
        }

        // 8. Provenance & Confidence calculation
        val hasMetaSignals = !metaTitle.isNullOrBlank() || !metaArtist.isNullOrBlank() || !metaAlbum.isNullOrBlank()
        val metadataSource = if (hasMetaSignals) (metaSourceLabel?.takeIf { it.isNotBlank() } ?: "AudioTags") else "None"
        val filenameSource = fileName.ifBlank { "Filename" }

        val finalWorkType = if (workType == WorkTypeV3.UNKNOWN && !sanitizedPrimaryArtist.isNullOrBlank()) {
            WorkTypeV3.ARTIST
        } else {
            workType
        }

        var confidence = 0.25f
        if (cleanTitle.isNotBlank() && !cleanTitle.equals(baseFileName, ignoreCase = true)) confidence += 0.18f
        if (!sanitizedPrimaryArtist.isNullOrBlank()) confidence += 0.20f
        if (musicType != MusicTypeV3.STANDARD) confidence += 0.15f
        if (!resolvedWorkTitle.isNullOrBlank()) confidence += 0.15f
        if (openingNumber != null || endingNumber != null) confidence += 0.05f
        if (hasMetaSignals && parsedFilenameParts.songTitle != null) confidence += 0.05f

        val ambiguous = (musicType == MusicTypeV3.STANDARD && sanitizedPrimaryArtist.isNullOrBlank()) ||
            ((musicType == MusicTypeV3.OP || musicType == MusicTypeV3.ED) && resolvedWorkTitle.isNullOrBlank())

        return StructuredTrackAnalysis(
            originalFilename = fileName,
            normalizedFilename = normalizedFile,
            title = cleanTitle,
            artist = sanitizedPrimaryArtist?.takeIf { it.isNotBlank() },
            featuredArtists = allFeatured,
            workTitle = resolvedWorkTitle,
            workType = finalWorkType,
            musicType = musicType,
            openingNumber = openingNumber,
            endingNumber = endingNumber,
            seasonNumber = seasonNumber,
            album = metaAlbum?.takeIf { it.isNotBlank() },
            composer = metaComposer?.takeIf { it.isNotBlank() },
            version = resolvedVersion,
            confidenceScore = (confidence * 100f).toInt().coerceIn(0, 100),
            metadataSource = metadataSource,
            filenameSource = filenameSource,
            diagnostics = if (ambiguous) listOf("ambiguous") else emptyList()
        )
    }

    private fun parseOpeningCue(text: String): ThemeCue? {
        if (text.isBlank()) return null
        for ((index, regex) in opPatterns.withIndex()) {
            val match = regex.find(text) ?: continue
            val season = if (index == 0) match.groupValues.getOrNull(1)?.toIntOrNull() else null
            val number = when (index) {
                0 -> match.groupValues.getOrNull(2)?.toIntOrNull()
                else -> match.groupValues.getOrNull(1)?.toIntOrNull()
            }
            return ThemeCue(
                musicType = MusicTypeV3.OP,
                number = number,
                season = season,
                rawMatched = match.value
            )
        }
        return null
    }

    private fun parseEndingCue(text: String): ThemeCue? {
        if (text.isBlank()) return null
        for ((index, regex) in edPatterns.withIndex()) {
            val match = regex.find(text) ?: continue
            val season = if (index == 0) match.groupValues.getOrNull(1)?.toIntOrNull() else null
            val number = when (index) {
                0 -> match.groupValues.getOrNull(2)?.toIntOrNull()
                else -> match.groupValues.getOrNull(1)?.toIntOrNull()
            }
            return ThemeCue(
                musicType = MusicTypeV3.ED,
                number = number,
                season = season,
                rawMatched = match.value
            )
        }
        return null
    }

    private fun parseInsertCue(text: String): ThemeCue? {
        val m = insertCueRegex.find(text) ?: return null
        return ThemeCue(musicType = MusicTypeV3.INSERT_SONG, rawMatched = m.value)
    }

    private fun extractStandaloneSeason(text: String): Int? {
        val m = seasonStandaloneRegex.find(text) ?: return null
        return (m.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?: m.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() })?.toIntOrNull()
    }

    private fun extractVersion(text: String): VersionExtraction {
        val found = mutableListOf<String>()
        var cleaned = text
        versionBracketRegex.findAll(text).forEach { m ->
            val v = m.groupValues.getOrNull(1)?.trim().orEmpty()
            if (v.isNotBlank()) found += normalizeVersionLabel(v)
        }
        cleaned = cleaned.replace(versionBracketRegex, " ")

        val suffixMatch = inlineVersionSuffixRegex.find(cleaned)
        if (suffixMatch != null) {
            val v = suffixMatch.groupValues.getOrNull(1)?.trim().orEmpty()
            if (v.isNotBlank()) found += normalizeVersionLabel(v)
            cleaned = cleaned.removeRange(suffixMatch.range)
        }
        return VersionExtraction(
            version = found.distinct().takeIf { it.isNotEmpty() }?.joinToString(" • "),
            cleaned = cleaned.replace(Regex("""\s+"""), " ").trim()
        )
    }

    private fun normalizeVersionLabel(raw: String): String {
        val low = raw.trim().lowercase(Locale.ROOT)
        return when {
            low.contains("tv") && low.contains("size") -> "TV Size"
            low.contains("sped") -> "Sped Up"
            low.contains("slowed") -> if (low.contains("reverb")) "Slowed + Reverb" else "Slowed"
            low.contains("nightcore") -> "Nightcore"
            low.contains("remix") -> "Remix"
            low.contains("acoustic") -> "Acoustic"
            low.contains("orchestral") -> "Orchestral Version"
            low.contains("piano") -> "Piano Version"
            low.contains("instrumental") || low.startsWith("inst") || low.contains("off vocal") -> "Instrumental"
            low.contains("creditless") -> "Creditless"
            low.contains("alternate") -> raw.trim().replaceFirstChar { it.uppercaseChar() }
            low.startsWith("full") -> "Full"
            low.startsWith("live") -> "Live"
            else -> raw.trim()
        }
    }

    private fun inferWorkTypeFromOstContext(context: String, genre: String?): WorkTypeV3 {
        val low = "$context ${genre.orEmpty()}".lowercase(Locale.ROOT)
        return when {
            low.contains("film") || low.contains("movie") || low.contains("motion picture") -> WorkTypeV3.FILM
            low.contains("series") || low.contains("série") || low.contains("tv show") || low.contains("season") -> WorkTypeV3.SERIES
            low.contains("anime") || low.contains("j-pop") || low.contains("anison") ||
                low.contains("劇伴") || low.contains("サウンドトラック") -> WorkTypeV3.ANIME
            else -> WorkTypeV3.ANIME
        }
    }

    private data class ParsedFilenameSegments(
        val segments: List<String>,
        val artist: String?,
        val songTitle: String?
    )

    private fun parseFilenameSegments(cleanedFile: String, knownWork: String?): ParsedFilenameSegments {
        val noLeadNum = cleanedFile.replace(trackLeadNumRegex, "").trim()

        // 1. "[Artist] Title" pattern
        val bracketLeadMatch = Regex("""^\[([^\]]+)\]\s*(.+)$""").find(noLeadNum)
        if (bracketLeadMatch != null) {
            val left = bracketLeadMatch.groupValues[1].trim()
            val right = bracketLeadMatch.groupValues[2].trim()
            val leftIsWork = V3NormalizationEngine.resolveWorkAlias(left) != null ||
                (knownWork != null && left.equals(knownWork, ignoreCase = true))
            if (!leftIsWork) {
                return ParsedFilenameSegments(listOf(left, right), artist = left, songTitle = right)
            }
        }

        // 2. Separator splitting: " - ", " _ ", "__", " | ", " ~ "
        val rawSegments = when {
            noLeadNum.contains(" - ") -> noLeadNum.split(Regex("""\s+-\s+"""))
            noLeadNum.contains("__") -> noLeadNum.split(Regex("""_{2,}"""))
            noLeadNum.contains(" | ") -> noLeadNum.split(Regex("""\s*\|\s*"""))
            noLeadNum.count { it == '_' } >= 1 && !noLeadNum.contains(' ') -> {
                // "Artist_Song_Title" or "Artist_Title": treat first underscore split carefully if only 1-2 segments
                val parts = noLeadNum.split("_")
                if (parts.size == 2) parts else listOf(parts.first(), parts.drop(1).joinToString(" "))
            }
            else -> listOf(noLeadNum)
        }.map { it.replace('_', ' ').trim() }.filter { it.isNotBlank() }

        if (rawSegments.size == 1) {
            return ParsedFilenameSegments(rawSegments, artist = null, songTitle = rawSegments.first())
        }

        // Filter segments that are purely cues (e.g. "OP 20", "OST", "Opening 1") or known work titles
        val meaningful = mutableListOf<String>()
        rawSegments.forEach { seg ->
            val isPureCue = Regex(
                """(?i)^(?:(?:official|creditless|tv\s*size|full|alternate|season\s*\d+|saison\s*\d+|s\d+)\s*)*(?:op|opening|ed|ending|ost|soundtrack|original\s+soundtrack|insert\s*song|bgm)\s*(?:#?\d{1,2})?$"""
            ).matches(seg)
            val isKnownWork = V3NormalizationEngine.resolveWorkAlias(seg) != null &&
                V3NormalizationEngine.foldForComparison(seg) ==
                V3NormalizationEngine.foldForComparison(knownWork ?: seg)
            if (!isPureCue && !isKnownWork) {
                meaningful += seg
            }
        }

        val artist: String?
        val title: String?
        when (meaningful.size) {
            0 -> {
                artist = null
                title = rawSegments.lastOrNull()
            }
            1 -> {
                artist = null
                title = meaningful.first()
            }
            else -> {
                // Usually "Artist - Title" or "Title - Artist" if OP/ED already preceded it;
                // Keep standard convention: if first segment looks like work+cue, take rest; otherwise first is artist, second is title
                artist = meaningful.first()
                title = meaningful[1]
            }
        }
        return ParsedFilenameSegments(rawSegments, artist = artist, songTitle = title)
    }

    private fun extractWorkTitleFromStructure(
        segments: List<String>,
        metaAlbum: String?,
        metaGrouping: String?,
        folderLeaf: String?
    ): String? {
        metaGrouping?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        if (!metaAlbum.isNullOrBlank()) {
            val cleanedAlbum = metaAlbum
                .replace(Regex("""(?i)\s*(?:\(|\[)?(?:original\s+motion\s+picture\s+soundtrack|original\s+soundtrack|original\s+score|soundtrack|ost)(?:\)|\])?\s*$"""), "")
                .trim()
            if (cleanedAlbum.isNotBlank() && cleanedAlbum.length >= 2) {
                return cleanedAlbum
            }
        }
        if (segments.size >= 2) {
            val first = segments.first()
            val stripped = first
                .replace(Regex("""(?i)\b(?:season|saison|s)\s*\d+\b"""), "")
                .replace(Regex("""(?i)\b(?:op|opening|ed|ending|ost|soundtrack|bgm|film|movie|series|s[ée]rie)\b\s*\d*"""), "")
                .trim()
            if (stripped.length >= 2) return stripped
        }
        if (!folderLeaf.isNullOrBlank()) {
            val cleanedFolder = folderLeaf
                .replace('_', ' ')
                .replace(Regex("""(?i)\b(?:ost|soundtrack|openings?|endings?|anime)\b"""), "")
                .trim()
            if (cleanedFolder.length >= 2 && cleanedFolder.lowercase(Locale.ROOT) !in genericFolders) {
                return cleanedFolder
            }
        }
        return null
    }

    private fun selectCleanSongTitle(
        metaTitle: String?,
        filenameCandidate: String?,
        opCue: ThemeCue?,
        edCue: ThemeCue?,
        workTitle: String?
    ): String {
        val candidate = metaTitle ?: filenameCandidate.orEmpty()
        var out = candidate
        if (workTitle != null && out.contains(workTitle, ignoreCase = true) && out.length > workTitle.length + 3) {
            out = out.replace(Regex(Regex.escape(workTitle), RegexOption.IGNORE_CASE), " ")
        }
        if (opCue != null && out.contains(opCue.rawMatched.trim(), ignoreCase = true) && out.length > opCue.rawMatched.length + 2) {
            out = out.replace(opCue.rawMatched.trim(), " ", ignoreCase = true)
        }
        if (edCue != null && out.contains(edCue.rawMatched.trim(), ignoreCase = true) && out.length > edCue.rawMatched.length + 2) {
            out = out.replace(edCue.rawMatched.trim(), " ", ignoreCase = true)
        }
        return out.replace(Regex("""^[\s\-_:–—]+|[\s\-_:–—]+$"""), "").trim()
            .ifBlank { candidate.trim() }
    }

    private fun cleanTitleNoise(raw: String): String {
        return raw
            .replace(Regex("""(?i)\b(?:official\s+(?:audio|video|opening|ending)|creditless|full\s+opening|full\s+ending)\b"""), " ")
            .replace(ostCueRegex, " ")
            .replace(insertCueRegex, " ")
            .replace(Regex("""\(\s*\)|\[\s*\]"""), " ")
            .replace(Regex("""^[\s\-_:–—]+|[\s\-_:–—]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun extractInlineFeaturedArtists(title: String): Pair<String, List<String>> {
        // Also handle "(feat. XYZ)" inside parentheses
        val parenFeat = Regex("""(?i)\((?:feat\.?|ft\.?|featuring|cv\.?)\s+([^)]+)\)""").find(title)
        if (parenFeat != null) {
            val featRaw = parenFeat.groupValues[1]
            val cleanedTitle = title.removeRange(parenFeat.range).trim()
            val (p, f) = splitArtistsAndCollaborations(featRaw)
            return cleanedTitle to (listOfNotNull(p) + f)
        }
        val inlineMatch = inlineFeatRegex.find(title)
        if (inlineMatch != null) {
            val featRaw = inlineMatch.groupValues[1]
            val cleanedTitle = title.removeRange(inlineMatch.range).trim()
            val (p, f) = splitArtistsAndCollaborations(featRaw)
            return cleanedTitle to (listOfNotNull(p) + f)
        }
        return title to emptyList()
    }

    fun splitArtistsAndCollaborations(raw: String): Pair<String?, List<String>> {
        val clean = raw.trim()
        if (clean.isBlank()) return null to emptyList()
        val parts = clean.split(collabSplitRegex)
            .map { it.trim().trim('(', ')', '[', ']') }
            .filter { it.isNotBlank() }
        if (parts.isEmpty()) return null to emptyList()
        return parts.first() to parts.drop(1).distinct()
    }

    private fun isGenericOrRawFilenameTitle(metaTitle: String, rawBaseFileName: String): Boolean {
        val clean = metaTitle.trim()
        return clean.isBlank() ||
            clean.equals(rawBaseFileName.trim(), ignoreCase = true) ||
            Regex("""^(?:track|piste|audio)\s*\d+$""", RegexOption.IGNORE_CASE).matches(clean)
    }
}
