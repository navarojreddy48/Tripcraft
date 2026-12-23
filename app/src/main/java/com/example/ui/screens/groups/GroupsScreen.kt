package com.example.ui.screens.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.data.remote.GeocodedLocation
import com.example.ui.components.PlaceSearchPickerDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SkeletonCardList
import com.example.ui.components.TravelDatePickerField
import com.example.ui.components.TravelTextField
import com.example.ui.screens.auth.SuccessBanner
import com.example.ui.screens.dashboard.GroupPreviewCard
import com.example.ui.theme.CardBackground
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.utils.Formatters
import com.example.viewmodel.DashboardUiState

private enum class GroupListTab(val label: String) {
    ACTIVE("Active Trips"),
    HISTORY("Trip History"),
    ALL("All")
}

@Composable
fun GroupsScreen(
    uiState: DashboardUiState,
    onRefresh: () -> Unit,
    onCreateGroup: (String, String, String, String, String, Double?, Double?, () -> Unit, (String) -> Unit) -> Unit,
    onJoinGroup: (String, () -> Unit, (String) -> Unit) -> Unit,
    onOpenGroup: (String) -> Unit,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit = { _, cb ->
        cb(Result.failure(IllegalStateException("Place search unavailable.")))
    },
    onImportFromPdf: () -> Unit = {},
    onClearFeedback: () -> Unit = {}
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var showJoinDialog by rememberSaveable { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(GroupListTab.ACTIVE) }

    val displayedGroups = remember(uiState.groups, selectedTab) {
        when (selectedTab) {
            GroupListTab.ACTIVE -> uiState.activeGroups
            GroupListTab.HISTORY -> uiState.completedGroups
            GroupListTab.ALL -> uiState.groups
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("groups_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryButton(
                    text = "Create Group",
                    icon = Icons.Outlined.Add,
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.weight(1f),
                    testTag = "groups_create_button"
                )
                SecondaryButton(
                    text = "Join Code",
                    icon = Icons.Outlined.GroupAdd,
                    onClick = { showJoinDialog = true },
                    modifier = Modifier.weight(1f),
                    testTag = "groups_join_button"
                )
            }
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Import Plan from PDF",
                icon = Icons.Outlined.PictureAsPdf,
                onClick = onImportFromPdf,
                modifier = Modifier.fillMaxWidth(),
                testTag = "groups_import_pdf_button"
            )
        }

        // Active Trips vs Trip History segmented filter
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedTab == GroupListTab.ACTIVE,
                        onClick = { selectedTab = GroupListTab.ACTIVE },
                        label = { Text("Active (${uiState.activeGroups.size})") },
                        modifier = Modifier.testTag("filter_active_trips"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryIndigoSoft,
                            selectedLabelColor = PrimaryIndigo,
                            containerColor = CardBackground,
                            labelColor = SecondaryText
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = selectedTab == GroupListTab.HISTORY,
                        onClick = { selectedTab = GroupListTab.HISTORY },
                        label = { Text("Trip History (${uiState.completedGroups.size})") },
                        modifier = Modifier.testTag("filter_trip_history"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryIndigoSoft,
                            selectedLabelColor = PrimaryIndigo,
                            containerColor = CardBackground,
                            labelColor = SecondaryText
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = selectedTab == GroupListTab.ALL,
                        onClick = { selectedTab = GroupListTab.ALL },
                        label = { Text("All (${uiState.groups.size})") },
                        modifier = Modifier.testTag("filter_all_trips"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryIndigoSoft,
                            selectedLabelColor = PrimaryIndigo,
                            containerColor = CardBackground,
                            labelColor = SecondaryText
                        )
                    )
                }
            }
        }

        if (uiState.errorMessage != null) {
            item {
                ErrorBanner(
                    message = uiState.errorMessage,
                    onRetry = onRefresh,
                    onDismiss = onClearFeedback
                )
            }
        }
        if (uiState.actionFeedback != null) {
            item {
                SuccessBanner(
                    message = uiState.actionFeedback,
                    onDismiss = onClearFeedback
                )
            }
        }

        if (uiState.isLoading && uiState.groups.isEmpty()) {
            item { SkeletonCardList(count = 3) }
        } else if (displayedGroups.isEmpty()) {
            item {
                if (selectedTab == GroupListTab.HISTORY) {
                    EmptyStateCard(
                        title = "No completed trips yet",
                        description = "Trips whose end date has passed or that your group Admin marks as Completed appear here with full expense, itinerary, and settlement history preserved.",
                        icon = Icons.Outlined.History
                    )
                } else {
                    EmptyStateCard(
                        title = "Start your next group trip",
                        description = "Create a travel group to collaborate on day-wise itineraries, budgets & expenses in ₹ (INR), polls, and live movement updates.",
                        illustrationRes = R.drawable.img_empty_trips_1797257385035,
                        primaryActionLabel = "Create Group",
                        onPrimaryAction = { showCreateDialog = true },
                        secondaryActionLabel = "Join with Code",
                        onSecondaryAction = { showJoinDialog = true }
                    )
                }
            }
        } else {
            items(displayedGroups, key = { it.id }) { group ->
                GroupPreviewCard(
                    group = group,
                    onClick = { onOpenGroup(group.id) }
                )
            }
        }
    }

    if (showCreateDialog) {
        CreateGroupDialog(
            isSubmitting = uiState.isSubmittingAction,
            onSearchPlaces = onSearchPlaces,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, destination, start, end, desc, lat, lon, onSuccess, onError ->
                onCreateGroup(name, destination, start, end, desc, lat, lon, onSuccess, onError)
            },
            onImportFromPdf = {
                showCreateDialog = false
                onImportFromPdf()
            }
        )
    }

    if (showJoinDialog) {
        JoinGroupDialog(
            isSubmitting = uiState.isSubmittingAction,
            onDismiss = { showJoinDialog = false },
            onJoin = { code, onSuccess, onError ->
                onJoinGroup(code, onSuccess, onError)
            }
        )
    }
}

