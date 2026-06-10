package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppDatabase
import com.example.data.model.Channel
import com.example.data.model.Favorite
import com.example.data.model.HistoryItem
import com.example.data.model.Playlist
import com.example.data.repository.AppRepository
import com.example.util.M3UParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = AppRepository(db.dao())
    private val prefs = application.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    val playlists: StateFlow<List<Playlist>> = repository.allPlaylists.map { list ->
        list.sortedByDescending { it.name == "PiratesTV" }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val favorites: StateFlow<List<Favorite>> = repository.allFavorites.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val history: StateFlow<List<HistoryItem>> = repository.watchHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    // Selection States
    val selectedPlaylist = MutableStateFlow<Playlist?>(null)
    val activeChannel = MutableStateFlow<Channel?>(null)
    val activeGroup = MutableStateFlow("all")
    val searchQuery = MutableStateFlow("")
    val activeTab = MutableStateFlow("all") // all, live, movie, fav, history, pl

    val isLoading = MutableStateFlow(value = false)
    val loadingMessage = MutableStateFlow("")
    val toastMessage = MutableStateFlow<String?>(null)

    // Network Monitor State
    val isNetworkConnected = MutableStateFlow(true)

    // Channel list of active playlist, and calculated categories list
    val activePlaylistChannels = MutableStateFlow<List<Channel>>(emptyList())
    val playlistGroups = MutableStateFlow<List<String>>(emptyList())

    init {
        monitorNetwork()
        observePlaylistSelection()
        seedDefaultPlaylistsIfEmpty()
    }

    private fun monitorNetwork() {
        try {
            val connectivityManager = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            @Suppress("DEPRECATION")
            val info = connectivityManager.activeNetworkInfo
            @Suppress("DEPRECATION")
            isNetworkConnected.value = (info != null && info.isConnected)

            connectivityManager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        isNetworkConnected.value = true
                    }

                    override fun onLost(network: Network) {
                        isNetworkConnected.value = false
                    }
                }
            )
        } catch (e: Exception) {
            e.printStackTrace()
            // Fallback inside headless/virtual/restricted environments
            isNetworkConnected.value = true
        }
    }

    private fun seedDefaultPlaylistsIfEmpty() {
        viewModelScope.launch {
            val currentPlaylists = try {
                withTimeoutOrNull(4000) {
                    repository.allPlaylists.first()
                } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            
            val hasPirates = currentPlaylists.any { it.name == "PiratesTV" }
            val hasIptvOrg = currentPlaylists.any { it.name == "IPTV-Org Global" }
            val hasMovies = currentPlaylists.any { it.name == "Movie & Series" }
            
            if (!hasPirates || !hasIptvOrg || !hasMovies) {
                isLoading.value = true
                loadingMessage.value = "ডিফল্ট প্লেলিস্ট কনফিগার হচ্ছে..."
                
                // Seed only missing requested default online playlists
                if (!hasPirates) {
                    repository.importPlaylistFromUrl(
                        "PiratesTV", 
                        "https://raw.githubusercontent.com/FunctionError/PiratesTv/main/combined_playlist.m3u", 
                        true
                    )
                }
                if (!hasIptvOrg) {
                    repository.importPlaylistFromUrl(
                        "IPTV-Org Global", 
                        "https://iptv-org.github.io/iptv/index.m3u", 
                        false
                    )
                }
                if (!hasMovies) {
                    repository.importPlaylistFromUrl(
                        "Movie & Series", 
                        "https://go.skym3u.top/icxh.m3u",
                        false
                    )
                }
                
                isLoading.value = false
            }

            // Restore last selected playlist
            val lastId = prefs.getInt("last_playlist_id", -1)
            val updatedList = repository.allPlaylists.first()
            if (updatedList.isNotEmpty()) {
                val toSelect = updatedList.find { it.id == lastId } 
                    ?: updatedList.find { it.name == "PiratesTV" } 
                    ?: updatedList.first()
                selectPlaylist(toSelect)
            }
        }
    }

    private fun observePlaylistSelection() {
        viewModelScope.launch {
            selectedPlaylist.collectLatest { playlist ->
                if (playlist != null) {
                    isLoading.value = true
                    repository.getChannelsForPlaylist(playlist.id).collect { channels ->
                        activePlaylistChannels.value = channels
                        
                        val groups = channels.asSequence()
                            .map { it.groupTitle }
                            .filter { it.isNotBlank() }
                            .distinct()
                            .sorted()
                            .take(40)
                            .toList()
                        playlistGroups.value = groups
                        
                        isLoading.value = false
                    }
                } else {
                    activePlaylistChannels.value = emptyList()
                    playlistGroups.value = emptyList()
                }
            }
        }
    }

    val filteredChannels: StateFlow<List<Channel>> = combine(
        activePlaylistChannels,
        favorites,
        history,
        activeTab,
        activeGroup,
        searchQuery
    ) { arrayOfFlows ->
        @Suppress("UNCHECKED_CAST")
        val channels = arrayOfFlows[0] as List<Channel>
        @Suppress("UNCHECKED_CAST")
        val favList = arrayOfFlows[1] as List<Favorite>
        @Suppress("UNCHECKED_CAST")
        val historyList = arrayOfFlows[2] as List<HistoryItem>
        val tab = arrayOfFlows[3] as String
        val group = arrayOfFlows[4] as String
        val query = arrayOfFlows[5] as String

        var list = when (tab) {
            "live" -> channels.filter { it.type == "live" }
            "movie" -> channels.filter { it.type == "movie" }
            "fav" -> {
                val favUrls = favList.map { it.url }.toSet()
                channels.filter { favUrls.contains(it.url) }
            }
            "history" -> {
                historyList.map {
                    Channel(
                        id = 0,
                        playlistId = -1,
                        name = it.name,
                        logo = it.logo,
                        groupTitle = it.groupTitle,
                        url = it.url,
                        type = it.type
                    )
                }
            }
            else -> channels
        }

        // Apply group filter ONLY if not searching or if search returns nothing in that group
        // But better UX is: search should look into the whole playlist if query is present
        if (query.isBlank() && group != "all" && tab != "history" && tab != "fav") {
            list = list.filter { it.groupTitle == group }
        }

        if (query.isNotBlank()) {
            val q = query.lowercase().trim()
            list = list.filter {
                it.name.lowercase().contains(q) || it.groupTitle.lowercase().contains(q)
            }
        }

        list
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun selectPlaylist(playlist: Playlist) {
        selectedPlaylist.value = playlist
        prefs.edit().putInt("last_playlist_id", playlist.id).apply()
        activeGroup.value = "all"
        activeTab.value = "all"
        viewModelScope.launch {
            val list = repository.getChannelsListForPlaylist(playlist.id)
            if (list.isNotEmpty()) {
                activeChannel.value = list.first()
            }
        }
    }

    fun playChannel(channel: Channel) {
        activeChannel.value = channel
        viewModelScope.launch {
            val historyItem = HistoryItem(
                url = channel.url,
                name = channel.name,
                logo = channel.logo,
                groupTitle = channel.groupTitle,
                type = channel.type,
                lastWatched = System.currentTimeMillis()
            )
            repository.insertHistory(historyItem)
        }
    }

    fun toggleFavorite(channel: Channel) {
        viewModelScope.launch {
            repository.toggleFavorite(channel.url)
            showToast(if (favorites.value.any { it.url == channel.url }) "প্রিয় থেকে সরানো হয়েছে" else "প্রিয়তে যোগ করা হয়েছে ★")
        }
    }

    fun deletePlaylist(playlist: Playlist) {
        viewModelScope.launch {
            repository.deletePlaylist(playlist.id)
            showToast("Playlist মুছে ফেলা হয়েছে")
            if (selectedPlaylist.value?.id == playlist.id) {
                val list = playlists.value
                if (list.isNotEmpty()) {
                    selectPlaylist(list.first())
                } else {
                    selectedPlaylist.value = null
                }
            }
        }
    }

    fun importPlaylistFromUrl(name: String, url: String, isDefault: Boolean) {
        viewModelScope.launch {
            isLoading.value = true
            loadingMessage.value = "Playlist ডাউনলোড ও প্রসেস করা হচ্ছে..."
            val result = repository.importPlaylistFromUrl(name, url, isDefault)
            isLoading.value = false
            if (result.isSuccess) {
                showToast("Playlist সফলভাবে যোগ করা হয়েছে ✓")
            } else {
                showToast("ব্যর্থ: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    fun importPlaylistFromText(name: String, url: String, text: String, isDefault: Boolean) {
        viewModelScope.launch {
            isLoading.value = true
            loadingMessage.value = "Playlist প্রসেস করা হচ্ছে..."
            val result = repository.importPlaylistFromText(name, url, text, isDefault)
            isLoading.value = false
            if (result.isSuccess) {
                showToast("Playlist সফলভাবে যোগ করা হয়েছে ✓")
            } else {
                showToast("ব্যর্থ: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    fun playNext() {
        val currentList = filteredChannels.value
        val currentChannel = activeChannel.value ?: return
        val index = currentList.indexOfFirst { it.url == currentChannel.url }
        if (index != -1 && index < currentList.lastIndex) {
            playChannel(currentList[index + 1])
        } else if (currentList.isNotEmpty()) {
            playChannel(currentList.first())
        }
    }

    fun playPrev() {
        val currentList = filteredChannels.value
        val currentChannel = activeChannel.value ?: return
        val index = currentList.indexOfFirst { it.url == currentChannel.url }
        if (index > 0) {
            playChannel(currentList[index - 1])
        } else if (currentList.isNotEmpty()) {
            playChannel(currentList.last())
        }
    }

    fun updatePlaylist(playlist: Playlist) {
        if (playlist.url.isBlank()) {
            showToast("এই প্লেলিস্টটি আপডেট করা সম্ভব নয় (URL নেই)")
            return
        }
        viewModelScope.launch {
            isLoading.value = true
            loadingMessage.value = "${playlist.name} আপডেট করা হচ্ছে..."
            
            // Delete old channels for this playlist first to avoid duplicates if parser doesn't handle it
            // Actually, importPlaylistFromUrl calls importPlaylistFromText which inserts a NEW playlist.
            // That's not ideal for an "update". I should probably modify the repository or handle it here.
            
            val result = repository.importPlaylistFromUrl(playlist.name, playlist.url, playlist.isDefault)
            if (result.isSuccess) {
                // If successful, delete the OLD playlist entry
                repository.deletePlaylist(playlist.id)
                showToast("প্লেলিস্ট সফলভাবে আপডেট করা হয়েছে ✓")
            } else {
                showToast("আপডেট ব্যর্থ: ${result.exceptionOrNull()?.message}")
            }
            isLoading.value = false
        }
    }

    fun showToast(msg: String) {
        toastMessage.value = msg
    }

    fun clearToast() {
        toastMessage.value = null
    }
}
