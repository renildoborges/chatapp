package com.dani.chatapp

import android.graphics.Typeface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatAdapter(
    private val messages: MutableList<ChatMessage>,
    private val onLongClick: (ChatMessage, Int) -> Unit
) : RecyclerView.Adapter<ChatAdapter.ChatViewHolder>() {

    class ChatViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val textMsg: TextView = view.findViewById(R.id.tvChatMessage)
        val textTime: TextView = view.findViewById(R.id.tvChatTime)
        val llChatBubble: LinearLayout = view.findViewById(R.id.llChatBubble)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChatViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_chat, parent, false)
        return ChatViewHolder(view)
    }

    override fun onBindViewHolder(holder: ChatViewHolder, position: Int) {
        val msg = messages[position]
        holder.textMsg.text = msg.message
        
        // Atur Style untuk pesan yang dihapus
        if (msg.isDeleted) {
            holder.textMsg.setTypeface(null, Typeface.ITALIC)
            holder.textMsg.setTextColor(0xFF999999.toInt()) // Warna abu-abu pudar
        } else {
            holder.textMsg.setTypeface(null, Typeface.NORMAL)
            holder.textMsg.setTextColor(0xFF000000.toInt()) // Warna hitam (atau default)
        }
        
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        holder.textTime.text = sdf.format(Date(msg.timestamp))

        val params = holder.llChatBubble.layoutParams as LinearLayout.LayoutParams
        if (msg.isMine) {
            params.gravity = Gravity.END
            holder.llChatBubble.setBackgroundResource(R.drawable.bg_message_sent)
            params.setMargins(100, 0, 0, 0)
            holder.textTime.setTextColor(0xFF666666.toInt())
        } else {
            params.gravity = Gravity.START
            holder.llChatBubble.setBackgroundResource(R.drawable.bg_message_received)
            params.setMargins(0, 0, 100, 0)
            holder.textTime.setTextColor(0xFF999999.toInt())
        }
        holder.llChatBubble.layoutParams = params

        holder.llChatBubble.setOnLongClickListener {
            onLongClick(msg, position)
            true
        }
    }

    override fun getItemCount() = messages.size

    fun addMessage(chatMessage: ChatMessage) {
        messages.add(chatMessage)
        notifyItemInserted(messages.size - 1)
    }

    fun removeMessage(position: Int) {
        if (position in messages.indices) {
            messages.removeAt(position)
            notifyItemRemoved(position)
        }
    }

    fun removeMessageByTimestamp(timestamp: Long) {
        val index = messages.indexOfFirst { it.timestamp == timestamp }
        if (index != -1) {
            messages.removeAt(index)
            notifyItemRemoved(index)
        }
    }

    fun getMessageAt(position: Int): ChatMessage {
        return messages[position]
    }
}