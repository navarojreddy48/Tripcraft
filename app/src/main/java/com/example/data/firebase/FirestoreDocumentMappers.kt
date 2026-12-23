package com.example.data.firebase

import com.example.data.models.ActivityLog
import com.example.data.models.AppNotification
import com.example.data.models.ChatMessage
import com.example.data.models.EmergencyContact
import com.example.data.models.Expense
import com.example.data.models.ExpenseComment
import com.example.data.models.ExpenseReceipt
import com.example.data.models.GroupAnnouncement
import com.example.data.models.GroupMember
import com.example.data.models.GroupTask
import com.example.data.models.ItineraryItem
import com.example.data.models.MovementRecord
import com.example.data.models.Poll
import com.example.data.models.PollOption
import com.example.data.models.PollResultsVisibility
import com.example.data.models.Settlement
import com.example.data.models.TravelGroup
import com.example.data.models.TripBudget
import com.example.data.models.UserProfile
import com.example.utils.Formatters
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

object FirestoreDocumentMappers {

    private val ESTIMATE = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    fun formatTimestampIso(ts: Timestamp?): String? {
        val date: Date = ts?.toDate() ?: return null
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(date)
    }

    fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(7) {
            repeat(7) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    private fun DocumentSnapshot.stringField(key: String, default: String = ""): String {
        return getString(key) ?: default
    }

    private fun DocumentSnapshot.doubleField(key: String, default: Double = 0.0): Double {
        return (get(key) as? Number)?.toDouble() ?: default
    }

    private fun DocumentSnapshot.nullableDoubleField(key: String): Double? {
        return (get(key) as? Number)?.toDouble()
    }

    private fun DocumentSnapshot.longField(key: String, default: Long = 0L): Long {
        return (get(key) as? Number)?.toLong() ?: default
    }

    private fun DocumentSnapshot.intField(key: String, default: Int = 0): Int {
        return (get(key) as? Number)?.toInt() ?: default
    }

    private fun DocumentSnapshot.boolField(key: String, default: Boolean = false): Boolean {
        return getBoolean(key) ?: default
    }

    private fun DocumentSnapshot.stringListField(key: String): List<String> {
        val raw = get(key) as? List<*> ?: return emptyList()
        return raw.mapNotNull { it as? String }
    }

    private fun DocumentSnapshot.timestampIso(key: String): String? {
        val ts = getTimestamp(key, ESTIMATE)
        return formatTimestampIso(ts)
    }

    fun toUserProfile(doc: DocumentSnapshot): UserProfile? {
        if (!doc.exists()) return null
        return UserProfile(
            id = doc.id,
            name = doc.stringField("name", "Traveler"),
            email = doc.stringField("email"),
            avatarUrl = doc.getString("avatarUrl")?.takeIf { it.isNotBlank() },
            phone = doc.getString("phone")?.takeIf { it.isNotBlank() },
            createdAt = doc.timestampIso("createdAt")
        )
    }

    fun toNotification(doc: DocumentSnapshot): AppNotification {
        return AppNotification(
            id = doc.id,
            type = doc.stringField("type", "general"),
            title = doc.stringField("title"),
            message = doc.stringField("message"),
            groupId = doc.getString("groupId")?.takeIf { it.isNotBlank() },
            isRead = doc.boolField("read", false),
            createdAt = doc.timestampIso("createdAt")
        )
    }

    fun toTravelGroup(doc: DocumentSnapshot, currentUid: String): TravelGroup {
        val adminUid = doc.stringField("adminUid")
        val memberUids = doc.stringListField("memberUids")
        val coAdminUids = doc.stringListField("coAdminUids")
        val derivedRole = when {
            currentUid == adminUid -> "admin"
            currentUid in coAdminUids -> "co-admin"
            else -> "member"
        }
        return TravelGroup(
            id = doc.id,
            name = doc.stringField("name"),
            destination = doc.stringField("destination"),
            destinationLatitude = doc.nullableDoubleField("destinationLatitude"),
            destinationLongitude = doc.nullableDoubleField("destinationLongitude"),
            description = doc.stringField("description"),
            startDate = doc.stringField("startDate"),
            endDate = doc.stringField("endDate"),
            inviteCode = doc.stringField("inviteCode"),
            currentUserRole = derivedRole,
            autoApproveExpenses = doc.boolField("autoApproveExpenses", false),
            memberCount = memberUids.size.coerceAtLeast(1),
            totalExpenses = 0.0,
            pendingApprovalsCount = 0,
            currency = doc.stringField("currency", Formatters.DEFAULT_CURRENCY_CODE)
                .ifBlank { Formatters.DEFAULT_CURRENCY_CODE },
            adminUid = adminUid,
            memberUids = memberUids,
            coAdminUids = coAdminUids,
            status = doc.stringField("status", "active"),
            reopened = doc.boolField("reopened", false),
            completedAt = doc.timestampIso("completedAt")
        )
    }

    fun toGroupMember(doc: DocumentSnapshot): GroupMember {
        return GroupMember(
            userId = doc.stringField("userId", doc.id),
            name = doc.stringField("name", "Traveler"),
            email = doc.stringField("email"),
            avatarUrl = doc.getString("avatarUrl")?.takeIf { it.isNotBlank() },
            role = doc.stringField("role", "member"),
            joinedAt = doc.timestampIso("createdAt")
        )
    }

    private fun DocumentSnapshot.doubleMapField(key: String): Map<String, Double> {
        val raw = get(key) as? Map<*, *> ?: return emptyMap()
        val result = LinkedHashMap<String, Double>()
        raw.forEach { (k, v) ->
            val strKey = k as? String ?: return@forEach
            val numVal = (v as? Number)?.toDouble() ?: return@forEach
            if (numVal.isFinite() && numVal >= 0.0) result[strKey] = numVal
        }
        return result
    }

    fun toExpense(doc: DocumentSnapshot): Expense {
        return Expense(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            groupName = doc.stringField("groupName"),
            description = doc.stringField("description"),
            amount = doc.doubleField("amount", 0.0),
            currency = doc.stringField("currency", Formatters.DEFAULT_CURRENCY_CODE)
                .ifBlank { Formatters.DEFAULT_CURRENCY_CODE },
            category = doc.stringField("category", "Other"),
            paidById = doc.stringField("paidById"),
            paidByName = doc.stringField("paidByName", "Traveler"),
            splitBetween = doc.stringListField("splitBetween"),
            splitType = doc.stringField("splitType", com.example.data.models.SplitType.EQUAL.apiValue)
                .ifBlank { com.example.data.models.SplitType.EQUAL.apiValue },
            splitShares = doc.doubleMapField("splitShares"),
            splitInputs = doc.doubleMapField("splitInputs"),
            perPersonShare = doc.doubleField("perPersonShare", 0.0),
            status = doc.stringField("status", "pending"),
            rejectionReason = doc.getString("rejectionReason")?.takeIf { it.isNotBlank() },
            createdByUid = doc.stringField("createdByUid"),
            createdAt = doc.timestampIso("createdAt"),
            receiptId = doc.getString("receiptId")?.takeIf { it.isNotBlank() },
            receiptFileName = doc.getString("receiptFileName")?.takeIf { it.isNotBlank() },
            receiptMimeType = doc.getString("receiptMimeType")?.takeIf { it.isNotBlank() },
            receiptSizeBytes = doc.longField("receiptSizeBytes", 0L)
        )
    }

    fun toExpenseReceipt(doc: DocumentSnapshot): ExpenseReceipt? {
        if (!doc.exists()) return null
        return ExpenseReceipt(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            expenseId = doc.stringField("expenseId"),
            fileName = doc.stringField("fileName", "receipt"),
            mimeType = doc.stringField("mimeType", "image/jpeg"),
            sizeBytes = doc.longField("sizeBytes", 0L),
            dataBase64 = doc.stringField("dataBase64"),
            uploadedByUid = doc.stringField("uploadedByUid"),
            createdAt = doc.timestampIso("createdAt")
        )
    }

    fun toExpenseComment(doc: DocumentSnapshot): ExpenseComment {
        return ExpenseComment(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            expenseId = doc.stringField("expenseId"),
            senderId = doc.stringField("senderId"),
            senderName = doc.stringField("senderName", "Traveler"),
            text = doc.stringField("text"),
            createdAt = doc.timestampIso("createdAt"),
            updatedAt = doc.timestampIso("updatedAt")
        )
    }

    fun toTripBudget(doc: DocumentSnapshot): TripBudget? {
        if (!doc.exists()) return null
        val rawLimits = doc.get("memberLimits") as? Map<*, *>
        val limits = mutableMapOf<String, Double>()
        rawLimits?.forEach { (k, v) ->
            val key = k as? String ?: return@forEach
            val value = (v as? Number)?.toDouble() ?: return@forEach
            if (value >= 0.0) limits[key] = value
        }
        return TripBudget(
            groupId = doc.stringField("groupId"),
            totalBudget = doc.doubleField("totalBudget", 0.0),
            currency = doc.stringField("currency", Formatters.DEFAULT_CURRENCY_CODE)
                .ifBlank { Formatters.DEFAULT_CURRENCY_CODE },
            memberLimits = limits,
            notifiedThresholds = doc.stringListField("notifiedThresholds"),
            updatedByUid = doc.stringField("updatedByUid"),
            updatedAt = doc.timestampIso("updatedAt")
        )
    }

    fun toSettlement(doc: DocumentSnapshot): Settlement {
        return Settlement(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            fromUserId = doc.stringField("fromUserId"),
            fromUserName = doc.stringField("fromUserName", "Traveler"),
            toUserId = doc.stringField("toUserId"),
            toUserName = doc.stringField("toUserName", "Traveler"),
            amount = doc.doubleField("amount", 0.0),
            currency = doc.stringField("currency", Formatters.DEFAULT_CURRENCY_CODE)
                .ifBlank { Formatters.DEFAULT_CURRENCY_CODE },
            status = doc.stringField("status", "pending"),
            note = doc.getString("note")?.takeIf { it.isNotBlank() },
            createdByUid = doc.stringField("createdByUid"),
            createdAt = doc.timestampIso("createdAt"),
            confirmedAt = doc.timestampIso("confirmedAt")
        )
    }

    fun toItineraryItem(doc: DocumentSnapshot): ItineraryItem {
        return ItineraryItem(
            id = doc.id,
            dayNumber = doc.intField("dayNumber", 1),
            title = doc.stringField("title"),
            description = doc.stringField("description"),
            location = doc.stringField("location"),
            startTime = doc.stringField("startTime"),
            durationMinutes = doc.intField("durationMinutes", 60),
            type = doc.stringField("type", "place"),
            status = doc.stringField("status", "planned"),
            order = doc.intField("order", 0),
            latitude = doc.nullableDoubleField("latitude"),
            longitude = doc.nullableDoubleField("longitude")
        )
    }

    fun toAnnouncement(doc: DocumentSnapshot): GroupAnnouncement {
        return GroupAnnouncement(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            title = doc.stringField("title"),
            description = doc.stringField("description"),
            priority = doc.stringField("priority", "normal"),
            pinned = doc.boolField("pinned", false),
            createdByUid = doc.stringField("createdByUid"),
            createdByName = doc.stringField("createdByName", "Leader"),
            readByUids = doc.stringListField("readByUids"),
            createdAt = doc.timestampIso("createdAt"),
            updatedAt = doc.timestampIso("updatedAt")
        )
    }

    fun toTask(doc: DocumentSnapshot): GroupTask {
        return GroupTask(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            title = doc.stringField("title"),
            description = doc.stringField("description"),
            assignedToUid = doc.stringField("assignedToUid"),
            assignedToName = doc.stringField("assignedToName", "Member"),
            createdByUid = doc.stringField("createdByUid"),
            createdByName = doc.stringField("createdByName", "Leader"),
            dueDate = doc.stringField("dueDate"),
            priority = doc.stringField("priority", "medium"),
            status = doc.stringField("status", "pending"),
            createdAt = doc.timestampIso("createdAt"),
            updatedAt = doc.timestampIso("updatedAt")
        )
    }

    fun toEmergencyContact(doc: DocumentSnapshot): EmergencyContact {
        return EmergencyContact(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            name = doc.stringField("name"),
            relationship = doc.stringField("relationship"),
            phoneNumber = doc.stringField("phoneNumber"),
            description = doc.stringField("description"),
            isPrimary = doc.boolField("isPrimary", false),
            createdByUid = doc.stringField("createdByUid"),
            createdAt = doc.timestampIso("createdAt")
        )
    }

    fun toMovement(doc: DocumentSnapshot): MovementRecord {
        return MovementRecord(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            origin = doc.stringField("origin"),
            destination = doc.stringField("destination"),
            status = doc.stringField("status", "ongoing"),
            startedByName = doc.stringField("startedByName", "Leader"),
            startedAt = doc.timestampIso("createdAt"),
            endedAt = doc.timestampIso("endedAt"),
            notes = doc.getString("notes")?.takeIf { it.isNotBlank() },
            originItineraryItemId = doc.getString("originItineraryItemId")?.takeIf { it.isNotBlank() },
            destinationItineraryItemId = doc.getString("destinationItineraryItemId")?.takeIf { it.isNotBlank() },
            itineraryDay = doc.getLong("itineraryDay")?.toInt(),
            destinationTitle = doc.getString("destinationTitle")?.takeIf { it.isNotBlank() },
            destinationPlannedTime = doc.getString("destinationPlannedTime")?.takeIf { it.isNotBlank() },
            estimatedDistanceKm = doc.getDouble("estimatedDistanceKm"),
            estimatedDurationMinutes = doc.getLong("estimatedDurationMinutes")?.toInt(),
            originLatitude = doc.getDouble("originLatitude"),
            originLongitude = doc.getDouble("originLongitude"),
            destinationLatitude = doc.getDouble("destinationLatitude"),
            destinationLongitude = doc.getDouble("destinationLongitude")
        )
    }

    fun toChatMessage(doc: DocumentSnapshot): ChatMessage {
        return ChatMessage(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            senderId = doc.stringField("senderId"),
            senderName = doc.stringField("senderName", "Traveler"),
            content = doc.stringField("content"),
            createdAt = doc.timestampIso("createdAt")
        )
    }

    fun toPoll(doc: DocumentSnapshot, currentUid: String): Poll {
        val voterUids = doc.stringListField("voterUids")
        val rawOptions = doc.get("options") as? List<*> ?: emptyList<Any>()
        val parsedOptions = rawOptions.mapIndexedNotNull { idx, item ->
            val map = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val optId = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: "opt_$idx"
            val text = (map["text"] as? String).orEmpty()
            val optVoters = (map["voterUids"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            PollOption(
                id = optId,
                text = text,
                voteCount = optVoters.size,
                votedByMe = currentUid in optVoters,
                voterUids = optVoters
            )
        }
        val totalVotes = parsedOptions.sumOf { it.voteCount }
        return Poll(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            question = doc.stringField("question"),
            status = doc.stringField("status", "open"),
            allowMultiple = doc.boolField("allowMultiple", false),
            createdByUid = doc.stringField("createdByUid"),
            createdByName = doc.stringField("createdByName", "Traveler"),
            createdAt = doc.timestampIso("createdAt"),
            closesAtMillis = doc.longField("closesAtMillis", 0L),
            resultsVisibility = doc.stringField("resultsVisibility", PollResultsVisibility.ALWAYS.apiValue),
            totalVotes = totalVotes,
            userHasVoted = currentUid in voterUids || parsedOptions.any { it.votedByMe },
            options = parsedOptions
        )
    }

    /**
     * Combines legacy embedded option.voterUids with per-user vote documents stored under
     * polls/{pollId}/votes/{uid}. Subcollection vote documents take precedence per uid so
     * users can change their votes cleanly while old polls remain readable.
     */
    fun mergePollWithVotes(
        basePoll: Poll,
        subcollectionVotes: Map<String, List<String>>,
        currentUid: String
    ): Poll {
        if (subcollectionVotes.isEmpty()) return basePoll
        val mergedOptions = basePoll.options.map { opt ->
            val embeddedMinusOverridden = opt.voterUids.filter { it !in subcollectionVotes }
            val subVoters = subcollectionVotes.entries
                .filter { (_, chosenIds) -> opt.id in chosenIds }
                .map { it.key }
            val combinedVoters = (embeddedMinusOverridden + subVoters).distinct()
            opt.copy(
                voteCount = combinedVoters.size,
                votedByMe = currentUid in combinedVoters,
                voterUids = combinedVoters
            )
        }
        val userVotedInSubcollection = subcollectionVotes[currentUid]?.isNotEmpty() == true
        return basePoll.copy(
            totalVotes = mergedOptions.sumOf { it.voteCount },
            userHasVoted = userVotedInSubcollection ||
                (currentUid !in subcollectionVotes && basePoll.userHasVoted) ||
                mergedOptions.any { it.votedByMe },
            options = mergedOptions
        )
    }

    fun toActivityLog(doc: DocumentSnapshot): ActivityLog {
        return ActivityLog(
            id = doc.id,
            groupId = doc.stringField("groupId"),
            groupName = doc.stringField("groupName"),
            type = doc.stringField("type", "general"),
            userName = doc.stringField("userName", "Traveler"),
            description = doc.stringField("description"),
            createdAt = doc.timestampIso("createdAt")
        )
    }
}
