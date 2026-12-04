package com.currychawal.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A conversation. The model id is the [ModelSpec.id] that was active when
 * the last user message in this conversation was sent; it is advisory for
 * re-loading the right model when the user opens an old chat.
 */
@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Catalog model id used for the most recent turn, e.g. "q4_k_m". */
    val modelId: String?,
)

/**
 * A single turn in a conversation.
 *
 * [role] is "user" or "assistant". [completed] is false while the assistant
 * reply is still streaming; it is set true when the final token lands (or a
 * user-initiated stop). If the process dies mid-stream, [completed] stays
 * false so the UI can offer "resume / regenerate" rather than showing a
 * silently truncated answer as if it were the whole reply.
 */
@Entity(
    tableName = "messages",
    foreignKeys = [
        androidx.room.ForeignKey(
            entity = ChatEntity::class,
            parentColumns = ["id"],
            childColumns = ["chatId"],
            onDelete = androidx.room.ForeignKey.CASCADE,
        ),
    ],
    indices = [
        androidx.room.Index(value = ["chatId"], name = "index_messages_chatId"),
    ],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chatId: Long,
    val role: String,
    val content: String,
    val createdAt: Long,
    val completed: Boolean = true,
)
