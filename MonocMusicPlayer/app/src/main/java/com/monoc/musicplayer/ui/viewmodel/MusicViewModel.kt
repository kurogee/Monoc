package com.monoc.musicplayer.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.monoc.musicplayer.audio.EqualizerManager
import com.monoc.musicplayer.data.local.MusicDatabase
import com.monoc.musicplayer.data.model.*
import com.monoc.musicplayer.data.repository.MusicRepository
import com.monoc.musicplayer.player.MusicPlayerController
import com.monoc.musicplayer.service.MusicPlaybackService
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
    private val equalizerManager: EqualizerManager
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
    
    init {
        playerController.initialize()
        
        // Initialize equalizer when playback starts
        viewModelScope.launch {
            playbackState.collect { state ->
                if (state.currentSong != null && MusicPlaybackService.audioSessionId != 0) {
                    equalizerManager.initialize(MusicPlaybackService.audioSessionId)
                }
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
            }
        }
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
    }
    
    fun setEqualizerPreset(presetIndex: Int) {
        equalizerManager.applyPreset(presetIndex)
    }
    
    fun setEqualizerBandLevel(bandIndex: Int, level: Int) {
        equalizerManager.setBandLevel(bandIndex, level)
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
    
    override fun onCleared() {
        super.onCleared()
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
            return MusicViewModel(repository, database, playerController, equalizerManager) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
