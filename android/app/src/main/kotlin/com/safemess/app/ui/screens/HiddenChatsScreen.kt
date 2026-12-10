package com.safemess.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.safemess.app.network.UserSummary
import com.safemess.app.ui.SafeMessIcons
import com.safemess.app.ui.SafeMessUiState
import com.safemess.app.ui.components.AvatarCircle
import com.safemess.app.ui.components.ProfilePhotoViewerDialog
import com.safemess.app.ui.theme.LocalMessengerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenChatsScreen(
    state: SafeMessUiState,
    hiddenUserList: List<UserSummary>,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onUnhideChat: (String) -> Unit,
    onChangePin: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val colors = LocalMessengerColors.current
    var showChangePinDialog by remember { mutableStateOf(false) }
    var newPinDraft by remember { mutableStateOf("") }
    var viewingProfilePhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🔒 Hidden Chats") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(SafeMessIcons.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            newPinDraft = state.hiddenChatPin
                            showChangePinDialog = true
                        }
                    ) {
                        Text("Change PIN")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        if (hiddenUserList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = SafeMessIcons.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text("No hidden chats", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Long-press any chat on the Chats screen and tap Hide to move it into this PIN-protected vault.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
            ) {
                items(hiddenUserList, key = { it.username }) { user ->
                    val preview = state.chatPreviews[user.username]
                    val handleLabel = user.handle.ifBlank { user.username }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChat(user.username) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        AvatarCircle(
                            username = user.username,
                            avatarDataUrl = user.avatar,
                            size = 48.dp,
                            showOnlineDot = user.online,
                            onlineDotCutoutColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.clickable {
                                val lbl = user.displayName.ifBlank { "@${user.handle.ifBlank { user.username }}" }
                                viewingProfilePhoto = lbl to user.avatar
                            }
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (user.displayName.isNotBlank()) "${user.displayName} (@$handleLabel)" else "@$handleLabel",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = preview?.lastText ?: "Tap to open encrypted chat",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { onUnhideChat(user.username) }) {
                            Text("Unhide")
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colors.hairlineDivider,
                        modifier = Modifier.padding(start = 78.dp)
                    )
                }
            }
        }
    }

    viewingProfilePhoto?.let { (title, avatarData) ->
        ProfilePhotoViewerDialog(
            title = title,
            avatarDataUrl = avatarData,
            onDismiss = { viewingProfilePhoto = null }
        )
    }

    if (showChangePinDialog) {
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text("Change Hidden Chats PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Use a single numeric PIN (2–12 digits) to open this Hidden Chats vault from Search.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = newPinDraft,
                        onValueChange = { ch -> newPinDraft = ch.filter { it.isDigit() }.take(12) },
                        label = { Text("New PIN") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onChangePin(newPinDraft)
                        showChangePinDialog = false
                    },
                    enabled = newPinDraft.length >= 2
                ) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text("Cancel") }
            }
        )
    }
}
