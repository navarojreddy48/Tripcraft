package com.example.ui.screens.pdfimport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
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
import com.example.data.models.ExpenseCategory
import com.example.data.models.ExtractedAccommodation
import com.example.data.models.ExtractedExpenseEstimate
import com.example.data.models.ExtractedTransport
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PrimaryButton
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTransportDialog(
    existing: ExtractedTransport?,
    availableDays: List<Int> = listOf(1),
    onDismiss: () -> Unit,
    onSave: (ExtractedTransport) -> Unit
) {
    val presetModes = listOf("Train", "Flight", "Car / Cab", "Bus", "Ferry")
    var dayNumber by rememberSaveable { mutableIntStateOf(existing?.dayNumber ?: 0) }
    var dateText by rememberSaveable { mutableStateOf(existing?.date.orEmpty()) }
    var mode by rememberSaveable { mutableStateOf(existing?.mode?.ifBlank { "Train" } ?: "Train") }
    var from by rememberSaveable { mutableStateOf(existing?.from.orEmpty()) }
    var to by rememberSaveable { mutableStateOf(existing?.to.orEmpty()) }
    var departureTime by rememberSaveable { mutableStateOf(existing?.departureTime.orEmpty()) }
    var arrivalTime by rememberSaveable { mutableStateOf(existing?.arrivalTime.orEmpty()) }
    var distanceText by rememberSaveable { mutableStateOf(existing?.distanceText.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes.orEmpty()) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = if (existing == null) "Add Transportation Leg" else "Edit Transportation Leg",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorText != null) ErrorBanner(message = errorText!!)
                Text(
                    text = "Assigned Day",
                    style = MaterialTheme.typography.labelMedium.copy(color = SecondaryText, fontWeight = FontWeight.SemiBold)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableDays.forEach { d ->
                        FilterChip(
                            selected = dayNumber == d,
                            onClick = { dayNumber = d; errorText = null },
                            label = { Text("Day $d") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }
                TravelDatePickerField(
                    label = "Travel Date (optional)",
                    value = dateText,
                    onDateSelected = { dateText = it },
                    placeholder = "Pick date",
                    allowClear = true,
                    onClear = { dateText = "" }
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presetModes.forEach { preset ->
                        FilterChip(
                            selected = mode.equals(preset, ignoreCase = true),
                            onClick = { mode = preset },
                            label = { Text(preset) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }
                TravelTextField(
                    value = mode,
                    onValueChange = { mode = it; errorText = null },
                    label = "Mode of Transport",
                    placeholder = "e.g. Train, Flight, Tempo Traveller",
                    leadingIcon = Icons.Outlined.DirectionsBus,
                    testTag = "pdf_transport_mode_input"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelTextField(
                        value = from,
                        onValueChange = { from = it; errorText = null },
                        label = "From",
                        placeholder = "Origin",
                        modifier = Modifier.weight(1f),
                        testTag = "pdf_transport_from_input"
                    )
                    TravelTextField(
                        value = to,
                        onValueChange = { to = it; errorText = null },
                        label = "To",
                        placeholder = "Destination",
                        modifier = Modifier.weight(1f),
                        testTag = "pdf_transport_to_input"
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelTimePickerField(
                        label = "Departure",
                        value = departureTime,
                        onTimeSelected = { departureTime = it },
                        placeholder = "Flexible",
                        modifier = Modifier.weight(1f)
                    )
                    TravelTimePickerField(
                        label = "Arrival",
                        value = arrivalTime,
                        onTimeSelected = { arrivalTime = it },
                        placeholder = "Flexible",
                        modifier = Modifier.weight(1f)
                    )
                }
                TravelTextField(
                    value = distanceText,
                    onValueChange = { distanceText = it },
                    label = "Distance / Duration (opt)",
                    placeholder = "e.g. 240 km • 4h 15m"
                )
                TravelTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Notes / Train or Flight No.",
                    placeholder = "e.g. Vande Bharat Express 20977",
                    singleLine = false,
                    maxLines = 2
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Transport",
                onClick = {
                    when {
                        mode.isBlank() -> errorText = "Enter a transport mode."
                        from.isBlank() && to.isBlank() -> errorText = "Enter at least an origin or destination."
                        else -> onSave(
                            (existing ?: ExtractedTransport()).copy(
                                mode = mode.trim(),
                                from = from.trim(),
                                to = to.trim(),
                                dayNumber = dayNumber.takeIf { it > 0 },
                                date = dateText.trim().ifBlank { null },
                                departureTime = departureTime.trim().ifBlank { null },
                                arrivalTime = arrivalTime.trim().ifBlank { null },
                                distanceText = distanceText.trim().ifBlank { null },
                                notes = notes.trim()
                            )
                        )
                    }
                },
                testTag = "pdf_save_transport_button"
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
fun EditAccommodationDialog(
    existing: ExtractedAccommodation?,
    onDismiss: () -> Unit,
    onSave: (ExtractedAccommodation) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var location by rememberSaveable { mutableStateOf(existing?.location.orEmpty()) }
    var checkIn by rememberSaveable { mutableStateOf(existing?.checkIn.orEmpty()) }
    var checkOut by rememberSaveable { mutableStateOf(existing?.checkOut.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes.orEmpty()) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = if (existing == null) "Add Accommodation" else "Edit Accommodation",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorText != null) ErrorBanner(message = errorText!!)
                TravelTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = "Hotel / Homestay Name",
                    placeholder = "e.g. Trident Jaipur",
                    leadingIcon = Icons.Outlined.Hotel,
                    testTag = "pdf_stay_name_input"
                )
                TravelTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = "Address / Area",
                    placeholder = "e.g. Amber Fort Road, Jaipur",
                    leadingIcon = Icons.Outlined.LocationOn
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelDatePickerField(
                        label = "Check-In",
                        value = checkIn,
                        onDateSelected = { checkIn = it; errorText = null },
                        placeholder = "Pick date",
                        allowClear = true,
                        onClear = { checkIn = ""; errorText = null },
                        modifier = Modifier.weight(1f)
                    )
                    TravelDatePickerField(
                        label = "Check-Out",
                        value = checkOut,
                        onDateSelected = { checkOut = it; errorText = null },
                        placeholder = "Pick date",
                        isError = Formatters.isEndDateBeforeStartDate(checkIn, checkOut),
                        allowClear = true,
                        onClear = { checkOut = ""; errorText = null },
                        modifier = Modifier.weight(1f)
                    )
                }
                TravelTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Room / Booking Notes",
                    placeholder = "e.g. Breakfast included, 2 deluxe rooms",
                    singleLine = false,
                    maxLines = 2
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Stay",
                onClick = {
                    when {
                        name.isBlank() -> errorText = "Enter an accommodation name."
                        Formatters.isEndDateBeforeStartDate(checkIn, checkOut) -> {
                            errorText = "Check-out date cannot be earlier than check-in date."
                        }
                        else -> onSave(
                            (existing ?: ExtractedAccommodation()).copy(
                                name = name.trim(),
                                location = location.trim(),
                                checkIn = checkIn.trim().ifBlank { null },
                                checkOut = checkOut.trim().ifBlank { null },
                                notes = notes.trim()
                            )
                        )
                    }
                },
                testTag = "pdf_save_stay_button"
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
fun EditEstimatedExpenseDialog(
    existing: ExtractedExpenseEstimate?,
    onDismiss: () -> Unit,
    onSave: (ExtractedExpenseEstimate) -> Unit
) {
    var categoryApi by rememberSaveable {
        mutableStateOf(ExpenseCategory.fromApi(existing?.category).apiValue)
    }
    val category = ExpenseCategory.fromApi(categoryApi)
    var amountText by rememberSaveable {
        mutableStateOf(existing?.amount?.let { if (it > 0) it.toString() else "" }.orEmpty())
    }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    val parsedPreview = amountText.trim().replace(",", "").toDoubleOrNull()?.takeIf { it > 0.0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = if (existing == null) "Add Estimated Cost (₹)" else "Edit Estimated Cost (₹)",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorText != null) ErrorBanner(message = errorText!!)
                Text(
                    text = "Estimated costs are for budget planning only and are never saved as approved expenses.",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExpenseCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { categoryApi = cat.apiValue },
                            label = { Text(cat.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }
                TravelTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    label = "Estimated Amount (₹ INR)",
                    placeholder = "e.g. 2500",
                    leadingIcon = Icons.Outlined.AccountBalanceWallet,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    testTag = "pdf_estimate_amount_input"
                )
                if (parsedPreview != null) {
                    Text(
                        text = "Formatted: ${Formatters.formatCurrency(parsedPreview)}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = SuccessGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                TravelTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = "Description",
                    placeholder = "e.g. Local sightseeing & entry tickets"
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Estimate",
                onClick = {
                    val amount = amountText.trim().replace(",", "").toDoubleOrNull()
                    if (amount == null || amount <= 0.0) {
                        errorText = "Enter a valid positive INR amount."
                    } else {
                        onSave(
                            (existing ?: ExtractedExpenseEstimate()).copy(
                                category = category.apiValue,
                                amount = amount,
                                currency = Formatters.DEFAULT_CURRENCY_CODE,
                                note = note.trim()
                            )
                        )
                    }
                },
                testTag = "pdf_save_estimate_button"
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
fun EditTravelNoteDialog(
    existingNote: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var noteText by rememberSaveable { mutableStateOf(existingNote.orEmpty()) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = if (existingNote == null) "Add Travel Note" else "Edit Travel Note",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorText != null) ErrorBanner(message = errorText!!)
                TravelTextField(
                    value = noteText,
                    onValueChange = { noteText = it; errorText = null },
                    label = "Important Note",
                    placeholder = "e.g. Carry valid photo ID for monument entry",
                    leadingIcon = Icons.AutoMirrored.Outlined.Notes,
                    singleLine = false,
                    maxLines = 4,
                    testTag = "pdf_travel_note_input"
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Note",
                onClick = {
                    if (noteText.isBlank()) {
                        errorText = "Enter a travel note before saving."
                    } else {
                        onSave(noteText.trim())
                    }
                },
                testTag = "pdf_save_note_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}
