package com.example.meshtalk.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// The indices field with unique = true ensures no duplicate conversations can be created.
@Entity(tableName = "conversations", indices = [Index(value = ["participantAddress"], unique = true)])
data class Conversation(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    var participantName: String,
    val participantAddress: String,
    val lastMessage: String = "",
    val lastMessageTimestamp: Long = 0
)
