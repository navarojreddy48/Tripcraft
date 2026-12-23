package com.example.data.models

import com.example.utils.Formatters

enum class GroupRole(val apiValue: String, val displayLabel: String) {
    ADMIN("admin", "Admin"),
    CO_ADMIN("co-admin", "Co-admin"),
    MEMBER("member", "Member");

    fun canManageItineraryAndMovement(): Boolean = this == ADMIN || this == CO_ADMIN
    fun canVerifyExpenses(): Boolean = this == ADMIN || this == CO_ADMIN
    fun canManageRoles(): Boolean = this == ADMIN
    fun canChangeAutoApprove(): Boolean = this == ADMIN
    fun canManageBudget(): Boolean = this == ADMIN
    fun canManageMapLocations(): Boolean = this == ADMIN || this == CO_ADMIN
    fun canManageAnnouncements(): Boolean = this == ADMIN || this == CO_ADMIN
    fun canManageTasks(): Boolean = this == ADMIN || this == CO_ADMIN
    fun canManageEmergencyContacts(): Boolean = this == ADMIN
    fun canCompleteTrip(): Boolean = this == ADMIN

    companion object {
        fun fromApi(raw: String?): GroupRole {
            return when (raw?.trim()?.lowercase()) {
                "admin", "owner" -> ADMIN
                "co-admin", "co_admin", "coadmin" -> CO_ADMIN
                else -> MEMBER
            }
        }
    }
}

enum class ExpenseCategory(val apiValue: String, val label: String) {
    FOOD("Food", "Food"),
    TRANSPORTATION("Transportation", "Transportation"),
    ACCOMMODATION("Accommodation", "Accommodation"),
    SHOPPING("Shopping", "Shopping"),
    ACTIVITIES("Activities", "Activities"),
    OTHER("Other", "Other");

    companion object {
        fun fromApi(raw: String?): ExpenseCategory {
            return entries.firstOrNull {
                it.apiValue.equals(raw?.trim(), ignoreCase = true)
            } ?: OTHER
        }
    }
}

enum class ExpenseStatus(val apiValue: String, val label: String) {
    PENDING("pending", "Pending"),
    APPROVED("approved", "Approved"),
    REJECTED("rejected", "Rejected");

    companion object {
        fun fromApi(raw: String?): ExpenseStatus {
            return when (raw?.trim()?.lowercase()) {
                "approved" -> APPROVED
                "rejected" -> REJECTED
                else -> PENDING
            }
        }
    }
}

enum class SplitType(val apiValue: String, val label: String) {
    EQUAL("equal", "Equal"),
    EXACT("exact", "Exact (₹)"),
    PERCENTAGE("percentage", "Percent (%)"),
    SHARES("shares", "Shares");

    companion object {
        fun fromApi(raw: String?): SplitType {
            return entries.firstOrNull {
                it.apiValue.equals(raw?.trim(), ignoreCase = true)
            } ?: EQUAL
        }
    }
}

enum class ItineraryItemType(val apiValue: String, val label: String) {
    PLACE("place", "Visiting Place"),
    BREAKFAST("breakfast", "Breakfast / Tiffin"),
    LUNCH("lunch", "Lunch"),
    DINNER("dinner", "Dinner");

    fun isMeal(): Boolean = this != PLACE

    companion object {
        fun fromApi(raw: String?): ItineraryItemType {
            return when (raw?.trim()?.lowercase()) {
                "breakfast", "tiffin", "breakfast / tiffin" -> BREAKFAST
                "lunch" -> LUNCH
                "dinner" -> DINNER
                else -> PLACE
            }
        }
    }
}

enum class ItineraryItemStatus(val apiValue: String, val label: String) {
    PLANNED("planned", "Planned"),
    COMPLETED("completed", "Completed"),
    SKIPPED("skipped", "Skipped");

    companion object {
        fun fromApi(raw: String?): ItineraryItemStatus {
            return when (raw?.trim()?.lowercase()) {
                "completed", "visited" -> COMPLETED
                "skipped" -> SKIPPED
                else -> PLANNED
            }
        }
    }
}

enum class AnnouncementPriority(val apiValue: String, val label: String) {
    LOW("low", "Low"),
    NORMAL("normal", "Normal"),
    HIGH("high", "High"),
    URGENT("urgent", "Urgent");

