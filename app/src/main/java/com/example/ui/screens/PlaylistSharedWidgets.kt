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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.TrackEntity
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.SmartPlaylistType
import com.example.domain.model.WorkCategory
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.OstCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.VinylAmber

@Composable
internal fun InlinePlaylistSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    testTag: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(40.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Effacer", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
internal fun SelectionActionBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onCancel: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$selectedCount sélectionné(s)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onSelectAll) { Text("Tout") }
        TextButton(onClick = onCancel) { Text("Annuler") }
        Button(
            onClick = onDeleteSelected,
            enabled = selectedCount > 0,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("selection_delete_btn")
        ) {
            Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Supprimer")
        }
    }
}

@Composable
internal fun CatalogSectionHeader(
    title: String,
    matchedCount: Int,
    unmatchedCount: Int,
    isSyncing: Boolean,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$matchedCount identifié(s) • $unmatchedCount à associer",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp),
                    strokeWidth = 2.dp
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("catalog_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser le catalogue")
            }
        }
    }
}

@Composable
internal fun CatalogTrackRow(
    item: CatalogTrackEntity,
    matchedTrack: TrackEntity?,
    showThemeBadge: Boolean,
    onPlayMatched: () -> Unit,
    onOpenArtist: ((String) -> Unit)?,
    onAssignLocalFile: () -> Unit,
    onUnlink: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val isMatched = matchedTrack != null
    val roleBadge = when (item.themeType) {
        AnimeThemeType.OPENING -> item.themeNumber?.let { "OP$it" } ?: "OP"
        AnimeThemeType.ENDING -> item.themeNumber?.let { "ED$it" } ?: "ED"
        AnimeThemeType.INSERT_SONG -> "Insert"
        AnimeThemeType.OST -> "OST"
        null -> if (showThemeBadge) "OST" else null
    }

    Surface(
        color = if (isMatched) {
            ConfidenceMint.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (isMatched) Modifier.clickable(onClick = onPlayMatched) else Modifier)
            .testTag("catalog_row_${item.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!roleBadge.isNullOrBlank()) {
                Surface(
                    color = when (item.themeType) {
                        AnimeThemeType.OPENING -> StudioCyan.copy(alpha = 0.18f)
                        AnimeThemeType.ENDING -> VinylAmber.copy(alpha = 0.18f)
                        AnimeThemeType.INSERT_SONG -> ConfidenceMint.copy(alpha = 0.18f)
                        else -> OstCoral.copy(alpha = 0.18f)
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = roleBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (item.themeType) {
                            AnimeThemeType.OPENING -> StudioCyan
                            AnimeThemeType.ENDING -> VinylAmber
                            AnimeThemeType.INSERT_SONG -> ConfidenceMint
                            else -> OstCoral
                        },
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.artistCredit.isNotBlank() || !item.episodeNote.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (item.artistCredit.isNotBlank()) {
                            Text(
                                text = item.artistCredit,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (onOpenArtist != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textDecoration = if (onOpenArtist != null) TextDecoration.Underline else null,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (onOpenArtist != null) {
                                    Modifier.clickable { onOpenArtist(item.artistCredit) }
                                } else {
                                    Modifier
                                }
                            )
                        }
                        item.episodeNote?.takeIf { it.isNotBlank() }?.let { note ->
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (matchedTrack != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = ConfidenceMint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = matchedTrack.fileName.ifBlank { matchedTrack.title },
                            style = MaterialTheme.typography.bodySmall,
                            color = ConfidenceMint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (item.isManualMatch) "Manuel" else "Auto",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            if (isMatched) {
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.testTag("catalog_matched_menu_${item.id}")
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options de correspondance")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Lire le fichier") },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                            onClick = {
                                menuOpen = false
                                onPlayMatched()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Changer le fichier local") },
                            leadingIcon = { Icon(Icons.Rounded.Link, null) },
                            onClick = {
                                menuOpen = false
                                onAssignLocalFile()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Dissocier", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.LinkOff, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuOpen = false
                                onUnlink()
                            }
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onAssignLocalFile,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("catalog_link_btn_${item.id}")
                ) {
                    Icon(Icons.Rounded.Link, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Associer")
                }
            }
        }
    }
}

@Composable
internal fun WorkTrackRowWithActions(
    prefix: String,
    track: TrackEntity,
    allowRoleEdit: Boolean,
    onPlay: () -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onEditRole: () -> Unit,
    onEditInfo: () -> Unit,
    onRemove: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = prefix,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(42.dp)
            )
            TrackCoverArt(track = track, size = 40.dp, cornerRadius = 8.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val artistLabel = track.artist.ifBlank { "Artiste inconnu" }
                val clickableArtist = track.artist.isNotBlank() && onOpenArtist != null
                Text(
                    text = artistLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (clickableArtist) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = if (clickableArtist) TextDecoration.Underline else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (clickableArtist) {
                        Modifier.clickable { onOpenArtist?.invoke(track.artist) }
                    } else {
                        Modifier
                    }
                )
            }
            Text(
                text = formatDurationMs(track.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("work_track_menu_${track.id}")
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Modifier les infos") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = {
                            menuOpen = false
                            onEditInfo()
                        },
                        modifier = Modifier.testTag("work_track_edit_${track.id}")
                    )
                    if (allowRoleEdit) {
                        DropdownMenuItem(
                            text = { Text("Modifier OP / ED / OST & N°") },
                            onClick = {
                                menuOpen = false
                                onEditRole()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Retirer de cette fiche", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ArtistTrackRowWithActions(
    prefix: String,
    track: TrackEntity,
    onPlay: () -> Unit,
    onOpenWork: ((String, WorkCategory?) -> Unit)? = null,
    onEditInfo: () -> Unit,
    onRemove: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = prefix,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(30.dp)
            )
            TrackCoverArt(track = track, size = 40.dp, cornerRadius = 8.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                if (!workName.isNullOrBlank()) {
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
                } else {
                    Text(
                        text = track.fileName.ifBlank { track.artist.ifBlank { "Morceau local" } },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = formatDurationMs(track.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("artist_track_menu_${track.id}")
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Modifier les infos") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = {
                            menuOpen = false
                            onEditInfo()
                        },
                        modifier = Modifier.testTag("artist_track_edit_${track.id}")
                    )
                    DropdownMenuItem(
                        text = { Text("Retirer de cet artiste", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun EmptyPlaylistMessage(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

internal fun smartPlaylistIcon(type: SmartPlaylistType): ImageVector = when (type) {
    SmartPlaylistType.MOST_PLAYED -> Icons.AutoMirrored.Rounded.TrendingUp
    SmartPlaylistType.RECENTLY_PLAYED -> Icons.Rounded.History
    SmartPlaylistType.RECENTLY_ADDED -> Icons.Rounded.FiberNew
    SmartPlaylistType.NEVER_PLAYED -> Icons.Rounded.Explore
    SmartPlaylistType.INCOMPLETE -> Icons.Rounded.AutoAwesome
}
