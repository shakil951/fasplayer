package com.example.data.repository

import com.example.data.db.AppDao
import com.example.data.model.Channel
import com.example.data.model.Favorite
import com.example.data.model.HistoryItem
import com.example.data.model.Playlist
import com.example.util.M3UParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppRepository(
    private val appDao: AppDao,
) {
    private val client = OkHttpClient()

    val allPlaylists: Flow<List<Playlist>> = appDao.getAllPlaylists()
    val allFavorites: Flow<List<Favorite>> = appDao.getAllFavorites()
    val watchHistory: Flow<List<HistoryItem>> = appDao.getHistory()

    fun getChannelsForPlaylist(playlistId: Int): Flow<List<Channel>> {
        return appDao.getChannelsForPlaylist(playlistId)
    }

    suspend fun getChannelsListForPlaylist(playlistId: Int): List<Channel> {
        return appDao.getChannelsListForPlaylist(playlistId)
    }

    fun isFavorite(url: String): Flow<Boolean> = appDao.isFavorite(url)

    suspend fun toggleFavorite(url: String) {
        val isFav = appDao.isFavoriteOneShot(url)
        if (isFav) {
            appDao.removeFavorite(url)
        } else {
            appDao.addFavorite(Favorite(url = url))
        }
    }

    suspend fun insertHistory(item: HistoryItem) {
        appDao.insertHistoryItem(item)
    }

    suspend fun clearHistory() {
        appDao.clearHistory()
    }

    suspend fun deletePlaylist(playlistId: Int) {
        appDao.deletePlaylistWithChannels(playlistId)
    }

    suspend fun importPlaylistFromUrl(name: String, url: String, isDefault: Boolean = false): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                // Fetch Playlist via OkHttp
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(Exception("HTTP Error: ${response.code}"))
                    }

                    val bodyString = response.body?.string() ?: return@withContext Result.failure(Exception("Empty Response Body"))
                    importPlaylistFromText(name, url, bodyString, isDefault)
                }
            } catch (e: Exception) {
                // Try proxy fallback similar to AllOrigins
                try {
                    val encodedUrl = java.net.URLEncoder.encode(url, "UTF-8")
                    val proxyUrl = "https://api.allorigins.win/raw?url=$encodedUrl"
                    val request = Request.Builder().url(proxyUrl).build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            return@withContext Result.failure(Exception("Proxy Error: ${response.code}"))
                        }
                        val bodyString = response.body?.string() ?: return@withContext Result.failure(Exception("Empty response from proxy"))
                        importPlaylistFromText(name, url, bodyString, isDefault)
                    }
                } catch (_: Exception) {
                    Result.failure(Exception("Failed to load playlist: ${e.message}"))
                }
            }
        }
    }

    suspend fun importPlaylistFromText(
        name: String,
        url: String,
        text: String,
        isDefault: Boolean = false
    ): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                val todayStr = dateFormat.format(Date())

                val playlist = Playlist(
                    name = name,
                    url = url,
                    addedDate = todayStr,
                    isDefault = isDefault
                )

                val playlistId = appDao.insertPlaylist(playlist).toInt()
                val channels = M3UParser.parse(ByteArrayInputStream(text.toByteArray()), playlistId)

                if (channels.isEmpty()) {
                    // Clean up newly created playlist if empty
                    appDao.deletePlaylistWithChannels(playlistId)
                    return@withContext Result.failure(Exception("No valid channels found in the playlist"))
                }

                appDao.insertChannels(channels)
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}
