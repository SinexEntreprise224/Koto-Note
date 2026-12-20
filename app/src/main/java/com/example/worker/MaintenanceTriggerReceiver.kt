package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.example.KotoNoteApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Réarme et relance le travail de fond après démarrage, mise à jour, branchement ou ouverture
 * de la plage horaire. Non exporté : seuls le système et l'app (alarme explicite) peuvent l'appeler.
 * `ACTION_POWER_CONNECTED` est implicite (interdit au manifeste depuis Android 8) : voir [register].
 */
class MaintenanceTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                rearmAndResume(appContext)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_POWER_CONNECTED,
            SleepScanScheduler.ACTION_WINDOW_START
        )

        /** À appeler depuis `Application.onCreate` pour recevoir le branchement secteur. */
        fun register(context: Context) {
            runCatching {
                context.registerReceiver(
                    MaintenanceTriggerReceiver(),
                    IntentFilter(Intent.ACTION_POWER_CONNECTED),
                    Context.RECEIVER_NOT_EXPORTED
                )
            }
        }

        suspend fun rearmAndResume(appContext: Context) {
            val app = appContext as? KotoNoteApp ?: return
            val config = runCatching { app.repository.sleepDataStore.getCurrent() }.getOrNull() ?: return
            SleepScanScheduler.applySchedule(appContext, config)
            if (config.enabled &&
                app.maintenanceCoordinator.guard.evaluate(config, requireNetworkForStep = false).canRun
            ) {
                SleepScanScheduler.enqueueImmediateContinuation(appContext, config, delaySeconds = 2L)
            }
        }
    }
}
