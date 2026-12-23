package com.example.ui.screens.expenses

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.models.Expense
import com.example.data.models.ExpenseComment
import com.example.data.models.ExpenseReceipt
import com.example.data.models.GroupRole
import com.example.data.models.ReceiptAttachmentDraft
import com.example.ui.components.BadgeTone
import com.example.ui.components.ErrorBanner
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TravelTextField
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SurfaceSubtle
import com.example.utils.Formatters
import com.example.utils.ReceiptFileHelper

@Composable
fun ReceiptPreviewDialog(
    expense: Expense,
    receipt: ExpenseReceipt?,
    isLoading: Boolean,
    canManageReceipt: Boolean,
    isBusy: Boolean,
    onReplaceReceipt: (ReceiptAttachmentDraft) -> Unit,
    onRemoveReceipt: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var pickerError by rememberSaveable { mutableStateOf<String?>(null) }
    var isProcessingReceipt by remember { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }

    val handleUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            isProcessingReceipt = true
            pickerError = null
            coroutineScope.launch {
                val result = ReceiptFileHelper.readReceiptFromUriAsync(context, uri)
                isProcessingReceipt = false
                result.onSuccess { draft ->
                    pickerError = null
                    onReplaceReceipt(draft)
                }.onFailure { err ->
                    pickerError = err.message ?: "Could not load receipt file."
                }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handleUri
    )
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handleUri
    )

    val decodedBitmap = remember(receipt?.dataBase64, receipt?.isImage) {
        if (receipt != null && receipt.isImage && receipt.dataBase64.isNotBlank()) {
            ReceiptFileHelper.decodeReceiptBitmap(receipt.dataBase64)
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBackground,
        title = {
            Column {
                Text(
                    text = "Expense Receipt",
                    style = MaterialTheme.typography.titleLarge.copy(color = MainText)
                )
                Text(
                    text = "${expense.description} • ${Formatters.formatCurrency(expense.amount, expense.currency)}",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pickerError != null) {
                    ErrorBanner(message = pickerError!!, onDismiss = { pickerError = null })
                }

                if (isProcessingReceipt) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PrimaryIndigoSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = PrimaryIndigo
                            )
                            Text(
                                text = "Reading and compressing receipt...",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = PrimaryIndigo,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = PrimaryIndigo)
                    }
                } else if (receipt == null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceSubtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No receipt data loaded.",
                            style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    if (decodedBitmap != null) {
                        Image(
                            bitmap = decodedBitmap.asImageBitmap(),
                            contentDescription = "Receipt image for ${expense.description}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 320.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceSubtle)
                        )
                    } else if (receipt.isPdf) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = PrimaryIndigoSoft,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = "PDF receipt",
                                    tint = PrimaryIndigo,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = receipt.fileName,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = MainText,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Text(
                                        text = "PDF Document • ${Formatters.formatFileSize(receipt.sizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = receipt.fileName,
                            style = MaterialTheme.typography.labelMedium.copy(color = MainText),
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            label = Formatters.formatFileSize(receipt.sizeBytes),
                            tone = BadgeTone.NEUTRAL
                        )
                    }
                }

                if (canManageReceipt) {
                    HorizontalDivider(color = BorderSlate)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecondaryButton(
                            text = "Photo",
                            icon = Icons.Outlined.Image,
                            enabled = !isBusy && !isProcessingReceipt,
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "replace_receipt_photo_btn"
                        )
                        SecondaryButton(
                            text = "PDF / File",
                            icon = Icons.Outlined.AttachFile,
                            enabled = !isBusy && !isProcessingReceipt,
                            onClick = {
                                docPicker.launch(arrayOf("image/jpeg", "image/png", "application/pdf"))
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "replace_receipt_doc_btn"
                        )
                    }
                    if (expense.hasReceipt) {
                        SecondaryButton(
                            text = "Remove Receipt",
                            icon = Icons.Outlined.DeleteOutline,
                            tint = DangerRed,
                            enabled = !isBusy && !isProcessingReceipt,
                            onClick = { confirmRemove = true },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "remove_receipt_btn"
                        )
                    }
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = "Close",
                enabled = !isProcessingReceipt,
                onClick = onDismiss,
                testTag = "close_receipt_preview_btn"
            )
        }
    )

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = CardBackground,
            title = { Text("Remove Receipt?", color = MainText) },
            text = {
                Text(
                    "This deletes the attached receipt from \"${expense.description}\". The expense record itself remains unchanged.",
                    color = SecondaryText
                )
            },
            confirmButton = {
                PrimaryButton(
                    text = "Remove",
                    onClick = {
                        confirmRemove = false
                        onRemoveReceipt()
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}

@Composable
fun ExpenseCommentsDialog(
    expense: Expense,
    comments: List<ExpenseComment>,
    currentUserId: String,
    currentUserRole: GroupRole,
    isBusy: Boolean,
    onAddComment: (String, () -> Unit, (String) -> Unit) -> Unit,
    onEditComment: (String, String) -> Unit,
    onDeleteComment: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draftText by rememberSaveable(expense.id) { mutableStateOf("") }
    var editingCommentId by rememberSaveable(expense.id) { mutableStateOf<String?>(null) }
    var editingText by rememberSaveable(expense.id) { mutableStateOf("") }
    var deletingCommentId by rememberSaveable(expense.id) { mutableStateOf<String?>(null) }
    var commentError by rememberSaveable(expense.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy
        ),
        containerColor = CardBackground,
        title = {
            Column {
                Text(
                    text = "Expense Discussion",
                    style = MaterialTheme.typography.titleLarge.copy(color = MainText)
                )
                Text(
                    text = "${expense.description} • ${Formatters.formatCurrency(expense.amount, expense.currency)}",
                    style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (commentError != null) {
                    ErrorBanner(message = commentError!!, onDismiss = { commentError = null })
                }
                Text(
                    text = "Clarify bill items or split questions here. Comments never alter financial balances.",
                    style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                )

                if (comments.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceSubtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No comments yet. Start a discussion below.",
                            style = MaterialTheme.typography.bodySmall.copy(color = SecondaryText),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    comments.forEach { comment ->
                        val isOwn = comment.senderId == currentUserId
                        val canDelete = isOwn || currentUserRole == GroupRole.ADMIN
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isOwn) PrimaryIndigoSoft else SurfaceSubtle,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = comment.senderName + if (isOwn) " (You)" else "",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = MainText,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                        Text(
                                            text = Formatters.formatRelativeTime(comment.createdAt),
                                            style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText)
                                        )
                                    }
                                    Row {
                                        if (isOwn) {
                                            IconButton(
                                                onClick = {
                                                    editingCommentId = comment.id
                                                    editingText = comment.text
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Edit,
                                                    contentDescription = "Edit comment",
                                                    tint = PrimaryIndigo,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        if (canDelete) {
                                            IconButton(
                                                onClick = { deletingCommentId = comment.id },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Delete comment",
                                                    tint = DangerRed,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(6.dp))

                                if (editingCommentId == comment.id) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TravelTextField(
                                            value = editingText,
                                            onValueChange = { editingText = it },
                                            label = "Edit comment",
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                if (editingText.isNotBlank()) {
                                                    onEditComment(comment.id, editingText)
                                                    editingCommentId = null
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = "Save comment edit",
                                                tint = PrimaryIndigo
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = comment.text,
                                        style = MaterialTheme.typography.bodySmall.copy(color = MainText)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = BorderSlate)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TravelTextField(
                        value = draftText,
                        onValueChange = { draftText = it; commentError = null },
                        label = "Add a comment",
                        placeholder = "Ask about the bill or split...",
                        modifier = Modifier.weight(1f),
                        testTag = "expense_comment_input"
                    )
                    IconButton(
                        onClick = {
                            if (draftText.isNotBlank() && !isBusy) {
                                commentError = null
                                onAddComment(
                                    draftText,
                                    { draftText = "" },
                                    { err -> commentError = err }
                                )
                            }
                        },
                        enabled = draftText.isNotBlank() && !isBusy,
                        modifier = Modifier.testTag("send_expense_comment_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send comment",
                            tint = if (draftText.isNotBlank()) PrimaryIndigo else SecondaryText
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text("Done", color = PrimaryIndigo)
            }
        }
    )

    val deletingComment = remember(deletingCommentId, comments) {
        deletingCommentId?.let { id -> comments.firstOrNull { it.id == id } }
    }
    deletingComment?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingCommentId = null },
            containerColor = CardBackground,
            title = { Text("Delete Comment?", color = MainText) },
            text = { Text("Remove this comment from \"${expense.description}\"?", color = SecondaryText) },
            confirmButton = {
                PrimaryButton(
                    text = "Delete",
                    onClick = {
                        onDeleteComment(target.id)
                        deletingCommentId = null
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { deletingCommentId = null }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}
