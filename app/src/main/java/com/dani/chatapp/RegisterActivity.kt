package com.dani.chatapp

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import okhttp3.*
import org.json.JSONObject
import java.util.*

class RegisterActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        val etUsername = findViewById<EditText>(R.id.etRegUsername)
        val etEmail = findViewById<EditText>(R.id.etRegEmail)
        val etPassword = findViewById<EditText>(R.id.etRegPassword)
        val btnRegister = findViewById<Button>(R.id.btnRegister)
        val tvBackToLogin = findViewById<TextView>(R.id.tvBackToLogin)

        btnRegister.setOnClickListener {
            val username = etUsername.text.toString()
            val email = etEmail.text.toString()
            val password = etPassword.text.toString()

            if (username.isNotEmpty() && email.isNotEmpty() && password.isNotEmpty()) {
                // Simpan lokal dulu
                val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
                val editor = sharedPref.edit()
                editor.putString("pass_$email", password)
                editor.putString("user_$email", username)
                editor.putString("id_$email", UUID.randomUUID().toString())
                editor.apply()

                // Kirim ke server agar user lain bisa melihat
                registerOnServer(username, email)
                
                Toast.makeText(this, "Registrasi Berhasil", Toast.LENGTH_SHORT).show()
                finish()
            } else {
                Toast.makeText(this, "Semua data harus diisi", Toast.LENGTH_SHORT).show()
            }
        }

        tvBackToLogin.setOnClickListener {
            finish()
        }
    }

    private fun registerOnServer(username: String, email: String) {
        val client = OkHttpClient()
        val serverIp = "10.55.186.186" // Pastikan IP ini sama dengan di MainActivity
        val request = Request.Builder().url("ws://$serverIp:8080").build()
        
        client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val json = JSONObject()
                json.put("type", "register")
                json.put("username", username)
                json.put("email", email)
                webSocket.send(json.toString())
                
                // Tutup koneksi setelah mengirim
                webSocket.close(1000, "Registration done")
            }
        })
    }
}