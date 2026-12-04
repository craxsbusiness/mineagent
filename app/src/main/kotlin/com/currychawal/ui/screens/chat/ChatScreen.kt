package com.currychawal.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.currychawal.data.ChatRepository
import com.currychawal.ui.components.AppLogoMark
import com.currychawal.ui.components.EmptyState
import com.currychawal.ui.components.MarkdownText
import com.currychawal.ui.components.ScreenToolbar
import com.currychawal.ui.theme.Dimens
import com.currychawal.ui.theme.dp
import kotlinx.coroutines.launch

/**
 * Main chat screen.
 * Matches the exact signature required by screen-contract.md.
 */
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenModelManager: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val uiState by viewModel.state.collectAsStateWithLifecycle()

    var composerText by remember { mutableStateOf("") }

    // Track scroll position for the scroll-to-bottom FAB
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, _) ->
                // Near bottom if first visible item is 0 or 1
                val nearBottom = index <= 1
                viewModel.setNearBottom(nearBottom)
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Toolbar
        ScreenToolbar(
            title = "Curry Chawal",
            onBack = null,
            actions = {
                AppLogoMark(
                    size = Dimens.IconList.dp(),
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(end = Dimens.SpaceXs.dp()),
                )

                // Active model chip
                Surface(
                    onClick = onOpenModelManager,
                    shape = RoundedCornerShape(Dimens.RadiusSm.dp()),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .padding(end = Dimens.SpaceXs.dp())
                        .height(32.dp()),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = Dimens.SpaceSm.dp()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = uiState.activeModelName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(onClick = { viewModel.newChat() }) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "New chat",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                IconButton(onClick = onOpenHistory) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = "History",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
        )

        // Body content
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (uiState.messages.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    EmptyState(
                        icon = Icons.Filled.ChatBubbleOutline,
                        title = "Start a conversation",
                        subtitle = "Ask anything — the model runs entirely on your device.",
                        modifier = Modifier.weight(1f),
                    )

                    // Suggestion chips
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.SpaceLg.dp(), vertical = Dimens.SpaceMd.dp()),
                        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceSm.dp()),
                    ) {
                        val suggestions = listOf(
                            "Explain a term",
                            "Draft a short message",
                            "Summarise notes",
                            "Brainstorm ideas",
                        )
                        suggestions.chunked(2).forEach { rowSuggestions ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm.dp()),
                            ) {
                                rowSuggestions.forEach { suggestion ->
                                    Surface(
                                        onClick = { viewModel.send(suggestion) },
                                        shape = RoundedCornerShape(Dimens.RadiusMd.dp()),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = suggestion,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(
                                                horizontal = Dimens.SpaceMd.dp(),
                                                vertical = Dimens.SpaceSm.dp(),
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = Dimens.SpaceSm.dp()),
                    state = listState,
                    reverseLayout = true,
                    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs.dp()),
                ) {
                    items(
                        items = uiState.messages.reversed(),
                        key = { msg -> msg.id },
                    ) { message ->
                        MessageRow(
                            message = message,
                            onCopy = { viewModel.copy(it) },
                            onRegenerate = { viewModel.regenerate() },
                            onRetry = { viewModel.retry(it) },
                            onStop = { viewModel.stop() },
                        )
                    }
                }
            }

            // Scroll-to-bottom FAB
            if (!uiState.nearBottom && uiState.messages.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(Dimens.SpaceLg.dp()),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Card(
                        modifier = Modifier
                            .size(40.dp)
                            .clickable {
                                coroutineScope.launch { listState.animateScrollToItem(0) }
                            },
                        shape = RoundedCornerShape(Dimens.RadiusXl.dp()),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Scroll to bottom",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        // Composer
        Composer(
            text = composerText,
            onTextChange = { composerText = it },
            isGenerating = uiState.isGenerating,
            onSend = {
                val text = composerText.trim()
                if (text.isNotEmpty()) {
                    viewModel.send(text)
                    composerText = ""
                    keyboardController?.hide()
                }
            },
            onStop = { viewModel.stop() },
            focusRequester = focusRequester,
        )
    }
}

