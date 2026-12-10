package com.safemess.app.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.safemess.app.network.MarketplaceListing
import com.safemess.app.network.WorkspaceItem
import com.safemess.app.ui.SafeMessUiState
import com.safemess.app.ui.theme.LocalMessengerColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudentHubSheet(
    state: SafeMessUiState,
    onRefreshWorkspace: () -> Unit,
    onRefreshMarketplace: () -> Unit,
    onCreateItem: (scopeType: String, scopeId: String, itemType: String, title: String, details: String, subjectTag: String, assignedTo: String?, dueAt: String?) -> Unit,
    onToggleItem: (Long) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onCreateListing: (title: String, desc: String, category: String, listingType: String, priceInr: Int, rentPeriod: String, campus: String) -> Unit,
    onDeleteListing: (Long) -> Unit,
    onMessageSeller: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMessengerColors.current
    var activeTab by remember { mutableIntStateOf(0) } // 0=Reminders/Exams, 1=Tasks, 2=Notes, 3=Marketplace

    var titleDraft by remember { mutableStateOf("") }
    var detailsDraft by remember { mutableStateOf("") }
    var tagDraft by remember { mutableStateOf("") }
    var assigneeDraft by remember { mutableStateOf("") }
    var dueDraft by remember { mutableStateOf("") }

    var mTitle by remember { mutableStateOf("") }
    var mDesc by remember { mutableStateOf("") }
    var mCategory by remember { mutableStateOf("instrument") }
    var mType by remember { mutableStateOf("rent") }
    var mPrice by remember { mutableStateOf("") }
    var mRentPeriod by remember { mutableStateOf("per week") }
    var mCampus by remember { mutableStateOf("GL Bajaj") }

    LaunchedEffect(Unit) {
        onRefreshWorkspace()
        onRefreshMarketplace()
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Student Hub, Tasks & Marketplace", style = MaterialTheme.typography.titleLarge)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = activeTab == 0, onClick = { activeTab = 0 }, label = { Text("Reminders & Exams") })
                FilterChip(selected = activeTab == 1, onClick = { activeTab = 1 }, label = { Text("Tasks") })
                FilterChip(selected = activeTab == 2, onClick = { activeTab = 2 }, label = { Text("Organised Notes") })
                FilterChip(selected = activeTab == 3, onClick = { activeTab = 3 }, label = { Text("Marketplace") })
            }

            HorizontalDivider(color = colors.hairlineDivider)

            if (activeTab in 0..2) {
                val scopeType = when {
                    state.activeGroup != null -> "group"
                    state.peerUsername.isNotBlank() -> "chat"
                    else -> "personal"
                }
                val scopeId = when {
                    state.activeGroup != null -> state.activeGroup.id.toString()
                    state.peerUsername.isNotBlank() -> state.peerUsername
                    else -> state.username
                }
                val targetTypes = when (activeTab) {
                    0 -> setOf("reminder", "assignment", "calendar_event")
                    1 -> setOf("task")
                    else -> setOf("pinned_note", "study_note")
                }
                val createType = when (activeTab) {
                    0 -> "assignment"
                    1 -> "task"
                    else -> "study_note"
                }

                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it.take(160) },
                    label = {
                        Text(
                            when (activeTab) {
                                0 -> "Assignment / Exam title"
                                1 -> "Task title"
                                else -> "Note title"
                            }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = tagDraft,
                        onValueChange = { tagDraft = it.take(40) },
                        label = { Text("Subject / Tag (e.g. DSA)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    if (activeTab == 1) {
                        OutlinedTextField(
                            value = assigneeDraft,
                            onValueChange = { assigneeDraft = it.take(32) },
                            label = { Text("Assign @user") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    } else if (activeTab == 0) {
                        OutlinedTextField(
                            value = dueDraft,
                            onValueChange = { dueDraft = it.take(32) },
                            label = { Text("Due (e.g. 2026-12-20)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = detailsDraft,
                    onValueChange = { detailsDraft = it.take(400) },
                    label = { Text("Details / Content (optional)") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (titleDraft.isNotBlank()) {
                            onCreateItem(
                                scopeType,
                                scopeId,
                                createType,
                                titleDraft.trim(),
                                detailsDraft.trim(),
                                tagDraft.trim(),
                                assigneeDraft.trim().removePrefix("@").ifBlank { null },
                                dueDraft.trim().ifBlank { null }
                            )
                            titleDraft = ""
                            detailsDraft = ""
                            dueDraft = ""
                        }
                    },
                    enabled = titleDraft.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when (activeTab) {
                            0 -> "Add Assignment / Exam Reminder"
                            1 -> "Add / Assign Task"
                            else -> "Save Organised Note"
                        }
                    )
                }

                val filtered = state.workspaceItems.filter { it.itemType in targetTypes }
                if (filtered.isEmpty()) {
                    Text("No items yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filtered.forEach { item ->
                            WorkspaceItemRow(
                                item = item,
                                canDelete = item.createdBy == state.username,
                                onToggle = { onToggleItem(item.id) },
                                onDelete = { onDeleteItem(item.id) }
                            )
                        }
                    }
                }
            } else {
                Text("Buy or Rent Instruments & Academic Gear", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = mTitle,
                    onValueChange = { mTitle = it.take(100) },
                    label = { Text("Item title (e.g. Casio fx-991EX, Drafter)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mType == "rent", onClick = { mType = "rent" }, label = { Text("Rent") })
                    FilterChip(selected = mType == "sell", onClick = { mType = "sell" }, label = { Text("Sell") })
                    listOf("instrument" to "Instrument", "books" to "Books", "electronics" to "Electronics", "lab_gear" to "Lab Gear").forEach { (k, lbl) ->
                        FilterChip(selected = mCategory == k, onClick = { mCategory = k }, label = { Text(lbl) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = mPrice,
                        onValueChange = { mPrice = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("Price (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    if (mType == "rent") {
                        OutlinedTextField(
                            value = mRentPeriod,
                            onValueChange = { mRentPeriod = it.take(30) },
                            label = { Text("Period") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = mCampus,
                        onValueChange = { mCampus = it.take(40) },
                        label = { Text("Campus") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = mDesc,
                    onValueChange = { mDesc = it.take(300) },
                    label = { Text("Condition / details") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onCreateListing(
                            mTitle.trim(),
                            mDesc.trim(),
                            mCategory,
                            mType,
                            mPrice.toIntOrNull() ?: 0,
                            if (mType == "rent") mRentPeriod.trim() else "",
                            mCampus.trim()
                        )
                        mTitle = ""
                        mDesc = ""
                        mPrice = ""
                    },
                    enabled = mTitle.trim().length >= 2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Post to Campus Marketplace")
                }

                Spacer(modifier = Modifier.height(4.dp))
                state.marketplaceListings.forEach { listing ->
                    MarketplaceRow(
                        listing = listing,
                        isMine = listing.seller == state.username,
                        onMessageSeller = {
                            onDismiss()
                            onMessageSeller(listing.seller)
                        },
                        onDelete = { onDeleteListing(listing.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkspaceItemRow(
    item: WorkspaceItem,
    canDelete: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Checkbox(checked = item.completed, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None
                )
                val meta = buildList {
                    add(item.itemType.replace('_', ' '))
                    if (item.subjectTag.isNotBlank()) add("#${item.subjectTag}")
                    if (!item.assignedTo.isNullOrBlank()) add("-> @${item.assignedTo}")
                    if (!item.dueAt.isNullOrBlank()) add("Due: ${item.dueAt}")
                }.joinToString(" · ")
                Text(text = meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                if (item.details.isNotBlank()) {
                    Text(text = item.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (canDelete) {
                TextButton(onClick = onDelete) { Text("Del", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun MarketplaceRow(
    listing: MarketplaceListing,
    isMine: Boolean,
    onMessageSeller: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(listing.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    text = if (listing.listingType == "rent") "₹${listing.priceInr} ${listing.rentPeriod}".trim() else "₹${listing.priceInr}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${listing.listingType.uppercase()} · ${listing.category} · ${listing.campus.ifBlank { "Campus" }} · @${listing.sellerHandle.ifBlank { listing.seller }}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (listing.description.isNotBlank()) {
                Text(listing.description, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (isMine) {
                    TextButton(onClick = onDelete) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                } else {
                    OutlinedButton(onClick = onMessageSeller) { Text("Chat with @${listing.seller}") }
                }
            }
        }
    }
}
