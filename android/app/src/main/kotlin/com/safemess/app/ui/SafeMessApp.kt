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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
    bg = Color(0xFFEAEFF6),
    card = Color(0xFFF4F7FB),
    inset = Color(0xFFE6ECF4),
    itemBg = Color(0xFFEEF3F9),
    receivedBubble = Color.White,
    textPrimary = Color(0xFF1F2937),
    textMuted = Color(0xFF5F6368),
    shadowTint = Color(0x339AA8C4),
    onlinePillBg = Color(0xFFE3F5E8),
    onlinePillText = Color(0xFF1E7E34),
    offlinePillBg = Color(0xFFFCE8E6),
    offlinePillText = Color(0xFFC5221F)
)

private val DarkClayPalette = ClayPalette(
    bg = Color(0xFF151922),
    card = Color(0xFF1E2430),
    inset = Color(0xFF161B24),
    itemBg = Color(0xFF242B38),
    receivedBubble = Color(0xFF272F3D),
    textPrimary = Color(0xFFE8EDF5),
    textMuted = Color(0xFF9AA5B5),
    shadowTint = Color(0x66070A10),
    onlinePillBg = Color(0x3334A853),
    onlinePillText = Color(0xFF81C995),
    offlinePillBg = Color(0x33EA4335),
    offlinePillText = Color(0xFFF28B82)
)

private val GoogleBlue = Color(0xFF4285F4)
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

                    when (state.screen) {
                        AppScreen.AUTH -> AuthScreen(
                            serverUrl = state.serverUrl,
                            isBusy = state.isBusy,
                            onServerUrlChange = vm::updateServerUrl,
                            onLogin = { u, p -> vm.authenticate(u, p, isRegister = false) },
                            onRegister = { u, p -> vm.authenticate(u, p, isRegister = true) }
                        )

                        AppScreen.PEOPLE -> PeopleScreen(
                            state = state,
                            onSearchChange = vm::updateSearchQuery,
                            onRefresh = vm::refreshUsers,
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
                            onDeleteMessage = vm::deleteMessage
                        )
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
                    Text(
                        text = if (state.isDownloadingUpdate) {
                            "Downloading update from server..."
                        } else {
                            "A new version of safeMess is ready on your server. Install now?"
                        },
                        color = palette.textMuted,
                        fontSize = 14.sp
                    )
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
                    Text(
                        text = "Key: ${state.myFingerprint.take(14)}...",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.textMuted
                    )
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
        shape = RoundedCornerShape(22.dp),
        color = palette.card,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(22.dp), ambientColor = palette.shadowTint)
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
    serverUrl: String,
    isBusy: Boolean,
    onServerUrlChange: (String) -> Unit,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String) -> Unit
) {
    val palette = LocalClayPalette.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.card,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = palette.shadowTint)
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

            ClayTextField(
                value = serverUrl,
                onValueChange = onServerUrlChange,
                label = "Server URL (e.g. https://....trycloudflare.com)"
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
    onSelectUser: (String) -> Unit
) {
    val palette = LocalClayPalette.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.card,
        modifier = Modifier
            .fillMaxSize()
            .shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = palette.shadowTint)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("People", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = SafeMessIcons.Refresh,
                        contentDescription = "Refresh",
                        tint = GoogleBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            ClayTextField(value = state.searchQuery, onValueChange = onSearchChange, label = "Search username...")

            if (state.users.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No other users found.", color = palette.textMuted)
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
        shape = RoundedCornerShape(16.dp),
        color = palette.itemBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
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
private fun ChatScreen(
    state: SafeMessUiState,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onSendAttachment: (android.net.Uri) -> Unit,
    onSaveAttachment: (ChatBubble) -> Unit,
    onStartEdit: (Long) -> Unit,
    onCancelEdit: () -> Unit,
    onDeleteMessage: (Long) -> Unit
) {
    val palette = LocalClayPalette.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onSendAttachment(uri)
    }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.size - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Pinned Full-Width Chat TopBar
        Surface(
            color = palette.card,
            shadowElevation = 4.dp,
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
                            text = "Key: ${state.peerFingerprint.take(14)}...",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = palette.textMuted,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.onlinePillBg,
                    modifier = Modifier.padding(end = 6.dp)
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
                items(state.messages, key = { it.localKey }) { msg ->
                    val isMine = msg.sender == state.username
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isMine && msg.id > 0L && !msg.isDecryptionError) {
                                if (msg.mediaKind == null) {
                                    IconButton(
                                        onClick = {
                                            draft = msg.text
                                            onStartEdit(msg.id)
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = SafeMessIcons.Edit,
                                            contentDescription = "Edit",
                                            tint = palette.textMuted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteMessage(msg.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = SafeMessIcons.Delete,
                                        contentDescription = "Delete",
                                        tint = GoogleRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = when {
                                    msg.isDecryptionError -> palette.offlinePillBg
                                    isMine -> GoogleBlue
                                    else -> palette.receivedBubble
                                },
                                modifier = Modifier.widthIn(max = 260.dp)
                            ) {
                                if (msg.mediaKind == "image" && msg.mediaBase64 != null) {
                                    val imgBmp = remember(msg.mediaBase64) {
                                        runCatching {
                                            val bytes = Base64.decode(msg.mediaBase64, Base64.DEFAULT)
                                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                        }.getOrNull()
                                    }
                                    if (imgBmp != null) {
                                        Column(modifier = Modifier.padding(6.dp)) {
                                            Image(
                                                bitmap = imgBmp,
                                                contentDescription = msg.fileName ?: "Photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(210.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onSaveAttachment(msg) }
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "[Invalid image]",
                                            color = if (isMine) Color.White else palette.textPrimary,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                } else if (msg.mediaKind == "file" && msg.mediaBase64 != null) {
                                    Row(
                                        modifier = Modifier
                                            .clickable { onSaveAttachment(msg) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = SafeMessIcons.Document,
                                            contentDescription = "Document",
                                            tint = if (isMine) Color.White else GoogleBlue,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f, fill = false)) {
                                            Text(
                                                text = msg.fileName ?: "Document",
                                                color = if (isMine) Color.White else palette.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = formatFileSize(msg.fileSize),
                                                color = if (isMine) Color(0xFFDDE8FF) else palette.textMuted,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Icon(
                                            imageVector = SafeMessIcons.Download,
                                            contentDescription = "Save",
                                            tint = if (isMine) Color.White else GoogleBlue,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = msg.text,
                                        color = when {
                                            msg.isDecryptionError -> palette.offlinePillText
                                            isMine -> Color.White
                                            else -> palette.textPrimary
                                        },
                                        fontSize = 14.sp,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${if (isMine) "You" else msg.sender} · ${msg.timestamp}${if (msg.edited) " · edited" else ""}",
                            fontSize = 10.sp,
                            color = palette.textMuted
                        )
                    }
                }
            }

            if (state.editingMessageId != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0x1F4285F4))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Editing message...", color = GoogleBlue, fontSize = 12.sp)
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
                shadowElevation = 6.dp,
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
                        onValueChange = { draft = it },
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
