package com.example.ui.screens.emergency

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Emergency
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.models.EmergencyContact
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelCard
import com.example.ui.components.TravelTextField
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerSoft
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.SecondaryText
import com.example.viewmodel.GroupDetailUiState

@Composable
fun EmergencyContactsSection(
    uiState: GroupDetailUiState,
    onAddContact: (String, String, String, String, Boolean, () -> Unit, (String) -> Unit) -> Unit,
    onUpdateContact: (String, String, String, String, String, Boolean, () -> Unit, (String) -> Unit) -> Unit,
    onDeleteContact: (String) -> Unit
) {
    val context = LocalContext.current
    val canManage = uiState.currentUserRole.canManageEmergencyContacts()
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var editingContactId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingContactId by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Prominent Safety Notice Banner
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DangerSoft,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Emergency,
                        contentDescription = "Emergency Contacts",
                        tint = DangerRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Trip Emergency Contacts",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = DangerRed,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "Quick-access emergency numbers for all group members. Tap Call to open your phone dialer.",
                            style = MaterialTheme.typography.bodySmall.copy(color = MainText)
                        )
                    }
                }
            }
        }

        if (canManage) {
            item {
                PrimaryButton(
                    text = "Add Emergency Contact",
                    onClick = { showCreateDialog = true },
                    icon = Icons.Outlined.Add,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "add_emergency_contact_button"
                )
            }
        }

        if (uiState.emergencyContacts.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Emergency Contacts Added",
                    description = if (canManage) {
                        "Add local police (112), ambulance (108), hotel reception, tour coordinator, or family emergency contacts for your group."
                    } else {
                        "Your group Admin has not added emergency contacts yet."
                    },
                    icon = Icons.Outlined.LocalHospital
                )
            }
        } else {
            items(uiState.emergencyContacts, key = { it.id }) { contact ->
                TravelCard(
                    borderColor = if (contact.isPrimary) DangerRed.copy(alpha = 0.45f) else BorderSlate
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(DangerSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Phone,
                                contentDescription = null,
                                tint = DangerRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = MainText,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                if (contact.isPrimary) {
                                    StatusPill(label = "Primary", tone = BadgeTone.DANGER)
                                }
                            }
                            Text(
                                text = contact.relationship,
                                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                            )
                            Text(
                                text = contact.phoneNumber,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = PrimaryIndigo,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            if (contact.description.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = contact.description,
                                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PrimaryButton(
                            text = "Call ${contact.phoneNumber}",
                            onClick = {
                                // Safe zero-permission dialer launch (ACTION_DIAL — never ACTION_CALL)
                                val dialIntent = Intent(Intent.ACTION_DIAL, "tel:${contact.phoneNumber.trim()}".toUri())
                                runCatching { context.startActivity(dialIntent) }
                            },
                            icon = Icons.Outlined.Call,
                            modifier = Modifier.weight(1f),
                            testTag = "call_emergency_contact_${contact.id}"
                        )
                        if (canManage) {
                            IconButton(onClick = { editingContactId = contact.id }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit contact", tint = PrimaryIndigo)
                            }
                            IconButton(onClick = { deletingContactId = contact.id }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete contact", tint = DangerRed)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showCreateDialog) {
        EmergencyContactEditorDialog(
            initial = null,
            isSubmitting = uiState.isBusy,
            onDismiss = { showCreateDialog = false },
            onSave = { name, rel, phone, desc, primary, onSuccess, onError ->
                onAddContact(name, rel, phone, desc, primary, onSuccess, onError)
            }
        )
    }

    val editingContact = remember(editingContactId, uiState.emergencyContacts) {
        editingContactId?.let { id -> uiState.emergencyContacts.firstOrNull { it.id == id } }
    }
    editingContact?.let { existing ->
        EmergencyContactEditorDialog(
            initial = existing,
            isSubmitting = uiState.isBusy,
            onDismiss = { editingContactId = null },
            onSave = { name, rel, phone, desc, primary, onSuccess, onError ->
                onUpdateContact(existing.id, name, rel, phone, desc, primary, onSuccess, onError)
            }
        )
    }

    val deletingContact = remember(deletingContactId, uiState.emergencyContacts) {
        deletingContactId?.let { id -> uiState.emergencyContacts.firstOrNull { it.id == id } }
    }
    deletingContact?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingContactId = null },
            containerColor = CardBackground,
            title = { Text("Remove Emergency Contact?", color = MainText, fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"${target.name}\" from group emergency contacts?", color = SecondaryText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteContact(target.id)
                        deletingContactId = null
                    }
                ) { Text("Remove", color = DangerRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deletingContactId = null }) { Text("Cancel", color = SecondaryText) }
            }
        )
    }
}

@Composable
private fun EmergencyContactEditorDialog(
    initial: EmergencyContact?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean, () -> Unit, (String) -> Unit) -> Unit
) {
    val key = initial?.id ?: "new"
    var name by rememberSaveable(key) { mutableStateOf(initial?.name.orEmpty()) }
    var relationship by rememberSaveable(key) { mutableStateOf(initial?.relationship.orEmpty()) }
    var phone by rememberSaveable(key) { mutableStateOf(initial?.phoneNumber.orEmpty()) }
    var description by rememberSaveable(key) { mutableStateOf(initial?.description.orEmpty()) }
    var isPrimary by rememberSaveable(key) { mutableStateOf(initial?.isPrimary ?: false) }
    var errorText by rememberSaveable(key) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        containerColor = CardBackground,
        title = {
            Text(
                text = if (initial == null) "Add Emergency Contact" else "Edit Emergency Contact",
                style = MaterialTheme.typography.titleLarge.copy(color = MainText, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorText != null) {
                    ErrorBanner(message = errorText!!, onDismiss = { errorText = null })
                }
                TravelTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = "Contact Name",
                    placeholder = "e.g., Local Police / Hotel Front Desk",
                    testTag = "emergency_name_input"
                )
                TravelTextField(
                    value = relationship,
                    onValueChange = { relationship = it },
                    label = "Role / Relationship",
                    placeholder = "e.g., Emergency Services, Doctor, Host"
                )
                TravelTextField(
                    value = phone,
                    onValueChange = { phone = it; errorText = null },
                    label = "Phone Number",
                    placeholder = "e.g., 112 or +91 98765 43210",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    testTag = "emergency_phone_input"
                )
                TravelTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Notes (Optional)",
                    placeholder = "24/7 availability, address, etc.",
                    singleLine = false,
                    maxLines = 2
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mark as Primary Contact", style = MaterialTheme.typography.bodyMedium.copy(color = MainText))
                    Switch(
                        checked = isPrimary,
                        onCheckedChange = { isPrimary = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = DangerRed
                        )
                    )
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = if (initial == null) "Add Contact" else "Save",
                isLoading = isSubmitting,
                enabled = !isSubmitting && name.isNotBlank() && phone.trim().length >= 3,
                onClick = {
                    errorText = null
                    onSave(
                        name,
                        relationship,
                        phone,
                        description,
                        isPrimary,
                        onDismiss,
                        { err -> errorText = err }
                    )
                },
                testTag = "save_emergency_contact_button"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel", color = SecondaryText) }
        }
    )
}