@Composable
fun CreateGroupDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, String, Double?, Double?, () -> Unit, (String) -> Unit) -> Unit,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit = { _, cb ->
        cb(Result.failure(IllegalStateException("Place search unavailable.")))
    },
    onImportFromPdf: (() -> Unit)? = null
) {
    var name by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var destinationLat by rememberSaveable { mutableStateOf<Double?>(null) }
    var destinationLon by rememberSaveable { mutableStateOf<Double?>(null) }
    var startDate by rememberSaveable { mutableStateOf("") }
    var endDate by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var showPlacePicker by rememberSaveable { mutableStateOf(false) }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    val dateOrderInvalid = Formatters.isEndDateBeforeStartDate(startDate, endDate)

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        containerColor = CardBackground,
        title = {
            Text(
                text = "Create Travel Group",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (validationError != null) {
                    ErrorBanner(message = validationError!!, onDismiss = { validationError = null })
                }
                TravelTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = "Group Name",
                    placeholder = "Goa Friends Retreat",
                    leadingIcon = Icons.Outlined.Groups,
                    testTag = "create_group_name_input"
                )
                TravelTextField(
                    value = destination,
                    onValueChange = {
                        destination = it
                        destinationLat = null
                        destinationLon = null
                        validationError = null
                    },
                    label = "Destination",
                    placeholder = "Goa, India",
                    leadingIcon = Icons.Outlined.LocationOn,
                    testTag = "create_group_destination_input"
                )
                SecondaryButton(
                    text = if (destinationLat != null && destinationLon != null) {
                        "Destination Pinned (Change)"
                    } else {
                        "Search & Choose Place"
                    },
                    icon = Icons.Outlined.LocationOn,
                    onClick = { showPlacePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "create_group_search_destination_button"
                )
                if (destinationLat != null && destinationLon != null) {
                    Text(
                        text = String.format(
                            java.util.Locale.US,
                            "Selected: %s (%.4f, %.4f)",
                            destination,
                            destinationLat,
                            destinationLon
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelDatePickerField(
                        label = "Start Date",
                        value = startDate,
                        onDateSelected = { startDate = it; validationError = null },
                        placeholder = "Pick start",
                        modifier = Modifier.weight(1f),
                        testTag = "create_group_start_input"
                    )
                    TravelDatePickerField(
                        label = "End Date",
                        value = endDate,
                        onDateSelected = { endDate = it; validationError = null },
                        placeholder = "Pick end",
                        isError = dateOrderInvalid,
                        modifier = Modifier.weight(1f),
                        testTag = "create_group_end_input"
                    )
                }
                if (dateOrderInvalid) {
                    Text(
                        text = "End date cannot be earlier than start date.",
                        style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.error)
                    )
                }
                TravelTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Trip Notes (optional)",
                    placeholder = "Flight, resort & itinerary coordination",
                    leadingIcon = Icons.Outlined.Description,
                    singleLine = false,
                    maxLines = 3
                )
                if (onImportFromPdf != null) {
                    SecondaryButton(
                        text = "Import Plan from PDF",
                        icon = Icons.Outlined.PictureAsPdf,
                        onClick = onImportFromPdf,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "create_trip_import_pdf_button"
                    )
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Create",
                isLoading = isSubmitting,
                enabled = !isSubmitting,
                onClick = {
                    when {
                        name.isBlank() || destination.isBlank() || startDate.isBlank() || endDate.isBlank() -> {
                            validationError = "Fill in group name, destination, and both dates."
                        }
                        Formatters.isEndDateBeforeStartDate(startDate, endDate) -> {
                            validationError = "End date cannot be earlier than start date."
                        }
                        destinationLat == null || destinationLon == null -> {
                            validationError = "Tap \"Search & Choose Place\" to pick the exact destination from the list."
                        }
                        else -> {
                            validationError = null
                            onCreate(
                                name,
                                destination,
                                startDate,
                                endDate,
                                description,
                                destinationLat,
                                destinationLon,
                                onDismiss,
                                { err -> validationError = err }
                            )
                        }
                    }
                },
                testTag = "confirm_create_group_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )

    if (showPlacePicker) {
        PlaceSearchPickerDialog(
            title = "Choose Trip Destination",
            initialQuery = destination,
            autoSearchOnOpen = destination.isNotBlank(),
            onSearch = onSearchPlaces,
            onDismiss = { showPlacePicker = false },
            onPlaceSelected = { place ->
                destination = place.displayName
                destinationLat = place.latitude
                destinationLon = place.longitude
                validationError = null
                showPlacePicker = false
            }
        )
    }
}

@Composable
fun JoinGroupDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onJoin: (String, () -> Unit, (String) -> Unit) -> Unit
) {
    var inviteCode by rememberSaveable { mutableStateOf("") }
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
                text = "Join Travel Group",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the invitation code shared by your group Admin.",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
                TravelTextField(
                    value = inviteCode,
                    onValueChange = {
                        inviteCode = it.uppercase()
                        errorText = null
                    },
                    label = "Invitation Code",
                    placeholder = "e.g. TRIP-94A2",
                    leadingIcon = Icons.Outlined.VpnKey,
                    errorText = errorText,
                    testTag = "join_group_code_input"
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Join Group",
                isLoading = isSubmitting,
                enabled = !isSubmitting,
                onClick = {
                    if (inviteCode.trim().length < 4) {
                        errorText = "Enter a valid invitation code."
                    } else {
                        errorText = null
                        onJoin(
                            inviteCode.trim(),
                            onDismiss,
                            { err -> errorText = err }
                        )
                    }
                },
                testTag = "confirm_join_group_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}
