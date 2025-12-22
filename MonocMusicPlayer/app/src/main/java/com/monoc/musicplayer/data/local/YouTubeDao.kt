package com.monoc.musicplayer.data.local

import androidx.room.*
import com.monoc.musicplayer.data.model.YouTubeFavorite
import com.monoc.musicplayer.data.model.YouTubePlaylistSong
import kotlinx.coroutines.flow.Flow

@Dao
interface YouTubeDao {
    
    // ========== お気に入り ==========
    
    @Query("SELECT * FROM youtube_favorites ORDER BY addedAt DESC")
    fun getAllFavorites(): Flow<List<YouTubeFavorite>>
    
    @Query("SELECT videoId FROM youtube_favorites")
    fun getFavoriteVideoIds(): Flow<List<String>>
    
    @Query("SELECT EXISTS(SELECT 1 FROM youtube_favorites WHERE videoId = :videoId)")
    fun isFavorite(videoId: String): Flow<Boolean>
    
    @Query("SELECT EXISTS(SELECT 1 FROM youtube_favorites WHERE videoId = :videoId)")
    suspend fun isFavoriteSync(videoId: String): Boolean
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addToFavorites(favorite: YouTubeFavorite)
    
    @Query("DELETE FROM youtube_favorites WHERE videoId = :videoId")
    suspend fun removeFromFavorites(videoId: String)
    
    @Transaction
    suspend fun toggleFavorite(favorite: YouTubeFavorite): Boolean {
        val exists = isFavoriteSync(favorite.videoId)
        if (exists) {
            removeFromFavorites(favorite.videoId)
        } else {
            addToFavorites(favorite)
        }
        return !exists
    }
    
    // ========== プレイリスト ==========
    
    @Query("SELECT * FROM youtube_playlist_songs WHERE playlistId = :playlistId ORDER BY orderIndex ASC")
    fun getYouTubeSongsForPlaylist(playlistId: Long): Flow<List<YouTubePlaylistSong>>
    
    @Query("SELECT videoId FROM youtube_playlist_songs WHERE playlistId = :playlistId ORDER BY orderIndex ASC")
    fun getYouTubeVideoIdsForPlaylist(playlistId: Long): Flow<List<String>>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addToPlaylist(playlistSong: YouTubePlaylistSong)
    
    @Query("DELETE FROM youtube_playlist_songs WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeFromPlaylist(playlistId: Long, videoId: String)
    
    @Query("DELETE FROM youtube_playlist_songs WHERE playlistId = :playlistId")
    suspend fun clearYouTubeFromPlaylist(playlistId: Long)
    
    @Query("SELECT MAX(orderIndex) FROM youtube_playlist_songs WHERE playlistId = :playlistId")
    suspend fun getMaxOrderIndex(playlistId: Long): Int?
    
    @Query("SELECT EXISTS(SELECT 1 FROM youtube_playlist_songs WHERE playlistId = :playlistId AND videoId = :videoId)")
    suspend fun isInPlaylist(playlistId: Long, videoId: String): Boolean
}
