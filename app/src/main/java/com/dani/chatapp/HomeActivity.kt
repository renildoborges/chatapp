package com.dani.chatapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject

class HomeActivity : AppCompatActivity() {

    private lateinit var userAdapter: UserAdapter
    private var allUsers = mutableListOf<User>()
    private var recentUsers = mutableListOf<User>()
    private lateinit var tvLabel: TextView
    private var webSocket: WebSocket? = null
    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        val etSearchUser = findViewById<EditText>(R.id.etSearchUser)
        val ivClearSearch = findViewById<android.widget.ImageView>(R.id.ivClearSearch)
        val rvUsers = findViewById<RecyclerView>(R.id.rvUsers)
        val btnLogout = findViewById<Button>(R.id.btnLogout)
        tvLabel = findViewById<TextView>(R.id.tvLabel)

        ivClearSearch.setOnClickListener {
            etSearchUser.text.clear()
            it.visibility = android.view.View.GONE
        }

        userAdapter = UserAdapter(emptyList()) { user ->
            val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
            sharedPref.edit().putInt("unread_${user.email}", 0).apply()
            
            val intent = Intent(this, MainActivity::class.java)
            intent.putExtra("CHAT_WITH_USER", user.username)
            intent.putExtra("CHAT_WITH_EMAIL", user.email)
            startActivity(intent)
        }

        rvUsers.layoutManager = LinearLayoutManager(this)
        rvUsers.adapter = userAdapter

        btnLogout.setOnClickListener {
            val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
            sharedPref.edit().remove("logged_in_email").remove("logged_in_user").apply()
            
            val intent = Intent(this, LoginActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }

        etSearchUser.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (s.isNullOrEmpty()) {
                    ivClearSearch.visibility = android.view.View.GONE
                } else {
                    ivClearSearch.visibility = android.view.View.VISIBLE
                }
                filterUsers(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        connectToWebSocket()
    }

    override fun onResume() {
        super.onResume()
        // Pastikan koneksi terhubung kembali saat kembali ke Beranda
        if (webSocket == null) {
            connectToWebSocket()
        } else {
            // Jika sudah ada koneksi, minta daftar user terbaru untuk jaga-jaga
            try {
                val json = JSONObject()
                json.put("type", "login")
                val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
                json.put("email", sharedPref.getString("logged_in_email", ""))
                webSocket?.send(json.toString())
            } catch (e: Exception) {
                connectToWebSocket()
            }
        }
        refreshList()
    }

    private fun connectToWebSocket() {
        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val loggedInEmail = sharedPref.getString("logged_in_email", "")
        
        val serverIp = "10.55.186.186"
        val request = Request.Builder().url("ws://$serverIp:8080").build()
        
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val json = JSONObject()
                json.put("type", "login")
                json.put("email", loggedInEmail)
                webSocket.send(json.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val data = JSONObject(text)
                val type = data.optString("type")
                
                if (type == "user_list") {
                    val usersArray = data.getJSONArray("users")
                    val newList = mutableListOf<User>()
                    for (i in 0 until usersArray.length()) {
                        val obj = usersArray.getJSONObject(i)
                        newList.add(User("", obj.getString("username"), obj.getString("email")))
                    }
                    allUsers.clear()
                    allUsers.addAll(newList.filter { it.email != loggedInEmail })
                    runOnUiThread { refreshList() }
                } 
                else if (type == "chat") {
                    val fromEmail = data.getString("from")
                    val msgText = data.getString("message")
                    val timestamp = data.optLong("timestamp", System.currentTimeMillis())

                    val sp = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
                    val count = sp.getInt("unread_$fromEmail", 0)
                    sp.edit().putInt("unread_$fromEmail", count + 1).apply()
                    
                    saveMessage(fromEmail, fromEmail, msgText, timestamp)
                    
                    // Update tampilan secara instan
                    runOnUiThread { 
                        loadRecentChats()
                        showRecentChats()
                        userAdapter.notifyDataSetChanged() 
                    }
                }
                else if (type == "delete_message") {
                    val fromEmail = data.getString("from")
                    val timestamp = data.getLong("timestamp")
                    
                    markAsDeletedLocally(fromEmail, timestamp)
                    runOnUiThread { refreshList() }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                this@HomeActivity.webSocket = null
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                this@HomeActivity.webSocket = null
            }
        })
    }

