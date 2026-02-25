package com.example.meshtalk.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.meshtalk.data.model.Conversation

@Dao
interface ConversationDao {

    @Query("SELECT * FROM conversations ORDER BY lastMessageTimestamp DESC")
    fun getAllConversations(): List<Conversation>

    // This new query allows us to find a conversation by the participant's address.
    @Query("SELECT * FROM conversations WHERE participantAddress = :address LIMIT 1")
    suspend fun getConversationByAddress(address: String): Conversation?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertConversation(conversation: Conversation)

    @Update
    suspend fun updateConversation(conversation: Conversation)
}
