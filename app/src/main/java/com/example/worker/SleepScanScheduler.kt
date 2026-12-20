package com.example.worker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.domain.model.SleepScheduleConfig
import java.util.Calendar
import java.util.concurrent.TimeUnit

object SleepScanScheduler {
    /** Chaîne « début de fenêtre » (auto-réarmée par le worker). */
    private const val WINDOW_WORK_NAME = "kotonote_sleep_window_chain"
    /** Enchaînement de lots dans la fenêtre. */
    private const val CONTINUATION_WORK_NAME = "kotonote_sleep_batches"
    /** Anciens noms (périodique 2 h) à purger lors de la migration. */
    private const val LEGACY_PERIODIC_NAME = "kotonote_sleep_window_scan"
    private const val LEGACY_CONTINUATION_NAME = "kotonote_sleep_continuation"

    const val ACTION_WINDOW_START = "com.example.action.MAINTENANCE_WINDOW_START"
    private const val ALARM_REQUEST_CODE = 4071

    /** Pas de contrainte réseau : les phases locales doivent tourner hors-ligne. */
    fun buildConstraints(config: SleepScheduleConfig): Constraints =
        Constraints.Builder()
            .setRequiresCharging(config.requireCharging)
            .setRequiresBatteryNotLow(true)
            .build()

    private fun workManager(context: Context): WorkManager? =
        runCatching { WorkManager.getInstance(context) }.getOrNull()

    fun cancelActiveWorkOnly(context: Context) {
        val wm = workManager(context) ?: return
        runCatching { wm.cancelUniqueWork(CONTINUATION_WORK_NAME) }
        runCatching { wm.cancelUniqueWork(WINDOW_WORK_NAME) }
    }

    /**
     * Lot suivant. [ExistingWorkPolicy.APPEND_OR_REPLACE] : si l'appelant est lui-même ce travail,
     * le nouveau lot devient son enfant au lieu de l'annuler.
     */
    fun enqueueImmediateContinuation(
        context: Context,
        config: SleepScheduleConfig,
        delaySeconds: Long = 15L
    ) {
        if (!config.enabled) return
        val wm = workManager(context) ?: return
        val request = OneTimeWorkRequestBuilder<SleepScanWorker>()
            .setInitialDelay(delaySeconds.coerceAtLeast(1L), TimeUnit.SECONDS)
            .setConstraints(buildConstraints(config))
            .build()
        runCatching {
            wm.enqueueUniqueWork(CONTINUATION_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }

    /** Appelé par le worker : programme la prochaine ouverture de fenêtre (lendemain). */
    fun rearmNextWindow(context: Context, config: SleepScheduleConfig) {
        if (!config.enabled) return
        val wm = workManager(context) ?: return
        val delayMs = (SleepWindowCalculator.computeNextWindowStartEpochMillis(config) - System.currentTimeMillis())
            .coerceAtLeast(60_000L)
        val request = OneTimeWorkRequestBuilder<SleepScanWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setConstraints(buildConstraints(config))
            .build()
        runCatching {
            wm.enqueueUniqueWork(WINDOW_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
        scheduleWindowAlarm(context, config)
    }

    fun applySchedule(context: Context, config: SleepScheduleConfig) {
        val wm = workManager(context)
        runCatching { wm?.cancelUniqueWork(LEGACY_PERIODIC_NAME) }
        runCatching { wm?.cancelUniqueWork(LEGACY_CONTINUATION_NAME) }

        if (!config.enabled) {
            cancelActiveWorkOnly(context)
            cancelWindowAlarm(context)
            return
        }

        val cal = Calendar.getInstance()
        val initialDelayMins = SleepWindowCalculator.computeInitialDelayMinutes(
            currentHour = cal.get(Calendar.HOUR_OF_DAY),
            currentMinute = cal.get(Calendar.MINUTE),
            startHour = config.startHour,
            startMinute = config.startMinute,
            endHour = config.endHour,
            endMinute = config.endMinute
        )
        if (wm != null) {
            val request = OneTimeWorkRequestBuilder<SleepScanWorker>()
                .setInitialDelay(initialDelayMins, TimeUnit.MINUTES)
                .setConstraints(buildConstraints(config))
                .build()
            // KEEP : un lancement d'app ne réinitialise pas une chaîne déjà planifiée.
            runCatching { wm.enqueueUniqueWork(WINDOW_WORK_NAME, ExistingWorkPolicy.KEEP, request) }
        }
        scheduleWindowAlarm(context, config)
    }

    private fun buildWindowAlarmIntent(context: Context): PendingIntent {
        val intent = Intent(context, MaintenanceTriggerReceiver::class.java).apply {
            action = ACTION_WINDOW_START
        }
        return PendingIntent.getBroadcast(
            context, ALARM_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleWindowAlarm(context: Context, config: SleepScheduleConfig) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val triggerAt = SleepWindowCalculator.computeNextWindowStartEpochMillis(config)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, buildWindowAlarmIntent(context))
        }
    }

    private fun cancelWindowAlarm(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.cancel(buildWindowAlarmIntent(context))
        }
    }
}
