package com.example.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.example.domain.model.ProfileCompleteness
import com.example.ui.theme.ConfidenceMint
import com.example.ui.theme.WarningGold
import java.io.File

@Composable
fun ProfileCoverArt(
    localPath: String?,
    remoteUrl: String?,
    fallbackIcon: ImageVector,
    contentDescription: String,
    size: Dp? = 60.dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = remember(size, density) {
        with(density) { (size ?: 180.dp).roundToPx().coerceAtLeast(64) }
    }
    val cleanLocal = localPath?.takeIf { it.isNotBlank() }
    val cleanRemote = remoteUrl?.takeIf { it.isNotBlank() }
    val artData: Any? = remember(cleanLocal, cleanRemote) {
        cleanLocal?.let { File(it) } ?: cleanRemote
    }
    var imageFailed by remember(artData) { mutableStateOf(false) }
    val imageRequest = remember(artData, targetPx, context) {
        artData?.let { data ->
            ImageRequest.Builder(context)
                .data(data)
                .size(targetPx)
                .scale(Scale.FILL)
                .crossfade(false)
                .build()
        }
    }

    val sizedModifier = if (size != null) modifier.size(size) else modifier
    val iconSize = size?.times(0.45f) ?: 44.dp

    Box(
        modifier = sizedModifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF152F22), Color(0xFF1A1B1F))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (imageRequest != null && !imageFailed) {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = contentDescription,
                tint = Color(0xFFB5B8BF),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun ProfileCompletenessBadge(
    completeness: ProfileCompleteness,
    isSearching: Boolean,
    modifier: Modifier = Modifier
) {
    val color = when {
        completeness.isComplete -> ConfidenceMint
        completeness.completedCount == 1 -> WarningGold
        else -> MaterialTheme.colorScheme.error
    }
    Surface(
        color = color.copy(alpha = 0.85f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    strokeWidth = 1.6.dp,
                    color = Color.Black
                )
            }
            Text(
                text = if (isSearching) "Recherche…" else "${completeness.percent}%",
                style = MaterialTheme.typography.labelSmall,
                color = Color.Black,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileCompletenessGauge(
    completeness: ProfileCompleteness,
    isSearching: Boolean,
    modifier: Modifier = Modifier
) {
    val accentColor = when {
        completeness.isComplete -> ConfidenceMint
        completeness.completedCount >= 1 -> WarningGold
        else -> MaterialTheme.colorScheme.error
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (completeness.isComplete) ConfidenceMint.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Complétude : ${completeness.percent}% (${completeness.completedCount}/${completeness.totalCount})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (isSearching) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Recherche…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Text(
                    text = if (completeness.isComplete) "Complet" else "Recherche auto active",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        LinearProgressIndicator(
            progress = { completeness.progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = accentColor,
            trackColor = MaterialTheme.colorScheme.outline
        )

        val criteria = listOf(
            "Nom" to completeness.hasName,
            "Image" to completeness.hasImage
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            criteria.forEach { (label, ok) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (ok) "$label validé" else "$label manquant",
                        tint = if (ok) ConfidenceMint else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ok) ConfidenceMint else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
