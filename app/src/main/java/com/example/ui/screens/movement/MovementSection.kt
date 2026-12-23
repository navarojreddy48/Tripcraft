package com.example.ui.screens.movement

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.models.GroupRole
import com.example.data.models.ItineraryDay
import com.example.data.models.MovementRecord
import com.example.data.models.StartMovementRequest
import com.example.data.models.TravelGroup
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoBorder
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters
import com.example.utils.LinkedItineraryState
import com.example.utils.MovementItineraryPlanner
import com.example.utils.ResolvedMovementDestination

@Composable
fun MovementSection(
    group: TravelGroup?,
    itineraryDays: List<ItineraryDay>,
    activeMovement: MovementRecord?,
    history: List<MovementRecord>,
    currentUserRole: GroupRole,
    isOnline: Boolean,
    isBusy: Boolean,
    onStartMovement: (StartMovementRequest) -> Unit,
    onEndMovement: (String, Boolean) -> Unit,
    onOpenItinerary: () -> Unit
) {
    val canManage = currentUserRole.canManageItineraryAndMovement()
    var showStartSheet by rememberSaveable { mutableStateOf(false) }
    var movementToEndId by rememberSaveable { mutableStateOf<String?>(null) }
    val movementToEnd = remember(movementToEndId, activeMovement, history) {
        movementToEndId?.let { id ->
            activeMovement?.takeIf { it.id == id } ?: history.firstOrNull { it.id == id }
        }
    }

    val selectionDefaults = remember(itineraryDays, history, group?.startDate) {
        MovementItineraryPlanner.computeSelectionDefaults(
            days = itineraryDays,
            movementHistory = history,
            tripStartDateIso = group?.startDate
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Group Movement",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "Itinerary-linked transit tracking shared across all group members",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
            if (canManage && activeMovement?.isOngoing != true && selectionDefaults.hasAnyItinerary) {
                Spacer(Modifier.width(10.dp))
                PrimaryButton(
                    text = "Start",
                    icon = Icons.Outlined.PlayArrow,
                    enabled = isOnline && !isBusy,
                    onClick = { showStartSheet = true },
                    testTag = "start_movement_button"
                )
            }
        }

        if (!isOnline) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = WarningSoft,
                border = androidx.compose.foundation.BorderStroke(1.dp, WarningAmber.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = "Offline status",
                        tint = WarningAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Offline mode: showing cached movement status. Reconnect to start or end a movement.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MainText)
                    )
                }
            }
        }

        // Ongoing Movement Card (strictly 1 active movement at a time)
        if (activeMovement != null && activeMovement.isOngoing) {
            val resolvedDest = remember(activeMovement, itineraryDays) {
                MovementItineraryPlanner.resolveMovementDestination(activeMovement, itineraryDays)
            }
            ActiveMovementCard(
                movement = activeMovement,
                resolvedDest = resolvedDest,
                canManage = canManage,
                isOnline = isOnline,
                isBusy = isBusy,
                onEndClick = { movementToEndId = activeMovement.id }
            )
        } else if (!selectionDefaults.hasAnyItinerary) {
            EmptyStateCard(
                title = "No itinerary destinations yet",
                description = if (canManage) {
                    "Movement tracking pulls starting locations and destinations directly from your group's itinerary. Add stops in the Itinerary tab first."
                } else {
                    "Once your Admin or Co-admin adds itinerary destinations and starts a transit leg, live status appears here."
                },
                icon = Icons.AutoMirrored.Outlined.EventNote,
                primaryActionLabel = if (canManage) "Open Itinerary" else null,
                onPrimaryAction = if (canManage) onOpenItinerary else null
            )
        } else {
            val nextRecommended = selectionDefaults.recommendedDestination
            val description = if (canManage) {
                if (nextRecommended != null) {
                    "Next recommended destination: ${MovementItineraryPlanner.displayLocationLabel(nextRecommended)} (Day ${nextRecommended.dayNumber}). Start a movement when the group departs."
                } else {
                    "All planned stops are completed or skipped. You can still start a movement between any itinerary stops."
                }
            } else {
                "When your Admin or Co-admin starts a transit leg from the itinerary, live movement details appear here."
            }
            EmptyStateCard(
                title = "No ongoing movement",
                description = description,
                icon = Icons.Outlined.DirectionsBus,
                primaryActionLabel = if (canManage) "Start Movement" else null,
                onPrimaryAction = if (canManage && isOnline) {
                    { showStartSheet = true }
                } else null
            )
        }

        // Chronological Movement History
        if (history.isNotEmpty()) {
            SectionHeader(title = "Movement History (${history.size})")
            history.forEach { record ->
                val resolved = remember(record, itineraryDays) {
                    MovementItineraryPlanner.resolveMovementDestination(record, itineraryDays)
                }
                MovementHistoryCard(
                    record = record,
                    resolvedDest = resolved
                )
            }
        }
    }

    if (showStartSheet) {
        StartMovementSheet(
            itineraryDays = itineraryDays,
            movementHistory = history,
            tripStartDateIso = group?.startDate,
            isOnline = isOnline,
            isSubmitting = isBusy,
            onDismiss = { showStartSheet = false },
            onOpenItinerary = onOpenItinerary,
            onStart = { request ->
                onStartMovement(request)
                showStartSheet = false
            }
        )
    }

    val endingMovement = movementToEnd
    if (endingMovement != null) {
        val resolved = remember(endingMovement, itineraryDays) {
            MovementItineraryPlanner.resolveMovementDestination(endingMovement, itineraryDays)
        }
        EndMovementConfirmationDialog(
            movement = endingMovement,
            resolvedDest = resolved,
            isBusy = isBusy,
            onDismiss = { movementToEndId = null },
            onConfirmEnd = { markCompleted ->
                onEndMovement(endingMovement.id, markCompleted)
                movementToEndId = null
            }
        )
    }
}

