package com.monoc.musicplayer.data.model

enum class SortOrder {
    TITLE_ASC,
    TITLE_DESC,
    ARTIST_ASC,
    ARTIST_DESC,
    DATE_ASC,
    DATE_DESC,
    DURATION_ASC,
    DURATION_DESC
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val sortOrder: SortOrder = SortOrder.TITLE_ASC,
    val sleepTimerMinutes: Int? = null // null means no timer
)
