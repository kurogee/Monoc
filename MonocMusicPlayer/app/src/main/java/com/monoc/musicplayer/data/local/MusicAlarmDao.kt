package com.monoc.musicplayer.data.local

import androidx.room.*
import com.monoc.musicplayer.data.model.MusicAlarm
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicAlarmDao {
    @Query("SELECT * FROM music_alarms ORDER BY hour, minute")
    fun getAllAlarms(): Flow<List<MusicAlarm>>
    
    @Query("SELECT * FROM music_alarms WHERE isEnabled = 1 ORDER BY hour, minute")
    fun getEnabledAlarms(): Flow<List<MusicAlarm>>
    
    @Query("SELECT * FROM music_alarms WHERE id = :id")
    suspend fun getAlarmById(id: Long): MusicAlarm?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: MusicAlarm): Long
    
    @Update
    suspend fun updateAlarm(alarm: MusicAlarm)
    
    @Delete
    suspend fun deleteAlarm(alarm: MusicAlarm)
    
    @Query("UPDATE music_alarms SET isEnabled = :enabled WHERE id = :id")
    suspend fun setAlarmEnabled(id: Long, enabled: Boolean)
}
