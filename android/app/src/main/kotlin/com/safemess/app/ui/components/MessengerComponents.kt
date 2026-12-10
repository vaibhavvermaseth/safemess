package com.safemess.app.ui.components

import android.content.ClipData
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safemess.app.crypto.OnDeviceTranslator
import com.safemess.app.ui.SafeMessIcons
import com.safemess.app.ui.ScheduledBubble
import com.safemess.app.ui.theme.AvatarPalette
import com.safemess.app.ui.theme.LocalMessengerColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

fun deterministicAvatarColor(username: String): Color {
    if (username.isBlank()) return AvatarPalette.first()
    val index = abs(username.lowercase().hashCode()) % AvatarPalette.size
    return AvatarPalette[index]
}

private fun parseUtcTimestampToDate(raw: String): Date? {
    val cleaned = raw.trim()
    if (cleaned.isEmpty() || cleaned.equals("Just now", ignoreCase = true)) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss.SSS",
        "yyyy-MM-dd HH:mm:ss"
    )
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }.parse(cleaned)
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return runCatching {
        val withTz = if (cleaned.endsWith("Z", ignoreCase = true)) cleaned else "${cleaned}Z"
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).parse(withTz)
    }.getOrNull()
}

fun formatShortTimestamp(raw: String): String {
    if (raw.isBlank()) return ""
    if (raw.equals("Just now", ignoreCase = true)) return "Just now"
    val date = parseUtcTimestampToDate(raw)
    if (date != null) {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).apply {
            timeZone = TimeZone.getDefault()
        }.format(date)
    }
    return if (raw.length >= 16 && (raw[10] == 'T' || raw[10] == ' ')) {
        raw.substring(11, 16)
    } else {
        raw.take(16)
    }
}

fun formatLocalDateTime(raw: String): String {
    if (raw.isBlank()) return ""
    if (raw.equals("Just now", ignoreCase = true)) return "Just now"
    val date = parseUtcTimestampToDate(raw) ?: return raw
    return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).apply {
        timeZone = TimeZone.getDefault()
    }.format(date)
}

fun formatDateGroupLabel(raw: String): String {
    val date = parseUtcTimestampToDate(raw)
    if (date != null) {
        val localTz = TimeZone.getDefault()
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = localTz }
        val msgDay = dayFmt.format(date)
        val cal = Calendar.getInstance(localTz)
        val today = dayFmt.format(cal.time)
        if (msgDay == today) return "Today"
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = dayFmt.format(cal.time)
        if (msgDay == yesterday) return "Yesterday"
        return msgDay
    }
    if (raw.length >= 10 && raw[4] == '-' && raw[7] == '-') {
        return raw.substring(0, 10)
    }
    return "Messages"
}

fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    if (bytes < 1024 * 1024) return "${"%.1f".format(bytes / 1024.0)} KB"
    return "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
}

@Composable
fun AvatarCircle(
    username: String,
    avatarDataUrl: String,
    size: Dp,
    modifier: Modifier = Modifier,
    showOnlineDot: Boolean = false,
    onlineDotCutoutColor: Color = MaterialTheme.colorScheme.surface
) {
    val bitmap: ImageBitmap? = remember(avatarDataUrl) {
        ImageBitmapCache.decodeAvatar(avatarDataUrl)
    }
    val fallbackBg = remember(username) { deterministicAvatarColor(username) }
    val messengerColors = LocalMessengerColors.current

    Box(modifier = modifier.size(size)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(fallbackBg)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "$username avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = username.take(1).uppercase().ifEmpty { "?" },
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (size.value * 0.40f).sp
                )
            }
        }
        if (showOnlineDot) {
            val dotSize = (size.value * 0.27f).dp.coerceIn(10.dp, 14.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(messengerColors.onlineDot)
                    .border(2.dp, onlineDotCutoutColor, CircleShape)
            )
        }
    }
}

@Composable
fun DeliveryTickIcon(
    deliveredAt: String?,
    seenAt: String?,
    tintDefault: Color,
    tintSeen: Color,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp
) {
    val isSeen = seenAt != null
    val isDelivered = deliveredAt != null || isSeen
    Icon(
        imageVector = if (isDelivered) SafeMessIcons.DoneAll else SafeMessIcons.Check,
        contentDescription = when {
            isSeen -> "Seen"
            isDelivered -> "Delivered"
            else -> "Sent"
        },
        tint = if (isSeen) tintSeen else tintDefault,
        modifier = modifier.size(size)
    )
}

