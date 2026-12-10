package com.safemess.app.ui.screens

import android.app.Activity
import android.content.ClipData
import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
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
import com.safemess.app.ui.components.formatLocalDateTime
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
    onOpenChangePassword: () -> Unit,
    onLockNow: () -> Unit = {},
    onCheckUpdates: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onCopyHandle: () -> Unit,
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
                        text = state.displayName.ifBlank { state.username.ifBlank { "Account" } },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val ownHandle = state.myHandle.ifBlank { state.username }
                    if (ownHandle.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onCopyHandle)
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = "@$ownHandle",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = SafeMessIcons.ContentCopy,
                                contentDescription = "Copy @username",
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
                label = { Text("@Username, Keys & Security") },
                selected = false,
                onClick = onOpenAccountSecurity,
                icon = { Icon(SafeMessIcons.VerifiedUser, contentDescription = null) },
                modifier = Modifier.padding(itemPadding)
            )
            NavigationDrawerItem(
                label = { Text("Change password") },
                selected = false,
                onClick = onOpenChangePassword,
                icon = { Icon(SafeMessIcons.Key, contentDescription = null) },
                modifier = Modifier.padding(itemPadding)
            )
            if (state.appLockEnabled) {
                NavigationDrawerItem(
                    label = { Text("Lock app now") },
                    selected = false,
                    onClick = onLockNow,
                    icon = { Icon(SafeMessIcons.Lock, contentDescription = null) },
                    modifier = Modifier.padding(itemPadding)
                )
            }
            if (BuildConfig.ENABLE_IN_APP_OTA) {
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
            }
            NavigationDrawerItem(
                label = { Text("Privacy Policy") },
                selected = false,
                onClick = onOpenPrivacy,
                icon = { Icon(SafeMessIcons.Info, contentDescription = null) },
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
    onPickAvatar: () -> Unit = {},
    onSaveProfile: (String, String) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onLinkGoogle: () -> Unit,
    onUnlinkGoogle: () -> Unit,
    onToggleOnlinePrivacy: (Boolean) -> Unit = {},
    onEnableAppLock: (String, Boolean) -> Boolean = { _, _ -> false },
    onToggleBiometricLock: (Boolean) -> Unit = {},
    onDisableAppLock: () -> Unit = {},
    onCheckUsername: suspend (String) -> Pair<Boolean, String?> = { true to null },
    onUnblockUser: (String) -> Unit = {},
    onLogoutAll: () -> Unit,
    onDeleteAccount: (String) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenDeleteAccountPage: () -> Unit,
    onCopyHandle: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var handleDraft by remember(state.myHandle) { mutableStateOf(state.myHandle.ifBlank { state.username }) }
    var displayDraft by remember(state.displayName) { mutableStateOf(state.displayName) }
    var serverDraft by remember(state.serverUrl) { mutableStateOf(state.serverUrl) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinDraft by remember { mutableStateOf("") }
    var pinBioDraft by remember(state.biometricLockEnabled) { mutableStateOf(state.biometricLockEnabled || state.canUseBiometrics) }
    var deletePwDraft by remember { mutableStateOf("") }
    var handleHint by remember { mutableStateOf<Pair<Boolean, String?>?>(null) }
    val colors = LocalMessengerColors.current
    val ownHandle = state.myHandle.ifBlank { state.username }
    LaunchedEffect(handleDraft, ownHandle, state.serverUrl) {
        val cleaned = handleDraft.trim().removePrefix("@").lowercase()
        if (cleaned.isEmpty() || cleaned == ownHandle.lowercase()) {
            handleHint = null
            return@LaunchedEffect
        }
        delay(350)
        handleHint = onCheckUsername(cleaned)
    }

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
                text = "@Username, Keys & Security",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onPickAvatar)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    AvatarCircle(
                        username = state.username,
                        avatarDataUrl = state.avatar,
                        size = 56.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Profile picture",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap photo to change, crop, rotate & adjust",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = SafeMessIcons.Edit,
                        contentDescription = "Edit profile photo",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            val ownHandleVal = state.myHandle.ifBlank { state.username }
            SheetDetailRow(
                label = "Your @username",
                value = if (ownHandleVal.isNotBlank()) "@$ownHandleVal" else "—",
                monospaceValue = true,
                onCopy = if (ownHandleVal.isNotBlank()) onCopyHandle else null
            )
            SheetDetailRow(
                label = "Public key fingerprint",
                value = state.myFingerprint.take(23).ifBlank { "—" },
                monospaceValue = true,
                onCopy = if (state.myFingerprint.isNotBlank()) {
                    {
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("fingerprint", state.myFingerprint)))
                        }
                    }
                } else null
            )

            HorizontalDivider(color = colors.hairlineDivider)

            OutlinedTextField(
                value = handleDraft,
                onValueChange = { handleDraft = it },
                label = { Text("@username handle") },
                singleLine = true,
                supportingText = handleHint?.let { (ok, reason) ->
                    {
                        val cleaned = handleDraft.trim().removePrefix("@").lowercase()
                        Text(
                            text = if (ok) "@$cleaned is available" else (reason ?: "Username unavailable"),
                            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = displayDraft,
                onValueChange = { displayDraft = it },
                label = { Text("Display name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = { onSaveProfile(handleDraft, displayDraft) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save profile")
            }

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

            Text(
                text = "Privacy Controls",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleOnlinePrivacy(!state.showOnlineStatus) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Show online status",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Allow contacts to see when you're online",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.showOnlineStatus,
                    onCheckedChange = onToggleOnlinePrivacy
                )
            }

            SheetDetailRow(
                label = "App Lock (PIN & Biometrics)",
                value = if (state.appLockEnabled) {
                    if (state.biometricLockEnabled) "Enabled (PIN + Biometrics)" else "Enabled (PIN)"
                } else {
                    "Off"
                }
            )

            if (state.appLockEnabled && state.canUseBiometrics) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleBiometricLock(!state.biometricLockEnabled) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Unlock with fingerprint / face",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = state.biometricLockEnabled,
                        onCheckedChange = onToggleBiometricLock
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        pinDraft = ""
                        pinBioDraft = state.canUseBiometrics
                        showPinDialog = true
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (state.appLockEnabled) "Change PIN" else "Set App Lock PIN")
                }
                if (state.appLockEnabled) {
                    OutlinedButton(
                        onClick = onDisableAppLock,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Disable")
                    }
                }
            }

            HorizontalDivider(color = colors.hairlineDivider)

            OutlinedTextField(
                value = serverDraft,
                onValueChange = { serverDraft = it },
                label = { Text("Self-hosted server URL (HTTPS)") },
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

            if (state.blockedUsers.isNotEmpty()) {
                HorizontalDivider(color = colors.hairlineDivider)
                Text(
                    text = "Blocked users (${state.blockedUsers.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                state.blockedUsers.forEach { blocked ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = blocked.displayName.ifBlank { "@${blocked.username}" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "@${blocked.username}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onUnblockUser(blocked.username) }) {
                            Text("Unblock")
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.hairlineDivider)

            OutlinedButton(
                onClick = onOpenPrivacy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Privacy Policy & Support")
            }

            OutlinedButton(
                onClick = onOpenDeleteAccountPage,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Account Deletion Web Portal")
            }

            OutlinedButton(
                onClick = onLogoutAll,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Sign out of all devices")
            }

            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Delete account permanently")
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (state.appLockEnabled) "Update App Lock PIN" else "Set App Lock PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter a 4 to 12 digit PIN required whenever safeMess is opened or resumed.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = { next -> pinDraft = next.filter { it.isDigit() }.take(12) },
                        label = { Text("4-12 digit PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.canUseBiometrics) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pinBioDraft = !pinBioDraft }
                        ) {
                            Text(
                                text = "Also enable biometric unlock",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Switch(
                                checked = pinBioDraft,
                                onCheckedChange = { pinBioDraft = it }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onEnableAppLock(pinDraft, pinBioDraft)) {
                            showPinDialog = false
                            pinDraft = ""
                        }
                    },
                    enabled = pinDraft.length >= 4
                ) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = {
                showDeleteConfirm = false
                deletePwDraft = ""
            },
            title = { Text("Delete account permanently?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "This immediately erases your @username, contacts, sessions, Google link, local E2EE keys, and server messages. Enter your password to confirm.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = deletePwDraft,
                        onValueChange = { deletePwDraft = it },
                        label = { Text("Account password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pw = deletePwDraft
                        deletePwDraft = ""
                        showDeleteConfirm = false
                        onDeleteAccount(pw)
                    },
                    enabled = deletePwDraft.isNotBlank() && !state.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete forever")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        deletePwDraft = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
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
            SheetDetailRow("Sent", formatLocalDateTime(info.sentAt.ifBlank { "Just now" }), monospaceValue = true)
            SheetDetailRow("Delivered", info.deliveredAt?.let { formatLocalDateTime(it) } ?: "Pending", monospaceValue = true)
            SheetDetailRow("Seen", info.seenAt?.let { formatLocalDateTime(it) } ?: "Not seen yet", monospaceValue = true)
            SheetDetailRow("Edited", if (info.edited) "Yes" else "No")
            SheetDetailRow("Pinned", if (info.pinned) "Yes" else "No")
            if (!info.expiresAt.isNullOrBlank()) {
                SheetDetailRow("Disappears", formatLocalDateTime(info.expiresAt), monospaceValue = true)
            }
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
                    label = { Text("New password (min 8 chars)") },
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
                enabled = currentPw.isNotEmpty() && newPw.length >= 8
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

@Composable
fun AppLockOverlay(
    username: String,
    canUseBiometrics: Boolean,
    biometricEnabled: Boolean,
    errorText: String?,
    onUnlockPin: (String) -> Unit,
    onRequestBiometric: (Activity) -> CancellationSignal?,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var pinInput by remember { mutableStateOf("") }

    DisposableEffect(activity, biometricEnabled, canUseBiometrics) {
        val signal = if (activity != null && biometricEnabled && canUseBiometrics) {
            onRequestBiometric(activity)
        } else {
            null
        }
        onDispose { signal?.cancel() }
    }

    BackHandler(enabled = true) {}

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = SafeMessIcons.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "safeMess Locked",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (username.isNotBlank()) {
                Text(
                    text = "@$username",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            OutlinedTextField(
                value = pinInput,
                onValueChange = { next -> pinInput = next.filter { it.isDigit() }.take(12) },
                label = { Text("Enter PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    val entered = pinInput
                    pinInput = ""
                    onUnlockPin(entered)
                },
                enabled = pinInput.length >= 4,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Unlock")
            }
            if (activity != null && biometricEnabled && canUseBiometrics) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onRequestBiometric(activity) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Use Biometrics")
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(onClick = onLogout) {
                Text("Sign out", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
