package com.example.meshtalk.ui.messages

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.meshtalk.ChatActivity
import com.example.meshtalk.MESHTalkApp
import com.example.meshtalk.R
import com.example.meshtalk.data.AppDatabase
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MessagesFragment : Fragment() {

    private lateinit var conversationsRecyclerView: RecyclerView

    private val refreshReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == MESHTalkApp.ACTION_REFRESH_CONVERSATIONS) {
                loadConversations()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_messages, container, false)

        val fabNewChat: FloatingActionButton = view.findViewById(R.id.fabNewChat)
        conversationsRecyclerView = view.findViewById(R.id.conversationsRecyclerView)
        conversationsRecyclerView.layoutManager = LinearLayoutManager(requireContext())

        fabNewChat.setOnClickListener {
            findNavController().navigate(R.id.action_messages_to_discovery)
        }

        return view
    }

    override fun onResume() {
        super.onResume()
        loadConversations()
        val filter = IntentFilter(MESHTalkApp.ACTION_REFRESH_CONVERSATIONS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireActivity().registerReceiver(refreshReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            requireActivity().registerReceiver(refreshReceiver, filter)
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            requireActivity().unregisterReceiver(refreshReceiver)
        } catch (e: Exception) {
            // Receiver might not be registered
        }
    }

    private fun loadConversations() {
        val context = context ?: return
        val applicationContext = context.applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(applicationContext)
            val conversations = db.conversationDao().getAllConversations()

            withContext(Dispatchers.Main) {
                if (isAdded) {
                    conversationsRecyclerView.adapter = ConversationListAdapter(conversations) { conversation ->
                        val intent = Intent(requireActivity(), ChatActivity::class.java).apply {
                            putExtra("device_address", conversation.participantAddress)
                        }
                        startActivity(intent)
                    }
                }
            }
        }
    }
}
