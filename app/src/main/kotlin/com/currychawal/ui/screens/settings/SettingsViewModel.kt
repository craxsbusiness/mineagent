package com.currychawal.ui.screens.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.currychawal.data.ChatRepository
import com.currychawal.data.model.ModelCatalog
import com.currychawal.data.settings.SettingsRepository
import com.currychawal.data.settings.ThemeMode
import com.currychawal.data.settings.settingsDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** UI state for the Settings screen. */
data class SettingsUiState(
    val themeMode: ThemeMode,
    val contextSize: Int,
    val activeModelName: String,
    val activeModelDisplayName: String,
    val appVersion: String,
)

/**
 * ViewModel for the Settings screen.
 *
 * All repository reads and writes happen on [viewModelScope] — the screen
 * only observes [uiState] and calls the setters below. Every setter writes
 * through to [SettingsRepository] (DataStore) immediately, so choices
 * survive a launch.
 */
class SettingsViewModel(context: Context) : ViewModel() {

    private val appContext: Context = context.applicationContext
    private val settings: SettingsRepository = SettingsRepository(appContext.settingsDataStore)
    private val chatRepository: ChatRepository = ChatRepository.from(appContext)
    private val appVersion: String = appVersionOf(appContext)

    /**
     * Seeded with the repository defaults so the screen never sees a null
     * state; the collection loop below replaces it with the live values.
     */
    private val _uiState = MutableStateFlow(
        SettingsUiState(
            themeMode = ThemeMode.SYSTEM,
            contextSize = 1024,
            activeModelName = ModelCatalog.default.id,
            activeModelDisplayName = ModelCatalog.default.displayName,
            appVersion = appVersion,
        ),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(settings.themeMode, settings.contextSize, settings.activeModelId) { theme, contextSize, activeId ->
                val spec = ModelCatalog.byId(activeId) ?: ModelCatalog.default
                SettingsUiState(
                    themeMode = theme,
                    contextSize = contextSize,
                    activeModelName = spec.id,
                    activeModelDisplayName = spec.displayName,
                    appVersion = appVersion,
                )
            }.collect { _uiState.value = it }
        }
    }

    /** Persist a theme preference; takes effect immediately app-wide. */
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    /** Persist the chosen context window size. */
    fun setContextSize(size: Int) {
        viewModelScope.launch { settings.setContextSize(size) }
    }

    /** Destructive: deletes every saved conversation (and their messages). */
    fun clearAllConversations() {
        viewModelScope.launch { chatRepository.clearAllChats() }
    }

    private fun appVersionOf(context: Context): String =
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        } catch (e: Exception) {
            ""
        }
}

/**
 * Self-created ViewModel factory (no DI framework), matching the screen
 * contract: build [SettingsViewModel] from the application context.
 */
@Composable
fun SettingsScreenViewModel(): SettingsViewModel {
    val context = LocalContext.current
    return viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SettingsViewModel(context.applicationContext) as T
        }
    )
}
