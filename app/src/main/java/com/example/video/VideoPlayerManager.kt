package com.example.video

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.BrandPink
import com.example.ui.theme.PlayerBlack
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Lifecycle-aware Media3 ExoPlayer composable for vertical short videos:
 * - Auto-plays when active in VerticalPager and Lifecycle is RESUMED
 * - Auto-pauses on ON_PAUSE / background or when swiped off-screen
 * - Loops seamlessly (REPEAT_MODE_ONE)
 * - Tap = pause/play; Double-tap = like with heart burst animation
 * - Thin progress bar at bottom
 */
@OptIn(UnstableApi::class)
@Composable
fun ShortVideoPlayer(
    videoUrl: String,
    thumbnailUrl: String?,
    isActive: Boolean,
    isMuted: Boolean,
    onDoubleTapLike: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var userPaused by remember(videoUrl) { mutableStateOf(false) }
    var isLifecycleResumed by remember { mutableStateOf(true) }
    var isFirstFrameRendered by remember(videoUrl) { mutableStateOf(false) }
    var hasPlayerError by remember(videoUrl) { mutableStateOf(false) }
    var progress by remember(videoUrl) { mutableFloatStateOf(0f) }
    var showPlayPauseIndicator by remember { mutableStateOf(false) }
    var heartBurstOffset by remember { mutableStateOf<Offset?>(null) }
    val heartScale = remember { Animatable(0f) }

    val exoPlayer = remember(videoUrl) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(videoUrl))
            prepare()
        }
    }

    // Lifecycle observer: pause immediately when app goes to background
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    // Player listener for first frame & errors
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameRendered = true
            }

            override fun onPlayerError(error: PlaybackException) {
                hasPlayerError = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // Sync active page, lifecycle, mute, and user pause state
    LaunchedEffect(exoPlayer, isActive, isLifecycleResumed, userPaused, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
        val shouldPlay = isActive && isLifecycleResumed && !userPaused
        exoPlayer.playWhenReady = shouldPlay
        if (!isActive) {
            userPaused = false
        }
    }

    // Update thin playback progress bar
    LaunchedEffect(exoPlayer, isActive, userPaused, isLifecycleResumed) {
        while (isActive && isLifecycleResumed) {
            val duration = exoPlayer.duration.coerceAtLeast(1L)
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            progress = (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            delay(150L)
        }
    }

    // Animate double-tap heart burst
    LaunchedEffect(heartBurstOffset) {
        if (heartBurstOffset != null) {
            heartScale.snapTo(0.4f)
            heartScale.animateTo(1.25f, animationSpec = tween(180))
            heartScale.animateTo(1.0f, animationSpec = tween(120))
            delay(350L)
            heartBurstOffset = null
        }
    }

    // Auto-hide play/pause indicator
    LaunchedEffect(showPlayPauseIndicator, userPaused) {
        if (showPlayPauseIndicator && !userPaused) {
            delay(650L)
            showPlayPauseIndicator = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PlayerBlack)
            .pointerInput(videoUrl) {
                detectTapGestures(
                    onTap = {
                        userPaused = !userPaused
                        showPlayPauseIndicator = true
                    },
                    onDoubleTap = { tapOffset ->
                        heartBurstOffset = tapOffset
                        onDoubleTapLike()
                    }
                )
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Thumbnail backdrop until first video frame renders
        if (!isFirstFrameRendered && !thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Play / Pause center indicator
        AnimatedVisibility(
            visible = userPaused || showPlayPauseIndicator,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (userPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = stringResource(R.string.player_play_pause),
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        // Double-tap heart burst
        heartBurstOffset?.let { offset ->
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = stringResource(R.string.action_like),
                tint = BrandPink,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (offset.x - 44.dp.toPx()).roundToInt(),
                            (offset.y - 44.dp.toPx()).roundToInt()
                        )
                    }
                    .size(88.dp)
                    .scale(heartScale.value)
            )
        }

        // Thin video progress bar at the bottom
        LinearProgressIndicator(
            progress = { progress },
            color = BrandPink,
            trackColor = Color.White.copy(alpha = 0.25f),
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .align(Alignment.BottomCenter)
        )
    }
}
