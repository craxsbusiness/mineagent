package com.currychawal.ui.screens.models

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.currychawal.data.model.DownloadState
import com.currychawal.data.model.ModelSpec
import com.currychawal.ui.components.ConfirmDialog
import com.currychawal.ui.components.ScreenToolbar
import com.currychawal.ui.theme.Dimens
import com.currychawal.ui.theme.dp

/**
 * Model Manager screen — lists every catalog model with its download state
 * and per-row actions (download, pause, cancel, resume, retry, set active,
 * delete). Destructive delete is gated behind a [ConfirmDialog].
 *
 * Exact top-level signature required by the NavHost:
 *   @Composable fun ModelManagerScreen(onBack: () -> Unit)
 *
 * The ViewModel is self-created via the factory pattern from the screen contract.
 */
@Composable
fun ModelManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: ModelManagerViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return ModelManagerViewModel(context.applicationContext).let { it as T }
            }
        }
    )

    val activeModelId by vm.activeModelId.collectAsState()
    val modelStates by vm.modelStates.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ScreenToolbar(title = "Models", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(Dimens.SpaceMd.dp()),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceMd.dp()),
        ) {
            items(vm.models) { spec ->
                val state = modelStates[spec.id] ?: DownloadState.Idle
                ModelRow(
                    spec = spec,
                    state = state,
                    isActive = activeModelId == spec.id,
                    onDownload = { vm.download(spec) },
                    onPause = { vm.pause(spec) },
                    onCancel = { vm.cancel(spec) },
                    onRetry = { vm.retry(spec) },
                    onSetActive = { vm.setActive(spec) },
                    onDelete = { vm.delete(spec) },
                )
            }
        }
    }
}

/** One model card: name, size, blurb, 4 GB suitability, and state-driven actions. */
@Composable
private fun ModelRow(
    spec: ModelSpec,
    state: DownloadState,
    isActive: Boolean,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onSetActive: () -> Unit,
    onDelete: () -> Unit,
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // The active checkmark only makes sense while the file is actually
    // downloaded; a "set active" model whose file was deleted still needs
    // the Download affordance.
    val showsActive = isActive && state is DownloadState.Completed

    val (containerColor, contentColor) = if (showsActive) {
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        shape = RoundedCornerShape(Dimens.RadiusMd.dp()),
        elevation = CardDefaults.cardElevation(defaultElevation = Dimens.ElevationRaised.dp()),
    ) {
        Column(modifier = Modifier.padding(Dimens.SpaceMd.dp())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = spec.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = contentColor,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (showsActive) {
                            Spacer(Modifier.width(Dimens.SpaceSm.dp()))
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Active model",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(Dimens.IconInline.dp()),
                            )
                        }
                    }
                    Spacer(Modifier.height(Dimens.SpaceXs.dp()))
                    Text(
                        text = "${spec.quantization}  •  ${ModelManagerViewModel.formatSize(spec.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.7f),
                    )
                }

                Spacer(Modifier.width(Dimens.SpaceSm.dp()))
                SuitabilityBadge(
                    recommendedFor4Gb = spec.recommendedFor4Gb,
                    contentColor = contentColor,
                )
            }

            Spacer(Modifier.height(Dimens.SpaceXs.dp()))
            Text(
                text = spec.blurb,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(Dimens.SpaceSm.dp()))
            ModelActions(
                state = state,
                spec = spec,
                showsActive = showsActive,
                contentColor = contentColor,
                onDownload = onDownload,
                onPause = onPause,
                onCancel = onCancel,
                onRetry = onRetry,
                onSetActive = onSetActive,
                onDelete = { showDeleteConfirm = true },
            )
        }
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = "Delete ${spec.displayName}?",
            message = "This removes the downloaded model file from this phone. You can download it again later.",
            confirmLabel = "Delete",
            cancelLabel = "Cancel",
            onConfirm = {
                onDelete()
                showDeleteConfirm = false
            },
            onCancel = { showDeleteConfirm = false },
        )
    }
}

