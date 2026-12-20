package com.example.data.recognition

import com.example.data.local.CatalogTrackEntity
import com.example.data.local.InternalConflictAuditEntity
import com.example.data.local.TrackEntity
import com.example.data.local.lockedManualFields
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.ManualLockField
import com.example.domain.model.NameSimilarity
import com.example.domain.model.RecognitionMode
import com.example.domain.model.WorkTypeV3

/**
 * Exécute en local (zéro réseau, 100 % offscreen) les deux trackers complémentaires :
 * - Tracker 2 : Détection et dissociation automatique des conflits inter-artistes
 *   (ex. titre identifié pour Ado alors qu'il appartient déjà à FLOW).
 * - Tracker 3 : Vérification de cohérence purement locale sur les informations trouvées
 *   automatiquement (inversions Artiste <-> Titre, bruit technique, titres tronqués).
 */
object LocalConflictTrackers {

    data class CrossArtistResolution(
        val updatedTracks: List<TrackEntity>,
        val clearedCatalogItems: List<CatalogTrackEntity>,
        val auditEntries: List<InternalConflictAuditEntity>
    )

    data class LocalConsistencyResolution(
        val updatedTracks: List<TrackEntity>,
        val auditEntries: List<InternalConflictAuditEntity>
    )

    private val promoNoiseArtistRegex = Regex(
        """(?i)(?:\[(?:op|ed|ost|flac|mp3|320kbps|official|mv|pv|hq|hd|sub|vostfr)[^]]*]|\((?:official\s*(?:video|audio|mv)?|lyrics?|paroles?|tv\s*size|full|nightcore|sped\s*up|slowed(?:\s*\+\s*reverb)?)\)|\b(?:youtube|ytmp3|snaptube|vidmate|www\.[^\s]+)\b)"""
    )

