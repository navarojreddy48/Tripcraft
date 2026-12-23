package com.example.ui.screens.settlements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.GroupMember
import com.example.data.models.GroupRole
import com.example.data.models.MemberBalance
import com.example.data.models.Settlement
import com.example.data.models.SettlementSuggestion
import java.util.Locale
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelTextField
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.utils.Formatters
import com.example.utils.ValidationUtils

@Composable
fun SettlementsSection(
    members: List<GroupMember>,
    suggestions: List<SettlementSuggestion>,
    settlements: List<Settlement>,
    balances: List<MemberBalance>,
    currentUserId: String,
    currentUserRole: GroupRole,
    confirmingIds: Set<String>,
    isBusy: Boolean,
    onCreateSettlement: (String, String, Double, String, () -> Unit, (String) -> Unit) -> Unit,
    onConfirmSettlement: (String) -> Unit,
    onCancelSettlement: (String) -> Unit = {}
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var prefillFromId by rememberSaveable { mutableStateOf<String?>(null) }
    var prefillToId by rememberSaveable { mutableStateOf<String?>(null) }
    var prefillAmount by rememberSaveable { mutableStateOf("") }

    val pendingSettlements = remember(settlements) { settlements.filterNot { it.isCompleted } }
    val completedSettlements = remember(settlements) { settlements.filter { it.isCompleted } }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Settle Up",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "Balances update once per confirmed settlement",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
            PrimaryButton(
                text = "Record",
                icon = Icons.Outlined.Add,
                onClick = {
                    prefillFromId = null
                    prefillToId = null
                    prefillAmount = ""
                    showCreateDialog = true
                },
                testTag = "record_settlement_button"
            )
        }

        // Who owes / who receives summary
        val debtors = remember(balances) { balances.filter { it.netBalance < -0.01 } }
        val creditors = remember(balances) { balances.filter { it.netBalance > 0.01 } }

        if (debtors.isNotEmpty() || creditors.isNotEmpty()) {
            TravelCard {
                SectionHeader(title = "Current Standing")
                Spacer(Modifier.height(8.dp))
                creditors.forEach { creditor ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${creditor.name} should receive",
                            style = MaterialTheme.typography.bodyMedium.copy(color = MainText)
                        )
                        Text(
                            text = Formatters.formatCurrency(creditor.netBalance),
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = SuccessGreen,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                debtors.forEach { debtor ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${debtor.name} owes",
                            style = MaterialTheme.typography.bodyMedium.copy(color = MainText)
                        )
                        Text(
                            text = Formatters.formatCurrency(kotlin.math.abs(debtor.netBalance)),
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = DangerRed,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        // Recommended Settlement Transfers
        if (suggestions.isNotEmpty()) {
            SectionHeader(title = "Suggested Transfers")
            suggestions.forEach { suggestion ->
                TravelCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = suggestion.fromUserName,
                                    style = MaterialTheme.typography.titleSmall.copy(color = MainText)
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "pays",
                                    tint = PrimaryIndigo
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = suggestion.toUserName,
                                    style = MaterialTheme.typography.titleSmall.copy(color = MainText)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = Formatters.formatCurrency(suggestion.amount),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = PrimaryIndigo,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        PrimaryButton(
                            text = "Settle",
                            onClick = {
                                prefillFromId = suggestion.fromUserId
                                prefillToId = suggestion.toUserId
                                prefillAmount = String.format(Locale.US, "%.2f", suggestion.amount)
                                showCreateDialog = true
                            }
                        )
                    }
                }
            }
        }

        // Pending Settlements
        SectionHeader(title = "Pending Settlements (${pendingSettlements.size})")
        if (pendingSettlements.isEmpty()) {
            EmptyStateCard(
                title = "No pending settlements",
                description = "Record a payment when a group member settles up.",
                icon = Icons.Outlined.Handshake
            )
        } else {
            pendingSettlements.forEach { item ->
                val canConfirm = item.toUserId == currentUserId
                val canCancel = item.createdByUid == currentUserId && !item.isCompleted
                val isConfirming = item.id in confirmingIds
                TravelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.fromUserName} → ${item.toUserName}",
                                style = MaterialTheme.typography.titleSmall.copy(color = MainText)
                            )
                            Text(
                                text = Formatters.shortTimestamp(item.createdAt),
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                            if (!item.note.isNullOrBlank()) {
                                Text(
                                    text = item.note,
                                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatCurrency(item.amount),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            StatusPill(label = "Pending", tone = BadgeTone.WARNING)
                        }
                    }
                    if (canConfirm || canCancel) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (canConfirm) {
                                PrimaryButton(
                                    text = "Confirm Payment Received",
                                    icon = Icons.Outlined.CheckCircle,
                                    isLoading = isConfirming,
                                    enabled = !isConfirming && !item.isCompleted,
                                    onClick = { onConfirmSettlement(item.id) },
                                    modifier = Modifier.weight(1f),
                                    testTag = "confirm_settlement_${item.id}"
                                )
                            }
                            if (canCancel) {
                                SecondaryButton(
                                    text = "Cancel",
                                    tint = DangerRed,
                                    enabled = !isBusy && !isConfirming,
                                    onClick = { onCancelSettlement(item.id) },
                                    modifier = if (canConfirm) Modifier else Modifier.fillMaxWidth(),
                                    testTag = "cancel_settlement_${item.id}"
                                )
                            }
                        }
                    }
                }
            }
        }

        // Completed Settlement History
        if (completedSettlements.isNotEmpty()) {
            SectionHeader(title = "Settlement History")
            completedSettlements.forEach { item ->
                TravelCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.fromUserName} paid ${item.toUserName}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Confirmed ${Formatters.shortTimestamp(item.confirmedAt ?: item.createdAt)}",
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatCurrency(item.amount),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = SuccessGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            StatusPill(label = "Completed", tone = BadgeTone.SUCCESS)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateSettlementDialog(
            members = members,
            initialFromId = prefillFromId ?: currentUserId.ifBlank { members.firstOrNull()?.userId.orEmpty() },
            initialToId = prefillToId ?: members.firstOrNull { it.userId != currentUserId }?.userId.orEmpty(),
            initialAmount = prefillAmount,
            isSubmitting = isBusy,
            onDismiss = { showCreateDialog = false },
            onSubmit = { fromId, toId, amount, note, onSuccess, onError ->
                onCreateSettlement(fromId, toId, amount, note, onSuccess, onError)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateSettlementDialog(
    members: List<GroupMember>,
    initialFromId: String,
    initialToId: String,
    initialAmount: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String, Double, String, () -> Unit, (String) -> Unit) -> Unit
) {
    var fromId by rememberSaveable(initialFromId) { mutableStateOf(initialFromId) }
    var toId by rememberSaveable(initialToId) { mutableStateOf(initialToId) }
    var amountText by rememberSaveable(initialAmount) { mutableStateOf(initialAmount) }
    var note by rememberSaveable { mutableStateOf("") }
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
                text = "Record Settlement",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (errorText != null) ErrorBanner(message = errorText!!, onDismiss = { errorText = null })

                Text("Paid By", style = MaterialTheme.typography.labelLarge.copy(color = MainText))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    members.forEach { member ->
                        FilterChip(
                            selected = fromId == member.userId,
                            onClick = { fromId = member.userId },
                            label = { Text(member.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }

                Text("Paid To", style = MaterialTheme.typography.labelLarge.copy(color = MainText))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    members.forEach { member ->
                        FilterChip(
                            selected = toId == member.userId,
                            onClick = { toId = member.userId },
                            label = { Text(member.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }

                TravelTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = "Amount (₹ INR)",
                    placeholder = "1500",
                    leadingIcon = Icons.Outlined.CurrencyRupee,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    testTag = "settlement_amount_input"
                )
                TravelTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = "Reference / Note (optional)",
                    placeholder = "Bank transfer or cash"
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Create Settlement",
                isLoading = isSubmitting,
                enabled = !isSubmitting,
                onClick = {
                    when {
                        fromId.isBlank() || toId.isBlank() || fromId == toId ->
                            errorText = "Select two different group members."
                        !ValidationUtils.isValidAmount(amountText) ->
                            errorText = "Enter a valid settlement amount."
                        else -> {
                            errorText = null
                            onSubmit(
                                fromId,
                                toId,
                                amountText.toDouble(),
                                note,
                                onDismiss,
                                { err -> errorText = err }
                            )
                        }
                    }
                },
                testTag = "submit_settlement_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}
