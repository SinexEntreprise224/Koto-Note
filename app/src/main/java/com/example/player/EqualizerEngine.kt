package com.example.player

import android.content.Context
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Égaliseur système (android.media.audiofx.Equalizer) attaché à la session audio d'ExoPlayer.
 * Le service de lecture appelle [attach] ; l'interface lit [state] et pilote [setEnabled], [setBandLevel], [usePreset], [reset].
 * Les réglages sont conservés dans les préférences de l'app.
 */
object EqualizerEngine {

    data class Band(val label: String, val level: Int)

    data class State(
        val supported: Boolean = false,
        val enabled: Boolean = false,
        val bands: List<Band> = emptyList(),
        val minLevel: Int = -1500,
        val maxLevel: Int = 1500,
        val presets: List<String> = emptyList(),
        val preset: Int = -1,
        val error: Boolean = false
    )

    private const val PREFS = "kotonote_equalizer"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LEVELS = "levels"
    private const val KEY_PRESET = "preset"

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var equalizer: Equalizer? = null
    private var appContext: Context? = null

    @Synchronized
    fun attach(context: Context, audioSessionId: Int) {
        appContext = context.applicationContext
        release()
        if (audioSessionId == 0) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        try {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.bandLevelRange
            val count = eq.numberOfBands.toInt()
            val saved = prefs.getString(KEY_LEVELS, null)?.split(",")?.mapNotNull { it.toIntOrNull() }
            val enabled = prefs.getBoolean(KEY_ENABLED, false)
            val preset = prefs.getInt(KEY_PRESET, -1)
            if (saved != null && saved.size == count) {
                saved.forEachIndexed { i, lv ->
                    eq.setBandLevel(i.toShort(), lv.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
                }
            }
            eq.enabled = enabled
            equalizer = eq
            _state.value = State(
                supported = true,
                enabled = enabled,
                bands = readBands(eq),
                minLevel = range[0].toInt(),
                maxLevel = range[1].toInt(),
                presets = (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) },
                preset = preset
            )
        } catch (_: Throwable) {
            _state.value = State(supported = false, error = true)
        }
    }

    @Synchronized
    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
    }

    @Synchronized
    fun setEnabled(on: Boolean) {
        val eq = equalizer ?: return
        runCatching { eq.enabled = on }
        _state.update { it.copy(enabled = on) }
        persist()
    }

    @Synchronized
    fun setBandLevel(index: Int, level: Int) {
        val eq = equalizer ?: return
        val s = _state.value
        runCatching { eq.setBandLevel(index.toShort(), level.coerceIn(s.minLevel, s.maxLevel).toShort()) }
        _state.update { it.copy(bands = readBands(eq), preset = -1) }
        persist()
    }

    @Synchronized
    fun usePreset(index: Int) {
        val eq = equalizer ?: return
        runCatching { eq.usePreset(index.toShort()) }
        _state.update { it.copy(bands = readBands(eq), preset = index) }
        persist()
    }

    @Synchronized
    fun reset() {
        val eq = equalizer ?: return
        for (i in 0 until eq.numberOfBands.toInt()) runCatching { eq.setBandLevel(i.toShort(), 0) }
        _state.update { it.copy(bands = readBands(eq), preset = -1) }
        persist()
    }

    private fun readBands(eq: Equalizer): List<Band> =
        (0 until eq.numberOfBands.toInt()).map { i ->
            val hz = eq.getCenterFreq(i.toShort()) / 1000
            Band(
                label = if (hz >= 1000) "${if (hz % 1000 == 0) hz / 1000 else "%.1f".format(hz / 1000f)} kHz" else "$hz Hz",
                level = eq.getBandLevel(i.toShort()).toInt()
            )
        }

    private fun persist() {
        val ctx = appContext ?: return
        val s = _state.value
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, s.enabled)
            .putString(KEY_LEVELS, s.bands.joinToString(",") { it.level.toString() })
            .putInt(KEY_PRESET, s.preset)
            .apply()
    }
}
