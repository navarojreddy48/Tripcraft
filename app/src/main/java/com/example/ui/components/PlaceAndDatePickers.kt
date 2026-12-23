package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.GeocodedLocation
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SurfaceSubtle
import com.example.utils.Formatters
import com.example.utils.TravelFinanceCalculator
import kotlin.math.roundToInt

/**
 * Reusable place search modal that always displays candidate matches (name, state, country)
 * and requires the user to choose one explicitly. Never silently picks the first result.
 */
@Composable
fun PlaceSearchPickerDialog(
    title: String,
    initialQuery: String,
    autoSearchOnOpen: Boolean = false,
    biasLatitude: Double? = null,
    biasLongitude: Double? = null,
    onSearch: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onPlaceSelected: (GeocodedLocation) -> Unit
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<GeocodedLocation>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var hasSearched by remember { mutableStateOf(false) }

    fun runSearch(target: String) {
        val trimmed = target.trim()
        if (trimmed.isBlank()) {
            errorMessage = "Enter a place name to search."
            return
        }
        isSearching = true
        errorMessage = null
        hasSearched = true
        onSearch(trimmed) { res ->
            isSearching = false
            res.onSuccess { list ->
                results = list
                if (list.isEmpty()) {
                    errorMessage = "No matching places found for \"$trimmed\"."
                }
            }.onFailure { err ->
                results = emptyList()
                errorMessage = err.message ?: "Could not search places right now."
            }
        }
    }

    LaunchedEffect(autoSearchOnOpen, initialQuery) {
        if (autoSearchOnOpen && initialQuery.isNotBlank() && !hasSearched) {
            runSearch(initialQuery)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MainText,
                    fontWeight = FontWeight.Bold
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TravelTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = "Place, city, or landmark",
                    placeholder = "e.g. Goa, India",
                    leadingIcon = Icons.Outlined.Search,
                    testTag = "place_search_query_input"
                )
                PrimaryButton(
                    text = if (isSearching) "Searching..." else "Search Places",
                    icon = Icons.Outlined.Search,
                    enabled = !isSearching && query.isNotBlank(),
                    isLoading = isSearching,
                    onClick = { runSearch(query) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "place_search_submit_button"
                )

                if (errorMessage != null) {
                    ErrorBanner(message = errorMessage!!)
                }

                if (isSearching && results.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = PrimaryIndigo
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Finding matches...",
                            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                        )
                    }
                } else if (results.isNotEmpty()) {
                    Text(
                        text = "Choose the exact location (${results.size} found)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = SecondaryText,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(results) { idx, place ->
                            val distanceKm = if (biasLatitude != null && biasLongitude != null) {
                                TravelFinanceCalculator.haversineDistanceKm(
                                    biasLatitude, biasLongitude, place.latitude, place.longitude
                                )
                            } else null

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceSubtle,
                                border = BorderStroke(1.dp, BorderSlate),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onPlaceSelected(place) }
                                    .testTag("place_search_result_$idx")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocationOn,
                                        contentDescription = null,
                                        tint = PrimaryIndigo,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = place.name.ifBlank { place.displayName },
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = MainText,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val details = listOf(
                                            place.state.takeIf { it.isNotBlank() },
                                            place.country.takeIf { it.isNotBlank() }
                                        ).filterNotNull().joinToString(", ")
                                        if (details.isNotBlank()) {
                                            Text(
                                                text = details,
                                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (distanceKm != null) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = PrimaryIndigoSoft
                                        ) {
                                            Text(
                                                text = "${distanceKm.roundToInt()} km",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = PrimaryIndigo,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (!hasSearched) {
                    Text(
                        text = "Search to see matching places with state and country, then tap one to select it.",
                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

/**
 * Tappable Material 3 Date Picker field storing and emitting ISO yyyy-MM-dd strings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TravelDatePickerField(
    label: String,
    value: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Select date",
    isError: Boolean = false,
    allowClear: Boolean = false,
    onClear: (() -> Unit)? = null,
    testTag: String? = null
) {
    var showPicker by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (isError) MaterialTheme.colorScheme.error else SecondaryText,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = CardBackground,
            border = BorderStroke(
                width = if (isError) 1.5.dp else 1.dp,
                color = if (isError) MaterialTheme.colorScheme.error else BorderSlate
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { showPicker = true }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = if (allowClear && value.isNotBlank()) 0.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    tint = if (value.isNotBlank()) PrimaryIndigo else SecondaryText,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = value.ifBlank { placeholder },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (value.isNotBlank()) MainText else SecondaryText
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp)
                )
                if (allowClear && value.isNotBlank()) {
                    IconButton(
                        onClick = { onClear?.invoke() ?: onDateSelected("") }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Clear,
                            contentDescription = "Clear date",
                            tint = SecondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showPicker) {
        val initialMillis = remember(value) { Formatters.isoDateToEpochMillis(value) }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            onDateSelected(Formatters.epochMillisToIsoDate(millis))
                        }
                        showPicker = false
                    },
                    enabled = datePickerState.selectedDateMillis != null
                ) {
                    Text("OK", color = PrimaryIndigo, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

/**
 * Tappable Material 3 Time Picker field emitting 12-hour formatted times (e.g. "09:30 AM").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TravelTimePickerField(
    label: String,
    value: String,
    onTimeSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Flexible",
    allowClear: Boolean = true,
    onClear: (() -> Unit)? = null,
    testTag: String? = null
) {
    var showPicker by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = SecondaryText,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = CardBackground,
            border = BorderStroke(1.dp, BorderSlate),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { showPicker = true }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = if (allowClear && value.isNotBlank()) 0.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = if (value.isNotBlank()) PrimaryIndigo else SecondaryText,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = value.ifBlank { placeholder },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (value.isNotBlank()) MainText else SecondaryText
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp)
                )
                if (allowClear && value.isNotBlank()) {
                    IconButton(
                        onClick = { onClear?.invoke() ?: onTimeSelected("") }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Clear,
                            contentDescription = "Clear time",
                            tint = SecondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showPicker) {
        val (initHour, initMinute) = remember(value) {
            Formatters.parseTimeToHourMinute(value) ?: (9 to 0)
        }
        val timePickerState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMinute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showPicker = false },
            containerColor = CardBackground,
            title = {
                Text(
                    text = "Select Time",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTimeSelected(
                            Formatters.formatTime12Hour(timePickerState.hour, timePickerState.minute)
                        )
                        showPicker = false
                    }
                ) {
                    Text("OK", color = PrimaryIndigo, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}
