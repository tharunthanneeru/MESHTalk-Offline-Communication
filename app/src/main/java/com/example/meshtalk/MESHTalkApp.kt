package com.example.meshtalk

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import com.example.meshtalk.bluetooth.BluetoothSocketManager
import com.example.meshtalk.data.AppDatabase
import com.example.meshtalk.data.model.Conversation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission")
class MESHTalkApp : Application() {

    companion object {
        const val ACTION_NAVIGATE_TO_MESSAGES = "com.example.meshtalk.NAVIGATE_TO_MESSAGES"
        const val ACTION_REFRESH_CONVERSATIONS = "com.example.meshtalk.REFRESH_CONVERSATIONS"
    }

    override fun onCreate() {
        super.onCreate()
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val bluetoothAdapter = bluetoothManager?.adapter
        BluetoothSocketManager.initialize(this, bluetoothAdapter)
        setupGlobalBluetoothCallbacks()
    }

    fun setupGlobalBluetoothCallbacks() {
        BluetoothSocketManager.setCallbacks(
            onMessageReceived = {
                // The message is saved by BluetoothSocketManager. For a full app, a notification would be shown here.
            },
            onStatusUpdate = { status ->
                if (status.startsWith("CONNECTED")) {
                    // This is the fix: The client (who initiates the connection) is responsible for creating the conversation.
                    val deviceAddress = BluetoothSocketManager.connectedDeviceAddress
                    if (deviceAddress != null && status.startsWith("CONNECTED_TO_SERVER")) {
                        CoroutineScope(Dispatchers.IO).launch {
                            val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                            val btAdapter = btManager?.adapter
                            val device = btAdapter?.getRemoteDevice(deviceAddress)
                            if (device != null) {
                                // Fallback to address if name is not available
                                val deviceName = device.name ?: deviceAddress
                                val conversation = Conversation(participantName = deviceName, participantAddress = deviceAddress)
                                AppDatabase.getDatabase(this@MESHTalkApp).conversationDao().insertConversation(conversation)
                            }
                        }
                    }
                    sendBroadcast(Intent(ACTION_NAVIGATE_TO_MESSAGES))
                }
            },
            onMessageStatusChanged = { _, _ -> /* Not handled at the global level */ },
            onNameReceived = {
                sendBroadcast(Intent(ACTION_REFRESH_CONVERSATIONS))
            }
        )
    }
}
