package com.example.ui.screens.movement

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FreeBreakfast
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.LunchDining
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.models.ItineraryDay
import com.example.data.models.ItineraryItem
import com.example.data.models.ItineraryItemStatus
import com.example.data.models.ItineraryItemType
import com.example.data.models.MovementRecord
import com.example.data.models.StartMovementRequest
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
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoBorder
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.ItineraryDayGroup
import com.example.utils.MovementItineraryPlanner

@Composable
fun MovementRoutePreviewCard(
    originLabel: String,
    destinationLabel: String,
    originLat: Double?,
    originLng: Double?,
    destLat: Double?,
    destLng: Double?,
    distanceKm: Double?,
    durationMinutes: Int?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasCoords = originLat != null && originLng != null &&
        destLat != null && destLng != null &&
        originLat in -90.0..90.0 && originLng in -180.0..180.0 &&
        destLat in -90.0..90.0 && destLng in -180.0..180.0

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CardBackground,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (hasCoords) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PrimaryBackground)
                        .border(1.dp, BorderSlate, RoundedCornerShape(10.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val gridStep = 28.dp.toPx()
                        var x = gridStep
                        while (x < size.width) {
                            drawLine(
                                color = BorderSlate.copy(alpha = 0.45f),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 1f
                            )
                            x += gridStep
                        }
                        var y = gridStep
                        while (y < size.height) {
                            drawLine(
                                color = BorderSlate.copy(alpha = 0.45f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1f
                            )
                            y += gridStep
                        }

                        val padX = 36.dp.toPx()
                        val padY = 24.dp.toPx()
                        val minLat = minOf(originLat, destLat)
                        val maxLat = maxOf(originLat, destLat)
                        val minLng = minOf(originLng, destLng)
                        val maxLng = maxOf(originLng, destLng)
                        val spanLat = (maxLat - minLat).takeIf { it > 0.0005 } ?: 0.01
                        val spanLng = (maxLng - minLng).takeIf { it > 0.0005 } ?: 0.01

                        fun toCanvas(lat: Double, lng: Double): Offset {
                            val normX = ((lng - minLng) / spanLng).toFloat().coerceIn(0f, 1f)
                            val normY = (1.0 - ((lat - minLat) / spanLat)).toFloat().coerceIn(0f, 1f)
                            return Offset(
                                x = padX + normX * (size.width - padX * 2f),
                                y = padY + normY * (size.height - padY * 2f)
                            )
                        }

                        val startPt = toCanvas(originLat, originLng)
                        val endPt = toCanvas(destLat, destLng)

                        drawLine(
                            color = PrimaryIndigo,
                            start = startPt,
                            end = endPt,
                            strokeWidth = 3.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                        )
                        // Origin pin (emerald)
                        drawCircle(color = CardBackground, radius = 9.dp.toPx(), center = startPt)
                        drawCircle(color = SuccessGreen, radius = 6.5.dp.toPx(), center = startPt)
                        // Destination pin (indigo)
                        drawCircle(color = CardBackground, radius = 10.dp.toPx(), center = endPt)
                        drawCircle(color = PrimaryIndigo, radius = 7.dp.toPx(), center = endPt)
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CardBackground.copy(alpha = 0.92f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Route,
                            contentDescription = "Route preview",
                            tint = PrimaryIndigo,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Route Preview",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MainText,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (distanceKm != null || durationMinutes != null) {
                        val metrics = buildList {
                            if (distanceKm != null) add(MovementItineraryPlanner.formatDistanceKm(distanceKm))
                            if (durationMinutes != null) add("~${MovementItineraryPlanner.formatDurationMinutes(durationMinutes)}")
                        }.joinToString(" • ")
                        Text(
                            text = metrics,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = MainText,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "Estimated surface transit",
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOff,
                                contentDescription = "No coordinates",
                                tint = SecondaryText,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Distance unavailable (coordinates not pinned)",
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))
                SecondaryButton(
                    text = "Directions",
                    icon = Icons.Outlined.Directions,
                    onClick = {
                        val url = MovementItineraryPlanner.googleMapsDirectionsUrl(
                            originName = originLabel,
                            originLat = originLat,
                            originLng = originLng,
                            destName = destinationLabel,
                            destLat = destLat,
                            destLng = destLng
                        )
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                        }
                    },
                    testTag = "movement_google_maps_button"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartMovementSheet(
    itineraryDays: List<ItineraryDay>,
    movementHistory: List<MovementRecord>,
    tripStartDateIso: String?,
    isOnline: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onOpenItinerary: () -> Unit,
    onStart: (StartMovementRequest) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaults = remember(itineraryDays, movementHistory, tripStartDateIso) {
        MovementItineraryPlanner.computeSelectionDefaults(
            days = itineraryDays,
            movementHistory = movementHistory,
            tripStartDateIso = tripStartDateIso
        )
    }

    val allStops = remember(itineraryDays) { itineraryDays.flatMap { it.items } }
    var selectedOriginId by rememberSaveable(defaults.defaultOrigin?.id) {
        mutableStateOf(defaults.defaultOrigin?.id)
    }
    var selectedDestinationId by rememberSaveable(defaults.recommendedDestination?.id) {
        mutableStateOf(defaults.recommendedDestination?.id)
    }
    val selectedOrigin = remember(selectedOriginId, allStops, defaults.defaultOrigin) {
        allStops.firstOrNull { it.id == selectedOriginId } ?: defaults.defaultOrigin
    }
    val selectedDestination = remember(selectedDestinationId, allStops, defaults.recommendedDestination) {
        if (selectedDestinationId == "__NONE__") null
        else allStops.firstOrNull { it.id == selectedDestinationId } ?: defaults.recommendedDestination
    }
    var notes by rememberSaveable { mutableStateOf("") }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerModeName by rememberSaveable { mutableStateOf<String?>(null) }
    val pickerMode = pickerModeName?.let { name -> StopPickerMode.entries.firstOrNull { it.name == name } }

    val recommendedForCurrentOrigin = remember(itineraryDays, selectedOrigin, defaults.currentDayNumber) {
        MovementItineraryPlanner.recommendedDestination(
            days = itineraryDays,
            selectedOrigin = selectedOrigin,
            currentDayNumber = defaults.currentDayNumber
        )
    }
    val routeEstimate = remember(selectedOrigin, selectedDestination) {
        MovementItineraryPlanner.estimateRoute(selectedOrigin, selectedDestination)
    }
    val sameLocationSelected = MovementItineraryPlanner.isSameLocation(selectedOrigin, selectedDestination)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("start_movement_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Start Group Movement",
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = MainText,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "Select departure and destination directly from your trip itinerary",
                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = SecondaryText)
                }
            }

            if (!isOnline) {
                ErrorBanner(message = "You appear to be offline. Reconnect to start a group movement.")
            }
            validationError?.let { err ->
                ErrorBanner(message = err)
            }

            if (!defaults.hasAnyItinerary) {
                EmptyStateCard(
                    title = "No itinerary destinations yet",
                    description = "Add stops to your group itinerary first so movement legs stay linked to your planned schedule.",
                    icon = Icons.AutoMirrored.Outlined.EventNote,
                    primaryActionLabel = "Open Itinerary",
                    onPrimaryAction = {
                        onDismiss()
                        onOpenItinerary()
                    }
                )
            } else {
                if (defaults.allItemsFinished) {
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
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "All destinations completed",
                                tint = WarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "All itinerary stops are completed or skipped. You can still select any stop below for return or repeat transit.",
                                style = MaterialTheme.typography.bodySmall.copy(color = MainText)
                            )
                        }
                    }
                }

                // From Location Selector
                LocationSelectorField(
                    label = "From Location",
                    helperText = "Current or most recently completed itinerary stop",
                    selectedItem = selectedOrigin,
                    placeholder = "Select starting itinerary stop",
                    leadingIcon = Icons.Outlined.MyLocation,
                    iconTint = SuccessGreen,
                    isRecommended = false,
                    onClick = { pickerModeName = StopPickerMode.ORIGIN.name },
                    testTag = "movement_from_selector"
                )

                // To Location Selector
                LocationSelectorField(
                    label = "To Location",
                    helperText = "Day-wise itinerary destinations (origin excluded)",
                    selectedItem = selectedDestination,
                    placeholder = if (defaults.hasPlannedDestinations) {
                        "Select destination from itinerary"
                    } else {
                        "Choose any eligible itinerary stop"
                    },
                    leadingIcon = Icons.Outlined.Flag,
                    iconTint = PrimaryIndigo,
                    isRecommended = selectedDestination != null &&
                        selectedDestination.id == recommendedForCurrentOrigin?.id,
                    onClick = { pickerModeName = StopPickerMode.DESTINATION.name },
                    testTag = "movement_to_selector"
                )

                // Movement Details Preview
                if (selectedOrigin != null && selectedDestination != null && !sameLocationSelected) {
                    val dest = selectedDestination
                    val origin = selectedOrigin
                    TravelCard(
                        containerColor = PrimaryIndigoSoft.copy(alpha = 0.55f),
                        borderColor = PrimaryIndigoBorder,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Movement Details",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = PrimaryIndigo,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            StatusPill(
                                label = "Day ${dest.dayNumber}",
                                tone = BadgeTone.PRIMARY
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        DetailRow(
                            label = "From",
                            value = MovementItineraryPlanner.displayLocationLabel(origin)
                        )
                        DetailRow(
                            label = "To",
                            value = MovementItineraryPlanner.displayLocationLabel(dest)
                        )
                        if (dest.startTime.isNotBlank()) {
                            DetailRow(
                                label = "Planned Time",
                                value = dest.startTime
                            )
                        }
                        if (routeEstimate != null) {
                            DetailRow(
                                label = "Est. Distance",
                                value = MovementItineraryPlanner.formatDistanceKm(routeEstimate.distanceKm)
                            )
                            DetailRow(
                                label = "Est. Travel Time",
                                value = MovementItineraryPlanner.formatDurationMinutes(routeEstimate.durationMinutes)
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        MovementRoutePreviewCard(
                            originLabel = MovementItineraryPlanner.displayLocationLabel(origin),
                            destinationLabel = MovementItineraryPlanner.displayLocationLabel(dest),
                            originLat = origin.latitude,
                            originLng = origin.longitude,
                            destLat = dest.latitude,
                            destLng = dest.longitude,
                            distanceKm = routeEstimate?.distanceKm,
                            durationMinutes = routeEstimate?.durationMinutes
                        )

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Starting movement will not automatically mark \"${MovementItineraryPlanner.displayLocationLabel(dest)}\" as completed.",
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                        )
                    }
                }

                TravelTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Movement Notes (optional)",
                    placeholder = "e.g., Boarding metro at Gate 2, cab booked",
                    testTag = "movement_notes_input"
                )

                PrimaryButton(
                    text = "Start Movement",
                    isLoading = isSubmitting,
                    enabled = isOnline && selectedOrigin != null && selectedDestination != null && !sameLocationSelected,
                    onClick = {
                        MovementItineraryPlanner.buildStartMovementRequest(
                            origin = selectedOrigin,
                            destination = selectedDestination,
                            notes = notes
                        ).onSuccess { req ->
                            validationError = null
                            onStart(req)
                        }.onFailure { err ->
                            validationError = err.message
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "confirm_start_movement_button"
                )
            }
        }
    }

    val activePicker = pickerMode
    if (activePicker != null) {
        val groups = remember(activePicker, itineraryDays, defaults.currentDayNumber, selectedOrigin) {
            when (activePicker) {
                StopPickerMode.ORIGIN -> MovementItineraryPlanner.orderedDayGroupsForOrigin(
                    days = itineraryDays,
                    currentDayNumber = defaults.currentDayNumber
                )
                StopPickerMode.DESTINATION -> MovementItineraryPlanner.orderedDayGroupsForDestination(
                    days = itineraryDays,
                    currentDayNumber = defaults.currentDayNumber,
                    selectedOrigin = selectedOrigin
                )
            }
        }
        ItineraryStopPickerSheet(
            title = if (activePicker == StopPickerMode.ORIGIN) "Select Starting Location" else "Select Destination",
            subtitle = if (activePicker == StopPickerMode.ORIGIN) {
                "Pick your group's current departure stop from the itinerary"
            } else {
                "Current day appears first • starting location is excluded"
            },
            dayGroups = groups,
            selectedItemId = if (activePicker == StopPickerMode.ORIGIN) selectedOrigin?.id else selectedDestination?.id,
            recommendedItemId = if (activePicker == StopPickerMode.DESTINATION) recommendedForCurrentOrigin?.id else null,
            onSelect = { chosen ->
                validationError = null
                if (activePicker == StopPickerMode.ORIGIN) {
                    selectedOriginId = chosen.id
                    // Prevent identical origin & destination automatically
                    if (MovementItineraryPlanner.isSameLocation(chosen, selectedDestination)) {
                        selectedDestinationId = MovementItineraryPlanner.recommendedDestination(
                            days = itineraryDays,
                            selectedOrigin = chosen,
                            currentDayNumber = defaults.currentDayNumber
                        )?.id ?: "__NONE__"
                    }
                } else {
                    selectedDestinationId = chosen.id
                }
                pickerModeName = null
            },
            onDismiss = { pickerModeName = null }
        )
    }
}

