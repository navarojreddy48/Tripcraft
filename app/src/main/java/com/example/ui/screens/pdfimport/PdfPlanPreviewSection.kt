package com.example.ui.screens.pdfimport

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.models.ExtractedAccommodation
import com.example.data.models.ExtractedActivity
import com.example.data.models.ExtractedExpenseEstimate
import com.example.data.models.ExtractedMeal
import com.example.data.models.ExtractedTransport
import com.example.data.models.ExtractedTravelPlan
import com.example.data.remote.GeocodedLocation
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PlaceSearchPickerDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelDatePickerField
import com.example.ui.components.TravelTextField
import com.example.ui.screens.auth.SuccessBanner
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters
import com.example.viewmodel.PdfImportUiState

private enum class PreviewFilterTab(val label: String) {
    ALL("All"),
    SCHEDULE("Schedule"),
    LOGISTICS("Logistics"),
    BUDGET_NOTES("Budget & Notes")
}

private val TRIP_ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

@Composable
fun PdfPlanPreviewSection(
    uiState: PdfImportUiState,
    plan: ExtractedTravelPlan,
    onCaptureUndoCheckpoint: () -> Unit,
    onUndoEdit: () -> Unit,
    onResetToOriginal: () -> Unit,
    onEditTripMetadata: (String, String, String, String, String, Boolean, Double?, Double?) -> Unit,
    onAddDay: () -> Int,
    onEditDayDate: (Int, String) -> Unit,
    onRemoveDay: (Int) -> Unit,
    onAddBlankActivityInline: (Int) -> String,
    onUpdateActivityInline: (Int, ExtractedActivity) -> Unit,
    onMoveActivityToDay: (Int, Int, String) -> Unit,
    onSaveActivity: (Int, Int, ExtractedActivity, Boolean) -> Unit,
    onVerifyActivity: (Int, String) -> Unit,
    onRemoveActivity: (Int, String) -> Unit,
    onMoveActivity: (Int, Int, Int) -> Unit,
    onResolveSingleActivityCoordinate: (Int, String) -> Unit,
    onAddBlankMealInline: (Int) -> String,
    onUpdateMealInline: (Int, ExtractedMeal) -> Unit,
    onMoveMealToDay: (Int, Int, String) -> Unit,
    onRemoveMeal: (Int, String) -> Unit,
    onMoveMeal: (Int, Int, Int) -> Unit,
    onSaveTransport: (ExtractedTransport, Boolean) -> Unit,
    onAssignTransportDay: (String, Int) -> Unit,
    onRemoveTransport: (String) -> Unit,
    onSaveAccommodation: (ExtractedAccommodation, Boolean) -> Unit,
    onRemoveAccommodation: (String) -> Unit,
    onAddBlankEstimatedExpenseInline: () -> String,
    onUpdateEstimatedExpenseInline: (ExtractedExpenseEstimate) -> Unit,
    onRemoveEstimatedExpense: (String) -> Unit,
    onSyncOverallBudgetFromEstimates: () -> Unit,
    onSaveNote: (Int?, String) -> Unit,
    onRemoveNote: (Int) -> Unit,
    onToggleIncludeTransport: (Boolean) -> Unit,
    onToggleTransferBudget: (Boolean) -> Unit,
    onResolveAllCoordinates: () -> Unit,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    onChooseAnotherPdf: () -> Unit,
    onProceedToGroupSelection: () -> Unit
) {
    val dayNumbers = remember(plan.days) {
        val nums = plan.days.map { it.dayNumber }.distinct().sorted()
        if (nums.isEmpty()) listOf(1) else nums
    }
    // null = "All Days" view; Int = single focused day
    var selectedDay by remember { mutableStateOf<Int?>(null) }
    if (selectedDay != null && selectedDay !in dayNumbers) {
        selectedDay = null
    }
    var collapsedDays by remember { mutableStateOf<Set<Int>>(emptySet()) }

    var selectedTab by remember { mutableStateOf(PreviewFilterTab.ALL) }
    var editingTripInline by remember { mutableStateOf(false) }
    var editingActivityId by remember { mutableStateOf<String?>(null) }
    var editingMealId by remember { mutableStateOf<String?>(null) }
    var editingEstimateId by remember { mutableStateOf<String?>(null) }

    var confirmingDeleteDay by remember { mutableStateOf<Int?>(null) }
    var coordinatesDialogActivity by remember { mutableStateOf<Pair<Int, ExtractedActivity>?>(null) }
    var editingTransport by remember { mutableStateOf<Pair<ExtractedTransport?, Boolean>?>(null) }
    var editingAccommodation by remember { mutableStateOf<Pair<ExtractedAccommodation?, Boolean>?>(null) }
    var editingNote by remember { mutableStateOf<Pair<Int?, String?>?>(null) }
    var showRawText by remember { mutableStateOf(false) }

    val visibleDays = remember(plan.days, selectedDay) {
        val sorted = plan.days.sortedBy { it.dayNumber }
        if (selectedDay == null) sorted else sorted.filter { it.dayNumber == selectedDay }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("pdf_preview_screen")
    ) {
        // Editorial Draft Toolbar (Source File + Undo/Reset)
        Surface(
            color = CardBackground,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = PrimaryIndigo,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = plan.sourceFileName.ifBlank { "Extracted Schedule Draft" },
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = MainText,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uiState.canUndo) {
                            TextButton(
                                onClick = onUndoEdit,
                                modifier = Modifier.testTag("pdf_undo_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                                    contentDescription = "Undo edit",
                                    tint = PrimaryIndigo,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Undo", color = PrimaryIndigo, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (uiState.hasModifiedDraft) {
                            TextButton(
                                onClick = {
                                    editingTripInline = false
                                    editingActivityId = null
                                    editingMealId = null
                                    editingEstimateId = null
                                    onResetToOriginal()
                                },
                                modifier = Modifier.testTag("pdf_reset_draft_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.RestartAlt,
                                    contentDescription = "Reset draft",
                                    tint = SecondaryText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text("Reset", color = SecondaryText, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                HorizontalDivider(color = BorderSlate)
            }
        }

        // Scrollable Editable Preview Body
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (uiState.errorMessage != null) {
                item { ErrorBanner(message = uiState.errorMessage) }
            }
            if (uiState.infoMessage != null) {
                item { SuccessBanner(message = uiState.infoMessage) }
            }

            // Missing / Needs Confirmation Alert Banner with Quick-Fix CTA
            if (plan.missingFields.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = WarningSoft,
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pdf_missing_fields_banner")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = "Needs confirmation",
                                        tint = WarningAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Review Needed (${plan.missingFields.size})",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = MainText,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        if (!editingTripInline) onCaptureUndoCheckpoint()
                                        editingTripInline = true
                                    }
                                ) {
                                    Text("Fix Inline", color = PrimaryIndigo, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            plan.missingFields.forEach { msg ->
                                Text(
                                    text = "• $msg",
                                    style = MaterialTheme.typography.bodySmall.copy(color = MainText),
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Hero Inline-Editable Trip Summary Card
            item {
                InlineEditableTripSummaryCard(
                    plan = plan,
                    isEditing = editingTripInline,
                    onSearchPlaces = onSearchPlaces,
                    onToggleEdit = {
                        if (!editingTripInline) onCaptureUndoCheckpoint()
                        editingTripInline = !editingTripInline
                    },
                    onInlineUpdate = { name, dest, start, end, budget, lat, lon ->
                        onEditTripMetadata(name, dest, start, end, budget, false, lat, lon)
                    }
                )
            }

            // Section Filter Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreviewFilterTab.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(tab.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigo,
                                selectedLabelColor = CardBackground,
                                containerColor = CardBackground,
                                labelColor = SecondaryText
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedTab == tab,
                                borderColor = BorderSlate,
                                selectedBorderColor = PrimaryIndigo
                            ),
                            modifier = Modifier.testTag("pdf_filter_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            // --- DAY-WISE SCHEDULE SECTION ---
            if (selectedTab == PreviewFilterTab.ALL || selectedTab == PreviewFilterTab.SCHEDULE) {
                item {
                    SectionHeader(title = "Day-Wise Itinerary (${plan.totalActivitiesCount} stops, ${plan.totalMealsCount} meals)")
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedDay == null,
                            onClick = { selectedDay = null },
                            label = { Text("All Days (${plan.days.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigo,
                                selectedLabelColor = CardBackground,
                                containerColor = CardBackground,
                                labelColor = SecondaryText
                            ),
                            modifier = Modifier.testTag("pdf_all_days_chip")
                        )
                        dayNumbers.forEach { d ->
                            val dayObj = plan.days.firstOrNull { it.dayNumber == d }
                            val dateSuffix = dayObj?.date?.takeIf { it.isNotBlank() }?.takeLast(5)
                            val label = if (dateSuffix != null) "Day $d ($dateSuffix)" else "Day $d"
                            FilterChip(
                                selected = selectedDay == d,
                                onClick = { selectedDay = d },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryIndigoSoft,
                                    selectedLabelColor = PrimaryIndigo,
                                    containerColor = CardBackground,
                                    labelColor = SecondaryText
                                ),
                                modifier = Modifier.testTag("pdf_day_chip_$d")
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = {
                                val added = onAddDay()
                                collapsedDays = collapsedDays - added
                                selectedDay = added
                            },
                            label = { Text("+ Add Day") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = CardBackground,
                                labelColor = PrimaryIndigo
                            ),
                            modifier = Modifier.testTag("pdf_add_day_chip")
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(
                        text = if (uiState.isGeocodingAll) "Resolving Map Pins..." else "Auto-Pin All Unlocated Stops",
                        icon = Icons.Outlined.Map,
                        enabled = !uiState.isGeocodingAll && plan.totalActivitiesCount > 0,
                        onClick = onResolveAllCoordinates,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "pdf_resolve_map_pins_button"
                    )
                    AnimatedVisibility(visible = !uiState.geocodingStatusMessage.isNullOrBlank()) {
                        Text(
                            text = uiState.geocodingStatusMessage.orEmpty(),
                            style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo),
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }

                visibleDays.forEach { day ->
                    val isAllDaysMode = selectedDay == null
                    val isDayExpanded = !isAllDaysMode || day.dayNumber !in collapsedDays

                    item(key = "day_header_${day.dayNumber}") {
                        DayControlHeaderCard(
                            day = day,
                            canDeleteDay = plan.days.size > 1,
                            isExpanded = isDayExpanded,
                            showExpandToggle = isAllDaysMode && plan.days.size > 1,
                            onToggleExpand = {
                                collapsedDays = if (day.dayNumber in collapsedDays) {
                                    collapsedDays - day.dayNumber
                                } else {
                                    collapsedDays + day.dayNumber
                                }
                            },
                            onSaveDayDate = { newDate -> onEditDayDate(day.dayNumber, newDate) },
                            onDeleteDay = {
                                if (day.activities.isEmpty() && day.meals.isEmpty()) {
                                    onRemoveDay(day.dayNumber)
                                } else {
                                    confirmingDeleteDay = day.dayNumber
                                }
                            }
                        )
                    }

                    if (isDayExpanded) {
                        if (day.activities.isEmpty()) {
                            item(key = "empty_activities_day_${day.dayNumber}") {
                                TravelCard {
                                    Text(
                                        text = "No visiting places scheduled for Day ${day.dayNumber} yet. Tap \"Add Activity\" below to add stops inline.",
                                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                                    )
                                }
                            }
                        } else {
                            items(
                                count = day.activities.size,
                                key = { idx -> "day_${day.dayNumber}_act_${day.activities[idx].id}" }
                            ) { idx ->
                                val act = day.activities[idx]
                                val isEditing = editingActivityId == act.id
                                EditableActivityTimelineCard(
                                    dayNumber = day.dayNumber,
                                    availableDays = dayNumbers,
                                    index = idx,
                                    totalCount = day.activities.size,
                                    activity = act,
                                    isInlineEditing = isEditing,
                                    isGeocodingThis = uiState.geocodingActivityId == act.id,
                                    onToggleInlineEdit = {
                                        if (!isEditing) onCaptureUndoCheckpoint()
                                        editingActivityId = if (isEditing) null else act.id
                                    },
                                    onInlineChange = { updated ->
                                        onUpdateActivityInline(day.dayNumber, updated)
                                    },
                                    onMoveToDay = { targetDay ->
                                        onMoveActivityToDay(day.dayNumber, targetDay, act.id)
                                        if (selectedDay != null) selectedDay = targetDay
                                    },
                                    onOpenCoordinatesDialog = {
                                        coordinatesDialogActivity = day.dayNumber to act
                                    },
                                    onDelete = {
                                        if (editingActivityId == act.id) editingActivityId = null
                                        onRemoveActivity(day.dayNumber, act.id)
                                    },
                                    onMoveUp = { onMoveActivity(day.dayNumber, idx, -1) },
                                    onMoveDown = { onMoveActivity(day.dayNumber, idx, 1) },
                                    onVerify = { onVerifyActivity(day.dayNumber, act.id) },
                                    onResolvePin = { onResolveSingleActivityCoordinate(day.dayNumber, act.id) }
                                )
                            }
                        }

                        if (day.meals.isNotEmpty()) {
                            item(key = "meals_label_day_${day.dayNumber}") {
                                Text(
                                    text = "Day ${day.dayNumber} Meal Schedule (${day.meals.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = MainText,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                            items(
                                count = day.meals.size,
                                key = { idx -> "day_${day.dayNumber}_meal_${day.meals[idx].id}" }
                            ) { idx ->
                                val meal = day.meals[idx]
                                val isEditing = editingMealId == meal.id
                                EditableMealTimelineCard(
                                    dayNumber = day.dayNumber,
                                    availableDays = dayNumbers,
                                    index = idx,
                                    totalCount = day.meals.size,
                                    meal = meal,
                                    isInlineEditing = isEditing,
                                    onToggleInlineEdit = {
                                        if (!isEditing) onCaptureUndoCheckpoint()
                                        editingMealId = if (isEditing) null else meal.id
                                    },
                                    onInlineChange = { updated ->
                                        onUpdateMealInline(day.dayNumber, updated)
                                    },
                                    onMoveToDay = { targetDay ->
                                        onMoveMealToDay(day.dayNumber, targetDay, meal.id)
                                        if (selectedDay != null) selectedDay = targetDay
                                    },
                                    onDelete = {
                                        if (editingMealId == meal.id) editingMealId = null
                                        onRemoveMeal(day.dayNumber, meal.id)
                                    },
                                    onMoveUp = { onMoveMeal(day.dayNumber, idx, -1) },
                                    onMoveDown = { onMoveMeal(day.dayNumber, idx, 1) }
                                )
                            }
                        }

                        item(key = "day_actions_${day.dayNumber}") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SecondaryButton(
                                    text = "Add Activity",
                                    icon = Icons.Outlined.Add,
                                    onClick = {
                                        val createdId = onAddBlankActivityInline(day.dayNumber)
                                        editingActivityId = createdId
                                    },
                                    modifier = Modifier.weight(1f),
                                    testTag = "pdf_add_activity_day_${day.dayNumber}"
                                )
                                SecondaryButton(
                                    text = "Add Meal",
                                    icon = Icons.Outlined.Restaurant,
                                    onClick = {
                                        val createdId = onAddBlankMealInline(day.dayNumber)
                                        editingMealId = createdId
                                    },
                                    modifier = Modifier.weight(1f),
                                    testTag = "pdf_add_meal_day_${day.dayNumber}"
                                )
                            }
                        }
                    }
                }
            }

            // --- LOGISTICS SECTION (Transport & Accommodations) ---
            if (selectedTab == PreviewFilterTab.ALL || selectedTab == PreviewFilterTab.LOGISTICS) {
                item {
                    SectionHeader(title = "Travel Logistics")
                }
                item {
                    EditableTransportationCard(
                        transports = plan.transportation,
                        availableDays = dayNumbers,
                        includeAsStops = uiState.includeTransportationAsStops,
                        onToggleIncludeAsStops = onToggleIncludeTransport,
                        onAddTransport = { editingTransport = null to true },
                        onEditTransport = { editingTransport = it to false },
                        onAssignTransportDay = onAssignTransportDay,
                        onRemoveTransport = onRemoveTransport
                    )
                }
                item {
                    EditableAccommodationsCard(
                        accommodations = plan.accommodations,
                        onAddAccommodation = { editingAccommodation = null to true },
                        onEditAccommodation = { editingAccommodation = it to false },
                        onRemoveAccommodation = onRemoveAccommodation
                    )
                }
            }

            // --- INR ESTIMATED EXPENSES & NOTES SECTION ---
            if (selectedTab == PreviewFilterTab.ALL || selectedTab == PreviewFilterTab.BUDGET_NOTES) {
                item {
                    SectionHeader(title = "INR Estimates & Notes")
                }
                item {
                    EditableEstimatedCostsCard(
                        plan = plan,
                        editingEstimateId = editingEstimateId,
                        transferBudget = uiState.transferEstimatedBudget,
                        isExistingGroup = uiState.targetMode == com.example.viewmodel.ImportTargetMode.EXISTING_GROUP,
                        onToggleTransferBudget = onToggleTransferBudget,
                        onAddEstimateInline = {
                            val newId = onAddBlankEstimatedExpenseInline()
                            editingEstimateId = newId
                        },
                        onToggleInlineEditEstimate = { id ->
                            val opening = editingEstimateId != id
                            if (opening) onCaptureUndoCheckpoint()
                            editingEstimateId = if (opening) id else null
                        },
                        onInlineUpdateEstimate = onUpdateEstimatedExpenseInline,
                        onRemoveEstimate = { id ->
                            if (editingEstimateId == id) editingEstimateId = null
                            onRemoveEstimatedExpense(id)
                        },
                        onSyncOverallBudget = onSyncOverallBudgetFromEstimates
                    )
                }
                item {
                    EditableTravelNotesCard(
                        notes = plan.notes,
                        onAddNote = { editingNote = null to null },
                        onEditNote = { idx, text -> editingNote = idx to text },
                        onRemoveNote = onRemoveNote
                    )
                }
                if (plan.extractedRawSummary.isNotBlank()) {
                    item {
                        RawExtractedSummaryCard(
                            rawSummary = plan.extractedRawSummary,
                            expanded = showRawText,
                            onToggle = { showRawText = !showRawText }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        // Sticky Bottom Import Footer Bar with Safe Navigation Inset Padding
        Surface(
            color = CardBackground,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, BorderSlate),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${plan.days.size}d • ${plan.totalActivitiesCount} stops • ${plan.totalMealsCount} meals" +
                            (plan.effectiveBudgetEstimate?.let { " • ${Formatters.formatCurrency(it)}" } ?: ""),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = MainText,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onChooseAnotherPdf,
                        modifier = Modifier.testTag("pdf_choose_another_button")
                    ) {
                        Text("Change PDF", color = SecondaryText, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.height(6.dp))
                PrimaryButton(
                    text = "Continue to Destination Group",
                    icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    onClick = onProceedToGroupSelection,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "pdf_continue_to_group_button"
                )
            }
        }
    }

    // --- SECONDARY DIALOGS (Delete Day Confirm, Manual Coordinates, Logistics, Notes) ---

    confirmingDeleteDay?.let { dayToDelete ->
        AlertDialog(
            onDismissRequest = { confirmingDeleteDay = null },
            containerColor = CardBackground,
            title = {
                Text(
                    text = if (plan.days.size > 1) "Remove Day $dayToDelete?" else "Clear Day 1?",
                    style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = if (plan.days.size > 1) {
                        "This removes Day $dayToDelete and its stops/meals from this draft. Remaining days will be renumbered cleanly (you can Undo anytime)."
                    } else {
                        "This clears all stops and meals from Day 1 (you can Undo anytime)."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveDay(dayToDelete)
                        confirmingDeleteDay = null
                    }
                ) {
                    Text(if (plan.days.size > 1) "Remove Day" else "Clear Day", color = DangerRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDeleteDay = null }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }

    coordinatesDialogActivity?.let { (sourceDay, existing) ->
        EditExtractedActivityDialog(
            dayNumber = sourceDay,
            availableDays = dayNumbers,
            existing = existing,
            biasLatitude = plan.destinationLatitude,
            biasLongitude = plan.destinationLongitude,
            onSearchPlaces = onSearchPlaces,
            onDismiss = { coordinatesDialogActivity = null },
            onSave = { targetDay, updated ->
                onSaveActivity(sourceDay, targetDay, updated, false)
                if (selectedDay != null) selectedDay = targetDay
                coordinatesDialogActivity = null
            }
        )
    }

    editingTransport?.let { (existing, isNew) ->
        EditTransportDialog(
            existing = existing,
            availableDays = dayNumbers,
            onDismiss = { editingTransport = null },
            onSave = { updated ->
                onSaveTransport(updated, isNew)
                editingTransport = null
            }
        )
    }

    editingAccommodation?.let { (existing, isNew) ->
        EditAccommodationDialog(
            existing = existing,
            onDismiss = { editingAccommodation = null },
            onSave = { updated ->
                onSaveAccommodation(updated, isNew)
                editingAccommodation = null
            }
        )
    }

    editingNote?.let { (idx, existingText) ->
        EditTravelNoteDialog(
            existingNote = existingText,
            onDismiss = { editingNote = null },
            onSave = { text ->
                onSaveNote(idx, text)
                editingNote = null
            }
        )
    }
}

@Composable
private fun InlineEditableTripSummaryCard(
    plan: ExtractedTravelPlan,
    isEditing: Boolean,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    onToggleEdit: () -> Unit,
    onInlineUpdate: (String, String, String, String, String, Double?, Double?) -> Unit
) {
    var tripName by remember { mutableStateOf(plan.tripName.orEmpty()) }
    var destination by remember { mutableStateOf(plan.destination.orEmpty()) }
    var destLat by remember { mutableStateOf(plan.destinationLatitude) }
    var destLon by remember { mutableStateOf(plan.destinationLongitude) }
    var startDate by remember { mutableStateOf(plan.startDate.orEmpty()) }
    var endDate by remember { mutableStateOf(plan.endDate.orEmpty()) }
    var budgetText by remember {
        mutableStateOf(plan.estimatedBudget?.let { if (it > 0.0) it.toLong().toString() else "" }.orEmpty())
    }
    var showDestPicker by remember { mutableStateOf(false) }

    LaunchedEffect(plan.tripName, plan.destination, plan.destinationLatitude, plan.destinationLongitude, plan.startDate, plan.endDate, plan.estimatedBudget) {
        if (!isEditing) {
            tripName = plan.tripName.orEmpty()
            destination = plan.destination.orEmpty()
            destLat = plan.destinationLatitude
            destLon = plan.destinationLongitude
            startDate = plan.startDate.orEmpty()
            endDate = plan.endDate.orEmpty()
            budgetText = plan.estimatedBudget?.let { if (it > 0.0) it.toLong().toString() else "" }.orEmpty()
        }
    }

    val dateOrderInvalid = Formatters.isEndDateBeforeStartDate(startDate, endDate)
    val parsedBudgetPreview = budgetText.trim().replace(",", "").toDoubleOrNull()?.takeIf { it > 0.0 }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CardBackground,
        border = BorderStroke(if (isEditing) 1.5.dp else 1.dp, if (isEditing) PrimaryIndigo else BorderSlate),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pdf_trip_summary_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleEdit),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plan.tripName ?: "Trip Name Not Specified",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = if (plan.tripName.isNullOrBlank()) WarningAmber else MainText,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = plan.destination ?: "Destination missing — tap to set inline",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (plan.destination.isNullOrBlank()) WarningAmber else PrimaryIndigo,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isEditing) PrimaryIndigo else PrimaryIndigoSoft,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleEdit)
                        .testTag("pdf_toggle_trip_inline_edit")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Outlined.Check else Icons.Outlined.Edit,
                            contentDescription = if (isEditing) "Finish editing trip info" else "Edit trip info inline",
                            tint = if (isEditing) CardBackground else PrimaryIndigo,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isEditing) "Done" else "Edit",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isEditing) CardBackground else PrimaryIndigo,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = BorderSlate)
            Spacer(Modifier.height(10.dp))

            if (!isEditing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Travel Dates", style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText))
                        Text(
                            text = if (!plan.startDate.isNullOrBlank() || !plan.endDate.isNullOrBlank()) {
                                "${plan.startDate ?: "TBD"} → ${plan.endDate ?: "TBD"}"
                            } else {
                                "Flexible / Not set"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MainText,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Est. Budget (INR)", style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText))
                        Text(
                            text = plan.effectiveBudgetEstimate?.let { Formatters.formatCurrency(it) } ?: "Not specified",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = SuccessGreen,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isEditing,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TravelTextField(
                        value = tripName,
                        onValueChange = { updated ->
                            tripName = updated
                            onInlineUpdate(updated, destination, startDate, endDate, budgetText, destLat, destLon)
                        },
                        label = "Trip Name",
                        placeholder = "e.g. Rajasthan Heritage Tour",
                        testTag = "pdf_inline_trip_name"
                    )
                    TravelTextField(
                        value = destination,
                        onValueChange = { updated ->
                            destination = updated
                            destLat = null
                            destLon = null
                            onInlineUpdate(tripName, updated, startDate, endDate, budgetText, null, null)
                        },
                        label = "Destination",
                        placeholder = "e.g. Jaipur & Udaipur, India",
                        leadingIcon = Icons.Outlined.LocationOn,
                        testTag = "pdf_inline_trip_destination"
                    )
                    SecondaryButton(
                        text = if (destLat != null && destLon != null) {
                            "Destination Pinned (Change)"
                        } else {
                            "Search & Choose Destination"
                        },
                        icon = Icons.Outlined.LocationOn,
                        onClick = { showDestPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "pdf_inline_search_destination_button"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TravelDatePickerField(
                            label = "Start Date",
                            value = startDate,
                            onDateSelected = { updated ->
                                startDate = updated
                                val safeEnd = if (Formatters.isEndDateBeforeStartDate(updated, endDate)) endDate else endDate
                                if (!Formatters.isEndDateBeforeStartDate(updated, safeEnd)) {
                                    onInlineUpdate(tripName, destination, updated, safeEnd, budgetText, destLat, destLon)
                                }
                            },
                            placeholder = "Pick start",
                            allowClear = true,
                            onClear = {
                                startDate = ""
                                onInlineUpdate(tripName, destination, "", endDate, budgetText, destLat, destLon)
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "pdf_inline_trip_start"
                        )
                        TravelDatePickerField(
                            label = "End Date",
                            value = endDate,
                            onDateSelected = { updated ->
                                endDate = updated
                                if (!Formatters.isEndDateBeforeStartDate(startDate, updated)) {
                                    onInlineUpdate(tripName, destination, startDate, updated, budgetText, destLat, destLon)
                                }
                            },
                            placeholder = "Pick end",
                            isError = dateOrderInvalid,
                            allowClear = true,
                            onClear = {
                                endDate = ""
                                onInlineUpdate(tripName, destination, startDate, "", budgetText, destLat, destLon)
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "pdf_inline_trip_end"
                        )
                    }
                    if (dateOrderInvalid) {
                        Text(
                            text = "End date cannot be earlier than start date.",
                            style = MaterialTheme.typography.labelSmall.copy(color = DangerRed)
                        )
                    }
                    TravelTextField(
                        value = budgetText,
                        onValueChange = { raw ->
                            val cleaned = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(12)
                            budgetText = cleaned
                            val safeStart = startDate.trim().takeIf { TRIP_ISO_DATE_REGEX.matches(it) }.orEmpty()
                            val safeEnd = endDate.trim().takeIf { TRIP_ISO_DATE_REGEX.matches(it) }.orEmpty()
                            if (!Formatters.isEndDateBeforeStartDate(safeStart, safeEnd)) {
                                onInlineUpdate(tripName, destination, safeStart, safeEnd, cleaned, destLat, destLon)
                            }
                        },
                        label = "Overall Trip Budget (₹ INR)",
                        placeholder = "e.g. 45000",
                        leadingIcon = Icons.Outlined.AccountBalanceWallet,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "pdf_inline_trip_budget"
                    )
                    if (parsedBudgetPreview != null) {
                        Text(
                            text = "Formatted Budget: ${Formatters.formatCurrency(parsedBudgetPreview)} (INR)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = SuccessGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }
    }

    if (showDestPicker) {
        PlaceSearchPickerDialog(
            title = "Choose Trip Destination",
            initialQuery = destination,
            autoSearchOnOpen = destination.isNotBlank(),
            onSearch = onSearchPlaces,
            onDismiss = { showDestPicker = false },
            onPlaceSelected = { place ->
                destination = place.displayName
                destLat = place.latitude
                destLon = place.longitude
                val safeStart = startDate.trim().takeIf { TRIP_ISO_DATE_REGEX.matches(it) }.orEmpty()
                val safeEnd = endDate.trim().takeIf { TRIP_ISO_DATE_REGEX.matches(it) }.orEmpty()
                onInlineUpdate(tripName, place.displayName, safeStart, safeEnd, budgetText, place.latitude, place.longitude)
                showDestPicker = false
            }
        )
    }
}
