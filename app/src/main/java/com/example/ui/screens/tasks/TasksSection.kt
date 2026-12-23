package com.example.ui.screens.tasks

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.GroupMember
import com.example.data.models.GroupTask
import com.example.data.models.TaskPriority
import com.example.data.models.TaskStatus
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelDatePickerField
import com.example.ui.components.TravelTextField
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SurfaceSubtle
import com.example.viewmodel.GroupDetailUiState

private enum class TaskFilter(val label: String) {
    ALL("All"),
    MY_TASKS("My Tasks"),
    OPEN("Open"),
    COMPLETED("Completed")
}

@Composable
fun TasksSection(
    uiState: GroupDetailUiState,
    currentUserId: String,
    onCreateTask: (String, String, String, String, String, TaskPriority, () -> Unit, (String) -> Unit) -> Unit,
    onUpdateTask: (String, String, String, String, String, String, TaskPriority, TaskStatus, () -> Unit, (String) -> Unit) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onUpdateTaskStatus: (String, TaskStatus) -> Unit,
    onDeleteTask: (String) -> Unit
) {
    val canManage = uiState.currentUserRole.canManageTasks()
    var filter by remember { mutableStateOf(TaskFilter.ALL) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var editingTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingTaskId by rememberSaveable { mutableStateOf<String?>(null) }

    val filteredTasks = remember(uiState.tasks, filter, currentUserId) {
        when (filter) {
            TaskFilter.ALL -> uiState.tasks
            TaskFilter.MY_TASKS -> uiState.tasks.filter { it.assignedToUid == currentUserId }
            TaskFilter.OPEN -> uiState.tasks.filter { it.parsedStatus == TaskStatus.PENDING || it.parsedStatus == TaskStatus.IN_PROGRESS }
            TaskFilter.COMPLETED -> uiState.tasks.filter { it.parsedStatus == TaskStatus.COMPLETED }
        }
    }
    val completedCount = uiState.tasks.count { it.parsedStatus == TaskStatus.COMPLETED }
    val activeTotal = uiState.tasks.count { it.parsedStatus != TaskStatus.CANCELLED }
    val progress = if (activeTotal > 0) completedCount.toFloat() / activeTotal.toFloat() else 0f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Progress Card
        if (uiState.tasks.isNotEmpty()) {
            item {
                TravelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Trip Task Progress",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MainText,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        StatusPill(
                            label = "$completedCount / $activeTotal Done",
                            tone = if (completedCount == activeTotal && activeTotal > 0) BadgeTone.SUCCESS else BadgeTone.PRIMARY
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = SuccessGreen,
                        trackColor = SurfaceSubtle,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        if (canManage) {
            item {
                PrimaryButton(
                    text = "Assign New Task",
                    onClick = { showCreateDialog = true },
                    icon = Icons.Outlined.Add,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "create_task_button"
                )
            }
        }

        // Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TaskFilter.entries) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryIndigoSoft,
                            selectedLabelColor = PrimaryIndigo
                        )
                    )
                }
            }
        }

        if (filteredTasks.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Tasks in This View",
                    description = if (canManage) {
                        "Assign responsibilities like booking trains, airport cabs, or hotel check-in to group members."
                    } else {
                        "Tasks assigned to you or the group will appear here."
                    },
                    icon = Icons.Outlined.AssignmentTurnedIn
                )
            }
        } else {
            items(filteredTasks, key = { it.id }) { task ->
                val canUpdateStatus = canManage || task.assignedToUid == currentUserId
                val priorityTone = when (task.parsedPriority) {
                    TaskPriority.HIGH -> BadgeTone.DANGER
                    TaskPriority.MEDIUM -> BadgeTone.WARNING
                    TaskPriority.LOW -> BadgeTone.NEUTRAL
                }
                val statusTone = when (task.parsedStatus) {
                    TaskStatus.COMPLETED -> BadgeTone.SUCCESS
                    TaskStatus.IN_PROGRESS -> BadgeTone.PRIMARY
                    TaskStatus.PENDING -> BadgeTone.WARNING
                    TaskStatus.CANCELLED -> BadgeTone.NEUTRAL
                }

                TravelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(label = task.parsedStatus.label, tone = statusTone)
                            StatusPill(label = "${task.parsedPriority.label} Priority", tone = priorityTone)
                        }
                        if (canManage) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { editingTaskId = task.id },
                                    modifier = Modifier.testTag("edit_task_${task.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit task",
                                        tint = PrimaryIndigo,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { deletingTaskId = task.id },
                                    modifier = Modifier.testTag("delete_task_${task.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete task",
                                        tint = DangerRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = MainText,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    if (task.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = task.description,
                            style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.PersonOutline, contentDescription = null, tint = PrimaryIndigo, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = task.assignedToName + if (task.assignedToUid == currentUserId) " (You)" else "",
                                style = MaterialTheme.typography.labelMedium.copy(color = MainText)
                            )
                        }
                        if (task.dueDate.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = SecondaryText, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Due ${task.dueDate}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                                )
                            }
                        }
                    }

                    if (canUpdateStatus) {
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TaskStatus.entries) { status ->
                                FilterChip(
                                    selected = task.parsedStatus == status,
                                    onClick = {
                                        if (task.parsedStatus != status) {
                                            onUpdateTaskStatus(task.id, status)
                                        }
                                    },
                                    label = { Text(status.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryIndigoSoft,
                                        selectedLabelColor = PrimaryIndigo
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showCreateDialog) {
        TaskEditorDialog(
            members = uiState.members,
            existingTask = null,
            isSubmitting = uiState.isBusy,
            onDismiss = { showCreateDialog = false },
            onSave = { title, desc, uid, name, due, priority, _, onSuccess, onError ->
                onCreateTask(title, desc, uid, name, due, priority, onSuccess, onError)
            }
        )
    }

    val editingTask = remember(editingTaskId, uiState.tasks) {
        editingTaskId?.let { id -> uiState.tasks.firstOrNull { it.id == id } }
    }
    editingTask?.let { target ->
        TaskEditorDialog(
            members = uiState.members,
            existingTask = target,
            isSubmitting = uiState.isBusy,
            onDismiss = { editingTaskId = null },
            onSave = { title, desc, uid, name, due, priority, status, onSuccess, onError ->
                onUpdateTask(target.id, title, desc, uid, name, due, priority, status, onSuccess, onError)
            }
        )
    }

    val deletingTask = remember(deletingTaskId, uiState.tasks) {
        deletingTaskId?.let { id -> uiState.tasks.firstOrNull { it.id == id } }
    }
    deletingTask?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTaskId = null },
            containerColor = CardBackground,
            title = { Text("Delete Task?", color = MainText, fontWeight = FontWeight.Bold) },
            text = { Text("Remove task \"${target.title}\"?", color = SecondaryText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTask(target.id)
                        deletingTaskId = null
                    }
                ) { Text("Delete", color = DangerRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deletingTaskId = null }) { Text("Cancel", color = SecondaryText) }
            }
        )
    }
}

