package com.safemess.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.safemess.app.BuildConfig
import com.safemess.app.network.AppVersionInfo
import com.safemess.app.network.MessageInfo
import com.safemess.app.ui.AppScreen
import com.safemess.app.ui.SafeMessIcons
import com.safemess.app.ui.SafeMessUiState
import com.safemess.app.ui.ThemeMode
import com.safemess.app.ui.components.AvatarCircle
import com.safemess.app.ui.components.SheetDetailRow
import com.safemess.app.ui.theme.LocalMessengerColors

@Composable
fun DrawerMenuContent(
    state: SafeMessUiState,
    isDark: Boolean,
    onToggleTheme: (ThemeMode) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onPickAvatar: () -> Unit,
    onAllChats: () -> Unit,
    onOpenAccountSecurity: () -> Unit,
    onOpenTransportInfo: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onCheckUpdates: () -> Unit,
    onCopyUid: () -> Unit,
    onLogout: () -> Unit
) {
    val colors = LocalMessengerColors.current

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.width(310.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                // Telegram-style full-width header band
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(32.dp))
                            .clickable(onClick = onPickAvatar)
                    ) {
                        AvatarCircle(
                            username = state.username,
                            avatarDataUrl = state.avatar,
                            size = 62.dp,
                            showOnlineDot = state.wsConnected,
                            onlineDotCutoutColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    }

                    IconButton(
                        onClick = {
                            onToggleTheme(if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isDark) SafeMessIcons.LightMode else SafeMessIcons.DarkMode,
                            contentDescription = if (isDark) "Switch to light mode" else "Switch to dark mode",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = state.username.ifBlank { "Account" },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (state.myUid.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onCopyUid)
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = "UID: ${state.myUid}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = SafeMessIcons.ContentCopy,
                                contentDescription = "Copy UID",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val itemPadding = NavigationDrawerItemDefaults.ItemPadding
            NavigationDrawerItem(
                label = { Text("Chats") },
                selected = state.screen == AppScreen.PEOPLE,
                onClick = onAllChats,
                icon = { Icon(SafeMessIcons.ChatBubbleOutline, contentDescription = null) },
                modifier = Modifier.padding(itemPadding)
            )
            NavigationDrawerItem(
                label = { Text("Change profile photo") },
                selected = false,
                onClick = onPickAvatar,
                icon = { Icon(SafeMessIcons.Image, contentDescription = null) },
                modifier = Modifier.padding(itemPadding)
            )
            NavigationDrawerItem(
                label = { Text("UID, Keys & Server") },
                selected = false,
                onClick = onOpenAccountSecurity,
                icon = { Icon(SafeMessIcons.VerifiedUser, contentDescription = null) },
                modifier = Modifier.padding(itemPadding)
            )
            NavigationDrawerItem(
                label = { Text("Transport & Debug Info") },
                selected = false,
                onClick = onOpenTransportInfo,
                icon = { Icon(SafeMessIcons.Info, contentDescription = null) },
                badge = {
                    Text(
                        text = if (state.isFallbackActive) "Supabase" else "Instabox",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.isFallbackActive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                },
                modifier = Modifier.padding(itemPadding)
            )
            NavigationDrawerItem(
                label = { Text("Change password") },
                selected = false,
                onClick = onOpenChangePassword,
                icon = { Icon(SafeMessIcons.Key, contentDescription = null) },
                modifier = Modifier.padding(itemPadding)
            )
            NavigationDrawerItem(
                label = { Text("Check for updates") },
                selected = false,
                onClick = onCheckUpdates,
                icon = { Icon(SafeMessIcons.Download, contentDescription = null) },
                badge = {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                modifier = Modifier.padding(itemPadding)
            )

            HorizontalDivider(
                color = colors.hairlineDivider,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleNotifications(!state.notificationsEnabled) }
                    .padding(horizontal = 28.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = SafeMessIcons.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Notifications",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.notificationsEnabled,
                    onCheckedChange = onToggleNotifications
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(
                        ThemeMode.SYSTEM to "Auto",
                        ThemeMode.LIGHT to "Light",
                        ThemeMode.DARK to "Dark"
                    )
                    modes.forEachIndexed { idx, (mode, label) ->
                        SegmentedButton(
                            selected = state.themeMode == mode,
                            onClick = { onToggleTheme(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            }

            HorizontalDivider(
                color = colors.hairlineDivider,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp)
            )

            NavigationDrawerItem(
                label = {
                    Text(
                        text = "Log out",
                        color = MaterialTheme.colorScheme.error
                    )
                },
                selected = false,
                onClick = onLogout,
                icon = {
                    Icon(
                        SafeMessIcons.Logout,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .padding(bottom = 12.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSecuritySheet(
    state: SafeMessUiState,
    onSaveServerUrl: (String) -> Unit,
    onLinkGoogle: () -> Unit,
    onUnlinkGoogle: () -> Unit,
    onCopyUid: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var serverDraft by remember(state.serverUrl) { mutableStateOf(state.serverUrl) }
    val colors = LocalMessengerColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "UID, Keys & Server",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            SheetDetailRow(
                label = "Your UID",
                value = state.myUid.ifBlank { "—" },
                monospaceValue = true,
                onCopy = if (state.myUid.isNotBlank()) onCopyUid else null
            )
            SheetDetailRow(
                label = "Public key fingerprint",
                value = state.myFingerprint.take(23).ifBlank { "—" },
                monospaceValue = true,
                onCopy = if (state.myFingerprint.isNotBlank()) {
                    { clipboard.setText(AnnotatedString(state.myFingerprint)) }
                } else null
            )
            SheetDetailRow(
                label = "Connection",
                value = when {
                    state.isFallbackActive -> "Supabase (Backup Relay)"
                    state.wsConnected -> "Instabox (WebSocket)"
                    else -> state.transportChannel
                }
            )
            SheetDetailRow(
                label = "Last Send Route",
                value = state.lastSendRoute,
                monospaceValue = true
            )
            SheetDetailRow(
                label = "Backup Relay Ready",
                value = if (state.fallbackReady) "Yes (ES256 token cached)" else "No"
            )

            if (state.googleEnabled) {
                HorizontalDivider(color = colors.hairlineDivider)
                SheetDetailRow(
                    label = "Google sign-in",
                    value = if (state.googleLinked) "Linked" else "Not linked"
                )
                OutlinedButton(
                    onClick = if (state.googleLinked) onUnlinkGoogle else onLinkGoogle,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.googleLinked) "Unlink Google account" else "Link Google account")
                }
            }

            HorizontalDivider(color = colors.hairlineDivider)

            OutlinedTextField(
                value = serverDraft,
                onValueChange = { serverDraft = it },
                label = { Text("Self-hosted server URL") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Close")
                }
                Button(
                    onClick = {
                        onSaveServerUrl(serverDraft)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save server")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageInfoBottomSheet(
    info: MessageInfo,
    onDismiss: () -> Unit
) {
    val colors = LocalMessengerColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Message info",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            SheetDetailRow("Encryption", "AES-256-GCM (E2EE)")
            HorizontalDivider(color = colors.hairlineDivider)
            SheetDetailRow("Sent", info.sentAt.ifBlank { "Just now" }, monospaceValue = true)
            SheetDetailRow("Delivered", info.deliveredAt ?: "Pending", monospaceValue = true)
            SheetDetailRow("Seen", info.seenAt ?: "Not seen yet", monospaceValue = true)
            SheetDetailRow("Edited", if (info.edited) "Yes" else "No")
            SheetDetailRow("Pinned", if (info.pinned) "Yes" else "No")
        }
    }
}

@Composable
fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Your private key backup will be re-encrypted locally before syncing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = currentPw,
                    onValueChange = { currentPw = it },
                    label = { Text("Current password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it },
                    label = { Text("New password (min 4 chars)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(currentPw, newPw) },
                enabled = currentPw.isNotEmpty() && newPw.length >= 4
            ) {
                Text("Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun UpdateAvailableDialog(
    update: AppVersionInfo,
    isDownloading: Boolean,
    progress: Float,
    errorMessage: String?,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        title = { Text("Update available (v${update.versionName})") },
        text = {
            val pct = (progress * 100).toInt()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isDownloading) {
                        if (pct > 0) "Downloading package... $pct%" else "Connecting to update server..."
                    } else {
                        "A newer release of safeMess is ready on your server."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isDownloading) {
                    if (progress > 0f) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDownload,
                enabled = !isDownloading,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(if (isDownloading) "Downloading..." else "Update now")
            }
        },
        dismissButton = {
            if (!isDownloading) {
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransportInfoBottomSheet(
    state: SafeMessUiState,
    onProbeHealth: () -> Unit,
    onReconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMessengerColors.current
    val backendLabel = if (state.isFallbackActive) "Supabase (Backup Relay)" else "Instabox (Primary Server)"
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Transport & Connection Info (Temp)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Live status of whether chats are currently routed via Instabox or Supabase Realtime.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = colors.hairlineDivider)
            SheetDetailRow(label = "Active Backend", value = backendLabel)
            SheetDetailRow(label = "Transport Channel", value = state.transportChannel)
            SheetDetailRow(
                label = "Instabox WebSocket",
                value = if (state.wsConnected) "Connected" else "Disconnected"
            )
            SheetDetailRow(label = "Last Send Route", value = state.lastSendRoute, monospaceValue = true)
            SheetDetailRow(label = "Last Health Probe", value = state.lastHealthCheck, monospaceValue = true)
            SheetDetailRow(
                label = "Supabase Relay Token",
                value = if (state.fallbackReady) "Cached & Ready" else "Not provisioned"
            )
            SheetDetailRow(label = "Primary URL", value = state.serverUrl, monospaceValue = true)
            SheetDetailRow(
                label = "Supabase Host",
                value = state.fallbackRelayHost.ifBlank { "—" },
                monospaceValue = true
            )
            SheetDetailRow(
                label = "App Build",
                value = "v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                monospaceValue = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onProbeHealth,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Probe Instabox")
                }
                Button(
                    onClick = onReconnect,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reconnect")
                }
            }
        }
    }
}