    fun isImportant(): Boolean = this == HIGH || this == URGENT

    companion object {
        fun fromApi(raw: String?): AnnouncementPriority {
            return entries.firstOrNull { it.apiValue.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
        }
    }
}

enum class TaskPriority(val apiValue: String, val label: String) {
    LOW("low", "Low"),
    MEDIUM("medium", "Medium"),
    HIGH("high", "High");

    companion object {
        fun fromApi(raw: String?): TaskPriority {
            return entries.firstOrNull { it.apiValue.equals(raw?.trim(), ignoreCase = true) } ?: MEDIUM
        }
    }
}

enum class TaskStatus(val apiValue: String, val label: String) {
    PENDING("pending", "Pending"),
    IN_PROGRESS("in_progress", "In Progress"),
    COMPLETED("completed", "Completed"),
    CANCELLED("cancelled", "Cancelled");

    companion object {
        fun fromApi(raw: String?): TaskStatus {
            return entries.firstOrNull { it.apiValue.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
        }
    }
}

enum class PollResultsVisibility(val apiValue: String, val label: String) {
    ALWAYS("always", "Always Visible"),
    AFTER_VOTE("after_vote", "After Voting"),
    AFTER_CLOSE("after_close", "After Poll Closes");

    companion object {
        fun fromApi(raw: String?): PollResultsVisibility {
            return entries.firstOrNull { it.apiValue.equals(raw?.trim(), ignoreCase = true) } ?: ALWAYS
        }
    }
}

enum class BudgetAlertLevel {
    NONE,
    WARNING_75,
    CRITICAL_90,
    EXCEEDED
}

// --- User Profile ---

data class UserProfile(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val avatarUrl: String? = null,
    val phone: String? = null,
    val createdAt: String? = null
)

// --- Group & Member Models ---

data class GroupMember(
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val avatarUrl: String? = null,
    val role: String = "member",
    val joinedAt: String? = null
) {
    val parsedRole: GroupRole get() = GroupRole.fromApi(role)
}

data class TravelGroup(
    val id: String = "",
    val name: String = "",
    val destination: String = "",
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    val description: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val inviteCode: String = "",
    val currentUserRole: String = "member",
    val autoApproveExpenses: Boolean = false,
    val memberCount: Int = 0,
    val totalExpenses: Double = 0.0,
    val pendingApprovalsCount: Int = 0,
    val currency: String = Formatters.DEFAULT_CURRENCY_CODE,
    val members: List<GroupMember> = emptyList(),
    val adminUid: String = "",
    val memberUids: List<String> = emptyList(),
    val coAdminUids: List<String> = emptyList(),
    val status: String = "active",
    val reopened: Boolean = false,
    val completedAt: String? = null
) {
    val parsedUserRole: GroupRole get() = GroupRole.fromApi(currentUserRole)
    val hasDestinationCoordinates: Boolean
        get() = destinationLatitude != null && destinationLongitude != null &&
            destinationLatitude in -90.0..90.0 && destinationLongitude in -180.0..180.0
    val isCompleted: Boolean
        get() = status.equals("completed", ignoreCase = true) ||
            (!reopened && !status.equals("active_override", ignoreCase = true) && Formatters.isDatePastToday(endDate))

    fun isOnlyLeader(userId: String): Boolean {
        if (userId.isBlank() || userId != adminUid) return false
        return coAdminUids.isEmpty() || (coAdminUids.size == 1 && adminUid in coAdminUids)
    }

    fun canApproveExpense(expense: Expense, userId: String, role: GroupRole = parsedUserRole): Boolean {
        if (!role.canVerifyExpenses() || userId.isBlank()) return false
        if (isOnlyLeader(userId)) return true
        return expense.createdByUid != userId && expense.paidById != userId
    }
}

data class CreateGroupRequest(
    val name: String,
    val destination: String,
    val startDate: String,
    val endDate: String,
    val description: String = "",
    val currency: String = Formatters.DEFAULT_CURRENCY_CODE,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null
)

data class UpdateGroupRequest(
    val name: String? = null,
    val destination: String? = null,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null,
    val clearDestinationCoordinates: Boolean = false,
    val startDate: String? = null,
    val endDate: String? = null,
    val description: String? = null
)

// --- Expense, Receipt & Comment Models ---

data class Expense(
    val id: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val description: String = "",
    val amount: Double = 0.0,
    val currency: String = Formatters.DEFAULT_CURRENCY_CODE,
    val category: String = "Other",
    val paidById: String = "",
    val paidByName: String = "",
    val splitBetween: List<String> = emptyList(),
    val splitType: String = SplitType.EQUAL.apiValue,
    val splitShares: Map<String, Double> = emptyMap(),
    val splitInputs: Map<String, Double> = emptyMap(),
    val perPersonShare: Double = 0.0,
    val status: String = "pending",
    val rejectionReason: String? = null,
    val createdByUid: String = "",
    val createdAt: String? = null,
    val receiptId: String? = null,
    val receiptFileName: String? = null,
    val receiptMimeType: String? = null,
    val receiptSizeBytes: Long = 0L
) {
    val parsedCategory: ExpenseCategory get() = ExpenseCategory.fromApi(category)
    val parsedStatus: ExpenseStatus get() = ExpenseStatus.fromApi(status)
    val parsedSplitType: SplitType get() = SplitType.fromApi(splitType)
    val hasReceipt: Boolean get() = !receiptId.isNullOrBlank()
}

data class ExpenseReceipt(
    val id: String = "",
    val groupId: String = "",
    val expenseId: String = "",
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val dataBase64: String = "",
    val uploadedByUid: String = "",
    val createdAt: String? = null
) {
    val isPdf: Boolean get() = mimeType.equals("application/pdf", ignoreCase = true)
    val isImage: Boolean get() = mimeType.startsWith("image/", ignoreCase = true)
}

data class ReceiptAttachmentDraft(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dataBase64: String
)

data class ExpenseComment(
    val id: String = "",
    val groupId: String = "",
    val expenseId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class MemberBalance(
    val userId: String = "",
    val name: String = "",
    val totalPaid: Double = 0.0,
    val totalShare: Double = 0.0,
    val netBalance: Double = 0.0
)

data class CreateExpenseRequest(
    val description: String,
    val amount: Double,
    val category: String,
    val paidById: String,
    val splitBetween: List<String>,
    val currency: String = Formatters.DEFAULT_CURRENCY_CODE,
    val receiptDraft: ReceiptAttachmentDraft? = null,
    val splitType: SplitType = SplitType.EQUAL,
    val splitInputs: Map<String, Double> = emptyMap()
)

// --- Trip Budget Models ---

data class TripBudget(
    val groupId: String = "",
    val totalBudget: Double = 0.0,
    val currency: String = Formatters.DEFAULT_CURRENCY_CODE,
    val memberLimits: Map<String, Double> = emptyMap(),
    val notifiedThresholds: List<String> = emptyList(),
    val updatedByUid: String = "",
    val updatedAt: String? = null
)

data class MemberBudgetStatus(
    val userId: String = "",
    val name: String = "",
    val limitAmount: Double = 0.0,
    val approvedSpent: Double = 0.0,
    val remaining: Double = 0.0,
    val utilizationPercent: Double = 0.0,
    val alertLevel: BudgetAlertLevel = BudgetAlertLevel.NONE
)

data class BudgetSummary(
    val totalBudget: Double = 0.0,
    val totalApprovedSpent: Double = 0.0,
    val remainingBudget: Double = 0.0,
    val utilizationPercent: Double = 0.0,
    val currency: String = Formatters.DEFAULT_CURRENCY_CODE,
    val alertLevel: BudgetAlertLevel = BudgetAlertLevel.NONE,
    val memberStatuses: List<MemberBudgetStatus> = emptyList()
)

// --- Settlement Models ---

data class SettlementSuggestion(
    val fromUserId: String = "",
    val fromUserName: String = "",
    val toUserId: String = "",
    val toUserName: String = "",
    val amount: Double = 0.0
)

data class Settlement(
    val id: String = "",
    val groupId: String = "",
    val fromUserId: String = "",
    val fromUserName: String = "",
    val toUserId: String = "",
    val toUserName: String = "",
    val amount: Double = 0.0,
    val currency: String = Formatters.DEFAULT_CURRENCY_CODE,
    val status: String = "pending",
    val note: String? = null,
    val createdByUid: String = "",
    val createdAt: String? = null,
    val confirmedAt: String? = null
) {
    val isCompleted: Boolean
        get() = status.equals("completed", ignoreCase = true) ||
            status.equals("confirmed", ignoreCase = true)
}

data class CreateSettlementRequest(
    val fromUserId: String,
    val toUserId: String,
    val amount: Double,
    val note: String = ""
)

// --- Itinerary & Map Models ---

data class ItineraryItem(
    val id: String = "",
    val dayNumber: Int = 1,
    val title: String = "",
    val description: String = "",
    val location: String = "",
    val startTime: String = "",
    val durationMinutes: Int = 60,
    val type: String = "place",
    val status: String = "planned",
    val order: Int = 0,
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val parsedType: ItineraryItemType get() = ItineraryItemType.fromApi(type)
    val parsedStatus: ItineraryItemStatus get() = ItineraryItemStatus.fromApi(status)
    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
}

data class ItineraryDay(
    val dayNumber: Int = 1,
    val date: String = "",
    val title: String = "",
    val items: List<ItineraryItem> = emptyList()
)

data class CreateItineraryItemRequest(
    val dayNumber: Int,
    val title: String,
    val description: String,
    val location: String,
    val startTime: String,
    val durationMinutes: Int,
    val type: String,
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class UpdateItineraryItemRequest(
    val dayNumber: Int? = null,
    val order: Int? = null,
    val title: String? = null,
    val description: String? = null,
    val location: String? = null,
    val startTime: String? = null,
    val durationMinutes: Int? = null,
    val status: String? = null,
    val type: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val clearCoordinates: Boolean = false
)

// --- Group Announcements ---

data class GroupAnnouncement(
    val id: String = "",
    val groupId: String = "",
    val title: String = "",
    val description: String = "",
    val priority: String = "normal",
    val pinned: Boolean = false,
    val createdByUid: String = "",
    val createdByName: String = "",
    val readByUids: List<String> = emptyList(),
    val createdAt: String? = null,
    val updatedAt: String? = null
) {
    val parsedPriority: AnnouncementPriority get() = AnnouncementPriority.fromApi(priority)
    fun isReadBy(uid: String): Boolean = uid in readByUids
}

// --- Group Task Assignments ---

data class GroupTask(
    val id: String = "",
    val groupId: String = "",
    val title: String = "",
    val description: String = "",
    val assignedToUid: String = "",
    val assignedToName: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val dueDate: String = "",
    val priority: String = "medium",
    val status: String = "pending",
    val createdAt: String? = null,
    val updatedAt: String? = null
) {
    val parsedPriority: TaskPriority get() = TaskPriority.fromApi(priority)
    val parsedStatus: TaskStatus get() = TaskStatus.fromApi(status)
}

// --- Emergency Contacts ---

data class EmergencyContact(
    val id: String = "",
    val groupId: String = "",
    val name: String = "",
    val relationship: String = "",
    val phoneNumber: String = "",
    val description: String = "",
    val isPrimary: Boolean = false,
    val createdByUid: String = "",
    val createdAt: String? = null
)

// --- Movement Tracking Models ---

data class MovementRecord(
    val id: String = "",
    val groupId: String = "",
    val origin: String = "",
    val destination: String = "",
    val status: String = "ongoing",
    val startedByName: String = "",
    val startedAt: String? = null,
    val endedAt: String? = null,
    val notes: String? = null,
    val originItineraryItemId: String? = null,
    val destinationItineraryItemId: String? = null,
    val itineraryDay: Int? = null,
    val destinationTitle: String? = null,
    val destinationPlannedTime: String? = null,
    val estimatedDistanceKm: Double? = null,
    val estimatedDurationMinutes: Int? = null,
    val originLatitude: Double? = null,
    val originLongitude: Double? = null,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null
) {
    val isOngoing: Boolean
        get() = status.equals("ongoing", ignoreCase = true) ||
            status.equals("active", ignoreCase = true)

    val hasRouteCoordinates: Boolean
        get() = originLatitude != null && originLongitude != null &&
            destinationLatitude != null && destinationLongitude != null &&
            originLatitude in -90.0..90.0 && originLongitude in -180.0..180.0 &&
            destinationLatitude in -90.0..90.0 && destinationLongitude in -180.0..180.0
}

data class StartMovementRequest(
    val origin: String,
    val destination: String,
    val notes: String = "",
    val originItineraryItemId: String? = null,
    val destinationItineraryItemId: String? = null,
    val itineraryDay: Int? = null,
    val destinationTitle: String? = null,
    val destinationPlannedTime: String? = null,
    val estimatedDistanceKm: Double? = null,
    val estimatedDurationMinutes: Int? = null,
    val originLatitude: Double? = null,
    val originLongitude: Double? = null,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null
)

// --- Group Chat Models ---

data class ChatMessage(
    val id: String = "",
    val groupId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val content: String = "",
    val createdAt: String? = null
)

// --- Voting / Polls Models ---

data class PollVote(
    val userId: String = "",
    val optionIds: List<String> = emptyList(),
    val updatedAt: String? = null
)

data class PollOption(
    val id: String = "",
    val text: String = "",
    val voteCount: Int = 0,
    val votedByMe: Boolean = false,
    val voterUids: List<String> = emptyList()
)

data class Poll(
    val id: String = "",
    val groupId: String = "",
    val question: String = "",
    val status: String = "open",
    val allowMultiple: Boolean = false,
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdAt: String? = null,
    val closesAtMillis: Long = 0L,
    val resultsVisibility: String = PollResultsVisibility.ALWAYS.apiValue,
    val totalVotes: Int = 0,
    val userHasVoted: Boolean = false,
    val options: List<PollOption> = emptyList()
) {
    val parsedVisibility: PollResultsVisibility
        get() = PollResultsVisibility.fromApi(resultsVisibility)

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        closesAtMillis > 0L && nowMillis >= closesAtMillis

    fun isEffectivelyOpen(nowMillis: Long = System.currentTimeMillis()): Boolean =
        (status.equals("open", ignoreCase = true) || status.equals("active", ignoreCase = true)) && !isExpired(nowMillis)

    val isOpen: Boolean
        get() = isEffectivelyOpen()

    fun canViewResults(nowMillis: Long = System.currentTimeMillis()): Boolean = when (parsedVisibility) {
        PollResultsVisibility.ALWAYS -> true
        PollResultsVisibility.AFTER_VOTE -> userHasVoted || !isEffectivelyOpen(nowMillis)
        PollResultsVisibility.AFTER_CLOSE -> !isEffectivelyOpen(nowMillis)
    }
}

// --- Weather Models (Live Open-Meteo API) ---

data class DailyForecast(
    val date: String = "",
    val conditionLabel: String = "",
    val wmoCode: Int = 0,
    val tempMaxC: Double = 0.0,
    val tempMinC: Double = 0.0,
    val rainProbabilityPercent: Int = 0
)

data class DestinationWeather(
    val locationName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val currentTempC: Double = 0.0,
    val conditionLabel: String = "",
    val wmoCode: Int = 0,
    val rainProbabilityPercent: Int = 0,
    val windSpeedKmh: Double = 0.0,
    val warningMessage: String? = null,
    val dailyForecast: List<DailyForecast> = emptyList(),
    val fetchedAtMillis: Long = 0L
)

// --- Offline Sync Metadata ---

data class SyncStatusMetadata(
    val isFromCache: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val lastSyncedMillis: Long = 0L
)

// --- Notifications & Activity Timeline Models ---

data class AppNotification(
    val id: String = "",
    val type: String = "general",
    val title: String = "",
    val message: String = "",
    val groupId: String? = null,
    val isRead: Boolean = false,
    val createdAt: String? = null
)

data class ActivityLog(
    val id: String = "",
    val groupId: String? = null,
    val groupName: String? = null,
    val type: String = "general",
    val userName: String = "",
    val description: String = "",
    val createdAt: String? = null
)

// --- Analytics Models ---

data class CategorySpend(
    val category: String = "",
    val amount: Double = 0.0,
    val percentage: Double = 0.0
)

data class MemberSpend(
    val userId: String = "",
    val name: String = "",
    val amount: Double = 0.0
)

data class SettlementSummary(
    val totalSettled: Double = 0.0,
    val pendingAmount: Double = 0.0,
    val completedCount: Int = 0,
    val pendingCount: Int = 0
)

data class GroupAnalytics(
    val totalExpenditure: Double = 0.0,
    val approvedCount: Int = 0,
    val pendingCount: Int = 0,
    val categoryBreakdown: List<CategorySpend> = emptyList(),
    val memberSpending: List<MemberSpend> = emptyList(),
    val settlementSummary: SettlementSummary = SettlementSummary()
)
