package com.example.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.TrackEntity
import com.example.domain.model.AnimePlaylistGroup
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.WorkCategory
import com.example.ui.components.IdentificationFilterBar
import com.example.ui.components.matchesIdentificationFilter
import com.example.ui.components.rememberPersistedLazyListState
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.OstCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.VinylAmber

@Composable
internal fun WorkDetailView(
    group: AnimePlaylistGroup,
    allLibraryTracks: List<TrackEntity>,
    isSearching: Boolean,
    isSyncingCatalog: Boolean,
    identificationFilter: IdentificationFilter,
    onSelectIdentificationFilter: (IdentificationFilter) -> Unit,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlaySection: (List<TrackEntity>, Int) -> Unit,
    onPlaySingleTrack: (TrackEntity) -> Unit,
    onReIdentify: () -> Unit,
    onRefreshCatalog: () -> Unit,
    onOpenCatalogPicker: (CatalogTrackEntity) -> Unit,
    onUnlinkCatalog: (Long) -> Unit,
    onOpenArtist: ((String) -> Unit)?,
    onEdit: () -> Unit,
    onDeleteProfile: () -> Unit,
    onOpenAddTrack: () -> Unit,
    onEditTrackRole: (TrackEntity) -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit,
    onRemoveTrack: (TrackEntity) -> Unit,
    savedScrollPositions: Map<String, ScrollPositionState>,
    onSaveScroll: (String, Int, Int) -> Unit
) {
    var detailTrackQuery by rememberSaveable(group.animeTitle, group.workCategory) { mutableStateOf("") }
    val q = detailTrackQuery.trim().lowercase()
    val filteredOpenings = remember(group.openings, q, identificationFilter) {
        group.openings.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) &&
                (q.isEmpty() || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q) || t.fileName.lowercase().contains(q))
        }
    }
    val filteredEndings = remember(group.endings, q, identificationFilter) {
        group.endings.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) &&
                (q.isEmpty() || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q) || t.fileName.lowercase().contains(q))
        }
    }
    val filteredInsertSongs = remember(group.insertSongs, q, identificationFilter) {
        group.insertSongs.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) &&
                (q.isEmpty() || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q) || t.fileName.lowercase().contains(q))
        }
    }
    val filteredOsts = remember(group.osts, q, identificationFilter) {
        group.osts.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) &&
                (q.isEmpty() || t.title.lowercase().contains(q) || t.artist.lowercase().contains(q) || t.fileName.lowercase().contains(q))
        }
    }
    val isAnime = group.workCategory == WorkCategory.ANIME
    val tracksById = remember(allLibraryTracks) { allLibraryTracks.associateBy { it.id } }
    val scopedCatalogs = remember(group.catalogTracks, isAnime, q, tracksById) {
        group.catalogTracks.filter { item ->
            val allowedByType = if (isAnime) true else (item.themeType == null || item.themeType == AnimeThemeType.OST)
            if (!allowedByType) return@filter false
            if (q.isEmpty()) return@filter true
            val matchedTrack = item.matchedTrackId?.let { tracksById[it] }
            item.title.lowercase().contains(q) ||
                item.artistCredit.lowercase().contains(q) ||
                (item.episodeNote?.lowercase()?.contains(q) == true) ||
                (matchedTrack?.fileName?.lowercase()?.contains(q) == true) ||
                (matchedTrack?.title?.lowercase()?.contains(q) == true)
        }
    }
    val matchedCatalogs = remember(scopedCatalogs) { scopedCatalogs.filter { it.matchedTrackId != null } }
    val unmatchedCatalogs = remember(scopedCatalogs) { scopedCatalogs.filter { it.matchedTrackId == null } }

    val fallbackIcon = when (group.workCategory) {
        WorkCategory.ANIME -> Icons.Rounded.AutoAwesome
        WorkCategory.SERIES -> Icons.Rounded.LiveTv
        WorkCategory.FILM -> Icons.Rounded.Movie
    }
    val detailListState = rememberPersistedLazyListState(
        scrollKey = "work_detail_${group.workCategory.name.lowercase()}_${group.animeTitle.trim().lowercase()}",
        savedPositions = savedScrollPositions,
        itemCount = group.totalCount + scopedCatalogs.size + 6,
        onSaveScroll = onSaveScroll
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("anime_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
            }
            Text(
                text = group.animeTitle,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onReIdentify, modifier = Modifier.testTag("anime_detail_relaunch_btn")) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser")
            }
            IconButton(onClick = onEdit, modifier = Modifier.testTag("anime_detail_edit_btn")) {
                Icon(Icons.Rounded.Edit, contentDescription = "Modifier")
            }
            IconButton(onClick = onDeleteProfile, modifier = Modifier.testTag("anime_detail_delete_btn")) {
                Icon(Icons.Rounded.Delete, contentDescription = "Supprimer cette fiche", tint = MaterialTheme.colorScheme.error)
            }
            if (group.allTracks.isNotEmpty()) {
                IconButton(onClick = onPlayAll, modifier = Modifier.testTag("anime_detail_play_all_btn")) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Tout lire", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), thickness = 0.5.dp)

        LazyColumn(
            state = detailListState,
            contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProfileCoverArt(
                                localPath = group.imageLocalPath,
                                remoteUrl = group.imageRemoteUrl,
                                fallbackIcon = fallbackIcon,
                                contentDescription = group.animeTitle,
                                size = 104.dp,
                                cornerRadius = 20.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = group.animeTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = StudioCyan
                                )
                                val meta = listOfNotNull(
                                    group.mediaType?.takeIf { it.isNotBlank() } ?: group.workCategory.singularFr,
                                    "${group.totalCount} son(s)"
                                ).joinToString(" • ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ProfileCompletenessGauge(
                            completeness = group.completeness,
                            isSearching = isSearching
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenAddTrack,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("anime_add_track_btn")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ajouter un son")
                            }
                            OutlinedButton(
                                onClick = onEdit,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("anime_edit_info_btn")
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Modifier")
                            }
                        }
                    }
                }
            }

            if (group.totalCount > 0 || scopedCatalogs.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (detailTrackQuery.isEmpty()) {
                                    Text(
                                        text = "Rechercher un son dans ${group.animeTitle}…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = detailTrackQuery,
                                    onValueChange = { detailTrackQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("work_detail_track_search")
                                )
                            }
                            if (detailTrackQuery.isNotEmpty()) {
                                IconButton(onClick = { detailTrackQuery = "" }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Effacer", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (group.totalCount > 0) {
                item {
                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = onSelectIdentificationFilter,
                        testTagPrefix = "work_detail_id_filter"
                    )
                }
            }

            if (group.totalCount == 0 && scopedCatalogs.isEmpty()) {
                item {
                    Text(
                        text = if (isAnime) {
                            "Aucun son associé. Appuyez sur « Ajouter un son » pour associer un Opening, un Ending ou un OST."
                        } else {
                            "Aucun OST associé. Appuyez sur « Ajouter un son » pour associer des OST depuis vos fichiers locaux."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            }

            if (isAnime && filteredOpenings.isNotEmpty()) {
                item {
                    Text(
                        text = "Openings (${filteredOpenings.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioCyan
                    )
                }
                items(filteredOpenings.size, key = { idx -> "op_${filteredOpenings[idx].id}" }) { idx ->
                    val track = filteredOpenings[idx]
                    WorkTrackRowWithActions(
                        prefix = track.animeThemeNumber?.let { "OP$it" } ?: "OP",
                        track = track,
                        allowRoleEdit = true,
                        onPlay = { onPlaySection(filteredOpenings, idx) },
                        onOpenArtist = onOpenArtist,
                        onEditRole = { onEditTrackRole(track) },
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            if (isAnime && filteredEndings.isNotEmpty()) {
                item {
                    Text(
                        text = "Endings (${filteredEndings.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = VinylAmber
                    )
                }
                items(filteredEndings.size, key = { idx -> "ed_${filteredEndings[idx].id}" }) { idx ->
                    val track = filteredEndings[idx]
                    WorkTrackRowWithActions(
                        prefix = track.animeThemeNumber?.let { "ED$it" } ?: "ED",
                        track = track,
                        allowRoleEdit = true,
                        onPlay = { onPlaySection(filteredEndings, idx) },
                        onOpenArtist = onOpenArtist,
                        onEditRole = { onEditTrackRole(track) },
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            if (isAnime && filteredInsertSongs.isNotEmpty()) {
                item {
                    Text(
                        text = "Insert Songs (${filteredInsertSongs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = ConfidenceMint
                    )
                }
                items(filteredInsertSongs.size, key = { idx -> "ins_${filteredInsertSongs[idx].id}" }) { idx ->
                    val track = filteredInsertSongs[idx]
                    WorkTrackRowWithActions(
                        prefix = "Insert",
                        track = track,
                        allowRoleEdit = true,
                        onPlay = { onPlaySection(filteredInsertSongs, idx) },
                        onOpenArtist = onOpenArtist,
                        onEditRole = { onEditTrackRole(track) },
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            if (filteredOsts.isNotEmpty()) {
                item {
                    Text(
                        text = "OST (${filteredOsts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = OstCoral
                    )
                }
                items(filteredOsts.size, key = { idx -> "ost_${filteredOsts[idx].id}" }) { idx ->
                    val track = filteredOsts[idx]
                    WorkTrackRowWithActions(
                        prefix = "OST",
                        track = track,
                        allowRoleEdit = isAnime,
                        onPlay = { onPlaySection(filteredOsts, idx) },
                        onOpenArtist = onOpenArtist,
                        onEditRole = { onEditTrackRole(track) },
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            item {
                CatalogSectionHeader(
                    title = "Catalogue & correspondances",
                    matchedCount = matchedCatalogs.size,
                    unmatchedCount = unmatchedCatalogs.size,
                    isSyncing = isSyncingCatalog,
                    onRefresh = onRefreshCatalog
                )
            }

            if (matchedCatalogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Titres identifiés (${matchedCatalogs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = ConfidenceMint,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(matchedCatalogs.size, key = { idx -> "wcat_m_${matchedCatalogs[idx].id}" }) { idx ->
                    val item = matchedCatalogs[idx]
                    val matchedTrack = item.matchedTrackId?.let { tracksById[it] }
                    CatalogTrackRow(
                        item = item,
                        matchedTrack = matchedTrack,
                        showThemeBadge = true,
                        onPlayMatched = { matchedTrack?.let(onPlaySingleTrack) },
                        onOpenArtist = onOpenArtist,
                        onAssignLocalFile = { onOpenCatalogPicker(item) },
                        onUnlink = { onUnlinkCatalog(item.id) }
                    )
                }
            }

            if (unmatchedCatalogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Titres non identifiés (${unmatchedCatalogs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(unmatchedCatalogs.size, key = { idx -> "wcat_u_${unmatchedCatalogs[idx].id}" }) { idx ->
                    val item = unmatchedCatalogs[idx]
                    CatalogTrackRow(
                        item = item,
                        matchedTrack = null,
                        showThemeBadge = true,
                        onPlayMatched = {},
                        onOpenArtist = onOpenArtist,
                        onAssignLocalFile = { onOpenCatalogPicker(item) },
                        onUnlink = {}
                    )
                }
            }
        }
    }
}
