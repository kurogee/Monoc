package com.monoc.musicplayer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.monoc.musicplayer.data.model.FavoriteSong
import com.monoc.musicplayer.data.model.Playlist
import com.monoc.musicplayer.data.model.PlaylistSong
import com.monoc.musicplayer.data.model.RecentlyPlayed

@Database(
    entities = [
        Playlist::class,
        PlaylistSong::class,
        FavoriteSong::class,
        RecentlyPlayed::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MusicDatabase : RoomDatabase() {
    
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun recentlyPlayedDao(): RecentlyPlayedDao
    
    companion object {
        @Volatile
        private var INSTANCE: MusicDatabase? = null
        
        fun getDatabase(context: Context): MusicDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MusicDatabase::class.java,
                    "monoc_music_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
