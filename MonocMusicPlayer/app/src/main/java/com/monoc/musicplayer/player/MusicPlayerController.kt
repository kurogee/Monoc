package com.monoc.musicplayer.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.monoc.musicplayer.data.model.PlaybackState
import com.monoc.musicplayer.data.model.PlayerState
import com.monoc.musicplayer.data.model.RepeatMode
import com.monoc.musicplayer.data.model.Song
import com.monoc.musicplayer.service.MusicPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MusicPlayerController(private val context: Context) {
    
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    
    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()
    
    private val _currentQueue = MutableStateFlow<List<Song>>(emptyList())
    val currentQueue: StateFlow<List<Song>> = _currentQueue.asStateFlow()
    
    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()
    
    private var positionUpdateJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)
    
    private var songList: List<Song> = emptyList()
    
    fun initialize() {
        val sessionToken = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture?.addListener({
            controller = controllerFuture?.get()
            setupPlayerListener()
            startPositionUpdates()
        }, MoreExecutors.directExecutor())
    }
    
    private fun setupPlayerListener() {
        controller?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlaybackState()
            }
            
            override fun onPlaybackStateChanged(state: Int) {
                val playerState = when (state) {
                    Player.STATE_IDLE -> PlayerState.IDLE
                    Player.STATE_BUFFERING -> PlayerState.BUFFERING
                    Player.STATE_READY -> if (controller?.isPlaying == true) PlayerState.PLAYING else PlayerState.PAUSED
                    Player.STATE_ENDED -> PlayerState.IDLE
                    else -> PlayerState.IDLE
                }
                _playbackState.value = _playbackState.value.copy(playerState = playerState)
                updatePlaybackState()
            }
            
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                updateCurrentSong()
                updatePlaybackState()
            }
            
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _playbackState.value = _playbackState.value.copy(shuffleEnabled = shuffleModeEnabled)
            }
            
            override fun onRepeatModeChanged(repeatMode: Int) {
                val mode = when (repeatMode) {
                    Player.REPEAT_MODE_OFF -> RepeatMode.OFF
                    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                    else -> RepeatMode.OFF
                }
                _playbackState.value = _playbackState.value.copy(repeatMode = mode)
            }
        })
    }
    
    private fun startPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = scope.launch {
            while (isActive) {
                controller?.let { ctrl ->
                    if (ctrl.isPlaying) {
                        _playbackState.value = _playbackState.value.copy(
                            currentPosition = ctrl.currentPosition,
                            duration = ctrl.duration.coerceAtLeast(0)
                        )
                    }
                }
                delay(500)
            }
        }
    }
    
    private fun updatePlaybackState() {
        controller?.let { ctrl ->
            _playbackState.value = _playbackState.value.copy(
                isPlaying = ctrl.isPlaying,
                currentPosition = ctrl.currentPosition,
                duration = ctrl.duration.coerceAtLeast(0)
            )
            _currentIndex.value = ctrl.currentMediaItemIndex
        }
    }
    
    private fun updateCurrentSong() {
        controller?.let { ctrl ->
            val currentMediaItem = ctrl.currentMediaItem
            val mediaId = currentMediaItem?.mediaId
            
            // MediaIdから曲を探す（より確実な方法）
            val song = if (mediaId != null) {
                songList.find { it.id.toString() == mediaId }
            } else {
                null
            }
            
            if (song != null) {
                _playbackState.value = _playbackState.value.copy(currentSong = song)
            }
            _currentIndex.value = ctrl.currentMediaItemIndex
        }
    }
    
    fun setQueue(songs: List<Song>, startIndex: Int = 0) {
        songList = songs
        _currentQueue.value = songs
        
        val mediaItems = songs.map { song ->
            MediaItem.Builder()
                .setUri(song.uri)
                .setMediaId(song.id.toString())
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.title)
                        .setArtist(song.artist)
                        .setAlbumTitle(song.album)
                        .setArtworkUri(song.albumArtUri)
                        .build()
                )
                .build()
        }
        
        controller?.let { ctrl ->
            ctrl.setMediaItems(mediaItems, startIndex, 0)
            ctrl.prepare()
            ctrl.play()
        }
        
        if (startIndex >= 0 && startIndex < songs.size) {
            _playbackState.value = _playbackState.value.copy(currentSong = songs[startIndex])
            _currentIndex.value = startIndex
        }
    }
    
    fun playSong(song: Song, queue: List<Song>? = null) {
        val songsToPlay = queue ?: listOf(song)
        val index = if (queue != null) queue.indexOfFirst { it.id == song.id }.coerceAtLeast(0) else 0
        setQueue(songsToPlay, index)
    }
    
    fun play() {
        controller?.play()
    }
    
    fun pause() {
        controller?.pause()
    }
    
    fun playPause() {
        controller?.let { ctrl ->
            if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
        }
    }
    
    fun seekTo(position: Long) {
        controller?.seekTo(position)
        _playbackState.value = _playbackState.value.copy(currentPosition = position)
    }
    
    fun seekForward(seconds: Int = 10) {
        controller?.let { ctrl ->
            val newPosition = (ctrl.currentPosition + seconds * 1000).coerceAtMost(ctrl.duration)
            seekTo(newPosition)
        }
    }
    
    fun seekBackward(seconds: Int = 10) {
        controller?.let { ctrl ->
            val newPosition = (ctrl.currentPosition - seconds * 1000).coerceAtLeast(0)
            seekTo(newPosition)
        }
    }
    
    fun skipToNext() {
        controller?.let { ctrl ->
            if (ctrl.hasNextMediaItem()) {
                ctrl.seekToNext()
            } else if (ctrl.repeatMode == Player.REPEAT_MODE_ALL || ctrl.repeatMode == Player.REPEAT_MODE_ONE) {
                // リピートが有効なら最初に戻る
                ctrl.seekTo(0, 0)
            } else if (songList.isNotEmpty()) {
                // リピートオフでも最初に戻る（リストをループ）
                ctrl.seekTo(0, 0)
            }
            updateCurrentSong()
        }
    }
    
    fun skipToPrevious() {
        controller?.let { ctrl ->
            if (ctrl.currentPosition > 3000) {
                ctrl.seekTo(0)
            } else {
                ctrl.seekToPrevious()
            }
        }
    }
    
    fun toggleShuffle() {
        controller?.let { ctrl ->
            ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
        }
    }
    
    fun toggleRepeat() {
        controller?.let { ctrl ->
            ctrl.repeatMode = when (ctrl.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }
    
    fun skipToIndex(index: Int) {
        controller?.seekTo(index, 0)
    }
    
    /**
     * 保存された状態からキューを復元（再生は開始しない）
     */
    fun restoreQueue(songs: List<Song>, startIndex: Int, startPosition: Long) {
        if (songs.isEmpty()) return
        
        songList = songs
        _currentQueue.value = songs
        
        val mediaItems = songs.map { song ->
            MediaItem.Builder()
                .setUri(song.uri)
                .setMediaId(song.id.toString())
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.title)
                        .setArtist(song.artist)
                        .setAlbumTitle(song.album)
                        .setArtworkUri(song.albumArtUri)
                        .build()
                )
                .build()
        }
        
        controller?.let { ctrl ->
            ctrl.setMediaItems(mediaItems, startIndex, startPosition)
            ctrl.prepare()
            // 再生は開始しない（一時停止状態）
        }
        
        val safeIndex = startIndex.coerceIn(0, songs.size - 1)
        _playbackState.value = _playbackState.value.copy(
            currentSong = songs[safeIndex],
            currentPosition = startPosition
        )
        _currentIndex.value = safeIndex
    }
    
    /**
     * シャッフルモードを設定
     */
    fun setShuffleMode(enabled: Boolean) {
        controller?.shuffleModeEnabled = enabled
    }
    
    /**
     * リピートモードを設定
     */
    fun setRepeatMode(mode: RepeatMode) {
        controller?.repeatMode = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        }
    }
    
    fun release() {
        positionUpdateJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}
