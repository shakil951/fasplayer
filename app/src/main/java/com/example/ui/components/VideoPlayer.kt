package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.example.data.model.Channel
import com.example.ui.theme.FarabiRed
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.CoralRed
import kotlinx.coroutines.delay
import androidx.compose.ui.input.key.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.view.WindowManager
import java.util.Locale

@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayer(
    channel: Channel?,
    isNetworkConnected: Boolean,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    isFullscreen: Boolean,
    onFullscreenToggle: (Boolean) -> Unit,
    channels: List<Channel> = emptyList(),
    favorites: List<com.example.data.model.Favorite> = emptyList(),
    onChannelSelect: (Channel) -> Unit = {},
    onToggleFav: (Channel) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (channel == null) {
        PlayerPlaceholder()
        return
    }

    val context = LocalContext.current
    val activity = context as? Activity

    // ExoPlayer State
    var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var playbackState by remember { mutableIntStateOf(Player.STATE_IDLE) }
    var isPlaying by remember { mutableStateOf(value = false) }
    var playerError by remember { mutableStateOf<PlaybackException?>(null) }
    var isBuffering by remember { mutableStateOf(value = false) }

    // Control HUD overlays visibility
    var showControls by remember { mutableStateOf(true) }
    var controlsTimeout by remember { mutableLongStateOf(4000L) }
    var isLocked by remember { mutableStateOf(false) }
    var showSidebar by remember { mutableStateOf(true) }
    var isZoomMode by remember { mutableStateOf(false) } // Default to Original (Fit-Center)

    // Gesture States
    var gestureType by remember { mutableStateOf<String?>(null) } // "volume" or "brightness"
    var gestureValue by remember { mutableFloatStateOf(0f) }

    // Custom Pinch-To-Zoom Factor
    var scale by remember { mutableFloatStateOf(1f) }

    // Volume level states
    var maxVolume by remember { mutableFloatStateOf(15f) }
    var volumeLevel by remember { mutableFloatStateOf(10f) }
    var isMuted by remember { mutableStateOf(false) }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    
    val haptic = LocalHapticFeedback.current
    
    // Derived states for performance
    val playerVolume = remember(volumeLevel, maxVolume, isMuted) {
        if (isMuted) 0f else (volumeLevel / maxVolume).coerceIn(0f, 1f)
    }

    val playerResizeMode = remember(isFullscreen, isZoomMode) {
        if (isFullscreen) {
            when (isZoomMode) {
                true -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        } else AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    LaunchedEffect(isFullscreen) {
        if (isFullscreen) {
            showSidebar = true // Always open list by default in landscape
        }
    }

    // Lifecycle observer to stop playback when minimized
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer?.playWhenReady = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        try {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
            maxVolume = if (maxVol > 0f) maxVol else 15f
            val currVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
            volumeLevel = currVol.coerceIn(0f, maxVolume)
        } catch (e: Exception) {
            e.printStackTrace()
            maxVolume = 15f
            volumeLevel = 10f
        }
    }

    // Playback elapsed position and total duration tracking for movies / media sliders
    var currentPosition by remember { mutableLongStateOf(0L) }
    var totalDuration by remember { mutableLongStateOf(0L) }

    val sliderProgress = remember(currentPosition, totalDuration) {
        if (totalDuration > 0) currentPosition.toFloat() else 0f
    }
    val sliderRange = remember(totalDuration) {
        0f..(if (totalDuration > 0) totalDuration.toFloat() else 1f)
    }

    LaunchedEffect(isPlaying, exoPlayer, playbackState) {
        if (isPlaying && (playbackState == Player.STATE_READY)) {
            while (true) {
                exoPlayer?.let { player ->
                    currentPosition = player.currentPosition
                    totalDuration = player.duration.coerceAtLeast(0L)
                }
                delay(1000)
            }
        }
    }

    // Fullscreen orientation management
    LaunchedEffect(isFullscreen) {
        activity?.let { act ->
            val window = act.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            
            if (isFullscreen) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Fullscreen lock/unlock orientation modes
    val toggleFullscreen = {
        onFullscreenToggle(!isFullscreen)
    }

    // Auto-hide controls timing
    LaunchedEffect(showControls, controlsTimeout) {
        if (showControls) {
            delay(controlsTimeout)
            showControls = false
        }
    }

    // Track state updates when video playback events happen
    val playerListener = remember {
        object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playerError = null
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = error
            }
        }
    }

    // Initialize ExoPlayer whenever channel changes
    LaunchedEffect(channel.url, isNetworkConnected) {
        if (!isNetworkConnected) {
            playerError = PlaybackException(null, null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
            return@LaunchedEffect
        }

        // Release old player
        exoPlayer?.let {
            it.removeListener(playerListener)
            it.release()
        }

        currentPosition = 0L
        totalDuration = 0L

        try {
            val httpDataSourceFactory = DefaultHttpDataSource.Factory()
                .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .setAllowCrossProtocolRedirects(true)
            
            val mediaSourceFactory = DefaultMediaSourceFactory(httpDataSourceFactory, DefaultExtractorsFactory())

            val player = ExoPlayer.Builder(context)
                .setMediaSourceFactory(mediaSourceFactory)
                .build().apply {
                    playWhenReady = true
                    repeatMode = Player.REPEAT_MODE_OFF
                    
                    // Set player volume to current state safely in-app
                    try {
                        volume = playerVolume
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    
                    // Build highly compatible MediaItem
                    val mediaItem = MediaItem.Builder()
                        .setUri(channel.url)
                        .apply {
                            val url = channel.url.lowercase()
                            if (url.contains(".m3u8")) {
                                setMimeType(MimeTypes.APPLICATION_M3U8)
                            } else if (url.contains(".mp4")) {
                                setMimeType(MimeTypes.VIDEO_MP4)
                            } else if (url.contains(".mkv")) {
                                setMimeType(MimeTypes.VIDEO_MATROSKA)
                            } else if (url.contains(".ts")) {
                                setMimeType(MimeTypes.VIDEO_MP2T)
                            }
                        }
                        .build()
                    
                    setMediaItem(mediaItem)
                    prepare()
                    addListener(playerListener)
                }
            exoPlayer = player
            playerError = null
        } catch (e: Exception) {
            e.printStackTrace()
            playerError = PlaybackException(
                "Player error: ${e.message}",
                e,
                PlaybackException.ERROR_CODE_UNSPECIFIED
            )
        }
    }

    // Keep exoPlayer volume in sync with UI slider states safely in-app without global system changes
    LaunchedEffect(playerVolume, exoPlayer) {
        try {
            exoPlayer?.volume = playerVolume
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer?.let {
                it.removeListener(playerListener)
                it.release()
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Aspect ratio responsive player wrapper
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isFullscreen) Modifier.fillMaxHeight() else Modifier.aspectRatio(16f / 9f))
            .clip(RoundedCornerShape(if (isFullscreen) 0.dp else 16.dp))
            .background(Color.Black)
    ) {
        // Player Surface layer - Always Background
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = playerResizeMode
                    keepScreenOn = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                if (playerView.player != exoPlayer) {
                    playerView.player = exoPlayer
                }
                if (playerView.resizeMode != playerResizeMode) {
                    playerView.resizeMode = playerResizeMode
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (!isLocked) showControls = !showControls
                    else if (!showControls) showControls = true
                }
        )

        // Gestures / Double Tap seek areas
        if (!isLocked && !showSidebar) {
            SeekGestureAreas(exoPlayer = exoPlayer, onToggleControls = { showControls = !showControls })
        }

        // Loading and Buffering Spinner
        if (isBuffering || playbackState == Player.STATE_BUFFERING) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = FarabiRed, strokeWidth = 3.dp, modifier = Modifier.size(48.dp))
            }
        }

        // Error Handlers Overlay
        if (playerError != null) {
            PlayerErrorOverlay(error = playerError) {
                playerError = null
                exoPlayer?.let { it.prepare(); it.play() }
            }
        }

        // Custom Classic MX Pro Styled Controls
        if (showControls) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
            ) {
                // Top control bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLocked) {
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = { isLocked = false },
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), CircleShape).size(42.dp)
                        ) {
                            Icon(Icons.Default.LockOpen, null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        // Channel Logo Box
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CoralRed),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("F", color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
                        }
                        
                        Spacer(modifier = Modifier.width(12.dp))

                        Text(
                            text = channel.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isFullscreen) {
                                Button(
                                    onClick = { isZoomMode = !isZoomMode },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(if (isZoomMode) Icons.Default.FullscreenExit else Icons.Default.AspectRatio, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isZoomMode) "Fit" else "Zoom", color = Color.White, fontSize = 12.sp)
                                }

                                Button(
                                    onClick = { showSidebar = !showSidebar },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.List, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("List", color = Color.White, fontSize = 12.sp)
                                }
                            }

                            Button(
                                onClick = { isLocked = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Black.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Lock, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Lock", color = Color.White, fontSize = 12.sp)
                            }
                            
                            Button(
                                onClick = { toggleFullscreen() },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Black.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.OpenInFull,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isFullscreen) "Exit" else "Full", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (!isLocked) {
                    // Bottom Control Hub
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(bottom = if (isFullscreen) 24.dp else 8.dp)
                    ) {
                        // Progress Info Row
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val timeFormatter = remember { java.text.SimpleDateFormat("hh:mm:ss a", Locale.getDefault()) }
                            var currentTime by remember { mutableStateOf("") }
                            LaunchedEffect(Unit) {
                                while (true) {
                                    currentTime = timeFormatter.format(java.util.Date())
                                    delay(1000)
                                }
                            }
                            
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AccessTime, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(currentTime, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }

                            Text(
                                text = "${formatMillis(currentPosition)} / ${formatMillis(totalDuration)}",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // Custom Ultra-Thin Seekbar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            // The Thin Line (Background)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
                            )
                            
                            // The Active Line
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (totalDuration > 0) currentPosition.toFloat() / totalDuration else 0f)
                                    .height(2.dp)
                                    .align(Alignment.CenterStart)
                                    .background(CoralRed, CircleShape)
                            )

                            // The Slider (Transparent except for thumb)
                            Slider(
                                value = sliderProgress,
                                onValueChange = { 
                                    currentPosition = it.toLong()
                                    exoPlayer?.seekTo(currentPosition) 
                                },
                                valueRange = sliderRange,
                                colors = SliderDefaults.colors(
                                    thumbColor = CoralRed,
                                    activeTrackColor = Color.Transparent,
                                    inactiveTrackColor = Color.Transparent
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Playback Controls Row
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ControlIconWithLabel(
                                icon = Icons.Default.Replay10,
                                label = "10s",
                                onClick = { exoPlayer?.let { it.seekTo((it.currentPosition - 10000).coerceAtLeast(0)) } }
                            )

                            ControlIconWithLabel(
                                icon = Icons.Default.SkipPrevious,
                                label = "Prev",
                                onClick = onPrev
                            )

                            // Center Play/Pause
                            Surface(
                                onClick = { 
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    exoPlayer?.let { if (it.isPlaying) it.pause() else it.play() } 
                                },
                                modifier = Modifier.size(64.dp),
                                shape = CircleShape,
                                color = CoralRed
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        null,
                                        tint = Color.White,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }

                            ControlIconWithLabel(
                                icon = Icons.Default.SkipNext,
                                label = "Next",
                                onClick = onNext
                            )

                            ControlIconWithLabel(
                                icon = Icons.Default.Forward10,
                                label = "10s",
                                onClick = { exoPlayer?.let { it.seekTo(it.currentPosition + 10000) } }
                            )
                        }
                    }
                }
            }
        }

        // Sidebar Overlay for landscape mode
        if (showSidebar && isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .align(Alignment.CenterEnd)
                    .width(300.dp)
            ) {
                PlayerSidebar(
                    channel = channel,
                    channels = channels,
                    favorites = favorites,
                    onChannelSelect = { onChannelSelect(it) },
                    onToggleFav = onToggleFav,
                    onClose = { showSidebar = false }
                )
            }
        }

        // Gesture Overlay (Volume/Brightness)
        androidx.compose.animation.AnimatedVisibility(
            visible = gestureType != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            GestureIndicator(type = gestureType ?: "", value = gestureValue)
        }
    }
}

