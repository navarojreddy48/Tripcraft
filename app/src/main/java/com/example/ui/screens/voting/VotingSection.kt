package com.example.ui.screens.voting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.GroupRole
import com.example.data.models.Poll
import com.example.data.models.PollResultsVisibility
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
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoBorder
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SurfaceSubtle
import com.example.utils.Formatters

@Composable
fun VotingSection(
    polls: List<Poll>,
    currentUserId: String,
    currentUserRole: GroupRole,
    isBusy: Boolean,
    onCreatePoll: (String, List<String>, Boolean, Long, PollResultsVisibility, () -> Unit, (String) -> Unit) -> Unit,
    onCastVote: (Poll, String) -> Unit,
    onClosePoll: (String) -> Unit
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Group Voting",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "Decide destinations, restaurants & schedules with deadlines and privacy controls",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
            PrimaryButton(
                text = "New Poll",
                icon = Icons.Outlined.Add,
                onClick = { showCreateDialog = true },
                testTag = "create_poll_button"
            )
        }

        if (polls.isEmpty()) {
            EmptyStateCard(
                title = "No polls yet",
                description = "Create a group poll with optional closing deadlines and result visibility rules.",
                icon = Icons.Outlined.Poll,
                primaryActionLabel = "Create Poll",
                onPrimaryAction = { showCreateDialog = true }
            )
        } else {
            polls.forEach { poll ->
                val canClose = poll.isOpen && (
                    currentUserRole.canManageItineraryAndMovement() ||
                        (poll.createdByUid.isNotBlank() && poll.createdByUid == currentUserId)
                )
                PollCard(
                    poll = poll,
                    canClose = canClose,
                    isBusy = isBusy,
                    onVote = { optionId -> onCastVote(poll, optionId) },
                    onClose = { onClosePoll(poll.id) }
                )
            }
        }
    }

    if (showCreateDialog) {
        CreatePollDialog(
            isSubmitting = isBusy,
            onDismiss = { showCreateDialog = false },
            onCreate = { question, options, allowMultiple, closesAtMillis, visibility, onSuccess, onError ->
                onCreatePoll(question, options, allowMultiple, closesAtMillis, visibility, onSuccess, onError)
            }
        )
    }
}

