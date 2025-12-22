package com.monoc.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.monoc.musicplayer.R
import com.monoc.musicplayer.data.model.YouTubeFavorite
import com.monoc.musicplayer.ui.viewmodel.MusicViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(viewModel: MusicViewModel) {
    val favoriteSongs by viewModel.favoriteSongs.collectAsState()
    val youtubeFavorites by viewModel.youtubeFavorites.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    
    val totalCount = favoriteSongs.size + youtubeFavorites.size
    val isEmpty = totalCount == 0
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = "お気に入り",
                    style = MaterialTheme.typography.headlineMedium
                )
            },
            actions = {
                // ローカル曲またはYouTubeお気に入りがあれば再生ボタンを表示
                if (favoriteSongs.isNotEmpty() || youtubeFavorites.isNotEmpty()) {
                    IconButton(
                        onClick = { 
                            if (favoriteSongs.isNotEmpty()) {
                                viewModel.playSong(favoriteSongs.first(), favoriteSongs)
                            } else if (youtubeFavorites.isNotEmpty()) {
                                val mediaList = youtubeFavorites.map { it.toYouTubeMedia() }
                                viewModel.playYouTubeMedia(mediaList.first(), mediaList)
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_play),
                            contentDescription = "Play all"
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )
        
        if (isEmpty) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_heart),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "お気に入りの曲がありません",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "曲のハートアイコンをタップして追加",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = "${totalCount}曲",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                
                // ローカル曲
                if (favoriteSongs.isNotEmpty()) {
                    item {
                        Text(
                            text = "ローカル曲",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    
                    items(favoriteSongs, key = { "local_${it.id}" }) { song ->
                        FavoriteSongItem(
                            song = song,
                            isPlaying = playbackState.currentSong?.id == song.id,
                            onClick = { viewModel.playSong(song, favoriteSongs) },
                            onRemove = { viewModel.toggleFavorite(song.id) }
                        )
                    }
                }
                
                // YouTube曲
                if (youtubeFavorites.isNotEmpty()) {
                    item {
                        Text(
                            text = "YouTube",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    
                    val youtubeFavoriteMediaList = youtubeFavorites.map { it.toYouTubeMedia() }
                    items(youtubeFavorites, key = { "yt_${it.videoId}" }) { ytFavorite ->
                        YouTubeFavoriteItem(
                            favorite = ytFavorite,
                            isPlaying = playbackState.currentSong?.id == ytFavorite.videoId.hashCode().toLong(),
                            onClick = { viewModel.playYouTubeMedia(ytFavorite.toYouTubeMedia(), youtubeFavoriteMediaList) },
                            onRemove = { viewModel.toggleYouTubeFavorite(ytFavorite.toYouTubeMedia()) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FavoriteSongItem(
    song: com.monoc.musicplayer.data.model.Song,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    SongItem(
        song = song,
        isPlaying = isPlaying,
        onClick = onClick,
        onMoreClick = onRemove
    )
}

@Composable
fun YouTubeFavoriteItem(
    favorite: YouTubeFavorite,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(
                if (isPlaying) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                else MaterialTheme.colorScheme.background
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Thumbnail
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (favorite.thumbnailUrl != null) {
                AsyncImage(
                    model = favorite.thumbnailUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_youtube),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            }
            
            // YouTubeバッジ
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .size(16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.error)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_youtube),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onError,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(2.dp)
                )
            }
        }
        
        Spacer(modifier = Modifier.width(12.dp))
        
        // Info
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = favorite.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isPlaying) MaterialTheme.colorScheme.primary 
                        else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            Text(
                text = favorite.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        
        // Duration
        Text(
            text = formatYouTubeFavoriteDuration(favorite.duration),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        // Remove button
        IconButton(onClick = onRemove) {
            Icon(
                painter = painterResource(R.drawable.ic_heart_filled),
                contentDescription = "お気に入りから削除",
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

private fun formatYouTubeFavoriteDuration(durationMs: Long): String {
    val seconds = (durationMs / 1000) % 60
    val minutes = (durationMs / 1000 / 60) % 60
    val hours = durationMs / 1000 / 60 / 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}
