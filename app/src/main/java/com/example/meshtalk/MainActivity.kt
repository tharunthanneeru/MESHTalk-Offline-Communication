package com.example.meshtalk

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

@SuppressLint("MissingPermission")
class MainActivity : AppCompatActivity() {

    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var listView: ListView
    private lateinit var statusText: TextView
    private val deviceList = mutableListOf<BluetoothDevice>()
    private lateinit var adapter: ArrayAdapter<String>

    private val REQUEST_PERMISSIONS = 1
    private val REQUEST_ENABLE_BT = 2
    private val REQUEST_DISCOVERABLE_BT = 3

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    device?.let {
                        if (!deviceList.any { d -> d.address == it.address } && it.name != null) {
                            deviceList.add(it)
                            adapter.add("${it.name}\n${it.address}")
                        }
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    statusText.text = "Status: Discovery Finished"
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        listView = findViewById(R.id.listDevices)
        statusText = findViewById(R.id.tvStatus)
        val btnDiscover = findViewById<Button>(R.id.btnDiscover)
        val btnWaitForConnection = findViewById<Button>(R.id.btnWaitForConnection)

        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1)
        listView.adapter = adapter

        checkPermissionsAndEnableBluetooth()

        btnDiscover.setOnClickListener { startDiscovery() }

        btnWaitForConnection.setOnClickListener {
            // This is the critical fix: Make the device discoverable
            val discoverableIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300) // 5 minutes
            }
            startActivityForResult(discoverableIntent, REQUEST_DISCOVERABLE_BT)
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            bluetoothAdapter.cancelDiscovery()

            val device = deviceList[position]
            val intent = Intent(this, ChatActivity::class.java).apply {
                putExtra("device_address", device.address)
            }
            startActivity(intent)
        }

        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        registerReceiver(receiver, filter)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_DISCOVERABLE_BT && resultCode != RESULT_CANCELED) {
            // User made device discoverable, now start ChatActivity in server mode
            val intent = Intent(this, ChatActivity::class.java)
            startActivity(intent)
        }
    }

    private fun checkPermissionsAndEnableBluetooth() {
        val permissionsToRequest = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionsToRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
            permissionsToRequest.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        permissionsToRequest.add(Manifest.permission.ACCESS_FINE_LOCATION)

        val permissionsMissing = permissionsToRequest.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()

        if (permissionsMissing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, permissionsMissing, REQUEST_PERMISSIONS)
        } else if (!bluetoothAdapter.isEnabled) {
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT)
        }
    }

    private fun startDiscovery() {
        if (bluetoothAdapter.isDiscovering) {
            bluetoothAdapter.cancelDiscovery()
        }
        adapter.clear()
        deviceList.clear()
        statusText.text = "Status: Discovering..."
        bluetoothAdapter.startDiscovery()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(receiver)
    }
}