package com.dani.chatapp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class UserAdapter(private var users: List<User>, private val onClick: (User) -> Unit) :
    RecyclerView.Adapter<UserAdapter.UserViewHolder>() {

    class UserViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvUsername: TextView = view.findViewById(R.id.tvUsername)
        val tvLastMessage: TextView = view.findViewById(R.id.tvLastMessage)
        val tvUnreadCount: TextView = view.findViewById(R.id.tvUnreadCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): UserViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_user, parent, false)
        return UserViewHolder(view)
    }

    override fun onBindViewHolder(holder: UserViewHolder, position: Int) {
        val user = users[position]
        holder.tvUsername.text = user.username
        
        if (user.lastMessage.isNotEmpty()) {
            val prefix = if (user.lastMsgIsMine) "Anda: " else ""
            holder.tvLastMessage.text = "$prefix${user.lastMessage}"
            holder.tvLastMessage.visibility = View.VISIBLE
        } else {
            holder.tvLastMessage.text = "Ketuk untuk memulai chat"
        }

        if (user.unreadCount > 0) {
            holder.tvUnreadCount.text = user.unreadCount.toString()
            holder.tvUnreadCount.visibility = View.VISIBLE
        } else {
            holder.tvUnreadCount.visibility = View.GONE
        }

        holder.itemView.setOnClickListener { onClick(user) }
    }

    override fun getItemCount() = users.size

    fun updateData(newUsers: List<User>) {
        users = newUsers
        notifyDataSetChanged()
    }
}