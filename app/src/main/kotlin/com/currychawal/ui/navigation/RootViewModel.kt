package com.currychawal.ui.navigation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.currychawal.data.settings.SettingsRepository
import com.currychawal.data.settings.settingsDataStore
import com.currychawal.data.settings.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * App-level view model. Two jobs:
 *
 *  - decide where the splash lands (welcome on first run, chat afterwards)
 *    by reading [SettingsRepository.hasSeenWelcome];
 *  - drive the theme so [com.currychawal.ui.theme.CurryChawalTheme] follows the
 *    user's [ThemeMode] (SYSTEM / LIGHT / DARK) live.
 *
 * Built from a [Context] via the `viewModel { }` factory at the host, so the
 * whole app has exactly one instance.
 */
class RootViewModel(context: Context) : ViewModel() {

    private val settings: SettingsRepository = SettingsRepository(context.settingsDataStore)

    private val _splashTarget = MutableStateFlow(Routes.WELCOME)
    val splashTarget: StateFlow<String> = _splashTarget

    val themeMode: kotlinx.coroutines.flow.Flow<ThemeMode> = settings.themeMode

    init {
        viewModelScope.launch {
            val seen = settings.hasSeenWelcome.first()
            _splashTarget.value = if (seen) Routes.CHAT else Routes.WELCOME
        }
    }

    /** Where to go when the splash finishes. */
    fun targetAfterSplash(): String = _splashTarget.value
}
