package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val url: String = "",
    val addedDate: String,
    val isDefault: Boolean = false,
)

@Entity(tableName = "channels")
data class Channel(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val playlistId: Int,
    val name: String,
    val logo: String = "",
    val groupTitle: String = "",
    val url: String,
    val type: String = "live", // "live" or "movie"
    val tvgId: String = ""
)

@Entity(tableName = "favorites")
data class Favorite(
    @PrimaryKey val url: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryItem(
    @PrimaryKey val url: String,
    val name: String,
    val logo: String = "",
    val groupTitle: String = "",
    val type: String = "live",
    val lastWatched: Long = System.currentTimeMillis(),
    val playbackPosition: Long = 0L
)
