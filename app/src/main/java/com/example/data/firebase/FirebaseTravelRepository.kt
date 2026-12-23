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
import com.example.data.models.ItineraryItemType
import com.example.data.models.MovementRecord
import com.example.data.models.Poll
import com.example.data.models.PollResultsVisibility
import com.example.data.models.ReceiptAttachmentDraft
import com.example.data.models.Settlement
import com.example.data.models.SplitType
import com.example.data.models.StartMovementRequest
import com.example.data.models.SyncStatusMetadata
import com.example.data.models.TaskPriority
import com.example.data.models.TaskStatus
import com.example.data.models.TravelGroup
import com.example.data.models.TripBudget
import com.example.data.models.UpdateGroupRequest
import com.example.data.models.UpdateItineraryItemRequest
import com.example.data.models.UserProfile
import com.example.utils.Formatters
import com.example.utils.TravelFinanceCalculator
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SnapshotMetadata
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import com.example.data.firebase.FirestoreWriteHelper.awaitWriteOrQueue
import com.example.data.firebase.FirestoreWriteHelper.getOfflineSafe
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

class FirebaseTravelRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : TravelDataRepository {

    private val _syncStatus = MutableStateFlow(SyncStatusMetadata())
    override val syncStatus: StateFlow<SyncStatusMetadata> = _syncStatus.asStateFlow()

    // Tracks each active listener's latest metadata so a single newly attached listener
    // cannot leave global syncStatus permanently stuck on isFromCache = true.
    private val activeStreamMetadata = ConcurrentHashMap<String, SnapshotMetadata>()

    private val features = FirebaseGroupFeaturesRepository(
        db = db,
        auth = auth,
        profileFetcher = { uid -> fetchCurrentUserProfileOrFallback(uid) },
        activityLogger = { groupId, groupName, type, userName, description ->
            logActivity(groupId, groupName, type, userName, description)
        }
    )

    private fun recordSnapshotMetadata(streamKey: String, metadata: SnapshotMetadata) {
        activeStreamMetadata[streamKey] = metadata
        recomputeSyncStatus(justSyncedFromServer = !metadata.isFromCache)
    }

    private fun clearSnapshotMetadata(streamKey: String) {
        activeStreamMetadata.remove(streamKey)
        recomputeSyncStatus(justSyncedFromServer = false)
    }

    private fun recomputeSyncStatus(justSyncedFromServer: Boolean) {
        val current = _syncStatus.value
        val snapshots = activeStreamMetadata.values
        val anyPendingWrites = snapshots.any { it.hasPendingWrites() }
        // Consider the app on cached-only data only if NO active listener has confirmed server sync.
        val allFromCache = snapshots.isNotEmpty() && snapshots.all { it.isFromCache }
        val lastSynced = if (justSyncedFromServer) System.currentTimeMillis() else current.lastSyncedMillis
        _syncStatus.value = SyncStatusMetadata(
            isFromCache = allFromCache,
            hasPendingWrites = anyPendingWrites,
            lastSyncedMillis = lastSynced
        )
    }

    private suspend fun getDocumentServerFirst(ref: DocumentReference): DocumentSnapshot {
        if (!FirestoreWriteHelper.isOnline()) {
            return ref.get(Source.CACHE).await()
        }
        return runCatching { ref.get(Source.SERVER).await() }
            .getOrElse { ref.get(Source.CACHE).await() }
    }

    private suspend fun getQueryOfflineSafe(query: com.google.firebase.firestore.Query): com.google.firebase.firestore.QuerySnapshot {
        return if (FirestoreWriteHelper.isOnline()) {
            runCatching { query.get().await() }
                .getOrElse { query.get(Source.CACHE).await() }
        } else {
            query.get(Source.CACHE).await()
        }
    }

    override fun currentUserId(): String? = auth.currentUser?.uid

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in with Google first.")

    private fun currentDisplayName(): String {
        val user = auth.currentUser
        return user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "Traveler"
    }

    private fun currentEmail(): String = auth.currentUser?.email.orEmpty().ifBlank { "traveler@example.com" }

    private fun currentPhotoUrl(): String? = auth.currentUser?.photoUrl?.toString()?.takeIf { it.isNotBlank() }

    // --- User Profile ---

