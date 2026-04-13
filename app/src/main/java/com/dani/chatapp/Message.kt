package com.dani.chatapp
data class ChatMessage(
    var message: String,
    val isMine: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    var isDeleted: Boolean = false
)