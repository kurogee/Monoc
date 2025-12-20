package com.monoc.musicplayer.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "music_alarms")
data class MusicAlarm(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: Long,
    val hour: Int,
    val minute: Int,
    val isEnabled: Boolean = true,
    val daysOfWeek: Int = 0, // Bitmask: 1=Mon, 2=Tue, 4=Wed, 8=Thu, 16=Fri, 32=Sat, 64=Sun
    val volume: Float = 0.7f, // 0.0 to 1.0
    val startPosition: Long = 0, // Start position in milliseconds
    val fadeInDuration: Int = 5000, // Fade in duration in milliseconds
    val label: String = ""
) {
    fun isRepeating(): Boolean = daysOfWeek != 0
    
    fun isDayEnabled(day: Int): Boolean = (daysOfWeek and (1 shl day)) != 0
    
    companion object {
        const val MONDAY = 0
        const val TUESDAY = 1
        const val WEDNESDAY = 2
        const val THURSDAY = 3
        const val FRIDAY = 4
        const val SATURDAY = 5
        const val SUNDAY = 6
    }
}