    /**
     * Tracker 2 : Dissocie automatiquement tout son identifié ou lié à un artiste
     * alors qu'il appartient déjà à un autre artiste (tags/verrou/catalogue plus fort),
     * tout en respectant les vraies collaborations créditant les deux artistes.
     */
    fun resolveCrossArtistConflicts(
        tracks: List<TrackEntity>,
        catalogItems: List<CatalogTrackEntity>,
        artistMatchesFn: (String, String) -> Boolean
    ): CrossArtistResolution {
        val tracksById = tracks.associateBy { it.id }.toMutableMap()
        val updatedTracks = mutableMapOf<Long, TrackEntity>()
        val clearedCatalogs = mutableMapOf<Long, CatalogTrackEntity>()
        val audits = mutableListOf<InternalConflictAuditEntity>()

        fun currentTrack(id: Long): TrackEntity? = updatedTracks[id] ?: tracksById[id]

        val artistCatalogs = catalogItems.filter { it.ownerType == CatalogOwnerType.ARTIST && it.matchedTrackId != null }

        // A. Multiple ARTIST catalog entries claiming the same local track without collaboration credit
        artistCatalogs.groupBy { it.matchedTrackId!! }.forEach { (trackId, claimers) ->
            val track = currentTrack(trackId) ?: return@forEach
            if (claimers.size <= 1) return@forEach

            val rightful = pickRightfulCatalogOwner(track, claimers, artistMatchesFn)
            val rawFileCreditBlock = track.fileName.substringBeforeLast('.').substringBefore(" - ", "")
            claimers.forEach { cat ->
                if (cat.id != rightful.id) {
                    val catInCoCredit = (track.featuredArtists.isNotBlank() && artistMatchesFn(cat.ownerDisplayName, track.featuredArtists)) ||
                        (rawFileCreditBlock.isNotBlank() &&
                            artistMatchesFn(cat.ownerDisplayName, rawFileCreditBlock) &&
                            artistMatchesFn(rightful.ownerDisplayName, rawFileCreditBlock)) ||
                        (track.artist.contains(Regex("(?i)(?:feat\\.?|ft\\.?|&|,|\\bx\\b|\\bvs\\b)")) &&
                            artistMatchesFn(cat.ownerDisplayName, track.artist) &&
                            artistMatchesFn(rightful.ownerDisplayName, track.artist))
                    val conflictWithRightful = !artistMatchesFn(cat.ownerDisplayName, rightful.ownerDisplayName) && !catInCoCredit

                    if (conflictWithRightful) {
                        val cleanedCat = cat.copy(
                            matchedTrackId = null,
                            matchScore = 0,
                            isManualMatch = false,
                            updatedAt = System.currentTimeMillis()
                        )
                        clearedCatalogs[cleanedCat.id] = cleanedCat
                        audits += InternalConflictAuditEntity(
                            trackerType = "CROSS_ARTIST_CONFLICT",
                            entityKey = "${cat.ownerKey}->${rightful.ownerKey}",
                            detailsSummary = "Titre '${track.title}' dissocié de '${cat.ownerDisplayName}' (appartient à '${rightful.ownerDisplayName}')",
                            confidencePercent = 95,
                            actionTaken = "DISSOCIATED_CONFLICTING_CATALOG",
                            trackId = track.id
                        )
                    }
                }
            }
        }

        // B. Single catalog match pointing to a track already owned by a different artist
        artistCatalogs.forEach { cat ->
            if (clearedCatalogs.containsKey(cat.id)) return@forEach
            val trackId = cat.matchedTrackId ?: return@forEach
            val track = currentTrack(trackId) ?: return@forEach
            val localOwners = listOf(track.artist, track.albumArtist)
                .map { it.trim() }
                .filter { it.isNotBlank() && !isPlaceholderArtist(it) }

            val locks = track.lockedManualFields()
            val lockedToOther = ManualLockField.ARTIST in locks &&
                track.artist.isNotBlank() &&
                !trackCreditsArtist(track, cat.ownerDisplayName, artistMatchesFn)

            val trackAlreadyOwnedByDifferentArtist = localOwners.isNotEmpty() &&
                !trackCreditsArtist(track, cat.ownerDisplayName, artistMatchesFn)

            if (lockedToOther || (trackAlreadyOwnedByDifferentArtist && !cat.isManualMatch)) {
                val cleanedCat = cat.copy(
                    matchedTrackId = null,
                    matchScore = 0,
                    isManualMatch = false,
                    updatedAt = System.currentTimeMillis()
                )
                clearedCatalogs[cleanedCat.id] = cleanedCat
                audits += InternalConflictAuditEntity(
                    trackerType = "CROSS_ARTIST_CONFLICT",
                    entityKey = "${cat.ownerKey}|${track.artist.lowercase()}",
                    detailsSummary = "Association '${cat.ownerDisplayName}' dissociée de '${track.title}' (déjà lié à '${track.artist}')",
                    confidencePercent = 94,
                    actionTaken = "DISSOCIATED_EXISTING_ARTIST_TRACK",
                    trackId = track.id
                )
            } else if (cat.isManualMatch &&
                track.artist.isNotBlank() &&
                !artistMatchesFn(cat.ownerDisplayName, track.artist) &&
                ManualLockField.ARTIST !in locks
            ) {
                // If catalog link IS user-confirmed manual match for track with stale auto artist, promote owner to track
                val promoted = track.copy(artist = cat.ownerDisplayName)
                updatedTracks[track.id] = promoted
                audits += InternalConflictAuditEntity(
                    trackerType = "CROSS_ARTIST_CONFLICT",
                    entityKey = cat.ownerKey,
                    detailsSummary = "Artiste '${track.artist}' corrigé vers lien manuel '${cat.ownerDisplayName}' sur '${track.title}'",
                    confidencePercent = 92,
                    actionTaken = "REALIGNED_TRACK_TO_MANUAL_CATALOG",
                    trackId = track.id
                )
            }
        }

        // C. Track auto-identified under Artist A while local filename/V3 cues unambiguously name Artist B
        tracks.forEach { baseTrack ->
            val track = currentTrack(baseTrack.id) ?: return@forEach
            val locks = track.lockedManualFields()
            if (ManualLockField.ARTIST in locks || track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER) {
                return@forEach
            }
            if (track.artist.isBlank()) return@forEach

            // Parse from filename/folder cues without letting stale auto track.artist shadow the file's own artist
            val parsed = V3TrackParsingEngine.analyzeTrack(
                track.copy(artist = "", albumArtist = "", featuredArtists = "")
            )
            val filenameArtist = parsed.artist.orEmpty().trim()
            if (filenameArtist.isBlank() || isPlaceholderArtist(filenameArtist)) return@forEach

            // Check ONLY strong explicit "Artist - Title" file convention contradicting auto-resolved track.artist
            val hasExplicitDashPattern = track.fileName.substringBeforeLast('.').contains(" - ")
            if (!hasExplicitDashPattern) return@forEach

            val sameArtist = artistMatchesFn(filenameArtist, track.artist) ||
                artistMatchesFn(track.artist, filenameArtist) ||
                trackCreditsArtist(track, filenameArtist, artistMatchesFn)

            if (!sameArtist && parsed.title.isNotBlank() &&
                NameSimilarity.normalize(parsed.title) == NameSimilarity.normalize(track.title)
            ) {
                // Ensure the track isn't backed by a valid manual catalog match for the current artist
                val hasManualConfirmForCurrent = artistCatalogs.any {
                    it.matchedTrackId == track.id &&
                        it.isManualMatch &&
                        artistMatchesFn(it.ownerDisplayName, track.artist)
                }
                if (!hasManualConfirmForCurrent) {
                    // Dissociate conflicting auto-identified artist links on catalogs
                    artistCatalogs.filter {
                        it.matchedTrackId == track.id &&
                            !clearedCatalogs.containsKey(it.id) &&
                            artistMatchesFn(it.ownerDisplayName, track.artist) &&
                            !artistMatchesFn(it.ownerDisplayName, filenameArtist)
                    }.forEach { conflictingCat ->
                        clearedCatalogs[conflictingCat.id] = conflictingCat.copy(
                            matchedTrackId = null,
                            matchScore = 0,
                            isManualMatch = false,
                            updatedAt = System.currentTimeMillis()
                        )
                    }
                    val restored = track.copy(artist = filenameArtist)
                    updatedTracks[track.id] = restored
                    audits += InternalConflictAuditEntity(
                        trackerType = "CROSS_ARTIST_CONFLICT",
                        entityKey = "${track.artist.lowercase()}->${filenameArtist.lowercase()}",
                        detailsSummary = "Artiste auto '${track.artist}' contredit par le fichier local '$filenameArtist' pour '${track.title}'",
                        confidencePercent = 88,
                        actionTaken = "RESTORED_LOCAL_FILE_ARTIST",
                        trackId = track.id
                    )
                }
            }
        }

        return CrossArtistResolution(
            updatedTracks = updatedTracks.values.toList(),
            clearedCatalogItems = clearedCatalogs.values.toList(),
            auditEntries = audits
        )
    }