@Composable
private fun ActiveMovementCard(
    movement: MovementRecord,
    resolvedDest: ResolvedMovementDestination,
    canManage: Boolean,
    isOnline: Boolean,
    isBusy: Boolean,
    onEndClick: () -> Unit
) {
    TravelCard(
        containerColor = PrimaryIndigoSoft,
        borderColor = PrimaryIndigoBorder,
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.testTag("active_movement_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(CardBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DirectionsBus,
                        contentDescription = "Active movement",
                        tint = PrimaryIndigo,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "In Transit",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = PrimaryIndigo,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    if (resolvedDest.dayNumber != null) {
                        Text(
                            text = "Itinerary Day ${resolvedDest.dayNumber}",
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                        )
                    }
                }
            }
            StatusPill(label = "Ongoing", tone = BadgeTone.PRIMARY)
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("From", style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText))
                Text(
                    text = movement.origin,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MainText,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "to",
                tint = PrimaryIndigo,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("Destination", style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText))
                Text(
                    text = movement.destination,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MainText,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        // Associated Itinerary Activity Banner
        if (resolvedDest.state != LinkedItineraryState.UNLINKED) {
            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = CardBackground,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderSlate)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Linked Itinerary Activity",
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                        )
                        Text(
                            text = resolvedDest.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MainText,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            resolvedDest.dayNumber?.let { add("Day $it") }
                            resolvedDest.plannedTime?.takeIf { it.isNotBlank() }?.let { add("Planned $it") }
                        }.joinToString(" • ")
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    LinkedStatePill(resolvedDest.state)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        MovementRoutePreviewCard(
            originLabel = movement.origin,
            destinationLabel = movement.destination,
            originLat = movement.originLatitude,
            originLng = movement.originLongitude,
            destLat = movement.destinationLatitude,
            destLng = movement.destinationLongitude,
            distanceKm = movement.estimatedDistanceKm,
            durationMinutes = movement.estimatedDurationMinutes
        )

        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = "Started time",
                tint = SecondaryText,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Started ${Formatters.shortTimestamp(movement.startedAt)} by ${movement.startedByName.ifBlank { "Leader" }}",
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
        }
        if (!movement.notes.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = movement.notes,
                style = MaterialTheme.typography.bodySmall.copy(color = MainText)
            )
        }

        if (canManage) {
            Spacer(Modifier.height(14.dp))
            PrimaryButton(
                text = "End Movement (Arrived)",
                icon = Icons.Outlined.StopCircle,
                isLoading = isBusy,
                enabled = isOnline && !isBusy,
                onClick = onEndClick,
                modifier = Modifier.fillMaxWidth(),
                testTag = "end_movement_button"
            )
        }
    }
}

