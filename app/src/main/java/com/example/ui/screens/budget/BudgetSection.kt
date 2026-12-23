package com.example.ui.screens.budget

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.BudgetAlertLevel
import com.example.data.models.GroupMember
import com.example.data.models.MemberBudgetStatus
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelTextField
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerSoft
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters
import com.example.viewmodel.GroupDetailUiState

@Composable
fun BudgetSection(
    uiState: GroupDetailUiState,
    onSaveBudget: (Double, Map<String, Double>, () -> Unit, (String) -> Unit) -> Unit
) {
    val canManageBudget = uiState.currentUserRole.canManageBudget()
    val summary = uiState.budgetSummary
    val currency = summary.currency
    var showBudgetDialog by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Alert banner when threshold is 75% / 90% / 100%
        if (summary.totalBudget > 0.0 && summary.alertLevel != BudgetAlertLevel.NONE) {
            item {
                val (bg, fg, msg) = when (summary.alertLevel) {
                    BudgetAlertLevel.EXCEEDED -> Triple(
                        DangerSoft,
                        DangerRed,
                        "Trip budget exceeded by ${Formatters.formatCurrency(-summary.remainingBudget, currency)} (${summary.utilizationPercent.toInt()}% utilized)."
                    )
                    BudgetAlertLevel.CRITICAL_90 -> Triple(
                        DangerSoft,
                        DangerRed,
                        "Critical: ${summary.utilizationPercent.toInt()}% of the trip budget has been spent. Only ${Formatters.formatCurrency(summary.remainingBudget, currency)} left."
                    )
                    else -> Triple(
                        WarningSoft,
                        WarningAmber,
                        "Heads up: ${summary.utilizationPercent.toInt()}% of your trip budget is used (${Formatters.formatCurrency(summary.remainingBudget, currency)} remaining)."
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = bg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Budget Alert",
                            tint = fg,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = fg,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }

        // Main Group Budget Overview Card
        item {
            if (summary.totalBudget <= 0.0) {
                EmptyStateCard(
                    title = "No Trip Budget Configured",
                    description = if (canManageBudget) {
                        "Set an overall trip budget and optional per-member spending limits in ₹ (INR) to track approved spending and receive threshold alerts at 75%, 90%, and 100%."
                    } else {
                        "The group Admin has not configured a trip budget yet. Approved expenses so far: ${Formatters.formatCurrency(summary.totalApprovedSpent, currency)}."
                    },
                    icon = Icons.Outlined.AccountBalanceWallet,
                    primaryActionLabel = if (canManageBudget) "Set Trip Budget" else null,
                    onPrimaryAction = if (canManageBudget) { { showBudgetDialog = true } } else null
                )
            } else {
                val progress = (summary.utilizationPercent / 100.0).toFloat().coerceIn(0f, 1f)
                val barColor = when (summary.alertLevel) {
                    BudgetAlertLevel.EXCEEDED, BudgetAlertLevel.CRITICAL_90 -> DangerRed
                    BudgetAlertLevel.WARNING_75 -> WarningAmber
                    BudgetAlertLevel.NONE -> SuccessGreen
                }
                val tone = when (summary.alertLevel) {
                    BudgetAlertLevel.EXCEEDED, BudgetAlertLevel.CRITICAL_90 -> BadgeTone.DANGER
                    BudgetAlertLevel.WARNING_75 -> BadgeTone.WARNING
                    BudgetAlertLevel.NONE -> BadgeTone.SUCCESS
                }

                TravelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Group Trip Budget (INR)",
                                style = MaterialTheme.typography.labelLarge.copy(color = SecondaryText)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = Formatters.formatCurrency(summary.totalBudget, currency),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        StatusPill(label = "${summary.utilizationPercent.toInt()}% used", tone = tone)
                    }

                    Spacer(Modifier.height(14.dp))

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = barColor,
                        trackColor = SurfaceSubtle,
                        strokeCap = StrokeCap.Round
                    )

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BudgetStatPill(
                            label = "Approved Spent",
                            value = Formatters.formatCurrency(summary.totalApprovedSpent, currency),
                            valueColor = MainText,
                            modifier = Modifier.weight(1f)
                        )
                        BudgetStatPill(
                            label = if (summary.remainingBudget >= 0) "Remaining" else "Over Budget",
                            value = Formatters.formatCurrency(kotlin.math.abs(summary.remainingBudget), currency),
                            valueColor = if (summary.remainingBudget >= 0) SuccessGreen else DangerRed,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Only approved expenses count toward budget utilization. Pending and rejected entries are excluded.",
                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                    )

                    if (canManageBudget) {
                        Spacer(Modifier.height(14.dp))
                        SecondaryButton(
                            text = "Edit Budget & Member Limits",
                            onClick = { showBudgetDialog = true },
                            icon = Icons.Outlined.Edit,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "edit_trip_budget_button"
                        )
                    }
                }
            }
        }

        // Individual Member Budgets
        item {
            SectionHeader(title = "Individual Member Budgets")
        }

        if (summary.memberStatuses.isEmpty()) {
            item {
                TravelCard {
                    Text(
                        text = "Member spending will appear here once members and approved expenses are synced.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText)
                    )
                }
            }
        } else {
            items(summary.memberStatuses, key = { it.userId }) { memberStatus ->
                MemberBudgetCard(status = memberStatus, currency = currency)
            }
        }

        // Category-wise Approved Spend Summary
        val categoryBreakdown = uiState.analytics?.categoryBreakdown.orEmpty()
        if (categoryBreakdown.isNotEmpty()) {
            item {
                SectionHeader(title = "Category-Wise Approved Spend")
            }
            item {
                TravelCard {
                    categoryBreakdown.forEachIndexed { idx, cat ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = BorderSlate,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = cat.category,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = Formatters.formatCurrency(cat.amount, currency),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = MainText,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Spacer(Modifier.width(8.dp))
                                StatusPill(label = "${cat.percentage.toInt()}%", tone = BadgeTone.PRIMARY)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showBudgetDialog) {
        TripBudgetEditorDialog(
            initialTotal = uiState.tripBudget?.totalBudget ?: 0.0,
            initialMemberLimits = uiState.tripBudget?.memberLimits.orEmpty(),
            members = uiState.members,
            isSubmitting = uiState.isBusy,
            onDismiss = { showBudgetDialog = false },
            onSave = { total, limits, onSuccess, onError ->
                onSaveBudget(total, limits, onSuccess, onError)
            }
        )
    }
}

@Composable
private fun BudgetStatPill(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = SurfaceSubtle
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = valueColor,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
private fun MemberBudgetCard(status: MemberBudgetStatus, currency: String) {
    val hasLimit = status.limitAmount > 0.0
    val progress = if (hasLimit) (status.utilizationPercent / 100.0).toFloat().coerceIn(0f, 1f) else 0f
    val barColor = when (status.alertLevel) {
        BudgetAlertLevel.EXCEEDED, BudgetAlertLevel.CRITICAL_90 -> DangerRed
        BudgetAlertLevel.WARNING_75 -> WarningAmber
        BudgetAlertLevel.NONE -> PrimaryIndigo
    }
    TravelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(name = status.name, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = status.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MainText,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = if (hasLimit) {
                        "Limit: ${Formatters.formatCurrency(status.limitAmount, currency)}"
                    } else {
                        "No individual cap set"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatCurrency(status.approvedSpent, currency),
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                if (hasLimit) {
                    Text(
                        text = if (status.remaining >= 0) {
                            "${Formatters.formatCurrency(status.remaining, currency)} left"
                        } else {
                            "Over by ${Formatters.formatCurrency(-status.remaining, currency)}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (status.remaining >= 0) SuccessGreen else DangerRed
                        )
                    )
                }
            }
        }
        if (hasLimit) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = barColor,
                trackColor = SurfaceSubtle,
                strokeCap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun TripBudgetEditorDialog(
    initialTotal: Double,
    initialMemberLimits: Map<String, Double>,
    members: List<GroupMember>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (Double, Map<String, Double>, () -> Unit, (String) -> Unit) -> Unit
) {
    var totalText by rememberSaveable(initialTotal) {
        mutableStateOf(if (initialTotal > 0.0) initialTotal.toLong().toString() else "")
    }
    var memberLimitsEncoded by rememberSaveable(members.map { it.userId }.joinToString(","), initialMemberLimits.hashCode()) {
        val initial = members.mapNotNull { member ->
            val existing = initialMemberLimits[member.userId] ?: 0.0
            if (existing > 0.0) "${member.userId}=${existing.toLong()}" else null
        }.joinToString("\n")
        mutableStateOf(initial)
    }
    val memberLimitInputs = remember(memberLimitsEncoded) {
        memberLimitsEncoded.lineSequence()
            .filter { it.contains("=") }
            .associate {
                val idx = it.indexOf('=')
                it.substring(0, idx) to it.substring(idx + 1)
            }
    }
    fun updateMemberLimit(uid: String, value: String) {
        val updated = memberLimitInputs.toMutableMap()
        if (value.isBlank()) updated.remove(uid) else updated[uid] = value
        memberLimitsEncoded = updated.entries.joinToString("\n") { "${it.key}=${it.value}" }
    }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        containerColor = CardBackground,
        title = {
            Text(
                text = "Configure Trip Budget (₹)",
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MainText,
                    fontWeight = FontWeight.Bold
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (validationError != null) {
                    ErrorBanner(message = validationError!!, onDismiss = { validationError = null })
                }
                TravelTextField(
                    value = totalText,
                    onValueChange = { totalText = it; validationError = null },
                    label = "Overall Group Budget (INR)",
                    placeholder = "e.g., 125000",
                    leadingIcon = Icons.Outlined.CurrencyRupee,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    testTag = "total_budget_input"
                )
                if (members.isNotEmpty()) {
                    Text(
                        text = "Optional Individual Limits (₹)",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = MainText,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    members.forEach { member ->
                        TravelTextField(
                            value = memberLimitInputs[member.userId].orEmpty(),
                            onValueChange = { updateMemberLimit(member.userId, it) },
                            label = member.name.ifBlank { member.email },
                            placeholder = "Leave blank for no cap",
                            leadingIcon = Icons.Outlined.CurrencyRupee,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Save Budget",
                isLoading = isSubmitting,
                enabled = !isSubmitting,
                onClick = {
                    val parsedTotal = totalText.trim().replace(",", "").toDoubleOrNull()
                    if (parsedTotal == null || parsedTotal < 0.0) {
                        validationError = "Enter a valid amount in ₹."
                        return@PrimaryButton
                    }
                    val limits = mutableMapOf<String, Double>()
                    memberLimitInputs.forEach { (uid, raw) ->
                        val parsed = raw.trim().replace(",", "").toDoubleOrNull()
                        if (parsed != null && parsed > 0.0) {
                            limits[uid] = parsed
                        }
                    }
                    validationError = null
                    onSave(
                        parsedTotal,
                        limits,
                        onDismiss,
                        { err -> validationError = err }
                    )
                },
                testTag = "save_trip_budget_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}
