package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FirestoreWriteHelper
import com.example.data.firebase.OperationType
import com.example.data.firebase.TravelDataRepository
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.NotificationPreferences
import com.example.data.models.ActivityLog
import com.example.data.models.CreateGroupRequest
import com.example.data.models.Expense
import com.example.data.models.ExpenseStatus
import com.example.data.models.SyncStatusMetadata
import com.example.data.models.TravelGroup
import com.example.data.models.UserProfile
import com.example.data.remote.GeocodedLocation
import com.example.data.remote.WeatherService
import com.example.utils.Formatters
import com.example.utils.NetworkMonitor
import com.example.utils.TravelFinanceCalculator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DashboardUiState(
    val isLoading: Boolean = true,
    val isSubmittingAction: Boolean = false,
    val groups: List<TravelGroup> = emptyList(),
    val allExpenses: List<Expense> = emptyList(),
    val recentActivities: List<ActivityLog> = emptyList(),
    val unreadNotificationsCount: Int = 0,
    val isOnline: Boolean = true,
    val syncStatus: SyncStatusMetadata = SyncStatusMetadata(),
    val errorMessage: String? = null,
    val actionFeedback: String? = null
) {
    val activeGroups: List<TravelGroup>
        get() = groups.filterNot { it.isCompleted }.sortedBy { it.startDate }

    val completedGroups: List<TravelGroup>
        get() = groups.filter { it.isCompleted }.sortedByDescending { it.endDate }

    val totalGroupExpenses: Double
        get() = TravelFinanceCalculator.fromPaise(
            allExpenses
                .filter { it.parsedStatus == ExpenseStatus.APPROVED }
                .sumOf { TravelFinanceCalculator.toPaise(it.amount) }
        )

    val pendingApprovalsCount: Int
        get() {
            val verifiableGroupIds = groups
                .filter { it.parsedUserRole.canVerifyExpenses() }
                .map { it.id }
                .toSet()
            return allExpenses.count {
                it.parsedStatus == ExpenseStatus.PENDING && it.groupId in verifiableGroupIds
            }
        }

    val upcomingTrips: List<TravelGroup>
        get() = activeGroups.ifEmpty { groups.sortedBy { it.startDate } }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val repository: TravelDataRepository,
    private val networkMonitor: NetworkMonitor? = null,
    private val notificationPrefsFlow: Flow<NotificationPreferences> = flowOf(NotificationPreferences()),
    private val weatherService: WeatherService? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private val _currentUser = MutableStateFlow<UserProfile?>(null)
    val currentUser: StateFlow<UserProfile?> = _currentUser.asStateFlow()

    private val _refreshTrigger = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            repository.ensureUserProfileExists()
        }
        observeProfile()
        observeGroupsAndAggregates()
        observeUnreadNotifications()
        observeConnectivityAndSync()
    }

    private fun observeConnectivityAndSync() {
        networkMonitor?.let { monitor ->
            viewModelScope.launch {
                monitor.isOnline.collect { online ->
                    _uiState.update { it.copy(isOnline = online) }
                }
            }
        }
        viewModelScope.launch {
            repository.syncStatus.collect { sync ->
                _uiState.update { it.copy(syncStatus = sync) }
            }
        }
        viewModelScope.launch {
            FirestoreWriteHelper.syncRejectionEvents.collect { msg ->
                _uiState.update { it.copy(errorMessage = msg) }
            }
        }
        viewModelScope.launch {
            FirestoreWriteHelper.queuedOfflineEvents.collect { msg ->
                _uiState.update { it.copy(actionFeedback = msg) }
            }
        }
    }

    private fun observeProfile() {
        viewModelScope.launch {
            repository.observeUserProfile()
                .catch { error ->
                    handleStreamError(error, "users")
                }
                .collect { profile ->
                    _currentUser.value = profile
                }
        }
    }

    private fun observeGroupsAndAggregates() {
        viewModelScope.launch {
            _refreshTrigger
                .flatMapLatest {
                    repository.observeUserGroups()
                        .catch { error ->
                            val msg = handleStreamError(error, "groups")
                            if (msg != null) {
                                _uiState.update { it.copy(isLoading = false, errorMessage = msg) }
                            }
                            emit(emptyList())
                        }
                }
                .onEach { groups ->
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            groups = withComputedTotals(groups, state.allExpenses)
                        )
                    }
                }
                .map { groups -> groups.map { it.id }.sorted() }
                .distinctUntilChanged()
                .flatMapLatest { groupIds ->
                    if (groupIds.isEmpty()) {
                        flowOf(Pair(emptyList<Expense>(), emptyList<ActivityLog>()))
                    } else {
                        val expenseFlows = groupIds.map { groupId ->
                            repository.observeGroupExpenses(groupId)
                                .catch { error ->
                                    handleStreamError(error, "groups/$groupId/expenses")
                                    emit(emptyList())
                                }
                        }
                        val activityFlows = groupIds.map { groupId ->
                            repository.observeGroupActivities(groupId)
                                .catch { error ->
                                    handleStreamError(error, "groups/$groupId/activities")
                                    emit(emptyList())
                                }
                        }
                        val combinedExpenses = combine(expenseFlows) { arrays ->
                            arrays.flatMap { it }.sortedByDescending { it.createdAt.orEmpty() }
                        }
                        val combinedActivities = combine(activityFlows) { arrays ->
                            arrays.flatMap { it }.sortedByDescending { it.createdAt.orEmpty() }.take(30)
                        }
                        combine(combinedExpenses, combinedActivities) { exps, acts -> Pair(exps, acts) }
                    }
                }
                .collect { (expenses, activities) ->
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            groups = withComputedTotals(state.groups, expenses),
                            allExpenses = expenses,
                            recentActivities = activities
                        )
                    }
                }
        }
    }

    private fun withComputedTotals(
        groups: List<TravelGroup>,
        expenses: List<Expense>
    ): List<TravelGroup> {
        if (groups.isEmpty()) return groups
        val byGroup = expenses.groupBy { it.groupId }
        return groups.map { group ->
            val groupExpenses = byGroup[group.id].orEmpty()
            val approvedPaise = groupExpenses
                .filter { it.parsedStatus == ExpenseStatus.APPROVED }
                .sumOf { TravelFinanceCalculator.toPaise(it.amount) }
            val pendingCount = groupExpenses.count { it.parsedStatus == ExpenseStatus.PENDING }
            group.copy(
                totalExpenses = TravelFinanceCalculator.fromPaise(approvedPaise),
                pendingApprovalsCount = pendingCount
            )
        }
    }

    private fun observeUnreadNotifications() {
        viewModelScope.launch {
            val rawNotifications = repository.observeNotifications()
                .catch { error ->
                    handleStreamError(error, "users/notifications")
                    emit(emptyList())
                }
            combine(rawNotifications, notificationPrefsFlow) { list, prefs ->
                list.count { n -> !n.isRead && prefs.allowsType(n.type) }
            }.collect { count ->
                _uiState.update { it.copy(unreadNotificationsCount = count) }
            }
        }
    }

    private fun handleStreamError(error: Throwable, path: String): String? {
        val firestoreException = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (error is CancellationException && firestoreException == null) throw error
        return handleFirestoreError(firestoreException ?: error, OperationType.LIST, path)
    }

    fun refreshAll() {
        _uiState.update { it.copy(errorMessage = null) }
        _refreshTrigger.value += 1
    }

    fun searchPlaces(query: String, onResult: (Result<List<GeocodedLocation>>) -> Unit) {
        val service = weatherService
        if (service == null) {
            onResult(Result.failure(IllegalStateException("Place search is unavailable right now.")))
            return
        }
        viewModelScope.launch {
            onResult(service.searchPlaces(query))
        }
    }

    fun createGroup(
        name: String,
        destination: String,
        startDate: String,
        endDate: String,
        description: String,
        destinationLatitude: Double? = null,
        destinationLongitude: Double? = null,
        onError: (String) -> Unit = {},
        onCreated: (TravelGroup) -> Unit = {}
    ) {
        if (name.isBlank() || destination.isBlank() || startDate.isBlank() || endDate.isBlank()) {
            val msg = "Please fill in group name, destination, and travel dates."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        if (Formatters.isEndDateBeforeStartDate(startDate, endDate)) {
            val msg = "End date cannot be earlier than start date."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAction = true, errorMessage = null, actionFeedback = null) }
            val result = repository.createGroup(
                CreateGroupRequest(
                    name = name.trim(),
                    destination = destination.trim(),
                    startDate = startDate.trim(),
                    endDate = endDate.trim(),
                    description = description.trim(),
                    currency = Formatters.DEFAULT_CURRENCY_CODE,
                    destinationLatitude = destinationLatitude,
                    destinationLongitude = destinationLongitude
                )
            )
            result.onSuccess { created ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        actionFeedback = FirestoreWriteHelper.successMessage(
                            "Travel group \"${created.name}\" created.",
                            it.isOnline
                        )
                    )
                }
                onCreated(created)
            }.onFailure { err ->
                val msg = err.message ?: "Failed to create travel group."
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        errorMessage = msg
                    )
                }
                onError(msg)
            }
        }
    }

    fun joinGroup(
        inviteCode: String,
        onError: (String) -> Unit = {},
        onJoined: (TravelGroup) -> Unit = {}
    ) {
        if (inviteCode.trim().length < 4) {
            val msg = "Enter a valid group invitation code."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAction = true, errorMessage = null, actionFeedback = null) }
            val result = repository.joinGroupByInviteCode(inviteCode)
            result.onSuccess { joined ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        actionFeedback = FirestoreWriteHelper.successMessage(
                            "Joined \"${joined.name}\"!",
                            it.isOnline
                        )
                    )
                }
                onJoined(joined)
            }.onFailure { err ->
                val msg = err.message ?: "Could not join group."
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        errorMessage = msg
                    )
                }
                onError(msg)
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(actionFeedback = null, errorMessage = null) }
    }
}
