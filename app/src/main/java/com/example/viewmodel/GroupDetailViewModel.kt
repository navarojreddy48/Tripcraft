package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FirestoreWriteHelper
import com.example.data.firebase.OperationType
import com.example.data.firebase.TravelDataRepository
import com.example.data.firebase.handleFirestoreError
import com.example.data.models.ActivityLog
import com.example.data.models.AnnouncementPriority
import com.example.data.models.BudgetSummary
import com.example.data.models.ChatMessage
import com.example.data.models.CreateExpenseRequest
import com.example.data.models.CreateItineraryItemRequest
import com.example.data.models.CreateSettlementRequest
import com.example.data.models.DestinationWeather
import com.example.data.models.EmergencyContact
import com.example.data.models.Expense
import com.example.data.models.ExpenseCategory
import com.example.data.models.ExpenseComment
import com.example.data.models.ExpenseReceipt
import com.example.data.models.GroupAnalytics
import com.example.data.models.GroupAnnouncement
import com.example.data.models.GroupMember
import com.example.data.models.GroupRole
import com.example.data.models.GroupTask
import com.example.data.models.ItineraryDay
import com.example.data.models.ItineraryItem
import com.example.data.models.ItineraryItemStatus
import com.example.data.models.ItineraryItemType
import com.example.data.models.MemberBalance
import com.example.data.models.MovementRecord
import com.example.data.models.Poll
import com.example.data.models.PollResultsVisibility
import com.example.data.models.ReceiptAttachmentDraft
import com.example.data.models.Settlement
import com.example.data.models.SettlementSuggestion
import com.example.data.models.SplitType
import com.example.data.models.StartMovementRequest
import com.example.data.models.SyncStatusMetadata
import com.example.data.models.TaskPriority
import com.example.data.models.TaskStatus
import com.example.data.models.TravelGroup
import com.example.data.models.TripBudget
import com.example.data.models.UpdateGroupRequest
import com.example.data.models.UpdateItineraryItemRequest
import com.example.data.remote.GeocodedLocation
import com.example.data.remote.WeatherService
import com.example.utils.Formatters
import com.example.utils.LinkedItineraryState
import com.example.utils.MovementItineraryPlanner
import com.example.utils.NetworkMonitor
import com.example.utils.TravelFinanceCalculator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WeatherUiState(
    val isLoading: Boolean = false,
    val weather: DestinationWeather? = null,
    val errorMessage: String? = null,
    val needsDestinationSelection: Boolean = false
)

data class GroupDetailUiState(
    val groupId: String = "",
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val isSubmittingExpense: Boolean = false,
    val group: TravelGroup? = null,
    val members: List<GroupMember> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val balances: List<MemberBalance> = emptyList(),
    val settlementSuggestions: List<SettlementSuggestion> = emptyList(),
    val settlements: List<Settlement> = emptyList(),
    val confirmingSettlementIds: Set<String> = emptySet(),
    val itineraryDays: List<ItineraryDay> = emptyList(),
    val activeMovement: MovementRecord? = null,
    val movementHistory: List<MovementRecord> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val chatLimit: Int = 50,
    val hasMoreChatMessages: Boolean = false,
    val isLoadingMoreChat: Boolean = false,
    val currentUserId: String = "",
    val polls: List<Poll> = emptyList(),
    val analytics: GroupAnalytics? = null,
    val activities: List<ActivityLog> = emptyList(),
    val tripBudget: TripBudget? = null,
    val budgetSummary: BudgetSummary = BudgetSummary(),
    val announcements: List<GroupAnnouncement> = emptyList(),
    val tasks: List<GroupTask> = emptyList(),
    val emergencyContacts: List<EmergencyContact> = emptyList(),
    val weatherState: WeatherUiState = WeatherUiState(),
    val activeReceipt: ExpenseReceipt? = null,
    val activeReceiptExpense: Expense? = null,
    val isLoadingReceipt: Boolean = false,
    val pendingReceiptDraft: ReceiptAttachmentDraft? = null,
    val activeCommentsExpense: Expense? = null,
    val activeExpenseComments: List<ExpenseComment> = emptyList(),
    val isOnline: Boolean = true,
    val syncStatus: SyncStatusMetadata = SyncStatusMetadata(),
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val currentUserRole: GroupRole
        get() = group?.parsedUserRole ?: GroupRole.MEMBER
}

