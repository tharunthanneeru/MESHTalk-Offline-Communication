package com.example.meshtalk.bluetooth

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.util.Base64
import android.util.Log
import com.example.meshtalk.adapter.MessageListAdapter
import com.example.meshtalk.data.AppDatabase
import com.example.meshtalk.data.model.ChatMessage
import com.example.meshtalk.data.model.Conversation
import com.example.meshtalk.data.model.Message
import com.example.meshtalk.data.model.Packet
import com.example.meshtalk.data.model.StatusUpdate
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.*

@SuppressLint("MissingPermission")
object BluetoothSocketManager {

    private lateinit var app: Application
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var onMessageReceived: ((Message) -> Unit)? = null
    private var onStatusUpdate: ((String) -> Unit)? = null
    private var onMessageStatusChanged: ((String, Int) -> Unit)? = null
    private var onNameReceived: ((String) -> Unit)? = null

    private var serverSocket: BluetoothServerSocket? = null
    private var connectedSocket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private val gson = Gson()

    var currentStatus: String = "Not Connected"
        private set
    var connectedDeviceAddress: String? = null
        private set

    const val APP_NAME = "MESHTalk"
    val APP_UUID: UUID = UUID.fromString("f9b76a90-48e2-4503-883c-b715a31a58b8")

    fun initialize(app: Application, adapter: BluetoothAdapter?) {
        this.app = app
        this.bluetoothAdapter = adapter
    }

    fun setCallbacks(
        onMessageReceived: (Message) -> Unit,
        onStatusUpdate: (String) -> Unit,
        onMessageStatusChanged: (String, Int) -> Unit,
        onNameReceived: (String) -> Unit
    ) {
        this.onMessageReceived = onMessageReceived
        this.onStatusUpdate = onStatusUpdate
        this.onMessageStatusChanged = onMessageStatusChanged
        this.onNameReceived = onNameReceived
    }

    private fun updateStatus(newStatus: String) {
        currentStatus = newStatus
        onStatusUpdate?.invoke(newStatus)
    }

