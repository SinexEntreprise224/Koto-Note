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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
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
import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.WorkCategory
import com.example.ui.components.IdentificationFilterBar
import com.example.ui.components.matchesIdentificationFilter
import com.example.ui.components.rememberPersistedLazyListState
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.VinylAmber

@Composable
internal fun ArtistDetailView(
    group: ArtistPlaylistGroup,
    allLibraryTracks: List<TrackEntity>,
    isSearching: Boolean,
    isSyncingCatalog: Boolean,
    identificationFilter: IdentificationFilter,
    onSelectIdentificationFilter: (IdentificationFilter) -> Unit,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onPlaySingleTrack: (TrackEntity) -> Unit,
    onReIdentify: () -> Unit,
    onRefreshCatalog: () -> Unit,
    onOpenCatalogPicker: (CatalogTrackEntity) -> Unit,
    onUnlinkCatalog: (Long) -> Unit,
    onOpenWork: ((String, WorkCategory?) -> Unit)?,
    onEdit: () -> Unit,
    onDeleteProfile: () -> Unit,
    onOpenAddTrack: () -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit,
    onRemoveTrack: (TrackEntity) -> Unit,
    savedScrollPositions: Map<String, ScrollPositionState>,
    onSaveScroll: (String, Int, Int) -> Unit
) {
    var trackSearchQuery by rememberSaveable(group.artistName) { mutableStateOf("") }
    val q = trackSearchQuery.trim().lowercase()
    val filteredTracks = remember(group.tracks, q, identificationFilter) {
        group.tracks.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) && (
                q.isEmpty() ||
                    t.title.lowercase().contains(q) ||
                    t.fileName.lowercase().contains(q) ||
                    (t.animeTitle?.lowercase()?.contains(q) == true) ||
                    (t.ostWorkTitle?.lowercase()?.contains(q) == true)
                )
        }
    }
    val tracksById = remember(allLibraryTracks) { allLibraryTracks.associateBy { it.id } }
    val scopedCatalogs = remember(group.catalogTracks, q, tracksById) {
        group.catalogTracks.filter { item ->
            if (q.isEmpty()) return@filter true
            val matchedTrack = item.matchedTrackId?.let { tracksById[it] }
            item.title.lowercase().contains(q) ||
                item.artistCredit.lowercase().contains(q) ||
                (matchedTrack?.fileName?.lowercase()?.contains(q) == true) ||
                (matchedTrack?.title?.lowercase()?.contains(q) == true)
        }
    }
    val matchedCatalogs = remember(scopedCatalogs) { scopedCatalogs.filter { it.matchedTrackId != null } }
    val unmatchedCatalogs = remember(scopedCatalogs) { scopedCatalogs.filter { it.matchedTrackId == null } }

    val detailListState = rememberPersistedLazyListState(
        scrollKey = "artist_detail_${group.artistName.trim().lowercase()}",
        savedPositions = savedScrollPositions,
        itemCount = filteredTracks.size + scopedCatalogs.size + 6,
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
                modifier = Modifier.testTag("artist_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour aux artistes")
            }
            Text(
                text = group.artistName,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!group.isCollab) {
                IconButton(onClick = onReIdentify, modifier = Modifier.testTag("artist_detail_relaunch_btn")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser")
                }
                IconButton(onClick = onEdit, modifier = Modifier.testTag("artist_detail_edit_btn")) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Modifier")
                }
                IconButton(onClick = onDeleteProfile, modifier = Modifier.testTag("artist_detail_delete_btn")) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Supprimer cet artiste", tint = MaterialTheme.colorScheme.error)
                }
            }
            if (group.tracks.isNotEmpty()) {
                IconButton(onClick = onPlayAll, modifier = Modifier.testTag("artist_detail_play_all_btn")) {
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
                                fallbackIcon = Icons.Rounded.Person,
                                contentDescription = group.artistName,
                                size = 96.dp,
                                cornerRadius = 48.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.artistName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = VinylAmber
                                )
                                Text(
                                    text = (if (group.isCollab) "Collaboration · " else "") + "${group.tracks.size} morceau(x)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!group.isCollab && group.collabPartners.isNotEmpty()) {
                                    Text(
                                        text = "Collabs : " + group.collabPartners.take(4)
                                            .joinToString(" · ") { (name, n) -> "$name ($n)" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("artist_detail_collab_partners")
                                    )
                                }
                            }
                        }

                        if (!group.isCollab) ProfileCompletenessGauge(
                            completeness = group.completeness,
                            isSearching = isSearching
                        )

                        if (!group.isCollab) Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenAddTrack,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("artist_add_track_btn")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ajouter un son")
                            }
                            OutlinedButton(
                                onClick = onEdit,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("artist_edit_info_btn")
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Modifier")
                            }
                        }
                    }
                }
            }

            if (group.tracks.isNotEmpty() || scopedCatalogs.isNotEmpty()) {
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
                                if (trackSearchQuery.isEmpty()) {
                                    Text(
                                        text = "Rechercher un son de ${group.artistName}…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = trackSearchQuery,
                                    onValueChange = { trackSearchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("artist_detail_track_search")
                                )
                            }
                            if (trackSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { trackSearchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Effacer", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (group.tracks.isNotEmpty()) {
                item {
                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = onSelectIdentificationFilter,
                        testTagPrefix = "artist_detail_id_filter"
                    )
                }
            }

            if (group.tracks.isEmpty()) {
                item {
                    Text(
                        text = "Aucun morceau associé à cet artiste. Appuyez sur « Ajouter un son » pour associer une musique locale.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(filteredTracks.size, key = { idx -> "art_${filteredTracks[idx].id}" }) { idx ->
                    val track = filteredTracks[idx]
                    ArtistTrackRowWithActions(
                        prefix = "${idx + 1}",
                        track = track,
                        onPlay = { onPlayTracks(filteredTracks, idx) },
                        onOpenWork = onOpenWork,
                        onEditInfo = { onEditTrackInfo(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }

            item {
                CatalogSectionHeader(
                    title = "Discographie & correspondances",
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
                items(matchedCatalogs.size, key = { idx -> "acat_m_${matchedCatalogs[idx].id}" }) { idx ->
                    val item = matchedCatalogs[idx]
                    val matchedTrack = item.matchedTrackId?.let { tracksById[it] }
                    CatalogTrackRow(
                        item = item,
                        matchedTrack = matchedTrack,
                        showThemeBadge = false,
                        onPlayMatched = { matchedTrack?.let(onPlaySingleTrack) },
                        onOpenArtist = null,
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
                items(unmatchedCatalogs.size, key = { idx -> "acat_u_${unmatchedCatalogs[idx].id}" }) { idx ->
                    val item = unmatchedCatalogs[idx]
                    CatalogTrackRow(
                        item = item,
                        matchedTrack = null,
                        showThemeBadge = false,
                        onPlayMatched = {},
                        onOpenArtist = null,
                        onAssignLocalFile = { onOpenCatalogPicker(item) },
                        onUnlink = {}
                    )
                }
            }
        }
    }
}
