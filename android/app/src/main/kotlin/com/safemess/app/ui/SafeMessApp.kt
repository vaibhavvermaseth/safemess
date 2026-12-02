package com.safemess.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.safemess.app.network.UserSummary
import kotlinx.coroutines.launch

private data class ClayPalette(
    val bg: Color,
    val card: Color,
    val inset: Color,
    val itemBg: Color,
    val border: Color,
    val receivedBubble: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val shadowTint: Color,
    val onlinePillBg: Color,
    val onlinePillText: Color,
    val offlinePillBg: Color,
    val offlinePillText: Color
)

private val LightClayPalette = ClayPalette(
    bg = Color(0xFFF8F8F7),
    card = Color(0xFFFFFFFF),
    inset = Color(0xFFEEEEEC),
    itemBg = Color(0xFFF2F2F0),
    border = Color(0xFFE5E7EB),
    receivedBubble = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF18181B),
    textMuted = Color(0xFF71717A),
    shadowTint = Color(0x14000000),
    onlinePillBg = Color(0xFFE6F4EA),
    onlinePillText = Color(0xFF15803D),
    offlinePillBg = Color(0xFFFCE8E6),
    offlinePillText = Color(0xFFDC2626)
)

private val DarkClayPalette = ClayPalette(
    bg = Color(0xFF111113),
    card = Color(0xFF18181B),
    inset = Color(0xFF222226),
    itemBg = Color(0xFF1E1E22),
    border = Color(0xFF27272A),
    receivedBubble = Color(0xFF222226),
    textPrimary = Color(0xFFF4F4F5),
    textMuted = Color(0xFFA1A1AA),
    shadowTint = Color(0x33000000),
    onlinePillBg = Color(0xFF143321),
    onlinePillText = Color(0xFF22C55E),
    offlinePillBg = Color(0xFF3A1A1D),
    offlinePillText = Color(0xFFF87171)
)

private val GoogleBlue = Color(0xFF15803D)
private val GoogleGreen = Color(0xFF34A853)
private val GoogleRed = Color(0xFFEA4335)

