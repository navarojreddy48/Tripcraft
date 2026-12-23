package com.example.data.firebase

import com.example.data.models.ActivityLog
import com.example.data.models.AnnouncementPriority
import com.example.data.models.AppNotification
import com.example.data.models.ChatMessage
import com.example.data.models.CreateExpenseRequest
import com.example.data.models.CreateGroupRequest
import com.example.data.models.CreateItineraryItemRequest
import com.example.data.models.CreateSettlementRequest
import com.example.data.models.EmergencyContact
import com.example.data.models.Expense
import com.example.data.models.ExpenseComment
import com.example.data.models.ExpenseReceipt
import com.example.data.models.GroupAnnouncement
import com.example.data.models.GroupMember
import com.example.data.models.GroupRole
import com.example.data.models.GroupTask
import com.example.data.models.ItineraryItem
import com.example.data.models.MovementRecord
import com.example.data.models.Poll
import com.example.data.models.PollResultsVisibility
import com.example.data.models.ReceiptAttachmentDraft
import com.example.data.models.Settlement
import com.example.data.models.StartMovementRequest
import com.example.data.models.SyncStatusMetadata
import com.example.data.models.TaskPriority
import com.example.data.models.TaskStatus
import com.example.data.models.TravelGroup
import com.example.data.models.TripBudget
import com.example.data.models.UpdateGroupRequest
import com.example.data.models.UpdateItineraryItemRequest
import com.example.data.models.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Unified cloud data repository contract backed by Firebase Firestore & Firebase Auth.
 */
interface TravelDataRepository {
    fun currentUserId(): String?
    val syncStatus: StateFlow<SyncStatusMetadata>

    // User profile
    suspend fun ensureUserProfileExists(): Result<UserProfile>
    fun observeUserProfile(): Flow<UserProfile?>
    suspend fun updateUserProfile(name: String, phone: String?, avatarUrl: String?): Result<UserProfile>

    // User-scoped notifications
    fun observeNotifications(): Flow<List<AppNotification>>
    suspend fun markNotificationRead(notificationId: String): Result<Unit>
    suspend fun markAllNotificationsRead(): Result<Unit>

    // Groups & Members
    fun observeUserGroups(): Flow<List<TravelGroup>>
    fun observeGroup(groupId: String): Flow<TravelGroup?>
    fun observeGroupMembers(groupId: String): Flow<List<GroupMember>>
    suspend fun createGroup(request: CreateGroupRequest): Result<TravelGroup>
    suspend fun updateGroup(groupId: String, request: UpdateGroupRequest): Result<Unit>
    suspend fun joinGroupByInviteCode(inviteCode: String): Result<TravelGroup>
    suspend fun resetInviteCode(groupId: String): Result<String>
    suspend fun updateMemberRole(groupId: String, targetUserId: String, newRole: GroupRole): Result<Unit>
    suspend fun removeMember(groupId: String, targetUserId: String): Result<Unit>
    suspend fun leaveGroup(groupId: String): Result<Unit>
    suspend fun transferOwnership(groupId: String, newAdminUid: String): Result<Unit>
    suspend fun deleteGroup(groupId: String, confirmName: String): Result<Unit>
    suspend fun setAutoApproveExpenses(groupId: String, enabled: Boolean): Result<Unit>
    suspend fun setTripCompleted(groupId: String, completed: Boolean): Result<Unit>

    // Group Subcollections (real-time streams)
    fun observeGroupExpenses(groupId: String): Flow<List<Expense>>
    fun observeGroupSettlements(groupId: String): Flow<List<Settlement>>
    fun observeGroupItinerary(groupId: String): Flow<List<ItineraryItem>>
    fun observeGroupMovements(groupId: String): Flow<List<MovementRecord>>
    fun observeGroupChatMessages(groupId: String, limit: Long = 50L): Flow<List<ChatMessage>>
    fun observeGroupPolls(groupId: String): Flow<List<Poll>>
    fun observeGroupActivities(groupId: String): Flow<List<ActivityLog>>
    fun observeGroupBudget(groupId: String): Flow<TripBudget?>
    fun observeGroupAnnouncements(groupId: String): Flow<List<GroupAnnouncement>>
    fun observeGroupTasks(groupId: String): Flow<List<GroupTask>>
    fun observeGroupEmergencyContacts(groupId: String): Flow<List<EmergencyContact>>
    fun observeExpenseComments(groupId: String, expenseId: String): Flow<List<ExpenseComment>>

