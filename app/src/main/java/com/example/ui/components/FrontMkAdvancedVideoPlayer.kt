package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.FrontMkProductVideoParser
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/**
 * Advanced embedded product video player with custom Jetpack Compose cinema controls,
 * on-demand WebView IFrame loading (0 overhead while browsing photos), seek ±10s,
 * interactive timeline scrub bar, speed selector, loop toggle, mute, and fullscreen cinema mode.
 */
@Composable
fun FrontMkAdvancedVideoPlayer(
    videoUrl: String,
    productTitle: String,
    modifier: Modifier = Modifier,
    initialAutoPlay: Boolean = false
) {
    val videoId = remember(videoUrl) { FrontMkProductVideoParser.extractVideoId(videoUrl) }
    if (videoId == null) return

    var isPlayerActive by remember(videoId) { mutableStateOf(initialAutoPlay) }
    var isFullscreen by remember(videoId) { mutableStateOf(false) }
    var resumeAtSeconds by remember(videoId) { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D15))
            .testTag("frontmk_advanced_video_player")
    ) {
        if (!isPlayerActive && !isFullscreen) {
            FrontMkVideoPosterStage(
                videoId = videoId,
                productTitle = productTitle,
                onPlayInline = { isPlayerActive = true },
                onOpenFullscreen = {
                    isPlayerActive = true
                    isFullscreen = true
                }
            )
        } else if (!isFullscreen) {
            FrontMkInteractiveVideoSurface(
                videoId = videoId,
                productTitle = productTitle,
                startSeconds = resumeAtSeconds,
                isFullscreen = false,
                onPositionChanged = { resumeAtSeconds = it },
                onToggleFullscreen = { pos ->
                    resumeAtSeconds = pos
                    isFullscreen = true
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Subtle placeholder while Cinema Fullscreen Dialog owns the active playback
            FrontMkVideoPosterStage(
                videoId = videoId,
                productTitle = productTitle,
                onPlayInline = { isFullscreen = true },
                onOpenFullscreen = { isFullscreen = true }
            )
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF06080E))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .testTag("frontmk_video_fullscreen_dialog"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center
                ) {
                    // Fullscreen top title bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "VÍDEO DO PRODUTO • MODO CINEMA",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp
                                ),
                                color = Color(0xFF818CF8)
                            )
                            Text(
                                text = productTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { isFullscreen = false },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("video_fullscreen_close")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Fechar tela cheia",
                                tint = Color.White
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        FrontMkInteractiveVideoSurface(
                            videoId = videoId,
                            productTitle = productTitle,
                            startSeconds = resumeAtSeconds,
                            isFullscreen = true,
                            onPositionChanged = { resumeAtSeconds = it },
                            onToggleFullscreen = { pos ->
                                resumeAtSeconds = pos
                                isFullscreen = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun FrontMkVideoPosterStage(
    videoId: String,
    productTitle: String,
    onPlayInline: () -> Unit,
    onOpenFullscreen: () -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onPlayInline)
            .testTag("video_poster_play_trigger")
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(FrontMkProductVideoParser.thumbnailUrl(videoId))
                .crossfade(true)
                .build(),
            contentDescription = "Capa do vídeo de $productTitle",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Cinematic vignette overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.18f),
                            Color.Black.copy(alpha = 0.72f)
                        )
                    )
                )
        )

        // Center glowing Play button
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onPlayInline,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                shadowElevation = 8.dp,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.5f)),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Reproduzir vídeo do produto",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.68f),
                border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.22f))
            ) {
                Text(
                    text = "Toque para assistir",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // Bottom-right quick cinema button on poster
        Surface(
            onClick = onOpenFullscreen,
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.64f),
            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 52.dp)
                .minimumInteractiveComponentSize()
                .size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = Icons.Filled.Fullscreen,
                    contentDescription = "Assistir vídeo em tela cheia",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun FrontMkInteractiveVideoSurface(
    videoId: String,
    productTitle: String,
    startSeconds: Float,
    isFullscreen: Boolean,
    onPositionChanged: (Float) -> Unit,
    onToggleFullscreen: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isReady by remember(videoId) { mutableStateOf(false) }
    var isPlaying by remember(videoId) { mutableStateOf(false) }
    var isBuffering by remember(videoId) { mutableStateOf(true) }
    var isMuted by remember(videoId) { mutableStateOf(false) }
    var isLoopEnabled by remember(videoId) { mutableStateOf(false) }
    var speedIndex by remember(videoId) { mutableIntStateOf(2) } // 1.0x
    var showSpeedPicker by remember(videoId) { mutableStateOf(false) }

    var currentSec by remember(videoId) { mutableFloatStateOf(startSeconds) }
    var durationSec by remember(videoId) { mutableFloatStateOf(0f) }
    var isDraggingSlider by remember(videoId) { mutableStateOf(false) }
    var sliderDragSec by remember(videoId) { mutableFloatStateOf(startSeconds) }
    var embedErrorCode by remember(videoId) { mutableStateOf<Int?>(null) }

    var controlsVisible by remember(videoId) { mutableStateOf(true) }
    var lastInteractionTick by remember(videoId) { mutableIntStateOf(0) }

    fun touchControls() {
        controlsVisible = true
        lastInteractionTick++
    }

    // Auto-hide controls cleanly after 3.5 seconds of active playback
    LaunchedEffect(controlsVisible, isPlaying, isDraggingSlider, showSpeedPicker, lastInteractionTick) {
        if (controlsVisible && isPlaying && !isDraggingSlider && !showSpeedPicker) {
            delay(3500L)
            controlsVisible = false
        }
    }

    fun runJs(script: String) {
        webViewRef?.evaluateJavascript(script, null)
    }

    fun openExternalVideo() {
        val url = FrontMkProductVideoParser.normalizeCanonicalUrl("https://www.youtube.com/watch?v=$videoId")
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    val bridge = remember(videoId, isLoopEnabled) {
        object {
            @JavascriptInterface
            fun onPlayerReady(dur: Double) {
                mainHandler.post {
                    isReady = true
                    isBuffering = false
                    if (dur > 0) durationSec = dur.toFloat()
                    if (startSeconds > 1f) {
                        runJs("seekToSeconds(${startSeconds.toInt()});")
                    }
                }
            }

            @JavascriptInterface
            fun onStateChanged(state: Int) {
                mainHandler.post {
                    // YT Player states: -1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued
                    when (state) {
                        1 -> {
                            isPlaying = true
                            isBuffering = false
                            embedErrorCode = null
                        }
                        2 -> {
                            isPlaying = false
                            isBuffering = false
                        }
                        3 -> {
                            isBuffering = true
                        }
                        0 -> {
                            isPlaying = false
                            isBuffering = false
                            if (isLoopEnabled) {
                                runJs("seekToSeconds(0); playVideo();")
                            } else {
                                controlsVisible = true
                            }
                        }
                    }
                }
            }

            @JavascriptInterface
            fun onProgress(current: Double, duration: Double) {
                mainHandler.post {
                    if (!isDraggingSlider) {
                        currentSec = current.toFloat().coerceAtLeast(0f)
                        onPositionChanged(currentSec)
                    }
                    if (duration > 0) {
                        durationSec = duration.toFloat()
                    }
                }
            }

            @JavascriptInterface
            fun onPlayerError(code: Int) {
                mainHandler.post {
                    isBuffering = false
                    isPlaying = false
                    embedErrorCode = code
                    controlsVisible = true
                }
            }
        }
    }

    val htmlPayload = remember(videoId) {
        buildEmbeddedVideoHtml(videoId = videoId, startSec = startSeconds.toInt().coerceAtLeast(0))
    }

    DisposableEffect(videoId) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeJavascriptInterface("FrontMkVideoBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AndroidColor.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val targetHost = request?.url?.host?.lowercase().orEmpty()
                            return !(targetHost.endsWith("youtube.com") || targetHost.endsWith("youtube-nocookie.com"))
                        }
                    }
                    addJavascriptInterface(bridge, "FrontMkVideoBridge")
                    loadDataWithBaseURL(
                        "https://www.youtube.com",
                        htmlPayload,
                        "text/html",
                        "utf-8",
                        null
                    )
                    webViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Transparent tap interceptor so tapping anywhere toggles our custom cinema HUD
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (controlsVisible && isPlaying) {
                        controlsVisible = false
                        showSpeedPicker = false
                    } else {
                        touchControls()
                    }
                }
        )

        // Buffering spinner
        if (isBuffering && embedErrorCode == null) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp)
            )
        }

        // Graceful fallback if creator disabled embedding (error codes 101 / 150)
        if (embedErrorCode != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE80A0D15))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Reprodução incorporada restrita pelo canal",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Este vídeo do produto pode ser assistido diretamente no aplicativo externo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB6C0D6),
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = ::openExternalVideo,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Assistir vídeo completo")
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Advanced Custom Cinema HUD Overlay
        AnimatedVisibility(
            visible = controlsVisible && embedErrorCode == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.62f),
                                Color.Black.copy(alpha = 0.24f),
                                Color.Black.copy(alpha = 0.80f)
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Top Control Row: Status Badge + Speed + Loop + External + Fullscreen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.62f),
                        border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.22f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isPlaying) Color(0xFF2ED573) else Color(0xFFF5A623))
                            )
                            Text(
                                text = if (isPlaying) "REPRODUZINDO" else "VÍDEO HD",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp
                                ),
                                color = Color.White
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Playback speed pill
                        val currentSpeed = PLAYBACK_SPEEDS[speedIndex]
                        Surface(
                            onClick = {
                                showSpeedPicker = !showSpeedPicker
                                touchControls()
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (showSpeedPicker) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.62f),
                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.26f)),
                            modifier = Modifier.testTag("video_speed_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Speed,
                                    contentDescription = "Velocidade de reprodução",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${currentSpeed}x",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }

                        // Loop button
                        Surface(
                            onClick = {
                                isLoopEnabled = !isLoopEnabled
                                touchControls()
                            },
                            shape = CircleShape,
                            color = if (isLoopEnabled) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.62f),
                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.26f)),
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("video_loop_button")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = Icons.Filled.Repeat,
                                    contentDescription = if (isLoopEnabled) "Repetição ativa" else "Ativar repetição",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Open externally
                        Surface(
                            onClick = ::openExternalVideo,
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.62f),
                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.26f)),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Abrir vídeo externamente",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                // Inline Speed Selector Strip when toggled
                if (showSpeedPicker) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xEB111524))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PLAYBACK_SPEEDS.forEachIndexed { idx, rate ->
                            val selected = idx == speedIndex
                            Surface(
                                onClick = {
                                    speedIndex = idx
                                    showSpeedPicker = false
                                    runJs("setPlaybackSpeed($rate);")
                                    touchControls()
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                            ) {
                                Text(
                                    text = "${rate}x",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Center Transport Controls: -10s | Play/Pause | +10s
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Surface(
                        onClick = {
                            val target = (currentSec - 10f).coerceAtLeast(0f)
                            currentSec = target
                            runJs("seekToSeconds(${target.roundToInt()});")
                            touchControls()
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("video_rewind_10")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Filled.Replay10,
                                contentDescription = "Voltar 10 segundos",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            if (isPlaying) {
                                runJs("pauseVideo();")
                                isPlaying = false
                            } else {
                                runJs("playVideo();")
                                isPlaying = true
                            }
                            touchControls()
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("video_play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pausar vídeo" else "Reproduzir vídeo",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            val maxDur = if (durationSec > 0f) durationSec else currentSec + 10f
                            val target = (currentSec + 10f).coerceAtMost(maxDur)
                            currentSec = target
                            runJs("seekToSeconds(${target.roundToInt()});")
                            touchControls()
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("video_forward_10")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Filled.Forward10,
                                contentDescription = "Avançar 10 segundos",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Bottom Timeline Scrub Bar + Time + Mute + Fullscreen
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (isFullscreen) 4.dp else 34.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    val safeDuration = durationSec.coerceAtLeast(1f)
                    val shownPosition = (if (isDraggingSlider) sliderDragSec else currentSec).coerceIn(0f, safeDuration)

                    Slider(
                        value = shownPosition,
                        onValueChange = { next ->
                            isDraggingSlider = true
                            sliderDragSec = next
                            touchControls()
                        },
                        onValueChangeFinished = {
                            isDraggingSlider = false
                            currentSec = sliderDragSec
                            runJs("seekToSeconds(${sliderDragSec.roundToInt()});")
                            touchControls()
                        },
                        valueRange = 0f..safeDuration,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .testTag("video_timeline_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatVideoTime(shownPosition)} / ${formatVideoTime(durationSec)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            ).tabularNumbers(),
                            color = Color.White
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    runJs(if (isMuted) "muteVideo();" else "unmuteVideo();")
                                    touchControls()
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("video_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isMuted) "Ativar som" else "Silenciar vídeo",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            IconButton(
                                onClick = { onToggleFullscreen(currentSec) },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("video_fullscreen_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                    contentDescription = if (isFullscreen) "Sair da tela cheia" else "Expandir para tela cheia",
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatVideoTime(seconds: Float): String {
    val total = seconds.toInt().coerceAtLeast(0)
    val mins = total / 60
    val secs = total % 60
    return "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
}

private fun buildEmbeddedVideoHtml(videoId: String, startSec: Int): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<style>
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    height: 100%;
    background-color: #000000;
    overflow: hidden;
  }
  #player {
    position: absolute;
    top: 0;
    left: 0;
    width: 100%;
    height: 100%;
  }
</style>
</head>
<body>
<div id="player"></div>
<script>
  var tag = document.createElement('script');
  tag.src = "https://www.youtube.com/iframe_api";
  var firstScriptTag = document.getElementsByTagName('script')[0];
  firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);

  var ytPlayer = null;
  var progressTimer = null;

  function onYouTubeIframeAPIReady() {
    ytPlayer = new YT.Player('player', {
      width: '100%',
      height: '100%',
      videoId: '$videoId',
      playerVars: {
        autoplay: 1,
        controls: 0,
        playsinline: 1,
        rel: 0,
        modestbranding: 1,
        iv_load_policy: 3,
        fs: 0,
        start: $startSec,
        enablejsapi: 1
      },
      events: {
        'onReady': function(event) {
          var dur = ytPlayer.getDuration ? ytPlayer.getDuration() : 0;
          FrontMkVideoBridge.onPlayerReady(dur || 0);
          event.target.playVideo();
          startProgressLoop();
        },
        'onStateChange': function(event) {
          FrontMkVideoBridge.onStateChanged(event.data);
        },
        'onError': function(event) {
          FrontMkVideoBridge.onPlayerError(event.data);
        }
      }
    });
  }

  function startProgressLoop() {
    if (progressTimer) clearInterval(progressTimer);
    progressTimer = setInterval(function() {
      if (ytPlayer && ytPlayer.getCurrentTime && ytPlayer.getDuration) {
        var cur = ytPlayer.getCurrentTime() || 0;
        var dur = ytPlayer.getDuration() || 0;
        FrontMkVideoBridge.onProgress(cur, dur);
      }
    }, 500);
  }

  function playVideo() { if (ytPlayer && ytPlayer.playVideo) ytPlayer.playVideo(); }
  function pauseVideo() { if (ytPlayer && ytPlayer.pauseVideo) ytPlayer.pauseVideo(); }
  function seekToSeconds(sec) { if (ytPlayer && ytPlayer.seekTo) ytPlayer.seekTo(sec, true); }
  function muteVideo() { if (ytPlayer && ytPlayer.mute) ytPlayer.mute(); }
  function unmuteVideo() { if (ytPlayer && ytPlayer.unMute) ytPlayer.unMute(); }
  function setPlaybackSpeed(rate) { if (ytPlayer && ytPlayer.setPlaybackRate) ytPlayer.setPlaybackRate(rate); }
</script>
</body>
</html>
""".trimIndent()
