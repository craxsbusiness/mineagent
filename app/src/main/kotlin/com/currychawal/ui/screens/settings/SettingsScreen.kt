package com.currychawal.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.currychawal.data.settings.ThemeMode
import com.currychawal.ui.components.AppLogoMark
import com.currychawal.ui.components.ConfirmDialog
import com.currychawal.ui.components.ScreenToolbar
import com.currychawal.ui.theme.Dimens
import com.currychawal.ui.theme.dp

/**
 * Settings hub: appearance (theme), context window, the active model
 * (read-only — it is changed in the Model Manager), about info, and one
 * destructive action (clear all conversations) gated behind a confirm dialog.
 *
 * The ViewModel is self-created from the application context; every control
 * writes through to the settings DataStore immediately.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val vm: SettingsViewModel = SettingsScreenViewModel()
    val state: SettingsUiState = vm.uiState.collectAsState().value

    var showClearDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        ScreenToolbar(
            title = "Settings",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.SpaceLg.dp())
                .padding(bottom = Dimens.Space2Xl.dp()),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceLg.dp()),
        ) {
            // --- Appearance -------------------------------------------------
            SectionHeader("Appearance")
            ThemeRow(
                selected = state.themeMode,
                onSelected = vm::setThemeMode,
            )
            SectionNote("Follows the system dark-mode setting when set to System.")

            HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.SpaceSm.dp()))

            // --- Context window ----------------------------------------------
            SectionHeader("Context size")
            ContextSizeRow(
                selected = state.contextSize,
                onSelected = vm::setContextSize,
            )
            SectionNote("Tokens each conversation may use. 2048 uses more memory.")

            HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.SpaceSm.dp()))

            // --- Active model (read-only) -------------------------------------
            SectionHeader("Active model")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.SpaceXs.dp()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = state.activeModelDisplayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = Dimens.SpaceSm.dp()),
                )
                Text(
                    text = "Changed in Model Manager",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.SpaceSm.dp()))

            // --- About ---------------------------------------------------------
            SectionHeader("About")
            AboutBlock(appVersion = state.appVersion)

            HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.SpaceSm.dp()))

            // --- Danger zone ----------------------------------------------------
            TextButton(
                onClick = { showClearDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Clear all conversations" },
            ) {
                Text(
                    text = "Clear all conversations",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    if (showClearDialog) {
        ConfirmDialog(
            title = "Clear all conversations?",
            message = "This permanently deletes every saved conversation and its messages. There is no undo.",
            confirmLabel = "Clear",
            cancelLabel = "Cancel",
            onConfirm = {
                showClearDialog = false
                vm.clearAllConversations()
            },
            onCancel = { showClearDialog = false },
        )
    }
}

// ---------------------------------------------------------------------------
// Private building blocks
// ---------------------------------------------------------------------------

/** Small-caps style section label. */
@Composable
private fun SectionHeader(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Supporting one-line note under a control. */
@Composable
private fun SectionNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Segmented row: System / Light / Dark, bound to [ThemeMode]. */
@Composable
private fun ThemeRow(
    selected: ThemeMode,
    onSelected: (ThemeMode) -> Unit,
) {
    val options: List<Pair<ThemeMode, String>> = listOf(
        ThemeMode.SYSTEM to "System",
        ThemeMode.LIGHT to "Light",
        ThemeMode.DARK to "Dark",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(Dimens.RadiusMd.dp()),
            ),
    ) {
        options.forEach { (mode, label) ->
            val isSelected = selected == mode
            TextButton(
                onClick = { onSelected(mode) },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Theme: $label" },
                shape = RoundedCornerShape(Dimens.RadiusMd.dp()),
                colors = ButtonDefaults.textButtonColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Segmented row for the supported context window sizes: 1024 / 2048. */
@Composable
private fun ContextSizeRow(
    selected: Int,
    onSelected: (Int) -> Unit,
) {
    val options = listOf(1024, 2048)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(Dimens.RadiusMd.dp()),
            ),
    ) {
        options.forEach { size ->
            val isSelected = selected == size
            TextButton(
                onClick = { onSelected(size) },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Context size: $size tokens" },
                shape = RoundedCornerShape(Dimens.RadiusMd.dp()),
                colors = ButtonDefaults.textButtonColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                    else Color.Transparent,
                    contentColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Text(
                    text = "$size",
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

/** App identity block: logo, name, tagline, version, offline note. */
@Composable
private fun AboutBlock(appVersion: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs.dp()),
    ) {
        AppLogoMark(size = Dimens.IconLogoMedium.dp())
        Text(
            text = "Curry Chawal",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "A little intelligence, served offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (appVersion.isNotBlank()) {
            Text(
                text = "Version $appVersion",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "Fully offline: no account, no cloud, no telemetry. Everything stays on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}