@Composable
fun MessageRow(
    message: ChatUiMessage,
    onCopy: (String) -> Unit,
    onRegenerate: () -> Unit,
    onRetry: (Long) -> Unit,
    onStop: () -> Unit,
) {
    val isUser = message.role == ChatRepository.ROLE_USER
    val isAssistant = message.role == ChatRepository.ROLE_ASSISTANT
    val showActions = isAssistant && !message.isStreaming

    val (bubbleColor, onBubble) = if (isUser) {
        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.SpaceXs.dp()),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        BoxWithConstraints {
            val maxWidth = this.maxWidth
            Surface(
                color = bubbleColor,
                shape = RoundedCornerShape(Dimens.RadiusLg.dp()),
                modifier = Modifier.widthIn(max = maxWidth * Dimens.ChatBubbleMaxWidthFraction),
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = Dimens.SpaceMd.dp(),
                        vertical = Dimens.SpaceSm.dp(),
                    ),
                ) {
                    MarkdownText(
                        text = if (message.text.isEmpty() && message.isStreaming) "…" else message.text,
                        color = onBubble,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (message.isStreaming) {
                        Spacer(Modifier.height(Dimens.SpaceXs.dp()))
                        Text(
                            text = "Generating…",
                            style = MaterialTheme.typography.labelSmall,
                            color = onBubble.copy(alpha = 0.7f),
                        )
                    }

                    if (message.isError) {
                        Spacer(Modifier.height(Dimens.SpaceXs.dp()))
                        Text(
                            text = "Generation failed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (isAssistant) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = Dimens.SpaceXs.dp()),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { onCopy(message.text) },
                                modifier = Modifier.size(Dimens.IconToolbar.dp()),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = onBubble.copy(alpha = 0.7f),
                                    modifier = Modifier.size(Dimens.IconInline.dp()),
                                )
                            }

                            if (message.isStreaming) {
                                IconButton(
                                    onClick = onStop,
                                    modifier = Modifier.size(Dimens.IconToolbar.dp()),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Stop,
                                        contentDescription = "Stop",
                                        tint = onBubble.copy(alpha = 0.7f),
                                        modifier = Modifier.size(Dimens.IconInline.dp()),
                                    )
                                }
                            } else if (message.isError) {
                                IconButton(
                                    onClick = { onRetry(message.id) },
                                    modifier = Modifier.size(Dimens.IconToolbar.dp()),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Retry",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(Dimens.IconInline.dp()),
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = onRegenerate,
                                    modifier = Modifier.size(Dimens.IconToolbar.dp()),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Regenerate",
                                        tint = onBubble.copy(alpha = 0.7f),
                                        modifier = Modifier.size(Dimens.IconInline.dp()),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Composer(
    text: String,
    onTextChange: (String) -> Unit,
    isGenerating: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    focusRequester: FocusRequester,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = Dimens.ElevationRaised.dp(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = Dimens.SpaceMd.dp(),
                    vertical = Dimens.SpaceSm.dp(),
                ),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceSm.dp()),
        ) {
            TextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(
                        min = Dimens.ComposerMinHeight.dp(),
                        max = Dimens.ComposerMaxHeight.dp(),
                    )
                    .focusRequester(focusRequester),
                placeholder = {
                    Text(
                        text = "Message…",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                textStyle = MaterialTheme.typography.bodyMedium,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
                shape = RoundedCornerShape(Dimens.RadiusLg.dp()),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onSend = { onSend() },
                ),
            )

            if (isGenerating) {
                Button(
                    onClick = onStop,
                    modifier = Modifier.height(Dimens.ComposerMinHeight.dp()),
                    shape = RoundedCornerShape(Dimens.RadiusLg.dp()),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = "Stop generation",
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            } else {
                Button(
                    onClick = onSend,
                    enabled = text.trim().isNotEmpty(),
                    modifier = Modifier.height(Dimens.ComposerMinHeight.dp()),
                    shape = RoundedCornerShape(Dimens.RadiusLg.dp()),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Send,
                        contentDescription = "Send message",
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}
