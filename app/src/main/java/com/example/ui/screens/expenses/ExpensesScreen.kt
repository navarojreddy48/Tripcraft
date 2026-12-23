package com.example.ui.screens.expenses

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.models.Expense
import com.example.data.models.ExpenseCategory
import com.example.data.models.ExpenseComment
import com.example.data.models.ExpenseReceipt
import com.example.data.models.ExpenseStatus
import com.example.data.models.GroupMember
import com.example.data.models.GroupRole
import com.example.data.models.MemberBalance
import com.example.data.models.ReceiptAttachmentDraft
import com.example.data.models.TravelGroup
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.SkeletonCardList
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelTextField
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.utils.Formatters
import com.example.utils.ReceiptFileHelper
import com.example.utils.ValidationUtils
import com.example.viewmodel.DashboardUiState

/**
 * Top-level Expenses Tab displaying cross-group INR expense summary and quick jump into any group's expense ledger.
 */
@Composable
fun ExpensesOverviewScreen(
    uiState: DashboardUiState,
    onRefresh: () -> Unit,
    onOpenGroupExpenses: (String) -> Unit,
    onClearFeedback: () -> Unit = {}
) {
    var statusFilter by remember { mutableStateOf<ExpenseStatus?>(null) }
    val filteredExpenses = remember(uiState.allExpenses, statusFilter) {
        if (statusFilter == null) uiState.allExpenses
        else uiState.allExpenses.filter { it.parsedStatus == statusFilter }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("expenses_overview_screen"),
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

        if (uiState.groups.isNotEmpty()) {
            item {
                SectionHeader(title = "Manage Expenses by Group")
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.groups.forEach { group ->
                        TravelCard(
                            onClick = { onOpenGroupExpenses(group.id) },
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = group.name,
                                        style = MaterialTheme.typography.titleSmall.copy(color = MainText),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${group.destination} • Approved spend: ${Formatters.formatCurrency(group.totalExpenses, group.currency)}",
                                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (group.pendingApprovalsCount > 0) {
                                    StatusPill(
                                        label = "${group.pendingApprovalsCount} pending",
                                        tone = BadgeTone.WARNING
                                    )
                                } else {
                                    StatusPill(label = "Open", tone = BadgeTone.PRIMARY)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Expense History (INR)")
            Spacer(Modifier.height(8.dp))
            ExpenseStatusFilterRow(
                selected = statusFilter,
                onSelect = { statusFilter = it }
            )
        }

        if (uiState.isLoading && uiState.allExpenses.isEmpty()) {
            item { SkeletonCardList(count = 3) }
        } else if (filteredExpenses.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No expenses found",
                    description = "Select a travel group to record shared expenses in ₹ (INR). Only approved expenses affect group balances.",
                    icon = Icons.Outlined.ReceiptLong
                )
            }
        } else {
            items(filteredExpenses, key = { it.id }) { expense ->
                ExpenseCard(
                    expense = expense,
                    canVerify = false,
                    onApprove = {},
                    onReject = {},
                    onClick = {
                        if (expense.groupId.isNotBlank()) onOpenGroupExpenses(expense.groupId)
                    }
                )
            }
        }
    }
}

/**
 * Group Details -> Expenses Section with INR expense entry, Receipt Uploads (JPG/PNG/PDF <= 5MB),
 * Expense Comments, Verification Workflow, Admin Auto-Approve toggle, and Balances.
 */
@Composable
fun GroupExpensesSection(
    group: TravelGroup?,
    members: List<GroupMember>,
    expenses: List<Expense>,
    balances: List<MemberBalance>,
    currentUserRole: GroupRole,
    currentUserId: String,
    isBusy: Boolean,
    isSubmittingExpense: Boolean,
    activeReceiptExpense: Expense?,
    activeReceipt: ExpenseReceipt?,
    isLoadingReceipt: Boolean,
    activeCommentsExpense: Expense?,
    activeExpenseComments: List<ExpenseComment>,
    onAddExpense: (String, Double, ExpenseCategory, String, List<String>, ReceiptAttachmentDraft?, () -> Unit, (String) -> Unit) -> Unit,
    onApproveExpense: (String) -> Unit,
    onRejectExpense: (String, String, () -> Unit, (String) -> Unit) -> Unit,
    onToggleAutoApprove: (Boolean) -> Unit,
    onOpenReceipt: (Expense) -> Unit,
    onDismissReceipt: () -> Unit,
    onReplaceReceipt: (Expense, ReceiptAttachmentDraft) -> Unit,
    onRemoveReceipt: (Expense) -> Unit,
    onOpenComments: (Expense) -> Unit,
    onCloseComments: () -> Unit,
    onAddComment: (String, String, () -> Unit, (String) -> Unit) -> Unit,
    onEditComment: (String, String, String) -> Unit,
    onDeleteComment: (String, String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var statusFilter by remember { mutableStateOf<ExpenseStatus?>(null) }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var rejectingExpenseId by rememberSaveable { mutableStateOf<String?>(null) }
    var attachingExpenseId by rememberSaveable { mutableStateOf<String?>(null) }
    var isProcessingQuickReceipt by remember { mutableStateOf(false) }
    var quickAttachError by rememberSaveable { mutableStateOf<String?>(null) }

    val quickDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val targetId = attachingExpenseId
        val target = expenses.firstOrNull { it.id == targetId }
        attachingExpenseId = null
        if (uri != null && target != null) {
            isProcessingQuickReceipt = true
            quickAttachError = null
            coroutineScope.launch {
                val result = ReceiptFileHelper.readReceiptFromUriAsync(context, uri)
                isProcessingQuickReceipt = false
                result.onSuccess { draft ->
                    quickAttachError = null
                    onReplaceReceipt(target, draft)
                }.onFailure { err ->
                    quickAttachError = err.message ?: "Failed to attach receipt."
                }
            }
        }
    }

    val filtered = remember(expenses, statusFilter) {
        if (statusFilter == null) expenses else expenses.filter { it.parsedStatus == statusFilter }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Group Expenses (₹ INR)",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "Only approved expenses impact balances and budgets",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
            PrimaryButton(
                text = "Add",
                icon = Icons.Outlined.Add,
                onClick = { showAddDialog = true },
                testTag = "group_add_expense_button"
            )
        }

        if (isProcessingQuickReceipt) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = PrimaryIndigoSoft,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = PrimaryIndigo
                    )
                    Text(
                        text = "Processing receipt...",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = PrimaryIndigo,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }

        if (quickAttachError != null) {
            ErrorBanner(
                message = quickAttachError!!,
                onDismiss = { quickAttachError = null }
            )
        }

        if (group != null) {
            TravelCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Approve Expenses",
                            style = MaterialTheme.typography.titleSmall.copy(color = MainText)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (group.autoApproveExpenses) {
                                "Enabled — new expenses are approved automatically."
                            } else {
                                "Disabled — new expenses stay Pending until Admin/Co-admin review."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = group.autoApproveExpenses,
                        enabled = currentUserRole.canChangeAutoApprove() && !isBusy,
                        onCheckedChange = onToggleAutoApprove,
                        modifier = Modifier.testTag("auto_approve_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = PrimaryIndigo,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = BorderSlate
                        )
                    )
                }
            }
        }

        if (balances.isNotEmpty()) {
            TravelCard {
                SectionHeader(title = "Individual Balances")
                Spacer(Modifier.height(10.dp))
                balances.forEachIndexed { idx, balance ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = balance.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Paid ${Formatters.formatCurrency(balance.totalPaid)} • Share ${Formatters.formatCurrency(balance.totalShare)}",
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }
                        val netColor = when {
                            balance.netBalance > 0.01 -> SuccessGreen
                            balance.netBalance < -0.01 -> DangerRed
                            else -> SecondaryText
                        }
                        val netPrefix = if (balance.netBalance > 0.01) "+" else ""
                        Text(
                            text = "$netPrefix${Formatters.formatCurrency(balance.netBalance)}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = netColor,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    if (idx < balances.lastIndex) {
                        HorizontalDivider(color = BorderSlate)
                    }
                }
            }
        }

        ExpenseStatusFilterRow(
            selected = statusFilter,
            onSelect = { statusFilter = it }
        )

        if (filtered.isEmpty()) {
            EmptyStateCard(
                title = "No expenses in this view",
                description = "Add an expense in ₹ (INR) to split costs equally among group members and attach receipts.",
                icon = Icons.Outlined.AccountBalanceWallet,
                primaryActionLabel = "Add Expense",
                onPrimaryAction = { showAddDialog = true }
            )
        } else {
            filtered.forEach { expense ->
                val canEditReceipt = currentUserRole.canVerifyExpenses() ||
                    expense.createdByUid == currentUserId ||
                    expense.paidById == currentUserId
                val isPendingLeaderView = currentUserRole.canVerifyExpenses() && expense.parsedStatus == ExpenseStatus.PENDING
                val canApproveThis = isPendingLeaderView &&
                    (group?.canApproveExpense(expense, currentUserId, currentUserRole) ?: true)
                val blockedReason = if (isPendingLeaderView && !canApproveThis) {
                    "Another leader must approve an expense you created or paid for."
                } else {
                    null
                }
                ExpenseCard(
                    expense = expense,
                    canVerify = isPendingLeaderView,
                    canApprove = canApproveThis,
                    selfApprovalBlockedMessage = blockedReason,
                    canAttachReceipt = canEditReceipt,
                    onApprove = { onApproveExpense(expense.id) },
                    onReject = { rejectingExpenseId = expense.id },
                    onViewReceipt = { onOpenReceipt(expense) },
                    onAttachReceipt = {
                        if (!isProcessingQuickReceipt) {
                            attachingExpenseId = expense.id
                            quickDocPicker.launch(arrayOf("image/jpeg", "image/png", "application/pdf"))
                        }
                    },
                    onOpenComments = { onOpenComments(expense) }
                )
            }
        }
    }

    if (showAddDialog) {
        AddExpenseDialog(
            members = members,
            defaultPayerId = currentUserId.ifBlank { members.firstOrNull()?.userId.orEmpty() },
            isSubmitting = isSubmittingExpense,
            onDismiss = { showAddDialog = false },
            onSubmit = { desc, amount, category, payerId, splitIds, draft, onSuccess, onError ->
                onAddExpense(desc, amount, category, payerId, splitIds, draft, onSuccess, onError)
            }
        )
    }

    val rejectingExpense = remember(rejectingExpenseId, expenses) {
        rejectingExpenseId?.let { id -> expenses.firstOrNull { it.id == id } }
    }
    rejectingExpense?.let { target ->
        RejectExpenseDialog(
            expense = target,
            isSubmitting = isBusy,
            onDismiss = { rejectingExpenseId = null },
            onConfirmReject = { reason, onSuccess, onError ->
                onRejectExpense(target.id, reason, onSuccess, onError)
            }
        )
    }

    activeReceiptExpense?.let { exp ->
        val canManage = currentUserRole.canVerifyExpenses() ||
            exp.createdByUid == currentUserId ||
            exp.paidById == currentUserId
        ReceiptPreviewDialog(
            expense = exp,
            receipt = activeReceipt,
            isLoading = isLoadingReceipt,
            canManageReceipt = canManage,
            isBusy = isBusy,
            onReplaceReceipt = { draft -> onReplaceReceipt(exp, draft) },
            onRemoveReceipt = { onRemoveReceipt(exp) },
            onDismiss = onDismissReceipt
        )
    }

    activeCommentsExpense?.let { exp ->
        ExpenseCommentsDialog(
            expense = exp,
            comments = activeExpenseComments,
            currentUserId = currentUserId,
            currentUserRole = currentUserRole,
            isBusy = isBusy,
            onAddComment = { text, onSuccess, onError -> onAddComment(exp.id, text, onSuccess, onError) },
            onEditComment = { commentId, text -> onEditComment(exp.id, commentId, text) },
            onDeleteComment = { commentId -> onDeleteComment(exp.id, commentId) },
            onDismiss = onCloseComments
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpenseStatusFilterRow(
    selected: ExpenseStatus?,
    onSelect: (ExpenseStatus?) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val options: List<Pair<String, ExpenseStatus?>> = listOf(
            "All" to null,
            "Pending" to ExpenseStatus.PENDING,
            "Approved" to ExpenseStatus.APPROVED,
            "Rejected" to ExpenseStatus.REJECTED
        )
        options.forEach { (label, status) ->
            FilterChip(
                selected = selected == status,
                onClick = { onSelect(status) },
                label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryIndigoSoft,
                    selectedLabelColor = PrimaryIndigo,
                    containerColor = CardBackground,
                    labelColor = SecondaryText
                )
            )
        }
    }
}

