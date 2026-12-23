package com.example.ui.screens.groups

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.models.GroupRole
import com.example.data.models.TravelGroup
import com.example.data.models.UpdateGroupRequest
import com.example.data.remote.GeocodedLocation
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PlaceSearchPickerDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelDatePickerField
import com.example.ui.components.TravelTextField
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.SecondaryText
import com.example.utils.Formatters

@Composable
fun EditTripScreen(
    group: TravelGroup?,
    currentUserRole: GroupRole,
    isBusy: Boolean,
    errorMessage: String?,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    onSave: (UpdateGroupRequest) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    if (group == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PrimaryBackground)
                .padding(16.dp)
        ) {
            EmptyStateCard(
                title = "Trip not loaded",
                description = "Go back to open the trip details before editing.",
                icon = Icons.Outlined.Groups
            )
        }
        return
    }

    if (!currentUserRole.canCompleteTrip()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PrimaryBackground)
                .padding(16.dp)
        ) {
            EmptyStateCard(
                title = "Admin access required",
                description = "Only the group Admin can edit trip name, destination, dates, and description.",
                icon = Icons.Outlined.Groups
            )
        }
        return
    }

    var name by rememberSaveable(group.id) { mutableStateOf(group.name) }
    var destination by rememberSaveable(group.id) { mutableStateOf(group.destination) }
    var destinationLat by rememberSaveable(group.id) { mutableStateOf(group.destinationLatitude) }
    var destinationLon by rememberSaveable(group.id) { mutableStateOf(group.destinationLongitude) }
    var startDate by rememberSaveable(group.id) { mutableStateOf(group.startDate) }
    var endDate by rememberSaveable(group.id) { mutableStateOf(group.endDate) }
    var description by rememberSaveable(group.id) { mutableStateOf(group.description) }
    var showPlacePicker by rememberSaveable(group.id) { mutableStateOf(false) }
    var validationError by rememberSaveable(group.id) { mutableStateOf<String?>(null) }

    val dateOrderInvalid = Formatters.isEndDateBeforeStartDate(startDate, endDate)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("edit_trip_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (validationError != null) {
            ErrorBanner(message = validationError!!, onDismiss = { validationError = null })
        } else if (errorMessage != null) {
            ErrorBanner(message = errorMessage)
        }

        TravelCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Trip Details",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )

                TravelTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = "Trip Name",
                    placeholder = "Goa Friends Retreat",
                    leadingIcon = Icons.Outlined.Groups,
                    testTag = "edit_trip_name_input"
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
                    placeholder = "Search and choose a place",
                    leadingIcon = Icons.Outlined.LocationOn,
                    testTag = "edit_trip_destination_input"
                )

                SecondaryButton(
                    text = if (destinationLat != null && destinationLon != null) {
                        "Change Destination Place"
                    } else {
                        "Search & Choose Destination"
                    },
                    icon = Icons.Outlined.Search,
                    onClick = { showPlacePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "edit_trip_search_destination_button"
                )

                if (destinationLat != null && destinationLon != null) {
                    Text(
                        text = String.format(
                            java.util.Locale.US,
                            "Pinned for weather: %.4f, %.4f",
                            destinationLat,
                            destinationLon
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
                    )
                } else {
                    Text(
                        text = "Choose a matching place from search results so live weather uses the exact destination.",
                        style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TravelDatePickerField(
                        label = "Start Date",
                        value = startDate,
                        onDateSelected = {
                            startDate = it
                            validationError = null
                        },
                        placeholder = "Pick start",
                        modifier = Modifier.weight(1f),
                        testTag = "edit_trip_start_date_field"
                    )
                    TravelDatePickerField(
                        label = "End Date",
                        value = endDate,
                        onDateSelected = {
                            endDate = it
                            validationError = null
                        },
                        placeholder = "Pick end",
                        isError = dateOrderInvalid,
                        modifier = Modifier.weight(1f),
                        testTag = "edit_trip_end_date_field"
                    )
                }
                if (dateOrderInvalid) {
                    Text(
                        text = "End date cannot be earlier than start date.",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.error
                        )
                    )
                }

                TravelTextField(
                    value = description,
                    onValueChange = { description = it; validationError = null },
                    label = "Description",
                    placeholder = "Flight, resort & itinerary notes",
                    leadingIcon = Icons.Outlined.Description,
                    singleLine = false,
                    maxLines = 4,
                    testTag = "edit_trip_description_input"
                )
            }
        }

        PrimaryButton(
            text = "Save Trip Details",
            icon = Icons.Outlined.Save,
            isLoading = isBusy,
            enabled = !isBusy,
            onClick = {
                when {
                    name.isBlank() -> validationError = "Enter a trip name."
                    destination.isBlank() -> validationError = "Enter or choose a destination."
                    startDate.isBlank() || endDate.isBlank() -> validationError = "Select both start and end dates."
                    Formatters.isEndDateBeforeStartDate(startDate, endDate) -> {
                        validationError = "End date cannot be earlier than start date."
                    }
                    else -> {
                        val coordsChangedToEmpty = destinationLat == null || destinationLon == null
                        onSave(
                            UpdateGroupRequest(
                                name = name.trim(),
                                destination = destination.trim(),
                                destinationLatitude = destinationLat,
                                destinationLongitude = destinationLon,
                                clearDestinationCoordinates = coordsChangedToEmpty && group.hasDestinationCoordinates,
                                startDate = startDate.trim(),
                                endDate = endDate.trim(),
                                description = description.trim()
                            )
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            testTag = "edit_trip_save_button"
        )

        TextButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cancel", color = SecondaryText)
        }
        Spacer(Modifier.height(16.dp))
    }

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
