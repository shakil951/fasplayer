package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.model.Channel
import com.example.data.model.Playlist
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.ui.focus.onFocusChanged
import com.example.ui.components.*
import com.example.ui.theme.*
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.collectAsState
import com.example.ui.viewmodel.AppViewModel
import androidx.compose.ui.platform.LocalUriHandler

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val appViewModel: AppViewModel = viewModel()
            val isDarkThemeDefault = isSystemInDarkTheme()
            var darkTheme by remember { mutableStateOf(isDarkThemeDefault) }

            var showSplash by remember { mutableStateOf(value = true) }

            MyApplicationTheme(darkTheme = darkTheme) {
                if (showSplash) {
                    PremiumSplashScreen { showSplash = false }
                } else {
                    MainScreen(
                        viewModel = appViewModel,
                        darkTheme = darkTheme,
                        onThemeToggle = { darkTheme = !darkTheme },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: AppViewModel,
    darkTheme: Boolean,
    onThemeToggle: () -> Unit,
) {
    val context = LocalContext.current
    val playlists by viewModel.playlists.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val filteredChannels by viewModel.filteredChannels.collectAsState()
    val selectedPlaylist by viewModel.selectedPlaylist.collectAsState()
    val activeChannel by viewModel.activeChannel.collectAsState()
    val activeGroup by viewModel.activeGroup.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val activeTab by viewModel.activeTab.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val loadingMessage by viewModel.loadingMessage.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val isNetworkConnected by viewModel.isNetworkConnected.collectAsState()
    val playlistGroups by viewModel.playlistGroups.collectAsState()

    val haptic = LocalHapticFeedback.current
    var showPlaylistDialog by remember { mutableStateOf(value = false) }
    var isFullscreen by remember { mutableStateOf(value = false) }

    // Pull to Refresh State
    val isRefreshing by viewModel.isLoading.collectAsState()
    
    // Intercept Back Button
    BackHandler(enabled = (isFullscreen || activeTab != "all")) {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.activeTab.value = "all"
            viewModel.activeGroup.value = "all"
        }
    }

    // Handles native application toasts
    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    if (isFullscreen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            VideoPlayer(
                channel = activeChannel,
                isNetworkConnected = isNetworkConnected,
                onNext = { 
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.playNext() 
                },
                onPrev = { 
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.playPrev() 
                },
                isFullscreen = true,
                onFullscreenToggle = { isFullscreen = it },
                channels = filteredChannels,
                favorites = favorites,
                onChannelSelect = { 
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.playChannel(it) 
                },
                onToggleFav = { viewModel.toggleFavorite(it) },
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = { 
                MobileNavigationBar(
                    activeTab = activeTab,
                    onTabSelected = { 
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.activeTab.value = it
                        viewModel.activeGroup.value = "all"
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { 
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showPlaylistDialog = true 
                    },
                    containerColor = CoralRed,
                    contentColor = Color.White,
                    modifier = Modifier.padding(bottom = 0.dp),
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Playlist")
                }
            }
        ) { innerPadding ->
            val layoutDirection = LocalLayoutDirection.current
            val customPadding = Modifier.padding(
                start = innerPadding.calculateStartPadding(layoutDirection),
                top = innerPadding.calculateTopPadding(),
                end = innerPadding.calculateEndPadding(layoutDirection),
                bottom = innerPadding.calculateBottomPadding()
            )

            Box(modifier = Modifier.fillMaxSize().then(customPadding)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    // Connectivity Error Bar
                    AnimatedVisibility(
                        visible = !isNetworkConnected,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CoralRed)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "📡 সংযোগ নেই! অনুগ্রহ করে ইন্টারনেট চেক করুন",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Custom Brand Header App Bar
                    HeaderBar(
                        darkTheme = darkTheme,
                        onThemeToggle = onThemeToggle
                    )

                    // Main Content Column
                    Column(modifier = Modifier.weight(1f)) {
                        // Video player - Responsive height
                        val configuration = LocalConfiguration.current
                        val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isLandscape) Modifier.fillMaxHeight() else Modifier.aspectRatio(16f/9f))
                        ) {
                            VideoPlayer(
                                channel = activeChannel,
                                isNetworkConnected = isNetworkConnected,
                                onNext = { viewModel.playNext() },
                                onPrev = { viewModel.playPrev() },
                                isFullscreen = false,
                                onFullscreenToggle = { isFullscreen = it },
                                channels = filteredChannels,
                                favorites = favorites,
                                onChannelSelect = { viewModel.playChannel(it) },
                                onToggleFav = { viewModel.toggleFavorite(it) }
                            )
                        }

                        // Content list
                        Box(modifier = Modifier.weight(1f)) {
                            when (activeTab) {
                                "pl" -> {
                                    PlaylistsListTab(
                                        playlists = playlists,
                                        selectedPlaylist = selectedPlaylist,
                                        onPlaylistSelect = { 
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.selectPlaylist(it) 
                                        },
                                        onPlaylistDelete = { viewModel.deletePlaylist(it) },
                                        onPlaylistUpdate = { viewModel.updatePlaylist(it) }
                                    )
                                }
                                "support" -> {
                                    DeveloperSupportView()
                                }
                                else -> {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        SearchBoxField(
                                            searchQuery = searchQuery,
                                            onQueryChange = { viewModel.searchQuery.value = it }
                                        )

                                        if (playlistGroups.isNotEmpty()) {
                                            CategoryGroupRow(
                                                groups = playlistGroups,
                                                activeGroup = activeGroup,
                                                onGroupSelected = { 
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.activeGroup.value = it 
                                                }
                                            )
                                        }

                                        Box(modifier = Modifier.weight(1f)) {
                                            PullToRefreshBox(
                                                isRefreshing = isRefreshing,
                                                onRefresh = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    selectedPlaylist?.let { viewModel.selectPlaylist(it) }
                                                }
                                            ) {
                                                ChannelsList(
                                                    channels = filteredChannels,
                                                    activeChannel = activeChannel,
                                                    favorites = favorites,
                                                    onChannelSelect = { 
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        viewModel.playChannel(it) 
                                                    },
                                                    onToggleFav = { viewModel.toggleFavorite(it) },
                                                    onReloadClick = {
                                                        selectedPlaylist?.let { viewModel.selectPlaylist(it) }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Global Transparent Loading Overlay
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = CoralRed, strokeWidth = 3.dp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = loadingMessage,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }

    // Add Playlist dialog view
    if (showPlaylistDialog) {
        AddPlaylistDialog(
            onDismiss = { showPlaylistDialog = false },
            onImportUrl = { name, url, isDefault ->
                viewModel.importPlaylistFromUrl(name, url, isDefault)
            },
            onImportFileContent = { name, content, isDefault ->
                viewModel.importPlaylistFromText(name, "", content, isDefault)
            }
        )
    }
}

@Composable
fun MobileNavigationBar(
    activeTab: String,
    onTabSelected: (String) -> Unit
) {
    val tabs = listOf(
        Triple("all", "Home", Icons.Default.Home),
        Triple("live", "Live", Icons.Default.Tv),
        Triple("movie", "Movies", Icons.Default.Movie),
        Triple("pl", "Playlists", Icons.AutoMirrored.Filled.LibraryBooks)
    )

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        tonalElevation = 8.dp,
        modifier = Modifier.clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
    ) {
        tabs.forEach { (tabName, label, icon) ->
            NavigationBarItem(
                selected = activeTab == tabName,
                onClick = { onTabSelected(tabName) },
                icon = {
                    Icon(icon, contentDescription = label)
                },
                label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = CoralRed,
                    selectedTextColor = CoralRed,
                    indicatorColor = CoralRed.copy(alpha = 0.1f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            )
        }
    }
}

@Composable
fun HeaderBar(
    darkTheme: Boolean,
    onThemeToggle: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .height(56.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Branded Logo
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CoralRed),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "F",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Text(
                text = "FAS PLAYER",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
                letterSpacing = 1.sp
            )

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = { 
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onThemeToggle() 
                },
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Text(
                    text = if (darkTheme) "☀️" else "🌙",
                    fontSize = 20.sp
                )
            }
        }
    }
}

@Composable
fun SearchBoxField(
    searchQuery: String,
    onQueryChange: (String) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onQueryChange,
            placeholder = { Text("Search channels or movies...", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)) },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            Icons.Default.Clear,
                            contentDescription = "Clear",
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                } else {
                    IconButton(onClick = { /* Open Filter */ }) {
                        Icon(
                            Icons.AutoMirrored.Filled.MenuOpen,
                            contentDescription = "Filter",
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .onFocusChanged { isFocused = it.isFocused },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            ),
            singleLine = true
        )
    }
}

@Composable
fun CategoryGroupRow(
    groups: List<String>,
    activeGroup: String,
    onGroupSelected: (String) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCapsule(
                isSelected = activeGroup == "all",
                selectedColor = CoralRed,
                onClick = { onGroupSelected("all") }
            ) {
                Text(text = "All", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        items(groups) { groupName ->
            GlassCapsule(
                isSelected = activeGroup == groupName,
                selectedColor = CoralRed,
                onClick = { onGroupSelected(groupName) }
            ) {
                Text(text = groupName, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ChannelsList(
    channels: List<Channel>,
    activeChannel: Channel?,
    favorites: List<com.example.data.model.Favorite>,
    onChannelSelect: (Channel) -> Unit,
    onToggleFav: (Channel) -> Unit,
    onReloadClick: () -> Unit
) {
    if (channels.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🔍", fontSize = 42.sp)
                Spacer(modifier = Modifier.padding(4.dp))
                Text("কিছু পাওয়া যায়নি!", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("আপনার প্লেলিস্ট বা ফিল্টার পরিবর্তন করুন।", color = TextSecondary, fontSize = 11.sp)
                Spacer(modifier = Modifier.padding(8.dp))
                Button(
                    onClick = onReloadClick,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralRed)
                ) {
                    Icon(Icons.Default.Refresh, "Reload", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("রিলোড করুন")
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        items(channels) { ch ->
            val isAct = activeChannel?.url == ch.url
            val isFav = favorites.any { it.url == ch.url }

            ChannelRowItem(
                channel = ch,
                isActive = isAct,
                isFavorite = isFav,
                onSelectClick = { onChannelSelect(ch) },
                onToggleFavClick = { onToggleFav(ch) }
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ChannelRowItem(
    channel: Channel,
    isActive: Boolean,
    isFavorite: Boolean,
    onSelectClick: () -> Unit,
    onToggleFavClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    
    val borderColor = when {
        isActive -> CoralRed.copy(alpha = 0.6f)
        else -> Color.White.copy(alpha = 0.12f)
    }
    val bgColor = when {
        isActive -> CoralRed.copy(alpha = 0.15f)
        else -> Color.White.copy(alpha = 0.05f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(
                onClick = onSelectClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    clipboardManager.setText(AnnotatedString(channel.url))
                    Toast.makeText(context, "লিংক কপি করা হয়েছে", Toast.LENGTH_SHORT).show()
                }
            )
            .border(1.2.dp, borderColor, RoundedCornerShape(24.dp)),
        colors = CardDefaults.cardColors(containerColor = bgColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                if (channel.logo.isNotBlank()) {
                    AsyncImage(
                        model = channel.logo,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().padding(6.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text(
                        text = if (channel.type == "movie") "🎬" else "📺",
                        fontSize = 24.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = channel.groupTitle.ifBlank { if (channel.type == "movie") "Movies" else "Live TV" },
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isActive) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "● WATCHING",
                            color = CoralRed,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            if (channel.type == "live") {
                val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                val alpha by infiniteTransition.animateFloat(
                    initialValue = 0.3f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1000, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "alpha"
                )
                
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .graphicsLayer(alpha = alpha)
                        .clip(CircleShape)
                        .background(LiveGreen)
                        .border(1.5.dp, LiveGreen.copy(alpha = 0.4f), CircleShape)
                )
                Spacer(modifier = Modifier.width(12.dp))
            }

            IconButton(
                onClick = onToggleFavClick,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) CoralRed else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun PlaylistsListTab(
    playlists: List<Playlist>,
    selectedPlaylist: Playlist?,
    onPlaylistSelect: (Playlist) -> Unit,
    onPlaylistDelete: (Playlist) -> Unit,
    onPlaylistUpdate: (Playlist) -> Unit
) {
    if (playlists.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "কোন প্লেলিস্ট পাওয়া যায়নি! অনুগ্রহ করে একটি প্লেলিস্ট ফাইল যোগ করুন।",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                fontSize = 13.sp
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        items(playlists) { pl ->
            val isAct = selectedPlaylist?.id == pl.id

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable { onPlaylistSelect(pl) },
                shape = RoundedCornerShape(11.dp),
                border = if (isAct) {
                    androidx.compose.foundation.BorderStroke(1.2.dp, CoralRed)
                } else null,
                colors = CardDefaults.cardColors(
                    containerColor = if (isAct) CoralRed.copy(alpha = 0.04f) else MaterialTheme.colorScheme.surface
                )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📋", fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = pl.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                            if (pl.isDefault) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(CoralRed.copy(alpha = 0.15f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        "DEFAULT",
                                        color = CoralRed,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "সংযুক্ত সময়: ${pl.addedDate}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            fontSize = 10.5.sp
                        )
                    }

                    Row {
                        IconButton(onClick = { onPlaylistUpdate(pl) }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Update",
                                tint = AppleBlue.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(onClick = { onPlaylistDelete(pl) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = CoralRed.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
fun AddPlaylistDialog(
    onDismiss: () -> Unit,
    onImportUrl: (name: String, url: String, isDefault: Boolean) -> Unit,
    onImportFileContent: (name: String, content: String, isDefault: Boolean) -> Unit
) {
    val context = LocalContext.current
    var playlistName by remember { mutableStateOf("") }
    var playlistUrl by remember { mutableStateOf("") }
    var makeDefault by remember { mutableStateOf(value = false) }

    var fileContent by remember { mutableStateOf<String?>(null) }
    var fileName by remember { mutableStateOf<String?>(null) }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.openInputStream(it)?.use { stream ->
                    val text = stream.bufferedReader().use { r -> r.readText() }
                    fileContent = text
                    fileName = "M3U File selected"
                }
            } catch (e: Exception) {
                Toast.makeText(context, "ফাইল পড়তে সমস্যা হয়েছে: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val clipboardManager = LocalClipboardManager.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(18.dp)),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Playlist যোগ করুন",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    
                    TextButton(onClick = {
                        val clip = clipboardManager.getText()
                        if (clip != null) {
                            playlistUrl = clip.text
                        }
                    }) {
                        Text("পেস্ট করুন", fontSize = 12.sp, color = CoralRed)
                    }

                    Text(
                        text = "✕",
                        fontSize = 18.sp,
                        modifier = Modifier
                            .clickable(onClick = onDismiss)
                            .padding(4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                        .clickable { fileLauncher.launch("*/*") }
                        .border(
                            width = 1.2.dp,
                            color = if (fileContent != null) CoralRed else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("📂", fontSize = 28.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = fileName ?: "M3U / M3U8 ফাইল বেছে নিন",
                            color = if (fileContent != null) CoralRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "অথবা URL দিন",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = playlistUrl,
                    onValueChange = { playlistUrl = it },
                    placeholder = { Text("https://example.com/playlist.m3u", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CoralRed,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    placeholder = { Text("Playlist নাম দিন (ঐচ্ছিক)", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CoralRed,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { makeDefault = !makeDefault }
                ) {
                    Checkbox(
                        checked = makeDefault,
                        onCheckedChange = { makeDefault = it },
                        colors = CheckboxDefaults.colors(checkedColor = CoralRed)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Default হিসেবে সেভ করুন",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                androidx.compose.material3.Button(
                    onClick = {
                        val finalName = playlistName.ifBlank { "Playlist " + System.currentTimeMillis() }
                        val content = fileContent
                        if (content != null) {
                            onImportFileContent(finalName, content, makeDefault)
                            onDismiss()
                        } else if (playlistUrl.isNotBlank()) {
                            onImportUrl(finalName, playlistUrl, makeDefault)
                            onDismiss()
                        } else {
                            Toast.makeText(context, "একটি ফাইল বা URL প্রদান করুন!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CoralRed)
                ) {
                    Text("লোড করুন", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun DeveloperSupportView() {
    val uriHandler = LocalUriHandler.current
    
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "ডেভেলপার সাপোর্ট ও সাহায্য",
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            
            Text(
                text = "FAS Player-এর সাথে কোনো সমস্যা বা সহযোগিতার প্রয়োজন হলে আমাদের ডেভেলপারের সাথে সরাসরি যোগাযোগ করুন।",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
        
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = CoralRed.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(18.dp)
                    ),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(130.dp)
                            .clip(CircleShape)
                            .border(3.dp, CoralRed, CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(id = R.drawable.img_developer_farabi),
                            contentDescription = "Farabi Ahmed Shakil",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = "Farabi Ahmed Shakil",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp,
                        letterSpacing = 1.sp
                    )
                    
                    Text(
                        text = "Lead Android Developer & Founder",
                        color = CoralRed,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    
                    Spacer(modifier = Modifier.height(14.dp))
                    
                    Surface(
                        color = LiveGreen.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LiveGreen.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "🟢 Active Support",
                            color = LiveGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(20.dp))
                    
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = "যেকোনো সমস্যার জন্য সাহায্য লাগলে নিচে দেওয়া লিংকে ক্লিক করে আমার সাথে যোগাযোগ করতে পারেন।",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    
                    Spacer(modifier = Modifier.height(20.dp))
                    
                    androidx.compose.material3.Button(
                        onClick = {
                            try {
                                uriHandler.openUri("https://www.facebook.com/farabiahmedshakil11")
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dev_contact_facebook_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1877F2)
                        )
                    ) {
                        Text(
                            text = "🌐 Connect on Facebook",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
        
        item {
            Text(
                text = "FAS Player v1.5.0",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
            )
        }
    }
}

val TextSecondary = Color(0xFF8D99B8)

@Composable
fun PremiumSplashScreen(
    onSplashFinished: () -> Unit
) {
    var startProgress by remember { mutableStateOf(value = false) }
    var logoScale by remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    var logoAlpha by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    
    val progressAnimate by animateFloatAsState(
        targetValue = if (startProgress) 1f else 0f,
        animationSpec = tween(durationMillis = 2000, easing = LinearEasing),
        label = "progressBar"
    )

    val scaleAnimate by animateFloatAsState(
        targetValue = logoScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "logoScale"
    )

    val alphaAnimate by animateFloatAsState(
        targetValue = logoAlpha,
        animationSpec = tween(1000),
        label = "logoAlpha"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "glow")
    val breatheGlow by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    LaunchedEffect(Unit) {
        delay(300)
        logoScale = 1.0f
        logoAlpha = 1.0f
        startProgress = true
        delay(2200)
        onSplashFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .clickable { onSplashFinished() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(400.dp)
                .graphicsLayer(
                    scaleX = breatheGlow,
                    scaleY = breatheGlow,
                    alpha = 0.15f * alphaAnimate
                )
                .background(
                    Brush.radialGradient(
                        colors = listOf(CoralRed, Color.Transparent)
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            // Smartphone Edition - Layered Glass Reveal
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .graphicsLayer(
                        scaleX = scaleAnimate,
                        scaleY = scaleAnimate,
                        alpha = alphaAnimate
                    )
                    .shadow(40.dp, RoundedCornerShape(44.dp), spotColor = CoralRed.copy(alpha = 0.6f))
                    .clip(RoundedCornerShape(44.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF1C1C1E), Color(0xFF000000))
                        )
                    )
                    .border(
                        1.5.dp,
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.4f), Color.Transparent)
                        ),
                        RoundedCornerShape(44.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Secondary Glass Layer (Inner Plate)
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.85f)
                        .clip(RoundedCornerShape(32.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(CoralRed, CoralRed.copy(alpha = 0.7f))
                            )
                        )
                        .border(
                            1.dp,
                            Color.White.copy(alpha = 0.2f),
                            RoundedCornerShape(32.dp)
                        )
                ) {
                    // Dynamic Glass Shine
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.2f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.1f)
                                    ),
                                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                    end = androidx.compose.ui.geometry.Offset(1000f, 1000f)
                                )
                            )
                    )
                    
                    Text(
                        text = "F",
                        color = Color.White,
                        fontSize = 86.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.align(Alignment.Center),
                        style = androidx.compose.ui.text.TextStyle(
                            shadow = androidx.compose.ui.graphics.Shadow(
                                color = Color.Black.copy(alpha = 0.5f),
                                offset = androidx.compose.ui.geometry.Offset(0f, 10f),
                                blurRadius = 20f
                            )
                        )
                    )
                }
                
                // Status Beacon (Hardware look)
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = (-20).dp, y = 20.dp)
                        .shadow(12.dp, CircleShape, spotColor = Color.White)
                        .background(Color.White, CircleShape)
                        .border(3.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = "FAS PLAYER",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 28.sp,
                letterSpacing = 4.sp,
                modifier = Modifier.graphicsLayer(alpha = alphaAnimate)
            )

            Spacer(modifier = Modifier.height(48.dp))

            Box(
                modifier = Modifier
                    .width(200.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.05f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressAnimate)
                        .background(
                            Brush.horizontalGradient(
                                listOf(CoralRed, AppleBlue)
                            )
                        )
                        .shadow(4.dp, CircleShape, spotColor = CoralRed)
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "DESIGNED BY",
                fontSize = 9.sp,
                color = Color.White.copy(alpha = 0.3f),
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp
            )
            Text(
                text = "FARABI AHMED SHAKIL",
                fontSize = 13.sp,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
        }
    }
}