    /**
     * Tracker 3 : Revérifie uniquement avec les informations disponibles en local (sans réseau)
     * les incohérences de noms, inversions Titre ↔ Artiste et résidus parasites sur les pistes
     * identifiées automatiquement.
     */
    fun verifyLocalConsistency(
        tracks: List<TrackEntity>,
        workCorpus: AnimeArtistExclusionTracker.WorkForbiddenCorpus,
        artistMatchesFn: (String, String) -> Boolean
    ): LocalConsistencyResolution {
        val updatedList = mutableListOf<TrackEntity>()
        val audits = mutableListOf<InternalConflictAuditEntity>()

        for (track in tracks) {
            if (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER) continue
            if (FilenameCanonicalizer.isMarkedNonMusic(track.researchAttempts)) continue
            val locks = track.lockedManualFields()
            val structured = V3TrackParsingEngine.analyzeTrack(track)
            val filenameStructured = V3TrackParsingEngine.analyzeTrack(
                track.copy(
                    title = "",
                    artist = "",
                    albumArtist = "",
                    featuredArtists = "",
                    animeTitle = null,
                    ostWorkTitle = null
                )
            )

            var current = track
            val fixes = mutableListOf<String>()

            val fileArtist = filenameStructured.artist.orEmpty().trim()
            val fileTitle = filenameStructured.title.trim()

            // 1. Detect swapped Artist <-> Title relative to clean local "Artist - Title" structure
            if (ManualLockField.TITLE !in locks &&
                ManualLockField.ARTIST !in locks &&
                track.artist.isNotBlank() &&
                track.title.isNotBlank() &&
                fileArtist.isNotBlank() &&
                fileTitle.isNotBlank()
            ) {
                val strippedCurrentTitle = V3NormalizationEngine.stripTechnicalAndPromoNoise(
                    track.title.replace(promoNoiseArtistRegex, " ")
                ).replace(Regex("""\s+"""), " ").trim()
                val strippedCurrentArtist = V3NormalizationEngine.stripTechnicalAndPromoNoise(
                    track.artist.replace(promoNoiseArtistRegex, " ")
                ).replace(Regex("""\s+"""), " ").trim()

                val artistMatchesFileTitle = NameSimilarity.normalize(track.artist) == NameSimilarity.normalize(fileTitle) ||
                    NameSimilarity.normalize(strippedCurrentArtist) == NameSimilarity.normalize(fileTitle)
                val titleMatchesFileArtist = artistMatchesFn(track.title, fileArtist) ||
                    (strippedCurrentTitle.isNotBlank() && artistMatchesFn(strippedCurrentTitle, fileArtist))
                if (artistMatchesFileTitle && titleMatchesFileArtist &&
                    !artistMatchesFn(track.artist, fileArtist)
                ) {
                    current = current.copy(
                        title = fileTitle,
                        artist = fileArtist
                    )
                    fixes += "SWAPPED_ARTIST_TITLE"
                }
            }

            // 1b. « Alan Walker - Alone » enregistré comme artiste : le titre a fui dans le champ artiste
            if (ManualLockField.ARTIST !in locks && " - " in current.artist) {
                val leaked = current.artist
                val left = V3TrackParsingEngine.cleanArtistName(leaked)
                val resolved = when {
                    fileArtist.isNotBlank() && !isPlaceholderArtist(fileArtist) &&
                        (artistMatchesFn(left, fileArtist) || artistMatchesFn(fileArtist, left)) -> fileArtist
                    left.isNotBlank() && !isPlaceholderArtist(left) -> left
                    else -> fileArtist
                }
                if (resolved != leaked) {
                    // Si le titre était un résidu (« Lyrics », « HD »), la partie droite du champ artiste est le vrai titre
                    if (ManualLockField.TITLE !in locks && V3TrackParsingEngine.isNoiseOnlyTitle(current.title)) {
                        val right = leaked.substringAfter(" - ", "").trim()
                        val recovered = fileTitle.takeIf { it.isNotBlank() } ?: right
                        if (recovered.isNotBlank()) current = current.copy(title = recovered)
                    }
                    current = current.copy(artist = resolved)
                    fixes += "SPLIT_ARTIST_TITLE_LEAK"
                }
            }

            // 1c. Une œuvre (« My Hero Academia Season 6 », « Fairy Tail OP 23 ») prise pour un artiste
            if (ManualLockField.ARTIST !in locks && current.artist.isNotBlank()) {
                val workName = current.animeTitle ?: current.ostWorkTitle ?: structured.workTitle ?: filenameStructured.workTitle
                if (V3TrackParsingEngine.artistLooksLikeWork(current.artist, workName, themeContext = true)) {
                    val replacement = fileArtist.takeIf { it.isNotBlank() && !isPlaceholderArtist(it) &&
                        !V3TrackParsingEngine.artistLooksLikeWork(it, workName, themeContext = true) }.orEmpty()
                    if (replacement != current.artist) {
                        current = current.copy(artist = replacement)
                        fixes += "CLEARED_WORK_AS_ARTIST"
                    }
                }
            }

            // 1d. Titre réduit à un résidu technique (« Lyrics », « HD », « (256k) ») : reprendre le titre propre du fichier
            if (ManualLockField.TITLE !in locks && V3TrackParsingEngine.isNoiseOnlyTitle(current.title) &&
                fileTitle.isNotBlank() && !V3TrackParsingEngine.isNoiseOnlyTitle(fileTitle)
            ) {
                current = current.copy(title = fileTitle)
                fixes += "REPAIRED_NOISE_TITLE"
            }

            // 1e. Identité manifestement cassée (guillemets/crochets, mot de chaîne YouTube, « from the Netflix Film… ») :
            //     on reprend ce que le nom de fichier donne proprement, champ par champ, sans toucher aux champs verrouillés
            run {
                val fileTitleOk = fileTitle.isNotBlank() && !V3TrackParsingEngine.looksCorruptedIdentity("", fileTitle)
                val fileArtistOk = fileArtist.isNotBlank() && !isPlaceholderArtist(fileArtist) &&
                    !V3TrackParsingEngine.looksCorruptedIdentity(fileArtist, "")
                var changed = false
                if (ManualLockField.TITLE !in locks && V3TrackParsingEngine.looksCorruptedIdentity("", current.title) && fileTitleOk) {
                    val oldArtistWasTitle = NameSimilarity.normalize(current.artist) == NameSimilarity.normalize(fileTitle)
                    current = current.copy(title = fileTitle)
                    changed = true
                    if (oldArtistWasTitle && ManualLockField.ARTIST !in locks) {
                        current = current.copy(artist = if (fileArtistOk) fileArtist else "")
                    }
                }
                if (ManualLockField.ARTIST !in locks && V3TrackParsingEngine.looksCorruptedIdentity(current.artist, "")) {
                    val cleaned = V3TrackParsingEngine.cleanArtistName(current.artist)
                    val newArtist = when {
                        fileArtistOk && (cleaned.isBlank() || artistMatchesFn(fileArtist, cleaned) || artistMatchesFn(cleaned, fileArtist) ||
                            V3TrackParsingEngine.looksCorruptedIdentity(cleaned, "")) -> fileArtist
                        cleaned.isNotBlank() && !isPlaceholderArtist(cleaned) &&
                            !V3TrackParsingEngine.looksCorruptedIdentity(cleaned, "") -> cleaned
                        else -> ""
                    }
                    if (newArtist != current.artist) {
                        current = current.copy(artist = newArtist)
                        changed = true
                    }
                }
                if (changed) fixes += "REPARSED_CORRUPTED_IDENTITY"
            }

            // 1g. Titre encore brut (nom de fichier entier, « Série - Opening 8 No.1 », « Titre (256k) ») alors que le nom de fichier
            //     donne un titre propre CONTENU dans l'actuel : aucune information perdue, on garde le titre propre.
            run {
                if (ManualLockField.TITLE in locks || fileTitle.isBlank() ||
                    V3TrackParsingEngine.looksCorruptedIdentity("", fileTitle)) return@run
                val normCurrent = looseFold(current.title)
                val normFile = looseFold(fileTitle)
                if (normFile.length < 2 || normCurrent == normFile || !normCurrent.contains(normFile)) return@run
                val base = track.fileName.substringBeforeLast('.')
                val rawLike = normCurrent == looseFold(base) ||
                    normCurrent == looseFold(base.substringBeforeLast('.')) ||
                    themeCueInTitleRegex.containsMatchIn(current.title) ||
                    Regex("""(?i)\(\d{2,4}k\)|\(\d{3,4}p\)|creditless|lyrics?\b""").containsMatchIn(current.title)
                if (!rawLike) return@run
                val titleHadWork = filenameStructured.workTitle?.takeIf {
                    it.length >= 3 && looseFold(current.title).contains(looseFold(it))
                }
                // « Opening 4 » seul perdrait le nom de la série : on ne simplifie que si l'œuvre est conservée ailleurs
                if (pureThemeCueTitleRegex.matches(fileTitle.trim()) && titleHadWork == null && current.animeTitle.isNullOrBlank()) return@run
                current = current.copy(title = fileTitle)
                if (current.artist.isBlank() && ManualLockField.ARTIST !in locks && fileArtist.isNotBlank() &&
                    !isPlaceholderArtist(fileArtist) && !V3TrackParsingEngine.looksCorruptedIdentity(fileArtist, "")) {
                    current = current.copy(artist = fileArtist)
                }
                if (current.animeTitle.isNullOrBlank() && titleHadWork != null && ManualLockField.WORK !in locks) {
                    current = current.copy(animeTitle = titleHadWork)
                }
                fixes += "CLEANED_RAW_TITLE"
            }

            // 1f. « Zaho, Phil Greiss, Zehira Darabid, Phil Greiss » : participants en double
            if (ManualLockField.ARTIST !in locks && ", " in current.artist) {
                val parts = current.artist.split(", ").map { it.trim() }.filter { it.isNotEmpty() }
                val unique = parts.distinctBy { NameSimilarity.normalize(it) }
                if (unique.size < parts.size) {
                    current = current.copy(artist = unique.joinToString(", "))
                    fixes += "DEDUPED_ARTIST_PARTICIPANTS"
                }
            }

            // 2. Clean promo / technical noise / embedded "feat." leaking into track.artist
            if (ManualLockField.ARTIST !in locks && current.artist.isNotBlank()) {
                val rawArtist = current.artist
                val noPromo = V3NormalizationEngine.stripTechnicalAndPromoNoise(
                    rawArtist.replace(promoNoiseArtistRegex, " ")
                ).replace(Regex("""\s+"""), " ").trim()

                if (noPromo.isBlank() || isPlaceholderArtist(noPromo)) {
                    current = current.copy(artist = fileArtist.takeIf { !isPlaceholderArtist(it) }.orEmpty())
                    if (current.artist != rawArtist) fixes += "CLEANED_PLACEHOLDER_ARTIST"
                } else if (!noPromo.equals(rawArtist, ignoreCase = false) &&
                    NameSimilarity.normalize(noPromo).length >= 2
                ) {
                    current = current.copy(artist = noPromo)
                    fixes += "CLEANED_ARTIST_NOISE"
                }

                // Clear anime/work leakage in artist field if any remained
                val workSanitized = AnimeArtistExclusionTracker.sanitizeTrackIfArtistIsWork(current, workCorpus)
                if (workSanitized != null && workSanitized != current) {
                    current = workSanitized
                    fixes += "CLEARED_WORK_IN_ARTIST"
                }
            }

            // 2b. Artiste vide ou « Unknown » alors que le nom de fichier en donne un clairement
            if (ManualLockField.ARTIST !in locks &&
                (current.artist.isBlank() || isPlaceholderArtist(current.artist)) &&
                fileArtist.isNotBlank() && !isPlaceholderArtist(fileArtist)
            ) {
                current = current.copy(artist = fileArtist)
                fixes += "RESTORED_LOCAL_ARTIST"
            }

            // 2c. Titres hérités d'anciens scans (« Titre (256k) », « Titre_MQ.kgg », « Titre Lyrics »)
            if (ManualLockField.TITLE !in locks && current.title.isNotBlank()) {
                var cleanedTitle = V3TrackParsingEngine.cleanTrailingTitleNoise(FilenameCanonicalizer.canonicalize(current.title))
                // Titre = nom de fichier brut « Artiste - Titre » : ne garder que le titre
                if (fileArtist.isNotBlank() && fileTitle.isNotBlank() && " - " in cleanedTitle &&
                    artistMatchesFn(cleanedTitle.substringBefore(" - "), fileArtist)
                ) {
                    cleanedTitle = fileTitle
                }
                if (cleanedTitle.isNotBlank() &&
                    cleanedTitle != current.title &&
                    NameSimilarity.normalize(cleanedTitle).length >= 2
                ) {
                    current = current.copy(title = cleanedTitle)
                    fixes += "CLEANED_TITLE_NOISE"
                }
            }

            // 3. Repair generic/corrupted titles when local parser holds a clear clean title
            if (ManualLockField.TITLE !in locks && fileTitle.isNotBlank()) {
                val normCurrent = NameSimilarity.normalize(current.title)
                val isGenericTitle = normCurrent.isBlank() ||
                    normCurrent == "unknown" ||
                    normCurrent == "track" ||
                    Regex("""^(?:track|piste|audio|song|untitled)\s*\d*$""").matches(normCurrent)
                if (isGenericTitle) {
                    current = current.copy(title = fileTitle)
                    fixes += "REPAIRED_GENERIC_TITLE"
                }
            }

            // 4. Local work/mode consistency (e.g. animeTitle populated while mode stayed CLASSIC_MUSIC)
            if (ManualLockField.CATEGORY !in locks && current.recognitionMode == RecognitionMode.CLASSIC_MUSIC) {
                val inferredWorkType = structured.workType.takeIf { it != WorkTypeV3.UNKNOWN } ?: filenameStructured.workType
                val inferredWorkTitle = structured.workTitle ?: filenameStructured.workTitle
                val hasStrongWork = !current.animeTitle.isNullOrBlank() ||
                    (inferredWorkType == WorkTypeV3.ANIME &&
                        !inferredWorkTitle.isNullOrBlank() &&
                        (current.animeThemeType == AnimeThemeType.OPENING || current.animeThemeType == AnimeThemeType.ENDING))
                if (hasStrongWork) {
                    current = current.copy(
                        recognitionMode = RecognitionMode.ANIME,
                        animeTitle = current.animeTitle ?: inferredWorkTitle
                    )
                    fixes += "ALIGNED_ANIME_MODE"
                }
            }

            // 5. Fill empty featuredArtists / versionTag purely from local cues
            val localFeats = (structured.featuredArtists + filenameStructured.featuredArtists).distinct()
            if (ManualLockField.FEATURED !in locks && current.featuredArtists.isBlank() && localFeats.isNotEmpty()) {
                current = current.copy(featuredArtists = localFeats.joinToString(", "))
                fixes += "RESTORED_LOCAL_FEATS"
            }
            val localVersion = structured.version ?: filenameStructured.version
            if (ManualLockField.VERSION !in locks && current.versionTag.isNullOrBlank() && !localVersion.isNullOrBlank()) {
                current = current.copy(versionTag = localVersion)
                fixes += "RESTORED_LOCAL_VERSION"
            }

            if (current != track && fixes.isNotEmpty()) {
                updatedList += current
                audits += InternalConflictAuditEntity(
                    trackerType = "LOCAL_NAME_INCONSISTENCY",
                    entityKey = "${track.id}|${NameSimilarity.normalize(current.title)}",
                    detailsSummary = "Correction locale (${fixes.joinToString("+")}) sur '${track.fileName}'",
                    confidencePercent = 90,
                    actionTaken = fixes.joinToString(","),
                    trackId = track.id
                )
            }
        }

        return LocalConsistencyResolution(
            updatedTracks = updatedList,
            auditEntries = audits
        )
    }

