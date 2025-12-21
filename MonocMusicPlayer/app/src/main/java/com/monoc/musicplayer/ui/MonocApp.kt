package com.monoc.musicplayer.ui

import android.Manifest
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.monoc.musicplayer.R
import com.monoc.musicplayer.data.model.ThemeMode
import com.monoc.musicplayer.ui.screens.*
import com.monoc.musicplayer.ui.theme.MonocTheme
import com.monoc.musicplayer.ui.viewmodel.MusicViewModel
import com.monoc.musicplayer.ui.viewmodel.MusicViewModelFactory

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Library : Screen("library")
    object Playlists : Screen("playlists")
    object Favorites : Screen("favorites")
    object Search : Screen("search")
    object YouTube : Screen("youtube")
    object PlaylistDetail : Screen("playlist/{playlistId}") {
        fun createRoute(playlistId: Long) = "playlist/$playlistId"
    }
    object NowPlaying : Screen("nowplaying")
    object Queue : Screen("queue")
    object Settings : Screen("settings")
    object Equalizer : Screen("equalizer")
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun MonocApp() {
    val context = LocalContext.current
    val viewModel: MusicViewModel = viewModel(
        factory = MusicViewModelFactory(context)
    )
    
    val themeMode by viewModel.themeMode.collectAsState()
    val isSystemDark = isSystemInDarkTheme()
    val isDarkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemDark
    }
    
    MonocTheme(darkTheme = isDarkTheme) {
        Surface(modifier = Modifier.fillMaxSize()) {
            MonocAppContent(viewModel = viewModel)
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
private fun MonocAppContent(viewModel: MusicViewModel) {
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    
    val permissionState = rememberPermissionState(permission)
    
    LaunchedEffect(permissionState.status.isGranted) {
        if (permissionState.status.isGranted) {
            viewModel.loadSongs()
        }
    }
    
    if (permissionState.status.isGranted) {
        MainContent(viewModel = viewModel)
    } else {
        PermissionScreen(
            onRequestPermission = { permissionState.launchPermissionRequest() }
        )
    }
}

@Composable
fun PermissionScreen(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_music_note),
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Text(
            text = "Monoc",
            style = MaterialTheme.typography.headlineLarge
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = stringResource(R.string.permission_required),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text(stringResource(R.string.grant_permission))
        }
    }
}

@Composable
fun MainContent(viewModel: MusicViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val playbackState by viewModel.playbackState.collectAsState()
    
    Scaffold(
        bottomBar = {
            Column {
                // Mini Player at bottom when song is playing and not on NowPlaying screen
                if (playbackState.currentSong != null) {
                    MiniPlayer(
                        playbackState = playbackState,
                        onPlayPause = { viewModel.playPause() },
                        onNext = { viewModel.skipToNext() },
                        onClick = { navController.navigate(Screen.NowPlaying.route) }
                    )
                }
                
                // Bottom Navigation
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    NavigationBarItem(
                        icon = { Icon(painterResource(R.drawable.ic_home), contentDescription = null) },
                        label = { Text(stringResource(R.string.home)) },
                        selected = navController.currentDestination?.route == Screen.Home.route,
                        onClick = { navController.navigate(Screen.Home.route) { popUpTo(Screen.Home.route) { inclusive = true } } },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                    NavigationBarItem(
                        icon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                        label = { Text(stringResource(R.string.search)) },
                        selected = navController.currentDestination?.route == Screen.Search.route,
                        onClick = { navController.navigate(Screen.Search.route) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                    NavigationBarItem(
                        icon = { Icon(painterResource(R.drawable.ic_playlist), contentDescription = null) },
                        label = { Text(stringResource(R.string.playlists)) },
                        selected = navController.currentDestination?.route == Screen.Playlists.route,
                        onClick = { navController.navigate(Screen.Playlists.route) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                    NavigationBarItem(
                        icon = { Icon(painterResource(R.drawable.ic_youtube), contentDescription = null) },
                        label = { Text("YouTube") },
                        selected = navController.currentDestination?.route == Screen.YouTube.route,
                        onClick = { navController.navigate(Screen.YouTube.route) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.error,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                    NavigationBarItem(
                        icon = { Icon(painterResource(R.drawable.ic_heart), contentDescription = null) },
                        label = { Text(stringResource(R.string.favorites)) },
                        selected = navController.currentDestination?.route == Screen.Favorites.route,
                        onClick = { navController.navigate(Screen.Favorites.route) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                }
            }
        }
    ) { paddingValues ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(paddingValues)
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    viewModel = viewModel,
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) }
                )
            }
            composable(Screen.Search.route) {
                SearchScreen(viewModel = viewModel)
            }
            composable(Screen.YouTube.route) {
                YouTubeScreen(viewModel = viewModel)
            }
            composable(Screen.Playlists.route) {
                PlaylistsScreen(
                    viewModel = viewModel,
                    onPlaylistClick = { playlistId ->
                        navController.navigate(Screen.PlaylistDetail.createRoute(playlistId))
                    }
                )
            }
            composable(Screen.Favorites.route) {
                FavoritesScreen(viewModel = viewModel)
            }
            composable(
                route = Screen.PlaylistDetail.route,
                arguments = listOf(navArgument("playlistId") { type = NavType.LongType })
            ) { backStackEntry ->
                val playlistId = backStackEntry.arguments?.getLong("playlistId") ?: 0L
                PlaylistDetailScreen(
                    viewModel = viewModel,
                    playlistId = playlistId,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.NowPlaying.route) {
                NowPlayingScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onQueueClick = { navController.navigate(Screen.Queue.route) }
                )
            }
            composable(Screen.Queue.route) {
                QueueScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onNavigateToEqualizer = { navController.navigate(Screen.Equalizer.route) }
                )
            }
            composable(Screen.Equalizer.route) {
                EqualizerScreen(
                    state = viewModel.equalizerState.collectAsState().value,
                    presetNames = viewModel.equalizerPresets.map { it.name },
                    onBack = { navController.popBackStack() },
                    onEnabledChange = { viewModel.setEqualizerEnabled(it) },
                    onPresetSelect = { viewModel.setEqualizerPreset(it) },
                    onBandLevelChange = { band, level -> viewModel.setEqualizerBandLevel(band, level) }
                )
            }
        }
    }
}
