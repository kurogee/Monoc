package com.monoc.musicplayer.data.model

enum class RepeatMode {
    OFF,
    ONE,
    ALL
}

enum class PlayerState {
    IDLE,
    PLAYING,
    PAUSED,
    BUFFERING
}

data class PlaybackState(
    val currentSong: Song? = null,
    val isPlaying: Boolean = false,
    val currentPosition: Long = 0L,
    val duration: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playerState: PlayerState = PlayerState.IDLE
)
