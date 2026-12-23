package com.example.ui.screens.groups

import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Emergency
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.ActivityLog
import com.example.data.models.AnnouncementPriority
import com.example.data.models.BudgetAlertLevel
import com.example.data.models.Expense
import com.example.data.models.ExpenseCategory
import com.example.data.models.ExpenseStatus
import com.example.data.models.GroupMember
import com.example.data.models.GroupRole
import com.example.data.models.ItineraryItem
import com.example.data.models.ItineraryItemStatus
import com.example.data.models.ItineraryItemType
import com.example.data.models.Poll
import com.example.data.models.PollResultsVisibility
import com.example.data.models.ReceiptAttachmentDraft
import com.example.data.models.SplitType
import com.example.data.models.StartMovementRequest
import com.example.data.models.TaskPriority
import com.example.data.models.TaskStatus
import com.example.data.models.UpdateGroupRequest
import com.example.data.models.UpdateItineraryItemRequest
import com.example.data.remote.GeocodedLocation
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.MetricSummaryTile
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.SkeletonCardList
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelTextField
import com.example.ui.components.UserAvatar
import com.example.ui.screens.analytics.AnalyticsSection
import com.example.ui.screens.announcements.AnnouncementsSection
import com.example.ui.screens.auth.SuccessBanner
import com.example.ui.screens.budget.BudgetSection
import com.example.ui.screens.chat.ChatSection
import com.example.ui.screens.emergency.EmergencyContactsSection
import com.example.ui.screens.expenses.GroupExpensesSection
import com.example.ui.screens.itinerary.GroupItinerarySection
import com.example.ui.screens.map.ItineraryMapSection
import com.example.ui.screens.movement.MovementSection
import com.example.ui.screens.settlements.SettlementsSection
import com.example.ui.screens.tasks.TasksSection
import com.example.ui.screens.voting.VotingSection
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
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
import com.example.utils.TravelFinanceCalculator
import com.example.viewmodel.GroupDetailUiState

enum class GroupSectionTab(val label: String, val usesLazyLayout: Boolean = false) {
    OVERVIEW("Overview"),
    BUDGET("Budget", usesLazyLayout = true),
    EXPENSES("Expenses"),
    SETTLEMENTS("Settlements"),
    ITINERARY("Itinerary"),
    MAP("Map", usesLazyLayout = true),
    ANNOUNCEMENTS("Announcements", usesLazyLayout = true),
    TASKS("Tasks", usesLazyLayout = true),
    EMERGENCY("Emergency", usesLazyLayout = true),
    MEMBERS("Members"),
    ANALYTICS("Analytics"),
    MOVEMENT("Movement"),
    CHAT("Chat", usesLazyLayout = true),
    VOTING("Voting"),
    TIMELINE("Timeline")
}

