package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.travelPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "travel_planner_preferences"
)

data class NotificationPreferences(
    val expenseAlerts: Boolean = true,
    val itineraryUpdates: Boolean = true,
    val movementUpdates: Boolean = true,
    val chatMessages: Boolean = true,
    val settlementReminders: Boolean = true
) {
    fun allowsType(type: String): Boolean {
        val normalized = type.lowercase()
        return when {
            normalized.contains("expense") || normalized.contains("budget") -> expenseAlerts
            normalized.contains("itinerary") || normalized.contains("place") -> itineraryUpdates
            normalized.contains("movement") -> movementUpdates
            normalized.contains("chat") || normalized.contains("message") -> chatMessages
            normalized.contains("settlement") -> settlementReminders
            else -> true
        }
    }
}

class PreferencesManager(private val context: Context) {

    companion object {
        private val KEY_PREF_EXPENSE = booleanPreferencesKey("pref_notif_expense")
        private val KEY_PREF_ITINERARY = booleanPreferencesKey("pref_notif_itinerary")
        private val KEY_PREF_MOVEMENT = booleanPreferencesKey("pref_notif_movement")
        private val KEY_PREF_CHAT = booleanPreferencesKey("pref_notif_chat")
        private val KEY_PREF_SETTLEMENT = booleanPreferencesKey("pref_notif_settlement")
    }

    val notificationPreferencesFlow: Flow<NotificationPreferences> =
        context.travelPreferencesDataStore.data.map { prefs ->
            NotificationPreferences(
                expenseAlerts = prefs[KEY_PREF_EXPENSE] ?: true,
                itineraryUpdates = prefs[KEY_PREF_ITINERARY] ?: true,
                movementUpdates = prefs[KEY_PREF_MOVEMENT] ?: true,
                chatMessages = prefs[KEY_PREF_CHAT] ?: true,
                settlementReminders = prefs[KEY_PREF_SETTLEMENT] ?: true
            )
        }

    suspend fun saveNotificationPreferences(prefsUpdate: NotificationPreferences) {
        context.travelPreferencesDataStore.edit { prefs ->
            prefs[KEY_PREF_EXPENSE] = prefsUpdate.expenseAlerts
            prefs[KEY_PREF_ITINERARY] = prefsUpdate.itineraryUpdates
            prefs[KEY_PREF_MOVEMENT] = prefsUpdate.movementUpdates
            prefs[KEY_PREF_CHAT] = prefsUpdate.chatMessages
            prefs[KEY_PREF_SETTLEMENT] = prefsUpdate.settlementReminders
        }
    }
}