@Composable
private fun PollCard(
    poll: Poll,
    canClose: Boolean,
    isBusy: Boolean,
    onVote: (String) -> Unit,
    onClose: () -> Unit
) {
    val totalVotes = poll.totalVotes.coerceAtLeast(poll.options.sumOf { it.voteCount })
    val canVote = poll.isOpen
    val showResults = poll.canViewResults()
    val isExpired = poll.isExpired()

    TravelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = poll.question,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "By ${poll.createdByName.ifBlank { "Member" }} • " +
                        (if (showResults) "$totalVotes vote(s) • " else "") +
                        if (poll.allowMultiple) "Multiple choice" else "Single choice",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                label = when {
                    isExpired -> "Expired"
                    poll.isOpen -> "Open"
                    else -> "Closed"
                },
                tone = when {
                    isExpired -> BadgeTone.WARNING
                    poll.isOpen -> BadgeTone.SUCCESS
                    else -> BadgeTone.NEUTRAL
                }
            )
        }

        if (poll.closesAtMillis > 0L || poll.parsedVisibility != PollResultsVisibility.ALWAYS) {
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (poll.closesAtMillis > 0L) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = SecondaryText,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = (if (isExpired) "Closed " else "Closes ") + Formatters.formatMillisShort(poll.closesAtMillis),
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                        )
                    }
                }
                if (poll.parsedVisibility != PollResultsVisibility.ALWAYS) {
                    StatusPill(label = poll.parsedVisibility.label, tone = BadgeTone.PRIMARY)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            poll.options.forEach { option ->
                val pct = if (totalVotes > 0) (option.voteCount.toFloat() / totalVotes.toFloat()).coerceIn(0f, 1f) else 0f
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = canVote && !isBusy) { onVote(option.id) }
                        .testTag("poll_option_${option.id}"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (option.votedByMe) PrimaryIndigoSoft else CardBackground,
                    border = BorderStroke(1.dp, if (option.votedByMe) PrimaryIndigoBorder else BorderSlate)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (option.votedByMe) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = "Your vote",
                                        tint = PrimaryIndigo
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    text = option.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MainText,
                                        fontWeight = if (option.votedByMe) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                )
                            }
                            if (showResults) {
                                Text(
                                    text = "${option.voteCount} (${(pct * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (option.votedByMe) PrimaryIndigo else SecondaryText,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                        if (showResults) {
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(SurfaceSubtle)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(pct)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(PrimaryIndigo)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!showResults) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = SecondaryText,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when (poll.parsedVisibility) {
                        PollResultsVisibility.AFTER_VOTE -> "Results will appear after you cast your vote."
                        PollResultsVisibility.AFTER_CLOSE -> "Results are hidden until this poll closes."
                        PollResultsVisibility.ALWAYS -> ""
                    },
                    style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                )
            }
        }

        if (!poll.allowMultiple && poll.userHasVoted && poll.isOpen) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Tap another option to change your vote while this poll is open.",
                style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
            )
        }

        if (canClose) {
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = "Close Poll",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
                testTag = "close_poll_${poll.id}"
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreatePollDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, List<String>, Boolean, Long, PollResultsVisibility, () -> Unit, (String) -> Unit) -> Unit
) {
    var question by rememberSaveable { mutableStateOf("") }
    var options by rememberSaveable(
        stateSaver = listSaver(
            save = { it },
            restore = { restored -> restored.ifEmpty { listOf("", "") } }
        )
    ) { mutableStateOf(listOf("", "")) }
    var allowMultiple by rememberSaveable { mutableStateOf(false) }
    val deadlineHoursChoices = listOf(0 to "No deadline", 6 to "6 hours", 24 to "24 hours", 72 to "3 days", 168 to "7 days")
    var selectedDeadlineHours by rememberSaveable { mutableIntStateOf(24) }
    var selectedVisibilityName by rememberSaveable { mutableStateOf(PollResultsVisibility.ALWAYS.name) }
    val selectedVisibility = PollResultsVisibility.entries.firstOrNull { it.name == selectedVisibilityName } ?: PollResultsVisibility.ALWAYS
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        containerColor = CardBackground,
        title = {
            Text(
                text = "Create Group Poll",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorText != null) ErrorBanner(message = errorText!!, onDismiss = { errorText = null })
                TravelTextField(
                    value = question,
                    onValueChange = { question = it; errorText = null },
                    label = "Question",
                    placeholder = "Where should we eat dinner tonight?",
                    testTag = "poll_question_input"
                )
                options.forEachIndexed { idx, value ->
                    TravelTextField(
                        value = value,
                        onValueChange = { newVal ->
                            options = options.toMutableList().also { it[idx] = newVal }
                            errorText = null
                        },
                        label = "Option ${idx + 1}",
                        placeholder = "Choice ${idx + 1}",
                        testTag = "poll_option_input_$idx"
                    )
                }
                if (options.size < 6) {
                    TextButton(onClick = { options = options + "" }) {
                        Text("+ Add Option", color = PrimaryIndigo)
                    }
                }

                Text("Closing Deadline", style = MaterialTheme.typography.labelLarge.copy(color = MainText))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    deadlineHoursChoices.forEach { (hours, label) ->
                        FilterChip(
                            selected = selectedDeadlineHours == hours,
                            onClick = { selectedDeadlineHours = hours },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }

                Text("Result Privacy", style = MaterialTheme.typography.labelLarge.copy(color = MainText))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PollResultsVisibility.entries.forEach { visibility ->
                        FilterChip(
                            selected = selectedVisibility == visibility,
                            onClick = { selectedVisibilityName = visibility.name },
                            label = { Text(visibility.label) },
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
                    Text(
                        text = "Allow multiple selections",
                        style = MaterialTheme.typography.bodyMedium.copy(color = MainText)
                    )
                    Switch(
                        checked = allowMultiple,
                        onCheckedChange = { allowMultiple = it },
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
                text = "Create Poll",
                isLoading = isSubmitting,
                enabled = !isSubmitting,
                onClick = {
                    val cleaned = options.map { it.trim() }.filter { it.isNotEmpty() }
                    when {
                        question.isBlank() -> errorText = "Enter a poll question."
                        cleaned.size < 2 -> errorText = "Provide at least 2 voting options."
                        else -> {
                            errorText = null
                            val closesAt = if (selectedDeadlineHours > 0) {
                                System.currentTimeMillis() + selectedDeadlineHours * 3600_000L
                            } else 0L
                            onCreate(
                                question,
                                cleaned,
                                allowMultiple,
                                closesAt,
                                selectedVisibility,
                                onDismiss,
                                { err -> errorText = err }
                            )
                        }
                    }
                },
                testTag = "submit_poll_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}
