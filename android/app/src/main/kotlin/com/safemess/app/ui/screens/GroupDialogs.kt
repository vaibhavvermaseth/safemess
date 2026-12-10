package com.safemess.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.safemess.app.network.GroupAuditLogItem
import com.safemess.app.network.GroupMemberItem
import com.safemess.app.network.GroupSummary
import com.safemess.app.network.UserSummary
import com.safemess.app.ui.components.AvatarCircle
import com.safemess.app.ui.components.formatLocalDateTime
import com.safemess.app.ui.theme.LocalMessengerColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateGroupDialog(
    parentGroupId: Long?,
    parentGroupName: String,
    avatarData: String = "",
    onPickAvatar: () -> Unit = {},
    onWillOpenPicker: () -> Unit,
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, category: String, parentId: Long?, postPerm: String, slowmode: Int, bannerUri: Uri?, avatarData: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("college") }
    var postPerm by remember { mutableStateOf("everyone") }
    var slowmode by remember { mutableStateOf(0) }
    var bannerUri by remember { mutableStateOf<Uri?>(null) }

    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) bannerUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (parentGroupId != null) "New Subgroup in \"$parentGroupName\""
                else "Create Group"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPickAvatar() }
                ) {
                    AvatarCircle(
                        username = name.ifBlank { "G" },
                        avatarDataUrl = avatarData,
                        size = 48.dp
                    )
                    Text(
                        text = if (avatarData.isNotBlank()) "Group/Subgroup Photo Ready (Tap to change)" else "Tap to set Group/Subgroup Profile Pic",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Group name (e.g. GL Bajaj, Cousins)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it.take(240) },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("college" to "College", "home" to "Home", "hostel" to "Hostel", "project" to "Project", "general" to "General").forEach { (k, lbl) ->
                        FilterChip(selected = category == k, onClick = { category = k }, label = { Text(lbl) })
                    }
                }
                Text("Who can message", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = postPerm == "everyone", onClick = { postPerm = "everyone" }, label = { Text("Everyone") })
                    FilterChip(selected = postPerm == "admins_only", onClick = { postPerm = "admins_only" }, label = { Text("Owners & Admins") })
                }
                OutlinedButton(
                    onClick = {
                        onWillOpenPicker()
                        bannerPicker.launch("image/*")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (bannerUri != null) "Banner selected (1200×400)" else "Pick Banner Image (optional)")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), desc.trim(), category, parentGroupId, postPerm, slowmode, bannerUri, avatarData) },
                enabled = name.trim().length >= 2
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroupManageSheet(
    group: GroupSummary,
    members: List<GroupMemberItem>,
    auditLogs: List<GroupAuditLogItem>,
    candidateResults: List<UserSummary>,
    myUsername: String,
    onWillOpenPicker: () -> Unit,
    onEditGroupAvatar: (GroupSummary) -> Unit,
    onSearchCandidates: (String) -> Unit,
    onSaveSettings: (name: String, desc: String, postPerm: String?, slowmode: Int, bannerUri: Uri?) -> Unit,
    onAddMember: (username: String, role: String) -> Unit,
    onSetRole: (username: String, role: String) -> Unit,
    onMuteMember: (username: String, minutes: Int) -> Unit,
    onRemoveMember: (username: String) -> Unit,
    onCreateSubgroup: (parentId: Long, parentName: String) -> Unit,
    onDeleteGroup: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMessengerColors.current
    val isOwner = group.myRole == "owner"
    val isMod = isOwner || group.myRole == "admin"

    var nameDraft by remember(group.id, group.name) { mutableStateOf(group.name) }
    var descDraft by remember(group.id, group.description) { mutableStateOf(group.description) }
    var permDraft by remember(group.id, group.postPermission) { mutableStateOf(group.postPermission) }
    var slowDraft by remember(group.id, group.slowmodeSeconds) { mutableStateOf(group.slowmodeSeconds) }
    var bannerUri by remember { mutableStateOf<Uri?>(null) }
    var addHandleDraft by remember { mutableStateOf("") }
    var addRoleDraft by remember { mutableStateOf("member") }

    LaunchedEffect(group.id, members.size) {
        onSearchCandidates(addHandleDraft)
    }

    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) bannerUri = uri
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AvatarCircle(
                    username = group.name,
                    avatarDataUrl = group.avatarData,
                    size = 52.dp,
                    modifier = if (isMod) Modifier.clickable { onEditGroupAvatar(group) } else Modifier
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${group.name} (${group.myRole.uppercase()})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isMod) {
                        Text(
                            text = "Tap photo to edit group profile pic",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onEditGroupAvatar(group) }
                        )
                    }
                }
            }

            if (isMod) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(60) },
                    label = { Text("Group name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = descDraft,
                    onValueChange = { descDraft = it.take(240) },
                    label = { Text("Description") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (isOwner) {
                    Text("Who can message", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = permDraft == "everyone", onClick = { permDraft = "everyone" }, label = { Text("Everyone") })
                        FilterChip(selected = permDraft == "admins_only", onClick = { permDraft = "admins_only" }, label = { Text("Owners & Admins") })
                    }
                }
                Text("Slowmode", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Off", 5 to "5s", 15 to "15s", 30 to "30s", 60 to "1m").forEach { (s, lbl) ->
                        FilterChip(selected = slowDraft == s, onClick = { slowDraft = s }, label = { Text(lbl) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            onWillOpenPicker()
                            bannerPicker.launch("image/*")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (bannerUri != null) "Banner Ready" else "Change Banner")
                    }
                    Button(
                        onClick = { onSaveSettings(nameDraft, descDraft, if (isOwner) permDraft else null, slowDraft, bannerUri) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save")
                    }
                }

                HorizontalDivider(color = colors.hairlineDivider)
                Text("Invite Member or Create Subgroup", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = addHandleDraft,
                        onValueChange = {
                            addHandleDraft = it
                            onSearchCandidates(it)
                        },
                        label = { Text("Search @username to invite") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (addHandleDraft.isNotBlank()) {
                                onAddMember(addHandleDraft, addRoleDraft)
                                addHandleDraft = ""
                                onSearchCandidates("")
                            }
                        }
                    ) {
                        Text("Invite")
                    }
                }
                if (candidateResults.isNotEmpty()) {
                    Text(
                        text = if (addHandleDraft.isBlank()) "Recommended (recent chats & contacts)" else "Matching @usernames",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        candidateResults.take(6).forEach { cand ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onAddMember(cand.username, addRoleDraft)
                                        addHandleDraft = ""
                                        onSearchCandidates("")
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    AvatarCircle(
                                        username = cand.displayName.ifBlank { cand.username },
                                        avatarDataUrl = cand.avatar,
                                        size = 34.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cand.displayName.ifBlank { "@${cand.handle.ifBlank { cand.username }}" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "@${cand.handle.ifBlank { cand.username }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "Invite",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
                if (isOwner) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = addRoleDraft == "member", onClick = { addRoleDraft = "member" }, label = { Text("As Member") })
                        FilterChip(selected = addRoleDraft == "admin", onClick = { addRoleDraft = "admin" }, label = { Text("As Admin") })
                    }
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onCreateSubgroup(group.id, group.name)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("+ Create Subgroup Inside \"${group.name}\"")
                }
            }

            HorizontalDivider(color = colors.hairlineDivider)
            Text("Members (${members.size})", style = MaterialTheme.typography.titleSmall)
            members.forEach { m ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val pendingSuffix = if (m.status == "pending") " · PENDING INVITE" else ""
                        Text(
                            text = "@${m.handle.ifBlank { m.username }} · ${m.role.uppercase()}$pendingSuffix",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        if (m.mutedUntil != null) {
                            Text("Muted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (isMod && m.username != group.owner && m.username != myUsername) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (isOwner) {
                                TextButton(onClick = { onSetRole(m.username, if (m.role == "admin") "member" else "admin") }) {
                                    Text(if (m.role == "admin") "Demote" else "Admin")
                                }
                            }
                            TextButton(onClick = { onMuteMember(m.username, if (m.mutedUntil != null) 0 else 15) }) {
                                Text(if (m.mutedUntil != null) "Unmute" else "Mute")
                            }
                            TextButton(onClick = { onRemoveMember(m.username) }) {
                                Text("Kick", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            if (isMod && auditLogs.isNotEmpty()) {
                HorizontalDivider(color = colors.hairlineDivider)
                Text("Monitoring Log (Who Sent & Deleted)", style = MaterialTheme.typography.titleSmall)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    auditLogs.take(40).forEach { log ->
                        val target = log.targetUser?.let { " -> @$it" }.orEmpty()
                        val msgTag = log.messageId?.let { " [msg #$it]" }.orEmpty()
                        val ts = formatLocalDateTime(log.createdAt)
                        Text(
                            text = "${log.action}: @${log.actor}$target$msgTag ($ts)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            if (isOwner) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onDeleteGroup()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Delete Group & Subgroups")
                }
            } else {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onRemoveMember(myUsername)
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Leave Group")
                }
            }
        }
    }
}
