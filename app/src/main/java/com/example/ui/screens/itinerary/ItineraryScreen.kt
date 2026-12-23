package com.example.ui.screens.itinerary

import android.content.Intent
import androidx.core.net.toUri
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.GroupRole
import com.example.data.models.ItineraryDay
import com.example.data.models.ItineraryItem
import com.example.data.models.ItineraryItemStatus
import com.example.data.models.ItineraryItemType
import com.example.data.models.UpdateItineraryItemRequest
import com.example.data.remote.GeocodedLocation
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PlaceSearchPickerDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.SkeletonCardList
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelTextField
import com.example.ui.components.TravelTimePickerField
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerSoft
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters
import com.example.viewmodel.DashboardUiState
import com.example.viewmodel.WeatherUiState
import kotlin.math.roundToInt

/**
 * Top-level Itinerary Tab allowing users to jump straight into any trip's day-wise itinerary.
 */
@Composable
fun ItineraryOverviewScreen(
    uiState: DashboardUiState,
    onRefresh: () -> Unit,
    onOpenGroupItinerary: (String) -> Unit,
    onImportFromPdf: () -> Unit = {},
    onClearFeedback: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("itinerary_overview_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.errorMessage != null) {
            item {
                ErrorBanner(
                    message = uiState.errorMessage,
                    onRetry = onRefresh,
                    onDismiss = onClearFeedback
                )
            }
        }

        item {
            PrimaryButton(
                text = "Import Plan from PDF",
                icon = Icons.Outlined.PictureAsPdf,
                onClick = onImportFromPdf,
                modifier = Modifier.fillMaxWidth(),
                testTag = "itinerary_overview_import_pdf_button"
            )
        }

        item {
            SectionHeader(title = "Trip Itineraries")
        }

        if (uiState.isLoading && uiState.groups.isEmpty()) {
            item { SkeletonCardList(count = 3) }
        } else if (uiState.groups.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No trip itineraries yet",
                    description = "Create or join a travel group to build flexible day-wise schedules with live weather, map pins, and custom meal stops.",
                    icon = Icons.Outlined.Explore
                )
            }
        } else {
            items(uiState.groups, key = { it.id }) { group ->
                TravelCard(
                    onClick = { onOpenGroupItinerary(group.id) },
                    modifier = Modifier.testTag("itinerary_group_${group.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${group.destination} • ${group.startDate} to ${group.endDate}",
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }
                        StatusPill(
                            label = if (group.parsedUserRole.canManageItineraryAndMovement()) "Manage" else "View",
                            tone = BadgeTone.PRIMARY
                        )
                    }
                }
            }
        }
    }
}

/**
 * Group Details -> Smart Itinerary Section with live Open-Meteo destination weather,
 * coordinates/directions support, flexible meal stops, and Admin/Co-admin editing.
 */
