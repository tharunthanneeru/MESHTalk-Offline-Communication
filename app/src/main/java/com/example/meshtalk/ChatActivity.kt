package com.example.meshtalk

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.util.Base64
import android.view.MotionEvent
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.meshtalk.adapter.MessageListAdapter
import com.example.meshtalk.bluetooth.BluetoothSocketManager
import com.example.meshtalk.data.AppDatabase
import com.example.meshtalk.data.model.ChatMessage
import com.example.meshtalk.data.model.Message
import com.example.meshtalk.data.model.Packet
import com.example.meshtalk.data.model.StatusUpdate
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

@SuppressLint("MissingPermission", "HardwareIds")
class ChatActivity : AppCompatActivity() {

    private lateinit var messageRecyclerView: RecyclerView
    private lateinit var messageEditText: EditText
    private lateinit var usernameText: TextView
    private lateinit var statusText: TextView
    private lateinit var sendButton: ImageView
    private lateinit var recordButton: ImageView
    private lateinit var attachButton: ImageView
    private lateinit var messageAdapter: MessageListAdapter
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var conversationId: Long = -1
    private val messageList = mutableListOf<Message>()

    private var mediaRecorder: MediaRecorder? = null
    private var audioFilePath: String = ""

    companion object {
        private const val RECORD_AUDIO_PERMISSION_REQUEST_CODE = 101
        private const val READ_STORAGE_PERMISSION_REQUEST_CODE = 102
        private const val READ_CONTACTS_PERMISSION_REQUEST_CODE = 103
    }

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.also { uri ->
                sendImage(uri)
            }
        }
    }

    private val pickDocumentLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.also { uri ->
                sendFile(uri, "DOCUMENT")
            }
        }
    }

    private val pickAudioLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.also { uri ->
                sendFile(uri, "AUDIO")
            }
        }
    }

    private val pickContactLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.also { uri ->
                sendContact(uri)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        val backButton: ImageView = findViewById(R.id.backButton)
        messageRecyclerView = findViewById(R.id.messageRecyclerView)
        messageEditText = findViewById(R.id.messageEditText)
        usernameText = findViewById(R.id.usernameText)
        statusText = findViewById(R.id.statusText)
        sendButton = findViewById(R.id.sendButton)
        recordButton = findViewById(R.id.recordButton)
        attachButton = findViewById(R.id.attachButton)

        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bluetoothAdapter = bluetoothManager?.adapter

        val selfAddress = bluetoothAdapter?.address ?: "00:00:00:00:00:00"
        
        messageAdapter = MessageListAdapter(messageList, selfAddress) { message ->
            openFile(message)
        }
        val layoutManager = LinearLayoutManager(this)
        messageRecyclerView.layoutManager = layoutManager
        messageRecyclerView.adapter = messageAdapter

        val deviceAddress = intent.getStringExtra("device_address") ?: return finish()

        loadMessageHistory(deviceAddress)

        backButton.setOnClickListener { finish() }

        setupInputBar()
    }

    private fun openFile(message: Message) {
        if (message.messageType == "CONTACT") {
            val contactUri = Uri.parse("data:text/vcard," + Uri.encode(message.content))
            val intent = Intent(Intent.ACTION_VIEW, contactUri)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, "No app can open this contact.", Toast.LENGTH_SHORT).show()
            }
            return
        }

        val file = File(message.content)
        if (!file.exists()) {
            Toast.makeText(this, "File does not exist.", Toast.LENGTH_SHORT).show()
            return
        }

        val uri = FileProvider.getUriForFile(this, "${applicationContext.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_VIEW)
        val mimeTypeMap = MimeTypeMap.getSingleton()
        val mimeType = mimeTypeMap.getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT)) ?: when (message.messageType) {
            "IMAGE" -> "image/*"
            "DOCUMENT" -> "application/pdf"
            "AUDIO" -> "audio/*"
            else -> "*/*"
        }

        intent.setDataAndType(uri, mimeType)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No app can open this file.", Toast.LENGTH_SHORT).show()
        }
    }


    @SuppressLint("ClickableViewAccessibility")
    private fun setupInputBar() {
        messageEditText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (s.isNullOrEmpty()) {
                    sendButton.visibility = View.GONE
                    recordButton.visibility = View.VISIBLE
                } else {
                    sendButton.visibility = View.VISIBLE
                    recordButton.visibility = View.GONE
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        sendButton.setOnClickListener {
            val msgContent = messageEditText.text.toString()
            if (msgContent.isNotEmpty()) {
                val messageUid = UUID.randomUUID().toString()
                val chatMessage = ChatMessage(messageUid, msgContent, System.currentTimeMillis(), "TEXT")
                BluetoothSocketManager.sendMessage(chatMessage)

                val selfAddress = bluetoothAdapter?.address ?: "00:00:00:00:00:00"
                val message = Message(messageUid = messageUid, conversationId = conversationId, senderAddress = selfAddress, content = msgContent, messageType = "TEXT")
                messageAdapter.addMessage(message)
                messageRecyclerView.scrollToPosition(messageAdapter.itemCount - 1)
                messageEditText.text.clear()
                saveMessage(message)
            }
        }

        recordButton.setOnTouchListener { _, event ->
            if (isRecordAudioPermissionGranted()) {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> { startRecording(); true }
                    MotionEvent.ACTION_UP -> { stopAndSendRecording(); true }
                    else -> false
                }
            } else {
                requestRecordAudioPermission()
                false
            }
        }

        attachButton.setOnClickListener {
            showAttachmentMenu()
        }
    }

    private fun showAttachmentMenu() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.bottom_sheet_attachments, null)
        dialog.setContentView(view)

        val btnPhoto = view.findViewById<LinearLayout>(R.id.btn_photo)
        val btnDocument = view.findViewById<LinearLayout>(R.id.btn_document)
        val btnAudio = view.findViewById<LinearLayout>(R.id.btn_audio)
        val btnContact = view.findViewById<LinearLayout>(R.id.btn_contact)

        btnPhoto.setOnClickListener {
            if (isReadStoragePermissionGranted()) {
                val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                pickImageLauncher.launch(intent)
            } else {
                requestReadStoragePermission()
            }
            dialog.dismiss()
        }

        btnDocument.setOnClickListener {
            if (isReadStoragePermissionGranted()) {
                val intent = Intent(Intent.ACTION_GET_CONTENT)
                intent.type = "application/pdf"
                pickDocumentLauncher.launch(intent)
            } else {
                requestReadStoragePermission()
            }
            dialog.dismiss()
        }

        btnAudio.setOnClickListener {
            if (isReadStoragePermissionGranted()) {
                val intent = Intent(Intent.ACTION_GET_CONTENT)
                intent.type = "audio/*"
                pickAudioLauncher.launch(intent)
            } else {
                requestReadStoragePermission()
            }
            dialog.dismiss()
        }

        btnContact.setOnClickListener {
            if (isReadContactsPermissionGranted()) {
                val intent = Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI)
                pickContactLauncher.launch(intent)
            } else {
                requestReadContactsPermission()
            }
            dialog.dismiss()
        }

        dialog.show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == READ_STORAGE_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                showAttachmentMenu() // Re-show the menu to allow selection
            } else {
                Toast.makeText(this, "Permission denied. Cannot select file.", Toast.LENGTH_SHORT).show()
            }
        } else if (requestCode == READ_CONTACTS_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                showAttachmentMenu()
            } else {
                Toast.makeText(this, "Permission denied. Cannot select contact.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun sendImage(imageUri: Uri) {
        sendFile(imageUri, "IMAGE")
    }

    private fun sendFile(uri: Uri, type: String) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val fileBytes = inputStream?.readBytes()
            inputStream?.close()

            if (fileBytes != null) {
                val fileBase64 = Base64.encodeToString(fileBytes, Base64.NO_WRAP)
                val messageUid = UUID.randomUUID().toString()
                val chatMessage = ChatMessage(messageUid, fileBase64, System.currentTimeMillis(), type)
                BluetoothSocketManager.sendMessage(chatMessage)

                val fileName = getFileName(uri) ?: UUID.randomUUID().toString()
                val file = File(cacheDir, fileName)
                file.outputStream().use { it.write(fileBytes) }

                val selfAddress = bluetoothAdapter?.address ?: "00:00:00:00:00:00"
                val message = Message(messageUid = messageUid, conversationId = conversationId, senderAddress = selfAddress, content = file.absolutePath, messageType = type)
                messageAdapter.addMessage(message)
                messageRecyclerView.scrollToPosition(messageAdapter.itemCount - 1)
                saveMessage(message)
            }
        } catch (e: IOException) {
            e.printStackTrace()
            Toast.makeText(this, "Failed to send file.", Toast.LENGTH_SHORT).show()
        }
    }
    @SuppressLint("Range")
    private fun sendContact(contactUri: Uri) {
        val cursor = contentResolver.query(contactUri, null, null, null, null)
        if (cursor != null && cursor.moveToFirst()) {
            val id = cursor.getString(cursor.getColumnIndex(ContactsContract.Contacts._ID))
            val name = cursor.getString(cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME))
            val hasPhoneNumber = cursor.getInt(cursor.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER))

            var phoneNumber: String? = null
            if (hasPhoneNumber > 0) {
                val pCur = contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, null, ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?", arrayOf(id), null)
                pCur?.use {
                    if (it.moveToFirst()) {
                        phoneNumber = it.getString(it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER))
                    }
                }
            }
            cursor.close()

            if (name.isNullOrEmpty() && phoneNumber.isNullOrEmpty()) {
                Toast.makeText(this, "Cannot send contact with no name or phone number.", Toast.LENGTH_SHORT).show()
                return
            }

            val finalName = name ?: phoneNumber!!

            val vCard = "BEGIN:VCARD\n" +
                    "VERSION:3.0\n" +
                    "FN:$finalName\n" +
                    (if (phoneNumber != null) "TEL:$phoneNumber\n" else "") +
                    "END:VCARD"

            val messageUid = UUID.randomUUID().toString()
            val chatMessage = ChatMessage(messageUid, vCard, System.currentTimeMillis(), "CONTACT")
            BluetoothSocketManager.sendMessage(chatMessage)

            val selfAddress = bluetoothAdapter?.address ?: "00:00:00:00:00:00"
            val message = Message(messageUid = messageUid, conversationId = conversationId, senderAddress = selfAddress, content = vCard, messageType = "CONTACT")
            messageAdapter.addMessage(message)
            messageRecyclerView.scrollToPosition(messageAdapter.itemCount - 1)
            saveMessage(message)
        }
    }


    @SuppressLint("Range")
    private fun getFileName(uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    result = cursor.getString(cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME))
                }
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/')
            if (cut != null && cut != -1) {
                result = result?.substring(cut + 1)
            }
        }
        return result
    }

    private fun startRecording() {
        try {
            val outputDir = cacheDir
            val outputFile = File.createTempFile("audio_record", ".3gp", outputDir)
            audioFilePath = outputFile.absolutePath

            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
                setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                setOutputFile(audioFilePath)
                prepare()
                start()
            }
            Toast.makeText(this, "Recording...", Toast.LENGTH_SHORT).show()
        } catch (e: IOException) {
            e.printStackTrace()
            Toast.makeText(this, "Recording failed to start", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopAndSendRecording() {
        mediaRecorder?.apply {
            try {
                stop()
                release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        mediaRecorder = null

        if (audioFilePath.isNotEmpty()) {
            val audioFile = File(audioFilePath)
            val audioBytes = audioFile.readBytes()
            val audioBase64 = Base64.encodeToString(audioBytes, Base64.NO_WRAP)

            val messageUid = UUID.randomUUID().toString()
            val chatMessage = ChatMessage(messageUid, audioBase64, System.currentTimeMillis(), "AUDIO")
            BluetoothSocketManager.sendMessage(chatMessage)

            val selfAddress = bluetoothAdapter?.address ?: "00:00:00:00:00:00"
            val message = Message(messageUid = messageUid, conversationId = conversationId, senderAddress = selfAddress, content = audioFilePath, messageType = "AUDIO")
            messageAdapter.addMessage(message)
            messageRecyclerView.scrollToPosition(messageAdapter.itemCount - 1)
            saveMessage(message)

            audioFilePath = ""
        }
    }

    private fun isRecordAudioPermissionGranted(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestRecordAudioPermission() {
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), RECORD_AUDIO_PERMISSION_REQUEST_CODE)
    }

    private fun isReadStoragePermissionGranted(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestReadStoragePermission() {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        ActivityCompat.requestPermissions(this, arrayOf(permission), READ_STORAGE_PERMISSION_REQUEST_CODE)
    }

    private fun isReadContactsPermissionGranted(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestReadContactsPermission() {
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), READ_CONTACTS_PERMISSION_REQUEST_CODE)
    }

    private fun loadMessageHistory(deviceAddress: String) {
        val context = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(context)
            val conversation = db.conversationDao().getConversationByAddress(deviceAddress)
            if (conversation != null) {
                conversationId = conversation.id
                val messages = db.messageDao().getMessagesForConversation(conversationId).toMutableList()
                messageList.clear()
                messageList.addAll(messages)
                withContext(Dispatchers.Main) {
                    usernameText.text = conversation.participantName
                    messageAdapter.notifyDataSetChanged()
                    if (messageAdapter.itemCount > 0) {
                        messageRecyclerView.scrollToPosition(messageAdapter.itemCount - 1)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        val deviceAddress = intent.getStringExtra("device_address") ?: return

        BluetoothSocketManager.autoConnectToDevice(deviceAddress)
    }

    override fun onPause() {
        super.onPause()
        (application as MESHTalkApp).setupGlobalBluetoothCallbacks()
    }

    private fun setupChatCallbacks() {
        BluetoothSocketManager.setCallbacks(
            onMessageReceived = { message ->
                if (message.conversationId == conversationId) {
                    runOnUiThread {
                        messageAdapter.addMessage(message)
                        messageRecyclerView.scrollToPosition(messageAdapter.itemCount - 1)
                        sendReadReceiptsFor(listOf(message))
                    }
                }
            },
            onStatusUpdate = { newStatus -> runOnUiThread { updateStatus(newStatus) } },
            onMessageStatusChanged = { messageUid, newStatus ->
                runOnUiThread {
                    messageAdapter.updateMessageStatus(messageUid, newStatus)
                }
            },
            onNameReceived = { name ->
                runOnUiThread {
                    usernameText.text = name
                }
            }
        )
    }

    private fun sendReadReceiptsFor(messages: List<Message>) {
        lifecycleScope.launch(Dispatchers.IO) {
            val gson = Gson()
            val db = AppDatabase.getDatabase(this@ChatActivity)
            messages.forEach { message ->
                val selfAddress = bluetoothAdapter?.address ?: "00:00:00:00:00:00"
                if (message.senderAddress != selfAddress && message.status < MessageListAdapter.STATUS_READ) {
                    val statusUpdate = StatusUpdate(message.messageUid, MessageListAdapter.STATUS_READ)
                    val packet = Packet("STATUS_UPDATE", gson.toJson(statusUpdate))
                    BluetoothSocketManager.sendPacket(packet)
                    db.messageDao().updateMessageStatus(message.messageUid, MessageListAdapter.STATUS_READ)
                }
            }
        }
    }

    private fun saveMessage(message: Message) {
        if (conversationId != -1L) {
            val context = applicationContext
            lifecycleScope.launch(Dispatchers.IO) {
                AppDatabase.getDatabase(context).messageDao().insertMessage(message)
            }
        }
    }

    private fun updateStatus(status: String) {
        statusText.text = if (status.startsWith("CONNECTED")) "Online" else "Offline"
    }
}
