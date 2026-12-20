package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

private const val PREFS = "kotonote_oneshots"
private const val KEY_ASKED = "battery_background_prompt_v1"

/** Vrai si l'utilisateur doit encore être invité : jamais demandé et pas déjà exempté des économies de batterie. */
internal fun shouldAskBatteryExemption(context: Context): Boolean {
    if (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ASKED, false)) return false
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return !pm.isIgnoringBatteryOptimizations(context.packageName)
}

/**
 * Au premier lancement (une fois l'accès aux fichiers audio réglé), explique puis demande l'autorisation
 * « arrière-plan constant » (exemption d'optimisation de batterie) pour que la reconnaissance nocturne
 * ne soit pas coupée par Android. La question n'est posée qu'une fois ; elle reste disponible dans les réglages.
 */
@Composable
fun BatteryBackgroundPrompt(enabled: Boolean) {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) {
        if (enabled && shouldAskBatteryExemption(context)) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ASKED, true).apply()
            show = true
        }
    }
    if (!show) return
    AlertDialog(
        onDismissRequest = { show = false },
        title = { Text("Recherche en arrière-plan") },
        text = {
            Text(
                "Pour identifier tes morceaux pendant la nuit, même app fermée ou après un redémarrage, " +
                    "Android doit laisser Anime Music tourner en arrière-plan sans le mettre en veille. " +
                    "Tu peux le changer à tout moment dans les réglages."
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    show = false
                    val direct = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                    runCatching { context.startActivity(direct) }.onFailure {
                        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    }
                },
                modifier = Modifier.testTag("battery_prompt_allow_btn")
            ) { Text("Autoriser") }
        },
        dismissButton = {
            TextButton(onClick = { show = false }, modifier = Modifier.testTag("battery_prompt_later_btn")) { Text("Plus tard") }
        }
    )
}
