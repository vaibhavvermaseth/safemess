package com.safemess.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.safemess.app.network.AuthResult
import com.safemess.app.network.GoogleAuthOutcome
import com.safemess.app.ui.SafeMessIcons
import com.safemess.app.ui.components.AvatarCircle
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    serverUrl: String,
    isBusy: Boolean,
    pendingGoogleSignup: GoogleAuthOutcome.SignupRequired?,
    pendingGoogleKeyUnlock: AuthResult?,
    onUpdateServerUrl: (String) -> Unit,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String) -> Unit,
    pendingSignupAvatar: String? = null,
    onPickSignupAvatar: () -> Unit = {},
    googleSignInEnabled: suspend (String) -> Boolean,
    onGoogleSignIn: () -> Unit,
    onCompleteGoogleSignup: (String, String) -> Unit,
    onUnlockGoogleKeys: (String) -> Unit,
    onDismissGoogleFlow: () -> Unit,
    modifier: Modifier = Modifier,
    onCheckUsername: suspend (String) -> Pair<Boolean, String?> = { true to null }
) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var isCreateMode by rememberSaveable { mutableStateOf(false) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var showServerDialog by rememberSaveable { mutableStateOf(false) }
    var showGoogleSignIn by remember { mutableStateOf(false) }
    var usernameHint by remember { mutableStateOf<Pair<Boolean, String?>?>(null) }
    LaunchedEffect(serverUrl) {
        showGoogleSignIn = false
        showGoogleSignIn = googleSignInEnabled(serverUrl)
    }
    LaunchedEffect(isCreateMode, username, serverUrl) {
        if (!isCreateMode) {
            usernameHint = null
            return@LaunchedEffect
        }
        val cleaned = username.trim().removePrefix("@").lowercase()
        if (cleaned.isEmpty()) {
            usernameHint = null
            return@LaunchedEffect
        }
        delay(350)
        usernameHint = onCheckUsername(cleaned)
    }
    val focusManager = LocalFocusManager.current

    val submit = {
        if (!isBusy) {
            if (isCreateMode) onRegister(username, password)
            else onLogin(username, password)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = SafeMessIcons.Lock,
                        contentDescription = "safeMess",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "safeMess",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isCreateMode) {
                        "Create your encrypted identity and private key backup"
                    } else {
                        "Private end-to-end encrypted messaging"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isCreateMode,
                    onClick = { isCreateMode = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Text("Sign in")
                }
                SegmentedButton(
                    selected = isCreateMode,
                    onClick = { isCreateMode = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Text("Create account")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isCreateMode) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onPickSignupAvatar)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            if (!pendingSignupAvatar.isNullOrBlank()) {
                                AvatarCircle(
                                    username = username.ifBlank { "U" },
                                    avatarDataUrl = pendingSignupAvatar,
                                    size = 46.dp
                                )
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = SafeMessIcons.Image,
                                            contentDescription = "Add profile picture",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (pendingSignupAvatar.isNullOrBlank()) "Set profile picture (optional)" else "Profile photo ready",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap to choose, crop, rotate & adjust",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("@username (3-30 chars: a-z, 0-9, ., _)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    supportingText = if (isCreateMode && usernameHint != null) {
                        {
                            val (ok, reason) = usernameHint!!
                            val cleaned = username.trim().removePrefix("@").lowercase()
                            Text(
                                text = if (ok) "@$cleaned is available" else (reason ?: "Username unavailable"),
                                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Next,
                        keyboardType = KeyboardType.Text
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (min 8 characters)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) SafeMessIcons.VisibilityOff else SafeMessIcons.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password"
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Done,
                        keyboardType = KeyboardType.Password
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = submit,
                enabled = !isBusy,
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(if (isCreateMode) "Generating keys..." else "Unlocking keys...")
                } else {
                    Text(
                        text = if (isCreateMode) "Create account" else "Sign in",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (showGoogleSignIn) {
                TextButton(onClick = onGoogleSignIn, enabled = !isBusy) {
                    Text(if (isCreateMode) "Sign up with Google" else "Continue with Google")
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(
                        text = if (showAdvanced) "Hide advanced settings" else "Advanced",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showAdvanced) {
                    TextButton(onClick = { showServerDialog = true }) {
                        Icon(
                            imageVector = SafeMessIcons.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Self-hosted server URL",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }

    if (pendingGoogleSignup != null) {
        var newUsername by remember(pendingGoogleSignup.ticket) {
            mutableStateOf(pendingGoogleSignup.suggestedUsername)
        }
        var backupPassword by remember(pendingGoogleSignup.ticket) { mutableStateOf("") }
        var googleUsernameHint by remember(pendingGoogleSignup.ticket) { mutableStateOf<Pair<Boolean, String?>?>(null) }
        LaunchedEffect(newUsername, serverUrl) {
            val cleaned = newUsername.trim().removePrefix("@").lowercase()
            if (cleaned.isEmpty()) {
                googleUsernameHint = null
                return@LaunchedEffect
            }
            delay(350)
            googleUsernameHint = onCheckUsername(cleaned)
        }
        AlertDialog(
            onDismissRequest = { if (!isBusy) onDismissGoogleFlow() },
            title = { Text("Complete Google sign-up") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose a SafeMess username and an encryption backup password for your E2EE keys.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newUsername,
                        onValueChange = { newUsername = it },
                        singleLine = true,
                        label = { Text("@username") },
                        supportingText = googleUsernameHint?.let { (ok, reason) ->
                            {
                                val cleaned = newUsername.trim().removePrefix("@").lowercase()
                                Text(
                                    text = if (ok) "@$cleaned is available" else (reason ?: "Username unavailable"),
                                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = backupPassword,
                        onValueChange = { backupPassword = it },
                        singleLine = true,
                        label = { Text("Backup password (min 8 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onCompleteGoogleSignup(newUsername, backupPassword) },
                    enabled = !isBusy && newUsername.isNotBlank() && backupPassword.length >= 8
                ) {
                    Text(if (isBusy) "Creating..." else "Create account")
                }
            },
            dismissButton = {
                if (!isBusy) {
                    TextButton(onClick = onDismissGoogleFlow) { Text("Cancel") }
                }
            }
        )
    }

    if (pendingGoogleKeyUnlock != null) {
        var unlockPassword by remember(pendingGoogleKeyUnlock.username) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isBusy) onDismissGoogleFlow() },
            title = { Text("Unlock encrypted keys") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Signed in via Google as @${pendingGoogleKeyUnlock.username}. Enter your SafeMess encryption backup password to unlock your chats on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = unlockPassword,
                        onValueChange = { unlockPassword = it },
                        singleLine = true,
                        label = { Text("Backup password") },
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onUnlockGoogleKeys(unlockPassword) },
                    enabled = !isBusy && unlockPassword.length >= 8
                ) {
                    Text(if (isBusy) "Unlocking..." else "Unlock")
                }
            },
            dismissButton = {
                if (!isBusy) {
                    TextButton(onClick = onDismissGoogleFlow) { Text("Cancel") }
                }
            }
        )
    }

    if (showServerDialog) {
        var urlDraft by remember(serverUrl) { mutableStateOf(serverUrl) }
        AlertDialog(
            onDismissRequest = { showServerDialog = false },
            title = { Text("Server endpoint") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter the HTTPS URL of your self-hosted safeMess backend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        singleLine = true,
                        label = { Text("Server URL") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateServerUrl(urlDraft)
                        showServerDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showServerDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
