package com.monoc.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.monoc.musicplayer.R
import com.monoc.musicplayer.data.model.Song
import com.monoc.musicplayer.ui.viewmodel.MusicViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    viewModel: MusicViewModel,
    playlistId: Long,
    onBack: () -> Unit
) {
    val playlist by viewModel.getPlaylist(playlistId).collectAsState(initial = null)
    val songs by viewModel.getPlaylistSongs(playlistId).collectAsState(initial = emptyList())
    val allSongs by viewModel.songs.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    
    var showAddSongsDialog by remember { mutableStateOf(false) }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = playlist?.name ?: "プレイリスト",
                    style = MaterialTheme.typography.titleLarge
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
                IconButton(onClick = { showAddSongsDialog = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = "Add songs"
                    )
                }
                
                if (songs.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.playSong(songs.first(), songs) }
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
        
        if (songs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_music_note),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "曲がありません",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { showAddSongsDialog = true }) {
                        Text("曲を追加")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = "${songs.size}曲",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                
                items(songs) { song ->
                    PlaylistSongItem(
                        song = song,
                        isPlaying = playbackState.currentSong?.id == song.id,
                        onClick = { viewModel.playSong(song, songs) },
                        onRemove = { viewModel.removeFromPlaylist(playlistId, song.id) }
                    )
                }
            }
        }
    }
    
    // Add Songs Dialog
    if (showAddSongsDialog) {
        AddSongsDialog(
            allSongs = allSongs,
            existingSongIds = songs.map { it.id }.toSet(),
            onDismiss = { showAddSongsDialog = false },
            onAddSong = { songId ->
                viewModel.addToPlaylist(playlistId, songId)
            }
        )
    }
}

@Composable
fun PlaylistSongItem(
    song: Song,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    SongItem(
        song = song,
        isPlaying = isPlaying,
        onClick = onClick,
        onMoreClick = onRemove,
        moreIcon = R.drawable.ic_trash
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSongsDialog(
    allSongs: List<Song>,
    existingSongIds: Set<Long>,
    onDismiss: () -> Unit,
    onAddSong: (Long) -> Unit
) {
    val availableSongs = allSongs.filter { it.id !in existingSongIds }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("曲を追加") },
        text = {
            if (availableSongs.isEmpty()) {
                Text("追加できる曲がありません")
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                ) {
                    items(availableSongs) { song ->
                        ListItem(
                            headlineContent = { 
                                Text(
                                    text = song.title,
                                    maxLines = 1
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = song.artist,
                                    maxLines = 1
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = { onAddSong(song.id) }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_add),
                                        contentDescription = "Add"
                                    )
                                }
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完了")
            }
        }
    )
}
