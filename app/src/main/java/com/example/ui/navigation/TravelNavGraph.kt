package com.example.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.models.SyncStatusMetadata
import com.example.ui.components.TravelBottomBar
import com.example.ui.components.TravelBottomDestinations
import com.example.ui.components.TravelTopAppBar
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.expenses.ExpensesOverviewScreen
import com.example.ui.screens.groups.EditTripScreen
import com.example.ui.screens.groups.GroupDetailActions
import com.example.ui.screens.groups.GroupDetailsScreen
import com.example.ui.screens.groups.GroupsScreen
import com.example.ui.screens.itinerary.ItineraryOverviewScreen
import com.example.ui.screens.notifications.NotificationsScreen
import com.example.ui.screens.pdfimport.PdfImportScreen
import com.example.ui.screens.profile.ProfileScreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningSoft
import com.example.utils.Formatters
import com.example.viewmodel.DashboardViewModel
import com.example.viewmodel.GroupDetailViewModel
import com.example.viewmodel.NotificationsViewModel
import com.example.viewmodel.PdfImportViewModel
import com.example.viewmodel.ProfileViewModel

object TravelRoutes {
    const val HOME = "home"
    const val GROUPS = "groups"
    const val EXPENSES = "expenses"
    const val ITINERARY = "itinerary"
    const val PROFILE = "profile"
    const val NOTIFICATIONS = "notifications"
    const val GROUP_DETAILS = "group/{groupId}?tab={tab}"
    const val EDIT_TRIP = "group/{groupId}/edit"
    const val PDF_IMPORT = "pdf_import?groupId={groupId}"

    fun groupDetails(groupId: String, tab: String = "OVERVIEW"): String {
        return "group/$groupId?tab=$tab"
    }

    fun editTrip(groupId: String): String {
        return "group/$groupId/edit"
    }

    fun pdfImport(groupId: String? = null): String {
        return if (groupId.isNullOrBlank()) "pdf_import?groupId=" else "pdf_import?groupId=$groupId"
    }
}

