package com.monoc.musicplayer.audio

import android.content.Context
import android.media.audiofx.Equalizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqualizerPreset(
    val name: String,
    val bands: List<Int>  // Band levels in millibels (-1500 to 1500)
)

data class EqualizerState(
    val isEnabled: Boolean = false,
    val currentPresetIndex: Int = 0,
    val bandLevels: List<Int> = emptyList(),
    val minBandLevel: Int = -1500,
    val maxBandLevel: Int = 1500,
    val bandFrequencies: List<Int> = emptyList()
)

class EqualizerManager(private val context: Context) {
    
    private var equalizer: Equalizer? = null
    private var audioSessionId: Int = 0
    
    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()
    
    // Built-in presets
    val presets = listOf(
        EqualizerPreset("フラット", listOf(0, 0, 0, 0, 0)),
        EqualizerPreset("Bass Boost", listOf(600, 400, 0, 0, 0)),
        EqualizerPreset("クラシック", listOf(300, 0, 0, 0, 300)),
        EqualizerPreset("EDM", listOf(400, 200, 0, 200, 400)),
        EqualizerPreset("ポップ", listOf(-100, 200, 400, 200, -100)),
        EqualizerPreset("ロック", listOf(400, 200, -100, 200, 400)),
        EqualizerPreset("ジャズ", listOf(200, 0, 200, 100, 300)),
        EqualizerPreset("ボーカル", listOf(-200, 0, 300, 200, 0)),
        EqualizerPreset("低音強調", listOf(700, 500, 0, -100, -200)),
        EqualizerPreset("高音強調", listOf(-200, -100, 0, 400, 600))
    )
    
    fun initialize(sessionId: Int) {
        try {
            if (sessionId == audioSessionId && equalizer != null) {
                return  // Already initialized with same session
            }
            
            release()  // Release old instance
            audioSessionId = sessionId
            
            equalizer = Equalizer(0, sessionId).apply {
                enabled = _state.value.isEnabled
            }
            
            updateStateFromEqualizer()
            Log.d("EqualizerManager", "Equalizer initialized with session $sessionId")
        } catch (e: Exception) {
            Log.e("EqualizerManager", "Failed to initialize equalizer", e)
        }
    }
    
    private fun updateStateFromEqualizer() {
        equalizer?.let { eq ->
            val numBands = eq.numberOfBands.toInt()
            val bandLevels = (0 until numBands).map { eq.getBandLevel(it.toShort()).toInt() }
            val bandFrequencies = (0 until numBands).map { 
                eq.getCenterFreq(it.toShort()) / 1000  // Convert to Hz
            }
            
            _state.value = _state.value.copy(
                bandLevels = bandLevels,
                minBandLevel = eq.bandLevelRange[0].toInt(),
                maxBandLevel = eq.bandLevelRange[1].toInt(),
                bandFrequencies = bandFrequencies
            )
        }
    }
    
    fun setEnabled(enabled: Boolean) {
        try {
            equalizer?.enabled = enabled
            _state.value = _state.value.copy(isEnabled = enabled)
        } catch (e: Exception) {
            Log.e("EqualizerManager", "Failed to set enabled", e)
        }
    }
    
    fun applyPreset(presetIndex: Int) {
        if (presetIndex < 0 || presetIndex >= presets.size) return
        
        try {
            val preset = presets[presetIndex]
            equalizer?.let { eq ->
                val numBands = eq.numberOfBands.toInt().coerceAtMost(preset.bands.size)
                for (i in 0 until numBands) {
                    val level = preset.bands[i].coerceIn(
                        eq.bandLevelRange[0].toInt(),
                        eq.bandLevelRange[1].toInt()
                    )
                    eq.setBandLevel(i.toShort(), level.toShort())
                }
                updateStateFromEqualizer()
                _state.value = _state.value.copy(currentPresetIndex = presetIndex)
            }
        } catch (e: Exception) {
            Log.e("EqualizerManager", "Failed to apply preset", e)
        }
    }
    
    fun setBandLevel(bandIndex: Int, level: Int) {
        try {
            equalizer?.let { eq ->
                val clampedLevel = level.coerceIn(
                    eq.bandLevelRange[0].toInt(),
                    eq.bandLevelRange[1].toInt()
                )
                eq.setBandLevel(bandIndex.toShort(), clampedLevel.toShort())
                updateStateFromEqualizer()
                _state.value = _state.value.copy(currentPresetIndex = -1)  // Custom
            }
        } catch (e: Exception) {
            Log.e("EqualizerManager", "Failed to set band level", e)
        }
    }
    
    fun release() {
        try {
            equalizer?.release()
            equalizer = null
        } catch (e: Exception) {
            Log.e("EqualizerManager", "Failed to release equalizer", e)
        }
    }
}