private enum class StopPickerMode {
    ORIGIN,
    DESTINATION
}

@Composable
private fun LocationSelectorField(
    label: String,
    helperText: String,
    selectedItem: ItineraryItem?,
    placeholder: String,
    leadingIcon: ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    isRecommended: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = MainText,
                    fontWeight = FontWeight.SemiBold
                )
            )
            if (isRecommended) {
                StatusPill(label = "Recommended Next", tone = BadgeTone.PRIMARY)
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .testTag(testTag),
            shape = RoundedCornerShape(14.dp),
            color = PrimaryBackground,
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = if (selectedItem != null) PrimaryIndigoBorder else BorderSlate
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(CardBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = label,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (selectedItem != null) {
                        Text(
                            text = MovementItineraryPlanner.displayLocationLabel(selectedItem),
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MainText,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = buildString {
                                    append("Day ${selectedItem.dayNumber}")
                                    if (selectedItem.startTime.isNotBlank()) {
                                        append(" • ${selectedItem.startTime}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ItineraryStatusBadge(selectedItem.parsedStatus)
                        }
                    } else {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText)
                        )
                        Text(
                            text = helperText,
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = "Choose $label",
                    tint = SecondaryText
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItineraryStopPickerSheet(
    title: String,
    subtitle: String,
    dayGroups: List<ItineraryDayGroup>,
    selectedItemId: String?,
    recommendedItemId: String?,
    onSelect: (ItineraryItem) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .testTag("itinerary_stop_picker_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = MainText,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Done", color = PrimaryIndigo)
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = BorderSlate)
            Spacer(Modifier.height(12.dp))

            if (dayGroups.isEmpty()) {
                EmptyStateCard(
                    title = "No eligible stops available",
                    description = "Add another destination to your itinerary so origin and destination are distinct.",
                    icon = Icons.Outlined.LocationOff
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    dayGroups.forEach { dayGroup ->
                        item(key = "header_day_${dayGroup.dayNumber}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = buildString {
                                        append("Day ${dayGroup.dayNumber}")
                                        if (dayGroup.date.isNotBlank()) append(" • ${dayGroup.date}")
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = MainText,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                if (dayGroup.isCurrentDay) {
                                    StatusPill(label = "Current Day", tone = BadgeTone.PRIMARY)
                                }
                            }
                        }

                        items(dayGroup.items, key = { it.id }) { item ->
                            val isSelected = item.id == selectedItemId
                            val isRecommended = item.id == recommendedItemId
                            ItineraryStopOptionRow(
                                item = item,
                                isSelected = isSelected,
                                isRecommended = isRecommended,
                                onClick = { onSelect(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItineraryStopOptionRow(
    item: ItineraryItem,
    isSelected: Boolean,
    isRecommended: Boolean,
    onClick: () -> Unit
) {
    val containerColor = when {
        isSelected -> PrimaryIndigoSoft
        isRecommended -> SuccessSoft.copy(alpha = 0.55f)
        else -> PrimaryBackground
    }
    val borderColor = when {
        isSelected -> PrimaryIndigo
        isRecommended -> SuccessGreen.copy(alpha = 0.45f)
        else -> BorderSlate
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("itinerary_stop_option_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(CardBackground),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = itineraryTypeIcon(item.parsedType),
                    contentDescription = item.parsedType.label,
                    tint = if (isSelected) PrimaryIndigo else SecondaryText,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = MovementItineraryPlanner.displayLocationLabel(item),
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MainText,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isRecommended) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = "Recommended destination",
                            tint = PrimaryIndigo,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                val subtitle = MovementItineraryPlanner.locationSubtitle(item)
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ItineraryStatusBadge(item.parsedStatus)
                    if (isRecommended) {
                        StatusPill(label = "Recommended", tone = BadgeTone.PRIMARY)
                    }
                    if (item.hasCoordinates) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = "Pinned on map",
                                tint = SuccessGreen,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Map pinned",
                                style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                            )
                        }
                    }
                }
            }
            if (isSelected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Selected",
                    tint = PrimaryIndigo,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
internal fun ItineraryStatusBadge(status: ItineraryItemStatus) {
    val tone = when (status) {
        ItineraryItemStatus.PLANNED -> BadgeTone.PRIMARY
        ItineraryItemStatus.COMPLETED -> BadgeTone.SUCCESS
        ItineraryItemStatus.SKIPPED -> BadgeTone.WARNING
    }
    StatusPill(label = status.label, tone = tone)
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MainText,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun itineraryTypeIcon(type: ItineraryItemType): ImageVector = when (type) {
    ItineraryItemType.PLACE -> Icons.Outlined.LocationOn
    ItineraryItemType.BREAKFAST -> Icons.Outlined.FreeBreakfast
    ItineraryItemType.LUNCH -> Icons.Outlined.LunchDining
    ItineraryItemType.DINNER -> Icons.Outlined.Restaurant
}
