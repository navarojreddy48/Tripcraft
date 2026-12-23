package com.example.ui.screens.pdfimport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.models.ExtractedActivity
import com.example.data.models.ExtractedMeal
import com.example.data.models.ExtractedTravelPlan
import com.example.data.models.ItineraryItemType
import com.example.data.remote.GeocodedLocation
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PlaceSearchPickerDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.TravelDatePickerField
import com.example.ui.components.TravelTextField
import com.example.ui.components.TravelTimePickerField
import com.example.ui.theme.CardBackground
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.utils.Formatters

private val ISO_DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")

@Composable
fun EditTripMetadataDialog(
    plan: ExtractedTravelPlan,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var tripName by rememberSaveable { mutableStateOf(plan.tripName.orEmpty()) }
    var destination by rememberSaveable { mutableStateOf(plan.destination.orEmpty()) }
    var startDate by rememberSaveable { mutableStateOf(plan.startDate.orEmpty()) }
    var endDate by rememberSaveable { mutableStateOf(plan.endDate.orEmpty()) }
    var budgetText by rememberSaveable {
        mutableStateOf(plan.estimatedBudget?.let { if (it > 0) it.toLong().toString() else "" }.orEmpty())
    }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    val parsedBudgetPreview = budgetText.trim().replace(",", "").toDoubleOrNull()?.takeIf { it > 0.0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = "Edit Trip Details",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (errorText != null) ErrorBanner(message = errorText!!)
                TravelTextField(
                    value = tripName,
                    onValueChange = { tripName = it; errorText = null },
                    label = "Trip Name",
                    placeholder = "e.g. Rajasthan Heritage Tour",
                    testTag = "pdf_edit_trip_name"
                )
                TravelTextField(
                    value = destination,
                    onValueChange = { destination = it; errorText = null },
                    label = "Destination",
                    placeholder = "e.g. Jaipur & Udaipur, India",
                    leadingIcon = Icons.Outlined.LocationOn,
                    testTag = "pdf_edit_destination"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelDatePickerField(
                        label = "Start Date",
                        value = startDate,
                        onDateSelected = { startDate = it; errorText = null },
                        placeholder = "Pick start",
                        allowClear = true,
                        onClear = { startDate = ""; errorText = null },
                        modifier = Modifier.weight(1f),
                        testTag = "pdf_edit_start_date"
                    )
                    TravelDatePickerField(
                        label = "End Date",
                        value = endDate,
                        onDateSelected = { endDate = it; errorText = null },
                        placeholder = "Pick end",
                        isError = Formatters.isEndDateBeforeStartDate(startDate, endDate),
                        allowClear = true,
                        onClear = { endDate = ""; errorText = null },
                        modifier = Modifier.weight(1f),
                        testTag = "pdf_edit_end_date"
                    )
                }
                TravelTextField(
                    value = budgetText,
                    onValueChange = { budgetText = it; errorText = null },
                    label = "Estimated Budget (₹ INR)",
                    placeholder = "e.g. 45000",
                    leadingIcon = Icons.Outlined.AccountBalanceWallet,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "pdf_edit_budget"
                )
                if (parsedBudgetPreview != null) {
                    Text(
                        text = "Formatted: ${Formatters.formatCurrency(parsedBudgetPreview)} (INR)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = SuccessGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Details",
                onClick = {
                    val s = startDate.trim()
                    val e = endDate.trim()
                    when {
                        s.isNotBlank() && !ISO_DATE_PATTERN.matches(s) -> {
                            errorText = "Start date must use YYYY-MM-DD format (or leave blank)."
                        }
                        e.isNotBlank() && !ISO_DATE_PATTERN.matches(e) -> {
                            errorText = "End date must use YYYY-MM-DD format (or leave blank)."
                        }
                        s.isNotBlank() && e.isNotBlank() && e < s -> {
                            errorText = "End date cannot be earlier than start date."
                        }
                        else -> onSave(tripName, destination, s, e, budgetText)
                    }
                },
                testTag = "pdf_save_trip_metadata"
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
fun EditDayDateDialog(
    dayNumber: Int,
    currentDate: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var dateText by rememberSaveable { mutableStateOf(currentDate.orEmpty()) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = "Edit Day $dayNumber Date",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorText != null) ErrorBanner(message = errorText!!)
                Text(
                    text = "Assign an exact calendar date for Day $dayNumber, or leave blank if dates are flexible.",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
                TravelDatePickerField(
                    label = "Day $dayNumber Date",
                    value = dateText,
                    onDateSelected = { dateText = it; errorText = null },
                    placeholder = "Pick date",
                    allowClear = true,
                    onClear = { dateText = ""; errorText = null },
                    testTag = "pdf_edit_day_date_input"
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Date",
                onClick = {
                    val trimmed = dateText.trim()
                    if (trimmed.isNotBlank() && !ISO_DATE_PATTERN.matches(trimmed)) {
                        errorText = "Use YYYY-MM-DD format or clear the field."
                    } else {
                        onSave(trimmed)
                    }
                },
                testTag = "pdf_save_day_date_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditExtractedActivityDialog(
    dayNumber: Int,
    availableDays: List<Int>,
    existing: ExtractedActivity?,
    biasLatitude: Double? = null,
    biasLongitude: Double? = null,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (Int, ExtractedActivity) -> Unit
) {
    var selectedTargetDay by rememberSaveable { mutableIntStateOf(dayNumber) }
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var location by rememberSaveable { mutableStateOf(existing?.location.orEmpty()) }
    var startTime by rememberSaveable { mutableStateOf(existing?.startTime.orEmpty()) }
    var durationText by rememberSaveable { mutableStateOf(existing?.durationMinutes?.toString().orEmpty()) }
    var category by rememberSaveable { mutableStateOf(existing?.category ?: "sightseeing") }
    var description by rememberSaveable { mutableStateOf(existing?.description.orEmpty()) }
    var latText by rememberSaveable { mutableStateOf(existing?.latitude?.toString().orEmpty()) }
    var lonText by rememberSaveable { mutableStateOf(existing?.longitude?.toString().orEmpty()) }
    var lookupInfo by rememberSaveable { mutableStateOf<String?>(null) }
    var showPlacePicker by rememberSaveable { mutableStateOf(false) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    val quickCategories = listOf("sightseeing", "culture", "adventure", "nature", "shopping", "leisure")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = if (existing == null) "Add Activity Stop" else "Edit Activity Stop",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorText != null) ErrorBanner(message = errorText!!)

                if (availableDays.size > 1) {
                    Text(
                        text = "Assigned Day",
                        style = MaterialTheme.typography.labelMedium.copy(color = SecondaryText, fontWeight = FontWeight.SemiBold)
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableDays.forEach { d ->
                            FilterChip(
                                selected = selectedTargetDay == d,
                                onClick = { selectedTargetDay = d },
                                label = { Text("Day $d") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryIndigoSoft,
                                    selectedLabelColor = PrimaryIndigo
                                )
                            )
                        }
                    }
                }

                TravelTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = "Place / Activity Name",
                    placeholder = "e.g. City Palace Visit",
                    testTag = "pdf_activity_name_input"
                )
                TravelTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = "Location / Address",
                    placeholder = "Landmark or city",
                    leadingIcon = Icons.Outlined.LocationOn,
                    testTag = "pdf_activity_location_input"
                )
                SecondaryButton(
                    text = "Search & Choose Map Pin",
                    icon = Icons.Outlined.Search,
                    enabled = location.isNotBlank() || name.isNotBlank(),
                    onClick = { showPlacePicker = true },
                    modifier = Modifier.fillMaxWidth()
                )
                if (lookupInfo != null) {
                    Text(
                        text = lookupInfo!!,
                        style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelTextField(
                        value = latText,
                        onValueChange = { latText = it; errorText = null },
                        label = "Lat (opt)",
                        placeholder = "26.9258",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    TravelTextField(
                        value = lonText,
                        onValueChange = { lonText = it; errorText = null },
                        label = "Lng (opt)",
                        placeholder = "75.8237",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelTimePickerField(
                        label = "Time (optional)",
                        value = startTime,
                        onTimeSelected = { startTime = it },
                        placeholder = "Flexible",
                        modifier = Modifier.weight(1f)
                    )
                    TravelTextField(
                        value = durationText,
                        onValueChange = { durationText = it },
                        label = "Minutes",
                        placeholder = "90",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.75f)
                    )
                }
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium.copy(color = SecondaryText, fontWeight = FontWeight.SemiBold)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickCategories.forEach { cat ->
                        FilterChip(
                            selected = category.equals(cat, ignoreCase = true),
                            onClick = { category = cat },
                            label = { Text(cat.replaceFirstChar { it.uppercase() }) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }
                TravelTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Description / Notes",
                    placeholder = "Entry fees, dress code, highlights",
                    singleLine = false,
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Stop",
                onClick = {
                    val lat = latText.trim().toDoubleOrNull()
                    val lon = lonText.trim().toDoubleOrNull()
                    val badCoords = (latText.isNotBlank() || lonText.isNotBlank()) &&
                        (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0)
                    when {
                        name.isBlank() -> errorText = "Enter an activity or place name."
                        badCoords -> errorText = "Enter valid coordinates or leave both blank."
                        else -> onSave(
                            selectedTargetDay,
                            (existing ?: ExtractedActivity()).copy(
                                name = name.trim(),
                                location = location.trim(),
                                startTime = startTime.trim().ifBlank { null },
                                durationMinutes = durationText.trim().toIntOrNull()?.coerceIn(5, 1440),
                                category = category.trim().ifBlank { "sightseeing" },
                                description = description.trim(),
                                latitude = lat,
                                longitude = lon,
                                needsConfirmation = false
                            )
                        )
                    }
                },
                testTag = "pdf_save_activity_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )

    if (showPlacePicker) {
        PlaceSearchPickerDialog(
            title = "Pin Activity Location",
            initialQuery = location.ifBlank { name },
            autoSearchOnOpen = (location.isNotBlank() || name.isNotBlank()),
            biasLatitude = biasLatitude,
            biasLongitude = biasLongitude,
            onSearch = onSearchPlaces,
            onDismiss = { showPlacePicker = false },
            onPlaceSelected = { geo ->
                latText = String.format(java.util.Locale.US, "%.5f", geo.latitude)
                lonText = String.format(java.util.Locale.US, "%.5f", geo.longitude)
                lookupInfo = "Pinned: ${geo.displayName}"
                if (location.isBlank()) location = geo.displayName
                showPlacePicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditExtractedMealDialog(
    dayNumber: Int,
    availableDays: List<Int>,
    existing: ExtractedMeal?,
    biasLatitude: Double? = null,
    biasLongitude: Double? = null,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (Int, ExtractedMeal) -> Unit
) {
    val mealTypes = listOf(
        ItineraryItemType.BREAKFAST,
        ItineraryItemType.LUNCH,
        ItineraryItemType.DINNER
    )
    var selectedTargetDay by rememberSaveable { mutableIntStateOf(dayNumber) }
    var selectedTypeApi by rememberSaveable {
        mutableStateOf((existing?.parsedItineraryType ?: ItineraryItemType.LUNCH).apiValue)
    }
    val selectedType = ItineraryItemType.fromApi(selectedTypeApi)
    var location by rememberSaveable { mutableStateOf(existing?.location.orEmpty()) }
    var time by rememberSaveable { mutableStateOf(existing?.time.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes.orEmpty()) }
    var latText by rememberSaveable { mutableStateOf(existing?.latitude?.toString().orEmpty()) }
    var lonText by rememberSaveable { mutableStateOf(existing?.longitude?.toString().orEmpty()) }
    var lookupInfo by rememberSaveable { mutableStateOf<String?>(null) }
    var showPlacePicker by rememberSaveable { mutableStateOf(false) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = if (existing == null) "Add Meal Plan" else "Edit Meal Plan",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorText != null) ErrorBanner(message = errorText!!)

                if (availableDays.size > 1) {
                    Text(
                        text = "Assigned Day",
                        style = MaterialTheme.typography.labelMedium.copy(color = SecondaryText, fontWeight = FontWeight.SemiBold)
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableDays.forEach { d ->
                            FilterChip(
                                selected = selectedTargetDay == d,
                                onClick = { selectedTargetDay = d },
                                label = { Text("Day $d") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryIndigoSoft,
                                    selectedLabelColor = PrimaryIndigo
                                )
                            )
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    mealTypes.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedTypeApi = t.apiValue },
                            label = { Text(t.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }
                TravelTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = "Restaurant / Venue",
                    placeholder = "e.g. Hotel Rooftop Dining",
                    leadingIcon = Icons.Outlined.LocationOn,
                    testTag = "pdf_meal_location_input"
                )
                SecondaryButton(
                    text = "Search & Choose Venue Pin",
                    icon = Icons.Outlined.Search,
                    enabled = location.isNotBlank(),
                    onClick = { showPlacePicker = true },
                    modifier = Modifier.fillMaxWidth()
                )
                if (lookupInfo != null) {
                    Text(
                        text = lookupInfo!!,
                        style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
                    )
                }
                TravelTimePickerField(
                    label = "Time (optional)",
                    value = time,
                    onTimeSelected = { time = it },
                    placeholder = "Flexible"
                )
                TravelTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Notes (optional)",
                    placeholder = "Included in package / pure veg options",
                    singleLine = false,
                    maxLines = 2
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Meal",
                onClick = {
                    val lat = latText.trim().toDoubleOrNull()
                    val lon = lonText.trim().toDoubleOrNull()
                    val badCoords = (latText.isNotBlank() || lonText.isNotBlank()) &&
                        (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0)
                    if (badCoords) {
                        errorText = "Coordinates are invalid."
                    } else {
                        onSave(
                            selectedTargetDay,
                            (existing ?: ExtractedMeal()).copy(
                                type = selectedType.apiValue,
                                location = location.trim(),
                                time = time.trim().ifBlank { null },
                                notes = notes.trim(),
                                latitude = lat,
                                longitude = lon
                            )
                        )
                    }
                },
                testTag = "pdf_save_meal_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )

    if (showPlacePicker) {
        PlaceSearchPickerDialog(
            title = "Pin Venue Location",
            initialQuery = location,
            autoSearchOnOpen = location.isNotBlank(),
            biasLatitude = biasLatitude,
            biasLongitude = biasLongitude,
            onSearch = onSearchPlaces,
            onDismiss = { showPlacePicker = false },
            onPlaceSelected = { geo ->
                latText = String.format(java.util.Locale.US, "%.5f", geo.latitude)
                lonText = String.format(java.util.Locale.US, "%.5f", geo.longitude)
                lookupInfo = "Pinned: ${geo.displayName}"
                showPlacePicker = false
            }
        )
    }
}
