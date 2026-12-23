package com.example

import com.example.data.firebase.TravelDataRepository
import com.example.data.models.ActivityLog
import com.example.data.models.AnnouncementPriority
import com.example.data.models.AppNotification
import com.example.data.models.BudgetAlertLevel
import com.example.data.models.ChatMessage
import com.example.data.models.CreateExpenseRequest
import com.example.data.models.CreateGroupRequest
import com.example.data.models.CreateItineraryItemRequest
import com.example.data.models.CreateSettlementRequest
import com.example.data.models.DailyForecast
import com.example.data.models.EmergencyContact
import com.example.data.models.Expense
import com.example.data.models.ExpenseCategory
import com.example.data.models.ExpenseComment
import com.example.data.models.ExpenseReceipt
import com.example.data.models.ExpenseStatus
import com.example.data.models.GroupAnnouncement
import com.example.data.models.GroupMember
import com.example.data.models.GroupRole
import com.example.data.models.GroupTask
import com.example.data.models.ItineraryItem
import com.example.data.models.ItineraryItemType
import com.example.data.models.MovementRecord
import com.example.data.models.Poll
import com.example.data.models.PollOption
import com.example.data.models.PollResultsVisibility
import com.example.data.models.ReceiptAttachmentDraft
import com.example.data.models.Settlement
import com.example.data.models.StartMovementRequest
import com.example.data.models.SyncStatusMetadata
import com.example.data.models.TaskPriority
import com.example.data.models.TaskStatus
import com.example.data.models.TravelGroup
import com.example.data.models.TripBudget
import com.example.data.models.UpdateItineraryItemRequest
import com.example.data.models.UserProfile
import com.example.data.remote.WeatherService
import com.example.utils.Formatters
import com.example.utils.ReceiptFileHelper
import com.example.utils.TravelFinanceCalculator
import com.example.utils.ValidationUtils
import com.example.viewmodel.GroupDetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TravelPlannerUnitTests {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setupDispatcher() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDownDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun inrCurrencyFormatter_appliesExactIndianNumberingAndCompactFormats() {
        assertEquals("INR", Formatters.DEFAULT_CURRENCY_CODE)
        assertEquals("₹500", Formatters.formatCurrency(500.0))
        assertEquals("₹1,500", Formatters.formatCurrency(1500.0))
        assertEquals("₹12,500", Formatters.formatCurrency(12500.0))
        assertEquals("₹1,25,000", Formatters.formatCurrency(125000.0))
        assertEquals("₹10,00,000", Formatters.formatCurrency(1000000.0))
        assertEquals("₹1,250.50", Formatters.formatCurrency(1250.5))
        assertEquals("-₹500", Formatters.formatCurrency(-500.0))
        assertEquals("₹1.25L", Formatters.formatCompactCurrency(125000.0))
        assertEquals("₹1.00Cr", Formatters.formatCompactCurrency(10000000.0))
    }

    @Test
    fun validationUtils_validatesEmailsPasswordsAndAmounts() {
        assertTrue(ValidationUtils.isValidEmail("traveler@example.com"))
        assertFalse(ValidationUtils.isValidEmail("not-an-email"))
        assertTrue(ValidationUtils.isValidPassword("secret123"))
        assertFalse(ValidationUtils.isValidPassword("123"))
        assertTrue(ValidationUtils.isValidAmount("42.50"))
        assertFalse(ValidationUtils.isValidAmount("0"))
        assertFalse(ValidationUtils.isValidAmount("-5"))
    }

    @Test
    fun groupRoles_enforceCompletePermissionMatrix() {
        assertTrue(GroupRole.ADMIN.canManageItineraryAndMovement())
        assertTrue(GroupRole.ADMIN.canVerifyExpenses())
        assertTrue(GroupRole.ADMIN.canManageRoles())
        assertTrue(GroupRole.ADMIN.canChangeAutoApprove())
        assertTrue(GroupRole.ADMIN.canManageBudget())
        assertTrue(GroupRole.ADMIN.canManageMapLocations())
        assertTrue(GroupRole.ADMIN.canManageAnnouncements())
        assertTrue(GroupRole.ADMIN.canManageTasks())
        assertTrue(GroupRole.ADMIN.canManageEmergencyContacts())
        assertTrue(GroupRole.ADMIN.canCompleteTrip())

        assertTrue(GroupRole.CO_ADMIN.canManageItineraryAndMovement())
        assertTrue(GroupRole.CO_ADMIN.canVerifyExpenses())
        assertTrue(GroupRole.CO_ADMIN.canManageMapLocations())
        assertTrue(GroupRole.CO_ADMIN.canManageAnnouncements())
        assertTrue(GroupRole.CO_ADMIN.canManageTasks())
        assertFalse(GroupRole.CO_ADMIN.canManageRoles())
        assertFalse(GroupRole.CO_ADMIN.canChangeAutoApprove())
        assertFalse(GroupRole.CO_ADMIN.canManageBudget())
        assertFalse(GroupRole.CO_ADMIN.canManageEmergencyContacts())
        assertFalse(GroupRole.CO_ADMIN.canCompleteTrip())

        assertFalse(GroupRole.MEMBER.canManageItineraryAndMovement())
        assertFalse(GroupRole.MEMBER.canVerifyExpenses())
        assertFalse(GroupRole.MEMBER.canManageRoles())
        assertFalse(GroupRole.MEMBER.canChangeAutoApprove())
        assertFalse(GroupRole.MEMBER.canManageBudget())
        assertFalse(GroupRole.MEMBER.canManageMapLocations())
        assertFalse(GroupRole.MEMBER.canManageAnnouncements())
        assertFalse(GroupRole.MEMBER.canManageTasks())
        assertFalse(GroupRole.MEMBER.canManageEmergencyContacts())
        assertFalse(GroupRole.MEMBER.canCompleteTrip())
    }

    @Test
    fun domainModels_parseFlexibleMealsExpenseStatusesAndTripCompletion() {
        assertTrue(ItineraryItemType.fromApi("breakfast").isMeal())
        assertTrue(ItineraryItemType.fromApi("tiffin").isMeal())
        assertTrue(ItineraryItemType.fromApi("lunch").isMeal())
        assertTrue(ItineraryItemType.fromApi("dinner").isMeal())
        assertFalse(ItineraryItemType.fromApi("place").isMeal())

        assertEquals(ExpenseStatus.APPROVED, ExpenseStatus.fromApi("approved"))
        assertEquals(ExpenseStatus.REJECTED, ExpenseStatus.fromApi("REJECTED"))
        assertEquals(ExpenseStatus.PENDING, ExpenseStatus.fromApi("pending"))
        assertEquals(ExpenseCategory.TRANSPORTATION, ExpenseCategory.fromApi("Transportation"))

        val explicitCompleted = TravelGroup(id = "g1", status = "completed", endDate = "2099-12-31")
        assertTrue(explicitCompleted.isCompleted)

        val pastDateCompleted = TravelGroup(id = "g2", status = "active", endDate = "2020-01-01")
        assertTrue(pastDateCompleted.isCompleted)

        val reopenedOverride = TravelGroup(id = "g3", status = "active_override", endDate = "2020-01-01")
        assertFalse(reopenedOverride.isCompleted)

        val futureActive = TravelGroup(id = "g4", status = "active", endDate = "2099-12-31")
        assertFalse(futureActive.isCompleted)
    }

    @Test
    fun financeCalculator_computesPaiseExactBalancesSettlementsAndAnalytics() {
        val members = listOf(
            GroupMember(userId = "u1", name = "Aarav", role = "admin"),
            GroupMember(userId = "u2", name = "Diya", role = "member"),
            GroupMember(userId = "u3", name = "Kabir", role = "member")
        )
        val expenses = listOf(
            Expense(
                id = "e1",
                description = "Resort Stay",
                amount = 100.0,
                category = "Accommodation",
                paidById = "u1",
                paidByName = "Aarav",
                splitBetween = listOf("u1", "u2", "u3"),
                status = "approved"
            ),
            Expense(
                id = "e2",
                description = "Pending Dinner",
                amount = 3000.0,
                category = "Food",
                paidById = "u2",
                paidByName = "Diya",
                splitBetween = listOf("u1", "u2", "u3"),
                status = "pending"
            ),
            Expense(
                id = "e3",
                description = "Rejected Cab",
                amount = 1200.0,
                category = "Transportation",
                paidById = "u3",
                paidByName = "Kabir",
                splitBetween = listOf("u1", "u2", "u3"),
                status = "rejected"
            )
        )
        val balances = TravelFinanceCalculator.computeBalances(members, expenses, emptyList())
        // Sum of net balances across all members must be exactly 0.00 (no floating-point drift on 100/3)
        val totalNetPaise = balances.sumOf { TravelFinanceCalculator.toPaise(it.netBalance) }
        assertEquals(0L, totalNetPaise)

        val aarav = balances.first { it.userId == "u1" }
        assertEquals(100.0, aarav.totalPaid, 0.001)
        assertEquals(66.66, aarav.netBalance, 0.01)

        val suggestions = TravelFinanceCalculator.computeSettlementSuggestions(balances)
        assertEquals(2, suggestions.size)
        assertTrue(suggestions.all { it.toUserId == "u1" })

        val analytics = TravelFinanceCalculator.computeGroupAnalytics(expenses, emptyList(), members)
        assertEquals(100.0, analytics.totalExpenditure, 0.001)
        assertEquals(1, analytics.approvedCount)
        assertEquals(1, analytics.pendingCount)
        assertEquals("Accommodation", analytics.categoryBreakdown.first().category)
    }

    @Test
    fun budgetSummary_usesApprovedExpensesOnlyAndDeduplicatesThresholds() {
        val members = listOf(
            GroupMember(userId = "u1", name = "Aarav", role = "admin"),
            GroupMember(userId = "u2", name = "Diya", role = "member")
        )
        val budget = TripBudget(
            groupId = "g1",
            totalBudget = 10000.0,
            currency = "INR",
            memberLimits = mapOf("u1" to 4000.0, "u2" to 6000.0),
            notifiedThresholds = listOf("75")
        )
        val expenses = listOf(
            Expense(
                id = "e1",
                description = "Approved Villa",
                amount = 9200.0,
                paidById = "u1",
                splitBetween = listOf("u1", "u2"),
                status = "approved"
            ),
            Expense(
                id = "e2",
                description = "Pending Cruise",
                amount = 5000.0,
                paidById = "u2",
                splitBetween = listOf("u1", "u2"),
                status = "pending"
            )
        )

        val summary = TravelFinanceCalculator.computeBudgetSummary(budget, members, expenses)
        assertEquals(10000.0, summary.totalBudget, 0.001)
        assertEquals(9200.0, summary.totalApprovedSpent, 0.001)
        assertEquals(800.0, summary.remainingBudget, 0.001)
        assertEquals(92.0, summary.utilizationPercent, 0.01)
        assertEquals(BudgetAlertLevel.CRITICAL_90, summary.alertLevel)

        // Aarav's share is ₹4,600 against ₹4,000 limit -> EXCEEDED; Diya's share is ₹4,600 against ₹6,000 -> WARNING_75
        val aaravBudget = summary.memberStatuses.first { it.userId == "u1" }
        val diyaBudget = summary.memberStatuses.first { it.userId == "u2" }
        assertEquals(BudgetAlertLevel.EXCEEDED, aaravBudget.alertLevel)
        assertEquals(-600.0, aaravBudget.remaining, 0.001)
        assertEquals(BudgetAlertLevel.WARNING_75, diyaBudget.alertLevel)

        // Threshold "75" was already notified, so only "90" should newly fire
        val newlyCrossed = TravelFinanceCalculator.newlyCrossedThresholds(
            utilizationPercent = summary.utilizationPercent,
            alreadyNotified = budget.notifiedThresholds
        )
        assertEquals(listOf("90"), newlyCrossed)
    }

    @Test
    fun receiptFileHelper_validatesSupportedTypesAndSizeLimit() {
        assertNull(ReceiptFileHelper.validateFileMetadata("bill.jpg", "image/jpeg", 250_000L))
        assertNull(ReceiptFileHelper.validateFileMetadata("hotel.png", "image/png", 1_000_000L))
        assertNull(ReceiptFileHelper.validateFileMetadata("flight.pdf", "application/pdf", 500_000L))

        assertNotNull(ReceiptFileHelper.validateFileMetadata("empty.jpg", "image/jpeg", 0L))
        assertNotNull(ReceiptFileHelper.validateFileMetadata("huge.jpg", "image/jpeg", 6L * 1024L * 1024L))
        assertNotNull(ReceiptFileHelper.validateFileMetadata("script.exe", "application/octet-stream", 1024L))
        assertNotNull(ReceiptFileHelper.validateFileMetadata("notes.txt", "text/plain", 1024L))
    }

    @Test
    fun haversineAndTravelDuration_estimatesRealisticDistances() {
        // Mumbai (19.0760, 72.8777) to Pune (18.5204, 73.8567) ~ 118–122 km straight line
        val distanceKm = TravelFinanceCalculator.haversineDistanceKm(19.0760, 72.8777, 18.5204, 73.8567)
        assertTrue("Expected ~120 km, got $distanceKm", distanceKm in 115.0..125.0)
        val minutes = TravelFinanceCalculator.estimateTravelMinutes(distanceKm)
        assertTrue("Expected ~150-180 mins, got $minutes", minutes in 140..200)
    }

    @Test
    fun pollModel_enforcesExpirationAndResultVisibilityRules() {
        val now = 1_750_000_000_000L

        val afterVotePoll = Poll(
            id = "p1",
            status = "open",
            closesAtMillis = now + 3_600_000L,
            resultsVisibility = PollResultsVisibility.AFTER_VOTE.apiValue,
            userHasVoted = false
        )
        assertTrue(afterVotePoll.isEffectivelyOpen(now))
        assertFalse(afterVotePoll.canViewResults(now))
        assertTrue(afterVotePoll.copy(userHasVoted = true).canViewResults(now))

        val afterClosePoll = Poll(
            id = "p2",
            status = "open",
            closesAtMillis = now + 60_000L,
            resultsVisibility = PollResultsVisibility.AFTER_CLOSE.apiValue,
            userHasVoted = true
        )
        assertFalse(afterClosePoll.canViewResults(now))

        // After closing time passes, poll auto-closes and results become visible
        val afterExpiry = now + 120_000L
        assertTrue(afterClosePoll.isExpired(afterExpiry))
        assertFalse(afterClosePoll.isEffectivelyOpen(afterExpiry))
        assertTrue(afterClosePoll.canViewResults(afterExpiry))
    }

    @Test
    fun weatherService_mapsWmoCodesAndBuildsSevereWeatherWarnings() {
        assertEquals("Clear Sky", WeatherService.wmoCodeLabel(0))
        assertEquals("Thunderstorm", WeatherService.wmoCodeLabel(95))
        assertEquals("Heavy Rain", WeatherService.wmoCodeLabel(65))

        val stormWarning = WeatherService.buildWeatherWarning(95, 29.0, 90, 20.0, emptyList())
        assertTrue(stormWarning?.contains("Thunderstorm") == true)

        val heatWarning = WeatherService.buildWeatherWarning(0, 42.0, 5, 10.0, emptyList())
        assertTrue(heatWarning?.contains("heat", ignoreCase = true) == true)

        val upcomingWarning = WeatherService.buildWeatherWarning(
            wmoCode = 1,
            tempC = 26.0,
            rainProb = 10,
            windKmh = 10.0,
            forecasts = listOf(DailyForecast(date = "2026-07-01", wmoCode = 96))
        )
        assertTrue(upcomingWarning?.contains("thunderstorm", ignoreCase = true) == true)

        assertNull(WeatherService.buildWeatherWarning(0, 25.0, 10, 8.0, emptyList()))
    }

    @Test
    fun formatters_formatDurationAndInitials() {
        assertEquals("1h 30m", Formatters.formatDurationMinutes(90))
        assertEquals("45m", Formatters.formatDurationMinutes(45))
        assertEquals("Flexible", Formatters.formatDurationMinutes(0))
        assertEquals("AR", Formatters.initials("Alex Rivera"))
    }

    @Test
    fun groupDetailViewModel_blocksNonAdminFromAutoApproveBudgetAndSingleOngoingMovement() = runTest {
        val repo = FakeTravelRepository(
            group = TravelGroup(id = "g1", name = "Manali", currentUserRole = "co-admin"),
            movements = listOf(MovementRecord(id = "m1", origin = "Delhi", destination = "Manali", status = "ongoing"))
        )
        val vm = GroupDetailViewModel(repo)
        vm.loadGroup("g1")
        advanceUntilIdle()

        // Co-admin cannot change Auto-Approve Expenses
        vm.toggleAutoApproveExpenses(true)
        assertTrue(vm.uiState.value.errorMessage?.contains("Admin") == true)

        // Co-admin cannot save trip budget
        vm.clearFeedback()
        vm.saveTripBudget(50000.0, emptyMap())
        assertTrue(vm.uiState.value.errorMessage?.contains("Admin") == true)

        // Cannot start second movement while one is ongoing
        vm.clearFeedback()
        vm.startMovement(StartMovementRequest(origin = "Manali", destination = "Solang Valley"))
        assertTrue(vm.uiState.value.errorMessage?.contains("ongoing") == true)
    }

    @Test
    fun groupDetailViewModel_endMovementOnlyMarksPlannedItineraryWhenConfirmed() = runTest {
        val updatedItems = mutableListOf<Pair<String, String?>>()
        val plannedStop = ItineraryItem(
            id = "it_charminar",
            dayNumber = 1,
            title = "Charminar",
            status = "planned",
            order = 1
        )
        val skippedStop = ItineraryItem(
            id = "it_lunch",
            dayNumber = 1,
            title = "Lunch",
            status = "skipped",
            order = 2
        )
        val ongoingToPlanned = MovementRecord(
            id = "mv_planned",
            origin = "Hotel",
            destination = "Charminar",
            status = "ongoing",
            destinationItineraryItemId = "it_charminar",
            itineraryDay = 1
        )
        val ongoingToSkipped = MovementRecord(
            id = "mv_skipped",
            origin = "Hotel",
            destination = "Lunch",
            status = "ongoing",
            destinationItineraryItemId = "it_lunch",
            itineraryDay = 1
        )

        val repo = FakeTravelRepository(
            group = TravelGroup(id = "g1", name = "Hyderabad", currentUserRole = "admin"),
            itineraryItems = listOf(plannedStop, skippedStop),
            movements = listOf(ongoingToPlanned, ongoingToSkipped),
            onUpdateItineraryCalled = { id, status -> updatedItems.add(id to status) }
        )
        val vm = GroupDetailViewModel(repo)
        vm.loadGroup("g1")
        advanceUntilIdle()

        // Ending without opt-in must NOT auto-complete itinerary
        vm.endMovement("mv_planned", markDestinationCompleted = false)
        advanceUntilIdle()
        assertEquals(0, updatedItems.size)

        // Ending with opt-in on a skipped stop must preserve skipped status
        vm.endMovement("mv_skipped", markDestinationCompleted = true)
        advanceUntilIdle()
        assertEquals(0, updatedItems.size)

        // Ending with opt-in on a planned stop marks it completed
        vm.endMovement("mv_planned", markDestinationCompleted = true)
        advanceUntilIdle()
        assertEquals(listOf("it_charminar" to "completed"), updatedItems)
    }

    @Test
    fun groupDetailViewModel_preventsDuplicateSingleChoiceVoteAndDoubleSettlementConfirm() = runTest {
        var confirmCalls = 0
        val completedSettlement = Settlement(id = "s1", amount = 300.0, status = "completed")
        val votedPoll = Poll(
            id = "p1",
            question = "Dinner Spot?",
            status = "open",
            allowMultiple = false,
            userHasVoted = true,
            options = listOf(PollOption(id = "o1", text = "Thali House", voteCount = 1, votedByMe = true))
        )

        val repo = FakeTravelRepository(
            group = TravelGroup(id = "g1", name = "Jaipur", currentUserRole = "admin"),
            settlements = listOf(completedSettlement),
            polls = listOf(votedPoll),
            onConfirmSettlementCalled = { confirmCalls++ }
        )
        val vm = GroupDetailViewModel(repo)
        vm.loadGroup("g1")
        advanceUntilIdle()

        // Already completed settlement must never trigger confirmation twice
        vm.confirmSettlement("s1")
        advanceUntilIdle()
        assertEquals(0, confirmCalls)

        // Single-choice poll already voted must be blocked
        vm.castVote(votedPoll, "o1")
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.errorMessage!!.contains("already voted"))
    }

    private class FakeTravelRepository(
        private val group: TravelGroup,
        private val itineraryItems: List<ItineraryItem> = emptyList(),
        private val movements: List<MovementRecord> = emptyList(),
        private val settlements: List<Settlement> = emptyList(),
        private val polls: List<Poll> = emptyList(),
        private val onConfirmSettlementCalled: () -> Unit = {},
        private val onUpdateItineraryCalled: (String, String?) -> Unit = { _, _ -> }
    ) : TravelDataRepository {
        override val syncStatus: StateFlow<SyncStatusMetadata> = MutableStateFlow(SyncStatusMetadata())
        override fun currentUserId(): String = "u1"
        override suspend fun ensureUserProfileExists(): Result<UserProfile> = Result.success(UserProfile(id = "u1"))
        override fun observeUserProfile(): Flow<UserProfile?> = flowOf(UserProfile(id = "u1"))
        override suspend fun updateUserProfile(name: String, phone: String?, avatarUrl: String?): Result<UserProfile> =
            Result.success(UserProfile(id = "u1", name = name))
        override fun observeNotifications(): Flow<List<AppNotification>> = flowOf(emptyList())
        override suspend fun markNotificationRead(notificationId: String): Result<Unit> = Result.success(Unit)
        override suspend fun markAllNotificationsRead(): Result<Unit> = Result.success(Unit)
        override fun observeUserGroups(): Flow<List<TravelGroup>> = flowOf(listOf(group))
        override fun observeGroup(groupId: String): Flow<TravelGroup?> = flowOf(group)
        override fun observeGroupMembers(groupId: String): Flow<List<GroupMember>> = flowOf(group.members)
        override suspend fun createGroup(request: CreateGroupRequest): Result<TravelGroup> = Result.success(group)
        override suspend fun joinGroupByInviteCode(inviteCode: String): Result<TravelGroup> = Result.success(group)
        override suspend fun updateMemberRole(groupId: String, targetUserId: String, newRole: GroupRole): Result<Unit> = Result.success(Unit)
        override suspend fun removeMember(groupId: String, targetUserId: String): Result<Unit> = Result.success(Unit)
        override suspend fun setAutoApproveExpenses(groupId: String, enabled: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun setTripCompleted(groupId: String, completed: Boolean): Result<Unit> = Result.success(Unit)
        override fun observeGroupExpenses(groupId: String): Flow<List<Expense>> = flowOf(emptyList())
        override fun observeGroupSettlements(groupId: String): Flow<List<Settlement>> = flowOf(settlements)
        override fun observeGroupItinerary(groupId: String): Flow<List<ItineraryItem>> = flowOf(itineraryItems)
        override fun observeGroupMovements(groupId: String): Flow<List<MovementRecord>> = flowOf(movements)
        override fun observeGroupChatMessages(groupId: String): Flow<List<ChatMessage>> = flowOf(emptyList())
        override fun observeGroupPolls(groupId: String): Flow<List<Poll>> = flowOf(polls)
        override fun observeGroupActivities(groupId: String): Flow<List<ActivityLog>> = flowOf(emptyList())
        override fun observeGroupBudget(groupId: String): Flow<TripBudget?> = flowOf(null)
        override fun observeGroupAnnouncements(groupId: String): Flow<List<GroupAnnouncement>> = flowOf(emptyList())
        override fun observeGroupTasks(groupId: String): Flow<List<GroupTask>> = flowOf(emptyList())
        override fun observeGroupEmergencyContacts(groupId: String): Flow<List<EmergencyContact>> = flowOf(emptyList())
        override fun observeExpenseComments(groupId: String, expenseId: String): Flow<List<ExpenseComment>> = flowOf(emptyList())
        override suspend fun addExpense(groupId: String, request: CreateExpenseRequest): Result<Expense> = Result.success(Expense())
        override suspend fun approveExpense(groupId: String, expenseId: String): Result<Unit> = Result.success(Unit)
        override suspend fun rejectExpense(groupId: String, expenseId: String, reason: String): Result<Unit> = Result.success(Unit)
        override suspend fun fetchReceipt(groupId: String, receiptId: String): Result<ExpenseReceipt> = Result.success(ExpenseReceipt())
        override suspend fun replaceExpenseReceipt(groupId: String, expenseId: String, existingReceiptId: String?, draft: ReceiptAttachmentDraft): Result<Unit> = Result.success(Unit)
        override suspend fun removeExpenseReceipt(groupId: String, expenseId: String, receiptId: String): Result<Unit> = Result.success(Unit)
        override suspend fun addExpenseComment(groupId: String, expenseId: String, text: String): Result<ExpenseComment> = Result.success(ExpenseComment())
        override suspend fun updateExpenseComment(groupId: String, expenseId: String, commentId: String, text: String): Result<Unit> = Result.success(Unit)
        override suspend fun deleteExpenseComment(groupId: String, expenseId: String, commentId: String): Result<Unit> = Result.success(Unit)
        override suspend fun saveTripBudget(groupId: String, totalBudget: Double, memberLimits: Map<String, Double>): Result<Unit> = Result.success(Unit)
        override suspend fun createSettlement(groupId: String, request: CreateSettlementRequest): Result<Settlement> = Result.success(Settlement())
        override suspend fun confirmSettlement(groupId: String, settlementId: String): Result<Unit> {
            onConfirmSettlementCalled()
            return Result.success(Unit)
        }
        override suspend fun getGroupItinerarySnapshot(groupId: String): Result<List<ItineraryItem>> = Result.success(itineraryItems)
        override suspend fun addItineraryItem(groupId: String, request: CreateItineraryItemRequest): Result<ItineraryItem> = Result.success(ItineraryItem())
        override suspend fun updateItineraryItem(groupId: String, itemId: String, request: UpdateItineraryItemRequest): Result<Unit> {
            onUpdateItineraryCalled(itemId, request.status)
            return Result.success(Unit)
        }
        override suspend fun reorderItinerary(groupId: String, dayNumber: Int, orderedItemIds: List<String>): Result<Unit> = Result.success(Unit)
        override suspend fun importItineraryItems(groupId: String, items: List<CreateItineraryItemRequest>, replaceExisting: Boolean, sourceFileName: String): Result<Int> = Result.success(items.size)
        override suspend fun createAnnouncement(groupId: String, title: String, description: String, priority: AnnouncementPriority, pinned: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun updateAnnouncement(groupId: String, announcementId: String, title: String, description: String, priority: AnnouncementPriority, pinned: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun deleteAnnouncement(groupId: String, announcementId: String): Result<Unit> = Result.success(Unit)
        override suspend fun markAnnouncementRead(groupId: String, announcementId: String): Result<Unit> = Result.success(Unit)
        override suspend fun createTask(groupId: String, title: String, description: String, assignedToUid: String, assignedToName: String, dueDate: String, priority: TaskPriority): Result<Unit> = Result.success(Unit)
        override suspend fun updateTask(groupId: String, taskId: String, title: String, description: String, assignedToUid: String, assignedToName: String, dueDate: String, priority: TaskPriority, status: TaskStatus): Result<Unit> = Result.success(Unit)
        override suspend fun updateTaskStatus(groupId: String, taskId: String, status: TaskStatus): Result<Unit> = Result.success(Unit)
        override suspend fun deleteTask(groupId: String, taskId: String): Result<Unit> = Result.success(Unit)
        override suspend fun addEmergencyContact(groupId: String, name: String, relationship: String, phoneNumber: String, description: String, isPrimary: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun updateEmergencyContact(groupId: String, contactId: String, name: String, relationship: String, phoneNumber: String, description: String, isPrimary: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun deleteEmergencyContact(groupId: String, contactId: String): Result<Unit> = Result.success(Unit)
        override suspend fun startMovement(groupId: String, request: StartMovementRequest): Result<MovementRecord> = Result.success(MovementRecord())
        override suspend fun endMovement(groupId: String, movementId: String): Result<Unit> = Result.success(Unit)
        override suspend fun sendChatMessage(groupId: String, content: String): Result<ChatMessage> = Result.success(ChatMessage())
        override suspend fun createPoll(
            groupId: String,
            question: String,
            options: List<String>,
            allowMultiple: Boolean,
            closesAtMillis: Long,
            resultsVisibility: PollResultsVisibility
        ): Result<Poll> = Result.success(Poll())
        override suspend fun castVote(groupId: String, pollId: String, optionId: String): Result<Unit> = Result.success(Unit)
        override suspend fun closePoll(groupId: String, pollId: String): Result<Unit> = Result.success(Unit)
    }
}
