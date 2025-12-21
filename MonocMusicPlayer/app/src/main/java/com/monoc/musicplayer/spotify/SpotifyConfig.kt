package com.monoc.musicplayer.spotify

/**
 * Spotify API設定
 * 
 * ⚠️ 重要: CLIENT_IDを設定してください
 * 取得方法: https://developer.spotify.com/dashboard でアプリを作成
 */
object SpotifyConfig {
    // Spotify Client ID
    const val CLIENT_ID = "a750c8761ca443b982fd9fd340a6b73c"
    
    // リダイレクトURI（Spotify Developerダッシュボードでも設定が必要）
    const val REDIRECT_URI = "monoc-music://spotify-callback"
    
    // Web API用のスコープ
    val SCOPES = arrayOf(
        "user-read-playback-state",
        "user-modify-playback-state",
        "user-read-currently-playing",
        "streaming",
        "app-remote-control"
    )
    
    fun isConfigured(): Boolean {
        return CLIENT_ID != "YOUR_SPOTIFY_CLIENT_ID" && CLIENT_ID.isNotBlank()
    }
}
