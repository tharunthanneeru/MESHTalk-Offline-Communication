package com.example.meshtalk.ui.messages

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.meshtalk.R
import com.example.meshtalk.data.model.Conversation

class ConversationListAdapter(
    private val conversations: List<Conversation>,
    private val onConversationClicked: (Conversation) -> Unit
) : RecyclerView.Adapter<ConversationListAdapter.ConversationViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ConversationViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_conversation, parent, false)
        return ConversationViewHolder(view)
    }

    override fun onBindViewHolder(holder: ConversationViewHolder, position: Int) {
        val conversation = conversations[position]
        holder.bind(conversation)
    }

    override fun getItemCount(): Int = conversations.size

    inner class ConversationViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val nameTextView: TextView = itemView.findViewById(R.id.participantNameTextView)
        private val lastMessageTextView: TextView = itemView.findViewById(R.id.lastMessageTextView)

        fun bind(conversation: Conversation) {
            nameTextView.text = conversation.participantName
            lastMessageTextView.text = conversation.lastMessage
            itemView.setOnClickListener { onConversationClicked(conversation) }
        }
    }
}