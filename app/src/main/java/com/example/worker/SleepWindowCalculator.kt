package com.example.worker

import com.example.domain.model.SleepScheduleConfig
import java.util.Calendar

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