    private fun loadRecentChats() {
        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val loggedInEmail = sharedPref.getString("logged_in_email", "") ?: return
        val usersWithData = mutableListOf<Triple<User, Long, String>>()
        
        for (user in allUsers) {
            val key = getChatKey(loggedInEmail, user.email)
            val chatData = sharedPref.getString(key, "") ?: ""
            user.unreadCount = sharedPref.getInt("unread_${user.email}", 0)

            if (chatData.isNotEmpty()) {
                val entries = chatData.split(";")
                val lastEntry = entries.lastOrNull()
                val parts = lastEntry?.split("|")
                if (parts != null && parts.size >= 3) {
                    val isMine = parts[0] == loggedInEmail
                    val isDeleted = parts.size == 4 && parts[3] == "DELETED"
                    
                    val messageContent = if (isDeleted) {
                        if (isMine) "Anda menghapus pesan ini" else "Pesan ini telah dihapus"
                    } else {
                        parts[1]
                    }
                    
                    user.lastMessage = messageContent
                    user.lastMsgIsMine = isMine
                    val ts = parts[2].toLongOrNull() ?: 0L
                    usersWithData.add(Triple(user, ts, messageContent))
                }
            } else if (user.unreadCount > 0) {
                user.lastMessage = "Pesan baru"
                user.lastMsgIsMine = false
                usersWithData.add(Triple(user, System.currentTimeMillis(), "Pesan baru"))
            } else {
                user.lastMessage = ""
            }
        }
        recentUsers.clear()
        recentUsers.addAll(usersWithData.sortedByDescending { it.second }.map { it.first })
    }

    private fun getChatKey(email1: String, email2: String): String {
        val list = listOf(email1, email2).sorted()
        return "room_${list[0]}_${list[1]}"
    }

    private fun showRecentChats() {
        if (recentUsers.isEmpty()) {
            tvLabel.text = "Belum ada chat"
            userAdapter.updateData(emptyList())
        } else {
            tvLabel.text = "Chat Terbaru"
            userAdapter.updateData(recentUsers)
        }
    }

    private fun saveMessage(chatPartnerEmail: String, senderEmail: String, text: String, timestamp: Long) {
        val sp = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val loggedIn = sp.getString("logged_in_email", "") ?: return
        val key = getChatKey(loggedIn, chatPartnerEmail)
        val existing = sp.getString(key, "") ?: ""
        val entry = "$senderEmail|$text|$timestamp"
        val updated = if (existing.isEmpty()) entry else "$existing;$entry"
        sp.edit().putString(key, updated).apply()
    }

    private fun markAsDeletedLocally(partnerEmail: String, timestamp: Long) {
        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val loggedInEmail = sharedPref.getString("logged_in_email", "") ?: return
        val key = getChatKey(loggedInEmail, partnerEmail)
        val chatData = sharedPref.getString(key, "") ?: ""
        
        val entries = chatData.split(";").toMutableList()
        val index = entries.indexOfFirst { it.contains("|$timestamp") }
        if (index != -1) {
            val parts = entries[index].split("|")
            // Tandai sebagai DELETED agar muncul teks pengganti
            if (parts.size >= 3) {
                entries[index] = "${parts[0]}|${parts[1]}|$timestamp|DELETED"
                sharedPref.edit().putString(key, entries.joinToString(";")).apply()
            }
        }
    }

    private fun refreshList() {
        loadRecentChats()
        val etSearchUser = findViewById<EditText>(R.id.etSearchUser)
        if (etSearchUser.text.isEmpty()) {
            showRecentChats()
        } else {
            filterUsers(etSearchUser.text.toString())
        }
    }

    private fun filterUsers(query: String) {
        if (query.isEmpty()) {
            showRecentChats()
        } else {
            tvLabel.text = "Hasil Pencarian"
            val filtered = allUsers.filter { it.username.contains(query, ignoreCase = true) }
            userAdapter.updateData(filtered)
        }
    }
}