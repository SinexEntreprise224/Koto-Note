package com.example.worker

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.domain.model.SleepScheduleConfig
import java.util.Calendar

data class DeviceHealthSnapshot(
    val isCharging: Boolean,
    val batteryPercent: Int,
    val batteryTempTenthsC: Int,
    val thermalStatus: Int,
    val isNetworkConnected: Boolean,
    val isUnmeteredWifi: Boolean,
    val currentHour: Int,
    val currentMinute: Int
)

interface DeviceStateProvider {
    fun captureSnapshot(): DeviceHealthSnapshot
}

class AndroidDeviceStateProvider(private val context: Context) : DeviceStateProvider {
    override fun captureSnapshot(): DeviceHealthSnapshot {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val scale = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val batteryPct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) ?: 250

        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
            }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        } else {
            0
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val unmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true

        val cal = Calendar.getInstance()
        return DeviceHealthSnapshot(
            isCharging = isCharging,
            batteryPercent = batteryPct,
            batteryTempTenthsC = tempTenths,
            thermalStatus = thermalStatus,
            isNetworkConnected = connected,
            isUnmeteredWifi = unmetered,
            currentHour = cal.get(Calendar.HOUR_OF_DAY),
            currentMinute = cal.get(Calendar.MINUTE)
        )
    }
}

data class MaintenancePreconditionResult(
    val canRun: Boolean,
    val blockReason: String? = null
)

class DeviceMaintenanceGuard(
    private val lifecycleMonitor: AppLifecycleMonitor,
    private val stateProvider: DeviceStateProvider
) {
    /**
     * `true` si la veille est active (activée, dans la plage, app en arrière-plan) : un blocage
     * éventuel (charge, batterie, chaleur, réseau) est alors passager et il faut réessayer, pas abandonner.
     */
    fun isInActiveWindowAndIdle(config: SleepScheduleConfig): Boolean {
        if (!config.enabled || lifecycleMonitor.isForegroundNow()) return false
        val snap = stateProvider.captureSnapshot()
        return SleepWindowCalculator.isWithinSleepWindow(
            snap.currentHour, snap.currentMinute,
            config.startHour, config.startMinute, config.endHour, config.endMinute
        )
    }

    fun evaluate(
        config: SleepScheduleConfig,
        requireNetworkForStep: Boolean = false
    ): MaintenancePreconditionResult {
        if (!config.enabled) {
            return MaintenancePreconditionResult(false, "Maintenance nocturne désactivée")
        }
        if (lifecycleMonitor.isForegroundNow()) {
            return MaintenancePreconditionResult(false, "Suspendue : application en cours d'utilisation")
        }

        val snap = stateProvider.captureSnapshot()

        val inWindow = SleepWindowCalculator.isWithinSleepWindow(
            currentHour = snap.currentHour,
            currentMinute = snap.currentMinute,
            startHour = config.startHour,
            startMinute = config.startMinute,
            endHour = config.endHour,
            endMinute = config.endMinute
        )
        if (!inWindow) {
            return MaintenancePreconditionResult(
                false,
                "Hors plage horaire (%02d:%02d – %02d:%02d)".format(
                    config.startHour,
                    config.startMinute,
                    config.endHour,
                    config.endMinute
                )
            )
        }

        if (config.requireCharging && !snap.isCharging) {
            return MaintenancePreconditionResult(false, "En attente de mise en charge")
        }

        if (snap.batteryPercent < config.minBatteryPercent && !snap.isCharging) {
            return MaintenancePreconditionResult(
                false,
                "Batterie insuffisante (${snap.batteryPercent}% < ${config.minBatteryPercent}%)"
            )
        }

        if (config.respectThermalGuard) {
            val hotBattery = snap.batteryTempTenthsC >= 420
            val severeThermal = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                snap.thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
            if (hotBattery || severeThermal) {
                return MaintenancePreconditionResult(false, "Suspendue : température appareil élevée")
            }
        }

        if (requireNetworkForStep) {
            if (!snap.isNetworkConnected) {
                return MaintenancePreconditionResult(false, "Connexion réseau indisponible")
            }
            if (config.requireWifi && !snap.isUnmeteredWifi) {
                return MaintenancePreconditionResult(false, "En attente d'une connexion Wi-Fi")
            }
        }

        return MaintenancePreconditionResult(true, null)
    }
}
