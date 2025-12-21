package com.monoc.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.monoc.musicplayer.R
import com.monoc.musicplayer.data.model.SortOrder
import com.monoc.musicplayer.data.model.ThemeMode
import com.monoc.musicplayer.ui.viewmodel.MusicViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MusicViewModel,
    onBack: () -> Unit,
    onNavigateToEqualizer: () -> Unit = {},
    onNavigateToSpotify: () -> Unit = {}
) {
    val themeMode by viewModel.themeMode.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val sleepTimerRemaining by viewModel.sleepTimerRemaining.collectAsState()
    
    var showThemeDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = "設定",
                    style = MaterialTheme.typography.headlineMedium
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
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )
        
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            // Theme section
            item {
                SettingsCategory(title = "外観")
            }
            
            item {
                SettingsItem(
                    icon = when (themeMode) {
                        ThemeMode.LIGHT -> R.drawable.ic_sun
                        ThemeMode.DARK -> R.drawable.ic_moon
                        ThemeMode.SYSTEM -> R.drawable.ic_brightness
                    },
                    title = "テーマ",
                    subtitle = when (themeMode) {
                        ThemeMode.LIGHT -> "ライトモード"
                        ThemeMode.DARK -> "ダークモード"
                        ThemeMode.SYSTEM -> "システム設定に従う"
                    },
                    onClick = { showThemeDialog = true }
                )
            }
            
            // Playback section
            item {
                SettingsCategory(title = "再生")
            }
            
            item {
                SettingsItem(
                    icon = R.drawable.ic_sort,
                    title = "並び順",
                    subtitle = getSortOrderText(sortOrder),
                    onClick = { showSortDialog = true }
                )
            }
            
            item {
                SettingsItem(
                    icon = R.drawable.ic_equalizer,
                    title = "イコライザ",
                    subtitle = "音質を調整",
                    onClick = onNavigateToEqualizer
                )
            }
            
            // External services section
            item {
                SettingsCategory(title = "外部サービス連携")
            }
            
            item {
                SettingsItem(
                    icon = R.drawable.ic_music_note,
                    title = "Spotify",
                    subtitle = "Spotifyアプリと連携して再生",
                    onClick = onNavigateToSpotify
                )
            }
            
            item {
                SettingsItem(
                    icon = if (sleepTimerRemaining != null) R.drawable.ic_timer_off else R.drawable.ic_sleep_timer,
                    title = "スリープタイマー",
                    subtitle = if (sleepTimerRemaining != null) {
                        "残り ${formatRemainingTime(sleepTimerRemaining!!)}"
                    } else {
                        "オフ"
                    },
                    onClick = { showSleepTimerDialog = true }
                )
            }
        }
    }
    
    // Theme dialog
    if (showThemeDialog) {
        ThemeDialog(
            currentTheme = themeMode,
            onThemeSelected = { 
                viewModel.setThemeMode(it)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }
    
    // Sort dialog
    if (showSortDialog) {
        SortDialog(
            currentSort = sortOrder,
            onSortSelected = {
                viewModel.setSortOrder(it)
                showSortDialog = false
            },
            onDismiss = { showSortDialog = false }
        )
    }
    
    // Sleep timer dialog
    if (showSleepTimerDialog) {
        SleepTimerDialog(
            isTimerActive = sleepTimerRemaining != null,
            remainingTime = sleepTimerRemaining,
            onSetTimer = { minutes ->
                viewModel.setSleepTimer(minutes)
                showSleepTimerDialog = false
            },
            onCancelTimer = {
                viewModel.cancelSleepTimer()
                showSleepTimerDialog = false
            },
            onDismiss = { showSleepTimerDialog = false }
        )
    }
}

@Composable
private fun SettingsCategory(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

@Composable
private fun SettingsItem(
    icon: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ThemeDialog(
    currentTheme: ThemeMode,
    onThemeSelected: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("テーマ") },
        text = {
            Column {
                ThemeOption(
                    icon = R.drawable.ic_brightness,
                    title = "システム設定に従う",
                    isSelected = currentTheme == ThemeMode.SYSTEM,
                    onClick = { onThemeSelected(ThemeMode.SYSTEM) }
                )
                ThemeOption(
                    icon = R.drawable.ic_sun,
                    title = "ライトモード",
                    isSelected = currentTheme == ThemeMode.LIGHT,
                    onClick = { onThemeSelected(ThemeMode.LIGHT) }
                )
                ThemeOption(
                    icon = R.drawable.ic_moon,
                    title = "ダークモード",
                    isSelected = currentTheme == ThemeMode.DARK,
                    onClick = { onThemeSelected(ThemeMode.DARK) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("閉じる")
            }
        }
    )
}

@Composable
private fun ThemeOption(
    icon: Int,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (isSelected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun SortDialog(
    currentSort: SortOrder,
    onSortSelected: (SortOrder) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("並び順") },
        text = {
            Column {
                SortOrder.entries.forEach { order ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSortSelected(order) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = getSortOrderText(order),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (currentSort == order) MaterialTheme.colorScheme.primary 
                                   else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (currentSort == order) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("閉じる")
            }
        }
    )
}

@Composable
fun SleepTimerDialog(
    isTimerActive: Boolean,
    remainingTime: Long?,
    onSetTimer: (Int) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val timerOptions = listOf(5, 10, 15, 30, 45, 60, 90, 120)
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("スリープタイマー") },
        text = {
            Column {
                if (isTimerActive && remainingTime != null) {
                    Text(
                        text = "残り ${formatRemainingTime(remainingTime)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    
                    Button(
                        onClick = onCancelTimer,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_timer_off),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("タイマーをキャンセル")
                    }
                    
                    Divider(modifier = Modifier.padding(vertical = 16.dp))
                    
                    Text(
                        text = "新しいタイマーを設定",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                
                timerOptions.forEach { minutes ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetTimer(minutes) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatMinutes(minutes),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("閉じる")
            }
        }
    )
}

private fun getSortOrderText(order: SortOrder): String {
    return when (order) {
        SortOrder.TITLE_ASC -> "タイトル (A→Z)"
        SortOrder.TITLE_DESC -> "タイトル (Z→A)"
        SortOrder.ARTIST_ASC -> "アーティスト (A→Z)"
        SortOrder.ARTIST_DESC -> "アーティスト (Z→A)"
        SortOrder.DATE_ASC -> "追加日 (古い順)"
        SortOrder.DATE_DESC -> "追加日 (新しい順)"
        SortOrder.DURATION_ASC -> "長さ (短い順)"
        SortOrder.DURATION_DESC -> "長さ (長い順)"
    }
}

private fun formatRemainingTime(millis: Long): String {
    val totalSeconds = millis / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes > 0) {
        "${minutes}分${seconds}秒"
    } else {
        "${seconds}秒"
    }
}

private fun formatMinutes(minutes: Int): String {
    return if (minutes >= 60) {
        val hours = minutes / 60
        val mins = minutes % 60
        if (mins > 0) "${hours}時間${mins}分" else "${hours}時間"
    } else {
        "${minutes}分"
    }
}
