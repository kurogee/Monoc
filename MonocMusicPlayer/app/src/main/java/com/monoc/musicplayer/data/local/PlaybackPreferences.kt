package com.monoc.musicplayer.data.local

import android.content.Context
import android.content.SharedPreferences
import com.monoc.musicplayer.data.model.RepeatMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * 再生状態を保存・復元するためのPreferencesマネージャー
 */
class PlaybackPreferences(context: Context) {
    
    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME, Context.MODE_PRIVATE
    )
    
    companion object {
        private const val PREFS_NAME = "playback_state"
        
        // Keys
        private const val KEY_CURRENT_SONG_ID = "current_song_id"
        private const val KEY_CURRENT_POSITION = "current_position"
        private const val KEY_QUEUE_SONG_IDS = "queue_song_ids"
        private const val KEY_QUEUE_INDEX = "queue_index"
        private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
        private const val KEY_REPEAT_MODE = "repeat_mode"
        
        // Equalizer keys
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET_INDEX = "eq_preset_index"
        private const val KEY_EQ_BAND_LEVELS = "eq_band_levels"
    }
    
    // --- Save Methods ---
    
    fun saveCurrentSongId(songId: Long) {
        prefs.edit().putLong(KEY_CURRENT_SONG_ID, songId).apply()
    }
    
    fun saveCurrentPosition(position: Long) {
        prefs.edit().putLong(KEY_CURRENT_POSITION, position).apply()
    }
    
    fun saveQueueSongIds(songIds: List<Long>) {
        val jsonArray = JSONArray(songIds)
        prefs.edit().putString(KEY_QUEUE_SONG_IDS, jsonArray.toString()).apply()
    }
    
    fun saveQueueIndex(index: Int) {
        prefs.edit().putInt(KEY_QUEUE_INDEX, index).apply()
    }
    
    fun saveShuffleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHUFFLE_ENABLED, enabled).apply()
    }
    
    fun saveRepeatMode(mode: RepeatMode) {
        prefs.edit().putInt(KEY_REPEAT_MODE, mode.ordinal).apply()
    }
    
    fun saveEqualizerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
    }
    
    fun saveEqualizerPresetIndex(index: Int) {
        prefs.edit().putInt(KEY_EQ_PRESET_INDEX, index).apply()
    }
    
    fun saveEqualizerBandLevels(levels: List<Int>) {
        val jsonArray = JSONArray(levels)
        prefs.edit().putString(KEY_EQ_BAND_LEVELS, jsonArray.toString()).apply()
    }
    
    /**
     * 全ての再生状態を一括保存
     */
    fun savePlaybackState(
        currentSongId: Long?,
        currentPosition: Long,
        queueSongIds: List<Long>,
        queueIndex: Int,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ) {
        prefs.edit().apply {
            putLong(KEY_CURRENT_SONG_ID, currentSongId ?: -1L)
            putLong(KEY_CURRENT_POSITION, currentPosition)
            putString(KEY_QUEUE_SONG_IDS, JSONArray(queueSongIds).toString())
            putInt(KEY_QUEUE_INDEX, queueIndex)
            putBoolean(KEY_SHUFFLE_ENABLED, shuffleEnabled)
            putInt(KEY_REPEAT_MODE, repeatMode.ordinal)
        }.apply()
    }
    
    /**
     * イコライザ状態を一括保存
     */
    fun saveEqualizerState(
        enabled: Boolean,
        presetIndex: Int,
        bandLevels: List<Int>
    ) {
        prefs.edit().apply {
            putBoolean(KEY_EQ_ENABLED, enabled)
            putInt(KEY_EQ_PRESET_INDEX, presetIndex)
            putString(KEY_EQ_BAND_LEVELS, JSONArray(bandLevels).toString())
        }.apply()
    }
    
    // --- Load Methods ---
    
    fun getCurrentSongId(): Long? {
        val id = prefs.getLong(KEY_CURRENT_SONG_ID, -1L)
        return if (id == -1L) null else id
    }
    
    fun getCurrentPosition(): Long {
        return prefs.getLong(KEY_CURRENT_POSITION, 0L)
    }
    
    fun getQueueSongIds(): List<Long> {
        val jsonString = prefs.getString(KEY_QUEUE_SONG_IDS, null) ?: return emptyList()
        return try {
            val jsonArray = JSONArray(jsonString)
            (0 until jsonArray.length()).map { jsonArray.getLong(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }
    
    fun getQueueIndex(): Int {
        return prefs.getInt(KEY_QUEUE_INDEX, 0)
    }
    
    fun getShuffleEnabled(): Boolean {
        return prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)
    }
    
    fun getRepeatMode(): RepeatMode {
        val ordinal = prefs.getInt(KEY_REPEAT_MODE, 0)
        return RepeatMode.entries.getOrElse(ordinal) { RepeatMode.OFF }
    }
    
    fun getEqualizerEnabled(): Boolean {
        return prefs.getBoolean(KEY_EQ_ENABLED, false)
    }
    
    fun getEqualizerPresetIndex(): Int {
        return prefs.getInt(KEY_EQ_PRESET_INDEX, 0)
    }
    
    fun getEqualizerBandLevels(): List<Int> {
        val jsonString = prefs.getString(KEY_EQ_BAND_LEVELS, null) ?: return emptyList()
        return try {
            val jsonArray = JSONArray(jsonString)
            (0 until jsonArray.length()).map { jsonArray.getInt(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }
    
    /**
     * 保存された状態があるかどうか
     */
    fun hasSavedState(): Boolean {
        return getCurrentSongId() != null
    }
    
    /**
     * 全ての保存データをクリア
     */
    fun clear() {
        prefs.edit().clear().apply()
    }
}

/**
 * 保存された再生状態を表すデータクラス
 */
data class SavedPlaybackState(
    val currentSongId: Long?,
    val currentPosition: Long,
    val queueSongIds: List<Long>,
    val queueIndex: Int,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode
)
