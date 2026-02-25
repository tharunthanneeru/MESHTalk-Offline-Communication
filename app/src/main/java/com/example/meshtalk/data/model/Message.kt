package com.example.meshtalk.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "messages")
data class Message(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val messageUid: String = UUID.randomUUID().toString(),
    val conversationId: Long,
    val senderAddress: String,
    val content: String, // For TEXT, this is the message. For AUDIO, this is the file path.
    val timestamp: Long = System.currentTimeMillis(),
    var status: Int = 1, // 1 = Sent, 2 = Read
    val messageType: String = "TEXT" // Can be "TEXT" or "AUDIO"
)
