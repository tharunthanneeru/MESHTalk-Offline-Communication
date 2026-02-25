package com.example.meshtalk.data.model

data class Packet(
    val type: String,
    val payload: String // JSON-encoded payload
)

data class ChatMessage(
    val messageUid: String,
    val content: String,
    val timestamp: Long,
    val messageType: String = "TEXT" // Can be "TEXT" or "AUDIO"
)

data class StatusUpdate(
    val messageUid: String,
    val status: Int
)
