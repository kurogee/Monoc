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
    
    // YouTube曲のストリームURL取得コールバック
    var onYouTubeStreamRequired: ((videoId: String, callback: (streamUrl: String?) -> Unit) -> Unit)? = null
    
    // YouTubeストリーム取得中のvideoId（重複取得防止）
    private var pendingYouTubeVideoId: String? = null
    // MediaItem更新中フラグ（onMediaItemTransitionの再帰防止）
    private var isUpdatingMediaItem: Boolean = false
    
    // Pending restore state (for when restore is called before controller is ready)
    private var pendingRestore: PendingRestoreState? = null
    
    private data class PendingRestoreState(
        val songs: List<Song>,
        val startIndex: Int,
        val startPosition: Long,
        val shuffleEnabled: Boolean = false,
        val repeatMode: RepeatMode = RepeatMode.OFF
    )
    
    // Callback for when controller is ready
    private var onControllerReady: (() -> Unit)? = null
    
    fun initialize() {
        val sessionToken = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture?.addListener({
            controller = controllerFuture?.get()
            setupPlayerListener()
            startPositionUpdates()
            
            // Execute pending restore if any
            pendingRestore?.let { pending ->
                executeRestore(pending)
                pendingRestore = null
            }
            
            onControllerReady?.invoke()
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
                
                // YouTube曲の場合、ストリームURLを取得して更新
                handleYouTubeStreamIfNeeded()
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
    
    /**
     * 現在の曲がYouTubeプレースホルダーの場合、ストリームURLを取得して更新
     */
    private fun handleYouTubeStreamIfNeeded() {
        // MediaItem更新中は処理しない（再帰防止）
        if (isUpdatingMediaItem) {
            android.util.Log.d("MusicPlayerController", "Skipping YouTube stream check - updating media item")
            return
        }
        
        controller?.let { ctrl ->
            val currentMediaItem = ctrl.currentMediaItem ?: return
            val uri = currentMediaItem.localConfiguration?.uri?.toString() ?: return
            
            // youtube://videoId 形式のプレースホルダーかチェック
            if (uri.startsWith("youtube://")) {
                val videoId = uri.removePrefix("youtube://")
                
                // 既に同じvideoIdのストリームを取得中なら重複して実行しない
                if (pendingYouTubeVideoId == videoId) {
                    android.util.Log.d("MusicPlayerController", "Already fetching stream for: $videoId")
                    return
                }
                
                android.util.Log.d("MusicPlayerController", "YouTube stream required for: $videoId")
                pendingYouTubeVideoId = videoId
                
                // 一時停止して読み込み待ち
                ctrl.pause()
                _playbackState.value = _playbackState.value.copy(playerState = PlayerState.BUFFERING)
                
                val requestedIndex = ctrl.currentMediaItemIndex
                
                // コールバックでストリームURLを取得
                onYouTubeStreamRequired?.invoke(videoId) { streamUrl ->
                    // コールバックが戻ってきた時に、まだ同じ曲か確認
                    val currentIndex = ctrl.currentMediaItemIndex
                    if (currentIndex != requestedIndex || pendingYouTubeVideoId != videoId) {
                        android.util.Log.d("MusicPlayerController", "Track changed while fetching stream, ignoring result for $videoId")
                        pendingYouTubeVideoId = null
                        return@invoke
                    }
                    
                    if (streamUrl != null) {
                        android.util.Log.d("MusicPlayerController", "Got stream URL for $videoId: ${streamUrl.take(100)}")
                        updateYouTubeMediaItem(videoId, streamUrl, requestedIndex)
                    } else {
                        android.util.Log.e("MusicPlayerController", "Failed to get stream URL for $videoId")
                        pendingYouTubeVideoId = null
                        // 次の曲に進む
                        ctrl.seekToNext()
                    }
                }
            }
        }
    }
    
    /**
     * YouTubeメディアアイテムを実際のストリームURLで更新して再生
     */
    private fun updateYouTubeMediaItem(videoId: String, streamUrl: String, targetIndex: Int) {
        controller?.let { ctrl ->
            // フラグを立てて再帰を防止
            isUpdatingMediaItem = true
            
            try {
                val currentIndex = ctrl.currentMediaItemIndex
                if (currentIndex != targetIndex) {
                    android.util.Log.d("MusicPlayerController", "Index changed, skipping update for $videoId")
                    return
                }
                
                val currentSong = songList.getOrNull(currentIndex) ?: return
                
                // 曲リストを更新（ストリームURLを持つSongに置き換え）
                val updatedSong = currentSong.copy(
                    uri = android.net.Uri.parse(streamUrl)
                )
                songList = songList.toMutableList().apply {
                    set(currentIndex, updatedSong)
                }
                _currentQueue.value = songList
                
                // 新しいMediaItemを作成
                val newMediaItem = MediaItem.Builder()
                    .setUri(streamUrl)
                    .setMediaId(updatedSong.id.toString())
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(updatedSong.title)
                            .setArtist(updatedSong.artist)
                            .setAlbumTitle(updatedSong.album)
                            .setArtworkUri(updatedSong.albumArtUri)
                            .build()
                    )
                    .build()
                
                // 現在の位置のメディアアイテムを置き換え
                ctrl.removeMediaItem(currentIndex)
                ctrl.addMediaItem(currentIndex, newMediaItem)
                ctrl.seekTo(currentIndex, 0)
                ctrl.prepare()
                ctrl.play()
                
                _playbackState.value = _playbackState.value.copy(currentSong = updatedSong)
                android.util.Log.d("MusicPlayerController", "Successfully updated and started playing $videoId")
            } finally {
                // フラグをリセット
                isUpdatingMediaItem = false
                pendingYouTubeVideoId = null
            }
        }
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
            // 現在のシャッフル・リピートモードを保存
            val wasShuffleEnabled = ctrl.shuffleModeEnabled
            val previousRepeatMode = ctrl.repeatMode
            
            ctrl.setMediaItems(mediaItems, startIndex, 0)
            ctrl.prepare()
            
            // シャッフル・リピートモードを復元（Bluetooth接続維持のため）
            ctrl.shuffleModeEnabled = wasShuffleEnabled
            ctrl.repeatMode = previousRepeatMode
            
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
        
        controller?.let { ctrl ->
            // 同じキューで再生中の場合は、プレイリストを再設定せずにシークする
            // これによりシャッフル再生中のBluetooth切断を防ぐ
            if (isSameQueue(songsToPlay)) {
                // シャッフルモードが有効な場合、実際のメディアアイテムインデックスを探す
                val targetMediaItemIndex = if (ctrl.shuffleModeEnabled) {
                    findMediaItemIndexForSong(ctrl, song)
                } else {
                    index
                }
                
                if (targetMediaItemIndex >= 0) {
                    ctrl.seekTo(targetMediaItemIndex, 0)
                    if (!ctrl.isPlaying) {
                        ctrl.play()
                    }
                    _playbackState.value = _playbackState.value.copy(currentSong = song)
                    _currentIndex.value = targetMediaItemIndex
                    return
                }
            }
        }
        
        // 新しいキューの場合は通常通りセット
        setQueue(songsToPlay, index)
    }
    
    /**
     * 現在のキューと指定されたリストが同じかどうかを確認
     */
    private fun isSameQueue(songs: List<Song>): Boolean {
        if (songList.size != songs.size) return false
        if (songList.isEmpty()) return false
        
        // IDで比較（順序は関係なく、同じ曲のセットかどうか）
        val currentIds = songList.map { it.id }.toSet()
        val newIds = songs.map { it.id }.toSet()
        return currentIds == newIds
    }
    
    /**
     * シャッフル再生中に特定の曲のメディアアイテムインデックスを探す
     */
    private fun findMediaItemIndexForSong(ctrl: MediaController, song: Song): Int {
        val mediaItemCount = ctrl.mediaItemCount
        for (i in 0 until mediaItemCount) {
            val mediaItem = ctrl.getMediaItemAt(i)
            if (mediaItem.mediaId == song.id.toString()) {
                return i
            }
        }
        return -1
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
        
        val pending = PendingRestoreState(
            songs = songs,
            startIndex = startIndex,
            startPosition = startPosition
        )
        
        // If controller is ready, execute immediately; otherwise save for later
        if (controller != null) {
            executeRestore(pending)
        } else {
            pendingRestore = pending
        }
    }
    
    private fun executeRestore(state: PendingRestoreState) {
        val songs = state.songs
        val startIndex = state.startIndex
        val startPosition = state.startPosition
        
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
            
            // Apply shuffle and repeat modes
            ctrl.shuffleModeEnabled = state.shuffleEnabled
            ctrl.repeatMode = when (state.repeatMode) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            }
        }
        
        val safeIndex = startIndex.coerceIn(0, songs.size - 1)
        _playbackState.value = _playbackState.value.copy(
            currentSong = songs[safeIndex],
            currentPosition = startPosition,
            shuffleEnabled = state.shuffleEnabled,
            repeatMode = state.repeatMode
        )
        _currentIndex.value = safeIndex
    }
    
    /**
     * キューを復元（シャッフル・リピート込み）
     */
    fun restoreQueueWithOptions(
        songs: List<Song>,
        startIndex: Int,
        startPosition: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ) {
        if (songs.isEmpty()) return
        
        val pending = PendingRestoreState(
            songs = songs,
            startIndex = startIndex,
            startPosition = startPosition,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode
        )
        
        if (controller != null) {
            executeRestore(pending)
        } else {
            pendingRestore = pending
        }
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
