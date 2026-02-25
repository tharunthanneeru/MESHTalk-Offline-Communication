package com.example.meshtalk.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.meshtalk.data.model.Message

@Dao
interface MessageDao {

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    suspend fun getMessagesForConversation(conversationId: Long): List<Message>

    @Insert
    suspend fun insertMessage(message: Message)

    // This new query allows us to update the status of a sent message.
    @Query("UPDATE messages SET status = :newStatus WHERE messageUid = :messageUid")
    suspend fun updateMessageStatus(messageUid: String, newStatus: Int)

}
