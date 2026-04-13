package com.dani.chatapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class LoginActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // CEK APAKAH SUDAH LOGIN
        val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
        val loggedInEmail = sharedPref.getString("logged_in_email", null)
        
        if (loggedInEmail != null) {
            // Jika sudah ada email yang tersimpan, langsung ke Home
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
            return
        }

        setContentView(R.layout.activity_login)

        val etEmail = findViewById<EditText>(R.id.etEmail)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)
        val tvRegister = findViewById<TextView>(R.id.tvRegister)

        btnLogin.setOnClickListener {
            val email = etEmail.text.toString()
            val password = etPassword.text.toString()

            val sharedPref = getSharedPreferences("ChatAppPref", Context.MODE_PRIVATE)
            val savedPassword = sharedPref.getString("pass_$email", null)

            if (savedPassword != null && savedPassword == password) {
                val username = sharedPref.getString("user_$email", "User")
                // Simpan session login
                sharedPref.edit().putString("logged_in_email", email).apply()
                sharedPref.edit().putString("logged_in_user", username).apply()
                
                Toast.makeText(this, "Login Berhasil", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, HomeActivity::class.java))
                finish()
            } else {
                Toast.makeText(this, "Username atau Password salah", Toast.LENGTH_SHORT).show()
            }
        }

        tvRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }
}