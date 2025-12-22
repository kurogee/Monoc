package com.monoc.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.monoc.musicplayer.R
import com.monoc.musicplayer.data.model.PlaybackState
import com.monoc.musicplayer.data.model.RepeatMode
import com.monoc.musicplayer.ui.viewmodel.MusicViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    viewModel: MusicViewModel,
    onBack: () -> Unit,
    onQueueClick: () -> Unit
) {
    val playbackState by viewModel.playbackState.collectAsState()
    val currentSong = playbackState.currentSong
    val youtubeFavoriteIds by viewModel.youtubeFavoriteIds.collectAsState()
    
    // ローカル曲のお気に入り状態
    val isLocalFavorite by remember(currentSong?.id) {
        currentSong?.let { viewModel.isFavorite(it.id) } ?: kotlinx.coroutines.flow.flowOf(false)
    }.collectAsState(initial = false)
    
    // YouTubeコンテンツの場合のお気に入り状態
    val isYouTubeFavorite = currentSong?.youtubeVideoId?.let { videoId ->
        youtubeFavoriteIds.contains(videoId)
    } ?: false
    
    // 実際のお気に入り状態（ローカルまたはYouTube）
    val isFavorite = if (currentSong?.isYouTube == true) isYouTubeFavorite else isLocalFavorite
    
    var showSeekIndicator by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Bar
        TopAppBar(
            title = { 
                Text(
                    "再生中",
                    style = MaterialTheme.typography.titleMedium
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Back"
                    )
                }
            },
            actions = {
                IconButton(onClick = onQueueClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_queue),
                        contentDescription = "Queue"
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )
        
        if (currentSong == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "再生中の曲がありません",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(16.dp))
                
                // Album Art with double tap to seek
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { offset ->
                                    val width = size.width
                                    when {
                                        offset.x < width * 0.4f -> {
                                            // Left double tap - rewind 10s
                                            viewModel.seekBackward(10)
                                            showSeekIndicator = "-10秒"
                                            scope.launch {
                                                delay(800)
                                                showSeekIndicator = null
                                            }
                                        }
                                        offset.x > width * 0.6f -> {
                                            // Right double tap - forward 10s
                                            viewModel.seekForward(10)
                                            showSeekIndicator = "+10秒"
                                            scope.launch {
                                                delay(800)
                                                showSeekIndicator = null
                                            }
                                        }
                                    }
                                },
                                onTap = {
                                    // Single tap - play/pause
                                    viewModel.playPause()
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = currentSong.albumArtUri,
                        contentDescription = currentSong.album,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        error = painterResource(R.drawable.ic_album),
                        placeholder = painterResource(R.drawable.ic_album)
                    )
                    
                    // Seek indicator
                    showSeekIndicator?.let { text ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    
                    // Tap zones hint (show briefly)
                    Row(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Left zone
                        Box(
                            modifier = Modifier
                                .weight(0.3f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {}
                        
                        // Center zone
                        Box(
                            modifier = Modifier
                                .weight(0.4f)
                                .fillMaxHeight()
                        )
                        
                        // Right zone
                        Box(
                            modifier = Modifier
                                .weight(0.3f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {}
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Song Info
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = currentSong.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        
                        Text(
                            text = "${currentSong.artist} • ${currentSong.album}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    
                    IconButton(
                        onClick = { 
                            if (currentSong.isYouTube && currentSong.youtubeVideoId != null) {
                                // YouTubeコンテンツの場合
                                viewModel.toggleYouTubeFavoriteById(
                                    videoId = currentSong.youtubeVideoId!!,
                                    title = currentSong.title,
                                    artist = currentSong.artist,
                                    duration = currentSong.duration,
                                    thumbnailUrl = currentSong.albumArtUri?.toString()
                                )
                            } else {
                                // ローカル曲の場合
                                viewModel.toggleFavorite(currentSong.id)
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart
                            ),
                            contentDescription = "Favorite",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Progress Bar
                SeekBar(
                    playbackState = playbackState,
                    onSeek = { viewModel.seekTo(it) }
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Player Controls
                PlayerControls(
                    playbackState = playbackState,
                    onPlayPause = { viewModel.playPause() },
                    onPrevious = { viewModel.skipToPrevious() },
                    onNext = { viewModel.skipToNext() },
                    onShuffle = { viewModel.toggleShuffle() },
                    onRepeat = { viewModel.toggleRepeat() }
                )
                
                Spacer(modifier = Modifier.weight(1f))
                
                // Bottom Hint
                Text(
                    text = "タップで再生/一時停止 • 左右ダブルタップで10秒送り",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
            }
        }
    }
}

@Composable
fun SeekBar(
    playbackState: PlaybackState,
    onSeek: (Long) -> Unit
) {
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    
    val progress = if (isDragging) {
        sliderPosition
    } else {
        if (playbackState.duration > 0) {
            playbackState.currentPosition.toFloat() / playbackState.duration.toFloat()
        } else 0f
    }
    
    Column {
        Slider(
            value = progress,
            onValueChange = { value ->
                isDragging = true
                sliderPosition = value
            },
            onValueChangeFinished = {
                isDragging = false
                onSeek((sliderPosition * playbackState.duration).toLong())
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(
                    if (isDragging) (sliderPosition * playbackState.duration).toLong()
                    else playbackState.currentPosition
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Text(
                text = formatDuration(playbackState.duration),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PlayerControls(
    playbackState: PlaybackState,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Shuffle
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    if (playbackState.shuffleEnabled) 
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    else 
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
                .clickable { onShuffle() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_shuffle),
                contentDescription = "Shuffle",
                tint = if (playbackState.shuffleEnabled) 
                    MaterialTheme.colorScheme.primary
                else 
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(22.dp)
            )
        }
        
        // Previous
        IconButton(onClick = onPrevious) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_previous),
                contentDescription = "Previous",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(32.dp)
            )
        }
        
        // Play/Pause (丸いアイコン使用)
        IconButton(
            onClick = onPlayPause,
            modifier = Modifier.size(72.dp)
        ) {
            Icon(
                painter = painterResource(
                    if (playbackState.isPlaying) R.drawable.ic_circle_pause else R.drawable.ic_circle_play
                ),
                contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp)
            )
        }
        
        // Next
        IconButton(onClick = onNext) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_next),
                contentDescription = "Next",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(32.dp)
            )
        }
        
        // Repeat
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    when (playbackState.repeatMode) {
                        RepeatMode.OFF -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        RepeatMode.ONE, RepeatMode.ALL -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    }
                )
                .clickable { onRepeat() },
            contentAlignment = Alignment.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_loop),
                    contentDescription = "Repeat",
                    tint = when (playbackState.repeatMode) {
                        RepeatMode.OFF -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        RepeatMode.ONE, RepeatMode.ALL -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(22.dp)
                )
                // Show "1" indicator for repeat one
                if (playbackState.repeatMode == RepeatMode.ONE) {
                    Text(
                        text = "1",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 5.dp, y = 3.dp)
                    )
                }
            }
        }
    }
}

fun formatDuration(millis: Long): String {
    if (millis < 0) return "0:00"
    val minutes = (millis / 1000) / 60
    val seconds = (millis / 1000) % 60
    return String.format("%d:%02d", minutes, seconds)
}
