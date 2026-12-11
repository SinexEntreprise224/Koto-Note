package com.example.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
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
}

class SleepScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? KotoNoteApp ?: return Result.failure()
        val config = app.repository.sleepDataStore.getCurrent()
        if (!config.enabled) return Result.success()

        val cal = Calendar.getInstance()
        val inWindow = SleepWindowCalculator.isWithinSleepWindow(
            currentHour = cal.get(Calendar.HOUR_OF_DAY),
            currentMinute = cal.get(Calendar.MINUTE),
            startHour = config.startHour,
            startMinute = config.startMinute,
            endHour = config.endHour,
            endMinute = config.endMinute
        )

        if (!inWindow) {
            return Result.success()
        }

        return runCatching {
            val summary = app.repository.runFullLibraryScanAndEnrich(
                triggerType = "PLANIFICATEUR_VEILLE",
                enrichNewAndUnidentified = true
            )
            val msg = "Scan nocturne : ${summary.scannedCount} fichiers vérifiés, ${summary.newlyAddedCount} nouveaux."
            app.repository.sleepDataStore.recordSleepRun(msg)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}

object SleepScanScheduler {
    private const val UNIQUE_WORK_NAME = "kotonote_sleep_window_scan"

    fun applySchedule(context: Context, config: SleepScheduleConfig) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (!config.enabled) {
            runCatching { wm.cancelUniqueWork(UNIQUE_WORK_NAME) }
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

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (config.requireWifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(config.requireCharging)
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<SleepScanWorker>(2, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMins, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        runCatching {
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