@Composable
private fun TaskEditorDialog(
    members: List<GroupMember>,
    existingTask: GroupTask?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, TaskPriority, TaskStatus, () -> Unit, (String) -> Unit) -> Unit
) {
    val formKey = existingTask?.id ?: "new_task"
    var title by rememberSaveable(formKey) { mutableStateOf(existingTask?.title.orEmpty()) }
    var description by rememberSaveable(formKey) { mutableStateOf(existingTask?.description.orEmpty()) }
    var dueDate by rememberSaveable(formKey) { mutableStateOf(existingTask?.dueDate.orEmpty()) }
    var priorityName by rememberSaveable(formKey) { mutableStateOf((existingTask?.parsedPriority ?: TaskPriority.MEDIUM).name) }
    val priority = TaskPriority.entries.firstOrNull { it.name == priorityName } ?: TaskPriority.MEDIUM
    var statusName by rememberSaveable(formKey) { mutableStateOf((existingTask?.parsedStatus ?: TaskStatus.PENDING).name) }
    val status = TaskStatus.entries.firstOrNull { it.name == statusName } ?: TaskStatus.PENDING
    var selectedMemberId by rememberSaveable(formKey, members.firstOrNull()?.userId) {
        mutableStateOf(existingTask?.assignedToUid?.takeIf { it.isNotBlank() } ?: members.firstOrNull()?.userId.orEmpty())
    }
    val selectedMember = members.firstOrNull { it.userId == selectedMemberId } ?: members.firstOrNull()
    var errorText by rememberSaveable(formKey) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        containerColor = CardBackground,
        title = {
            Text(
                text = if (existingTask == null) "Assign Group Task" else "Edit Task",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorText != null) {
                    ErrorBanner(message = errorText!!, onDismiss = { errorText = null })
                }
                TravelTextField(
                    value = title,
                    onValueChange = { title = it; errorText = null },
                    label = "Task Title",
                    placeholder = "e.g., Book self-drive SUV",
                    testTag = "task_title_input"
                )
                TravelTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Details (Optional)",
                    placeholder = "Notes, timing, or budget instructions",
                    singleLine = false,
                    maxLines = 3
                )
                TravelDatePickerField(
                    label = "Due Date (Optional)",
                    value = dueDate,
                    onDateSelected = { dueDate = it },
                    placeholder = "Pick date",
                    allowClear = true,
                    onClear = { dueDate = "" },
                    testTag = "task_due_date_field"
                )
                Text("Assign To", style = MaterialTheme.typography.labelLarge.copy(color = MainText))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(members, key = { it.userId }) { m ->
                        FilterChip(
                            selected = selectedMember?.userId == m.userId,
                            onClick = { selectedMemberId = m.userId },
                            label = { Text(m.name.ifBlank { m.email }) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }
                Text("Priority", style = MaterialTheme.typography.labelLarge.copy(color = MainText))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TaskPriority.entries) { p ->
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
                if (existingTask != null) {
                    Text("Status", style = MaterialTheme.typography.labelLarge.copy(color = MainText))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TaskStatus.entries) { s ->
                            FilterChip(
                                selected = status == s,
                                onClick = { statusName = s.name },
                                label = { Text(s.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryIndigoSoft,
                                    selectedLabelColor = PrimaryIndigo
                                )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = if (existingTask == null) "Assign Task" else "Save Changes",
                isLoading = isSubmitting,
                enabled = !isSubmitting && title.isNotBlank() && selectedMember != null,
                onClick = {
                    val m = selectedMember ?: return@PrimaryButton
                    errorText = null
                    onSave(
                        title,
                        description,
                        m.userId,
                        m.name.ifBlank { m.email },
                        dueDate,
                        priority,
                        status,
                        onDismiss,
                        { err -> errorText = err }
                    )
                },
                testTag = "save_task_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel", color = SecondaryText) }
        }
    )
}
