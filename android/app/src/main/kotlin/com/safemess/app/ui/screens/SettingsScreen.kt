package com.safemess.app.ui.screens

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.safemess.app.BuildConfig
import com.safemess.app.ui.SafeMessIcons
import com.safemess.app.ui.SafeMessUiState
import com.safemess.app.ui.ThemeMode
import com.safemess.app.ui.components.AvatarCircle
import com.safemess.app.ui.components.SheetDetailRow
import com.safemess.app.ui.theme.LocalMessengerColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SafeMessUiState,
    onBack: () -> Unit,
    onPickAvatar: () -> Unit,
    onSaveProfile: (String, String) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onOpenChangePassword: () -> Unit,
    onLinkGoogle: () -> Unit,
    onUnlinkGoogle: () -> Unit,
    onToggleOnlinePrivacy: (Boolean) -> Unit,
    onEnableAppLock: (String, Boolean) -> Boolean,
    onToggleBiometricLock: (Boolean) -> Unit,
    onDisableAppLock: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleDataSaver: (Boolean) -> Unit = {},
    onToggleTheme: (ThemeMode) -> Unit,
    onCheckUsername: suspend (String) -> Pair<Boolean, String?>,
    onUnblockUser: (String) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenDeleteAccountPage: () -> Unit,
    onCopyHandle: () -> Unit,
    onLogout: () -> Unit,
    onLogoutAll: () -> Unit,
    onDeleteAccount: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val colors = LocalMessengerColors.current

    var handleDraft by remember(state.myHandle) { mutableStateOf(state.myHandle.ifBlank { state.username }) }
    var displayDraft by remember(state.displayName) { mutableStateOf(state.displayName) }
    var serverDraft by remember(state.serverUrl) { mutableStateOf(state.serverUrl) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinDraft by remember { mutableStateOf("") }
    var pinBioDraft by remember(state.biometricLockEnabled) { mutableStateOf(state.biometricLockEnabled || state.canUseBiometrics) }
    var deletePwDraft by remember { mutableStateOf("") }
    var handleHint by remember { mutableStateOf<Pair<Boolean, String?>?>(null) }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(SafeMessIcons.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onPickAvatar)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AvatarCircle(
                        username = state.displayName.ifBlank { state.username },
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
                            text = "Tap to change, crop, rotate & adjust",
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

            SheetDetailRow(
                label = "Your @username",
                value = if (ownHandle.isNotBlank()) "@$ownHandle" else "—",
                monospaceValue = true,
                onCopy = if (ownHandle.isNotBlank()) onCopyHandle else null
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

            Text("Profile & Username", style = MaterialTheme.typography.titleSmall)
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onSaveProfile(handleDraft, displayDraft) },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save profile")
                }
                OutlinedButton(
                    onClick = onOpenChangePassword,
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Change password")
                }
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
            Text("Privacy & App Lock", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleOnlinePrivacy(!state.showOnlineStatus) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Show online status", style = MaterialTheme.typography.bodyMedium)
                    Text("Allow contacts to see when you're online", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = state.showOnlineStatus, onCheckedChange = onToggleOnlinePrivacy)
            }

            SheetDetailRow(
                label = "App Lock (PIN & Biometrics)",
                value = if (state.appLockEnabled) {
                    if (state.biometricLockEnabled) "Enabled (PIN + Biometrics)" else "Enabled (PIN)"
                } else "Off"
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
                    Text("Unlock with fingerprint / face", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = state.biometricLockEnabled, onCheckedChange = onToggleBiometricLock)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
            Text("Media Quality & Data Saver", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleDataSaver(!state.dataSaverEnabled) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.dataSaverEnabled) "Low Data Mode (Default)" else "High Data Mode",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = if (state.dataSaverEnabled) "Reduces image quality to save bandwidth" else "Retains high image & document quality",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = state.dataSaverEnabled, onCheckedChange = onToggleDataSaver)
            }

            HorizontalDivider(color = colors.hairlineDivider)
            Text("Appearance & Notifications", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleNotifications(!state.notificationsEnabled) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Push notifications", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = state.notificationsEnabled, onCheckedChange = onToggleNotifications)
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = listOf(ThemeMode.SYSTEM to "Auto", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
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

            HorizontalDivider(color = colors.hairlineDivider)
            OutlinedTextField(
                value = serverDraft,
                onValueChange = { serverDraft = it },
                label = { Text("Self-hosted server URL (HTTPS)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { onSaveServerUrl(serverDraft) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save server URL")
            }

            if (state.blockedUsers.isNotEmpty()) {
                HorizontalDivider(color = colors.hairlineDivider)
                Text("Blocked users (${state.blockedUsers.size})", style = MaterialTheme.typography.titleSmall)
                state.blockedUsers.forEach { blocked ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(blocked.displayName.ifBlank { "@${blocked.username}" }, style = MaterialTheme.typography.bodyMedium)
                            Text("@${blocked.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { onUnblockUser(blocked.username) }) { Text("Unblock") }
                    }
                }
            }

            HorizontalDivider(color = colors.hairlineDivider)
            if (BuildConfig.ENABLE_IN_APP_OTA) {
                OutlinedButton(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth()) {
                    Text("Check for updates (v${BuildConfig.VERSION_NAME})")
                }
            }
            OutlinedButton(onClick = onOpenPrivacy, modifier = Modifier.fillMaxWidth()) {
                Text("Privacy Policy & Support")
            }
            OutlinedButton(onClick = onOpenDeleteAccountPage, modifier = Modifier.fillMaxWidth()) {
                Text("Account Deletion Web Portal")
            }

            HorizontalDivider(color = colors.hairlineDivider)
            Button(
                onClick = onLogout,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Log out")
            }
            OutlinedButton(
                onClick = onLogoutAll,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Sign out of all devices")
            }
            OutlinedButton(
                onClick = {
                    deletePwDraft = ""
                    showDeleteConfirm = true
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Delete account forever")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete account forever?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "This immediately deletes your account, sessions, contacts, and stored messages from both instabox.sh and Supabase.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = deletePwDraft,
                        onValueChange = { deletePwDraft = it },
                        label = { Text("Confirm password") },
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
                        showDeleteConfirm = false
                        onDeleteAccount(deletePwDraft)
                    },
                    enabled = deletePwDraft.length >= 8,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (state.appLockEnabled) "Change App Lock PIN" else "Set App Lock PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter a 4–12 digit PIN to protect safeMess when opened.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = { ch -> pinDraft = ch.filter { it.isDigit() }.take(12) },
                        label = { Text("PIN (4–12 digits)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.canUseBiometrics) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { pinBioDraft = !pinBioDraft },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Also allow fingerprint / face", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = pinBioDraft, onCheckedChange = { pinBioDraft = it })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onEnableAppLock(pinDraft, pinBioDraft)) {
                            showPinDialog = false
                        }
                    },
                    enabled = pinDraft.length in 4..12
                ) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }
}
