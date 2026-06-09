package com.example.data.db

import androidx.room.*
import com.example.data.model.Channel
import com.example.data.model.Favorite
import com.example.data.model.HistoryItem
import com.example.data.model.Playlist
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {

    // --- PLAYLISTS ---
    @Query("SELECT * FROM playlists ORDER BY id DESC")
    fun getAllPlaylists(): Flow<List<Playlist>>

    @Query("SELECT * FROM playlists WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefaultPlaylist(): Playlist?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: Playlist): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Int)

    // --- CHANNELS ---
    @Query("SELECT * FROM channels WHERE playlistId = :playlistId")
    fun getChannelsForPlaylist(playlistId: Int): Flow<List<Channel>>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId")
    suspend fun getChannelsListForPlaylist(playlistId: Int): List<Channel>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<Channel>)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsForPlaylist(playlistId: Int)

    @Transaction
    suspend fun deletePlaylistWithChannels(playlistId: Int) {
        deleteChannelsForPlaylist(playlistId)
        deletePlaylistById(playlistId)
    }

    // --- FAVORITES ---
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun getAllFavorites(): Flow<List<Favorite>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: Favorite)

    @Query("DELETE FROM favorites WHERE url = :url")
    suspend fun removeFavorite(url: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE url = :url)")
    fun isFavorite(url: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE url = :url)")
    suspend fun isFavoriteOneShot(url: String): Boolean

    // --- HISTORY ---
    @Query("SELECT * FROM history ORDER BY lastWatched DESC")
    fun getHistory(): Flow<List<HistoryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryItem(item: HistoryItem)

    @Query("DELETE FROM history WHERE url = :url")
    suspend fun deleteHistoryItem(url: String)

    @Query("DELETE FROM history")
    suspend fun clearHistory()
}