private val LocalClayPalette = compositionLocalOf { LightClayPalette }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafeMessApp(vm: SafeMessViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val systemDark = isSystemInDarkTheme()
    var isDark by remember { mutableStateOf(systemDark) }
    val palette = if (isDark) DarkClayPalette else LightClayPalette

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showChangePasswordDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) vm.updateProfilePicture(uri)
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(state.screen, state.notificationsEnabled) {
        if (state.screen != AppScreen.AUTH && state.notificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.setAppForeground(true)
                Lifecycle.Event.ON_STOP -> vm.setAppForeground(false)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && state.screen == AppScreen.CHAT) {
        vm.backToPeople()
    }

    CompositionLocalProvider(LocalClayPalette provides palette) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = state.screen != AppScreen.AUTH,
            drawerContent = {
                if (state.screen != AppScreen.AUTH) {
                    DrawerMenuContent(
                        state = state,
                        isDark = isDark,
                        onToggleDark = { isDark = it },
                        onToggleNotifications = vm::setNotificationsEnabled,
                        onPickAvatar = { imagePicker.launch("image/*") },
                        onFindPeople = {
                            vm.backToPeople()
                            scope.launch { drawerState.close() }
                        },
                        onOpenChangePassword = {
                            showChangePasswordDialog = true
                            scope.launch { drawerState.close() }
                        },
                        onCheckUpdates = {
                            vm.checkForUpdates(manual = true)
                            scope.launch { drawerState.close() }
                        },
                        onLogout = {
                            vm.logout()
                            scope.launch { drawerState.close() }
                        }
                    )
                }
            }
        ) {
            Scaffold(
                containerColor = palette.bg,
                contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.ime)
            ) { innerPadding ->
                val isChat = state.screen == AppScreen.CHAT
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .then(
                            if (isChat) Modifier
                            else Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (isChat) 0.dp else 10.dp)
                ) {
                    if (state.screen != AppScreen.CHAT) {
                        TopHeader(
                            state = state,
                            isDark = isDark,
                            showMenuButton = state.screen != AppScreen.AUTH,
                            onOpenMenu = { scope.launch { drawerState.open() } },
                            onToggleTheme = { isDark = !isDark }
                        )
                    }

                    state.statusMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (state.isError) palette.offlinePillBg else palette.onlinePillBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = msg,
                                    color = if (state.isError) palette.offlinePillText else palette.onlinePillText,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = vm::clearStatus) {
                                    Text("Dismiss", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = state.screen,
                        transitionSpec = {
                            if (targetState == AppScreen.CHAT) {
                                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                                    (slideOutHorizontally { -it / 5 } + fadeOut())
                            } else {
                                (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                                    (slideOutHorizontally { it / 5 } + fadeOut())
                            }
                        },
                        label = "screenTransition"
                    ) { targetScreen ->
                        when (targetScreen) {
                            AppScreen.AUTH -> AuthScreen(
                                isBusy = state.isBusy,
                                onLogin = { u, p -> vm.authenticate(u, p, isRegister = false) },
                                onRegister = { u, p -> vm.authenticate(u, p, isRegister = true) }
                            )

                            AppScreen.PEOPLE -> PeopleScreen(
                                state = state,
                                onSearchChange = vm::updateSearchQuery,
                                onRefresh = vm::refreshUsers,
                                onAddByUid = vm::addContactByUid,
                                onSelectUser = vm::openConversation
                            )

                            AppScreen.CHAT -> ChatScreen(
                                state = state,
                                onBack = vm::backToPeople,
                                onSend = vm::sendMessage,
                                onSendAttachment = vm::sendAttachment,
                                onSaveAttachment = vm::saveAttachmentToDownloads,
                                onStartEdit = vm::startEditing,
                                onCancelEdit = vm::cancelEditing,
                                onDeleteMessage = vm::deleteMessage,
                                onToggleReaction = vm::toggleReaction,
                                onTogglePin = vm::togglePin,
                                onStartReply = vm::startReply,
                                onCancelReply = vm::cancelReply,
                                onInspectInfo = vm::inspectMessageInfo,
                                onThreadSearchChange = vm::updateThreadSearch,
                                onTypingChange = vm::notifyTyping
                            )
                        }
                    }
                }
            }
        }

        if (showChangePasswordDialog) {
            ChangePasswordDialog(
                onDismiss = { showChangePasswordDialog = false },
                onConfirm = { cur, newPw ->
                    vm.changePassword(cur, newPw)
                    showChangePasswordDialog = false
                }
            )
        }

        state.inspectedMessageInfo?.let { info ->
            AlertDialog(
                onDismissRequest = vm::dismissMessageInfo,
                containerColor = palette.card,
                title = { Text("Message Info", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoRowItem("Encryption", "AES-256-GCM (E2EE)", palette)
                        InfoRowItem("Sent", info.sentAt.ifBlank { "Just now" }, palette)
                        InfoRowItem("Delivered (✓✓)", info.deliveredAt ?: "Pending", palette)
                        InfoRowItem("Seen (✓✓)", info.seenAt ?: "Not seen yet", palette)
                        InfoRowItem("Edited", if (info.edited) "Yes" else "No", palette)
                        InfoRowItem("Pinned", if (info.pinned) "Yes" else "No", palette)
                    }
                },
                confirmButton = {
                    TextButton(onClick = vm::dismissMessageInfo) { Text("Close") }
                }
            )
        }

        state.availableUpdate?.let { update ->
            AlertDialog(
                onDismissRequest = { if (!state.isDownloadingUpdate) vm.dismissUpdateDialog() },
                containerColor = palette.card,
                title = {
                    Text(
                        text = "Update Available (v${update.versionName})",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    val pct = (state.updateProgress * 100).toInt()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (state.isDownloadingUpdate) {
                                if (pct > 0) "Downloading update... $pct%" else "Downloading update from server..."
                            } else {
                                "A new version of safeMess is ready on your server. Install now?"
                            },
                            color = palette.textMuted,
                            fontSize = 14.sp
                        )
                        val errMsg = state.statusMessage
                        if (state.isError && !errMsg.isNullOrBlank()) {
                            Text(
                                text = errMsg,
                                color = GoogleRed,
                                fontSize = 12.sp
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = vm::downloadAndInstallUpdate,
                        enabled = !state.isDownloadingUpdate,
                        colors = ButtonDefaults.buttonColors(containerColor = GoogleBlue)
                    ) {
                        Text(
                            text = if (state.isDownloadingUpdate) "Downloading..." else "Update Now",
                            color = Color.White
                        )
                    }
                },
                dismissButton = {
                    if (!state.isDownloadingUpdate) {
                        TextButton(onClick = vm::dismissUpdateDialog) { Text("Later") }
                    }
                }
            )
        }
    }
}