@Composable
fun SheetDetailRow(
    label: String,
    value: String,
    monospaceValue: Boolean = false,
    onCopy: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .let { if (onCopy != null) it.clickable(onClick = onCopy) else it }
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.38f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.weight(0.62f)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = if (monospaceValue) FontFamily.Monospace else MaterialTheme.typography.bodyMedium.fontFamily
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (onCopy != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = SafeMessIcons.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PeerSecuritySheet(
    peerUsername: String,
    peerAvatar: String,
    myFingerprint: String,
    peerFingerprint: String,
    isOnline: Boolean,
    disappearTimerSecs: Int = 0,
    onDisappearTimerChange: (Int) -> Unit = {},
    translateTargetLang: String = "",
    onTranslateLanguageChange: (String) -> Unit = {},
    scheduledMessages: List<ScheduledBubble> = emptyList(),
    onCancelScheduledMessage: (Long) -> Unit = {},
    onSearchInChat: () -> Unit,
    onBlockUser: () -> Unit,
    onReportUser: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val colors = LocalMessengerColors.current
    var showBlockConfirm by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("spam") }
    var reportDetails by remember { mutableStateOf("") }
    var alsoBlockOnReport by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AvatarCircle(
                    username = peerUsername,
                    avatarDataUrl = peerAvatar,
                    size = 58.dp,
                    showOnlineDot = isOnline,
                    onlineDotCutoutColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = peerUsername,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isOnline) "Online · End-to-end encrypted" else "End-to-end encrypted",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isOnline) colors.onlineText else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = SafeMessIcons.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Messages in this conversation are encrypted on-device with ECDH P-256 and AES-256-GCM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider(color = colors.hairlineDivider)

            SheetDetailRow(
                label = "Your key",
                value = myFingerprint.take(23),
                monospaceValue = true,
                onCopy = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("key", myFingerprint)))
                    }
                }
            )
            SheetDetailRow(
                label = "$peerUsername's key",
                value = peerFingerprint.take(23),
                monospaceValue = true,
                onCopy = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("peer_key", peerFingerprint)))
                    }
                }
            )

            HorizontalDivider(color = colors.hairlineDivider)

            Text(
                text = "Disappearing messages (new messages)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    0 to "Off",
                    60 to "1m",
                    3600 to "1h",
                    86400 to "24h",
                    604800 to "7d"
                ).forEach { (secs, label) ->
                    FilterChip(
                        selected = disappearTimerSecs == secs,
                        onClick = { onDisappearTimerChange(secs) },
                        label = { Text(label) }
                    )
                }
            }

            Text(
                text = "Auto-translate (On-device · zero plaintext leaves device)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OnDeviceTranslator.SUPPORTED_LANGUAGES.take(7).forEach { opt ->
                    FilterChip(
                        selected = translateTargetLang == opt.code,
                        onClick = { onTranslateLanguageChange(opt.code) },
                        label = { Text(opt.label) }
                    )
                }
            }

            if (scheduledMessages.isNotEmpty()) {
                HorizontalDivider(color = colors.hairlineDivider)
                Text(
                    text = "Scheduled messages (${scheduledMessages.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                scheduledMessages.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.preview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatLocalDateTime(item.scheduledFor),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onCancelScheduledMessage(item.id) }) {
                            Text("Cancel", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        onDismiss()
                        onSearchInChat()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = SafeMessIcons.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Search thread")
                }
            }

            HorizontalDivider(color = colors.hairlineDivider)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showBlockConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Block user")
                }
                OutlinedButton(
                    onClick = { showReportDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Report user")
                }
            }
        }
    }

    if (showBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            title = { Text("Block @$peerUsername?") },
            text = {
                Text(
                    text = "They will no longer be able to add you, see your online status, or send you messages. You can unblock them later from Account & Security.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBlockConfirm = false
                        onDismiss()
                        onBlockUser()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Block")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showReportDialog) {
        val reasons = listOf(
            "spam" to "Spam",
            "harassment" to "Harassment",
            "impersonation" to "Impersonation",
            "other" to "Other"
        )
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report @$peerUsername") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Messages remain end-to-end encrypted. Tell us what happened so we can review abuse.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        reasons.take(2).forEach { (key, label) ->
                            FilterChip(
                                selected = reportReason == key,
                                onClick = { reportReason = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        reasons.drop(2).forEach { (key, label) ->
                            FilterChip(
                                selected = reportReason == key,
                                onClick = { reportReason = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reportDetails,
                        onValueChange = { if (it.length <= 500) reportDetails = it },
                        label = { Text("Details (optional)") },
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Also block @$peerUsername",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Switch(
                            checked = alsoBlockOnReport,
                            onCheckedChange = { alsoBlockOnReport = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReportDialog = false
                        onDismiss()
                        onReportUser(reportReason, reportDetails, alsoBlockOnReport)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Submit report")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
