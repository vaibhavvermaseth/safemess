package com.safemess.app.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.safemess.app.ui.MediaAttachmentHelper
import com.safemess.app.ui.SafeMessIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AvatarEditorDialog(
    sourceUri: Uri,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loadedBitmap by produceState<Bitmap?>(initialValue = null, key1 = sourceUri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                MediaAttachmentHelper.loadEditableAvatarBitmap(context.contentResolver, sourceUri)
            }.getOrNull()
        }
    }

    DisposableEffect(loadedBitmap) {
        val bmp = loadedBitmap
        onDispose {
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var rotationDeg by remember { mutableIntStateOf(0) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    var saving by remember { mutableStateOf(false) }

    val resetControls = {
        zoom = 1f
        offsetX = 0f
        offsetY = 0f
        rotationDeg = 0
        brightness = 0f
        contrast = 1f
        saturation = 1f
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Edit profile picture") },
        text = {
            val bmp = loadedBitmap
            if (bmp == null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp)
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val colorMatrix = remember(brightness, contrast, saturation) {
                    ColorMatrix(MediaAttachmentHelper.buildColorMatrixArray(brightness, contrast, saturation))
                }
                val imageBmp = remember(bmp) { bmp.asImageBitmap() }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(224.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF090F17))
                            .onSizeChanged { viewportSize = it }
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    zoom = (zoom * gestureZoom).coerceIn(1f, 3.5f)
                                    val limit = viewportSize.width * 0.65f
                                    offsetX = (offsetX + pan.x).coerceIn(-limit, limit)
                                    offsetY = (offsetY + pan.y).coerceIn(-limit, limit)
                                }
                            }
                    ) {
                        Image(
                            bitmap = imageBmp,
                            contentDescription = "Avatar crop preview",
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(colorMatrix),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = offsetX
                                    translationY = offsetY
                                    scaleX = zoom
                                    scaleY = zoom
                                    rotationZ = rotationDeg.toFloat()
                                }
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val radius = (size.minDimension / 2f) - 10.dp.toPx()
                            val circlePath = Path().apply {
                                addOval(
                                    androidx.compose.ui.geometry.Rect(
                                        center = Offset(size.width / 2f, size.height / 2f),
                                        radius = radius
                                    )
                                )
                            }
                            clipPath(circlePath, clipOp = ClipOp.Difference) {
                                drawRect(Color.Black.copy(alpha = 0.52f))
                            }
                            drawCircle(
                                color = Color.White.copy(alpha = 0.9f),
                                radius = radius,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { rotationDeg = (rotationDeg - 90) % 360 },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(SafeMessIcons.RotateLeft, contentDescription = "Rotate left", modifier = Modifier.size(16.dp))
                            Text(" -90°", style = MaterialTheme.typography.labelMedium)
                        }
                        FilledTonalButton(
                            onClick = { rotationDeg = (rotationDeg + 90) % 360 },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(SafeMessIcons.RotateRight, contentDescription = "Rotate right", modifier = Modifier.size(16.dp))
                            Text(" +90°", style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton(onClick = resetControls) {
                            Text("Reset")
                        }
                    }

                    EditorSlider("Zoom", zoom, 1f..3.5f) { zoom = it }
                    EditorSlider("Brightness", brightness, -0.35f..0.35f) { brightness = it }
                    EditorSlider("Contrast", contrast, 0.55f..1.7f) { contrast = it }
                    EditorSlider("Saturation", saturation, 0f..2f) { saturation = it }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                enabled = loadedBitmap != null && !saving,
                onClick = {
                    val bmp = loadedBitmap ?: return@Button
                    saving = true
                    scope.launch {
                        val vw = viewportSize.width.coerceAtLeast(1).toFloat()
                        val vh = viewportSize.height.coerceAtLeast(1).toFloat()
                        val encoded = withContext(Dispatchers.Default) {
                            MediaAttachmentHelper.renderEditedAvatarDataUrl(
                                source = bmp,
                                zoom = zoom,
                                offsetXRatio = offsetX / vw,
                                offsetYRatio = offsetY / vh,
                                rotationDeg = rotationDeg,
                                brightness = brightness,
                                contrast = contrast,
                                saturation = saturation
                            )
                        }
                        saving = false
                        onApply(encoded)
                    }
                }
            ) {
                Text(if (saving) "Saving..." else "Save photo")
            }
        }
    )
}

@Composable
private fun EditorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
