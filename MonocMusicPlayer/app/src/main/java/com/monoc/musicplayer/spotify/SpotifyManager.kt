package com.monoc.musicplayer.spotify

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.spotify.android.appremote.api.ConnectionParams
import com.spotify.android.appremote.api.Connector
import com.spotify.android.appremote.api.SpotifyAppRemote
import com.spotify.protocol.types.ImageUri
import com.spotify.protocol.types.PlayerState
import com.spotify.protocol.types.Track
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Spotify再生状態
 */
data class SpotifyPlaybackState(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTrack: SpotifyTrack? = null,
    val position: Long = 0L,
    val duration: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0 // 0=OFF, 1=CONTEXT, 2=TRACK
)

/**
 * Spotifyトラック情報
 */
data class SpotifyTrack(
    val uri: String,
    val name: String,
    val artist: String,
    val album: String,
    val imageUri: String?,
    val duration: Long
)

/**
 * Spotify App Remote連携マネージャー
 */
class SpotifyManager(private val context: Context) {
    
    companion object {
        private const val TAG = "SpotifyManager"
    }
    
    private var spotifyAppRemote: SpotifyAppRemote? = null
    
    private val _playbackState = MutableStateFlow(SpotifyPlaybackState())
    val playbackState: StateFlow<SpotifyPlaybackState> = _playbackState.asStateFlow()
    
    private val _connectionError = MutableStateFlow<String?>(null)
    val connectionError: StateFlow<String?> = _connectionError.asStateFlow()
    
    /**
     * Spotifyアプリがインストールされているか確認
     */
    fun isSpotifyInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo("com.spotify.music", 0)
            true
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Spotifyに接続
     */
    fun connect() {
        Log.d(TAG, "connect() called")
        Log.d(TAG, "Client ID: ${SpotifyConfig.CLIENT_ID}")
        Log.d(TAG, "Redirect URI: ${SpotifyConfig.REDIRECT_URI}")
        
        if (!SpotifyConfig.isConfigured()) {
            _connectionError.value = "Spotify Client IDが設定されていません"
            Log.e(TAG, "Client ID not configured")
            return
        }
        
        if (!isSpotifyInstalled()) {
            _connectionError.value = "Spotifyアプリがインストールされていません"
            Log.e(TAG, "Spotify app not installed")
            return
        }
        
        Log.d(TAG, "Spotify app is installed, attempting connection...")
        
        val connectionParams = ConnectionParams.Builder(SpotifyConfig.CLIENT_ID)
            .setRedirectUri(SpotifyConfig.REDIRECT_URI)
            .showAuthView(true)
            .build()
        
        SpotifyAppRemote.connect(context, connectionParams, object : Connector.ConnectionListener {
            override fun onConnected(appRemote: SpotifyAppRemote) {
                spotifyAppRemote = appRemote
                Log.d(TAG, "Spotify connected successfully!")
                _connectionError.value = null
                _playbackState.value = _playbackState.value.copy(isConnected = true)
                subscribeToPlayerState()
            }
            
            override fun onFailure(error: Throwable) {
                Log.e(TAG, "Spotify connection failed: ${error.javaClass.simpleName}")
                Log.e(TAG, "Error message: ${error.message}")
                Log.e(TAG, "Full error:", error)
                
                // より詳細なエラーメッセージを表示
                val errorMsg = when {
                    error.message?.contains("AUTHENTICATION_SERVICE_UNKNOWN") == true -> 
                        "認証サービスエラー: Spotify DeveloperでRedirect URIとSHA1を確認してください"
                    error.message?.contains("NOT_INSTALLED") == true -> 
                        "Spotifyアプリがインストールされていません"
                    error.message?.contains("AUTHORIZATION") == true ->
                        "認証エラー: Spotify Developerでユーザー追加とAPIの設定を確認してください"
                    else -> "接続失敗: ${error.message}"
                }
                _connectionError.value = errorMsg
                _playbackState.value = _playbackState.value.copy(isConnected = false)
            }
        })
    }
    
