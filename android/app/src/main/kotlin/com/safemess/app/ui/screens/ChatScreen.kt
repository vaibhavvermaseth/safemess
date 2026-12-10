package com.safemess.app.ui.screens

import android.content.ClipData
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safemess.app.ui.ChatBubble
import com.safemess.app.ui.SafeMessIcons
import com.safemess.app.ui.SafeMessUiState
import com.safemess.app.ui.ScheduledBubble
import com.safemess.app.ui.components.AvatarCircle
import com.safemess.app.ui.components.BubbleContent
import com.safemess.app.ui.components.ProfilePhotoViewerDialog
import com.safemess.app.ui.components.ImageBitmapCache
import com.safemess.app.ui.components.MediaViewerDialog
import com.safemess.app.ui.components.PeerSecuritySheet
import com.safemess.app.ui.components.SheetActionItem
import com.safemess.app.ui.components.formatDateGroupLabel
import com.safemess.app.ui.components.formatShortTimestamp
import com.safemess.app.ui.theme.LocalMessengerColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    state: SafeMessUiState,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onSendAttachment: (Uri) -> Unit,
    onSaveAttachment: (ChatBubble) -> Unit,
    onStartEdit: (Long) -> Unit,
    onCancelEdit: () -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onDeleteMessages: (List<ChatBubble>) -> Unit = {},
    onToggleReaction: (Long, String) -> Unit,
    onTogglePin: (Long) -> Unit,
    onStartReply: (ChatBubble) -> Unit,
    onCancelReply: () -> Unit,
    onInspectInfo: (ChatBubble) -> Unit,
    onThreadSearchChange: (String) -> Unit,
    onTypingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onDisappearTimerChange: (Int) -> Unit = {},
    onScheduleMessage: (String, Long) -> Unit = { _, _ -> },
    onCancelScheduledMessage: (Long) -> Unit = {},
    onOpenGroupManage: () -> Unit = {},
    onWillOpenPicker: () -> Unit = {},
    onBlockUser: () -> Unit = {},
    onReportUser: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onConvertMessage: (ChatBubble, String) -> Unit = { _, _ -> }
) {
    val colors = LocalMessengerColors.current
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var draft by rememberSaveable(state.peerUsername) { mutableStateOf("") }
    var wasEditing by remember(state.peerUsername) { mutableStateOf(false) }
    var searchOpen by rememberSaveable(state.peerUsername) { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var sheetMessage by remember { mutableStateOf<ChatBubble?>(null) }
    var viewingMediaKey by remember { mutableStateOf<String?>(null) }
    var viewingProfilePhoto by remember { mutableStateOf<Pair<String, String>?>(null) }
    var selectedKeys by remember(state.peerUsername) { mutableStateOf(setOf<String>()) }
    var didInitialScroll by remember(state.peerUsername) { mutableStateOf(false) }
    val initialMessageKeys = remember(state.peerUsername) { state.messages.map { it.localKey }.toSet() }

    LaunchedEffect(state.editingMessageId) {
        val editingNow = state.editingMessageId != null
        if (wasEditing && !editingNow) {
            draft = ""
        }
        wasEditing = editingNow
    }

    BackHandler(enabled = selectedKeys.isNotEmpty()) {
        selectedKeys = emptySet()
    }
    BackHandler(enabled = searchOpen && selectedKeys.isEmpty()) {
        searchOpen = false
        if (state.threadSearchQuery.isNotEmpty()) onThreadSearchChange("")
    }

    val listState = rememberLazyListState()
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onSendAttachment(uri)
    }

    val displayedMessages = remember(state.messages, state.threadSearchQuery) {
        val q = state.threadSearchQuery.trim()
        if (q.isEmpty()) state.messages
        else state.messages.filter {
            it.text.contains(q, ignoreCase = true) ||
                (it.fileName?.contains(q, ignoreCase = true) == true)
        }
    }

    val selectedMessages = remember(displayedMessages, selectedKeys) {
        displayedMessages.filter { it.localKey in selectedKeys }
    }
    val inSelectionMode = selectedKeys.isNotEmpty()
    val selectableMessages = remember(displayedMessages) {
        displayedMessages.filterNot { it.isDecryptionError }
    }
    val mediaGallery = remember(displayedMessages) {
        displayedMessages.filter { (it.mediaKind == "image" || it.mediaKind == "video") && it.mediaBase64 != null }
    }

    val peerOnline = remember(state.users, state.peerUsername) {
        state.users.firstOrNull { it.username == state.peerUsername }?.online == true
    }

    val showScrollDownButton by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            displayedMessages.size > 6 && lastVisible < displayedMessages.size - 2
        }
    }

    LaunchedEffect(displayedMessages.size) {
        if (displayedMessages.isNotEmpty()) {
            if (!didInitialScroll) {
                listState.scrollToItem(displayedMessages.size - 1)
                didInitialScroll = true
            } else {
                listState.animateScrollToItem(displayedMessages.size - 1)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.chatCanvas)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .imePadding()
    ) {
        // Native Material 3 Top App Bar (or Contextual Multi-Select Bar)
        Surface(
            color = if (inSelectionMode) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                AnimatedContent(
                    targetState = inSelectionMode,
                    transitionSpec = {
                        (fadeIn(tween(180)) + expandVertically()) togetherWith (fadeOut(tween(140)) + shrinkVertically())
                    },
                    label = "topBarMode"
                ) { selecting ->
                    if (selecting) {
                        val onlyMsg = if (selectedMessages.size == 1) selectedMessages.first() else null
                        val allSelected = selectableMessages.isNotEmpty() && selectedKeys.size >= selectableMessages.size
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { selectedKeys = emptySet() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = SafeMessIcons.Close,
                                    contentDescription = "Cancel selection",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Text(
                                text = "${selectedMessages.size} selected",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    selectedKeys = if (allSelected) emptySet()
                                    else selectableMessages.map { it.localKey }.toSet()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = SafeMessIcons.SelectAll,
                                    contentDescription = if (allSelected) "Clear all" else "Select all",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            if (onlyMsg != null) {
                                IconButton(
                                    onClick = {
                                        onInspectInfo(onlyMsg)
                                        selectedKeys = emptySet()
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = SafeMessIcons.Info,
                                        contentDescription = "Message info",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (onlyMsg.sender == state.username && onlyMsg.id > 0L && onlyMsg.mediaKind == null) {
                                    IconButton(
                                        onClick = {
                                            draft = onlyMsg.text
                                            onStartEdit(onlyMsg.id)
                                            selectedKeys = emptySet()
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = SafeMessIcons.Edit,
                                            contentDescription = "Edit message",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (selectedMessages.isNotEmpty()) {
                                        onDeleteMessages(selectedMessages)
                                    }
                                    selectedKeys = emptySet()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = SafeMessIcons.Delete,
                                    contentDescription = "Delete selected messages",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = SafeMessIcons.ArrowBack,
                                    contentDescription = "Back to chats",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showSecuritySheet = true }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                AvatarCircle(
                                    username = state.peerUsername,
                                    avatarDataUrl = state.peerAvatar,
                                    size = 40.dp,
                                    showOnlineDot = peerOnline,
                                    onlineDotCutoutColor = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.clickable {
                                        viewingProfilePhoto = state.peerUsername to state.peerAvatar
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = state.peerUsername,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val disappearLabel = when (state.disappearTimerSecs) {
                                        60 -> " · ⏱ 1m"
                                        3600 -> " · ⏱ 1h"
                                        86400 -> " · ⏱ 24h"
                                        604800 -> " · ⏱ 7d"
                                        else -> ""
                                    }
                                    Text(
                                        text = when {
                                            state.peerTyping -> "typing..."
                                            peerOnline -> "online · E2EE$disappearLabel"
                                            else -> "End-to-end encrypted$disappearLabel"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            state.peerTyping -> MaterialTheme.colorScheme.primary
                                            peerOnline -> colors.onlineText
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    searchOpen = !searchOpen
                                    if (!searchOpen) onThreadSearchChange("")
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (searchOpen) SafeMessIcons.Close else SafeMessIcons.Search,
                                    contentDescription = "Search messages",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (state.activeGroup != null) onOpenGroupManage()
                                    else showSecuritySheet = true
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = SafeMessIcons.Lock,
                                    contentDescription = "Encryption info",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = searchOpen,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp)
                            .heightIn(min = 48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp)
                        ) {
                            Icon(
                                imageVector = SafeMessIcons.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (state.threadSearchQuery.isEmpty()) {
                                    Text(
                                        text = "Search in chat...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = state.threadSearchQuery,
                                    onValueChange = onThreadSearchChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (state.threadSearchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onThreadSearchChange("") },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = SafeMessIcons.Close,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Discord-style Group Banner Header
                state.activeGroup?.let { grp ->
                    val bannerBmp = remember(grp.bannerData) {
                        if (grp.bannerData.isNotBlank()) ImageBitmapCache.decodeAvatar(grp.bannerData) ?: ImageBitmapCache.decodeMessageImage(grp.bannerData) else null
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                            .background(Color(0xFF162436))
                            .clickable(onClick = onOpenGroupManage)
                    ) {
                        if (bannerBmp != null) {
                            Image(
                                bitmap = bannerBmp,
                                contentDescription = "${grp.name} banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0x330A121D), Color(0xCC0A121D))
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${grp.name} · ${grp.myRole.uppercase()}${if (grp.postPermission == "admins_only") " · Admins Only" else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (grp.description.isNotBlank()) {
                                        Text(
                                            text = grp.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                TextButton(onClick = onOpenGroupManage) {
                                    Text("Manage", color = Color.White)
                                }
                            }
                        }
                    }
                }

                // Slim Telegram-style pinned message bar
                val pinnedMsgs = remember(state.messages) { state.messages.filter { it.pinned } }
                AnimatedVisibility(visible = pinnedMsgs.isNotEmpty()) {
                    val latestPin = pinnedMsgs.lastOrNull()
                    if (latestPin != null) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val targetIdx = displayedMessages.indexOfFirst { it.id == latestPin.id }
                                    if (targetIdx >= 0) {
                                        scope.launch { listState.animateScrollToItem(targetIdx) }
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Icon(
                                imageVector = SafeMessIcons.PushPin,
                                contentDescription = "Pinned",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (pinnedMsgs.size > 1) "Pinned messages (${pinnedMsgs.size})" else "Pinned message",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = when (latestPin.mediaKind) {
                                        "image" -> "Photo"
                                        "video" -> latestPin.fileName ?: "Video"
                                        else -> latestPin.text.ifBlank { latestPin.fileName ?: "File" }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)

        // Thread Messages Area + Scroll-to-Bottom Button
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(displayedMessages, key = { _, msg -> msg.localKey }) { idx, msg ->
                    val isMine = msg.sender == state.username
                    val prevMsg = if (idx > 0) displayedMessages[idx - 1] else null
                    val nextMsg = if (idx < displayedMessages.lastIndex) displayedMessages[idx + 1] else null

                    val prevDate = prevMsg?.let { formatDateGroupLabel(it.timestamp) }
                    val curDate = formatDateGroupLabel(msg.timestamp)
                    val dateChanged = prevDate != curDate

                    val isFirstInGroup = dateChanged || prevMsg?.sender != msg.sender || msg.replyToId != null
                    val isLastInGroup = nextMsg == null ||
                        nextMsg.sender != msg.sender ||
                        nextMsg.replyToId != null ||
                        formatDateGroupLabel(nextMsg.timestamp) != curDate

                    val quotedTarget = remember(msg.replyToId, state.messages) {
                        msg.replyToId?.let { rid -> state.messages.find { it.id == rid } }
                    }

                    if (dateChanged && curDate != "Messages") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.datePillBg
                            ) {
                                Text(
                                    text = curDate,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.datePillText,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    val bubbleShape = if (isMine) {
                        RoundedCornerShape(
                            topStart = 18.dp,
                            bottomStart = 18.dp,
                            topEnd = if (isFirstInGroup) 18.dp else 5.dp,
                            bottomEnd = if (isLastInGroup) 4.dp else 5.dp
                        )
                    } else {
                        RoundedCornerShape(
                            topEnd = 18.dp,
                            bottomEnd = 18.dp,
                            topStart = if (isFirstInGroup) 18.dp else 5.dp,
                            bottomStart = if (isLastInGroup) 4.dp else 5.dp
                        )
                    }

                    val bubbleBg = if (isMine) colors.outgoingBubble else colors.incomingBubble
                    val bubbleFg = if (isMine) colors.onOutgoingBubble else colors.onIncomingBubble
                    val metaFg = if (isMine) colors.outgoingMeta else colors.incomingMeta
                    val isSelected = msg.localKey in selectedKeys
                    val toggleMsgSelection = {
                        selectedKeys = if (isSelected) selectedKeys - msg.localKey else selectedKeys + msg.localKey
                    }

                    val rowHighlight by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                        animationSpec = tween(180),
                        label = "rowSelectTint"
                    )
                    val selectScale by animateFloatAsState(
                        targetValue = if (isSelected) 0.97f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "bubbleSelectScale"
                    )
                    val shouldPopIn = remember(msg.localKey) { msg.localKey !in initialMessageKeys }
                    val enterProgress = remember(msg.localKey) { Animatable(if (shouldPopIn) 0f else 1f) }
                    LaunchedEffect(msg.localKey) {
                        if (shouldPopIn && enterProgress.value < 1f) {
                            enterProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(220),
                                placementSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
                                fadeOutSpec = tween(160)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(rowHighlight)
                            .then(
                                if (inSelectionMode && !msg.isDecryptionError) {
                                    Modifier.clickable { toggleMsgSelection() }
                                } else Modifier
                            )
                            .graphicsLayer {
                                val p = enterProgress.value
                                alpha = p
                                translationY = (1f - p) * 18f
                                val s = (0.94f + 0.06f * p) * selectScale
                                scaleX = s
                                scaleY = s
                            }
                            .padding(
                                top = if (isFirstInGroup) 7.dp else 2.dp,
                                bottom = if (isLastInGroup) 3.dp else 1.dp
                            )
                    ) {
                        AnimatedVisibility(
                            visible = inSelectionMode && !msg.isDecryptionError,
                            enter = expandHorizontally() + fadeIn(tween(160)) + scaleIn(initialScale = 0.6f),
                            exit = shrinkHorizontally() + fadeOut(tween(120)) + scaleOut(targetScale = 0.6f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(start = 4.dp, end = 8.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                                    )
                                    .border(
                                        width = 2.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = SafeMessIcons.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.activeGroup != null && !isMine && isFirstInGroup) {
                                Text(
                                    text = "@${msg.sender}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
                                )
                            }
                            Surface(
                                shape = bubbleShape,
                                color = bubbleBg,
                                tonalElevation = if (isMine) 0.dp else 1.dp,
                                shadowElevation = 0.5.dp,
                                modifier = Modifier
                                    .widthIn(max = 312.dp)
                                    .clip(bubbleShape)
                                    .combinedClickable(
                                        onClick = {
                                            if (inSelectionMode && !msg.isDecryptionError) {
                                                toggleMsgSelection()
                                            } else if (msg.mediaKind == "image" || msg.mediaKind == "video") {
                                                viewingMediaKey = msg.localKey
                                            } else if (msg.mediaKind == "file") {
                                                onSaveAttachment(msg)
                                            }
                                        },
                                        onLongClick = {
                                            if (!msg.isDecryptionError) {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                if (inSelectionMode) {
                                                    toggleMsgSelection()
                                                } else {
                                                    sheetMessage = msg
                                                }
                                            }
                                        }
                                    )
                            ) {
                                BubbleContent(
                                    msg = msg,
                                    isMine = isMine,
                                    myUsername = state.username,
                                    quotedTarget = quotedTarget,
                                    bubbleFg = bubbleFg,
                                    metaFg = metaFg,
                                    onOpenMedia = {
                                        if (inSelectionMode && !msg.isDecryptionError) {
                                            toggleMsgSelection()
                                        } else {
                                            viewingMediaKey = msg.localKey
                                        }
                                    },
                                    onSaveAttachment = {
                                        if (inSelectionMode && !msg.isDecryptionError) {
                                            toggleMsgSelection()
                                        } else {
                                            onSaveAttachment(msg)
                                        }
                                    }
                                )
                            }

                        // Spring-animated reaction pills tucked right below the bubble
                        if (msg.reactions.isNotEmpty() && msg.id > 0L) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(
                                    top = 4.dp,
                                    start = if (isMine) 0.dp else 4.dp,
                                    end = if (isMine) 4.dp else 0.dp
                                )
                            ) {
                                msg.reactions.forEach { (emoji, users) ->
                                    if (users.isNotEmpty()) {
                                        val active = state.username in users
                                        val scale by animateFloatAsState(
                                            targetValue = if (active) 1.05f else 1f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                            label = "reactionSpring"
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (active) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .graphicsLayer(scaleX = scale, scaleY = scale)
                                                .clip(CircleShape)
                                                .clickable { onToggleReaction(msg.id, emoji) }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            ) {
                                                Text(text = emoji, fontSize = 13.sp)
                                                Text(
                                                    text = users.size.toString(),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (active) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }

            // Floating scroll-to-bottom button (Telegram style)
            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollDownButton,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        if (displayedMessages.isNotEmpty()) {
                            scope.launch { listState.animateScrollToItem(displayedMessages.size - 1) }
                        }
                    },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Icon(
                        imageVector = SafeMessIcons.KeyboardArrowDown,
                        contentDescription = "Scroll to latest"
                    )
                }
            }
        }

        // Reply / Edit contextual strip above composer
        val replyTarget = state.replyingToBubble
        val isEditing = state.editingMessageId != null
        AnimatedVisibility(
            visible = replyTarget != null || isEditing,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.hairlineDivider)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (isEditing) SafeMessIcons.Edit else SafeMessIcons.Reply,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isEditing -> "Edit message"
                                    replyTarget != null -> {
                                        val who = if (replyTarget.sender == state.username) "yourself" else replyTarget.sender
                                        "Reply to $who"
                                    }
                                    else -> ""
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = when {
                                    isEditing -> draft
                                    replyTarget != null -> replyTarget.text.ifBlank { replyTarget.fileName ?: "Photo" }
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                if (isEditing) {
                                    draft = ""
                                    onCancelEdit()
                                } else {
                                    onCancelReply()
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = SafeMessIcons.Close,
                                contentDescription = "Cancel",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        val canPost = state.activeGroup == null ||
            state.activeGroup.postPermission != "admins_only" ||
            state.activeGroup.myRole in listOf("owner", "admin")

        // Docked Native Multi-line Composer Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = {
                        onWillOpenPicker()
                        docPicker.launch(arrayOf("*/*"))
                    },
                    enabled = canPost,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = SafeMessIcons.AttachFile,
                        contentDescription = "Attach photo or file",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp, max = 140.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                    ) {
                        if (draft.isEmpty()) {
                            Text(
                                text = if (canPost) "Message" else "Only Owners & Admins can message here",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = {
                                if (canPost) {
                                    draft = it
                                    onTypingChange(it.isNotBlank())
                                }
                            },
                            enabled = canPost,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                val hasDraft = draft.isNotBlank()
                if (hasDraft && !isEditing) {
                    IconButton(
                        onClick = { showScheduleDialog = true },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = SafeMessIcons.Schedule,
                            contentDescription = "Schedule message",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                val sendScale by animateFloatAsState(
                    targetValue = if (hasDraft) 1f else 0.92f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "sendBtnScale"
                )
                IconButton(
                    onClick = {
                        if (hasDraft) {
                            onTypingChange(false)
                            onSend(draft)
                            draft = ""
                        }
                    },
                    enabled = hasDraft,
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer(scaleX = sendScale, scaleY = sendScale)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasDraft) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                    ) {
                        Icon(
                            imageVector = if (isEditing) SafeMessIcons.Check else SafeMessIcons.Send,
                            contentDescription = if (isEditing) "Save edit" else "Send message",
                            tint = if (hasDraft) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showSecuritySheet) {
        PeerSecuritySheet(
            peerUsername = state.peerUsername,
            peerAvatar = state.peerAvatar,
            myFingerprint = state.myFingerprint,
            peerFingerprint = state.peerFingerprint,
            isOnline = peerOnline,
            disappearTimerSecs = state.disappearTimerSecs,
            onDisappearTimerChange = onDisappearTimerChange,
            scheduledMessages = state.scheduledMessages,
            onCancelScheduledMessage = onCancelScheduledMessage,
            onSearchInChat = { searchOpen = true },
            onBlockUser = onBlockUser,
            onReportUser = onReportUser,
            onDismiss = { showSecuritySheet = false }
        )
    }

    viewingProfilePhoto?.let { (title, avatarData) ->
        ProfilePhotoViewerDialog(
            title = title,
            avatarDataUrl = avatarData,
            onDismiss = { viewingProfilePhoto = null }
        )
    }

    if (showScheduleDialog) {
        ScheduleMessageDialog(
            onDismiss = { showScheduleDialog = false },
            onConfirm = { millis ->
                onTypingChange(false)
                onScheduleMessage(draft, millis)
                draft = ""
                showScheduleDialog = false
            }
        )
    }

    viewingMediaKey?.let { key ->
        MediaViewerDialog(
            mediaBubbles = mediaGallery,
            initialKey = key,
            myUsername = state.username,
            onSave = onSaveAttachment,
            onDismiss = { viewingMediaKey = null }
        )
    }

    // Native Material 3 ModalBottomSheet with Emoji Reaction Bar + Icon Action Menu
    sheetMessage?.let { msg ->
        val isMine = msg.sender == state.username
        ModalBottomSheet(
            onDismissRequest = { sheetMessage = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                // Quick reaction strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("👍", "❤️", "😂", "😮", "🙏", "🔥").forEach { emoji ->
                        val active = state.username in (msg.reactions[emoji] ?: emptyList())
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (msg.id > 0L) onToggleReaction(msg.id, emoji)
                                    sheetMessage = null
                                }
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (active) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, fontSize = 21.sp)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = colors.hairlineDivider,
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                SheetActionItem(
                    icon = SafeMessIcons.SelectAll,
                    label = "Select messages",
                    onClick = {
                        selectedKeys = setOf(msg.localKey)
                        sheetMessage = null
                    }
                )
                Text(
                    text = "Convert message into…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            onConvertMessage(msg, "reminder")
                            sheetMessage = null
                        },
                        label = { Text("⏰ Reminder") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            onConvertMessage(msg, "task")
                            sheetMessage = null
                        },
                        label = { Text("✅ Task") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            onConvertMessage(msg, "calendar_event")
                            val calIntent = android.content.Intent(android.content.Intent.ACTION_INSERT).apply {
                                data = android.provider.CalendarContract.Events.CONTENT_URI
                                putExtra(android.provider.CalendarContract.Events.TITLE, msg.text.ifBlank { "safeMess Event" }.take(100))
                                putExtra(android.provider.CalendarContract.Events.DESCRIPTION, "From @${msg.sender}")
                            }
                            runCatching { context.startActivity(calIntent) }
                            sheetMessage = null
                        },
                        label = { Text("📅 Calendar") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            onConvertMessage(msg, "pinned_note")
                            sheetMessage = null
                        },
                        label = { Text("📌 Pinned Note") }
                    )
                }
                SheetActionItem(
                    icon = SafeMessIcons.Reply,
                    label = "Reply",
                    onClick = {
                        onStartReply(msg)
                        sheetMessage = null
                    }
                )
                if (msg.mediaKind == null) {
                    SheetActionItem(
                        icon = SafeMessIcons.ContentCopy,
                        label = "Copy text",
                        onClick = {
                            scope.launch {
                                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("message", msg.text)))
                            }
                            sheetMessage = null
                        }
                    )
                }
                if (msg.mediaKind != null) {
                    SheetActionItem(
                        icon = SafeMessIcons.Download,
                        label = "Save to Downloads",
                        onClick = {
                            onSaveAttachment(msg)
                            sheetMessage = null
                        }
                    )
                }
                if (msg.id > 0L) {
                    SheetActionItem(
                        icon = SafeMessIcons.PushPin,
                        label = if (msg.pinned) "Unpin message" else "Pin message",
                        onClick = {
                            onTogglePin(msg.id)
                            sheetMessage = null
                        }
                    )
                }
                SheetActionItem(
                    icon = SafeMessIcons.Info,
                    label = "Message info",
                    onClick = {
                        onInspectInfo(msg)
                        sheetMessage = null
                    }
                )
                if (isMine && msg.id > 0L && msg.mediaKind == null) {
                    SheetActionItem(
                        icon = SafeMessIcons.Edit,
                        label = "Edit",
                        onClick = {
                            draft = msg.text
                            onStartEdit(msg.id)
                            sheetMessage = null
                        }
                    )
                }
                val canModDelete = state.activeGroup != null && msg.id > 0L && (
                    state.activeGroup.myRole == "owner" ||
                        (state.activeGroup.myRole == "admin" && msg.sender != state.activeGroup.owner)
                )
                SheetActionItem(
                    icon = SafeMessIcons.Delete,
                    label = if ((isMine || canModDelete) && msg.id > 0L) "Delete" else "Remove for me",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = {
                        onDeleteMessages(listOf(msg))
                        sheetMessage = null
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleMessageDialog(
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val localTz = java.util.TimeZone.getDefault()
    val tzLabel = localTz.getDisplayName(false, java.util.TimeZone.SHORT)
    val defaultCal = remember {
        java.util.Calendar.getInstance(localTz).apply { add(java.util.Calendar.MINUTE, 15) }
    }
    var selectedMillis by remember { mutableStateOf(defaultCal.timeInMillis) }
    var customHour by remember { mutableStateOf(defaultCal.get(java.util.Calendar.HOUR_OF_DAY).toString().padStart(2, '0')) }
    var customMin by remember { mutableStateOf(defaultCal.get(java.util.Calendar.MINUTE).toString().padStart(2, '0')) }
    var daysAhead by remember { mutableStateOf(0) }

    val fmt = remember {
        java.text.SimpleDateFormat("EEE, dd MMM · HH:mm", java.util.Locale.getDefault()).apply {
            timeZone = localTz
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule message ($tzLabel)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Encrypted on your device now; server delivers at ${fmt.format(java.util.Date(selectedMillis))}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "+15m" to 15,
                        "+1h" to 60,
                        "+3h" to 180
                    ).forEach { (label, mins) ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                val c = java.util.Calendar.getInstance(localTz).apply { add(java.util.Calendar.MINUTE, mins) }
                                selectedMillis = c.timeInMillis
                                daysAhead = 0
                                customHour = c.get(java.util.Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
                                customMin = c.get(java.util.Calendar.MINUTE).toString().padStart(2, '0')
                            },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = {
                            val c = java.util.Calendar.getInstance(localTz).apply {
                                add(java.util.Calendar.DAY_OF_YEAR, 1)
                                set(java.util.Calendar.HOUR_OF_DAY, 9)
                                set(java.util.Calendar.MINUTE, 0)
                                set(java.util.Calendar.SECOND, 0)
                            }
                            selectedMillis = c.timeInMillis
                            daysAhead = 1
                            customHour = "09"
                            customMin = "00"
                        },
                        label = { Text("Tomorrow 09:00") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customHour,
                        onValueChange = { v ->
                            val clean = v.filter { it.isDigit() }.take(2)
                            customHour = clean
                            val h = clean.toIntOrNull()?.coerceIn(0, 23) ?: 0
                            val m = customMin.toIntOrNull()?.coerceIn(0, 59) ?: 0
                            selectedMillis = java.util.Calendar.getInstance(localTz).apply {
                                add(java.util.Calendar.DAY_OF_YEAR, daysAhead)
                                set(java.util.Calendar.HOUR_OF_DAY, h)
                                set(java.util.Calendar.MINUTE, m)
                                set(java.util.Calendar.SECOND, 0)
                            }.timeInMillis
                        },
                        label = { Text("HH (24h)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = customMin,
                        onValueChange = { v ->
                            val clean = v.filter { it.isDigit() }.take(2)
                            customMin = clean
                            val h = customHour.toIntOrNull()?.coerceIn(0, 23) ?: 0
                            val m = clean.toIntOrNull()?.coerceIn(0, 59) ?: 0
                            selectedMillis = java.util.Calendar.getInstance(localTz).apply {
                                add(java.util.Calendar.DAY_OF_YEAR, daysAhead)
                                set(java.util.Calendar.HOUR_OF_DAY, h)
                                set(java.util.Calendar.MINUTE, m)
                                set(java.util.Calendar.SECOND, 0)
                            }.timeInMillis
                        },
                        label = { Text("MM") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedMillis) },
                enabled = selectedMillis > System.currentTimeMillis() + 10_000L
            ) {
                Text("Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
