package com.currychawal.ui.screens.models

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.currychawal.data.model.DownloadState
import com.currychawal.data.model.GgufValidation
import com.currychawal.data.model.GgufValidator
import com.currychawal.data.model.ModelCatalog
import com.currychawal.data.model.ModelDownloader
import com.currychawal.data.model.ModelSpec
import com.currychawal.data.settings.SettingsRepository
import com.currychawal.data.settings.settingsDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel for the Model Manager screen.
 *
 * Owns a [ModelDownloader] and a [SettingsRepository]. The downloader tracks
 * only one in-flight download, so this VM fans that single [DownloadState]
 * stream out into a per-model map keyed by model id — the UI renders one row
 * per catalog entry, each with its own progress and actions.
 *
 * Before a downloaded model is promoted to [DownloadState.Completed] it also
 * has to pass [GgufValidator.validate] (a structural GGUF gate; the SHA-256
 * digest is already enforced by the downloader itself).
 */
class ModelManagerViewModel(applicationContext: Context) : ViewModel() {

    private val downloader = ModelDownloader(applicationContext)
    private val settings = SettingsRepository(applicationContext.settingsDataStore)

    /** The model the user selected as active for inference (null = none yet). */
    val activeModelId: StateFlow<String?> =
        settings.activeModelId.stateIn(viewModelScope, SharingStarted.Lazily, null)

    /** Per-model download state; absent entry == idle. */
    private val _modelStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val modelStates: StateFlow<Map<String, DownloadState>> = _modelStates

    /** All catalog models (stable, display order). */
    val models: List<ModelSpec> = ModelCatalog.models

    init {
        // Seed from disk: any model whose final file already exists counts as
        // completed even before the downloader says a word.
        val seeded = models
            .filter { downloader.finalFile(it).exists() }
            .associateBy({ it.id }, { DownloadState.Completed(it, downloader.finalFile(it)) })
        _modelStates.value = seeded

        // Fan the downloader's single stream out per model.
        viewModelScope.launch {
            downloader.state.collect { state ->
                when (state) {
                    is DownloadState.Running -> {
                        _modelStates.value = _modelStates.value + (state.spec.id to state)
                    }
                    is DownloadState.Paused -> {
                        _modelStates.value = _modelStates.value + (state.spec.id to state)
                    }
                    is DownloadState.Failed -> {
                        _modelStates.value = _modelStates.value + (state.spec.id to state)
                    }

                    is DownloadState.Completed -> {
                        // Structural gate: reject files that fail to parse as GGUF.
                        val validation = withContext(Dispatchers.IO) {
                            GgufValidator.validate(state.file)
                        }
                        val effective = when (validation) {
                            is GgufValidation.Valid -> state
                            is GgufValidation.Invalid -> {
                                // Tidy the bad file so a Retry starts fresh.
                                state.file.delete()
                                DownloadState.Failed(
                                    spec = state.spec,
                                    reason = "downloaded file is not a valid model (${validation.reason})",
                                    canResume = false,
                                )
                            }
                        }
                        _modelStates.value = _modelStates.value + (state.spec.id to effective)
                    }

                    DownloadState.Idle -> {
                        // The global stream resets to idle after a pause/cancel.
                        // Only demote transient states; a completed model (its file
                        // still on disk) keeps its entry.
                        val updated = _modelStates.value.toMutableMap()
                        for ((id, entry) in updated) {
                            when (entry) {
                                is DownloadState.Running,
                                is DownloadState.Paused,
                                is DownloadState.Failed -> updated[id] = DownloadState.Idle
                                else -> {}
                            }
                        }
                        _modelStates.value = updated
                    }
                }
            }
        }
    }

    /** Start, or resume from an existing `.part`, downloading [spec]. */
    fun download(spec: ModelSpec) {
        val current = downloader.state.value
        if (current is DownloadState.Running && current.spec.id != spec.id) return
        if (current is DownloadState.Paused && current.spec.id != spec.id) return

        viewModelScope.launch {
            downloader.download(spec)
        }
    }

    /** Ask the running download of [spec] to pause after the current chunk. */
    fun pause(spec: ModelSpec) {
        val current = downloader.state.value
        if (current is DownloadState.Running && current.spec.id == spec.id) {
            downloader.pause()
        }
    }

    /** Stop the active download of [spec] and discard its partial file. */
    fun cancel(spec: ModelSpec) {
        val current = downloader.state.value
        when (current) {
            is DownloadState.Running -> if (current.spec.id == spec.id) downloader.cancel(spec)
            is DownloadState.Paused -> if (current.spec.id == spec.id) downloader.cancel(spec)
            else -> {}
        }
    }

    /** Continue a paused or resumable download of [spec]. */
    fun resume(spec: ModelSpec) {
        download(spec)
    }

    /** Start over after a failure of [spec]. */
    fun retry(spec: ModelSpec) {
        download(spec)
    }

    /** Mark [spec] as the active model for inference. */
    fun setActive(spec: ModelSpec) {
        viewModelScope.launch {
            settings.setActiveModel(spec.id)
        }
    }

    /** Delete a downloaded model file and drop it from the local list. */
    fun delete(spec: ModelSpec) {
        if (downloader.deleteModel(spec)) {
            _modelStates.value = _modelStates.value - spec.id
        }
    }

    /** Human-readable size string (KB/MB/GB). */
    companion object {
        fun formatSize(bytes: Long): String = when {
            bytes >= 1_000_000_000L -> "%.2f GB".format(bytes / 1_000_000_000.0)
            bytes >= 1_000_000L -> "%.1f MB".format(bytes / 1_000_000.0)
            else -> "%.1f KB".format(bytes / 1000.0)
        }
    }
}
