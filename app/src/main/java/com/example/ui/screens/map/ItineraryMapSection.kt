package com.example.ui.screens.map

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.EditLocationAlt
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.ItineraryItem
import com.example.data.models.UpdateItineraryItemRequest
import com.example.data.remote.GeocodedLocation
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PlaceSearchPickerDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SectionHeader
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
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters
import com.example.utils.TravelFinanceCalculator
import com.example.viewmodel.GroupDetailUiState
import kotlin.math.max

@Composable
fun ItineraryMapSection(
    uiState: GroupDetailUiState,
    onUpdateItemCoordinates: (String, UpdateItineraryItemRequest, () -> Unit, (String) -> Unit) -> Unit,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val canManageLocations = uiState.currentUserRole.canManageMapLocations()
    val allItems = remember(uiState.itineraryDays) {
        uiState.itineraryDays.flatMap { it.items }
    }
    var selectedDayFilter by remember { mutableStateOf<Int?>(null) } // null = All Days
    val filteredItems = remember(allItems, selectedDayFilter) {
        if (selectedDayFilter == null) allItems else allItems.filter { it.dayNumber == selectedDayFilter }
    }
    val mappedItems = remember(filteredItems) { filteredItems.filter { it.hasCoordinates } }
    val unmappedItems = remember(filteredItems) { filteredItems.filterNot { it.hasCoordinates } }

    var selectedStopId by remember(mappedItems) { mutableStateOf(mappedItems.firstOrNull()?.id) }
    val selectedStop = mappedItems.firstOrNull { it.id == selectedStopId } ?: mappedItems.firstOrNull()
    var editingLocationItemId by rememberSaveable { mutableStateOf<String?>(null) }

    val totalRouteKm = remember(mappedItems) {
        var sum = 0.0
        for (i in 0 until mappedItems.lastIndex) {
            val a = mappedItems[i]
            val b = mappedItems[i + 1]
            sum += TravelFinanceCalculator.haversineDistanceKm(
                a.latitude!!, a.longitude!!, b.latitude!!, b.longitude!!
            )
        }
        ((sum * 10.0).toInt()) / 10.0
    }
    val totalEstMins = remember(mappedItems) {
        var mins = 0
        for (i in 0 until mappedItems.lastIndex) {
            val a = mappedItems[i]
            val b = mappedItems[i + 1]
            val dist = TravelFinanceCalculator.haversineDistanceKm(
                a.latitude!!, a.longitude!!, b.latitude!!, b.longitude!!
            )
            mins += TravelFinanceCalculator.estimateTravelMinutes(dist)
        }
        mins
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Day filter bar
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedDayFilter == null,
                        onClick = { selectedDayFilter = null },
                        label = { Text("All Days (${allItems.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryIndigoSoft,
                            selectedLabelColor = PrimaryIndigo
                        )
                    )
                }
                items(uiState.itineraryDays, key = { it.dayNumber }) { day ->
                    FilterChip(
                        selected = selectedDayFilter == day.dayNumber,
                        onClick = { selectedDayFilter = day.dayNumber },
                        label = { Text("Day ${day.dayNumber}") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryIndigoSoft,
                            selectedLabelColor = PrimaryIndigo
                        )
                    )
                }
            }
        }

        // Interactive Route Map Canvas
        item {
            if (allItems.isEmpty()) {
                EmptyStateCard(
                    title = "No Destinations Planned Yet",
                    description = "Add places to your itinerary first, then view routes, distances, and Google Maps directions here.",
                    icon = Icons.Outlined.Map
                )
            } else if (mappedItems.isEmpty()) {
                EmptyStateCard(
                    title = "Coordinates Needed to Plot Route",
                    description = if (canManageLocations) {
                        "None of the stops in this view have map coordinates yet. Tap \"Pin Location\" on any destination below to look up its coordinates."
                    } else {
                        "Your group Admin or Co-admin hasn't pinned map coordinates for these stops yet. You can still open any place name directly in Google Maps below."
                    },
                    icon = Icons.Outlined.LocationOff
                )
            } else {
                InteractiveRouteMapCard(
                    mappedItems = mappedItems,
                    selectedStopId = selectedStop?.id,
                    totalRouteKm = totalRouteKm,
                    totalEstMins = totalEstMins,
                    onSelectStop = { selectedStopId = it.id },
                    onOpenFullRouteInMaps = {
                        val origin = mappedItems.first()
                        val dest = mappedItems.last()
                        val waypoints = mappedItems.drop(1).dropLast(1)
                            .joinToString("|") { "${it.latitude},${it.longitude}" }
                        val uri = buildString {
                            append("https://www.google.com/maps/dir/?api=1")
                            append("&origin=${origin.latitude},${origin.longitude}")
                            append("&destination=${dest.latitude},${dest.longitude}")
                            if (waypoints.isNotBlank()) append("&waypoints=${Uri.encode(waypoints)}")
                        }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri.toUri()))
                        }
                    }
                )
            }
        }

        // Selected Stop Detail Card
        if (selectedStop != null) {
            item {
                TravelCard(borderColor = PrimaryIndigoBorder, containerColor = CardBackground) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            StatusPill(label = "Day ${selectedStop.dayNumber} • ${selectedStop.parsedType.label}", tone = BadgeTone.PRIMARY)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = selectedStop.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            if (selectedStop.location.isNotBlank()) {
                                Text(
                                    text = selectedStop.location,
                                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                                )
                            }
                            Text(
                                text = String.format(
                                    java.util.Locale.US,
                                    "%.4f, %.4f",
                                    selectedStop.latitude,
                                    selectedStop.longitude
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton(
                            text = "Directions in Google Maps",
                            onClick = {
                                val url = "https://www.google.com/maps/dir/?api=1&destination=${selectedStop.latitude},${selectedStop.longitude}"
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                                }
                            },
                            icon = Icons.Outlined.Directions,
                            modifier = Modifier.weight(1f),
                            testTag = "open_google_maps_button"
                        )
                        if (canManageLocations) {
                            SecondaryButton(
                                text = "Edit Pin",
                                onClick = { editingLocationItemId = selectedStop.id },
                                icon = Icons.Outlined.EditLocationAlt
                            )
                        }
                    }
                }
            }
        }

        // Consecutive Route Legs List
        if (mappedItems.isNotEmpty()) {
            item {
                SectionHeader(title = "Route Stops & Legs")
            }
            itemsIndexed(mappedItems, key = { _, item -> "mapped_${item.id}" }) { index, item ->
                val nextItem = mappedItems.getOrNull(index + 1)
                val legDistanceKm = nextItem?.let {
                    TravelFinanceCalculator.haversineDistanceKm(
                        item.latitude!!, item.longitude!!, it.latitude!!, it.longitude!!
                    )
                }
                val legMinutes = legDistanceKm?.let { TravelFinanceCalculator.estimateTravelMinutes(it) }

                TravelCard(
                    onClick = { selectedStopId = item.id },
                    borderColor = if (selectedStop?.id == item.id) PrimaryIndigo else BorderSlate
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (selectedStop?.id == item.id) PrimaryIndigo else PrimaryIndigoSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selectedStop?.id == item.id) Color.White else PrimaryIndigo,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Day ${item.dayNumber}" +
                                    if (item.location.isNotBlank()) " • ${item.location}" else "",
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (canManageLocations) {
                            IconButton(onClick = { editingLocationItemId = item.id }) {
                                Icon(
                                    imageVector = Icons.Outlined.EditLocationAlt,
                                    contentDescription = "Edit coordinates for ${item.title}",
                                    tint = PrimaryIndigo
                                )
                            }
                        }
                    }
                    if (legDistanceKm != null && legMinutes != null) {
                        Spacer(Modifier.height(8.dp))
                        Surface(shape = RoundedCornerShape(10.dp), color = SurfaceSubtle) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Route,
                                    contentDescription = null,
                                    tint = PrimaryIndigo,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Next: ${nextItem.title} • ~${legDistanceKm} km (${Formatters.formatDuration(legMinutes)})",
                                    style = MaterialTheme.typography.labelSmall.copy(color = MainText),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Unmapped Destinations (Missing Coordinates Handled Gracefully)
        if (unmappedItems.isNotEmpty()) {
            item {
                SectionHeader(title = "Stops Missing Map Coordinates (${unmappedItems.size})")
            }
            items(unmappedItems, key = { "unmapped_${it.id}" }) { item ->
                TravelCard(borderColor = BorderSlate) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOff,
                            contentDescription = "Missing coordinates",
                            tint = WarningAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Day ${item.dayNumber} • ${item.location.ifBlank { "Location not set" }}",
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }
                        if (canManageLocations) {
                            SecondaryButton(
                                text = "Pin",
                                onClick = { editingLocationItemId = item.id },
                                icon = Icons.Outlined.LocationOn
                            )
                        } else if (item.location.isNotBlank() || item.title.isNotBlank()) {
                            SecondaryButton(
                                text = "Maps",
                                onClick = {
                                    val query = Uri.encode("${item.title} ${item.location}".trim())
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, "https://www.google.com/maps/search/?api=1&query=$query".toUri())
                                        )
                                    }
                                },
                                icon = Icons.Outlined.Directions
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    val editingLocationItem = remember(editingLocationItemId, allItems) {
        editingLocationItemId?.let { id -> allItems.firstOrNull { it.id == id } }
    }
    editingLocationItem?.let { item ->
        CoordinateEditorDialog(
            item = item,
            defaultDestinationHint = uiState.group?.destination.orEmpty(),
            biasLatitude = uiState.group?.destinationLatitude,
            biasLongitude = uiState.group?.destinationLongitude,
            isSubmitting = uiState.isBusy,
            onDismiss = { editingLocationItemId = null },
            onSearchPlaces = onSearchPlaces,
            onSave = { lat, lng, onSuccess, onError ->
                onUpdateItemCoordinates(
                    item.id,
                    UpdateItineraryItemRequest(
                        latitude = lat,
                        longitude = lng,
                        clearCoordinates = (lat == null || lng == null)
                    ),
                    onSuccess,
                    onError
                )
            }
        )
    }
}

@Composable
private fun InteractiveRouteMapCard(
    mappedItems: List<ItineraryItem>,
    selectedStopId: String?,
    totalRouteKm: Double,
    totalEstMins: Int,
    onSelectStop: (ItineraryItem) -> Unit,
    onOpenFullRouteInMaps: () -> Unit
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    TravelCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Interactive Route Map",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = if (mappedItems.size >= 2) {
                        "${mappedItems.size} stops • ~$totalRouteKm km • Est. ${Formatters.formatDuration(totalEstMins)}"
                    } else {
                        "1 destination pinned"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
            Row {
                IconButton(onClick = { zoom = (zoom * 1.25f).coerceAtMost(3f) }) {
                    Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in", tint = PrimaryIndigo)
                }
                IconButton(onClick = {
                    zoom = (zoom / 1.25f).coerceAtLeast(0.8f)
                    if (zoom <= 1f) panOffset = Offset.Zero
                }) {
                    Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out", tint = PrimaryIndigo)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFF1F5FB))
                .border(1.dp, BorderSlate, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.8f, 3f)
                        panOffset = Offset(
                            (panOffset.x + pan.x).coerceIn(-240f, 240f),
                            (panOffset.y + pan.y).coerceIn(-200f, 200f)
                        )
                    }
                }
        ) {
            val minLat = mappedItems.minOf { it.latitude!! }
            val maxLat = mappedItems.maxOf { it.latitude!! }
            val minLon = mappedItems.minOf { it.longitude!! }
            val maxLon = mappedItems.maxOf { it.longitude!! }
            val latSpan = max(maxLat - minLat, 0.02)
            val lonSpan = max(maxLon - minLon, 0.02)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridStep = 44.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    drawLine(BorderSlate.copy(alpha = 0.55f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += gridStep
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(BorderSlate.copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += gridStep
                }

                val padX = size.width * 0.14f
                val padY = size.height * 0.18f
                val drawW = size.width - padX * 2f
                val drawH = size.height - padY * 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                val points = mappedItems.map { item ->
                    val nx = if (mappedItems.size == 1) 0.5f else ((item.longitude!! - minLon) / lonSpan).toFloat()
                    val ny = if (mappedItems.size == 1) 0.5f else (1.0 - ((item.latitude!! - minLat) / latSpan)).toFloat()
                    val base = Offset(padX + nx * drawW, padY + ny * drawH)
                    Offset(
                        center.x + (base.x - center.x) * zoom + panOffset.x,
                        center.y + (base.y - center.y) * zoom + panOffset.y
                    )
                }

                // Route polylines between consecutive destinations
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                for (i in 0 until points.lastIndex) {
                    drawLine(
                        color = PrimaryIndigo.copy(alpha = 0.75f),
                        start = points[i],
                        end = points[i + 1],
                        strokeWidth = 5f,
                        cap = StrokeCap.Round,
                        pathEffect = dashEffect
                    )
                }

                // Destination markers
                points.forEachIndexed { idx, pt ->
                    val item = mappedItems[idx]
                    val isSelected = item.id == selectedStopId
                    val outerColor = when {
                        isSelected -> PrimaryIndigo
                        idx == 0 -> SuccessGreen
                        else -> Color(0xFF334155)
                    }
                    if (isSelected) {
                        drawCircle(color = PrimaryIndigo.copy(alpha = 0.18f), radius = 24.dp.toPx(), center = pt)
                    }
                    drawCircle(color = Color.White, radius = 14.dp.toPx(), center = pt)
                    drawCircle(color = outerColor, radius = 11.dp.toPx(), center = pt)
                }
            }

            // Quick tap chips inside map overlay to select numbered markers cleanly
            LazyRow(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(mappedItems) { idx, item ->
                    val selected = item.id == selectedStopId
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) PrimaryIndigo else CardBackground,
                        shadowElevation = 2.dp,
                        modifier = Modifier.clickable { onSelectStop(item) }
                    ) {
                        Text(
                            text = "${idx + 1}. ${item.title}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (selected) Color.White else MainText,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        if (mappedItems.size >= 2) {
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Open Full Route in Google Maps",
                onClick = onOpenFullRouteInMaps,
                icon = Icons.Outlined.Directions,
                modifier = Modifier.fillMaxWidth(),
                testTag = "open_full_route_maps_button"
            )
        }
    }
}

@Composable
private fun CoordinateEditorDialog(
    item: ItineraryItem,
    defaultDestinationHint: String,
    biasLatitude: Double?,
    biasLongitude: Double?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    onSave: (Double?, Double?, () -> Unit, (String) -> Unit) -> Unit
) {
    val initialQuery = remember(item, defaultDestinationHint) {
        listOf(item.title, item.location, defaultDestinationHint)
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString(", ")
    }
    var latText by rememberSaveable(item.id) { mutableStateOf(item.latitude?.toString().orEmpty()) }
    var lngText by rememberSaveable(item.id) { mutableStateOf(item.longitude?.toString().orEmpty()) }
    var feedback by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var errorText by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var showPlacePicker by rememberSaveable(item.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        containerColor = CardBackground,
        title = {
            Text(
                text = "Pin Map Coordinates",
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MainText,
                    fontWeight = FontWeight.Bold
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorText != null) {
                    ErrorBanner(message = errorText!!, onDismiss = { errorText = null })
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MainText,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                SecondaryButton(
                    text = "Search & Choose Place",
                    onClick = { showPlacePicker = true },
                    icon = Icons.Outlined.MyLocation,
                    modifier = Modifier.fillMaxWidth()
                )
                if (feedback != null) {
                    Text(
                        text = feedback!!,
                        style = MaterialTheme.typography.bodySmall.copy(color = PrimaryIndigo)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelTextField(
                        value = latText,
                        onValueChange = { latText = it; errorText = null },
                        label = "Latitude",
                        placeholder = "15.5553",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    TravelTextField(
                        value = lngText,
                        onValueChange = { lngText = it; errorText = null },
                        label = "Longitude",
                        placeholder = "73.7517",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Pin",
                isLoading = isSubmitting,
                enabled = !isSubmitting,
                onClick = {
                    val lat = latText.trim().toDoubleOrNull()
                    val lng = lngText.trim().toDoubleOrNull()
                    if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                        errorText = "Enter valid latitude (-90..90) and longitude (-180..180)."
                        return@PrimaryButton
                    }
                    errorText = null
                    onSave(
                        lat,
                        lng,
                        onDismiss,
                        { err -> errorText = err }
                    )
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel", color = SecondaryText) }
        }
    )

    if (showPlacePicker) {
        PlaceSearchPickerDialog(
            title = "Pin Stop Location",
            initialQuery = initialQuery,
            autoSearchOnOpen = initialQuery.isNotBlank(),
            biasLatitude = biasLatitude,
            biasLongitude = biasLongitude,
            onSearch = onSearchPlaces,
            onDismiss = { showPlacePicker = false },
            onPlaceSelected = { geo ->
                latText = String.format(java.util.Locale.US, "%.5f", geo.latitude)
                lngText = String.format(java.util.Locale.US, "%.5f", geo.longitude)
                feedback = "Selected: ${geo.displayName}"
                showPlacePicker = false
            }
        )
    }
}