    fun startServer() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            updateStatus("Bluetooth not available")
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                serverSocket = adapter.listenUsingRfcommWithServiceRecord(APP_NAME, APP_UUID)
                updateStatus("Listening for connections...")
                val socket = serverSocket?.accept()
                socket?.let {
                    connectedDeviceAddress = it.remoteDevice.address
                    manageConnection(it, "CONNECTED_TO_CLIENT:${it.remoteDevice.address}")
                }
            } catch (e: IOException) {
                if (serverSocket?.toString()?.contains("Socket closed") == false) updateStatus("Server error: ${e.message}")
            } catch (e: SecurityException) {
                updateStatus("Permission denied: ${e.message}")
            }
        }
    }

    fun connectToDevice(device: BluetoothDevice) {
        val adapter = bluetoothAdapter
        if (adapter == null) {
             updateStatus("Bluetooth not available")
             return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateStatus("Connecting to ${device.name}...")
                val socket = device.createRfcommSocketToServiceRecord(APP_UUID)
                if (adapter.isDiscovering) adapter.cancelDiscovery()
                socket.connect()
                connectedDeviceAddress = device.address
                manageConnection(socket, "CONNECTED_TO_SERVER:${device.address}")
            } catch (e: IOException) {
                updateStatus("Connection failed: ${e.message}")
            } catch (e: SecurityException) {
                updateStatus("Permission denied: ${e.message}")
            }
        }
    }

    private fun manageConnection(socket: BluetoothSocket, connectedMessage: String) {
        connectedSocket = socket
        inputStream = socket.inputStream
        outputStream = socket.outputStream
        updateStatus(connectedMessage)
        sendDeviceName()
        CoroutineScope(Dispatchers.IO).launch { readFromStream() }
    }

    private fun readFromStream() {
        val scanner = Scanner(inputStream)
        while (scanner.hasNextLine()) {
            try {
                val line = scanner.nextLine()
                val packet = gson.fromJson(line, Packet::class.java)
                handlePacket(packet)
            } catch (e: Exception) {
                Log.e("BluetoothSocketManager", "Error reading packet", e)
            }
        }
    }

    private fun handlePacket(packet: Packet) {
        when (packet.type) {
            "DEVICE_NAME" -> {
                val deviceName = packet.payload
                val deviceAddress = connectedDeviceAddress ?: return
                createOrUpdateConversation(deviceName, deviceAddress)
                onNameReceived?.invoke(deviceName)
            }
            "CHAT_MESSAGE" -> {
                val chatMessage = gson.fromJson(packet.payload, ChatMessage::class.java)
                saveReceivedMessage(chatMessage)
            }
            "STATUS_UPDATE" -> {
                val statusUpdate = gson.fromJson(packet.payload, StatusUpdate::class.java)
                if (statusUpdate.status == MessageListAdapter.STATUS_READ) {
                    CoroutineScope(Dispatchers.IO).launch {
                        AppDatabase.getDatabase(app).messageDao().updateMessageStatus(statusUpdate.messageUid, statusUpdate.status)
                        onMessageStatusChanged?.invoke(statusUpdate.messageUid, statusUpdate.status)
                    }
                }
            }
        }
    }

    private fun createOrUpdateConversation(name: String, address: String) {
        CoroutineScope(Dispatchers.IO).launch {
            val db = AppDatabase.getDatabase(app)
            val existingConversation = db.conversationDao().getConversationByAddress(address)
            if (existingConversation == null) {
                val newConversation = Conversation(participantName = name, participantAddress = address)
                db.conversationDao().insertConversation(newConversation)
            } else {
                existingConversation.participantName = name
                db.conversationDao().updateConversation(existingConversation)
            }
        }
    }

    private fun saveReceivedMessage(chatMessage: ChatMessage) {
        val address = connectedDeviceAddress ?: return
        CoroutineScope(Dispatchers.IO).launch {
            val db = AppDatabase.getDatabase(app)
            val conversation = db.conversationDao().getConversationByAddress(address)
            if (conversation != null) {
                var messageContent = chatMessage.content
                when (chatMessage.messageType) {
                    "AUDIO" -> {
                        val audioBytes = Base64.decode(chatMessage.content, Base64.NO_WRAP)
                        val outputFile = File.createTempFile("received_audio", ".3gp", app.cacheDir)
                        FileOutputStream(outputFile).use { it.write(audioBytes) }
                        messageContent = outputFile.absolutePath
                    }
                    "IMAGE" -> {
                        val imageBytes = Base64.decode(chatMessage.content, Base64.NO_WRAP)
                        val outputFile = File.createTempFile("received_image", ".jpg", app.cacheDir)
                        FileOutputStream(outputFile).use { it.write(imageBytes) }
                        messageContent = outputFile.absolutePath
                    }
                    "DOCUMENT" -> {
                        val fileBytes = Base64.decode(chatMessage.content, Base64.NO_WRAP)
                        val outputFile = File.createTempFile("received_document", ".pdf", app.cacheDir)
                        FileOutputStream(outputFile).use { it.write(fileBytes) }
                        messageContent = outputFile.absolutePath
                    }
                    "CONTACT" -> {
                        // CONTACT type has the same logic as a TEXT message, so no special handling is needed for saving.
                        // The difference is in the UI representation.
                        messageContent = chatMessage.content
                    }
                }

                val message = Message(
                    messageUid = chatMessage.messageUid,
                    conversationId = conversation.id,
                    senderAddress = address,
                    content = messageContent,
                    timestamp = chatMessage.timestamp,
                    messageType = chatMessage.messageType
                )
                db.messageDao().insertMessage(message)
                onMessageReceived?.invoke(message)
            }
        }
    }

    private fun sendDeviceName() {
        val adapter = bluetoothAdapter ?: return
        val name = adapter.name
        sendPacket(Packet("DEVICE_NAME", name))
    }

    fun sendPacket(packet: Packet) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val json = gson.toJson(packet) + "\n"
                outputStream?.write(json.toByteArray())
            } catch (_: IOException) {
                updateStatus("Send failed.")
            }
        }
    }

    fun sendMessage(chatMessage: ChatMessage) {
        sendPacket(Packet("CHAT_MESSAGE", gson.toJson(chatMessage)))
    }

    fun isConnectedTo(address: String): Boolean {
        return connectedSocket?.isConnected == true &&
                connectedDeviceAddress == address
    }

    fun autoConnectToDevice(address: String) {
        val adapter = bluetoothAdapter ?: return

        if (isConnectedTo(address)) {
            return
        }

        if (adapter.isEnabled) {
            try {
                val device = adapter.getRemoteDevice(address)
                connectToDevice(device)
            } catch (e: Exception) {
                // optional: log error
            }
        }
    }
}
