package com.safemess.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.safemess.app.network.GroupInviteItem
import com.safemess.app.network.GroupSummary
import com.safemess.app.network.UserSummary
import com.safemess.app.ui.ChatPreview
import com.safemess.app.ui.SafeMessIcons
import com.safemess.app.ui.SafeMessUiState
import com.safemess.app.ui.components.AvatarCircle
import com.safemess.app.ui.components.DeliveryTickIcon
import com.safemess.app.ui.components.ProfilePhotoViewerDialog
import com.safemess.app.ui.components.formatShortTimestamp
import com.safemess.app.ui.theme.LocalMessengerColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatsScreen(
    state: SafeMessUiState,
    onOpenMenu: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenStudentHub: () -> Unit = {},
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onRetryConnection: () -> Unit,
    onAddByHandle: (String) -> Unit,
    onCopyOwnHandle: () -> Unit,
    onSelectUser: (String) -> Unit,
    onSelectGroup: (Long) -> Unit = {},
    onToggleGroupExpanded: (Long) -> Unit = {},
    onOpenCreateGroup: (Long?, String) -> Unit = { _, _ -> },
    onDeleteGroup: (Long) -> Unit = {},
    onRespondGroupInvite: (Long, Boolean) -> Unit = { _, _ -> },
    onTogglePinChats: (Set<String>) -> Unit = {},
    onHideChatsWithCode: (Set<String>, String) -> Unit = { _, _ -> },
    onUnhideChats: (Set<String>) -> Unit = {},
    onDeleteSelectedChats: (Set<String>) -> Unit = {},
    onInviteUsersToGroup: (Long, Set<String>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var showAddHandleSheet by rememberSaveable { mutableStateOf(false) }
    var selectedPeers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showHideCodeDialog by remember { mutableStateOf(false) }
    var hideCodeDraft by remember { mutableStateOf("") }
    var showAddToGroupDialog by remember { mutableStateOf(false) }
    var pendingDeleteGroupId by remember { mutableStateOf<Long?>(null) }
    var viewingProfilePhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    val listState = rememberLazyListState()
    val fabExpanded by remember {
        derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40 }
    }
    val colors = LocalMessengerColors.current
    val searchFocusRequester = remember { FocusRequester() }

    val visibleUsers = remember(state.users, state.hiddenChats, state.pinnedChats) {
        state.users
            .filter { u -> u.username !in state.hiddenChats }
            .sortedByDescending { it.username in state.pinnedChats }
    }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) searchFocusRequester.requestFocus()
    }

    BackHandler(enabled = selectedPeers.isNotEmpty() || searchExpanded) {
        if (selectedPeers.isNotEmpty()) {
            selectedPeers = emptySet()
        } else {
            searchExpanded = false
            if (state.searchQuery.isNotEmpty()) onSearchChange("")
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Material You + Google Messages / Telegram top search pill bar (or multi-select bar)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                if (selectedPeers.isNotEmpty()) {
                    val allRevealedHidden = selectedPeers.all { it in state.hiddenChats }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .heightIn(min = 50.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp)
                        ) {
                            IconButton(onClick = { selectedPeers = emptySet() }) {
                                Icon(SafeMessIcons.Close, contentDescription = "Cancel selection")
                            }
                            Text(
                                text = "${selectedPeers.size}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    onTogglePinChats(selectedPeers)
                                    selectedPeers = emptySet()
                                }
                            ) {
                                Icon(SafeMessIcons.PushPin, contentDescription = "Pin or unpin")
                            }
                            IconButton(onClick = { showAddToGroupDialog = true }) {
                                Icon(SafeMessIcons.Add, contentDescription = "Add to group")
                            }
                            IconButton(
                                onClick = {
                                    if (allRevealedHidden) {
                                        onUnhideChats(selectedPeers)
                                        selectedPeers = emptySet()
                                    } else if (state.hiddenChatPin.isNotBlank()) {
                                        onHideChatsWithCode(selectedPeers, state.hiddenChatPin)
                                        selectedPeers = emptySet()
                                    } else {
                                        hideCodeDraft = ""
                                        showHideCodeDialog = true
                                    }
                                }
                            ) {
                                Icon(SafeMessIcons.VisibilityOff, contentDescription = if (allRevealedHidden) "Unhide" else "Hide with code")
                            }
                            IconButton(
                                onClick = {
                                    onDeleteSelectedChats(selectedPeers)
                                    selectedPeers = emptySet()
                                }
                            ) {
                                Icon(SafeMessIcons.Delete, contentDescription = "Delete selected chats", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .heightIn(min = 50.dp)
                    ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (searchExpanded) {
                                    searchExpanded = false
                                    if (state.searchQuery.isNotEmpty()) onSearchChange("")
                                } else {
                                    onOpenMenu()
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (searchExpanded) SafeMessIcons.ArrowBack else SafeMessIcons.Menu,
                                contentDescription = if (searchExpanded) "Close search" else "Open navigation menu",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (searchExpanded) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 4.dp)
                            ) {
                                if (state.searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search chats",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = state.searchQuery,
                                    onValueChange = onSearchChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(searchFocusRequester)
                                )
                            }
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchChange("") },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = SafeMessIcons.Close,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable { searchExpanded = true }
                                    .padding(horizontal = 6.dp)
                            ) {
                                Text(
                                    text = "safeMess",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = SafeMessIcons.Search,
                                    contentDescription = "Search chats",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            TextButton(onClick = onOpenStudentHub) {
                                Text("Hub")
                            }
                            IconButton(
                                onClick = { onOpenCreateGroup(null, "") },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = SafeMessIcons.Add,
                                    contentDescription = "Create group",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = SafeMessIcons.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                }
            }

            // Quiet connection strip shown only when backup relay is active or server unreachable > 15s
            AnimatedVisibility(
                visible = state.isFallbackActive || state.showConnectionBanner,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRetryConnection)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.isFallbackActive) {
                                "Backup relay active (Supabase) — waiting for server"
                            } else {
                                "Connecting to server..."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = if (state.isFallbackActive) "Check" else "Retry",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (visibleUsers.isEmpty() && state.groups.isEmpty() && state.groupInvites.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = SafeMessIcons.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Text(
                            text = if (state.searchQuery.isNotBlank()) "No matching chats" else "No conversations yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state.searchQuery.isNotBlank()) {
                                "Try a different name or add a new contact using their @username."
                            } else {
                                "Add a friend by their @username handle or share yours so they can message you."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        val ownHandle = state.myHandle.ifBlank { state.username }
                        if (ownHandle.isNotBlank()) {
                            OutlinedButton(
                                onClick = onCopyOwnHandle,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Icon(
                                    imageVector = SafeMessIcons.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Copy @$ownHandle")
                            }
                        }
                    }
                }
            } else {
                PullToRefreshBox(
                    isRefreshing = state.isBusy && state.users.isNotEmpty(),
                    onRefresh = onRefresh,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (state.groupInvites.isNotEmpty()) {
                            item(key = "invites_hdr") {
                                Text(
                                    text = "GROUP INVITES (${state.groupInvites.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            items(state.groupInvites, key = { "inv_${it.id}" }) { inv ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        AvatarCircle(
                                            username = inv.name,
                                            avatarDataUrl = inv.avatarData,
                                            size = 42.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = inv.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Text(
                                                text = "Invited by @${inv.invitedBy}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                        TextButton(onClick = { onRespondGroupInvite(inv.id, false) }) {
                                            Text("Decline", color = MaterialTheme.colorScheme.error)
                                        }
                                        Button(onClick = { onRespondGroupInvite(inv.id, true) }) {
                                            Text("Accept")
                                        }
                                    }
                                }
                            }
                        }
                        if (state.groups.isNotEmpty()) {
                            item(key = "groups_hdr") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "GROUPS & SUBGROUPS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    TextButton(onClick = { onOpenCreateGroup(null, "") }) {
                                        Text("+ Group")
                                    }
                                }
                            }
                            val flatTree = flattenGroupTree(state.groups, state.expandedGroupIds)
                            items(flatTree, key = { "grp_${it.group.id}" }) { node ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectGroup(node.group.id) }
                                        .padding(
                                            start = (12 + node.depth * 20).dp,
                                            end = 8.dp,
                                            top = 8.dp,
                                            bottom = 8.dp
                                        )
                                ) {
                                    Text(
                                        text = if (node.hasChildren) (if (node.isExpanded) "▾" else "▸") else "•",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clickable(enabled = node.hasChildren) { onToggleGroupExpanded(node.group.id) }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    AvatarCircle(
                                        username = node.group.name,
                                        avatarDataUrl = node.group.avatarData,
                                        size = 38.dp,
                                        modifier = Modifier.clickable {
                                            viewingProfilePhoto = node.group.name to node.group.avatarData
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = node.group.name + if (node.group.postPermission == "admins_only") " 🔒" else "",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${node.group.memberCount} members · ${node.group.myRole}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (node.group.myRole == "owner" || node.group.myRole == "admin") {
                                        TextButton(onClick = { onOpenCreateGroup(node.group.id, node.group.name) }) {
                                            Text("+ Sub")
                                        }
                                    }
                                    if (node.group.myRole == "owner") {
                                        IconButton(onClick = { pendingDeleteGroupId = node.group.id }) {
                                            Icon(
                                                imageVector = SafeMessIcons.Delete,
                                                contentDescription = "Delete group",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        items(visibleUsers, key = { it.username }) { user ->
                            val preview = state.chatPreviews[user.username]
                            val isSelected = user.username in selectedPeers
                            ConversationListRow(
                                user = user,
                                myUsername = state.username,
                                preview = preview,
                                dividerColor = colors.hairlineDivider,
                                isPinned = user.username in state.pinnedChats,
                                isHidden = user.username in state.hiddenChats,
                                isSelected = isSelected,
                                onClick = {
                                    if (selectedPeers.isNotEmpty()) {
                                        selectedPeers = if (isSelected) selectedPeers - user.username else selectedPeers + user.username
                                    } else {
                                        onSelectUser(user.username)
                                    }
                                },
                                onLongClick = {
                                    selectedPeers = if (isSelected) selectedPeers - user.username else selectedPeers + user.username
                                },
                                onAvatarClick = {
                                    val lbl = user.displayName.ifBlank { "@${user.handle.ifBlank { user.username }}" }
                                    viewingProfilePhoto = lbl to user.avatar
                                }
                            )
                        }
                    }
                }
            }
        }

        // Native Material 3 Compose FAB anchored at bottom-end
        ExtendedFloatingActionButton(
            onClick = { showAddHandleSheet = true },
            expanded = fabExpanded,
            icon = {
                Icon(
                    imageVector = SafeMessIcons.PersonAdd,
                    contentDescription = "Start chat"
                )
            },
            text = { Text("Start chat") },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 16.dp)
        )
    }

    if (showHideCodeDialog) {
        AlertDialog(
            onDismissRequest = { showHideCodeDialog = false },
            title = { Text("Hide Chat(s) with Secret Code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Hidden chats disappear from your list and only appear when you type this exact digit code into Search chats.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = hideCodeDraft,
                        onValueChange = { ch -> hideCodeDraft = ch.filter { it.isDigit() }.take(12) },
                        label = { Text("Secret digit code (2–12 digits)") },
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
                        onHideChatsWithCode(selectedPeers, hideCodeDraft)
                        showHideCodeDialog = false
                        selectedPeers = emptySet()
                    },
                    enabled = hideCodeDraft.length >= 2
                ) {
                    Text("Hide")
                }
            },
            dismissButton = {
                TextButton(onClick = { showHideCodeDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddToGroupDialog) {
        val adminGroups = state.groups.filter { it.myRole == "owner" || it.myRole == "admin" }
        AlertDialog(
            onDismissRequest = { showAddToGroupDialog = false },
            title = { Text("Invite Selected to Group") },
            text = {
                if (adminGroups.isEmpty()) {
                    Text("You need to be Owner or Admin of a group first.")
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        adminGroups.forEach { g ->
                            OutlinedButton(
                                onClick = {
                                    onInviteUsersToGroup(g.id, selectedPeers)
                                    showAddToGroupDialog = false
                                    selectedPeers = emptySet()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(g.name)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAddToGroupDialog = false }) { Text("Close") }
            }
        )
    }

    if (pendingDeleteGroupId != null) {
        val gId = pendingDeleteGroupId!!
        AlertDialog(
            onDismissRequest = { pendingDeleteGroupId = null },
            title = { Text("Delete Group?") },
            text = { Text("This deletes the group and any nested subgroups for all members.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteGroup(gId)
                        pendingDeleteGroupId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteGroupId = null }) { Text("Cancel") }
            }
        )
    }

    viewingProfilePhoto?.let { (title, avatarData) ->
        ProfilePhotoViewerDialog(
            title = title,
            avatarDataUrl = avatarData,
            onDismiss = { viewingProfilePhoto = null }
        )
    }

    if (showAddHandleSheet) {
        AddByHandleBottomSheet(
            myHandle = state.myHandle.ifBlank { state.username },
            onCopyOwnHandle = onCopyOwnHandle,
            onAddHandle = { handle ->
                onAddByHandle(handle)
                showAddHandleSheet = false
            },
            onDismiss = { showAddHandleSheet = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationListRow(
    user: UserSummary,
    myUsername: String,
    preview: ChatPreview?,
    dividerColor: androidx.compose.ui.graphics.Color,
    isPinned: Boolean = false,
    isHidden: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onAvatarClick: () -> Unit = {}
) {
    val colors = LocalMessengerColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else Color.Transparent
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 74.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarCircle(
                username = user.username,
                avatarDataUrl = user.avatar,
                size = 50.dp,
                showOnlineDot = user.online,
                onlineDotCutoutColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.clickable(onClick = onAvatarClick)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val handleLabel = user.handle.ifBlank { user.username }
                    val prefix = buildString {
                        if (isPinned) append("📌 ")
                        if (isHidden) append("🔒 ")
                    }
                    Text(
                        text = prefix + if (user.displayName.isNotBlank()) "${user.displayName} (@$handleLabel)" else "@$handleLabel",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (preview != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            if (preview.lastSender == myUsername) {
                                DeliveryTickIcon(
                                    deliveredAt = preview.deliveredAt,
                                    seenAt = preview.seenAt,
                                    tintDefault = MaterialTheme.colorScheme.onSurfaceVariant,
                                    tintSeen = colors.readTick,
                                    size = 15.dp
                                )
                            }
                            Text(
                                text = formatShortTimestamp(preview.lastTime),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (user.online) {
                        Text(
                            text = "online",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onlineText
                        )
                    }
                }

                val previewLine = when {
                    preview == null -> if (user.online) "Online now · Tap to message" else "End-to-end encrypted"
                    preview.lastSender == myUsername -> "You: ${preview.lastText}"
                    else -> preview.lastText
                }

                Text(
                    text = previewLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Telegram-style inset hairline aligned to contact text start (16 + 50 + 14 = 80dp)
        HorizontalDivider(
            thickness = 0.5.dp,
            color = dividerColor,
            modifier = Modifier.padding(start = 80.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddByHandleBottomSheet(
    myHandle: String,
    onCopyOwnHandle: () -> Unit,
    onAddHandle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var handleDraft by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Start a chat",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Enter your friend's @username handle to connect privately without a phone number.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = handleDraft,
                onValueChange = { handleDraft = it },
                label = { Text("@username (e.g. @vaibhavvermaseth)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = { if (handleDraft.isNotBlank()) onAddHandle(handleDraft) }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )

            Button(
                onClick = { if (handleDraft.isNotBlank()) onAddHandle(handleDraft) },
                enabled = handleDraft.isNotBlank(),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Open encrypted chat")
            }

            if (myHandle.isNotBlank()) {
                HorizontalDivider(
                    color = LocalMessengerColors.current.hairlineDivider,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onCopyOwnHandle() }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Your @username",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "@$myHandle",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = SafeMessIcons.ContentCopy,
                        contentDescription = "Copy @username",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private data class GroupTreeNode(
    val group: GroupSummary,
    val depth: Int,
    val hasChildren: Boolean,
    val isExpanded: Boolean
)

private fun flattenGroupTree(groups: List<GroupSummary>, expandedIds: Set<Long>): List<GroupTreeNode> {
    val idSet = groups.map { it.id }.toSet()
    val byParent = groups.groupBy { g ->
        val pid = g.parentGroupId
        if (pid != null && pid in idSet) pid else 0L
    }
    val out = mutableListOf<GroupTreeNode>()
    fun walk(parentId: Long, depth: Int) {
        for (g in byParent[parentId].orEmpty()) {
            val kids = byParent[g.id].orEmpty()
            val expanded = g.id in expandedIds
            out.add(GroupTreeNode(g, depth, kids.isNotEmpty(), expanded))
            if (kids.isNotEmpty() && expanded) {
                walk(g.id, depth + 1)
            }
        }
    }
    walk(0L, 0)
    return out
}