    /**
     * 切断
     */
    fun disconnect() {
        spotifyAppRemote?.let {
            SpotifyAppRemote.disconnect(it)
        }
        spotifyAppRemote = null
        _playbackState.value = SpotifyPlaybackState()
    }
    
    /**
     * プレイヤー状態を購読
     */
    private fun subscribeToPlayerState() {
        spotifyAppRemote?.playerApi?.subscribeToPlayerState()?.setEventCallback { state ->
            updatePlaybackState(state)
        }
    }
    
    private fun updatePlaybackState(state: PlayerState) {
        val track = state.track?.let { t ->
            SpotifyTrack(
                uri = t.uri,
                name = t.name,
                artist = t.artist.name,
                album = t.album.name,
                imageUri = t.imageUri?.raw,
                duration = t.duration
            )
        }
        
        _playbackState.value = SpotifyPlaybackState(
            isConnected = true,
            isPlaying = !state.isPaused,
            currentTrack = track,
            position = state.playbackPosition,
            duration = track?.duration ?: 0L,
            shuffleEnabled = state.playbackOptions.isShuffling,
            repeatMode = state.playbackOptions.repeatMode
        )
    }
    
    // --- 再生コントロール ---
    
    /**
     * URIを再生（トラック、アルバム、プレイリスト）
     */
    fun play(uri: String) {
        spotifyAppRemote?.playerApi?.play(uri)
    }
    
    /**
     * 再生/一時停止を切り替え
     */
    fun playPause() {
        spotifyAppRemote?.playerApi?.playerState?.setResultCallback { state ->
            if (state.isPaused) {
                spotifyAppRemote?.playerApi?.resume()
            } else {
                spotifyAppRemote?.playerApi?.pause()
            }
        }
    }
    
    /**
     * 再生
     */
    fun resume() {
        spotifyAppRemote?.playerApi?.resume()
    }
    
    /**
     * 一時停止
     */
    fun pause() {
        spotifyAppRemote?.playerApi?.pause()
    }
    
    /**
     * 次の曲
     */
    fun skipNext() {
        spotifyAppRemote?.playerApi?.skipNext()
    }
    
    /**
     * 前の曲
     */
    fun skipPrevious() {
        spotifyAppRemote?.playerApi?.skipPrevious()
    }
    
    /**
     * シーク
     */
    fun seekTo(positionMs: Long) {
        spotifyAppRemote?.playerApi?.seekTo(positionMs)
    }
    
    /**
     * シャッフル切り替え
     */
    fun toggleShuffle() {
        spotifyAppRemote?.playerApi?.playerState?.setResultCallback { state ->
            spotifyAppRemote?.playerApi?.setShuffle(!state.playbackOptions.isShuffling)
        }
    }
    
    /**
     * リピート切り替え（OFF -> CONTEXT -> TRACK -> OFF）
     */
    fun toggleRepeat() {
        spotifyAppRemote?.playerApi?.playerState?.setResultCallback { state ->
            val nextMode = when (state.playbackOptions.repeatMode) {
                0 -> 1 // OFF -> CONTEXT
                1 -> 2 // CONTEXT -> TRACK
                else -> 0 // TRACK -> OFF
            }
            spotifyAppRemote?.playerApi?.setRepeat(nextMode)
        }
    }
    
    /**
     * アルバムアートを取得
     */
    fun getAlbumArt(imageUri: String?, callback: (android.graphics.Bitmap?) -> Unit) {
        if (imageUri == null) {
            callback(null)
            return
        }
        spotifyAppRemote?.imagesApi?.getImage(ImageUri(imageUri))?.setResultCallback { bitmap ->
            callback(bitmap)
        }
    }
    
    /**
     * Spotifyアプリを開く
     */
    fun openSpotifyApp() {
        val intent = context.packageManager.getLaunchIntentForPackage("com.spotify.music")
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
    
    /**
     * Spotifyストアページを開く
     */
    fun openSpotifyInStore() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.spotify.music"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            // Play Storeがない場合はブラウザで開く
            val browserIntent = Intent(Intent.ACTION_VIEW, 
                Uri.parse("https://play.google.com/store/apps/details?id=com.spotify.music"))
            browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(browserIntent)
        }
    }
}