@OptIn(ExperimentalCoroutinesApi::class)
class GroupDetailViewModel(
    private val repository: TravelDataRepository,
    private val weatherService: WeatherService = WeatherService(),
    private val networkMonitor: NetworkMonitor? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(GroupDetailUiState())
    val uiState: StateFlow<GroupDetailUiState> = _uiState.asStateFlow()

    private var groupObservationJob: Job? = null
    private var chatObservationJob: Job? = null
    private var commentsObservationJob: Job? = null
    private val chatLimitFlow = MutableStateFlow(50L)
    private var lastWeatherQueryKey: String = ""
    private val autoClosedPollIds = mutableSetOf<String>()

    init {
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
                _uiState.update { it.copy(successMessage = msg) }
            }
        }
    }

    fun loadGroup(groupId: String) {
        if (groupId.isBlank()) return
        val isNewGroup = _uiState.value.groupId != groupId
        if (isNewGroup) {
            lastWeatherQueryKey = ""
            autoClosedPollIds.clear()
            commentsObservationJob?.cancel()
            chatObservationJob?.cancel()
            chatLimitFlow.value = 50L
        }
        val uid = repository.currentUserId().orEmpty()
        _uiState.update {
            if (!isNewGroup && it.group != null) {
                it.copy(currentUserId = uid, errorMessage = null, successMessage = null)
            } else {
                GroupDetailUiState(
                    groupId = groupId,
                    currentUserId = uid,
                    isLoading = true,
                    isOnline = it.isOnline,
                    syncStatus = it.syncStatus
                )
            }
        }
        startObservingGroup(groupId)
    }

    fun refreshGroupData(groupId: String = _uiState.value.groupId) {
        if (groupId.isBlank()) return
        _uiState.update { it.copy(errorMessage = null) }
        startObservingGroup(groupId)
        refreshWeather(force = true)
    }

    private fun startObservingGroup(groupId: String) {
        groupObservationJob?.cancel()
        chatObservationJob?.cancel()
        groupObservationJob = viewModelScope.launch {
            val sharedGroupFlow = repository.observeGroup(groupId)
                .safeCatch("groups/$groupId", null, isSubcollection = false)
                .shareIn(this, SharingStarted.Eagerly, replay = 1)

            val hasAccessFlow = sharedGroupFlow
                .map { it != null }
                .distinctUntilChanged()

            // Observe chat messages independently so bumping chatLimit only restarts the chat query,
            // never the other 11 subcollection listeners.
            chatObservationJob?.cancel()
            chatObservationJob = viewModelScope.launch {
                combine(hasAccessFlow, chatLimitFlow) { hasAccess, limit -> hasAccess to limit }
                    .flatMapLatest { (hasAccess, limit) ->
                        if (!hasAccess) {
                            flowOf(emptyList<ChatMessage>() to limit)
                        } else {
                            repository.observeGroupChatMessages(groupId, limit)
                                .safeCatch("groups/$groupId/messages", emptyList())
                                .map { msgs -> msgs to limit }
                        }
                    }
                    .collect { (msgs, limit) ->
                        _uiState.update {
                            it.copy(
                                chatMessages = msgs,
                                chatLimit = limit.toInt(),
                                hasMoreChatMessages = msgs.size >= limit.toInt(),
                                isLoadingMoreChat = false
                            )
                        }
                    }
            }

            // Attach subcollection listeners only once parent group read access is confirmed.
            // Using distinctUntilChanged on (group != null) guarantees normal group field updates
            // (like totalExpenses) never restart the subcollection listeners.
            val subcollectionsFlow = hasAccessFlow
                .flatMapLatest { hasGroupAccess ->
                    if (!hasGroupAccess) {
                        flowOf(
                            Triple(
                                CoreSubcollectionSnapshot(emptyList(), emptyList(), emptyList()),
                                SecondaryGroupSnapshot(emptyList(), emptyList(), emptyList(), emptyList()),
                                EnhancedGroupSnapshot(null, emptyList(), emptyList(), emptyList())
                            )
                        )
                    } else {
                        val coreSubsFlow = combine(
                            repository.observeGroupMembers(groupId).safeCatch("groups/$groupId/members", emptyList()),
                            repository.observeGroupExpenses(groupId).safeCatch("groups/$groupId/expenses", emptyList()),
                            repository.observeGroupSettlements(groupId).safeCatch("groups/$groupId/settlements", emptyList())
                        ) { members, expenses, settlements ->
                            CoreSubcollectionSnapshot(members, expenses, settlements)
                        }

                        val secondaryFlow = combine(
                            repository.observeGroupItinerary(groupId).safeCatch("groups/$groupId/itinerary", emptyList()),
                            repository.observeGroupMovements(groupId).safeCatch("groups/$groupId/movements", emptyList()),
                            repository.observeGroupPolls(groupId).safeCatch("groups/$groupId/polls", emptyList()),
                            repository.observeGroupActivities(groupId).safeCatch("groups/$groupId/activities", emptyList())
                        ) { itinerary, movements, polls, activities ->
                            SecondaryGroupSnapshot(itinerary, movements, polls, activities)
                        }

                        val enhancedFlow = combine(
                            repository.observeGroupBudget(groupId).safeCatch("groups/$groupId/budgets/summary", null),
                            repository.observeGroupAnnouncements(groupId).safeCatch("groups/$groupId/announcements", emptyList()),
                            repository.observeGroupTasks(groupId).safeCatch("groups/$groupId/tasks", emptyList()),
                            repository.observeGroupEmergencyContacts(groupId).safeCatch("groups/$groupId/emergencyContacts", emptyList())
                        ) { budget, announcements, tasks, emergencyContacts ->
                            EnhancedGroupSnapshot(budget, announcements, tasks, emergencyContacts)
                        }

                        combine(coreSubsFlow, secondaryFlow, enhancedFlow) { coreSubs, sec, enh ->
                            Triple(coreSubs, sec, enh)
                        }
                    }
                }

            combine(sharedGroupFlow, subcollectionsFlow) { group, (coreSubs, sec, enh) ->
                Pair(
                    CoreGroupSnapshot(group, coreSubs.members, coreSubs.expenses, coreSubs.settlements),
                    Pair(sec, enh)
                )
            }.collect { (core, secEnh) ->
                val (sec, enh) = secEnh
                val balances = TravelFinanceCalculator.computeBalances(
                    members = core.members,
                    expenses = core.expenses,
                    settlements = core.settlements
                )
                val suggestions = TravelFinanceCalculator.computeSettlementSuggestions(
                    balances = balances,
                    settlements = core.settlements
                )
                val analytics = TravelFinanceCalculator.computeGroupAnalytics(
                    expenses = core.expenses,
                    settlements = core.settlements,
                    members = core.members
                )
                val budgetSummary = TravelFinanceCalculator.computeBudgetSummary(
                    budget = enh.budget,
                    members = core.members,
                    expenses = core.expenses
                )
                val itineraryDays = sec.itinerary
                    .groupBy { it.dayNumber }
                    .toSortedMap()
                    .map { (dayNum, items) ->
                        ItineraryDay(
                            dayNumber = dayNum,
                            title = "Day $dayNum",
                            items = items.sortedBy { it.order }
                        )
                    }
                val activeMovement = sec.movements.firstOrNull { it.isOngoing }
                val historyMovements = sec.movements.filterNot { it.isOngoing }

                _uiState.update { state ->
                    val updatedCommentsExp = state.activeCommentsExpense?.let { active ->
                        core.expenses.firstOrNull { it.id == active.id } ?: active
                    }
                    val updatedReceiptExp = state.activeReceiptExpense?.let { active ->
                        core.expenses.firstOrNull { it.id == active.id } ?: active
                    }
                    state.copy(
                        groupId = groupId,
                        isLoading = false,
                        group = core.group?.copy(
                            members = core.members,
                            memberCount = core.members.size.coerceAtLeast(core.group.memberCount)
                        ),
                        members = core.members,
                        expenses = core.expenses,
                        balances = balances,
                        settlementSuggestions = suggestions,
                        settlements = core.settlements,
                        itineraryDays = itineraryDays,
                        activeMovement = activeMovement,
                        movementHistory = historyMovements,
                        polls = sec.polls,
                        analytics = analytics,
                        activities = sec.activities,
                        tripBudget = enh.budget,
                        budgetSummary = budgetSummary,
                        announcements = enh.announcements,
                        tasks = enh.tasks,
                        emergencyContacts = enh.emergencyContacts,
                        activeCommentsExpense = updatedCommentsExp,
                        activeReceiptExpense = updatedReceiptExp
                    )
                }

                // Auto-close expired polls once cleanly in Firestore (with 5s buffer for device clock skew)
                val nowWithSkewBuffer = System.currentTimeMillis() - 5_000L
                sec.polls
                    .filter {
                        it.status.equals("open", ignoreCase = true) &&
                            it.closesAtMillis > 0L &&
                            nowWithSkewBuffer >= it.closesAtMillis &&
                            it.id !in autoClosedPollIds
                    }
                    .forEach { expired ->
                        autoClosedPollIds.add(expired.id)
                        viewModelScope.launch { repository.closePoll(groupId, expired.id) }
                    }

                // Trigger live weather fetch using ONLY the trip destination's saved coordinates.
                // Never guess or substitute an itinerary stop's coordinates.
                val group = core.group
                if (group != null) {
                    if (group.hasDestinationCoordinates) {
                        val weatherKey = "${group.destination}|${group.destinationLatitude},${group.destinationLongitude}"
                        if (weatherKey != lastWeatherQueryKey) {
                            lastWeatherQueryKey = weatherKey
                            fetchWeatherFor(
                                destinationName = group.destination.ifBlank { "Destination" },
                                lat = group.destinationLatitude,
                                lon = group.destinationLongitude
                            )
                        }
                    } else {
                        lastWeatherQueryKey = ""
                        _uiState.update { state ->
                            if (state.weatherState.needsDestinationSelection && state.weatherState.weather == null) {
                                state
                            } else {
                                state.copy(
                                    weatherState = WeatherUiState(
                                        isLoading = false,
                                        weather = null,
                                        errorMessage = null,
                                        needsDestinationSelection = true
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.safeCatch(
        path: String,
        fallback: T,
        isSubcollection: Boolean = true
    ): kotlinx.coroutines.flow.Flow<T> = catch { error ->
        val firestoreException = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (error is CancellationException && firestoreException == null) throw error
        val message = handleFirestoreError(firestoreException ?: error, OperationType.LIST, path)
        val suppressTransientBanner = isSubcollection &&
            firestoreException?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED &&
            _uiState.value.group == null
        _uiState.update { state ->
            if (suppressTransientBanner) {
                state.copy(isLoading = false)
            } else {
                state.copy(isLoading = false, errorMessage = message)
            }
        }
        emit(fallback)
    }

    private data class CoreSubcollectionSnapshot(
        val members: List<GroupMember>,
        val expenses: List<Expense>,
        val settlements: List<Settlement>
    )

    private data class CoreGroupSnapshot(
        val group: TravelGroup?,
        val members: List<GroupMember>,
        val expenses: List<Expense>,
        val settlements: List<Settlement>
    )

    private data class SecondaryGroupSnapshot(
        val itinerary: List<ItineraryItem>,
        val movements: List<MovementRecord>,
        val polls: List<Poll>,
        val activities: List<ActivityLog>
    )

    private data class EnhancedGroupSnapshot(
        val budget: TripBudget?,
        val announcements: List<GroupAnnouncement>,
        val tasks: List<GroupTask>,
        val emergencyContacts: List<EmergencyContact>
    )

    // --- Live Weather & Geocoding ---

    fun refreshWeather(force: Boolean = true) {
        val group = _uiState.value.group
        if (group == null || !group.hasDestinationCoordinates) {
            lastWeatherQueryKey = ""
            _uiState.update {
                it.copy(
                    weatherState = WeatherUiState(
                        isLoading = false,
                        weather = null,
                        errorMessage = null,
                        needsDestinationSelection = true
                    )
                )
            }
            return
        }
        if (force) {
            val destination = group.destination.trim().ifBlank { "Destination" }
            lastWeatherQueryKey = "$destination|${group.destinationLatitude},${group.destinationLongitude}"
            fetchWeatherFor(
                destinationName = destination,
                lat = group.destinationLatitude,
                lon = group.destinationLongitude
            )
        }
    }

    private fun fetchWeatherFor(destinationName: String, lat: Double?, lon: Double?) {
        if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            _uiState.update {
                it.copy(
                    weatherState = WeatherUiState(
                        isLoading = false,
                        weather = null,
                        errorMessage = null,
                        needsDestinationSelection = true
                    )
                )
            }
            return
        }
        if (!_uiState.value.isOnline) {
            _uiState.update {
                it.copy(
                    weatherState = it.weatherState.copy(
                        isLoading = false,
                        needsDestinationSelection = false,
                        errorMessage = if (it.weatherState.weather == null) "Offline — connect to the internet to fetch live weather." else null
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    weatherState = it.weatherState.copy(
                        isLoading = true,
                        errorMessage = null,
                        needsDestinationSelection = false
                    )
                )
            }
            weatherService.fetchDestinationWeather(destinationName, lat, lon)
                .onSuccess { weather ->
                    _uiState.update {
                        it.copy(
                            weatherState = WeatherUiState(
                                isLoading = false,
                                weather = weather,
                                errorMessage = null,
                                needsDestinationSelection = false
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            weatherState = it.weatherState.copy(
                                isLoading = false,
                                needsDestinationSelection = false,
                                errorMessage = err.message ?: "Weather currently unavailable."
                            )
                        )
                    }
                }
        }
    }

    fun searchPlaces(query: String, onResult: (Result<List<GeocodedLocation>>) -> Unit) {
        val group = _uiState.value.group
        viewModelScope.launch {
            val res = weatherService.searchPlaces(
                query = query,
                biasLatitude = group?.destinationLatitude,
                biasLongitude = group?.destinationLongitude
            )
            onResult(res)
        }
    }

    fun updateGroup(
        request: UpdateGroupRequest,
        onError: (String) -> Unit = {},
        onSuccess: () -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canCompleteTrip()) {
            val msg = "Only the group Admin can edit trip details."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        val effectiveStart = request.startDate ?: _uiState.value.group?.startDate.orEmpty()
        val effectiveEnd = request.endDate ?: _uiState.value.group?.endDate.orEmpty()
        if (Formatters.isEndDateBeforeStartDate(effectiveStart, effectiveEnd)) {
            val msg = "End date cannot be earlier than start date."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.updateGroup(groupId, request)
                .onSuccess {
                    lastWeatherQueryKey = ""
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Trip details updated.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Could not update trip details."
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = msg
                        )
                    }
                    onError(msg)
                }
        }
    }

    // --- Trip Completion (Trip History) ---

    fun setTripCompleted(completed: Boolean) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canCompleteTrip()) {
            _uiState.update { it.copy(errorMessage = "Only the group Admin can mark a trip as completed.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.setTripCompleted(groupId, completed)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = if (completed) "Trip archived to Trip History." else "Trip reopened as Active."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    // --- Trip Budget ---

    fun saveTripBudget(
        totalBudget: Double,
        memberLimits: Map<String, Double>,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageBudget()) {
            val msg = "Only the group Admin can configure trip budgets."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        if (totalBudget < 0.0) {
            val msg = "Trip budget must be 0 or greater."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.saveTripBudget(groupId, totalBudget, memberLimits)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage(
                                "Trip budget saved (${Formatters.formatCurrency(totalBudget)}).",
                                it.isOnline
                            )
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Could not save trip budget."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    // --- Member Roles & Auto-Approve Settings ---

    fun updateMemberRole(userId: String, newRole: GroupRole) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageRoles()) {
            _uiState.update { it.copy(errorMessage = "Only the group Admin can change member roles.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.updateMemberRole(groupId, userId, newRole)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, successMessage = "Role updated to ${newRole.displayLabel}.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun resetInviteCode() {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageRoles()) {
            _uiState.update { it.copy(errorMessage = "Only the group Admin can reset the invite code.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.resetInviteCode(groupId)
                .onSuccess { newCode ->
                    _uiState.update {
                        it.copy(isBusy = false, successMessage = "Invite code reset to $newCode.")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun removeMember(userId: String) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageRoles()) {
            _uiState.update { it.copy(errorMessage = "Only the group Admin can remove members.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.removeMember(groupId, userId)
                .onSuccess {
                    _uiState.update {
                        it.copy(isBusy = false, successMessage = "Member removed and invite code rotated.")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun leaveGroup(
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (_uiState.value.currentUserRole == GroupRole.ADMIN) {
            val msg = "Admins cannot leave the group. Transfer ownership first or delete the group."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.leaveGroup(groupId)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, successMessage = "You left the group.") }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Could not leave group."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun transferOwnership(
        newAdminUid: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageRoles()) {
            val msg = "Only the group Admin can transfer ownership."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.transferOwnership(groupId, newAdminUid)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, successMessage = "Ownership transferred.") }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Could not transfer ownership."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun deleteGroup(
        confirmName: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canCompleteTrip()) {
            val msg = "Only the group Admin can delete this group."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.deleteGroup(groupId, confirmName)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, successMessage = "Group deleted.") }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Could not delete group."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun toggleAutoApproveExpenses(enabled: Boolean) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canChangeAutoApprove()) {
            _uiState.update { it.copy(errorMessage = "Only the group Admin can change Auto-Approve Expenses.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.setAutoApproveExpenses(groupId, enabled)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = if (enabled) {
                                "Auto-Approve Expenses enabled."
                            } else {
                                "Expenses now require Admin/Co-admin approval."
                            }
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    // --- Expenses, Receipts & Comments ---

    fun addExpense(
        description: String,
        amount: Double,
        category: ExpenseCategory,
        paidById: String,
        splitBetweenIds: List<String>,
        splitType: SplitType = SplitType.EQUAL,
        splitInputs: Map<String, Double> = emptyMap(),
        receiptDraft: ReceiptAttachmentDraft? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (_uiState.value.isSubmittingExpense) return
        if (description.isBlank() || amount <= 0.0 || splitBetweenIds.isEmpty()) {
            val msg = "Provide a description, valid ₹ amount, and at least one member to split with."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        val splitCheck = TravelFinanceCalculator.computeSplitPaise(
            amountPaise = TravelFinanceCalculator.toPaise(amount),
            participants = splitBetweenIds,
            splitType = splitType,
            inputs = splitInputs
        )
        if (splitCheck.isFailure) {
            val msg = splitCheck.exceptionOrNull()?.message ?: "Invalid split configuration."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, isSubmittingExpense = true, errorMessage = null, successMessage = null) }
            repository.addExpense(
                groupId,
                CreateExpenseRequest(
                    description = description.trim(),
                    amount = amount,
                    category = category.apiValue,
                    paidById = paidById,
                    splitBetween = splitBetweenIds,
                    splitType = splitType,
                    splitInputs = splitInputs,
                    currency = Formatters.DEFAULT_CURRENCY_CODE,
                    receiptDraft = receiptDraft
                )
            ).onSuccess { exp ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isSubmittingExpense = false,
                        pendingReceiptDraft = null,
                        successMessage = FirestoreWriteHelper.successMessage(
                            "Expense submitted (${Formatters.formatCurrency(exp.amount)} • ${exp.parsedStatus.label}).",
                            it.isOnline
                        )
                    )
                }
                onSuccess()
            }.onFailure { err ->
                val msg = err.message ?: "Failed to submit expense."
                _uiState.update { it.copy(isBusy = false, isSubmittingExpense = false, errorMessage = msg) }
                onError(msg)
            }
        }
    }

    fun setPendingReceiptDraft(draft: ReceiptAttachmentDraft?) {
        _uiState.update { it.copy(pendingReceiptDraft = draft) }
    }

    fun clearPendingReceiptDraft() {
        _uiState.update { it.copy(pendingReceiptDraft = null) }
    }

    fun updateExpense(
        expenseId: String,
        description: String,
        amount: Double,
        category: ExpenseCategory,
        paidById: String,
        splitBetweenIds: List<String>,
        splitType: SplitType = SplitType.EQUAL,
        splitInputs: Map<String, Double> = emptyMap(),
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (_uiState.value.isSubmittingExpense) return
        if (description.isBlank() || amount <= 0.0 || splitBetweenIds.isEmpty()) {
            val msg = "Provide a description, valid ₹ amount, and at least one member to split with."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        val splitCheck = TravelFinanceCalculator.computeSplitPaise(
            amountPaise = TravelFinanceCalculator.toPaise(amount),
            participants = splitBetweenIds,
            splitType = splitType,
            inputs = splitInputs
        )
        if (splitCheck.isFailure) {
            val msg = splitCheck.exceptionOrNull()?.message ?: "Invalid split configuration."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, isSubmittingExpense = true, errorMessage = null, successMessage = null) }
            repository.updateExpense(
                groupId = groupId,
                expenseId = expenseId,
                request = CreateExpenseRequest(
                    description = description.trim(),
                    amount = amount,
                    category = category.apiValue,
                    paidById = paidById,
                    splitBetween = splitBetweenIds,
                    splitType = splitType,
                    splitInputs = splitInputs,
                    currency = Formatters.DEFAULT_CURRENCY_CODE
                )
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isSubmittingExpense = false,
                        successMessage = FirestoreWriteHelper.successMessage("Expense updated.", it.isOnline)
                    )
                }
                onSuccess()
            }.onFailure { err ->
                val msg = err.message ?: "Failed to update expense."
                _uiState.update { it.copy(isBusy = false, isSubmittingExpense = false, errorMessage = msg) }
                onError(msg)
            }
        }
    }

    fun deleteExpense(
        expense: Expense,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.deleteExpense(groupId, expense.id, expense.receiptId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeCommentsExpense = if (it.activeCommentsExpense?.id == expense.id) null else it.activeCommentsExpense,
                            activeReceiptExpense = if (it.activeReceiptExpense?.id == expense.id) null else it.activeReceiptExpense,
                            activeReceipt = if (it.activeReceiptExpense?.id == expense.id) null else it.activeReceipt,
                            successMessage = "Expense deleted."
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to delete expense."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun approveExpense(expenseId: String) {
        val state = _uiState.value
        val groupId = state.groupId
        if (!state.currentUserRole.canVerifyExpenses()) {
            _uiState.update { it.copy(errorMessage = "Only Admin or Co-admin can approve expenses.") }
            return
        }
        val currentUid = repository.currentUserId().orEmpty()
        val expense = state.expenses.firstOrNull { it.id == expenseId }
        val group = state.group
        if (expense != null && group != null && !group.canApproveExpense(expense, currentUid, state.currentUserRole)) {
            _uiState.update {
                it.copy(errorMessage = "Another leader must approve an expense you created or paid for.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.approveExpense(groupId, expenseId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Expense approved and balances updated.", it.isOnline)
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun rejectExpense(
        expenseId: String,
        reason: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canVerifyExpenses()) {
            val msg = "Only Admin or Co-admin can reject expenses."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.rejectExpense(groupId, expenseId, reason.ifBlank { "Rejected during review" })
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Expense rejected.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to reject expense."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun openReceiptPreview(expense: Expense) {
        val receiptId = expense.receiptId ?: return
        val groupId = _uiState.value.groupId
        _uiState.update {
            it.copy(activeReceiptExpense = expense, activeReceipt = null, isLoadingReceipt = true, errorMessage = null)
        }
        viewModelScope.launch {
            repository.fetchReceipt(groupId, receiptId)
                .onSuccess { receipt ->
                    _uiState.update { it.copy(activeReceipt = receipt, isLoadingReceipt = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingReceipt = false, errorMessage = err.message) }
                }
        }
    }

    fun dismissReceiptPreview() {
        _uiState.update { it.copy(activeReceipt = null, activeReceiptExpense = null, isLoadingReceipt = false) }
    }

    fun replaceExpenseReceipt(expense: Expense, draft: ReceiptAttachmentDraft) {
        val groupId = _uiState.value.groupId
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.replaceExpenseReceipt(groupId, expense.id, expense.receiptId, draft)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeReceipt = null,
                            activeReceiptExpense = null,
                            successMessage = "Receipt attached (${draft.fileName})."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun removeExpenseReceipt(expense: Expense) {
        val receiptId = expense.receiptId ?: return
        val groupId = _uiState.value.groupId
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.removeExpenseReceipt(groupId, expense.id, receiptId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeReceipt = null,
                            activeReceiptExpense = null,
                            successMessage = "Receipt removed."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun openExpenseComments(expense: Expense) {
        val groupId = _uiState.value.groupId
        commentsObservationJob?.cancel()
        _uiState.update { it.copy(activeCommentsExpense = expense, activeExpenseComments = emptyList()) }
        commentsObservationJob = viewModelScope.launch {
            repository.observeExpenseComments(groupId, expense.id)
                .safeCatch("groups/$groupId/expenses/${expense.id}/comments", emptyList())
                .collect { comments ->
                    _uiState.update { it.copy(activeExpenseComments = comments) }
                }
        }
    }

    fun closeExpenseComments() {
        commentsObservationJob?.cancel()
        _uiState.update { it.copy(activeCommentsExpense = null, activeExpenseComments = emptyList()) }
    }

    fun addExpenseComment(
        expenseId: String,
        text: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (text.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repository.addExpenseComment(groupId, expenseId, text)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false) }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Could not post comment."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun updateExpenseComment(expenseId: String, commentId: String, text: String) {
        val groupId = _uiState.value.groupId
        if (text.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repository.updateExpenseComment(groupId, expenseId, commentId, text)
                .onSuccess { _uiState.update { it.copy(isBusy = false, successMessage = "Comment updated.") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = err.message) } }
        }
    }

    fun deleteExpenseComment(expenseId: String, commentId: String) {
        val groupId = _uiState.value.groupId
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repository.deleteExpenseComment(groupId, expenseId, commentId)
                .onSuccess { _uiState.update { it.copy(isBusy = false, successMessage = "Comment deleted.") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = err.message) } }
        }
    }

    // --- Settlements ---

    fun createSettlement(
        fromUserId: String,
        toUserId: String,
        amount: Double,
        note: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (fromUserId == toUserId || amount <= 0.0) {
            val msg = "Select two different members and enter a valid ₹ settlement amount."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.createSettlement(
                groupId,
                CreateSettlementRequest(fromUserId, toUserId, amount, note.trim())
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        successMessage = FirestoreWriteHelper.successMessage(
                            "Settlement recorded and awaiting confirmation.",
                            it.isOnline
                        )
                    )
                }
                onSuccess()
            }.onFailure { err ->
                val msg = err.message ?: "Failed to record settlement."
                _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                onError(msg)
            }
        }
    }

    fun confirmSettlement(settlementId: String) {
        val groupId = _uiState.value.groupId
        val existing = _uiState.value.settlements.firstOrNull { it.id == settlementId }
        if (existing?.isCompleted == true || settlementId in _uiState.value.confirmingSettlementIds) {
            return
        }
        val currentUid = repository.currentUserId().orEmpty()
        if (existing != null && existing.toUserId.isNotBlank() && existing.toUserId != currentUid) {
            _uiState.update {
                it.copy(errorMessage = "Only the payment recipient can confirm this settlement.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    confirmingSettlementIds = it.confirmingSettlementIds + settlementId,
                    errorMessage = null,
                    successMessage = null
                )
            }
            repository.confirmSettlement(groupId, settlementId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            confirmingSettlementIds = it.confirmingSettlementIds - settlementId,
                            successMessage = "Settlement confirmed and balances updated."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            confirmingSettlementIds = it.confirmingSettlementIds - settlementId,
                            errorMessage = err.message
                        )
                    }
                }
        }
    }

    fun cancelSettlement(settlementId: String) {
        val groupId = _uiState.value.groupId
        val existing = _uiState.value.settlements.firstOrNull { it.id == settlementId } ?: return
        if (existing.isCompleted) {
            _uiState.update { it.copy(errorMessage = "Only pending settlements can be canceled.") }
            return
        }
        val currentUid = repository.currentUserId().orEmpty()
        if (existing.createdByUid != currentUid) {
            _uiState.update { it.copy(errorMessage = "Only the member who recorded this settlement can cancel it.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.cancelSettlement(groupId, settlementId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = "Pending settlement canceled."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    // --- Smart Itinerary & Map Coordinates ---

    fun addItineraryItem(
        dayNumber: Int,
        title: String,
        description: String,
        location: String,
        startTime: String,
        durationMinutes: Int,
        type: ItineraryItemType,
        latitude: Double? = null,
        longitude: Double? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageItineraryAndMovement()) {
            val msg = "Only Admin or Co-admin can modify the itinerary."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        if (title.isBlank()) {
            val msg = "Enter a title for the stop or meal."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.addItineraryItem(
                groupId,
                CreateItineraryItemRequest(
                    dayNumber = dayNumber,
                    title = title.trim(),
                    description = description.trim(),
                    location = location.trim(),
                    startTime = startTime.trim(),
                    durationMinutes = durationMinutes.coerceAtLeast(5),
                    type = type.apiValue,
                    latitude = latitude,
                    longitude = longitude
                )
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        successMessage = FirestoreWriteHelper.successMessage("${type.label} added to Day $dayNumber.", it.isOnline)
                    )
                }
                onSuccess()
            }.onFailure { err ->
                val msg = err.message ?: "Failed to add itinerary item."
                _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                onError(msg)
            }
        }
    }

    fun updateItineraryItem(
        itemId: String,
        request: UpdateItineraryItemRequest,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageItineraryAndMovement()) {
            val msg = "Only Admin or Co-admin can update itinerary entries."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.updateItineraryItem(groupId, itemId, request)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Itinerary updated.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to update itinerary item."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun updateItineraryStatus(item: ItineraryItem, newStatus: ItineraryItemStatus) {
        updateItineraryItem(item.id, UpdateItineraryItemRequest(status = newStatus.apiValue))
    }

    fun moveItineraryItem(dayNumber: Int, itemIndex: Int, direction: Int) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageItineraryAndMovement()) return
        val day = _uiState.value.itineraryDays.firstOrNull { it.dayNumber == dayNumber } ?: return
        val targetIndex = itemIndex + direction
        if (targetIndex !in day.items.indices) return

        val reordered = day.items.toMutableList()
        val moved = reordered.removeAt(itemIndex)
        reordered.add(targetIndex, moved)

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repository.reorderItinerary(groupId, dayNumber, reordered.map { it.id })
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, successMessage = "Itinerary order updated.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun deleteItineraryItem(itemId: String) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageItineraryAndMovement()) {
            _uiState.update { it.copy(errorMessage = "Only Admin or Co-admin can delete itinerary stops.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.deleteItineraryItem(groupId, itemId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Itinerary stop deleted.", it.isOnline)
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Could not delete stop.") }
                }
        }
    }

    fun moveItineraryItemToDay(
        item: ItineraryItem,
        targetDay: Int,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageItineraryAndMovement()) {
            val msg = "Only Admin or Co-admin can move itinerary stops."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        val safeDay = targetDay.coerceIn(1, 60)
        if (safeDay == item.dayNumber) {
            onSuccess()
            return
        }
        val targetOrder = _uiState.value.itineraryDays
            .firstOrNull { it.dayNumber == safeDay }
            ?.items?.size ?: 0
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.updateItineraryItem(
                groupId,
                item.id,
                UpdateItineraryItemRequest(dayNumber = safeDay, order = targetOrder)
            )
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Moved \"${item.title}\" to Day $safeDay.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Could not move itinerary stop."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    // --- Group Announcements ---

    fun createAnnouncement(
        title: String,
        description: String,
        priority: AnnouncementPriority,
        pinned: Boolean,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageAnnouncements()) {
            val msg = "Only Admin or Co-admin can post announcements."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        if (title.isBlank() || description.isBlank()) {
            val msg = "Enter a title and message for the announcement."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.createAnnouncement(groupId, title, description, priority, pinned)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Announcement posted.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to post announcement."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun updateAnnouncement(
        id: String,
        title: String,
        description: String,
        priority: AnnouncementPriority,
        pinned: Boolean,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageAnnouncements()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.updateAnnouncement(groupId, id, title, description, priority, pinned)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Announcement updated.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to update announcement."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun deleteAnnouncement(id: String) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageAnnouncements()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.deleteAnnouncement(groupId, id)
                .onSuccess { _uiState.update { it.copy(isBusy = false, successMessage = "Announcement deleted.") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = err.message) } }
        }
    }

    fun markAnnouncementRead(id: String) {
        val groupId = _uiState.value.groupId
        viewModelScope.launch {
            repository.markAnnouncementRead(groupId, id)
        }
    }

    // --- Task Assignments ---

    fun createTask(
        title: String,
        description: String,
        assignedToUid: String,
        assignedToName: String,
        dueDate: String,
        priority: TaskPriority,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageTasks()) {
            val msg = "Only Admin or Co-admin can create tasks."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        if (title.isBlank() || assignedToUid.isBlank()) {
            val msg = "Provide a task title and assign a group member."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.createTask(groupId, title, description, assignedToUid, assignedToName, dueDate, priority)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Task assigned to $assignedToName.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to create task."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun updateTask(
        taskId: String,
        title: String,
        description: String,
        assignedToUid: String,
        assignedToName: String,
        dueDate: String,
        priority: TaskPriority,
        status: TaskStatus,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageTasks()) {
            val msg = "Only Admin or Co-admin can edit tasks."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        if (title.isBlank() || assignedToUid.isBlank()) {
            val msg = "Provide a task title and assign a group member."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.updateTask(groupId, taskId, title, description, assignedToUid, assignedToName, dueDate, priority, status)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Task updated.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to update task."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun updateTaskStatus(taskId: String, status: TaskStatus) {
        val groupId = _uiState.value.groupId
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.updateTaskStatus(groupId, taskId, status)
                .onSuccess { _uiState.update { it.copy(isBusy = false, successMessage = "Task marked ${status.label}.") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = err.message) } }
        }
    }

    fun deleteTask(taskId: String) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageTasks()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.deleteTask(groupId, taskId)
                .onSuccess { _uiState.update { it.copy(isBusy = false, successMessage = "Task deleted.") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = err.message) } }
        }
    }

    // --- Emergency Contacts ---

    fun addEmergencyContact(
        name: String,
        relationship: String,
        phoneNumber: String,
        description: String,
        isPrimary: Boolean,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageEmergencyContacts()) {
            val msg = "Only the group Admin can manage emergency contacts."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        if (name.isBlank() || phoneNumber.isBlank()) {
            val msg = "Enter contact name and phone number."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.addEmergencyContact(groupId, name, relationship, phoneNumber, description, isPrimary)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Emergency contact added.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to add contact."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun updateEmergencyContact(
        contactId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        description: String,
        isPrimary: Boolean,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageEmergencyContacts()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.updateEmergencyContact(groupId, contactId, name, relationship, phoneNumber, description, isPrimary)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Emergency contact updated.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to update contact."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun deleteEmergencyContact(contactId: String) {
        val groupId = _uiState.value.groupId
        if (!_uiState.value.currentUserRole.canManageEmergencyContacts()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.deleteEmergencyContact(groupId, contactId)
                .onSuccess { _uiState.update { it.copy(isBusy = false, successMessage = "Emergency contact removed.") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = err.message) } }
        }
    }

    // --- Movement Tracking ---

    fun startMovement(request: StartMovementRequest) {
        val state = _uiState.value
        val groupId = state.groupId
        if (!state.currentUserRole.canManageItineraryAndMovement()) {
            _uiState.update { it.copy(errorMessage = "Only Admin or Co-admin can start a movement.") }
            return
        }
        if (state.activeMovement?.isOngoing == true) {
            _uiState.update { it.copy(errorMessage = "End the current ongoing movement before starting a new one.") }
            return
        }
        if (request.origin.isBlank() || request.destination.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Select both a starting location and destination from the itinerary.") }
            return
        }
        val sameId = !request.originItineraryItemId.isNullOrBlank() &&
            request.originItineraryItemId == request.destinationItineraryItemId
        if (sameId || request.origin.trim().equals(request.destination.trim(), ignoreCase = true)) {
            _uiState.update { it.copy(errorMessage = "Starting location and destination cannot be the same.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.startMovement(groupId, request)
                .onSuccess { mv ->
                    val dayNote = mv.itineraryDay?.let { " (Day $it)" }.orEmpty()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = "Movement started toward ${mv.destination}$dayNote."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun endMovement(movementId: String, markDestinationCompleted: Boolean = false) {
        val state = _uiState.value
        val groupId = state.groupId
        if (!state.currentUserRole.canManageItineraryAndMovement()) {
            _uiState.update { it.copy(errorMessage = "Only Admin or Co-admin can end a movement.") }
            return
        }
        val targetMovement = state.activeMovement?.takeIf { it.id == movementId }
            ?: state.movementHistory.firstOrNull { it.id == movementId }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.endMovement(groupId, movementId)
                .onSuccess {
                    if (markDestinationCompleted && targetMovement != null) {
                        val resolved = MovementItineraryPlanner.resolveMovementDestination(
                            movement = targetMovement,
                            days = _uiState.value.itineraryDays
                        )
                        // Only mark as completed if the user explicitly opted in AND the item still exists in PLANNED state
                        if (resolved.state == LinkedItineraryState.PLANNED && resolved.liveItem != null) {
                            repository.updateItineraryItem(
                                groupId = groupId,
                                itemId = resolved.liveItem.id,
                                request = UpdateItineraryItemRequest(status = ItineraryItemStatus.COMPLETED.apiValue)
                            ).onSuccess {
                                _uiState.update {
                                    it.copy(
                                        isBusy = false,
                                        successMessage = "Movement completed and \"${resolved.displayName}\" marked as Completed."
                                    )
                                }
                            }.onFailure { itineraryErr ->
                                _uiState.update {
                                    it.copy(
                                        isBusy = false,
                                        successMessage = "Movement marked as completed.",
                                        errorMessage = "Could not update itinerary status: ${itineraryErr.message}"
                                    )
                                }
                            }
                            return@onSuccess
                        }
                    }
                    _uiState.update {
                        it.copy(isBusy = false, successMessage = "Movement marked as completed.")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.message) }
                }
        }
    }

    // --- Group Chat ---

    fun startChatPolling() = Unit
    fun stopChatPolling() = Unit

    fun loadMoreChatMessages() {
        val current = _uiState.value
        if (current.isLoadingMoreChat || !current.hasMoreChatMessages) return
        val nextLimit = (chatLimitFlow.value + 50L).coerceAtMost(1000L)
        if (nextLimit <= chatLimitFlow.value) return
        _uiState.update { it.copy(isLoadingMoreChat = true) }
        chatLimitFlow.value = nextLimit
    }

    fun sendChatMessage(content: String) {
        val groupId = _uiState.value.groupId
        if (content.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repository.sendChatMessage(groupId, content)
                .onSuccess { _uiState.update { it.copy(isBusy = false) } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = err.message) } }
        }
    }

    // --- Voting / Polls ---

    fun createPoll(
        question: String,
        options: List<String>,
        allowMultiple: Boolean,
        closesAtMillis: Long = 0L,
        resultsVisibility: PollResultsVisibility = PollResultsVisibility.ALWAYS,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val groupId = _uiState.value.groupId
        val cleanedOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
        if (question.isBlank() || cleanedOptions.size < 2) {
            val msg = "Enter a poll question and at least 2 options."
            _uiState.update { it.copy(errorMessage = msg) }
            onError(msg)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, successMessage = null) }
            repository.createPoll(groupId, question, cleanedOptions, allowMultiple, closesAtMillis, resultsVisibility)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            successMessage = FirestoreWriteHelper.successMessage("Poll created.", it.isOnline)
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to create poll."
                    _uiState.update { it.copy(isBusy = false, errorMessage = msg) }
                    onError(msg)
                }
        }
    }

    fun castVote(poll: Poll, optionId: String) {
        val groupId = _uiState.value.groupId
        if (!poll.isOpen) {
            _uiState.update { it.copy(errorMessage = "This poll is already closed.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repository.castVote(groupId, poll.id, optionId)
                .onSuccess { _uiState.update { it.copy(isBusy = false, successMessage = "Vote recorded.") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = err.message) } }
        }
    }

    fun closePoll(pollId: String) {
        val groupId = _uiState.value.groupId
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            repository.closePoll(groupId, pollId)
                .onSuccess { _uiState.update { it.copy(isBusy = false, successMessage = "Poll closed.") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = err.message) } }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        groupObservationJob?.cancel()
        chatObservationJob?.cancel()
        commentsObservationJob?.cancel()
    }
}
