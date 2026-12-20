package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.ProbableEntityDuplicate

/**
 * Doublons d'artistes uniquement (variantes d'orthographe d'un même nom). La détection de
 * fichiers audio en double a été retirée : elle imposait de calculer l'empreinte SHA-256
 * de chaque fichier de même taille.
 */
@Composable
fun DuplicatesScreen(
    probableArtistDuplicates: List<ProbableEntityDuplicate>,
    isAnalyzing: Boolean,
    onAnalyze: () -> Unit,
    onDismissProbableDuplicate: (ProbableEntityDuplicate) -> Unit,
    onMergeProbableDuplicate: (ProbableEntityDuplicate) -> Unit,
    modifier: Modifier = Modifier
) {
    var showProbableDuplicatesDialog by remember { mutableStateOf(false) }
    val candidates = remember(probableArtistDuplicates) {
        probableArtistDuplicates.distinctBy { it.pairKey }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Artistes dont le nom est écrit de plusieurs façons",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onAnalyze, enabled = !isAnalyzing) {
                if (isAnalyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Réanalyser")
                }
            }
        }

        Button(
            onClick = { showProbableDuplicatesDialog = true },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("show_probable_duplicates_btn")
        ) {
            Icon(Icons.Rounded.CompareArrows, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Afficher les doublons probables (${candidates.size})")
        }

        if (candidates.isEmpty() && !isAnalyzing) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.ContentCopy, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text("Aucun doublon d'artiste détecté", style = MaterialTheme.typography.titleLarge)
            }
        }
    }

    if (showProbableDuplicatesDialog) {
        ProbableArtistDuplicatesDialog(
            candidates = candidates,
            onDismissAsNotDuplicate = onDismissProbableDuplicate,
            onMergePair = onMergeProbableDuplicate,
            onClose = { showProbableDuplicatesDialog = false }
        )
    }
}
