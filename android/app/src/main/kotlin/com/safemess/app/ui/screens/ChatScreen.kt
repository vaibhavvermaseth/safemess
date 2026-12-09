package com.safemess.app.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safemess.app.ui.ChatBubble
import com.safemess.app.ui.SafeMessIcons
import com.safemess.app.ui.SafeMessUiState
import com.safemess.app.ui.components.AvatarCircle
import com.safemess.app.ui.components.DeliveryTickIcon
import com.safemess.app.ui.components.FullScreenImageDialog
import com.safemess.app.ui.components.PeerSecuritySheet
import com.safemess.app.ui.components.formatDateGroupLabel
import com.safemess.app.ui.components.formatFileSize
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
    onToggleReaction: (Long, String) -> Unit,
    onTogglePin: (Long) -> Unit,
    onStartReply: (ChatBubble) -> Unit,
    onCancelReply: () -> Unit,
    onInspectInfo: (ChatBubble) -> Unit,
    onThreadSearchChange: (String) -> Unit,
    onTypingChange: (Boolean) -> Unit,
    onOpenTransportInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMessengerColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var draft by rememberSaveable(state.peerUsername) { mutableStateOf("") }
    var wasEditing by remember(state.peerUsername) { mutableStateOf(false) }
    var searchOpen by rememberSaveable(state.peerUsername) { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var sheetMessage by remember { mutableStateOf<ChatBubble?>(null) }
    var viewingImage by remember { mutableStateOf<Pair<ImageBitmap, ChatBubble>?>(null) }
    var didInitialScroll by remember(state.peerUsername) { mutableStateOf(false) }

    LaunchedEffect(state.editingMessageId) {
        val editingNow = state.editingMessageId != null
        if (wasEditing && !editingNow) {
            draft = ""
        }
        wasEditing = editingNow
    }

    BackHandler(enabled = searchOpen) {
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
        // Native Material 3 Top App Bar (Telegram / Google Messages peer header)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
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
                            onlineDotCutoutColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.peerUsername,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val backendTag = if (state.isFallbackActive) "Supabase" else if (state.wsConnected) "Instabox WS" else "Instabox"
                            Text(
                                text = when {
                                    state.peerTyping -> "typing..."
                                    peerOnline -> "online · $backendTag"
                                    else -> "$backendTag · E2EE"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    state.peerTyping -> MaterialTheme.colorScheme.primary
                                    peerOnline -> colors.onlineText
                                    state.isFallbackActive -> Color(0xFFD97706)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }

                    val pillColor = when {
                        state.isFallbackActive -> Color(0xFFF59E0B)
                        state.wsConnected -> Color(0xFF22C55E)
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        shape = CircleShape,
                        color = pillColor.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenTransportInfo)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(pillColor)
                            )
                            Text(
                                text = if (state.isFallbackActive) "Supabase" else "Instabox",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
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
                        onClick = { showSecuritySheet = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = SafeMessIcons.Lock,
                            contentDescription = "Encryption info",
                            tint = MaterialTheme.colorScheme.primary
                        )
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
                                    text = latestPin.text.ifBlank { latestPin.fileName ?: "Photo" },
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

                    Column(
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .padding(
                                top = if (isFirstInGroup) 7.dp else 2.dp,
                                bottom = if (isLastInGroup) 3.dp else 1.dp
                            )
                    ) {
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
                                        if (msg.mediaKind == "file") {
                                            onSaveAttachment(msg)
                                        }
                                    },
                                    onLongClick = {
                                        if (!msg.isDecryptionError) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            sheetMessage = msg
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
                                onOpenImage = { bmp -> viewingImage = bmp to msg },
                                onSaveAttachment = { onSaveAttachment(msg) }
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
                    onClick = { docPicker.launch(arrayOf("*/*")) },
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
                                text = "Message",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = {
                                draft = it
                                onTypingChange(it.isNotBlank())
                            },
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
            onSearchInChat = { searchOpen = true },
            onDismiss = { showSecuritySheet = false }
        )
    }

    viewingImage?.let { (bmp, bubble) ->
        FullScreenImageDialog(
            imageBitmap = bmp,
            caption = bubble.fileName ?: "",
            onSave = { onSaveAttachment(bubble) },
            onDismiss = { viewingImage = null }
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
                            clipboard.setText(AnnotatedString(msg.text))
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
                if (isMine && msg.id > 0L) {
                    SheetActionItem(
                        icon = SafeMessIcons.Delete,
                        label = "Delete",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            onDeleteMessage(msg.id)
                            sheetMessage = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BubbleContent(
    msg: ChatBubble,
    isMine: Boolean,
    myUsername: String,
    quotedTarget: ChatBubble?,
    bubbleFg: Color,
    metaFg: Color,
    onOpenImage: (ImageBitmap) -> Unit,
    onSaveAttachment: () -> Unit
) {
    val colors = LocalMessengerColors.current
    val shortTs = remember(msg.timestamp) { formatShortTimestamp(msg.timestamp) }

    if (msg.mediaKind == "image" && msg.mediaBase64 != null) {
        val imgBmpState = produceState<ImageBitmap?>(initialValue = null, key1 = msg.mediaBase64) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching {
                    val bytes = Base64.decode(msg.mediaBase64, Base64.DEFAULT)
                    val opts = BitmapFactory.Options().apply {
                        if (bytes.size > 1_500_000) inSampleSize = 2
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                }.getOrNull()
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
                        .clickable { onOpenImage(imgBmp) }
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
        }

        // Corner-tucked timestamp, pin & double-check status row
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
private fun QuotedReplyBlock(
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
private fun SheetActionItem(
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
