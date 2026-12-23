package com.example.ui.screens.pdfimport

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.data.models.ExpenseCategory
import com.example.data.models.ExtractedAccommodation
import com.example.data.models.ExtractedExpenseEstimate
import com.example.data.models.ExtractedTransport
import com.example.data.models.ExtractedTravelPlan
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelTextField
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.utils.Formatters
import com.example.utils.TravelFinanceCalculator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditableTransportationCard(
    transports: List<ExtractedTransport>,
    availableDays: List<Int> = listOf(1),
    includeAsStops: Boolean,
    onToggleIncludeAsStops: (Boolean) -> Unit,
    onAddTransport: () -> Unit,
    onEditTransport: (ExtractedTransport) -> Unit,
    onAssignTransportDay: (String, Int) -> Unit = { _, _ -> },
    onRemoveTransport: (String) -> Unit
) {
    TravelCard(modifier = Modifier.testTag("pdf_transportation_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.DirectionsBus, null, tint = PrimaryIndigo, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Transportation (${transports.size})",
                    style = MaterialTheme.typography.titleSmall.copy(color = MainText, fontWeight = FontWeight.Bold)
                )
            }
            TextButton(
                onClick = onAddTransport,
                modifier = Modifier.testTag("pdf_add_transport_button")
            ) {
                Text("+ Add", color = PrimaryIndigo, fontWeight = FontWeight.SemiBold)
            }
        }

        if (transports.isEmpty()) {
            Text(
                text = "No transport legs extracted. Tap + Add to include trains, flights, or transfers.",
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceSubtle,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Include transport legs in itinerary",
                        style = MaterialTheme.typography.labelMedium.copy(color = MainText),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = includeAsStops,
                        onCheckedChange = onToggleIncludeAsStops,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CardBackground,
                            checkedTrackColor = PrimaryIndigo
                        )
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            transports.forEachIndexed { idx, t ->
                if (idx > 0) HorizontalDivider(color = BorderSlate, modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${t.mode}: ${t.from.ifBlank { "Origin" }} → ${t.to.ifBlank { "Destination" }}",
                            style = MaterialTheme.typography.bodyMedium.copy(color = MainText, fontWeight = FontWeight.SemiBold)
                        )
                        val detailLine = listOfNotNull(
                            t.date?.takeIf { it.isNotBlank() },
                            t.departureTime?.let { "Dep: $it" },
                            t.arrivalTime?.let { "Arr: $it" },
                            t.distanceText
                        ).joinToString(" • ")
                        Spacer(Modifier.height(4.dp))
                        if (t.hasAssignedDay) {
                            StatusPill(
                                label = "Day ${t.dayNumber}",
                                tone = BadgeTone.PRIMARY
                            )
                        } else {
                            StatusPill(
                                label = "Day not set — pick a day",
                                tone = BadgeTone.WARNING
                            )
                            Spacer(Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                availableDays.forEach { d ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { onAssignTransportDay(t.id, d) },
                                        label = { Text("Day $d") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = SurfaceSubtle,
                                            labelColor = MainText
                                        )
                                    )
                                }
                            }
                        }
                        if (detailLine.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(detailLine, style = MaterialTheme.typography.bodySmall.copy(color = PrimaryIndigo))
                        }
                        if (t.notes.isNotBlank()) {
                            Text(t.notes, style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText))
                        }
                    }
                    Row {
                        IconButton(onClick = { onEditTransport(t) }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit transport", tint = PrimaryIndigo)
                        }
                        IconButton(onClick = { onRemoveTransport(t.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove transport", tint = DangerRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditableAccommodationsCard(
    accommodations: List<ExtractedAccommodation>,
    onAddAccommodation: () -> Unit,
    onEditAccommodation: (ExtractedAccommodation) -> Unit,
    onRemoveAccommodation: (String) -> Unit
) {
    TravelCard(modifier = Modifier.testTag("pdf_accommodations_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.Hotel, null, tint = PrimaryIndigo, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Accommodations (${accommodations.size})",
                    style = MaterialTheme.typography.titleSmall.copy(color = MainText, fontWeight = FontWeight.Bold)
                )
            }
            TextButton(
                onClick = onAddAccommodation,
                modifier = Modifier.testTag("pdf_add_accommodation_button")
            ) {
                Text("+ Add", color = PrimaryIndigo, fontWeight = FontWeight.SemiBold)
            }
        }

        if (accommodations.isEmpty()) {
            Text(
                text = "No hotel or homestay details found in the PDF. Tap + Add if needed.",
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
        } else {
            Spacer(Modifier.height(6.dp))
            accommodations.forEachIndexed { idx, stay ->
                if (idx > 0) HorizontalDivider(color = BorderSlate, modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stay.name,
                            style = MaterialTheme.typography.bodyMedium.copy(color = MainText, fontWeight = FontWeight.SemiBold)
                        )
                        if (stay.location.isNotBlank()) {
                            Text(stay.location, style = MaterialTheme.typography.bodySmall.copy(color = PrimaryIndigo))
                        }
                        val dates = listOfNotNull(
                            stay.checkIn?.let { "In: $it" },
                            stay.checkOut?.let { "Out: $it" }
                        ).joinToString(" • ")
                        if (dates.isNotBlank()) {
                            Text(dates, style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText))
                        }
                        if (stay.notes.isNotBlank()) {
                            Text(stay.notes, style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText))
                        }
                    }
                    Row {
                        IconButton(onClick = { onEditAccommodation(stay) }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit stay", tint = PrimaryIndigo)
                        }
                        IconButton(onClick = { onRemoveAccommodation(stay.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove stay", tint = DangerRed)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditableEstimatedCostsCard(
    plan: ExtractedTravelPlan,
    editingEstimateId: String?,
    transferBudget: Boolean,
    isExistingGroup: Boolean = false,
    onToggleTransferBudget: (Boolean) -> Unit,
    onAddEstimateInline: () -> Unit,
    onToggleInlineEditEstimate: (String) -> Unit,
    onInlineUpdateEstimate: (ExtractedExpenseEstimate) -> Unit,
    onRemoveEstimate: (String) -> Unit,
    onSyncOverallBudget: () -> Unit
) {
    val itemizedSum = TravelFinanceCalculator.fromPaise(
        plan.estimatedExpenses.sumOf { TravelFinanceCalculator.toPaise(it.amount.coerceAtLeast(0.0)) }
    )
    val budgetDiffersFromItemized = itemizedSum > 0.0 &&
        plan.estimatedBudget != null &&
        TravelFinanceCalculator.toPaise(plan.estimatedBudget) != TravelFinanceCalculator.toPaise(itemizedSum)

    TravelCard(modifier = Modifier.testTag("pdf_estimated_costs_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.AccountBalanceWallet, null, tint = SuccessGreen, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Estimated Expenses (₹ INR)",
                        style = MaterialTheme.typography.titleSmall.copy(color = MainText, fontWeight = FontWeight.Bold)
                    )
                    if (itemizedSum > 0.0) {
                        Text(
                            text = "Itemized Total: ${Formatters.formatCurrency(itemizedSum)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = SuccessGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
            TextButton(
                onClick = onAddEstimateInline,
                modifier = Modifier.testTag("pdf_add_estimate_button")
            ) {
                Text("+ Add ₹ Item", color = PrimaryIndigo, fontWeight = FontWeight.SemiBold)
            }
        }

        Text(
            text = "Tap any item to update its category, ₹ INR amount, or note inline. Estimates stay separate from approved group expenses.",
            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
        )

        if (plan.estimatedExpenses.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceSubtle,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No estimated INR expenses extracted yet. Tap \"+ Add ₹ Item\" to budget food, transport, or stays inline.",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.estimatedExpenses.forEach { est ->
                    InlineEstimatedExpenseRow(
                        estimate = est,
                        isEditing = editingEstimateId == est.id,
                        onToggleEdit = { onToggleInlineEditEstimate(est.id) },
                        onInlineChange = onInlineUpdateEstimate,
                        onRemove = { onRemoveEstimate(est.id) }
                    )
                }
            }
        }

        if (budgetDiffersFromItemized) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = PrimaryIndigoSoft,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onSyncOverallBudget)
                    .testTag("pdf_sync_budget_from_estimates_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Sync, contentDescription = null, tint = PrimaryIndigo, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Use itemized total (${Formatters.formatCurrency(itemizedSum)}) as overall Trip Budget",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = PrimaryIndigo,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }

        val totalEst = plan.effectiveBudgetEstimate
        if (totalEst != null && totalEst > 0.0) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceSubtle,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Transfer ${Formatters.formatCurrency(totalEst)} to Trip Budget",
                            style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                        )
                        Text(
                            text = if (isExistingGroup) {
                                "OFF by default for existing groups. If turned on, existing member limits are kept."
                            } else {
                                "Applied only if you are the group Admin (or creating a new trip)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                        )
                    }
                    Switch(
                        checked = transferBudget,
                        onCheckedChange = onToggleTransferBudget,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CardBackground,
                            checkedTrackColor = PrimaryIndigo
                        ),
                        modifier = Modifier.testTag("pdf_transfer_budget_switch")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineEstimatedExpenseRow(
    estimate: ExtractedExpenseEstimate,
    isEditing: Boolean,
    onToggleEdit: () -> Unit,
    onInlineChange: (ExtractedExpenseEstimate) -> Unit,
    onRemove: () -> Unit
) {
    var amountText by remember(estimate.id) {
        mutableStateOf(
            if (estimate.amount > 0.0) {
                if (estimate.amount % 1.0 == 0.0) estimate.amount.toLong().toString()
                else estimate.amount.toString()
            } else ""
        )
    }
    var noteText by remember(estimate.id) { mutableStateOf(estimate.note) }

    LaunchedEffect(estimate) {
        if (noteText != estimate.note) noteText = estimate.note
        val currentParsed = amountText.trim().replace(",", "").toDoubleOrNull() ?: 0.0
        if (TravelFinanceCalculator.toPaise(currentParsed) != TravelFinanceCalculator.toPaise(estimate.amount)) {
            amountText = if (estimate.amount > 0.0) {
                if (estimate.amount % 1.0 == 0.0) estimate.amount.toLong().toString()
                else estimate.amount.toString()
            } else ""
        }
    }

    val parsedAmount = amountText.trim().replace(",", "").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isEditing) CardBackground else SurfaceSubtle,
        border = BorderStroke(if (isEditing) 1.5.dp else 1.dp, if (isEditing) PrimaryIndigo else BorderSlate),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pdf_estimate_row_${estimate.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleEdit),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(
                            label = ExpenseCategory.fromApi(estimate.category).label,
                            tone = if (isEditing) BadgeTone.PRIMARY else BadgeTone.NEUTRAL
                        )
                        Text(
                            text = if (estimate.amount > 0.0) Formatters.formatCurrency(estimate.amount) else "₹0 (set amount)",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = if (estimate.amount > 0.0) SuccessGreen else SecondaryText,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    if (!isEditing && estimate.note.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = estimate.note,
                            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pdf_edit_estimate_${estimate.id}")
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Outlined.Check else Icons.Outlined.Edit,
                            contentDescription = if (isEditing) "Finish editing estimated expense" else "Edit estimated expense inline",
                            tint = PrimaryIndigo
                        )
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pdf_delete_estimate_${estimate.id}")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove estimated expense", tint = DangerRed)
                    }
                }
            }

            AnimatedVisibility(
                visible = isEditing,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        ExpenseCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = ExpenseCategory.fromApi(estimate.category) == cat,
                                onClick = {
                                    onInlineChange(
                                        estimate.copy(
                                            category = cat.apiValue,
                                            currency = Formatters.DEFAULT_CURRENCY_CODE
                                        )
                                    )
                                },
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
                        onValueChange = { raw ->
                            val cleaned = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(12)
                            amountText = cleaned
                            val numeric = cleaned.replace(",", "").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            onInlineChange(
                                estimate.copy(
                                    amount = numeric,
                                    currency = Formatters.DEFAULT_CURRENCY_CODE
                                )
                            )
                        },
                        label = "Estimated Amount (₹ INR)",
                        placeholder = "e.g. 2500",
                        leadingIcon = Icons.Outlined.AccountBalanceWallet,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        testTag = "pdf_inline_estimate_amount_${estimate.id}"
                    )

                    if (parsedAmount > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SuccessSoft
                        ) {
                            Text(
                                text = "Formatted INR: ${Formatters.formatCurrency(parsedAmount)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = SuccessGreen,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    TravelTextField(
                        value = noteText,
                        onValueChange = { updated ->
                            noteText = updated
                            onInlineChange(
                                estimate.copy(
                                    note = updated.take(200),
                                    currency = Formatters.DEFAULT_CURRENCY_CODE
                                )
                            )
                        },
                        label = "Description / Note",
                        placeholder = "e.g. Entry tickets & local transfers",
                        testTag = "pdf_inline_estimate_note_${estimate.id}"
                    )
                }
            }
        }
    }
}

