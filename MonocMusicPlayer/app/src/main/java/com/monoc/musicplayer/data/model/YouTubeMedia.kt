package com.monoc.musicplayer.data.model

import android.net.Uri

/**
 * YouTube動画/音楽を表すデータクラス
 */
data class YouTubeMedia(
    val id: String,                     // YouTube動画ID
    val title: String,
    val artist: String,                 // チャンネル名
    val duration: Long,                 // ミリ秒
    val thumbnailUrl: String?,
    val streamUrl: String? = null,      // 音声ストリームURL（取得後に設定）
    val videoStreamUrl: String? = null, // 動画ストリームURL（オプション）
    val isAudioOnly: Boolean = true     // 音声のみか動画ありか
) {
    val durationFormatted: String
        get() {
            val minutes = (duration / 1000) / 60
            val seconds = (duration / 1000) % 60
            return String.format("%d:%02d", minutes, seconds)
        }
    
    /**
     * SongオブジェクトとしてExoPlayerで再生可能な形式に変換
     */
    fun toSong(): Song? {
        val url = streamUrl ?: return null
        return Song(
            id = id.hashCode().toLong(),
            title = title,
            artist = artist,
            album = "YouTube",
            duration = duration,
            uri = Uri.parse(url),
            albumArtUri = thumbnailUrl?.let { Uri.parse(it) },
            dateAdded = System.currentTimeMillis() / 1000,
            trackNumber = 0,
            youtubeVideoId = id  // YouTube動画IDを保持
        )
    }
    
    /**
     * キュー用のプレースホルダーSongを作成（ストリームURLなし）
     * 再生時に実際のストリームURLを取得する
     */
    fun toSongPlaceholder(): Song {
        return Song(
            id = id.hashCode().toLong(),
            title = title,
            artist = artist,
            album = "YouTube",
            duration = duration,
            uri = Uri.parse("youtube://$id"),  // プレースホルダーURI
            albumArtUri = thumbnailUrl?.let { Uri.parse(it) },
            dateAdded = System.currentTimeMillis() / 1000,
            trackNumber = 0,
            youtubeVideoId = id
        )
    }
}

/**
 * YouTube検索結果
 */
data class YouTubeSearchResult(
    val items: List<YouTubeMedia>,
    val nextPageToken: String? = null,
    val error: String? = null  // エラーメッセージ（デバッグ用）
)

/**
 * ストリーム品質
 */
enum class StreamQuality {
    AUDIO_LOW,
    AUDIO_MEDIUM,
    AUDIO_HIGH,
    VIDEO_360P,
    VIDEO_720P,
    VIDEO_1080P
}