@Composable
fun SeekGestureAreas(exoPlayer: ExoPlayer?, onToggleControls: () -> Unit) {
    Row(modifier = Modifier.fillMaxSize()) {
        SeekArea(isForward = false, exoPlayer = exoPlayer, onToggleControls = onToggleControls, modifier = Modifier.weight(1f))
        Box(modifier = Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onToggleControls() })
        SeekArea(isForward = true, exoPlayer = exoPlayer, onToggleControls = onToggleControls, modifier = Modifier.weight(1f))
    }
}

@Composable
fun SeekArea(isForward: Boolean, exoPlayer: ExoPlayer?, onToggleControls: () -> Unit, modifier: Modifier) {
    var lastClick by remember { mutableLongStateOf(0L) }
    var showFlash by remember { mutableStateOf(false) }
    
    Box(
        modifier = modifier.fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            val current = System.currentTimeMillis()
            if (current - lastClick < 300) {
                exoPlayer?.let {
                    val delta = if (isForward) 10000 else -10000
                    val newPos = (it.currentPosition + delta).coerceIn(0, it.duration.coerceAtLeast(0))
                    it.seekTo(newPos)
                    showFlash = true
                }
            } else {
                onToggleControls()
            }
            lastClick = current
        },
        contentAlignment = Alignment.Center
    ) {
        LaunchedEffect(showFlash) { if (showFlash) { delay(600); showFlash = false } }
        androidx.compose.animation.AnimatedVisibility(visible = showFlash, enter = fadeIn(), exit = fadeOut()) {
            Box(modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).padding(12.dp)) {
                Text(text = if (isForward) "⏩ +10s" else "⏪ -10s", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ControlIconWithLabel(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PlayerErrorOverlay(error: PlaybackException?, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF06070D)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(imageVector = Icons.Default.ErrorOutline, contentDescription = "Error", tint = FarabiRed, modifier = Modifier.size(48.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("স্ট্রিম লোড হতে সমস্যা হয়েছে", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (error != null) {
                Text(error.localizedMessage ?: "অনুগ্রহ করে আপনার ইন্টারনেট কানেকশন চেক করুন", color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center)
            } else {
                Text("অনুগ্রহ করে আপনার ইন্টারনেট কানেকশন চেক করুন", color = Color.Gray, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = FarabiRed), shape = RoundedCornerShape(8.dp)) {
                Icon(Icons.Default.Cached, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("পুনরায় চেষ্টা করুন", color = Color.White)
            }
        }
    }
}

@Composable
fun PlayerSidebar(channel: Channel, channels: List<Channel>, favorites: List<com.example.data.model.Favorite>, onChannelSelect: (Channel) -> Unit, onToggleFav: (Channel) -> Unit, onClose: () -> Unit) {
    Box(modifier = Modifier.fillMaxHeight().width(300.dp).background(Color(0xFF0D0F18).copy(alpha = 0.96f)).padding(16.dp)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(text = channel.groupTitle.ifBlank { "Entertainment" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, null, tint = Color.White) }
            }
            Spacer(modifier = Modifier.height(16.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val groupChannels = channels.filter { it.groupTitle == channel.groupTitle }
                items(if (groupChannels.isNotEmpty()) groupChannels else channels) { ch ->
                    SidebarChannelItem(channel = ch, isActive = ch.url == channel.url, isFavorite = favorites.any { it.url == ch.url }, onClick = { onChannelSelect(ch) }, onToggleFav = { onToggleFav(ch) })
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = { onToggleFav(channel) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = FarabiRed), shape = RoundedCornerShape(8.dp)) {
                val isFav = favorites.any { it.url == channel.url }
                Text(if (isFav) "Remove from Favourite" else "+ Add to Favourite", color = Color.White)
            }
        }
    }
}

@Composable
fun SidebarChannelItem(channel: Channel, isActive: Boolean, isFavorite: Boolean, onClick: () -> Unit, onToggleFav: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (isActive) FarabiRed.copy(alpha = 0.1f) else Color.Transparent).border(1.dp, if (isActive) FarabiRed else Color.Transparent, RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
            if (channel.logo.isNotBlank()) AsyncImage(model = channel.logo, contentDescription = null, modifier = Modifier.fillMaxSize())
            else Text("📺", fontSize = 16.sp)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = channel.name, color = Color.White, fontSize = 13.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = channel.groupTitle.ifBlank { "Entertainment" }, color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, maxLines = 1)
        }
        if (channel.type == "live") Box(modifier = Modifier.clip(CircleShape).background(LiveGreen).size(6.dp))
        Spacer(modifier = Modifier.width(8.dp))
        IconButton(onClick = onToggleFav, modifier = Modifier.size(24.dp)) {
            Icon(imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = null, tint = if (isFavorite) FarabiRed else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun PlayerPlaceholder() {
    Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color(0xFF080910)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text("📺", fontSize = 44.sp, modifier = Modifier.padding(bottom = 12.dp))
            Text("FAS PLAYER", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 4.sp, fontSize = 18.sp)
            Spacer(modifier = Modifier.padding(4.dp))
            Text("একটি চ্যানেল বা মুভি সিলেক্ট করুন", color = TextSecondary, fontSize = 11.sp)
        }
    }
}

fun formatMillis(millis: Long): String {
    val seconds = (millis / 1000) % 60
    val minutes = (millis / (1000 * 60)) % 60
    val hours = (millis / (1000 * 60 * 60))
    return if (hours > 0) String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

@Composable
fun GestureIndicator(type: String, value: Float) {
    Surface(
        color = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (type == "volume") Icons.AutoMirrored.Filled.VolumeUp else Icons.Default.Brightness6,
                contentDescription = null,
                tint = if (type == "volume") FarabiRed else Color.Yellow,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { value },
                modifier = Modifier.width(100.dp).height(4.dp).clip(CircleShape),
                color = if (type == "volume") FarabiRed else Color.Yellow,
                trackColor = Color.White.copy(alpha = 0.2f)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${(value * 100).toInt()}%",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
