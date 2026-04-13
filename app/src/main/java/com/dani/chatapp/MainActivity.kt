package com.dani.chatapp

import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import okhttp3.*
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: ChatAdapter
    private var targetUserEmail: String? = null
    private var targetUserName: String? = null
    private var loggedInEmail: String? = null
    
    private var webSocket: WebSocket? = null
    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        loggedInEmail = sharedPref.getString("logged_in_email", null)
        targetUserEmail = intent.getStringExtra("CHAT_WITH_EMAIL")
        targetUserName = intent.getStringExtra("CHAT_WITH_USER")
        
        targetUserEmail?.let { email ->
            sharedPref.edit().putInt("unread_$email", 0).apply()
        }
        
        val tvChatWith = findViewById<TextView>(R.id.tvChatWith)
        tvChatWith.text = "Chat dengan: $targetUserName"

        val rv = findViewById<RecyclerView>(R.id.recyclerViewChat)
        val et = findViewById<EditText>(R.id.editTextMessage)
        val btn = findViewById<Button>(R.id.buttonSend)

        val savedChat = loadChatHistory(targetUserEmail ?: "")
        adapter = ChatAdapter(savedChat.toMutableList()) { message, position ->
            if (!message.isDeleted) {
                showDeleteDialog(message, position)
            }
        }
        
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter
        rv.scrollToPosition(adapter.itemCount - 1)

        connectToWebSocket()

        btn.setOnClickListener {
            val text = et.text.toString()
            if (text.isNotEmpty() && loggedInEmail != null) {
                if (webSocket != null) {
                    val timestamp = System.currentTimeMillis()
                    val myMsg = ChatMessage(text, true, timestamp)
                    adapter.addMessage(myMsg)
                    
                    val json = JSONObject()
                    json.put("type", "chat")
                    json.put("from", loggedInEmail)
                    json.put("to", targetUserEmail)
                    json.put("message", text)
                    json.put("timestamp", timestamp)
                    webSocket?.send(json.toString())
                    
                    saveMessage(targetUserEmail ?: "", loggedInEmail!!, text, timestamp)
                    
                    et.text.clear()
                    rv.scrollToPosition(adapter.itemCount - 1)
                } else {
                    Toast.makeText(this, "Belum terhubung ke server", Toast.LENGTH_SHORT).show()
                    connectToWebSocket()
                }
            }
        }
    }

    private fun showDeleteDialog(message: ChatMessage, position: Int) {
        val options = if (message.isMine) {
            arrayOf("Hapus untuk saya", "Hapus untuk semua orang")
        } else {
            arrayOf("Hapus untuk saya")
        }

        AlertDialog.Builder(this)
            .setTitle("Hapus pesan?")
            .setItems(options) { _, which ->
                if (options[which] == "Hapus untuk saya") {
                    deleteMessageLocally(message.timestamp, position)
                } else {
                    deleteMessageForEveryone(message, position)
                }
            }
            .show()
    }

    private fun deleteMessageLocally(timestamp: Long, position: Int) {
        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val key = getChatKey(loggedInEmail!!, targetUserEmail!!)
        val chatData = sharedPref.getString(key, "") ?: ""
        
        val entries = chatData.split(";").toMutableList()
        val indexInList = entries.indexOfFirst { it.endsWith("|$timestamp") || it.endsWith("|$timestamp|DELETED") }
        
        if (indexInList != -1) {
            entries.removeAt(indexInList)
            val updatedChat = entries.joinToString(";")
            sharedPref.edit().putString(key, updatedChat).apply()
            adapter.removeMessage(position)
        }
    }

    private fun deleteMessageForEveryone(message: ChatMessage, position: Int) {
        val json = JSONObject()
        json.put("type", "delete_message")
        json.put("from", loggedInEmail)
        json.put("to", targetUserEmail)
        json.put("timestamp", message.timestamp)
        webSocket?.send(json.toString())
        
        markAsDeletedLocally(targetUserEmail!!, message.timestamp)
        message.message = "Anda menghapus pesan ini"
        message.isDeleted = true
        adapter.notifyItemChanged(position)
    }

    private fun markAsDeletedLocally(partnerEmail: String, timestamp: Long) {
        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val key = getChatKey(loggedInEmail!!, partnerEmail)
        val chatData = sharedPref.getString(key, "") ?: ""
        
        val entries = chatData.split(";").toMutableList()
        val index = entries.indexOfFirst { it.endsWith("|$timestamp") }
        if (index != -1) {
            val parts = entries[index].split("|")
            entries[index] = "${parts[0]}|Pesan ini telah dihapus|$timestamp|DELETED"
            sharedPref.edit().putString(key, entries.joinToString(";")).apply()
        }
    }

    private fun connectToWebSocket() {
        val serverIp = "10.55.186.186"
        val request = Request.Builder().url("ws://$serverIp:8080").build()
        
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val json = JSONObject()
                json.put("type", "login")
                json.put("email", loggedInEmail)
                webSocket.send(json.toString())
                this@MainActivity.webSocket = webSocket
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val data = JSONObject(text)
                val type = data.optString("type")
                
                if (type == "chat") {
                    val fromEmail = data.getString("from")
                    val message = data.getString("message")
                    val timestamp = data.optLong("timestamp", System.currentTimeMillis())

                    runOnUiThread {
                        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
                        if (fromEmail == targetUserEmail) {
                            val newMsg = ChatMessage(message, false, timestamp)
                            adapter.addMessage(newMsg)
                            findViewById<RecyclerView>(R.id.recyclerViewChat).scrollToPosition(adapter.itemCount - 1)
                        } else {
                            val currentUnread = sharedPref.getInt("unread_$fromEmail", 0)
                            sharedPref.edit().putInt("unread_$fromEmail", currentUnread + 1).apply()
                        }
                        saveMessage(fromEmail, fromEmail, message, timestamp)
                    }
                } else if (type == "delete_message") {
                    val timestamp = data.getLong("timestamp")
                    val fromEmail = data.getString("from")
                    
                    runOnUiThread {
                        markAsDeletedLocally(fromEmail, timestamp)
                        
                        // Cari pesan di daftar yang sedang tampil dan update secara instan
                        for (i in 0 until adapter.itemCount) {
                            val msg = adapter.getMessageAt(i)
                            if (msg.timestamp == timestamp) {
                                msg.isDeleted = true
                                msg.message = if (msg.isMine) "Anda menghapus pesan ini" else "Pesan ini telah dihapus"
                                adapter.notifyItemChanged(i)
                                break
                            }
                        }
                    }
                }
            }
        }
        client.newWebSocket(request, listener)
    }

    private fun removeMessageFromStorage(partnerEmail: String, timestamp: Long) {
        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val key = getChatKey(loggedInEmail!!, partnerEmail)
        val chatData = sharedPref.getString(key, "") ?: ""
        
        val entries = chatData.split(";").toMutableList()
        val index = entries.indexOfFirst { it.endsWith("|$timestamp") || it.endsWith("|$timestamp|DELETED") }
        if (index != -1) {
            entries.removeAt(index)
            sharedPref.edit().putString(key, entries.joinToString(";")).apply()
        }
    }

    private fun getChatKey(email1: String, email2: String): String {
        val list = listOf(email1, email2).sorted()
        return "room_${list[0]}_${list[1]}"
    }

    private fun saveMessage(chatPartnerEmail: String, senderEmail: String, text: String, timestamp: Long) {
        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val key = getChatKey(loggedInEmail!!, chatPartnerEmail)
        val existingChat = sharedPref.getString(key, "") ?: ""
        
        val newEntry = "$senderEmail|$text|$timestamp"
        val updatedChat = if (existingChat.isEmpty()) newEntry else "$existingChat;$newEntry"
        
        sharedPref.edit().putString(key, updatedChat).apply()
    }

    private fun loadChatHistory(partnerEmail: String): List<ChatMessage> {
        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val key = getChatKey(loggedInEmail!!, partnerEmail)
        val chatData = sharedPref.getString(key, "") ?: ""
        
        if (chatData.isEmpty()) return emptyList()
        
        val messages = mutableListOf<ChatMessage>()
        val entries = chatData.split(";")
        for (entry in entries) {
            val parts = entry.split("|")
            if (parts.size >= 3) {
                val isMine = parts[0] == loggedInEmail
                val isDeleted = parts.size == 4 && parts[3] == "DELETED"
                
                val displayMsg = if (isDeleted) {
                    if (isMine) "Anda menghapus pesan ini" else "Pesan ini telah dihapus"
                } else {
                    parts[1]
                }
                
                val msg = ChatMessage(displayMsg, isMine, parts[2].toLong())
                msg.isDeleted = isDeleted
                messages.add(msg)
            }
        }
        return messages
    }

    override fun onDestroy() {
        super.onDestroy()
        webSocket?.close(1000, "Activity destroyed")
    }
}