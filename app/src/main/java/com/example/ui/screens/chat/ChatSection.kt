package com.example.ui.screens.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.models.ChatMessage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TravelTextField
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.SecondaryText
import com.example.utils.Formatters

@Composable
fun ChatSection(
    messages: List<ChatMessage>,
    currentUserId: String,
    isBusy: Boolean,
    onStartPolling: () -> Unit,
    onStopPolling: () -> Unit,
    onSendMessage: (String) -> Unit
) {
    var draft by rememberSaveable { mutableStateOf("") }

    DisposableEffect(Unit) {
        onStartPolling()
        onDispose { onStopPolling() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Group Chat",
            style = MaterialTheme.typography.titleMedium.copy(
                color = MainText,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = "Messages automatically refresh from your shared Flask backend.",
            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
        )

        if (messages.isEmpty()) {
            EmptyStateCard(
                title = "Start the conversation",
                description = "Coordinate meetups, flight arrivals, and daily plans with your travel group.",
                icon = Icons.Outlined.ChatBubbleOutline
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                messages.forEach { msg ->
                    val isMine = currentUserId.isNotBlank() && msg.senderId == currentUserId
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            modifier = Modifier.widthIn(max = 290.dp),
                            shape = RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isMine) 16.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 16.dp
                            ),
                            color = if (isMine) PrimaryIndigo else CardBackground,
                            border = if (isMine) null else BorderStroke(1.dp, BorderSlate)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                if (!isMine) {
                                    Text(
                                        text = msg.senderName.ifBlank { "Member" },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = PrimaryIndigo,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Spacer(Modifier.height(2.dp))
                                }
                                Text(
                                    text = msg.content,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = if (isMine) Color.White else MainText
                                    )
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = Formatters.shortTimestamp(msg.createdAt),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (isMine) Color.White.copy(alpha = 0.8f) else SecondaryText
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        // Message Composer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TravelTextField(
                value = draft,
                onValueChange = { draft = it },
                label = "Message",
                placeholder = "Write a message to the group...",
                singleLine = false,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (draft.isNotBlank()) {
                            onSendMessage(draft)
                            draft = ""
                        }
                    }
                ),
                modifier = Modifier.weight(1f),
                testTag = "chat_message_input"
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = {
                    if (draft.isNotBlank()) {
                        onSendMessage(draft)
                        draft = ""
                    }
                },
                enabled = draft.isNotBlank() && !isBusy,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = PrimaryIndigo,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .size(52.dp)
                    .testTag("chat_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send message"
                )
            }
        }
    }
}
