package com.currychawal.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Insert
import androidx.room.Update
import androidx.room.OnConflictStrategy
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {

    @Insert
    suspend fun insert(message: MessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: MessageEntity)

    @Update
    suspend fun update(message: MessageEntity)

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC, id ASC")
    fun observeByChat(chatId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC, id ASC")
    suspend fun getByChat(chatId: Long): List<MessageEntity>

    @Query("UPDATE messages SET completed = 1 WHERE id = :messageId")
    suspend fun markCompleted(messageId: Long)

    @Query("UPDATE messages SET content = :content WHERE id = :messageId")
    suspend fun setContent(messageId: Long, content: String)

    @Query("SELECT * FROM messages WHERE chatId = :chatId AND completed = 0 ORDER BY id DESC LIMIT 1")
    suspend fun findPendingInChat(chatId: Long): MessageEntity?

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    suspend fun deleteForChat(chatId: Long)
}
