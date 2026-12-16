package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.KotoNoteApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Récepteur autonome assurant le réarmement et la reprise immédiate du travail en arrière-plan
 * dès le démarrage du téléphone, une mise à jour, un branchement ou l'ouverture d'une plage horaire.
 */
class MaintenanceTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = appContext as? KotoNoteApp ?: return@launch
                val config = runCatching { app.repository.sleepDataStore.getCurrent() }.getOrNull()
                    ?: return@launch
                SleepScanScheduler.applySchedule(appContext, config)
                if (config.enabled &&
                    app.maintenanceCoordinator.guard.evaluate(config, requireNetworkForStep = false).canRun
                ) {
                    SleepScanScheduler.enqueueImmediateContinuation(
                        context = appContext,
                        config = config,
                        delaySeconds = 2L
                    )
                }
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
    }
}
