package com.currychawal.ui.screens.history

import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.currychawal.data.ChatRepository
import com.currychawal.data.db.ChatEntity
import com.currychawal.data.model.ModelCatalog
import com.currychawal.ui.components.ConfirmDialog
import com.currychawal.ui.components.EmptyState
import com.currychawal.ui.components.ScreenToolbar
import com.currychawal.ui.theme.Dimens
import com.currychawal.ui.theme.dp

/**
 * Conversation history: every saved conversation, newest first, with
 * filter-as-you-type search and per-chat rename/delete.
 *
 * - [onBack] pops back to the previous destination.
 * - [onOpenChat] opens the tapped conversation in the chat screen.
 *
 * The screen owns its ViewModel via the factory pattern from the contract.
 * All repository work runs on the ViewModel's scope — the composable only
 * observes state and forwards intents.
 */
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpenChat: (chatId: Long) -> Unit,
) {
    val context = LocalContext.current
    val vm: HistoryViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HistoryViewModel(context.applicationContext) as T
        }
    )

    val uiState by vm.uiState.collectAsState()
    val showDeleteConfirm = remember { mutableStateOf<ChatEntity?>(null) }
    val showRenameDialog = remember { mutableStateOf<ChatEntity?>(null) }
    val renameInput = remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {

        ScreenToolbar(
            title = "History",
            onBack = onBack,
        )

        TextField(
            value = uiState.query,
            onValueChange = { vm.setQuery(it) },
            placeholder = { Text("Search conversations") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.SpaceSm.dp(), vertical = Dimens.SpaceXs.dp()),
        )

        val chats = uiState.chats
        if (chats.isEmpty()) {
            EmptyState(
                icon = Icons.AutoMirrored.Filled.Chat,
                title = "No conversations yet",
                subtitle = if (uiState.query.isBlank()) {
                    "Start chatting and your conversations will appear here."
                } else {
                    "Nothing matches \"${uiState.query}\"."
                },
                actionLabel = if (uiState.query.isBlank()) "New chat" else "Clear search",
                onAction = if (uiState.query.isBlank()) {
                    { vm.newChat() }
                } else {
                    { vm.setQuery("") }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    horizontal = Dimens.SpaceSm.dp(),
                    vertical = Dimens.SpaceXs.dp(),
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs.dp()),
            ) {
                items(chats, key = { it.id }) { chat ->
                    HistoryRow(
                        chat = chat,
                        relativeTime = relativeTime(chat.updatedAt),
                        modelName = modelLabel(chat.modelId),
                        onClick = { onOpenChat(chat.id) },
                        onRename = {
                            renameInput.value = chat.title
                            showRenameDialog.value = chat
                        },
                        onDelete = { showDeleteConfirm.value = chat },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    // ---- destructive: delete (gated behind ConfirmDialog) ----------------------

    if (showDeleteConfirm.value != null) {
        val chat = showDeleteConfirm.value!!
        ConfirmDialog(
            title = "Delete conversation?",
            message = "\"${chat.title}\" and all of its messages will be permanently removed.",
            confirmLabel = "Delete",
            cancelLabel = "Cancel",
            onConfirm = {
                vm.delete(chat)
                showDeleteConfirm.value = null
            },
            onCancel = { showDeleteConfirm.value = null },
        )
    }

    // ---- rename ----------------------------------------------------------------

    if (showRenameDialog.value != null) {
        val chat = showRenameDialog.value!!
        AlertDialog(
            onDismissRequest = { showRenameDialog.value = null },
            title = { Text("Rename conversation") },
            text = {
                TextField(
                    value = renameInput.value,
                    onValueChange = { renameInput.value = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.rename(chat, renameInput.value)
                        showRenameDialog.value = null
                    },
                ) {
                    Text("Save", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog.value = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}

/**
 * A single conversation row with hairline divider: title, relative timestamp,
 * model name and an overflow menu (Rename / Delete). Tap opens the chat; long-press
 * also opens the menu. All text is single-line with ellipsis so a long title or model
 * name can never push the row off screen.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    chat: ChatEntity,
    relativeTime: String,
    modelName: String,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuOpen = true },
            )
            .padding(
                horizontal = Dimens.SpaceSm.dp(),
                vertical = Dimens.SpaceXs.dp(),
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = chat.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = modelName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(onClick = { menuOpen = true }) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "More options for \"${chat.title}\"",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                },
                onClick = {
                    menuOpen = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
        }
    }
}

/** Relative timestamp ("5 min. ago", "Yesterday", …) for a millis epoch. */
private fun relativeTime(epochMillis: Long): String =
    DateUtils.getRelativeTimeSpanString(
        epochMillis,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()

/** Display name for a catalog model id; falls back to the raw id or a hint. */
private fun modelLabel(modelId: String?): String =
    modelId?.let { ModelCatalog.byId(it)?.displayName ?: it } ?: "No model"