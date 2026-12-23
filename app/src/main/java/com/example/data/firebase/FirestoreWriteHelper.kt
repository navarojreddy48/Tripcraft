package com.example.data.firebase

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Coordinates offline-safe Firestore writes and server-rejection notifications so buttons
 * never spin indefinitely when offline, while actions requiring a live transaction or
 * server validation fail fast with a clear message.
 */
object FirestoreWriteHelper {

    const val OFFLINE_SAVED_MESSAGE = "Saved - will sync when online"
    const val REQUIRES_INTERNET_MESSAGE = "This action needs an internet connection. Please reconnect and try again."
    private const val ONLINE_WRITE_TIMEOUT_MS = 10_000L

    @Volatile
    var isOnlineProvider: () -> Boolean = { true }

    private val _syncRejectionEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val syncRejectionEvents: SharedFlow<String> = _syncRejectionEvents.asSharedFlow()

    private val _queuedOfflineEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val queuedOfflineEvents: SharedFlow<String> = _queuedOfflineEvents.asSharedFlow()

    fun isOnline(): Boolean = runCatching { isOnlineProvider() }.getOrDefault(true)

    fun requireOnline(): Result<Unit>? {
        return if (!isOnline()) {
            Result.failure(IllegalStateException(REQUIRES_INTERNET_MESSAGE))
        } else {
            null
        }
    }

    fun emitSyncRejection(message: String) {
        _syncRejectionEvents.tryEmit(message)
    }

    /**
     * Awaits a Firestore write task when online, or queues it locally immediately when offline
     * (or if an online write stalls past the timeout). Attaches a failure listener so any later
     * server rejection is surfaced to the user as an error banner.
     *
     * @return true if the write was queued offline, false if confirmed by the server.
     */
    suspend fun Task<Void>.awaitWriteOrQueue(
        operation: OperationType,
        path: String,
        notifyQueuedEvent: Boolean = false
    ): Boolean {
        if (!isOnline()) {
            addOnFailureListener { err ->
                emitSyncRejection(handleFirestoreError(err, operation, path))
            }
            if (notifyQueuedEvent) {
                _queuedOfflineEvents.tryEmit(OFFLINE_SAVED_MESSAGE)
            }
            return true
        }

        val handledInline = AtomicBoolean(false)
        val completedWithinTimeout = try {
            withTimeoutOrNull(ONLINE_WRITE_TIMEOUT_MS) {
                this@awaitWriteOrQueue.await()
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handledInline.set(true)
            throw e
        }

        if (completedWithinTimeout == true) {
            return false
        }

        // Timed out while supposedly online — leave write queued in Firestore SDK and report any later failure.
        addOnFailureListener { err ->
            if (handledInline.compareAndSet(false, true)) {
                emitSyncRejection(handleFirestoreError(err, operation, path))
            }
        }
        if (notifyQueuedEvent) {
            _queuedOfflineEvents.tryEmit(OFFLINE_SAVED_MESSAGE)
        }
        return true
    }

    /**
     * Reads a document without hanging offline: checks server/default when online (with cache fallback),
     * or cache-only when offline.
     */
    suspend fun DocumentReference.getOfflineSafe(): DocumentSnapshot? {
        return if (isOnline()) {
            runCatching {
                withTimeoutOrNull(6_000L) { get().await() }
            }.getOrNull() ?: runCatching { get(Source.CACHE).await() }.getOrNull()
        } else {
            runCatching { get(Source.CACHE).await() }.getOrNull()
        }
    }

    fun successMessage(onlineMessage: String, isOnline: Boolean): String {
        return if (isOnline) onlineMessage else OFFLINE_SAVED_MESSAGE
    }
}
