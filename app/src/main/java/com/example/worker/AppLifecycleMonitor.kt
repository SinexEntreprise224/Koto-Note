package com.example.worker

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.ui.screens.LockScreenPlayerActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tracks whether any KotoNote Activity is currently started/visible in the foreground.
 * Triggers immediate suspension callbacks as soon as the user opens the app.
 */
class AppLifecycleMonitor : Application.ActivityLifecycleCallbacks {

    private val startedCount = AtomicInteger(0)

    @Volatile
    private var testOverrideForeground: Boolean? = null

    private val _isAppInForeground = MutableStateFlow(false)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    private val foregroundListeners = CopyOnWriteArrayList<() -> Unit>()
    private val backgroundListeners = CopyOnWriteArrayList<() -> Unit>()

    fun registerOnEnterForeground(listener: () -> Unit) {
        foregroundListeners.add(listener)
    }

    fun registerOnEnterBackground(listener: () -> Unit) {
        backgroundListeners.add(listener)
    }

    fun isForegroundNow(): Boolean = testOverrideForeground ?: _isAppInForeground.value

    fun setForegroundForTest(inForeground: Boolean) {
        val prev = isForegroundNow()
        testOverrideForeground = inForeground
        _isAppInForeground.value = inForeground
        if (inForeground && !prev) {
            foregroundListeners.forEach { runCatching { it() } }
        } else if (!inForeground && prev) {
            backgroundListeners.forEach { runCatching { it() } }
        }
    }

    fun clearTestOverride() {
        testOverrideForeground = null
        val computed = startedCount.get() > 0
        _isAppInForeground.value = computed
    }

    private fun updateState(inForeground: Boolean) {
        if (testOverrideForeground != null) return
        val prev = _isAppInForeground.value
        _isAppInForeground.value = inForeground
        if (inForeground && !prev) {
            foregroundListeners.forEach { runCatching { it() } }
        } else if (!inForeground && prev) {
            backgroundListeners.forEach { runCatching { it() } }
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityStarted(activity: Activity) {
        // L'écran verrouillé du lecteur n'est pas une « utilisation » : il ne doit pas bloquer la maintenance.
        if (activity is LockScreenPlayerActivity) return
        val count = startedCount.incrementAndGet()
        if (count > 0) {
            updateState(true)
        }
    }

    override fun onActivityResumed(activity: Activity) {
        updateState(true)
    }

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) {
        if (activity is LockScreenPlayerActivity) return
        val count = startedCount.decrementAndGet().coerceAtLeast(0)
        if (count == 0) {
            updateState(false)
        }
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
