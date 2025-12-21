package com.monoc.musicplayer.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monoc.musicplayer.R
import com.monoc.musicplayer.spotify.SpotifyConfig
import com.monoc.musicplayer.spotify.SpotifyManager
import com.monoc.musicplayer.spotify.SpotifyPlaybackState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyScreen(
    spotifyManager: SpotifyManager,
    onBack: () -> Unit
) {
    val playbackState by spotifyManager.playbackState.collectAsState()
    val connectionError by spotifyManager.connectionError.collectAsState()
    
    // 位置更新用
    var currentPosition by remember { mutableLongStateOf(0L) }
    
    // 再生中は位置を定期更新
    LaunchedEffect(playbackState.isPlaying, playbackState.position) {
        currentPosition = playbackState.position
        if (playbackState.isPlaying) {
            while (true) {
                delay(1000)
                currentPosition += 1000
            }
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // TopBar
        TopAppBar(
            title = { Text("Spotify") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "戻る"
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )
        
        when {
            !SpotifyConfig.isConfigured() -> {
                // Client ID未設定
                NotConfiguredContent()
            }
            !spotifyManager.isSpotifyInstalled() -> {
                // Spotifyアプリ未インストール
                SpotifyNotInstalledContent(
                    onInstallClick = { spotifyManager.openSpotifyInStore() }
                )
            }
            !playbackState.isConnected -> {
                // 未接続
                SpotifyConnectContent(
                    error = connectionError,
                    onConnectClick = { spotifyManager.connect() }
                )
            }
            else -> {
                // 接続済み - プレイヤー表示
                SpotifyPlayerContent(
                    playbackState = playbackState,
                    currentPosition = currentPosition,
                    spotifyManager = spotifyManager,
                    onPlayPause = { spotifyManager.playPause() },
                    onSkipNext = { spotifyManager.skipNext() },
                    onSkipPrevious = { spotifyManager.skipPrevious() },
                    onSeek = { spotifyManager.seekTo(it) },
                    onToggleShuffle = { spotifyManager.toggleShuffle() },
                    onToggleRepeat = { spotifyManager.toggleRepeat() },
                    onDisconnect = { spotifyManager.disconnect() },
                    onOpenSpotify = { spotifyManager.openSpotifyApp() }
                )
            }
        }
    }
}

@Composable
private fun NotConfiguredContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_settings),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = "Spotify連携の設定が必要です",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = "SpotifyConfig.ktにClient IDを設定してください。\n\nSpotify Developer Dashboardでアプリを作成し、Client IDを取得してください。",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SpotifyNotInstalledContent(
    onInstallClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_music_note),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = "Spotifyアプリが必要です",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            text = "Spotify連携を使用するには、Spotifyアプリをインストールしてください。",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Button(onClick = onInstallClick) {
            Text("Spotifyをインストール")
        }
    }
}

@Composable
private fun SpotifyConnectContent(
    error: String?,
    onConnectClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_music_note),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = "Spotifyに接続",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            text = "Monocアプリ内でSpotifyの曲を操作できます。",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        if (error != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Button(onClick = onConnectClick) {
            Text("接続する")
        }
    }
}

@Composable
private fun SpotifyPlayerContent(
    playbackState: SpotifyPlaybackState,
    currentPosition: Long,
    spotifyManager: SpotifyManager,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenSpotify: () -> Unit
) {
    val track = playbackState.currentTrack
    
    // アルバムアート
    var albumArt by remember { mutableStateOf<Bitmap?>(null) }
    
    LaunchedEffect(track?.imageUri) {
        if (track?.imageUri != null) {
            spotifyManager.getAlbumArt(track.imageUri) { bitmap ->
                albumArt = bitmap
            }
        } else {
            albumArt = null
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 接続状態バー
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(4.dp)
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Spotify接続中",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            
            TextButton(onClick = onDisconnect) {
                Text("切断")
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        // アルバムアート
        Box(
            modifier = Modifier
                .size(280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (albumArt != null) {
                Image(
                    bitmap = albumArt!!.asImageBitmap(),
                    contentDescription = "アルバムアート",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_music_note),
                    contentDescription = null,
                    modifier = Modifier.size(80.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        // 曲情報
        if (track != null) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            Spacer(modifier = Modifier.height(2.dp))
            
            Text(
                text = track.album,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = "再生中の曲がありません",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            TextButton(onClick = onOpenSpotify) {
                Text("Spotifyで曲を選択")
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // シークバー
        if (track != null) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = currentPosition.toFloat(),
                    onValueChange = { onSeek(it.toLong()) },
                    valueRange = 0f..playbackState.duration.toFloat().coerceAtLeast(1f),
                    modifier = Modifier.fillMaxWidth()
                )
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTime(currentPosition),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatTime(playbackState.duration),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // コントロールボタン
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // シャッフル
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    painter = painterResource(R.drawable.ic_shuffle),
                    contentDescription = "シャッフル",
                    tint = if (playbackState.shuffleEnabled) 
                        MaterialTheme.colorScheme.primary 
                    else 
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // 前の曲
            IconButton(onClick = onSkipPrevious) {
                Icon(
                    painter = painterResource(R.drawable.ic_skip_previous),
                    contentDescription = "前の曲",
                    modifier = Modifier.size(32.dp)
                )
            }
            
            // 再生/一時停止
            FilledIconButton(
                onClick = onPlayPause,
                modifier = Modifier.size(64.dp)
            ) {
                Icon(
                    painter = painterResource(
                        if (playbackState.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                    ),
                    contentDescription = if (playbackState.isPlaying) "一時停止" else "再生",
                    modifier = Modifier.size(32.dp)
                )
            }
            
            // 次の曲
            IconButton(onClick = onSkipNext) {
                Icon(
                    painter = painterResource(R.drawable.ic_skip_next),
                    contentDescription = "次の曲",
                    modifier = Modifier.size(32.dp)
                )
            }
            
            // リピート
            IconButton(onClick = onToggleRepeat) {
                Icon(
                    painter = painterResource(
                        if (playbackState.repeatMode == 2) R.drawable.ic_repeat else R.drawable.ic_loop
                    ),
                    contentDescription = "リピート",
                    tint = if (playbackState.repeatMode != 0) 
                        MaterialTheme.colorScheme.primary 
                    else 
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        
        Spacer(modifier = Modifier.weight(1f))
        
        // Spotifyで開く
        OutlinedButton(
            onClick = onOpenSpotify,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Spotifyアプリで開く")
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