data class GroupDetailActions(
    val onLoadGroup: (String) -> Unit,
    val onRefresh: () -> Unit,
    val onSetTripCompleted: (Boolean) -> Unit,
    val onSaveBudget: (Double, Map<String, Double>, () -> Unit, (String) -> Unit) -> Unit,
    val onUpdateMemberRole: (String, GroupRole) -> Unit,
    val onResetInviteCode: () -> Unit = {},
    val onRemoveMember: (String) -> Unit,
    val onLeaveGroup: (() -> Unit, (String) -> Unit) -> Unit = { _, _ -> },
    val onTransferOwnership: (String, () -> Unit, (String) -> Unit) -> Unit = { _, _, _ -> },
    val onDeleteGroup: (String, () -> Unit, (String) -> Unit) -> Unit = { _, _, _ -> },
    val onToggleAutoApprove: (Boolean) -> Unit,
    val onPendingReceiptDraftChange: (ReceiptAttachmentDraft?) -> Unit = {},
    val onAddExpense: (String, Double, ExpenseCategory, String, List<String>, SplitType, Map<String, Double>, ReceiptAttachmentDraft?, () -> Unit, (String) -> Unit) -> Unit,
    val onUpdateExpense: (String, String, Double, ExpenseCategory, String, List<String>, SplitType, Map<String, Double>, () -> Unit, (String) -> Unit) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    val onDeleteExpense: (Expense, () -> Unit, (String) -> Unit) -> Unit = { _, _, _ -> },
    val onApproveExpense: (String) -> Unit,
    val onRejectExpense: (String, String, () -> Unit, (String) -> Unit) -> Unit,
    val onOpenReceipt: (Expense) -> Unit,
    val onDismissReceipt: () -> Unit,
    val onReplaceReceipt: (Expense, ReceiptAttachmentDraft) -> Unit,
    val onRemoveReceipt: (Expense) -> Unit,
    val onOpenComments: (Expense) -> Unit,
    val onCloseComments: () -> Unit,
    val onAddComment: (String, String, () -> Unit, (String) -> Unit) -> Unit,
    val onEditComment: (String, String, String) -> Unit,
    val onDeleteComment: (String, String) -> Unit,
    val onCreateSettlement: (String, String, Double, String, () -> Unit, (String) -> Unit) -> Unit,
    val onConfirmSettlement: (String) -> Unit,
    val onCancelSettlement: (String) -> Unit = {},
    val onRefreshWeather: () -> Unit,
    val onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit,
    val onUpdateGroup: (UpdateGroupRequest) -> Unit = {},
    val onEditTripClick: () -> Unit = {},
    val onAddItineraryItem: (Int, String, String, String, String, Int, ItineraryItemType, Double?, Double?, () -> Unit, (String) -> Unit) -> Unit,
    val onUpdateItineraryItem: (String, UpdateItineraryItemRequest, () -> Unit, (String) -> Unit) -> Unit,
    val onUpdateItineraryStatus: (ItineraryItem, ItineraryItemStatus) -> Unit,
    val onReorderItineraryItem: (Int, Int, Int) -> Unit,
    val onDeleteItineraryItem: (String) -> Unit = {},
    val onMoveItineraryItemToDay: (ItineraryItem, Int, () -> Unit, (String) -> Unit) -> Unit = { _, _, _, _ -> },
    val onCreateAnnouncement: (String, String, AnnouncementPriority, Boolean, () -> Unit, (String) -> Unit) -> Unit,
    val onUpdateAnnouncement: (String, String, String, AnnouncementPriority, Boolean, () -> Unit, (String) -> Unit) -> Unit,
    val onDeleteAnnouncement: (String) -> Unit,
    val onMarkAnnouncementRead: (String) -> Unit,
    val onCreateTask: (String, String, String, String, String, TaskPriority, () -> Unit, (String) -> Unit) -> Unit,
    val onUpdateTask: (String, String, String, String, String, String, TaskPriority, TaskStatus, () -> Unit, (String) -> Unit) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    val onUpdateTaskStatus: (String, TaskStatus) -> Unit,
    val onDeleteTask: (String) -> Unit,
    val onAddEmergencyContact: (String, String, String, String, Boolean, () -> Unit, (String) -> Unit) -> Unit,
    val onUpdateEmergencyContact: (String, String, String, String, String, Boolean, () -> Unit, (String) -> Unit) -> Unit,
    val onDeleteEmergencyContact: (String) -> Unit,
    val onStartMovement: (StartMovementRequest) -> Unit,
    val onEndMovement: (String, Boolean) -> Unit,
    val onStartChatPolling: () -> Unit,
    val onStopChatPolling: () -> Unit,
    val onLoadMoreChatMessages: () -> Unit = {},
    val onSendChatMessage: (String) -> Unit,
    val onCreatePoll: (String, List<String>, Boolean, Long, PollResultsVisibility, () -> Unit, (String) -> Unit) -> Unit,
    val onCastVote: (Poll, String) -> Unit,
    val onClosePoll: (String) -> Unit,
    val onImportFromPdf: () -> Unit = {},
    val onClearFeedback: () -> Unit = {}
)

