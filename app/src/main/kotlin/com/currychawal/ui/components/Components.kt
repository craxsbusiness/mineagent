package com.currychawal.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.currychawal.R
import com.currychawal.ui.theme.Dimens
import com.currychawal.ui.theme.dp

/**
 * Shared, theme-driven building blocks used by every screen. Keeping them in
 * one file means the parallel screen work all codes against a single, stable
 * contract — and there is exactly one source of truth for the app's visual
 * primitives (logo, toolbar, empty state, confirm dialog, chat bubble).
 */

// ---------------------------------------------------------------------------
// Logo — reuses the exact vector ports (never re-drawn).
// ---------------------------------------------------------------------------

/** The full Curry Chawal logo (tile + wordmark). Scales via [size]. */
@Composable
fun AppLogo(
    size: Dp = Dimens.IconLogoMedium.dp(),
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(R.drawable.logo_curry_chawal),
        contentDescription = "Curry Chawal",
        modifier = modifier.size(size),
    )
}

/** Just the roundel mark, for small inline contexts (toolbar, chips). */
@Composable
fun AppLogoMark(
    size: Dp = Dimens.IconList.dp(),
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(R.drawable.logo_curry_chawal_mark),
        contentDescription = null,
        modifier = modifier.size(size),
    )
}

// ---------------------------------------------------------------------------
// Top app bar
// ---------------------------------------------------------------------------

/**
 * Compact, theme-consistent toolbar. No elevation shadow, no oversized chrome:
 * a hairline title row with an optional back control and trailing actions.
 */
@Composable
fun ScreenToolbar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable (RowScope.() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp())
                .padding(horizontal = Dimens.SpaceXs.dp()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = Dimens.SpaceXs.dp()),
            )
            if (actions != null) {
                Row(verticalAlignment = Alignment.CenterVertically, content = { actions() })
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Empty state
// ---------------------------------------------------------------------------

/** A centered, quiet empty state with an icon, title, subtitle and action. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(Dimens.Space2Xl.dp()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimens.IconLogoMedium.dp()),
        )
        Spacer(Modifier.height(Dimens.SpaceLg.dp()))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(Dimens.SpaceXs.dp()))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(Dimens.SpaceLg.dp()))
            TextButton(onClick = onAction) {
                Text(actionLabel, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Confirm dialog
// ---------------------------------------------------------------------------

/** Standard themed confirm/cancel dialog used for destructive actions. */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(cancelLabel) }
        },
    )
}

// ---------------------------------------------------------------------------
// Chat bubble
// ---------------------------------------------------------------------------

/**
 * A single chat message bubble. [isUser] right-aligns and tints the bubble with
 * the primary ink; assistant bubbles stay on the surface with a hairline. The
 * body is rendered with [MarkdownText]. The bubble is bounded to ~86% of the
 * parent so long text never breaks the screen.
 */
@Composable
fun ChatBubble(
    text: String,
    isUser: Boolean,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false,
) {
    val (bubbleColor, onBubble) = if (isUser) {
        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.SpaceSm.dp(), vertical = Dimens.SpaceXs.dp()),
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
                    modifier = Modifier
                        .padding(horizontal = Dimens.SpaceMd.dp(), vertical = Dimens.SpaceSm.dp()),
                ) {
                    MarkdownText(
                        text = if (text.isEmpty() && isStreaming) "…" else text,
                        color = onBubble,
                    )
                }
            }
        }
    }
}