    override suspend fun ensureUserProfileExists(): Result<UserProfile> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated."))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.getOfflineSafe()
            if (snap != null && snap.exists()) {
                val existing = FirestoreDocumentMappers.toUserProfile(snap)
                    ?: UserProfile(id = uid, name = currentDisplayName(), email = currentEmail())
                Result.success(existing)
            } else {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "name" to currentDisplayName(),
                    "email" to currentEmail(),
                    "avatarUrl" to currentPhotoUrl(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).awaitWriteOrQueue(OperationType.CREATE, path, notifyQueuedEvent = false)
                // Create a welcome notification for the new traveler
                createSelfNotification(
                    type = "general",
                    title = "Welcome to Travel Planner",
                    message = "Your cloud workspace is live. Create a travel group or join with an invite code.",
                    groupId = null
                )
                Result.success(
                    UserProfile(
                        id = uid,
                        name = currentDisplayName(),
                        email = currentEmail(),
                        avatarUrl = currentPhotoUrl()
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.WRITE, path), e))
        }
    }

    override fun observeUserProfile(): Flow<UserProfile?> {
        val uid = auth.currentUser?.uid ?: return flowOf(null)
        return db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                FirestoreDocumentMappers.toUserProfile(snap)
                    ?: UserProfile(
                        id = uid,
                        name = currentDisplayName(),
                        email = currentEmail(),
                        avatarUrl = currentPhotoUrl()
                    )
            }
    }

    override suspend fun updateUserProfile(
        name: String,
        phone: String?,
        avatarUrl: String?
    ): Result<UserProfile> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated."))
        val path = "users/$uid"
        return try {
            val trimmedName = name.trim().take(80).ifBlank { currentDisplayName().take(80) }
            val cleanPhone = phone?.trim()?.take(32)?.takeIf { it.isNotBlank() }
            val cleanAvatar = avatarUrl?.trim()?.take(1024)?.takeIf { it.isNotBlank() }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.getOfflineSafe()
            if (existing == null || !existing.exists()) {
                val createPayload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "name" to trimmedName,
                    "email" to currentEmail().take(160),
                    "phone" to (cleanPhone ?: ""),
                    "avatarUrl" to (cleanAvatar ?: currentPhotoUrl()?.take(1024)),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createPayload).awaitWriteOrQueue(OperationType.CREATE, path, notifyQueuedEvent = true)
            } else {
                val updates = mutableMapOf<String, Any?>(
                    "name" to trimmedName,
                    "email" to currentEmail().take(160),
                    "phone" to (cleanPhone ?: ""),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanAvatar != null) updates["avatarUrl"] = cleanAvatar
                docRef.update(updates.filterValues { it != null }).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            }

            Result.success(
                UserProfile(
                    id = uid,
                    name = trimmedName,
                    email = currentEmail(),
                    phone = cleanPhone,
                    avatarUrl = cleanAvatar
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    // --- Notifications ---

    override fun observeNotifications(): Flow<List<AppNotification>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        return db.collection("users").document(uid)
            .collection("notifications")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toNotification(it) }
                    .sortedByDescending { it.createdAt.orEmpty() }
            }
    }

    override suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated."))
        val path = "users/$uid/notifications/$notificationId"
        return try {
            db.collection("users").document(uid)
                .collection("notifications").document(notificationId)
                .update(mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp()))
                .awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun markAllNotificationsRead(): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated."))
        val path = "users/$uid/notifications"
        return try {
            val unread = getQueryOfflineSafe(
                db.collection("users").document(uid)
                    .collection("notifications")
                    .whereEqualTo("read", false)
            )
            if (!unread.isEmpty) {
                val batch = db.batch()
                unread.documents.forEach { doc ->
                    batch.update(doc.reference, mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp()))
                }
                batch.commit().awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = false)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    private suspend fun createSelfNotification(
        type: String,
        title: String,
        message: String,
        groupId: String?
    ) {
        val uid = auth.currentUser?.uid ?: return
        val payload = mapOf<String, Any?>(
            "type" to type,
            "title" to title.take(120),
            "message" to message.take(500),
            "groupId" to groupId,
            "read" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        runCatching {
            val notifRef = db.collection("users").document(uid).collection("notifications").document()
            notifRef.set(payload).awaitWriteOrQueue(
                OperationType.CREATE,
                "users/$uid/notifications/${notifRef.id}",
                notifyQueuedEvent = false
            )
        }
    }

    private suspend fun createNotificationsForUsers(
        recipientUids: Collection<String>,
        actorUid: String,
        type: String,
        title: String,
        message: String,
        groupId: String?
    ) {
        val targets = recipientUids
            .map { it.trim() }
            .filter { it.isNotBlank() && it != actorUid }
            .distinct()
        if (targets.isEmpty()) return
        val payload = mapOf<String, Any?>(
            "type" to type,
            "title" to title.take(120),
            "message" to message.take(500),
            "groupId" to groupId,
            "read" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        targets.forEach { recipientUid ->
            runCatching {
                val notifRef = db.collection("users").document(recipientUid).collection("notifications").document()
                notifRef.set(payload).awaitWriteOrQueue(
                    OperationType.CREATE,
                    "users/$recipientUid/notifications/${notifRef.id}",
                    notifyQueuedEvent = false
                )
            }
        }
    }

    // --- Groups & Members ---

    override fun observeUserGroups(): Flow<List<TravelGroup>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        val streamKey = "user_groups_$uid"
        return db.collection("groups")
            .whereArrayContains("memberUids", uid)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                recordSnapshotMetadata(streamKey, snap.metadata)
                snap.documents
                    .map { FirestoreDocumentMappers.toTravelGroup(it, uid) }
                    .sortedBy { it.startDate }
            }
            .onCompletion { clearSnapshotMetadata(streamKey) }
    }

    override fun observeGroup(groupId: String): Flow<TravelGroup?> {
        val uid = auth.currentUser?.uid ?: return flowOf(null)
        val streamKey = "group_$groupId"
        return db.collection("groups").document(groupId)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                recordSnapshotMetadata(streamKey, snap.metadata)
                if (snap.exists()) FirestoreDocumentMappers.toTravelGroup(snap, uid) else null
            }
            .onCompletion { clearSnapshotMetadata(streamKey) }
    }

    override fun observeGroupMembers(groupId: String): Flow<List<GroupMember>> {
        return db.collection("groups").document(groupId)
            .collection("members")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toGroupMember(it) }
                    .sortedBy {
                        when (it.parsedRole) {
                            GroupRole.ADMIN -> 0
                            GroupRole.CO_ADMIN -> 1
                            GroupRole.MEMBER -> 2
                        }
                    }
            }
    }

    override suspend fun createGroup(request: CreateGroupRequest): Result<TravelGroup> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val path = "groups"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document()
            val groupId = groupRef.id
            val inviteCode = generateUniqueInviteCode()

            val currencyCode = request.currency.ifBlank { Formatters.DEFAULT_CURRENCY_CODE }.take(8)
            val safeName = request.name.trim().take(100)
            val safeDest = request.destination.trim().take(120)
            val safeDesc = request.description.trim().take(500)
            val safeStart = request.startDate.trim().take(32)
            val safeEnd = request.endDate.trim().take(32)
            if (Formatters.isEndDateBeforeStartDate(safeStart, safeEnd)) {
                return Result.failure(IllegalArgumentException("End date cannot be earlier than start date."))
            }
            val validLat = request.destinationLatitude?.takeIf { it in -90.0..90.0 }
            val validLon = request.destinationLongitude?.takeIf { it in -180.0..180.0 }
            val hasCoords = validLat != null && validLon != null
            val groupData = mutableMapOf<String, Any?>(
                "name" to safeName,
                "destination" to safeDest,
                "description" to safeDesc,
                "startDate" to safeStart,
                "endDate" to safeEnd,
                "inviteCode" to inviteCode,
                "currency" to currencyCode,
                "status" to "active",
                "adminUid" to uid,
                "autoApproveExpenses" to false,
                "memberUids" to listOf(uid),
                "coAdminUids" to emptyList<String>(),
                "totalExpenses" to 0.0,
                "pendingApprovalsCount" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).apply {
                if (hasCoords) {
                    put("destinationLatitude", validLat)
                    put("destinationLongitude", validLon)
                }
            }
            val inviteCodeData = mapOf(
                "groupId" to groupId,
                "adminUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val memberData = mapOf<String, Any?>(
                "userId" to uid,
                "name" to profile.name,
                "email" to profile.email,
                "avatarUrl" to profile.avatarUrl,
                "role" to "admin",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            // Write group, invite code lookup, and admin member document atomically in one batch
            val batch = db.batch()
            batch.set(groupRef, groupData)
            batch.set(db.collection("inviteCodes").document(inviteCode), inviteCodeData)
            batch.set(groupRef.collection("members").document(uid), memberData)
            batch.commit().await()

            // 4. Append initial activity & notification
            logActivity(groupId, request.name.trim(), "group", profile.name, "Created travel group \"${request.name.trim()}\"")
            createSelfNotification(
                type = "group",
                title = "Trip Created: ${request.name.trim()}",
                message = "Share invite code $inviteCode so fellow travelers can join.",
                groupId = groupId
            )

            Result.success(
                TravelGroup(
                    id = groupId,
                    name = request.name.trim(),
                    destination = request.destination.trim(),
                    destinationLatitude = validLat.takeIf { hasCoords },
                    destinationLongitude = validLon.takeIf { hasCoords },
                    description = request.description.trim(),
                    startDate = request.startDate.trim(),
                    endDate = request.endDate.trim(),
                    inviteCode = inviteCode,
                    currentUserRole = "admin",
                    autoApproveExpenses = false,
                    memberCount = 1,
                    totalExpenses = 0.0,
                    pendingApprovalsCount = 0,
                    currency = currencyCode,
                    adminUid = uid,
                    memberUids = listOf(uid),
                    coAdminUids = emptyList(),
                    status = "active"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    override suspend fun updateGroup(groupId: String, request: UpdateGroupRequest): Result<Unit> {
        val path = "groups/$groupId"
        return try {
            val uid = requireUid()
            val groupRef = db.collection("groups").document(groupId)
            val snap = groupRef.getOfflineSafe()
                ?: return Result.failure(IllegalStateException("Unable to load trip details. Please try again online."))
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Travel group not found."))
            }
            if (snap.getString("adminUid") != uid) {
                return Result.failure(IllegalAccessException("Only the group Admin can edit trip details."))
            }
            val effectiveStart = request.startDate?.trim()?.take(32) ?: snap.getString("startDate").orEmpty()
            val effectiveEnd = request.endDate?.trim()?.take(32) ?: snap.getString("endDate").orEmpty()
            if (Formatters.isEndDateBeforeStartDate(effectiveStart, effectiveEnd)) {
                return Result.failure(IllegalArgumentException("End date cannot be earlier than start date."))
            }

            val updates = mutableMapOf<String, Any?>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            request.name?.trim()?.take(100)?.let {
                require(it.isNotBlank()) { "Trip name cannot be empty." }
                updates["name"] = it
            }
            request.destination?.trim()?.take(120)?.let {
                require(it.isNotBlank()) { "Destination cannot be empty." }
                updates["destination"] = it
            }
            request.startDate?.trim()?.take(32)?.let {
                require(it.isNotBlank()) { "Start date cannot be empty." }
                updates["startDate"] = it
            }
            request.endDate?.trim()?.take(32)?.let {
                require(it.isNotBlank()) { "End date cannot be empty." }
                updates["endDate"] = it
            }
            request.description?.trim()?.take(500)?.let {
                updates["description"] = it
            }
            if (request.clearDestinationCoordinates) {
                updates["destinationLatitude"] = null
                updates["destinationLongitude"] = null
            } else if (request.destinationLatitude != null && request.destinationLongitude != null) {
                require(request.destinationLatitude in -90.0..90.0 && request.destinationLongitude in -180.0..180.0) {
                    "Destination coordinates are invalid."
                }
                updates["destinationLatitude"] = request.destinationLatitude
                updates["destinationLongitude"] = request.destinationLongitude
            }

            groupRef.update(updates).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            val groupName = (updates["name"] as? String) ?: snap.getString("name").orEmpty()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            logActivity(groupId, groupName, "group", profile.name, "Updated trip details for \"$groupName\"")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun joinGroupByInviteCode(inviteCode: String): Result<TravelGroup> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val code = inviteCode.trim().uppercase()
        val path = "inviteCodes/$code"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val codeSnap = db.collection("inviteCodes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("No travel group found for invite code \"$code\"."))
            }
            val groupId = codeSnap.getString("groupId").orEmpty()
            if (groupId.isBlank()) {
                return Result.failure(IllegalArgumentException("Invalid invitation record."))
            }

            val groupRef = db.collection("groups").document(groupId)
            val memberDocRef = groupRef.collection("members").document(uid)
            val existingGroupTry = runCatching { groupRef.get().await() }.getOrNull()
            val alreadyMember = existingGroupTry?.exists() == true &&
                ((existingGroupTry.get("memberUids") as? List<*>)?.contains(uid) == true)

            var createdMemberDoc = false
            if (!alreadyMember) {
                val batch = db.batch()
                batch.update(
                    groupRef,
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val memberPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "name" to profile.name,
                    "email" to profile.email,
                    "avatarUrl" to profile.avatarUrl,
                    "joinCode" to code,
                    "role" to "member",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(memberDocRef, memberPayload)
                batch.commit().await()
                createdMemberDoc = true
            } else {
                val memberSnap = memberDocRef.get().await()
                if (!memberSnap.exists()) {
                    val isAdmin = existingGroupTry?.getString("adminUid") == uid
                    val memberPayload = mapOf<String, Any?>(
                        "userId" to uid,
                        "name" to profile.name,
                        "email" to profile.email,
                        "avatarUrl" to profile.avatarUrl,
                        "joinCode" to if (isAdmin) null else code,
                        "role" to if (isAdmin) "admin" else "member",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    memberDocRef.set(memberPayload).await()
                    createdMemberDoc = true
                }
            }

            val groupSnap = groupRef.get().await()
            val group = FirestoreDocumentMappers.toTravelGroup(groupSnap, uid)

            if (createdMemberDoc) {
                logActivity(groupId, group.name, "group", profile.name, "${profile.name} joined the trip")
                createNotificationsForUsers(
                    recipientUids = listOf(group.adminUid),
                    actorUid = uid,
                    type = "group",
                    title = "New Member Joined ${group.name}",
                    message = "${profile.name} joined ${group.name}.",
                    groupId = groupId
                )
            }
            Result.success(group)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun updateMemberRole(
        groupId: String,
        targetUserId: String,
        newRole: GroupRole
    ): Result<Unit> {
        val path = "groups/$groupId/members/$targetUserId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = groupRef.getOfflineSafe()
            val groupName = groupSnap?.getString("name").orEmpty()

            val coAdminUpdate = if (newRole == GroupRole.CO_ADMIN) {
                FieldValue.arrayUnion(targetUserId)
            } else {
                FieldValue.arrayRemove(targetUserId)
            }
            groupRef.update(
                mapOf(
                    "coAdminUids" to coAdminUpdate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, "groups/$groupId", notifyQueuedEvent = false)

            groupRef.collection("members").document(targetUserId).update(
                mapOf(
                    "role" to newRole.apiValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)

            logActivity(groupId, groupName, "group", profile.name, "Updated member role to ${newRole.displayLabel}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun resetInviteCode(groupId: String): Result<String> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val path = "groups/$groupId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = getDocumentServerFirst(groupRef)
            val groupName = groupSnap.getString("name").orEmpty()
            val oldCode = groupSnap.getString("inviteCode").orEmpty()
            val adminUid = groupSnap.getString("adminUid").orEmpty()
            if (adminUid != uid) {
                return Result.failure(IllegalStateException("Only the group Admin can reset the invite code."))
            }

            val newCode = generateUniqueInviteCode(excludeCode = oldCode)
            val batch = db.batch()
            batch.update(
                groupRef,
                mapOf(
                    "inviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (oldCode.isNotBlank()) {
                batch.delete(db.collection("inviteCodes").document(oldCode))
            }
            batch.set(
                db.collection("inviteCodes").document(newCode),
                mapOf(
                    "groupId" to groupId,
                    "adminUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            logActivity(groupId, groupName, "group", profile.name, "Reset the group invitation code")
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun removeMember(groupId: String, targetUserId: String): Result<Unit> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val path = "groups/$groupId/members/$targetUserId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = getDocumentServerFirst(groupRef)
            val groupName = groupSnap.getString("name").orEmpty()
            val oldCode = groupSnap.getString("inviteCode").orEmpty()
            val adminUid = groupSnap.getString("adminUid").orEmpty()
            if (adminUid != uid) {
                return Result.failure(IllegalStateException("Only the group Admin can remove members."))
            }

            val newCode = generateUniqueInviteCode(excludeCode = oldCode)
            val batch = db.batch()
            batch.delete(groupRef.collection("members").document(targetUserId))
            batch.update(
                groupRef,
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(targetUserId),
                    "coAdminUids" to FieldValue.arrayRemove(targetUserId),
                    "inviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (oldCode.isNotBlank()) {
                batch.delete(db.collection("inviteCodes").document(oldCode))
            }
            batch.set(
                db.collection("inviteCodes").document(newCode),
                mapOf(
                    "groupId" to groupId,
                    "adminUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            logActivity(groupId, groupName, "group", profile.name, "Removed a member and rotated the invite code")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    override suspend fun leaveGroup(groupId: String): Result<Unit> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val path = "groups/$groupId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = getDocumentServerFirst(groupRef)
            if (!groupSnap.exists()) {
                return Result.failure(IllegalStateException("Trip not found."))
            }
            val groupName = groupSnap.getString("name").orEmpty()
            val adminUid = groupSnap.getString("adminUid").orEmpty()
            if (adminUid == uid) {
                return Result.failure(
                    IllegalStateException("Admins cannot leave the group. Transfer ownership first or delete the group.")
                )
            }
            val membersSnap = groupRef.collection("members").get(Source.SERVER).await()
            val members = membersSnap.documents.map { FirestoreDocumentMappers.toGroupMember(it) }
            val expensesSnap = groupRef.collection("expenses").get(Source.SERVER).await()
            val expenses = expensesSnap.documents.map { FirestoreDocumentMappers.toExpense(it) }
            val settlementsSnap = groupRef.collection("settlements").get(Source.SERVER).await()
            val settlements = settlementsSnap.documents.map { FirestoreDocumentMappers.toSettlement(it) }
            val balances = TravelFinanceCalculator.computeBalances(members, expenses, settlements)
            val eligibility = TravelFinanceCalculator.evaluateLeaveGroupEligibility(
                userId = uid,
                balances = balances,
                expenses = expenses,
                settlements = settlements
            )
            if (!eligibility.canLeave) {
                val currency = groupSnap.getString("currency").orEmpty().ifBlank { Formatters.DEFAULT_CURRENCY_CODE }
                return Result.failure(
                    IllegalStateException(
                        "Cannot leave group yet: " + eligibility.blockingReasons(currency).joinToString(" ")
                    )
                )
            }

            val batch = db.batch()
            batch.delete(groupRef.collection("members").document(uid))
            batch.update(
                groupRef,
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(uid),
                    "coAdminUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            logActivity(groupId, groupName, "group", profile.name, "${profile.name} left the group")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    override suspend fun transferOwnership(groupId: String, newAdminUid: String): Result<Unit> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val path = "groups/$groupId"
        return try {
            val uid = requireUid()
            if (newAdminUid.isBlank() || newAdminUid == uid) {
                return Result.failure(IllegalArgumentException("Select another member to transfer ownership to."))
            }
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = getDocumentServerFirst(groupRef)
            if (!groupSnap.exists()) {
                return Result.failure(IllegalStateException("Trip not found."))
            }
            val adminUid = groupSnap.getString("adminUid").orEmpty()
            if (adminUid != uid) {
                return Result.failure(IllegalStateException("Only the group Admin can transfer ownership."))
            }
            @Suppress("UNCHECKED_CAST")
            val memberUids = (groupSnap.get("memberUids") as? List<*>).orEmpty().mapNotNull { it as? String }
            if (newAdminUid !in memberUids) {
                return Result.failure(IllegalArgumentException("The selected user is not a member of this group."))
            }
            @Suppress("UNCHECKED_CAST")
            val currentCoAdmins = (groupSnap.get("coAdminUids") as? List<*>).orEmpty().mapNotNull { it as? String }
            val updatedCoAdmins = (currentCoAdmins.filterNot { it == newAdminUid } + uid).distinct()
            val oldCode = groupSnap.getString("inviteCode").orEmpty()
            val groupName = groupSnap.getString("name").orEmpty()
            val newCode = generateUniqueInviteCode(excludeCode = oldCode)

            val newAdminDoc = groupRef.collection("members").document(newAdminUid).get(Source.SERVER).await()
            val newAdminName = newAdminDoc.getString("name").orEmpty().ifBlank { "Member" }

            val batch = db.batch()
            batch.update(
                groupRef,
                mapOf(
                    "adminUid" to newAdminUid,
                    "coAdminUids" to updatedCoAdmins,
                    "inviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                groupRef.collection("members").document(newAdminUid),
                mapOf(
                    "role" to GroupRole.ADMIN.apiValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                groupRef.collection("members").document(uid),
                mapOf(
                    "role" to GroupRole.CO_ADMIN.apiValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (oldCode.isNotBlank()) {
                batch.delete(db.collection("inviteCodes").document(oldCode))
            }
            batch.set(
                db.collection("inviteCodes").document(newCode),
                mapOf(
                    "groupId" to groupId,
                    "adminUid" to newAdminUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            logActivity(groupId, groupName, "group", profile.name, "Transferred group ownership to $newAdminName")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun deleteGroup(groupId: String, confirmName: String): Result<Unit> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val path = "groups/$groupId"
        return try {
            val uid = requireUid()
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = getDocumentServerFirst(groupRef)
            if (!groupSnap.exists()) {
                return Result.failure(IllegalStateException("Trip not found."))
            }
            val adminUid = groupSnap.getString("adminUid").orEmpty()
            if (adminUid != uid) {
                return Result.failure(IllegalStateException("Only the group Admin can delete this group."))
            }
            val groupName = groupSnap.getString("name").orEmpty()
            if (confirmName.trim() != groupName.trim()) {
                return Result.failure(IllegalArgumentException("Please type the exact group name to confirm deletion."))
            }
            val inviteCode = groupSnap.getString("inviteCode").orEmpty()

            // Step 1: Mark group as 'deleting' so rules allow cascading removal of immutable subcollections
            groupRef.update(
                mapOf(
                    "status" to "deleting",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val toDelete = mutableListOf<DocumentReference>()

            // Step 2: Gather nested subcollections (expense comments & poll votes)
            val expenseDocs = groupRef.collection("expenses").get(Source.SERVER).await().documents
            expenseDocs.forEach { expDoc ->
                val commentDocs = expDoc.reference.collection("comments").get(Source.SERVER).await().documents
                commentDocs.forEach { toDelete.add(it.reference) }
            }
            val pollDocs = groupRef.collection("polls").get(Source.SERVER).await().documents
            pollDocs.forEach { pollDoc ->
                val voteDocs = pollDoc.reference.collection("votes").get(Source.SERVER).await().documents
                voteDocs.forEach { toDelete.add(it.reference) }
            }

            // Step 3: Gather direct subcollection docs
            expenseDocs.forEach { toDelete.add(it.reference) }
            pollDocs.forEach { toDelete.add(it.reference) }
            val subcollections = listOf(
                "receipts",
                "settlements",
                "itinerary",
                "movements",
                "messages",
                "activities",
                "budgets",
                "announcements",
                "tasks",
                "emergencyContacts"
            )
            subcollections.forEach { colName ->
                val docs = groupRef.collection(colName).get(Source.SERVER).await().documents
                docs.forEach { toDelete.add(it.reference) }
            }

            // Step 4: Gather non-admin member docs (keep admin doc until final batch so admin checks stay valid)
            val memberDocs = groupRef.collection("members").get(Source.SERVER).await().documents
            memberDocs.filter { it.id != adminUid }.forEach { toDelete.add(it.reference) }

            // Commit in safe chunks of <= 400 deletes
            toDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            // Step 5: Final atomic cleanup of invite code, admin member doc, and group doc
            val finalBatch = db.batch()
            if (inviteCode.isNotBlank()) {
                finalBatch.delete(db.collection("inviteCodes").document(inviteCode))
            }
            finalBatch.delete(groupRef.collection("members").document(adminUid))
            finalBatch.delete(groupRef)
            finalBatch.commit().await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    override suspend fun setAutoApproveExpenses(groupId: String, enabled: Boolean): Result<Unit> {
        val path = "groups/$groupId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            groupRef.update(
                mapOf(
                    "autoApproveExpenses" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            logActivity(
                groupId,
                groupName,
                "expense",
                profile.name,
                if (enabled) "Enabled Auto-Approve Expenses" else "Switched expenses to manual verification"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun setTripCompleted(groupId: String, completed: Boolean): Result<Unit> =
        features.setTripCompleted(groupId, completed)

    // --- Subcollection Real-Time Streams ---

    override fun observeGroupExpenses(groupId: String): Flow<List<Expense>> {
        val streamKey = "expenses_$groupId"
        return db.collection("groups").document(groupId)
            .collection("expenses")
            .snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                recordSnapshotMetadata(streamKey, snap.metadata)
                snap.documents
                    .map { FirestoreDocumentMappers.toExpense(it) }
                    .sortedByDescending { it.createdAt.orEmpty() }
            }
            .onCompletion { clearSnapshotMetadata(streamKey) }
    }

    override fun observeGroupBudget(groupId: String): Flow<TripBudget?> =
        features.observeGroupBudget(groupId)

    override fun observeGroupAnnouncements(groupId: String): Flow<List<GroupAnnouncement>> =
        features.observeGroupAnnouncements(groupId)

    override fun observeGroupTasks(groupId: String): Flow<List<GroupTask>> =
        features.observeGroupTasks(groupId)

    override fun observeGroupEmergencyContacts(groupId: String): Flow<List<EmergencyContact>> =
        features.observeGroupEmergencyContacts(groupId)

    override fun observeExpenseComments(groupId: String, expenseId: String): Flow<List<ExpenseComment>> =
        features.observeExpenseComments(groupId, expenseId)

    override fun observeGroupSettlements(groupId: String): Flow<List<Settlement>> {
        return db.collection("groups").document(groupId)
            .collection("settlements")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toSettlement(it) }
                    .sortedByDescending { it.createdAt.orEmpty() }
            }
    }

    override fun observeGroupItinerary(groupId: String): Flow<List<ItineraryItem>> {
        return db.collection("groups").document(groupId)
            .collection("itinerary")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toItineraryItem(it) }
                    .sortedWith(compareBy<ItineraryItem> { it.dayNumber }.thenBy { it.order })
            }
    }

    override fun observeGroupMovements(groupId: String): Flow<List<MovementRecord>> {
        return db.collection("groups").document(groupId)
            .collection("movements")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toMovement(it) }
                    .sortedByDescending { it.startedAt.orEmpty() }
            }
    }

    override fun observeGroupChatMessages(groupId: String, limit: Long): Flow<List<ChatMessage>> {
        val safeLimit = limit.coerceIn(1L, 1000L)
        return db.collection("groups").document(groupId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(safeLimit)
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toChatMessage(it) }
                    .sortedByDescending { it.createdAt.orEmpty() }
            }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeGroupPolls(groupId: String): Flow<List<Poll>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        val pollsCollection = db.collection("groups").document(groupId).collection("polls")
        return pollsCollection
            .snapshots()
            .flatMapLatest { snap ->
                val basePolls = snap.documents.map { FirestoreDocumentMappers.toPoll(it, uid) }
                if (basePolls.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    val pollFlows = basePolls.map { basePoll ->
                        val votesCollection = pollsCollection.document(basePoll.id).collection("votes")
                        // Always observe the caller's own vote doc (permitted regardless of resultsVisibility)
                        val ownVoteFlow = votesCollection.document(uid)
                            .snapshots()
                            .map { doc ->
                                if (doc.exists()) {
                                    (doc.get("optionIds") as? List<*>)
                                        ?.mapNotNull { it as? String }
                                        ?.filter { it.isNotBlank() }
                                        .orEmpty()
                                } else {
                                    emptyList()
                                }
                            }
                            .catch { emit(emptyList()) }

                        ownVoteFlow.flatMapLatest { ownOptionIds ->
                            val isClosedOrExpired = !basePoll.isEffectivelyOpen()
                            val canListOthers = when (basePoll.parsedVisibility) {
                                PollResultsVisibility.ALWAYS -> true
                                PollResultsVisibility.AFTER_VOTE -> ownOptionIds.isNotEmpty() || isClosedOrExpired
                                PollResultsVisibility.AFTER_CLOSE -> isClosedOrExpired
                            }
                            if (canListOthers) {
                                votesCollection
                                    .snapshots()
                                    .map { voteSnap ->
                                        val voteMap = voteSnap.documents.associate { voteDoc ->
                                            val chosen = (voteDoc.get("optionIds") as? List<*>)
                                                ?.mapNotNull { it as? String }
                                                ?.filter { it.isNotBlank() }
                                                .orEmpty()
                                            voteDoc.id to chosen
                                        }
                                        FirestoreDocumentMappers.mergePollWithVotes(basePoll, voteMap, uid)
                                    }
                                    .catch {
                                        val fallbackMap = if (ownOptionIds.isNotEmpty()) mapOf(uid to ownOptionIds) else emptyMap()
                                        emit(FirestoreDocumentMappers.mergePollWithVotes(basePoll, fallbackMap, uid))
                                    }
                            } else {
                                val ownMap = if (ownOptionIds.isNotEmpty()) mapOf(uid to ownOptionIds) else emptyMap()
                                flowOf(FirestoreDocumentMappers.mergePollWithVotes(basePoll, ownMap, uid))
                            }
                        }
                    }
                    combine(pollFlows) { merged ->
                        merged.sortedByDescending { it.createdAt.orEmpty() }
                    }
                }
            }
    }

    override fun observeGroupActivities(groupId: String): Flow<List<ActivityLog>> {
        return db.collection("groups").document(groupId)
            .collection("activities")
            .snapshots()
            .map { snap ->
                snap.documents
                    .map { FirestoreDocumentMappers.toActivityLog(it) }
                    .sortedByDescending { it.createdAt.orEmpty() }
            }
    }

    // --- Expense Mutations ---

    override suspend fun addExpense(groupId: String, request: CreateExpenseRequest): Result<Expense> {
        val path = "groups/$groupId/expenses"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            // Fetch permission-critical autoApproveExpenses from server first to avoid stale-cache PERMISSION_DENIED
            val groupSnap = getDocumentServerFirst(groupRef)
            val groupName = groupSnap.getString("name").orEmpty().take(100)
            val autoApprove = groupSnap.getBoolean("autoApproveExpenses") ?: false

            val membersSnap = getQueryOfflineSafe(groupRef.collection("members"))
            val paidByName = membersSnap.documents
                .firstOrNull { it.id == request.paidById }
                ?.getString("name")
                ?.takeIf { it.isNotBlank() }
                ?.take(80)
                ?: profile.name.take(80)

            val splitIds = request.splitBetween.distinct().ifEmpty { listOf(request.paidById) }.take(50)
            val amountPaise = TravelFinanceCalculator.toPaise(request.amount)
            val cleanAmount = TravelFinanceCalculator.fromPaise(amountPaise)
            if (cleanAmount <= 0.0 || cleanAmount > 100_000_000.0) {
                return Result.failure(IllegalArgumentException("Expense amount must be between ₹0.01 and ₹10,00,00,000."))
            }
            val splitType = request.splitType
            val splitPaiseMap = TravelFinanceCalculator.computeSplitPaise(
                amountPaise = amountPaise,
                participants = splitIds,
                splitType = splitType,
                inputs = request.splitInputs
            ).getOrElse { return Result.failure(it) }
            val splitSharesRupees = splitPaiseMap.mapValues { TravelFinanceCalculator.fromPaise(it.value) }
            val cleanSplitInputs = if (splitType == SplitType.EQUAL) {
                emptyMap()
            } else {
                request.splitInputs.filterKeys { it in splitIds }
            }
            val perPerson = if (splitType == SplitType.EQUAL) {
                TravelFinanceCalculator.fromPaise(amountPaise / splitIds.size)
            } else {
                0.0
            }
            val status = if (autoApprove) "approved" else "pending"
            val currencyCode = request.currency.ifBlank { Formatters.DEFAULT_CURRENCY_CODE }.take(8)
            val safeDescription = request.description.trim().take(200)

            val expRef = groupRef.collection("expenses").document()
            var receiptId: String? = null
            val draft = request.receiptDraft
            if (draft != null) {
                receiptId = features.uploadReceiptDocument(groupId, expRef.id, draft)
            }

            val payload = mutableMapOf<String, Any?>(
                "groupId" to groupId,
                "groupName" to groupName,
                "description" to safeDescription,
                "amount" to cleanAmount,
                "currency" to currencyCode,
                "category" to request.category,
                "paidById" to request.paidById,
                "paidByName" to paidByName,
                "splitBetween" to splitIds,
                "splitType" to splitType.apiValue,
                "splitShares" to splitSharesRupees,
                "splitInputs" to cleanSplitInputs,
                "perPersonShare" to perPerson,
                "status" to status,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (receiptId != null && draft != null) {
                payload["receiptId"] = receiptId
                payload["receiptFileName"] = draft.fileName.take(200)
                payload["receiptMimeType"] = draft.mimeType
                payload["receiptSizeBytes"] = draft.sizeBytes
            }
            expRef.set(payload.filterValues { it != null })
                .awaitWriteOrQueue(OperationType.CREATE, "$path/${expRef.id}", notifyQueuedEvent = true)

            if (status == "approved") {
                if (FirestoreWriteHelper.isOnline()) {
                    features.evaluateAndDispatchBudgetAlerts(groupId)
                }
            } else {
                val adminUid = groupSnap.getString("adminUid").orEmpty()
                val coAdminUids = (groupSnap.get("coAdminUids") as? List<*>).orEmpty()
                    .mapNotNull { it as? String }
                createNotificationsForUsers(
                    recipientUids = listOf(adminUid) + coAdminUids,
                    actorUid = uid,
                    type = "expense",
                    title = "Pending Expense in $groupName",
                    message = "${profile.name} added \"$safeDescription\" (${Formatters.formatCurrency(cleanAmount, currencyCode)}) awaiting approval.",
                    groupId = groupId
                )
            }
            logActivity(
                groupId,
                groupName,
                "expense",
                profile.name,
                "Added ${request.category} expense \"${request.description.trim()}\" (${Formatters.formatCurrency(cleanAmount, currencyCode)} • $status)"
            )
            Result.success(
                Expense(
                    id = expRef.id,
                    groupId = groupId,
                    groupName = groupName,
                    description = request.description.trim(),
                    amount = cleanAmount,
                    currency = currencyCode,
                    category = request.category,
                    paidById = request.paidById,
                    paidByName = paidByName,
                    splitBetween = splitIds,
                    perPersonShare = perPerson,
                    splitType = splitType.apiValue,
                    splitShares = splitSharesRupees,
                    splitInputs = cleanSplitInputs,
                    status = status,
                    createdByUid = uid,
                    receiptId = receiptId,
                    receiptFileName = draft?.fileName,
                    receiptMimeType = draft?.mimeType,
                    receiptSizeBytes = draft?.sizeBytes ?: 0L
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    override suspend fun updateExpense(
        groupId: String,
        expenseId: String,
        request: CreateExpenseRequest
    ): Result<Expense> {
        val path = "groups/$groupId/expenses/$expenseId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty().take(100)
            val expenseRef = groupRef.collection("expenses").document(expenseId)
            val existingSnap = getDocumentServerFirst(expenseRef)
            if (!existingSnap.exists()) {
                return Result.failure(IllegalStateException("Expense not found."))
            }
            val existing = FirestoreDocumentMappers.toExpense(existingSnap)
            if (existing.createdByUid != uid) {
                return Result.failure(IllegalStateException("Only the creator can edit this expense."))
            }
            if (existing.parsedStatus != com.example.data.models.ExpenseStatus.PENDING) {
                return Result.failure(IllegalStateException("Only pending expenses can be edited."))
            }

            val membersSnap = getQueryOfflineSafe(groupRef.collection("members"))
            val paidByName = membersSnap.documents
                .firstOrNull { it.id == request.paidById }
                ?.getString("name")
                ?.takeIf { it.isNotBlank() }
                ?.take(80)
                ?: profile.name.take(80)

            val splitIds = request.splitBetween.distinct().ifEmpty { listOf(request.paidById) }.take(50)
            val amountPaise = TravelFinanceCalculator.toPaise(request.amount)
            val cleanAmount = TravelFinanceCalculator.fromPaise(amountPaise)
            if (cleanAmount <= 0.0 || cleanAmount > 100_000_000.0) {
                return Result.failure(IllegalArgumentException("Expense amount must be between ₹0.01 and ₹10,00,00,000."))
            }
            val splitType = request.splitType
            val splitPaiseMap = TravelFinanceCalculator.computeSplitPaise(
                amountPaise = amountPaise,
                participants = splitIds,
                splitType = splitType,
                inputs = request.splitInputs
            ).getOrElse { return Result.failure(it) }
            val splitSharesRupees = splitPaiseMap.mapValues { TravelFinanceCalculator.fromPaise(it.value) }
            val cleanSplitInputs = if (splitType == SplitType.EQUAL) {
                emptyMap()
            } else {
                request.splitInputs.filterKeys { it in splitIds }
            }
            val perPerson = if (splitType == SplitType.EQUAL) {
                TravelFinanceCalculator.fromPaise(amountPaise / splitIds.size)
            } else {
                0.0
            }
            val safeDescription = request.description.trim().take(200)
            val currencyCode = request.currency.ifBlank { existing.currency.ifBlank { Formatters.DEFAULT_CURRENCY_CODE } }.take(8)

            expenseRef.update(
                mapOf(
                    "description" to safeDescription,
                    "amount" to cleanAmount,
                    "currency" to currencyCode,
                    "category" to request.category,
                    "paidById" to request.paidById,
                    "paidByName" to paidByName,
                    "splitBetween" to splitIds,
                    "splitType" to splitType.apiValue,
                    "splitShares" to splitSharesRupees,
                    "splitInputs" to cleanSplitInputs,
                    "perPersonShare" to perPerson,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)

            logActivity(groupId, groupName, "expense", profile.name, "Updated pending expense \"$safeDescription\"")
            Result.success(
                existing.copy(
                    description = safeDescription,
                    amount = cleanAmount,
                    currency = currencyCode,
                    category = request.category,
                    paidById = request.paidById,
                    paidByName = paidByName,
                    splitBetween = splitIds,
                    splitType = splitType.apiValue,
                    splitShares = splitSharesRupees,
                    splitInputs = cleanSplitInputs,
                    perPersonShare = perPerson
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun deleteExpense(
        groupId: String,
        expenseId: String,
        receiptId: String?
    ): Result<Unit> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val path = "groups/$groupId/expenses/$expenseId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = getDocumentServerFirst(groupRef)
            val groupName = groupSnap.getString("name").orEmpty()
            val isAdmin = groupSnap.getString("adminUid") == uid

            val expenseRef = groupRef.collection("expenses").document(expenseId)
            val expenseSnap = getDocumentServerFirst(expenseRef)
            if (!expenseSnap.exists()) {
                return Result.failure(IllegalStateException("Expense not found."))
            }
            val expense = FirestoreDocumentMappers.toExpense(expenseSnap)
            val canDelete = isAdmin ||
                (expense.createdByUid == uid && expense.parsedStatus == com.example.data.models.ExpenseStatus.PENDING)
            if (!canDelete) {
                return Result.failure(
                    IllegalStateException("Only the admin or the creator of a pending expense can delete it.")
                )
            }

            // Delete comments & receipts before deleting parent expense (rules inspect parent expense doc)
            val toDelete = mutableListOf<DocumentReference>()
            val commentDocs = expenseRef.collection("comments").get(Source.SERVER).await().documents
            commentDocs.forEach { toDelete.add(it.reference) }

            val receiptIds = linkedSetOf<String>()
            if (!receiptId.isNullOrBlank()) receiptIds.add(receiptId)
            if (!expense.receiptId.isNullOrBlank()) receiptIds.add(expense.receiptId)
            receiptIds.forEach { rId ->
                toDelete.add(groupRef.collection("receipts").document(rId))
            }
            val matchingReceipts = groupRef.collection("receipts")
                .whereEqualTo("expenseId", expenseId)
                .get(Source.SERVER)
                .await()
                .documents
            matchingReceipts.forEach { toDelete.add(it.reference) }

            val distinctRefs = toDelete.distinctBy { it.path }
            distinctRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
            expenseRef.delete().await()

            logActivity(groupId, groupName, "expense", profile.name, "Deleted expense \"${expense.description}\"")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    override suspend fun approveExpense(groupId: String, expenseId: String): Result<Unit> {
        val path = "groups/$groupId/expenses/$expenseId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = getDocumentServerFirst(groupRef)
            val group = FirestoreDocumentMappers.toTravelGroup(groupSnap, uid)
            val expenseRef = groupRef.collection("expenses").document(expenseId)
            val expense = FirestoreDocumentMappers.toExpense(getDocumentServerFirst(expenseRef))
            if (!group.canApproveExpense(expense, uid)) {
                return Result.failure(
                    IllegalStateException("Another leader must approve an expense you created or paid for.")
                )
            }
            expenseRef.update(
                mapOf(
                    "status" to "approved",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            if (FirestoreWriteHelper.isOnline()) {
                features.evaluateAndDispatchBudgetAlerts(groupId)
            }
            logActivity(groupId, group.name, "expense", profile.name, "Approved a pending expense")
            createNotificationsForUsers(
                recipientUids = listOf(expense.createdByUid, expense.paidById),
                actorUid = uid,
                type = "expense",
                title = "Expense Approved in ${group.name}",
                message = "\"${expense.description}\" (${Formatters.formatCurrency(expense.amount, expense.currency)}) was approved by ${profile.name}.",
                groupId = groupId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun rejectExpense(groupId: String, expenseId: String, reason: String): Result<Unit> {
        val path = "groups/$groupId/expenses/$expenseId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            val expenseRef = groupRef.collection("expenses").document(expenseId)
            val expense = FirestoreDocumentMappers.toExpense(getDocumentServerFirst(expenseRef))
            val trimmedReason = reason.trim().take(300)
            expenseRef.update(
                mapOf(
                    "status" to "rejected",
                    "rejectionReason" to trimmedReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            logActivity(groupId, groupName, "expense", profile.name, "Rejected an expense: $trimmedReason")
            val reasonSuffix = if (trimmedReason.isNotBlank()) " Reason: $trimmedReason" else ""
            createNotificationsForUsers(
                recipientUids = listOf(expense.createdByUid, expense.paidById),
                actorUid = uid,
                type = "expense",
                title = "Expense Rejected in $groupName",
                message = "\"${expense.description}\" (${Formatters.formatCurrency(expense.amount, expense.currency)}) was rejected by ${profile.name}.$reasonSuffix",
                groupId = groupId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    // --- Receipts, Expense Comments, Budgets, Announcements, Tasks, Emergency Contacts ---

    override suspend fun fetchReceipt(groupId: String, receiptId: String): Result<ExpenseReceipt> =
        features.fetchReceipt(groupId, receiptId)

    override suspend fun replaceExpenseReceipt(
        groupId: String,
        expenseId: String,
        existingReceiptId: String?,
        draft: ReceiptAttachmentDraft
    ): Result<Unit> = features.replaceExpenseReceipt(groupId, expenseId, existingReceiptId, draft)

    override suspend fun removeExpenseReceipt(groupId: String, expenseId: String, receiptId: String): Result<Unit> =
        features.removeExpenseReceipt(groupId, expenseId, receiptId)

    override suspend fun addExpenseComment(groupId: String, expenseId: String, text: String): Result<ExpenseComment> =
        features.addExpenseComment(groupId, expenseId, text)

    override suspend fun updateExpenseComment(groupId: String, expenseId: String, commentId: String, text: String): Result<Unit> =
        features.updateExpenseComment(groupId, expenseId, commentId, text)

    override suspend fun deleteExpenseComment(groupId: String, expenseId: String, commentId: String): Result<Unit> =
        features.deleteExpenseComment(groupId, expenseId, commentId)

    override suspend fun getGroupBudgetSnapshot(groupId: String): Result<TripBudget?> =
        features.getGroupBudgetSnapshot(groupId)

    override suspend fun saveTripBudget(
        groupId: String,
        totalBudget: Double,
        memberLimits: Map<String, Double>,
        preserveMemberLimits: Boolean
    ): Result<Unit> = features.saveTripBudget(groupId, totalBudget, memberLimits, preserveMemberLimits)

    override suspend fun createAnnouncement(
        groupId: String,
        title: String,
        description: String,
        priority: AnnouncementPriority,
        pinned: Boolean
    ): Result<Unit> = features.createAnnouncement(groupId, title, description, priority, pinned)

    override suspend fun updateAnnouncement(
        groupId: String,
        announcementId: String,
        title: String,
        description: String,
        priority: AnnouncementPriority,
        pinned: Boolean
    ): Result<Unit> = features.updateAnnouncement(groupId, announcementId, title, description, priority, pinned)

    override suspend fun deleteAnnouncement(groupId: String, announcementId: String): Result<Unit> =
        features.deleteAnnouncement(groupId, announcementId)

    override suspend fun markAnnouncementRead(groupId: String, announcementId: String): Result<Unit> =
        features.markAnnouncementRead(groupId, announcementId)

    override suspend fun createTask(
        groupId: String,
        title: String,
        description: String,
        assignedToUid: String,
        assignedToName: String,
        dueDate: String,
        priority: TaskPriority
    ): Result<Unit> = features.createTask(groupId, title, description, assignedToUid, assignedToName, dueDate, priority)

    override suspend fun updateTask(
        groupId: String,
        taskId: String,
        title: String,
        description: String,
        assignedToUid: String,
        assignedToName: String,
        dueDate: String,
        priority: TaskPriority,
        status: TaskStatus
    ): Result<Unit> = features.updateTask(groupId, taskId, title, description, assignedToUid, assignedToName, dueDate, priority, status)

    override suspend fun updateTaskStatus(groupId: String, taskId: String, status: TaskStatus): Result<Unit> =
        features.updateTaskStatus(groupId, taskId, status)

    override suspend fun deleteTask(groupId: String, taskId: String): Result<Unit> =
        features.deleteTask(groupId, taskId)

    override suspend fun addEmergencyContact(
        groupId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        description: String,
        isPrimary: Boolean
    ): Result<Unit> = features.addEmergencyContact(groupId, name, relationship, phoneNumber, description, isPrimary)

    override suspend fun updateEmergencyContact(
        groupId: String,
        contactId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        description: String,
        isPrimary: Boolean
    ): Result<Unit> = features.updateEmergencyContact(groupId, contactId, name, relationship, phoneNumber, description, isPrimary)

    override suspend fun deleteEmergencyContact(groupId: String, contactId: String): Result<Unit> =
        features.deleteEmergencyContact(groupId, contactId)

    // --- Settlement Mutations ---

    override suspend fun createSettlement(groupId: String, request: CreateSettlementRequest): Result<Settlement> {
        val path = "groups/$groupId/settlements"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            val members = getQueryOfflineSafe(groupRef.collection("members")).documents
                .associate { it.id to (it.getString("name") ?: "Traveler") }

            val fromName = members[request.fromUserId] ?: "Traveler"
            val toName = members[request.toUserId] ?: "Traveler"

            if (request.fromUserId == request.toUserId) {
                return Result.failure(IllegalArgumentException("Payer and recipient cannot be the same member."))
            }
            val cleanAmount = TravelFinanceCalculator.fromPaise(TravelFinanceCalculator.toPaise(request.amount))
            if (cleanAmount <= 0.0 || cleanAmount > 100_000_000.0) {
                return Result.failure(IllegalArgumentException("Settlement amount must be positive."))
            }
            val setRef = groupRef.collection("settlements").document()
            val payload = mapOf<String, Any?>(
                "groupId" to groupId,
                "fromUserId" to request.fromUserId,
                "fromUserName" to fromName.take(80),
                "toUserId" to request.toUserId,
                "toUserName" to toName.take(80),
                "amount" to cleanAmount,
                "currency" to Formatters.DEFAULT_CURRENCY_CODE,
                "status" to "pending",
                "note" to request.note.trim().take(300).takeIf { it.isNotBlank() },
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            setRef.set(payload).awaitWriteOrQueue(OperationType.CREATE, "$path/${setRef.id}", notifyQueuedEvent = true)
            logActivity(
                groupId,
                groupName,
                "settlement",
                profile.name,
                "Recorded settlement of ${Formatters.formatCurrency(cleanAmount)} from $fromName to $toName"
            )
            val otherPartyUids = when (uid) {
                request.fromUserId -> listOf(request.toUserId)
                request.toUserId -> listOf(request.fromUserId)
                else -> listOf(request.fromUserId, request.toUserId)
            }
            createNotificationsForUsers(
                recipientUids = otherPartyUids,
                actorUid = uid,
                type = "settlement",
                title = "Settlement Recorded in $groupName",
                message = "${profile.name} recorded a payment of ${Formatters.formatCurrency(cleanAmount)} from $fromName to $toName.",
                groupId = groupId
            )
            Result.success(
                Settlement(
                    id = setRef.id,
                    groupId = groupId,
                    fromUserId = request.fromUserId,
                    fromUserName = fromName,
                    toUserId = request.toUserId,
                    toUserName = toName,
                    amount = cleanAmount,
                    currency = Formatters.DEFAULT_CURRENCY_CODE,
                    status = "pending",
                    note = request.note.trim().takeIf { it.isNotBlank() },
                    createdByUid = uid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    override suspend fun confirmSettlement(groupId: String, settlementId: String): Result<Unit> {
        val path = "groups/$groupId/settlements/$settlementId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            val settlementRef = groupRef.collection("settlements").document(settlementId)
            val settlementSnap = getDocumentServerFirst(settlementRef)
            val recipientUid = settlementSnap.getString("toUserId").orEmpty()
            val payerUid = settlementSnap.getString("fromUserId").orEmpty()
            val amount = (settlementSnap.get("amount") as? Number)?.toDouble() ?: 0.0
            if (recipientUid != uid) {
                return Result.failure(
                    IllegalStateException("Only the payment recipient can confirm this settlement.")
                )
            }
            settlementRef.update(
                mapOf(
                    "status" to "completed",
                    "confirmedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            logActivity(groupId, groupName, "settlement", profile.name, "Confirmed a pending settlement")
            createNotificationsForUsers(
                recipientUids = listOf(payerUid),
                actorUid = uid,
                type = "settlement",
                title = "Settlement Confirmed in $groupName",
                message = "${profile.name} confirmed your payment of ${Formatters.formatCurrency(amount)}.",
                groupId = groupId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun cancelSettlement(groupId: String, settlementId: String): Result<Unit> {
        val path = "groups/$groupId/settlements/$settlementId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            val settlementRef = groupRef.collection("settlements").document(settlementId)
            val settlementSnap = getDocumentServerFirst(settlementRef)
            val status = settlementSnap.getString("status").orEmpty()
            val creatorUid = settlementSnap.getString("createdByUid").orEmpty()
            if (status != "pending") {
                return Result.failure(IllegalStateException("Only pending settlements can be canceled."))
            }
            if (creatorUid != uid) {
                return Result.failure(IllegalStateException("Only the member who recorded this settlement can cancel it."))
            }
            settlementRef.delete().awaitWriteOrQueue(OperationType.DELETE, path, notifyQueuedEvent = true)
            logActivity(groupId, groupName, "settlement", profile.name, "Canceled a pending settlement")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    // --- Itinerary Mutations ---

    override suspend fun addItineraryItem(
        groupId: String,
        request: CreateItineraryItemRequest
    ): Result<ItineraryItem> {
        val path = "groups/$groupId/itinerary"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            val existingDayCount = getQueryOfflineSafe(
                groupRef.collection("itinerary").whereEqualTo("dayNumber", request.dayNumber)
            ).size()

            val itemRef = groupRef.collection("itinerary").document()
            val payload = mutableMapOf<String, Any?>(
                "dayNumber" to request.dayNumber.coerceIn(1, 60),
                "title" to request.title.trim().take(120),
                "description" to request.description.trim().take(500),
                "location" to request.location.trim().take(200),
                "startTime" to request.startTime.trim().take(40),
                "durationMinutes" to request.durationMinutes.coerceIn(5, 1440),
                "type" to ItineraryItemType.fromApi(request.type).apiValue,
                "status" to "planned",
                "order" to existingDayCount.coerceIn(0, 500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (request.latitude != null && request.longitude != null &&
                request.latitude in -90.0..90.0 && request.longitude in -180.0..180.0
            ) {
                payload["latitude"] = request.latitude
                payload["longitude"] = request.longitude
            }
            itemRef.set(payload.filterValues { it != null })
                .awaitWriteOrQueue(OperationType.CREATE, "$path/${itemRef.id}", notifyQueuedEvent = true)
            logActivity(groupId, groupName, "itinerary", profile.name, "Added \"${request.title.trim()}\" to Day ${request.dayNumber}")
            Result.success(
                ItineraryItem(
                    id = itemRef.id,
                    dayNumber = request.dayNumber,
                    title = request.title.trim(),
                    description = request.description.trim(),
                    location = request.location.trim(),
                    startTime = request.startTime.trim(),
                    durationMinutes = request.durationMinutes.coerceIn(5, 1440),
                    type = request.type,
                    status = "planned",
                    order = existingDayCount,
                    latitude = request.latitude,
                    longitude = request.longitude
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    override suspend fun updateItineraryItem(
        groupId: String,
        itemId: String,
        request: UpdateItineraryItemRequest
    ): Result<Unit> {
        val path = "groups/$groupId/itinerary/$itemId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            val updates = mutableMapOf<String, Any?>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            request.title?.let { updates["title"] = it.trim() }
            request.description?.let { updates["description"] = it.trim() }
            request.location?.let { updates["location"] = it.trim() }
            request.startTime?.let { updates["startTime"] = it.trim() }
            request.durationMinutes?.let { updates["durationMinutes"] = it.coerceIn(5, 1440) }
            request.status?.let { updates["status"] = it }
            request.type?.let { updates["type"] = it }
            request.dayNumber?.let { updates["dayNumber"] = it.coerceIn(1, 60) }
            request.order?.let { updates["order"] = it.coerceIn(0, 500) }
            if (request.clearCoordinates) {
                updates["latitude"] = null
                updates["longitude"] = null
            } else if (request.latitude != null && request.longitude != null) {
                updates["latitude"] = request.latitude
                updates["longitude"] = request.longitude
            }

            groupRef.collection("itinerary").document(itemId).update(updates)
                .awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            logActivity(groupId, groupName, "itinerary", profile.name, "Updated an itinerary stop")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun deleteItineraryItem(groupId: String, itemId: String): Result<Unit> {
        val path = "groups/$groupId/itinerary/$itemId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            groupRef.collection("itinerary").document(itemId).delete()
                .awaitWriteOrQueue(OperationType.DELETE, path, notifyQueuedEvent = true)
            logActivity(groupId, groupName, "itinerary", profile.name, "Deleted an itinerary stop")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.DELETE, path), e))
        }
    }

    override suspend fun reorderItinerary(
        groupId: String,
        dayNumber: Int,
        orderedItemIds: List<String>
    ): Result<Unit> {
        val path = "groups/$groupId/itinerary"
        return try {
            requireUid()
            val batch = db.batch()
            val col = db.collection("groups").document(groupId).collection("itinerary")
            orderedItemIds.forEachIndexed { index, id ->
                batch.update(
                    col.document(id),
                    mapOf("order" to index, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun getGroupItinerarySnapshot(groupId: String): Result<List<ItineraryItem>> {
        val path = "groups/$groupId/itinerary"
        return try {
            requireUid()
            val snap = db.collection("groups")
                .document(groupId)
                .collection("itinerary")
                .get()
                .await()
            val list = snap.documents
                .map { FirestoreDocumentMappers.toItineraryItem(it) }
                .sortedWith(compareBy<ItineraryItem> { it.dayNumber }.thenBy { it.order })
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.LIST, path), e))
        }
    }

    override suspend fun importItineraryItems(
        groupId: String,
        items: List<CreateItineraryItemRequest>,
        replaceExisting: Boolean,
        sourceFileName: String
    ): Result<Int> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val path = "groups/$groupId/itinerary"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupDoc = groupRef.get().await()
            if (!groupDoc.exists()) {
                return Result.failure(IllegalStateException("Selected travel group was not found."))
            }
            val adminUid = groupDoc.getString("adminUid").orEmpty()
            @Suppress("UNCHECKED_CAST")
            val coAdminUids = (groupDoc.get("coAdminUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            if (uid != adminUid && uid !in coAdminUids) {
                return Result.failure(
                    IllegalAccessException("Only the group Admin or Co-admin can import or modify itineraries.")
                )
            }

            val groupName = groupDoc.getString("name").orEmpty().ifBlank { "Travel Group" }
            val itineraryCol = groupRef.collection("itinerary")
            val existingDocs = itineraryCol.get().await().documents

            val nextOrderByDay = mutableMapOf<Int, Int>()
            if (!replaceExisting) {
                existingDocs.forEach { doc ->
                    val dayNum = (doc.getLong("dayNumber") ?: 1L).toInt()
                    val order = (doc.getLong("order") ?: 0L).toInt()
                    val currentNext = nextOrderByDay[dayNum] ?: 0
                    if (order + 1 > currentNext) {
                        nextOrderByDay[dayNum] = order + 1
                    }
                }
            }

            // Save ALL new items first before deleting old items when replacing.
            // If any write fails, roll back only the newly created partial items so the old itinerary stays intact.
            val createdRefs = mutableListOf<DocumentReference>()
            var writtenCount = 0
            try {
                items.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    val batchRefs = mutableListOf<DocumentReference>()
                    for (req in chunk) {
                        val safeDay = req.dayNumber.coerceIn(1, 60)
                        val safeTitle = req.title.trim().take(120)
                        if (safeTitle.isBlank()) continue
                        val order = (nextOrderByDay[safeDay] ?: 0).coerceAtMost(500)
                        nextOrderByDay[safeDay] = order + 1

                        val docRef = itineraryCol.document()
                        val payload = mutableMapOf<String, Any?>(
                            "dayNumber" to safeDay,
                            "title" to safeTitle,
                            "description" to req.description.trim().take(500),
                            "location" to req.location.trim().take(200),
                            "startTime" to req.startTime.trim().take(40),
                            "durationMinutes" to req.durationMinutes.coerceIn(5, 1440),
                            "type" to ItineraryItemType.fromApi(req.type).apiValue,
                            "status" to "planned",
                            "order" to order,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (req.latitude != null && req.longitude != null &&
                            req.latitude in -90.0..90.0 && req.longitude in -180.0..180.0
                        ) {
                            payload["latitude"] = req.latitude
                            payload["longitude"] = req.longitude
                        }
                        batch.set(docRef, payload.filterValues { it != null })
                        batchRefs.add(docRef)
                    }
                    if (batchRefs.isNotEmpty()) {
                        createdRefs.addAll(batchRefs)
                        batch.commit().await()
                        writtenCount += batchRefs.size
                    }
                }
            } catch (e: Exception) {
                if (createdRefs.isNotEmpty()) {
                    createdRefs.chunked(400).forEach { refs ->
                        runCatching {
                            val rollbackBatch = db.batch()
                            refs.forEach { rollbackBatch.delete(it) }
                            rollbackBatch.commit().await()
                        }
                    }
                }
                throw e
            }

            if (replaceExisting && items.isNotEmpty() && writtenCount == 0) {
                throw IllegalStateException("No valid itinerary stops were saved. Existing itinerary was kept.")
            }

            if (replaceExisting && existingDocs.isNotEmpty()) {
                existingDocs.chunked(400).forEach { chunk ->
                    val deleteBatch = db.batch()
                    chunk.forEach { doc -> deleteBatch.delete(doc.reference) }
                    deleteBatch.commit().await()
                }
            }

            val modeLabel = if (replaceExisting) "replaced itinerary with" else "imported"
            logActivity(
                groupId = groupId,
                groupName = groupName,
                type = "itinerary",
                userName = profile.name,
                description = "PDF Import: $modeLabel $writtenCount stops from ${sourceFileName.ifBlank { "PDF" }.take(60)}"
            )
            createSelfNotification(
                type = "itinerary",
                title = "PDF Itinerary Imported",
                message = "Saved $writtenCount itinerary stops to $groupName.",
                groupId = groupId
            )
            Result.success(writtenCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    // --- Movement Tracking Mutations ---

    override suspend fun startMovement(
        groupId: String,
        request: StartMovementRequest
    ): Result<MovementRecord> {
        val path = "groups/$groupId/movements"
        return try {
            val uid = requireUid()
            val cleanOrigin = request.origin.trim().take(160)
            val cleanDestination = request.destination.trim().take(160)
            if (cleanOrigin.isBlank() || cleanDestination.isBlank()) {
                return Result.failure(IllegalArgumentException("Select both a starting location and destination."))
            }
            val originId = request.originItineraryItemId?.trim()?.takeIf { it.isNotBlank() }
            val destId = request.destinationItineraryItemId?.trim()?.takeIf { it.isNotBlank() }
            if ((originId != null && destId != null && originId == destId) ||
                cleanOrigin.equals(cleanDestination, ignoreCase = true)
            ) {
                return Result.failure(IllegalArgumentException("Starting location and destination cannot be the same."))
            }

            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()

            // Verify selected itinerary items belong to this group
            if (originId != null) {
                val originDoc = groupRef.collection("itinerary").document(originId).getOfflineSafe()
                if (originDoc == null || !originDoc.exists()) {
                    return Result.failure(IllegalStateException("Selected starting itinerary stop no longer exists in this group."))
                }
            }
            if (destId != null) {
                val destDoc = groupRef.collection("itinerary").document(destId).getOfflineSafe()
                if (destDoc == null || !destDoc.exists()) {
                    return Result.failure(IllegalStateException("Selected destination itinerary stop no longer exists in this group."))
                }
            }

            // Enforce single ongoing movement at a time
            val ongoing = getQueryOfflineSafe(
                groupRef.collection("movements").whereEqualTo("status", "ongoing")
            )
            if (!ongoing.isEmpty) {
                return Result.failure(IllegalStateException("End the current ongoing movement before starting a new one."))
            }

            val cleanNotes = request.notes.trim().take(300).takeIf { it.isNotBlank() }
            val cleanDestTitle = request.destinationTitle?.trim()?.take(160)?.takeIf { it.isNotBlank() }
            val cleanPlannedTime = request.destinationPlannedTime?.trim()?.take(40)?.takeIf { it.isNotBlank() }
            val validDay = request.itineraryDay?.takeIf { it in 1..365 }
            val validDist = request.estimatedDistanceKm?.takeIf { it >= 0.0 && it <= 25000.0 }
            val validDur = request.estimatedDurationMinutes?.takeIf { it in 1..10080 }
            val validOriginLat = request.originLatitude?.takeIf { it in -90.0..90.0 }
            val validOriginLng = request.originLongitude?.takeIf { it in -180.0..180.0 }
            val validDestLat = request.destinationLatitude?.takeIf { it in -90.0..90.0 }
            val validDestLng = request.destinationLongitude?.takeIf { it in -180.0..180.0 }

            val mvRef = groupRef.collection("movements").document()
            val payload = mapOf<String, Any?>(
                "groupId" to groupId,
                "origin" to cleanOrigin,
                "destination" to cleanDestination,
                "status" to "ongoing",
                "startedByUid" to uid,
                "startedByName" to profile.name.take(80),
                "notes" to cleanNotes,
                "originItineraryItemId" to originId,
                "destinationItineraryItemId" to destId,
                "itineraryDay" to validDay,
                "destinationTitle" to cleanDestTitle,
                "destinationPlannedTime" to cleanPlannedTime,
                "estimatedDistanceKm" to validDist,
                "estimatedDurationMinutes" to validDur,
                "originLatitude" to validOriginLat,
                "originLongitude" to validOriginLng,
                "destinationLatitude" to validDestLat,
                "destinationLongitude" to validDestLng,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            mvRef.set(payload).awaitWriteOrQueue(OperationType.CREATE, "$path/${mvRef.id}", notifyQueuedEvent = true)
            val daySuffix = validDay?.let { " (Day $it)" }.orEmpty()
            logActivity(groupId, groupName, "movement", profile.name, "Started movement$daySuffix: $cleanOrigin -> $cleanDestination")
            Result.success(
                MovementRecord(
                    id = mvRef.id,
                    groupId = groupId,
                    origin = cleanOrigin,
                    destination = cleanDestination,
                    status = "ongoing",
                    startedByName = profile.name,
                    notes = cleanNotes,
                    originItineraryItemId = originId,
                    destinationItineraryItemId = destId,
                    itineraryDay = validDay,
                    destinationTitle = cleanDestTitle,
                    destinationPlannedTime = cleanPlannedTime,
                    estimatedDistanceKm = validDist,
                    estimatedDurationMinutes = validDur,
                    originLatitude = validOriginLat,
                    originLongitude = validOriginLng,
                    destinationLatitude = validDestLat,
                    destinationLongitude = validDestLng
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    override suspend fun endMovement(groupId: String, movementId: String): Result<Unit> {
        val path = "groups/$groupId/movements/$movementId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupName = groupRef.getOfflineSafe()?.getString("name").orEmpty()
            groupRef.collection("movements").document(movementId).update(
                mapOf(
                    "status" to "completed",
                    "endedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            logActivity(groupId, groupName, "movement", profile.name, "Completed active movement")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    // --- Group Chat Mutations ---

    override suspend fun sendChatMessage(groupId: String, content: String): Result<ChatMessage> {
        val path = "groups/$groupId/messages"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val msgRef = db.collection("groups").document(groupId).collection("messages").document()
            val trimmed = content.trim().take(1000)
            val payload = mapOf(
                "groupId" to groupId,
                "senderId" to uid,
                "senderName" to profile.name.take(80),
                "content" to trimmed,
                "createdAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(payload).awaitWriteOrQueue(OperationType.CREATE, "$path/${msgRef.id}", notifyQueuedEvent = true)
            Result.success(
                ChatMessage(
                    id = msgRef.id,
                    groupId = groupId,
                    senderId = uid,
                    senderName = profile.name,
                    content = trimmed
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    // --- Voting / Polls Mutations ---

    override suspend fun createPoll(
        groupId: String,
        question: String,
        options: List<String>,
        allowMultiple: Boolean,
        closesAtMillis: Long,
        resultsVisibility: PollResultsVisibility
    ): Result<Poll> {
        val path = "groups/$groupId/polls"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = groupRef.getOfflineSafe()
            val groupName = groupSnap?.getString("name").orEmpty()
            val memberUids = (groupSnap?.get("memberUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()

            val pollRef = groupRef.collection("polls").document()
            val trimmedQuestion = question.trim().take(200)
            val optionList = options.take(10).mapIndexed { idx, label ->
                com.example.data.models.PollOption(
                    id = "opt_${idx + 1}",
                    text = label.trim().take(120)
                )
            }
            val optionMaps = optionList.map { opt ->
                mapOf(
                    "id" to opt.id,
                    "text" to opt.text,
                    "voterUids" to emptyList<String>()
                )
            }
            val payload = mapOf(
                "groupId" to groupId,
                "question" to trimmedQuestion,
                "status" to "open",
                "allowMultiple" to allowMultiple,
                "closesAtMillis" to closesAtMillis.coerceAtLeast(0L),
                "resultsVisibility" to resultsVisibility.apiValue,
                "createdByUid" to uid,
                "createdByName" to profile.name.take(80),
                "options" to optionMaps,
                "voterUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            pollRef.set(payload).awaitWriteOrQueue(OperationType.CREATE, "$path/${pollRef.id}", notifyQueuedEvent = true)
            logActivity(groupId, groupName, "poll", profile.name, "Created poll: \"$trimmedQuestion\"")
            features.notifyGroupMembers(
                memberUids = memberUids.filter { it != uid },
                type = "poll",
                title = "New Poll in $groupName",
                message = "${profile.name}: $trimmedQuestion",
                groupId = groupId
            )
            Result.success(
                Poll(
                    id = pollRef.id,
                    groupId = groupId,
                    question = trimmedQuestion,
                    status = "open",
                    options = optionList,
                    allowMultiple = allowMultiple,
                    closesAtMillis = closesAtMillis.coerceAtLeast(0L),
                    resultsVisibility = resultsVisibility.apiValue,
                    createdByUid = uid,
                    createdByName = profile.name.take(80)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.CREATE, path), e))
        }
    }

    override suspend fun castVote(groupId: String, pollId: String, optionId: String): Result<Unit> {
        FirestoreWriteHelper.requireOnline()?.let { return Result.failure(it.exceptionOrNull()!!) }
        val path = "groups/$groupId/polls/$pollId/votes"
        return try {
            val uid = requireUid()
            val pollRef = db.collection("groups").document(groupId).collection("polls").document(pollId)
            val voteRef = pollRef.collection("votes").document(uid)
            db.runTransaction { tx ->
                val pollSnap = tx.get(pollRef)
                val poll = FirestoreDocumentMappers.toPoll(pollSnap, uid)
                if (poll.isExpired()) {
                    tx.update(
                        pollRef,
                        mapOf("status" to "closed", "updatedAt" to FieldValue.serverTimestamp())
                    )
                    throw IllegalStateException("This poll has passed its closing time and is now closed.")
                }
                if (!poll.isOpen) throw IllegalStateException("This poll is already closed.")

                val existingVoteSnap = tx.get(voteRef)
                val existingOptionIds = if (existingVoteSnap.exists()) {
                    (existingVoteSnap.get("optionIds") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                } else {
                    emptyList()
                }

                val nextOptionIds = if (poll.allowMultiple) {
                    val mutable = existingOptionIds.toMutableList()
                    if (optionId in mutable) {
                        mutable.remove(optionId)
                    } else {
                        mutable.add(optionId)
                    }
                    mutable.distinct().take(10)
                } else {
                    listOf(optionId)
                }

                if (nextOptionIds.isEmpty()) {
                    tx.delete(voteRef)
                } else {
                    tx.set(
                        voteRef,
                        mapOf(
                            "userId" to uid,
                            "optionIds" to nextOptionIds,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    override suspend fun closePoll(groupId: String, pollId: String): Result<Unit> {
        val path = "groups/$groupId/polls/$pollId"
        return try {
            val uid = requireUid()
            val profile = fetchCurrentUserProfileOrFallback(uid)
            val groupRef = db.collection("groups").document(groupId)
            val groupSnap = groupRef.getOfflineSafe()
            val groupName = groupSnap?.getString("name").orEmpty()
            val memberUids = (groupSnap?.get("memberUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            val pollSnap = groupRef.collection("polls").document(pollId).getOfflineSafe()
            val question = pollSnap?.getString("question").orEmpty()

            groupRef.collection("polls").document(pollId).update(
                mapOf(
                    "status" to "closed",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(OperationType.UPDATE, path, notifyQueuedEvent = true)
            logActivity(groupId, groupName, "poll", profile.name, "Closed poll: \"$question\"")
            features.notifyGroupMembers(
                memberUids = memberUids.filter { it != uid },
                type = "poll",
                title = "Poll Closed in $groupName",
                message = "Results are now available for: $question",
                groupId = groupId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(handleFirestoreError(e, OperationType.UPDATE, path), e))
        }
    }

    // --- Helpers ---

    private suspend fun fetchCurrentUserProfileOrFallback(uid: String): UserProfile {
        val snap = db.collection("users").document(uid).getOfflineSafe()
        return snap?.let { FirestoreDocumentMappers.toUserProfile(it) }
            ?: UserProfile(
                id = uid,
                name = currentDisplayName(),
                email = currentEmail(),
                avatarUrl = currentPhotoUrl()
            )
    }

    private suspend fun generateUniqueInviteCode(excludeCode: String = ""): String {
        repeat(8) {
            val candidate = FirestoreDocumentMappers.generateInviteCode()
            if (candidate != excludeCode) {
                val snap = runCatching { db.collection("inviteCodes").document(candidate).get().await() }.getOrNull()
                if (snap == null || !snap.exists()) return candidate
            }
        }
        return FirestoreDocumentMappers.generateInviteCode()
    }

    private suspend fun logActivity(
        groupId: String,
        groupName: String,
        type: String,
        userName: String,
        description: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            val actRef = db.collection("groups").document(groupId).collection("activities").document()
            actRef.set(
                mapOf(
                    "groupId" to groupId,
                    "groupName" to groupName,
                    "type" to type,
                    "userId" to uid,
                    "userName" to userName,
                    "description" to description.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).awaitWriteOrQueue(
                OperationType.CREATE,
                "groups/$groupId/activities/${actRef.id}",
                notifyQueuedEvent = false
            )
        }
    }
}
