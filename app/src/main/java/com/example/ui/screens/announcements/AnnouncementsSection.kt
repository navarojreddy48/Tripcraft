package com.example.ui.screens.announcements

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.AnnouncementPriority
import com.example.data.models.GroupAnnouncement
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelTextField
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoBorder
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.utils.Formatters
import com.example.viewmodel.GroupDetailUiState

@Composable
fun AnnouncementsSection(
    uiState: GroupDetailUiState,
    currentUserId: String,
    onCreateAnnouncement: (String, String, AnnouncementPriority, Boolean, () -> Unit, (String) -> Unit) -> Unit,
    onUpdateAnnouncement: (String, String, String, AnnouncementPriority, Boolean, () -> Unit, (String) -> Unit) -> Unit,
    onDeleteAnnouncement: (String) -> Unit,
    onMarkRead: (String) -> Unit
) {
    val canManage = uiState.currentUserRole.canManageAnnouncements()
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var editingAnnouncementId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingAnnouncementId by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (canManage) {
            item {
                PrimaryButton(
                    text = "Post Group Announcement",
                    onClick = { showCreateDialog = true },
                    icon = Icons.Outlined.Add,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "create_announcement_button"
                )
            }
        }

        if (uiState.announcements.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Announcements Yet",
                    description = if (canManage) {
                        "Share critical updates like flight changes, meeting points, or hotel check-in details with the group."
                    } else {
                        "Important notices posted by your Admin or Co-admin will appear right here."
                    },
                    icon = Icons.Outlined.Campaign
                )
            }
        } else {
            items(uiState.announcements, key = { it.id }) { ann ->
                val isRead = ann.isReadBy(currentUserId)
                val priorityTone = when (ann.parsedPriority) {
                    AnnouncementPriority.URGENT -> BadgeTone.DANGER
                    AnnouncementPriority.HIGH -> BadgeTone.WARNING
                    AnnouncementPriority.NORMAL -> BadgeTone.PRIMARY
                    AnnouncementPriority.LOW -> BadgeTone.NEUTRAL
                }
                TravelCard(
                    borderColor = if (ann.pinned) PrimaryIndigoBorder else BorderSlate,
                    containerColor = if (ann.pinned) PrimaryIndigoSoft.copy(alpha = 0.25f) else CardBackground
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (ann.pinned) {
                                Icon(
                                    imageVector = Icons.Outlined.PushPin,
                                    contentDescription = "Pinned",
                                    tint = PrimaryIndigo,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            StatusPill(label = ann.parsedPriority.label, tone = priorityTone)
                            if (ann.pinned) {
                                StatusPill(label = "Pinned", tone = BadgeTone.PRIMARY)
                            }
                        }
                        if (canManage) {
                            Row {
                                IconButton(onClick = { editingAnnouncementId = ann.id }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit announcement",
                                        tint = PrimaryIndigo,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { deletingAnnouncementId = ann.id }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete announcement",
                                        tint = DangerRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = ann.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = MainText,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = ann.description,
                        style = MaterialTheme.typography.bodyMedium.copy(color = MainText)
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${ann.createdByName} • ${Formatters.formatRelativeTime(ann.createdAt)} • Read by ${ann.readByUids.size}",
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText),
                            modifier = Modifier.weight(1f)
                        )
                        if (isRead) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Read",
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Read",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = SuccessGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        } else {
                            SecondaryButton(
                                text = "Mark Read",
                                onClick = { onMarkRead(ann.id) },
                                icon = Icons.Outlined.CheckCircle
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showCreateDialog) {
        AnnouncementEditorDialog(
            initial = null,
            isSubmitting = uiState.isBusy,
            onDismiss = { showCreateDialog = false },
            onSave = { title, desc, priority, pinned, onSuccess, onError ->
                onCreateAnnouncement(title, desc, priority, pinned, onSuccess, onError)
            }
        )
    }

    val editingAnnouncement = remember(editingAnnouncementId, uiState.announcements) {
        editingAnnouncementId?.let { id -> uiState.announcements.firstOrNull { it.id == id } }
    }
    editingAnnouncement?.let { existing ->
        AnnouncementEditorDialog(
            initial = existing,
            isSubmitting = uiState.isBusy,
            onDismiss = { editingAnnouncementId = null },
            onSave = { title, desc, priority, pinned, onSuccess, onError ->
                onUpdateAnnouncement(existing.id, title, desc, priority, pinned, onSuccess, onError)
            }
        )
    }

    val deletingAnnouncement = remember(deletingAnnouncementId, uiState.announcements) {
        deletingAnnouncementId?.let { id -> uiState.announcements.firstOrNull { it.id == id } }
    }
    deletingAnnouncement?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingAnnouncementId = null },
            containerColor = CardBackground,
            title = { Text("Delete Announcement?", color = MainText, fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${target.title}\" for all group members?", color = SecondaryText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAnnouncement(target.id)
                        deletingAnnouncementId = null
                    }
                ) {
                    Text("Delete", color = DangerRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAnnouncementId = null }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}

@Composable
private fun AnnouncementEditorDialog(
    initial: GroupAnnouncement?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, AnnouncementPriority, Boolean, () -> Unit, (String) -> Unit) -> Unit
) {
    val key = initial?.id ?: "new"
    var title by rememberSaveable(key) { mutableStateOf(initial?.title.orEmpty()) }
    var description by rememberSaveable(key) { mutableStateOf(initial?.description.orEmpty()) }
    var priorityName by rememberSaveable(key) { mutableStateOf((initial?.parsedPriority ?: AnnouncementPriority.NORMAL).name) }
    val priority = AnnouncementPriority.entries.firstOrNull { it.name == priorityName } ?: AnnouncementPriority.NORMAL
    var pinned by rememberSaveable(key) { mutableStateOf(initial?.pinned ?: false) }
    var errorText by rememberSaveable(key) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        containerColor = CardBackground,
        title = {
            Text(
                text = if (initial == null) "New Announcement" else "Edit Announcement",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorText != null) {
                    ErrorBanner(message = errorText!!, onDismiss = { errorText = null })
                }
                TravelTextField(
                    value = title,
                    onValueChange = { title = it; errorText = null },
                    label = "Title",
                    placeholder = "e.g., Airport Pickup at 6:00 AM",
                    testTag = "announcement_title_input"
                )
                TravelTextField(
                    value = description,
                    onValueChange = { description = it; errorText = null },
                    label = "Message",
                    placeholder = "Provide full details for your travel group",
                    singleLine = false,
                    maxLines = 5,
                    testTag = "announcement_desc_input"
                )
                Text(
                    text = "Priority",
                    style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AnnouncementPriority.entries) { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priorityName = p.name },
                            label = { Text(p.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pin to top & notify group", style = MaterialTheme.typography.bodyMedium.copy(color = MainText))
                    Switch(
                        checked = pinned,
                        onCheckedChange = { pinned = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = PrimaryIndigo
                        )
                    )
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = if (initial == null) "Post" else "Update",
                isLoading = isSubmitting,
                enabled = !isSubmitting && title.isNotBlank() && description.isNotBlank(),
                onClick = {
                    errorText = null
                    onSave(
                        title,
                        description,
                        priority,
                        pinned,
                        onDismiss,
                        { err -> errorText = err }
                    )
                },
                testTag = "save_announcement_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel", color = SecondaryText) }
        }
    )
}
