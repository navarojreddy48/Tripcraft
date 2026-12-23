package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FirestoreWriteHelper
import com.example.data.firebase.OperationType
import com.example.data.firebase.TravelDataRepository
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.NotificationPreferences
import com.example.data.local.PreferencesManager
import com.example.data.models.AppNotification
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotificationsUiState(
    val isLoading: Boolean = true,
    val notifications: List<AppNotification> = emptyList(),
    val unreadCount: Int = 0,
    val errorMessage: String? = null
)

class NotificationsViewModel(
    private val repository: TravelDataRepository,
    private val notificationPrefsFlow: Flow<NotificationPreferences> = flowOf(NotificationPreferences())
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    init {
        observeNotifications()
    }

    private fun observeNotifications() {
        viewModelScope.launch {
            val rawNotifications = repository.observeNotifications()
                .catch { error ->
                    val firestoreException = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (error is CancellationException && firestoreException == null) throw error
                    val message = handleFirestoreError(
                        firestoreException ?: error,
                        OperationType.LIST,
                        "users/notifications"
                    )
                    _uiState.update { it.copy(isLoading = false, errorMessage = message) }
                    emit(emptyList())
                }
            combine(rawNotifications, notificationPrefsFlow) { items, prefs ->
                items.filter { prefs.allowsType(it.type) }
            }.collect { filtered ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        notifications = filtered,
                        unreadCount = filtered.count { n -> !n.isRead }
                    )
                }
            }
        }
    }

    fun refresh() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun markAsRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun markAllAsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead().onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }
}

data class ProfileUiState(
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class ProfileViewModel(
    private val repository: TravelDataRepository,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    val notificationPrefs: StateFlow<NotificationPreferences> =
        preferencesManager.notificationPreferencesFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationPreferences())

    init {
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

    fun updateProfile(name: String, phone: String?, avatarUrl: String?) {
        if (name.trim().length < 2) {
            _uiState.update { it.copy(errorMessage = "Full name must be at least 2 characters.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            repository.updateUserProfile(name, phone, avatarUrl)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            successMessage = FirestoreWriteHelper.successMessage(
                                "Profile synced to cloud.",
                                FirestoreWriteHelper.isOnline()
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = err.message ?: "Failed to update profile.")
                    }
                }
        }
    }

    fun updateNotificationPrefs(updated: NotificationPreferences) {
        viewModelScope.launch {
            preferencesManager.saveNotificationPreferences(updated)
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }
}