@Composable
fun GroupDetailsScreen(
    groupId: String,
    initialTabName: String?,
    currentUserId: String,
    uiState: GroupDetailUiState,
    actions: GroupDetailActions
) {
    val initialIdx = remember(initialTabName) {
        GroupSectionTab.entries.indexOfFirst {
            it.name.equals(initialTabName, ignoreCase = true)
        }.coerceAtLeast(0)
    }
    var selectedTabIndex by rememberSaveable(groupId, initialTabName) { mutableIntStateOf(initialIdx) }
    val selectedTab = GroupSectionTab.entries[selectedTabIndex]

    LaunchedEffect(groupId) {
        actions.onLoadGroup(groupId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("group_details_screen")
    ) {
        Surface(color = CardBackground) {
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = CardBackground,
                contentColor = PrimaryIndigo,
                edgePadding = 12.dp,
                indicator = { tabPositions ->
                    if (selectedTabIndex in tabPositions.indices) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                            height = 3.dp,
                            color = PrimaryIndigo
                        )
                    }
                },
                divider = { HorizontalDivider(color = BorderSlate) }
            ) {
                GroupSectionTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        modifier = Modifier.testTag("group_tab_${tab.name.lowercase()}"),
                        text = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = if (selectedTabIndex == index) PrimaryIndigo else SecondaryText,
                                    fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        }
                    )
                }
            }
        }

        // Top feedback banners (outside scroll container so LazyColumn tabs never nest vertically)
        if (uiState.errorMessage != null || uiState.successMessage != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.errorMessage != null) {
                    ErrorBanner(
                        message = uiState.errorMessage,
                        onRetry = actions.onRefresh,
                        onDismiss = actions.onClearFeedback
                    )
                }
                if (uiState.successMessage != null) {
                    SuccessBanner(
                        message = uiState.successMessage,
                        onDismiss = actions.onClearFeedback
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (uiState.isLoading && uiState.group == null) {
                Box(modifier = Modifier.padding(16.dp)) {
                    SkeletonCardList(count = 3)
                }
            } else if (selectedTab.usesLazyLayout) {
                when (selectedTab) {
                    GroupSectionTab.BUDGET -> BudgetSection(
                        uiState = uiState,
                        onSaveBudget = actions.onSaveBudget
                    )
                    GroupSectionTab.MAP -> ItineraryMapSection(
                        uiState = uiState,
                        onUpdateItemCoordinates = actions.onUpdateItineraryItem,
                        onSearchPlaces = actions.onSearchPlaces
                    )
                    GroupSectionTab.ANNOUNCEMENTS -> AnnouncementsSection(
                        uiState = uiState,
                        currentUserId = currentUserId,
                        onCreateAnnouncement = actions.onCreateAnnouncement,
                        onUpdateAnnouncement = actions.onUpdateAnnouncement,
                        onDeleteAnnouncement = actions.onDeleteAnnouncement,
                        onMarkRead = actions.onMarkAnnouncementRead
                    )
                    GroupSectionTab.TASKS -> TasksSection(
                        uiState = uiState,
                        currentUserId = currentUserId,
                        onCreateTask = actions.onCreateTask,
                        onUpdateTask = actions.onUpdateTask,
                        onUpdateTaskStatus = actions.onUpdateTaskStatus,
                        onDeleteTask = actions.onDeleteTask
                    )
                    GroupSectionTab.EMERGENCY -> EmergencyContactsSection(
                        uiState = uiState,
                        onAddContact = actions.onAddEmergencyContact,
                        onUpdateContact = actions.onUpdateEmergencyContact,
                        onDeleteContact = actions.onDeleteEmergencyContact
                    )
                    GroupSectionTab.CHAT -> ChatSection(
                        messages = uiState.chatMessages,
                        currentUserId = currentUserId,
                        isBusy = uiState.isBusy,
                        hasMoreMessages = uiState.hasMoreChatMessages,
                        isLoadingMore = uiState.isLoadingMoreChat,
                        onLoadMore = actions.onLoadMoreChatMessages,
                        onStartPolling = actions.onStartChatPolling,
                        onStopPolling = actions.onStopChatPolling,
                        onSendMessage = actions.onSendChatMessage
                    )
                    else -> Unit
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (selectedTab) {
                        GroupSectionTab.OVERVIEW -> GroupOverviewSection(
                            uiState = uiState,
                            onJumpToTab = { tab -> selectedTabIndex = tab.ordinal },
                            onSetTripCompleted = actions.onSetTripCompleted,
                            onResetInviteCode = actions.onResetInviteCode,
                            onEditTripClick = actions.onEditTripClick,
                            onDeleteGroup = actions.onDeleteGroup
                        )
                        GroupSectionTab.MEMBERS -> GroupMembersSection(
                            members = uiState.members,
                            balances = uiState.balances,
                            expenses = uiState.expenses,
                            settlements = uiState.settlements,
                            currency = uiState.group?.currency ?: Formatters.DEFAULT_CURRENCY_CODE,
                            currentUserId = currentUserId,
                            currentUserRole = uiState.currentUserRole,
                            isBusy = uiState.isBusy,
                            onUpdateMemberRole = actions.onUpdateMemberRole,
                            onRemoveMember = actions.onRemoveMember,
                            onLeaveGroup = actions.onLeaveGroup,
                            onTransferOwnership = actions.onTransferOwnership
                        )
                        GroupSectionTab.ITINERARY -> GroupItinerarySection(
                            days = uiState.itineraryDays,
                            currentUserRole = uiState.currentUserRole,
                            isBusy = uiState.isBusy,
                            weatherState = uiState.weatherState,
                            isOnline = uiState.isOnline,
                            destinationName = uiState.group?.destination.orEmpty(),
                            destinationLatitude = uiState.group?.destinationLatitude,
                            destinationLongitude = uiState.group?.destinationLongitude,
                            onRefreshWeather = actions.onRefreshWeather,
                            onSearchPlaces = actions.onSearchPlaces,
                            onSaveDestination = { place ->
                                actions.onUpdateGroup(
                                    UpdateGroupRequest(
                                        destination = place.displayName,
                                        destinationLatitude = place.latitude,
                                        destinationLongitude = place.longitude
                                    )
                                )
                            },
                            onAddItem = actions.onAddItineraryItem,
                            onUpdateItem = actions.onUpdateItineraryItem,
                            onUpdateStatus = actions.onUpdateItineraryStatus,
                            onReorderItem = actions.onReorderItineraryItem,
                            onDeleteItem = actions.onDeleteItineraryItem,
                            onMoveItemToDay = actions.onMoveItineraryItemToDay,
                            onImportFromPdf = actions.onImportFromPdf
                        )
                        GroupSectionTab.EXPENSES -> GroupExpensesSection(
                            group = uiState.group,
                            members = uiState.members,
                            expenses = uiState.expenses,
                            balances = uiState.balances,
                            currentUserRole = uiState.currentUserRole,
                            currentUserId = currentUserId,
                            isBusy = uiState.isBusy,
                            isSubmittingExpense = uiState.isSubmittingExpense,
                            activeReceiptExpense = uiState.activeReceiptExpense,
                            activeReceipt = uiState.activeReceipt,
                            isLoadingReceipt = uiState.isLoadingReceipt,
                            activeCommentsExpense = uiState.activeCommentsExpense,
                            activeExpenseComments = uiState.activeExpenseComments,
                            pendingReceiptDraft = uiState.pendingReceiptDraft,
                            onPendingReceiptDraftChange = actions.onPendingReceiptDraftChange,
                            onAddExpense = actions.onAddExpense,
                            onUpdateExpense = actions.onUpdateExpense,
                            onDeleteExpense = actions.onDeleteExpense,
                            onApproveExpense = actions.onApproveExpense,
                            onRejectExpense = actions.onRejectExpense,
                            onToggleAutoApprove = actions.onToggleAutoApprove,
                            onOpenReceipt = actions.onOpenReceipt,
                            onDismissReceipt = actions.onDismissReceipt,
                            onReplaceReceipt = actions.onReplaceReceipt,
                            onRemoveReceipt = actions.onRemoveReceipt,
                            onOpenComments = actions.onOpenComments,
                            onCloseComments = actions.onCloseComments,
                            onAddComment = actions.onAddComment,
                            onEditComment = actions.onEditComment,
                            onDeleteComment = actions.onDeleteComment
                        )
                        GroupSectionTab.SETTLEMENTS -> SettlementsSection(
                            members = uiState.members,
                            suggestions = uiState.settlementSuggestions,
                            settlements = uiState.settlements,
                            balances = uiState.balances,
                            currentUserId = currentUserId,
                            currentUserRole = uiState.currentUserRole,
                            confirmingIds = uiState.confirmingSettlementIds,
                            isBusy = uiState.isBusy,
                            onCreateSettlement = actions.onCreateSettlement,
                            onConfirmSettlement = actions.onConfirmSettlement,
                            onCancelSettlement = actions.onCancelSettlement
                        )
                        GroupSectionTab.ANALYTICS -> AnalyticsSection(
                            analytics = uiState.analytics,
                            expenses = uiState.expenses
                        )
                        GroupSectionTab.MOVEMENT -> MovementSection(
                            group = uiState.group,
                            itineraryDays = uiState.itineraryDays,
                            activeMovement = uiState.activeMovement,
                            history = uiState.movementHistory,
                            currentUserRole = uiState.currentUserRole,
                            isOnline = uiState.isOnline,
                            isBusy = uiState.isBusy,
                            onStartMovement = actions.onStartMovement,
                            onEndMovement = actions.onEndMovement,
                            onOpenItinerary = { selectedTabIndex = GroupSectionTab.ITINERARY.ordinal }
                        )
                        GroupSectionTab.VOTING -> VotingSection(
                            polls = uiState.polls,
                            currentUserId = currentUserId,
                            currentUserRole = uiState.currentUserRole,
                            isBusy = uiState.isBusy,
                            onCreatePoll = actions.onCreatePoll,
                            onCastVote = actions.onCastVote,
                            onClosePoll = actions.onClosePoll
                        )
                        GroupSectionTab.TIMELINE -> ActivityTimelineSection(
                            activities = uiState.activities
                        )
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupOverviewSection(
    uiState: GroupDetailUiState,
    onJumpToTab: (GroupSectionTab) -> Unit,
    onSetTripCompleted: (Boolean) -> Unit,
    onResetInviteCode: () -> Unit,
    onEditTripClick: () -> Unit,
    onDeleteGroup: (String, () -> Unit, (String) -> Unit) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val group = uiState.group
    val currentUserRole = uiState.currentUserRole
    val memberCount = uiState.members.size.coerceAtLeast(group?.memberCount ?: 0)
    val summary = uiState.budgetSummary
    val pendingExpenses = uiState.expenses.count { it.parsedStatus == ExpenseStatus.PENDING }
    val pendingSettlements = uiState.settlements.count { !it.isCompleted }
    val pinnedAnnouncement = uiState.announcements.firstOrNull { it.pinned } ?: uiState.announcements.firstOrNull()
    val completedTasks = uiState.tasks.count { it.parsedStatus == TaskStatus.COMPLETED }
    val activeTasks = uiState.tasks.count { it.parsedStatus != TaskStatus.CANCELLED }
    val upcomingStops = uiState.itineraryDays.flatMap { it.items }
        .filter { it.parsedStatus == ItineraryItemStatus.PLANNED }
        .take(3)
    var confirmCompleteToggle by remember { mutableStateOf(false) }
    var showDeleteGroupDialog by rememberSaveable { mutableStateOf(false) }
    var deleteConfirmText by rememberSaveable { mutableStateOf("") }
    var deleteError by rememberSaveable { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Trip Identity + Invite Code + Completion Status
        TravelCard(contentPadding = PaddingValues(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = group?.name ?: "Travel Group",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (group?.isCompleted == true) {
                        StatusPill(label = "Completed", tone = BadgeTone.SUCCESS)
                    }
                    StatusPill(
                        label = currentUserRole.displayLabel,
                        tone = when (currentUserRole) {
                            GroupRole.ADMIN -> BadgeTone.PRIMARY
                            GroupRole.CO_ADMIN -> BadgeTone.SUCCESS
                            GroupRole.MEMBER -> BadgeTone.NEUTRAL
                        }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = PrimaryIndigo, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = group?.destination?.ifBlank { "Destination TBD" } ?: "Destination TBD",
                    style = MaterialTheme.typography.bodyLarge.copy(color = MainText)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = SecondaryText, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${group?.startDate.orEmpty()} – ${group?.endDate.orEmpty()}",
                    style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText)
                )
            }
            if (!group?.description.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = group.description,
                    style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText)
                )
            }

            if (!group?.inviteCode.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PrimaryIndigoSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Invitation Code",
                                style = MaterialTheme.typography.labelSmall.copy(color = PrimaryIndigo)
                            )
                            Text(
                                text = group.inviteCode,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = MainText,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join my trip \"${group.name}\" using invite code: ${group.inviteCode}"
                                        )
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, "Share invite code"))
                                    }
                                },
                                modifier = Modifier.testTag("share_invite_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "Share invite code",
                                    tint = PrimaryIndigo
                                )
                            }
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(group.inviteCode)) },
                                modifier = Modifier.testTag("copy_invite_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy invite code",
                                    tint = PrimaryIndigo
                                )
                            }
                        }
                    }
                }
                if (currentUserRole.canManageRoles()) {
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        text = "Reset invite code",
                        icon = Icons.Outlined.Replay,
                        enabled = !uiState.isBusy,
                        onClick = onResetInviteCode,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "reset_invite_code_button"
                    )
                }
            }

            if (currentUserRole.canCompleteTrip() && group != null) {
                Spacer(Modifier.height(12.dp))
                SecondaryButton(
                    text = "Edit Trip",
                    icon = Icons.Outlined.Edit,
                    enabled = !uiState.isBusy,
                    onClick = onEditTripClick,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "edit_trip_button"
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = if (group.isCompleted) "Reopen Trip as Active" else "Mark Trip Completed",
                    icon = if (group.isCompleted) Icons.Outlined.Replay else Icons.Outlined.CheckCircle,
                    enabled = !uiState.isBusy,
                    onClick = { confirmCompleteToggle = true },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "toggle_trip_completed_button"
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Delete Group",
                    icon = Icons.Outlined.DeleteOutline,
                    tint = DangerRed,
                    enabled = !uiState.isBusy,
                    onClick = {
                        deleteConfirmText = ""
                        deleteError = null
                        showDeleteGroupDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "delete_group_button"
                )
            }
        }

        // Enhanced KPI 2x2 Summary Grid (INR)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricSummaryTile(
                label = "Approved Spend",
                value = Formatters.formatCompactCurrency(summary.totalApprovedSpent, summary.currency),
                icon = Icons.Outlined.AccountBalanceWallet,
                accentColor = SuccessGreen,
                accentSoft = SuccessSoft,
                modifier = Modifier.weight(1f)
            )
            MetricSummaryTile(
                label = if (summary.totalBudget > 0.0) "Remaining Budget" else "Members",
                value = if (summary.totalBudget > 0.0) {
                    Formatters.formatCompactCurrency(summary.remainingBudget, summary.currency)
                } else {
                    memberCount.toString()
                },
                icon = if (summary.totalBudget > 0.0) Icons.AutoMirrored.Outlined.ReceiptLong else Icons.Outlined.Groups,
                accentColor = if (summary.remainingBudget < 0.0) DangerRed else PrimaryIndigo,
                accentSoft = PrimaryIndigoSoft,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricSummaryTile(
                label = "Pending Approvals",
                value = pendingExpenses.toString(),
                icon = Icons.AutoMirrored.Outlined.FactCheck,
                accentColor = WarningAmber,
                accentSoft = WarningSoft,
                modifier = Modifier.weight(1f)
            )
            MetricSummaryTile(
                label = "Pending Settlements",
                value = pendingSettlements.toString(),
                icon = Icons.Outlined.Handshake,
                accentColor = PrimaryIndigo,
                accentSoft = PrimaryIndigoSoft,
                modifier = Modifier.weight(1f)
            )
        }

        // Budget Utilization Summary Card
        TravelCard(onClick = { onJumpToTab(GroupSectionTab.BUDGET) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trip Budget Overview",
                    style = MaterialTheme.typography.titleSmall.copy(color = MainText, fontWeight = FontWeight.Bold)
                )
                StatusPill(
                    label = if (summary.totalBudget > 0.0) "${summary.utilizationPercent.toInt()}% used" else "Not set",
                    tone = when (summary.alertLevel) {
                        BudgetAlertLevel.EXCEEDED, BudgetAlertLevel.CRITICAL_90 -> BadgeTone.DANGER
                        BudgetAlertLevel.WARNING_75 -> BadgeTone.WARNING
                        BudgetAlertLevel.NONE -> BadgeTone.PRIMARY
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            if (summary.totalBudget > 0.0) {
                val barColor = when (summary.alertLevel) {
                    BudgetAlertLevel.EXCEEDED, BudgetAlertLevel.CRITICAL_90 -> DangerRed
                    BudgetAlertLevel.WARNING_75 -> WarningAmber
                    BudgetAlertLevel.NONE -> SuccessGreen
                }
                LinearProgressIndicator(
                    progress = { (summary.utilizationPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                    color = barColor,
                    trackColor = SurfaceSubtle,
                    strokeCap = StrokeCap.Round
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${Formatters.formatCurrency(summary.totalApprovedSpent, summary.currency)} spent of ${Formatters.formatCurrency(summary.totalBudget, summary.currency)}",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            } else {
                Text(
                    text = "Tap to set a ₹ (INR) trip budget and per-member limits.",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
        }

        // Latest Announcement Highlight
        if (pinnedAnnouncement != null) {
            TravelCard(onClick = { onJumpToTab(GroupSectionTab.ANNOUNCEMENTS) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Campaign, contentDescription = null, tint = PrimaryIndigo, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = pinnedAnnouncement.title,
                        style = MaterialTheme.typography.titleSmall.copy(color = MainText, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (pinnedAnnouncement.pinned) {
                        StatusPill(label = "Pinned", tone = BadgeTone.PRIMARY)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pinnedAnnouncement.description,
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Active Movement Status Banner
        uiState.activeMovement?.let { mv ->
            TravelCard(onClick = { onJumpToTab(GroupSectionTab.MOVEMENT) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.DirectionsBus, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Ongoing Movement",
                                style = MaterialTheme.typography.labelMedium.copy(color = SuccessGreen, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${mv.origin} → ${mv.destination}",
                                style = MaterialTheme.typography.bodyMedium.copy(color = MainText)
                            )
                        }
                    }
                    StatusPill(label = "Live", tone = BadgeTone.SUCCESS)
                }
            }
        }

        // Task Progress & Upcoming Itinerary Preview
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TravelCard(
                onClick = { onJumpToTab(GroupSectionTab.TASKS) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AssignmentTurnedIn, contentDescription = null, tint = PrimaryIndigo, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tasks", style = MaterialTheme.typography.titleSmall.copy(color = MainText))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (activeTasks > 0) "$completedTasks / $activeTasks completed" else "No tasks yet",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
            TravelCard(
                onClick = { onJumpToTab(GroupSectionTab.EMERGENCY) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Emergency, contentDescription = null, tint = DangerRed, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Emergency", style = MaterialTheme.typography.titleSmall.copy(color = MainText))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${uiState.emergencyContacts.size} contact(s) saved",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
        }

        if (upcomingStops.isNotEmpty()) {
            TravelCard(onClick = { onJumpToTab(GroupSectionTab.ITINERARY) }) {
                SectionHeader(title = "Upcoming Itinerary Stops")
                Spacer(Modifier.height(6.dp))
                upcomingStops.forEach { stop ->
                    Text(
                        text = "• Day ${stop.dayNumber}: ${stop.title}" + if (stop.startTime.isNotBlank()) " (${stop.startTime})" else "",
                        style = MaterialTheme.typography.bodySmall.copy(color = MainText),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Role Permissions Summary
        TravelCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Security, contentDescription = null, tint = PrimaryIndigo, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Your Permissions (${currentUserRole.displayLabel})",
                    style = MaterialTheme.typography.titleSmall.copy(color = MainText)
                )
            }
            Spacer(Modifier.height(8.dp))
            PermissionLine("View itinerary, map, weather, expenses, chat, tasks & polls", granted = true)
            PermissionLine("Manage itinerary, map locations, announcements, tasks & movement", granted = currentUserRole.canManageItineraryAndMovement())
            PermissionLine("Approve or reject pending expenses", granted = currentUserRole.canVerifyExpenses())
            PermissionLine("Configure budgets, emergency contacts, roles & trip completion", granted = currentUserRole.canManageRoles())
        }

        // Quick Module Shortcuts
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryButton(
                text = "Route Map",
                onClick = { onJumpToTab(GroupSectionTab.MAP) },
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Analytics",
                onClick = { onJumpToTab(GroupSectionTab.ANALYTICS) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (confirmCompleteToggle && group != null) {
        val markingCompleted = !group.isCompleted
        AlertDialog(
            onDismissRequest = { confirmCompleteToggle = false },
            containerColor = CardBackground,
            title = {
                Text(
                    text = if (markingCompleted) "Archive Trip to History?" else "Reopen Trip?",
                    color = MainText
                )
            },
            text = {
                Text(
                    text = if (markingCompleted) {
                        "This marks \"${group.name}\" as Completed and moves it to Trip History. All expenses, receipts, itinerary stops, and settlements remain preserved."
                    } else {
                        "Move \"${group.name}\" back to Active Trips?"
                    },
                    color = SecondaryText
                )
            },
            confirmButton = {
                PrimaryButton(
                    text = if (markingCompleted) "Mark Completed" else "Reopen Trip",
                    onClick = {
                        confirmCompleteToggle = false
                        onSetTripCompleted(markingCompleted)
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmCompleteToggle = false }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }

    if (showDeleteGroupDialog && group != null) {
        val exactMatch = deleteConfirmText.trim() == group.name.trim()
        AlertDialog(
            onDismissRequest = { if (!uiState.isBusy) showDeleteGroupDialog = false },
            properties = DialogProperties(
                dismissOnBackPress = !uiState.isBusy,
                dismissOnClickOutside = !uiState.isBusy
            ),
            containerColor = CardBackground,
            title = { Text("Delete Group Permanently?", color = DangerRed, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (deleteError != null) {
                        ErrorBanner(message = deleteError!!, onDismiss = { deleteError = null })
                    }
                    Text(
                        text = "This permanently deletes \"${group.name}\" and all expenses, receipts, comments, itinerary stops, settlements, chat messages, polls, tasks, announcements, and member records. This cannot be undone.",
                        color = SecondaryText,
                        style = MaterialTheme.typography.bodySmall
                    )
                    TravelTextField(
                        value = deleteConfirmText,
                        onValueChange = { deleteConfirmText = it; deleteError = null },
                        label = "Type \"${group.name}\" to confirm",
                        placeholder = group.name,
                        testTag = "delete_group_confirm_input"
                    )
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = "Delete Group",
                    isLoading = uiState.isBusy,
                    enabled = !uiState.isBusy && exactMatch,
                    onClick = {
                        deleteError = null
                        onDeleteGroup(
                            deleteConfirmText,
                            { showDeleteGroupDialog = false },
                            { err -> deleteError = err }
                        )
                    },
                    testTag = "confirm_delete_group_button"
                )
            },
            dismissButton = {
                TextButton(onClick = { showDeleteGroupDialog = false }, enabled = !uiState.isBusy) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}

@Composable
private fun PermissionLine(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusPill(
            label = if (granted) "Allowed" else "View Only",
            tone = if (granted) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(color = MainText)
        )
    }
}

@Composable
private fun GroupMembersSection(
    members: List<GroupMember>,
    balances: List<com.example.data.models.MemberBalance>,
    expenses: List<Expense>,
    settlements: List<com.example.data.models.Settlement>,
    currency: String,
    currentUserId: String,
    currentUserRole: GroupRole,
    isBusy: Boolean,
    onUpdateMemberRole: (String, GroupRole) -> Unit,
    onRemoveMember: (String) -> Unit,
    onLeaveGroup: (() -> Unit, (String) -> Unit) -> Unit,
    onTransferOwnership: (String, () -> Unit, (String) -> Unit) -> Unit
) {
    val isAdmin = currentUserRole.canManageRoles()
    var memberPendingRemoval by remember { mutableStateOf<GroupMember?>(null) }
    var memberPendingTransfer by remember { mutableStateOf<GroupMember?>(null) }
    var transferError by rememberSaveable { mutableStateOf<String?>(null) }
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }
    var leaveError by rememberSaveable { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = "Group Members (${members.size})")
        if (members.isEmpty()) {
            EmptyStateCard(
                title = "No members loaded",
                description = "Share your invitation code to invite travelers to this group.",
                icon = Icons.Outlined.Groups
            )
        } else {
            members.forEach { member ->
                val isSelf = member.userId == currentUserId
                val roleTone = when (member.parsedRole) {
                    GroupRole.ADMIN -> BadgeTone.PRIMARY
                    GroupRole.CO_ADMIN -> BadgeTone.SUCCESS
                    GroupRole.MEMBER -> BadgeTone.NEUTRAL
                }
                TravelCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatar(name = member.name, avatarUrl = member.avatarUrl, size = 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.name + if (isSelf) " (You)" else "",
                                style = MaterialTheme.typography.titleSmall.copy(color = MainText)
                            )
                            Text(
                                text = member.email,
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                        }
                        StatusPill(label = member.parsedRole.displayLabel, tone = roleTone)
                    }

                    if (isAdmin && !isSelf && member.parsedRole != GroupRole.ADMIN) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val nextRole = if (member.parsedRole == GroupRole.CO_ADMIN) GroupRole.MEMBER else GroupRole.CO_ADMIN
                            SecondaryButton(
                                text = if (nextRole == GroupRole.CO_ADMIN) "Promote to Co-admin" else "Set as Member",
                                icon = Icons.Outlined.VerifiedUser,
                                enabled = !isBusy,
                                onClick = { onUpdateMemberRole(member.userId, nextRole) },
                                modifier = Modifier.weight(1f),
                                testTag = "member_role_btn_${member.userId}"
                            )
                            IconButton(
                                onClick = { memberPendingRemoval = member },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("remove_member_${member.userId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PersonRemove,
                                    contentDescription = "Remove ${member.name}",
                                    tint = DangerRed
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        SecondaryButton(
                            text = "Transfer Ownership",
                            icon = Icons.Outlined.SwapHoriz,
                            enabled = !isBusy,
                            onClick = { transferError = null; memberPendingTransfer = member },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "transfer_ownership_${member.userId}"
                        )
                    }
                }
            }
        }

        if (!isAdmin && currentUserId.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            SecondaryButton(
                text = "Leave Group",
                icon = Icons.AutoMirrored.Outlined.ExitToApp,
                tint = DangerRed,
                enabled = !isBusy,
                onClick = { leaveError = null; showLeaveDialog = true },
                modifier = Modifier.fillMaxWidth(),
                testTag = "leave_group_button"
            )
        }
    }

    memberPendingRemoval?.let { target ->
        val netBalance = balances.firstOrNull { it.userId == target.userId }?.netBalance ?: 0.0
        val hasNonZeroBalance = kotlin.math.abs(netBalance) > 0.01
        val balanceDirection = if (netBalance > 0.0) {
            "is owed ${Formatters.formatCurrency(kotlin.math.abs(netBalance), currency)}"
        } else {
            "owes ${Formatters.formatCurrency(kotlin.math.abs(netBalance), currency)}"
        }
        AlertDialog(
            onDismissRequest = { memberPendingRemoval = null },
            containerColor = CardBackground,
            title = {
                Text(
                    text = "Remove ${target.name}?",
                    color = MainText
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${target.name} will be removed from the group and the invite code will be rotated so they cannot rejoin with the old code.",
                        color = SecondaryText
                    )
                    if (hasNonZeroBalance) {
                        Text(
                            text = "Warning: This member has an unsettled balance and $balanceDirection. Please settle up before or after removing them.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = DangerRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = "Remove",
                    enabled = !isBusy,
                    onClick = {
                        memberPendingRemoval = null
                        onRemoveMember(target.userId)
                    },
                    testTag = "confirm_remove_member_button"
                )
            },
            dismissButton = {
                TextButton(onClick = { memberPendingRemoval = null }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }

    memberPendingTransfer?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) memberPendingTransfer = null },
            properties = DialogProperties(
                dismissOnBackPress = !isBusy,
                dismissOnClickOutside = !isBusy
            ),
            containerColor = CardBackground,
            title = { Text("Transfer Ownership?", color = MainText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (transferError != null) {
                        ErrorBanner(message = transferError!!, onDismiss = { transferError = null })
                    }
                    Text(
                        text = "Make ${target.name} the new Admin of this group? You will become a Co-admin and the invite code will be rotated.",
                        color = SecondaryText
                    )
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = "Transfer",
                    isLoading = isBusy,
                    enabled = !isBusy,
                    onClick = {
                        transferError = null
                        onTransferOwnership(
                            target.userId,
                            { memberPendingTransfer = null },
                            { err -> transferError = err }
                        )
                    },
                    testTag = "confirm_transfer_ownership_button"
                )
            },
            dismissButton = {
                TextButton(onClick = { memberPendingTransfer = null }, enabled = !isBusy) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }

    if (showLeaveDialog) {
        val eligibility = remember(currentUserId, balances, expenses, settlements) {
            TravelFinanceCalculator.evaluateLeaveGroupEligibility(
                userId = currentUserId,
                balances = balances,
                expenses = expenses,
                settlements = settlements
            )
        }
        val reasons = eligibility.blockingReasons(currency)
        AlertDialog(
            onDismissRequest = { if (!isBusy) showLeaveDialog = false },
            properties = DialogProperties(
                dismissOnBackPress = !isBusy,
                dismissOnClickOutside = !isBusy
            ),
            containerColor = CardBackground,
            title = { Text("Leave Group?", color = MainText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (leaveError != null) {
                        ErrorBanner(message = leaveError!!, onDismiss = { leaveError = null })
                    }
                    if (eligibility.canLeave) {
                        Text(
                            text = "Your balance is settled (₹0.00) with no pending expenses or settlements. Leave this travel group?",
                            color = SecondaryText
                        )
                    } else {
                        Text(
                            text = "You cannot leave this group yet:",
                            color = DangerRed,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        reasons.forEach { reason ->
                            Text(
                                text = "• $reason",
                                color = DangerRed,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = "Wait for pending items to be resolved or cancel your pending settlements first.",
                            color = SecondaryText,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = "Leave Group",
                    isLoading = isBusy,
                    enabled = !isBusy && eligibility.canLeave,
                    onClick = {
                        leaveError = null
                        onLeaveGroup(
                            { showLeaveDialog = false },
                            { err -> leaveError = err }
                        )
                    },
                    testTag = "confirm_leave_group_button"
                )
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }, enabled = !isBusy) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}

@Composable
fun ActivityTimelineSection(activities: List<ActivityLog>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Activity Timeline",
            style = MaterialTheme.typography.titleMedium.copy(
                color = MainText,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = "Sorted newest first across group, budget, expense, settlement, itinerary, task & announcement events.",
            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
        )

        if (activities.isEmpty()) {
            EmptyStateCard(
                title = "No timeline events yet",
                description = "Actions like adding expenses, configuring budgets, updating the itinerary, or posting announcements will appear here chronologically.",
                icon = Icons.Outlined.History
            )
        } else {
            activities.forEachIndexed { index, activity ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(PrimaryIndigoSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = activityIconFor(activity.type),
                                contentDescription = activity.type,
                                tint = PrimaryIndigo,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (index < activities.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(42.dp)
                                    .background(BorderSlate)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    TravelCard(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Text(
                            text = activity.userName.ifBlank { "Group Member" },
                            style = MaterialTheme.typography.titleSmall.copy(color = MainText)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = activity.description,
                            style = MaterialTheme.typography.bodyMedium.copy(color = MainText)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = Formatters.shortTimestamp(activity.createdAt),
                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                        )
                    }
                }
            }
        }
    }
}

private fun activityIconFor(type: String): ImageVector {
    val t = type.lowercase()
    return when {
        "expense" in t || "budget" in t -> Icons.AutoMirrored.Outlined.ReceiptLong
        "settlement" in t -> Icons.Outlined.Handshake
        "itinerary" in t || "place" in t || "meal" in t -> Icons.Outlined.Explore
        "movement" in t -> Icons.Outlined.DirectionsBus
        "announcement" in t -> Icons.Outlined.Campaign
        "task" in t -> Icons.Outlined.AssignmentTurnedIn
        "emergency" in t -> Icons.Outlined.Emergency
        "member" in t || "group" in t -> Icons.Outlined.Groups
        else -> Icons.Outlined.History
    }
}