@Composable
fun TravelPlannerAuthenticatedApp(
    dashboardViewModel: DashboardViewModel,
    groupDetailViewModel: GroupDetailViewModel,
    notificationsViewModel: NotificationsViewModel,
    profileViewModel: ProfileViewModel,
    pdfImportViewModel: PdfImportViewModel,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val currentUser by dashboardViewModel.currentUser.collectAsStateWithLifecycle()
    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val groupDetailState by groupDetailViewModel.uiState.collectAsStateWithLifecycle()
    val notificationsState by notificationsViewModel.uiState.collectAsStateWithLifecycle()
    val profileState by profileViewModel.uiState.collectAsStateWithLifecycle()
    val notificationPrefs by profileViewModel.notificationPrefs.collectAsStateWithLifecycle()
    val pdfImportState by pdfImportViewModel.uiState.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val isMainTab = TravelBottomDestinations.any { it.route == currentRoute }

    val topTitle = when (currentRoute) {
        TravelRoutes.HOME -> "Travel Planner"
        TravelRoutes.GROUPS -> "Travel Groups"
        TravelRoutes.EXPENSES -> "Expenses (₹)"
        TravelRoutes.ITINERARY -> "Itineraries"
        TravelRoutes.PROFILE -> "Profile"
        TravelRoutes.NOTIFICATIONS -> "Notifications"
        TravelRoutes.PDF_IMPORT -> "Import Plan from PDF"
        TravelRoutes.GROUP_DETAILS -> groupDetailState.group?.name?.ifBlank { "Group Details" } ?: "Group Details"
        TravelRoutes.EDIT_TRIP -> "Edit Trip"
        else -> "Travel Planner"
    }

    val unreadCount = maxOf(dashboardState.unreadNotificationsCount, notificationsState.unreadCount)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground),
        containerColor = PrimaryBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TravelTopAppBar(
                title = topTitle,
                userName = currentUser?.name ?: "Traveler",
                userAvatarUrl = currentUser?.avatarUrl,
                unreadNotifications = unreadCount,
                showBackButton = !isMainTab,
                onBackClick = { navController.popBackStack() },
                onNotificationsClick = {
                    if (currentRoute != TravelRoutes.NOTIFICATIONS) {
                        navController.navigate(TravelRoutes.NOTIFICATIONS)
                    }
                },
                onProfileClick = {
                    if (currentRoute != TravelRoutes.PROFILE) {
                        navController.navigate(TravelRoutes.PROFILE) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (isMainTab) {
                TravelBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = { targetRoute ->
                        navController.navigate(targetRoute) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OfflineAndSyncBanner(
                isOnline = dashboardState.isOnline,
                syncStatus = dashboardState.syncStatus
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                NavHost(
                    navController = navController,
                    startDestination = TravelRoutes.HOME
                ) {
                    composable(TravelRoutes.HOME) {
                        DashboardScreen(
                            user = currentUser,
                            uiState = dashboardState,
                            onRefresh = dashboardViewModel::refreshAll,
                            onCreateGroup = { n, d, s, e, desc, lat, lon, onSuccess, onError ->
                                dashboardViewModel.createGroup(n, d, s, e, desc, lat, lon, onError = onError) { created ->
                                    onSuccess()
                                    navController.navigate(TravelRoutes.groupDetails(created.id))
                                }
                            },
                            onSearchPlaces = dashboardViewModel::searchPlaces,
                            onJoinGroup = { code, onSuccess, onError ->
                                dashboardViewModel.joinGroup(code, onError = onError) { joined ->
                                    onSuccess()
                                    navController.navigate(TravelRoutes.groupDetails(joined.id))
                                }
                            },
                            onOpenGroup = { id -> navController.navigate(TravelRoutes.groupDetails(id)) },
                            onNavigateToGroups = {
                                navController.navigate(TravelRoutes.GROUPS) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNavigateToExpenses = {
                                navController.navigate(TravelRoutes.EXPENSES) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNavigateToItinerary = {
                                navController.navigate(TravelRoutes.ITINERARY) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNavigateToNotifications = {
                                navController.navigate(TravelRoutes.NOTIFICATIONS)
                            },
                            onImportFromPdf = {
                                navController.navigate(TravelRoutes.pdfImport())
                            },
                            onClearFeedback = dashboardViewModel::clearFeedback
                        )
                    }

                    composable(TravelRoutes.GROUPS) {
                        GroupsScreen(
                            uiState = dashboardState,
                            onRefresh = dashboardViewModel::refreshAll,
                            onCreateGroup = { n, d, s, e, desc, lat, lon, onSuccess, onError ->
                                dashboardViewModel.createGroup(n, d, s, e, desc, lat, lon, onError = onError) { created ->
                                    onSuccess()
                                    navController.navigate(TravelRoutes.groupDetails(created.id))
                                }
                            },
                            onSearchPlaces = dashboardViewModel::searchPlaces,
                            onJoinGroup = { code, onSuccess, onError ->
                                dashboardViewModel.joinGroup(code, onError = onError) { joined ->
                                    onSuccess()
                                    navController.navigate(TravelRoutes.groupDetails(joined.id))
                                }
                            },
                            onOpenGroup = { id -> navController.navigate(TravelRoutes.groupDetails(id)) },
                            onImportFromPdf = { navController.navigate(TravelRoutes.pdfImport()) },
                            onClearFeedback = dashboardViewModel::clearFeedback
                        )
                    }

                    composable(TravelRoutes.EXPENSES) {
                        ExpensesOverviewScreen(
                            uiState = dashboardState,
                            onRefresh = dashboardViewModel::refreshAll,
                            onOpenGroupExpenses = { id ->
                                navController.navigate(TravelRoutes.groupDetails(id, "EXPENSES"))
                            },
                            onClearFeedback = dashboardViewModel::clearFeedback
                        )
                    }

                    composable(TravelRoutes.ITINERARY) {
                        ItineraryOverviewScreen(
                            uiState = dashboardState,
                            onRefresh = dashboardViewModel::refreshAll,
                            onOpenGroupItinerary = { id ->
                                navController.navigate(TravelRoutes.groupDetails(id, "ITINERARY"))
                            },
                            onImportFromPdf = { navController.navigate(TravelRoutes.pdfImport()) },
                            onClearFeedback = dashboardViewModel::clearFeedback
                        )
                    }

                    composable(TravelRoutes.PROFILE) {
                        ProfileScreen(
                            user = currentUser,
                            uiState = profileState,
                            notificationPrefs = notificationPrefs,
                            onUpdateProfile = profileViewModel::updateProfile,
                            onUpdateNotificationPrefs = profileViewModel::updateNotificationPrefs,
                            onLogout = onSignOut,
                            onClearFeedback = profileViewModel::clearFeedback
                        )
                    }

                    composable(TravelRoutes.NOTIFICATIONS) {
                        NotificationsScreen(
                            uiState = notificationsState,
                            onRefresh = notificationsViewModel::refresh,
                            onMarkRead = notificationsViewModel::markAsRead,
                            onMarkAllRead = notificationsViewModel::markAllAsRead,
                            onOpenGroup = { id -> navController.navigate(TravelRoutes.groupDetails(id)) },
                            onClearFeedback = notificationsViewModel::clearFeedback
                        )
                    }

                    composable(
                        route = TravelRoutes.GROUP_DETAILS,
                        arguments = listOf(
                            navArgument("groupId") { type = NavType.StringType },
                            navArgument("tab") {
                                type = NavType.StringType
                                defaultValue = "OVERVIEW"
                            }
                        )
                    ) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        val tabName = entry.arguments?.getString("tab")
                        val actions = remember(groupDetailViewModel, groupId) {
                            GroupDetailActions(
                                onLoadGroup = groupDetailViewModel::loadGroup,
                                onRefresh = { groupDetailViewModel.refreshGroupData(groupId) },
                                onSetTripCompleted = groupDetailViewModel::setTripCompleted,
                                onSaveBudget = groupDetailViewModel::saveTripBudget,
                                onUpdateMemberRole = groupDetailViewModel::updateMemberRole,
                                onResetInviteCode = groupDetailViewModel::resetInviteCode,
                                onRemoveMember = groupDetailViewModel::removeMember,
                                onLeaveGroup = { onSuccess, onError ->
                                    groupDetailViewModel.leaveGroup(
                                        onSuccess = {
                                            onSuccess()
                                            navController.popBackStack()
                                        },
                                        onError = onError
                                    )
                                },
                                onTransferOwnership = groupDetailViewModel::transferOwnership,
                                onDeleteGroup = { confirmName, onSuccess, onError ->
                                    groupDetailViewModel.deleteGroup(
                                        confirmName = confirmName,
                                        onSuccess = {
                                            onSuccess()
                                            navController.popBackStack()
                                        },
                                        onError = onError
                                    )
                                },
                                onToggleAutoApprove = groupDetailViewModel::toggleAutoApproveExpenses,
                                onPendingReceiptDraftChange = groupDetailViewModel::setPendingReceiptDraft,
                                onAddExpense = groupDetailViewModel::addExpense,
                                onUpdateExpense = groupDetailViewModel::updateExpense,
                                onDeleteExpense = groupDetailViewModel::deleteExpense,
                                onApproveExpense = groupDetailViewModel::approveExpense,
                                onRejectExpense = groupDetailViewModel::rejectExpense,
                                onOpenReceipt = groupDetailViewModel::openReceiptPreview,
                                onDismissReceipt = groupDetailViewModel::dismissReceiptPreview,
                                onReplaceReceipt = groupDetailViewModel::replaceExpenseReceipt,
                                onRemoveReceipt = groupDetailViewModel::removeExpenseReceipt,
                                onOpenComments = groupDetailViewModel::openExpenseComments,
                                onCloseComments = groupDetailViewModel::closeExpenseComments,
                                onAddComment = groupDetailViewModel::addExpenseComment,
                                onEditComment = groupDetailViewModel::updateExpenseComment,
                                onDeleteComment = groupDetailViewModel::deleteExpenseComment,
                                onCreateSettlement = groupDetailViewModel::createSettlement,
                                onConfirmSettlement = groupDetailViewModel::confirmSettlement,
                                onCancelSettlement = groupDetailViewModel::cancelSettlement,
                                onRefreshWeather = { groupDetailViewModel.refreshWeather(force = true) },
                                onSearchPlaces = groupDetailViewModel::searchPlaces,
                                onUpdateGroup = { req -> groupDetailViewModel.updateGroup(req) },
                                onEditTripClick = { navController.navigate(TravelRoutes.editTrip(groupId)) },
                                onAddItineraryItem = groupDetailViewModel::addItineraryItem,
                                onUpdateItineraryItem = groupDetailViewModel::updateItineraryItem,
                                onUpdateItineraryStatus = groupDetailViewModel::updateItineraryStatus,
                                onReorderItineraryItem = groupDetailViewModel::moveItineraryItem,
                                onDeleteItineraryItem = groupDetailViewModel::deleteItineraryItem,
                                onMoveItineraryItemToDay = groupDetailViewModel::moveItineraryItemToDay,
                                onCreateAnnouncement = groupDetailViewModel::createAnnouncement,
                                onUpdateAnnouncement = groupDetailViewModel::updateAnnouncement,
                                onDeleteAnnouncement = groupDetailViewModel::deleteAnnouncement,
                                onMarkAnnouncementRead = groupDetailViewModel::markAnnouncementRead,
                                onCreateTask = groupDetailViewModel::createTask,
                                onUpdateTask = groupDetailViewModel::updateTask,
                                onUpdateTaskStatus = groupDetailViewModel::updateTaskStatus,
                                onDeleteTask = groupDetailViewModel::deleteTask,
                                onAddEmergencyContact = groupDetailViewModel::addEmergencyContact,
                                onUpdateEmergencyContact = groupDetailViewModel::updateEmergencyContact,
                                onDeleteEmergencyContact = groupDetailViewModel::deleteEmergencyContact,
                                onStartMovement = groupDetailViewModel::startMovement,
                                onEndMovement = { movementId, markCompleted ->
                                    groupDetailViewModel.endMovement(movementId, markCompleted)
                                },
                                onStartChatPolling = groupDetailViewModel::startChatPolling,
                                onStopChatPolling = groupDetailViewModel::stopChatPolling,
                                onLoadMoreChatMessages = groupDetailViewModel::loadMoreChatMessages,
                                onSendChatMessage = groupDetailViewModel::sendChatMessage,
                                onCreatePoll = groupDetailViewModel::createPoll,
                                onCastVote = groupDetailViewModel::castVote,
                                onClosePoll = groupDetailViewModel::closePoll,
                                onImportFromPdf = { navController.navigate(TravelRoutes.pdfImport(groupId)) },
                                onClearFeedback = groupDetailViewModel::clearFeedback
                            )
                        }
                        GroupDetailsScreen(
                            groupId = groupId,
                            initialTabName = tabName,
                            currentUserId = currentUser?.id.orEmpty(),
                            uiState = groupDetailState,
                            actions = actions
                        )
                    }

                    composable(
                        route = TravelRoutes.EDIT_TRIP,
                        arguments = listOf(
                            navArgument("groupId") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        LaunchedEffect(groupId) {
                            if (groupId.isNotBlank() && groupDetailState.groupId != groupId) {
                                groupDetailViewModel.loadGroup(groupId)
                            }
                        }
                        EditTripScreen(
                            group = groupDetailState.group?.takeIf { it.id == groupId },
                            currentUserRole = groupDetailState.currentUserRole,
                            isBusy = groupDetailState.isBusy,
                            errorMessage = groupDetailState.errorMessage,
                            onSearchPlaces = groupDetailViewModel::searchPlaces,
                            onSave = { req ->
                                groupDetailViewModel.updateGroup(req) {
                                    navController.popBackStack()
                                }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = TravelRoutes.PDF_IMPORT,
                        arguments = listOf(
                            navArgument("groupId") {
                                type = NavType.StringType
                                defaultValue = ""
                            }
                        )
                    ) { entry ->
                        val preselectedGroupId = entry.arguments?.getString("groupId")?.takeIf { it.isNotBlank() }
                        PdfImportScreen(
                            preselectedGroupId = preselectedGroupId,
                            uiState = pdfImportState,
                            viewModel = pdfImportViewModel,
                            onOpenImportedItinerary = { targetGroupId ->
                                navController.navigate(TravelRoutes.groupDetails(targetGroupId, "ITINERARY")) {
                                    popUpTo(TravelRoutes.PDF_IMPORT) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineAndSyncBanner(
    isOnline: Boolean,
    syncStatus: SyncStatusMetadata
) {
    // Only show "reconnecting..." while online if Firestore stays on cache for > 2.5 seconds.
    // Brief initial disk-cache hits (100-400ms on launch or screen navigation) should not flash a warning.
    var showOnlineReconnecting by remember { mutableStateOf(false) }
    LaunchedEffect(isOnline, syncStatus.isFromCache, syncStatus.hasPendingWrites) {
        if (isOnline && syncStatus.isFromCache && !syncStatus.hasPendingWrites) {
            kotlinx.coroutines.delay(2_500L)
            showOnlineReconnecting = true
        } else {
            showOnlineReconnecting = false
        }
    }

    val shouldShow = !isOnline || syncStatus.hasPendingWrites || showOnlineReconnecting
    if (!shouldShow) return

    val isOfflineOrCached = !isOnline || showOnlineReconnecting
    val bgColor = if (isOfflineOrCached) WarningSoft else PrimaryIndigoSoft
    val fgColor = if (isOfflineOrCached) WarningAmber else PrimaryIndigo
    val icon = if (isOfflineOrCached) Icons.Outlined.CloudOff else Icons.Outlined.Sync

    val syncSuffix = if (syncStatus.lastSyncedMillis > 0L) {
        " • Last synced ${Formatters.formatMillisShort(syncStatus.lastSyncedMillis)}"
    } else ""

    val text = when {
        !isOnline && syncStatus.hasPendingWrites -> "Offline Mode — Changes queued for automatic sync$syncSuffix"
        !isOnline -> "Offline Mode — Viewing cached trip data$syncSuffix"
        syncStatus.hasPendingWrites -> "Syncing pending updates to cloud..."
        else -> "Showing cached data — reconnecting...$syncSuffix"
    }

    Surface(
        color = bgColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_sync_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Sync status",
                tint = fgColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = fgColor,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}
