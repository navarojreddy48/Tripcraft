package com.example.ui.screens.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.SecondaryText
import com.example.utils.Formatters
import kotlinx.coroutines.launch

@Composable
fun ChatSection(
    messages: List<ChatMessage>,
    currentUserId: String,
    isBusy: Boolean,
    hasMoreMessages: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    onStartPolling: () -> Unit,
    onStopPolling: () -> Unit,
    onSendMessage: (String) -> Unit
) {
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var pendingScrollToNewest by remember { mutableStateOf(false) }
    var lastNewestMessageKey by remember { mutableStateOf<String?>(null) }
    val isAtNewest by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 120
        }
    }
    val newestMessageKey = remember(messages) {
        messages.firstOrNull()?.let { msg ->
            msg.id.ifBlank { "${msg.senderId}_${msg.createdAt}_${msg.content.hashCode()}" }
        }
    }
    val scrollTracker = remember {
        object {
            var lastObservedNewestKey: String? = null
            var shouldScrollForIncoming = false
            var isAutoScrollingToNewest = false
        }
    }

    SideEffect {
        val currentKey = newestMessageKey
        val previousKey = scrollTracker.lastObservedNewestKey
        if (currentKey != previousKey) {
            if (currentKey == null) {
                scrollTracker.shouldScrollForIncoming = false
            } else if (previousKey != null) {
                if (isAtNewest || scrollTracker.isAutoScrollingToNewest) {
                    scrollTracker.shouldScrollForIncoming = true
                }
            }
            scrollTracker.lastObservedNewestKey = currentKey
        }
    }

    LaunchedEffect(newestMessageKey) {
        val currentKey = newestMessageKey ?: return@LaunchedEffect
        val previousKey = lastNewestMessageKey
        lastNewestMessageKey = currentKey
        if (previousKey != null && currentKey != previousKey) {
            val shouldScroll = pendingScrollToNewest || scrollTracker.shouldScrollForIncoming
            pendingScrollToNewest = false
            scrollTracker.shouldScrollForIncoming = false
            if (shouldScroll) {
                scrollTracker.isAutoScrollingToNewest = true
                try {
                    listState.animateScrollToItem(0)
                } finally {
                    scrollTracker.isAutoScrollingToNewest = false
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onStartPolling()
        onDispose { onStopPolling() }
    }

    val sendAction: () -> Unit = {
        val text = draft.trim()
        if (text.isNotEmpty() && !isBusy) {
            pendingScrollToNewest = true
            onSendMessage(text)
            draft = ""
            if (messages.isNotEmpty()) {
                coroutineScope.launch { listState.animateScrollToItem(0) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .testTag("chat_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Group Chat",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = MainText,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = "Messages sync automatically in real time.",
                style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
            )
        }

        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    title = "Start the conversation",
                    description = "Coordinate meetups, flight arrivals, and daily plans with your travel group.",
                    icon = Icons.Outlined.ChatBubbleOutline
                )
            }
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("chat_messages_list"),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)
            ) {
                items(
                    items = messages,
                    key = { it.id.ifBlank { "${it.senderId}_${it.createdAt}_${it.content.hashCode()}" } }
                ) { msg ->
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

                if (hasMoreMessages) {
                    item(key = "load_older_messages") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingMore) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = PrimaryIndigo
                                )
                            } else {
                                TextButton(
                                    onClick = onLoadMore,
                                    modifier = Modifier.testTag("chat_load_more_button")
                                ) {
                                    Text(
                                        text = "Load older messages",
                                        color = PrimaryIndigo,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = BorderSlate)

        // Fixed Bottom Message Composer (avoids double nav-bar padding in edge-to-edge mode)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            color = CardBackground,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
                    keyboardActions = KeyboardActions(onSend = { sendAction() }),
                    modifier = Modifier.weight(1f),
                    testTag = "chat_message_input"
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = sendAction,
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
}

