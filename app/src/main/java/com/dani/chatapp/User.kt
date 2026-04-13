package com.dani.chatapp

import java.io.Serializable

data class User(
    val id: String,
    val username: String,
    val email: String,
    var lastMessage: String = "",
    var lastMsgIsMine: Boolean = false,
    var unreadCount: Int = 0
) : Serializable