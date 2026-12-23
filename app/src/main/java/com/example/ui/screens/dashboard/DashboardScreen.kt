package com.example.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.models.ActivityLog
import com.example.data.models.GroupRole
import com.example.data.models.TravelGroup
import com.example.data.models.UserProfile
import com.example.ui.components.BadgeTone
import com.example.data.remote.GeocodedLocation
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.MetricSummaryTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.SkeletonCardList
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.UserAvatar
import com.example.ui.screens.auth.SuccessBanner
import com.example.ui.screens.groups.CreateGroupDialog
import com.example.ui.screens.groups.JoinGroupDialog
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters
import com.example.viewmodel.DashboardUiState

@Composable
fun DashboardScreen(
    user: UserProfile?,
    uiState: DashboardUiState,
    onRefresh: () -> Unit,
    onCreateGroup: (String, String, String, String, String, Double?, Double?, () -> Unit, (String) -> Unit) -> Unit,
    onJoinGroup: (String, () -> Unit, (String) -> Unit) -> Unit,
    onOpenGroup: (String) -> Unit,
    onNavigateToGroups: () -> Unit,
    onNavigateToExpenses: () -> Unit,
    onNavigateToItinerary: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onSearchPlaces: (String, (Result<List<GeocodedLocation>>) -> Unit) -> Unit = { _, cb ->
        cb(Result.failure(IllegalStateException("Place search unavailable.")))
    },
    onImportFromPdf: () -> Unit = {},
    onClearFeedback: () -> Unit = {}
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var showJoinDialog by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Welcome Header Card
        item {
            TravelCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    UserAvatar(
                        name = user?.name ?: "Traveler",
                        avatarUrl = user?.avatarUrl,
                        size = 52.dp
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Welcome back,",
                            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                        )
                        Text(
                            text = user?.name?.ifBlank { "Traveler" } ?: "Traveler",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                color = MainText,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!user?.email.isNullOrBlank()) {
                            Text(
                                text = user.email,
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (uiState.unreadNotificationsCount > 0) {
                        StatusPill(
                            label = "${uiState.unreadNotificationsCount} new",
                            tone = BadgeTone.PRIMARY
                        )
                    }
                }
            }
        }

        if (uiState.errorMessage != null) {
            item {
                ErrorBanner(
                    message = uiState.errorMessage,
                    onRetry = onRefresh,
                    onDismiss = onClearFeedback
                )
            }
        }

        if (uiState.actionFeedback != null) {
            item {
                SuccessBanner(
                    message = uiState.actionFeedback,
                    onDismiss = onClearFeedback
                )
            }
        }

        // KPI Summary Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricSummaryTile(
                        label = "Active Groups",
                        value = uiState.activeGroups.size.toString(),
                        icon = Icons.Outlined.Groups,
                        modifier = Modifier.weight(1f)
                    )
                    MetricSummaryTile(
                        label = "Total Spend (₹)",
                        value = Formatters.formatCompactAmount(uiState.totalGroupExpenses),
                        icon = Icons.Outlined.AccountBalanceWallet,
                        accentColor = SuccessGreen,
                        accentSoft = SuccessSoft,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricSummaryTile(
                        label = "Pending Approvals",
                        value = uiState.pendingApprovalsCount.toString(),
                        icon = Icons.AutoMirrored.Outlined.FactCheck,
                        accentColor = WarningAmber,
                        accentSoft = WarningSoft,
                        modifier = Modifier.weight(1f)
                    )
                    MetricSummaryTile(
                        label = "Notifications",
                        value = uiState.unreadNotificationsCount.toString(),
                        icon = Icons.Outlined.NotificationsActive,
                        accentColor = PrimaryIndigo,
                        accentSoft = PrimaryIndigoSoft,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onNavigateToNotifications)
                    )
                }
            }
        }

        // Quick Actions (Create Group, Join Group, Add Expense, View Itinerary)
        item {
            SectionHeader(title = "Quick Actions")
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    label = "Create Group",
                    icon = Icons.Outlined.Add,
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_create_group")
                )
                QuickActionTile(
                    label = "Join Group",
                    icon = Icons.Outlined.GroupAdd,
                    onClick = { showJoinDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_join_group")
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    label = "Add Expense",
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    onClick = onNavigateToExpenses,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_expense")
                )
                QuickActionTile(
                    label = "View Itinerary",
                    icon = Icons.Outlined.Explore,
                    onClick = onNavigateToItinerary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_view_itinerary")
                )
            }
            Spacer(Modifier.height(10.dp))
            QuickActionTile(
                label = "Import Plan from PDF (AI)",
                icon = Icons.Outlined.PictureAsPdf,
                onClick = onImportFromPdf,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_import_pdf")
            )
        }

        // Upcoming Trips / Active Travel Groups
        item {
            SectionHeader(
                title = "Active Travel Groups",
                actionLabel = if (uiState.groups.isNotEmpty()) "See all" else null,
                onActionClick = onNavigateToGroups
            )
        }

        if (uiState.isLoading && uiState.groups.isEmpty()) {
            item { SkeletonCardList(count = 2) }
        } else if (uiState.groups.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No travel groups yet",
                    description = "Create a new group trip or join an existing itinerary using an invitation code.",
                    illustrationRes = R.drawable.img_empty_trips_1797257385035,
                    primaryActionLabel = "Create Group",
                    onPrimaryAction = { showCreateDialog = true },
                    secondaryActionLabel = "Join Group",
                    onSecondaryAction = { showJoinDialog = true }
                )
            }
        } else {
            items(uiState.upcomingTrips.take(4), key = { it.id }) { group ->
                GroupPreviewCard(
                    group = group,
                    onClick = { onOpenGroup(group.id) }
                )
            }
        }

        if (uiState.completedGroups.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Trip History (${uiState.completedGroups.size})",
                    actionLabel = "View all",
                    onActionClick = onNavigateToGroups
                )
            }
            items(uiState.completedGroups.take(2), key = { "history_${it.id}" }) { group ->
                GroupPreviewCard(
                    group = group,
                    onClick = { onOpenGroup(group.id) }
                )
            }
        }

        // Recent Group Activities
        item {
            SectionHeader(title = "Recent Activity")
        }

        if (uiState.recentActivities.isEmpty() && !uiState.isLoading) {
            item {
                TravelCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(PrimaryIndigoSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = PrimaryIndigo,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Recent group updates, expense approvals, itinerary edits, and movements will appear here.",
                            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                        )
                    }
                }
            }
        } else {
            items(uiState.recentActivities.take(5), key = { it.id.ifBlank { it.hashCode().toString() } }) { log ->
                ActivityCompactRow(log = log)
            }
        }
    }

    if (showCreateDialog) {
        CreateGroupDialog(
            isSubmitting = uiState.isSubmittingAction,
            onSearchPlaces = onSearchPlaces,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, destination, start, end, desc, lat, lon, onSuccess, onError ->
                onCreateGroup(name, destination, start, end, desc, lat, lon, onSuccess, onError)
            },
            onImportFromPdf = {
                showCreateDialog = false
                onImportFromPdf()
            }
        )
    }

    if (showJoinDialog) {
        JoinGroupDialog(
            isSubmitting = uiState.isSubmittingAction,
            onDismiss = { showJoinDialog = false },
            onJoin = { code, onSuccess, onError ->
                onJoinGroup(code, onSuccess, onError)
            }
        )
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = CardBackground,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSlate)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(PrimaryIndigoSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = PrimaryIndigo,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(color = MainText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GroupPreviewCard(
    group: TravelGroup,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val roleTone = when (group.parsedUserRole) {
        GroupRole.ADMIN -> BadgeTone.PRIMARY
        GroupRole.CO_ADMIN -> BadgeTone.SUCCESS
        GroupRole.MEMBER -> BadgeTone.NEUTRAL
    }
    TravelCard(
        onClick = onClick,
        modifier = modifier.testTag("group_card_${group.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = group.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = MainText,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (group.isCompleted) {
                    StatusPill(label = "Completed", tone = BadgeTone.SUCCESS)
                }
                StatusPill(label = group.parsedUserRole.displayLabel, tone = roleTone)
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.LocationOn,
                contentDescription = null,
                tint = PrimaryIndigo,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = group.destination.ifBlank { "Destination TBD" },
                style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = SecondaryText,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "${group.startDate} – ${group.endDate}",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = Formatters.formatCurrency(group.totalExpenses, group.currency),
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = MainText,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open group",
                    tint = SecondaryText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (group.pendingApprovalsCount > 0 && group.parsedUserRole.canVerifyExpenses()) {
            Spacer(Modifier.height(10.dp))
            StatusPill(
                label = "${group.pendingApprovalsCount} expense(s) awaiting review",
                tone = BadgeTone.WARNING
            )
        }
    }
}

@Composable
private fun ActivityCompactRow(log: ActivityLog) {
    TravelCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(PrimaryIndigoSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = PrimaryIndigo,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.userName.ifBlank { "Group Member" },
                    style = MaterialTheme.typography.labelLarge.copy(color = MainText)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = log.description,
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = Formatters.shortTimestamp(log.createdAt),
                    style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                )
            }
        }
    }
}