    // Expenses & Receipts
    suspend fun addExpense(groupId: String, request: CreateExpenseRequest): Result<Expense>
    suspend fun updateExpense(groupId: String, expenseId: String, request: CreateExpenseRequest): Result<Expense>
    suspend fun deleteExpense(groupId: String, expenseId: String, receiptId: String?): Result<Unit>
    suspend fun approveExpense(groupId: String, expenseId: String): Result<Unit>
    suspend fun rejectExpense(groupId: String, expenseId: String, reason: String): Result<Unit>
    suspend fun fetchReceipt(groupId: String, receiptId: String): Result<ExpenseReceipt>
    suspend fun replaceExpenseReceipt(
        groupId: String,
        expenseId: String,
        existingReceiptId: String?,
        draft: ReceiptAttachmentDraft
    ): Result<Unit>
    suspend fun removeExpenseReceipt(groupId: String, expenseId: String, receiptId: String): Result<Unit>

    // Expense Comments
    suspend fun addExpenseComment(groupId: String, expenseId: String, text: String): Result<ExpenseComment>
    suspend fun updateExpenseComment(groupId: String, expenseId: String, commentId: String, text: String): Result<Unit>
    suspend fun deleteExpenseComment(groupId: String, expenseId: String, commentId: String): Result<Unit>

    // Trip Budget
    suspend fun getGroupBudgetSnapshot(groupId: String): Result<TripBudget?>
    suspend fun saveTripBudget(
        groupId: String,
        totalBudget: Double,
        memberLimits: Map<String, Double>,
        preserveMemberLimits: Boolean = false
    ): Result<Unit>

    // Settlements
    suspend fun createSettlement(groupId: String, request: CreateSettlementRequest): Result<Settlement>
    suspend fun confirmSettlement(groupId: String, settlementId: String): Result<Unit>
    suspend fun cancelSettlement(groupId: String, settlementId: String): Result<Unit>

    // Itinerary & Map Locations
    suspend fun getGroupItinerarySnapshot(groupId: String): Result<List<ItineraryItem>>
    suspend fun addItineraryItem(groupId: String, request: CreateItineraryItemRequest): Result<ItineraryItem>
    suspend fun updateItineraryItem(groupId: String, itemId: String, request: UpdateItineraryItemRequest): Result<Unit>
    suspend fun deleteItineraryItem(groupId: String, itemId: String): Result<Unit>
    suspend fun reorderItinerary(groupId: String, dayNumber: Int, orderedItemIds: List<String>): Result<Unit>
    suspend fun importItineraryItems(
        groupId: String,
        items: List<CreateItineraryItemRequest>,
        replaceExisting: Boolean,
        sourceFileName: String
    ): Result<Int>

    // Announcements
    suspend fun createAnnouncement(
        groupId: String,
        title: String,
        description: String,
        priority: AnnouncementPriority,
        pinned: Boolean
    ): Result<Unit>
    suspend fun updateAnnouncement(
        groupId: String,
        announcementId: String,
        title: String,
        description: String,
        priority: AnnouncementPriority,
        pinned: Boolean
    ): Result<Unit>
    suspend fun deleteAnnouncement(groupId: String, announcementId: String): Result<Unit>
    suspend fun markAnnouncementRead(groupId: String, announcementId: String): Result<Unit>

    // Tasks
    suspend fun createTask(
        groupId: String,
        title: String,
        description: String,
        assignedToUid: String,
        assignedToName: String,
        dueDate: String,
        priority: TaskPriority
    ): Result<Unit>
    suspend fun updateTask(
        groupId: String,
        taskId: String,
        title: String,
        description: String,
        assignedToUid: String,
        assignedToName: String,
        dueDate: String,
        priority: TaskPriority,
        status: TaskStatus
    ): Result<Unit>
    suspend fun updateTaskStatus(groupId: String, taskId: String, status: TaskStatus): Result<Unit>
    suspend fun deleteTask(groupId: String, taskId: String): Result<Unit>

    // Emergency Contacts
    suspend fun addEmergencyContact(
        groupId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        description: String,
        isPrimary: Boolean
    ): Result<Unit>
    suspend fun updateEmergencyContact(
        groupId: String,
        contactId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        description: String,
        isPrimary: Boolean
    ): Result<Unit>
    suspend fun deleteEmergencyContact(groupId: String, contactId: String): Result<Unit>

    // Movement Tracking
    suspend fun startMovement(groupId: String, request: StartMovementRequest): Result<MovementRecord>
    suspend fun endMovement(groupId: String, movementId: String): Result<Unit>

    // Group Chat
    suspend fun sendChatMessage(groupId: String, content: String): Result<ChatMessage>

    // Voting / Polls
    suspend fun createPoll(
        groupId: String,
        question: String,
        options: List<String>,
        allowMultiple: Boolean,
        closesAtMillis: Long = 0L,
        resultsVisibility: PollResultsVisibility = PollResultsVisibility.ALWAYS
    ): Result<Poll>
    suspend fun castVote(groupId: String, pollId: String, optionId: String): Result<Unit>
    suspend fun closePoll(groupId: String, pollId: String): Result<Unit>
}
