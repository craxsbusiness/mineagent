package com.currychawal.data

import com.currychawal.data.db.AppDatabase
import com.currychawal.data.db.ChatDao
import com.currychawal.data.db.ChatEntity
import com.currychawal.data.db.MessageDao
import com.currychawal.data.db.MessageEntity
import kotlinx.coroutines.flow.Flow

/**
 * The single seam between the chat UI (Phase 5) and Room. All methods are
 * suspend/flow-based and never block the main thread.
 *
 * In-progress streaming writes follow this shape: insert the assistant
 * message with [MessageEntity.completed] = false, update [content] as tokens
 * arrive (throttled), and finally [markAssistantMessageCompleted]. If the
 * process dies mid-stream, the row stays incomplete so the UI can resume
 * rather than showing a truncated answer as final.
 */
class ChatRepository(
    private val db: AppDatabase,
) {
    private val chats: ChatDao get() = db.chatDao()
    private val messages: MessageDao get() = db.messageDao()

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"

        fun from(context: android.content.Context) = ChatRepository(AppDatabase.get(context))
    }

    // --- chat-level --------------------------------------------------------

    suspend fun createChat(title: String, modelId: String?): ChatEntity {
        val now = System.currentTimeMillis()
        val id = chats.insert(ChatEntity(0, title.trim().ifEmpty { "New chat" }, now, now, modelId))
        return chats.getById(id) ?: ChatEntity(id, title, now, now, modelId)
    }

    fun observeChats(): Flow<List<ChatEntity>> = chats.observeAll()

    fun observeChats(query: String): Flow<List<ChatEntity>> = chats.observeByQuery(query)

    suspend fun getChat(chatId: Long): ChatEntity? = chats.getById(chatId)

    /** Rename a conversation. Bumps [ChatEntity.updatedAt] so it floats to the top. */
    suspend fun renameChat(chat: ChatEntity, newTitle: String) {
        val trimmed = newTitle.trim().ifEmpty { chat.title }
        val updated = chat.copy(title = trimmed, updatedAt = System.currentTimeMillis())
        chats.update(updated)
    }

    /** Delete a conversation and, via FK cascade, all of its messages. */
    suspend fun deleteChat(chat: ChatEntity) {
        messages.deleteForChat(chat.id)
        chats.delete(chat)
    }

    suspend fun clearAllChats() = chats.clearAll()

    // --- message-level -----------------------------------------------------

    suspend fun addMessage(chatId: Long, role: String, content: String): MessageEntity {
        val now = System.currentTimeMillis()
        val entity = MessageEntity(0, chatId, role, content, now, completed = role != ROLE_ASSISTANT)
        messages.upsert(entity)
        touchChat(chatId, now)
        return entity
    }

    /** Insert the assistant's placeholder before streaming; returns its id. */
    suspend fun beginAssistantMessage(chatId: Long): Long =
        messages.insert(MessageEntity(0, chatId, ROLE_ASSISTANT, "", System.currentTimeMillis(), completed = false))

    /** Overwrite the in-progress assistant text (call throttled, not per-token). */
    suspend fun updateAssistantMessage(messageId: Long, content: String) {
        messages.setContent(messageId, content)
    }

    /** Finalise an in-progress assistant message (full or user-stopped reply). */
    suspend fun markAssistantMessageCompleted(messageId: Long) {
        messages.markCompleted(messageId)
    }

    /** The most recent unfinished assistant message, if any (process-death recovery). */
    suspend fun pendingAssistantInChat(chatId: Long): MessageEntity? = messages.findPendingInChat(chatId)

    fun observeMessages(chatId: Long): Flow<List<MessageEntity>> = messages.observeByChat(chatId)

    suspend fun messagesOf(chatId: Long): List<MessageEntity> = messages.getByChat(chatId)

    private suspend fun touchChat(chatId: Long, now: Long) {
        chats.getById(chatId)?.let { chats.update(it.copy(updatedAt = now, modelId = it.modelId)) }
    }
}
