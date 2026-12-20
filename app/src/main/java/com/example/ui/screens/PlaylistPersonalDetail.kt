package com.example.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.SmartPlaylistGroup
import com.example.domain.model.WorkCategory
import com.example.ui.components.IdentificationFilterBar
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.matchesIdentificationFilter
import com.example.ui.components.rememberPersistedLazyListState
import com.example.ui.theme.OstCoral
import com.example.ui.theme.StudioCyan

@Composable
internal fun PersonalPlaylistDetailView(
    playlist: PersonalPlaylistEntity,
    tracks: List<TrackEntity>,
    identificationFilter: IdentificationFilter,
    onSelectIdentificationFilter: (IdentificationFilter) -> Unit,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onEdit: () -> Unit,
    onDeletePlaylist: () -> Unit,
    onOpenAddTrack: () -> Unit,
    onMoveTrackUp: (Int) -> Unit,
    onMoveTrackDown: (Int) -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit,
    onRemoveTrack: (TrackEntity) -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenWork: ((String, WorkCategory?) -> Unit)? = null,
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> }
) {
    var trackSearchQuery by rememberSaveable(playlist.id) { mutableStateOf("") }
    val filteredTracks = remember(tracks, trackSearchQuery, identificationFilter) {
        val q = trackSearchQuery.trim().lowercase()
        tracks.filter { t ->
            t.matchesIdentificationFilter(identificationFilter) && (
                q.isEmpty() ||
                    t.title.lowercase().contains(q) ||
                    t.artist.lowercase().contains(q) ||
                    t.fileName.lowercase().contains(q) ||
                    (t.animeTitle?.lowercase()?.contains(q) == true) ||
                    (t.ostWorkTitle?.lowercase()?.contains(q) == true)
                )
        }
    }
    val completeness = remember(playlist) { playlist.computeCompleteness() }
    val canReorder = trackSearchQuery.isBlank() && identificationFilter == IdentificationFilter.ALL
    val detailListState = rememberPersistedLazyListState(
        scrollKey = "personal_detail_${playlist.id}",
        savedPositions = savedScrollPositions,
        itemCount = filteredTracks.size + 3,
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
                modifier = Modifier.testTag("personal_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour aux playlists")
            }
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onEdit, modifier = Modifier.testTag("personal_detail_edit_btn")) {
                Icon(Icons.Rounded.Edit, contentDescription = "Modifier")
            }
            IconButton(onClick = onDeletePlaylist, modifier = Modifier.testTag("personal_detail_delete_btn")) {
                Icon(Icons.Rounded.Delete, contentDescription = "Supprimer la playlist", tint = MaterialTheme.colorScheme.error)
            }
            if (tracks.isNotEmpty()) {
                IconButton(onClick = onPlayAll, modifier = Modifier.testTag("personal_detail_play_all_btn")) {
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
                                localPath = playlist.imageLocalPath,
                                remoteUrl = playlist.imageRemoteUrl,
                                fallbackIcon = Icons.Rounded.Album,
                                contentDescription = playlist.name,
                                size = 96.dp,
                                cornerRadius = 20.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = StudioCyan
                                )
                                Text(
                                    text = "${tracks.size} morceau(x)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ProfileCompletenessGauge(
                            completeness = completeness,
                            isSearching = false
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
                                    .testTag("personal_add_track_btn")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ajouter un son")
                            }
                            OutlinedButton(
                                onClick = onEdit,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("personal_edit_info_btn")
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Modifier")
                            }
                        }
                    }
                }
            }

            if (tracks.isNotEmpty()) {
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
                                        text = "Rechercher dans ${playlist.name}…",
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
                                        .testTag("personal_detail_track_search")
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
                item {
                    IdentificationFilterBar(
                        selectedFilter = identificationFilter,
                        onSelectFilter = onSelectIdentificationFilter,
                        testTagPrefix = "personal_detail_id_filter"
                    )
                }
            }

            if (tracks.isEmpty()) {
                item {
                    Text(
                        text = "Aucun morceau dans cette playlist. Appuyez sur « Ajouter un son » pour composer votre playlist.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(filteredTracks.size, key = { idx -> "pers_${filteredTracks[idx].id}" }) { idx ->
                    val track = filteredTracks[idx]
                    val workName = track.animeTitle?.takeIf { it.isNotBlank() } ?: track.ostWorkTitle?.takeIf { it.isNotBlank() }
                    val workCategory = when {
                        !track.animeTitle.isNullOrBlank() -> WorkCategory.ANIME
                        !track.ostWorkTitle.isNullOrBlank() -> when {
                            track.ostWorkType?.contains("série", ignoreCase = true) == true ||
                                track.ostWorkType?.contains("serie", ignoreCase = true) == true -> WorkCategory.SERIES
                            track.ostWorkType?.contains("anim", ignoreCase = true) == true -> WorkCategory.ANIME
                            else -> WorkCategory.FILM
                        }
                        else -> null
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlayTracks(filteredTracks, idx) }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(30.dp)
                            )
                            TrackCoverArt(track = track, size = 40.dp, cornerRadius = 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val artistText = track.artist.ifBlank { "Artiste inconnu" }
                                    val artistClickable = track.artist.isNotBlank() && onOpenArtist != null
                                    Text(
                                        text = artistText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (artistClickable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textDecoration = if (artistClickable) TextDecoration.Underline else null,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = if (artistClickable) {
                                            Modifier.clickable { onOpenArtist?.invoke(track.artist) }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    if (!workName.isNullOrBlank()) {
                                        Text(
                                            text = " • ",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = workName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (onOpenWork != null) StudioCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textDecoration = if (onOpenWork != null) TextDecoration.Underline else null,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = if (onOpenWork != null) {
                                                Modifier.clickable { onOpenWork.invoke(workName, workCategory) }
                                            } else {
                                                Modifier
                                            }
                                        )
                                    }
                                }
                            }
                            Box {
                                var menuOpen by remember { mutableStateOf(false) }
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.testTag("personal_track_menu_${track.id}")
                                ) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Modifier les infos") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                        onClick = {
                                            menuOpen = false
                                            onEditTrackInfo(track)
                                        },
                                        modifier = Modifier.testTag("personal_track_edit_${track.id}")
                                    )
                                    if (canReorder && idx > 0) {
                                        DropdownMenuItem(
                                            text = { Text("Monter") },
                                            leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                                            onClick = {
                                                menuOpen = false
                                                onMoveTrackUp(idx)
                                            }
                                        )
                                    }
                                    if (canReorder && idx < filteredTracks.lastIndex) {
                                        DropdownMenuItem(
                                            text = { Text("Descendre") },
                                            leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                                            onClick = {
                                                menuOpen = false
                                                onMoveTrackDown(idx)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Retirer de la playlist", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuOpen = false
                                            onRemoveTrack(track)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SmartPlaylistsHeaderRow(
    smartPlaylists: List<SmartPlaylistGroup>,
    onSelectSmartPlaylist: (SmartPlaylistGroup) -> Unit,
    onOpenStatistics: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Playlists intelligentes",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onOpenStatistics,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.testTag("open_statistics_btn")
            ) {
                Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Statistiques")
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(smartPlaylists.size, key = { idx -> smartPlaylists[idx].type.name }) { idx ->
                val group = smartPlaylists[idx]
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .width(172.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectSmartPlaylist(group) }
                        .testTag("smart_playlist_card_${group.type.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = smartPlaylistIcon(group.type),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${group.tracks.size} titres",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = group.type.titleFr,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = group.type.subtitleFr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
internal fun SmartPlaylistDetailView(
    group: SmartPlaylistGroup,
    favoriteTrackIds: Set<Long>,
    onBack: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onEditTrackInfo: (TrackEntity) -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> }
) {
    val detailListState = rememberPersistedLazyListState(
        scrollKey = "smart_detail_${group.type.name.lowercase()}",
        savedPositions = savedScrollPositions,
        itemCount = group.tracks.size + 1,
        onSaveScroll = onSaveScroll
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("smart_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour aux playlists")
            }
            Text(
                text = group.type.titleFr,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (group.tracks.isNotEmpty()) {
                Button(
                    onClick = { onPlayTracks(group.tracks, 0) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("smart_detail_play_all_btn")
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tout lire")
                }
            }
        }

        LazyColumn(
            state = detailListState,
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = smartPlaylistIcon(group.type),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(group.type.titleFr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${group.type.subtitleFr} • ${group.tracks.size} morceau(x)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (group.tracks.isEmpty()) {
                item {
                    Text(
                        text = "Aucun morceau dans cette playlist dynamique pour le moment.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            } else {
                items(group.tracks.size, key = { idx -> "smart_${group.type.name}_${group.tracks[idx].id}" }) { idx ->
                    val track = group.tracks[idx]
                    val isFav = track.id in favoriteTrackIds
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlayTracks(group.tracks, idx) }
                            .testTag("smart_track_row_${track.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(28.dp)
                            )
                            TrackCoverArt(track = track, size = 40.dp, cornerRadius = 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val artistText = track.artist.ifBlank { "Artiste inconnu" }
                                    val artistClickable = track.artist.isNotBlank() && onOpenArtist != null
                                    Text(
                                        text = artistText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (artistClickable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textDecoration = if (artistClickable) TextDecoration.Underline else null,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = if (artistClickable) {
                                            Modifier.clickable { onOpenArtist?.invoke(track.artist) }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    if (track.playCount > 0) {
                                        Text(
                                            text = " • ${track.playCount} écoute(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onToggleFavorite(track.id) },
                                modifier = Modifier.testTag("smart_track_fav_${track.id}")
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isFav) "Retirer des favoris" else "Ajouter aux favoris",
                                    tint = if (isFav) OstCoral else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onEditTrackInfo(track) },
                                modifier = Modifier.testTag("smart_track_edit_${track.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Modifier les infos")
                            }
                        }
                    }
                }
            }
        }
    }
}
