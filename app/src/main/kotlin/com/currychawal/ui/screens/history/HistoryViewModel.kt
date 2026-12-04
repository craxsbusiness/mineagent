package com.currychawal.ui.screens.history

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.currychawal.data.ChatRepository
import com.currychawal.data.db.ChatEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One screen's worth of UI state for the conversation history.
 *
 * [chats] is always sorted newest-first (by [ChatEntity.updatedAt] descending)
 * regardless of what the repository returns, so the UI never has to re-sort.
 * [query] mirrors the search field and is what the repository filters on.
 */
data class HistoryUiState(
    val chats: List<ChatEntity> = emptyList(),
    val query: String = "",
)

/**
 * Backs the History screen. Owns the search query and the filtered chat list
 * (both as a single [uiState]), and exposes the three mutations the screen
 * can trigger: [newChat], [rename], [delete].
 *
 * Built from a [Context] via the `viewModel { }` factory at the host — the
 * repository is cheap to construct and scoped to this ViewModel, so a fresh
 * instance per screen visit is fine.
 */
class HistoryViewModel(context: Context) : ViewModel() {

    private val repository: ChatRepository = ChatRepository.from(context)

    private val query = MutableStateFlow("")

    /**
     * The search filter the repository observes. flatMapLatest means typing
     * cancels any in-flight query and re-subscribes with the new term, so the
     * list always reflects the newest keystroke.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<HistoryUiState> =
        query
            .flatMapLatest { q -> repository.observeChats(q) }
            .map { chats -> chats.sortedByDescending { it.updatedAt } }
            .combine(query) { chats, q -> HistoryUiState(chats = chats, query = q) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = HistoryUiState(),
            )

    /** Update the search filter (filter-as-you-type). */
    fun setQuery(value: String) {
        query.value = value
    }

    /** Create a fresh empty conversation; it appears at the top of the list. */
    fun newChat() {
        viewModelScope.launch {
            repository.createChat(title = "New chat", modelId = null)
        }
    }

    /** Rename [chat] to [newTitle]. Empty input keeps the current title. */
    fun rename(chat: ChatEntity, newTitle: String) {
        viewModelScope.launch {
            repository.renameChat(chat, newTitle)
        }
    }

    /** Delete [chat] and, via FK cascade, all of its messages. */
    fun delete(chat: ChatEntity) {
        viewModelScope.launch {
            repository.deleteChat(chat)
        }
    }
}
