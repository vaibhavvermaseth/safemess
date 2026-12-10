package com.safemess.app.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.net.toUri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.safemess.app.BuildConfig
import com.safemess.app.ui.components.AvatarEditorDialog
import com.safemess.app.ui.screens.AppLockOverlay
import com.safemess.app.ui.screens.AuthScreen
import com.safemess.app.ui.screens.ChangePasswordDialog
import com.safemess.app.ui.screens.ChatScreen
import com.safemess.app.ui.screens.ChatsScreen
import com.safemess.app.ui.screens.CreateGroupDialog
import com.safemess.app.ui.screens.DrawerMenuContent
import com.safemess.app.ui.screens.GroupManageSheet
import com.safemess.app.ui.screens.HiddenChatsScreen
import com.safemess.app.ui.screens.MessageInfoBottomSheet
import com.safemess.app.ui.screens.SettingsScreen
import com.safemess.app.ui.screens.StudentHubSheet
import com.safemess.app.ui.screens.UpdateAvailableDialog
import com.safemess.app.ui.theme.SafeMessTheme
import kotlinx.coroutines.launch

@Composable
fun SafeMessApp(vm: SafeMessViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val isDark = when (state.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current

    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var createGroupTarget by remember { mutableStateOf<Pair<Long?, String>?>(null) }
    var showGroupManageSheet by remember { mutableStateOf(false) }
    var showStudentHubSheet by remember { mutableStateOf(false) }
    var snackbarIsError by remember { mutableStateOf(false) }
    var pendingAvatarUriToEdit by remember { mutableStateOf<Uri?>(null) }
    var avatarEditForSignup by remember { mutableStateOf(false) }
    var avatarEditForCreateGroup by remember { mutableStateOf(false) }
    var avatarEditGroupId by remember { mutableStateOf<Long?>(null) }
    var pendingSignupAvatar by remember { mutableStateOf<String?>(null) }
    var pendingCreateGroupAvatar by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) pendingAvatarUriToEdit = uri
    }

    val openAvatarPicker: (Boolean) -> Unit = { forSignup ->
        avatarEditGroupId = null
        avatarEditForCreateGroup = false
        avatarEditForSignup = forSignup
        vm.suppressNextAppLock()
        imagePicker.launch("image/*")
    }

    val openCreateGroupAvatarPicker: () -> Unit = {
        avatarEditGroupId = null
        avatarEditForSignup = false
        avatarEditForCreateGroup = true
        vm.suppressNextAppLock()
        imagePicker.launch("image/*")
    }

    val openGroupAvatarPicker: (Long) -> Unit = { groupId ->
        avatarEditGroupId = groupId
        avatarEditForSignup = false
        avatarEditForCreateGroup = false
        vm.suppressNextAppLock()
        imagePicker.launch("image/*")
    }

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

    LaunchedEffect(state.pendingOAuthBrowserUrl) {
        val url = state.pendingOAuthBrowserUrl
        if (!url.isNullOrBlank()) {
            vm.consumePendingOAuthBrowserUrl()
            vm.suppressNextAppLock()
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
                putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            runCatching { context.startActivity(intent) }.onFailure {
                val fallback = Intent(Intent.ACTION_VIEW, url.toUri())
                if (context !is Activity) fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(fallback) }
            }
        }
    }

    LaunchedEffect(state.statusMessage, state.availableUpdate) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank() && state.availableUpdate == null) {
            snackbarIsError = state.isError
            snackbarHostState.showSnackbar(msg)
            vm.clearStatus()
        }
    }

    LaunchedEffect(state.isAppLocked) {
        if (state.isAppLocked) {
            showChangePasswordDialog = false
            if (drawerState.isOpen) drawerState.close()
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && state.screen == AppScreen.CHAT) {
        vm.backToPeople()
    }

    val openPrivacyPolicy = {
        val intent = Intent(Intent.ACTION_VIEW, "https://safemess.d1vy.in/privacy".toUri()).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
        Unit
    }

    val openDeleteAccountPortal = {
        val intent = Intent(Intent.ACTION_VIEW, "https://safemess.d1vy.in/delete-account".toUri()).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
        Unit
    }

    val copyOwnHandle = {
        val h = state.myHandle.ifBlank { state.username }
        if (h.isNotBlank()) {
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("handle", "@$h")))
                snackbarHostState.showSnackbar("Handle copied: @$h")
            }
        }
    }

    SafeMessTheme(darkTheme = isDark, dynamicColor = true) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = state.screen == AppScreen.PEOPLE,
            drawerContent = {
                if (state.screen != AppScreen.AUTH) {
                    DrawerMenuContent(
                        state = state,
                        isDark = isDark,
                        onToggleTheme = vm::setThemeMode,
                        onAllChats = {
                            if (state.screen == AppScreen.CHAT) vm.backToPeople()
                            else if (state.screen == AppScreen.SETTINGS) vm.closeSettings()
                            scope.launch { drawerState.close() }
                        },
                        onOpenSettings = {
                            vm.refreshBlockedUsers(silent = true)
                            vm.openSettings()
                            scope.launch { drawerState.close() }
                        },
                        onLockNow = {
                            scope.launch { drawerState.close() }
                            vm.lockAppNow()
                        },
                        onCopyHandle = { copyOwnHandle() }
                    )
                }
            }
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .imePadding()
                    ) { data ->
                        key(data) {
                            val offsetX = remember { Animatable(0f) }
                            val fgColor = if (snackbarIsError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.inverseOnSurface
                            }
                            Box(
                                modifier = Modifier
                                    .graphicsLayer {
                                        translationX = offsetX.value
                                        alpha = (1f - (abs(offsetX.value) / 360f)).coerceIn(0f, 1f)
                                    }
                                    .pointerInput(data) {
                                        detectHorizontalDragGestures(
                                            onHorizontalDrag = { _, dragAmount ->
                                                scope.launch {
                                                    offsetX.snapTo(offsetX.value + dragAmount)
                                                }
                                            },
                                            onDragEnd = {
                                                scope.launch {
                                                    if (abs(offsetX.value) > 120f) {
                                                        val target = if (offsetX.value >= 0f) 600f else -600f
                                                        offsetX.animateTo(target, animationSpec = tween(140))
                                                        data.dismiss()
                                                    } else {
                                                        offsetX.animateTo(0f, animationSpec = tween(160))
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                scope.launch {
                                                    offsetX.animateTo(0f, animationSpec = tween(160))
                                                }
                                            }
                                        )
                                    }
                            ) {
                                Snackbar(
                                    containerColor = if (snackbarIsError) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.inverseSurface
                                    },
                                    contentColor = fgColor,
                                    dismissActionContentColor = fgColor,
                                    action = data.visuals.actionLabel?.let { label ->
                                        {
                                            TextButton(onClick = { data.performAction() }) {
                                                Text(label)
                                            }
                                        }
                                    },
                                    dismissAction = {
                                        IconButton(onClick = { data.dismiss() }) {
                                            Icon(
                                                imageVector = SafeMessIcons.Close,
                                                contentDescription = "Dismiss",
                                                tint = fgColor
                                            )
                                        }
                                    }
                                ) {
                                    Text(data.visuals.message)
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    AnimatedContent(
                        targetState = state.screen,
                        transitionSpec = {
                            if (targetState == AppScreen.CHAT) {
                                (slideInHorizontally(animationSpec = tween(240)) { it / 3 } + fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(animationSpec = tween(240)) { -it / 5 } + fadeOut(tween(160)))
                            } else {
                                (slideInHorizontally(animationSpec = tween(240)) { -it / 3 } + fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(animationSpec = tween(240)) { it / 5 } + fadeOut(tween(160)))
                            }
                        },
                        label = "screenTransition"
                    ) { targetScreen ->
                        when (targetScreen) {
                            AppScreen.AUTH -> AuthScreen(
                                serverUrl = state.serverUrl,
                                isBusy = state.isBusy,
                                pendingGoogleSignup = state.pendingGoogleSignup,
                                pendingGoogleKeyUnlock = state.pendingGoogleKeyUnlock,
                                onUpdateServerUrl = vm::updateServerUrl,
                                onLogin = { u, p -> vm.authenticate(u, p, isRegister = false) },
                                onRegister = { u, p ->
                                    val av = pendingSignupAvatar
                                    pendingSignupAvatar = null
                                    vm.authenticate(u, p, isRegister = true, pendingAvatarDataUrl = av)
                                },
                                pendingSignupAvatar = pendingSignupAvatar,
                                onPickSignupAvatar = { openAvatarPicker(true) },
                                googleSignInEnabled = vm::googleSignInEnabled,
                                onGoogleSignIn = vm::startGoogleAuth,
                                onCompleteGoogleSignup = vm::completeGoogleSignup,
                                onUnlockGoogleKeys = vm::unlockGoogleKeys,
                                onDismissGoogleFlow = vm::dismissPendingGoogleFlow,
                                onCheckUsername = vm::checkUsernameAvailability
                            )

                            AppScreen.PEOPLE -> ChatsScreen(
                                state = state,
                                onOpenMenu = { scope.launch { drawerState.open() } },
                                onOpenSettings = {
                                    vm.refreshBlockedUsers(silent = true)
                                    vm.openSettings()
                                },
                                onOpenStudentHub = { showStudentHubSheet = true },
                                onSearchChange = vm::updateSearchQuery,
                                onRefresh = { vm.refreshUsers(silent = false) },
                                onRetryConnection = vm::retryConnection,
                                onAddByHandle = vm::addContactByHandle,
                                onCopyOwnHandle = { copyOwnHandle() },
                                onSelectUser = vm::openConversation,
                                onSelectGroup = vm::openGroupConversation,
                                onToggleGroupExpanded = vm::toggleGroupExpanded,
                                onOpenCreateGroup = { pid, pname -> createGroupTarget = pid to pname },
                                onDeleteGroup = vm::deleteGroupById,
                                onRespondGroupInvite = vm::respondToGroupInvite,
                                onTogglePinChats = vm::togglePinChats,
                                onHideChatsWithCode = vm::hideChatsWithCode,
                                onUnhideChats = vm::unhideChats,
                                onDeleteSelectedChats = vm::deleteSelectedChats,
                                onInviteUsersToGroup = vm::inviteUsersToGroup
                            )

                            AppScreen.SETTINGS -> SettingsScreen(
                                state = state,
                                onBack = vm::closeSettings,
                                onPickAvatar = { openAvatarPicker(false) },
                                onSaveProfile = vm::updateHandleProfile,
                                onSaveServerUrl = vm::updateServerUrl,
                                onOpenChangePassword = { showChangePasswordDialog = true },
                                onLinkGoogle = vm::linkGoogleAccount,
                                onUnlinkGoogle = vm::unlinkGoogleAccount,
                                onToggleOnlinePrivacy = vm::setShowOnlineStatus,
                                onEnableAppLock = vm::enableAppLock,
                                onToggleBiometricLock = vm::setBiometricLockEnabled,
                                onDisableAppLock = vm::disableAppLock,
                                onToggleNotifications = vm::setNotificationsEnabled,
                                onToggleDataSaver = vm::setDataSaverEnabled,
                                onToggleTheme = vm::setThemeMode,
                                onCheckUsername = vm::checkUsernameAvailability,
                                onUnblockUser = vm::unblockPeer,
                                onCheckUpdates = { vm.checkForUpdates(manual = true) },
                                onOpenPrivacy = openPrivacyPolicy,
                                onOpenDeleteAccountPage = openDeleteAccountPortal,
                                onCopyHandle = { copyOwnHandle() },
                                onLogout = vm::logout,
                                onLogoutAll = vm::logoutAllSessions,
                                onDeleteAccount = vm::deleteAccount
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
                                onDeleteMessages = vm::deleteMessages,
                                onToggleReaction = vm::toggleReaction,
                                onTogglePin = vm::togglePin,
                                onStartReply = vm::startReply,
                                onCancelReply = vm::cancelReply,
                                onInspectInfo = vm::inspectMessageInfo,
                                onThreadSearchChange = vm::updateThreadSearch,
                                onTypingChange = vm::notifyTyping,
                                onDisappearTimerChange = vm::setDisappearTimer,
                                onScheduleMessage = vm::scheduleMessage,
                                onCancelScheduledMessage = vm::cancelScheduledMessage,
                                onOpenGroupManage = {
                                    state.activeGroup?.let { g ->
                                        if (g.myRole in listOf("owner", "admin")) vm.loadGroupAuditLogs(g.id)
                                    }
                                    showGroupManageSheet = true
                                },
                                onWillOpenPicker = vm::suppressNextAppLock,
                                onBlockUser = { vm.blockPeer(state.peerUsername) },
                                onReportUser = { reason, details, alsoBlock ->
                                    vm.reportPeer(state.peerUsername, reason, details, alsoBlock)
                                },
                                onConvertMessage = vm::convertBubbleTo
                            )

                            AppScreen.HIDDEN_CHATS -> HiddenChatsScreen(
                                state = state,
                                hiddenUserList = vm.getHiddenUserList(),
                                onBack = vm::closeHiddenChatsVault,
                                onOpenChat = vm::openConversation,
                                onUnhideChat = { u -> vm.unhideChats(setOf(u)) },
                                onChangePin = vm::changeHiddenChatsPin
                            )
                        }
                    }
                }
            }
        }

        if (showStudentHubSheet) {
            StudentHubSheet(
                state = state,
                onRefreshWorkspace = vm::refreshWorkspaceItems,
                onRefreshMarketplace = vm::refreshMarketplace,
                onCreateItem = vm::createWorkspaceItem,
                onToggleItem = vm::toggleWorkspaceItem,
                onDeleteItem = vm::deleteWorkspaceItem,
                onCreateListing = vm::createMarketplaceListing,
                onDeleteListing = vm::deleteMarketplaceListing,
                onMessageSeller = vm::openConversation,
                onDismiss = { showStudentHubSheet = false }
            )
        }

        createGroupTarget?.let { (pid, pname) ->
            CreateGroupDialog(
                parentGroupId = pid,
                parentGroupName = pname,
                avatarData = pendingCreateGroupAvatar,
                onPickAvatar = openCreateGroupAvatarPicker,
                onWillOpenPicker = vm::suppressNextAppLock,
                onDismiss = {
                    pendingCreateGroupAvatar = ""
                    createGroupTarget = null
                },
                onCreate = { name, desc, cat, parentId, perm, slow, bannerUri, avData ->
                    vm.createGroup(name, desc, cat, parentId, perm, slow, bannerUri, avData)
                    pendingCreateGroupAvatar = ""
                    createGroupTarget = null
                }
            )
        }

        if (showGroupManageSheet) {
            state.activeGroup?.let { grp ->
                GroupManageSheet(
                    group = grp,
                    members = state.activeGroupMembers,
                    auditLogs = state.groupAuditLogs,
                    candidateResults = state.groupCandidateResults,
                    myUsername = state.username,
                    onWillOpenPicker = vm::suppressNextAppLock,
                    onEditGroupAvatar = { g -> openGroupAvatarPicker(g.id) },
                    onSearchCandidates = vm::searchGroupCandidates,
                    onSaveSettings = { n, d, perm, slow, bUri ->
                        vm.updateActiveGroupSettings(n, d, perm, slow, bUri)
                    },
                    onAddMember = vm::addMemberToActiveGroup,
                    onSetRole = vm::setGroupMemberRole,
                    onMuteMember = vm::muteGroupMember,
                    onRemoveMember = vm::removeGroupMember,
                    onCreateSubgroup = { pid, pname -> createGroupTarget = pid to pname },
                    onDeleteGroup = {
                        vm.deleteActiveGroup()
                        showGroupManageSheet = false
                    },
                    onDismiss = { showGroupManageSheet = false }
                )
            }
        }

        if (state.isAppLocked) {
            AppLockOverlay(
                username = state.username,
                canUseBiometrics = state.canUseBiometrics,
                biometricEnabled = state.biometricLockEnabled,
                errorText = state.appLockError,
                onUnlockPin = vm::verifyPinAndUnlock,
                onRequestBiometric = vm::promptBiometricUnlock,
                onLogout = vm::logout
            )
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
            MessageInfoBottomSheet(
                info = info,
                onDismiss = vm::dismissMessageInfo
            )
        }

        pendingAvatarUriToEdit?.let { uri ->
            AvatarEditorDialog(
                sourceUri = uri,
                onDismiss = { pendingAvatarUriToEdit = null },
                onApply = { dataUrl ->
                    pendingAvatarUriToEdit = null
                    val grpId = avatarEditGroupId
                    avatarEditGroupId = null
                    val forCreateGrp = avatarEditForCreateGroup
                    avatarEditForCreateGroup = false
                    if (grpId != null) {
                        vm.updateGroupAvatarData(grpId, dataUrl)
                    } else if (forCreateGrp) {
                        pendingCreateGroupAvatar = dataUrl
                    } else if (avatarEditForSignup || state.screen == AppScreen.AUTH) {
                        pendingSignupAvatar = dataUrl
                    } else {
                        vm.updateProfilePictureDataUrl(dataUrl)
                    }
                }
            )
        }

        if (BuildConfig.ENABLE_IN_APP_OTA) {
            state.availableUpdate?.let { update ->
                UpdateAvailableDialog(
                    update = update,
                    isDownloading = state.isDownloadingUpdate,
                    progress = state.updateProgress,
                    errorMessage = if (state.isError) state.statusMessage else null,
                    onDownload = vm::downloadAndInstallUpdate,
                    onDismiss = vm::dismissUpdateDialog
                )
            }
        }
    }
}
