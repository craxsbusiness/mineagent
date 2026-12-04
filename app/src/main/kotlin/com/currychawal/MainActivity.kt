package com.currychawal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.currychawal.data.settings.SettingsRepository
import com.currychawal.data.settings.ThemeMode
import com.currychawal.data.settings.settingsDataStore
import com.currychawal.ui.navigation.RootViewModel
import com.currychawal.ui.navigation.Routes
import com.currychawal.ui.screens.chat.ChatScreen
import com.currychawal.ui.screens.chat.ChatViewModel
import com.currychawal.ui.screens.history.HistoryScreen
import com.currychawal.ui.screens.models.ModelManagerScreen
import com.currychawal.ui.screens.settings.SettingsScreen
import com.currychawal.ui.screens.welcome.SplashScreen
import com.currychawal.ui.screens.welcome.WelcomeScreen
import com.currychawal.ui.theme.CurryChawalTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * The single activity. Everything is Compose navigation on top of it:
 *
 *   splash → (welcome | chat) → chat ⇄ models / settings / history
 *
 * Edge-to-edge is enabled here once; each screen consumes the insets it needs
 * (the composer imePadding()s itself, toolbars pad by statusBars). The theme
 * follows the user's [ThemeMode] preference live via [RootViewModel].
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CurryChawalApp()
        }
    }
}

@Composable
private fun CurryChawalApp() {
    val context = LocalContext.current
    val appContext = context.applicationContext

    // Activity-scoped VMs: the engine-bearing ChatViewModel and the theme/splash
    // RootViewModel both live as long as the activity, surviving navigation.
    val rootVm: RootViewModel = viewModel(
        factory = simpleFactory { RootViewModel(appContext) },
    )
    val chatVm: ChatViewModel = viewModel(
        factory = simpleFactory { ChatViewModel(appContext) },
    )

    val themeMode by rootVm.themeMode.collectAsStateInitial(ThemeMode.SYSTEM)
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    CurryChawalTheme(darkTheme = darkTheme) {
        AppNavHost(rootVm = rootVm, chatVm = chatVm, settings = SettingsRepository(appContext.settingsDataStore))
    }
}

@Composable
private fun AppNavHost(
    rootVm: RootViewModel,
    chatVm: ChatViewModel,
    settings: SettingsRepository,
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    NavHost(navController = navController, startDestination = Routes.SPLASH) {
        composable(Routes.SPLASH) {
            SplashScreen(
                onReady = {
                    navController.navigate(rootVm.targetAfterSplash()) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(Routes.WELCOME) {
            WelcomeScreen(
                onDone = {
                    scope.launch {
                        settings.markWelcomeSeen()
                        navController.navigate(Routes.CHAT) {
                            popUpTo(Routes.WELCOME) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
            )
        }

        composable(Routes.CHAT) {
            ChatScreen(
                viewModel = chatVm,
                onOpenModelManager = { navController.navigate(Routes.MODELS) },
                onOpenHistory = { navController.navigate(Routes.HISTORY) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(Routes.MODELS) {
            ModelManagerScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.HISTORY) {
            HistoryScreen(
                onBack = { navController.popBackStack() },
                onOpenChat = { chatId ->
                    navController.navigate(Routes.chat(chatId)) { launchSingleTop = true }
                },
            )
        }

        composable(Routes.CHAT_WITH_ID) { entry ->
            val chatId = entry.arguments?.getString("chatId")?.toLongOrNull() ?: 0L
            // Entering with a concrete conversation: select it, then show chat.
            // The selection happens once per arrival.
            androidx.compose.runtime.LaunchedEffect(chatId) {
                if (chatId > 0L) chatVm.openChat(chatId)
            }
            ChatScreen(
                viewModel = chatVm,
                onOpenModelManager = { navController.navigate(Routes.MODELS) },
                onOpenHistory = { navController.navigate(Routes.HISTORY) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
    }
}

/** Minimal factory helper: builds one ViewModel type with a lambda. */
private inline fun <reified T : ViewModel> simpleFactory(
    crossinline create: () -> T,
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = create() as VM
}

/** collectAsState with a stable initial value for a plain [Flow]. */
@Composable
private fun <T> kotlinx.coroutines.flow.Flow<T>.collectAsStateInitial(initial: T): androidx.compose.runtime.State<T> =
    collectAsState(initial = initial)