@Composable
fun GroupItinerarySection(
    days: List<ItineraryDay>,
    currentUserRole: GroupRole,
    isBusy: Boolean,
    weatherState: WeatherUiState,
    isOnline: Boolean,
    destinationName: String = "",
    destinationLatitude: Double? = null,
    destinationLongitude: Double? = null,
    onRefreshWeather: () -> Unit,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    onSaveDestination: (GeocodedLocation) -> Unit = {},
    onAddItem: (Int, String, String, String, String, Int, ItineraryItemType, Double?, Double?, () -> Unit, (String) -> Unit) -> Unit,
    onUpdateItem: (String, UpdateItineraryItemRequest, () -> Unit, (String) -> Unit) -> Unit,
    onUpdateStatus: (ItineraryItem, ItineraryItemStatus) -> Unit,
    onReorderItem: (Int, Int, Int) -> Unit,
    onDeleteItem: (String) -> Unit = {},
    onMoveItemToDay: (ItineraryItem, Int, () -> Unit, (String) -> Unit) -> Unit = { _, _, _, _ -> },
    onImportFromPdf: () -> Unit = {}
) {
    val canManage = currentUserRole.canManageItineraryAndMovement()
    val canChooseDestination = currentUserRole.canCompleteTrip()
    val availableDayNumbers = remember(days) {
        val nums = days.map { it.dayNumber }.distinct().sorted()
        if (nums.isEmpty()) listOf(1) else nums
    }
    var selectedDay by rememberSaveable(availableDayNumbers.firstOrNull() ?: 1) {
        mutableIntStateOf(availableDayNumbers.first())
    }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var addDialogPresetTypeName by rememberSaveable { mutableStateOf(ItineraryItemType.PLACE.name) }
    val addDialogPresetType = ItineraryItemType.entries.firstOrNull { it.name == addDialogPresetTypeName } ?: ItineraryItemType.PLACE
    var editingItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var movingItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var showDestinationPicker by rememberSaveable { mutableStateOf(false) }

    val activeDay = days.firstOrNull { it.dayNumber == selectedDay }
    val itemsForDay = activeDay?.items ?: emptyList()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Live Destination Weather Forecast Card (Open-Meteo HTTPS)
        DestinationWeatherCard(
            weatherState = weatherState,
            isOnline = isOnline,
            destinationName = destinationName,
            canChooseDestination = canChooseDestination,
            onChooseDestinationClick = { showDestinationPicker = true },
            onRefresh = onRefreshWeather
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Smart Itinerary",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = if (canManage) {
                        "Flexible schedule, map coordinates & meal timings — adjust live"
                    } else {
                        "Live travel schedule updated by your trip Admin & Co-admin"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
        }

        // Day Selector Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            availableDayNumbers.forEach { dayNum ->
                FilterChip(
                    selected = selectedDay == dayNum,
                    onClick = { selectedDay = dayNum },
                    label = { Text("Day $dayNum") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryIndigoSoft,
                        selectedLabelColor = PrimaryIndigo,
                        containerColor = CardBackground,
                        labelColor = SecondaryText
                    )
                )
            }
            if (canManage) {
                val nextDay = (availableDayNumbers.maxOrNull() ?: 1) + 1
                FilterChip(
                    selected = false,
                    onClick = {
                        selectedDay = nextDay
                        addDialogPresetTypeName = ItineraryItemType.PLACE.name
                        showAddDialog = true
                    },
                    label = { Text("+ Day $nextDay") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CardBackground,
                        labelColor = PrimaryIndigo
                    )
                )
            }
        }

        if (canManage) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryButton(
                    text = "Add Place",
                    icon = Icons.Outlined.Add,
                    onClick = {
                        addDialogPresetTypeName = ItineraryItemType.PLACE.name
                        showAddDialog = true
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "itinerary_add_place_button"
                )
                SecondaryButton(
                    text = "Add Meal",
                    icon = Icons.Outlined.Restaurant,
                    onClick = {
                        addDialogPresetTypeName = ItineraryItemType.LUNCH.name
                        showAddDialog = true
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "itinerary_add_meal_button"
                )
            }
            SecondaryButton(
                text = "Import Plan from PDF",
                icon = Icons.Outlined.PictureAsPdf,
                onClick = onImportFromPdf,
                modifier = Modifier.fillMaxWidth(),
                testTag = "group_itinerary_import_pdf_button"
            )
        }

        if (itemsForDay.isEmpty()) {
            EmptyStateCard(
                title = "Day $selectedDay has no stops yet",
                description = if (canManage) {
                    "Add visiting places with map pins or flexible Breakfast/Tiffin, Lunch, and Dinner stops."
                } else {
                    "Your Admin or Co-admin has not added stops for Day $selectedDay yet."
                },
                icon = Icons.Outlined.Explore,
                primaryActionLabel = if (canManage) "Add First Stop" else null,
                onPrimaryAction = if (canManage) {
                    {
                        addDialogPresetTypeName = ItineraryItemType.PLACE.name
                        showAddDialog = true
                    }
                } else null
            )
        } else {
            itemsForDay.forEachIndexed { index, item ->
                ItineraryItemCard(
                    item = item,
                    index = index,
                    totalCount = itemsForDay.size,
                    canManage = canManage,
                    isBusy = isBusy,
                    onMarkCompleted = { onUpdateStatus(item, ItineraryItemStatus.COMPLETED) },
                    onMarkSkipped = { onUpdateStatus(item, ItineraryItemStatus.SKIPPED) },
                    onMarkPlanned = { onUpdateStatus(item, ItineraryItemStatus.PLANNED) },
                    onEdit = { editingItemId = item.id },
                    onMoveDay = { movingItemId = item.id },
                    onDelete = { deletingItemId = item.id },
                    onMoveUp = { onReorderItem(selectedDay, index, -1) },
                    onMoveDown = { onReorderItem(selectedDay, index, 1) }
                )
            }
        }
    }

    if (showAddDialog) {
        ItineraryItemEditorDialog(
            dayNumber = selectedDay,
            initialType = addDialogPresetType,
            existingItem = null,
            isSubmitting = isBusy,
            biasLatitude = destinationLatitude,
            biasLongitude = destinationLongitude,
            onSearchPlaces = onSearchPlaces,
            onDismiss = { showAddDialog = false },
            onSaveNew = { title, desc, loc, time, duration, type, lat, lon, onSuccess, onError ->
                onAddItem(selectedDay, title, desc, loc, time, duration, type, lat, lon, onSuccess, onError)
            },
            onSaveEdit = { _, _, _, _ -> }
        )
    }

    val editingItem = remember(editingItemId, days) {
        editingItemId?.let { id -> days.flatMap { it.items }.firstOrNull { it.id == id } }
    }
    editingItem?.let { item ->
        ItineraryItemEditorDialog(
            dayNumber = item.dayNumber,
            initialType = item.parsedType,
            existingItem = item,
            isSubmitting = isBusy,
            biasLatitude = destinationLatitude,
            biasLongitude = destinationLongitude,
            onSearchPlaces = onSearchPlaces,
            onDismiss = { editingItemId = null },
            onSaveNew = { _, _, _, _, _, _, _, _, _, _ -> },
            onSaveEdit = { id, req, onSuccess, onError ->
                onUpdateItem(id, req, onSuccess, onError)
            }
        )
    }

    val movingItem = remember(movingItemId, days) {
        movingItemId?.let { id -> days.flatMap { it.items }.firstOrNull { it.id == id } }
    }
    movingItem?.let { item ->
        MoveItineraryItemDialog(
            item = item,
            availableDayNumbers = availableDayNumbers,
            isSubmitting = isBusy,
            onDismiss = { movingItemId = null },
            onMove = { targetDay, onSuccess, onError ->
                onMoveItemToDay(
                    item,
                    targetDay,
                    {
                        selectedDay = targetDay
                        onSuccess()
                    },
                    onError
                )
            }
        )
    }

    val deletingItem = remember(deletingItemId, days) {
        deletingItemId?.let { id -> days.flatMap { it.items }.firstOrNull { it.id == id } }
    }
    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) deletingItemId = null },
            containerColor = CardBackground,
            title = { Text("Delete Stop?", color = MainText, fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${item.title}\" from Day ${item.dayNumber}?", color = SecondaryText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteItem(item.id)
                        deletingItemId = null
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("confirm_delete_itinerary_${item.id}")
                ) {
                    Text("Delete", color = DangerRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItemId = null }, enabled = !isBusy) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }

    if (showDestinationPicker) {
        PlaceSearchPickerDialog(
            title = "Choose Trip Destination",
            initialQuery = destinationName,
            autoSearchOnOpen = destinationName.isNotBlank(),
            onSearch = onSearchPlaces,
            onDismiss = { showDestinationPicker = false },
            onPlaceSelected = { place ->
                onSaveDestination(place)
                showDestinationPicker = false
            }
        )
    }
}

