package com.monoc.musicplayer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.monoc.musicplayer.data.model.FavoriteSong
import com.monoc.musicplayer.data.model.MusicAlarm
import com.monoc.musicplayer.data.model.Playlist
import com.monoc.musicplayer.data.model.PlaylistSong
import com.monoc.musicplayer.data.model.RecentlyPlayed

@Database(
    entities = [
        Playlist::class,
        PlaylistSong::class,
        FavoriteSong::class,
        RecentlyPlayed::class,
        MusicAlarm::class
    ],
    version = 2,
    exportSchema = false
)
abstract class MusicDatabase : RoomDatabase() {
    
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun recentlyPlayedDao(): RecentlyPlayedDao
    abstract fun musicAlarmDao(): MusicAlarmDao
    
    companion object {
        @Volatile
        private var INSTANCE: MusicDatabase? = null
        
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS music_alarms (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        songId INTEGER NOT NULL,
                        hour INTEGER NOT NULL,
                        minute INTEGER NOT NULL,
                        isEnabled INTEGER NOT NULL DEFAULT 1,
                        daysOfWeek INTEGER NOT NULL DEFAULT 0,
                        volume REAL NOT NULL DEFAULT 0.7,
                        startPosition INTEGER NOT NULL DEFAULT 0,
                        fadeInDuration INTEGER NOT NULL DEFAULT 5000,
                        label TEXT NOT NULL DEFAULT ''
                    )
                """)
            }
        }
        
        fun getDatabase(context: Context): MusicDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MusicDatabase::class.java,
                    "monoc_music_database"
                )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
