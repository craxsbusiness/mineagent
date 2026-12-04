package com.currychawal.ui.screens.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.currychawal.ui.components.AppLogo
import com.currychawal.ui.theme.Dimens
import com.currychawal.ui.theme.dp

/**
 * First-run explainer. Everything on this screen is factual copy about how the
 * app works; there is one real control — [onDone] — which signals "proceed"
 * to the app root. The root (not this screen) persists the welcome-seen flag
 * via [com.currychawal.data.settings.SettingsRepository.markWelcomeSeen] and
 * owns navigation, so this screen stays decoupled from settings and routing.
 *
 * No sign-in, no account, no telemetry — that is a core requirement and is
 * stated plainly below.
 */
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(Dimens.Space2Xl.dp()))
        AppLogo(size = Dimens.IconLogoLarge.dp())
        Spacer(Modifier.height(Dimens.SpaceLg.dp()))
        Text(
            text = "A little intelligence, served offline.",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Dimens.SpaceXl.dp()),
        )
        Spacer(Modifier.height(Dimens.SpaceXl.dp()))

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.SpaceXl.dp())) {
            FeatureCard(
                title = "Runs fully on-device",
                subtitle = "The model runs on your phone's own CPU. No servers, no cloud, no accounts.",
            )
            Spacer(Modifier.height(Dimens.SpaceSm.dp()))
            FeatureCard(
                title = "Download once, work offline",
                subtitle = "You download one small model (about half a gigabyte). After that it works with no internet at all.",
            )
            Spacer(Modifier.height(Dimens.SpaceSm.dp()))
            FeatureCard(
                title = "Your chats stay here",
                subtitle = "Conversations are stored only on this device. Nothing is uploaded — no sign-in, no account, no telemetry.",
            )
        }
        Spacer(Modifier.height(Dimens.Space2Xl.dp()))

        Button(onClick = onDone) {
            Text("Get started")
        }
        Box(Modifier.height(Dimens.Space2Xl.dp()))
    }
}

/** One short bullet card: a check icon, a bold title and a two-line subtitle. */
@Composable
private fun FeatureCard(title: String, subtitle: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(Dimens.RadiusMd.dp()),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = Dimens.SpaceMd.dp(),
                vertical = Dimens.SpaceSm.dp(),
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(Dimens.IconInline.dp()),
            )
            Spacer(Modifier.width(Dimens.SpaceSm.dp()))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Dimens.SpaceXs.dp()))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