@Composable
private fun DestinationWeatherCard(
    weatherState: WeatherUiState,
    isOnline: Boolean,
    destinationName: String,
    canChooseDestination: Boolean,
    onChooseDestinationClick: () -> Unit,
    onRefresh: () -> Unit
) {
    TravelCard(modifier = Modifier.testTag("destination_weather_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(PrimaryIndigoSoft),
                    contentAlignment = Alignment.Center
                ) {
                    val icon = if ((weatherState.weather?.wmoCode ?: 0) <= 1) {
                        Icons.Outlined.WbSunny
                    } else {
                        Icons.Outlined.Cloud
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = "Destination weather",
                        tint = PrimaryIndigo,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = weatherState.weather?.locationName?.ifBlank { "Destination Weather" } ?: "Destination Weather",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MainText,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = when {
                        weatherState.isLoading -> "Fetching live forecast..."
                        weatherState.weather != null -> {
                            val ts = Formatters.formatMillisShort(weatherState.weather.fetchedAtMillis)
                            if (isOnline) "Updated $ts" else "Offline • Last updated $ts"
                        }
                        else -> "Live Open-Meteo Forecast"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                enabled = !weatherState.isLoading,
                modifier = Modifier.testTag("refresh_weather_button")
            ) {
                if (weatherState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = PrimaryIndigo
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh weather",
                        tint = PrimaryIndigo
                    )
                }
            }
        }

        val weather = weatherState.weather
        if (weather != null) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${weather.currentTempC.roundToInt()}°C",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            color = MainText,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = weather.conditionLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = PrimaryIndigo,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.WaterDrop, contentDescription = null, tint = PrimaryIndigo, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "${weather.rainProbabilityPercent}%",
                            style = MaterialTheme.typography.labelMedium.copy(color = MainText)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Air, contentDescription = null, tint = SecondaryText, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "${weather.windSpeedKmh.roundToInt()} km/h",
                            style = MaterialTheme.typography.labelMedium.copy(color = SecondaryText)
                        )
                    }
                }
            }

            if (!weather.warningMessage.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = DangerSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Weather advisory",
                            tint = DangerRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = weather.warningMessage,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = DangerRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            if (weather.dailyForecast.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    weather.dailyForecast.forEach { day ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceSubtle
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = day.date.takeLast(5),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = SecondaryText,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${day.tempMaxC.roundToInt()}° / ${day.tempMinC.roundToInt()}°",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = MainText,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = "${day.rainProbabilityPercent}% rain",
                                    style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
                                )
                            }
                        }
                    }
                }
            }
        } else if (weatherState.needsDestinationSelection) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (destinationName.isNotBlank()) {
                    "No exact coordinates saved for \"$destinationName\" yet. Choose the destination from search results to load weather."
                } else {
                    "Choose the trip destination from search results to load live weather."
                },
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
            if (canChooseDestination) {
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Choose Destination",
                    icon = Icons.Outlined.LocationOn,
                    onClick = onChooseDestinationClick,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "choose_destination_weather_button"
                )
            } else {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Ask the group Admin to select the destination location.",
                    style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
                )
            }
        } else if (weatherState.errorMessage != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = weatherState.errorMessage,
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
        }
    }
}

