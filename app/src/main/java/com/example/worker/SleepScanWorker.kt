package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.KotoNoteApp
import kotlinx.coroutines.CancellationException

/**
 * Worker de maintenance nocturne. Il ne dépend d'aucune contrainte réseau : le garde
 * ([DeviceMaintenanceGuard]) vérifie le réseau phase par phase.
 * Toute exécution se termine par le réarmement de la prochaine fenêtre horaire.
 */
class SleepScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? KotoNoteApp ?: return Result.failure()
        return try {
            val config = app.repository.sleepDataStore.getCurrent()
            if (!config.enabled) return Result.success()

            // Réarme toujours la prochaine fenêtre (enfant du travail courant, jamais auto-annulant).
            SleepScanScheduler.rearmNextWindow(applicationContext, config)

            val guardEval = app.maintenanceCoordinator.guard.evaluate(config, requireNetworkForStep = false)
            val guard = app.maintenanceCoordinator.guard
            if (!guardEval.canRun) {
                Log.i(TAG, "Maintenance non lancée : ${guardEval.blockReason}")
                // Veille active mais blocage passager (chaleur, batterie…) : on revérifie dans une minute.
                if (guard.isInActiveWindowAndIdle(config)) {
                    SleepScanScheduler.enqueueImmediateContinuation(applicationContext, config, delaySeconds = RETRY_SECONDS)
                }
                return Result.success()
            }

            val outcome = app.maintenanceCoordinator.runMaintenanceCycle(trigger = "PLANIFICATEUR_NOCTURNE")
            // Tant que la veille est active et qu'il reste des morceaux à reconnaître, la chaîne ne s'arrête pas :
            // lot suivant tout de suite si tout est prêt, sinon nouvelle vérification périodique (réseau, chaleur…).
            val windowStillActive = guard.isInActiveWindowAndIdle(config)
            if (windowStillActive && (outcome.hasRemainingWork || outcome.suspended)) {
                val ready = guard.evaluate(config, requireNetworkForStep = true).canRun
                SleepScanScheduler.enqueueImmediateContinuation(
                    applicationContext, config,
                    delaySeconds = if (ready && !outcome.suspended) NEXT_BATCH_SECONDS else RETRY_SECONDS
                )
            }
            if (outcome.completed || outcome.suspended) Result.success() else Result.retry()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Échec de la maintenance", t)
            Result.retry()
        }
    }

    private companion object {
        const val TAG = "SleepScanWorker"
        const val NEXT_BATCH_SECONDS = 5L
        const val RETRY_SECONDS = 60L
    }
}
