package com.safemess.app.ui.components

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.safemess.app.ui.ChatBubble
import com.safemess.app.ui.MediaAttachmentHelper
import com.safemess.app.ui.SafeMessIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MediaViewerDialog(
    mediaBubbles: List<ChatBubble>,
    initialKey: String,
    myUsername: String,
    onSave: (ChatBubble) -> Unit,
    onDismiss: () -> Unit
) {
    if (mediaBubbles.isEmpty()) return
    val startIndex = remember(mediaBubbles, initialKey) {
        mediaBubbles.indexOfFirst { it.localKey == initialKey }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { mediaBubbles.size })
    var zoomScale by remember { mutableFloatStateOf(1f) }
    val currentBubble = mediaBubbles.getOrNull(pagerState.currentPage) ?: mediaBubbles.first()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = zoomScale <= 1.05f,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val item = mediaBubbles[page]
                if (item.mediaKind == "video") {
                    VideoMediaPage(
                        bubble = item,
                        isActivePage = page == pagerState.currentPage
                    )
                } else {
                    PhotoMediaPage(
                        bubble = item,
                        isActivePage = page == pagerState.currentPage,
                        onZoomChanged = { if (page == pagerState.currentPage) zoomScale = it }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = SafeMessIcons.Close,
                        contentDescription = "Close viewer",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    val who = if (currentBubble.sender == myUsername) "You" else "@${currentBubble.sender}"
                    Text(
                        text = currentBubble.fileName ?: if (currentBubble.mediaKind == "video") "Video" else "Photo",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$who · ${pagerState.currentPage + 1}/${mediaBubbles.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
                IconButton(
                    onClick = { onSave(currentBubble) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = SafeMessIcons.Download,
                        contentDescription = "Save to Downloads",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoMediaPage(
    bubble: ChatBubble,
    isActivePage: Boolean,
    onZoomChanged: (Float) -> Unit
) {
    val bmpState by produceState<ImageBitmap?>(initialValue = null, key1 = bubble.mediaBase64) {
        val b64 = bubble.mediaBase64 ?: return@produceState
        value = withContext(Dispatchers.Default) {
            ImageBitmapCache.decodeMessageImage(b64)
        }
    }
    var scale by remember(bubble.localKey, isActivePage) { mutableFloatStateOf(1f) }
    var offsetX by remember(bubble.localKey, isActivePage) { mutableFloatStateOf(0f) }
    var offsetY by remember(bubble.localKey, isActivePage) { mutableFloatStateOf(0f) }

    val bmp = bmpState
    if (bmp == null) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(bubble.localKey) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.1f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            scale = 2.4f
                        }
                        onZoomChanged(scale)
                    }
                )
            }
            .pointerInput(bubble.localKey) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    val newScale = (scale * gestureZoom).coerceIn(1f, 4f)
                    scale = newScale
                    onZoomChanged(newScale)
                    if (newScale > 1.02f) {
                        offsetX = (offsetX + pan.x).coerceIn(-650f, 650f)
                        offsetY = (offsetY + pan.y).coerceIn(-650f, 650f)
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            }
    ) {
        Image(
            bitmap = bmp,
            contentDescription = bubble.fileName ?: "Photo",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
        )
    }
}

@Composable
private fun VideoMediaPage(
    bubble: ChatBubble,
    isActivePage: Boolean
) {
    val context = LocalContext.current
    val videoFile by produceState<File?>(initialValue = null, key1 = bubble.mediaBase64) {
        val b64 = bubble.mediaBase64 ?: return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                MediaAttachmentHelper.writeVideoBytesToTempFile(context.cacheDir, bubble.fileName, b64)
            }.getOrNull()
        }
    }
    var playbackError by remember(bubble.localKey) { mutableStateOf(false) }

    val file = videoFile
    if (file == null) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }

    if (playbackError) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = "Cannot play this video format in-app. Tap Download to save.",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

    var activeView by remember { mutableStateOf<VideoView?>(null) }
    DisposableEffect(isActivePage) {
        if (!isActivePage) {
            activeView?.pause()
        }
        onDispose {
            activeView?.stopPlayback()
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(top = 64.dp, bottom = 16.dp)
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    val controller = MediaController(ctx)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setVideoURI(Uri.fromFile(file))
                    setOnPreparedListener { mp ->
                        mp.isLooping = false
                        if (isActivePage) start()
                    }
                    setOnErrorListener { _, _, _ ->
                        playbackError = true
                        true
                    }
                    activeView = this
                }
            },
            update = { view ->
                if (!isActivePage && view.isPlaying) {
                    view.pause()
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
