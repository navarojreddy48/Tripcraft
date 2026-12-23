package com.example.data.firebase

import com.example.data.models.AnnouncementPriority
import com.example.data.models.EmergencyContact
import com.example.data.models.ExpenseComment
import com.example.data.models.ExpenseReceipt
import com.example.data.models.GroupAnnouncement
import com.example.data.models.GroupTask
import com.example.data.models.ReceiptAttachmentDraft
import com.example.data.models.TaskPriority
import com.example.data.models.TaskStatus
import com.example.data.models.TripBudget
import com.example.data.models.UserProfile
import com.example.utils.Formatters
import com.example.utils.TravelFinanceCalculator
import com.example.data.firebase.FirestoreWriteHelper.awaitWriteOrQueue
import com.example.data.firebase.FirestoreWriteHelper.getOfflineSafe
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Modular Firestore handler for Trip Budgets, Expense Receipts, Expense Comments,
 * Group Announcements, Task Assignments, Emergency Contacts, Trip Completion,
 * and deduplicated group notifications.
 */
internal class FirebaseGroupFeaturesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val profileFetcher: suspend (String) -> UserProfile,
    private val activityLogger: suspend (String, String, String, String, String) -> Unit
) {

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in with Google first.")

    // --- Real-Time Subcollection Streams ---

    fun observeGroupBudget(groupId: String): Flow<TripBudget?> {
        return db.collection("groups").document(groupId)
            .collection("budgets").document("summary")
            .snapshots()
            .map { FirestoreDocumentMappers.toTripBudget(it) }
    }

    fun observeGroupAnnouncements(groupId: String): Flow<List<GroupAnnouncement>> {
        return db.collection("groups").document(groupId)
            .collection("announcements")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toAnnouncement(it) }
                    .sortedWith(
                        compareByDescending<GroupAnnouncement> { it.pinned }
                            .thenByDescending { it.createdAt.orEmpty() }
                    )
            }
    }

    fun observeGroupTasks(groupId: String): Flow<List<GroupTask>> {
        return db.collection("groups").document(groupId)
            .collection("tasks")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toTask(it) }
                    .sortedWith(
                        compareBy<GroupTask> {
                            when (it.parsedStatus) {
                                TaskStatus.IN_PROGRESS -> 0
                                TaskStatus.PENDING -> 1
                                TaskStatus.COMPLETED -> 2
                                TaskStatus.CANCELLED -> 3
                            }
                        }.thenByDescending { it.createdAt.orEmpty() }
                    )
            }
    }

    fun observeGroupEmergencyContacts(groupId: String): Flow<List<EmergencyContact>> {
        return db.collection("groups").document(groupId)
            .collection("emergencyContacts")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toEmergencyContact(it) }
                    .sortedWith(
                        compareByDescending<EmergencyContact> { it.isPrimary }
                            .thenBy { it.name.lowercase() }
                    )
            }
    }

    fun observeExpenseComments(groupId: String, expenseId: String): Flow<List<ExpenseComment>> {
        return db.collection("groups").document(groupId)
            .collection("expenses").document(expenseId)
            .collection("comments")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toExpenseComment(it) }
                    .sortedBy { it.createdAt.orEmpty() }
            }
    }

    // --- Trip Completion (Trip History) ---

    suspend fun setTripCompleted(groupId: String, completed: Boolean): Result<Unit> {
        val path = "groups/$groupId"
        return try {
            val uid = requireUid()
            val profile = profileFetcher(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            val updates = mutableMapOf<String, Any?>(
                "status" to if (completed) "completed" else "active",
                "reopened" to !completed,
                "completedAt" to if (completed) FieldValue.serverTimestamp() else null,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            groupRef.update(updates).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            activityLogger(
                groupId,
                groupName,
                "group",
                profile.name,
                if (completed) "Marked trip as Completed (archived to Trip History)" else "Reopened trip as Active"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    // --- Budgets & Deduplicated Threshold Alerts ---

    suspend fun getGroupBudgetSnapshot(groupId: String): Result<TripBudget?> {
        val path = "groups/$groupId/budgets/summary"
        return try {
            requireUid()
            val ref = db.collection("groups").document(groupId).collection("budgets").document("summary")
            val snap = if (FirestoreWriteHelper.isOnline()) {
                runCatching { ref.get().await() }.getOrElse { ref.get(Source.CACHE).await() }
            } else {
                ref.get(Source.CACHE).await()
            }
            Result.success(if (snap.exists()) FirestoreDocumentMappers.toTripBudget(snap) else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.GET, path), e))
        }
    }

    suspend fun saveTripBudget(
        groupId: String,
        totalBudget: Double,
        memberLimits: Map<String, Double>,
        preserveMemberLimits: Boolean = false
    ): Result<Unit> {
        val path = "groups/$groupId/budgets/summary"
        return try {
            val uid = requireUid()
            val profile = profileFetcher(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            val budgetRef = groupRef.collection("budgets").document("summary")
            val existing = if (preserveMemberLimits && FirestoreWriteHelper.isOnline()) {
                budgetRef.get().await()
            } else {
                budgetRef.getOfflineSafe()
            }

            val cleanTotal = TravelFinanceCalculator.fromPaise(TravelFinanceCalculator.toPaise(totalBudget.coerceAtLeast(0.0)))

            if (existing == null || !existing.exists()) {
                val sanitizedLimits = memberLimits
                    .filterValues { it >= 0.0 }
                    .mapValues { (_, v) -> TravelFinanceCalculator.fromPaise(TravelFinanceCalculator.toPaise(v)) }
                budgetRef.set(
                    mapOf(
                        "groupId" to groupId,
                        "totalBudget" to cleanTotal,
                        "currency" to Formatters.DEFAULT_CURRENCY_CODE,
                        "memberLimits" to sanitizedLimits,
                        "notifiedThresholds" to emptyList<String>(),
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitWriteOrQueue(OperationType.CREATE, path, notifyQueuedEvent = true)
            } else {
                val effectiveLimits: Map<String, Double> = if (preserveMemberLimits) {
                    val existingRaw = existing.get("memberLimits") as? Map<*, *>
                    existingRaw?.entries
                        ?.mapNotNull { (k, v) ->
                            val uidKey = k as? String ?: return@mapNotNull null
                            val numVal = (v as? Number)?.toDouble() ?: return@mapNotNull null
                            if (numVal >= 0.0) {
                                uidKey to TravelFinanceCalculator.fromPaise(TravelFinanceCalculator.toPaise(numVal))
                            } else null
                        }?.toMap().orEmpty()
                } else {
                    memberLimits
                        .filterValues { it >= 0.0 }
                        .mapValues { (_, v) -> TravelFinanceCalculator.fromPaise(TravelFinanceCalculator.toPaise(v)) }
                }

                // Reset notifiedThresholds when the overall budget amount changes so thresholds re-evaluate accurately
                val oldBudget = (existing.get("totalBudget") as? Number)?.toDouble() ?: 0.0
                val keptThresholds = if (TravelFinanceCalculator.toPaise(oldBudget) == TravelFinanceCalculator.toPaise(cleanTotal)) {
                    (existing.get("notifiedThresholds") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                } else {
                    emptyList()
                }
                budgetRef.update(
                    mapOf(
                        "totalBudget" to cleanTotal,
                        "currency" to Formatters.DEFAULT_CURRENCY_CODE,
                        "memberLimits" to effectiveLimits,
                        "notifiedThresholds" to keptThresholds,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            }

            activityLogger(
                groupId,
                groupName,
                "budget",
                profile.name,
                "Set trip budget to ${Formatters.formatCurrency(cleanTotal, Formatters.DEFAULT_CURRENCY_CODE)}"
            )
            if (FirestoreWriteHelper.isOnline()) {
                evaluateAndDispatchBudgetAlerts(groupId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.WRITE, path), e))
        }
    }

    /**
     * Checks approved spending against group budget thresholds (75%, 90%, 100%) and dispatches
     * deduplicated notifications to group members only when a new threshold is crossed.
     */
    suspend fun evaluateAndDispatchBudgetAlerts(groupId: String) {
        runCatching {
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = groupRef.get().await()
            if (!groupSnap.exists()) return
            val groupName = groupSnap.getString("name").orEmpty()
            val memberUids = (groupSnap.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: return
            val budgetRef = groupRef.collection("budgets").document("summary")
            val budgetSnap = budgetRef.get().await()
            val budget = FirestoreDocumentMappers.toTripBudget(budgetSnap) ?: return
            if (budget.totalBudget <= 0.0) return

            val expenses = groupRef.collection("expenses").get().await().documents
                .map { FirestoreDocumentMappers.toExpense(it) }
            val summary = TravelFinanceCalculator.computeBudgetSummary(budget, emptyList(), expenses)
            val newlyCrossed = TravelFinanceCalculator.newlyCrossedThresholds(
                summary.utilizationPercent,
                budget.notifiedThresholds
            )
            if (newlyCrossed.isEmpty()) return

            val highest = newlyCrossed.last()
            val updatedNotified = (budget.notifiedThresholds + newlyCrossed).distinct()
            budgetRef.update(
                mapOf(
                    "notifiedThresholds" to updatedNotified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val title = when (highest) {
                "100" -> "Budget Exceeded: $groupName"
                "90" -> "90% Trip Budget Used: $groupName"
                else -> "75% Trip Budget Used: $groupName"
            }
            val msg = "Approved spend is ${Formatters.formatCurrency(summary.totalApprovedSpent)} of ${Formatters.formatCurrency(summary.totalBudget)} (${summary.utilizationPercent.toInt()}%)."
            notifyGroupMembers(
                memberUids = memberUids,
                type = "budget",
                title = title,
                message = msg,
                groupId = groupId
            )
        }
    }

    // --- Receipts ---

    suspend fun uploadReceiptDocument(
        groupId: String,
        expenseId: String,
        draft: ReceiptAttachmentDraft
    ): String {
        val uid = requireUid()
        val receiptRef = db.collection("groups").document(groupId).collection("receipts").document()
        receiptRef.set(
            mapOf(
                "groupId" to groupId,
                "expenseId" to expenseId,
                "fileName" to draft.fileName,
                "mimeType" to draft.mimeType,
                "sizeBytes" to draft.sizeBytes,
                "dataBase64" to draft.dataBase64,
                "uploadedByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).awaitWriteOrQueue(OperationType.CREATE, "groups/$groupId/receipts/${receiptRef.id}", notifyQueuedEvent = false)
        return receiptRef.id
    }

    suspend fun fetchReceipt(groupId: String, receiptId: String): Result<ExpenseReceipt> {
        val path = "groups/$groupId/receipts/$receiptId"
        return try {
            requireUid()
            val snap = db.collection("groups").document(groupId)
                .collection("receipts").document(receiptId)
                .get()
                .await()
            val parsed = FirestoreDocumentMappers.toExpenseReceipt(snap)
                ?: return Result.failure(IllegalStateException("Receipt could not be found."))
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.GET, path), e))
        }
    }

    suspend fun replaceExpenseReceipt(
        groupId: String,
        expenseId: String,
        existingReceiptId: String?,
        draft: ReceiptAttachmentDraft
    ): Result<Unit> {
        val path = "groups/$groupId/expenses/$expenseId"
        return try {
            val uid = requireUid()
            val groupRef = db.collection("groups").document(groupId)
            val newReceiptId = uploadReceiptDocument(groupId, expenseId, draft)
            groupRef.collection("expenses").document(expenseId).update(
                mapOf(
                    "receiptId" to newReceiptId,
                    "receiptFileName" to draft.fileName,
                    "receiptMimeType" to draft.mimeType,
                    "receiptSizeBytes" to draft.sizeBytes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            if (!existingReceiptId.isNullOrBlank()) {
                runCatching {
                    groupRef.collection("receipts").document(existingReceiptId).delete()
                        .awaitWriteOrQueue(OperationType.DELETE, "groups/$groupId/receipts/$existingReceiptId")
                }
            }
            val profile = profileFetcher(uid)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            activityLogger(groupId, groupName, "expense", profile.name, "Attached receipt \"${draft.fileName}\"")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    suspend fun removeExpenseReceipt(groupId: String, expenseId: String, receiptId: String): Result<Unit> {
        val path = "groups/$groupId/expenses/$expenseId"
        return try {
            requireUid()
            val groupRef = db.collection("groups").document(groupId)
            groupRef.collection("expenses").document(expenseId).update(
                mapOf(
                    "receiptId" to null,
                    "receiptFileName" to null,
                    "receiptMimeType" to null,
                    "receiptSizeBytes" to null,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            runCatching {
                groupRef.collection("receipts").document(receiptId).delete()
                    .awaitWriteOrQueue(OperationType.DELETE, "groups/$groupId/receipts/$receiptId")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    // --- Expense Comments ---

    suspend fun addExpenseComment(groupId: String, expenseId: String, text: String): Result<ExpenseComment> {
        val path = "groups/$groupId/expenses/$expenseId/comments"
        return try {
            val uid = requireUid()
            val profile = profileFetcher(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = groupRef.getOfflineSafe()
            val memberUids = (groupSnap?.get("memberUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            val expSnap = groupRef.collection("expenses").document(expenseId).getOfflineSafe()
            val expDesc = expSnap?.getString("description").orEmpty().ifBlank { "an expense" }

            val commentRef = groupRef.collection("expenses").document(expenseId).collection("comments").document()
            val cleanText = text.trim().take(1000)
            commentRef.set(
                mapOf(
                    "groupId" to groupId,
                    "expenseId" to expenseId,
                    "senderId" to uid,
                    "senderName" to profile.name,
                    "text" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.CREATE, path, notifyQueuedEvent = true)

            notifyGroupMembers(
                memberUids = memberUids.filter { it != uid },
                type = "expense",
                title = "New comment on $expDesc",
                message = "${profile.name}: ${cleanText.take(120)}",
                groupId = groupId
            )
            Result.success(
                ExpenseComment(
                    id = commentRef.id,
                    groupId = groupId,
                    expenseId = expenseId,
                    senderId = uid,
                    senderName = profile.name,
                    text = cleanText
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    suspend fun updateExpenseComment(groupId: String, expenseId: String, commentId: String, text: String): Result<Unit> {
        val path = "groups/$groupId/expenses/$expenseId/comments/$commentId"
        return try {
            requireUid()
            db.collection("groups").document(groupId)
                .collection("expenses").document(expenseId)
                .collection("comments").document(commentId)
                .update(mapOf("text" to text.trim().take(1000), "updatedAt" to FieldValue.serverTimestamp()))
                .awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    suspend fun deleteExpenseComment(groupId: String, expenseId: String, commentId: String): Result<Unit> {
        val path = "groups/$groupId/expenses/$expenseId/comments/$commentId"
        return try {
            requireUid()
            db.collection("groups").document(groupId)
                .collection("expenses").document(expenseId)
                .collection("comments").document(commentId)
                .delete()
                .awaitWriteOrQueue(OperationType.DELETE, path, notifyQueuedEvent = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    // --- Announcements ---

    suspend fun createAnnouncement(
        groupId: String,
        title: String,
        description: String,
        priority: AnnouncementPriority,
        pinned: Boolean
    ): Result<Unit> {
        val path = "groups/$groupId/announcements"
        return try {
            val uid = requireUid()
            val profile = profileFetcher(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = groupRef.getOfflineSafe()
            val groupName = groupSnap?.getString("name").orEmpty()
            val memberUids = (groupSnap?.get("memberUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()

            val safeTitle = title.trim().take(140).ifBlank { "Group Announcement" }
            val safeDesc = description.trim().take(1500).ifBlank { safeTitle }
            groupRef.collection("announcements").document().set(
                mapOf(
                    "groupId" to groupId,
                    "title" to safeTitle,
                    "description" to safeDesc,
                    "priority" to priority.apiValue,
                    "pinned" to pinned,
                    "createdByUid" to uid,
                    "createdByName" to profile.name.take(80),
                    "readByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.CREATE, path, notifyQueuedEvent = true)

            activityLogger(groupId, groupName, "announcement", profile.name, "Posted announcement: \"${title.trim()}\"")
            if (pinned || priority.isImportant()) {
                notifyGroupMembers(
                    memberUids = memberUids.filter { it != uid },
                    type = "announcement",
                    title = "${if (priority == AnnouncementPriority.URGENT) "Urgent: " else ""}${title.trim()}",
                    message = description.trim().take(200),
                    groupId = groupId
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    suspend fun updateAnnouncement(
        groupId: String,
        announcementId: String,
        title: String,
        description: String,
        priority: AnnouncementPriority,
        pinned: Boolean
    ): Result<Unit> {
        val path = "groups/$groupId/announcements/$announcementId"
        return try {
            requireUid()
            val safeTitle = title.trim().take(140).ifBlank { "Group Announcement" }
            val safeDesc = description.trim().take(1500).ifBlank { safeTitle }
            db.collection("groups").document(groupId)
                .collection("announcements").document(announcementId)
                .update(
                    mapOf(
                        "title" to safeTitle,
                        "description" to safeDesc,
                        "priority" to priority.apiValue,
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    suspend fun deleteAnnouncement(groupId: String, announcementId: String): Result<Unit> {
        val path = "groups/$groupId/announcements/$announcementId"
        return try {
            requireUid()
            db.collection("groups").document(groupId)
                .collection("announcements").document(announcementId)
                .delete()
                .awaitWriteOrQueue(OperationType.DELETE, path, notifyQueuedEvent = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    suspend fun markAnnouncementRead(groupId: String, announcementId: String): Result<Unit> {
        val path = "groups/$groupId/announcements/$announcementId"
        return try {
            val uid = requireUid()
            db.collection("groups").document(groupId)
                .collection("announcements").document(announcementId)
                .update(
                    mapOf(
                        "readByUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    // --- Tasks ---

    suspend fun createTask(
        groupId: String,
        title: String,
        description: String,
        assignedToUid: String,
        assignedToName: String,
        dueDate: String,
        priority: TaskPriority
    ): Result<Unit> {
        val path = "groups/$groupId/tasks"
        return try {
            val uid = requireUid()
            val profile = profileFetcher(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()

            groupRef.collection("tasks").document().set(
                mapOf(
                    "groupId" to groupId,
                    "title" to title.trim().take(140),
                    "description" to description.trim().take(1000),
                    "assignedToUid" to assignedToUid,
                    "assignedToName" to assignedToName.trim().ifBlank { "Member" },
                    "createdByUid" to uid,
                    "createdByName" to profile.name,
                    "dueDate" to dueDate.trim().take(40),
                    "priority" to priority.apiValue,
                    "status" to TaskStatus.PENDING.apiValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.CREATE, path, notifyQueuedEvent = true)

            activityLogger(groupId, groupName, "task", profile.name, "Assigned task \"${title.trim()}\" to $assignedToName")
            if (assignedToUid != uid) {
                notifyGroupMembers(
                    memberUids = listOf(assignedToUid),
                    type = "task",
                    title = "Task Assigned: ${title.trim()}",
                    message = "${profile.name} assigned you a ${priority.label.lowercase()} priority task in $groupName.",
                    groupId = groupId
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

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
    ): Result<Unit> {
        val path = "groups/$groupId/tasks/$taskId"
        return try {
            requireUid()
            db.collection("groups").document(groupId)
                .collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "title" to title.trim().take(140),
                        "description" to description.trim().take(1000),
                        "assignedToUid" to assignedToUid,
                        "assignedToName" to assignedToName.trim().ifBlank { "Member" },
                        "dueDate" to dueDate.trim().take(40),
                        "priority" to priority.apiValue,
                        "status" to status.apiValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    suspend fun updateTaskStatus(groupId: String, taskId: String, status: TaskStatus): Result<Unit> {
        val path = "groups/$groupId/tasks/$taskId"
        return try {
            val uid = requireUid()
            val profile = profileFetcher(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            groupRef.collection("tasks").document(taskId).update(
                mapOf(
                    "status" to status.apiValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            activityLogger(groupId, groupName, "task", profile.name, "Updated task status to ${status.label}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    suspend fun deleteTask(groupId: String, taskId: String): Result<Unit> {
        val path = "groups/$groupId/tasks/$taskId"
        return try {
            requireUid()
            db.collection("groups").document(groupId).collection("tasks").document(taskId).delete()
                .awaitWriteOrQueue(OperationType.DELETE, path, notifyQueuedEvent = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    // --- Emergency Contacts ---

    suspend fun addEmergencyContact(
        groupId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        description: String,
        isPrimary: Boolean
    ): Result<Unit> {
        val path = "groups/$groupId/emergencyContacts"
        return try {
            val uid = requireUid()
            val profile = profileFetcher(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            val safeName = name.trim().take(100)
            val safePhone = phoneNumber.trim().take(32)
            if (safeName.isBlank() || safePhone.length < 3) {
                return Result.failure(IllegalArgumentException("Enter a valid contact name and phone number (at least 3 digits)."))
            }
            groupRef.collection("emergencyContacts").document().set(
                mapOf(
                    "groupId" to groupId,
                    "name" to safeName,
                    "relationship" to relationship.trim().take(80).ifBlank { "Emergency Contact" },
                    "phoneNumber" to safePhone,
                    "description" to description.trim().take(300),
                    "isPrimary" to isPrimary,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.CREATE, path, notifyQueuedEvent = true)
            activityLogger(groupId, groupName, "emergency", profile.name, "Added emergency contact \"${name.trim()}\"")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    suspend fun updateEmergencyContact(
        groupId: String,
        contactId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        description: String,
        isPrimary: Boolean
    ): Result<Unit> {
        val path = "groups/$groupId/emergencyContacts/$contactId"
        return try {
            requireUid()
            val safeName = name.trim().take(100)
            val safePhone = phoneNumber.trim().take(32)
            if (safeName.isBlank() || safePhone.length < 3) {
                return Result.failure(IllegalArgumentException("Enter a valid contact name and phone number (at least 3 digits)."))
            }
            db.collection("groups").document(groupId)
                .collection("emergencyContacts").document(contactId)
                .update(
                    mapOf(
                        "name" to safeName,
                        "relationship" to relationship.trim().take(80).ifBlank { "Emergency Contact" },
                        "phoneNumber" to safePhone,
                        "description" to description.trim().take(300),
                        "isPrimary" to isPrimary,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    suspend fun deleteEmergencyContact(groupId: String, contactId: String): Result<Unit> {
        val path = "groups/$groupId/emergencyContacts/$contactId"
        return try {
            requireUid()
            db.collection("groups").document(groupId)
                .collection("emergencyContacts").document(contactId)
                .delete()
                .awaitWriteOrQueue(OperationType.DELETE, path, notifyQueuedEvent = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    // --- Shared Co-Member Notification Delivery ---

    suspend fun notifyGroupMembers(
        memberUids: List<String>,
        type: String,
        title: String,
        message: String,
        groupId: String
    ) {
        for (targetUid in memberUids.distinct()) {
            if (!FirestoreWriteHelper.isOnline()) {
                runCatching {
                    db.collection("users").document(targetUid).collection("notifications").document().set(
                        mapOf(
                            "type" to type,
                            "title" to title.take(120),
                            "message" to message.take(500),
                            "groupId" to groupId,
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                continue
            }
            runCatching {
                db.collection("users").document(targetUid).collection("notifications").add(
                    mapOf(
                        "type" to type,
                        "title" to title.take(120),
                        "message" to message.take(500),
                        "groupId" to groupId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }
}
