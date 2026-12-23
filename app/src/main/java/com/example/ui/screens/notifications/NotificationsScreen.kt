package com.example.ui.screens.notifications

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.models.AppNotification
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SkeletonCardList
import com.example.ui.components.TravelCard
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoBorder
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SurfaceSubtle
import com.example.utils.Formatters
import com.example.viewmodel.NotificationsUiState

@Composable
fun NotificationsScreen(
    uiState: NotificationsUiState,
    onRefresh: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onClearFeedback: () -> Unit = {}
) {
    LaunchedEffect(Unit) {
        onRefresh()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("notifications_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Notifications",
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = MainText,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "${uiState.unreadCount} unread alert(s)",
                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                    )
                }
                if (uiState.unreadCount > 0) {
                    SecondaryButton(
                        text = "Mark all read",
                        icon = Icons.Outlined.DoneAll,
                        onClick = onMarkAllRead,
                        testTag = "mark_all_read_button"
                    )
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

        if (uiState.isLoading && uiState.notifications.isEmpty()) {
            item { SkeletonCardList(count = 4) }
        } else if (uiState.notifications.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "You're all caught up",
                    description = "Group invitations, expense approvals, itinerary changes, movements, and chat notifications will appear here.",
                    icon = Icons.Outlined.NotificationsNone
                )
            }
        } else {
            items(uiState.notifications, key = { it.id }) { notification ->
                NotificationRow(
                    notification = notification,
                    onClick = {
                        if (!notification.isRead) onMarkRead(notification.id)
                        if (!notification.groupId.isNullOrBlank()) {
                            onOpenGroup(notification.groupId)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun NotificationRow(
    notification: AppNotification,
    onClick: () -> Unit
) {
    TravelCard(
        onClick = onClick,
        containerColor = if (notification.isRead) CardBackground else PrimaryIndigoSoft.copy(alpha = 0.55f),
        borderColor = if (notification.isRead) BorderSlate else PrimaryIndigoBorder,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (notification.isRead) SurfaceSubtle else CardBackground),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = notificationIconFor(notification.type),
                    contentDescription = notification.type,
                    tint = if (notification.isRead) SecondaryText else PrimaryIndigo,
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
                        text = notification.title.ifBlank { "Travel Update" },
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MainText,
                            fontWeight = if (notification.isRead) FontWeight.Medium else FontWeight.Bold
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    if (!notification.isRead) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(PrimaryIndigo)
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = notification.message,
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = Formatters.shortTimestamp(notification.createdAt),
                    style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                )
            }
        }
    }
}

private fun notificationIconFor(type: String): ImageVector {
    val t = type.lowercase()
    return when {
        "expense" in t -> Icons.AutoMirrored.Outlined.ReceiptLong
        "settlement" in t -> Icons.Outlined.Handshake
        "itinerary" in t || "place" in t -> Icons.Outlined.Explore
        "movement" in t -> Icons.Outlined.DirectionsBus
        "chat" in t -> Icons.Outlined.ChatBubbleOutline
        "group" in t || "invite" in t -> Icons.Outlined.Groups
        else -> Icons.Outlined.NotificationsNone
    }
}