@Composable
fun ExpenseCard(
    expense: Expense,
    canVerify: Boolean,
    canApprove: Boolean = canVerify,
    selfApprovalBlockedMessage: String? = null,
    canAttachReceipt: Boolean = false,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onViewReceipt: (() -> Unit)? = null,
    onAttachReceipt: (() -> Unit)? = null,
    onOpenComments: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val statusTone = when (expense.parsedStatus) {
        ExpenseStatus.APPROVED -> BadgeTone.SUCCESS
        ExpenseStatus.PENDING -> BadgeTone.WARNING
        ExpenseStatus.REJECTED -> BadgeTone.DANGER
    }

    TravelCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.description,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(label = expense.parsedCategory.label, tone = BadgeTone.PRIMARY)
                    StatusPill(label = expense.parsedStatus.label, tone = statusTone)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = Formatters.formatCurrency(expense.amount, expense.currency),
                style = MaterialTheme.typography.titleMedium.copy(
                    color = MainText,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = "Paid by ${expense.paidByName.ifBlank { "Member" }} • Split equally among ${expense.splitBetween.size.coerceAtLeast(1)} member(s)",
            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
        )
        if (expense.perPersonShare > 0.0) {
            Text(
                text = "Per person share: ${Formatters.formatCurrency(expense.perPersonShare, expense.currency)}",
                style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
            )
        }
        if (!expense.rejectionReason.isNullOrBlank() && expense.parsedStatus == ExpenseStatus.REJECTED) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Reason: ${expense.rejectionReason}",
                style = MaterialTheme.typography.bodySmall.copy(color = DangerRed)
            )
        }

        // Receipt & Comments action bar inside group view
        if (onViewReceipt != null || onOpenComments != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (expense.hasReceipt && onViewReceipt != null) {
                    SecondaryButton(
                        text = "View Receipt",
                        icon = Icons.Outlined.ReceiptLong,
                        onClick = onViewReceipt,
                        modifier = Modifier.weight(1f),
                        testTag = "view_receipt_${expense.id}"
                    )
                } else if (canAttachReceipt && onAttachReceipt != null) {
                    SecondaryButton(
                        text = "Attach Bill",
                        icon = Icons.Outlined.AttachFile,
                        onClick = onAttachReceipt,
                        modifier = Modifier.weight(1f),
                        testTag = "attach_receipt_${expense.id}"
                    )
                }
                if (onOpenComments != null) {
                    SecondaryButton(
                        text = "Comments",
                        icon = Icons.Outlined.ChatBubbleOutline,
                        onClick = onOpenComments,
                        modifier = Modifier.weight(1f),
                        testTag = "expense_comments_${expense.id}"
                    )
                }
            }
        }

        if (canVerify) {
            Spacer(Modifier.height(12.dp))
            if (!selfApprovalBlockedMessage.isNullOrBlank()) {
                Text(
                    text = selfApprovalBlockedMessage,
                    style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                )
                Spacer(Modifier.height(6.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryButton(
                    text = "Approve",
                    icon = Icons.Outlined.Check,
                    enabled = canApprove,
                    onClick = onApprove,
                    modifier = Modifier.weight(1f),
                    testTag = "approve_expense_${expense.id}"
                )
                SecondaryButton(
                    text = "Reject",
                    icon = Icons.Outlined.Close,
                    tint = DangerRed,
                    onClick = onReject,
                    modifier = Modifier.weight(1f),
                    testTag = "reject_expense_${expense.id}"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExpenseDialog(
    members: List<GroupMember>,
    defaultPayerId: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, Double, ExpenseCategory, String, List<String>, ReceiptAttachmentDraft?, () -> Unit, (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var description by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var selectedCategoryName by rememberSaveable { mutableStateOf(ExpenseCategory.FOOD.name) }
    val selectedCategory = ExpenseCategory.entries.firstOrNull { it.name == selectedCategoryName } ?: ExpenseCategory.FOOD
    var selectedPayerId by rememberSaveable(defaultPayerId) { mutableStateOf(defaultPayerId) }
    val defaultSplitIds = remember(members) { members.map { it.userId }.joinToString(",") }
    var selectedSplitCsv by rememberSaveable(defaultSplitIds) { mutableStateOf(defaultSplitIds) }
    val selectedSplitIds = remember(selectedSplitCsv, members) {
        val validIds = members.map { it.userId }.toSet()
        selectedSplitCsv.split(",").filter { it.isNotBlank() && (validIds.isEmpty() || it in validIds) }
    }
    var receiptDraft by remember { mutableStateOf<ReceiptAttachmentDraft?>(null) }
    var isProcessingReceipt by remember { mutableStateOf(false) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    val handleReceiptUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            isProcessingReceipt = true
            errorText = null
            coroutineScope.launch {
                val result = ReceiptFileHelper.readReceiptFromUriAsync(context, uri)
                isProcessingReceipt = false
                result.onSuccess { draft ->
                    receiptDraft = draft
                    errorText = null
                }.onFailure { err ->
                    errorText = err.message ?: "Could not attach receipt."
                }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handleReceiptUri
    )
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handleReceiptUri
    )

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val splitCount = selectedSplitIds.size.coerceAtLeast(1)
    val perPerson = if (parsedAmount > 0.0) parsedAmount / splitCount else 0.0
    val isLocked = isSubmitting || isProcessingReceipt

    AlertDialog(
        onDismissRequest = { if (!isLocked) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isLocked,
            dismissOnClickOutside = !isLocked
        ),
        containerColor = CardBackground,
        title = {
            Text(
                text = "Add Shared Expense (₹)",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (errorText != null) {
                    ErrorBanner(message = errorText!!, onDismiss = { errorText = null })
                }
                TravelTextField(
                    value = description,
                    onValueChange = { description = it; errorText = null },
                    label = "Description",
                    placeholder = "Dinner at Baga Beach Shack",
                    leadingIcon = Icons.Outlined.Description,
                    testTag = "expense_description_input"
                )
                TravelTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    label = "Amount (₹ INR)",
                    placeholder = "1500",
                    leadingIcon = Icons.Outlined.CurrencyRupee,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    testTag = "expense_amount_input"
                )

                // Zero-permission Receipt Attachment
                Text(
                    text = "Receipt / Bill (Optional • JPG, PNG, PDF ≤ 5 MB)",
                    style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                )
                if (isProcessingReceipt) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PrimaryIndigoSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = PrimaryIndigo
                            )
                            Text(
                                text = "Reading and compressing receipt...",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = PrimaryIndigo,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                } else if (receiptDraft != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PrimaryIndigoSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = receiptDraft!!.fileName,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = MainText,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.formatFileSize(receiptDraft!!.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
                                )
                            }
                            IconButton(
                                onClick = { if (!isLocked) receiptDraft = null },
                                enabled = !isLocked
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Remove attached receipt",
                                    tint = SecondaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecondaryButton(
                            text = "Photo",
                            icon = Icons.Outlined.Image,
                            enabled = !isLocked,
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "pick_receipt_photo_btn"
                        )
                        SecondaryButton(
                            text = "PDF / File",
                            icon = Icons.Outlined.AttachFile,
                            enabled = !isLocked,
                            onClick = {
                                docPicker.launch(arrayOf("image/jpeg", "image/png", "application/pdf"))
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "pick_receipt_doc_btn"
                        )
                    }
                }

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExpenseCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategoryName = category.name },
                            label = { Text(category.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryIndigoSoft,
                                selectedLabelColor = PrimaryIndigo
                            )
                        )
                    }
                }

                if (members.isNotEmpty()) {
                    Text(
                        text = "Paid By",
                        style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        members.forEach { member ->
                            FilterChip(
                                selected = selectedPayerId == member.userId,
                                onClick = { selectedPayerId = member.userId },
                                label = { Text(member.name) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryIndigoSoft,
                                    selectedLabelColor = PrimaryIndigo
                                )
                            )
                        }
                    }

                    Text(
                        text = "Split Equally Among (${selectedSplitIds.size} selected)",
                        style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                    )
                    members.forEach { member ->
                        val checked = member.userId in selectedSplitIds
                        val toggle: (Boolean) -> Unit = { isChecked ->
                            val updated = selectedSplitIds.toMutableList()
                            if (isChecked && member.userId !in updated) {
                                updated.add(member.userId)
                            } else if (!isChecked) {
                                updated.remove(member.userId)
                            }
                            selectedSplitCsv = updated.joinToString(",")
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { toggle(!checked) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = toggle,
                                colors = CheckboxDefaults.colors(checkedColor = PrimaryIndigo)
                            )
                            Text(
                                text = member.name,
                                style = MaterialTheme.typography.bodyMedium.copy(color = MainText)
                            )
                        }
                    }

                    if (perPerson > 0.0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PrimaryIndigoSoft, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "Equal split: ${Formatters.formatCurrency(perPerson)} per person",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = PrimaryIndigo,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Submit",
                isLoading = isSubmitting,
                enabled = !isLocked,
                onClick = {
                    val splitList = if (members.isEmpty()) listOf(selectedPayerId.ifBlank { "self" }) else selectedSplitIds
                    when {
                        description.isBlank() -> errorText = "Enter an expense description."
                        !ValidationUtils.isValidAmount(amountText) -> errorText = "Enter a valid ₹ amount greater than 0."
                        splitList.isEmpty() -> errorText = "Select at least one member to split this expense."
                        else -> {
                            errorText = null
                            onSubmit(
                                description,
                                amountText.toDouble(),
                                selectedCategory,
                                selectedPayerId,
                                splitList,
                                receiptDraft,
                                onDismiss,
                                { err -> errorText = err }
                            )
                        }
                    }
                },
                testTag = "submit_expense_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLocked) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

@Composable
private fun RejectExpenseDialog(
    expense: Expense,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirmReject: (String, () -> Unit, (String) -> Unit) -> Unit
) {
    var reason by rememberSaveable(expense.id) { mutableStateOf("") }
    var errorText by rememberSaveable(expense.id) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        containerColor = CardBackground,
        title = {
            Text(
                text = "Reject Expense",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorText != null) {
                    ErrorBanner(message = errorText!!, onDismiss = { errorText = null })
                }
                Text(
                    text = "Reject \"${expense.description}\" (${Formatters.formatCurrency(expense.amount, expense.currency)})?",
                    style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText)
                )
                TravelTextField(
                    value = reason,
                    onValueChange = { reason = it; errorText = null },
                    label = "Rejection reason",
                    placeholder = "Duplicate receipt or wrong amount",
                    singleLine = false,
                    maxLines = 3,
                    testTag = "reject_reason_input"
                )
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Confirm Reject",
                isLoading = isSubmitting,
                enabled = !isSubmitting,
                onClick = {
                    errorText = null
                    onConfirmReject(
                        reason,
                        onDismiss,
                        { err -> errorText = err }
                    )
                },
                testTag = "confirm_reject_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}