@Composable
private fun DrawerMenuContent(
    state: SafeMessUiState,
    isDark: Boolean,
    onToggleDark: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onPickAvatar: () -> Unit,
    onFindPeople: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onCheckUpdates: () -> Unit,
    onLogout: () -> Unit
) {
    val palette = LocalClayPalette.current
    ModalDrawerSheet(
        drawerContainerColor = palette.card,
        modifier = Modifier.width(300.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val drawerClipboard = LocalClipboardManager.current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                AvatarCircle(username = state.username, avatarDataUrl = state.avatar, size = 48.dp)
                Column {
                    Text(
                        text = state.username,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    if (state.myUid.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = palette.onlinePillBg,
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .clickable { drawerClipboard.setText(AnnotatedString(state.myUid)) }
                        ) {
                            Text(
                                text = "UID: ${state.myUid} · Copy",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = palette.onlinePillText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.inset, modifier = Modifier.padding(vertical = 4.dp))

            DrawerActionRow(
                icon = SafeMessIcons.Image,
                label = "Set Profile Picture",
                onClick = onPickAvatar
            )
            DrawerActionRow(
                icon = SafeMessIcons.Search,
                label = "Find People",
                onClick = onFindPeople
            )
            DrawerActionRow(
                icon = SafeMessIcons.Key,
                label = "Change Password",
                onClick = onOpenChangePassword
            )
            DrawerActionRow(
                icon = SafeMessIcons.Download,
                label = "Check for Updates",
                onClick = onCheckUpdates
            )

            Spacer(modifier = Modifier.height(4.dp))

            DrawerToggleRow(
                icon = SafeMessIcons.Notifications,
                label = "Notifications",
                checked = state.notificationsEnabled,
                onCheckedChange = onToggleNotifications
            )
            DrawerToggleRow(
                icon = if (isDark) SafeMessIcons.DarkMode else SafeMessIcons.LightMode,
                label = "Dark Mode",
                checked = isDark,
                onCheckedChange = onToggleDark
            )

            Spacer(modifier = Modifier.weight(1f))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.offlinePillBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onLogout)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = SafeMessIcons.Logout,
                        contentDescription = "Log Out",
                        tint = palette.offlinePillText,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Log Out",
                        color = palette.offlinePillText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val palette = LocalClayPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.itemBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = GoogleBlue,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun DrawerToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalClayPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.itemBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = palette.textMuted,
                    modifier = Modifier.size(20.dp)
                )
                Text(label, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    val palette = LocalClayPalette.current
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text("Change Password", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ClayTextField(currentPw, { currentPw = it }, "Current password", isPassword = true)
                ClayTextField(newPw, { newPw = it }, "New password (min 4 chars)", isPassword = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(currentPw, newPw) },
                colors = ButtonDefaults.buttonColors(containerColor = GoogleBlue)
            ) { Text("Update", color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun TopHeader(
    state: SafeMessUiState,
    isDark: Boolean,
    showMenuButton: Boolean,
    onOpenMenu: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val palette = LocalClayPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showMenuButton) {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.itemBg)
                    ) {
                        Icon(
                            imageVector = SafeMessIcons.Menu,
                            contentDescription = "Menu",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(GoogleBlue)
                    ) {
                        Icon(
                            imageVector = SafeMessIcons.Lock,
                            contentDescription = "safeMess",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "safeMess",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Zero-Knowledge E2EE",
                        fontSize = 11.sp,
                        color = palette.textMuted
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.itemBg)
                ) {
                    Icon(
                        imageVector = if (isDark) SafeMessIcons.LightMode else SafeMessIcons.DarkMode,
                        contentDescription = "Toggle theme",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (state.wsConnected) palette.onlinePillBg else palette.offlinePillBg
                ) {
                    Text(
                        text = if (state.wsConnected) "Online" else "Offline",
                        color = if (state.wsConnected) palette.onlinePillText else palette.offlinePillText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthScreen(
    isBusy: Boolean,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String) -> Unit
) {
    val palette = LocalClayPalette.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Welcome to safeMess",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )

            ClayTextField(value = username, onValueChange = { username = it }, label = "Username")
            ClayTextField(
                value = password,
                onValueChange = { password = it },
                label = "Password (min 4 chars)",
                isPassword = true
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onLogin(username, password) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoogleBlue),
                    modifier = Modifier.weight(1f)
                ) { Text("Log In", color = Color.White, fontWeight = FontWeight.SemiBold) }

                Button(
                    onClick = { onRegister(username, password) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoogleGreen),
                    modifier = Modifier.weight(1f)
                ) { Text("Sign Up", color = Color.White, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun PeopleScreen(
    state: SafeMessUiState,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onAddByUid: (String) -> Unit,
    onSelectUser: (String) -> Unit
) {
    val palette = LocalClayPalette.current
    val clipboard = LocalClipboardManager.current
    var uidDraft by remember { mutableStateOf("") }
    var showAddUid by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Chats", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    if (state.myUid.isNotBlank()) {
                        Text(
                            text = "My UID: ${state.myUid} (tap to copy)",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = palette.onlinePillText,
                            modifier = Modifier.clickable { clipboard.setText(AnnotatedString(state.myUid)) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GoogleBlue,
                        modifier = Modifier.clickable { showAddUid = !showAddUid }
                    ) {
                        Text(
                            text = if (showAddUid) "Close" else "+ Add UID",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = SafeMessIcons.Refresh,
                            contentDescription = "Refresh",
                            tint = GoogleBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (showAddUid) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = uidDraft,
                        onValueChange = { uidDraft = it },
                        placeholder = { Text("Enter friend's UID (e.g. vaibhav-4829)", fontSize = 13.sp, color = palette.textMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (uidDraft.isNotBlank()) {
                                onAddByUid(uidDraft)
                                uidDraft = ""
                                showAddUid = false
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GoogleBlue)
                    ) { Text("Add", color = Color.White) }
                }
            }

            ClayTextField(value = state.searchQuery, onValueChange = onSearchChange, label = "Filter chats...")

            if (state.users.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No chats yet. Share your UID or tap + Add UID to message someone.",
                        color = palette.textMuted,
                        fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(state.users, key = { it.username }) { user ->
                        UserRowItem(user = user, onClick = { onSelectUser(user.username) })
                    }
                }
            }
        }
    }
}

@Composable
private fun UserRowItem(user: UserSummary, onClick: () -> Unit) {
    val palette = LocalClayPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.itemBg,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AvatarCircle(username = user.username, avatarDataUrl = user.avatar, size = 38.dp)
                Text(user.username, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            }
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (user.online) GoogleGreen else palette.textMuted)
            )
        }
    }
}

@Composable
private fun InfoRowItem(label: String, value: String, palette: ClayPalette) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = palette.inset,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, color = palette.textMuted)
            Text(value, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = palette.textPrimary)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatScreen(
    state: SafeMessUiState,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onSendAttachment: (android.net.Uri) -> Unit,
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
    onTypingChange: (Boolean) -> Unit
) {
    val palette = LocalClayPalette.current
    val clipboard = LocalClipboardManager.current
    var draft by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var showKeyVerifyDialog by remember { mutableStateOf(false) }
    var sheetMessage by remember { mutableStateOf<ChatBubble?>(null) }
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

    LaunchedEffect(displayedMessages.size) {
        if (displayedMessages.isNotEmpty()) listState.animateScrollToItem(displayedMessages.size - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Pinned Full-Width Chat TopBar
        Surface(
            color = palette.card,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = SafeMessIcons.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    AvatarCircle(username = state.peerUsername, avatarDataUrl = state.peerAvatar, size = 38.dp)
                    Column {
                        Text(
                            text = state.peerUsername,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = if (state.peerTyping) "typing..." else "End-to-end encrypted",
                            fontSize = 10.5.sp,
                            color = if (state.peerTyping) GoogleBlue else palette.textMuted,
                            maxLines = 1
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) onThreadSearchChange("")
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = SafeMessIcons.Search,
                            contentDescription = "Search chat",
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.onlinePillBg,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable { showKeyVerifyDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = SafeMessIcons.Lock,
                                contentDescription = "E2EE",
                                tint = palette.onlinePillText,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "E2EE",
                                color = palette.onlinePillText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (searchOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.card)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.threadSearchQuery,
                    onValueChange = onThreadSearchChange,
                    placeholder = { Text("Search messages...", fontSize = 13.sp, color = palette.textMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val pinnedMsgs = state.messages.filter { it.pinned }
        if (pinnedMsgs.isNotEmpty()) {
            val latestPin = pinnedMsgs.last()
            Surface(
                color = palette.onlinePillBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "📌 ${pinnedMsgs.size} pinned · ${latestPin.text.ifBlank { latestPin.fileName ?: "Attachment" }}",
                    color = palette.onlinePillText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        HorizontalDivider(color = palette.inset)

        // Message List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 10.dp)
        ) {
            itemsIndexed(displayedMessages, key = { idx, msg -> "${idx}_${msg.localKey}" }) { idx, msg ->
                val isMine = msg.sender == state.username
                val prevMsg = if (idx > 0) displayedMessages[idx - 1] else null
                val isGrouped = prevMsg != null && prevMsg.sender == msg.sender && msg.replyToId == null
                val quotedTarget = remember(msg.replyToId, state.messages) {
                    msg.replyToId?.let { rid -> state.messages.find { it.id == rid } }
                }
                val shortTs = if (msg.timestamp.length >= 16) msg.timestamp.substring(11, 16) else msg.timestamp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .clip(RoundedCornerShape(6.dp))
                        .combinedClickable(
                            onClick = {
                                if (msg.mediaKind != null) onSaveAttachment(msg)
                            },
                            onLongClick = {
                                if (!msg.isDecryptionError) sheetMessage = msg
                            }
                        )
                        .padding(horizontal = 4.dp, vertical = if (isGrouped) 2.dp else 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Left Gutter: 28dp rounded-square avatar (or spacer when grouped)
                    Box(
                        modifier = Modifier.width(28.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        if (!isGrouped) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isMine) GoogleBlue else Color(0xFF18181B),
                                modifier = Modifier
                                    .size(28.dp)
                                    .padding(top = 2.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = msg.sender.take(2).uppercase(),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Right Body Column (Flat Relay Layout)
                    Column(modifier = Modifier.weight(1f)) {
                        if (!isGrouped) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(bottom = 2.dp)
                            ) {
                                Text(
                                    text = if (isMine) "You" else msg.sender,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = "$shortTs${if (msg.edited) " · edited" else ""}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.textMuted
                                )
                                if (msg.pinned) {
                                    Text(
                                        text = "📌 Pinned",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = GoogleBlue
                                    )
                                }
                                if (isMine) {
                                    val tickText = when {
                                        msg.seenAt != null -> "✓✓"
                                        msg.deliveredAt != null -> "✓✓"
                                        else -> "✓"
                                    }
                                    val tickColor = if (msg.seenAt != null) GoogleBlue else palette.textMuted
                                    Text(
                                        text = tickText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        color = tickColor
                                    )
                                }
                            }
                        }

                        if (quotedTarget != null) {
                            Surface(
                                color = palette.itemBg,
                                border = BorderStroke(1.dp, palette.border),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                    Text(
                                        text = if (quotedTarget.sender == state.username) "You" else quotedTarget.sender,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = GoogleBlue
                                    )
                                    Text(
                                        text = quotedTarget.text.ifBlank { quotedTarget.fileName ?: "Attachment" },
                                        fontSize = 11.sp,
                                        color = palette.textMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (msg.mediaKind == "image" && msg.mediaBase64 != null) {
                            val imgBmp = remember(msg.mediaBase64) {
                                runCatching {
                                    val bytes = Base64.decode(msg.mediaBase64, Base64.DEFAULT)
                                    val opts = BitmapFactory.Options().apply {
                                        if (bytes.size > 1_500_000) inSampleSize = 2
                                    }
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                                }.getOrNull()
                            }
                            if (imgBmp != null) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    border = BorderStroke(1.dp, palette.border),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Image(
                                        bitmap = imgBmp,
                                        contentDescription = msg.fileName ?: "Photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(210.dp)
                                    )
                                }
                            } else {
                                Text("[Invalid image]", color = palette.offlinePillText, fontSize = 13.sp)
                            }
                        } else if (msg.mediaKind == "file" && msg.mediaBase64 != null) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.border),
                                modifier = Modifier
                                    .widthIn(max = 280.dp)
                                    .padding(top = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = SafeMessIcons.Document,
                                        contentDescription = "Document",
                                        tint = GoogleBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Text(
                                            text = msg.fileName ?: "Document",
                                            color = palette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatFileSize(msg.fileSize),
                                            color = palette.textMuted,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Icon(
                                        imageVector = SafeMessIcons.Download,
                                        contentDescription = "Save",
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            // Safe inline `code` formatting without variable-length lookbehind regex
                            val formatted = remember(msg.text) {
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
                                                background = palette.inset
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
                                color = if (msg.isDecryptionError) palette.offlinePillText else palette.textPrimary,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp
                            )
                        }

                        if (msg.reactions.isNotEmpty() && msg.id > 0L) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(top = 5.dp)
                            ) {
                                msg.reactions.forEach { (emoji, users) ->
                                    if (users.isNotEmpty()) {
                                        val active = state.username in users
                                        val scale by animateFloatAsState(
                                            targetValue = if (active) 1.06f else 1f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                            label = "reactionScale"
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = if (active) palette.onlinePillBg else palette.card,
                                            border = BorderStroke(1.dp, if (active) GoogleBlue else palette.border),
                                            modifier = Modifier
                                                .graphicsLayer(scaleX = scale, scaleY = scale)
                                                .clickable { onToggleReaction(msg.id, emoji) }
                                        ) {
                                            Text(
                                                text = "$emoji ${users.size}",
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = if (active) palette.onlinePillText else palette.textPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

        state.replyingToBubble?.let { replyTarget ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.onlinePillBg)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Replying to ${if (replyTarget.sender == state.username) "yourself" else replyTarget.sender}",
                        color = palette.onlinePillText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = replyTarget.text.ifBlank { replyTarget.fileName ?: "Attachment" },
                        color = palette.textMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onCancelReply, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = SafeMessIcons.Close,
                        contentDescription = "Cancel reply",
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (state.editingMessageId != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.onlinePillBg)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Editing message...", color = palette.onlinePillText, fontSize = 12.sp)
                IconButton(
                    onClick = {
                        draft = ""
                        onCancelEdit()
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = SafeMessIcons.Close,
                        contentDescription = "Cancel edit",
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Pinned Bottom Composer
        Surface(
            color = palette.card,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { docPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.itemBg)
                ) {
                    Icon(
                        imageVector = SafeMessIcons.AttachFile,
                        contentDescription = "Attach photo or document",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        onTypingChange(it.isNotBlank())
                    },
                    placeholder = { Text("Encrypted message...", fontSize = 14.sp, color = palette.textMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.inset,
                        unfocusedContainerColor = palette.inset,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = GoogleBlue,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        onTypingChange(false)
                        onSend(draft)
                        draft = ""
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(GoogleBlue)
                ) {
                    Icon(
                        imageVector = SafeMessIcons.Send,
                        contentDescription = "Send",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showKeyVerifyDialog) {
        AlertDialog(
            onDismissRequest = { showKeyVerifyDialog = false },
            containerColor = palette.card,
            title = { Text("Security Verification", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Compare these public key fingerprints with ${state.peerUsername} to verify end-to-end encryption. Private keys never leave your devices.",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                    InfoRowItem("Your Key", state.myFingerprint.take(19), palette)
                    InfoRowItem("${state.peerUsername}'s Key", state.peerFingerprint.take(19), palette)
                }
            },
            confirmButton = {
                TextButton(onClick = { showKeyVerifyDialog = false }) { Text("Done") }
            }
        )
    }

    sheetMessage?.let { msg ->
        val isMine = msg.sender == state.username
        AlertDialog(
            onDismissRequest = { sheetMessage = null },
            containerColor = palette.card,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("👍", "🎯", "👀", "✓", "⚡").forEach { emoji ->
                        Surface(
                            shape = CircleShape,
                            color = palette.inset,
                            modifier = Modifier
                                .size(40.dp)
                                .clickable {
                                    if (msg.id > 0L) onToggleReaction(msg.id, emoji)
                                    sheetMessage = null
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(emoji, fontSize = 18.sp)
                            }
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            onStartReply(msg)
                            sheetMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("↩ Reply", color = palette.textPrimary, modifier = Modifier.fillMaxWidth()) }

                    if (msg.mediaKind == null) {
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(msg.text))
                                sheetMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("⧉ Copy Text", color = palette.textPrimary, modifier = Modifier.fillMaxWidth()) }
                    }

                    TextButton(
                        onClick = {
                            onInspectInfo(msg)
                            sheetMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("ⓘ Message Info (Sent / Delivered / Seen)", color = palette.textPrimary, modifier = Modifier.fillMaxWidth()) }

                    if (msg.id > 0L) {
                        TextButton(
                            onClick = {
                                onTogglePin(msg.id)
                                sheetMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (msg.pinned) "📌 Unpin Message" else "📌 Pin Message", color = palette.textPrimary, modifier = Modifier.fillMaxWidth()) }
                    }

                    if (isMine && msg.id > 0L && msg.mediaKind == null) {
                        TextButton(
                            onClick = {
                                draft = msg.text
                                onStartEdit(msg.id)
                                sheetMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("✎ Edit Message", color = palette.textPrimary, modifier = Modifier.fillMaxWidth()) }
                    }

                    if (isMine && msg.id > 0L) {
                        TextButton(
                            onClick = {
                                onDeleteMessage(msg.id)
                                sheetMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("🗑 Delete Message", color = GoogleRed, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sheetMessage = null }) { Text("Close") }
            }
        )
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    if (bytes < 1024 * 1024) return "${"%.1f".format(bytes / 1024.0)} KB"
    return "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
}

@Composable
private fun AvatarCircle(username: String, avatarDataUrl: String, size: Dp) {
    val bitmap: ImageBitmap? = remember(avatarDataUrl) {
        if (avatarDataUrl.startsWith("data:image")) {
            runCatching {
                val b64 = avatarDataUrl.substringAfter("base64,")
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } else null
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(GoogleBlue)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = username,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = username.take(1).uppercase().ifEmpty { "?" },
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp
            )
        }
    }
}

@Composable
private fun ClayTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isPassword: Boolean = false
) {
    val palette = LocalClayPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 13.sp) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = palette.inset,
            unfocusedContainerColor = palette.inset,
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedLabelColor = GoogleBlue,
            unfocusedLabelColor = palette.textMuted,
            focusedBorderColor = GoogleBlue,
            unfocusedBorderColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
