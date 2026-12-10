package com.safemess.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.safemess.app.ui.ChatBubble
import com.safemess.app.ui.SafeMessIcons
import com.safemess.app.ui.theme.LocalMessengerColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun BubbleContent(
    msg: ChatBubble,
    isMine: Boolean,
    myUsername: String,
    quotedTarget: ChatBubble?,
    bubbleFg: Color,
    metaFg: Color,
    translatedText: String? = null,
    translatedLangLabel: String? = null,
    onOpenMedia: () -> Unit,
    onSaveAttachment: () -> Unit
) {
    val colors = LocalMessengerColors.current
    val shortTs = remember(msg.timestamp) { formatShortTimestamp(msg.timestamp) }

    if (msg.mediaKind == "image" && msg.mediaBase64 != null) {
        val imgBmpState = produceState<ImageBitmap?>(initialValue = null, key1 = msg.mediaBase64) {
            value = withContext(Dispatchers.Default) {
                ImageBitmapCache.decodeMessageImage(msg.mediaBase64)
            }
        }
        val imgBmp = imgBmpState.value
        Column(modifier = Modifier.padding(4.dp)) {
            if (quotedTarget != null) {
                QuotedReplyBlock(
                    quotedTarget = quotedTarget,
                    myUsername = myUsername,
                    isMine = isMine,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            if (imgBmp != null) {
                val imgRatio = remember(imgBmp) {
                    (imgBmp.width.toFloat() / imgBmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.65f, 1.75f)
                }
                Box(
                    modifier = Modifier
                        .widthIn(min = 160.dp, max = 260.dp)
                        .heightIn(max = 320.dp)
                        .aspectRatio(imgRatio)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenMedia() }
                ) {
                    Image(
                        bitmap = imgBmp,
                        contentDescription = msg.fileName ?: "Photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            if (msg.pinned) {
                                Icon(
                                    imageVector = SafeMessIcons.PushPin,
                                    contentDescription = "Pinned",
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            Text(
                                text = if (msg.edited) "edited · $shortTs" else shortTs,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                            if (isMine) {
                                DeliveryTickIcon(
                                    deliveredAt = msg.deliveredAt,
                                    seenAt = msg.seenAt,
                                    tintDefault = Color.White.copy(alpha = 0.85f),
                                    tintSeen = Color(0xFF8CE99A),
                                    size = 13.dp
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Unable to decode photo",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        return
    }

    if (msg.mediaKind == "video" && msg.mediaBase64 != null) {
        Column(modifier = Modifier.padding(4.dp)) {
            if (quotedTarget != null) {
                QuotedReplyBlock(
                    quotedTarget = quotedTarget,
                    myUsername = myUsername,
                    isMine = isMine,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            Box(
                modifier = Modifier
                    .widthIn(min = 200.dp, max = 260.dp)
                    .height(170.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0E1621))
                    .clickable(onClick = onOpenMedia)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(
                            imageVector = SafeMessIcons.PlayArrow,
                            contentDescription = "Play video",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = msg.fileName ?: "Video",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatFileSize(msg.fileSize)} · Tap to play",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        if (msg.pinned) {
                            Icon(
                                imageVector = SafeMessIcons.PushPin,
                                contentDescription = "Pinned",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                        if (!msg.expiresAt.isNullOrBlank()) {
                            Text(
                                text = "⏱ ",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                        Text(
                            text = if (msg.edited) "edited · $shortTs" else shortTs,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                        if (isMine) {
                            DeliveryTickIcon(
                                deliveredAt = msg.deliveredAt,
                                seenAt = msg.seenAt,
                                tintDefault = Color.White.copy(alpha = 0.85f),
                                tintSeen = Color(0xFF8CE99A),
                                size = 13.dp
                            )
                        }
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (quotedTarget != null) {
            QuotedReplyBlock(
                quotedTarget = quotedTarget,
                myUsername = myUsername,
                isMine = isMine
            )
        }

        if (msg.mediaKind == "file" && msg.mediaBase64 != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .clickable(onClick = onSaveAttachment)
                    .padding(vertical = 2.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = SafeMessIcons.Document,
                        contentDescription = "Document",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = msg.fileName ?: "Document",
                        style = MaterialTheme.typography.titleSmall,
                        color = bubbleFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatFileSize(msg.fileSize)} · Tap to save",
                        style = MaterialTheme.typography.labelSmall,
                        color = metaFg
                    )
                }
                Icon(
                    imageVector = SafeMessIcons.Download,
                    contentDescription = "Save document",
                    tint = metaFg,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            val formatted = remember(msg.text, colors.codeSpanBg) {
                buildAnnotatedString {
                    val codeRegex = Regex("`([^`]+)`")
                    var cursor = 0
                    for (m in codeRegex.findAll(msg.text)) {
                        if (m.range.first > cursor) {
                            append(msg.text.substring(cursor, m.range.first))
                        }
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = colors.codeSpanBg
                            )
                        ) {
                            append(m.groupValues[1])
                        }
                        cursor = m.range.last + 1
                    }
                    if (cursor < msg.text.length) {
                        append(msg.text.substring(cursor))
                    }
                }
            }
            Text(
                text = formatted,
                style = MaterialTheme.typography.bodyLarge,
                color = if (msg.isDecryptionError) MaterialTheme.colorScheme.error else bubbleFg
            )
            if (!translatedText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                        Text(
                            text = "Translated (${translatedLangLabel ?: "On-device"} · On-device)",
                            style = MaterialTheme.typography.labelSmall,
                            color = metaFg
                        )
                        Text(
                            text = translatedText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = bubbleFg
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.End)
        ) {
            if (msg.pinned) {
                Icon(
                    imageVector = SafeMessIcons.PushPin,
                    contentDescription = "Pinned",
                    tint = metaFg,
                    modifier = Modifier
                        .size(12.dp)
                        .padding(end = 3.dp)
                )
            }
            if (!msg.expiresAt.isNullOrBlank()) {
                Text(
                    text = "⏱ ",
                    style = MaterialTheme.typography.labelSmall,
                    color = metaFg
                )
            }
            if (msg.edited) {
                Text(
                    text = "edited · ",
                    style = MaterialTheme.typography.labelSmall,
                    color = metaFg
                )
            }
            Text(
                text = shortTs,
                style = MaterialTheme.typography.labelSmall,
                color = metaFg
            )
            if (isMine) {
                Spacer(modifier = Modifier.width(3.dp))
                DeliveryTickIcon(
                    deliveredAt = msg.deliveredAt,
                    seenAt = msg.seenAt,
                    tintDefault = metaFg,
                    tintSeen = colors.readTick,
                    size = 14.dp
                )
            }
        }
    }
}

@Composable
internal fun QuotedReplyBlock(
    quotedTarget: ChatBubble,
    myUsername: String,
    isMine: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (isMine) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = if (quotedTarget.sender == myUsername) "You" else quotedTarget.sender,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = quotedTarget.text.ifBlank { quotedTarget.fileName ?: "Attachment" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun SheetActionItem(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}