    private val pureThemeCueTitleRegex =
        Regex("""(?i)^(?:(?:official|creditless|full|tv[\s-]?size)\s+)*(?:opening|ending|op|ed)\s*\d{0,2}(?:\s*v\d)?$""")

    private fun looseFold(text: String): String =
        text.lowercase().filter { it.isLetterOrDigit() }

    private val themeCueInTitleRegex =
        Regex("""(?i)(?<![\p{L}\p{N}])(?:opening|ending|op|ed)\s*\d{0,2}(?![\p{L}\p{N}])""")

    private fun pickRightfulCatalogOwner(
        track: TrackEntity,
        claimers: List<CatalogTrackEntity>,
        artistMatchesFn: (String, String) -> Boolean
    ): CatalogTrackEntity {
        val locks = track.lockedManualFields()
        val rawFileArtist = track.fileName.substringBeforeLast('.').substringBefore(" - ", "").trim()
        return claimers.maxWith(
            compareBy<CatalogTrackEntity>(
                { if (ManualLockField.ARTIST in locks && track.artist.isNotBlank() && artistMatchesFn(it.ownerDisplayName, track.artist)) 1 else 0 },
                { if (it.isManualMatch) 1 else 0 },
                { if (track.albumArtist.isNotBlank() && artistMatchesFn(it.ownerDisplayName, track.albumArtist)) 1 else 0 },
                { if (rawFileArtist.isNotBlank() && artistMatchesFn(it.ownerDisplayName, rawFileArtist)) 1 else 0 },
                { if (track.artist.isNotBlank() && artistMatchesFn(it.ownerDisplayName, track.artist)) 1 else 0 },
                { it.matchScore },
                { it.updatedAt }
            )
        )
    }

    private fun trackCreditsArtist(
        track: TrackEntity,
        ownerName: String,
        artistMatchesFn: (String, String) -> Boolean
    ): Boolean {
        return listOf(track.artist, track.featuredArtists, track.albumArtist, track.composer)
            .filter { it.isNotBlank() && !isPlaceholderArtist(it) }
            .any { artistMatchesFn(ownerName, it) }
    }

    private fun isPlaceholderArtist(raw: String): Boolean {
        val norm = raw.trim().lowercase()
        return norm.isBlank() ||
            norm == "unknown" ||
            norm == "<unknown>" ||
            norm == "unknown artist" ||
            norm == "artiste inconnu" ||
            norm == "various artists" ||
            norm == "various" ||
            norm == "va" ||
            norm == "v.a."
    }
}
