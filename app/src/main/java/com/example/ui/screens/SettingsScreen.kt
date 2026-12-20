package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.unit.dp
import com.example.domain.model.MaintenanceStatusSnapshot
import com.example.domain.model.RecognitionMode
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.SleepScheduleConfig
import com.example.ui.components.rememberPersistedLazyListState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    sleepConfig: SleepScheduleConfig,
    savedScrollPositions: Map<String, ScrollPositionState> = emptyMap(),
    onSaveScroll: (String, Int, Int) -> Unit = { _, _, _ -> },
    onSaveSleepSchedule: (
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        requireWifi: Boolean,
        requireCharging: Boolean
    ) -> Unit,
    onUpdatePreferences: (autoWriteTags: Boolean, defaultMode: RecognitionMode) -> Unit,
    onToggleLockScreenPlayer: (Boolean) -> Unit,
    onPreviewLockScreenPlayer: () -> Unit,
    onOpenStatistics: () -> Unit = {},
    onResetListeningStats: () -> Unit = {},
    maintenanceStatus: MaintenanceStatusSnapshot = MaintenanceStatusSnapshot(),
    onUpdateMaintenanceGuards: (respectThermalGuard: Boolean, minBatteryPercent: Int) -> Unit = { _, _ -> },
    onTriggerMaintenanceNowIfReady: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var enabled by remember(sleepConfig) { mutableStateOf(sleepConfig.enabled) }
    var startHour by remember(sleepConfig) { mutableIntStateOf(sleepConfig.startHour) }
    var startMinute by remember(sleepConfig) { mutableIntStateOf(sleepConfig.startMinute) }
    var endHour by remember(sleepConfig) { mutableIntStateOf(sleepConfig.endHour) }
    var endMinute by remember(sleepConfig) { mutableIntStateOf(sleepConfig.endMinute) }
    var requireWifi by remember(sleepConfig) { mutableStateOf(sleepConfig.requireWifi) }
    var requireCharging by remember(sleepConfig) { mutableStateOf(sleepConfig.requireCharging) }

    var editingStartTime by remember { mutableStateOf(false) }
    var editingEndTime by remember { mutableStateOf(false) }
    var confirmResetStats by remember { mutableStateOf(false) }

    val listState = rememberPersistedLazyListState(
        scrollKey = "settings_screen",
        savedPositions = savedScrollPositions,
        itemCount = 5,
        onSaveScroll = onSaveScroll
    )

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.testTag("settings_lazy_column")
        ) {
            // Apparence : thèmes Nocturne (sombre / gris / clair)
            item { AppearanceCard() }

            // Lock-Screen Player Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Lecteur sur écran verrouillé", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Écran de lecture dédié quand l'écran s'éteint pendant la musique.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = sleepConfig.lockScreenPlayerEnabled,
                                onCheckedChange = onToggleLockScreenPlayer,
                                modifier = Modifier.testTag("lockscreen_player_switch")
                            )
                        }
                        TextButton(
                            onClick = onPreviewLockScreenPlayer,
                            modifier = Modifier.testTag("lockscreen_preview_btn")
                        ) {
                            Text("Voir l'aperçu")
                        }
                    }
                }
            }

            // Sleep-Window Background Scheduler Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Bedtime, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Planificateur de veille", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Actualise votre bibliothèque et vos paroles silencieusement la nuit.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = {
                                    enabled = it
                                    onSaveSleepSchedule(enabled, startHour, startMinute, endHour, endMinute, requireWifi, requireCharging)
                                },
                                modifier = Modifier.testTag("sleep_scheduler_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TimeSelectTile(
                                label = "Début veille",
                                timeText = "%02d:%02d".format(startHour, startMinute),
                                onClick = { editingStartTime = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sleep_start_time_btn")
                            )
                            TimeSelectTile(
                                label = "Fin veille",
                                timeText = "%02d:%02d".format(endHour, endMinute),
                                onClick = { editingEndTime = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sleep_end_time_btn")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Uniquement en Wi-Fi", style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = requireWifi,
                                onCheckedChange = {
                                    requireWifi = it
                                    onSaveSleepSchedule(enabled, startHour, startMinute, endHour, endMinute, requireWifi, requireCharging)
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Uniquement en charge", style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = requireCharging,
                                onCheckedChange = {
                                    requireCharging = it
                                    onSaveSleepSchedule(enabled, startHour, startMinute, endHour, endMinute, requireWifi, requireCharging)
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Protection batterie & température", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Suspend la maintenance si batterie < ${sleepConfig.minBatteryPercent}% ou chauffe détectée.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = sleepConfig.respectThermalGuard,
                                onCheckedChange = {
                                    onUpdateMaintenanceGuards(it, sleepConfig.minBatteryPercent)
                                },
                                modifier = Modifier.testTag("maintenance_thermal_guard_switch")
                            )
                        }

                        BatteryExemptionRow()

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val phaseLabel = if (maintenanceStatus.activePhase != com.example.domain.model.MaintenancePhase.IDLE) {
                                    "Phase : ${maintenanceStatus.activePhase.labelFr} (${maintenanceStatus.processedInRun} traités)"
                                } else {
                                    val readyText = if (maintenanceStatus.deviceReady) "Prêt" else "En veille"
                                    "Maintenance : En attente ($readyText)"
                                }
                                Text(
                                    text = phaseLabel,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = maintenanceStatus.blockReason ?: sleepConfig.lastRunSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = onTriggerMaintenanceNowIfReady,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.testTag("settings_check_maintenance_btn")
                                ) {
                                    Text("Vérifier / Lancer si prêt")
                                }
                            }
                        }
                    }
                }
            }

            // Metadata & Recognition Preferences
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Save, null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(10.dp))
                            Text("Métadonnées & Reconnaissance", style = MaterialTheme.typography.titleLarge)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Écrire les tags dans les fichiers", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Pour MP3 (ID3v2.4 + pochette). Les autres formats utilisent la base locale.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = sleepConfig.autoWriteTags,
                                onCheckedChange = { onUpdatePreferences(it, sleepConfig.defaultMode) }
                            )
                        }

                        Text("Mode par défaut si aucun indice dossier", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RecognitionMode.entries.forEach { m ->
                                FilterChip(
                                    selected = sleepConfig.defaultMode == m,
                                    onClick = { onUpdatePreferences(sleepConfig.autoWriteTags, m) },
                                    label = { Text(m.shortLabel) }
                                )
                            }
                        }
                    }
                }
            }

            // Widget & Listening Statistics Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Widgets, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Widget d'accueil & Statistiques", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Le widget se synchronise automatiquement. Ajoutez-le depuis l'écran d'accueil Android.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenStatistics,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_open_stats_btn")
                            ) {
                                Icon(Icons.Rounded.BarChart, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Statistiques")
                            }
                        }
                        TextButton(
                            onClick = { confirmResetStats = true },
                            modifier = Modifier.testTag("settings_reset_stats_btn")
                        ) {
                            Text("Réinitialiser les statistiques", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (editingStartTime) {
        val state = rememberTimePickerState(initialHour = startHour, initialMinute = startMinute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editingStartTime = false },
            title = { Text("Heure de début du sommeil") },
            text = { TimePicker(state = state) },
            confirmButton = {
                Button(onClick = {
                    startHour = state.hour
                    startMinute = state.minute
                    editingStartTime = false
                    onSaveSleepSchedule(enabled, startHour, startMinute, endHour, endMinute, requireWifi, requireCharging)
                }) { Text("Valider") }
            },
            dismissButton = {
                TextButton(onClick = { editingStartTime = false }) { Text("Annuler") }
            }
        )
    }

    if (editingEndTime) {
        val state = rememberTimePickerState(initialHour = endHour, initialMinute = endMinute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editingEndTime = false },
            title = { Text("Heure de réveil (fin)") },
            text = { TimePicker(state = state) },
            confirmButton = {
                Button(onClick = {
                    endHour = state.hour
                    endMinute = state.minute
                    editingEndTime = false
                    onSaveSleepSchedule(enabled, startHour, startMinute, endHour, endMinute, requireWifi, requireCharging)
                }) { Text("Valider") }
            },
            dismissButton = {
                TextButton(onClick = { editingEndTime = false }) { Text("Annuler") }
            }
        )
    }

    if (confirmResetStats) {
        AlertDialog(
            onDismissRequest = { confirmResetStats = false },
            title = { Text("Réinitialiser les statistiques ?") },
            text = {
                Text("Tous les compteurs d'écoutes et durées cumulées seront remis à zéro.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmResetStats = false
                        onResetListeningStats()
                    },
                    modifier = Modifier.testTag("confirm_settings_reset_stats_btn")
                ) {
                    Text("Réinitialiser")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetStats = false }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
private fun TimeSelectTile(
    label: String,
    timeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(timeText, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}


/**
 * Exclusion de l'optimisation de batterie : sans elle, Android (et surtout One UI de Samsung) met l'app « en veille »
 * et coupe la recherche en arrière-plan, même après un redémarrage ou une fermeture de l'app.
 */
@Composable
private fun BatteryExemptionRow() {
    val context = LocalContext.current
    val pm = remember { context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager }
    var exempt by remember { mutableStateOf(pm?.isIgnoringBatteryOptimizations(context.packageName) == true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exempt = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("battery_exemption_row")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Recherche en arrière-plan fiable", style = MaterialTheme.typography.bodyLarge)
            Text(
                if (exempt) {
                    "Autorisé : Anime Music n'est plus mis en veille par la batterie. Sur Samsung, vérifie aussi " +
                        "Paramètres › Batterie › Limites d'utilisation en arrière-plan › Applis jamais en veille."
                } else {
                    "Anime Music peut être mis en veille par Android et la recherche s'arrêter. Autorise-le pour " +
                        "qu'elle continue après une fermeture de l'app ou un redémarrage."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!exempt) {
                Button(
                    onClick = {
                        val direct = android.content.Intent(
                            android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            android.net.Uri.parse("package:${context.packageName}")
                        )
                        runCatching { context.startActivity(direct) }.onFailure {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("battery_exemption_btn")
                ) { Text("Autoriser en arrière-plan") }
            }
        }
    }
}


/** Choix du thème, comme Downtify : sombre, gris (longues sessions) ou clair. S'applique immédiatement. */
@Composable
private fun AppearanceCard() {
    val context = LocalContext.current
    val current = com.example.ui.theme.ThemeState.mode
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.testTag("settings_appearance_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Apparence", style = MaterialTheme.typography.titleLarge)
            Text(
                "Sombre pour l'OLED, gris pour les longues sessions, clair en plein jour.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.example.ui.theme.KotoThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = mode == current,
                        onClick = { com.example.ui.theme.ThemeState.set(context, mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                    )
                }
            }
        }
    }
}