/** Badge for whether a model is comfortable on a 4 GB device. */
@Composable
private fun SuitabilityBadge(recommendedFor4Gb: Boolean, contentColor: Color) {
    val (icon, label, tint) = if (recommendedFor4Gb) {
        Triple(
            Icons.Filled.CheckCircle,
            "OK on 4 GB",
            MaterialTheme.colorScheme.tertiary,
        )
    } else {
        Triple(
            Icons.Filled.Warning,
            "Heavy on 4 GB",
            MaterialTheme.colorScheme.error,
        )
    }

    Surface(
        color = tint.copy(alpha = 0.12f),
        shape = RoundedCornerShape(Dimens.RadiusSm.dp()),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = Dimens.SpaceSm.dp(),
                vertical = Dimens.SpaceXs.dp(),
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(Dimens.IconInline.dp()),
            )
            Spacer(Modifier.width(Dimens.SpaceXs.dp()))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
            )
        }
    }
}

/** The action strip, chosen by [state]. Every control does a real thing. */
@Composable
private fun ModelActions(
    state: DownloadState,
    spec: ModelSpec,
    showsActive: Boolean,
    contentColor: Color,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onSetActive: () -> Unit,
    onDelete: () -> Unit,
) {
    when (state) {
        DownloadState.Idle ->
            DownloadRow(onDownload, contentColor)

        is DownloadState.Running ->
            ProgressStrip(
                caption = "Downloading…",
                downloaded = state.downloaded,
                total = state.total,
                contentColor = contentColor,
            ) {
                TextButton(onClick = onPause) {
                    InlineButtonLabel(Icons.Filled.Pause, "Pause", contentColor)
                }
                Spacer(Modifier.width(Dimens.SpaceSm.dp()))
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
            }

        is DownloadState.Paused ->
            ProgressStrip(
                caption = "Paused",
                downloaded = state.downloaded,
                total = spec.sizeBytes,
                contentColor = contentColor,
            ) {
                Button(onClick = onRetry) {
                    InlineButtonLabel(Icons.Filled.PlayArrow, "Resume")
                }
                Spacer(Modifier.width(Dimens.SpaceSm.dp()))
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
            }

        is DownloadState.Completed ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!showsActive) {
                    Button(onClick = onSetActive) {
                        Text("Set active")
                    }
                    Spacer(Modifier.width(Dimens.SpaceSm.dp()))
                }
                TextButton(onClick = onDelete) {
                    InlineButtonLabel(
                        Icons.Filled.Delete,
                        "Delete",
                        MaterialTheme.colorScheme.error,
                    )
                }
            }

        is DownloadState.Failed ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Error,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(Dimens.IconInline.dp()),
                    )
                    Spacer(Modifier.width(Dimens.SpaceXs.dp()))
                    Text(
                        text = state.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(Dimens.SpaceSm.dp()))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (state.canResume) {
                        Button(onClick = onRetry) {
                            InlineButtonLabel(Icons.Filled.PlayArrow, "Resume")
                        }
                        Spacer(Modifier.width(Dimens.SpaceSm.dp()))
                    }
                    TextButton(onClick = onRetry) {
                        Text("Start over")
                    }
                }
            }
    }
}

/** Simple "Download" row for models not yet on disk. */
@Composable
private fun DownloadRow(onDownload: () -> Unit, contentColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Button(onClick = onDownload) {
            InlineButtonLabel(Icons.Filled.Download, "Download")
        }
    }
}

/** A progress bar with a caption, plus trailing action buttons. */
@Composable
private fun ProgressStrip(
    caption: String,
    downloaded: Long,
    total: Long,
    contentColor: Color,
    actions: @Composable () -> Unit,
) {
    val fraction = if (total > 0) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.8f),
            )
            Text(
                text = "${ModelManagerViewModel.formatSize(downloaded)} / ${ModelManagerViewModel.formatSize(total)}",
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.7f),
            )
        }
        Spacer(Modifier.height(Dimens.SpaceXs.dp()))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primaryContainer,
        )
        Spacer(Modifier.height(Dimens.SpaceSm.dp()))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            actions()
        }
    }
}

/** Icon + label inside a button, aligned. */
@Composable
private fun InlineButtonLabel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onPrimary,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(Dimens.IconInline.dp()),
        )
        Spacer(Modifier.width(Dimens.SpaceXs.dp()))
        Text(label)
    }
}
