package com.monoc.musicplayer.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * YouTubeお気に入り動画/音楽を保存するエンティティ
 */
@Entity(tableName = "youtube_favorites")
data class YouTubeFavorite(
    @PrimaryKey
    val videoId: String,           // YouTube動画ID
    val title: String,
    val artist: String,            // チャンネル名
    val duration: Long,            // ミリ秒
    val thumbnailUrl: String?,
    val isAudioOnly: Boolean = true,
    val addedAt: Long = System.currentTimeMillis()
) {
    /**
     * YouTubeMediaに変換
     */
    fun toYouTubeMedia(): YouTubeMedia {
        return YouTubeMedia(
            id = videoId,
            title = title,
            artist = artist,
            duration = duration,
            thumbnailUrl = thumbnailUrl,
            isAudioOnly = isAudioOnly
        )
    }
}

/**
 * YouTubeプレイリストアイテム
 */
@Entity(
    tableName = "youtube_playlist_songs",
    primaryKeys = ["playlistId", "videoId"]
)
data class YouTubePlaylistSong(
    val playlistId: Long,
    val videoId: String,
    val title: String,
    val artist: String,
    val duration: Long,
    val thumbnailUrl: String?,
    val isAudioOnly: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
    val orderIndex: Int = 0
) {
    /**
     * YouTubeMediaに変換
     */
    fun toYouTubeMedia(): YouTubeMedia {
        return YouTubeMedia(
            id = videoId,
            title = title,
            artist = artist,
            duration = duration,
            thumbnailUrl = thumbnailUrl,
            isAudioOnly = isAudioOnly
        )
    }
}
