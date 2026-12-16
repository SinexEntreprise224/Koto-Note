package com.example.worker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.KotoNoteApp
import com.example.domain.model.SleepScheduleConfig
import java.util.Calendar
import java.util.concurrent.TimeUnit

object SleepWindowCalculator {
    /**
     * Checks whether (currentHour:currentMinute) falls inside [start, end),
     * properly handling overnight windows (e.g. 23:30 -> 06:30).
     */
    fun isWithinSleepWindow(
        currentHour: Int,
        currentMinute: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Boolean {
        val nowMins = currentHour * 60 + currentMinute
        val startMins = startHour * 60 + startMinute
        val endMins = endHour * 60 + endMinute
        return if (startMins == endMins) {
            true
        } else if (startMins < endMins) {
            nowMins in startMins until endMins
        } else {
            // Overnight span: e.g., 23:30..23:59 OR 00:00..06:30
            nowMins >= startMins || nowMins < endMins
        }
    }

    fun computeInitialDelayMinutes(
        currentHour: Int,
        currentMinute: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Long {
        if (isWithinSleepWindow(currentHour, currentMinute, startHour, startMinute, endHour, endMinute)) {
            return 0L
        }
        val nowMins = currentHour * 60 + currentMinute
        val startMins = startHour * 60 + startMinute
        val diff = if (startMins >= nowMins) startMins - nowMins else (24 * 60 - nowMins) + startMins
        return diff.toLong().coerceAtLeast(1L)
    }

    fun computeNextWindowStartEpochMillis(
        config: SleepScheduleConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, config.startHour)
            set(Calendar.MINUTE, config.startMinute)
            set(Calendar.SECOND, 5)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis + 5_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}

class SleepScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? KotoNoteApp ?: return Result.failure()
        val config = app.repository.sleepDataStore.getCurrent()
        if (!config.enabled) return Result.success()

        val guardEval = app.maintenanceCoordinator.guard.evaluate(config, requireNetworkForStep = false)
        if (!guardEval.canRun) {
            return Result.success()
        }

        return runCatching {
            val outcome = app.maintenanceCoordinator.runMaintenanceCycle(trigger = "PLANIFICATEUR_NOCTURNE")
            if (outcome.hasRemainingWork &&
                !outcome.suspended &&
                app.maintenanceCoordinator.guard.evaluate(config, requireNetworkForStep = false).canRun
            ) {
                SleepScanScheduler.enqueueImmediateContinuation(
                    context = applicationContext,
                    config = config,
                    delaySeconds = 15L
                )
            }
            if (outcome.completed || outcome.suspended) {
                Result.success()
            } else {
                Result.retry()
            }
        }.getOrElse {
            Result.retry()
        }
    }
}

object SleepScanScheduler {
    private const val UNIQUE_WORK_NAME = "kotonote_sleep_window_scan"
    private const val CONTINUATION_WORK_NAME = "kotonote_sleep_continuation"
    const val ACTION_WINDOW_START = "com.example.action.MAINTENANCE_WINDOW_START"
    private const val ALARM_REQUEST_CODE = 4071

    fun buildConstraints(config: SleepScheduleConfig): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(if (config.requireWifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(config.requireCharging)
            .setRequiresBatteryNotLow(true)
            .build()

    fun cancelActiveWorkOnly(context: Context) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        runCatching { wm.cancelUniqueWork(UNIQUE_WORK_NAME) }
        runCatching { wm.cancelUniqueWork(CONTINUATION_WORK_NAME) }
    }

    fun enqueueImmediateContinuation(
        context: Context,
        config: SleepScheduleConfig,
        delaySeconds: Long = 15L
    ) {
        if (!config.enabled) return
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        val request = OneTimeWorkRequestBuilder<SleepScanWorker>()
            .setInitialDelay(delaySeconds.coerceAtLeast(1L), TimeUnit.SECONDS)
            .setConstraints(buildConstraints(config))
            .build()
        runCatching {
            wm.enqueueUniqueWork(
                CONTINUATION_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    fun applySchedule(context: Context, config: SleepScheduleConfig) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull()
        if (!config.enabled) {
            runCatching { wm?.cancelUniqueWork(UNIQUE_WORK_NAME) }
            runCatching { wm?.cancelUniqueWork(CONTINUATION_WORK_NAME) }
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

        val constraints = buildConstraints(config)

        if (wm != null) {
            val periodicRequest = PeriodicWorkRequestBuilder<SleepScanWorker>(2, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMins, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            runCatching {
                wm.enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    periodicRequest
                )
            }

            // Déclenche un passage dès l'entrée dans la plage horaire (ou immédiatement si déjà dedans)
            val windowOneTime = OneTimeWorkRequestBuilder<SleepScanWorker>()
                .setInitialDelay(initialDelayMins, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            runCatching {
                wm.enqueueUniqueWork(
                    CONTINUATION_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    windowOneTime
                )
            }
        }

        scheduleWindowAlarm(context, config)
    }

    private fun buildWindowAlarmIntent(context: Context): PendingIntent {
        val intent = Intent(context, MaintenanceTriggerReceiver::class.java).apply {
            action = ACTION_WINDOW_START
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleWindowAlarm(context: Context, config: SleepScheduleConfig) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val triggerAt = SleepWindowCalculator.computeNextWindowStartEpochMillis(config)
            val pi = buildWindowAlarmIntent(context)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    private fun cancelWindowAlarm(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = buildWindowAlarmIntent(context)
            am.cancel(pi)
        }
    }
}
