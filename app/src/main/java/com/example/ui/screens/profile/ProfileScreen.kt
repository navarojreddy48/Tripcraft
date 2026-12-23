package com.example.ui.screens.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.NotificationPreferences
import com.example.data.models.UserProfile
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelTextField
import com.example.ui.components.UserAvatar
import com.example.ui.screens.auth.SuccessBanner
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessSoft
import com.example.viewmodel.ProfileUiState

@Composable
fun ProfileScreen(
    user: UserProfile?,
    uiState: ProfileUiState,
    notificationPrefs: NotificationPreferences,
    onUpdateProfile: (String, String?, String?) -> Unit,
    onUpdateNotificationPrefs: (NotificationPreferences) -> Unit,
    onLogout: () -> Unit,
    onClearFeedback: () -> Unit = {}
) {
    var editName by rememberSaveable(user?.name) { mutableStateOf(user?.name.orEmpty()) }
    var editPhone by rememberSaveable(user?.phone) { mutableStateOf(user?.phone.orEmpty()) }
    var selectedAvatarUri by rememberSaveable(user?.avatarUrl) { mutableStateOf(user?.avatarUrl) }

    // Google Play Policy Compliant zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedAvatarUri = uri.toString()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("profile_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (uiState.errorMessage != null) {
            item { ErrorBanner(message = uiState.errorMessage, onDismiss = onClearFeedback) }
        }
        if (uiState.successMessage != null) {
            item { SuccessBanner(message = uiState.successMessage, onDismiss = onClearFeedback) }
        }

        // Profile Summary & Photo Picker
        item {
            TravelCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatar(
                        name = user?.name ?: "Traveler",
                        avatarUrl = selectedAvatarUri,
                        size = 64.dp
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user?.name?.ifBlank { "Traveler" } ?: "Traveler",
                            style = MaterialTheme.typography.titleLarge.copy(
                                color = MainText,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = user?.email.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                SecondaryButton(
                    text = "Change Profile Picture",
                    icon = Icons.Outlined.PhotoCamera,
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "change_avatar_button"
                )
            }
        }

        // Edit Profile Form
        item {
            TravelCard {
                SectionHeader(title = "Edit Profile")
                Spacer(Modifier.height(12.dp))
                TravelTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = "Full name",
                    leadingIcon = Icons.Outlined.Person,
                    testTag = "profile_name_input"
                )
                Spacer(Modifier.height(12.dp))
                TravelTextField(
                    value = editPhone,
                    onValueChange = { editPhone = it },
                    label = "Phone number (optional)",
                    placeholder = "+1 555-0199",
                    leadingIcon = Icons.Outlined.Phone,
                    testTag = "profile_phone_input"
                )
                Spacer(Modifier.height(16.dp))
                PrimaryButton(
                    text = "Save Profile",
                    isLoading = uiState.isSaving,
                    onClick = { onUpdateProfile(editName, editPhone.ifBlank { null }, selectedAvatarUri) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "save_profile_button"
                )
            }
        }

        // Notification Preferences (DataStore)
        item {
            TravelCard {
                SectionHeader(title = "Notification Preferences")
                Spacer(Modifier.height(8.dp))
                PreferenceToggleRow(
                    title = "Expense & Approval Alerts",
                    subtitle = "New expenses, approvals, and rejections",
                    checked = notificationPrefs.expenseAlerts,
                    onCheckedChange = { onUpdateNotificationPrefs(notificationPrefs.copy(expenseAlerts = it)) }
                )
                HorizontalDivider(color = BorderSlate)
                PreferenceToggleRow(
                    title = "Itinerary Modifications",
                    subtitle = "New places, skipped stops, and meal schedule changes",
                    checked = notificationPrefs.itineraryUpdates,
                    onCheckedChange = { onUpdateNotificationPrefs(notificationPrefs.copy(itineraryUpdates = it)) }
                )
                HorizontalDivider(color = BorderSlate)
                PreferenceToggleRow(
                    title = "Movement Updates",
                    subtitle = "Group departures and arrival completions",
                    checked = notificationPrefs.movementUpdates,
                    onCheckedChange = { onUpdateNotificationPrefs(notificationPrefs.copy(movementUpdates = it)) }
                )
                HorizontalDivider(color = BorderSlate)
                PreferenceToggleRow(
                    title = "Settlement Updates",
                    subtitle = "New settlement requests and payment confirmations",
                    checked = notificationPrefs.settlementReminders,
                    onCheckedChange = { onUpdateNotificationPrefs(notificationPrefs.copy(settlementReminders = it)) }
                )
                HorizontalDivider(color = BorderSlate)
                PreferenceToggleRow(
                    title = "Group Chat Messages",
                    subtitle = "Alerts for new group chat messages",
                    checked = notificationPrefs.chatMessages,
                    onCheckedChange = { onUpdateNotificationPrefs(notificationPrefs.copy(chatMessages = it)) }
                )
            }
        }

        // Cloud Sync Status & Sign Out
        item {
            TravelCard {
                SectionHeader(title = "Cloud Sync & Account")
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SuccessSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDone,
                            contentDescription = "Cloud Firestore connected",
                            tint = SuccessGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Cloud Firestore Live Sync",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = SuccessGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Authenticated with Google Sign-In",
                                style = MaterialTheme.typography.bodySmall.copy(color = MainText)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                SecondaryButton(
                    text = "Sign Out",
                    icon = Icons.AutoMirrored.Outlined.Logout,
                    tint = DangerRed,
                    onClick = onLogout,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "profile_logout_button"
                )
            }
        }
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MainText,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = PrimaryIndigo,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = BorderSlate
            )
        )
    }
}
