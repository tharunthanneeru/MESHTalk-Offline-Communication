package com.example.meshtalk.adapter

import android.graphics.Color
import android.media.MediaPlayer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.meshtalk.R
import com.example.meshtalk.data.model.Message
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MessageListAdapter(
    private val messages: MutableList<Message>,
    private val selfAddress: String,
    private val onMessageClickListener: (Message) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        const val STATUS_SENT = 1
        const val STATUS_READ = 2
        const val VIEW_TYPE_TEXT_SENT = 1
        const val VIEW_TYPE_TEXT_RECEIVED = 2
        const val VIEW_TYPE_AUDIO_SENT = 3
        const val VIEW_TYPE_AUDIO_RECEIVED = 4
        const val VIEW_TYPE_IMAGE_SENT = 5
        const val VIEW_TYPE_IMAGE_RECEIVED = 6
        const val VIEW_TYPE_DOCUMENT_SENT = 7
        const val VIEW_TYPE_DOCUMENT_RECEIVED = 8
        const val VIEW_TYPE_CONTACT_SENT = 9
        const val VIEW_TYPE_CONTACT_RECEIVED = 10
    }

    private var mediaPlayer: MediaPlayer? = null
    private var currentlyPlayingHolder: AudioMessageViewHolder? = null

    override fun getItemViewType(position: Int): Int {
        val message = messages[position]
        val isSentByMe = message.senderAddress == selfAddress
        return when (message.messageType) {
            "TEXT" -> if (isSentByMe) VIEW_TYPE_TEXT_SENT else VIEW_TYPE_TEXT_RECEIVED
            "AUDIO" -> if (isSentByMe) VIEW_TYPE_AUDIO_SENT else VIEW_TYPE_AUDIO_RECEIVED
            "IMAGE" -> if (isSentByMe) VIEW_TYPE_IMAGE_SENT else VIEW_TYPE_IMAGE_RECEIVED
            "DOCUMENT" -> if (isSentByMe) VIEW_TYPE_DOCUMENT_SENT else VIEW_TYPE_DOCUMENT_RECEIVED
            "CONTACT" -> if (isSentByMe) VIEW_TYPE_CONTACT_SENT else VIEW_TYPE_CONTACT_RECEIVED
            else -> throw IllegalArgumentException("Invalid message type")
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_TEXT_SENT, VIEW_TYPE_TEXT_RECEIVED -> {
                val view = LayoutInflater.from(parent.context).inflate(R.layout.item_message, parent, false)
                TextMessageViewHolder(view)
            }
            VIEW_TYPE_AUDIO_SENT, VIEW_TYPE_AUDIO_RECEIVED -> {
                val view = LayoutInflater.from(parent.context).inflate(R.layout.item_message_audio, parent, false)
                AudioMessageViewHolder(view)
            }
            VIEW_TYPE_IMAGE_SENT, VIEW_TYPE_IMAGE_RECEIVED -> {
                val view = LayoutInflater.from(parent.context).inflate(R.layout.item_message_image, parent, false)
                ImageMessageViewHolder(view)
            }
            VIEW_TYPE_DOCUMENT_SENT, VIEW_TYPE_DOCUMENT_RECEIVED -> {
                val view = LayoutInflater.from(parent.context).inflate(R.layout.item_message_document, parent, false)
                DocumentMessageViewHolder(view)
            }
            VIEW_TYPE_CONTACT_SENT, VIEW_TYPE_CONTACT_RECEIVED -> {
                val view = LayoutInflater.from(parent.context).inflate(R.layout.item_message_contact, parent, false)
                ContactMessageViewHolder(view)
            }
            else -> throw IllegalArgumentException("Invalid view type")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val message = messages[position]
        holder.itemView.setOnClickListener {
            if (message.messageType != "TEXT") {
                onMessageClickListener(message)
            }
        }
        when (holder) {
            is TextMessageViewHolder -> holder.bind(message)
            is AudioMessageViewHolder -> holder.bind(message)
            is ImageMessageViewHolder -> holder.bind(message)
            is DocumentMessageViewHolder -> holder.bind(message)
            is ContactMessageViewHolder -> holder.bind(message)
        }
    }

    override fun getItemCount(): Int = messages.size

    fun addMessage(message: Message) {
        messages.add(message)
        notifyItemInserted(messages.size - 1)
    }

    fun updateMessageStatus(messageUid: String, newStatus: Int) {
        val index = messages.indexOfFirst { it.messageUid == messageUid }
        if (index != -1) {
            messages[index].status = newStatus
            notifyItemChanged(index)
        }
    }

    override fun onViewDetachedFromWindow(holder: RecyclerView.ViewHolder) {
        super.onViewDetachedFromWindow(holder)
        if (holder is AudioMessageViewHolder) {
            holder.stopPlayer()
        }
    }

    abstract inner class BaseMessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        protected val messageLayout: LinearLayout = itemView.findViewById(R.id.messageLayout)
        private val statusImageView: ImageView? = itemView.findViewById(R.id.statusImageView)

        open fun bind(message: Message) {
            val isSentByMe = message.senderAddress == selfAddress
            val params = messageLayout.layoutParams as FrameLayout.LayoutParams

            if (isSentByMe) {
                messageLayout.background = ContextCompat.getDrawable(itemView.context, R.drawable.bg_message_sent)
                params.gravity = Gravity.END
                statusImageView?.visibility = View.VISIBLE

                when (message.status) {
                    STATUS_SENT -> {
                        statusImageView?.setImageResource(R.drawable.ic_single_tick)
                        statusImageView?.setColorFilter(
                            ContextCompat.getColor(itemView.context, R.color.text_secondary)
                        )
                    }
                    STATUS_READ -> {
                        statusImageView?.setImageResource(R.drawable.ic_double_tick)
                        statusImageView?.setColorFilter(
                            ContextCompat.getColor(itemView.context, R.color.nav_primary)
                        )
                    }
                }
            } else {
                messageLayout.background = ContextCompat.getDrawable(itemView.context, R.drawable.bg_message_received)
                params.gravity = Gravity.START
                statusImageView?.visibility = View.GONE
            }
            messageLayout.layoutParams = params
        }
    }

    inner class TextMessageViewHolder(itemView: View) : BaseMessageViewHolder(itemView) {
        private val messageTextView: TextView = itemView.findViewById(R.id.messageTextView)

        override fun bind(message: Message) {
            super.bind(message)
            messageTextView.text = message.content
            if (message.senderAddress == selfAddress) {
                messageTextView.setTextColor(ContextCompat.getColor(itemView.context, R.color.message_sent_text))
            } else {
                messageTextView.setTextColor(ContextCompat.getColor(itemView.context, R.color.message_received_text))
            }
        }
     }

    inner class AudioMessageViewHolder(itemView: View) : BaseMessageViewHolder(itemView) {
        private val playPauseButton: ImageView = itemView.findViewById(R.id.playPauseButton)
        private val durationTextView: TextView = itemView.findViewById(R.id.durationTextView)
        private val timestampTextView: TextView = itemView.findViewById(R.id.timestampTextView)
        private var isPlaying = false

        override fun bind(message: Message) {
            super.bind(message)
            val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
            timestampTextView.text = sdf.format(Date(message.timestamp))
            
            val isSentByMe = message.senderAddress == selfAddress
            val textColor = if (isSentByMe) Color.parseColor("#065F46") else Color.parseColor("#0F172A")
            
            durationTextView.setTextColor(textColor)
            timestampTextView.setTextColor(Color.parseColor("#64748B"))
            playPauseButton.setColorFilter(textColor)

            playPauseButton.setOnClickListener { _ ->
                if (isPlaying) {
                    stopPlayer()
                } else {
                    currentlyPlayingHolder?.stopPlayer()
                    startPlayer(message.content)
                    currentlyPlayingHolder = this
                }
            }
        }

        private fun startPlayer(filePath: String) {
            mediaPlayer = MediaPlayer()
            try {
                mediaPlayer?.setDataSource(filePath)
                mediaPlayer?.prepare()
                mediaPlayer?.start()
                isPlaying = true
                playPauseButton.setImageResource(R.drawable.ic_pause)
                mediaPlayer?.setOnCompletionListener { stopPlayer() }

                val duration = mediaPlayer?.duration ?: 0
                durationTextView.text = String.format("%d:%02d", (duration / 1000) / 60, (duration / 1000) % 60)

            } catch (e: IOException) {
                e.printStackTrace()
            }
        }

        fun stopPlayer() {
            mediaPlayer?.release()
            mediaPlayer = null
            isPlaying = false
            playPauseButton.setImageResource(R.drawable.ic_play)
        }
    }

    inner class ImageMessageViewHolder(itemView: View) : BaseMessageViewHolder(itemView) {
        private val imageView: ImageView = itemView.findViewById(R.id.imageView)
        private val timestampTextView: TextView = itemView.findViewById(R.id.timestampTextView)

        override fun bind(message: Message) {
            super.bind(message)
            val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
            timestampTextView.text = sdf.format(Date(message.timestamp))
            timestampTextView.setTextColor(Color.parseColor("#64748B"))

            Glide.with(itemView.context)
                .load(message.content)
                .into(imageView)
        }
    }

    inner class DocumentMessageViewHolder(itemView: View) : BaseMessageViewHolder(itemView) {
        private val fileNameTextView: TextView = itemView.findViewById(R.id.fileNameTextView)

        override fun bind(message: Message) {
            super.bind(message)
            val file = File(message.content)
            fileNameTextView.text = file.name
            
            val isSentByMe = message.senderAddress == selfAddress
            val textColor = if (isSentByMe) Color.parseColor("#065F46") else Color.parseColor("#0F172A")
            fileNameTextView.setTextColor(textColor)
        }
    }

    inner class ContactMessageViewHolder(itemView: View) : BaseMessageViewHolder(itemView) {
        private val contactNameTextView: TextView = itemView.findViewById(R.id.contactNameTextView)

        override fun bind(message: Message) {
            super.bind(message)
            contactNameTextView.text = getContactName(message.content)
            
            val isSentByMe = message.senderAddress == selfAddress
            val textColor = if (isSentByMe) Color.parseColor("#065F46") else Color.parseColor("#0F172A")
            contactNameTextView.setTextColor(textColor)
        }

        private fun getContactName(vCard: String): String {
            val lines = vCard.lines()
            for (line in lines) {
                if (line.startsWith("FN:")) {
                    return line.substring(3)
                }
            }
            return "Contact"
        }
    }
}