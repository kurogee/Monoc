package com.monoc.musicplayer.data.model

import android.net.Uri

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val uri: Uri,
    val albumArtUri: Uri?,
    val dateAdded: Long = 0,
    val trackNumber: Int = 0,
    val youtubeVideoId: String? = null  // YouTube動画の場合はvideoIdを保持
) {
    val durationFormatted: String
        get() {
            val minutes = (duration / 1000) / 60
            val seconds = (duration / 1000) % 60
            return String.format("%d:%02d", minutes, seconds)
        }
    
    val isYouTube: Boolean
        get() = youtubeVideoId != null
}
