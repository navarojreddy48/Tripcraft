package com.example.ui.screens.pdfimport

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.models.ExtractedActivity
import com.example.data.models.ExtractedDay
import com.example.data.models.ExtractedMeal
import com.example.data.models.ItineraryItemType
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelDatePickerField
import com.example.ui.components.TravelTextField
import com.example.ui.components.TravelTimePickerField
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoBorder
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters

private val INLINE_ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
private val QUICK_ACTIVITY_CATEGORIES = listOf(
    "sightseeing",
    "culture",
    "adventure",
    "nature",
    "shopping",
    "leisure"
)

@Composable
fun DayControlHeaderCard(
    day: ExtractedDay,
    canDeleteDay: Boolean,
    isExpanded: Boolean = true,
    showExpandToggle: Boolean = false,
    onToggleExpand: () -> Unit = {},
    onSaveDayDate: (String) -> Unit,
    onDeleteDay: () -> Unit
) {
    var editingDateInline by remember(day.dayNumber) { mutableStateOf(false) }
    var dateInput by remember(day.dayNumber) { mutableStateOf(day.date.orEmpty()) }
    var dateError by remember(day.dayNumber) { mutableStateOf<String?>(null) }

    LaunchedEffect(day.date) {
        if (!editingDateInline) {
            dateInput = day.date.orEmpty()
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CardBackground,
        border = BorderStroke(1.dp, if (editingDateInline) PrimaryIndigo else PrimaryIndigoBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pdf_day_header_${day.dayNumber}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = showExpandToggle, onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (showExpandToggle) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse Day ${day.dayNumber}" else "Expand Day ${day.dayNumber}",
                            tint = PrimaryIndigo,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Column {
                        Text(
                            text = "Day ${day.dayNumber} Schedule",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MainText,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${day.activities.size} stop(s) • ${day.meals.size} meal(s)",
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (editingDateInline) PrimaryIndigo else PrimaryIndigoSoft,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                editingDateInline = !editingDateInline
                                dateInput = day.date.orEmpty()
                                dateError = null
                            }
                            .testTag("pdf_edit_day_date_chip_${day.dayNumber}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = "Edit day date",
                                tint = if (editingDateInline) CardBackground else PrimaryIndigo,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = day.date ?: "Set Date",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (editingDateInline) CardBackground else PrimaryIndigo,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    IconButton(
                        onClick = onDeleteDay,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pdf_delete_day_${day.dayNumber}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = if (canDeleteDay) "Remove Day ${day.dayNumber}" else "Clear Day ${day.dayNumber}",
                            tint = DangerRed
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = editingDateInline,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                ) {
                    HorizontalDivider(color = BorderSlate)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TravelDatePickerField(
                            label = "Day ${day.dayNumber} Date",
                            value = dateInput,
                            onDateSelected = { picked ->
                                dateInput = picked
                                dateError = null
                            },
                            placeholder = "Pick date",
                            allowClear = true,
                            onClear = { dateInput = ""; dateError = null },
                            modifier = Modifier.weight(1f),
                            testTag = "pdf_inline_day_date_input_${day.dayNumber}"
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PrimaryIndigo,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val trimmed = dateInput.trim()
                                    if (trimmed.isNotBlank() && !INLINE_ISO_DATE_REGEX.matches(trimmed)) {
                                        dateError = "Use YYYY-MM-DD or clear"
                                    } else {
                                        onSaveDayDate(trimmed)
                                        editingDateInline = false
                                    }
                                }
                                .testTag("pdf_inline_day_date_save_${day.dayNumber}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Save day date",
                                    tint = CardBackground,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    if (dateError != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = dateError!!,
                            style = MaterialTheme.typography.labelSmall.copy(color = DangerRed)
                        )
                    }
                    if (!day.date.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                dateInput = ""
                                onSaveDayDate("")
                                editingDateInline = false
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Clear Date", color = SecondaryText, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditableActivityTimelineCard(
    dayNumber: Int,
    availableDays: List<Int>,
    index: Int,
    totalCount: Int,
    activity: ExtractedActivity,
    isInlineEditing: Boolean,
    isGeocodingThis: Boolean,
    onToggleInlineEdit: () -> Unit,
    onInlineChange: (ExtractedActivity) -> Unit,
    onMoveToDay: (Int) -> Unit,
    onOpenCoordinatesDialog: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onVerify: () -> Unit,
    onResolvePin: () -> Unit
) {
    var nameText by remember(activity.id) { mutableStateOf(activity.name) }
    var locationText by remember(activity.id) { mutableStateOf(activity.location) }
    var startTimeText by remember(activity.id) { mutableStateOf(activity.startTime.orEmpty()) }
    var durationText by remember(activity.id) { mutableStateOf(activity.durationMinutes?.toString().orEmpty()) }
    var descriptionText by remember(activity.id) { mutableStateOf(activity.description) }

    // Keep local fields in sync when Undo / Reset / Geocoding updates the model externally
    LaunchedEffect(activity) {
        if (nameText != activity.name) nameText = activity.name
        if (locationText != activity.location) locationText = activity.location
        val expectedTime = activity.startTime.orEmpty()
        if (startTimeText != expectedTime) startTimeText = expectedTime
        val expectedDur = activity.durationMinutes?.toString().orEmpty()
        if (durationText != expectedDur && (durationText.toIntOrNull()?.coerceIn(5, 1440) != activity.durationMinutes)) {
            durationText = expectedDur
        }
        if (descriptionText != activity.description) descriptionText = activity.description
    }

    val cardBorder = if (isInlineEditing) PrimaryIndigo else BorderSlate

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CardBackground,
        border = BorderStroke(if (isInlineEditing) 1.5.dp else 1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pdf_activity_card_${activity.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleInlineEdit),
                verticalAlignment = Alignment.Top
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isInlineEditing) PrimaryIndigo else PrimaryIndigoSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (isInlineEditing) CardBackground else PrimaryIndigo,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    if (index < totalCount - 1 && !isInlineEditing) {
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(22.dp)
                                .background(PrimaryIndigoBorder)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activity.name.ifBlank { "New Activity — edit below" },
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = if (activity.name.isBlank()) WarningAmber else MainText,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        if (isInlineEditing) {
                            StatusPill(label = "Editing", tone = BadgeTone.PRIMARY)
                        } else if (activity.needsConfirmation) {
                            StatusPill(label = "Needs Review", tone = BadgeTone.WARNING)
                        } else if (activity.category.isNotBlank()) {
                            StatusPill(
                                label = activity.category.replaceFirstChar { it.uppercase() },
                                tone = BadgeTone.NEUTRAL
                            )
                        }
                    }

                    if (!isInlineEditing) {
                        Spacer(Modifier.height(5.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Schedule, null, tint = SecondaryText, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${activity.startTime ?: "Flexible time"} • ${activity.durationMinutes?.let { Formatters.formatDuration(it) } ?: "Est. 1h"}",
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }

                        if (activity.location.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.LocationOn, null, tint = PrimaryIndigo, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = activity.location,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = PrimaryIndigo,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            }
                        }

                        if (activity.description.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = activity.description,
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ActivityPinStatusChip(
                                hasCoordinates = activity.hasCoordinates,
                                isGeocoding = isGeocodingThis,
                                activityId = activity.id,
                                onResolvePin = onResolvePin
                            )
                            if (activity.needsConfirmation) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = WarningSoft,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onVerify)
                                        .testTag("pdf_verify_activity_${activity.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.CheckCircle, null, tint = WarningAmber, modifier = Modifier.size(12.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Mark Verified",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = MainText,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Inline Editable Fields Panel (Live Updates)
            AnimatedVisibility(
                visible = isInlineEditing,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TravelTextField(
                        value = nameText,
                        onValueChange = { updated ->
                            nameText = updated
                            onInlineChange(
                                activity.copy(
                                    name = updated.take(120),
                                    needsConfirmation = false
                                )
                            )
                        },
                        label = "Activity / Place Name",
                        placeholder = "e.g. Amber Fort Guided Tour",
                        testTag = "pdf_inline_activity_name_${activity.id}"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TravelTextField(
                            value = locationText,
                            onValueChange = { updated ->
                                locationText = updated
                                onInlineChange(
                                    activity.copy(
                                        location = updated.take(180),
                                        needsConfirmation = false
                                    )
                                )
                            },
                            label = "Location / Address",
                            placeholder = "Landmark or area",
                            leadingIcon = Icons.Outlined.LocationOn,
                            modifier = Modifier.weight(1f),
                            testTag = "pdf_inline_activity_location_${activity.id}"
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (activity.hasCoordinates) SuccessSoft else PrimaryIndigoSoft,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isGeocodingThis, onClick = onResolvePin)
                                .testTag("pdf_inline_pin_activity_${activity.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isGeocodingThis) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = PrimaryIndigo
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (activity.hasCoordinates) Icons.Outlined.LocationOn else Icons.Outlined.MyLocation,
                                        contentDescription = "Auto-pin location",
                                        tint = if (activity.hasCoordinates) SuccessGreen else PrimaryIndigo,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TravelTimePickerField(
                            label = "Start Time",
                            value = startTimeText,
                            onTimeSelected = { updated ->
                                startTimeText = updated
                                onInlineChange(
                                    activity.copy(
                                        startTime = updated.trim().ifBlank { null }?.take(40),
                                        needsConfirmation = false
                                    )
                                )
                            },
                            placeholder = "Flexible",
                            modifier = Modifier.weight(1f),
                            testTag = "pdf_inline_activity_time_${activity.id}"
                        )
                        TravelTextField(
                            value = durationText,
                            onValueChange = { updated ->
                                val digits = updated.filter { it.isDigit() }.take(4)
                                durationText = digits
                                val mins = digits.toIntOrNull()?.coerceIn(5, 1440)
                                onInlineChange(
                                    activity.copy(
                                        durationMinutes = mins,
                                        needsConfirmation = false
                                    )
                                )
                            },
                            label = "Mins",
                            placeholder = "90",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.65f),
                            testTag = "pdf_inline_activity_duration_${activity.id}"
                        )
                    }

                    TravelTextField(
                        value = descriptionText,
                        onValueChange = { updated ->
                            descriptionText = updated
                            onInlineChange(
                                activity.copy(
                                    description = updated.take(450),
                                    needsConfirmation = false
                                )
                            )
                        },
                        label = "Description / Notes",
                        placeholder = "Highlights, entry fee, or tips",
                        singleLine = false,
                        maxLines = 3,
                        testTag = "pdf_inline_activity_desc_${activity.id}"
                    )

                    Text(
                        text = "Category",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = SecondaryText,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        QUICK_ACTIVITY_CATEGORIES.forEach { cat ->
                            val selected = activity.category.equals(cat, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onInlineChange(activity.copy(category = cat, needsConfirmation = false))
                                },
                                label = { Text(cat.replaceFirstChar { it.uppercase() }) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryIndigoSoft,
                                    selectedLabelColor = PrimaryIndigo
                                )
                            )
                        }
                    }

                    if (availableDays.size > 1) {
                        Text(
                            text = "Move to Day",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = SecondaryText,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            availableDays.forEach { d ->
                                FilterChip(
                                    selected = d == dayNumber,
                                    onClick = { onMoveToDay(d) },
                                    label = { Text("Day $d") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryIndigo,
                                        selectedLabelColor = CardBackground
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = BorderSlate)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onToggleInlineEdit,
                        modifier = Modifier.testTag("pdf_edit_activity_${activity.id}")
                    ) {
                        Icon(
                            imageVector = if (isInlineEditing) Icons.Outlined.Check else Icons.Outlined.Edit,
                            contentDescription = if (isInlineEditing) "Finish editing activity" else "Edit activity inline",
                            tint = PrimaryIndigo,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isInlineEditing) "Done" else "Edit",
                            color = PrimaryIndigo,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    if (isInlineEditing) {
                        IconButton(
                            onClick = onOpenCoordinatesDialog,
                            modifier = Modifier.testTag("pdf_coords_activity_${activity.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "Edit exact coordinates",
                                tint = SecondaryText
                            )
                        }
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pdf_delete_activity_${activity.id}")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove activity", tint = DangerRed)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMoveUp, enabled = index > 0) {
                        Icon(
                            Icons.Outlined.ArrowUpward,
                            contentDescription = "Move activity up",
                            tint = if (index > 0) MainText else SecondaryText.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(onClick = onMoveDown, enabled = index < totalCount - 1) {
                        Icon(
                            Icons.Outlined.ArrowDownward,
                            contentDescription = "Move activity down",
                            tint = if (index < totalCount - 1) MainText else SecondaryText.copy(alpha = 0.35f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityPinStatusChip(
    hasCoordinates: Boolean,
    isGeocoding: Boolean,
    activityId: String,
    onResolvePin: () -> Unit
) {
    if (hasCoordinates) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = SuccessSoft
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.LocationOn, null, tint = SuccessGreen, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "Map Pin Ready",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = SuccessGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = SurfaceSubtle,
            border = BorderStroke(1.dp, BorderSlate),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = !isGeocoding, onClick = onResolvePin)
                .testTag("pdf_pin_activity_$activityId")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isGeocoding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.8.dp,
                        color = PrimaryIndigo
                    )
                } else {
                    Icon(Icons.Outlined.MyLocation, null, tint = PrimaryIndigo, modifier = Modifier.size(12.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isGeocoding) "Pinning..." else "Pin on Map",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = PrimaryIndigo,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditableMealTimelineCard(
    dayNumber: Int,
    availableDays: List<Int>,
    index: Int,
    totalCount: Int,
    meal: ExtractedMeal,
    isInlineEditing: Boolean,
    onToggleInlineEdit: () -> Unit,
    onInlineChange: (ExtractedMeal) -> Unit,
    onMoveToDay: (Int) -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val mealTypes = remember {
        listOf(
            ItineraryItemType.BREAKFAST,
            ItineraryItemType.LUNCH,
            ItineraryItemType.DINNER
        )
    }
    var locationText by remember(meal.id) { mutableStateOf(meal.location) }
    var timeText by remember(meal.id) { mutableStateOf(meal.time.orEmpty()) }
    var notesText by remember(meal.id) { mutableStateOf(meal.notes) }

    LaunchedEffect(meal) {
        if (locationText != meal.location) locationText = meal.location
        val expectedTime = meal.time.orEmpty()
        if (timeText != expectedTime) timeText = expectedTime
        if (notesText != meal.notes) notesText = meal.notes
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CardBackground,
        border = BorderStroke(if (isInlineEditing) 1.5.dp else 1.dp, if (isInlineEditing) PrimaryIndigo else BorderSlate),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pdf_meal_card_${meal.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleInlineEdit),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(WarningSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Restaurant, null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = meal.parsedItineraryType.label,
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = MainText,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        if (isInlineEditing) {
                            StatusPill(label = "Editing", tone = BadgeTone.PRIMARY)
                        } else if (meal.hasCoordinates) {
                            StatusPill(label = "Pinned", tone = BadgeTone.SUCCESS)
                        } else {
                            StatusPill(label = meal.time ?: "Flexible", tone = BadgeTone.WARNING)
                        }
                    }
                    if (!isInlineEditing) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = meal.location.ifBlank { "Venue TBD — tap to edit inline" },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (meal.location.isBlank()) SecondaryText else PrimaryIndigo,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        if (meal.notes.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = meal.notes,
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isInlineEditing,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        mealTypes.forEach { t ->
                            FilterChip(
                                selected = meal.parsedItineraryType == t,
                                onClick = { onInlineChange(meal.copy(type = t.apiValue)) },
                                label = { Text(t.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryIndigoSoft,
                                    selectedLabelColor = PrimaryIndigo
                                )
                            )
                        }
                    }
                    TravelTextField(
                        value = locationText,
                        onValueChange = { updated ->
                            locationText = updated
                            onInlineChange(meal.copy(location = updated.take(180)))
                        },
                        label = "Restaurant / Venue",
                        placeholder = "e.g. Johari Bazar Thali House",
                        leadingIcon = Icons.Outlined.LocationOn,
                        testTag = "pdf_inline_meal_location_${meal.id}"
                    )
                    TravelTimePickerField(
                        label = "Time (optional)",
                        value = timeText,
                        onTimeSelected = { updated ->
                            timeText = updated
                            onInlineChange(meal.copy(time = updated.trim().ifBlank { null }?.take(40)))
                        },
                        placeholder = "Flexible",
                        testTag = "pdf_inline_meal_time_${meal.id}"
                    )
                    TravelTextField(
                        value = notesText,
                        onValueChange = { updated ->
                            notesText = updated
                            onInlineChange(meal.copy(notes = updated.take(300)))
                        },
                        label = "Notes (optional)",
                        placeholder = "Included in package / cuisine preference",
                        singleLine = false,
                        maxLines = 2,
                        testTag = "pdf_inline_meal_notes_${meal.id}"
                    )
                    if (availableDays.size > 1) {
                        Text(
                            text = "Move to Day",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = SecondaryText,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            availableDays.forEach { d ->
                                FilterChip(
                                    selected = d == dayNumber,
                                    onClick = { onMoveToDay(d) },
                                    label = { Text("Day $d") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryIndigo,
                                        selectedLabelColor = CardBackground
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = BorderSlate)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onToggleInlineEdit,
                        modifier = Modifier.testTag("pdf_edit_meal_${meal.id}")
                    ) {
                        Icon(
                            imageVector = if (isInlineEditing) Icons.Outlined.Check else Icons.Outlined.Edit,
                            contentDescription = if (isInlineEditing) "Finish editing meal" else "Edit meal inline",
                            tint = PrimaryIndigo,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isInlineEditing) "Done" else "Edit",
                            color = PrimaryIndigo,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pdf_delete_meal_${meal.id}")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove meal", tint = DangerRed)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMoveUp, enabled = index > 0) {
                        Icon(
                            Icons.Outlined.ArrowUpward,
                            contentDescription = "Move meal up",
                            tint = if (index > 0) MainText else SecondaryText.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(onClick = onMoveDown, enabled = index < totalCount - 1) {
                        Icon(
                            Icons.Outlined.ArrowDownward,
                            contentDescription = "Move meal down",
                            tint = if (index < totalCount - 1) MainText else SecondaryText.copy(alpha = 0.35f)
                        )
                    }
                }
            }
        }
    }
}
