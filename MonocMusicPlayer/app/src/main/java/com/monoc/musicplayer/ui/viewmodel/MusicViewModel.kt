package com.monoc.musicplayer.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.monoc.musicplayer.audio.EqualizerManager
import com.monoc.musicplayer.data.local.MusicDatabase
import com.monoc.musicplayer.data.local.PlaybackPreferences
import com.monoc.musicplayer.data.model.*
import com.monoc.musicplayer.data.repository.MusicRepository
import com.monoc.musicplayer.player.MusicPlayerController
import com.monoc.musicplayer.service.MusicPlaybackService
import com.monoc.musicplayer.youtube.YouTubeExtractor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MusicViewModel(
    private val musicRepository: MusicRepository,
    private val database: MusicDatabase,
    private val playerController: MusicPlayerController,
    private val equalizerManager: EqualizerManager,
    private val playbackPreferences: PlaybackPreferences,
    private val youtubeExtractor: YouTubeExtractor = YouTubeExtractor()
) : ViewModel() {
    
    // Songs
    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()
    
    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    
    // Sort order
    private val _sortOrder = MutableStateFlow(SortOrder.TITLE_ASC)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()
    
    // Theme mode
    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()
    
    // Sleep timer
    private val _sleepTimerRemaining = MutableStateFlow<Long?>(null)
    val sleepTimerRemaining: StateFlow<Long?> = _sleepTimerRemaining.asStateFlow()
    private var sleepTimerJob: Job? = null
    
    // YouTube
    private val _youtubeSearchResults = MutableStateFlow<List<YouTubeMedia>>(emptyList())
    val youtubeSearchResults: StateFlow<List<YouTubeMedia>> = _youtubeSearchResults.asStateFlow()
    
    private val _isYouTubeLoading = MutableStateFlow(false)
    val isYouTubeLoading: StateFlow<Boolean> = _isYouTubeLoading.asStateFlow()
    
    private val _youtubeError = MutableStateFlow<String?>(null)
    val youtubeError: StateFlow<String?> = _youtubeError.asStateFlow()
    
    // YouTube Favorites
    val youtubeFavorites: StateFlow<List<YouTubeFavorite>> = database.youtubeDao()
        .getAllFavorites()
        .onEach { favorites ->
            android.util.Log.d("MusicViewModel", "YouTube favorites updated: ${favorites.size} items")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    
    val youtubeFavoriteIds: StateFlow<List<String>> = database.youtubeDao()
        .getFavoriteVideoIds()
        .onEach { ids ->
            android.util.Log.d("MusicViewModel", "YouTube favorite IDs updated: ${ids.size} items - $ids")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    
    // Equalizer
    val equalizerState = equalizerManager.state
    val equalizerPresets = equalizerManager.presets
    
    // Search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    
    private val _searchResults = MutableStateFlow<List<Song>>(emptyList())
    val searchResults: StateFlow<List<Song>> = _searchResults.asStateFlow()
    
    // Playback
    val playbackState: StateFlow<PlaybackState> = playerController.playbackState
    val currentQueue: StateFlow<List<Song>> = playerController.currentQueue
    val currentIndex: StateFlow<Int> = playerController.currentIndex
    
    // Playlists
    val playlists: StateFlow<List<Playlist>> = database.playlistDao()
        .getAllPlaylists()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    
    // Favorites
    val favoriteSongIds: StateFlow<List<Long>> = database.favoriteDao()
        .getFavoriteSongIds()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    
    private val _favoriteSongs = MutableStateFlow<List<Song>>(emptyList())
    val favoriteSongs: StateFlow<List<Song>> = _favoriteSongs.asStateFlow()
    
    // Recently Played
    private val _recentlyPlayed = MutableStateFlow<List<Song>>(emptyList())
    val recentlyPlayed: StateFlow<List<Song>> = _recentlyPlayed.asStateFlow()
    
    // Restoration flag
    private var hasRestoredState = false
    
    init {
        playerController.initialize()
        
        // Set up YouTube stream callback for queue playback
        playerController.onYouTubeStreamRequired = { videoId, callback ->
            viewModelScope.launch {
                try {
                    Log.d("MusicViewModel", "Fetching stream for YouTube video: $videoId")
                    val media = youtubeExtractor.getMediaDetails(videoId)
                    if (media != null) {
                        Log.d("MusicViewModel", "Got stream URL for $videoId: ${media.streamUrl?.take(100)}")
                        callback(media.streamUrl)
                    } else {
                        Log.e("MusicViewModel", "Failed to get stream for $videoId")
                        callback(null)
                    }
                } catch (e: Exception) {
                    Log.e("MusicViewModel", "Error fetching stream for $videoId", e)
                    callback(null)
                }
            }
        }
        
        // Initialize equalizer when playback starts
        viewModelScope.launch {
            playbackState.collect { state ->
                if (state.currentSong != null && MusicPlaybackService.audioSessionId != 0) {
                    equalizerManager.initialize(MusicPlaybackService.audioSessionId)
                    // Restore equalizer settings
                    restoreEqualizerSettings()
                }
            }
        }
        
        // Auto-save playback state periodically
        viewModelScope.launch {
            while (true) {
                delay(5000) // Save every 5 seconds
                savePlaybackState()
            }
        }
        
        // Load favorite songs when favorite IDs change
        viewModelScope.launch {
            database.favoriteDao().getFavoriteSongIds().collect { ids ->
                if (ids.isNotEmpty()) {
                    musicRepository.getSongsByIds(ids).collect { songs ->
                        _favoriteSongs.value = songs
                    }
                } else {
                    _favoriteSongs.value = emptyList()
                }
            }
        }
        
        // Load recently played
        viewModelScope.launch {
            database.recentlyPlayedDao().getRecentlyPlayedSongIds().collect { ids ->
                if (ids.isNotEmpty()) {
                    musicRepository.getSongsByIds(ids).collect { songs ->
                        _recentlyPlayed.value = songs
                    }
                } else {
                    _recentlyPlayed.value = emptyList()
                }
            }
        }
    }
    
    fun loadSongs() {
        viewModelScope.launch {
            _isLoading.value = true
            musicRepository.getAllSongs().collect { songList ->
                _songs.value = sortSongs(songList)
                _isLoading.value = false
                
                // Restore playback state after songs are loaded (only once)
                if (!hasRestoredState && songList.isNotEmpty()) {
                    hasRestoredState = true
                    restorePlaybackState(songList)
                }
            }
        }
    }
    
    private fun restorePlaybackState(allSongs: List<Song>) {
        val savedQueueIds = playbackPreferences.getQueueSongIds()
        if (savedQueueIds.isEmpty()) return
        
        // Map song IDs to Song objects
        val songMap = allSongs.associateBy { it.id }
        val queueSongs = savedQueueIds.mapNotNull { songMap[it] }
        
        if (queueSongs.isEmpty()) return
        
        val queueIndex = playbackPreferences.getQueueIndex()
        val position = playbackPreferences.getCurrentPosition()
        val shuffleEnabled = playbackPreferences.getShuffleEnabled()
        val repeatMode = playbackPreferences.getRepeatMode()
        
        // Restore queue with all options (handles controller not ready case)
        playerController.restoreQueueWithOptions(
            songs = queueSongs,
            startIndex = queueIndex.coerceIn(0, queueSongs.size - 1),
            startPosition = position,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode
        )
    }
    
    private fun restoreEqualizerSettings() {
        if (playbackPreferences.getEqualizerEnabled()) {
            equalizerManager.setEnabled(true)
            val presetIndex = playbackPreferences.getEqualizerPresetIndex()
            if (presetIndex >= 0) {
                equalizerManager.applyPreset(presetIndex)
            } else {
                // Custom band levels
                val bandLevels = playbackPreferences.getEqualizerBandLevels()
                bandLevels.forEachIndexed { index, level ->
                    equalizerManager.setBandLevel(index, level)
                }
            }
        }
    }
    
    private fun savePlaybackState() {
        val state = playbackState.value
        val queue = currentQueue.value
        val index = currentIndex.value
        
        if (queue.isNotEmpty()) {
            playbackPreferences.savePlaybackState(
                currentSongId = state.currentSong?.id,
                currentPosition = state.currentPosition,
                queueSongIds = queue.map { it.id },
                queueIndex = index,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode
            )
        }
    }
    
    fun saveEqualizerSettings() {
        val eqState = equalizerState.value
        playbackPreferences.saveEqualizerState(
            enabled = eqState.isEnabled,
            presetIndex = eqState.currentPresetIndex,
            bandLevels = eqState.bandLevels
        )
    }
    
    private fun sortSongs(songs: List<Song>): List<Song> {
        return when (_sortOrder.value) {
            SortOrder.TITLE_ASC -> songs.sortedBy { it.title.lowercase() }
            SortOrder.TITLE_DESC -> songs.sortedByDescending { it.title.lowercase() }
            SortOrder.ARTIST_ASC -> songs.sortedBy { it.artist.lowercase() }
            SortOrder.ARTIST_DESC -> songs.sortedByDescending { it.artist.lowercase() }
            SortOrder.DATE_ASC -> songs.sortedBy { it.dateAdded }
            SortOrder.DATE_DESC -> songs.sortedByDescending { it.dateAdded }
            SortOrder.DURATION_ASC -> songs.sortedBy { it.duration }
            SortOrder.DURATION_DESC -> songs.sortedByDescending { it.duration }
        }
    }
    
    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
        _songs.value = sortSongs(_songs.value)
    }
    
    // Theme
    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
    }
    
    // Sleep Timer
    fun setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        val endTime = System.currentTimeMillis() + minutes * 60 * 1000L
        sleepTimerJob = viewModelScope.launch {
            while (true) {
                val remaining = endTime - System.currentTimeMillis()
                if (remaining <= 0) {
                    _sleepTimerRemaining.value = null
                    playerController.pause()
                    break
                }
                _sleepTimerRemaining.value = remaining
                delay(1000)
            }
        }
    }
    
    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerRemaining.value = null
    }
    
    fun isSleepTimerActive(): Boolean = _sleepTimerRemaining.value != null
    
    fun search(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            return
        }
        
        viewModelScope.launch {
            musicRepository.searchSongs(query).collect { results ->
                _searchResults.value = results
            }
        }
    }
    
    // Playback Controls
    fun playSong(song: Song, queue: List<Song>? = null) {
        val songsToPlay = queue ?: _songs.value
        playerController.playSong(song, songsToPlay)
        
        // Record in recently played
        viewModelScope.launch {
            database.recentlyPlayedDao().recordPlay(song.id)
        }
    }
    
    fun playPause() {
        playerController.playPause()
    }
    
    fun seekTo(position: Long) {
        playerController.seekTo(position)
    }
    
    fun seekForward(seconds: Int = 10) {
        playerController.seekForward(seconds)
    }
    
    fun seekBackward(seconds: Int = 10) {
        playerController.seekBackward(seconds)
    }
    
    fun skipToNext() {
        playerController.skipToNext()
        // Record play for new song
        viewModelScope.launch {
            playbackState.value.currentSong?.let { song ->
                database.recentlyPlayedDao().recordPlay(song.id)
            }
        }
    }
    
    fun skipToPrevious() {
        playerController.skipToPrevious()
    }
    
    fun toggleShuffle() {
        playerController.toggleShuffle()
    }
    
    fun toggleRepeat() {
        playerController.toggleRepeat()
    }
    
    fun skipToIndex(index: Int) {
        playerController.skipToIndex(index)
    }
    
    // Equalizer
    fun setEqualizerEnabled(enabled: Boolean) {
        equalizerManager.setEnabled(enabled)
        saveEqualizerSettings()
    }
    
    fun setEqualizerPreset(presetIndex: Int) {
        equalizerManager.applyPreset(presetIndex)
        saveEqualizerSettings()
    }
    
    fun setEqualizerBandLevel(bandIndex: Int, level: Int) {
        equalizerManager.setBandLevel(bandIndex, level)
        saveEqualizerSettings()
    }
    
    // Favorites
    fun toggleFavorite(songId: Long) {
        viewModelScope.launch {
            database.favoriteDao().toggleFavorite(songId)
        }
    }
    
    fun isFavorite(songId: Long): Flow<Boolean> {
        return database.favoriteDao().isFavorite(songId)
    }
    
    // Playlists
    fun createPlaylist(name: String) {
        viewModelScope.launch {
            database.playlistDao().insertPlaylist(Playlist(name = name))
        }
    }
    
    fun deletePlaylist(playlist: Playlist) {
        viewModelScope.launch {
            database.playlistDao().clearPlaylist(playlist.id)
            database.playlistDao().deletePlaylist(playlist)
        }
    }
    
    fun addToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            val maxIndex = database.playlistDao().getMaxOrderIndex(playlistId) ?: -1
            database.playlistDao().insertPlaylistSong(
                PlaylistSong(
                    playlistId = playlistId,
                    songId = songId,
                    orderIndex = maxIndex + 1
                )
            )
        }
    }
    
    fun removeFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            database.playlistDao().removeFromPlaylist(playlistId, songId)
        }
    }
    
    fun getPlaylistSongs(playlistId: Long): Flow<List<Song>> {
        return database.playlistDao().getSongIdsForPlaylist(playlistId)
            .flatMapLatest { ids ->
                if (ids.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    musicRepository.getSongsByIds(ids)
                }
            }
    }
    
    fun getPlaylist(playlistId: Long): Flow<Playlist?> = flow {
        emit(database.playlistDao().getPlaylistById(playlistId))
    }
    
    // YouTube Functions
    fun searchYouTube(query: String, musicOnly: Boolean = true) {
        viewModelScope.launch {
            _isYouTubeLoading.value = true
            _youtubeError.value = null
            
            try {
                // URLが入力された場合は直接再生
                if (youtubeExtractor.isYouTubeUrl(query)) {
                    val videoId = youtubeExtractor.getVideoIdFromUrl(query)
                    if (videoId != null) {
                        val media = youtubeExtractor.getMediaDetails(videoId)
                        if (media != null) {
                            _youtubeSearchResults.value = listOf(media)
                        } else {
                            _youtubeError.value = "動画の情報を取得できませんでした"
                        }
                    } else {
                        _youtubeError.value = "無効なURLです"
                    }
                } else {
                    // 検索
                    val result = if (musicOnly) {
                        youtubeExtractor.searchMusic(query)
                    } else {
                        youtubeExtractor.search(query)
                    }
                    _youtubeSearchResults.value = result.items
                    
                    if (result.items.isEmpty()) {
                        // エラー情報があれば表示
                        _youtubeError.value = result.error
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _youtubeError.value = "検索中にエラーが発生しました: ${e.message}"
            } finally {
                _isYouTubeLoading.value = false
            }
        }
    }
    
    fun playYouTubeMedia(media: YouTubeMedia, queue: List<YouTubeMedia>? = null) {
        viewModelScope.launch {
            _isYouTubeLoading.value = true
            _youtubeError.value = null
            
            try {
                // ストリームURLを取得
                val mediaWithStream = if (media.streamUrl != null) {
                    media
                } else {
                    youtubeExtractor.getMediaDetails(media.id)
                }
                
                val song = mediaWithStream?.toSong()
                if (song != null) {
                    // キューが指定されている場合はそれを使用
                    val playQueue = if (queue != null && queue.isNotEmpty()) {
                        // キュー内の曲をSongに変換（現在の曲以外はストリームURL未取得のまま）
                        queue.map { queueMedia ->
                            if (queueMedia.id == media.id) {
                                song
                            } else {
                                // 他の曲は仮のSongオブジェクトを作成（再生時にストリーム取得）
                                queueMedia.toSongPlaceholder()
                            }
                        }
                    } else {
                        listOf(song)
                    }
                    
                    playerController.playSong(song, playQueue)
                } else {
                    _youtubeError.value = "音声ストリームを取得できませんでした"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _youtubeError.value = "再生中にエラーが発生しました: ${e.message}"
            } finally {
                _isYouTubeLoading.value = false
            }
        }
    }
    
    // YouTubeプレイリストソングから再生（キュー付き）
    fun playYouTubePlaylistSong(song: YouTubePlaylistSong, queue: List<YouTubePlaylistSong>) {
        val media = song.toYouTubeMedia()
        val mediaQueue = queue.map { it.toYouTubeMedia() }
        playYouTubeMedia(media, mediaQueue)
    }
    
    /**
     * ローカル曲とYouTube曲を統合したキューで再生
     * @param song 再生する曲（ローカルまたはYouTube）
     * @param localSongs ローカル曲のリスト
     * @param youtubeSongs YouTube曲のリスト
     */
    fun playMixedQueue(song: Song, localSongs: List<Song>, youtubeSongs: List<YouTubePlaylistSong>) {
        // YouTube曲をSongに変換してローカル曲と結合
        val youtubeSongsAsSong = youtubeSongs.map { it.toYouTubeMedia().toSongPlaceholder() }
        val combinedQueue = localSongs + youtubeSongsAsSong
        
        if (song.isYouTube && song.youtubeVideoId != null) {
            // YouTube曲の場合はストリームを取得して再生
            playYouTubeMediaWithMixedQueue(song.youtubeVideoId!!, combinedQueue)
        } else {
            // ローカル曲の場合は通常再生
            playerController.playSong(song, combinedQueue)
        }
    }
    
    /**
     * お気に入りからローカル曲とYouTube曲を統合して再生
     */
    fun playMixedFavorites(song: Song, localSongs: List<Song>, youtubeFavorites: List<YouTubeFavorite>) {
        val youtubeSongsAsSong = youtubeFavorites.map { it.toYouTubeMedia().toSongPlaceholder() }
        val combinedQueue = localSongs + youtubeSongsAsSong
        
        if (song.isYouTube && song.youtubeVideoId != null) {
            playYouTubeMediaWithMixedQueue(song.youtubeVideoId!!, combinedQueue)
        } else {
            playerController.playSong(song, combinedQueue)
        }
    }
    
    /**
     * YouTube曲を混合キューで再生（内部用）
     */
    private fun playYouTubeMediaWithMixedQueue(videoId: String, queue: List<Song>) {
        viewModelScope.launch {
            _isYouTubeLoading.value = true
            _youtubeError.value = null
            
            try {
                val mediaWithStream = youtubeExtractor.getMediaDetails(videoId)
                val song = mediaWithStream?.toSong()
                
                if (song != null) {
                    // キュー内の該当曲を実際のストリームURLを持つものに置き換え
                    val updatedQueue = queue.map { queueSong ->
                        if (queueSong.youtubeVideoId == videoId) song else queueSong
                    }
                    playerController.playSong(song, updatedQueue)
                } else {
                    _youtubeError.value = "音声ストリームを取得できませんでした"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _youtubeError.value = "再生中にエラーが発生しました: ${e.message}"
            } finally {
                _isYouTubeLoading.value = false
            }
        }
    }
    
    fun clearYouTubeSearch() {
        _youtubeSearchResults.value = emptyList()
        _youtubeError.value = null
    }
    
    // YouTube お気に入り機能
    fun toggleYouTubeFavorite(media: YouTubeMedia) {
        android.util.Log.d("MusicViewModel", "toggleYouTubeFavorite called: videoId=${media.id}, title=${media.title}")
        viewModelScope.launch {
            try {
                android.util.Log.d("MusicViewModel", "Creating YouTubeFavorite entity...")
                val favorite = YouTubeFavorite(
                    videoId = media.id,
                    title = media.title,
                    artist = media.artist,
                    duration = media.duration,
                    thumbnailUrl = media.thumbnailUrl,
                    isAudioOnly = media.isAudioOnly,
                    addedAt = System.currentTimeMillis()
                )
                android.util.Log.d("MusicViewModel", "Calling youtubeDao().toggleFavorite()...")
                val isNowFavorite = database.youtubeDao().toggleFavorite(favorite)
                android.util.Log.d("MusicViewModel", "YouTube favorite toggled SUCCESS: ${media.id}, isNowFavorite: $isNowFavorite")
                
                // 現在のお気に入りリストをログ出力
                val currentIds = database.youtubeDao().getFavoriteVideoIds()
                android.util.Log.d("MusicViewModel", "Current favorite count after toggle: observing flow")
            } catch (e: Exception) {
                android.util.Log.e("MusicViewModel", "Failed to toggle YouTube favorite: ${e.message}", e)
                e.printStackTrace()
            }
        }
    }
    
    // 再生画面からYouTubeお気に入りをトグル（videoIdから直接）
    fun toggleYouTubeFavoriteById(
        videoId: String,
        title: String,
        artist: String,
        duration: Long,
        thumbnailUrl: String?
    ) {
        android.util.Log.d("MusicViewModel", "toggleYouTubeFavoriteById called: videoId=$videoId")
        viewModelScope.launch {
            try {
                val favorite = YouTubeFavorite(
                    videoId = videoId,
                    title = title,
                    artist = artist,
                    duration = duration,
                    thumbnailUrl = thumbnailUrl,
                    isAudioOnly = true,
                    addedAt = System.currentTimeMillis()
                )
                val isNowFavorite = database.youtubeDao().toggleFavorite(favorite)
                android.util.Log.d("MusicViewModel", "YouTube favorite toggled by ID SUCCESS: $videoId, isNowFavorite: $isNowFavorite")
            } catch (e: Exception) {
                android.util.Log.e("MusicViewModel", "Failed to toggle YouTube favorite by ID: ${e.message}", e)
            }
        }
    }
    
    fun isYouTubeFavorite(videoId: String): Flow<Boolean> {
        return database.youtubeDao().isFavorite(videoId)
    }
    
    // YouTubeコンテンツをプレイリストに追加
    fun addYouTubeToPlaylist(media: YouTubeMedia, playlistId: Long) {
        android.util.Log.d("MusicViewModel", "addYouTubeToPlaylist called: videoId=${media.id}, playlistId=$playlistId")
        viewModelScope.launch {
            try {
                android.util.Log.d("MusicViewModel", "Getting max order index...")
                val maxOrder = database.youtubeDao().getMaxOrderIndex(playlistId) ?: -1
                android.util.Log.d("MusicViewModel", "Max order index: $maxOrder")
                
                val playlistSong = YouTubePlaylistSong(
                    playlistId = playlistId,
                    videoId = media.id,
                    title = media.title,
                    artist = media.artist,
                    duration = media.duration,
                    thumbnailUrl = media.thumbnailUrl,
                    isAudioOnly = media.isAudioOnly,
                    addedAt = System.currentTimeMillis(),
                    orderIndex = maxOrder + 1
                )
                android.util.Log.d("MusicViewModel", "Calling youtubeDao().addToPlaylist()...")
                database.youtubeDao().addToPlaylist(playlistSong)
                android.util.Log.d("MusicViewModel", "Added YouTube to playlist SUCCESS: ${media.id} -> playlist $playlistId")
            } catch (e: Exception) {
                android.util.Log.e("MusicViewModel", "Failed to add YouTube to playlist", e)
            }
        }
    }
    
    fun removeYouTubeFromPlaylist(videoId: String, playlistId: Long) {
        viewModelScope.launch {
            database.youtubeDao().removeFromPlaylist(playlistId, videoId)
        }
    }
    
    fun getYouTubePlaylistSongs(playlistId: Long): Flow<List<YouTubePlaylistSong>> {
        return database.youtubeDao().getYouTubeSongsForPlaylist(playlistId)
    }
    
    // YouTubeお気に入りを再生
    fun playYouTubeFavorite(favorite: YouTubeFavorite) {
        playYouTubeMedia(favorite.toYouTubeMedia())
    }
    
    override fun onCleared() {
        super.onCleared()
        // Final save before cleanup
        savePlaybackState()
        saveEqualizerSettings()
        playerController.release()
        equalizerManager.release()
    }
}

class MusicViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MusicViewModel::class.java)) {
            val repository = MusicRepository(context)
            val database = MusicDatabase.getDatabase(context)
            val playerController = MusicPlayerController(context)
            val equalizerManager = EqualizerManager(context)
            val playbackPreferences = PlaybackPreferences(context)
            return MusicViewModel(repository, database, playerController, equalizerManager, playbackPreferences) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