@Composable
private fun MovementHistoryCard(
    record: MovementRecord,
    resolvedDest: ResolvedMovementDestination
) {
    TravelCard(
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.testTag("movement_history_card_${record.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${record.origin} → ${record.destination}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MainText,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                if (resolvedDest.dayNumber != null || !record.destinationTitle.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    val itineraryLabel = buildList {
                        resolvedDest.dayNumber?.let { add("Day $it") }
                        if (resolvedDest.state != LinkedItineraryState.UNLINKED) {
                            add(resolvedDest.displayName)
                        }
                        resolvedDest.plannedTime?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }.joinToString(" • ")
                    if (itineraryLabel.isNotBlank()) {
                        Text(
                            text = itineraryLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = PrimaryIndigo,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                label = if (record.isOngoing) "Ongoing" else "Completed",
                tone = if (record.isOngoing) BadgeTone.PRIMARY else BadgeTone.SUCCESS
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = buildString {
                append("By ${record.startedByName.ifBlank { "Leader" }}")
                append(" • Started ${Formatters.shortTimestamp(record.startedAt)}")
                if (!record.endedAt.isNullOrBlank()) {
                    append(" • Ended ${Formatters.shortTimestamp(record.endedAt)}")
                }
            },
            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
        )

        if (record.estimatedDistanceKm != null || record.estimatedDurationMinutes != null) {
            Spacer(Modifier.height(4.dp))
            val est = buildList {
                record.estimatedDistanceKm?.let { add(MovementItineraryPlanner.formatDistanceKm(it)) }
                record.estimatedDurationMinutes?.let { add("~${MovementItineraryPlanner.formatDurationMinutes(it)}") }
            }.joinToString(" • ")
            Text(
                text = est,
                style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
            )
        }

        if (!record.notes.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = record.notes,
                style = MaterialTheme.typography.bodySmall.copy(color = MainText)
            )
        }
    }
}

@Composable
private fun EndMovementConfirmationDialog(
    movement: MovementRecord,
    resolvedDest: ResolvedMovementDestination,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmEnd: (Boolean) -> Unit
) {
    // Explicit opt-in only — never auto-mark an itinerary item as completed without user confirmation
    var markDestinationCompleted by rememberSaveable(movement.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = "End Active Movement?",
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MainText,
                    fontWeight = FontWeight.Bold
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Confirm arrival for ${movement.origin} → ${movement.destination}. This will record the end time and mark the movement as Completed.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = MainText)
                )

                HorizontalDivider(color = BorderSlate)

                when (resolvedDest.state) {
                    LinkedItineraryState.PLANNED -> {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { markDestinationCompleted = !markDestinationCompleted }
                                .testTag("end_movement_mark_completed_checkbox"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (markDestinationCompleted) SuccessSoft else PrimaryBackground,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (markDestinationCompleted) SuccessGreen.copy(alpha = 0.45f) else BorderSlate
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = markDestinationCompleted,
                                    onCheckedChange = { markDestinationCompleted = it },
                                    colors = CheckboxDefaults.colors(checkedColor = SuccessGreen)
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Also mark \"${resolvedDest.displayName}\" as Completed",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MainText,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Text(
                                        text = buildString {
                                            resolvedDest.dayNumber?.let { append("Day $it • ") }
                                            append("Optional — leave unchecked to keep it Planned.")
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                                    )
                                }
                            }
                        }
                    }

                    LinkedItineraryState.COMPLETED -> {
                        InfoNoticeRow(
                            text = "\"${resolvedDest.displayName}\" is already marked Completed in the itinerary and will remain unchanged."
                        )
                    }

                    LinkedItineraryState.SKIPPED -> {
                        InfoNoticeRow(
                            text = "\"${resolvedDest.displayName}\" is marked Skipped in the itinerary. Its status will be preserved."
                        )
                    }

                    LinkedItineraryState.REMOVED -> {
                        InfoNoticeRow(
                            text = "The linked itinerary stop was removed after this movement started. Movement history will still be preserved."
                        )
                    }

                    LinkedItineraryState.UNLINKED -> Unit
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Complete Movement",
                isLoading = isBusy,
                onClick = {
                    val shouldMark = resolvedDest.state == LinkedItineraryState.PLANNED && markDestinationCompleted
                    onConfirmEnd(shouldMark)
                },
                testTag = "confirm_end_movement_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

@Composable
private fun InfoNoticeRow(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = PrimaryBackground,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSlate)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = "Itinerary status info",
                tint = SecondaryText,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
        }
    }
}

@Composable
private fun LinkedStatePill(state: LinkedItineraryState) {
    when (state) {
        LinkedItineraryState.PLANNED -> StatusPill(label = "Planned", tone = BadgeTone.PRIMARY)
        LinkedItineraryState.COMPLETED -> StatusPill(label = "Completed", tone = BadgeTone.SUCCESS)
        LinkedItineraryState.SKIPPED -> StatusPill(label = "Skipped", tone = BadgeTone.WARNING)
        LinkedItineraryState.REMOVED -> StatusPill(label = "Removed", tone = BadgeTone.NEUTRAL)
        LinkedItineraryState.UNLINKED -> Unit
    }
}