@Composable
fun EditableTravelNotesCard(
    notes: List<String>,
    onAddNote: () -> Unit,
    onEditNote: (Int, String) -> Unit,
    onRemoveNote: (Int) -> Unit
) {
    TravelCard(modifier = Modifier.testTag("pdf_travel_notes_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.AutoMirrored.Outlined.Notes, null, tint = PrimaryIndigo, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Important Travel Notes (${notes.size})",
                    style = MaterialTheme.typography.titleSmall.copy(color = MainText, fontWeight = FontWeight.Bold)
                )
            }
            TextButton(
                onClick = onAddNote,
                modifier = Modifier.testTag("pdf_add_note_button")
            ) {
                Text("+ Add", color = PrimaryIndigo, fontWeight = FontWeight.SemiBold)
            }
        }
        if (notes.isEmpty()) {
            Text(
                text = "No extra travel advisories or packing notes extracted. Tap + Add to attach reminders.",
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
        } else {
            Spacer(Modifier.height(6.dp))
            notes.forEachIndexed { idx, note ->
                if (idx > 0) HorizontalDivider(color = BorderSlate, modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "• $note",
                        style = MaterialTheme.typography.bodySmall.copy(color = MainText),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onEditNote(idx, note) }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit note", tint = PrimaryIndigo)
                    }
                    IconButton(onClick = { onRemoveNote(idx) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove note", tint = DangerRed)
                    }
                }
            }
        }
    }
}

@Composable
fun RawExtractedSummaryCard(
    rawSummary: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    TravelCard(onClick = onToggle) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Original Extracted PDF Text Summary",
                style = MaterialTheme.typography.labelLarge.copy(color = MainText, fontWeight = FontWeight.SemiBold)
            )
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = "Toggle raw text summary",
                tint = SecondaryText
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = BorderSlate)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = rawSummary,
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
        }
    }
}
