package com.monoc.musicplayer.data.local

import androidx.room.*
import com.monoc.musicplayer.data.model.FavoriteSong
import com.monoc.musicplayer.data.model.Playlist
import com.monoc.musicplayer.data.model.PlaylistSong
import com.monoc.musicplayer.data.model.RecentlyPlayed
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun getAllPlaylists(): Flow<List<Playlist>>
    
    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun getPlaylistById(id: Long): Playlist?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: Playlist): Long
    
    @Update
    suspend fun updatePlaylist(playlist: Playlist)
    
    @Delete
    suspend fun deletePlaylist(playlist: Playlist)
    
    @Query("SELECT songId FROM playlist_songs WHERE playlistId = :playlistId ORDER BY orderIndex ASC")
    fun getSongIdsForPlaylist(playlistId: Long): Flow<List<Long>>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistSong(playlistSong: PlaylistSong)
    
    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeFromPlaylist(playlistId: Long, songId: Long)
    
    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun clearPlaylist(playlistId: Long)
    
    @Query("SELECT MAX(orderIndex) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun getMaxOrderIndex(playlistId: Long): Int?
}

@Dao
interface FavoriteDao {
    
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun getAllFavorites(): Flow<List<FavoriteSong>>
    
    @Query("SELECT songId FROM favorites")
    fun getFavoriteSongIds(): Flow<List<Long>>
    
    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    fun isFavorite(songId: Long): Flow<Boolean>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addToFavorites(favorite: FavoriteSong)
    
    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun removeFromFavorites(songId: Long)
    
    @Transaction
    suspend fun toggleFavorite(songId: Long): Boolean {
        val exists = isFavoriteSync(songId)
        if (exists) {
            removeFromFavorites(songId)
        } else {
            addToFavorites(FavoriteSong(songId = songId))
        }
        return !exists
    }
    
    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    suspend fun isFavoriteSync(songId: Long): Boolean
}

@Dao
interface RecentlyPlayedDao {
    
    @Query("SELECT * FROM recently_played ORDER BY playedAt DESC LIMIT 50")
    fun getRecentlyPlayed(): Flow<List<RecentlyPlayed>>
    
    @Query("SELECT songId FROM recently_played ORDER BY playedAt DESC LIMIT 50")
    fun getRecentlyPlayedSongIds(): Flow<List<Long>>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(recentlyPlayed: RecentlyPlayed)
    
    @Query("SELECT * FROM recently_played WHERE songId = :songId")
    suspend fun getById(songId: Long): RecentlyPlayed?
    
    @Transaction
    suspend fun recordPlay(songId: Long) {
        val existing = getById(songId)
        if (existing != null) {
            upsert(existing.copy(playedAt = System.currentTimeMillis(), playCount = existing.playCount + 1))
        } else {
            upsert(RecentlyPlayed(songId = songId))
        }
    }
    
    @Query("DELETE FROM recently_played")
    suspend fun clearHistory()
}