@Composable
private fun ItineraryItemCard(
    item: ItineraryItem,
    index: Int,
    totalCount: Int,
    canManage: Boolean,
    isBusy: Boolean,
    onMarkCompleted: () -> Unit,
    onMarkSkipped: () -> Unit,
    onMarkPlanned: () -> Unit,
    onEdit: () -> Unit,
    onMoveDay: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val context = LocalContext.current
    val isMeal = item.parsedType.isMeal()
    val statusTone = when (item.parsedStatus) {
        ItineraryItemStatus.COMPLETED -> BadgeTone.SUCCESS
        ItineraryItemStatus.SKIPPED -> BadgeTone.DANGER
        ItineraryItemStatus.PLANNED -> BadgeTone.PRIMARY
    }

    TravelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (isMeal) WarningSoft else PrimaryIndigoSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isMeal) Icons.Outlined.Restaurant else Icons.Outlined.LocationOn,
                    contentDescription = item.parsedType.label,
                    tint = if (isMeal) WarningAmber else PrimaryIndigo,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MainText,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (item.parsedStatus == ItineraryItemStatus.SKIPPED) {
                                TextDecoration.LineThrough
                            } else TextDecoration.None
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    StatusPill(label = item.parsedStatus.label, tone = statusTone)
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isMeal) {
                        StatusPill(label = item.parsedType.label, tone = BadgeTone.WARNING)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = SecondaryText,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${item.startTime.ifBlank { "Flexible" }} • ${Formatters.formatDuration(item.durationMinutes)}",
                            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                        )
                    }
                }

                if (item.location.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.location,
                            style = MaterialTheme.typography.bodySmall.copy(color = PrimaryIndigo),
                            modifier = Modifier.weight(1f)
                        )
                        if (item.hasCoordinates) {
                            IconButton(
                                onClick = {
                                    val url = "https://www.google.com/maps/dir/?api=1&destination=${item.latitude},${item.longitude}"
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Directions,
                                    contentDescription = "Open directions in Google Maps",
                                    tint = PrimaryIndigo,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                if (item.hasCoordinates) {
                    Text(
                        text = "Map pin: ${String.format(Locale.US, "%.4f", item.latitude)}, ${String.format(Locale.US, "%.4f", item.longitude)}",
                        style = MaterialTheme.typography.labelSmall.copy(color = SuccessGreen)
                    )
                }
                if (item.description.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                    )
                }
            }
        }

        if (canManage) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    IconButton(
                        onClick = onMarkCompleted,
                        enabled = !isBusy && item.parsedStatus != ItineraryItemStatus.COMPLETED,
                        modifier = Modifier.testTag("itinerary_complete_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Mark completed",
                            tint = if (item.parsedStatus == ItineraryItemStatus.COMPLETED) SuccessGreen else SecondaryText
                        )
                    }
                    IconButton(
                        onClick = {
                            if (item.parsedStatus == ItineraryItemStatus.SKIPPED) onMarkPlanned() else onMarkSkipped()
                        },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("itinerary_skip_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SkipNext,
                            contentDescription = if (item.parsedStatus == ItineraryItemStatus.SKIPPED) "Restore to planned" else "Skip stop",
                            tint = SecondaryText
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("itinerary_edit_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit timing or details",
                            tint = PrimaryIndigo
                        )
                    }
                    IconButton(
                        onClick = onMoveDay,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("itinerary_move_day_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = "Move stop to another day",
                            tint = PrimaryIndigo
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("itinerary_delete_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete stop",
                            tint = DangerRed
                        )
                    }
                }

                Row {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = !isBusy && index > 0
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowUpward,
                            contentDescription = "Move up",
                            tint = if (index > 0) MainText else SecondaryText.copy(alpha = 0.4f)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = !isBusy && index < totalCount - 1
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowDownward,
                            contentDescription = "Move down",
                            tint = if (index < totalCount - 1) MainText else SecondaryText.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveItineraryItemDialog(
    item: ItineraryItem,
    availableDayNumbers: List<Int>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onMove: (Int, () -> Unit, (String) -> Unit) -> Unit
) {
    val maxDay = availableDayNumbers.maxOrNull() ?: item.dayNumber
    val quickDays = remember(availableDayNumbers, maxDay) {
        (availableDayNumbers + (maxDay + 1)).distinct().sorted()
    }
    var targetDayText by rememberSaveable(item.id) {
        mutableStateOf((quickDays.firstOrNull { it != item.dayNumber } ?: (item.dayNumber + 1)).toString())
    }
    var errorText by rememberSaveable(item.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        containerColor = CardBackground,
        title = { Text("Move to Another Day", color = MainText, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorText != null) ErrorBanner(message = errorText!!, onDismiss = { errorText = null })
                Text(
                    text = "Move \"${item.title}\" from Day ${item.dayNumber} to:",
                    style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickDays.filter { it != item.dayNumber }.forEach { dayNum ->
                        FilterChip(
                            selected = targetDayText.toIntOrNull() == dayNum,
                            onClick = { targetDayText = dayNum.toString(); errorText = null },
                            label = { Text("Day $dayNum") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }
                TravelTextField(
                    value = targetDayText,
                    onValueChange = { targetDayText = it.filter { ch -> ch.isDigit() }; errorText = null },
                    label = "Target Day Number (1–60)",
                    placeholder = "2",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "move_day_number_input"
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Move Stop",
                isLoading = isSubmitting,
                enabled = !isSubmitting,
                onClick = {
                    val day = targetDayText.toIntOrNull()
                    when {
                        day == null || day !in 1..60 -> errorText = "Enter a day number between 1 and 60."
                        day == item.dayNumber -> errorText = "Choose a different day than Day ${item.dayNumber}."
                        else -> {
                            errorText = null
                            onMove(day, onDismiss) { err -> errorText = err }
                        }
                    }
                },
                testTag = "confirm_move_day_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItineraryItemEditorDialog(
    dayNumber: Int,
    initialType: ItineraryItemType,
    existingItem: ItineraryItem?,
    isSubmitting: Boolean,
    biasLatitude: Double?,
    biasLongitude: Double?,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSaveNew: (String, String, String, String, Int, ItineraryItemType, Double?, Double?, () -> Unit, (String) -> Unit) -> Unit,
    onSaveEdit: (String, UpdateItineraryItemRequest, () -> Unit, (String) -> Unit) -> Unit
) {
    val formKey = existingItem?.id ?: "new_${dayNumber}_${initialType.name}"
    var selectedTypeName by rememberSaveable(formKey) { mutableStateOf((existingItem?.parsedType ?: initialType).name) }
    val selectedType = ItineraryItemType.entries.firstOrNull { it.name == selectedTypeName } ?: initialType
    var title by rememberSaveable(formKey) { mutableStateOf(existingItem?.title ?: if (initialType.isMeal()) initialType.label else "") }
    var location by rememberSaveable(formKey) { mutableStateOf(existingItem?.location ?: "") }
    var startTime by rememberSaveable(formKey) { mutableStateOf(existingItem?.startTime ?: "") }
    var durationText by rememberSaveable(formKey) { mutableStateOf((existingItem?.durationMinutes ?: 60).toString()) }
    var description by rememberSaveable(formKey) { mutableStateOf(existingItem?.description ?: "") }
    var latText by rememberSaveable(formKey) { mutableStateOf(existingItem?.latitude?.toString().orEmpty()) }
    var lonText by rememberSaveable(formKey) { mutableStateOf(existingItem?.longitude?.toString().orEmpty()) }
    var lookupInfo by rememberSaveable(formKey) { mutableStateOf<String?>(null) }
    var showPlacePicker by rememberSaveable(formKey) { mutableStateOf(false) }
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
                text = if (existingItem == null) "Add to Day $dayNumber" else "Edit Itinerary Stop",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (errorText != null) ErrorBanner(message = errorText!!, onDismiss = { errorText = null })

                Text("Entry Type", style = MaterialTheme.typography.labelLarge.copy(color = MainText))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ItineraryItemType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedTypeName = type.name
                                if (existingItem == null && (title.isBlank() || ItineraryItemType.entries.any { it.label == title })) {
                                    title = if (type.isMeal()) type.label else ""
                                }
                            },
                            label = { Text(type.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }

                TravelTextField(
                    value = title,
                    onValueChange = { title = it; errorText = null },
                    label = if (selectedType.isMeal()) "Meal Title" else "Place Name",
                    placeholder = if (selectedType.isMeal()) "Breakfast / Tiffin near station" else "Amber Fort, Jaipur",
                    testTag = "itinerary_title_input"
                )
                TravelTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = "Location / Address",
                    placeholder = "City or landmark name",
                    leadingIcon = Icons.Outlined.LocationOn
                )
                SecondaryButton(
                    text = "Search & Choose Pin",
                    icon = Icons.Outlined.Search,
                    enabled = location.isNotBlank() || title.isNotBlank(),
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
                        onValueChange = { latText = it },
                        label = "Latitude (opt)",
                        placeholder = "26.9855",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    TravelTextField(
                        value = lonText,
                        onValueChange = { lonText = it },
                        label = "Longitude (opt)",
                        placeholder = "75.8513",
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
                        modifier = Modifier.weight(1f),
                        testTag = "itinerary_time_input"
                    )
                    TravelTextField(
                        value = durationText,
                        onValueChange = { durationText = it },
                        label = "Minutes",
                        placeholder = "60",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.75f)
                    )
                }
                TravelTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Notes / Description",
                    placeholder = "Tickets, transit details, or dietary notes",
                    singleLine = false,
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = if (existingItem == null) "Add Entry" else "Save Changes",
                isLoading = isSubmitting,
                enabled = !isSubmitting,
                onClick = {
                    val minutes = durationText.toIntOrNull() ?: 60
                    val lat = latText.trim().toDoubleOrNull()
                    val lon = lonText.trim().toDoubleOrNull()
                    val hasPartialCoords = (latText.isNotBlank() || lonText.isNotBlank()) &&
                        (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0)
                    when {
                        title.isBlank() -> errorText = "Enter a title for this itinerary entry."
                        hasPartialCoords -> errorText = "Enter valid latitude (-90..90) and longitude (-180..180), or leave both blank."
                        existingItem == null -> {
                            errorText = null
                            onSaveNew(
                                title,
                                description,
                                location,
                                startTime,
                                minutes,
                                selectedType,
                                lat,
                                lon,
                                onDismiss,
                                { err -> errorText = err }
                            )
                        }
                        else -> {
                            errorText = null
                            onSaveEdit(
                                existingItem.id,
                                UpdateItineraryItemRequest(
                                    title = title.trim(),
                                    description = description.trim(),
                                    location = location.trim(),
                                    startTime = startTime.trim(),
                                    durationMinutes = minutes,
                                    type = selectedType.apiValue,
                                    latitude = lat,
                                    longitude = lon,
                                    clearCoordinates = lat == null && lon == null && existingItem.hasCoordinates
                                ),
                                onDismiss,
                                { err -> errorText = err }
                            )
                        }
                    }
                },
                testTag = "itinerary_save_button"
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
            title = "Pin Stop Location",
            initialQuery = location.ifBlank { title },
            autoSearchOnOpen = (location.isNotBlank() || title.isNotBlank()),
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
