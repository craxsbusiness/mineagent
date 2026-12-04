package com.currychawal.ui.screens.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.currychawal.ui.components.AppLogo
import com.currychawal.ui.theme.Dimens
import com.currychawal.ui.theme.dp
import kotlinx.coroutines.delay

/**
 * Cold-start splash: the full-screen logo, wordmark and tagline on the app
 * background. No spinner for the start itself — a subtle, short progress
 * indicator shows only while the first-run flag read settles.
 *
 * Routing is owned by the app root: [onReady] fires exactly once, after the
 * logo has settled ([SPLASH_SETTLE_MS]), and the root navigates to its own
 * `splashTarget` (welcome on first run, chat afterwards). This screen neither
 * reads the flag nor knows where it lands — the decision stays decoupled in
 * [com.currychawal.ui.navigation.RootViewModel].
 */
@Composable
fun SplashScreen(onReady: () -> Unit) {
    var settled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(SPLASH_SETTLE_MS)
        settled = true
        onReady()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AppLogo(size = Dimens.IconLogoLarge.dp())
            Spacer(Modifier.height(Dimens.SpaceMd.dp()))
            Text(
                text = "Curry Chawal",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(Dimens.SpaceXs.dp()))
            Text(
                text = "A little intelligence, served offline.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (!settled) {
                Spacer(Modifier.height(Dimens.SpaceLg.dp()))
                LinearProgressIndicator(
                    modifier = Modifier.width(Dimens.IconLogoMedium.dp()),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }
}

/** How long the logo sits before handing off to the root. */
private const val SPLASH_SETTLE_MS = 600L
